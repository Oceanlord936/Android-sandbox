# Android Project Setup — Notes (Spring Boot → Android mapping)

Reference notes from getting oriented before building the Insole Scan sandbox app.

## File-by-file mapping (Spring Boot background → Android)

| Spring Boot | Android | Notes |
|---|---|---|
| `pom.xml` / `build.gradle` | `app/build.gradle.kts` | Same job: dependencies, plugins, build config. This is the file you'll edit constantly when adding CameraX / ARCore / OpenCV. |
| `<properties>` block w/ version vars | `gradle/libs.versions.toml` | Not runtime config — just a place to name version numbers once (e.g. `camerax = "1.4.0"`) so `build.gradle.kts` can reference them instead of hardcoding strings everywhere. Purely a build-time convenience. |
| `application.yaml` | **No real equivalent** | Spring's `application.yaml` is runtime config (DB strings, ports, active profile) read via `@Value`/`@ConfigurationProperties`, meant to change without recompiling per environment. Android has no "environment" concept the same way — one APK, one phone. Closest analog: **build variants/flavors** inside `build.gradle.kts` (e.g. debug build → local backend URL, release build → prod URL). Static UI strings/colors live in `res/values/` but that's theming, not backend config. |
| `web.xml` / nothing in modern Spring | `AndroidManifest.xml` | A deployment descriptor the OS reads. Not purely install-time — see below. |

## Build-time vs. install/run-time (the more precise split)

- **`build.gradle.kts` + `libs.versions.toml`** → **build-time only**. Read by Gradle while compiling. Never ship inside the final APK — they're the recipe, thrown away once the APK ("the dish") is produced.
- **`AndroidManifest.xml`** → **both build-time AND ships inside the APK**. Compiled into binary XML and packaged into the APK itself, then read again by:
  - **The Play Store / installer**, at install time — app name, icon, which Activity launches on tap, required hardware (`<uses-feature>`), which determines whether the Store even shows the app to a given device.
  - **The Android OS**, continuously at runtime — permission *declarations* (what the app is *allowed to request*, not an actual grant — the user still taps "Allow" via a runtime dialog you code separately), which Activity handles incoming intents, AR requirement level (`required` vs `optional`), etc.

Analogy: `build.gradle.kts`/`libs.versions.toml` = recipe for the chef, discarded once the dish is made. `AndroidManifest.xml` = an ingredient label baked into the dish itself — read by both the kitchen (build) and the diner's inspector (OS on the phone).

## Files rarely touched by hand

- Top-level `build.gradle.kts` (project root) — declares which plugins are available project-wide.
- `settings.gradle.kts` — declares modules (just `:app` for us) and dependency repositories.
- `gradle.properties`, `gradle/wrapper/` — Gradle plumbing (JVM memory, wrapper version).

## Core concepts to know before diving in

- **Kotlin basics** — null-safety (`?`), `val`/`var`, lambdas. Quick pickup coming from Java/Spring.
- **Activity lifecycle** — `onCreate`, `onResume`, `onPause`. Matters early: camera must be released in `onPause`.
- **Runtime permissions** — camera access needs a manifest declaration *and* a runtime request dialog triggered from Kotlin code.
- **Jetpack Compose** — new projects default to this (declarative UI, closer to React/SwiftUI) over old XML layouts.
- **Gradle sync loop** — the repeated workflow: edit `build.gradle.kts` → click "Sync Now" → import new library in Kotlin code → use it.

## Plan for testing the three libraries (Insole Scan project)

Test independently, in this order, before combining anything:

1. **CameraX** — get a live camera preview rendering with a runtime permission request. Foundational; everything else sits on top.
2. **ARCore** — run Google's official "Hello AR" sample (`google-ar/arcore-android-sdk`), place one anchor by tapping. Confirms the phone's pose tracking is good enough for the dome/dot-guidance mechanic.
3. **OpenCV** — test on a static photo first (no camera needed yet): run Canny edge detection / contour finding on a test image dropped into `res/drawable`. Lowest-risk, classical CV, safe to validate last.

Only after all three work independently → combine (CameraX feed → OpenCV frame analysis, ARCore anchor tracking alongside). That combination is the hardest engineering part of the whole project.

## Project creation checklist

- Android Studio → New Project → **Empty Activity (Compose)**
- Package name: reverse-domain style (e.g. `com.yourcompany.insolescan`)
- Min SDK: API 24 to start (revisit once ARCore device requirements are confirmed)
- Language: Kotlin, Build config: Kotlin DSL (`.kts`)
- **Checkpoint zero**: build/run the default template on your physical phone via USB debugging before adding any libraries — confirms the whole pipeline works end to end.
