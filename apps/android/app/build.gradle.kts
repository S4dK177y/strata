import com.android.build.api.variant.FilterConfiguration
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.roborazzi)
}

val versionPropsFile = rootProject.file("version.properties")
val versionProps =
    Properties().apply {
        if (versionPropsFile.exists()) {
            versionPropsFile.inputStream().use { load(it) }
        }
    }
val strataVersionName: String = versionProps.getProperty("VERSION_NAME", "0.10.0")
val strataVersionCodeBase: Int =
    versionProps.getProperty("VERSION_CODE_BASE", "1000000").toInt()

val signingPropsFile = rootProject.file("signing.properties")
val signingProps =
    Properties().apply {
        if (signingPropsFile.exists()) {
            signingPropsFile.inputStream().use { load(it) }
        }
    }

fun resolveSecret(envKey: String, propKey: String): String? = System.getenv(envKey)?.takeIf { it.isNotBlank() }
    ?: signingProps.getProperty(propKey)?.takeIf { it.isNotBlank() }

val releaseStorePath = resolveSecret("ANDROID_KEYSTORE_PATH", "storeFile")
val releaseStorePassword = resolveSecret("ANDROID_KEYSTORE_PASSWORD", "storePassword")
val releaseKeyAlias = resolveSecret("ANDROID_KEY_ALIAS", "keyAlias")
val releaseKeyPassword = resolveSecret("ANDROID_KEY_PASSWORD", "keyPassword")
val hasReleaseSigning =
    releaseStorePath != null &&
        file(releaseStorePath).exists() &&
        releaseStorePassword != null &&
        releaseKeyAlias != null &&
        releaseKeyPassword != null

val enableAbiSplits =
    providers.gradleProperty("strata.enableAbiSplits").orNull == "true" ||
        gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) }

val apiBaseUrl =
    System.getenv("STRATA_API_BASE_URL")?.takeIf { it.isNotBlank() }
        ?: "https://strata-delta-one.vercel.app"
val supabaseUrl = resolveSecret("SUPABASE_URL", "supabaseUrl").orEmpty()
val supabaseAnonKey = resolveSecret("SUPABASE_ANON_KEY", "supabaseAnonKey").orEmpty()

fun escapeBuildConfigString(value: String): String = "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""

android {
    namespace = "app.strata.finance"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.strata.finance"
        minSdk = 29
        targetSdk = 36
        versionCode = strataVersionCodeBase
        versionName = strataVersionName

        buildConfigField("String", "STRATA_API_BASE_URL", escapeBuildConfigString(apiBaseUrl))
        buildConfigField("String", "SUPABASE_URL", escapeBuildConfigString(supabaseUrl))
        buildConfigField("String", "SUPABASE_ANON_KEY", escapeBuildConfigString(supabaseAnonKey))
        buildConfigField("String", "GITHUB_REPO", escapeBuildConfigString("S4dK177y/strata"))
        buildConfigField("int", "VERSION_CODE_BASE", strataVersionCodeBase.toString())
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    splits {
        abi {
            isEnable = enableAbiSplits
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = false
        shaders = false
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = false
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

val abiCodeOffsets =
    mapOf(
        "arm64-v8a" to 2,
        "x86_64" to 3
    )

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abiFilter =
                output.filters
                    .find { it.filterType == FilterConfiguration.FilterType.ABI }
                    ?.identifier
            val offset = abiFilter?.let { abiCodeOffsets[it] } ?: 0
            output.versionCode.set(strataVersionCodeBase + offset)
        }
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

composeCompiler {
    stabilityConfigurationFiles.add(
        rootProject.layout.projectDirectory.file("config/compose_stability.conf")
    )
}

roborazzi {
    outputDir.set(file("src/test/snapshots/images"))
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:finance"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:database"))
    implementation(project(":core:network"))
    implementation(project(":core:security"))
    implementation(project(":core:data"))
    implementation(project(":feature:auth"))
    implementation(project(":feature:operations"))
    implementation(project(":feature:capital"))
    implementation(project(":feature:plans"))
    implementation(project(":feature:push-capture"))
    implementation(project(":feature:widgets"))
    implementation(project(":feature:stories-wrapped"))
    implementation(project(":feature:admin"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.zxing.core)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
}
