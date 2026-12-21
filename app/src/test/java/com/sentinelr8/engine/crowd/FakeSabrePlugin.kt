package com.sentinelr8.engine.crowd

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A SABRE plugin in memory, answering like SABRE Plus does (same discovery fields, same 9-field
 * alerts). Replies are delivered synchronously from [sendToPlugin], before the client awaits them.
 */
class FakeSabrePlugin : SabreTransport {
    lateinit var client: SabreCrowdClient

    var installed = true
    /** False models SABRE Plus before the user allows this host: the handshake gets no answer. */
    var answersHandshake = true
    /** The discovery reply this plugin sends. */
    var discovery: String = DISCOVERY
    /** Fetch replies for a request id; null leaves the fetch unanswered. */
    var fetchReplies: ((requestId: String) -> List<String>)? = { id -> listOf(fetchResponse(id, emptyList())) }

    val sent = mutableListOf<Pair<String, String?>>()
    val altStartups = mutableListOf<String>()
    val altStartupPackages = mutableListOf<String>()

    override fun discoverPlugins(): List<SabrePluginEndpoint> =
        if (installed) listOf(SabrePluginEndpoint(PKG, "$PKG.MainBroadcastReceiver")) else emptyList()

    override fun sendToPlugin(endpoint: SabrePluginEndpoint, action: String, data: String?): Boolean {
        sent += action to data
        val req = data?.let { Json.parseToJsonElement(it).jsonObject }
        val replyAction = req?.get("response_action")?.jsonPrimitive?.content
        when (action) {
            SabreProtocol.ACTION_HANDSHAKE -> if (answersHandshake) client.onBroadcast(replyAction, discovery)
            REQUEST_ACTION -> {
                val id = req!!["request_id"]!!.jsonPrimitive.content
                fetchReplies?.invoke(id)?.forEach { client.onBroadcast(replyAction, it) }
            }
        }
        return true
    }

    override fun launchAlternativeStartup(packageName: String, activityClass: String): Boolean {
        altStartups += activityClass
        altStartupPackages += packageName
        return true
    }

    fun requests(action: String) = sent.filter { it.first == action }

    companion object {
        const val PKG = "app.sabre.wzsabre"
        const val REQUEST_ACTION = "app.sabre.wzsabre.REQUEST"
        const val SHUTDOWN_ACTION = "app.sabre.wzsabre.SHUTDOWN"

        /** What SABRE Plus 1.11.1's MainBroadcastReceiver sends back. */
        val DISCOVERY = """
            {"id":"app.sabre.wzsabre","name":"SABRE Plus (CHP, Waze, Caltrans)","package_name":"app.sabre.wzsabre",
             "version":"1.11.1","supported_sources":[{"id":"chp","name":"CHP Live Feed"},{"id":"waze","name":"Waze"}],
             "request_action":"app.sabre.wzsabre.REQUEST","report_action":"app.sabre.wzsabre.REPORT",
             "confirm_action":"app.sabre.wzsabre.CONFIRM","discard_action":"app.sabre.wzsabre.DISCARD",
             "shutdown_action":"app.sabre.wzsabre.SHUTDOWN",
             "alternative_startup_activity":"app.sabre.wzsabre.AltStartupActivity"}
        """.trimIndent()

        fun alert(
            source: String,
            id: String,
            type: String,
            lat: Double,
            lon: Double,
            street: String? = "I-280 N",
            reportTs: Long = 1_700_000_000,
            confirmTs: Long? = null
        ): String =
            """{"alert_source":"$source","alert_id":"$id","type":"$type","lat":$lat,"lon":$lon,""" +
                """"heading_deg":-720.0,"street_name":${street?.let { "\"$it\"" } ?: "null"},""" +
                """"report_ts":$reportTs,"confirm_ts":${confirmTs ?: "null"}}"""

        fun fetchResponse(requestId: String, alerts: List<String>, nBatches: Int = 1, batchId: Int = 0): String =
            """{"request_id":"$requestId","error_message":null,"response":{"n_batches":$nBatches,"batch_id":$batchId,""" +
                """"alerts":[${alerts.joinToString(",")}]}}"""
    }
}
