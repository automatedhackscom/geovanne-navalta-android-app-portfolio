plugins { id("com.android.application") }
android {
    namespace = "com.geo.camerarecorder"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.geo.camerarecorder"
        minSdk = 24
        targetSdk = 34
        versionCode = 5
        versionName = "1.2.2"
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

 dependencies { implementation("androidx.media3:media3-transformer:1.5.1"); implementation("androidx.media3:media3-effect:1.5.1") }
