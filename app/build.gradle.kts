plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "com.autosphere.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.autosphere.app"
        // minSdk 26 buys us java.time without desugaring, adaptive launcher icons,
        // and the modern notification-channel APIs with no compat branching.
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Meta OAuth redirect scheme. The Facebook/Instagram login dialog sends the
        // browser back to `autosphere://oauth/meta`, which MainActivity intercepts.
        // Kept as a manifest placeholder so build variants can differ later.
        manifestPlaceholders["metaRedirectScheme"] = "autosphere"
        manifestPlaceholders["metaRedirectHost"] = "oauth"

        // Meta App ID, supplied from gradle.properties or -P on the command line:
        //     autosphere.metaAppId=1234567890
        // It is an App *ID*, not a secret — it is visible in the login URL — but
        // keeping it out of source means forks and CI can build without editing
        // code. Empty is a valid state: the connect screen detects it and tells
        // the user to configure the app rather than opening a broken login page.
        buildConfigField(
            "String",
            "META_APP_ID",
            "\"${project.findProperty("autosphere.metaAppId") ?: ""}\"",
        )

        // Client Token (App Dashboard → Settings → Advanced). Unlike the app
        // *secret* this one is designed to be embedded in a client — it cannot
        // mint user tokens, it only identifies the app to the Login SDK.
        buildConfigField(
            "String",
            "META_CLIENT_TOKEN",
            "\"${project.findProperty("autosphere.metaClientToken") ?: ""}\"",
        )

        // The Login SDK reads these from resources at runtime.
        resValue("string", "facebook_app_id", "${project.findProperty("autosphere.metaAppId") ?: ""}")
        resValue("string", "facebook_client_token", "${project.findProperty("autosphere.metaClientToken") ?: ""}")
        resValue("string", "fb_login_protocol_scheme", "fb${project.findProperty("autosphere.metaAppId") ?: ""}")
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
        }
        release {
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

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    // Compose stability/recomposition reports, opt-in:
    //     ./gradlew :app:assembleRelease -Pautosphere.composeMetrics
    //
    // Off by default because it writes on every compile and slows the build.
    // Deliberately a *diagnostic* rather than a preemptive fix: Kotlin 2.1 turns
    // on strong skipping, which already makes composables with unstable
    // parameters skippable, so wrapping UI state in immutable collections is
    // churn until these reports show a composable that is actually restarting.
    composeCompiler {
        if (project.hasProperty("autosphere.composeMetrics")) {
            val dir = layout.buildDirectory.dir("compose-reports")
            metricsDestination.set(dir)
            reportsDestination.set(dir)
        }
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

    testOptions {
        unitTests {
            // The android.jar on the unit-test classpath is stubbed: every method
            // throws unless this is set. Domain code that logs its decisions —
            // `ProcessQueueUseCase` logging why it skipped an account — would
            // otherwise be untestable off-device for no good reason.
            isReturnDefaultValues = true
        }
    }
}

// Room schema export — required for reliable migration testing. Schemas are
// checked into version control under app/schemas/.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

dependencies {
    // ---- Core Android ----------------------------------------------------
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // ---- Compose ---------------------------------------------------------
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // ---- DI --------------------------------------------------------------
    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.hilt.compiler)
    ksp(libs.androidx.hilt.compiler)

    // ---- Persistence -----------------------------------------------------
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)

    // ---- Background ------------------------------------------------------
    implementation(libs.androidx.work.runtime.ktx)

    // ---- Startup performance ---------------------------------------------
    // Applies the checked-in baseline profile to the ART profile on first run.
    // Without it the profile ships in the APK and is simply never used.
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.core.splashscreen)
    baselineProfile(project(":baselineprofile"))

    // ---- Secure token storage -------------------------------------------
    implementation(libs.androidx.security.crypto)

    // ---- Networking & serialization -------------------------------------
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.compose)

    // ---- OAuth via Custom Tabs ------------------------------------------
    implementation(libs.androidx.browser)
    implementation(libs.facebook.login)

    // ---- Unit tests ------------------------------------------------------
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.mockk)
    testImplementation(libs.okhttp.mockwebserver)

    // ---- Instrumented tests ---------------------------------------------
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.work.testing)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
