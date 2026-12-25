import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Play upload key: read from keystore.properties at the repo root (never committed; template
// keystore.properties.example). Without that file the release build stays unsigned.
val keystoreProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}

// AdMob (D16): debug always uses Google's public test IDs; release uses admob.properties at the repo root
// (appId, bannerId — not secret, committed once the AdMob account exists) and falls back to the test IDs.
val admobTestAppId = "ca-app-pub-3940256099942544~3347511713"
val admobTestBannerId = "ca-app-pub-3940256099942544/9214589741" // anchored adaptive banner test unit
val admobProps = Properties().apply {
    rootProject.file("admob.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}

// Personal build version, separate from the store version. Raise it for every APK handed over: patch = fix,
// minor = feature. The version code follows from it (1.3.1 -> 10301), so newer APKs always install over older ones.
val personalVersion = "1.3.1"

android {
    namespace = "com.shortshunter.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.shortshunter.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        manifestPlaceholders["admobAppId"] = admobTestAppId
        buildConfigField("String", "ADMOB_BANNER_ID", "\"$admobTestBannerId\"")
    }

    signingConfigs {
        if (!keystoreProps.isEmpty) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            manifestPlaceholders["admobAppId"] = admobProps.getProperty("appId", admobTestAppId)
            buildConfigField("String", "ADMOB_BANNER_ID", "\"${admobProps.getProperty("bannerId", admobTestBannerId)}\"")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        // Personal build (sideloaded on the owner's phone, never published): adds src/personal, the assistant that
        // forwards SMS / KakaoTalk notifications to the owner's Gmail. Debug-signed, not debuggable. The store
        // builds (debug, release) do not include that source set, so P1 is unchanged for them.
        create("personal") {
            initWith(getByName("debug"))
            isDebuggable = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

androidComponents {
    onVariants(selector().withBuildType("personal")) { variant ->
        val (major, minor, patch) = personalVersion.split(".").map(String::toInt)
        variant.outputs.forEach {
            it.versionName.set(personalVersion)
            it.versionCode.set(major * 10_000 + minor * 100 + patch)
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.services.ads)
    implementation(libs.google.ump)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
