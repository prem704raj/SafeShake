package com.premraj.safeshake.emergency

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.premraj.safeshake.data.TrustedContact
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import kotlin.coroutines.resume

class EmergencyAlertDispatcher(private val context: Context) {
    suspend fun sendSmsAlerts(contacts: List<TrustedContact>, message: String): AlertDeliveryResult {
        if (contacts.isEmpty()) return AlertDeliveryResult(problem = "No trusted contacts saved. Add contacts before arming.")
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return AlertDeliveryResult(problem = "SMS permission missing. Open Settings to enable it or use Call.")
        }
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY_MESSAGING)) {
            return AlertDeliveryResult(problem = "This device cannot send SMS. Use another alert route.")
        }
        val subscription = SubscriptionManager.getDefaultSmsSubscriptionId()
        if (subscription < 0 || subscription == SubscriptionManager.DEFAULT_SUBSCRIPTION_ID) {
            return AlertDeliveryResult(problem = "No default SMS SIM selected. Select an SMS SIM in phone settings before arming.")
        }
        @Suppress("DEPRECATION")
        val manager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java).createForSubscriptionId(subscription)
        } else SmsManager.getSmsManagerForSubscriptionId(subscription)
        val outcomes = coroutineScope {
            contacts.map { contact -> async { sendOne(manager, contact.phone, message) } }.awaitAll()
        }
        return AlertDeliveryResult(
            sentCount = outcomes.count { it == SmsOutcome.SENT },
            failedCount = outcomes.count { it == SmsOutcome.FAILED },
            unknownCount = outcomes.count { it == SmsOutcome.UNKNOWN },
        )
    }

    // Sent callbacks confirm submission by the phone, not receipt by the contact.
    private suspend fun sendOne(manager: SmsManager, phone: String, message: String): SmsOutcome {
        val parts = manager.divideMessage(message)
        val action = "${context.packageName}.SMS_SENT.${UUID.randomUUID()}"
        val pending = ArrayList<PendingIntent>()
        var receiver: BroadcastReceiver? = null
        return try {
            withTimeoutOrNull(20_000L) {
                suspendCancellableCoroutine { continuation ->
                    val received = mutableMapOf<Int, Boolean>()
                    receiver = object : BroadcastReceiver() {
                        override fun onReceive(context: Context, intent: Intent) {
                            val index = intent.getIntExtra("part", -1)
                            if (index !in parts.indices) return
                            received[index] = resultCode == Activity.RESULT_OK
                            if (received.size == parts.size && continuation.isActive) {
                                continuation.resume(if (received.values.all { it }) SmsOutcome.SENT else SmsOutcome.FAILED)
                            }
                        }
                    }
                    ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
                    parts.indices.forEach { index ->
                        pending += PendingIntent.getBroadcast(
                            context, index,
                            Intent(action).setPackage(context.packageName).putExtra("part", index),
                            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE,
                        )
                    }
                    try {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
                            if (continuation.isActive) continuation.resume(SmsOutcome.FAILED)
                        } else {
                            manager.sendMultipartTextMessage(phone, null, parts, pending, null)
                        }
                    } catch (_: SecurityException) {
                        if (continuation.isActive) continuation.resume(SmsOutcome.FAILED)
                    } catch (_: IllegalArgumentException) {
                        if (continuation.isActive) continuation.resume(SmsOutcome.FAILED)
                    } catch (_: UnsupportedOperationException) {
                        if (continuation.isActive) continuation.resume(SmsOutcome.FAILED)
                    }
                }
            } ?: SmsOutcome.UNKNOWN
        } finally {
            receiver?.let { runCatching { context.unregisterReceiver(it) } }
            pending.forEach { it.cancel() }
        }
    }
}
