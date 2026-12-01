package dev.koka.zerotier.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.zerotier.sdk.Node
import com.zerotier.sdk.ResultCode
import com.zerotier.sdk.VirtualNetworkConfig
import dev.koka.zerotier.core.KokaPrefs
import dev.koka.zerotier.core.NetworkRecord
import dev.koka.zerotier.core.NetworkView
import dev.koka.zerotier.core.NodeView
import dev.koka.zerotier.core.TunnelPhase
import dev.koka.zerotier.core.ZtDataStore
import dev.koka.zerotier.core.ZtEngine
import dev.koka.zerotier.core.formatMac
import dev.koka.zerotier.core.formatNwid
import dev.koka.zerotier.core.ipOrEmpty
import dev.koka.zerotier.core.maxBits
import dev.koka.zerotier.core.prefixLength
import java.io.File
import java.net.Inet4Address
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Foreground VpnService that owns the ZeroTier node and the TUN device.
 *
 * Lifecycle: start() -> foreground notification -> node init -> join enabled
 * networks -> wait for the first netconf -> establish TUN -> bridge packets.
 * Any later netconf change re-establishes the TUN (addresses/routes changed).
 */
class KokaVpnService : VpnService() {

    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var bootJob: Job? = null

    private lateinit var prefs: KokaPrefs
    private var engine: ZtEngine? = null
    private var bridge: TunBridge? = null
    private var tun: ParcelFileDescriptor? = null

    private val tunLock = Any()
    private var currentSignature: String = ""
    private val observers = mutableListOf<Job>()

    override fun onCreate() {
        super.onCreate()
        prefs = KokaPrefs(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                prefs.wasRunningWhenStopped = true
                tearDown()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_RESTART -> {
                tearDown()
                wakeScope()
                startTunnel()
                return START_STICKY
            }

            else -> {
                prefs.wasRunningWhenStopped = false
                startTunnel()
            }
        }
        return START_STICKY
    }

    // --- start / stop ---

    private fun wakeScope() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    private fun startTunnel() {
        if (engine?.isRunning == true) return

        runCatching {
            startForeground(NOTIFICATION_ID, buildNotification(getString(R.string.koka_connecting), null))
        }.onFailure { Log.w(TAG, "cannot enter foreground", it) }
        TunnelBus.serviceRunning.value = true
        if (TunnelBus.phase.value == TunnelPhase.OFF) TunnelBus.phase.value = TunnelPhase.CONNECTING

        if (scope.isActive.not()) wakeScope()
        bootJob = scope.launch { bootEngine() }
    }

    private suspend fun bootEngine() {
        if (!Node.isAvailable) {
            publishError(Node.loadError ?: getString(R.string.koka_core_missing))
            return
        }

        val store = ZtDataStore(File(filesDir, "zerotier"))
        val zt = ZtEngine(store)
        val result = zt.start()
        if (result != ResultCode.RESULT_OK) {
            publishError(getString(R.string.koka_node_failed, result.name))
            return
        }
        engine = zt
        zt.onFrame = { frame -> bridge?.onFrame(frame) }

        prefs.enabledNetworks().forEach { record -> zt.join(record.nwid) }

        TunnelBus.node.value = NodeView(
            available = true,
            error = null,
            address = zt.nodeAddress(),
            online = false,
            version = "",
            peers = 0,
        )

        observe(zt)

        // Give the controller a moment to hand out the first config, but never
        // block forever if the network is unreachable.
        withTimeoutOrNull(FIRST_CONFIG_TIMEOUT_MS) {
            while (zt.networks.value.values.none { it.isReady }) delay(150)
        }

        rebuildIfNeeded(zt.networks.value)
    }

    private fun observe(zt: ZtEngine) {
        observers += scope.launch {
            zt.networks.collect { configs ->
                rebuildIfNeeded(configs)
                publishNetworks(configs)
                refreshNotification()
            }
        }
        observers += scope.launch {
            zt.traffic.collect { TunnelBus.traffic.value = it }
        }
        observers += scope.launch {
            zt.online.collect { online ->
                TunnelBus.node.value = TunnelBus.node.value.copy(online = online)
            }
        }
        observers += scope.launch {
            zt.peers.collect { peers ->
                TunnelBus.node.value = TunnelBus.node.value.copy(peers = peers.size)
            }
        }
        observers += scope.launch {
            zt.events.collect { event -> Log.d(TAG, "node event: $event") }
        }
        observers += scope.launch {
            while (true) {
                delay(20_000)
                refreshNotification()
            }
        }
    }

    private fun rebuildIfNeeded(configs: Map<Long, VirtualNetworkConfig>) {
        val active = prefs.enabledNetworks()
            .mapNotNull { record -> configs[record.nwid]?.let { record to it } }
            .filter { (_, config) -> config.isReady }

        if (active.isEmpty()) {
            TunnelBus.phase.value = TunnelPhase.CONNECTING
            return
        }

        val signature = active.joinToString("|") { (record, config) ->
            "${record.nwid}:${config.netconfRevision}:${config.mtu}:" +
                "${record.allowManaged}:${record.allowDns}:${record.allowDefault}"
        }

        if (signature == currentSignature && tun != null) {
            TunnelBus.phase.value = TunnelPhase.ON
            return
        }

        synchronized(tunLock) {
            currentSignature = signature
            establishTun(active)
        }

        TunnelBus.phase.value = if (tun != null) TunnelPhase.ON else TunnelPhase.ERROR
        if (tun == null) TunnelBus.error.value = getString(R.string.koka_tun_failed)
    }

    private fun establishTun(active: List<Pair<NetworkRecord, VirtualNetworkConfig>>) {
        bridge?.close()
        bridge = null
        tun?.let { runCatching { it.close() } }
        tun = null

        val builder = Builder()
            .setSession("KokaZero")
            .setConfigureIntent(configureIntent())

        var mtu = Int.MAX_VALUE
        var hasDns = false

        active.forEach { pair ->
            val record = pair.first
            val config = pair.second
            if (config.mtu > 0) mtu = minOf(mtu, config.mtu)

            if (record.allowManaged) {
                config.assignedAddresses.orEmpty().forEach addrLoop@ { socket ->
                    val ip = socket.address ?: return@addrLoop
                    if (ip.maxBits() != 32) return@addrLoop // IPv6 needs NDP proxying
                    val prefix = socket.prefixLength(24)
                    runCatching {
                        builder.addAddress(ip, prefix)
                        builder.addRoute(ip, prefix)
                    }
                }

                config.routes.orEmpty().forEach routeLoop@ { route ->
                    if (!route.isActive) return@routeLoop
                    val address = route.target?.address ?: return@routeLoop
                    if (address.maxBits() != 32) return@routeLoop
                    val prefix = route.target.prefixLength(24)
                    runCatching { builder.addRoute(address, prefix) }
                }
            }

            if (record.allowGlobal || record.allowDefault) {
                runCatching { builder.addRoute("0.0.0.0", 0) }
            }

            if (record.allowDns) {
                config.dns?.servers?.forEach { server ->
                    val address = server.address
                    if (address is Inet4Address) {
                        runCatching {
                            builder.addDnsServer(address)
                            hasDns = true
                        }
                    }
                }
            }
        }

        if (mtu == Int.MAX_VALUE) mtu = DEFAULT_MTU
        builder.setMtu(mtu.coerceIn(576, 9000))

        // Let IPv6 bypass the tunnel until NDP proxying lands, otherwise hosts
        // with IPv6 would lose all connectivity while the VPN is up.
        runCatching { builder.allowFamily(android.system.OsConstants.AF_INET6) }

        val established = try {
            builder.establish()
        } catch (t: Throwable) {
            Log.e(TAG, "establish() failed", t)
            null
        }

        if (established == null) {
            Log.e(TAG, "VPN permission was not granted")
            return
        }

        tun = established
        val created = TunBridge(engine!!, established, mtu.coerceIn(576, 9000), active)
        bridge = created
        engine?.onFrame = { frame -> created.onFrame(frame) }
        if (!hasDns) Log.i(TAG, "no managed DNS servers for the active networks")
    }

    private fun publishNetworks(configs: Map<Long, VirtualNetworkConfig>) {
        val records = prefs.networks().associateBy { it.nwid }
        val views = configs.values.map { config ->
            val record = records[config.nwid]
            NetworkView(
                nwid = config.nwid,
                name = record?.displayName ?: config.name ?: formatNwid(config.nwid),
                enabled = record?.enabled ?: false,
                statusCode = config.status.id,
                statusText = statusToString(config),
                ok = config.isReady,
                ips = config.assignedAddresses.orEmpty().mapNotNull { it.ipOrEmpty().ifBlank { null } },
                routes = config.routes.orEmpty().mapNotNull {
                    it.target?.let { target -> "${target.ipOrEmpty()}/${target.prefixLength()}" }
                },
                dns = config.dns?.servers.orEmpty().mapNotNull { it.ipOrEmpty().ifBlank { null } },
                mtu = config.mtu,
                mac = formatMac(config.mac),
                isPrivate = config.type.id == 0,
                netconfRevision = config.netconfRevision,
            )
        }.sortedBy { it.nwid }
        TunnelBus.networks.value = views
    }

    private fun statusToString(config: VirtualNetworkConfig): String = when (config.status.id) {
        0 -> getString(R.string.koka_status_requesting)
        1 -> getString(R.string.koka_status_ok)
        2 -> getString(R.string.koka_status_denied)
        3 -> getString(R.string.koka_status_not_found)
        4 -> getString(R.string.koka_status_port_error)
        5 -> getString(R.string.koka_status_client_old)
        6 -> getString(R.string.koka_status_auth)
        else -> getString(R.string.koka_status_unknown)
    }

    private fun refreshNotification() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val running = TunnelBus.phase.value == TunnelPhase.ON
        val text = if (running) {
            getString(R.string.koka_connected_networks, TunnelBus.networks.value.count { it.ok })
        } else {
            getString(R.string.koka_connecting)
        }
        val traffic = TunnelBus.traffic.value
        val details = if (prefs.settings().showNotificationDetails) {
            "в†‘${traffic.txPackets}  в†“${traffic.rxPackets}"
        } else {
            null
        }
        runCatching { manager.notify(NOTIFICATION_ID, buildNotification(text, details)) }
    }

    private fun buildNotification(text: String, details: String?): Notification {
        val content = PendingIntent.getActivity(
            this,
            0,
            launchIntent(),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, KokaVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_koka)
            .setContentTitle("KokaZero")
            .setContentText(text)
            .setSubText(details)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(content)
            .addAction(0, getString(R.string.action_disconnect), stop)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    /** Opens the launcher activity without importing the app module. */
    private fun launchIntent(): Intent =
        packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent(Intent.ACTION_MAIN).setPackage(packageName)

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_tunnel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.channel_tunnel_description)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }

    private fun configureIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        2,
        launchIntent(),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun publishError(message: String) {
        Log.e(TAG, message)
        TunnelBus.error.value = message
        TunnelBus.phase.value = TunnelPhase.ERROR
        val manager = getSystemService(NotificationManager::class.java)
        runCatching { manager?.notify(NOTIFICATION_ID, buildNotification(message, null)) }
        prefs.wasRunningWhenStopped = true
        stopSelf()
    }

    private fun tearDown() {
        bootJob?.cancel()
        bootJob = null
        observers.forEach { it.cancel() }
        observers.clear()

        synchronized(tunLock) {
            bridge?.close()
            bridge = null
            tun?.let { runCatching { it.close() } }
            tun = null
            currentSignature = ""
        }

        val zt = engine
        if (zt != null) {
            zt.onFrame = null
            prefs.enabledNetworks().forEach { record ->
                runCatching { zt.leave(record.nwid) }
            }
            zt.stop()
        }
        engine = null

        TunnelBus.reset()
        TunnelBus.node.value = TunnelBus.node.value.copy(address = "")
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
    }

    override fun onRevoke() {
        Log.w(TAG, "VPN permission revoked, stopping")
        tearDown()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        runCatching { tearDown() }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "KokaVpnService"

        const val ACTION_START = "dev.koka.zerotier.action.START"
        const val ACTION_STOP = "dev.koka.zerotier.action.STOP"
        const val ACTION_RESTART = "dev.koka.zerotier.action.RESTART"

        private const val CHANNEL_ID = "tunnel"
        private const val NOTIFICATION_ID = 1001

        private const val DEFAULT_MTU = 2800
        private const val FIRST_CONFIG_TIMEOUT_MS = 20_000L

        fun start(context: Context) {
            val intent = Intent(context, KokaVpnService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, KokaVpnService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
                .onFailure { context.stopService(Intent(context, KokaVpnService::class.java)) }
        }

        fun restart(context: Context) {
            val intent = Intent(context, KokaVpnService::class.java).setAction(ACTION_RESTART)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }
    }
}

