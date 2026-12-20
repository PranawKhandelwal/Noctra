plugins {
 alias(libs.plugins.android)
 alias(libs.plugins.kotlin)
 alias(libs.plugins.compose)
 alias(libs.plugins.ksp)
}
android {
 namespace="dev.noctra"
 compileSdk=36
 compileOptions {
  sourceCompatibility=JavaVersion.VERSION_17
  targetCompatibility=JavaVersion.VERSION_17
 }
 kotlinOptions { jvmTarget="17" }
 defaultConfig {
  applicationId="dev.noctra"
  minSdk=29
  targetSdk=36
  resValue("string","web_client_id",providers.gradleProperty("NOCTRA_WEB_CLIENT_ID").orElse("").get())
  versionCode=2
  versionName="0.2"
  testInstrumentationRunner="androidx.test.runner.AndroidJUnitRunner"
 }
 buildTypes { debug { applicationIdSuffix=".sandbox" } }
 sourceSets["androidTest"].assets.srcDir("schemas")
 buildFeatures { compose=true }
}
ksp { arg("room.schemaLocation","$projectDir/schemas") }
dependencies {
 implementation(libs.room)
 ksp(libs.compiler)
 implementation(platform("androidx.compose:compose-bom:2025.06.01"))
 implementation("androidx.compose.material3:material3")
 implementation("androidx.activity:activity-compose:1.10.1")
 implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
 implementation("androidx.work:work-runtime-ktx:2.10.2")
 androidTestImplementation("androidx.test:runner:1.6.2")
 androidTestImplementation("androidx.test.ext:junit:1.2.1")
 androidTestImplementation(platform("androidx.compose:compose-bom:2025.06.01"))
 androidTestImplementation("androidx.compose.ui:ui-test-junit4")
 testImplementation("junit:junit:4.13.2")
}
dependencies { implementation("com.google.code.gson:gson:2.11.0") }
dependencies {
 implementation("androidx.glance:glance-appwidget:1.1.1")
 implementation("androidx.health.connect:connect-client:1.1.0")
}
dependencies {
 implementation("com.google.android.gms:play-services-auth:21.3.0")
 implementation("androidx.credentials:credentials:1.5.0")
 implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
 implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
 implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
}


