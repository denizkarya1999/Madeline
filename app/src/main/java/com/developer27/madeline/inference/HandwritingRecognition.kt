package com.developer27.madeline.inference

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext

/**
 * The Handwriting Recognition Model: the digital ink recognition model of Google's ML Kit,
 * which reads pen strokes as text. Air writing gives it the path of the fingertip as strokes
 * (see [AirWriting]).
 *
 * The model is not part of the APK. ML Kit downloads it (about 20 MB) the first time it is
 * needed, which takes an internet connection once; after that it stays on the phone, and the
 * strokes are read on the phone.
 *
 * Every method is called on the main thread, and every answer arrives there.
 */
internal class HandwritingRecognition : HandwritingRecognizer {
    enum class State {
        /** Looking whether the model is on the phone. */
        CHECKING,

        /** The model is being downloaded, or waits for an internet connection to be. */
        DOWNLOADING,
        READY,

        /** The model could not be found or downloaded. [prepare] tries again. */
        FAILED
    }

    var state = State.CHECKING
        private set

    private var model: DigitalInkRecognitionModel? = null
    private var recognizer: DigitalInkRecognizer? = null
    private var onState: ((State) -> Unit)? = null
    private var preparing = false
    private var closed = false

    /**
     * Makes the model ready: looks for it on the phone and downloads it when it is not there.
     * [onState] is told every change of [state], beginning with the current one.
     */
    fun prepare(onState: (State) -> Unit) {
        this.onState = onState
        if (closed) return
        if (state == State.READY || preparing) {
            onState(state)
            return
        }
        preparing = true
        change(State.CHECKING)
        val wanted = try {
            DigitalInkRecognitionModelIdentifier.fromLanguageTag(LANGUAGE_TAG)
                ?.let { DigitalInkRecognitionModel.builder(it).build() }
        } catch (_: Exception) {
            null
        }
        if (wanted == null) {
            finish(State.FAILED)
            return
        }
        model = wanted
        val models = RemoteModelManager.getInstance()
        models.isModelDownloaded(wanted)
            .addOnSuccessListener { downloaded ->
                if (downloaded) {
                    finish(State.READY)
                } else {
                    change(State.DOWNLOADING)
                    models.download(wanted, DownloadConditions.Builder().build())
                        .addOnSuccessListener { finish(State.READY) }
                        .addOnFailureListener { finish(State.FAILED) }
                }
            }
            .addOnFailureListener { finish(State.FAILED) }
    }

    /**
     * Reads [trajectory] as handwriting that follows the text [before]. [onResult] gets the
     * readings, the most likely one first, and none when the model is not ready, the
     * trajectory is empty or nothing could be read.
     */
    override fun recognize(trajectory: Trajectory, before: String, onResult: (List<String>) -> Unit) =
        recognize(AirWriting.strokes(trajectory), before, onResult)

    /** Reads [strokes] as handwriting that follows the text [before]. */
    fun recognize(strokes: List<List<InkPoint>>, before: String, onResult: (List<String>) -> Unit) {
        val reader = recognizer
        if (closed || reader == null || strokes.none { it.isNotEmpty() }) {
            onResult(emptyList())
            return
        }
        val ink = Ink.builder()
        for (stroke in strokes) {
            if (stroke.isEmpty()) continue
            val line = Ink.Stroke.builder()
            for (point in stroke) line.addPoint(Ink.Point.create(point.x, point.y, point.timeMillis))
            ink.addStroke(line.build())
        }
        val reading = if (before.isEmpty()) {
            reader.recognize(ink.build())
        } else {
            // The model takes the text before the writing into account, as a reader would:
            // after HELL a circle is the letter O, after 12 it is the digit 0.
            reader.recognize(ink.build(), RecognitionContext.builder().setPreContext(before.takeLast(MAX_BEFORE)).build())
        }
        reading
            .addOnSuccessListener { result -> if (!closed) onResult(result.candidates.map { it.text }) }
            .addOnFailureListener { if (!closed) onResult(emptyList()) }
    }

    /** Lets go of the model. Nothing is answered after this. */
    fun close() {
        closed = true
        onState = null
        recognizer?.close()
        recognizer = null
    }

    private fun finish(result: State) {
        preparing = false
        if (closed) return
        if (result == State.READY && recognizer == null) {
            recognizer = DigitalInkRecognition.getClient(
                DigitalInkRecognizerOptions.builder(requireNotNull(model))
                    .setMaxResultCount(MAX_READINGS)
                    .build()
            )
        }
        change(result)
    }

    private fun change(next: State) {
        if (closed) return
        state = next
        onState?.invoke(next)
    }

    companion object {
        const val DISPLAY_NAME = "ML Kit Digital Ink Recognition Model"

        /** The language the model reads, as a BCP 47 tag. ML Kit has a model for each of about 300. */
        const val LANGUAGE_TAG = "en-US"

        /**
         * How many readings the model is asked for. Its first ones may hold a sign or more
         * characters than were asked for, so more are taken than the model gives by itself.
         */
        const val MAX_READINGS = 20

        /** The model looks at no more than this many characters before the writing. */
        const val MAX_BEFORE = 20
    }
}
