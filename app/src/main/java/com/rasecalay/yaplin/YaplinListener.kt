package com.rasecalay.yaplin

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

class YaplinListener : NotificationListenerService() {

    private var ttsSpeaker: TtsSpeaker? = null
    private var lastAnnouncementKey = ""
    private var lastAnnouncementTime = 0L

    companion object {
        private const val TAG = "YaplinListener"
        private const val CHANNEL_ID = "yaplin_persistent_channel"
        private const val NOTIFICATION_ID = 8801
        private const val PKG_YAPE = "com.bcp.innovacxion.yapeapp"
        private const val PKG_PLIN_BBVA = "com.bbva.nxt_peru"
        private const val PKG_PLIN_INTERBANK = "pe.com.interbank.mobilebanking"
        private const val PKG_PLIN_SCOTIA = "com.scotiabank.peru.mobile"
    }

    override fun onCreate() {
        super.onCreate()
        ttsSpeaker = TtsSpeaker(this)
        startPersistentForeground()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        WatchdogReceiver.scheduleWatchdog(this)
        startPersistentForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startPersistentForeground()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                requestRebind(ComponentName(this, YaplinListener::class.java))
            } catch (e: Exception) {
                Log.e(TAG, "Error en requestRebind: ${e.message}")
            }
        }
        return START_STICKY
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                requestRebind(ComponentName(this, YaplinListener::class.java))
            } catch (_: Exception) {}
        }
    }

    private fun startPersistentForeground() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Monitor de Cobros Activo",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Mantiene activo el lector automático de pagos Yaplin"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Yaplin en ejecución")
            .setContentText("Escuchando notificaciones de Yape y Plin en segundo plano")
            .setSmallIcon(R.drawable.ic_launcher)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error en startForeground: ${e.message}")
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return
        if (!LicenseManager.isActivated(this)) return

        val pkg = sbn.packageName ?: return
        val isYape = pkg == PKG_YAPE
        val isPlin = pkg == PKG_PLIN_BBVA || pkg == PKG_PLIN_INTERBANK || pkg == PKG_PLIN_SCOTIA

        if (!isYape && !isPlin) return

        val fullText = extractAllNotificationText(sbn.notification)
        val lowerText = fullText.lowercase(Locale.getDefault())

        saveDebugLog(pkg, fullText)

        val ignoreKeywords = listOf(
            "enviaste", "yapeaste", "pagaste", "realizaste",
            "verificación", "otp", "clave digital",
            "promoción", "descuento", "gana", "recarga"
        )
        if (ignoreKeywords.any { lowerText.contains(it) }) return

        val isGroupSummary = (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0

        val pattern = Pattern.compile("(?i)(?:S\\/?\\.?|soles)\\s*(\\d+(?:[.,]\\d{1,2})?)")
        val matcher = pattern.matcher(fullText)

        if (matcher.find()) {
            val rawAmount = matcher.group(1)?.replace(",", ".") ?: "0"
            val amountValue = rawAmount.toDoubleOrNull() ?: 0.0

            if (amountValue > 0.0) {
                val currentKey = "$pkg-$amountValue"
                val now = System.currentTimeMillis()
                if (currentKey == lastAnnouncementKey && (now - lastAnnouncementTime) < 4000) {
                    return
                }
                if (isGroupSummary && (now - lastAnnouncementTime) < 4000) {
                    return
                }

                lastAnnouncementKey = currentKey
                lastAnnouncementTime = now

                val title = sbn.notification.extras?.getCharSequence("android.title")?.toString() ?: ""
                val senderName = if (title.isNotBlank() &&
                    !title.contains("Yape", ignoreCase = true) &&
                    !title.contains("Plin", ignoreCase = true) &&
                    !title.contains("Confirmación", ignoreCase = true)
                ) {
                    title.trim()
                } else {
                    extractSenderFromBody(fullText)
                }

                val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
                val currentTime = timeFormat.format(Date())
                val isPlinPayment = !isYape || lowerText.contains("plin")
                val serviceName = if (isPlinPayment) "Plin" else "Yape"

                PaymentHistoryManager.addPayment(this, senderName, amountValue, serviceName, currentTime)

                vibrateAlert()
                ttsSpeaker?.announcePayment(amountValue, serviceName, senderName)

                val broadcastIntent = Intent("com.rasecalay.yaplin.NUEVO_PAGO").apply {
                    setPackage(packageName)
                    putExtra("service", serviceName)
                    putExtra("amount", String.format(Locale.US, "%.2f", amountValue))
                    putExtra("time", currentTime)
                    putExtra("sender", senderName)
                }
                sendBroadcast(broadcastIntent)
            }
        }
    }

    private fun extractSenderFromBody(text: String): String {
        val m = Pattern.compile("(?i)(?:\\|\\s*)?([A-Za-zÁÉÍÓÚÑáéíóúñ*\\s-]{3,35}?)\\s+te\\s+envi[óo]").matcher(text)
        return if (m.find()) {
            m.group(1)?.trim() ?: "Cliente"
        } else {
            "Cliente"
        }
    }

    private fun extractAllNotificationText(notification: Notification): String {
        val extras = notification.extras ?: return ""
        val parts = mutableListOf<String>()

        extras.getCharSequence("android.title")?.toString()?.let { parts.add(it) }
        extras.getCharSequence("android.bigText")?.toString()?.let { parts.add(it) }
        extras.getCharSequence("android.text")?.toString()?.let { parts.add(it) }
        extras.getCharSequence("android.subText")?.toString()?.let { parts.add(it) }
        extras.getCharSequence("android.infoText")?.toString()?.let { parts.add(it) }

        val textLines = extras.getCharSequenceArray("android.textLines")
        if (textLines != null && textLines.isNotEmpty()) {
            parts.add(textLines.last().toString())
        }

        return parts.distinct().joinToString(" | ")
    }

    private fun saveDebugLog(pkg: String, content: String) {
        try {
            val prefs = getSharedPreferences("yaplin_debug", Context.MODE_PRIVATE)
            val time = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date())
            prefs.edit().putString("last_event", "[$time] ($pkg): $content").apply()
        } catch (_: Exception) {}
    }

    private fun vibrateAlert() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                v.vibrate(400)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error al vibrar: ${e.message}")
        }
    }

    override fun onDestroy() {
        ttsSpeaker?.shutdown()
        super.onDestroy()
    }
}
