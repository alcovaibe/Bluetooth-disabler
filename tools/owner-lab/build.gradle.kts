plugins { alias(libs.plugins.android.application) }

android {
    namespace = "org.example.ownerlab"
    compileSdk = 37
    defaultConfig {
        applicationId = "org.example.ownerlab"
        minSdk = 26
        targetSdk = 37
    }
}
androidComponents.beforeVariants(androidComponents.selector().withBuildType("release")) {
    it.enable = false
}
