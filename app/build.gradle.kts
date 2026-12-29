plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.hurstia.monitor"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.hurstia.monitor"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        // v1.1.0: «Монеты» — поиск, свой список, карточка с описанием и графиком; токен в «Профиле»; заголовок как в Terminal
        // v1.0.0: каркас — четыре вкладки, живой «Рынок» (/v1/today), «Профиль» с выбором языка, русский и английский
        versionName = "1.1.0"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.lifecycle.livedata)
    implementation(libs.androidx.swiperefresh)
    implementation(libs.androidx.recyclerview)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.json)      // в тестах на ПК вместо заглушки org.json из android.jar
}
