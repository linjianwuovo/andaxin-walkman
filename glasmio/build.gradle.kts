import com.android.build.api.dsl.LibraryExtension

buildscript {
    dependencies {
        classpath(files("../buildSrc/build/libs/buildSrc.jar"))
    }
}

plugins {
    id("com.android.library") version "9.4.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}

allprojects {
    group = providers.gradleProperty("GROUP").get()
    version = providers.gradleProperty("VERSION_NAME").get()
}

subprojects {
    apply(plugin = "com.andaxin.material-color-isolation")
    plugins.withId("com.android.library") {
        configure<LibraryExtension> {
            compileSdk {
                version = release(37) {
                    minorApiLevel = 2
                }
            }
            defaultConfig { minSdk = 31 }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_21
                targetCompatibility = JavaVersion.VERSION_21
            }
            buildFeatures { compose = true }
        }
    }
}
