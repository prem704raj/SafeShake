package com.premraj.safeshake

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineExceptionHandler
import com.premraj.safeshake.core.SafetyRuntime
import com.premraj.safeshake.ui.SafeShakeApp
import com.premraj.safeshake.ui.theme.SafeShakeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch(Dispatchers.IO + CoroutineExceptionHandler { _, _ ->
            SafetyRuntime.message.value = "Pending safety-data cleanup or retries could not initialize. Check phone storage and reopen SafeShake."
        }) {
            runCatching {
                com.premraj.safeshake.recording.RecordingVault(this@MainActivity).apply { cleanup(); clearPlayback() }
            }
            com.premraj.safeshake.recording.RecordingBackupWorker.ensureCleanup(this@MainActivity)
            com.premraj.safeshake.recording.RecordingBackupWorker.enqueue(this@MainActivity)
            com.premraj.safeshake.tracking.TrackingRetryWorker.restorePendingStatus(this@MainActivity)
            com.premraj.safeshake.tracking.TrackingRetryWorker.enqueue(this@MainActivity)
        }
        enableEdgeToEdge()
        setContent {
            SafeShakeTheme {
                SafeShakeApp()
            }
        }
    }
}
