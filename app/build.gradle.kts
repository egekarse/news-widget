import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

// Play bundles pass their own -PversionCode so their numbers never depend on another workflow's run count.
val buildNumber = providers.gradleProperty("versionCode").orNull?.toIntOrNull()
    ?: System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

// A public deployment identifier, never a mailbox or credentials.
val defaultFeedbackDeployment = "AKfycbxAINPIms-AP09ps142O8kErqFDEZ4nW6tmFoiyhm7RT9WrCd8xZoYpRWDh371WiG4L"
// An unset GitHub Actions variable comes through as an empty string.
// -PfeedbackDeployment= explicitly disables delivery for local tests.
val feedbackDeployment = providers.gradleProperty("feedbackDeployment")
    .orElse(providers.environmentVariable("KESIT_FEEDBACK_DEPLOYMENT").map { it.ifBlank { defaultFeedbackDeployment } })
    .getOrElse(defaultFeedbackDeployment)
require(feedbackDeployment.isEmpty() || feedbackDeployment.matches(Regex("[A-Za-z0-9_-]{32,180}")))

// Leave sharing on the original URL until both Hosting and the public store listing are live.
val articleHost = providers.gradleProperty("articleHost")
    .orElse(providers.environmentVariable("KESIT_ARTICLE_HOST")).getOrElse("").ifEmpty { "gozet.web.app" }
require(articleHost.isEmpty() || articleHost.matches(Regex("""[a-z0-9][a-z0-9-]{1,28}[a-z0-9]\.web\.app""")))

// The launch edition ships without advertising, consent or subscription SDKs. gozetAds=true is Gözet's ads edition:
// feed ads and consent, no subscription or Billing. kesitMonetized=true is the older store edition with both.
val monetized = providers.gradleProperty("kesitMonetized").orNull == "true"
val adsOnly = !monetized && providers.gradleProperty("gozetAds").orNull == "true"
val hasAds = monetized || adsOnly
val sampleAppId = "ca-app-pub-3940256099942544~3347511713"
val sampleNativeId = "ca-app-pub-3940256099942544/2247696110"
// Google's test units in every build. Real units only with gozetRealAds=true and both IDs (Play bundle workflow).
fun prop(name: String) = providers.gradleProperty(name).orNull?.trim()?.ifEmpty { null }
val realAds = prop("gozetRealAds") == "true"
val playAppId = if (realAds) prop("admobAppId") ?: "" else sampleAppId
val playNativeId = if (realAds) prop("admobNativeUnitId") ?: "" else sampleNativeId
require(playAppId.matches(Regex("ca-app-pub-[0-9]{16}~[0-9]{10}")) &&
    playNativeId.matches(Regex("ca-app-pub-[0-9]{16}/[0-9]{10}")) &&
    playAppId.substringBefore('~') == playNativeId.substringBefore('/')) {
    "Provide a matching AdMob app and native unit pair for Play."
}
// A Play bundle (versionCode given) with ads must carry real units: test ads never go to the store.
require(!(hasAds && prop("versionCode") != null && !realAds)) {
    "This Play bundle has ads but the real-ads switch is off. Set gozetRealAds and the AdMob IDs, or build without gozetAds."
}

android {
    namespace = "com.ege.newswidget"
    // The Play bundle workflow passes the runner's NDK so native libraries can be stripped and their symbols kept.
    providers.gradleProperty("ndkVersion").orNull?.let { ndkVersion = it }
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ege.newswidget"
        minSdk = 26
        targetSdk = 36
        versionCode = buildNumber
        versionName = "1.$buildNumber"
        buildConfigField("String", "FEEDBACK_DEPLOYMENT", "\"$feedbackDeployment\"")
        buildConfigField("String", "ARTICLE_HOST", "\"$articleHost\"")
        manifestPlaceholders["articleLinksEnabled"] = articleHost.isNotEmpty()
        manifestPlaceholders["articleHost"] = articleHost.ifEmpty { "pulse-9353c.firebaseapp.com" }
        if (hasAds) manifestPlaceholders["admobAppId"] = sampleAppId
        if (hasAds) buildConfigField("String", "ADMOB_NATIVE_UNIT", "\"$sampleNativeId\"")
        // Phones (arm64) and the test emulator only, to keep the voice engine's native code small.
        if (!providers.gradleProperty("githubApks").isPresent) ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    // GitHub produces separate installable APKs. Play already splits bundles by ABI.
    if (providers.gradleProperty("githubApks").isPresent) {
        splits.abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
    }

    // A fixed key, so each new build installs over the old one.
    // CI writes it from the SIGNING_KEYSTORE_B64 secret; it is never committed.
    signingConfigs {
        getByName("debug") {
            val ks = file("signing.keystore")
            if (ks.exists()) storeFile = ks
        }
        // Play upload key. The Play bundle workflow writes it from secrets; without it the AAB stays unsigned.
        create("upload") {
            val ks = file("upload.keystore")
            if (ks.exists()) {
                storeFile = ks
                storePassword = System.getenv("UPLOAD_STORE_PASSWORD")
                keyAlias = System.getenv("UPLOAD_KEY_ALIAS")
                keyPassword = System.getenv("UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            if (file("upload.keystore").exists()) signingConfig = signingConfigs.getByName("upload")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Play uses these to read native crash reports. Libraries shipped already stripped add nothing.
            ndk { debugSymbolLevel = "SYMBOL_TABLE" }
        }
        // GitHub has release-mode rendering but keeps the updater.
        create("github") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            matchingFallbacks += "release"
        }
        getByName("release") {
            if (hasAds) manifestPlaceholders["admobAppId"] = playAppId
            if (hasAds) buildConfigField("String", "ADMOB_NATIVE_UNIT", "\"$playNativeId\"")
        }
    }
    sourceSets.getByName("main").java.srcDirs(*when {
        monetized -> arrayOf("src/monetized/java", "src/ads/java")
        adsOnly -> arrayOf("src/adsonly/java", "src/ads/java")
        else -> arrayOf("src/free/java")
    })
    sourceSets.getByName("github") {
        java.srcDir("src/debug/java")
        manifest.srcFile("src/debug/AndroidManifest.xml")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    sourceSets.getByName("main").assets.srcDir(rootProject.file("docs/legal"))
    if (!hasAds) androidResources.ignoreAssetsPatterns += listOf("consent-personalised-ads.md", "acik-riza-kisisellestirilmis-reklam.md")
    if (!monetized) androidResources.ignoreAssetsPatterns += listOf("subscription-terms.md", "abonelik-kosullari.md")
}

androidComponents.onVariants { variant ->
    if (hasAds) variant.sources.manifests.addStaticManifestFile("src/monetized/AndroidManifest.xml")
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    constraints {
        implementation("com.google.android.gms:play-services-base:18.5.0") {
            because("Keep Firebase and sign-in on the same Play services base as build 142 after ML Kit removal")
        }
    }
    testImplementation("junit:junit:4.13.2")
    testImplementation("net.sf.kxml:kxml2:2.3.0")
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.datastore:datastore-preferences:1.1.2")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("io.coil-kt:coil-compose:2.7.0")
    // Sign-in and sync: Firebase Auth with Google, settings kept in Firestore. No analytics.
    implementation(platform("com.google.firebase:firebase-bom:33.16.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-ai")
    implementation("com.google.firebase:firebase-appcheck-playintegrity")
    debugImplementation("com.google.firebase:firebase-appcheck-debug")
    "githubImplementation"("com.google.firebase:firebase-appcheck-debug")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")
    if (hasAds) {
        implementation("com.google.android.gms:play-services-ads:25.5.0")
        implementation("com.google.android.ump:user-messaging-platform:4.0.0")
    }
    if (monetized) implementation("com.android.billingclient:billing-ktx:8.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")
    implementation("androidx.credentials:credentials:1.3.0")
    // Google Play in-app updates, only in the store build. The GitHub build keeps its own updater.
    releaseImplementation("com.google.android.play:app-update-ktx:2.1.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
}
