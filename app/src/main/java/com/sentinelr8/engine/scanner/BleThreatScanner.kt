package com.sentinelr8.engine.scanner

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.sentinelr8.domain.model.RawSignalObservation
import com.sentinelr8.domain.model.SignalSource
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class BleThreatScanner(
    private val context: Context
) {
    private val _observations = MutableSharedFlow<RawSignalObservation>(
        replay = 0,
        extraBufferCapacity = 256
    )
    val observations: SharedFlow<RawSignalObservation> = _observations.asSharedFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _packetCount = MutableStateFlow(0L)
    val packetCount: StateFlow<Long> = _packetCount.asStateFlow()

    private var scanner: BluetoothLeScanner? = null
    private var activeCallback: ScanCallback? = null
    private var lastOnObservation: ((RawSignalObservation) -> Unit)? = null

    fun hasRequiredPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun start(onObservation: ((RawSignalObservation) -> Unit)? = null): Boolean {
        if (_isScanning.value) return true

        if (!hasRequiredPermissions()) {
            Log.w(TAG, "Missing BLE scan permissions; skipping BLE start")
            _isScanning.value = false
            return false
        }

        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter? = bluetoothManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            Log.w(TAG, "Bluetooth adapter unavailable or disabled")
            _isScanning.value = false
            return false
        }

        val bleScanner = adapter.bluetoothLeScanner
        if (bleScanner == null) {
            Log.w(TAG, "BluetoothLeScanner is null")
            _isScanning.value = false
            return false
        }

        val useExtended = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            (adapter.isLeExtendedAdvertisingSupported || adapter.isLeCodedPhySupported)

        val settings = buildScanSettings(useExtended = useExtended)

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                emitResult(result, onObservation)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                for (result in results) {
                    emitResult(result, onObservation)
                }
            }

            override fun onScanFailed(errorCode: Int) {
                Log.e(TAG, "BLE scan failed with errorCode=$errorCode")
                _isScanning.value = false
            }
        }

        lastOnObservation = onObservation

        return try {
            bleScanner.startScan(null, settings, callback)
            scanner = bleScanner
            activeCallback = callback
            _isScanning.value = true
            true
        } catch (se: SecurityException) {
            Log.e(TAG, "SecurityException starting BLE scan", se)
            _isScanning.value = false
            false
        } catch (t: Throwable) {
            if (useExtended) {
                Log.w(TAG, "Extended BLE scan failed; falling back to legacy scan settings", t)
                try {
                    val legacySettings = buildScanSettings(useExtended = false)
                    bleScanner.startScan(null, legacySettings, callback)
                    scanner = bleScanner
                    activeCallback = callback
                    _isScanning.value = true
                    true
                } catch (fallbackErr: Throwable) {
                    Log.e(TAG, "Fallback legacy BLE scan also failed", fallbackErr)
                    _isScanning.value = false
                    false
                }
            } else {
                Log.e(TAG, "Unexpected error starting BLE scan", t)
                _isScanning.value = false
                false
            }
        }
    }

    /**
     * Cycles the active BLE scan session to prevent Android from silently
     * downgrading continuous scans (>30 min) to opportunistic mode.
     */
    fun refreshScan(): Boolean {
        if (!_isScanning.value) return false
        val savedCallback = lastOnObservation
        Log.i(TAG, "Refreshing BLE scan session to avoid 30-min opportunistic downgrade")
        stop()
        return start(savedCallback)
    }

    private fun buildScanSettings(useExtended: Boolean): ScanSettings {
        val builder = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
            .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            .setReportDelay(0L)

        if (useExtended && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder
                .setLegacy(false)
                .setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
        }
        return builder.build()
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        val currentScanner = scanner
        val currentCallback = activeCallback
        scanner = null
        activeCallback = null
        _isScanning.value = false

        if (currentScanner != null && currentCallback != null) {
            try {
                if (hasRequiredPermissions()) {
                    currentScanner.stopScan(currentCallback)
                }
            } catch (se: SecurityException) {
                Log.w(TAG, "SecurityException stopping BLE scan", se)
            } catch (t: Throwable) {
                Log.w(TAG, "Error stopping BLE scan", t)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun emitResult(
        result: ScanResult,
        onObservation: ((RawSignalObservation) -> Unit)?
    ) {
        val device = result.device ?: return
        val mac = device.address?.uppercase(Locale.US) ?: return
        val record = result.scanRecord

        val deviceName = record?.deviceName?.takeIf { it.isNotBlank() }
            ?: run {
                val canReadName = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.BLUETOOTH_CONNECT
                    ) == PackageManager.PERMISSION_GRANTED
                if (canReadName) {
                    try {
                        device.name?.takeIf { it.isNotBlank() }
                    } catch (_: SecurityException) {
                        null
                    }
                } else {
                    null
                }
            }

        val serviceUuids = buildList {
            record?.serviceUuids?.forEach { parcelUuid ->
                add(parcelUuid.uuid.toString().uppercase(Locale.US))
            }
            record?.serviceData?.keys?.forEach { parcelUuid ->
                val uuidStr = parcelUuid.uuid.toString().uppercase(Locale.US)
                if (!contains(uuidStr)) add(uuidStr)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                record?.serviceSolicitationUuids?.forEach { parcelUuid ->
                    val uuidStr = parcelUuid.uuid.toString().uppercase(Locale.US)
                    if (!contains(uuidStr)) add(uuidStr)
                }
            }
        }

        val manufacturerIds = buildList {
            val mfgData = record?.manufacturerSpecificData
            if (mfgData != null) {
                for (i in 0 until mfgData.size()) {
                    add(mfgData.keyAt(i))
                }
            }
        }

        val payloadTag = extractKnownPayloadTag(record)
        val resolvedName = when {
            deviceName == null -> payloadTag
            payloadTag != null && !deviceName.contains(payloadTag, ignoreCase = true) ->
                "$deviceName $payloadTag"
            else -> deviceName
        }

        val observation = RawSignalObservation(
            macOrId = mac,
            nameOrSsid = resolvedName,
            rssi = result.rssi,
            source = SignalSource.BLE,
            serviceUuids = serviceUuids,
            manufacturerIds = manufacturerIds,
            frequencyMhz = null,
            timestampMs = System.currentTimeMillis()
        )

        _packetCount.value = _packetCount.value + 1L
        _observations.tryEmit(observation)
        onObservation?.invoke(observation)
    }

    private fun extractKnownPayloadTag(record: android.bluetooth.le.ScanRecord?): String? {
        if (record == null) return null
        record.serviceData?.values?.forEach { bytes ->
            val ascii = bytes.toString(Charsets.US_ASCII)
            if (ascii.contains("BWCDEVICE", ignoreCase = true)) {
                return "BWCDEVICE"
            }
        }
        val mfgData = record.manufacturerSpecificData
        if (mfgData != null) {
            for (i in 0 until mfgData.size()) {
                val bytes = mfgData.valueAt(i) ?: continue
                val ascii = bytes.toString(Charsets.US_ASCII)
                if (ascii.contains("BWCDEVICE", ignoreCase = true)) {
                    return "BWCDEVICE"
                }
            }
        }
        return null
    }

    companion object {
        private const val TAG = "BleThreatScanner"
    }
}
