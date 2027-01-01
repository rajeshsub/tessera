package io.github.rajeshsub.tessera

import android.app.Application
import android.util.Log
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber

@HiltAndroidApp
class TesseraApp : Application() {
    override fun onCreate() {
        super.onCreate()
        plantTimberTree()
        Timber.tag("Tessera").i("Started, dist flavor: %s", DIST_FLAVOR)
    }

    private fun plantTimberTree() {
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        } else {
            Timber.plant(RedactingReleaseTree())
        }
    }
}

private class RedactingReleaseTree : Timber.Tree() {
    override fun log(
        priority: Int,
        tag: String?,
        message: String,
        t: Throwable?,
    ) {
        if (priority < Log.ERROR) return
        Log.e(tag ?: "Tessera", message, t)
    }
}
