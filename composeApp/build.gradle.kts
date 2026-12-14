import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Base64
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.jetbrainsCompose)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.google.services)
    alias(libs.plugins.kotlinSerialization)
}

// Load local.properties
val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { load(it) }
    }
}

// Firebase configuration
val firebaseApiKey = localProperties.getProperty("firebase.apiKey") ?: ""
val firebaseAuthDomain = localProperties.getProperty("firebase.authDomain") ?: ""
val firebaseProjectId = localProperties.getProperty("firebase.projectId") ?: ""
val firebaseStorageBucket = localProperties.getProperty("firebase.storageBucket") ?: ""
val firebaseGcmSenderId = localProperties.getProperty("firebase.gcmSenderId") ?: ""
val firebaseApplicationId = localProperties.getProperty("firebase.applicationId") ?: ""

// Google sign-in: web OAuth client ("serverId") of the Firebase project the Android build talks to.
// Public values. Prod is also the default in Initializer (iOS, web).
val prodGoogleServerClientId = "869765129540-5pmuegm08d0e77b2idbqqpfkjf7ghpuk.apps.googleusercontent.com"
val devGoogleServerClientId = "383298487304-9gmikqb19sv3t1irf2587nig17h010rd.apps.googleusercontent.com"
val debugUsesDevProject = file("src/debug/google-services.json").exists()

// Android signing configuration
val signingStoreFile = localProperties.getProperty("signing.storeFile") ?: ""
val signingStorePassword = localProperties.getProperty("signing.storePassword") ?: ""
val signingKeyAlias = localProperties.getProperty("signing.keyAlias") ?: ""
val signingKeyPassword = localProperties.getProperty("signing.keyPassword") ?: ""

// Version from environment (for CI) or default
val versionNameFromEnv = System.getenv("VERSION_NAME") ?: "0.1.0"
val versionCodeFromEnv = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 100

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexplicit-backing-fields")
    }

    js(IR) {
        browser {
            commonWebpackConfig {
                outputFileName = "composeApp.js"
            }
        }
        binaries.executable()
        compilations.all {
            compileTaskProvider.configure {
                compilerOptions.freeCompilerArgs.add("-Xir-property-lazy-initialization")
            }
        }
    }
    
    androidTarget {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
    
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }
    
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("mobile") {
                withAndroidTarget()
                withIos()
            }
        }
    }

    sourceSets {
        val mobileMain by getting {
            dependencies {
                implementation(libs.kmpauth.firebase)
                implementation(libs.kmpauth.google)
                implementation(libs.kmpauth.uihelper)
            }
        }

        all {
            languageSettings.optIn("kotlin.js.ExperimentalJsExport")
        }
        
        androidMain.dependencies {
            implementation(libs.ui.tooling.preview)
            implementation(libs.androidx.activity.compose)

            implementation(project.dependencies.platform(libs.firebase.bom))
            implementation(libs.kmp.zip)
        }
        
        iosMain.dependencies {
            implementation(libs.kmp.zip)
        }
        
        jsMain.dependencies {
            implementation(npm("jszip", "3.10.1"))
            implementation(npm("@js-joda/timezone", "2.3.0"))
        }
        
        commonMain.dependencies {
            implementation(projects.shared)

            implementation(libs.runtime)
            implementation(libs.foundation)
            implementation(libs.material)
            implementation(libs.material.icons.extended)
            implementation(libs.ui)
            implementation(libs.components.resources)
            implementation(libs.ui.tooling.preview)
            implementation(libs.material3)

            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.gitlive.firebase.auth)
            implementation(libs.gitlive.firebase.firestore)
            implementation(libs.navigation.compose)

            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)

            api(libs.logging)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.html)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.multiplatform.settings.no.arg)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

// macOS Finder drops .DS_Store into the klib cache at any time, corrupting IC.
// Delete at configuration time so they're gone before the compiler reads the cache.
fileTree(layout.buildDirectory).matching { include("**/.DS_Store") }.forEach { it.delete() }

android {
    namespace = "org.gmautostop.hitchlogmp"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    sourceSets["main"].manifest.srcFile("src/androidMain/AndroidManifest.xml")
    sourceSets["main"].res.srcDirs("src/androidMain/res")

    defaultConfig {
        applicationId = "org.gmautostop.hitchlogmp"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = versionCodeFromEnv
        versionName = versionNameFromEnv
        
        // Pass Firebase config to BuildConfig
        buildConfigField("String", "FIREBASE_API_KEY", "\"$firebaseApiKey\"")
        buildConfigField("String", "FIREBASE_AUTH_DOMAIN", "\"$firebaseAuthDomain\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"$firebaseProjectId\"")
        buildConfigField("String", "FIREBASE_STORAGE_BUCKET", "\"$firebaseStorageBucket\"")
        buildConfigField("String", "FIREBASE_GCM_SENDER_ID", "\"$firebaseGcmSenderId\"")
        buildConfigField("String", "FIREBASE_APPLICATION_ID", "\"$firebaseApplicationId\"")
    }
    
    // Signing configuration
    signingConfigs {
        create("release") {
            storeFile = if (signingStoreFile.isNotEmpty()) {
                rootProject.file(signingStoreFile)
            } else {
                // CI: decode from environment
                val keystoreBase64 = System.getenv("ANDROID_KEYSTORE_BASE64")
                if (keystoreBase64 != null) {
                    val keystoreFile = file("${layout.buildDirectory.get()}/keystore.jks")
                    keystoreFile.parentFile.mkdirs()
                    keystoreFile.writeBytes(Base64.getDecoder().decode(keystoreBase64))
                    keystoreFile
                } else {
                    null
                }
            }
            storePassword = signingStorePassword.ifEmpty { 
                System.getenv("ANDROID_KEYSTORE_PASSWORD") 
            }
            keyAlias = signingKeyAlias.ifEmpty { 
                System.getenv("ANDROID_KEY_ALIAS") 
            }
            keyPassword = signingKeyPassword.ifEmpty { 
                System.getenv("ANDROID_KEY_PASSWORD") 
            }
            enableV1Signing = true
            enableV2Signing = true
        }
    }
    
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    
    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"
            // Debug builds talk to the dev project (hitchlogmp-dev) when its config is present:
            // src/debug/google-services.json (app org.gmautostop.hitchlogmp.debug, not in git, see
            // scripts/firebase-setup/README.md). Without it the google-services plugin falls back to
            // the root (prod) file, so the Google client must stay prod too.
            if (debugUsesDevProject) {
                resValue("string", "app_name", "GMA Hitchlog (dev)")
                buildConfigField("String", "GOOGLE_SERVER_CLIENT_ID", "\"$devGoogleServerClientId\"")
            } else {
                resValue("string", "app_name", "GMA Hitchlog (debug)")
                buildConfigField("String", "GOOGLE_SERVER_CLIENT_ID", "\"$prodGoogleServerClientId\"")
            }
        }
        getByName("release") {
            buildConfigField("String", "GOOGLE_SERVER_CLIENT_ID", "\"$prodGoogleServerClientId\"")
            resValue("string", "app_name", "GMA Hitchlog")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }
    
    // Split APKs by architecture
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a")
            isUniversalApk = false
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
    dependencies {
        implementation(libs.koin.android)
        debugImplementation(libs.ui.tooling)
    }
}

// The web bundle targets the Firebase project chosen by FIREBASE_ENV (prod/dev), see
// webpack.config.d/firebase-env.js -> scripts/web/firebase-env.js. Make it a webpack input so
// switching it rebuilds the bundle. local.properties is read by the same script (API keys),
// so a changed key also rebuilds it.
tasks.withType<org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpack>().configureEach {
    inputs.property("firebaseEnv", providers.environmentVariable("FIREBASE_ENV").orElse("prod"))
    inputs.files(rootProject.file("local.properties"))
        .withPropertyName("localProperties")
        .withPathSensitivity(PathSensitivity.NONE)
    inputs.files(project.file("webpack.config.d"), rootProject.file("scripts/web/firebase-env.js"))
        .withPropertyName("webpackConfigD")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

