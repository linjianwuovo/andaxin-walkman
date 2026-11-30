package com.andaxin.build;

import org.gradle.api.*;
import org.gradle.api.artifacts.*;
import org.gradle.api.artifacts.type.ArtifactTypeDefinition;
import org.gradle.api.attributes.Attribute;
import org.gradle.api.attributes.Usage;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

public final class MaterialColorAbiIsolationPlugin implements Plugin<Project> {
    private static final Attribute<String> ISOLATION = Attribute.of("com.andaxin.material-color-abi", String.class);

    @Override public void apply(Project project) {
        project.getPluginManager().withPlugin("com.android.application", ignored -> configure(project));
        project.getPluginManager().withPlugin("com.android.library", ignored -> configure(project));
    }

    private void configure(Project project) {
        project.getDependencies().getAttributesSchema().attribute(ISOLATION);
        project.getDependencies().getArtifactTypes().maybeCreate("aar").getAttributes().attribute(ISOLATION, "original");
        project.getDependencies().getArtifactTypes().maybeCreate("jar").getAttributes().attribute(ISOLATION, "isolated-v1");
        // Relocate complete AARs before AGP extraction; ordinary JARs need no relocation.
        project.getDependencies().registerTransform(MaterialColorArtifactTransform.class, spec -> {
            spec.getFrom().attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "aar").attribute(ISOLATION, "original");
            spec.getTo().attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "aar").attribute(ISOLATION, "isolated-v1");
        });
        project.getDependencies().registerTransform(MaterialColorArtifactTransform.PrivateEngineJar.class, spec -> {
            spec.getFrom().attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "aar").attribute(ISOLATION, "isolated-v1");
            spec.getTo().attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "andaxin-private-mcu6-jar").attribute(ISOLATION, "isolated-v1");
        });
        Configuration privateEngine = project.getConfigurations().create("materialColorPrivate6", c -> {
            c.setCanBeConsumed(false);
            c.setCanBeResolved(true);
            c.setTransitive(false);
            c.getAttributes().attribute(Usage.USAGE_ATTRIBUTE, project.getObjects().named(Usage.class, Usage.JAVA_RUNTIME)).attribute(ISOLATION, "isolated-v1")
                .attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "andaxin-private-mcu6-jar");
        });
        project.getDependencies().add(privateEngine.getName(), "com.materialkolor:material-color-utilities-android:6.0.0");
        project.getConfigurations().configureEach(c -> {
            if (c.getName().equals(privateEngine.getName())) return;
            c.getAttributes().attribute(ISOLATION, "isolated-v1");
            c.getResolutionStrategy().eachDependency(d -> {
                if (d.getRequested().getGroup().equals("com.materialkolor") &&
                    (d.getRequested().getName().equals("material-color-utilities") ||
                     d.getRequested().getName().equals("material-color-utilities-android"))) {
                    d.useVersion("5.0.1");
                    d.because("Canonical MCU5 serves COUI/MaterialKolor; the original MCU6 ABI is supplied under a private namespace");
                }
            });
        });
        for (String id : List.of("com.android.application", "com.android.library")) {
            project.getPlugins().withId(id, p -> {
                if (project.getRootProject().findProject(":app") != null)
                    project.getDependencies().add("implementation", project.files(privateEngine));
            });
        }
        project.getTasks().register("verifyMaterialColorIsolation", task -> task.doLast(t -> verify(project, privateEngine)));
    }

    private static void verify(Project p, Configuration privateEngine) {
        try {
            Configuration runtime = p.getConfigurations().findByName("stableReleaseRuntimeClasspath");
            if (runtime == null) runtime = p.getConfigurations().findByName("releaseRuntimeClasspath");
            if (runtime == null) throw new GradleException("Android release runtime configuration absent in " + p.getPath());
            Set<File> files = new LinkedHashSet<>(privateEngine.getFiles());
            Path report = p.getLayout().getBuildDirectory().dir("reports/material-color-isolation").get().getAsFile().toPath();
            Files.createDirectories(report);
            List<String> components = new ArrayList<>();
            List<String> configurations = new ArrayList<>();
            for (String name : List.of("stableReleaseRuntimeClasspath", "stableReleaseCompileClasspath", "stableDebugRuntimeClasspath", "stableDebugCompileClasspath", "releaseRuntimeClasspath", "releaseCompileClasspath", "debugRuntimeClasspath", "debugCompileClasspath")) {
                Configuration c = p.getConfigurations().findByName(name);
                if (c == null) continue;
                Set<File> selected = c.getIncoming().artifactView(v -> {
                    v.componentFilter(id -> id instanceof org.gradle.api.artifacts.component.ModuleComponentIdentifier);
                    v.getAttributes().attribute(ISOLATION, "isolated-v1");
                }).getFiles().getFiles();
                files.addAll(selected);
                Set<File> graphFiles = new LinkedHashSet<>(privateEngine.getFiles());
                graphFiles.addAll(selected);
                if (name.endsWith("CompileClasspath")) {
                    Configuration implementationRuntime = p.getConfigurations().getByName(name.replace("CompileClasspath", "RuntimeClasspath"));
                    Set<org.gradle.api.artifacts.component.ComponentIdentifier> compileComponents =
                        c.getIncoming().getResolutionResult().getAllComponents().stream()
                            .map(org.gradle.api.artifacts.result.ResolvedComponentResult::getId)
                            .collect(java.util.stream.Collectors.toSet());
                    List<String> implementations = new ArrayList<>();
                    var runtimeArtifacts = implementationRuntime.getIncoming().artifactView(v -> {
                        v.componentFilter(id -> id instanceof org.gradle.api.artifacts.component.ModuleComponentIdentifier);
                        v.getAttributes().attribute(ISOLATION, "isolated-v1");
                    }).getArtifacts().getArtifacts();
                    for (var a : runtimeArtifacts) {
                        var id = a.getId().getComponentIdentifier();
                        if (id instanceof org.gradle.api.artifacts.component.ModuleComponentIdentifier m
                                && m.getGroup().equals("com.materialkolor") && m.getModule().startsWith("material-color-utilities")
                                && m.getVersion().equals("5.0.1") && !compileComponents.contains(id)) {
                            graphFiles.add(a.getFile());
                            implementations.add(id.getDisplayName() + " " + a.getFile().getAbsolutePath());
                        }
                    }
                    Files.write(report.resolve(name + "-runtime-implementations.txt"), implementations);
                }
                MaterialColorArtifactTransform.verifyClosure(graphFiles, report.resolve(name));
                configurations.add(name + " isolation=" + c.getAttributes().getAttribute(ISOLATION));
                c.getIncoming().getResolutionResult().getAllComponents().forEach(id -> components.add(name + " " + id.getId().getDisplayName()));
                Files.write(report.resolve(name + "-artifacts.txt"), selected.stream().map(File::getAbsolutePath).sorted().toList());
            }
            Files.write(report.resolve("configurations.txt"), configurations);
            Collections.sort(components);
            Files.write(report.resolve("components.txt"), components);
            p.getLogger().lifecycle("Material color isolation verified in {}: {} artifacts; report {}", p.getPath(), files.size(), report);
        } catch (Exception e) { throw new GradleException("Material color ABI closure verification failed: " + e.getMessage(), e); }
    }
}
