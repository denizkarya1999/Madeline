package com.developer27.madeline

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.developer27.madeline.databinding.ActivityInferenceBinding
import com.developer27.madeline.inference.InferenceModel
import com.developer27.madeline.inference.ModelAvailability

/**
 * Inference mode. In Madeline 1.0 this screen is a placeholder: it lays out where the live
 * preview, the tracking controls and the results will go, and reports which models are
 * installed. It opens no camera, loads no model and shows no predictions.
 */
class InferenceActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityInferenceBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.fingerModelName.text = InferenceModel.FINGER_RECOGNITION.displayName
        binding.fingerModelStatus.setText(availabilityText(InferenceModel.FINGER_RECOGNITION))
        binding.gestureModelName.text = InferenceModel.GESTURE_RECOGNITION.displayName
        binding.gestureModelStatus.setText(availabilityText(InferenceModel.GESTURE_RECOGNITION))

        // Tracking needs both models, so the controls stay disabled until they exist.
        val pipelineReady = InferenceModel.values().all(ModelAvailability::isAvailable)
        binding.startTrackingButton.isEnabled = pipelineReady
        binding.stopTrackingButton.isEnabled = false
    }

    private fun availabilityText(model: InferenceModel): Int =
        if (ModelAvailability.isAvailable(model)) R.string.model_available else R.string.model_not_available
}
