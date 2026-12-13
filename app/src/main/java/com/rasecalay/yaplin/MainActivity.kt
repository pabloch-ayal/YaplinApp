package com.rasecalay.yaplin

import android.Manifest
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.net.URLEncoder
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var cardSetupWizard: LinearLayout
    private lateinit var btnStepBattery: Button
    private lateinit var btnStepListener: Button
    private lateinit var tvStatusBadge: TextView
    private lateinit var tvStatusDesc: TextView
    private lateinit var tvLastAmount: TextView
    private lateinit var tvLastDetail: TextView
    private lateinit var tvDailyTotal: TextView
    private lateinit var tvDailyCount: TextView
    private lateinit var btnPermissions: Button

    private var ttsSpeaker: TtsSpeaker? = null
    private var titleTapCount = 0

    private val paymentReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == "com.rasecalay.yaplin.NUEVO_PAGO") {
                val service = intent.getStringExtra("service") ?: "Yape"
                val amount = intent.getStringExtra("amount") ?: "0.00"
                val time = intent.getStringExtra("time") ?: ""
                val sender = intent.getStringExtra("sender") ?: "Cliente"

                tvLastAmount.text = "S/ $amount"
                tvLastDetail.text = "$service • $sender ($time)"
                refreshDailySummary()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!LicenseManager.isActivated(this)) {
            showActivationScreen()
            return
        }

        ttsSpeaker = TtsSpeaker(this)
        requestPostNotificationIfNeeded()
        buildMainDashboard()

        if (!LicenseManager.isPermanentlyActivated(this) && LicenseManager.getRemainingTrialDays(this) == 1) {
            showLastDayTrialDialog()
        }
    }

    private fun requestPostNotificationIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }

    private fun showLastDayTrialDialog() {
        val deviceId = LicenseManager.getDeviceId(this)
        AlertDialog.Builder(this)
            .setTitle("Aviso de período de prueba")
            .setMessage("Te queda 1 día de prueba gratuita en Yaplin. Mañana la aplicación solicitará tu clave de activación permanente.\n\nID de tu equipo: $deviceId")
            .setPositiveButton("Solicitar clave por WhatsApp") { _, _ ->
                openWhatsAppForActivation(deviceId)
            }
            .setNegativeButton("Continuar", null)
            .show()
    }

    private fun openWhatsAppForActivation(deviceId: String) {
        try {
            val msg = "Hola, deseo activar Yaplin. Mi ID de dispositivo es: $deviceId"
            val url = "https://api.whatsapp.com/send?phone=51939525004&text=" + URLEncoder.encode(msg, "UTF-8")
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(this, "No se pudo abrir WhatsApp", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showActivationScreen() {
        val deviceId = LicenseManager.getDeviceId(this)

        val root = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#121218"))
            isFillViewport = true
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(36), dp(24), dp(36))
        }

        val lockIcon = TextView(this).apply {
            text = "🔒"
            textSize = 46f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(12))
        }

        val title = TextView(this).apply {
            text = "Activación de Yaplin"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Tu período de prueba de 15 días ha finalizado. Envía tu ID por WhatsApp para obtener tu clave permanente."
            textSize = 14f
            setTextColor(Color.parseColor("#B0B3C6"))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(24))
        }

        val idCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(16), dp(20), dp(16))
            background = createCardDrawable("#1E1E2A", "#383A4F", 16)
        }

        val idLabel = TextView(this).apply {
            text = "TU ID DE DISPOSITIVO"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#9E9EB3"))
            gravity = Gravity.CENTER
        }

        val idValue = TextView(this).apply {
            text = deviceId
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00E676"))
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }

        idCard.addView(idLabel)
        idCard.addView(idValue)

        val btnWhatsapp = Button(this).apply {
            text = "SOLICITAR ACTIVACIÓN POR WHATSAPP"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = createRoundedDrawable("#25D366", 12)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setOnClickListener {
                openWhatsAppForActivation(deviceId)
            }
        }

        val inputKey = EditText(this).apply {
            hint = "CLAVE DE ACTIVACIÓN"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#6E718A"))
            gravity = Gravity.CENTER
            inputType = InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            filters = arrayOf(InputFilter.AllCaps(), InputFilter.LengthFilter(6))
            background = createCardDrawable("#1E1E2A", "#5E17EB", 12)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        val btnActivate = Button(this).apply {
            text = "ACTIVAR APLICACIÓN"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = createRoundedDrawable("#5E17EB", 12)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setOnClickListener {
                val entered = inputKey.text.toString()
                if (LicenseManager.validateAndActivate(this@MainActivity, entered)) {
                    Toast.makeText(this@MainActivity, "¡Yaplin activado correctamente!", Toast.LENGTH_LONG).show()
                    recreate()
                } else {
                    Toast.makeText(this@MainActivity, "Clave incorrecta. Verifica con soporte.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        container.addView(lockIcon)
        container.addView(title)
        container.addView(subtitle)
        container.addView(idCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(16)
        })
        container.addView(btnWhatsapp, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(20)
        })
        container.addView(inputKey, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(14)
        })
        container.addView(btnActivate, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        root.addView(container)
        setContentView(root)
    }

    private fun buildMainDashboard() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F3F4F8"))
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(16))
        }

        val tvTitle = TextView(this).apply {
            text = "Yaplin"
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#5E17EB"))
            gravity = Gravity.CENTER
            setOnClickListener {
                titleTapCount++
                if (titleTapCount >= 3) {
                    titleTapCount = 0
                    showDiagnosticDialog()
                }
            }
        }

        val tvSubtitle = TextView(this).apply {
            text = "Asistente de Cobros en Tiempo Real (Voz Nativa)"
            textSize = 13f
            setTextColor(Color.parseColor("#5F6368"))
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(14))
        }

        root.addView(tvTitle)
        root.addView(tvSubtitle)

        // Asistente Rápido de Permisos (solo visible si falta alguno)
        cardSetupWizard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = createCardDrawable("#FFF8E1", "#FFB300", 14)
            visibility = View.GONE
        }

        val tvWizardTitle = TextView(this).apply {
            text = "⚡ ACTIVACIÓN RÁPIDA EN 2 TOQUES"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#B26A00"))
            setPadding(0, 0, 0, dp(8))
        }

        btnStepBattery = Button(this).apply {
            text = "1. PERMITIR SEGUNDO PLANO (TOCAR AQUÍ)"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = createRoundedDrawable("#E65100", 8)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener {
                requestIgnoreBatteryDirectPopup()
            }
        }

        btnStepListener = Button(this).apply {
            text = "2. ACTIVAR LECTURA DE YAPE / PLIN"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = createRoundedDrawable("#D93025", 8)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener {
                try {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                } catch (_: Exception) {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
        }

        cardSetupWizard.addView(tvWizardTitle)
        cardSetupWizard.addView(btnStepBattery, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(8)
        })
        cardSetupWizard.addView(btnStepListener, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        root.addView(cardSetupWizard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })

        // Tarjeta 1: Estado del Servicio
        val cardStatus = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = createCardDrawable("#FFFFFF", "#E2E5EC", 14)
        }

        tvStatusBadge = TextView(this).apply {
            text = "● ESTADO: ACTIVO"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#137333"))
            background = createRoundedDrawable("#E6F4EA", 8)
            setPadding(dp(16), dp(6), dp(16), dp(6))
        }

        tvStatusDesc = TextView(this).apply {
            text = "Escuchando pagos en segundo plano"
            textSize = 13f
            setTextColor(Color.parseColor("#5F6368"))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }

        cardStatus.addView(tvStatusBadge)
        cardStatus.addView(tvStatusDesc)
        root.addView(cardStatus, balancedCardParams(1f))

        // Tarjeta 2: Último Pago Detectado
        val cardLast = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = createCardDrawable("#FFFFFF", "#E2E5EC", 14)
        }

        val lblLast = TextView(this).apply {
            text = "ÚLTIMO PAGO DETECTADO"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#80868B"))
        }

        tvLastAmount = TextView(this).apply {
            text = "S/ --"
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#137333"))
            setPadding(0, dp(4), 0, dp(4))
        }

        tvLastDetail = TextView(this).apply {
            text = "A la espera de notificaciones..."
            textSize = 13f
            setTextColor(Color.parseColor("#5F6368"))
        }

        cardLast.addView(lblLast)
        cardLast.addView(tvLastAmount)
        cardLast.addView(tvLastDetail)
        root.addView(cardLast, balancedCardParams(1.1f))

        // Tarjeta 3: Total Acumulado Hoy + Historial
        val cardTotal = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = createCardDrawable("#FFFFFF", "#E2E5EC", 14)
        }

        val lblTotal = TextView(this).apply {
            text = "TOTAL ACUMULADO HOY"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#80868B"))
        }

        tvDailyTotal = TextView(this).apply {
            text = "S/ 0.00"
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#137333"))
            setPadding(0, dp(4), 0, dp(4))
        }

        tvDailyCount = TextView(this).apply {
            text = "0 pagos registrados hoy"
            textSize = 13f
            setTextColor(Color.parseColor("#5F6368"))
            setPadding(0, 0, 0, dp(10))
        }

        val btnHistory = Button(this).apply {
            text = "📊 VER DETALLE E HISTORIAL (7 DÍAS)"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#5E17EB"))
            background = createRoundedDrawable("#F3E8FF", 10)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setOnClickListener {
                showHistoryDialog()
            }
        }

        cardTotal.addView(lblTotal)
        cardTotal.addView(tvDailyTotal)
        cardTotal.addView(tvDailyCount)
        cardTotal.addView(btnHistory, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(cardTotal, balancedCardParams(1.3f))

        // Selector de Voz (Mujer / Hombre)
        val voiceRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val btnVoiceFemale = Button(this)
        val btnVoiceMale = Button(this)

        fun refreshVoiceButtons() {
            val isFemale = AudioAmountBuilder.getVoiceGender(this) == "f"
            btnVoiceFemale.apply {
                text = "👩 VOZ MUJER"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (isFemale) Color.WHITE else Color.parseColor("#5E17EB"))
                background = if (isFemale) createRoundedDrawable("#5E17EB", 10) else createCardDrawable("#FFFFFF", "#5E17EB", 10)
                setPadding(dp(10), dp(11), dp(10), dp(11))
            }
            btnVoiceMale.apply {
                text = "👨 VOZ HOMBRE"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (!isFemale) Color.WHITE else Color.parseColor("#5E17EB"))
                background = if (!isFemale) createRoundedDrawable("#5E17EB", 10) else createCardDrawable("#FFFFFF", "#5E17EB", 10)
                setPadding(dp(10), dp(11), dp(10), dp(11))
            }
        }

        btnVoiceFemale.setOnClickListener {
            AudioAmountBuilder.setVoiceGender(this, "f")
            refreshVoiceButtons()
            playTestSequence()
        }

        btnVoiceMale.setOnClickListener {
            AudioAmountBuilder.setVoiceGender(this, "m")
            refreshVoiceButtons()
            playTestSequence()
        }

        refreshVoiceButtons()

        voiceRow.addView(btnVoiceFemale, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(6)
        })
        voiceRow.addView(btnVoiceMale, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(6)
        })
        root.addView(voiceRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        // Botón Prueba de Audio
        val btnTestAudio = Button(this).apply {
            text = "▶ PROBAR VOZ DE COBRO"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = createRoundedDrawable("#5E17EB", 10)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setOnClickListener {
                playTestSequence()
            }
        }
        root.addView(btnTestAudio, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })

        // Botón Directo: Acceso a Notificaciones y Batería
        btnPermissions = Button(this).apply {
            text = "🔔 ACCESO A NOTIFICACIONES Y BATERÍA"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#3C4043"))
            background = createRoundedDrawable("#E4E6EB", 10)
            setPadding(dp(12), dp(11), dp(12), dp(11))
            setOnClickListener {
                openPermissionSettings()
            }
        }
        root.addView(btnPermissions, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })

        val tvFooter = TextView(this).apply {
            text = "Creado por: rasec-alay • v2.1 Universal"
            textSize = 11f
            setTextColor(Color.parseColor("#80868B"))
            gravity = Gravity.CENTER
        }
        root.addView(tvFooter)

        scroll.addView(root)
        setContentView(scroll)
    }

    private fun requestIgnoreBatteryDirectPopup() {
        try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) {}
        }
    }

    private fun showHistoryDialog() {
        val todayRecords = PaymentHistoryManager.getTodayRecords(this)
        val summaries = PaymentHistoryManager.get7DaysSummary(this)

        val sb = StringBuilder()
        sb.append("📅 RESUMEN ÚLTIMOS 7 DÍAS:\n")
        if (summaries.isEmpty()) {
            sb.append("Sin movimientos registrados.\n")
        } else {
            for (s in summaries) {
                sb.append("• ${s.fecha}: S/ ${String.format(Locale.US, "%.2f", s.total)} (${s.count} cobros)\n")
            }
        }

        sb.append("\n🧾 DETALLE DE HOY:\n")
        if (todayRecords.isEmpty()) {
            sb.append("Aún no hay pagos registrados hoy.")
        } else {
            for (r in todayRecords) {
                sb.append("• [${r.hora}] ${r.service} - ${r.remitente}: S/ ${String.format(Locale.US, "%.2f", r.monto)}\n")
            }
        }

        AlertDialog.Builder(this)
            .setTitle("Detalle e Historial (7 días)")
            .setMessage(sb.toString().trim())
            .setPositiveButton("Cerrar", null)
            .show()
    }

    private fun showDiagnosticDialog() {
        val isListenerEnabled = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        val debugPrefs = getSharedPreferences("yaplin_debug", Context.MODE_PRIVATE)
        val lastEvent = debugPrefs.getString("last_event", "Ningún evento recibido aún.")
        val remainingDays = LicenseManager.getRemainingTrialDays(this)
        val statusLic = if (LicenseManager.isPermanentlyActivated(this)) "Licencia Permanente" else "Prueba ($remainingDays días restantes)"

        val report = """
• Escucha de notificaciones: ${if (isListenerEnabled) "CONECTADO" else "DESCONECTADO"}
• Motor de voz: Nativo Android (TTS Universal)
• Estado de licencia: $statusLic

Última notificación capturada:
$lastEvent
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("Diagnóstico Inteligente Yaplin")
            .setMessage(report)
            .setPositiveButton("Abrir Acceso a Notificaciones") { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                } catch (_: Exception) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        NotificationListenerService.requestRebind(ComponentName(this, YaplinListener::class.java))
                    }
                }
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        if (!LicenseManager.isActivated(this)) {
            recreate()
            return
        }
        updateServiceStatusUI()
        refreshDailySummary()
        WatchdogReceiver.scheduleWatchdog(this)

        val filter = IntentFilter("com.rasecalay.yaplin.NUEVO_PAGO")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(paymentReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(paymentReceiver, filter)
        }
    }

    override fun onPause() {
        super.onPause()
        try {
            unregisterReceiver(paymentReceiver)
        } catch (_: Exception) {}
    }

    private fun updateServiceStatusUI() {
        val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(this)
        val isNotificationEnabled = enabledPackages.contains(packageName)

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val isBatteryIgnored = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pm.isIgnoringBatteryOptimizations(packageName)
        } else true

        if (!isNotificationEnabled || !isBatteryIgnored) {
            cardSetupWizard.visibility = View.VISIBLE
            btnStepBattery.apply {
                text = if (isBatteryIgnored) "✅ 1. SEGUNDO PLANO PERMITIDO" else "1. PERMITIR SEGUNDO PLANO (TOCAR AQUÍ)"
                background = createRoundedDrawable(if (isBatteryIgnored) "#137333" else "#E65100", 8)
            }
            btnStepListener.apply {
                text = if (isNotificationEnabled) "✅ 2. LECTURA DE PAGOS ACTIVA" else "2. ACTIVAR LECTURA DE YAPE / PLIN"
                background = createRoundedDrawable(if (isNotificationEnabled) "#137333" else "#D93025", 8)
            }
        } else {
            cardSetupWizard.visibility = View.GONE
        }

        if (isNotificationEnabled) {
            tvStatusBadge.text = "● ESTADO: ACTIVO"
            tvStatusBadge.setTextColor(Color.parseColor("#137333"))
            tvStatusBadge.background = createRoundedDrawable("#E6F4EA", 8)
            tvStatusDesc.text = "Escuchando pagos en segundo plano"

            val serviceIntent = Intent(this, YaplinListener::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
        } else {
            tvStatusBadge.text = "● PERMISO REQUERIDO"
            tvStatusBadge.setTextColor(Color.parseColor("#C5221F"))
            tvStatusBadge.background = createRoundedDrawable("#FCE8E6", 8)
            tvStatusDesc.text = "Completa los 2 pasos de arriba para empezar"
        }

        if (!isNotificationEnabled || !isBatteryIgnored) {
            btnPermissions.setTextColor(Color.WHITE)
            btnPermissions.background = createRoundedDrawable("#D93025", 10)
        } else {
            btnPermissions.setTextColor(Color.parseColor("#3C4043"))
            btnPermissions.background = createRoundedDrawable("#E4E6EB", 10)
        }
    }

    private fun openPermissionSettings() {
        val opciones = arrayOf(
            "🔔 Acceso a Notificaciones (Activar / Reiniciar)",
            "🔋 Permitir Segundo Plano (Pop-up directo)",
            "🚀 Inicio Automático (Xiaomi / Samsung / Huawei)",
            "⚙️ Detalles de la App en el Sistema"
        )
        AlertDialog.Builder(this)
            .setTitle("Configuración Rápida de Yaplin")
            .setItems(opciones) { _, which ->
                when (which) {
                    0 -> {
                        try {
                            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        } catch (_: Exception) {
                            startActivity(Intent(Settings.ACTION_SETTINGS))
                        }
                    }
                    1 -> requestIgnoreBatteryDirectPopup()
                    2 -> openManufacturerAutoStart()
                    3 -> {
                        try {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", packageName, null)
                            }
                            startActivity(intent)
                        } catch (_: Exception) {}
                    }
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun openManufacturerAutoStart() {
        val intents = listOf(
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")),
            Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")),
            Intent().setComponent(ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity")),
            Intent().setComponent(ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")),
            Intent().setComponent(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"))
        )
        for (intent in intents) {
            try {
                startActivity(intent)
                return
            } catch (_: Exception) {}
        }
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            startActivity(intent)
        } catch (_: Exception) {}
    }

    private fun refreshDailySummary() {
        val todayRecords = PaymentHistoryManager.getTodayRecords(this)
        val total = PaymentHistoryManager.getTodayTotal(this)
        val count = todayRecords.size

        tvDailyTotal.text = String.format(Locale.US, "S/ %.2f", total)
        tvDailyCount.text = if (count == 1) "1 pago registrado hoy" else "$count pagos registrados hoy"

        if (todayRecords.isNotEmpty()) {
            val latest = todayRecords.first()
            tvLastAmount.text = String.format(Locale.US, "S/ %.2f", latest.monto)
            tvLastDetail.text = "${latest.service} • ${latest.remitente} (${latest.hora})"
        }
    }

    private fun playTestSequence() {
        ttsSpeaker?.announcePayment(12.50, "Yape", "Cliente de Prueba")
    }

    private fun balancedCardParams(weightVal: Float): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            0,
            weightVal
        ).apply {
            bottomMargin = dp(12)
        }
    }

    private fun createCardDrawable(bgHex: String, strokeHex: String, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            setStroke(dp(1), Color.parseColor(strokeHex))
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun createRoundedDrawable(bgHex: String, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        ttsSpeaker?.shutdown()
        super.onDestroy()
    }
}
