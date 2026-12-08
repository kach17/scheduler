package sched.app.platform

import android.os.Handler
import android.os.Looper
import sched.app.presentation.Timer
import sched.app.presentation.Worker
import java.util.concurrent.Executors

/** One-shot timer on the main thread. */
class MainThreadTimer : Timer {
    private val main = Handler(Looper.getMainLooper())
    override fun after(ms: Long, block: () -> Unit): () -> Unit {
        val r = Runnable(block)
        main.postDelayed(r, ms)
        return { main.removeCallbacks(r) }
    }
}

/** Database work off the main thread, result back on it. One thread, so actions keep their order. */
class BackgroundWorker : Worker {
    private val pool = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    override fun <T> run(job: () -> T, done: (T) -> Unit) {
        pool.execute { val r = job(); main.post { done(r) } }
    }
    fun shutdown() = pool.shutdown()
}
