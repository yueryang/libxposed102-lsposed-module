# Junior Middle Flashback Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a GitHub-ready LSPosed module based on libxposed API 102 that hooks `com.android.phone` and produces five APK variants in CI.

**Architecture:** Use a single Android application module with product flavors for the requested ABI labels. Package modern libxposed metadata as resources, keep the Java module entry small, and copy deterministic APK names to `dist/` for artifact upload.

**Tech Stack:** Java 21 source compatibility, Android Gradle Plugin 9.2.0, Gradle 9.6.0 wrapper, libxposed API 102.0.0, GitHub Actions.

---

### Task 1: Repository Skeleton

**Files:**
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts`
- Create: `gradle.properties`
- Create: `.gitignore`

- [x] Configure plugin repositories, dependency repositories, root project name, Android plugin, and Gradle defaults.

### Task 2: Android Module

**Files:**
- Create: `app/build.gradle.kts`
- Create: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/res/values/strings.xml`
- Create: `app/src/main/res/values/styles.xml`

- [x] Define five flavors: `arm64`, `arm32`, `amd64`, `armAll`, and `universal`.
- [x] Add `compileOnly("io.github.libxposed:api:102.0.0")`.
- [x] Set Java 21 compile options.

### Task 3: LSPosed Module Metadata and Entry

**Files:**
- Create: `app/src/main/java/com/LRFP/juniorMiddleFlashback/MainHook.java`
- Create: `app/src/main/resources/META-INF/xposed/java_init.list`
- Create: `app/src/main/resources/META-INF/xposed/scope.list`
- Create: `app/src/main/resources/META-INF/xposed/module.prop`

- [x] Implement a direct `XposedModule` subclass.
- [x] Declare `com.android.phone` scope.
- [x] Avoid reflection, dynamic loading, and legacy Xposed APIs.

### Task 4: CI and Verification

**Files:**
- Create: `.github/workflows/build.yml`
- Create: `scripts/verify_repository.sh`

- [x] Trigger on push, pull request, and manual dispatch.
- [x] Use `actions/upload-artifact@v7` with `archive: false`.
- [x] Verify expected files, metadata, workflow triggers, and dynamic API ban.
