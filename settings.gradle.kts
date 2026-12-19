pluginManagement {
  repositories {
    google()
    mavenCentral()
    gradlePluginPortal()
  }
}

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "quest3-living-room-mr"

include(":app")
// 恐龙博物馆：单独的应用（应用库里的"客厅恐龙博物馆"）
include(":dino")
