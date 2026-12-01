import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.io.IOException
import java.nio.file.Files
import java.security.KeyFactory
import java.security.spec.InvalidKeySpecException
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "cn.edu.haut.campus.feature.settings"
    compileSdk = rootProject.extra["compileSdkVersion"] as Int

    defaultConfig {
        minSdk = rootProject.extra["minSdkVersion"] as Int
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlinOptions {
        jvmTarget = "21"
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            // 单 JVM 连续跑完全部 Robolectric 测试类会在约 20 个类后出现累积退化
            // （compose 测试 60s 不 idle；小范围过滤运行与逐类隔离均全绿）。
            // 限制单 fork 复用次数，把退化约束在可复现边界之外。
            it.forkEvery = 10
        }
    }
}

abstract class StageContentPackPublisherKeys : DefaultTask() {
    @get:InputFile
    @get:Optional
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val publisherFile: RegularFileProperty

    @get:OutputDirectory
    abstract val assetDirectory: DirectoryProperty

    @TaskAction
    fun stage() {
        val input = publisherFile.orNull?.asFile
        val json = if (input == null) "{}" else validatedPublicKeys(input)
        val asset = assetDirectory.file("content-packs/trusted-publishers.json").get().asFile
        asset.parentFile.mkdirs()
        asset.writeText(json + "\n")
    }

    private fun validatedPublicKeys(input: File): String {
        val error = "内容包信任配置必须是学校 ID 到 Ed25519 公钥 Base64 数组的 JSON，且不超过 16 KiB"
        require(input.length() in 1L..16_384L) { error }
        val parsed = try {
            JsonSlurper().parseText(Files.readString(input.toPath()))
        } catch (_: RuntimeException) {
            throw GradleException(error)
        } catch (_: IOException) {
            throw GradleException(error)
        }
        val schools = parsed as? Map<*, *> ?: throw GradleException(error)
        val schoolId = Regex("[a-z0-9][a-z0-9_-]{1,63}")
        val rawKeyPrefix = Base64.getDecoder().decode("MCowBQYDK2VwAyEA")
        val factory = KeyFactory.getInstance("Ed25519")
        for ((id, values) in schools) {
            require(id is String && schoolId.matches(id) && values is List<*> && values.size in 1..8) { error }
            for (value in values) {
                require(value is String && value.length in 40..128) { error }
                val bytes = try {
                    Base64.getDecoder().decode(value)
                } catch (_: IllegalArgumentException) {
                    throw GradleException(error)
                }
                val spki = if (bytes.size == 32) rawKeyPrefix + bytes else bytes
                require(spki.size == 44 && spki.copyOfRange(0, rawKeyPrefix.size).contentEquals(rawKeyPrefix)) { error }
                try {
                    factory.generatePublic(X509EncodedKeySpec(spki))
                } catch (_: InvalidKeySpecException) {
                    throw GradleException(error)
                }
            }
        }
        return JsonOutput.toJson(schools)
    }
}

val contentPackPublisherKeys = providers.gradleProperty("cisContentPackPublisherKeysFile")
val testContentPackPublisherKeys = providers.gradleProperty("cisContentPackTestPublisherKeysFile")
androidComponents.onVariants { variant ->
    val input = if (variant.buildType == "debug") {
        contentPackPublisherKeys.orElse(testContentPackPublisherKeys)
    } else {
        contentPackPublisherKeys
    }
    val variantName = variant.name.replaceFirstChar { it.uppercaseChar() }
    val keys = tasks.register<StageContentPackPublisherKeys>("stage${variantName}ContentPackPublisherKeys") {
        publisherFile.set(layout.file(input.map { rootProject.file(it) }))
    }
    variant.sources.assets?.addGeneratedSourceDirectory(keys, StageContentPackPublisherKeys::assetDirectory)
}

roborazzi {
    // 与 app 模块保持同一套版本化基线布局；本模块只记录 settings preview fixtures。
    outputDir.set(file("src/test/roborazzi/debug"))
    compare {
        outputDir.set(file("build/outputs/roborazzi-compare/debug"))
    }
}

dependencies {
    api(project(":core:model"))
    api(project(":core:domain"))
    api(project(":core:database"))
    api(project(":core:reminder"))
    api(project(":core:academic"))
    api(project(":core:academic-protocols"))
    api(project(":core:school-packages"))
    api(project(":core:ui-runtime"))
    api(project(":core:vault"))
    api(project(":core:ai"))
    api(project(":core:ai-android"))
    api(project(":core:campusservices"))
    api(project(":core:location"))
    api(project(":core:designsystem"))
    api(project(":widget:common"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi.core)
    testImplementation(libs.roborazzi.compose)
    testImplementation("org.json:json:20240303")
}
