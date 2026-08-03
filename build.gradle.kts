// Root build file. Plugins are declared here with `apply false` so that the
// version catalog (gradle/libs.versions.toml) stays the single source of truth
// for versions, and each module opts in to the plugins it actually needs.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    // Declared here too, so the AGP-versioned test plugin resolves once at the
    // root instead of each module re-requesting a version that is already on the
    // build classpath.
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
}
