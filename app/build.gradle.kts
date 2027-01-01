plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

import java.util.Properties

fun setting(name: String, default: String) = (findProperty("bugsquash.$name") as String?) ?: default

val signingFile = rootProject.file(setting("signing.file", "keystore.properties"))
val signingEnv = mapOf(
    "storeFile" to "BUGSQUASH_STORE_FILE",
    "storePassword" to "BUGSQUASH_STORE_PASSWORD",
    "keyAlias" to "BUGSQUASH_KEY_ALIAS",
    "keyPassword" to "BUGSQUASH_KEY_PASSWORD",
)
val signingFromEnv = !signingFile.exists() && System.getenv("BUGSQUASH_STORE_FILE") != null
val hasSigning = signingFile.exists() || signingFromEnv
val signing = Properties().apply {
    if (signingFile.exists()) signingFile.inputStream().use(::load)
    else if (signingFromEnv) signingEnv.forEach { (key, env) -> System.getenv(env)?.let { setProperty(key, it) } }
}
fun signingValue(key: String) = signing.getProperty(key)?.takeIf { it.isNotBlank() }
    ?: throw GradleException(
        if (signingFromEnv) "Environment variable ${signingEnv.getValue(key)} is missing. Set all of ${signingEnv.values.joinToString()}."
        else "$signingFile has no '$key'. It needs storeFile, storePassword, keyAlias and keyPassword.",
    )

android {
    namespace = "com.bugsquash"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.hbasheer.bugsquash"
        minSdk = 24
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"

        buildConfigField("String", "TIP_PROVIDERS", "\"${setting("tips.providers", "house")}\"")
        buildConfigField("float", "TIP_MULTIPLIER", "${setting("tips.multiplier", "5")}f")
        buildConfigField("int", "TIPS_PER_BATTLE", setting("tips.perBattle", "2"))
    }

    // Google Play only allows payments through Play billing, so the play build ships without the donation wallets.
    flavorDimensions += "store"
    productFlavors {
        create("play") {
            dimension = "store"
            buildConfigField("String", "DONATE_BTC", "\"\"")
            buildConfigField("String", "DONATE_ETH", "\"\"")
        }
        create("direct") {
            dimension = "store"
            buildConfigField("String", "DONATE_BTC", "\"${setting("donate.btc", "")}\"")
            buildConfigField("String", "DONATE_ETH", "\"${setting("donate.eth", "")}\"")
        }
    }

    signingConfigs {
        if (hasSigning) {
            create("upload") {
                storeFile = signingFile.parentFile.resolve(signingValue("storeFile"))
                storePassword = signingValue("storePassword")
                keyAlias = signingValue("keyAlias")
                keyPassword = signingValue("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("upload")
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
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation(project(":core"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("com.google.zxing:core:3.5.3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.17")
    testImplementation("androidx.test:core:1.5.0")
}

tasks.configureEach {
    val releasePackaging = name.matches(Regex("(package|sign)\\w*Release(Bundle)?"))
    if (releasePackaging) doFirst {
        if (!hasSigning) {
            throw GradleException("Release builds need $signingFile or the BUGSQUASH_STORE_FILE environment variables for your upload key. See play-store/RELEASE.md.")
        }
    }
}
