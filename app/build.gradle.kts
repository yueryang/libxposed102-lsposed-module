plugins {
	id("com.android.application")
}

android {
	namespace = "com.LRFP.juniorMiddleFlashback"
	compileSdk = 36

	defaultConfig {
		applicationId = "com.LRFP.juniorMiddleFlashback"
		minSdk = 29
		targetSdk = 36
		versionCode = 1
		versionName = "1.0.0"
	}

	flavorDimensions += "abi"
	productFlavors {
		create("arm64") {
			dimension = "abi"
			ndk {
				abiFilters += "arm64-v8a"
			}
		}
		create("arm32") {
			dimension = "abi"
			ndk {
				abiFilters += "armeabi-v7a"
			}
		}
		create("amd64") {
			dimension = "abi"
			ndk {
				abiFilters += "x86_64"
			}
		}
		create("armAll") {
			dimension = "abi"
			ndk {
				abiFilters += listOf("armeabi-v7a", "arm64-v8a")
			}
		}
		create("universal") {
			dimension = "abi"
		}
	}

	buildTypes {
		release {
			isMinifyEnabled = false
			isShrinkResources = false
		}
	}

	lint {
		checkReleaseBuilds = false
	}

	compileOptions {
		sourceCompatibility = JavaVersion.VERSION_21
		targetCompatibility = JavaVersion.VERSION_21
	}
}

androidComponents {
	onVariants(selector().withBuildType("release")) { variant ->
		variant.outputs.forEach { output ->
			output.outputFileName.set("juniorMiddleFlashback-${variant.flavorName}.apk")
		}
	}
}

dependencies {
	compileOnly("io.github.libxposed:api:102.0.0")
}
