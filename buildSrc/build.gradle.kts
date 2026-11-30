plugins {
    `java-gradle-plugin`
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.ow2.asm:asm:9.9")
    implementation("org.ow2.asm:asm-commons:9.9")
    implementation("org.ow2.asm:asm-tree:9.9")
    implementation("org.jetbrains.kotlin:kotlin-metadata-jvm:2.4.21")
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.4.21")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

gradlePlugin {
    plugins {
        create("materialColorIsolation") {
            id = "com.andaxin.material-color-isolation"
            implementationClass = "com.andaxin.build.MaterialColorAbiIsolationPlugin"
        }
    }
}

// The included Glasmio build consumes this same plugin, including its build-only dependencies.
tasks.jar {
    archiveFileName.set("buildSrc.jar")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
    from(configurations.runtimeClasspath.get().map { if (it.isDirectory) it else zipTree(it) })
    exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA", "module-info.class")
}
