import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Assinatura: as credenciais ficam FORA do repositorio.
// Informe o caminho do arquivo signing.properties pela variavel de ambiente T3_SIGNING_PROPS.
val signingPropsPath: String? = System.getenv("T3_SIGNING_PROPS")
val signingProps = Properties().apply {
    signingPropsPath?.let { p -> file(p).takeIf { it.exists() }?.inputStream()?.use { load(it) } }
}
val hasSigning = signingProps.getProperty("storeFile") != null

android {
    namespace = "br.com.caetanomilani.telepromptert3"
    compileSdk = 35

    defaultConfig {
        applicationId = "br.com.caetanomilani.telepromptert3"
        minSdk = 26
        targetSdk = 35
        versionCode = 14
        versionName = "0.4.2"
    }

    signingConfigs {
        if (hasSigning) {
            create("release") {
                storeFile = file(signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasSigning) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    // v0.4.0: consulta periódica da lista de roteiros do Painel (notificações sem Firebase).
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    testImplementation("junit:junit:4.13.2")
}
