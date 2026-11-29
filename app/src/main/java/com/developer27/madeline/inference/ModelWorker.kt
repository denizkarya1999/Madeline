package com.developer27.madeline.inference

import java.util.concurrent.Executors

/**
 * The one thread the PyTorch model runs on, one piece of work after the other. The model is
 * loaded and asked only from inside [execute].
 */
internal object ModelWorker {
    private val worker = Executors.newSingleThreadExecutor { task -> Thread(task, "MadelineModels") }

    /** Runs [work] on the model's thread. May be called from anywhere. */
    fun execute(work: () -> Unit) = worker.execute(work)
}
