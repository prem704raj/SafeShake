import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val uploadStore = providers.environmentVariable("SAFESHAKE_UPLOAD_STORE").orNull
val uploadAlias = providers.environmentVariable("SAFESHAKE_UPLOAD_ALIAS").orNull
val uploadStorePassword = providers.environmentVariable("SAFESHAKE_UPLOAD_STORE_PASSWORD").orNull
val uploadKeyPassword = providers.environmentVariable("SAFESHAKE_UPLOAD_KEY_PASSWORD").orNull
val signingValues = listOf(uploadStore, uploadAlias, uploadStorePassword, uploadKeyPassword)
require(signingValues.all { it.isNullOrBlank() } || signingValues.all { !it.isNullOrBlank() }) {
    "Set all four SAFESHAKE_UPLOAD_* signing environment variables, or leave all unset for unsigned builds."
}
val hasUploadSigning = signingValues.all { !it.isNullOrBlank() }
val publisherName = providers.gradleProperty("safeShakePublisher").getOrElse("")
val supportEmail = providers.gradleProperty("safeShakeSupportEmail").getOrElse("")
val privacyUrl = providers.gradleProperty("safeShakePrivacyUrl").getOrElse("")
fun configString(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\""

android {
    namespace = "com.premraj.safeshake"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.premraj.safeshake"
        minSdk = 26
        targetSdk = 36
        versionCode = 6
        versionName = "0.6.0"
        buildConfigField("String", "PUBLISHER_NAME", configString(publisherName))
        buildConfigField("String", "SUPPORT_EMAIL", configString(supportEmail))
        buildConfigField("String", "PRIVACY_URL", configString(privacyUrl))

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasUploadSigning) create("upload") {
            storeFile = rootProject.file(uploadStore!!)
            storePassword = uploadStorePassword
            keyAlias = uploadAlias
            keyPassword = uploadKeyPassword
        }
    }
    buildTypes {
        release {
            if (hasUploadSigning) signingConfig = signingConfigs.getByName("upload")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    lint {
        checkReleaseBuilds = true
        abortOnError = true
    }
}

tasks.register("verifyPlayRelease") {
    group = "verification"
    description = "Require publisher/privacy details and upload signing before producing a Play upload."
    doLast {
        check(hasUploadSigning) { "Upload signing is missing. See play-store/RELEASE_CHECKLIST.md; unsigned artifacts are local verification only." }
        check(rootProject.file(uploadStore!!).isFile) { "Configured upload keystore does not exist." }
        check(publisherName.isNotBlank()) { "Set safeShakePublisher in local Gradle properties." }
        check(supportEmail.matches(Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))) { "Set a real safeShakeSupportEmail." }
        val privacy = runCatching { URI(privacyUrl) }.getOrNull()
        check(privacy?.scheme == "https" && !privacy.host.isNullOrBlank() && privacy.userInfo == null) { "Set a public HTTPS safeShakePrivacyUrl." }
        check(!rootProject.file("app/src/main/assets/privacy_policy.txt").readText().contains("Development policy text")) {
            "The bundled privacy policy is still a development draft. Finalize its publisher/operator retention details before Play upload."
        }
        logger.lifecycle("Release configuration verified. Complete the device, backend and Play declaration gates before upload.")
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation("androidx.work:work-testing:2.9.1")
}
