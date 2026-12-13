plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.kaushal.commandkeyboard"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.kaushal.commandkeyboard"
        minSdk = 26
        targetSdk = 34
        versionCode = 11
        versionName = "1.0.10"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Fixed debug key kept in the project, so sandbox-built and GitHub-built debug APKs update over each other.
        // Debug use only; never use this key for a Play Store release.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("debug") }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }
    sourceSets {
        // Room exported schemas are read by the Robolectric migration test (debug build only, a few KB).
        getByName("debug").assets.srcDirs("$projectDir/schemas")
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    lint {
        abortOnError = false
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.activity:activity-ktx:1.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.room:room-testing:2.6.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("org.json:json:20240303")
}

// Optional: run unit tests with a different JVM (used only when -PtestJavaExecutable=... is given).
tasks.withType<Test>().configureEach {
    (project.findProperty("testJavaExecutable") as String?)?.let { executable = it }
    maxHeapSize = "2g"
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

// Fails the build if the FINAL merged manifest (app + all libraries) requests INTERNET or storage
// permissions, or enables backup. Runs automatically after assembleDebug / assembleRelease.
val verifyMergedManifest by tasks.registering {
    doLast {
        val manifests = fileTree(layout.buildDirectory.dir("intermediates")) {
            include("**/merged_manifest/**/AndroidManifest.xml", "**/packaged_manifests/**/AndroidManifest.xml")
        }.files
        check(manifests.isNotEmpty()) { "No merged manifest found" }
        val forbidden = listOf(
            "android.permission.INTERNET", "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.WRITE_EXTERNAL_STORAGE", "android.permission.MANAGE_EXTERNAL_STORAGE",
            "android.permission.ACCESS_NETWORK_STATE"
        )
        manifests.forEach { f ->
            val xml = f.readText()
            forbidden.forEach { p -> check(!xml.contains("\"$p\"")) { "Forbidden permission $p in ${f.path}" } }
            check(xml.contains("android:allowBackup=\"false\"")) { "allowBackup must be false in ${f.path}" }
            val perms = Regex("uses-permission[^>]*android:name=\"([^\"]+)\"").findAll(xml).map { it.groupValues[1] }.toList()
            println("MERGED_MANIFEST_OK ${f.name} permissions=$perms")
        }
    }
}
afterEvaluate {
    tasks.findByName("assembleDebug")?.finalizedBy(verifyMergedManifest)
    tasks.findByName("assembleRelease")?.finalizedBy(verifyMergedManifest)
}
