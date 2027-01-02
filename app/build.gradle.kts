import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val privateConfig = Properties().apply {
    val config = rootProject.file("prism-private.properties")
    if (config.isFile) config.inputStream().use { load(it) }
}
fun localValue(name: String): String =
    providers.environmentVariable(name).orNull ?: privateConfig.getProperty(name, "")
val signingKeys = listOf("PRISM_STORE_FILE", "PRISM_STORE_PASSWORD", "PRISM_KEY_ALIAS", "PRISM_KEY_PASSWORD")
val useReleaseKey = signingKeys.all { localValue(it).isNotBlank() }
require(useReleaseKey || signingKeys.none { localValue(it).isNotBlank() }) { "Incomplete release signing configuration" }

android {
    namespace = "com.prism.player"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.prism.player"
        minSdk = 26
        targetSdk = 36
        versionCode = 144
        versionName = "0.15.126"
        for (name in listOf("FEINIU_SIGN_SECRET", "FEINIU_API_KEY")) {
            val value = localValue(name)
            require(value.matches(Regex("[A-Za-z0-9_+/=.:-]*"))) { "Invalid characters in $name" }
            buildConfigField("String", name, "\"$value\"")
        }

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    if (useReleaseKey) {
        signingConfigs.create("distribution") {
            storeFile = rootProject.file(localValue("PRISM_STORE_FILE"))
            storePassword = localValue("PRISM_STORE_PASSWORD")
            keyAlias = localValue("PRISM_KEY_ALIAS")
            keyPassword = localValue("PRISM_KEY_PASSWORD")
        }
    }
    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            signingConfig = when {
                useReleaseKey -> signingConfigs.getByName("distribution")
                localValue("PRISM_LOCAL_TEST_SIGNING") == "true" -> signingConfigs.getByName("debug")
                else -> null
            }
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
        jniLibs {
            // libmpv-1.0.0 (1.37MB, NDK r563880c) and ass-kt-0.5.1 (1.25MB, NDK r530567d) both ship libc++_shared.so;
            // AGP merges all ABIs before abiFilters trims to arm64-v8a, so match with glob.
            pickFirsts += "**/libc++_shared.so"
        }
        resources {
            excludes += "META-INF/INDEX.LIST"
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/*.kotlin_module"
        }
    }
}

dependencies {
    testImplementation(libs.junit)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.kyant.backdrop)
    implementation(libs.jdtech.libmpv)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.common)
    implementation(libs.media3.ui)
    implementation(libs.media3.effect)
    implementation(libs.ass.media)
    implementation(libs.jellyfin.media3.ffmpeg)

    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil.compose)
    implementation(libs.coil.svg)
}

