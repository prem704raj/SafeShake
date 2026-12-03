package com.premraj.safeshake

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.premraj.safeshake.core.SafetyRuntime
import com.premraj.safeshake.data.SettingsRepository
import com.premraj.safeshake.emergency.SosState
import com.premraj.safeshake.recording.RecordingRuntime
import com.premraj.safeshake.recording.RecordingVault
import com.premraj.safeshake.service.SafetyMonitoringService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.Before
import org.junit.After
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Phase6HardeningTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val repository = SettingsRepository(context)
    private fun shell(command: String) = instrumentation.uiAutomation.executeShellCommand(command).let {
        android.os.ParcelFileDescriptor.AutoCloseInputStream(it).bufferedReader().use { reader -> reader.readText() }
    }
    private fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        shell("appops set ${context.packageName} POST_NOTIFICATION allow")
    }

    // Runtime notification revocation may kill the app (and instrumentation). It is
    // checked from adb outside this process; changing AppOps alone is not that test.
    @Before fun startDisarmed() = runBlocking<Unit> { disarm(); allowNotifications() }
    @After fun finishDisarmed() = runBlocking<Unit> { disarm() }
    private suspend fun disarm() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.startService(Intent(it, SafetyMonitoringService::class.java).setAction(SafetyMonitoringService.ACTION_STOP)) }
            withTimeout(5000) { repository.settings.first { !it.isArmed && it.sosState == SosState.IDLE } }
            delay(250)
        }
        SafetyRuntime.message.value = ""
    }

    @Test fun cancellingCountdownDoesNotRecordEvenWhenRecordingIsEnabled() = runBlocking<Unit> {
        allowNotifications(); instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.RECORD_AUDIO)
        val original = repository.settings.first(); val vault = RecordingVault(context); val before = vault.list().map { it.id }.toSet()
        repository.setRecordingEnabled(true); repository.setRecordingBackupEnabled(false)
        repository.setSosSmsEnabled(false); repository.setSosLocationEnabled(false); repository.setLiveTrackingEnabled(false)
        repository.setSosSirenEnabled(false); repository.setSosStrobeEnabled(false)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { ContextCompat.startForegroundService(it, Intent(it, SafetyMonitoringService::class.java)
                    .setAction(SafetyMonitoringService.ACTION_START).putExtra(SafetyMonitoringService.EXTRA_MICROPHONE_READY, true)) }
                withTimeout(5000) { repository.settings.first { it.isArmed } }
                context.startService(Intent(context, SafetyMonitoringService::class.java).setAction(SafetyMonitoringService.ACTION_REQUEST_SOS))
                withTimeout(5000) { repository.settings.first { it.sosState == SosState.COUNTDOWN } }
                context.startService(Intent(context, SafetyMonitoringService::class.java).setAction(SafetyMonitoringService.ACTION_CANCEL_SOS))
                withTimeout(5000) { repository.settings.first { it.sosState == SosState.IDLE } }
                delay(5500)
                assertFalse(RecordingRuntime.status.value.active); assertTrue(RecordingRuntime.activeTemps.isEmpty())
                assertEquals(before, vault.list().map { it.id }.toSet())
                context.startService(Intent(context, SafetyMonitoringService::class.java).setAction(SafetyMonitoringService.ACTION_STOP))
                withTimeout(5000) { repository.settings.first { !it.isArmed } }
            }
        } finally {
            runCatching { context.startService(Intent(context, SafetyMonitoringService::class.java).setAction(SafetyMonitoringService.ACTION_STOP)) }
            repository.setRecordingEnabled(original.recordingEnabled); repository.setRecordingBackupEnabled(original.recordingBackupEnabled)
            repository.setSosSmsEnabled(original.sosSmsEnabled); repository.setSosLocationEnabled(original.sosLocationEnabled); repository.setLiveTrackingEnabled(original.liveTrackingEnabled)
            repository.setSosSirenEnabled(original.sosSirenEnabled); repository.setSosStrobeEnabled(original.sosStrobeEnabled)
        }
    }

    @Test fun clearingRecentResultRemovesStoredMapsLinkWithoutArming() = runBlocking<Unit> {
        repository.setSosDeliveryStatus("Test status", "https://maps.google.com/?q=0,0")
        repository.clearSosDeliveryStatus()
        val settings = repository.settings.first()
        assertEquals("", settings.sosDeliverySummary); assertEquals("", settings.sosLocationLink); assertFalse(settings.isArmed)
    }

    @Test fun privacyPolicyOpensOfflineWithoutEnablingSensitiveFeatures() = runBlocking<Unit> {
        val before = repository.settings.first()
        ActivityScenario.launch(PrivacyPolicyActivity::class.java).use { assertEquals(androidx.lifecycle.Lifecycle.State.RESUMED, it.state) }
        val after = repository.settings.first()
        assertEquals(before.recordingEnabled, after.recordingEnabled); assertEquals(before.liveTrackingEnabled, after.liveTrackingEnabled)
        assertFalse(after.isArmed)
    }
}
