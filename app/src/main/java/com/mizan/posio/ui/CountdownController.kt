package com.mizan.posio.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Manages self-timer countdown ticks on the provided coroutine scope.
 */
class CountdownController {

    private var job: Job? = null

    val isRunning: Boolean
        get() = job?.isActive == true

    fun start(
        seconds: Int,
        scope: CoroutineScope,
        onTick: (Int) -> Unit,
        onFinished: () -> Unit
    ) {
        cancel()
        if (seconds <= 0) {
            onFinished()
            return
        }
        job = scope.launch {
            for (remaining in seconds downTo 1) {
                onTick(remaining)
                delay(1000L)
            }
            job = null
            onFinished()
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
    }
}
