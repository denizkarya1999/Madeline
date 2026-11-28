<p align="center">
  <img src="docs/icon.svg" width="128" height="128" alt="Madeline icon: a tabby cat">
</p>

<h1 align="center">Madeline</h1>

<p align="center"><em>Let AI understand your gestures.</em></p>

Madeline is a lightweight native Android app for a gesture recognition project. It collects
the data for the project's two models, runs the first of them on the phone, and reads what a
finger writes in the air:

- it records the **videos** used to train a YOLO26-based Finger Recognition Model;
- it runs that model on the live camera preview, follows the fingertip, and saves the
  **trajectories** used to train a ResNet-50-based Gesture Recognition Model;
- its **Inference mode** shows the detected fingertip and the tracked trajectory live, and
  reads a letter or a digit drawn in the air (**air writing**).

Two parts are not implemented yet. Classifying a trajectory as a gesture with ResNet-50 has
to wait for that model, which has not been trained: the app predicts no gestures and
simulates none. And the written text does not set anything off yet: its trigger is a
placeholder.

| | |
|---|---|
| **Version** | 1.3 (version code 4) |
| **Application ID** | `com.developer27.madeline` |
| **Target device** | Google Pixel 8a (runs on 64-bit ARM phones with Android 10 or newer) |
| **Developer** | Deniz K. Acikbas |
| **Developed for** | ECE 574 - Final Project |
| **Website** | <https://denizkarya1999.github.io/> |

## Contents

- [Motivation](#motivation)
- [Features](#features)
- [Inference pipeline](#inference-pipeline)
- [Screenshots](#screenshots)
- [Installation](#installation)
- [Data collection](#data-collection)
- [Storage and transfer](#storage-and-transfer)
- [Building from source](#building-from-source)
- [Technology stack](#technology-stack)
- [Project structure](#project-structure)
- [Roadmap](#roadmap)
- [Madeline the cat](#madeline-the-cat)
- [Developer](#developer)
- [Acknowledgment](#acknowledgment)

## Motivation

A gesture drawn in the air with a finger is easy for a person to read and hard for a phone to
read. The project behind Madeline splits the problem in two:

1. **Find the finger.** A YOLO26-based Finger Recognition Model detects and localizes the
   fingertip in each camera frame.
2. **Read the movement.** The fingertip positions across frames form a trajectory, and a
   ResNet-50-based Gesture Recognition Model classifies that trajectory as a gesture.

Both models need data before they can be trained. Madeline 1.0 collected the videos for the
first model. That model is now trained, and since version 1.1 Madeline runs it on the phone
to collect the trajectories for the second. Version 1.2 ships the model retrained on pictures
of several thousand more people.

A tracked fingertip can do more than draw gestures. Version 1.3 adds air writing: the path
of the fingertip is given to a handwriting recognition model, which reads it as a letter or
a digit.

## Features

### Data Collection mode

- **Live camera preview**, shown in full with the camera's own aspect ratio, so what you see
  is exactly what is recorded.
- **Two kinds of data**, changed with one button: finger videos for the Finger Recognition
  Model, or gesture trajectories for the Gesture Recognition Model.
- **Video recording** with a single Record Video / Stop Video button.
- **Trajectory recording** with a single Start Tracking / Stop Tracking button. The Finger
  Recognition Model outlines the fingertip in the preview and the path it takes is drawn as
  you move. Each trajectory is saved under a **gesture label** you choose.
- **Status and elapsed time** on screen (`READY`, `REC` or `TRACKING` with a running timer).
- **Zoom in and out** with on-screen buttons (tap for one step, hold to keep zooming) and a
  zoom level readout.
- **Front and rear cameras**, switched with one button.
- **Dedicated folders** with unique, timestamp-based file names, and a message that confirms
  each save.
- **Upright recordings** however the phone is held, using the phone's orientation sensor.
- **Camera permission handling**, including a clear prompt when access is denied.
- **Lifecycle handling**: leaving the app saves the recording or trajectory in progress and
  releases the camera; coming back restores the preview.

### Inference mode

- **Live finger detection**: the Finger Recognition Model runs on the camera preview, and
  the fingertip is outlined with the model's confidence.
- **Start Tracking / Stop Tracking**: the path of the fingertip is drawn over the preview.
- **Trajectory visualization**: after Stop Tracking the trajectory is shown as the
  224 x 224 image the Gesture Recognition Model will take as input.
- **Air writing**: between Start Tracking and Stop Tracking you draw one capital letter or
  one digit in the air. Stop Tracking reads it and adds it to the written text at the top of
  the preview. Whether it is a letter or a digit is decided by the handwriting model, not by
  a switch. Closing your hand lifts the pen, so a letter can have more than one stroke.
- **Several letters or digits at once**, as an option: with the switch on, one trajectory
  may hold a string such as `CALL` or `123`.
- **Delete and Clear** for the written text: take back the last character, or all of it.
- **Trigger for the written text**: a placeholder, marked "under development". Nothing is
  done with the written text yet.
- **Model availability**: which of the three models are on the phone. The Finger Recognition
  Model ships with the app, the handwriting model is downloaded the first time, and the
  Gesture Recognition Model does not exist yet.
- **Predicted gesture and confidence score** stay empty until the Gesture Recognition Model
  exists.

### Also in the app

- **Options** screen with shortcuts to the folders the videos and trajectories are saved in.
- **About** screen with the version, developer and website, and photos of Madeline, the cat
  the app is named after.
- **Tabby cat adaptive launcher icon** drawn after Madeline, with a monochrome version for
  themed icons.

### Planned

- **Gesture classification** with the ResNet-50-based Gesture Recognition Model, once it is
  trained on the collected trajectories.
- **Trigger for the written text** (shown in Inference mode as "under development"): what
  the app does with what was written.
- **Local File Inference** (shown under Options as "under development"):
  - YOLO26-based Finger Recognition Model: finger detection in local images or videos.
  - ResNet-50-based Gesture Recognition Model: gesture classification from local trajectory
    representations.

## Inference pipeline

```mermaid
flowchart LR
    A[Camera frames] --> B[YOLO26-based<br>Finger Recognition Model]
    B -->|fingertip position<br>per frame| C[Tracker]
    C -->|trajectory between<br>Start and Stop Tracking| D[Trajectory<br>image]
    D -.-> E[ResNet-50-based<br>Gesture Recognition Model]
    E -.-> F[Gesture +<br>confidence score]
    C -->|the same<br>trajectory| G[Pen strokes]
    G --> H[ML Kit Digital Ink<br>Recognition Model]
    H -->|letter or digit| I[Written text]
    I -.-> J[Trigger]
```

The stages with solid arrows run in the app. The dashed parts are not implemented yet.

1. **Finger detection.** The
   [Madeline - Finger Tip Recognition Model](https://huggingface.co/denizkaryaacikbas/Madeline-Finger-Tip-Recognition-Model)
   is a YOLO26n detector with one class, `Finger`: a box around the tip of a raised index
   finger. It was trained on two datasets together: the
   [Madeline - Finger Tip Recognition Dataset](https://huggingface.co/datasets/denizkaryaacikbas/Madeline-Finger-Tip-Recognition-Dataset),
   which was made from videos recorded with Madeline 1.0, and its
   [HaGRID Extension](https://huggingface.co/datasets/denizkaryaacikbas/Madeline-Finger-Tip-Recognition-Dataset-HaGRID-Extension),
   15,460 pictures of 10,600 other people cut from the public HaGRID dataset and labelled
   with the same rule. The app ships the TorchScript
   export (`madeline_finger_recognition_model.pt`, 10 MB) and runs it with PyTorch Mobile.
   Each frame is scaled to 360 x 640, padded with grey to the 384 x 640 input, and the most
   confident of the model's candidate boxes is the fingertip if its score is at least 0.25.
2. **Tracking.** Between Start Tracking and Stop Tracking the centre of the fingertip box
   is collected from every frame the model has looked at. A frame without a finger adds
   nothing; the path continues at the next frame that shows one.
3. **Trajectory image.** The path is drawn on a black 224 x 224 image, the input size of
   ResNet-50. It keeps its proportions, is centred and scaled to fill the image, so the same
   gesture gives the same image wherever in the frame, and however large, it was drawn. Its
   colour runs from blue at the start to yellow at the end, which keeps the direction of the
   movement in the image: without it a swipe to the left and a swipe to the right would look
   the same.
4. **Gesture classification.** The ResNet-50-based Gesture Recognition Model will take that
   image. It has not been trained yet.
5. **Air writing.** The same trajectory is also read as handwriting, in the way of RoFin
   (see [Acknowledgment](#acknowledgment)): one letter or digit between Start Tracking and
   Stop Tracking, each added to the written text. The finger is the pen. When the Finger
   Recognition Model has not seen the fingertip for more than half a second, because the
   hand closed or left the picture, the pen is lifted and the next position begins a new
   stroke. The strokes go to the Digital Ink Recognition model of Google's
   [ML Kit](https://developers.google.com/ml-kit/vision/digital-ink-recognition) for
   English, together with the text written so far. The model's first reading that is a
   letter or a digit is taken, so the model decides which of the two it is, and letters are
   given as capitals. With **Several letters or digits at once** switched on, a reading may
   be a string such as `CALL` or `123`. A path smaller than 5% of the frame is a finger held
   still and is not read.
6. **Trigger.** What the written text sets off. It is not implemented: the app shows a
   placeholder.

On the validation images of the two datasets the Finger Recognition Model reaches a precision
of 0.97, a recall of 0.96 and a mAP50 of 0.98. Tested the way the app uses it, it finds all 79
fingertips in the test frames recorded with Madeline and 1,251 of 1,286 (97%) in test pictures
of 1,013 people it has never seen. The model of version 1.1, trained on the recorded frames
alone, found 519 of those 1,286 (40%). The
[model card](https://huggingface.co/denizkaryaacikbas/Madeline-Finger-Tip-Recognition-Model)
has the details.

Air writing was measured on a Pixel 8a with writing drawn by rule: the 26 capitals and the
10 digits as strokes, each at three speeds, at the 7.5 positions a second the phone follows
a finger with. It is not the writing of a real hand.

- **One character, pen lifted between its strokes:** the 34 characters other than I and O
  were read right every time (102 of 102).
- **One character, finger in the picture all the time:** 94 of 102. The way from one stroke
  to the next is then part of the writing, and E, H, Q and 5 are misread.
- **I and O:** a stroke down is both I and 1, a circle both O and 0. Alone, the model mostly
  reads them as the digits. After letters it reads them as letters: spelled one character at
  a time, `HELLO` and `NO` come out right, and so do `2026` and `100`.
- **Several at once:** 14 strings, among them `CALL`, `123` and `MADELINE`, were all read
  right at all three speeds with the pen lifted between the characters (42 of 42), and about
  half of them without pen lifts.

This is why the screen asks you to close your hand to lift the pen.

The code for these stages is in
[`inference/`](app/src/main/java/com/developer27/madeline/inference), and
[`InferencePipeline.kt`](app/src/main/java/com/developer27/madeline/inference/InferencePipeline.kt)
lists the stages and what stands behind each.

## Screenshots

| Data Collection: finger videos | Recording | Data Collection: gesture trajectories |
|:---:|:---:|:---:|
| <img src="Screenshots/01-data-collection.png" width="240" alt="Data Collection mode with the live preview"> | <img src="Screenshots/02-recording.png" width="240" alt="Recording in progress with the REC timer"> | <img src="Screenshots/03-gesture-data-collection.png" width="240" alt="Data Collection for the Gesture Recognition Model, with the gesture label"> |

| Inference | Options | About |
|:---:|:---:|:---:|
| <img src="Screenshots/04-inference.png" width="240" alt="Inference mode with the live preview, the air writing hint and the results panel"> | <img src="Screenshots/05-options.png" width="240" alt="Options screen"> | <img src="Screenshots/06-about.png" width="240" alt="About screen"> |

The screenshots were taken on a Google Pixel 8a. The preview is dark in them because the
phone was lying on a desk, camera down, so no finger is in view.

## Installation

1. Download the APK from the
   [latest release](https://github.com/denizkarya1999/Madeline/releases/latest). The file is
   named `Install Madeline <version>.apk`. GitHub replaces the spaces in file names with
   dots, so version 1.3 arrives as `Install.Madeline.1.3.apk`.
2. Install it in one of two ways:
   - **On the phone:** open the downloaded file and allow installation from that source when
     Android asks.
   - **From a computer with ADB:**
     ```bash
     adb install -r Install.Madeline.1.3.apk
     ```
3. Open Madeline and allow camera access.
4. For air writing, open **Inference** once while the phone is online. The handwriting model
   (about 20 MB) is downloaded then; the last line of the screen changes from
   `Downloading…` to `Available`. Everything else works without a connection.

Madeline needs a 64-bit ARM phone with Android 10 or newer.

### Permissions and privacy

The camera is the only permission Madeline asks you for. Videos are recorded without audio,
and videos and trajectories are saved through Android's media store, so it needs neither the
microphone nor a storage permission.

Since version 1.3 the app also has internet access, which Android gives an app without
asking. It is there for air writing, which uses Google's ML Kit:

- ML Kit downloads its handwriting model from Google the first time Inference mode is
  opened, and may fetch updates of it later.
- ML Kit sends Google figures on how it is used and how it performs in the app. The
  [ML Kit terms](https://developers.google.com/ml-kit/terms) describe them.
- ML Kit's downloader brings four more permissions with it: seeing the network state,
  keeping the phone awake, starting at boot and running a foreground service. They let a
  download go on, or start again, when the app is not open.

Finger detection and the reading of the writing both run on the phone. Madeline itself
sends nothing anywhere: the videos, the trajectories and the written text stay on the phone.

Updating with `adb install -r` or by opening a newer APK keeps your recordings and app data.

## Data collection

The main screen is the Data Collection mode. The blue button at the bottom changes what is
collected: **Collect Gesture Data** switches to trajectories, **Collect Finger Videos**
switches back to videos. The label at the top of the preview shows which one is active.

### Videos for the Finger Recognition Model

1. Frame the hand. Use **+** and **-** to zoom and **Switch Camera** to change between the
   rear and front cameras.
2. Tap **Record Video**. The status changes to `REC` and the timer starts.
3. Tap **Stop Video**. A message confirms the file name and folder.

Each recording is an MP4 file (H.264 video, 1920x1080 at 30 frames per second where the
camera supports it, about 16 Mbit/s, no audio).

To prepare a dataset, copy the videos to a computer (see below), extract frames, and annotate
the finger in each frame. For example, to extract five frames per second with
[FFmpeg](https://ffmpeg.org/):

```bash
ffmpeg -i Madeline_20261127_143015_042.mp4 -vf fps=5 frames/143015_%05d.jpg
```

Annotation and automatic labeling are not part of Madeline.

### Trajectories for the Gesture Recognition Model

1. Tap **Collect Gesture Data**. The Finger Recognition Model starts looking at the preview:
   the status shows whether it sees a finger, and the fingertip is outlined.
2. Tap **Gesture label** and type the name of the gesture you are about to draw, for example
   `Circle`.
3. Hold up your index finger, tap **Start Tracking**, and draw the gesture in the air. The
   path is drawn over the preview.
4. Tap **Stop Tracking**. A message confirms the folder the trajectory was saved to.

Every trajectory is saved as two files with the same name:

- a **PNG image**, 224 x 224 pixels, the trajectory as the Gesture Recognition Model will
  take it (see [Inference pipeline](#inference-pipeline));
- a **CSV file** with the tracked points, one line for each frame the finger was found in,
  so the trajectories can be drawn again in another way later:

  ```
  time_ms,x,y,confidence,frame_width,frame_height
  0,540.0,480.0,0.912,1080,1920
  133,551.4,472.8,0.907,1080,1920
  ```

  `x` and `y` are the centre of the fingertip in pixels of the upright camera frame, whose
  size is in the last two columns. `time_ms` counts from the first point.

The files of each gesture label go into a folder of their own, the layout image
classification training expects. A trajectory needs at least two points; if no finger was
tracked, nothing is saved.

## Storage and transfer

| | Videos | Trajectory images | Trajectory points |
|---|---|---|---|
| **Folder on the phone** | `Movies/Madeline/Data Collection/Finger-Recognition` | `Pictures/Madeline/Data Collection/Gesture-Recognition/<label>` | `Documents/Madeline/Data Collection/Gesture-Recognition/<label>` |
| **File name** | `Madeline_<yyyyMMdd>_<HHmmss>_<ms>.mp4` | `Madeline_<label>_<yyyyMMdd>_<HHmmss>_<ms>.png` | `Madeline_<label>_<yyyyMMdd>_<HHmmss>_<ms>.csv` |
| **Format** | MP4, H.264 video, no audio | PNG, 224 x 224 | CSV text |

All three folders are under `/sdcard`. Android keeps videos, images and other files under
different top folders, which is why the two halves of a trajectory are in `Pictures` and in
`Documents`.

The files are ordinary media files. Videos and images show up in Google Photos, everything
shows up in the Files app, and all of it stays on the phone when Madeline is updated or
uninstalled.

**Find them on the phone.** In Madeline, open **Options** and tap **Finger Recognition
videos** or **Gesture Recognition trajectories**, or open the Files app and go to the folder
under *Internal storage*.

**Copy them with ADB.**

```bash
adb pull "/sdcard/Movies/Madeline/Data Collection/Finger-Recognition" ./finger-recognition-videos
```

```bash
adb pull "/sdcard/Pictures/Madeline/Data Collection/Gesture-Recognition" ./gesture-recognition-images
```

```bash
adb pull "/sdcard/Documents/Madeline/Data Collection/Gesture-Recognition" ./gesture-recognition-points
```

**Copy them over USB.** Connect the phone, choose *File transfer* in the USB notification,
then open the folders under *Internal shared storage* on the computer.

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

The APK is written to `app/build/outputs/apk/release/`. It is about 38 MB, nearly all of it
PyTorch's library, the Finger Recognition Model and ML Kit's library. PyTorch's library is
packaged for 64-bit ARM only, so the app does not run on x86 emulators.

ML Kit runs on Android only, so the test of the handwriting model runs on a phone. Connect
one with USB debugging on and an internet connection, then run:

```bash
./gradlew connectedDebugAndroidTest
```

The test installs a debug build under its own application ID (`com.developer27.madeline.debug`),
next to the app, lets it download the handwriting model, and removes it again afterwards.

The Finger Recognition Model is part of the repository, in `app/src/main/assets/`. It is
licensed under AGPL-3.0, because it is trained from Ultralytics YOLO26 weights.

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
| On-device inference | PyTorch Mobile (`org.pytorch:pytorch_android` 2.1.0) running a TorchScript model, 64-bit ARM |
| Finger Recognition Model | Ultralytics YOLO26n, one class, 384 x 640 input |
| Handwriting recognition | ML Kit Digital Ink Recognition (`com.google.mlkit:digital-ink-recognition` 19.0.0), English model, downloaded on first use |
| Storage | `MediaStore` (scoped storage, no storage permission) |
| Options screen | AndroidX Preference |
| Build | Gradle 8.9, Android Gradle Plugin 8.7.1, Kotlin 2.1.21 |
| SDK levels | min 29, target 34, compile 34 |
| Tests | JUnit 4 on the computer; AndroidX Test on a phone for the handwriting model |

Madeline follows the architecture, camera components and visual style of its sibling app
Xemplate, without Xemplate's manual shutter speed and ISO controls.

## Project structure

```
app/src/main/java/com/developer27/madeline/
├── MainActivity.kt              Data Collection mode: preview, videos, trajectories, zoom
├── InferenceActivity.kt         Inference mode: live detection, tracking, air writing, results
├── SettingsActivity.kt          Options, including Local File Inference placeholders
├── AboutMadelineActivity.kt     About screen
├── camera/
│   ├── CameraHelper.kt          Opening, closing and switching cameras, preview, zoom
│   ├── RecorderHelper.kt        Video recording
│   └── CaptureSettings.kt       Video size, bit rate, zoom and orientation rules
├── datacollection/
│   ├── RecordingFiles.kt        Videos: folder and file names
│   ├── VideoStore.kt            Videos: creating and publishing the files
│   ├── TrajectoryFiles.kt       Trajectories: folders, file names, labels, CSV
│   └── TrajectoryStore.kt       Trajectories: saving the image and the points
└── inference/
    ├── InferencePipeline.kt     The stages of the pipeline and their data
    ├── FingerModel.kt           Input and output of the Finger Recognition Model
    ├── FingerRecognition.kt     Running the model with PyTorch Mobile
    ├── LiveFingerDetection.kt   Running it on the camera preview, frame after frame
    ├── FingerTracking.kt        Detection, overlay and trajectory for one screen
    ├── FingerOverlayView.kt     Fingertip box and path drawn over the preview
    ├── TrajectoryRecorder.kt    Collecting the trajectory and laying it out in the image
    ├── TrajectoryImage.kt       Drawing the 224 x 224 trajectory image
    ├── AirWriting.kt            Air writing: pen strokes from the trajectory, what was written
    └── HandwritingRecognition.kt  Downloading and running ML Kit's handwriting model

app/src/main/assets/
└── madeline_finger_recognition_model.pt   The Finger Recognition Model (TorchScript)

app/src/test/                    Unit tests, run on the computer
app/src/androidTest/             The test of the handwriting model, run on a phone

Screenshots/                     Screenshots used in this README
docs/icon.svg                    The app icon as an SVG
```

## Roadmap

- [x] **1.0** Video data collection for the YOLO26-based Finger Recognition Model
- [x] Train the YOLO26-based Finger Recognition Model on the collected videos and export it
      for on-device use
- [x] **1.1** Finger detection on live camera frames, with detection visualization
- [x] **1.1** Finger tracking between Start Tracking and Stop Tracking, with trajectory
      visualization
- [x] **1.1** Trajectory data collection for the ResNet-50-based Gesture Recognition Model
- [x] **1.2** Finger Recognition Model retrained on the collected frames together with
      pictures of 10,600 more people (HaGRID extension)
- [x] **1.3** Air writing in Inference mode: one letter or digit between Start Tracking and
      Stop Tracking, read by a handwriting recognition model, with several at once as an
      option
- [ ] Trigger for the written text
- [ ] Train the ResNet-50-based Gesture Recognition Model on trajectory images
- [ ] Gesture classification with predicted gesture and confidence score
- [ ] Local File Inference for images, videos and trajectory representations

## Madeline the cat

The app is named after Madeline, a grey and white tabby cat. The launcher icon is drawn
after her, and her photos are on the About screen.

## Developer

**Deniz K. Acikbas** · <https://denizkarya1999.github.io/>

## Acknowledgment

Madeline was developed for the **ECE 574 - Final Project**.

The Finger Recognition Model was trained in part on pictures from
[HaGRIDv2](https://github.com/hukenovs/hagrid) (Nuzhdin, Nagaev, Sautin, Kapitanov and
Kvanchiani, 2024), which is distributed under the
[HaGRID public license](https://github.com/hukenovs/hagrid/blob/master/license/en_us.pdf).

Air writing is read with the
[Digital Ink Recognition](https://developers.google.com/ml-kit/vision/digital-ink-recognition)
API of Google's ML Kit, which is used under the
[ML Kit terms](https://developers.google.com/ml-kit/terms). The way it works, one letter or
digit between Start Tracking and Stop Tracking, follows RoFin (Xiao Zhang et al., MobiSys
2023).
