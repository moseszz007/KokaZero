package dev.koka.zerotier.vpn

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/**
 * Picks the right entry point for the current device: on a TV the leanback
 * activity (`TvMainActivity`), everywhere else the phone launcher activity.
 *
 * The VPN module must not reference app classes directly, so the activity is
 * resolved from the package manager instead of a hardcoded class name.
 */
internal fun resolveLaunchIntent(context: Context): Intent? {
    val pm = context.packageManager

    val isTelevision = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
        pm.hasSystemFeature(PackageManager.FEATURE_TELEVISION)

    if (isTelevision) {
        val leanback = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
            .setPackage(context.packageName)
        val resolved = pm.queryIntentActivities(leanback, 0).firstOrNull()
        if (resolved != null) {
            return Intent()
                .setClassName(context.packageName, resolved.activityInfo.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    return pm.getLaunchIntentForPackage(context.packageName)
        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
