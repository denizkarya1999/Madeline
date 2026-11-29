package com.developer27.madeline.inference

import java.util.concurrent.Executors

/**
 * The one thread the two PyTorch models run on, one piece of work after the other. A model is
 * loaded and asked only from inside [execute].
 */
internal object ModelWorker {
    private val worker = Executors.newSingleThreadExecutor { task -> Thread(task, "MadelineModels") }

    /** Runs [work] on the models' thread. May be called from anywhere. */
    fun execute(work: () -> Unit) = worker.execute(work)
}
