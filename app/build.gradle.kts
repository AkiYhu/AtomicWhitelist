import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun propOrEnv(propKey: String, envKey: String, legacyEnv: String? = null): String? =
    providers.gradleProperty(propKey).orNull?.takeIf { it.isNotBlank() }
        ?: localProps.getProperty(propKey)?.takeIf { it.isNotBlank() }
        ?: System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: legacyEnv?.let { System.getenv(it)?.takeIf { v -> v.isNotBlank() } }

val signingStorePath = propOrEnv("signing.storeFile", "SIGNING_STORE_FILE", "KEYSTORE")
val signingStoreFile = signingStorePath?.let { rootProject.file(it) }
val signingStorePassword = propOrEnv("signing.storePassword", "SIGNING_STORE_PASSWORD", "KS_PASS")
val signingKeyAlias = propOrEnv("signing.keyAlias", "SIGNING_KEY_ALIAS", "KEY_ALIAS")
val signingKeyPassword = propOrEnv("signing.keyPassword", "SIGNING_KEY_PASSWORD", "KS_PASS")

android {
    namespace = "io.github.akiyhu.atomicwhitelist"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.akiyhu.atomicwhitelist"
        minSdk = 29
        targetSdk = 35
        versionCode = 4
        versionName = "1.3"
    }

    signingConfigs {
        if (signingStoreFile != null && signingStoreFile.exists()
            && signingStorePassword != null && signingKeyAlias != null && signingKeyPassword != null
        ) {
            create("release") {
                storeFile = signingStoreFile
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
                ?: signingConfigs.getByName("debug")
        }
        debug {
            isMinifyEnabled = false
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    compileOnly("io.github.libxposed:api:102.0.0")
    implementation("io.github.libxposed:service:102.0.0")

    // Runtime dex search: resolves obfuscated host whitelist symbols.
    implementation("org.luckypray:dexkit:2.3.1")

    implementation(platform("androidx.compose:compose-bom:2026.02.01"))
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.3")
}
