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
        versionCode = 33
        // v1.2.30: под режимом — факты (группы монет, сколько выросло, место Bitcoin), на плитках ответ словами, «Прошлые лидеры»; сброс ограничений в отладочной сборке
        // v1.2.29: «Рынок» для новичка — фраза под режимом, подписи под показателями, слова-оценки переведены, «моментум» только в подсказке
        // v1.2.14: описания без аккаунта — 10 монет на устройство, счёт на сервере (воркер 1.6)
        // v1.2.13: без аккаунта монета держится сутки: подтверждение при выборе, счётчик при попытке снять
        // v1.2.12: края списков растворяются, черты нет; без аккаунта — одна своя монета, Free — 4; тусклые звёздочки
        // v1.2.11: стрелки сортировок по тому, что видно на плитках; «Запуск» вместо «Возраст»; подсказка у ползунка закреплённых
        // v1.2.10: ползунок шире и стоит на своей полоске; есть и у закреплённых
        // v1.2.9: закреплённые стоят на месте, ползунок списка, лимит «Моих» по тарифу
        // v1.2.8: «Монеты» плитками — булавка, перетаскивание, режимы «Вручную» / сортировка / «Мои», место по обороту среди всех монет
        // v1.2.7: страница TradingView — на языке приложения
        // v1.2.6: график цены — ссылкой на TradingView, встроенный виджет убран
        // v1.2.5: ссылки на условия и политику — на языке приложения (сайт 1.48)
        // v1.2.4: условия при первом запуске и в «Профиле»; убрано «Чего мы не показываем»
        // v1.2.3: выбор языка с кнопками «Отмена» и «ОК», все окна с кнопками как в Terminal
        // v1.2.2: «назад» с обеих сторон, звёздочка у тикера, список языков без прокрутки
        // v1.2.1: порядок монет — алфавит, возраст, оборот, «Мои»; описания BTC и ETH без токена
        // v1.2.0: 13 языков; уведомления (смена режима); BTC и ETH вверху «Монет»
        // v1.1.0: «Монеты» — поиск, свой список, карточка с описанием и графиком; токен в «Профиле»; заголовок как в Terminal
        // v1.0.0: каркас — четыре вкладки, живой «Рынок» (/v1/today), «Профиль» с выбором языка, русский и английский
        versionName = "1.2.30"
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
    lint {
        fatal += listOf("MissingTranslation", "ExtraTranslation")      // забытый перевод останавливает сборку release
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
