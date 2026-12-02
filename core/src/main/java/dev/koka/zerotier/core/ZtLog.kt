package dev.koka.zerotier.core

import java.io.File

/**
 * Writes engine traces and ARP activity to a file in the app's external files
 * directory. Some vendor ROMs (Transsion/HiOS, several TV boxes) hide third
 * party logcat output, and this is the only way to get diagnostics off such a
 * device without root.
 *
 * Disabled unless [file] is set by the service.
 */
object ZtLog {

    @Volatile
    var file: File? = null

    private val lock = Any()

    fun start(target: File) {
        runCatching {
            target.parentFile?.mkdirs()
            target.writeText("")
            file = target
        }
    }

    fun stop() {
        file = null
    }

    fun write(tag: String, message: String) {
        val target = file ?: return
        synchronized(lock) {
            runCatching {
                if (target.length() > MAX_BYTES) return
                target.appendText("${System.currentTimeMillis()} [$tag] $message\n")
            }
        }
    }

    private const val MAX_BYTES = 3_000_000L
}
