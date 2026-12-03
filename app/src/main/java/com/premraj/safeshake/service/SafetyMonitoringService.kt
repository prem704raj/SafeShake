package com.premraj.safeshake.service

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.LocationManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.premraj.safeshake.core.FlashlightController
import com.premraj.safeshake.core.NotificationHelper
import com.premraj.safeshake.core.EmergencyLocationManager
import com.premraj.safeshake.core.PermissionCoordinator
import com.premraj.safeshake.core.SafetyRuntime
import com.premraj.safeshake.data.ContactRepository
import com.premraj.safeshake.data.SettingsRepository
import com.premraj.safeshake.emergency.SosState
import com.premraj.safeshake.emergency.EmergencyAlertDispatcher
import com.premraj.safeshake.emergency.EmergencyMessage
import com.premraj.safeshake.tracking.LiveTrackingController
import com.premraj.safeshake.tracking.TrackingRuntime
import com.premraj.safeshake.tracking.TrackingStore
import com.premraj.safeshake.recording.EmergencyRecorder
import com.premraj.safeshake.recording.RecordingRuntime
import com.premraj.safeshake.sensor.GestureAction
import com.premraj.safeshake.sensor.GestureBurstInterpreter
import com.premraj.safeshake.sensor.Sensitivity
import com.premraj.safeshake.sensor.ShakeDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SafetyMonitoringService : Service(), SensorEventListener {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, _ ->
        SafetyRuntime.message.value = "A safety action could not complete. Check phone storage and permissions; use the call shortcut if needed."
    })
    private lateinit var sensorManager: SensorManager
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var notificationHelper: NotificationHelper
    private lateinit var flashlightController: FlashlightController
    private lateinit var liveTracking: LiveTrackingController
    private lateinit var emergencyRecorder: EmergencyRecorder
    private var accelerometer: Sensor? = null
    private var monitoring = false
    private var flashlightGestureEnabled = true
    private var sosSirenEnabled = true
    private var sosStrobeEnabled = true
    private var currentSensitivity = Sensitivity.NORMAL
    private var sosState = SosState.IDLE
    private var locationPrepared = false
    private var microphonePrepared = false
    private var alertJob: Job? = null
    private var permissionCheckJob: Job? = null
    private var gestureResolutionJob: Job? = null
    private var sosCountdownJob: Job? = null
    private var localAlarmJob: Job? = null
    private var toneGenerator: ToneGenerator? = null
    private val shakeDetector = ShakeDetector { currentSensitivity }
    private val gestureInterpreter = GestureBurstInterpreter()

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(SensorManager::class.java)
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        settingsRepository = SettingsRepository(this)
        notificationHelper = NotificationHelper(this).also { it.createChannels() }
        flashlightController = FlashlightController(this)
        liveTracking = LiveTrackingController(this, serviceScope)
        emergencyRecorder = EmergencyRecorder(this)

        serviceScope.launch {
            RecordingRuntime.status.collectLatest { recording ->
                if (sosState == SosState.ACTIVE) {
                    val settings = settingsRepository.settings.first()
                    val phone = ContactRepository(this@SafetyMonitoringService).contacts.first().firstOrNull()?.phone
                    postNotification(NotificationHelper.SOS_NOTIFICATION_ID,
                        notificationHelper.sosActiveNotification("${settings.sosDeliverySummary} ${TrackingRuntime.status.value.message} ${recording.message}", phone))
                } else if (monitoring) updateArmedNotification()
            }
        }

        serviceScope.launch {
            TrackingRuntime.status.collectLatest { status ->
                if (sosState == SosState.ACTIVE && status.message.isNotBlank()) {
                    val settings = settingsRepository.settings.first()
                    val phone = ContactRepository(this@SafetyMonitoringService).contacts.first().firstOrNull()?.phone
                    postNotification(NotificationHelper.SOS_NOTIFICATION_ID,
                        notificationHelper.sosActiveNotification("${settings.sosDeliverySummary} ${status.message} ${RecordingRuntime.status.value.message}", phone))
                }
            }
        }

        serviceScope.launch {
            settingsRepository.setSosState(SosState.IDLE)
            settingsRepository.settings.collectLatest { settings ->
                flashlightGestureEnabled = settings.flashlightGestureEnabled
                sosSirenEnabled = settings.sosSirenEnabled
                sosStrobeEnabled = settings.sosStrobeEnabled
                currentSensitivity = settings.sensitivity
                if (monitoring) updateArmedNotification()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_REQUEST_SOS -> {
                if (monitoring) beginSosCountdown() else stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopMonitoringAndSelf()
                return START_NOT_STICKY
            }

            ACTION_CANCEL_SOS, ACTION_END_SOS -> {
                cancelSos(safe = intent.action == ACTION_END_SOS)
                if (!monitoring) stopSelf()
                return START_NOT_STICKY
            }
        }
        if (intent?.action != ACTION_START) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!monitoring) locationPrepared = intent.getBooleanExtra(EXTRA_LOCATION_READY, false) &&
            PermissionCoordinator.locationGranted(this) && getSystemService(LocationManager::class.java).isLocationEnabledCompat()
        if (!monitoring) microphonePrepared = intent.getBooleanExtra(EXTRA_MICROPHONE_READY, false) && PermissionCoordinator.microphoneGranted(this)
        startMonitoring()
        return START_NOT_STICKY
    }

    private fun startMonitoring() {
        if (!PermissionCoordinator.notificationsGranted(this)) {
            SafetyRuntime.message.value = "Safety Mode needs notifications enabled so you can see and stop monitoring. Open phone notification settings, then arm again."
            stopMonitoringAndSelf()
            return
        }
        if (!monitoring) {
            try {
                startAsForeground()
            } catch (_: SecurityException) {
                microphonePrepared = false
                try { startAsForeground() } catch (_: SecurityException) {
                    locationPrepared = false
                    try { startAsForeground() } catch (_: RuntimeException) { reportStartFailure(); return }
                } catch (_: RuntimeException) { reportStartFailure(); return }
            } catch (_: RuntimeException) {
                reportStartFailure()
                return
            }
            val sensor = accelerometer
            if (sensor == null) {
                SafetyRuntime.message.value = "This phone has no accelerometer. Shake monitoring cannot start."
                stopMonitoringAndSelf()
                return
            }
            shakeDetector.reset()
            gestureInterpreter.reset()
            val registered = sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
            if (!registered) {
                SafetyRuntime.message.value = "Shake monitoring could not access the sensor. Try arming again."
                stopMonitoringAndSelf()
                return
            }
            monitoring = true
            SafetyRuntime.message.value = ""
            permissionCheckJob = serviceScope.launch {
                while (isActive) {
                    delay(30_000L)
                    if (!PermissionCoordinator.notificationsGranted(this@SafetyMonitoringService)) {
                        SafetyRuntime.message.value = "Safety Mode stopped because notifications were disabled. Enable notifications and re-arm from the app."
                        stopMonitoringAndSelf()
                        break
                    }
                    if (microphonePrepared && !PermissionCoordinator.microphoneGranted(this@SafetyMonitoringService)) {
                        microphonePrepared = false
                        emergencyRecorder.stop()
                        SafetyRuntime.message.value = "Microphone permission is missing. Audio stopped; disarm, enable permission and re-arm."
                    }
                    if (locationPrepared && !PermissionCoordinator.locationGranted(this@SafetyMonitoringService)) {
                        locationPrepared = false
                        liveTracking.end("stopped")
                        SafetyRuntime.message.value = "Location permission is missing. Sharing stopped; disarm, enable permission and re-arm."
                    }
                }
            }
            RecordingRuntime.status.value = com.premraj.safeshake.recording.RecordingStatus(
                if (microphonePrepared) "Microphone ready for SOS. No audio is being recorded while armed." else "", ready = microphonePrepared)
            serviceScope.launch { settingsRepository.setArmed(true) }
        } else {
            updateArmedNotification()
        }
    }

    private fun reportStartFailure() {
        SafetyRuntime.message.value = "Android could not start Safety Mode. Open the app, check permissions and try arming again."
        stopSelf()
    }

    private fun startAsForeground() {
        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                (if (locationPrepared) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0) or
                (if (microphonePrepared) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (if (locationPrepared) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0) or
                (if (Build.VERSION.SDK_INT >= 30 && microphonePrepared) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            NotificationHelper.SAFETY_MODE_NOTIFICATION_ID,
            notificationHelper.armedNotification(flashlightGestureEnabled, locationPrepared, microphonePrepared),
            foregroundType,
        )
    }

    private fun updateArmedNotification() {
        postNotification(
            NotificationHelper.SAFETY_MODE_NOTIFICATION_ID,
            notificationHelper.armedNotification(flashlightGestureEnabled, locationPrepared, microphonePrepared),
        )
    }

    private fun stopMonitoringAndSelf() {
        permissionCheckJob?.cancel()
        permissionCheckJob = null
        gestureResolutionJob?.cancel()
        cancelSos()
        if (monitoring) {
            sensorManager.unregisterListener(this)
            monitoring = false
        }
        flashlightController.turnOff()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        serviceScope.launch {
            settingsRepository.setArmed(false)
            stopSelf()
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER || sosState != SosState.IDLE) return
        val sample = shakeDetector.process(
            timestampNanos = event.timestamp,
            x = event.values[0],
            y = event.values[1],
            z = event.values[2],
        )
        if (!sample.peakDetected) return

        gestureResolutionJob?.cancel()
        val timestampMs = event.timestamp / ShakeDetector.NANOS_PER_MILLISECOND
        when (gestureInterpreter.recordPeak(timestampMs)) {
            GestureAction.SOS -> beginSosCountdown()
            GestureAction.FLASHLIGHT -> toggleFlashlight()
            null -> scheduleGestureResolution()
        }
    }

    private fun scheduleGestureResolution() {
        gestureResolutionJob = serviceScope.launch {
            delay(GestureBurstInterpreter.BURST_IDLE_MS + 40L)
            when (gestureInterpreter.resolveIdle(SystemClock.elapsedRealtime())) {
                GestureAction.FLASHLIGHT -> toggleFlashlight()
                GestureAction.SOS -> beginSosCountdown()
                null -> Unit
            }
        }
    }

    private fun toggleFlashlight() {
        if (!flashlightGestureEnabled || sosState != SosState.IDLE) return
        flashlightController.toggle().onSuccess { vibrateSuccess() }.onFailure {
            SafetyRuntime.message.value = "Flashlight unavailable or in use by another app. SOS monitoring remains armed."
        }
    }

    private fun beginSosCountdown() {
        if (sosState != SosState.IDLE) return
        gestureResolutionJob?.cancel()
        gestureInterpreter.reset()
        sosState = SosState.COUNTDOWN
        val endsAt = System.currentTimeMillis() + SOS_COUNTDOWN_SECONDS * 1_000L
        settingsRepository.setSosState(SosState.COUNTDOWN, endsAt)
        vibrateSosRecognized()

        sosCountdownJob?.cancel()
        sosCountdownJob = serviceScope.launch {
            settingsRepository.clearSosDeliveryStatus()
            for (remaining in SOS_COUNTDOWN_SECONDS downTo 1) {
                postNotification(
                    NotificationHelper.SOS_NOTIFICATION_ID,
                    notificationHelper.sosCountdownNotification(remaining),
                )
                delay(1_000L)
            }
            activateSos()
        }
    }

    private fun activateSos() {
        if (sosState != SosState.COUNTDOWN) return
        sosState = SosState.ACTIVE
        serviceScope.launch { settingsRepository.setSosState(SosState.ACTIVE) }
        postNotification(
            NotificationHelper.SOS_NOTIFICATION_ID,
            notificationHelper.sosActiveNotification(),
        )
        startLocalAlarm()
        startContactAlert()
    }

    private fun startContactAlert() {
        alertJob?.cancel()
        alertJob = serviceScope.launch {
            try {
                val settings = settingsRepository.settings.first()
                val liveLink = if (settings.liveTrackingEnabled && settings.sosLocationEnabled && locationPrepared) {
                    liveTracking.start(settings.trackingEndpoint)
                } else {
                    if (settings.liveTrackingEnabled) TrackingRuntime.status.value = com.premraj.safeshake.tracking.TrackingStatus("Live sharing unavailable: disarm, enable SOS location and re-arm with phone location on.")
                    null
                }
                val backupSession = if (settings.recordingBackupEnabled) runCatching {
                    TrackingStore(this@SafetyMonitoringService).sessions().firstOrNull { it.reader == TrackingRuntime.activeReader }
                }.getOrNull() else null
                emergencyRecorder.start(microphonePrepared, settings.recordingEnabled, backupSession)
                val contacts = ContactRepository(this@SafetyMonitoringService).contacts.first()
                val primaryPhone = contacts.firstOrNull()?.phone
                suspend fun report(summary: String, link: String = "") {
                    ensureActive()
                    settingsRepository.setSosDeliveryStatus(summary, link)
                    postNotification(NotificationHelper.SOS_NOTIFICATION_ID,
                        notificationHelper.sosActiveNotification("$summary ${TrackingRuntime.status.value.message} ${RecordingRuntime.status.value.message}", primaryPhone))
                }
                report(if (locationPrepared && settings.sosLocationEnabled) "Obtaining SOS location…" else "Preparing SOS alert…")
                val location = if (locationPrepared && settings.sosLocationEnabled) {
                    EmergencyLocationManager(this@SafetyMonitoringService).getBestLocation()
                } else null
                ensureActive()
                val link = location?.mapsLink().orEmpty()
                val locationSummary = when {
                    !settings.sosLocationEnabled -> "Location sharing is off."
                    !locationPrepared -> "Location not prepared. Disarm, enable location and re-arm from the app."
                    location == null -> "Location unavailable."
                    else -> location.description()
                }
                report("$locationSummary ${if (settings.sosSmsEnabled) "Sending SOS SMS…" else "Automatic SMS is off."}", link)
                if (settings.sosSmsEnabled) {
                    ensureActive()
                    val result = EmergencyAlertDispatcher(this@SafetyMonitoringService)
                        .sendSmsAlerts(contacts, EmergencyMessage.build(location, liveLink))
                    report("$locationSummary ${result.summary()}", link)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                settingsRepository.setSosDeliveryStatus("Alert preparation failed. Use Call primary contact.")
                postNotification(NotificationHelper.SOS_NOTIFICATION_ID,
                    notificationHelper.sosActiveNotification("Alert preparation failed. Open SafeShake to call a contact."))
            }
        }
    }

    private fun cancelSos(safe: Boolean = false) {
        emergencyRecorder.stop()
        val wasActive = sosState == SosState.ACTIVE
        if (wasActive) liveTracking.end(if (safe) "safe" else "stopped")
        alertJob?.cancel()
        alertJob = null
        sosCountdownJob?.cancel()
        sosCountdownJob = null
        stopLocalAlarm()
        sosState = SosState.IDLE
        settingsRepository.setSosState(SosState.IDLE)
        gestureInterpreter.reset()
        shakeDetector.reset()
        serviceScope.launch {
            settingsRepository.setSosDeliveryStatus(if (wasActive) "${if (safe) "You marked I'm safe." else "SOS stopped without a safe check-in."} Any SMS already submitted cannot be recalled." else "")
            if (wasActive && safe) {
                val settings = settingsRepository.settings.first()
                if (settings.safeSmsEnabled && settings.sosSmsEnabled) {
                    val contacts = ContactRepository(this@SafetyMonitoringService).contacts.first()
                    val result = EmergencyAlertDispatcher(this@SafetyMonitoringService).sendSmsAlerts(contacts,
                        "SafeShake check-in: I marked I'm safe and ended my SOS. Please contact me directly to confirm. Automated message requested by me.")
                    if (sosState == SosState.IDLE) settingsRepository.setSosDeliveryStatus("You marked I'm safe. Check-in ${result.summary()}")
                }
            }
        }
        NotificationManagerCompat.from(this).cancel(NotificationHelper.SOS_NOTIFICATION_ID)
    }

    private fun startLocalAlarm() {
        stopLocalAlarm()
        if (sosSirenEnabled) {
            toneGenerator = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, 100) }.getOrNull()
        }
        localAlarmJob = serviceScope.launch {
            while (isActive && sosState == SosState.ACTIVE) {
                if (sosSirenEnabled) {
                    runCatching { toneGenerator?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 450) }
                }
                if (sosStrobeEnabled) {
                    flashlightController.setEnabled(true)
                    delay(180L)
                    flashlightController.setEnabled(false)
                    delay(220L)
                } else {
                    delay(650L)
                }
            }
        }
    }

    private fun stopLocalAlarm() {
        localAlarmJob?.cancel()
        localAlarmJob = null
        runCatching { toneGenerator?.stopTone() }
        runCatching { toneGenerator?.release() }
        toneGenerator = null
        flashlightController.turnOff()
    }

    private fun postNotification(id: Int, notification: android.app.Notification) {
        val notificationDenied = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (notificationDenied) return
        try {
            NotificationManagerCompat.from(this).notify(id, notification)
        } catch (_: SecurityException) {
            // Permission may be revoked between the explicit check and notify().
        }
    }

    private fun vibrateSuccess() {
        vibrate(VibrationEffect.createOneShot(55, 110))
    }

    private fun vibrateSosRecognized() {
        vibrate(VibrationEffect.createWaveform(longArrayOf(0, 180, 100, 320), -1))
    }

    private fun vibrate(effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator.vibrate(effect)
        } else {
            @Suppress("DEPRECATION")
            (getSystemService(VIBRATOR_SERVICE) as Vibrator).vibrate(effect)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onDestroy() {
        emergencyRecorder.close()
        liveTracking.end("stopped")
        alertJob?.cancel()
        gestureResolutionJob?.cancel()
        sosCountdownJob?.cancel()
        stopLocalAlarm()
        if (monitoring) sensorManager.unregisterListener(this)
        settingsRepository.setArmed(false)
        settingsRepository.setSosState(SosState.IDLE)
        NotificationManagerCompat.from(this).cancel(NotificationHelper.SOS_NOTIFICATION_ID)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.premraj.safeshake.action.START_SAFETY_MODE"
        const val EXTRA_LOCATION_READY = "location_ready"
        const val EXTRA_MICROPHONE_READY = "microphone_ready"
        const val ACTION_STOP = "com.premraj.safeshake.action.STOP_SAFETY_MODE"
        const val ACTION_CANCEL_SOS = "com.premraj.safeshake.action.CANCEL_SOS"
        const val ACTION_END_SOS = "com.premraj.safeshake.action.END_SOS"
        const val ACTION_REQUEST_SOS = "com.premraj.safeshake.action.REQUEST_SOS"
        private const val SOS_COUNTDOWN_SECONDS = 5
    }
}

private fun LocationManager.isLocationEnabledCompat(): Boolean =
    androidx.core.location.LocationManagerCompat.isLocationEnabled(this)
