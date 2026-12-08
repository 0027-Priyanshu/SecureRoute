import org.gradle.api.GradleException

plugins {
    alias(libs.plugins.android.application)
}

val releaseApiUrlRaw = providers.gradleProperty("securerouteApiUrl")
    .orElse(providers.environmentVariable("SECUREROUTE_API_URL"))
    .orElse("https://api.secureroute.example/")
    .get()
    .trim()

val releaseApiUrl = if (releaseApiUrlRaw.endsWith("/")) releaseApiUrlRaw else "$releaseApiUrlRaw/"

if (!releaseApiUrl.startsWith("https://")) {
    throw GradleException("Release API_BASE_URL must use HTTPS (got: $releaseApiUrl)")
}

val debugApiUrlRaw = providers.gradleProperty("securerouteDebugApiUrl")
    .orElse(providers.environmentVariable("SECUREROUTE_DEBUG_API_URL"))
    .orElse("http://10.0.2.2:8080/")
    .get()
    .trim()

val debugApiUrl = if (debugApiUrlRaw.endsWith("/")) debugApiUrlRaw else "$debugApiUrlRaw/"

val keystorePath = providers.environmentVariable("ANDROID_KEYSTORE_PATH").orNull
val keystorePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
val keyAliasEnv = providers.environmentVariable("ANDROID_KEY_ALIAS").orNull
val keyPasswordEnv = providers.environmentVariable("ANDROID_KEY_PASSWORD").orNull
val hasReleaseSigning = !keystorePath.isNullOrBlank() &&
    !keystorePassword.isNullOrBlank() &&
    !keyAliasEnv.isNullOrBlank() &&
    !keyPasswordEnv.isNullOrBlank()

android {
    namespace = "com.example.secureroute"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.secureroute"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(keystorePath!!)
                storePassword = keystorePassword
                keyAlias = keyAliasEnv
                keyPassword = keyPasswordEnv
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL", "\"$debugApiUrl\"")
        }
        release {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            buildConfigField("String", "API_BASE_URL", "\"$releaseApiUrl\"")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.recyclerview)
    implementation(libs.swiperefreshlayout)
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)

    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}

dependencyLocking {
    lockAllConfigurations()
}
