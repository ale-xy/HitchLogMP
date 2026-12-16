import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexplicit-backing-fields")
    }

    js(IR) {
        browser {
            // Repository tests on the Firestore + Auth emulators (classes *EmulatorTest in jsTest) are not
            // part of jsTest, which needs no emulator. Run them with shared/emulator-tests/run.sh: it starts
            // the emulators and runs :shared:jsBrowserEmulatorTest.
            testTask {
                filter.excludeTestsMatching("*EmulatorTest*")
            }
            testRuns.create("emulator") {
                executionTask.configure {
                    filter.includeTestsMatching("*EmulatorTest*")
                    useKarma {
                        useChromeHeadless()
                        // Mocha's 2 s timeout is too short for tests that talk to the emulators.
                        useConfigDirectory(project.file("emulator-tests/karma.config.d"))
                    }
                }
            }
        }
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

    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        androidMain.dependencies {
            implementation(project.dependencies.platform(libs.firebase.bom))
        }

        commonMain.dependencies {
            // Exposed in the public API (Timestamp in domain models, Flow, LocalDateTime, Koin Module)
            api(libs.gitlive.firebase.firestore)
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.datetime)
            api(project.dependencies.platform(libs.koin.bom))
            api(libs.koin.core)

            implementation(libs.gitlive.firebase.auth)
            implementation(libs.gitlive.firebase.functions)
            implementation(libs.logging)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.multiplatform.settings.no.arg)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }

        // Time zone database for TimeZone.of on JS: tests only — the library doesn't bundle it,
        // the app/console load their own (same version as :composeApp). See loadTimeZoneDatabase().
        jsTest.dependencies {
            implementation(npm("@js-joda/timezone", "2.3.0"))
        }
    }
}

// macOS Finder drops .DS_Store into the klib cache at any time, corrupting IC.
fileTree(layout.buildDirectory).matching { include("**/.DS_Store") }.forEach { it.delete() }

android {
    namespace = "org.gmautostop.hitchlogmp.shared"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
