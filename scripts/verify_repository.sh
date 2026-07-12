#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

require_file() {
	if [[ ! -f "$1" ]]; then
		printf 'Missing required file: %s\n' "$1" >&2
		exit 1
	fi
}

require_contains() {
	local file="$1"
	local text="$2"

	if ! grep -Fq "$text" "$file"; then
		printf 'Expected %s to contain: %s\n' "$file" "$text" >&2
		exit 1
	fi
}

require_file ".github/workflows/build.yml"
require_file "app/build.gradle.kts"
require_file "app/src/main/java/com/LRFP/juniorMiddleFlashback/MainHook.java"
require_file "app/src/main/resources/META-INF/xposed/java_init.list"
require_file "app/src/main/resources/META-INF/xposed/scope.list"
require_file "app/src/main/resources/META-INF/xposed/module.prop"

require_contains "app/build.gradle.kts" "namespace = \"com.LRFP.juniorMiddleFlashback\""
require_contains "app/build.gradle.kts" "applicationId = \"com.LRFP.juniorMiddleFlashback\""
require_contains "app/build.gradle.kts" "compileOnly(\"io.github.libxposed:api:102.0.0\")"
require_contains "app/build.gradle.kts" "create(\"arm64\")"
require_contains "app/build.gradle.kts" "create(\"arm32\")"
require_contains "app/build.gradle.kts" "create(\"amd64\")"
require_contains "app/build.gradle.kts" "create(\"armAll\")"
require_contains "app/build.gradle.kts" "create(\"universal\")"
require_contains "app/src/main/resources/META-INF/xposed/java_init.list" "com.LRFP.juniorMiddleFlashback.MainHook"
require_contains "app/src/main/resources/META-INF/xposed/scope.list" "com.android.phone"
require_contains "app/src/main/resources/META-INF/xposed/module.prop" "minApiVersion=102"
require_contains ".github/workflows/build.yml" "push:"
require_contains ".github/workflows/build.yml" "pull_request:"
require_contains ".github/workflows/build.yml" "workflow_dispatch:"
require_contains ".github/workflows/build.yml" "actions/upload-artifact@v7"
require_contains ".github/workflows/build.yml" "archive: false"
require_contains ".github/workflows/build.yml" "dist/juniorMiddleFlashback-arm64.apk"
require_contains ".github/workflows/build.yml" "dist/juniorMiddleFlashback-arm32.apk"
require_contains ".github/workflows/build.yml" "dist/juniorMiddleFlashback-amd64.apk"
require_contains ".github/workflows/build.yml" "dist/juniorMiddleFlashback-armAll.apk"
require_contains ".github/workflows/build.yml" "dist/juniorMiddleFlashback-universal.apk"

printf 'Repository static verification passed.\n'
