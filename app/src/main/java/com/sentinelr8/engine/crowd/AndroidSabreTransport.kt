package com.sentinelr8.engine.crowd

import com.sentinelr8.Edition
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * SABRE over Android broadcasts. Plugins are found by their exported receiver for
 * [SabreProtocol.ACTION_HANDSHAKE] in a package named `app.sabre.*` (the manifest's `<queries>`
 * makes them visible on Android 11+), and every host-to-plugin broadcast names that receiver
 * explicitly. Replies come back as broadcasts targeted at this package and are picked up by a
 * runtime receiver registered for the client's per-run reply actions.
 */
class AndroidSabreTransport(
    private val context: Context,
    /** Activity the plugin's alternative startup hands control back to. */
    private val callbackActivityClass: String
) : SabreTransport {

    private var receiver: BroadcastReceiver? = null

    override fun discoverPlugins(): List<SabrePluginEndpoint> {
        val pm = context.packageManager
        val query = Intent(SabreProtocol.ACTION_HANDSHAKE)
        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryBroadcastReceivers(query, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryBroadcastReceivers(query, 0)
            }
        }.getOrDefault(emptyList())

        val found = resolved.mapNotNull { it.activityInfo }
            .filter { it.packageName.startsWith(SabreProtocol.PLUGIN_PACKAGE_PREFIX) && it.exported }
            .map { SabrePluginEndpoint(it.packageName, it.name) }
            .distinctBy { it.packageName }
            .sortedBy { if (it.packageName == Edition.PREFERRED_CROWD_PLUGIN) 0 else 1 }
        if (found.isNotEmpty()) return found

        // A plugin that does not declare the handshake filter: the spec's default receiver name.
        val pkg = Edition.PREFERRED_CROWD_PLUGIN
        if (pkg.isEmpty()) return emptyList()
        val installed = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
        }.isSuccess
        return if (installed) listOf(SabrePluginEndpoint(pkg, "$pkg.MainBroadcastReceiver")) else emptyList()
    }

    override fun sendToPlugin(endpoint: SabrePluginEndpoint, action: String, data: String?): Boolean = runCatching {
        val intent = Intent(action)
            .setComponent(ComponentName(endpoint.packageName, endpoint.receiverClass))
            .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES or Intent.FLAG_RECEIVER_FOREGROUND)
        if (data != null) intent.putExtra(SabreProtocol.EXTRA_DATA, data)
        context.sendBroadcast(intent)
        true
    }.onFailure { Log.w(TAG, "SABRE broadcast $action refused", it) }.getOrDefault(false)

    override fun launchAlternativeStartup(packageName: String, activityClass: String): Boolean = runCatching {
        val intent = Intent()
            .setComponent(ComponentName(packageName, activityClass))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("callback_app", context.packageName)
            .putExtra("callback_component", callbackActivityClass)
        context.startActivity(intent)
        true
    }.onFailure { Log.w(TAG, "SABRE alternative startup refused", it) }.getOrDefault(false)

    /** Starts listening for the plugin's replies. Exported: they come from another app. */
    fun register(actions: List<String>, onBroadcast: (action: String?, data: String?) -> Unit) {
        unregister()
        val filter = IntentFilter().apply { actions.forEach(::addAction) }
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                // The receiver is exported: a malformed sender (e.g. extras holding a Parcelable
                // class we cannot unmarshal, which throws BadParcelableException) must not crash
                // the scan service's process from the main thread.
                runCatching {
                    onBroadcast(intent?.action, intent?.getStringExtra(SabreProtocol.EXTRA_DATA))
                }.onFailure { Log.w(TAG, "SABRE reply ${intent?.action} dropped", it) }
            }
        }
        ContextCompat.registerReceiver(context, r, filter, ContextCompat.RECEIVER_EXPORTED)
        receiver = r
    }

    fun unregister() {
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
    }

    private companion object {
        const val TAG = "SentinelSabre"
    }
}
