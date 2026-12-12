package com.example.pulse

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.pulse.ble.BleHeartRateClient
import com.example.pulse.ble.ConnectionState
import com.example.pulse.ble.HeartRateSample
import com.example.pulse.cadence.CadenceSmoother
import com.example.pulse.cadence.CadenceTracker
import com.example.pulse.location.GpsSignalState
import com.example.pulse.location.LocationFix
import com.example.pulse.location.SpeedSample
import com.example.pulse.location.SpeedSmoother
import com.example.pulse.location.SpeedTracker
import com.example.pulse.settings.AppSettings
import com.example.pulse.weather.WeatherClient
import com.example.pulse.weather.WeatherPolicy
import com.example.pulse.weather.isPlausibleAirTemperature
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.pow
import kotlin.random.Random

/**
 * Живёт в скоупе приложения, а не экрана: тренировка и подключение к датчику
 * переживают уничтожение activity (смахивание из недавних, поворот и т.п.).
 */
class PulseEngine(private val app: Application) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val client = BleHeartRateClient(app)

    val settings = AppSettings(app)

    val devices = client.devices
    val scanning = client.scanning
    val connection = client.connection

    private val _demoMode = MutableStateFlow(false)
    val demoMode: StateFlow<Boolean> = _demoMode.asStateFlow()

    private val _bpm = MutableStateFlow<Int?>(null)
    val bpm: StateFlow<Int?> = _bpm.asStateFlow()

    private val _cadence = MutableStateFlow<Int?>(null)
    val cadence: StateFlow<Int?> = _cadence.asStateFlow()

    private val _cadence10s = MutableStateFlow<Int?>(null)
    val cadence10s: StateFlow<Int?> = _cadence10s.asStateFlow()

    /**
     * Температура воздуха: приоритет — аппаратный датчик, иначе текущая погода
     * из Open-Meteo по точному GPS-фиксу. На большинстве телефонов датчика нет.
     */
    private val _ambientTemp = MutableStateFlow<Float?>(null)
    val ambientTemp: StateFlow<Float?> = _ambientTemp.asStateFlow()

    private val weatherClient = WeatherClient()
    private var nextWeatherAttemptAt = 0L
    private var weatherJob: Job? = null

    private val sensorManager = app.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val ambientSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE)
    private var ambientRegistered = false
    private var sensorTempAtMs = 0L
    private val ambientListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val value = event.values.firstOrNull()
            // Эмуляторы и «заглушки» отдают мусор вроде −1e33: такие значения не показываем.
            if (!_demoMode.value && isPlausibleAirTemperature(value)) {
                sensorTempAtMs = System.currentTimeMillis()
                _ambientTemp.value = value
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    /**
     * Высота для записи тренировки: барометр точнее GPS по перепадам,
     * если барометра нет — берём высоту из GPS-фиксов.
     */
    private val _altitudeM = MutableStateFlow<Float?>(null)
    val altitudeM: StateFlow<Float?> = _altitudeM.asStateFlow()

    private val pressureSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)
    private var pressureRegistered = false
    private var baroAtMs = 0L
    private val pressureListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val altitude = event.values.firstOrNull()
                ?.takeIf { it in 300f..1100f }
                ?.let(::pressureToAltitude)
            if (altitude != null && !_demoMode.value) {
                baroAtMs = System.currentTimeMillis()
                _altitudeM.value = altitude
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val _speed = MutableStateFlow<SpeedSample?>(null)
    val speed: StateFlow<SpeedSample?> = _speed.asStateFlow()

    private val _location = MutableStateFlow<LocationFix?>(null)
    val location: StateFlow<LocationFix?> = _location.asStateFlow()

    private val _gpsEnabled = MutableStateFlow(gpsProviderEnabled())
    val gpsEnabled: StateFlow<Boolean> = _gpsEnabled.asStateFlow()

    private val _hrPoints = MutableStateFlow<List<SeriesPoint>>(emptyList())
    val hrPoints: StateFlow<List<SeriesPoint>> = _hrPoints.asStateFlow()

    private val _cadencePoints = MutableStateFlow<List<SeriesPoint>>(emptyList())
    val cadencePoints: StateFlow<List<SeriesPoint>> = _cadencePoints.asStateFlow()

    private val _speedPoints = MutableStateFlow<List<SeriesPoint>>(emptyList())
    val speedPoints: StateFlow<List<SeriesPoint>> = _speedPoints.asStateFlow()

    private val cadenceSmoother = CadenceSmoother { settings.cadenceSmoothingSec.value }
    private val cadence10Smoother = CadenceSmoother { 10 }

    /** Диагностический приёмник сырых отсчётов; включается только на время записи тренировки. */
    @Volatile
    private var accelListener: ((Long, Float, Float, Float) -> Unit)? = null

    private val cadenceTracker = CadenceTracker(
        app,
        periodMs = { settings.sensorPeriodMs.value },
        onCadence = { raw ->
            val now = System.currentTimeMillis()
            _cadence.value = cadenceSmoother.offer(now, raw)
            _cadence10s.value = cadence10Smoother.offer(now, raw)
        },
        onRawSample = { elapsedMs, x, y, z ->
            val listener = accelListener
            if (listener != null) {
                // Восстанавливаем время отсчёта по метке события: при батчинге
                // пачка приходит позже, и wall-clock получения смазал бы лог.
                val wallMs = System.currentTimeMillis() - (SystemClock.elapsedRealtime() - elapsedMs)
                listener(wallMs, x, y, z)
            }
        }
    )
    private val speedSmoother = SpeedSmoother { settings.speedSmoothingSec.value }
    private val speedTracker = SpeedTracker(
        app,
        minTimeMs = { settings.sensorPeriodMs.value },
        gpsConfig = { settings.gpsQualityConfig() },
        onSample = { raw ->
            val now = System.currentTimeMillis()
            val kmh = speedSmoother.offer(now, raw.speedKmh)
            val pace = if (kmh >= SpeedTracker.STATIONARY_KMH) (3600f / kmh).roundToInt() else null
            _speed.value = raw.copy(speedKmh = kmh, paceSecPerKm = pace)
        },
        onLocation = {
            val fix = LocationFix(
                it.latitude,
                it.longitude,
                it.time,
                if (it.hasAccuracy()) it.accuracy else null
            )
            _location.value = fix
            maybeFetchWeather(fix)
            if (!baroFresh(System.currentTimeMillis()) && it.hasAltitude()) {
                _altitudeM.value = it.altitude.toFloat()
            }
        },
        onGpsState = { state ->
            // Нет достоверного сигнала — не показываем и не записываем
            // скорость и позицию по последней удачной точке.
            if (state != GpsSignalState.GOOD) {
                _speed.value = null
                _location.value = null
            }
        }
    )

    private var demoJob: Job? = null
    private var seriesJob: Job? = null
    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0
    private var userDisconnected = false
    private var monitorVisible = false
    private var runnerVisible = false
    private var workoutActive = false
    private var lastHrAt = 0L

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_ON -> tryAutoConnect()
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> client.disconnect()
            }
        }
    }

    private val locationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == LocationManager.PROVIDERS_CHANGED_ACTION) {
                val enabled = gpsProviderEnabled()
                _gpsEnabled.value = enabled
                if (enabled && (monitorVisible || runnerVisible || workoutActive)) {
                    speedTracker.stop()
                    speedTracker.start()
                }
            }
        }
    }

    init {
        scope.launch {
            client.samples.collect { onHeartRateSample(it) }
        }
        scope.launch {
            client.connection.collect { onConnectionChanged(it) }
        }
        scope.launch {
            settings.sensorPeriodMs.collect {
                if (monitorVisible || runnerVisible || workoutActive) {
                    speedTracker.stop()
                    speedTracker.start()
                }
            }
        }
        scope.launch {
            while (isActive) {
                delay(1_000)
                val now = System.currentTimeMillis()
                val last = lastHrAt
                if (last > 0 && now - last > HR_STALE_MS) {
                    _bpm.value = null
                }
                val speed = _speed.value
                if (speed != null && now - speed.timestampMs > SPEED_STALE_MS) {
                    _speed.value = null
                }
                if (_location.value?.isFresh(now) == false) _location.value = null
            }
        }
        ContextCompat.registerReceiver(
            app, btReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.registerReceiver(
            app, locationReceiver, IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        tryAutoConnect()
    }

    fun setMonitorVisible(visible: Boolean) {
        monitorVisible = visible
        updateMonitoring()
    }

    fun setRunnerVisible(visible: Boolean) {
        runnerVisible = visible
        updateMonitoring()
    }

    fun setWorkoutActive(active: Boolean) {
        workoutActive = active
        updateMonitoring()
    }

    fun setAccelListener(listener: ((Long, Float, Float, Float) -> Unit)?) {
        accelListener = listener
    }

    private fun updateMonitoring() {
        val active = monitorVisible || runnerVisible || workoutActive
        if (active) {
            if (cadenceTracker.isAvailable) cadenceTracker.start(scope)
            speedTracker.start()
            if (ambientSensor != null && !ambientRegistered) {
                ambientRegistered = true
                sensorManager.registerListener(
                    ambientListener, ambientSensor, SensorManager.SENSOR_DELAY_NORMAL
                )
            }
            if (pressureSensor != null && !pressureRegistered) {
                pressureRegistered = true
                sensorManager.registerListener(
                    pressureListener, pressureSensor, SensorManager.SENSOR_DELAY_NORMAL
                )
            }
            if (seriesJob == null) {
                seriesJob = scope.launch {
                    while (isActive) {
                        delay(settings.sensorPeriodMs.value)
                        val now = System.currentTimeMillis()
                        _cadence.value?.let { append(_cadencePoints, SeriesPoint(now, it.toFloat())) }
                        _speed.value?.let { append(_speedPoints, SeriesPoint(now, it.speedKmh)) }
                    }
                }
            }
        } else {
            cadenceTracker.stop()
            speedTracker.stop()
            // Не показываем замороженный каденс и не смешиваем сглаживатель
            // сэмплов до и после остановки мониторинга.
            _cadence.value = null
            _cadence10s.value = null
            cadenceSmoother.reset()
            cadence10Smoother.reset()
            speedSmoother.reset()
            if (ambientRegistered) {
                ambientRegistered = false
                sensorManager.unregisterListener(ambientListener)
            }
            if (pressureRegistered) {
                pressureRegistered = false
                sensorManager.unregisterListener(pressureListener)
            }
            baroAtMs = 0L
            _altitudeM.value = null
            seriesJob?.cancel()
            seriesJob = null
        }
    }

    fun startScan() = client.startScan()

    fun stopScan() = client.stopScan()

    fun connect(address: String) {
        userDisconnected = false
        reconnectJob?.cancel()
        // Явный connect не должен запускать автоподключение к сохранённому датчику:
        // два GATT-подключения подряд на ряде чипсетов дают GATT_ERROR 133.
        exitDemo(autoConnect = false)
        resetData()
        client.connect(address)
    }

    fun disconnect() {
        userDisconnected = true
        reconnectJob?.cancel()
        settings.forgetDevice()
        client.disconnect()
    }

    fun tryAutoConnect() {
        val address = settings.lastDeviceAddress ?: return
        if (_demoMode.value || userDisconnected) return
        val state = client.connection.value
        if (state !is ConnectionState.Disconnected && state !is ConnectionState.Failed) return
        if (!canUseBluetooth()) return
        client.connect(address)
    }

    private fun onConnectionChanged(state: ConnectionState) {
        when (state) {
            is ConnectionState.Connected -> {
                reconnectJob?.cancel()
                reconnectAttempt = 0
                settings.rememberDevice(state.address, state.deviceName)
            }
            is ConnectionState.Disconnected, is ConnectionState.Failed -> {
                // Без свежего пульса не показываем устаревшее значение.
                _bpm.value = null
                lastHrAt = 0L
                scheduleReconnect()
            }
            else -> {}
        }
    }

    private fun scheduleReconnect() {
        val address = settings.lastDeviceAddress ?: return
        if (userDisconnected || _demoMode.value) return
        if (reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            val delayMs = (RECONNECT_BASE_MS shl reconnectAttempt.coerceAtMost(4))
                .coerceAtMost(RECONNECT_MAX_MS)
            reconnectAttempt++
            delay(delayMs)
            val state = client.connection.value
            if (!_demoMode.value && !userDisconnected &&
                (state is ConnectionState.Disconnected || state is ConnectionState.Failed) &&
                canUseBluetooth()
            ) {
                client.connect(address)
            }
        }
    }

    private fun canUseBluetooth(): Boolean {
        if (!client.isBluetoothAvailable || !client.isBluetoothEnabled) return false
        if (Build.VERSION.SDK_INT >= 31) {
            return ContextCompat.checkSelfPermission(
                app, Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    private fun gpsProviderEnabled(): Boolean {
        val manager = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }
            .getOrDefault(false)
    }

    fun startDemo() {
        reconnectJob?.cancel()
        _demoMode.value = true
        client.disconnect()
        resetData()
        demoJob = scope.launch {
            var t = 0.0
            while (isActive) {
                t += 1.0
                val base = 74 + 12 * sin(t / 20.0) + 5 * sin(t / 6.0)
                val bpm = (base + Random.nextDouble(-2.0, 2.0)).roundToInt()
                onHeartRateSample(HeartRateSample(bpm, System.currentTimeMillis()))
                if (!cadenceTracker.isAvailable) {
                    val raw = (168 + 10 * sin(t / 15.0) + Random.nextDouble(-3.0, 3.0)).roundToInt()
                    val now = System.currentTimeMillis()
                    _cadence.value = cadenceSmoother.offer(now, raw)
                    _cadence10s.value = cadence10Smoother.offer(now, raw)
                }
                // Датчика температуры на эмуляторе нет — демо показывает правдоподобное значение.
                _ambientTemp.value = (18.0 + 2.0 * sin(t / 45.0)).toFloat()
                _altitudeM.value = (120.0 + 8.0 * sin(t / 50.0)).toFloat()
                delay(settings.sensorPeriodMs.value)
            }
        }
    }

    fun exitDemo(autoConnect: Boolean = true) {
        demoJob?.cancel()
        demoJob = null
        if (_demoMode.value) {
            _demoMode.value = false
            resetData()
            if (autoConnect) tryAutoConnect()
        }
    }

    /**
     * Ждём точный фикс: по грубым точкам погода может оказаться из соседнего района.
     * При неудаче повторяем через пару минут, при успехе — через 15 минут.
     */
    private fun maybeFetchWeather(fix: LocationFix) {
        if (weatherJob?.isActive == true) return
        val now = System.currentTimeMillis()
        if (!WeatherPolicy.canRequest(
                now,
                nextWeatherAttemptAt,
                fix.accuracyM,
                sensorFresh = sensorFresh(now),
                demoMode = _demoMode.value
            )
        ) return
        val lat = fix.latitude
        val lon = fix.longitude
        nextWeatherAttemptAt = now + WeatherPolicy.RETRY_MS
        weatherJob = scope.launch {
            val temp = weatherClient.currentTemperature(lat, lon)
            if (temp != null) {
                val at = System.currentTimeMillis()
                if (!_demoMode.value && !sensorFresh(at)) _ambientTemp.value = temp
                nextWeatherAttemptAt = at + WeatherPolicy.REFRESH_MS
            }
        }
    }

    private fun sensorFresh(nowMs: Long): Boolean =
        sensorTempAtMs > 0 && nowMs - sensorTempAtMs < WeatherPolicy.SENSOR_FRESH_MS

    private fun baroFresh(nowMs: Long): Boolean =
        baroAtMs > 0 && nowMs - baroAtMs < BARO_FRESH_MS

    private fun pressureToAltitude(hPa: Float): Float =
        (44330.0 * (1.0 - (hPa / 1013.25).pow(1.0 / 5.255))).toFloat()

    private fun onHeartRateSample(sample: HeartRateSample) {
        lastHrAt = System.currentTimeMillis()
        _bpm.value = sample.bpm
        append(_hrPoints, SeriesPoint(sample.timestampMs, sample.bpm.toFloat()))
    }

    private fun append(flow: MutableStateFlow<List<SeriesPoint>>, point: SeriesPoint) {
        flow.update { points ->
            (points + point)
                .filter { point.timestampMs - it.timestampMs <= WINDOW_MS }
                .takeLast(MAX_POINTS)
        }
    }

    private fun resetData() {
        cadenceSmoother.reset()
        cadence10Smoother.reset()
        speedSmoother.reset()
        lastHrAt = 0L
        _bpm.value = null
        _cadence.value = null
        _cadence10s.value = null
        _speed.value = null
        _location.value = null
        _ambientTemp.value = null
        _altitudeM.value = null
        sensorTempAtMs = 0L
        baroAtMs = 0L
        weatherJob?.cancel()
        weatherJob = null
        nextWeatherAttemptAt = 0L
        _hrPoints.value = emptyList()
        _cadencePoints.value = emptyList()
        _speedPoints.value = emptyList()
    }

    companion object {
        const val WINDOW_MS = 60_000L
        private const val MAX_POINTS = 300
        private const val HR_STALE_MS = 10_000L
        private const val SPEED_STALE_MS = 10_000L
        private const val RECONNECT_BASE_MS = 5_000L
        private const val RECONNECT_MAX_MS = 60_000L
        private const val BARO_FRESH_MS = 15_000L
    }
}