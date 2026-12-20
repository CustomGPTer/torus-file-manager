// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
import java.util.Properties

plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "uk.jj.torusfilemanager"
    compileSdk = 35
    defaultConfig { applicationId = "uk.jj.torusfilemanager"; minSdk = 30; targetSdk = 35; versionCode = 17; versionName = "1.0.16"; testInstrumentationRunner = "uk.jj.torusfilemanager.ReleaseInstrumentation" }
    signingConfigs {
        create("release") {
            val f = rootProject.file("signing.properties")
            if (f.exists()) {
                val p = Properties().apply { f.inputStream().use { load(it) } }
                storeFile = rootProject.file(p.getProperty("storeFile")); storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias"); keyPassword = p.getProperty("keyPassword")
            }
            enableV2Signing = true
            enableV3Signing = true
        }
    }
    buildTypes { release { if (rootProject.file("signing.properties").exists()) signingConfig = signingConfigs.getByName("release"); isMinifyEnabled = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources.excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE", "META-INF/NOTICE", "META-INF/LICENSE.txt", "META-INF/NOTICE.txt") }
}
dependencies {
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")
    implementation("net.lingala.zip4j:zip4j:2.11.5")
    implementation("com.github.junrar:junrar:7.5.5")
    implementation("org.slf4j:slf4j-nop:1.7.36")
    implementation("com.nulab-inc:zxcvbn:1.9.0")
    testImplementation("org.bouncycastle:bcprov-jdk18on:1.82")
    testImplementation("junit:junit:4.13.2")
}
