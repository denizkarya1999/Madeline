# CLAUDE.md

Guidance for Claude Code when working in this repository. The README is the full reference
for what the app does (features, the inference pipeline, storage). This file covers what you
need to build, test and change the code safely.

## What this is

Madeline is a native Android app (Kotlin, Android Views with View Binding) for a gesture
recognition project. It finds a raised fingertip with a YOLO26-based Finger Recognition Model,
follows it, and reads what it writes in the air with a ResNet-50-based Handwriting Recognition
Model. Both models are TorchScript files in the app and run on the phone with PyTorch Mobile.

- Application ID and namespace: `com.developer27.madeline`
- SDK levels: min 29, target 34, compile 34
- Build: Gradle 8.9 (wrapper), Android Gradle Plugin 8.7.1, Kotlin 2.1.21

## Commands

```bash
./gradlew testReleaseUnitTest         # unit tests, run on the computer
./gradlew assembleRelease             # release APK in app/build/outputs/apk/release/
./gradlew connectedDebugAndroidTest   # tests that need a connected phone
```

- Use JDK 17 or 21. Gradle 8.9 does not run on newer JDKs.
- The Android SDK location comes from `local.properties` (`sdk.dir=...`), which is not committed.
- Run one unit test class with
  `./gradlew testReleaseUnitTest --tests "com.developer27.madeline.inference.AirWritingTest"`.

## Where things are

- `app/src/main/java/com/developer27/madeline/`: the activities at the top level, then
  `camera/`, `datacollection/`, `inference/`, `localfile/` and `trigger/`. The README's
  "Project structure" section describes every file in one line.
- `app/src/main/assets/`: the two models and the handwriting labels file.
- `app/src/test/`: unit tests for logic that needs neither Android nor PyTorch.
- `app/src/androidTest/`: tests that run on a phone (handwriting model, triggers, smoothing,
  Local File Inference).

## Things to know before changing code

- **No emulator.** PyTorch's library is packaged for `arm64-v8a` only, so the app does not run
  on x86 emulators. Anything that runs a model can only be tested on a phone. Keep new logic
  free of Android and PyTorch types where you can, so a unit test in `app/src/test/` covers it.
- **The app is offline.** The manifest asks for the camera permission only. Do not add the
  internet permission or any network call.
- **Storage goes through `MediaStore`** (scoped storage). Do not add a storage permission.
- **Model files.** `.gitignore` ignores all model weights except the two shipped models in
  `app/src/main/assets/`. The handwriting model is 95 MB. Do not add other weights, and do not
  replace a shipped model without being asked.
- **Signing.** `keystore.properties` is never committed. Without it the release build is
  unsigned, and it must never fall back to the debug key.
- **Debug builds** use the application ID `com.developer27.madeline.debug`, so the on-phone
  tests install next to the released app.

## Releasing a version

The version is in two places that must agree: `versionCode` and `versionName` in
`app/build.gradle.kts`, and the table at the top of `README.md`. The history follows one
pattern for each version: a commit that adds the feature ("Add ... as version 1.5"), then a
commit that updates the README and the pictures in `Screenshots/` for that version.

## Writing style

The README, code comments and commit messages are written in plain, complete sentences.
Commit subjects are in the imperative and sentence case, for example
"Add triggers, smoothing and Local File Inference as version 1.4". When behavior changes,
update the matching section of the README in the same piece of work.
