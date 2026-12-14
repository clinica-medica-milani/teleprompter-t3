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
        versionCode = 15
        versionName = "0.4.3"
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
    // Consulta automática da lista de roteiros do Painel (v0.4.3: a cada 15 min em segundo plano, o mínimo do Android).
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    // v0.4.3: aviso imediato por push (Firebase Cloud Messaging, por tópico). A configuração NÃO fica no APK:
    // vem do próprio Painel na lista de roteiros ("push"); sem ela, o app segue só com a consulta automática.
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")
    // O Firebase traz um androidx.fragment antigo; a versão atual evita o bug de permissões do ActivityResult.
    implementation("androidx.fragment:fragment:1.8.5")

    testImplementation("junit:junit:4.13.2")
}
