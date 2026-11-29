<p align="center">
  <img src="docs/icon.svg" width="128" height="128" alt="Madeline icon: a tabby cat">
</p>

<h1 align="center">Madeline</h1>

<p align="center"><em>Let AI understand your gestures.</em></p>

Madeline is a lightweight native Android app for a gesture recognition project. It collects
the data for the project's two models, runs the first of them on the phone, and reads what a
finger writes in the air:

- its **Inference mode**, the mode it opens in, runs a YOLO26-based Finger Recognition Model
  on the live camera preview, follows the fingertip, and reads the letters and digits it
  draws in the air (**air writing**). What is written can open an app: you define the
  texts, such as `C` or `MES`, and choose the app each one opens (**triggers**);
- its **Data Collection mode** records the **videos** used to train that model and saves the
  **trajectories** used to train a ResNet-50-based Gesture Recognition Model;
- **Local File Inference** runs the models on files of the phone: an image, a video or a
  saved trajectory.

One part is not implemented yet. Classifying a trajectory as a gesture with ResNet-50 has to
wait for that model, which has not been trained: the app predicts no gestures and simulates
none.

| | |
|---|---|
| **Version** | 1.4 (version code 5) |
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

Version 1.4 puts that first. The app opens in Inference mode, whose screen is laid out and
used as Xamera is, the developer's earlier air writing app. What was written sets off a
trigger, and the triggers are your own: a text you define and the app that writing it
opens. The trajectory is smoothed as Xamera's is, and the two models can also be run on
files of the phone.

## Features

### Inference mode

The mode the app opens in. Its screen is laid out and used as Xamera is.

- **Live finger detection**: the Finger Recognition Model runs on the camera preview, and
  the fingertip is outlined with the model's confidence.
- **Start Tracking / Stop Tracking**, one button: while tracking, the path of the fingertip
  is drawn over the preview. Stop Tracking takes the path off the preview and reads it.
- **Kalman Filter-Based Smoothing** of the trajectory, as Xamera's spline trace: every
  position of the fingertip goes through a Kalman filter, and the path is a spline, a curve
  through those positions, instead of straight lines. It is on unless you switch it off
  under **Options**.
- **Air writing**: what you draw between Start Tracking and Stop Tracking is read as one
  capital letter or one digit and shown as the prediction. Whether it is a letter or a digit
  is decided by the handwriting model, not by a switch.
- **Start Writing / Stop Writing**: between the two, every prediction is added to one text.
  Stop Writing asks what to do with the text.
- **Triggers you define**: a trigger is a text of letters and digits, such as `C`, `MES` or
  `1MG`, and an app of the phone. Stop Writing opens the app of the text that was written.
  A written number that is no trigger can be called: Madeline asks first and opens the
  phone app with the number, and you start the call there. For any other text Madeline
  offers to choose an app.
- **Several letters or digits**, as an option: with the switch on, every Start Tracking /
  Stop Tracking adds what was drawn to the prediction, also outside Start Writing and Stop
  Writing, and one trajectory may itself hold a string such as `CALL` or `123`.
- **C** clears the screen: the path, the prediction and the writing in progress. While
  predictions are added up, the last letter or digit can also be taken back on its own.
- **Zoom** and **Switch Camera**, as in Data Collection mode.

### Data Collection mode

Chosen under **Options**. The app then opens in this mode until Inference mode is chosen
there again.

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

### Local File Inference

Opened from **Options**. Each of the two models is run on a file of the phone. The file is
chosen in Android's own file chooser, so no storage permission is needed.

- **Finger Recognition Model on an image**: the picture is shown with the fingertip
  outlined and the model's confidence, or the screen says that no finger was found.
- **Finger Recognition Model on a video**: the video is gone through from its first frame
  to its last, one frame every 200 ms, each shown with its fingertip box as the model
  answers. At the end the screen says in how many of the frames a finger was found. Stop
  ends it early.
- **Gesture Recognition Model on a saved trajectory**, its PNG image or its CSV of points:
  the trajectory is turned into the 224 x 224 picture the model takes, and that picture is
  shown. The model is not trained yet, so the screen says that no gesture is predicted.
  Everything up to the model is in place, and so is the code that will ask it.

### Triggers

Defined on a screen of their own, opened from **Options**. A trigger is what you write in
the air and the app it opens: `C` for the phone app, `MES` for your messages, `1MG` for a
chat app, or whatever you choose.

- **Add Trigger** asks for the text, up to 12 letters and digits, and then for the app,
  chosen from the apps of the phone.
- Tapping a trigger chooses another app for it. Its cross removes it.
- In Inference mode, tap Start Writing, write the text one letter or digit for each Start
  Tracking / Stop Tracking, and tap Stop Writing: the app opens, as it does from the
  launcher. Madeline passes nothing to it.
- Air writing reads capitals, so a trigger is kept in capitals. A stroke down is both `I`
  and `1`, and a circle both `O` and `0`; the handwriting model cannot tell them apart, so
  a trigger is found whichever of the two was read.

### Also in the app

- **Options** screen: the switch between Inference mode and Data Collection mode, Kalman
  Filter-Based Smoothing, the triggers, and Local File Inference.
- **About** screen with the version, developer and website, and photos of Madeline, the cat
  the app is named after.
- **Tabby cat adaptive launcher icon** drawn after Madeline, with a monochrome version for
  themed icons.

### Planned

- **Gesture classification** with the ResNet-50-based Gesture Recognition Model, once it is
  trained on the collected trajectories: live in Inference mode, and on saved trajectories
  in Local File Inference.

## Inference pipeline

```mermaid
flowchart LR
    A[Camera frames] --> B[YOLO26-based<br>Finger Recognition Model]
    B -->|fingertip position<br>per frame| C[Tracker with<br>Kalman filter and spline]
    C -->|trajectory between<br>Start and Stop Tracking| D[Trajectory<br>image]
    D -.-> E[ResNet-50-based<br>Gesture Recognition Model]
    E -.-> F[Gesture +<br>confidence score]
    C -->|the same<br>trajectory| G[Pen strokes]
    G --> H[ML Kit Digital Ink<br>Recognition Model]
    H -->|letter or digit| I[Written text]
    I -->|a trigger<br>you defined| J[The app<br>you chose for it]
    I -->|a number| K[Phone app]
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
   nothing; the path continues at the next frame that shows one. A missed frame never
   breaks the trajectory: it is one line from Start Tracking to Stop Tracking.

   With **Kalman Filter-Based Smoothing**, which is on unless Options says otherwise, the
   trajectory is smoothed as the spline trace of Xamera is. Every position goes through a
   Kalman filter that takes the finger to keep its speed from one position to the next
   (position and speed in x and y as the state, the position as what is measured). The
   filtered positions are then joined by a Catmull-Rom spline, a curve that passes through
   every one of them, with eight points for each stretch between two. That curve is the
   trajectory: it is what is drawn over the preview, read as writing, and saved in Data
   Collection mode. Switched off, the trajectory is the positions as they were detected,
   joined by straight lines.

   The filter is set by measurement and not as in Xamera. With Xamera's setting (process
   noise 0.0001) and the few positions a second Madeline gets, the filtered path swings
   wide at every corner of a letter, and of 108 single characters drawn by rule the
   handwriting model read 82 instead of 100. With 0.001 it read 90, with 0.01 98, and with
   0.1, the setting in the app, 101. At that setting the filter follows the finger closely
   and takes only a little of the trembling of the detections out; what makes the path
   smooth to the eye is the curve.
3. **Trajectory image.** The path is drawn on a black 224 x 224 image, the input size of
   ResNet-50. It keeps its proportions, is centred and scaled to fill the image, so the same
   gesture gives the same image wherever in the frame, and however large, it was drawn. Its
   colour runs from blue at the start to yellow at the end, which keeps the direction of the
   movement in the image: without it a swipe to the left and a swipe to the right would look
   the same.
4. **Gesture classification.** The ResNet-50-based Gesture Recognition Model will take that
   image. It has not been trained yet. The code that will run it is in the app: it expects
   a TorchScript file that takes the image as 1 x 3 x 224 x 224 values, brought to the range
   ResNet-50 was pretrained with, and answers with one score for each gesture, and next to
   it a text file with the gesture labels. Local File Inference already turns a saved
   trajectory into the image.
5. **Air writing.** The same trajectory is also read as handwriting, in the way of RoFin
   (see [Acknowledgment](#acknowledgment)): one letter or digit between Start Tracking and
   Stop Tracking. The finger is the pen, and the whole trajectory is one stroke: a frame in
   which the model missed the finger does not lift the pen. The stroke goes to the Digital
   Ink Recognition model of Google's
   [ML Kit](https://developers.google.com/ml-kit/vision/digital-ink-recognition) for
   English, as a curve: the smoothed trajectory, or with smoothing switched off a curve
   drawn through the detected positions for the model alone. When the reading is added to
   a text, the model is also given the text written so far. The model's first reading that
   is a letter or a digit is taken, so the model decides which of the two it is, and
   letters are given as capitals. With **Several letters or digits** switched on, a reading
   may be a string such as `CALL` or `123`. A path smaller than 5% of the frame is a finger
   held still and is not read.
6. **Trigger.** Stop Writing looks the written text up among the triggers you defined
   under Options and opens the app of the one it finds, the way the launcher opens it. `I`
   and `1` count as the same character there, and so do `O` and `0`. A written number that
   is no trigger can be called: Madeline asks first and opens the phone app with the
   number, and the call is started there, by you. For any other text Madeline offers to
   choose an app, which makes it a trigger. Madeline needs no permission for any of this.

On the validation images of the two datasets the Finger Recognition Model reaches a precision
of 0.97, a recall of 0.96 and a mAP50 of 0.98. Tested the way the app uses it, it finds all 79
fingertips in the test frames recorded with Madeline and 1,251 of 1,286 (97%) in test pictures
of 1,013 people it has never seen. The model of version 1.1, trained on the recorded frames
alone, found 519 of those 1,286 (40%). The
[model card](https://huggingface.co/denizkaryaacikbas/Madeline-Finger-Tip-Recognition-Model)
has the details.

Air writing was measured on a Pixel 8a with writing drawn by rule: the 26 capitals and the
10 digits as strokes, each at three speeds, at the 7.5 positions a second the phone follows
a finger with. It is not the writing of a real hand. A stroke down is both I and 1, and a
circle both O and 0, so either reading counts as right for those. The numbers are for the
trajectory as the app hands it out, smoothed:

- **One character, finger in the picture all the time:** 101 of 108 (100 with smoothing
  switched off). The way from one stroke to the next is part of the line, and 5, E and H
  are sometimes misread.
- **One character, finger not seen between its strokes:** 100 of 108. 5, H, K and Q are
  sometimes misread.
- **I and O:** alone, the model mostly reads them as the digits. After letters it reads them
  as letters: spelled one character at a time, `NO` and `SOLO` come out right, and so do
  `2026` and `100`.
- **Several in one trajectory:** of 14 strings, among them `CALL`, `123` and `MADELINE`,
  each at three speeds, 21 of 42 were read right.

Up to version 1.3 a finger out of sight for half a second lifted the pen. Strings drawn in
one go were read better that way (42 of 42), but the path was also cut whenever the model
missed the finger for a frame or two. Since version 1.4 the trajectory is never broken. A
word is best written one character for each Start Tracking / Stop Tracking, either between
Start Writing and Stop Writing or with **Several letters or digits** switched on.

The code for these stages is in
[`inference/`](app/src/main/java/com/developer27/madeline/inference), and
[`InferencePipeline.kt`](app/src/main/java/com/developer27/madeline/inference/InferencePipeline.kt)
lists the stages and what stands behind each.

## Screenshots

| Inference | Options | Triggers | About |
|:---:|:---:|:---:|:---:|
| <img src="Screenshots/01-inference.png" width="200" alt="Inference mode: Options and About, the detection status, zoom and C, No Prediction Yet, and the Start Writing, Start Tracking and Switch Camera buttons"> | <img src="Screenshots/02-options.png" width="200" alt="Options: the two modes, Kalman Filter-Based Smoothing switched on, the triggers, and Local File Inference"> | <img src="Screenshots/03-triggers.png" width="200" alt="Triggers: C opens Phone, MES opens Messages, MAP opens Maps, and the Add Trigger button"> | <img src="Screenshots/08-about.png" width="200" alt="About screen"> |

| Local File Inference: finger | Local File Inference: gesture | Data Collection: finger videos | Data Collection: gesture trajectories |
|:---:|:---:|:---:|:---:|
| <img src="Screenshots/04-local-finger-inference.png" width="200" alt="Local File Inference for the Finger Recognition Model, before a file is chosen"> | <img src="Screenshots/05-local-gesture-inference.png" width="200" alt="Local File Inference for the Gesture Recognition Model: a circle read from a CSV of points, and no gesture predicted"> | <img src="Screenshots/06-data-collection.png" width="200" alt="Data Collection mode for the Finger Recognition Model"> | <img src="Screenshots/07-gesture-data-collection.png" width="200" alt="Data Collection mode for the Gesture Recognition Model, with the gesture label"> |

The pictures were drawn by the app itself on a Google Pixel 8a, during a test run. They show
the screens without Android's status bar and without the camera picture, which is why the
preview is black in them. The three triggers and the circle on the gesture screen were made
for the test.

## Installation

1. Download the APK from the
   [latest release](https://github.com/denizkarya1999/Madeline/releases/latest). The file is
   named `Install Madeline <version>.apk`. GitHub replaces the spaces in file names with
   dots, so version 1.4 arrives as `Install.Madeline.1.4.apk`.
2. Install it in one of two ways:
   - **On the phone:** open the downloaded file and allow installation from that source when
     Android asks.
   - **From a computer with ADB:**
     ```bash
     adb install -r Install.Madeline.1.4.apk
     ```
3. Open Madeline and allow camera access.
4. For air writing, open Madeline once while the phone is online. The handwriting model
   (about 20 MB) is downloaded then. Until it is on the phone, the line under
   `No Prediction Yet` says that it is being downloaded. Everything else works without a
   connection.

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

A trigger opens an app the way the launcher does and passes nothing to it. To offer the
apps of the phone for a trigger, Madeline asks Android to see the apps that have an entry in
the launcher. This is no permission, and the list stays on the phone, as the triggers do. A
written number is handed to the phone app, and nothing is called until you start the call
there, which is why Madeline has no permission to call. Local File Inference reads only the
file you choose in Android's file chooser, and changes nothing in it.

Updating with `adb install -r` or by opening a newer APK keeps your recordings and app data.

## Data collection

Data Collection mode is chosen under **Options**. The app then opens in it, until you
choose Inference mode there again. The blue button at the bottom changes what is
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

**Smoothing.** With Kalman Filter-Based Smoothing on, a saved trajectory is the smoothed
one: the image shows the curve, and the CSV holds the points of the curve, several for each
position of the fingertip. Switched off under Options, both hold the positions as they were
detected.

**Find them on the phone.** Open the Files app and go to the folder under *Internal
storage*. The file choosers of Local File Inference open in these folders too.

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

ML Kit and PyTorch Mobile run on Android only, so the tests of the handwriting model, of
the triggers, of the smoothing option and of Local File Inference run on a phone. Connect one with USB debugging on
and an internet connection, then run:

```bash
./gradlew connectedDebugAndroidTest
```

The tests install a debug build under its own application ID (`com.developer27.madeline.debug`),
next to the app, let it download the handwriting model, and remove it again afterwards.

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
| Video frames for Local File Inference | `MediaExtractor` and `MediaCodec`, decoding the video in its order |
| Storage | `MediaStore` (scoped storage, no storage permission); Android's file chooser for Local File Inference |
| Options screen | AndroidX Preference |
| Build | Gradle 8.9, Android Gradle Plugin 8.7.1, Kotlin 2.1.21 |
| SDK levels | min 29, target 34, compile 34 |
| Tests | JUnit 4 on the computer; AndroidX Test on a phone for the handwriting model, the triggers, the smoothing option and Local File Inference |

Madeline follows the architecture, camera components and visual style of its sibling app
Xemplate, without Xemplate's manual shutter speed and ISO controls.

## Project structure

```
app/src/main/java/com/developer27/madeline/
├── InferenceActivity.kt               Inference mode: live detection, tracking, air writing, trigger
├── MainActivity.kt                    Data Collection mode: preview, videos, trajectories, zoom
├── AppMode.kt                         The two modes, and which one the app opens in
├── SettingsActivity.kt                Options: the mode switch, smoothing, triggers, Local File Inference
├── TriggersActivity.kt                Triggers: the texts you define and the app each opens
├── LocalFingerInferenceActivity.kt    Local File Inference: an image or a video
├── LocalGestureInferenceActivity.kt   Local File Inference: a saved trajectory
├── AboutMadelineActivity.kt           About screen
├── camera/
│   ├── CameraHelper.kt                Opening, closing and switching cameras, preview, zoom
│   ├── RecorderHelper.kt              Video recording
│   └── CaptureSettings.kt             Video size, bit rate, zoom and orientation rules
├── datacollection/
│   ├── RecordingFiles.kt              Videos: folder and file names
│   ├── VideoStore.kt                  Videos: creating and publishing the files
│   ├── TrajectoryFiles.kt             Trajectories: folders, file names, labels, CSV
│   └── TrajectoryStore.kt             Trajectories: saving the image and the points
├── localfile/
│   └── LocalFiles.kt                  Choosing and reading a file of the phone
├── trigger/
│   └── AppTriggers.kt                 The stored triggers, the apps of the phone, opening one
└── inference/
    ├── InferencePipeline.kt           The stages of the pipeline and their data
    ├── ModelWorker.kt                 The thread the two PyTorch models run on
    ├── FingerModel.kt                 Input and output of the Finger Recognition Model
    ├── FingerRecognition.kt           Running the model with PyTorch Mobile
    ├── LiveFingerDetection.kt         Running it on the camera preview, frame after frame
    ├── LocalVideoDetection.kt         Running it through a video of the phone
    ├── VideoFrames.kt                 Decoding the frames of a video in their order
    ├── FingerTracking.kt              Detection, overlay and trajectory for one screen
    ├── FingerOverlayView.kt           Fingertip box and path drawn over the preview
    ├── TrajectoryRecorder.kt          Collecting the trajectory and laying it out in the image
    ├── TrajectorySmoothing.kt         Kalman Filter-Based Smoothing: the filter and the spline
    ├── SmoothingOption.kt             Whether smoothing is switched on
    ├── TrajectoryImage.kt             Drawing the 224 x 224 trajectory image
    ├── GestureModel.kt                Input and output of the Gesture Recognition Model
    ├── GestureRecognition.kt          Running that model, once it is trained
    ├── AirWriting.kt                  Air writing: the pen stroke of a trajectory, what was written
    ├── HandwritingRecognition.kt      Downloading and running ML Kit's handwriting model
    └── WritingTrigger.kt              The rules of the triggers: what a written text sets off

app/src/main/assets/
└── madeline_finger_recognition_model.pt   The Finger Recognition Model (TorchScript)

app/src/test/                    Unit tests, run on the computer
app/src/androidTest/             Tests that run on a phone: handwriting, triggers, smoothing, Local File Inference

Screenshots/                     Pictures of the screens used in this README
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
- [x] **1.4** Inference as the mode the app opens in, with a screen laid out and used as
      Xamera's, and the switch between the two modes under Options
- [x] **1.4** Triggers for the written text: texts you define, each with the app it opens
- [x] **1.4** Kalman Filter-Based Smoothing of the trajectory, as the spline trace of Xamera
- [x] **1.4** Local File Inference: finger detection in images and videos, and saved
      trajectories turned into the input of the Gesture Recognition Model
- [ ] Train the ResNet-50-based Gesture Recognition Model on trajectory images
- [ ] Gesture classification with predicted gesture and confidence score, live and in Local
      File Inference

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
2023). The Inference screen, the smoothing of the trajectory and the idea of a trigger
follow Xamera, the developer's earlier air writing app.
