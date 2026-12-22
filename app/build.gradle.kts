import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

fun loadKeystoreProps(): Properties? {
    val props = Properties()
    val envDir = System.getenv("CANTUCCINI_KEYSTORE_DIR")
    val candidateDirs = listOfNotNull(
        envDir?.let { File(it) },
        rootProject.file("keystore")
    )

    for (dir in candidateDirs) {
        val propsFile = File(dir, "keystore.properties")
        if (propsFile.isFile) {
            propsFile.inputStream().use { props.load(it) }
            val storeFileName = props.getProperty("storeFile") ?: "cantuccini-release.jks"
            val resolvedStore = File(storeFileName).let {
                if (it.isAbsolute) it else File(dir, storeFileName)
            }
            props.setProperty("resolvedStoreFile", resolvedStore.absolutePath)
            return props
        }
    }

    val ciStorePath = System.getenv("KEYSTORE_PATH")
    val ciStorePass = System.getenv("KEYSTORE_PASSWORD")
    val ciKeyAlias = System.getenv("KEY_ALIAS")
    val ciKeyPass = System.getenv("KEY_PASSWORD")
    if (!ciStorePath.isNullOrBlank() && !ciStorePass.isNullOrBlank() &&
        !ciKeyAlias.isNullOrBlank() && !ciKeyPass.isNullOrBlank()
    ) {
        props.setProperty("resolvedStoreFile", ciStorePath)
        props.setProperty("storePassword", ciStorePass)
        props.setProperty("keyAlias", ciKeyAlias)
        props.setProperty("keyPassword", ciKeyPass)
        return props
    }

    return null
}

val releaseKeystoreProps = loadKeystoreProps()

android {
    namespace = "com.cantuccini.sidebar"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.cantuccini.sidebar"
        minSdk = 31
        targetSdk = 35
        versionCode = 9
        versionName = "0.9.0-rc.1"
    }

    flavorDimensions += "edition"
    productFlavors {
        create("safe") {
            dimension = "edition"
        }
        create("full") {
            dimension = "edition"
        }
    }

    signingConfigs {
        if (releaseKeystoreProps != null) {
            create("release") {
                storeFile = file(releaseKeystoreProps.getProperty("resolvedStoreFile"))
                storePassword = releaseKeystoreProps.getProperty("storePassword")
                keyAlias = releaseKeystoreProps.getProperty("keyAlias")
                keyPassword = releaseKeystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (releaseKeystoreProps != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            excludes += setOf(
                "META-INF/*.version",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "kotlin/**",
                "DebugProbesKt.bin"
            )
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    // Zero external runtime libraries — pure Android SDK + Kotlin stdlib
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
