package com.example.pulse.ble

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

class BleHeartRateClient(context: Context) {

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private fun localizedString(resId: Int, vararg args: Any?): String = try {
        val prefs = appContext.getSharedPreferences("pulse_settings", Context.MODE_PRIVATE)
        val code = prefs.getString("app_language", com.example.pulse.settings.AppLanguage.SYSTEM)
        val resolved = com.example.pulse.settings.AppLanguage.resolve(
            code, java.util.Locale.getDefault().language
        )
        val config = Configuration(appContext.resources.configuration)
        config.setLocale(com.example.pulse.settings.AppLanguage.localeFor(resolved))
        val localized = appContext.createConfigurationContext(config)
        // Шаблоны без аргументов не форматируем — иначе MissingFormatArgumentException → пустая строка.
        if (args.isEmpty()) localized.getString(resId) else localized.getString(resId, *args)
    } catch (_: Exception) {
        ""
    }

    private val _devices = MutableStateFlow<List<HrDevice>>(emptyList())
    val devices: StateFlow<List<HrDevice>> = _devices.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    private val _samples = MutableSharedFlow<HeartRateSample>(extraBufferCapacity = 64)
    val samples: SharedFlow<HeartRateSample> = _samples.asSharedFlow()

    // Пишется с главного потока, читается в onCharacteristicChanged на Binder-потоке.
    @Volatile
    private var gatt: BluetoothGatt? = null
    private var scanTimeout: Runnable? = null
    private var connectTimeout: Runnable? = null
    private val closeFallbacks = HashMap<BluetoothGatt, Runnable>()

    val isBluetoothAvailable: Boolean
        get() = bluetoothManager.adapter != null

    val isBluetoothEnabled: Boolean
        get() = try {
            bluetoothManager.adapter?.isEnabled == true
        } catch (_: SecurityException) {
            false
        }

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED

    private fun canScan(): Boolean =
        if (Build.VERSION.SDK_INT >= 31) granted(Manifest.permission.BLUETOOTH_SCAN)
        else granted(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun canConnect(): Boolean =
        Build.VERSION.SDK_INT < 31 || granted(Manifest.permission.BLUETOOTH_CONNECT)

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = HrDevice(
                address = result.device.address,
                name = result.scanRecord?.deviceName
                    ?: deviceName(result.device),
                rssi = result.rssi
            )
            mainHandler.post {
                _devices.update { list ->
                    (list.filterNot { it.address == device.address } + device)
                        .sortedByDescending { it.rssi }
                }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            mainHandler.post { _scanning.value = false }
        }
    }

    fun startScan() {
        val adapter = bluetoothManager.adapter ?: return
        if (_scanning.value || !canScan() || !canConnect()) return
        val scanner = try {
            if (!adapter.isEnabled) return
            adapter.bluetoothLeScanner ?: return
        } catch (_: SecurityException) {
            permissionRevoked()
            return
        }

        _devices.value = emptyList()
        val filters = listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(HR_SERVICE_UUID)).build())
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        try {
            scanner.startScan(filters, settings, scanCallback)
        } catch (e: SecurityException) {
            return
        }
        _scanning.value = true

        val timeout = Runnable { stopScan() }
        scanTimeout = timeout
        mainHandler.postDelayed(timeout, SCAN_TIMEOUT_MS)
    }

    fun stopScan() {
        scanTimeout?.let { mainHandler.removeCallbacks(it) }
        scanTimeout = null
        if (_scanning.value) {
            try {
                bluetoothManager.adapter?.bluetoothLeScanner?.stopScan(scanCallback)
            } catch (e: SecurityException) {
                // Разрешение отозвано — скан и так уже не работает.
            }
            _scanning.value = false
        }
    }

    fun connect(address: String) {
        val adapter = bluetoothManager.adapter ?: return
        if (!canConnect()) {
            _connection.value = ConnectionState.Failed(localizedString(com.example.pulse.R.string.ble_no_permission))
            return
        }
        stopScan()
        closeGatt()
        val device = try {
            adapter.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            _connection.value = ConnectionState.Failed(localizedString(com.example.pulse.R.string.ble_bad_address))
            return
        }
        _connection.value = ConnectionState.Connecting(
            deviceName(device) ?: address
        )
        gatt = try {
            device.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: SecurityException) {
            _connection.value = ConnectionState.Failed(localizedString(com.example.pulse.R.string.ble_no_permission))
            return
        }
        val timeout = Runnable {
            if (_connection.value is ConnectionState.Connecting) {
                closeGatt()
                _connection.value = ConnectionState.Failed(localizedString(com.example.pulse.R.string.ble_connect_timeout))
            }
        }
        connectTimeout = timeout
        mainHandler.postDelayed(timeout, CONNECT_TIMEOUT_MS)
    }

    fun disconnect() {
        stopScan()
        cancelConnectTimeout()
        closeGatt()
        _connection.value = ConnectionState.Disconnected
    }

    private fun cancelConnectTimeout() {
        connectTimeout?.let { mainHandler.removeCallbacks(it) }
        connectTimeout = null
    }

    private fun closeGatt() {
        val g = gatt ?: return
        gatt = null
        cancelConnectTimeout()
        try {
            g.disconnect()
        } catch (e: SecurityException) {
            // Разрешение отозвано — просто закрываем.
        }
        // close() только после колбэка отключения, иначе на ряде чипсетов течут GATT-клиенты.
        // Fallback на случай, если колбэк так и не придёт.
        val fallback = Runnable { closeNow(g) }
        closeFallbacks[g] = fallback
        mainHandler.postDelayed(fallback, CLOSE_FALLBACK_MS)
    }

    private fun closeNow(g: BluetoothGatt) {
        closeFallbacks.remove(g)?.let { mainHandler.removeCallbacks(it) }
        try {
            g.close()
        } catch (_: SecurityException) {
            _connection.value = ConnectionState.Failed(localizedString(com.example.pulse.R.string.ble_permission_revoked))
        }
    }

    private fun deviceName(device: BluetoothDevice): String? = try {
        device.name
    } catch (_: SecurityException) {
        null
    }

    private fun permissionRevoked() {
        closeGatt()
        _connection.value = ConnectionState.Failed(localizedString(com.example.pulse.R.string.ble_permission_revoked))
    }

    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            mainHandler.post {
                if (g !== gatt) {
                    closeNow(g)
                    return@post
                }
                when {
                    status != BluetoothGatt.GATT_SUCCESS -> {
                        gatt = null
                        cancelConnectTimeout()
                        closeNow(g)
                        _connection.value = ConnectionState.Failed(localizedString(com.example.pulse.R.string.ble_connect_error_code, status))
                    }
                    newState == BluetoothProfile.STATE_CONNECTED -> {
                        try {
                            if (!g.discoverServices()) {
                                closeGatt()
                                _connection.value = ConnectionState.Failed(localizedString(com.example.pulse.R.string.ble_services_failed))
                            }
                        } catch (_: SecurityException) {
                            permissionRevoked()
                        }
                    }
                    newState == BluetoothProfile.STATE_DISCONNECTED -> {
                        gatt = null
                        cancelConnectTimeout()
                        closeNow(g)
                        if (_connection.value !is ConnectionState.Failed) {
                            _connection.value = ConnectionState.Disconnected
                        }
                    }
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            mainHandler.post {
                if (g !== gatt) {
                    closeNow(g)
                    return@post
                }
                val characteristic = g.getService(HR_SERVICE_UUID)?.getCharacteristic(HR_MEASUREMENT_UUID)
                if (status != BluetoothGatt.GATT_SUCCESS || characteristic == null) {
                    closeGatt()
                    _connection.value = ConnectionState.Failed(localizedString(com.example.pulse.R.string.ble_profile_unsupported))
                    return@post
                }
                try {
                    if (!g.setCharacteristicNotification(characteristic, true)) {
                        closeGatt()
                        _connection.value = ConnectionState.Failed(localizedString(com.example.pulse.R.string.ble_enable_measure_failed))
                        return@post
                    }
                    val cccd = characteristic.getDescriptor(CCCD_UUID)
                    if (cccd == null) {
                        closeGatt()
                        _connection.value = ConnectionState.Failed(localizedString(com.example.pulse.R.string.ble_subscribe_failed))
                        return@post
                    }
                    @Suppress("DEPRECATION")
                    cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    val subscribed = g.writeDescriptor(cccd)
                    if (!subscribed) {
                        closeGatt()
                        _connection.value = ConnectionState.Failed(localizedString(com.example.pulse.R.string.ble_subscribe_failed))
                    }
                } catch (_: SecurityException) {
                    permissionRevoked()
                }
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            mainHandler.post {
                if (g !== gatt) {
                    closeNow(g)
                    return@post
                }
                if (descriptor.uuid != CCCD_UUID) return@post
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    cancelConnectTimeout()
                    _connection.value = ConnectionState.Connected(
                        deviceName(g.device) ?: g.device.address,
                        g.device.address
                    )
                } else {
                    closeGatt()
                    _connection.value = ConnectionState.Failed(localizedString(com.example.pulse.R.string.ble_subscribe_failed))
                }
            }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (g !== gatt || characteristic.uuid != HR_MEASUREMENT_UUID) return
            @Suppress("DEPRECATION")
            val data = characteristic.value ?: return
            val sample = HeartRateParser.parse(data) ?: return
            _samples.tryEmit(sample)
        }
    }

    companion object {
        val HR_SERVICE_UUID: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
        val HR_MEASUREMENT_UUID: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val SCAN_TIMEOUT_MS = 15_000L
        private const val CONNECT_TIMEOUT_MS = 20_000L
        private const val CLOSE_FALLBACK_MS = 2_000L
    }
}