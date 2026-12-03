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
import dev.koka.zerotier.core.MemberView
import dev.koka.zerotier.core.NetworkRecord
import dev.koka.zerotier.core.NetworkView
import dev.koka.zerotier.core.PeerPath
import dev.koka.zerotier.core.PeerView
import dev.koka.zerotier.core.formatNodeAddress
import dev.koka.zerotier.core.NodeView
import dev.koka.zerotier.core.TunnelPhase
import dev.koka.zerotier.core.ZtDataStore
import dev.koka.zerotier.core.ZtLog
import dev.koka.zerotier.core.ZtEngine
import dev.koka.zerotier.core.formatMac
import dev.koka.zerotier.core.formatNwid
import dev.koka.zerotier.core.ipOrEmpty
import dev.koka.zerotier.core.maskIpv4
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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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

    /** Never cancelled: the node must be shut down even while the service dies. */
    private val daemonScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var bootJob: Job? = null

    private lateinit var prefs: KokaPrefs
    private var engine: ZtEngine? = null
    @Volatile
    private var bridge: TunBridge? = null
    private var tun: ParcelFileDescriptor? = null

    private val tunLock = Any()
    private var currentSignature: String = ""
    private val observers = mutableListOf<Job>()

    private enum class TunResult { OK, NO_ADDRESSES, FAILED }

    /** Signature that produced "no addresses yet", to avoid retrying every second. */
    private var noAddressesSignature: String? = null

    /** Networks the engine is actually joined to right now. */
    private val joined = mutableSetOf<Long>()

    /** Serialises network-list changes coming from different threads. */
    private val syncLock = Any()

    override fun onCreate() {
        super.onCreate()
        prefs = KokaPrefs(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                tearDown()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_SYNC -> {
                val zt = engine
                if (zt == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (scope.isActive.not()) wakeScope()
                scope.launch { applyNetworks(zt, forceRebuild = true) }
                return START_STICKY
            }

            ACTION_RESTART -> {
                tearDown()
                wakeScope()
                startTunnel()
                return START_STICKY
            }

            ACTION_SCAN -> {
                bridge?.scan()
                return START_STICKY
            }

            else -> {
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

        // External files dir is readable over adb without root, which matters on
        // ROMs that hide third-party logcat output.
        getExternalFilesDir("logs")?.let { dir ->
            ZtLog.start(File(dir, "zt.log"))
            ZtLog.write("boot", "service starting, version ${packageManager.getPackageInfo(packageName, 0).versionName}")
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
        zt.onFatal = { message -> publishError(message) }

        applyNetworks(zt, forceRebuild = false)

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

        // tearDown() may have cancelled us while we were waiting for the netconf.
        currentCoroutineContext().ensureActive()
        rebuildIfNeeded(zt.networks.value)
    }

    /**
     * Brings the engine in sync with the saved network list without restarting
     * the node: joins new networks, leaves removed ones, then re-establishes the
     * TUN so routes follow the change.
     */
    private fun applyNetworks(zt: ZtEngine, forceRebuild: Boolean) {
        synchronized(syncLock) {
        val desired = prefs.enabledNetworks().map { it.nwid }.toSet()

        synchronized(joined) {
            joined.filterNot { it in desired }.toList().forEach { nwid ->
                runCatching { zt.leave(nwid) }
                joined.remove(nwid)
            }
            desired.filterNot { it in joined }.forEach { nwid ->
                if (zt.join(nwid) == ResultCode.RESULT_OK) joined.add(nwid)
            }
        }

        if (forceRebuild) {
            synchronized(tunLock) { currentSignature = "" }
        }
        rebuildIfNeeded(zt.networks.value)
        }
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
            var lastPeerSet = ""
            zt.peers.collect { peers ->
                val peerSet = peers.joinToString(",") { formatNodeAddress(it.address) }
                if (peerSet != lastPeerSet) {
                    lastPeerSet = peerSet
                    Log.i(TAG, "peers now: $peerSet")
                }
                // Peer timestamps are elapsedRealtime-based, not epoch.
                val now = android.os.SystemClock.elapsedRealtime()
                TunnelBus.node.value = TunnelBus.node.value.copy(
                    peers = peers.size,
                    peerList = peers.map { peer ->
                        PeerView(
                            address = formatNodeAddress(peer.address),
                            role = peer.role.name.removePrefix("PEER_ROLE_").lowercase(),
                            latency = peer.latency,
                            paths = peer.paths.mapNotNull { path ->
                                val endpoint = path.address ?: return@mapNotNull null
                                PeerPath(
                                    endpoint = "${endpoint.address?.hostAddress}:${endpoint.port}",
                                    preferred = path.preferred,
                                    lastSendAgoMs = if (path.lastSend > 0) now - path.lastSend else -1,
                                    lastReceiveAgoMs = if (path.lastReceive > 0) now - path.lastReceive else -1,
                                )
                            },
                        )
                    },
                )
            }
        }
        observers += scope.launch {
            zt.members.collect { members ->
                val now = android.os.SystemClock.elapsedRealtime()
                val peers = zt.peers.value.associateBy { it.address }
                TunnelBus.node.value = TunnelBus.node.value.copy(
                    members = members.map { member ->
                        MemberView(
                            nwid = member.nwid,
                            ip = member.ip,
                            nodeAddress = formatNodeAddress(member.node),
                            latency = peers[member.node]?.latency ?: 0,
                            lastSeenAgoMs = if (member.lastSeen > 0) {
                                (now - member.lastSeen).coerceAtLeast(0)
                            } else {
                                -1
                            },
                            isSelf = member.isSelf,
                        )
                    },
                )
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
        val zt = engine ?: return

        val active = prefs.enabledNetworks()
            .mapNotNull { record -> configs[record.nwid]?.let { record to it } }
            .filter { (_, config) -> config.isReady }

        if (active.isEmpty()) {
            // Nothing to route: drop the interface instead of leaving a dead
            // tunnel with a VPN indicator on the status bar.
            closeTun()
            currentSignature = ""
            TunnelBus.error.value = null

            if (prefs.enabledNetworks().isEmpty()) {
                // The user disabled every network (or switched to one that is
                // still being configured): a tunnel without routes is useless.
                TunnelBus.phase.value = TunnelPhase.OFF
                stopSelf()
            } else {
                TunnelBus.phase.value = TunnelPhase.CONNECTING
            }
            return
        }

        val signature = active.joinToString("|") { (record, config) ->
            val dns = config.dns?.servers.orEmpty().joinToString(",") { it.ipOrEmpty() }
            "${record.nwid}:${config.netconfRevision}:${config.mtu}:" +
                "${record.allowManaged}:${record.allowDns}:${record.allowGlobal}:${record.allowDefault}:$dns"
        }

        if (signature == currentSignature && tun != null) {
            TunnelBus.phase.value = TunnelPhase.ON
            TunnelBus.error.value = null
            return
        }

        // The controller has not handed out addresses yet: keep waiting instead of
        // rebuilding the interface (or reporting a VPN failure) every second.
        if (signature == noAddressesSignature) {
            TunnelBus.phase.value = TunnelPhase.CONNECTING
            return
        }

        val result = synchronized(tunLock) {
            currentSignature = signature
            establishTun(zt, active)
        }

        when (result) {
            TunResult.OK -> {
                noAddressesSignature = null
                TunnelBus.phase.value = TunnelPhase.ON
                TunnelBus.error.value = null
            }

            TunResult.NO_ADDRESSES -> {
                noAddressesSignature = signature
                TunnelBus.phase.value = TunnelPhase.CONNECTING
                TunnelBus.error.value = getString(R.string.koka_no_addresses)
            }

            TunResult.FAILED -> {
                TunnelBus.phase.value = TunnelPhase.ERROR
                TunnelBus.error.value = getString(R.string.koka_tun_failed)
            }
        }
    }

    /** Closes the interface and the bridge; safe to call twice. */
    private fun closeTun() {
        synchronized(tunLock) {
            bridge?.close()
            bridge = null
            tun?.let { runCatching { it.close() } }
            tun = null
            currentSignature = ""
        }
    }

    /**
     * Builds a new TUN and only then swaps it in: if the system refuses to
     * establish a new interface the previous tunnel keeps working.
     */
    private fun establishTun(
        zt: ZtEngine,
        active: List<Pair<NetworkRecord, VirtualNetworkConfig>>,
    ): TunResult {
        val builder = Builder()
            .setSession("KokaZero")
            .setConfigureIntent(configureIntent())

        // The node's own UDP traffic must never be routed back into the tunnel.
        runCatching { builder.addDisallowedApplication(packageName) }

        var mtu = Int.MAX_VALUE
        var hasDns = false
        var hasRoute = false

        active.forEach { pair ->
            val record = pair.first
            val config = pair.second
            if (config.mtu > 0) mtu = minOf(mtu, config.mtu)
            Log.i(
                TAG,
                "net ${formatNwid(config.nwid)} broadcast=${config.broadcastEnabled} " +
                    "bridge=${config.bridge} dhcp=${config.dhcp} routes=${config.routes?.size ?: 0}",
            )

            if (record.allowManaged) {
                config.assignedAddresses.orEmpty().forEach addrLoop@ { socket ->
                    val ip = socket.address ?: return@addrLoop
                    if (ip.maxBits() != 32) return@addrLoop // IPv6 needs NDP proxying
                    val prefix = socket.prefixLength(24)
                    val subnet = maskIpv4(ip, prefix)
                    Log.d(TAG, "address ${ip.hostAddress}/$prefix -> subnet $subnet/$prefix")
                    runCatching {
                        builder.addAddress(ip, prefix)
                        builder.addRoute(subnet, prefix)
                        hasRoute = true
                    }.onFailure { Log.w(TAG, "addAddress ${ip.hostAddress}/$prefix failed", it) }
                }

                // Managed routes are gated separately: private subnets are always
                // accepted, LAN-behind-a-gateway routes need "allow global", and
                // 0.0.0.0/0 needs "route all traffic". Installing a default route
                // for "allow global" used to blackhole the whole device.
                planRoutes(record, config).forEach routeLoop@ { planned ->
                    if (!planned.allowedBy(record)) {
                        Log.d(TAG, "route ${planned.address.hostAddress}/${planned.prefix} skipped (${planned.scope})")
                        return@routeLoop
                    }
                    val subnet = maskIpv4(planned.address, planned.prefix)
                    runCatching {
                        builder.addRoute(subnet, planned.prefix)
                        hasRoute = true
                    }.onFailure { Log.w(TAG, "addRoute $subnet/${planned.prefix} failed", it) }
                }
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
                config.dns?.domain?.takeIf { it.isNotBlank() }?.let { domain ->
                    runCatching { builder.addSearchDomain(domain) }
                }
            }
        }

        if (!hasRoute) {
            Log.i(TAG, "network config has no IPv4 addresses yet, waiting")
            return TunResult.NO_ADDRESSES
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
            Log.e(TAG, "establish() returned null (consent revoked or another VPN is active)")
            return TunResult.FAILED
        }

        // Swap only after the new interface exists.
        bridge?.close()
        tun?.let { runCatching { it.close() } }

        tun = established
        val created = TunBridge(zt, established, mtu.coerceIn(576, 9000), active)
        created.onClosed = {
            currentSignature = ""
            TunnelBus.phase.value = TunnelPhase.ERROR
            TunnelBus.error.value = getString(R.string.koka_tun_failed)
            // One quiet recovery attempt: the interface can disappear when the
            // system restarts networking (Wi-Fi switch, doze wake-up, ...).
            daemonScope.launch {
                delay(3_000)
                val current = engine
                if (current != null && prefs.enabledNetworks().isNotEmpty()) {
                    synchronized(tunLock) { currentSignature = "" }
                    rebuildIfNeeded(current.networks.value)
                }
            }
        }
        bridge = created
        zt.onFrame = { frame -> created.onFrame(frame) }
        if (!hasDns) Log.i(TAG, "no managed DNS servers for the active networks")
        TunnelBus.error.value = null
        return TunResult.OK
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
                    it.target?.let { target -> "${target.ipOrEmpty()}/${target.prefixLength(allowZero = true)}" }
                },
                dns = config.dns?.servers.orEmpty().mapNotNull { it.ipOrEmpty().ifBlank { null } },
                mtu = config.mtu,
                mac = formatMac(config.mac),
                isPrivate = config.type.id == 0,
                netconfRevision = config.netconfRevision,
                broadcastEnabled = config.broadcastEnabled,
                bridgeEnabled = config.bridge,
                dhcpEnabled = config.dhcp,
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
        val ready = TunnelBus.networks.value.filter { it.ok }
        val text = if (running) {
            ready.firstOrNull()?.let { getString(R.string.koka_connected_to, it.name) }
                ?: getString(R.string.koka_connected_networks, ready.size)
        } else {
            getString(R.string.koka_connecting)
        }
        val traffic = TunnelBus.traffic.value
        val details = if (prefs.settings().showNotificationDetails) {
            "↑${traffic.txPackets}  ↓${traffic.rxPackets}"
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
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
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
        stopSelf()
    }

    private fun tearDown() {
        bootJob?.cancel()
        bootJob = null
        observers.forEach { it.cancel() }
        observers.clear()

        closeTun()

        val zt = engine
        engine = null
        synchronized(joined) { joined.clear() }

        if (zt != null) {
            zt.onFrame = null
            zt.onFatal = null
            // Joining the native threads can take a moment: never do it on the
            // main thread (notification action / onRevoke / onDestroy).
            daemonScope.launch { runCatching { zt.stop() } }
        }

        ZtLog.write("boot", "service stopped")
        ZtLog.stop()

        val hadError = TunnelBus.phase.value == TunnelPhase.ERROR
        val lastError = TunnelBus.error.value
        TunnelBus.reset()
        TunnelBus.node.value = TunnelBus.node.value.copy(address = "")
        if (hadError) {
            // Keep the failure visible after the service is gone.
            TunnelBus.phase.value = TunnelPhase.ERROR
            TunnelBus.error.value = lastError
        }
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
        const val ACTION_SYNC = "dev.koka.zerotier.action.SYNC"
        const val ACTION_SCAN = "dev.koka.zerotier.action.SCAN"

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

        /**
         * Applies network list changes to a running tunnel. Does nothing when the
         * tunnel is down (the next start reads the preferences anyway).
         */
        fun sync(context: Context) {
            if (!TunnelBus.serviceRunning.value) return
            val intent = Intent(context, KokaVpnService::class.java).setAction(ACTION_SYNC)
            runCatching { context.startService(intent) }
        }

        /** Sweeps the joined subnets so the member list fills up immediately. */
        fun scanMembers(context: Context) {
            if (!TunnelBus.serviceRunning.value) return
            val intent = Intent(context, KokaVpnService::class.java).setAction(ACTION_SCAN)
            runCatching { context.startService(intent) }
        }
    }
}

