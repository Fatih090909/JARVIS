package com.fatih.jarvis

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WakeWordService : Service(), RecognitionListener {
    companion object {
        const val ACTION_START = "com.fatih.jarvis.START_WAKE"
        const val ACTION_STOP = "com.fatih.jarvis.STOP_WAKE"
        private const val CHANNEL_ID = "jarvis_background_voice"
        private const val NOTIFICATION_ID = 4107
    }

    private val handler = Handler(Looper.getMainLooper())
    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var speech: SpeechService? = null
    private var tts: TextToSpeech? = null
    @Volatile private var commandMode = false
    @Volatile private var loading = false
    @Volatile private var shuttingDown = false

    override fun onCreate() {
        super.onCreate()
        createChannel()
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("tr", "TR")
                tts?.setSpeechRate(0.92f)
                tts?.setPitch(0.92f)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        if (!loading && model == null) loadModel()
        return START_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "JARVIS arka plan sesi", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Jarvis uyandırma kelimesini beklerken görünür bildirim"
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, WakeWordService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(this, 2, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val openIntent = PendingIntent.getActivity(this, 3, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        return builder.setContentTitle("JARVIS aktif")
            .setContentText("Çevrimdışı olarak “Jarvis” uyandırma kelimesini dinliyor")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Durdur", stopPending).build())
            .build()
    }

    private fun loadModel() {
        loading = true
        StorageService.unpack(this, "model-tr-0.3", "model",
            { loaded ->
                model = loaded
                loading = false
                startRecognition()
            },
            {
                loading = false
                stopSelf()
            })
    }

    private fun startRecognition() {
        if (shuttingDown || model == null) return
        try {
            speech?.stop()
            recognizer?.close()
            recognizer = Recognizer(model, 16000.0f)
            speech = SpeechService(recognizer, 16000.0f)
            speech?.startListening(this)
        } catch (_: Exception) {
            handler.postDelayed({ startRecognition() }, 1800)
        }
    }

    override fun onPartialResult(hypothesis: String?) {}

    override fun onResult(hypothesis: String?) {}

    override fun onFinalResult(hypothesis: String?) {
        if (shuttingDown) return
        val heard = try { JSONObject(hypothesis ?: "{}").optString("text").lowercase(Locale("tr", "TR")).trim().replace("cervis", "jarvis").replace("cerbis", "jarvis").replace("carvis", "jarvis") }
                    catch (_: Exception) { "" }
        if (heard.isBlank()) {
            handler.postDelayed({ startRecognition() }, 350)
            return
        }

        if (!commandMode) {
            val wakeAt = heard.indexOf("jarvis")
            if (wakeAt >= 0) {
                commandMode = true
                val afterWake = heard.substring(wakeAt + "jarvis".length).trim()
                if (afterWake.isNotBlank()) {
                    executeCommand(afterWake)
                } else {
                    speakThenListen("Buyurun, dinliyorum.")
                }
            } else {
                handler.postDelayed({ startRecognition() }, 250)
            }
        } else {
            executeCommand(heard)
        }
    }

    private fun executeCommand(commandText: String) {
        commandMode = false
        val prefs = getSharedPreferences("jarvis_memory", MODE_PRIVATE)
        val response = when {
            commandText.contains("saat") ->
                "Şu an saat " + SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(Date())
            commandText.contains("tarih") ->
                "Bugünün tarihi " + SimpleDateFormat("d MMMM yyyy", Locale("tr", "TR")).format(Date())
            commandText.contains("merhaba") || commandText.contains("selam") ->
                "Merhaba. Sistemler çalışır durumda."
            commandText.contains("notum") || commandText.contains("hafızam") ->
                "Kayıtlı notunuz: " + (prefs.getString("note", null) ?: "Henüz kayıtlı not yok.")
            commandText.contains("nasılsın") -> "Tüm sistemler normal. Teşekkür ederim."
            else -> "Komutunuzu duydum. Bu sürümde çevrimdışı temel komutlar etkin."
        }
        speakThenListen(response)
    }

    private fun speakThenListen(message: String) {
        try {
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis_bg_reply")
        } catch (_: Exception) {}
        handler.postDelayed({ startRecognition() }, 1900)
    }

    override fun onError(exception: Exception?) {
        if (!shuttingDown) handler.postDelayed({ startRecognition() }, 900)
    }

    override fun onTimeout() {
        if (!shuttingDown) handler.postDelayed({ startRecognition() }, 350)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        shuttingDown = true
        handler.removeCallbacksAndMessages(null)
        speech?.stop()
        speech = null
        recognizer?.close()
        recognizer = null
        model?.close()
        model = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}