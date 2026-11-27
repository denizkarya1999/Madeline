<p align="center">
  <img src="docs/icon.svg" width="128" height="128" alt="Madeline icon: a tabby cat">
</p>

<h1 align="center">Madeline</h1>

<p align="center"><em>Let AI understand your gestures.</em></p>

Madeline is a lightweight native Android app for a gesture recognition project. Version 1.0
is the **data collection tool**: it records the videos used to train a YOLO26-based Finger
Recognition Model. The inference side of the project (finger detection, trajectory tracking
and gesture classification with ResNet-50) is laid out in the app as clearly labeled
placeholders and is not implemented yet.

| | |
|---|---|
| **Version** | 1.0 (version code 1) |
| **Application ID** | `com.developer27.madeline` |
| **Target device** | Google Pixel 8a (runs on Android 10 and newer) |
| **Developer** | Deniz K. Acikbas |
| **Developed for** | ECE 574 - Final Project |
| **Website** | <https://denizkarya1999.github.io/> |

## Contents

- [Motivation](#motivation)
- [Features](#features)
- [Planned inference pipeline](#planned-inference-pipeline)
- [Screenshots](#screenshots)
- [Installation](#installation)
- [Data collection](#data-collection)
- [Video storage and transfer](#video-storage-and-transfer)
- [Building from source](#building-from-source)
- [Technology stack](#technology-stack)
- [Project structure](#project-structure)
- [Roadmap](#roadmap)
- [In memory of Madeline](#in-memory-of-madeline)
- [Developer](#developer)
- [Acknowledgment](#acknowledgment)

## Motivation

A gesture drawn in the air with a finger is easy for a person to read and hard for a phone to
read. The project behind Madeline splits the problem in two:

1. **Find the finger.** A YOLO26-based Finger Recognition Model detects and localizes the
   finger in each camera frame.
2. **Read the movement.** The finger positions across frames form a trajectory, and a
   ResNet-50-based Gesture Recognition Model classifies that trajectory as a gesture.

Both models need data before they can be trained. Madeline 1.0 covers the first step of that
work: collecting consistent, good-quality videos of fingers on the same phone that will later
run the models.

## Features

### Implemented in 1.0

- **Live camera preview**, shown in full with the camera's own aspect ratio, so what you see
  is exactly what is recorded.
- **Video recording** with a single Record Video / Stop Video button.
- **Recording status and elapsed time** on screen (`READY`, or `REC` with a running timer).
- **Zoom in and out** with on-screen buttons (tap for one step, hold to keep zooming) and a
  zoom level readout.
- **Front and rear cameras**, switched with one button.
- **Dedicated recordings folder**: videos are saved to
  `Movies/Madeline/Data Collection/Finger-Recognition` with unique, timestamp-based file
  names, and a message confirms each save.
- **Upright recordings** however the phone is held, using the phone's orientation sensor.
- **Camera permission handling**, including a clear prompt when access is denied.
- **Lifecycle handling**: leaving the app saves the recording in progress and releases the
  camera; coming back restores the preview.
- **Options** screen with a shortcut to the recordings folder.
- **About** screen with the version, developer and website, and photos in memory of
  Madeline.
- **Tabby cat adaptive launcher icon** drawn after Madeline, with a monochrome version for
  themed icons.

### Planned (placeholders only in 1.0)

These appear in the app as disabled controls or dashed "under development" panels. None of
them does anything yet, and the app contains no models, no inference engine and no simulated
predictions.

- **Trajectory data collection** for the ResNet-50-based Gesture Recognition Model.
- **Inference mode**: live preview, Start Tracking / Stop Tracking, finger detection
  visualization, trajectory visualization, predicted gesture, confidence score and model
  availability.
- **Local File Inference** (under Options):
  - YOLO26-based Finger Recognition Model: finger detection in local images or videos.
  - ResNet-50-based Gesture Recognition Model: gesture classification from local trajectory
    representations.

## Planned inference pipeline

```mermaid
flowchart LR
    A[Camera frames] --> B[YOLO26-based<br>Finger Recognition Model]
    B -->|finger position<br>per frame| C[Tracker]
    C -->|trajectory between<br>Start and Stop Tracking| D[Trajectory<br>representation]
    D --> E[ResNet-50-based<br>Gesture Recognition Model]
    E --> F[Gesture +<br>confidence score]
```

1. The **YOLO26-based Finger Recognition Model** detects and localizes the finger in camera
   frames.
2. A **tracking component** builds the finger trajectory across consecutive frames between
   Start Tracking and Stop Tracking.
3. The trajectory is **visualized and converted** into a representation suitable for
   ResNet-50.
4. The **ResNet-50-based Gesture Recognition Model** classifies the gesture.

The contract for these stages already exists in
[`inference/InferencePipeline.kt`](app/src/main/java/com/developer27/madeline/inference/InferencePipeline.kt)
as plain interfaces with no implementation behind them.

## Screenshots

| Data Collection | Recording | Options |
|:---:|:---:|:---:|
| <img src="Screenshots/01-data-collection.png" width="240" alt="Data Collection mode with the live preview"> | <img src="Screenshots/02-recording.png" width="240" alt="Recording in progress with the REC timer"> | <img src="Screenshots/05-options.png" width="240" alt="Options screen"> |

| Inference (placeholder) | Inference results (placeholder) | About |
|:---:|:---:|:---:|
| <img src="Screenshots/03-inference-placeholder.png" width="240" alt="Inference mode placeholder"> | <img src="Screenshots/04-inference-results-placeholder.png" width="240" alt="Inference results placeholder"> | <img src="Screenshots/06-about.png" width="240" alt="About screen"> |

The screenshots were taken on a Google Pixel 8a. The preview is dark in them because the
phone was lying on a desk, camera down.

## Installation

1. Download **Install Madeline 1.0.apk** from the
   [latest release](https://github.com/denizkarya1999/Madeline/releases/latest). GitHub
   replaces the spaces in file names with dots, so the file arrives as
   `Install.Madeline.1.0.apk`.
2. Install it in one of two ways:
   - **On the phone:** open the downloaded file and allow installation from that source when
     Android asks.
   - **From a computer with ADB:**
     ```bash
     adb install -r Install.Madeline.1.0.apk
     ```
3. Open Madeline and allow camera access.

Madeline needs Android 10 or newer. It asks for the camera permission only: videos are
recorded without audio and saved through Android's media store, so it needs neither the
microphone nor a storage permission.

Updating with `adb install -r` or by opening a newer APK keeps your recordings and app data.

## Data collection

Version 1.0 collects videos for the **YOLO26-based Finger Recognition Model**.

1. Open Madeline. The main screen is the Data Collection mode.
2. Frame the hand. Use **+** and **-** to zoom and **Switch Camera** to change between the
   rear and front cameras.
3. Tap **Record Video**. The status changes to `REC` and the timer starts.
4. Tap **Stop Video**. A message confirms the file name and folder.

Each recording is an MP4 file (H.264 video, 1920x1080 at 30 frames per second where the
camera supports it, about 16 Mbit/s, no audio).

To prepare a dataset, copy the videos to a computer (see below), extract frames, and annotate
the finger in each frame. For example, to extract five frames per second with
[FFmpeg](https://ffmpeg.org/):

```bash
ffmpeg -i Madeline_20261127_143015_042.mp4 -vf fps=5 frames/143015_%05d.jpg
```

Annotation, automatic labeling and trajectory recording are not part of Madeline 1.0.

## Video storage and transfer

| | |
|---|---|
| **Folder on the phone** | `Movies/Madeline/Data Collection/Finger-Recognition` |
| **Full path** | `/sdcard/Movies/Madeline/Data Collection/Finger-Recognition` |
| **File name** | `Madeline_<yyyyMMdd>_<HHmmss>_<milliseconds>.mp4`, for example `Madeline_20261127_143015_042.mp4` |
| **Format** | MP4, H.264 video, no audio |

The recordings are ordinary media files. They show up in Google Photos and in the Files app,
and they stay on the phone when Madeline is updated or uninstalled.

**Find them on the phone.** In Madeline, open **Options** and tap **Finger Recognition
videos**, or open the Files app and go to
*Internal storage > Movies > Madeline > Data Collection > Finger-Recognition*.

**Copy them with ADB.**

```bash
adb pull "/sdcard/Movies/Madeline/Data Collection/Finger-Recognition" ./finger-recognition-videos
```

**Copy them over USB.** Connect the phone, choose *File transfer* in the USB notification,
then open *Internal shared storage/Movies/Madeline/Data Collection/Finger-Recognition* on the
computer.

## Building from source

Requirements:

- JDK 17 or 21 (Gradle 8.9 does not run on newer JDKs)
- Android SDK with platform 34 and build-tools 34.0.0
- A `local.properties` file with `sdk.dir=/path/to/Android/Sdk` (Android Studio creates it)

```bash
git clone https://github.com/denizkarya1999/Madeline.git
cd Madeline
./gradlew testReleaseUnitTest   # unit tests
./gradlew assembleRelease       # release APK
```

The APK is written to `app/build/outputs/apk/release/`.

### Release signing

The release build is signed with the key described in `keystore.properties`, a file that is
never committed. To sign your own build, copy
[`keystore.properties.example`](keystore.properties.example) to `keystore.properties` and
fill in your keystore details. Without that file the build produces an unsigned
`app-release-unsigned.apk`; it is never signed with the debug key.

## Technology stack

| Area | Choice |
|---|---|
| Language | Kotlin |
| UI | Android Views with View Binding, Material 3 theme |
| Camera | Camera2 API with a `TextureView` preview |
| Recording | `MediaRecorder` (H.264 in MP4) |
| Storage | `MediaStore` (scoped storage, no storage permission) |
| Options screen | AndroidX Preference |
| Build | Gradle 8.9, Android Gradle Plugin 8.7.1, Kotlin 1.9.22 |
| SDK levels | min 29, target 34, compile 34 |
| Tests | JUnit 4 |

Madeline follows the architecture, camera components and visual style of its sibling app
Xemplate, without Xemplate's manual shutter speed and ISO controls. It bundles no machine
learning libraries.

## Project structure

```
app/src/main/java/com/developer27/madeline/
├── MainActivity.kt              Data Collection mode: preview, recording, zoom, camera switch
├── InferenceActivity.kt         Inference mode (placeholder screen)
├── SettingsActivity.kt          Options, including Local File Inference placeholders
├── AboutMadelineActivity.kt     About screen
├── camera/
│   ├── CameraHelper.kt          Opening, closing and switching cameras, preview, zoom
│   ├── RecorderHelper.kt        Video recording
│   └── CaptureSettings.kt       Video size, bit rate, zoom and orientation rules
├── datacollection/
│   ├── RecordingFiles.kt        Recordings folder and file names
│   └── VideoStore.kt            Creating and publishing video files
└── inference/
    └── InferencePipeline.kt     Interfaces for the future inference pipeline

Screenshots/                     Screenshots used in this README
docs/icon.svg                    The app icon as an SVG
```

## Roadmap

- [x] **1.0** Video data collection for the YOLO26-based Finger Recognition Model
- [ ] Train the YOLO26-based Finger Recognition Model on the collected videos and export it
      for on-device use
- [ ] Finger detection on live camera frames, with detection visualization
- [ ] Finger tracking between Start Tracking and Stop Tracking, with trajectory visualization
- [ ] Trajectory data collection for the ResNet-50-based Gesture Recognition Model
- [ ] Train the ResNet-50-based Gesture Recognition Model on trajectory representations
- [ ] Gesture classification with predicted gesture and confidence score
- [ ] Local File Inference for images, videos and trajectory representations

## In memory of Madeline

This app is dedicated to Madeline, the grey and white tabby cat it is named after. The
launcher icon is drawn after her, and her photos are on the About screen.

## Developer

**Deniz K. Acikbas** · <https://denizkarya1999.github.io/>

## Acknowledgment

Madeline was developed for the **ECE 574 - Final Project**.
