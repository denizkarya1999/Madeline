# Phone test results

These are the results of one run of the tests that need a connected phone, made on
December 4, 2026.

| | |
|---|---|
| Phone | Google Pixel 8a with Android 17 |
| Code | Version 1.5, commit `deb298a` |
| Build | Debug build, installed next to the released app and removed after the run |
| Command | `./gradlew connectedDebugAndroidTest` with JDK 21 |

All 43 tests passed. None failed and none were skipped.

| Test class | Passed | What it covers |
|---|---|---|
| `WritingTriggerOnPhoneTest` | 19 of 19 | Writing and its trigger on the Inference screen |
| `HandwritingRecognitionTest` | 7 of 7 | The Handwriting Recognition Model on synthetic air writing |
| `LocalFileInferenceOnPhoneTest` | 7 of 7 | Local File Inference |
| `TriggersOnPhoneTest` | 6 of 6 | The apps offered for a trigger, the screen that defines triggers and what Options says about them |
| `SmoothingOnPhoneTest` | 3 of 3 | The switch for Kalman Filter-Based Smoothing and what it does to a trajectory |
| `FormerHandwritingModelOnPhoneTest` | 1 of 1 | Removal of the files that a former handwriting library left behind |

## Handwriting counts

The air writing in `HandwritingRecognitionTest` is synthetic. The test draws the 26 capitals
and 10 digits as strokes at three speeds, which gives 108 characters. It also writes 18 words
and numbers one character at a time. A test passes when its count reaches a set minimum, so a
test that passes can still contain characters that were read wrongly.

| Case | Read correctly | Minimum to pass | Read wrongly |
|---|---|---|---|
| Finger seen all the time | 107 of 108 | 103 | H as A |
| Finger not seen between strokes | 105 of 108 | 101 | H as A once and K as R twice |
| Not smoothed, finger seen all the time | 107 of 108 | 103 | H as A |
| Not smoothed, finger not seen between strokes | 105 of 108 | 101 | H as A twice and K as R once |
| Words and numbers | 16 of 18 | 13 | 1MG as IMG and A1 as AI |

Seven further words and numbers check that the text read so far decides between a letter and a
digit. NO, SOLO, 2026, 100, OK, IN and 1024 were all spelled correctly.

The test also logged an average of 61 ms over ten readings of one synthetic character, with the
model already loaded and no camera running.

## What these tests do not cover

No real hand takes part in these tests. The handwriting is drawn by the test, the trigger and
smoothing tests put in a reading or move the finger in place of a model, and the Finger
Recognition Model is only shown pictures without a hand. Air writing with real hands through
the whole pipeline is still on the roadmap in the [README](../README.md#roadmap).

## Running the tests

Connect a phone with USB debugging allowed and run the command above. The phone must have been
unlocked at least once since it was last restarted. Otherwise Android refuses to start the test
app and the run does not finish.
