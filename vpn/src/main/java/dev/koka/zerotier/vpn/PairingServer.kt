package dev.koka.zerotier.vpn

import android.util.Log
import dev.koka.zerotier.core.KokaPrefs
import dev.koka.zerotier.core.parseNwid
import java.io.BufferedInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Tiny LAN web server that lets a phone add a network to the TV.
 *
 * The TV screen shows `http://<lan-ip>:<port>/pair/<token>` as a QR code. The
 * phone opens it in any browser, pastes the network id and the TV joins it.
 * Written for a 10-foot UI: no companion app, no accounts, no cloud.
 *
 * Security: one random token per session, only private-range clients, 4 KB body
 * limit, one request per connection, the server dies with the screen (or after
 * [LIFETIME_MS]).
 */
class PairingServer(
    private val prefs: KokaPrefs,
    private val onNetworkAdded: (Long) -> Unit,
) {

    private val running = AtomicBoolean(false)
    private var server: ServerSocket? = null
    private var thread: Thread? = null
    private var token: String = ""
    private var nodeAddress: String = ""
    private var startedAt: Long = 0L

    /** Set after [start]; the URL the QR code encodes. */
    @Volatile
    var url: String? = null
        private set

    @Volatile
    var localAddress: String? = null
        private set

    val isRunning: Boolean get() = running.get()

    fun start(nodeAddress: String): Boolean {
        if (running.get()) return true

        val ip = findLanAddress() ?: run {
            Log.w(TAG, "no LAN address available")
            return false
        }

        val socket = try {
            ServerSocket().apply {
                reuseAddress = true
                soTimeout = ACCEPT_TIMEOUT_MS
                bind(InetSocketAddress(ip, 0))
            }
        } catch (t: Throwable) {
            Log.w(TAG, "cannot bind pairing server", t)
            return false
        }

        token = (1..TOKEN_LENGTH)
            .map { TOKEN_ALPHABET.random() }
            .joinToString("")

        server = socket
        this.nodeAddress = nodeAddress
        startedAt = System.currentTimeMillis()
        localAddress = ip.hostAddress ?: return false
        url = "http://${ip.hostAddress}:${socket.localPort}/pair/$token"
        running.set(true)

        thread = Thread({ acceptLoop(socket) }, "koka-pairing").apply {
            isDaemon = true
            start()
        }
        Log.i(TAG, "pairing server on $url")
        return true
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        runCatching { server?.close() }
        server = null
        runCatching { thread?.join(800) }
        thread = null
        url = null
        localAddress = null
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (running.get() && System.currentTimeMillis() - startedAt < LIFETIME_MS) {
            val client = try {
                socket.accept()
            } catch (t: SocketTimeoutException) {
                continue
            } catch (t: Throwable) {
                if (running.get()) Log.w(TAG, "accept failed", t)
                break
            }

            runCatching { client.use { handle(it) } }
                .onFailure { Log.w(TAG, "pairing request failed", it) }
        }
        stop()
    }

    private fun handle(client: Socket) {
        if (!isPrivate(client.inetAddress)) {
            respond(client, 403, page("Доступ только из локальной сети"))
            return
        }
        client.soTimeout = READ_TIMEOUT_MS
        val input = BufferedInputStream(client.getInputStream())

        val requestLine = readLine(input) ?: return
        val parts = requestLine.split(' ')
        if (parts.size < 2) {
            respond(client, 400, page("Некорректный запрос"))
            return
        }
        val method = parts[0].uppercase(Locale.ROOT)
        val path = parts[1].substringBefore('?')

        val headers = mutableMapOf<String, String>()
        while (headers.size < HEADER_LIMIT) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase(Locale.ROOT)] =
                    line.substring(idx + 1).trim()
            }
        }

        val expectedPrefix = "/pair/$token"
        if (!path.startsWith(expectedPrefix)) {
            respond(client, 404, page("Ссылка устарела. Обновите QR на телевизоре."))
            return
        }

        when {
            method == "GET" -> respond(client, 200, formPage())

            method == "POST" -> {
                val length = headers["content-length"]?.toIntOrNull() ?: 0
                if (length <= 0 || length > MAX_BODY) {
                    respond(client, 413, page("Слишком большой запрос"))
                    return
                }
                val body = readBody(input, length).toString(Charsets.UTF_8)
                val nwid = parseNwid(URLDecoder.decode(body, "UTF-8").substringAfter("nwid=", ""))
                if (nwid == null) {
                    respond(client, 200, formPage(error = "Это не похоже на ID сети"))
                    return
                }
                prefs.addNetwork(nwid)
                onNetworkAdded(nwid)
                respond(client, 200, formPage(added = nwid))
            }

            else -> respond(client, 405, page("Метод не поддерживается"))
        }
    }

    private fun formPage(error: String? = null, added: Long? = null): String {
        val status = when {
            added != null -> """<p class="ok">Сеть добавлена. Телевизор подключается…</p>"""
            error != null -> """<p class="err">${escape(error)}</p>"""
            else -> ""
        }
        return page(
            """
            <h1>KokaZero</h1>
            <p class="sub">Добавить сеть на телевизор</p>
            $status
            <form method="post" action="/pair/$token">
              <input name="nwid" inputmode="text" autocomplete="off" autocapitalize="off"
                     spellcheck="false" placeholder="8056c2e21c000001" autofocus>
              <button type="submit">Добавить</button>
            </form>
            <p class="hint">ID сети — 16 символов из ZeroTier Central или вашего контроллера.
            Можно вставить из буфера.</p>
            <p class="node">Адрес этого узла: <code>$nodeAddress</code></p>
            """.trimIndent(),
        )
    }

    private fun page(body: String): String = """
        <!doctype html>
        <html lang="ru">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width, initial-scale=1">
          <title>KokaZero</title>
          <style>
            :root { color-scheme: dark; }
            body { margin: 0; padding: 28px 20px; background: #070a0f; color: #e9f1f7;
                   font: 16px/1.5 -apple-system, Roboto, sans-serif; }
            h1 { font-size: 30px; margin: 0 0 4px; font-weight: 600; letter-spacing: -.5px; }
            .sub { color: #8ca0b3; margin: 0 0 22px; }
            input { width: 100%; box-sizing: border-box; padding: 16px; font-size: 18px;
                    font-family: ui-monospace, Menlo, monospace; letter-spacing: 1px;
                    color: #e9f1f7; background: #10161f; border: 1px solid #25313f;
                    border-radius: 14px; }
            input:focus { outline: none; border-color: #34e5a8; }
            button { width: 100%; margin-top: 12px; padding: 16px; font-size: 17px;
                     font-weight: 600; color: #00261a; background: #34e5a8;
                     border: 0; border-radius: 14px; }
            .ok { color: #34e5a8; background: rgba(52,229,168,.12); padding: 12px 14px;
                  border-radius: 12px; }
            .err { color: #ff6b6b; background: rgba(255,107,107,.12); padding: 12px 14px;
                   border-radius: 12px; }
            .hint { color: #8ca0b3; font-size: 14px; margin-top: 18px; }
            .node { color: #8ca0b3; font-size: 14px; margin-top: 26px; }
            code { color: #7c8cff; font-size: 15px; }
          </style>
        </head>
        <body>$body</body>
        </html>
    """.trimIndent()

    private fun respond(client: Socket, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 $code OK\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        val out: OutputStream = client.getOutputStream()
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder(64)
        while (true) {
            val c = input.read()
            if (c == -1) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            if (sb.length > MAX_LINE) return null
            sb.append(c.toChar())
        }
    }

    /** InputStream.readNBytes is API 33+, so read exactly [length] bytes here. */
    private fun readBody(input: InputStream, length: Int): ByteArray {
        val buffer = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(buffer, read, length - read)
            if (n <= 0) break
            read += n
        }
        return if (read == length) buffer else buffer.copyOf(read)
    }

    private fun isPrivate(address: InetAddress): Boolean =
        address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress

    /** Picks a private LAN address, skipping loopback and VPN interfaces. */
    private fun findLanAddress(): InetAddress? {
        val candidates = mutableListOf<InetAddress>()
        runCatching {
            for (nif in NetworkInterface.getNetworkInterfaces()) {
                if (!nif.isUp || nif.isLoopback) continue
                val name = nif.name.lowercase(Locale.ROOT)
                if (name.startsWith("tun") || name.startsWith("tap") || name.startsWith("zt")) continue
                for (addr in nif.inetAddresses) {
                    if (addr is Inet4Address && addr.isSiteLocalAddress) candidates += addr
                }
            }
        }
        return candidates.firstOrNull { it.hostAddress?.startsWith("192.168.") == true }
            ?: candidates.firstOrNull()
    }

    private fun escape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private companion object {
        const val TAG = "KokaPairing"
        const val LIFETIME_MS = 10 * 60 * 1000L
        const val ACCEPT_TIMEOUT_MS = 1_000
        const val READ_TIMEOUT_MS = 5_000
        const val MAX_BODY = 4096
        const val MAX_LINE = 2048
        const val HEADER_LIMIT = 32
        const val TOKEN_LENGTH = 10
        const val TOKEN_ALPHABET = "abcdefghijkmnpqrstuvwxyz23456789"
    }
}
