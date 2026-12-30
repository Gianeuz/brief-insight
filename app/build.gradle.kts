// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val packageName = "com.kakao.taxi"
val rustEnabled = providers.gradleProperty("rustCore").orNull == "true"
val rustTests = providers.gradleProperty("testRust").orNull == "true"

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
    }
}

android {
    namespace = packageName
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt())
    }

    defaultConfig {
        buildConfigField("boolean", "USE_RUST", (rustEnabled || rustTests).toString())
        applicationId = "com.kakao.taxi"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        // Keep the version code increasing for Android updates.
        versionCode = 77
        versionName = "1.3.10"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    signingConfigs {
        create("sign")
    }
    buildTypes {
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
        }
        create("personal") {
            // Keep the existing local certificate for in-place upgrades.
            isDebuggable = false
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("sign")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    @Suppress("UnstableApiUsage")
    androidResources {
        localeFilters.add("en")
    }
}

dependencies {
    implementation("com.google.code.gson:gson:2.11.0")
    testImplementation("junit:junit:4.13.2")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.material.icons.core)
    implementation(libs.material.icons.extended)

    // Feature Dependencies
    implementation(libs.koin.android)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.datastore.preferences)

    // Health Connect — reads steps, sleep, HR from Samsung Health / Google Fit etc.
    implementation(libs.health.connect.client)

    // Glass effects for widget previews
    implementation(libs.kyant.backdrop)
}

apply(from = rootProject.file("signing.gradle"))

// Keep Cargo optional for Android-only builds. Cargo handles incremental compilation.
val core = rootProject.file("rust-core")
fun Exec.cargoBuild(vararg extra: String) {
    val home = System.getenv("CARGO_HOME") ?: "${System.getProperty("user.home")}/.cargo"
    val cargo = File(home, if (System.getProperty("os.name").startsWith("Windows")) "bin/cargo.exe" else "bin/cargo")
    workingDir(core)
    executable = if (cargo.isFile) cargo.absolutePath else "cargo"
    args("build", "--locked", "--release", "--target-dir", core.resolve("target"), *extra)
}

if (rustEnabled) {
    val ndk = androidComponents.sdkComponents.sdkDirectory.get().asFile.resolve("ndk/28.2.13676358")
    val host = when {
        System.getProperty("os.name").startsWith("Mac") -> "darwin-x86_64"
        System.getProperty("os.name").startsWith("Windows") -> "windows-x86_64"
        else -> "linux-x86_64"
    }
    val bin = ndk.resolve("toolchains/llvm/prebuilt/$host/bin")
    val api = android.defaultConfig.minSdk
    val generated = layout.buildDirectory.dir("generated/rustJni")
    val targets = mapOf(
        "arm64-v8a" to "aarch64-linux-android",
        "armeabi-v7a" to "armv7-linux-androideabi",
        "x86_64" to "x86_64-linux-android",
        "x86" to "i686-linux-android"
    )
    val packageRust = tasks.register<Sync>("packageRust") {
        into(generated)
    }
    for ((abi, target) in targets) {
        val triple = target.replace("armv7-", "armv7a-")
        val suffix = if (host.startsWith("windows")) ".cmd" else ""
        val linker = bin.resolve("$triple$api-clang$suffix")
        val compile = tasks.register<Exec>("cargoBuild_$abi") {
            environment("CARGO_TARGET_${target.uppercase().replace('-', '_')}_LINKER", linker)
            cargoBuild("--target", target)
        }
        packageRust.configure {
            dependsOn(compile)
            from(core.resolve("target/$target/release/libbrief_core.so")) { into(abi) }
        }
    }
    android.sourceSets["main"].jniLibs.srcDir(generated)
    tasks.named("preBuild") { dependsOn(packageRust) }
}

if (rustTests) {
    val hostBuild = tasks.register<Exec>("cargoHostBuild") { cargoBuild() }
    tasks.withType<Test>().configureEach {
        dependsOn(hostBuild)
        systemProperty("java.library.path", core.resolve("target/release").absolutePath)
        systemProperty("brief.testNative", "true")
        testLogging.showStandardStreams = true
    }
}
