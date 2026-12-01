package dev.koka.zerotier.core

import com.zerotier.sdk.DataStoreGetListener
import com.zerotier.sdk.DataStorePutListener
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

/**
 * File backed identity/config store. ZeroTier keeps `identity.public`,
 * `identity.secret`, `networks.d/<nwid>.conf`, `peers.d/<id>`, `planet` and so on.
 *
 * The directory must be private to the app: `identity.secret` is the node's
 * private key.
 */
class ZtDataStore(private val root: File) : DataStoreGetListener, DataStorePutListener {

    init {
        root.mkdirs()
    }

    override fun onDataStoreGet(name: String, outBuffer: ByteArray): Long {
        val file = resolve(name) ?: return -2
        if (!file.isFile) return -1
        return try {
            // Never hand back a truncated object: ZeroTier would treat the
            // partial blob as a complete one.
            if (file.length() > outBuffer.size) return -2
            val length = file.length().toInt()
            FileInputStream(file).use { input ->
                var read = 0
                while (read < length) {
                    val n = input.read(outBuffer, read, length - read)
                    if (n <= 0) break
                    read += n
                }
            }
            length.toLong()
        } catch (e: IOException) {
            -2
        }
    }

    override fun onDataStorePut(name: String, data: ByteArray, secure: Boolean): Int {
        val file = resolve(name) ?: return 1
        return try {
            file.parentFile?.mkdirs()
            // Atomic replace: a crash mid-write must never truncate identity.secret.
            val temp = File(file.parentFile, "${file.name}.tmp")
            FileOutputStream(temp).use { out ->
                out.write(data)
                out.flush()
                out.fd.sync()
            }
            if (secure) {
                temp.setReadable(false, false)
                temp.setWritable(false, false)
                temp.setReadable(true, true)
                temp.setWritable(true, true)
            }
            if (!temp.renameTo(file)) {
                temp.copyTo(file, overwrite = true)
                temp.delete()
            }
            0
        } catch (e: IOException) {
            1
        }
    }

    override fun onDelete(name: String): Int {
        val file = resolve(name) ?: return 1
        return try {
            if (file.exists() && !file.delete()) return 1
            0
        } catch (e: SecurityException) {
            1
        }
    }

    fun nodeAddress(): String? {
        val file = File(root, "identity.public")
        if (!file.isFile) return null
        val identity = runCatching { file.readText().trim() }.getOrNull() ?: return null
        val hex = identity.substringBefore(':').trim().lowercase()
        if (!hex.matches(Regex("[0-9a-f]{10}"))) return null
        val value = hex.toULongOrNull(16) ?: return null
        return formatNodeAddress(value.toLong())
    }

    fun wipe() {
        root.deleteRecursively()
        root.mkdirs()
    }

    private fun resolve(name: String): File? {
        if (name.isEmpty()) return null
        if (name.contains("..") || name.contains('\\') || name.startsWith('/')) return null
        return File(root, name)
    }
}

