# LibXposed 102 LSPosed Module

Minimal GitHub-ready LSPosed module built against `io.github.libxposed:api:102.0.0`.

## Features

- Uses the modern libxposed Java entry at `META-INF/xposed/java_init.list`.
- Declares module scope in `META-INF/xposed/scope.list`.
- Targets `com.android.settings`.
- Calls libxposed APIs directly through compile-time types only.
- Provides five release APK flavors: `arm64`, `arm32`, `amd64`, `armAll`, and `universal`.
- Includes a GitHub Actions workflow for `push`, `pull_request`, and `workflow_dispatch`.

## Build

```bash
./gradlew clean :app:assembleRelease copyReleaseApks
```

The APKs are copied to `dist/`.

If your local Java runtime cannot fetch `aapt2` from Google Maven, install Android Build Tools 36.0.0 and run:

```bash
./gradlew -Pandroid.aapt2FromMavenOverride="$ANDROID_HOME/build-tools/36.0.0/aapt2" clean :app:assembleRelease copyReleaseApks
```

## Notes

The workflow uses `actions/upload-artifact@v7` with `archive: false`, so each artifact path points to exactly one APK file.
