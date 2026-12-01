package dev.koka.zerotier.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tiny persistence layer. Networks are stored as JSON so the format can grow
 * without a database migration.
 */
class KokaPrefs(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun networks(): List<NetworkRecord> {
        val raw = prefs.getString(KEY_NETWORKS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    add(
                        NetworkRecord(
                            nwid = o.getLong("nwid"),
                            label = o.optString("label", ""),
                            enabled = o.optBoolean("enabled", true),
                            allowManaged = o.optBoolean("allowManaged", true),
                            allowGlobal = o.optBoolean("allowGlobal", false),
                            allowDefault = o.optBoolean("allowDefault", false),
                            allowDns = o.optBoolean("allowDns", true),
                            addedAt = o.optLong("addedAt", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveNetworks(networks: List<NetworkRecord>) {
        val array = JSONArray()
        networks.forEach { n ->
            array.put(
                JSONObject().apply {
                    put("nwid", n.nwid)
                    put("label", n.label)
                    put("enabled", n.enabled)
                    put("allowManaged", n.allowManaged)
                    put("allowGlobal", n.allowGlobal)
                    put("allowDefault", n.allowDefault)
                    put("allowDns", n.allowDns)
                    put("addedAt", n.addedAt)
                },
            )
        }
        prefs.edit().putString(KEY_NETWORKS, array.toString()).apply()
    }

    fun addNetwork(nwid: Long): Boolean {
        if (networks().any { it.nwid == nwid }) return false
        saveNetworks(networks() + NetworkRecord(nwid = nwid))
        return true
    }

    fun removeNetwork(nwid: Long) {
        saveNetworks(networks().filterNot { it.nwid == nwid })
    }

    fun updateNetwork(nwid: Long, transform: (NetworkRecord) -> NetworkRecord) {
        saveNetworks(networks().map { if (it.nwid == nwid) transform(it) else it })
    }

    fun enabledNetworks(): List<NetworkRecord> = networks().filter { it.enabled }

    fun settings(): KokaSettings = KokaSettings(
        startOnBoot = prefs.getBoolean(KEY_BOOT, true),
        showNotificationDetails = prefs.getBoolean(KEY_NOTIFICATION, true),
        themeMode = prefs.getString(KEY_THEME, "dark") ?: "dark",
        customPlanet = prefs.getString(KEY_PLANET, "") ?: "",
    )

    fun saveSettings(settings: KokaSettings) {
        prefs.edit()
            .putBoolean(KEY_BOOT, settings.startOnBoot)
            .putBoolean(KEY_NOTIFICATION, settings.showNotificationDetails)
            .putString(KEY_THEME, settings.themeMode)
            .putString(KEY_PLANET, settings.customPlanet)
            .apply()
    }

    /** Set when the user explicitly stopped the tunnel, so boot receivers stay quiet. */
    var wasRunningWhenStopped: Boolean
        get() = prefs.getBoolean(KEY_WAS_RUNNING, false)
        set(value) = prefs.edit().putBoolean(KEY_WAS_RUNNING, value).apply()

    private companion object {
        const val FILE = "kokazero"
        const val KEY_NETWORKS = "networks"
        const val KEY_BOOT = "start_on_boot"
        const val KEY_NOTIFICATION = "notification_details"
        const val KEY_THEME = "theme_mode"
        const val KEY_PLANET = "planet"
        const val KEY_WAS_RUNNING = "was_running"
    }
}
