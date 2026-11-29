plugins {
    id("com.android.application")
}

val gdxVersion = "1.14.2"
val natives: Configuration by configurations.creating

android {
    namespace = "com.happypuppy.zonecapture"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.happypuppy.zonecapture"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        getByName("main") {
            jniLibs.srcDirs("src/main/jniLibs")
        }
    }

    packaging {
        jniLibs {
            // Required for 16 KB page-size alignment on Android 15+/16+.
            useLegacyPackaging = false
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("com.badlogicgames.gdx:gdx:$gdxVersion")
    implementation("com.badlogicgames.gdx:gdx-backend-android:$gdxVersion")
    natives("com.badlogicgames.gdx:gdx-platform:$gdxVersion:natives-arm64-v8a")
    natives("com.badlogicgames.gdx:gdx-platform:$gdxVersion:natives-x86_64")

    testImplementation("junit:junit:4.13.2")
}

val copyAndroidNatives by tasks.registering {
    doLast {
        val jniDir = file("src/main/jniLibs")
        val arm64Dir = File(jniDir, "arm64-v8a").apply { mkdirs() }
        val x8664Dir = File(jniDir, "x86_64").apply { mkdirs() }

        natives.files.forEach { jar ->
            val outputDir = when {
                jar.name.contains("natives-arm64-v8a") -> arm64Dir
                jar.name.contains("natives-x86_64") -> x8664Dir
                else -> null
            }
            if (outputDir != null) {
                copy {
                    from(zipTree(jar))
                    into(outputDir)
                    include("*.so")
                }
            }
        }
    }
}

tasks.named("preBuild") {
    dependsOn(copyAndroidNatives)
}
