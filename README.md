<p align="center">
  <img src="docs/icon.svg" width="128" height="128" alt="Madeline icon: a tabby cat">
</p>

<h1 align="center">Madeline</h1>

<p align="center"><em>Let AI understand your gestures.</em></p>

Madeline is a lightweight native Android app for a gesture recognition project. It finds a
raised fingertip, follows it, and reads what it writes in the air, with two models trained
for it:

- its **Inference mode**, the mode it opens in, runs a YOLO26-based Finger Recognition Model
  on the live camera preview, follows the fingertip, and reads the letters and digits it
  draws in the air with a ResNet-50-based Handwriting Recognition Model (**air writing**).
  What is written can open an app: you define the texts, such as `C` or `MES`, and choose
  the app each one opens (**triggers**);
- its **Data Collection mode** records the **videos** used to train the first model and
  saves the **trajectories** of gestures drawn in the air;
- **Local File Inference** runs either model on a file of the phone: the Finger Recognition
  Model on an image or a video, the Handwriting Recognition Model on an image of one
  handwritten character.

Both models are files in the app and run on the phone. The app does not use the internet.

| | |
|---|---|
| **Version** | 1.6 (version code 7) |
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
   ResNet-50-based Handwriting Recognition Model reads that trajectory as a letter or a
   digit.

The first model needs data before it can be trained. Madeline 1.0 collected the videos for
it. That model is now trained, and since version 1.1 Madeline runs it on the phone and
follows the fingertip. Version 1.2 ships the model retrained on pictures of several thousand
more people, and version 1.5 a model trained longer on them, which finds more of the fingers
that point at the camera.

Version 1.3 adds air writing: the path of the fingertip is given to a handwriting
recognition model, which reads it as a letter or a digit.

Version 1.4 puts that first. The app opens in Inference mode, whose screen is laid out and
used as Xamera is, the developer's earlier air writing app. What was written sets off a
trigger, and the triggers are your own: a text you define and the app that writing it
opens. The trajectory is smoothed as Xamera's is, and the Finger Recognition Model can also
be run on files of the phone.

Up to version 1.4 the writing was read by the handwriting model of Google's ML Kit. Version
1.5 reads it with a model of the project's own: a ResNet-50 trained on the handwritten
digits and capital letters of EMNIST. With it both models of the pipeline are trained for
Madeline, both are part of the app, and the app no longer has internet access.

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
  capital letter or one digit by the Handwriting Recognition Model and shown as the
  prediction. Whether it is a letter or a digit is decided by the model, not by a switch.
- **Start Writing / Stop Writing**: between the two, every prediction is added to one text.
  Stop Writing asks what to do with the text.
- **Triggers you define**: a trigger is a text of letters and digits, such as `C`, `MES` or
  `1MG`, and an app of the phone. Stop Writing opens the app of the text that was written.
  A written number that is no trigger can be called: Madeline asks first and opens the
  phone app with the number, and you start the call there. For any other text Madeline
  offers to choose an app.
- **Several letters or digits**, as an option: with the switch on, every Start Tracking /
  Stop Tracking adds what was drawn to the prediction, also outside Start Writing and Stop
  Writing. One trajectory is always one letter or digit.
- **C** clears the screen: the path, the prediction and the writing in progress. While
  predictions are added up, the last letter or digit can also be taken back on its own.
- **Zoom** and **Switch Camera**, as in Data Collection mode.

### Data Collection mode

Chosen under **Options**. The app then opens in this mode until Inference mode is chosen
there again.

- **Live camera preview**, shown in full with the camera's own aspect ratio, so what you see
  is exactly what is recorded.
- **Two kinds of data**, changed with one button: finger videos for the Finger Recognition
  Model, or gesture trajectories.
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

Opened from **Options**, with an entry for each of the two models. The model is run on a
file of the phone. The file is chosen in Android's own file chooser, so no storage
permission is needed.

- **Finger Recognition Model on an image**: the picture is shown with the fingertip
  outlined and the model's confidence, or the screen says that no finger was found.
- **Finger Recognition Model on a video**: the video is gone through from its first frame
  to its last, one frame every 200 ms, each shown with its fingertip box as the model
  answers. At the end the screen says in how many of the frames a finger was found. Stop
  ends it early.
- **Handwriting Recognition Model on an image**: a picture of one handwritten capital
  letter or digit on a plain ground, dark on light or light on dark. The screen shows the
  picture and, in its corner, the 28 x 28 picture the model was given. Under them it says
  what the model read, with the probability the model gave it, and the model's next three
  readings. A picture in which nothing stands out from the ground is not given to the model.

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
  and `1`, and a circle both `O` and `0`; in the air the two are drawn the same way, so a
  trigger is found whichever of the two was read.

### Also in the app

- **Options** screen: the switch between Inference mode and Data Collection mode, Kalman
  Filter-Based Smoothing, the triggers, and Local File Inference.
- **About** screen with the version, developer and website, and photos of Madeline, the cat
  the app is named after.
- **Tabby cat adaptive launcher icon** drawn after Madeline, with a monochrome version for
  themed icons.

## Inference pipeline

```mermaid
flowchart LR
    A[Camera frames] --> B[YOLO26-based<br>Finger Recognition Model]
    B -->|fingertip position<br>per frame| C[Tracker with<br>Kalman filter and spline]
    C -->|trajectory between<br>Start and Stop Tracking| G[The path as a<br>28 x 28 picture]
    G --> H[ResNet-50-based<br>Handwriting Recognition Model]
    H -->|letter or digit| I[Written text]
    I -->|a trigger<br>you defined| J[The app<br>you chose for it]
    I -->|a number| K[Phone app]
```

All of these stages run in the app, on the phone.

1. **Finger detection.** The
   [Madeline - Finger Tip Recognition Model](https://huggingface.co/denizkaryaacikbas/Madeline-Finger-Tip-Recognition-Model)
   is a YOLO26n detector with one class, `Finger`: a box around the tip of a raised index
   finger. It was trained on two datasets together: the
   [Madeline - Finger Tip Recognition Dataset](https://huggingface.co/datasets/denizkaryaacikbas/Madeline-Finger-Tip-Recognition-Dataset),
   which was made from videos recorded with Madeline 1.0, and its HaGRID Extension, 15,460
   pictures of 10,600 other people cut from the public HaGRID dataset and labelled with the
   same rule. The extension itself is not public. The app ships the TorchScript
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
   handwriting model of version 1.4 read 82 instead of 100. With 0.001 it read 90, with
   0.01 98, and with 0.1, the setting in the app, 101. At that setting the filter follows
   the finger closely and takes only a little of the trembling of the detections out; what
   makes the path smooth to the eye is the curve. The setting was kept for the model of
   version 1.5, which reads 107 of the 108 with it.
3. **Air writing.** The trajectory is read as handwriting, as Xamera reads it
   (see [Acknowledgment](#acknowledgment)): one capital letter or digit between Start
   Tracking and Stop Tracking. The finger is the pen, and the whole trajectory is one line:
   a frame in which the model missed the finger does not lift the pen. The line is taken as
   a curve: the smoothed trajectory, or with smoothing switched off a curve drawn through
   the detected positions for the reading alone. A path smaller than 5% of the frame is a
   finger held still and is not read.

   The path is then drawn as the kind of picture the model was trained on: 28 x 28 pixels,
   white on black, the path scaled so that its larger side is 20 pixels, put in the middle,
   drawn 2.5 pixels wide and softened a little, as a scanned pen stroke is. Width and
   softening were set by measurement: a thinner or a sharper line is read worse.

   The **ResNet-50-based Handwriting Recognition Model** reads that picture. It is on
   Hugging Face as the
   [Madeline - Handwriting Recognition Model](https://huggingface.co/denizkaryaacikbas/Madeline-Handwriting-Recognition-Model).
   It is a
   ResNet-50 that began with torchvision's ImageNet weights and was trained, in a Colab
   notebook, on the handwritten digits and capital letters of
   [EMNIST](https://www.nist.gov/itl/products-and-services/emnist-dataset), the extension
   of MNIST with letters: 36 classes and about 480,000 training pictures, 3,000 of each
   class in every one of 12 epochs, each picture turned, stretched, slanted, shifted and
   drawn thicker or thinner a little differently every time. The app ships its TorchScript
   export (`madeline_handwriting_recognition_model.pt`, 95 MB) and runs it with PyTorch
   Mobile, as it runs the Finger Recognition Model. The export takes the 28 x 28 picture as
   it is; enlarging it to 112 x 112 and everything else the network needs is inside the
   file. It answers with a probability for each of the 36 characters. On a Pixel 8a the
   model loads in about 2.4 seconds, beside the preview when the Inference screen opens,
   and a reading takes about 0.2 seconds. In a test on the phone with version 1.6, ten
   readings repeated with the model already loaded took 75 ms on average.

   What was written is picked from those probabilities by three rules:

   - **Sure enough.** When no character reaches a probability of 0.3, nothing was read, and
     the app asks to draw it again.
   - **Circle and stroke.** `O` and `0` are drawn the same way in the air, as a circle, and
     so are `I` and `1`, as a stroke down. The model cannot tell them apart by their form,
     so each pair counts as one shape and what the model gives the two is added up. Which
     of the two is meant is taken from the text: a letter after a letter, a digit after a
     digit and at the beginning. A text that so far is only circles and strokes, such as
     `0` or `10`, stays digits until the first other character shows what it is: `0` and
     then `K` give `OK`.
   - **Letters with letters, digits with digits.** When a reading is added to a text, a
     character of the kind the text ends in is taken as three times as likely as the model
     says. A `5` after `12` is then not read as `S` that easily, and the other kind is
     still read when the model is sure of it.
4. **Trigger.** Stop Writing looks the written text up among the triggers you defined
   under Options and opens the app of the one it finds, the way the launcher opens it. `I`
   and `1` count as the same character there, and so do `O` and `0`. A written number that
   is no trigger can be called: Madeline asks first and opens the phone app with the
   number, and the call is started there, by you. For any other text Madeline offers to
   choose an app, which makes it a trigger. Madeline needs no permission for any of this.

On the validation images of the two datasets the Finger Recognition Model reaches a precision
of 0.97, a recall of 0.96 and a mAP50 of 0.97. Tested the way the app uses it, it finds all 79
fingertips in the test frames recorded with Madeline and 1,265 of 1,286 (98%) in test pictures
of 1,013 people it has never seen, with no false alarm in 201 pictures without a raised
finger. The model of versions 1.2 to 1.4 found 1,251 of those 1,286 (97%), and the model of
version 1.1, trained on the recorded frames alone, 519 (40%). The model of 1.5 was trained
for 64 epochs in place of 30, with the pictures of a finger pointing at the camera shown
twice in each epoch: those are the fingers the earlier model missed most. The
[model card](https://huggingface.co/denizkaryaacikbas/Madeline-Finger-Tip-Recognition-Model)
has the details.

The Handwriting Recognition Model reads 93.2% of EMNIST's test digits and capitals right:
83,157 of 89,264 pictures of pen writing it was not trained on, 94.5% of the digits and
90.8% of the capitals. Most of the rest is the two pairs that look alike: with `0`/`O` and
`1`/`I` counted as one, it is 97.7%. In training the model was held back from being
completely sure (label smoothing), so the probability of its surest readings is about 0.9.
The [model card](https://huggingface.co/denizkaryaacikbas/Madeline-Handwriting-Recognition-Model)
has the numbers for each character.

Air writing was measured on a Pixel 8a with writing drawn by rule: the 26 capitals and the
10 digits as strokes, each at three speeds, at the 7.5 positions a second the phone follows
a finger with. It is not the writing of a real hand. A stroke down is both I and 1, and a
circle both O and 0, so either reading counts as right for those. The numbers are for the
trajectory as the app hands it out, smoothed. Google's model, which read the writing up to
version 1.4, was measured with the same test:

- **One character, finger in the picture all the time:** 107 of 108, and the same with
  smoothing switched off (Google's model: 101 and 100). The way from one stroke to the next
  is part of the line; one H is read as A.
- **One character, finger not seen between its strokes:** 105 of 108, and the same without
  smoothing (Google's model: 100). An H and two K are misread.
- **Text, one character at a time:** of 18 words and numbers, 16 come out as they were
  spelled, among them `CALL`, `MADELINE`, `STOP`, `HOME`, `OK`, `2026` and `5550100`. The
  other two are `1MG` and `A1`, which come out as `IMG` and `AI`: next to a letter a stroke
  down is taken as I. As a trigger `1MG` is found all the same.

The writing of real hands was measured in two ways. The first uses the pictures Xamera's
letter and digit models were trained on: 1,111 characters written in the air with a
fingertip, each stored as a small picture with a thin line. They were read on a computer
and, on December 5, 2026, on the Pixel 8a through Local File Inference, in a test build of
version 1.6. Read by the app's rules for a picture and for picking the character, 486 of
the 520 letters and 532 of the 591 digits come out right on both, 92% together (`0`/`O`
and `1`/`I` counted as one), and two letters are not read at all. After a text of digits
the digits rise to 549 and after a text of letters the letters to 488; a digit right after
letters is what the third rule costs (515), and a letter right after digits (475 on the
computer, 476 on the phone). Those pictures were not recorded with Madeline, so this
measures the model on real air writing, not the whole pipeline.

The second is the whole pipeline with a real hand, tried on the Pixel 8a with version 1.6
on December 5, 2026, by one writer, the developer, with the triggers `C`, `M`, `MAP`, `OK`
and `25`:

- **Right app.** All 50 writings of the triggers opened the right app, 46 on the first
  try. In the other four, C was tapped and the writing started again. The writer saw each
  character as it was read and could correct it, so this counts finished writings, not
  first attempts. A script recorded the taps and the apps, and the phone's event log shows
  the same 50 openings. The light sensor read about 73 lux before the first writing and
  145 to 163 lux later on. This was the second run of these 50 writings. In the first, 49
  opened the right app. Its script fell out of step for five writings, the event log shows
  that four of them had opened the right app, and the fifth, cleared before Stop Writing,
  counts as a miss.
- **Delay.** The app opened 0.24 to 0.41 s after Stop Writing, median 0.34 s. In the first
  run, the 45 writings that were timed took 0.25 to 0.68 s, median 0.42 s.
- **Airplane mode.** In another session, in airplane mode with Wi-Fi off, 19 of 20 further
  trigger writings opened the right app, 12 of them on the first try.
- **Wrong openings.** Of 20 writings of unknown texts and 10 with the finger held still, one
  opened an app: `XY` opened the calculator. Another 40 writings were empty and opened
  nothing, as an empty text is never looked up. Fourteen further tries did not count (a
  character not tracked, or the finger held too briefly); three of them opened the phone
  app.
- **Fifteen minutes** of writing on battery brought no crash and no heat warning, and the
  battery fell from 62% to 56%. The writing was not evenly spread: the phone's records show
  at least 11 apps opened in that time, eight of them in the first four minutes.

Up to version 1.4 one trajectory could also hold a string such as `CALL`, which Google's
model read as a word, in 1.4 about half the time (21 of 42). The model of 1.5 reads one
character in a picture, so one trajectory is one letter or digit. A word is written one
character for each Start Tracking / Stop Tracking, either between Start Writing and Stop
Writing or with **Several letters or digits** switched on.

The code for these stages is in
[`inference/`](app/src/main/java/com/developer27/madeline/inference), and
[`InferencePipeline.kt`](app/src/main/java/com/developer27/madeline/inference/InferencePipeline.kt)
lists the stages and what stands behind each.

## Screenshots

| Inference | Options | Triggers | About |
|:---:|:---:|:---:|:---:|
| <img src="Screenshots/01-inference.png" width="200" alt="Inference mode: Options and About, the detection status, zoom and C, No Prediction Yet, and the Start Writing, Start Tracking and Switch Camera buttons"> | <img src="Screenshots/02-options.png" width="200" alt="Options: the two modes, Kalman Filter-Based Smoothing switched on, the triggers, and the first of the two entries of Local File Inference"> | <img src="Screenshots/03-triggers.png" width="200" alt="Triggers: C opens Phone, MES opens Messages, MAP opens Maps, and the Add Trigger button"> | <img src="Screenshots/08-about.png" width="200" alt="About screen"> |

| Local File Inference: finger | Local File Inference: handwriting | Data Collection: finger videos | Data Collection: gesture trajectories |
|:---:|:---:|:---:|:---:|
| <img src="Screenshots/04-local-finger-inference.png" width="200" alt="Local File Inference for the Finger Recognition Model, before a file is chosen"> | <img src="Screenshots/05-local-handwriting-inference.png" width="200" alt="Local File Inference for the Handwriting Recognition Model: a handwritten A, the 28 x 28 picture the model was given, and the reading A with 89%"> | <img src="Screenshots/06-data-collection.png" width="200" alt="Data Collection mode for the Finger Recognition Model"> | <img src="Screenshots/07-gesture-data-collection.png" width="200" alt="Data Collection mode for gesture trajectories, with the gesture label"> |

The pictures were drawn by the app itself on a Google Pixel 8a, during a test run. They show
the screens without Android's status bar and without the camera picture, which is why the
preview is black in them. The three triggers were made for the test, and the handwritten A
is a picture from EMNIST's test part.

## Installation

1. Download the APK from the
   [latest release](https://github.com/denizkarya1999/Madeline/releases/latest). The file is
   named `Install Madeline <version>.apk`. GitHub replaces the spaces in file names with
   dots, so version 1.6 arrives as `Install.Madeline.1.6.apk`.
2. Install it in one of two ways:
   - **On the phone:** open the downloaded file and allow installation from that source when
     Android asks.
   - **From a computer with ADB:**
     ```bash
     adb install -r Install.Madeline.1.6.apk
     ```
3. Open Madeline and allow camera access.

Madeline needs a 64-bit ARM phone with Android 10 or newer. The APK is about 129 MB, most
of it the Handwriting Recognition Model and PyTorch's library. Both models are in it, so
nothing is downloaded after the installation.

### Permissions and privacy

The camera is the only permission Madeline asks you for. Videos are recorded without audio,
and videos and trajectories are saved through Android's media store, so it needs neither the
microphone nor a storage permission.

Madeline does not use the internet. Versions 1.3 and 1.4 had internet access: the
handwriting model they used, the one of Google's ML Kit, was downloaded by the phone, and
that library sent Google figures on its use. Since version 1.5 both models are part of the
app. The library is gone, and with it the internet access and the four permissions its
downloader had brought along. An update from 1.3 or 1.4 also removes the model that
library had downloaded, about 25 MB, from the app's storage.

Finger detection and the reading of the writing run on the phone, and the videos, the
trajectories and the written text stay there.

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

### Gesture trajectories

1. Tap **Collect Gesture Data**. The Finger Recognition Model starts looking at the preview:
   the status shows whether it sees a finger, and the fingertip is outlined.
2. Tap **Gesture label** and type the name of the gesture you are about to draw, for example
   `Circle`.
3. Hold up your index finger, tap **Start Tracking**, and draw the gesture in the air. The
   path is drawn over the preview.
4. Tap **Stop Tracking**. A message confirms the folder the trajectory was saved to.

Every trajectory is saved as two files with the same name:

- a **PNG image**, 224 x 224 pixels, with the path drawn on black. The path keeps its
  proportions, is centred and scaled to fill the image, so the same gesture gives the same
  image wherever in the frame, and however large, it was drawn. Its colour runs from blue
  at the start to yellow at the end, which keeps the direction of the movement in the
  image: without it a swipe to the left and a swipe to the right would look the same;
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
storage*. The video chooser of Local File Inference opens in the videos folder too.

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

The APK is written to `app/build/outputs/apk/release/`. It is about 129 MB: the Handwriting
Recognition Model is 95 MB of it, and most of the rest is PyTorch's library and the Finger
Recognition Model. PyTorch's library is packaged for 64-bit ARM only, so the app does not
run on x86 emulators.

PyTorch Mobile runs on Android only, so the tests of the handwriting model, of the triggers,
of the smoothing option and of Local File Inference run on a phone. Connect one with USB
debugging on, then run:

```bash
./gradlew connectedDebugAndroidTest
```

The tests install a debug build under its own application ID (`com.developer27.madeline.debug`),
next to the app, and remove it again afterwards.

Both models are part of the repository, in `app/src/main/assets/`. The Finger Recognition
Model is licensed under AGPL-3.0, because it is trained from Ultralytics YOLO26 weights.
The Handwriting Recognition Model is a torchvision ResNet-50 trained further on EMNIST.
Its file is 95 MB, so a clone of the repository takes a moment.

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
| On-device inference | PyTorch Mobile (`org.pytorch:pytorch_android` 2.1.0) running the two TorchScript models, 64-bit ARM |
| Finger Recognition Model | Ultralytics YOLO26n, one class, 384 x 640 input |
| Handwriting Recognition Model | torchvision ResNet-50 trained on EMNIST, 36 classes (digits and capital letters), 28 x 28 input |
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
├── LocalFingerInferenceActivity.kt    Local File Inference: the fingertip in an image or a video
├── LocalHandwritingInferenceActivity.kt  Local File Inference: a handwritten character in an image
├── FormerHandwritingModel.kt          Removes what the handwriting library of 1.3 and 1.4 left behind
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
    ├── ModelWorker.kt                 The thread the two models run on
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
    ├── AirWriting.kt                  Air writing: the path of a trajectory, what was written
    ├── HandwritingModel.kt            Input and output of the Handwriting Recognition Model
    ├── HandwritingRecognition.kt      Running the model with PyTorch Mobile
    └── WritingTrigger.kt              The rules of the triggers: what a written text sets off

app/src/main/assets/
├── madeline_finger_recognition_model.pt         The Finger Recognition Model (TorchScript)
├── madeline_handwriting_recognition_model.pt    The Handwriting Recognition Model (TorchScript)
└── madeline_handwriting_recognition_labels.txt  Its 36 characters, in the order of its answer

app/src/test/                    Unit tests, run on the computer
app/src/androidTest/             Tests that run on a phone: handwriting, triggers, smoothing, Local File Inference

Screenshots/                     Pictures of the screens used in this README
docs/icon.svg                    The app icon as an SVG
docs/Deniz Acikbas - Final Project Report.docx          The report of the final project
docs/Deniz Acikbas - Final Project Presentation.pptx    The slides of its presentation
```

## Roadmap

- [x] **1.0** Video data collection for the YOLO26-based Finger Recognition Model
- [x] Train the YOLO26-based Finger Recognition Model on the collected videos and export it
      for on-device use
- [x] **1.1** Finger detection on live camera frames, with detection visualization
- [x] **1.1** Finger tracking between Start Tracking and Stop Tracking, with trajectory
      visualization
- [x] **1.1** Data collection of gesture trajectories, each saved as an image and as its
      points
- [x] **1.2** Finger Recognition Model retrained on the collected frames together with
      pictures of 10,600 more people (HaGRID extension)
- [x] **1.3** Air writing in Inference mode: one letter or digit between Start Tracking and
      Stop Tracking, read by a handwriting recognition model, with several at once as an
      option
- [x] **1.4** Inference as the mode the app opens in, with a screen laid out and used as
      Xamera's, and the switch between the two modes under Options
- [x] **1.4** Triggers for the written text: texts you define, each with the app it opens
- [x] **1.4** Kalman Filter-Based Smoothing of the trajectory, as the spline trace of Xamera
- [x] **1.4** Local File Inference: finger detection in images and videos
- [x] **1.5** Finger Recognition Model trained longer, with the pictures of a finger
      pointing at the camera shown twice in each epoch
- [x] **1.5** The ResNet-50-based Gesture Recognition Model, which was planned and never
      trained, is taken out of the app together with its Local File Inference screen
- [x] Train the ResNet-50-based Handwriting Recognition Model on the digits and capital
      letters of EMNIST
- [x] **1.5** Air writing read by that model in place of Google's, and Local File Inference
      for it; the app works without the internet
- [x] **1.6** Add Trigger goes on to the list of apps again after **Next**. Since 1.4 the
      list did not open, and a trigger could only be added from the question that Stop
      Writing asks
- [x] **1.6** Air writing with a real hand measured through the whole pipeline, by one
      writer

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

The Handwriting Recognition Model was trained on
[EMNIST](https://www.nist.gov/itl/products-and-services/emnist-dataset) (Cohen, Afshar,
Tapson and van Schaik, "EMNIST: an extension of MNIST to handwritten letters", 2017), which
is made from NIST Special Database 19. It began with the ImageNet weights of torchvision's
ResNet-50 (He, Zhang, Ren and Sun, "Deep Residual Learning for Image Recognition", 2016).

The way air writing works, one letter or digit between Start Tracking and Stop Tracking,
the Inference screen, the smoothing of the trajectory and the idea of a trigger follow
Xamera, the developer's earlier air writing app. Xamera is part of the journal extension
of RoFin (Xiao Zhang et al., "Privacy-protected hand pose reconstruction and air writing
via rolling spheres", IEEE Transactions on Mobile Computing, 2026; RoFin itself appeared
at MobiSys 2023). Versions 1.3 and 1.4 read the writing with the
[Digital Ink Recognition](https://developers.google.com/ml-kit/vision/digital-ink-recognition)
API of Google's ML Kit.
