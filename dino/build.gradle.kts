// 文件位置：dino/build.gradle.kts
// 作用：恐龙博物馆应用（单独的 APK、单独的图标）。打包：.\gradlew.bat :dino:assembleDebug

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.android)
}

android {
  namespace = "io.github.xperia888.livingroom.dino"
  //noinspection GradleDependency
  compileSdk = 34

  defaultConfig {
    applicationId = "io.github.xperia888.livingroom.dino"
    // Horizon OS 基于 Android 14（API 34）。
    minSdk = 34
    //noinspection OldTargetApi,ExpiredTargetSdkVersion
    targetSdk = 34
    versionCode = 1
    versionName = "0.1.0"
    // Quest 只有 64 位 ARM，去掉其他架构的原生库，APK 更小。
    ndk { abiFilters += "arm64-v8a" }
  }

  packaging {
    resources.excludes += setOf("META-INF/LICENSE*", "META-INF/NOTICE*")
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      // 先用调试签名，方便直接装到头显；以后上架商店再换成正式签名。
      signingConfig = signingConfigs.getByName("debug")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  lint { abortOnError = false }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
  implementation(libs.meta.spatial.sdk.base)
  implementation(libs.meta.spatial.sdk.toolkit)
  implementation(libs.meta.spatial.sdk.vr)
  implementation(libs.meta.spatial.sdk.isdk)
  implementation(libs.meta.spatial.sdk.mruk)
  implementation(libs.kotlinx.coroutines.android)
}
