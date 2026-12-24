import java.net.URI
import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

// Release signing is read from keystore.properties, which is never committed. See docs/RELEASE.md.
val signing = Properties().apply { rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }

android {
    namespace = "com.kopanathi.fitx"
    compileSdk = 36

    defaultConfig {
        // Google Play does not accept com.example names. docs/RELEASE.md explains how to change this safely.
        applicationId = providers.gradleProperty("fitx.applicationId").get()
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // The "Web client ID" from Firebase > Authentication > Google. Google sign-in stays hidden until it is set.
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${providers.gradleProperty("fitx.googleWebClientId").getOrElse("")}\"")
        buildConfigField("String", "CONTACT_NAME", "\"${providers.gradleProperty("fitx.contactName").getOrElse("").trim()}\"")
        buildConfigField("String", "CONTACT_EMAIL", "\"${providers.gradleProperty("fitx.contactEmail").getOrElse("").trim()}\"")
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }

    signingConfigs {
        // A shared test key, so every test build can be installed over the last one. It is not a secret and Google Play does not accept it.
        getByName("debug") { storeFile = file("debug.keystore"); storePassword = "android"; keyAlias = "androiddebugkey"; keyPassword = "android" }
        if (signing.containsKey("storeFile")) create("release") {
            storeFile = rootProject.file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug { buildConfigField("boolean", "FIREBASE_EMULATOR", providers.gradleProperty("fitx.firebaseEmulator").getOrElse("false")) }
        release {
            buildConfigField("boolean", "FIREBASE_EMULATOR", "false")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions { jvmTarget = "11" }
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES") }
    androidResources { noCompress += listOf("task") }
    testOptions { unitTests.isReturnDefaultValues = true }
    bundle { language { enableSplit = false } }
}

/** The on-device pose model. It is downloaded once, checked, and packed into the app, so the camera works offline. */
abstract class PoseModel : DefaultTask() {
    @get:Input abstract val url: Property<String>
    @get:OutputDirectory abstract val out: DirectoryProperty
    @TaskAction fun fetch() {
        val f = out.file("pose_landmarker_lite.task").get().asFile
        if (f.exists() && f.length() > 1_000_000) return
        f.parentFile.mkdirs()
        val bytes = URI(url.get()).toURL().openStream().use { it.readBytes() }
        check(bytes.size > 1_000_000) { "The pose model download is incomplete (${bytes.size} bytes)." }
        f.writeBytes(bytes)
        logger.lifecycle("Pose model: ${bytes.size} bytes, sha256 " + MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) })
    }
}
val poseModel = tasks.register<PoseModel>("downloadPoseModel") {
    url.set("https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task")
    out.set(layout.buildDirectory.dir("generated/poseModel"))
}
androidComponents { onVariants { v -> v.sources.assets?.addGeneratedSourceDirectory(poseModel, PoseModel::out) } }

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.animation)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.mediapipe.vision)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.credentials)
    implementation(libs.credentials.play)
    implementation(libs.google.id)
    implementation(libs.webkit)
    implementation(libs.work)
    implementation(libs.coroutines.play)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.espresso)
    androidTestImplementation(libs.compose.test)
    androidTestImplementation(libs.uiautomator)
    debugImplementation(libs.compose.test.manifest)
}
