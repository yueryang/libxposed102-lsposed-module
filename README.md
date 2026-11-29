# Junior Middle Flashback

> **Disclaimer:** This repository is fully vibe-coding — the code in this repo is
> entirely generated and repaired by AI agents, with no hand-written lines.
> Review the code and test on a real device before relying on it.

GitHub-ready LSPosed module built against `io.github.libxposed:api:102.0.0`.

## Features

- Uses the modern libxposed Java entry at `META-INF/xposed/java_init.list`.
- Declares module scope in `META-INF/xposed/scope.list`.
- Targets `com.android.phone`.
- Hooks the phone process and briefly enables busy call forwarding to `0000000000` when a ringing call is rejected, then disables it after the call state returns to idle.
- Provides five release APK flavors: `arm64`, `arm32`, `amd64`, `armAll`, and `universal`.
- Includes a GitHub Actions workflow for `push`, `pull_request`, and `workflow_dispatch`.

## Build

```bash
./gradlew clean :app:assembleRelease
```

Each release APK is written to `app/build/outputs/apk/<flavor>/release/juniorMiddleFlashback-<flavor>.apk`.

If your local Java runtime cannot fetch `aapt2` from Google Maven, install Android Build Tools 36.0.0 and run:

```bash
./gradlew -Pandroid.aapt2FromMavenOverride="$ANDROID_HOME/build-tools/36.0.0/aapt2" clean :app:assembleRelease
```

## Notes

The workflow uses `actions/upload-artifact@v7` with `archive: false`, so each artifact path points to exactly one APK file.
