// Web console for organizers and judges: Kotlin/JS + React + MUI (kotlin-wrappers) + GitLive Firebase.
// See docs/RACE_SERVICE_ARCHITECTURE.md §6.
plugins {
    alias(libs.plugins.kotlinMultiplatform)
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexplicit-backing-fields")
    }

    js(IR) {
        browser {
            commonWebpackConfig {
                outputFileName = "webConsole.js"
            }
            // Unit tests run in headless Chrome: the module imports MUI/React ES modules,
            // which plain Node cannot load without webpack.
            testTask {
                useKarma {
                    useChromeHeadless()
                }
            }
        }
        binaries.executable()
    }

    sourceSets {
        jsMain.dependencies {
            implementation(projects.shared)

            implementation(project.dependencies.platform(libs.kotlin.wrappers.bom))
            implementation(libs.kotlin.wrappers.react)
            implementation(libs.kotlin.wrappers.react.dom)
            implementation(libs.kotlin.wrappers.mui.material)
            implementation(libs.kotlin.wrappers.emotion.react)
            implementation(libs.kotlin.wrappers.emotion.styled)
            implementation(npm("@mui/x-date-pickers", "7.29.4"))
            implementation(npm("dayjs", "1.11.21"))

            implementation(libs.gitlive.firebase.auth)
            implementation(libs.gitlive.firebase.storage)

            // Time zone database for kotlinx-datetime (TimeZone.currentSystemDefault(), Europe/Moscow later)
            implementation(npm("@js-joda/timezone", "2.3.0"))
        }

        jsTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

// The bundle targets the Firebase project chosen by FIREBASE_ENV (prod/dev), see
// webpack.config.d/firebase-env.js -> scripts/web/firebase-env.js. Same inputs as :composeApp.
tasks.withType<org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpack>().configureEach {
    inputs.property("firebaseEnv", providers.environmentVariable("FIREBASE_ENV").orElse("prod"))
    inputs.files(rootProject.file("local.properties"))
        .withPropertyName("localProperties")
        .withPathSensitivity(PathSensitivity.NONE)
    inputs.files(project.file("webpack.config.d"), rootProject.file("scripts/web/firebase-env.js"))
        .withPropertyName("webpackConfigD")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

// macOS Finder drops .DS_Store into the klib cache at any time, corrupting IC.
fileTree(layout.buildDirectory).matching { include("**/.DS_Store") }.forEach { it.delete() }
