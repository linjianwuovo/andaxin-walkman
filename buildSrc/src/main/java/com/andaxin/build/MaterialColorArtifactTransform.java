package com.andaxin.build;

import kotlin.Metadata;
import kotlin.metadata.*;
import kotlin.metadata.jvm.*;
import org.gradle.api.GradleException;
import org.gradle.api.artifacts.transform.*;
import org.gradle.api.file.FileSystemLocation;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.*;
import org.gradle.api.artifacts.transform.CacheableTransform;
import org.gradle.api.tasks.PathSensitivity;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.*;
import org.objectweb.asm.tree.*;
import java.io.*;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

@CacheableTransform
public abstract class MaterialColorArtifactTransform implements TransformAction<TransformParameters.None> {
    static final String OLD = "com/materialkolor/";
    static final String PRIVATE = "com/andaxin/internal/miuix/mcu6/";
    static final Remapper REMAP = new Remapper(Opcodes.ASM9) {
        @Override public String map(String name) {
            return name.startsWith(OLD) ? PRIVATE + name.substring(OLD.length()) : name;
        }
    };
    @InputArtifact @PathSensitive(PathSensitivity.NONE)
    public abstract Provider<FileSystemLocation> getInputArtifact();

    @Override public void transform(TransformOutputs outputs) {
        File input = getInputArtifact().get().getAsFile();
        try {
            if (!needsIsolation(input.toPath())) { outputs.file(input); return; }
            Path out = outputs.file("isolated-" + input.getName()).toPath();
            isolate(input.toPath(), out);
        } catch (Exception e) { throw new GradleException("ABI isolation failed for " + input, e); }
    }

    @CacheableTransform
    public abstract static class PrivateEngineJar implements TransformAction<TransformParameters.None> {
        @InputArtifact @PathSensitive(PathSensitivity.NONE)
        public abstract Provider<FileSystemLocation> getInputArtifact();
        @Override public void transform(TransformOutputs outputs) {
            try { extractPrivateEngine(getInputArtifact().get().getAsFile().toPath(), outputs.file("andaxin-private-mcu6.jar").toPath()); }
            catch (Exception e) { throw new GradleException("Private MCU6 JAR extraction failed", e); }
        }
    }
    public static void extractPrivateEngine(Path input, Path output) throws Exception {
        var aar = unzip(Files.readAllBytes(input));
        if (aar.keySet().stream().anyMatch(n -> n.startsWith("res/") || n.startsWith("assets/") || n.startsWith("jni/") || n.startsWith("libs/")))
            throw new IOException("Private MCU engine unexpectedly contains Android runtime resources");
        var jar = unzip(aar.get("classes.jar"));
        if (!jar.containsKey(PRIVATE + "dynamiccolor/DynamicScheme.class")) throw new IOException("Private MCU6 classes must be isolated before JAR extraction");
        for (var e : aar.entrySet()) if (e.getKey().startsWith("META-INF/")) {
            if (jar.putIfAbsent(e.getKey(), e.getValue()) != null) throw new IOException("Private engine resource collision: " + e.getKey());
        }
        Files.createDirectories(output.toAbsolutePath().getParent()); Files.write(output, zip(jar));
    }
    static TreeMap<String, byte[]> unzip(byte[] input) throws IOException {
        TreeMap<String, byte[]> result = new TreeMap<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(input))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null;) if (!e.isDirectory()) {
                if (result.put(e.getName(), z.readAllBytes()) != null) throw new IOException("Duplicate ZIP entry " + e.getName());
            }
        }
        return result;
    }
    static byte[] zip(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bytes)) {
            z.setLevel(9);
            for (var e : new TreeMap<>(entries).entrySet()) {
                ZipEntry entry = new ZipEntry(e.getKey());
                entry.setTime(315532800000L);
                z.putNextEntry(entry); z.write(e.getValue()); z.closeEntry();
            }
        }
        return bytes.toByteArray();
    }
    static boolean targetJar(Map<String, byte[]> entries) {
        return entries.containsKey(OLD + "dynamiccolor/DynamicScheme.class") ||
            entries.keySet().stream().anyMatch(n -> n.startsWith("top/yukonga/miuix/") && n.endsWith(".class"));
    }
    static boolean needsIsolation(Path file) throws IOException {
        var entries = unzip(Files.readAllBytes(file));
        if (file.toString().endsWith(".aar")) {
            for (var e : entries.entrySet()) if (e.getKey().endsWith(".jar") && targetJar(unzip(e.getValue()))) return true;
            return false;
        }
        return targetJar(entries);
    }
    public static void isolate(Path input, Path output) throws Exception {
        var entries = unzip(Files.readAllBytes(input));
        if (input.toString().endsWith(".aar")) {
            for (var e : entries.entrySet()) if (e.getKey().endsWith(".jar")) e.setValue(remapJar(e.getValue()));
        } else entries = unzip(remapJar(Files.readAllBytes(input)));
        Files.createDirectories(output.toAbsolutePath().getParent());
        Files.write(output, zip(entries));
    }
    static byte[] remapJar(byte[] input) throws Exception {
        var entries = unzip(input);
        if (!targetJar(entries)) return input;
        Map<String, byte[]> result = new TreeMap<>();
        for (var e : entries.entrySet()) {
            String name = e.getKey(); byte[] data = e.getValue();
            if (name.matches("META-INF/.*\\.(SF|RSA|DSA)")) throw new IOException("Signed input requires an explicit signing policy: " + name);
            if (name.endsWith(".class")) {
                ClassNode node = new ClassNode(); new ClassReader(data).accept(node, 0);
                remapMetadata(node);
                remapFunctionReferences(node);
                ClassWriter writer = new ClassWriter(0);
                node.accept(new ClassRemapper(writer, REMAP));
                name = REMAP.mapType(node.name) + ".class"; data = writer.toByteArray();
            } else if (name.endsWith(".kotlin_module")) {
                data = remapModule(data);
                if (entries.containsKey(OLD + "dynamiccolor/DynamicScheme.class"))
                    name = "META-INF/andaxin_miuix_mcu6_" + name.substring("META-INF/".length());
            }
            else if (name.startsWith("META-INF/services/")) {
                String service = name.substring("META-INF/services/".length());
                name = "META-INF/services/" + mapDotted(service);
                List<String> lines = new ArrayList<>();
                for (String line : new String(data, java.nio.charset.StandardCharsets.UTF_8).split("\\R", -1)) {
                    String provider = line.strip();
                    lines.add(provider.isEmpty() || provider.startsWith("#") ? line : mapDotted(provider));
                }
                data = String.join("\n", lines).getBytes(java.nio.charset.StandardCharsets.UTF_8);
            }
            if (result.put(name, data) != null) throw new IOException("Relocation collision: " + name);
        }
        return zip(result);
    }
    static AbstractInsnNode previousCode(AbstractInsnNode node) {
        do { node = node.getPrevious(); } while (node != null && node.getOpcode() < 0);
        return node;
    }
    static void remapFunctionReferences(ClassNode node) throws IOException {
        for (MethodNode m : node.methods) for (AbstractInsnNode i : m.instructions) {
            if (i instanceof MethodInsnNode call && call.name.equals("<init>") &&
                (call.owner.equals("kotlin/jvm/internal/FunctionReferenceImpl") ||
                 call.owner.equals("kotlin/jvm/internal/FunctionReference") ||
                 call.owner.matches("kotlin/jvm/internal/(Mutable)?PropertyReference[0-2](Impl)?")) &&
                call.desc.endsWith("Ljava/lang/String;Ljava/lang/String;I)V")) {
                AbstractInsnNode flags = previousCode(call);
                AbstractInsnNode signature = flags == null ? null : previousCode(flags);
                if (!(signature instanceof LdcInsnNode literal) || !(literal.cst instanceof String text))
                    throw new IOException("Unsupported Kotlin function-reference signature layout in " + node.name + "." + m.name + m.desc);
                int start = text.indexOf('(');
                if (start < 0) throw new IOException("Invalid Kotlin function-reference JVM signature in " + node.name);
                String desc = text.substring(start);
                org.objectweb.asm.Type.getMethodType(desc);
                literal.cst = text.substring(0, start) + REMAP.mapMethodDesc(desc);
            }
        }
    }
    static String mapDotted(String name) {
        return name.startsWith("com.materialkolor.") ? PRIVATE.replace('/', '.') + name.substring("com.materialkolor.".length()) : name;
    }
    static String mapKm(String name) { return name.startsWith(OLD) ? PRIVATE + name.substring(OLD.length()) : name; }
    static Metadata metadata(AnnotationNode a) {
        Map<String,Object> values = new HashMap<>();
        for (int i=0; a.values != null && i<a.values.size(); i+=2) values.put((String)a.values.get(i), a.values.get(i+1));
        return new Metadata() {
            public int k() { return (Integer)values.getOrDefault("k", 1); }
            public int[] mv() { return ints(values.get("mv")); }
            public int[] bv() { return ints(values.get("bv")); }
            public String[] d1() { return strings(values.get("d1")); }
            public String[] d2() { return strings(values.get("d2")); }
            public String xs() { return (String)values.getOrDefault("xs", ""); }
            public String pn() { return (String)values.getOrDefault("pn", ""); }
            public int xi() { return (Integer)values.getOrDefault("xi", 0); }
            public Class<? extends Annotation> annotationType() { return Metadata.class; }
        };
    }
    static int[] ints(Object value) { return value == null ? new int[0] : ((List<?>)value).stream().mapToInt(x -> (Integer)x).toArray(); }
    static String[] strings(Object value) { return value == null ? new String[0] : ((List<?>)value).toArray(String[]::new); }
    static AnnotationNode annotation(Metadata m) {
        AnnotationNode a = new AnnotationNode("Lkotlin/Metadata;");
        a.visit("k", m.k()); a.visit("mv", m.mv());
        AnnotationVisitor d1 = a.visitArray("d1"); for (String s : m.d1()) d1.visit(null, s); d1.visitEnd();
        AnnotationVisitor d2 = a.visitArray("d2"); for (String s : m.d2()) d2.visit(null, s); d2.visitEnd();
        a.visit("xs", m.xs()); a.visit("pn", m.pn()); a.visit("xi", m.xi()); a.visitEnd(); return a;
    }
    static void remapMetadata(ClassNode node) throws Exception {
        for (List<AnnotationNode> list : Arrays.asList(node.visibleAnnotations, node.invisibleAnnotations)) if (list != null) {
            for (int i=0; i<list.size(); i++) if (list.get(i).desc.equals("Lkotlin/Metadata;")) {
                KotlinClassMetadata km = KotlinClassMetadata.readStrict(metadata(list.get(i)));
                if (km instanceof KotlinClassMetadata.Class c) rewrite(c.getKmClass(), new IdentityHashMap<>());
                else if (km instanceof KotlinClassMetadata.FileFacade f) rewrite(f.getKmPackage(), new IdentityHashMap<>());
                else if (km instanceof KotlinClassMetadata.MultiFileClassPart p) {
                    rewrite(p.getKmPackage(), new IdentityHashMap<>()); p.setFacadeClassName(REMAP.mapType(p.getFacadeClassName()));
                } else if (km instanceof KotlinClassMetadata.MultiFileClassFacade f) f.getPartClassNames().replaceAll(REMAP::mapType);
                else if (km instanceof KotlinClassMetadata.SyntheticClass s && s.getKmLambda() != null) rewrite(s.getKmLambda(), new IdentityHashMap<>());
                else if (!(km instanceof KotlinClassMetadata.SyntheticClass)) throw new IOException("Unsupported Kotlin metadata in " + node.name);
                Metadata output = km.write();
                AnnotationNode encoded = annotation(output);
                // Package headers are separate from classifiers in Kotlin's metadata format.
                for (int j=0; j<encoded.values.size(); j+=2) if (encoded.values.get(j).equals("pn")) encoded.values.set(j+1, mapDotted(output.pn()));
                list.set(i, encoded);
            }
        }
    }
    static byte[] remapModule(byte[] bytes) throws Exception {
        KotlinModuleMetadata metadata = KotlinModuleMetadata.read(bytes);
        if (metadata == null) throw new IOException("Unreadable Kotlin module metadata");
        KmModule module = metadata.getKmModule();
        Map<String,KmPackageParts> packages = new LinkedHashMap<>();
        for (var e : module.getPackageParts().entrySet()) {
            KmPackageParts p = e.getValue();
            List<String> facades = p.getFileFacades().stream().map(REMAP::mapType).toList();
            Map<String,String> parts = new LinkedHashMap<>();
            p.getMultiFileClassParts().forEach((k,v) -> parts.put(REMAP.mapType(k), REMAP.mapType(v)));
            packages.put(mapDotted(e.getKey()), new KmPackageParts(facades, parts));
        }
        module.getPackageParts().clear(); module.getPackageParts().putAll(packages);
        rewrite(module.getOptionalAnnotationClasses(), new IdentityHashMap<>());
        return metadata.write();
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    static Object rewrite(Object value, IdentityHashMap<Object,Boolean> visited) throws Exception {
        if (value == null) return null;
        if (value instanceof KmClassifier.Class c) return new KmClassifier.Class(mapKm(c.getName()));
        if (value instanceof KmClassifier.TypeAlias a) return new KmClassifier.TypeAlias(mapKm(a.getName()));
        if (value instanceof JvmMethodSignature s) return new JvmMethodSignature(s.getName(), REMAP.mapMethodDesc(s.getDescriptor()));
        if (value instanceof JvmFieldSignature s) return new JvmFieldSignature(s.getName(), REMAP.mapDesc(s.getDescriptor()));
        if (value instanceof KmAnnotation a) {
            Map<String,KmAnnotationArgument> args = new LinkedHashMap<>();
            for (var e : a.getArguments().entrySet()) args.put(e.getKey(), (KmAnnotationArgument)rewrite(e.getValue(), visited));
            return new KmAnnotation(mapKm(a.getClassName()), args);
        }
        if (value instanceof KmAnnotationArgument.KClassValue a) return new KmAnnotationArgument.KClassValue(mapKm(a.getClassName()));
        if (value instanceof KmAnnotationArgument.ArrayKClassValue a) return new KmAnnotationArgument.ArrayKClassValue(mapKm(a.getClassName()), a.getArrayDimensionCount());
        if (value instanceof KmAnnotationArgument.EnumValue a) return new KmAnnotationArgument.EnumValue(mapKm(a.getEnumClassName()), a.getEnumEntryName());
        if (value instanceof KmAnnotationArgument.AnnotationValue a) return new KmAnnotationArgument.AnnotationValue((KmAnnotation)rewrite(a.getAnnotation(), visited));
        if (value instanceof KmAnnotationArgument.ArrayValue a) {
            List<KmAnnotationArgument> args = new ArrayList<>();
            for (var item : a.getElements()) args.add((KmAnnotationArgument)rewrite(item, visited));
            return new KmAnnotationArgument.ArrayValue(args);
        }
        if (visited.put(value, true) != null) return value;
        if (value instanceof List list) { for (int i=0; i<list.size(); i++) { Object old = list.get(i); Object mapped = rewrite(old, visited); if (!Objects.equals(old, mapped)) list.set(i, mapped); } return value; }
        if (!value.getClass().getName().startsWith("kotlin.metadata.")) return value;
        if (value instanceof KmClass c) {
            c.setName(mapKm(c.getName())); c.getSealedSubclasses().replaceAll(MaterialColorArtifactTransform::mapKm);
        }
        // Walk the supported Km public node API, including JVM extensions. Scalar identifiers
        // (function/property names) remain intact; only typed classifiers/descriptors are mapped.
        List<Method> methods = Arrays.stream(value.getClass().getMethods())
            .filter(m -> m.getParameterCount()==0 && m.getName().startsWith("get") && !m.getName().equals("getClass"))
            .sorted(Comparator.comparing(Method::getName)).toList();
        for (Method getter : methods) {
            Object original = getter.invoke(value); Object mapped = rewrite(original, visited);
            if (original instanceof String n && (getter.getName().equals("getAnonymousObjectOriginName") || getter.getName().equals("getLambdaClassOriginName"))) mapped = REMAP.mapType(n);
            if (!Objects.equals(mapped, original)) {
                String setter = "set" + getter.getName().substring(3);
                try { value.getClass().getMethod(setter, getter.getReturnType()).invoke(value, mapped); }
                catch (NoSuchMethodException ex) { throw new IOException("Unmapped immutable metadata property: " + value.getClass().getName() + "." + getter.getName(), ex); }
            }
        }
        return value;
    }
    static List<ClassNode> classes(File file) throws IOException {
        List<ClassNode> nodes = new ArrayList<>();
        var entries = unzip(Files.readAllBytes(file.toPath()));
        if (file.getName().endsWith(".aar")) {
            for (var e : entries.entrySet()) if (e.getKey().equals("classes.jar") || e.getKey().startsWith("libs/") && e.getKey().endsWith(".jar")) readClasses(unzip(e.getValue()), nodes);
        } else readClasses(entries, nodes);
        return nodes;
    }
    static void readClasses(Map<String,byte[]> entries, List<ClassNode> nodes) {
        entries.forEach((n,b) -> { if (n.endsWith(".class") && !n.startsWith("META-INF/versions/") && !n.equals("module-info.class")) { ClassNode c=new ClassNode(); new ClassReader(b).accept(c,0); nodes.add(c); } });
    }
    static String sha(Path p) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p))); }
    static boolean engine(String name) { return name.startsWith(OLD) || name.startsWith(PRIVATE); }
    public static void verifyClosure(Collection<File> artifacts, Path report) throws Exception {
        Files.createDirectories(report);
        Map<String,ClassNode> defs = new TreeMap<>(); List<String> inventories=new ArrayList<>(), references=new ArrayList<>(), failures=new ArrayList<>(), metadataAudit=new ArrayList<>();
        List<ClassNode> callers=new ArrayList<>(); List<String> artifactHashes=new ArrayList<>(), publicApi=new ArrayList<>();
        for (File f : artifacts) {
            artifactHashes.add(sha(f.toPath()) + "  " + f.getAbsolutePath());
            for (ClassNode node : classes(f)) {
                callers.add(node);
                ClassNode prior = defs.putIfAbsent(node.name, node);
                if (prior != null && !node.name.equals("module-info")) failures.add("Duplicate class: " + node.name + " in " + f);
                if (engine(node.name)) {
                    inventories.add(node.name + "  " + f.getName());
                }
            }
        }
        for (ClassNode c : callers) {
            if (c.name.startsWith("top/yukonga/miuix/")) {
                for (MethodNode m : c.methods) if ((m.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) != 0)
                    publicApi.add(c.name + "." + m.name + m.desc + " signature=" + m.signature);
                for (FieldNode f : c.fields) if ((f.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) != 0)
                    publicApi.add(c.name + "." + f.name + f.desc + " signature=" + f.signature);
            }
            Remapper audit = new Remapper(Opcodes.ASM9) {
                @Override public String map(String name) {
                    if (engine(name)) {
                        references.add(c.name + " -> " + name);
                        if (!defs.containsKey(name)) failures.add("Missing type " + c.name + " -> " + name);
                        if (c.name.startsWith("top/yukonga/miuix/") && name.startsWith(OLD)) failures.add("Canonical MCU reference left in Miuix: " + c.name + " -> " + name);
                        if (c.name.startsWith(PRIVATE) && name.startsWith(OLD)) failures.add("Unisolated MCU6 reference: " + c.name + " -> " + name);
                    }
                    return name;
                }
            };
            c.accept(new ClassRemapper(new ClassVisitor(Opcodes.ASM9){},audit));
            for (List<AnnotationNode> as : Arrays.asList(c.visibleAnnotations,c.invisibleAnnotations)) if(as!=null) for(AnnotationNode a:as) if(a.desc.equals("Lkotlin/Metadata;")) {
                KotlinClassMetadata km=KotlinClassMetadata.readStrict(metadata(a));
                metadataAudit.add(c.name + " " + km.getClass().getSimpleName());
                auditMetadata(km,audit,new IdentityHashMap<>());
            }
            for(MethodNode m:c.methods) for(AbstractInsnNode i:m.instructions) {
                if (i instanceof LdcInsnNode ldc && ldc.cst instanceof String text &&
                    (text.contains(OLD) || text.contains("com.materialkolor.")) &&
                    (c.name.startsWith(PRIVATE) || c.name.startsWith("top/yukonga/miuix/")))
                    failures.add("Unmapped reflective class string: " + c.name + "." + m.name + m.desc + " -> " + text);
                if(i instanceof MethodInsnNode call && engine(call.owner)) {
                    references.add(c.name+"."+m.name+m.desc+" invokes "+call.owner+"."+call.name+call.desc);
                    if(!hasMember(defs,call.owner,call.name,call.desc,true,new HashSet<>())) failures.add("Missing method: "+c.name+"."+m.name+m.desc+" -> "+call.owner+"."+call.name+call.desc);
                } else if(i instanceof FieldInsnNode field && engine(field.owner)) {
                    references.add(c.name+"."+m.name+m.desc+" accesses "+field.owner+"."+field.name+field.desc);
                    if(!hasMember(defs,field.owner,field.name,field.desc,false,new HashSet<>())) failures.add("Missing field: "+c.name+"."+m.name+m.desc+" -> "+field.owner+"."+field.name+field.desc);
                }
            }
        }
        if(!defs.containsKey(OLD+"scheme/DynamicScheme") || !defs.containsKey(PRIVATE+"dynamiccolor/DynamicScheme")) failures.add("Both canonical MCU5 and private MCU6 must be present");
        Collections.sort(inventories); Collections.sort(artifactHashes); Collections.sort(metadataAudit);
        Files.write(report.resolve("classes.txt"),inventories); Files.write(report.resolve("artifacts-sha256.txt"),artifactHashes);
        Files.write(report.resolve("references.txt"),new TreeSet<>(references)); Files.write(report.resolve("metadata.txt"),metadataAudit);
        Files.write(report.resolve("failures.txt"),new TreeSet<>(failures));
        Files.write(report.resolve("miuix-public-api.txt"),new TreeSet<>(publicApi));
        Files.writeString(report.resolve("summary.txt"),"engine_classes="+defs.keySet().stream().filter(MaterialColorArtifactTransform::engine).count()+"\ncallers="+callers.size()+"\nmetadata_annotations="+metadataAudit.size()+"\nfailures="+failures.size()+"\n");
        if(!failures.isEmpty()) throw new IOException("ABI closure has " + failures.size() + " failures; " + report.resolve("failures.txt"));
    }
    static boolean hasMember(Map<String,ClassNode> defs,String owner,String name,String desc,boolean method,Set<String> seen) {
        if(!seen.add(owner))return false; ClassNode c=defs.get(owner);
        if(c==null && !engine(owner)) {
            try(InputStream in=MaterialColorArtifactTransform.class.getClassLoader().getResourceAsStream(owner+".class")) {
                if(in!=null){c=new ClassNode();new ClassReader(in).accept(c,ClassReader.SKIP_CODE);defs.put(owner,c);}
            } catch(IOException ex){throw new UncheckedIOException(ex);}
        }
        if(c==null)return false;
        if(method && c.methods.stream().anyMatch(m->m.name.equals(name)&&m.desc.equals(desc)))return true;
        if(!method && c.fields.stream().anyMatch(f->f.name.equals(name)&&f.desc.equals(desc)))return true;
        if(name.equals("<init>"))return false;
        if(c.superName!=null && hasMember(defs,c.superName,name,desc,method,seen))return true;
        for(String it:c.interfaces) if(hasMember(defs,it,name,desc,method,seen))return true;
        return false;
    }
    static void auditMetadata(Object o,Remapper audit,IdentityHashMap<Object,Boolean> seen)throws Exception {
        if(o==null || seen.put(o,true)!=null)return;
        if(o instanceof KmClassifier.Class c) { audit.map(c.getName().replace('.','$')); return; }
        if(o instanceof KmClassifier.TypeAlias c) { audit.map(c.getName().replace('.','$')); return; }
        if(o instanceof KmClass c) audit.map(c.getName().replace('.','$'));
        if(o instanceof KmAnnotation c) audit.map(c.getClassName().replace('.','$'));
        if(o instanceof KmAnnotationArgument.KClassValue c) audit.map(c.getClassName().replace('.','$'));
        if(o instanceof KmAnnotationArgument.ArrayKClassValue c) audit.map(c.getClassName().replace('.','$'));
        if(o instanceof KmAnnotationArgument.EnumValue c) audit.map(c.getEnumClassName().replace('.','$'));
        if(o instanceof JvmMethodSignature s){audit.mapMethodDesc(s.getDescriptor());return;}
        if(o instanceof JvmFieldSignature s){audit.mapDesc(s.getDescriptor());return;}
        if(o instanceof Iterable<?> xs){for(Object x:xs)auditMetadata(x,audit,seen);return;}
        if(o instanceof Map<?,?> xs){for(Object x:xs.values())auditMetadata(x,audit,seen);return;}
        if(!o.getClass().getName().startsWith("kotlin.metadata."))return;
        for(Method m:o.getClass().getMethods()) if(m.getName().startsWith("get") && !m.getName().equals("getClass") && m.getParameterCount()==0) auditMetadata(m.invoke(o),audit,seen);
    }
    public static void main(String[] args)throws Exception {
        if(args[0].equals("isolate"))isolate(Path.of(args[1]),Path.of(args[2]));
        else if(args[0].equals("extract"))extractPrivateEngine(Path.of(args[1]),Path.of(args[2]));
        else if(args[0].equals("verify"))verifyClosure(Arrays.stream(args).skip(2).map(File::new).toList(),Path.of(args[1]));
        else throw new IllegalArgumentException("isolate INPUT OUTPUT | verify REPORT ARTIFACT...");
    }
}
