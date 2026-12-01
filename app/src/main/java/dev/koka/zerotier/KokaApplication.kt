package dev.koka.zerotier

import android.app.Application
import com.zerotier.sdk.Node

class KokaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Touch the native core early so the UI can report a missing .so
        // instead of failing later, mid-connection.
        Node.ensureLoaded()
    }
}
