import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.kotlinMultiplatform)
  alias(libs.plugins.androidLibrary)
}

kotlin {
  jvm()
  android {
    namespace = "fr.axl_lvy.stockfish_multiplatform.integration_tests"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    minSdk = libs.versions.android.minSdk.get().toInt()
    compilerOptions { jvmTarget.set(JvmTarget.JVM_11) }
    withDeviceTestBuilder { sourceSetTreeName = "test" }
  }

  iosX64()
  iosArm64()
  iosSimulatorArm64()

  @OptIn(ExperimentalWasmDsl::class)
  wasmJs {
    browser {
      testTask { useKarma { useFirefoxHeadless() } }
    }
  }

  sourceSets {
    commonTest.dependencies {
      implementation(project(":stockfish-multiplatform"))
      implementation(libs.kotlin.test)
      implementation(libs.kotest.assertions.core)
      implementation(libs.kotlinx.coroutines.test)
    }
  }
}

dependencies {
  "androidDeviceTestImplementation"(libs.runner)
  "androidDeviceTestImplementation"(libs.core)
}

val library = project(":stockfish-multiplatform")

kotlin.sourceSets {
  getByName("androidDeviceTest").resources.srcDir(library.layout.buildDirectory.dir("networks"))
  getByName("wasmJsTest").resources.srcDir(library.layout.buildDirectory.dir("test-web-engine"))
}

// Tests install the engine from the files the library build downloads, into a folder under build/,
// so no test downloads at test time or touches the home folder.
tasks.withType<Test>().configureEach {
  dependsOn(":stockfish-multiplatform:downloadNnueNetworks")
  systemProperty(
    "stockfish.testNetworks",
    library.layout.buildDirectory.dir("networks").get().asFile.absolutePath,
  )
  systemProperty(
    "stockfish-multiplatform.storageDirectory",
    layout.buildDirectory.dir("tmp/test-engine").get().asFile.absolutePath,
  )
}

tasks.named("wasmJsTestProcessResources") { dependsOn(":stockfish-multiplatform:extractStockfishWasm") }

afterEvaluate {
  tasks
    .matching { it.name.contains("DeviceTest") && it.name.contains("JavaRes") }
    .configureEach { dependsOn(":stockfish-multiplatform:downloadNnueNetworks") }
}
