import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Studio Run and CLI share this persistent, separate development identity.
val developmentKey = rootProject.file(".signing/debug.keystore")
if (!developmentKey.exists()) {
    developmentKey.parentFile.mkdirs()
    val keytool = File(System.getProperty("java.home"), "bin/keytool" + if (System.getProperty("os.name").startsWith("Windows")) ".exe" else "")
    val result = ProcessBuilder(keytool.absolutePath, "-genkeypair", "-keystore", developmentKey.absolutePath,
        "-storepass", "android", "-alias", "androiddebugkey", "-keypass", "android", "-keyalg", "RSA",
        "-keysize", "2048", "-validity", "10000", "-dname", "CN=DiscgolfDrizzle Development").redirectErrorStream(true).start()
    val output = result.inputStream.bufferedReader().readText()
    check(result.waitFor() == 0) { "Development key generation failed: $output" }
}
val localMet = Properties().apply {
    rootProject.file("met.local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
// Public project contact; forks can supply their own without editing source.
val contact = (providers.gradleProperty("metContact").orNull
    ?: localMet.getProperty("metContact", "cloudbreak.contact@gmail.com"))
    .replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "").replace("\r", "")

android {
    namespace = "dev.kalle.discgolfdrizzle"
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.kalle.discgolfdrizzle"
        minSdk = 28
        targetSdk = 36
        versionCode = 19
        versionName = "0.1.18"
        testInstrumentationRunner = "dev.kalle.discgolfdrizzle.PrototypeChecks"
        buildConfigField("String", "MET_CONTACT", "\"$contact\"")
    }
    buildTypes.getByName("release") { signingConfig = signingConfigs.getByName("debug"); isDebuggable = false }
    buildFeatures { compose = true; buildConfig = true }
    signingConfigs.getByName("debug") { storeFile = developmentKey }
    buildTypes {
        create("share") {
            initWith(getByName("debug"))
            matchingFallbacks += listOf("debug")
        }
    }
    // Studio/debug keeps mmap-friendly code; only the downloadable variant compresses it.
    packaging { dex { useLegacyPackaging = false } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
androidComponents {
    onVariants(selector().withBuildType("share")) { variant ->
        variant.packaging.dex.useLegacyPackaging.set(true)
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
