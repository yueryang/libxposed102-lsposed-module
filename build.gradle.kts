plugins {
	id("com.android.application") version "9.2.0" apply false
}

tasks.register<Copy>("copyReleaseApks") {
	dependsOn(":app:assembleRelease")

	val outputs = mapOf(
		"app/build/outputs/apk/arm64/release/app-arm64-release-unsigned.apk" to "libxposed102-lsposed-module-arm64.apk",
		"app/build/outputs/apk/arm32/release/app-arm32-release-unsigned.apk" to "libxposed102-lsposed-module-arm32.apk",
		"app/build/outputs/apk/amd64/release/app-amd64-release-unsigned.apk" to "libxposed102-lsposed-module-amd64.apk",
		"app/build/outputs/apk/armAll/release/app-armAll-release-unsigned.apk" to "libxposed102-lsposed-module-armAll.apk",
		"app/build/outputs/apk/universal/release/app-universal-release-unsigned.apk" to "libxposed102-lsposed-module-universal.apk"
	)

	outputs.forEach { (source, target) ->
		from(source) {
			rename { target }
		}
	}

	into(layout.projectDirectory.dir("dist"))
}
