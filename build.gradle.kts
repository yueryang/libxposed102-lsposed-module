plugins {
	id("com.android.application") version "9.2.0" apply false
}

tasks.register<Copy>("copyReleaseApks") {
	dependsOn(":app:assembleRelease")

	val outputs = mapOf(
		"app/build/outputs/apk/arm64/release/app-arm64-release-unsigned.apk" to "juniorMiddleFlashback-arm64.apk",
		"app/build/outputs/apk/arm32/release/app-arm32-release-unsigned.apk" to "juniorMiddleFlashback-arm32.apk",
		"app/build/outputs/apk/amd64/release/app-amd64-release-unsigned.apk" to "juniorMiddleFlashback-amd64.apk",
		"app/build/outputs/apk/armAll/release/app-armAll-release-unsigned.apk" to "juniorMiddleFlashback-armAll.apk",
		"app/build/outputs/apk/universal/release/app-universal-release-unsigned.apk" to "juniorMiddleFlashback-universal.apk"
	)

	outputs.forEach { (source, target) ->
		from(source) {
			rename { target }
		}
	}

	into(layout.projectDirectory.dir("dist"))
}
