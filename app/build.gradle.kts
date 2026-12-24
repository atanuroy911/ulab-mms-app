import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.apollo)
}

// Where the released app is signed from; see README. Without it a release build is unsigned.
val signing = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "bd.edu.ulab.mms"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "bd.edu.ulab.mms"
        minSdk = 26
        targetSdk = 37
        // The server can refuse builds that are too old: minimumBuild in lib/graphql/resolvers.ts.
        versionCode = 4
        versionName = "1.2.1"
        buildConfigField("String", "SERVER", "\"https://mms.ulab.edu.bd\"")
        // The newest release's file, as the website links it.
        buildConfigField("String", "APK", "\"https://github.com/atanuroy911/ulab-mms-app/releases/latest/download/ulab-mms.apk\"")
    }

    signingConfigs {
        if (signing.containsKey("storeFile")) create("release") {
            storeFile = rootProject.file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug {
            // Installs beside the real app, and can be pointed at a test server.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        // The release exactly as shrunk, but for a test server on this computer (see README).
        create("rehearsal") {
            initWith(getByName("release"))
            applicationIdSuffix = ".rehearsal"
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("String", "SERVER", "\"http://localhost:3002\"")
            buildConfigField("String", "APK", "\"http://localhost:3003/ulab-mms.apk\"")
        }
    }

    sourceSets.getByName("rehearsal").res.directories.add("src/debug/res")

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

apollo {
    service("mms") {
        packageName.set("bd.edu.ulab.mms.graphql")
        mapScalarToKotlinString("DateTime")
        mapScalarToKotlinString("Day")
    }
}

dependencies {
    implementation(libs.apollo.runtime)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.icons)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.core.ktx)
    implementation(libs.coroutines.android)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.zxing.core)
    implementation(libs.browser)
    implementation(libs.work)
    testImplementation(libs.junit)
}
