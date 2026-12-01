package com.fatih.jarvis

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.*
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

class MainActivity : Activity(), TextToSpeech.OnInitListener, RecognitionListener {
    private lateinit var tts: TextToSpeech
    private lateinit var status: TextView
    private lateinit var answer: TextView
    private lateinit var command: EditText
    private lateinit var core: JarvisCoreView
    private var ttsReady = false
    private var model: Model? = null
    private var speechService: SpeechService? = null
    private var modelReady = false
    private var waitingForPermission = false
    private val prefs by lazy { getSharedPreferences("jarvis_memory", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(3, 8, 18)
        window.navigationBarColor = Color.rgb(3, 8, 18)
        tts = TextToSpeech(this, this)
        buildInterface()
        loadOfflineSpeechModel()
    }

    private fun buildInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 16, 20, 16)
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(3, 8, 18), Color.rgb(7, 24, 43), Color.rgb(2, 7, 16)))
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        content.addView(TextView(this).apply {
            text = "J.A.R.V.I.S"
            textSize = 29f
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
            setTextColor(Color.rgb(86, 224, 255))
            gravity = Gravity.CENTER
            letterSpacing = .20f
            setPadding(0, 14, 0, 2)
        })
        content.addView(TextView(this).apply {
            text = "PERSONAL INTELLIGENCE SYSTEM"
            textSize = 9f
            setTextColor(Color.rgb(117, 169, 194))
            gravity = Gravity.CENTER
            letterSpacing = .18f
            setPadding(0, 0, 0, 4)
        })

        core = JarvisCoreView(this)
        content.addView(core, LinearLayout.LayoutParams(-1, 190))

        status = TextView(this).apply {
            text = "OFFLINE CORE  /  MODEL LOADING"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(255, 202, 96))
            setPadding(12, 12, 12, 12)
            background = panel()
        }
        content.addView(status, margins(-1, -2, 0, 0, 0, 16))

        section(content, "VOICE INTERFACE")
        command = EditText(this).apply {
            hint = "Komutunu yaz veya dinlemeyi başlat..."
            setHintTextColor(Color.rgb(103, 135, 154))
            setTextColor(Color.WHITE)
            textSize = 15f
            minLines = 2
            setPadding(15, 12, 15, 12)
            background = panel()
        }
        content.addView(command, margins(-1, -2, 0, 0, 0, 10))

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(makeButton("◉  DİNLE") { listenOffline() },
            LinearLayout.LayoutParams(0, 52, 1f).apply { rightMargin = 6 })
        actions.addView(makeButton("GÖNDER") { handleCommand(command.text.toString()) },
            LinearLayout.LayoutParams(0, 52, 1f).apply { leftMargin = 6 })
        content.addView(actions)

        section(content, "JARVIS RESPONSE")
        answer = TextView(this).apply {
            text = "Merhaba. Çevrimdışı sistem başlatılıyor."
            textSize = 15f
            setTextColor(Color.rgb(224, 240, 248))
            setPadding(16, 17, 16, 17)
            minHeight = 82
            background = panel()
        }
        content.addView(answer)

        section(content, "LOCAL MEMORY")
        val memory = EditText(this).apply {
            hint = "Saklamak istediğin not..."
            setHintTextColor(Color.rgb(103, 135, 154))
            setTextColor(Color.WHITE)
            setPadding(15, 12, 15, 12)
            background = panel()
            setText(prefs.getString("note", ""))
        }
        content.addView(memory, margins(-1, -2, 0, 0, 0, 9))
        content.addView(makeButton("NOTU KAYDET") {
            prefs.edit().putString("note", memory.text.toString()).apply()
            respond("Notunuz bu telefona kaydedildi.")
        })
        content.addView(TextView(this).apply {
            text = "TURKISH OFFLINE RECOGNITION  •  LOCAL MEMORY"
            textSize = 9f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(91, 132, 155))
            setPadding(0, 20, 0, 8)
        })
        setContentView(root)
    }

    private fun loadOfflineSpeechModel() {
        status.text = "OFFLINE CORE  /  TURKISH MODEL LOADING"
        Thread {
            try {
                StorageService.unpack(this, "model-tr-0.3", "model",
                    { loaded ->
                        runOnUiThread {
                            model = loaded
                            modelReady = true
                            status.text = "OFFLINE CORE  /  TURKISH VOICE READY"
                            respond("Türkçe çevrimdışı ses tanıma hazır.")
                        }
                    },
                    { error ->
                        runOnUiThread {
                            status.text = "VOICE MODEL ERROR"
                            answer.text = "Ses modeli yüklenemedi: ${error.message ?: "bilinmeyen hata"}"
                        }
                    })
            } catch (error: Exception) {
                runOnUiThread {
                    status.text = "VOICE MODEL ERROR"
                    answer.text = "Çevrimdışı ses sistemi başlatılamadı."
                }
            }
        }.start()
    }

    private fun listenOffline() {
        if (!modelReady || model == null) {
            respond("Türkçe ses modeli henüz hazırlanıyor. Biraz bekleyin.")
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            waitingForPermission = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 70)
            return
        }
        try {
            speechService?.stop()
            val recognizer = Recognizer(model, 16000.0f)
            speechService = SpeechService(recognizer, 16000.0f)
            core.listening = true
            status.text = "LISTENING  /  OFFLINE"
            speechService?.startListening(this)
        } catch (error: Exception) {
            core.listening = false
            respond("Mikrofon başlatılamadı. Mikrofon iznini ve cihazı kontrol edin.")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 70 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            if (waitingForPermission) listenOffline()
        } else if (requestCode == 70) {
            respond("Mikrofon izni verilmedi.")
        }
        waitingForPermission = false
    }

    override fun onPartialResult(hypothesis: String?) {
        if (!hypothesis.isNullOrBlank()) {
            try {
                val partial = JSONObject(hypothesis).optString("partial")
                if (partial.isNotBlank()) runOnUiThread { answer.text = partial }
            } catch (_: Exception) {}
        }
    }

    override fun onResult(hypothesis: String?) {
        processSpeechResult(hypothesis)
    }

    override fun onFinalResult(hypothesis: String?) {
        processSpeechResult(hypothesis)
    }

    private fun processSpeechResult(raw: String?) {
        core.listening = false
        try {
            val spoken = JSONObject(raw ?: "{}").optString("text").trim()
            runOnUiThread {
                if (spoken.isNotBlank()) {
                    command.setText(spoken)
                    handleCommand(spoken)
                } else {
                    status.text = "OFFLINE CORE  /  READY"
                    answer.text = "Komut algılanamadı. Tekrar deneyebilirsiniz."
                }
            }
        } catch (_: Exception) {
            runOnUiThread { status.text = "OFFLINE CORE  /  READY" }
        }
    }

    override fun onError(exception: Exception?) {
        core.listening = false
        runOnUiThread {
            status.text = "OFFLINE CORE  /  READY"
            answer.text = "Ses tanıma sırasında bir sorun oluştu."
        }
    }

    override fun onTimeout() {
        core.listening = false
        runOnUiThread { status.text = "OFFLINE CORE  /  READY" }
    }

    private fun handleCommand(raw: String) {
        val text = raw.trim().lowercase(Locale("tr", "TR"))
        if (text.isBlank()) {
            respond("Komut bekleniyor.")
            return
        }
        when {
            text.contains("merhaba") || text.contains("selam") ->
                respond("Merhaba. Sistemler çalışır durumda.")
            text.contains("notum") || text.contains("hafızam") ->
                respond("Kayıtlı notunuz: " + prefs.getString("note", "Henüz kayıtlı not yok."))
            text.contains("saat") -> {
                val time = SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(Date())
                respond("Şu an saat $time.")
            }
            text.contains("nasılsın") -> respond("Tüm sistemler normal. Teşekkür ederim.")
            else -> respond("Komut alındı. Bu sürümde çevrimdışı temel komutlar etkin.")
        }
    }

    private fun respond(message: String) {
        answer.text = message
        status.text = if (modelReady) "OFFLINE CORE  /  READY" else "OFFLINE CORE  /  STARTING"
        if (ttsReady) tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply")
    }

    override fun onInit(result: Int) {
        ttsReady = result == TextToSpeech.SUCCESS
        if (ttsReady) {
            val language = tts.setLanguage(Locale("tr", "TR"))
            tts.setSpeechRate(0.92f)
            tts.setPitch(0.92f)
            if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
                runOnUiThread { status.text = "OFFLINE STT READY  /  TURKISH TTS VOICE NEEDED" }
            }
        }
    }

    private fun panel() = GradientDrawable().apply {
        setColor(Color.argb(155, 10, 29, 47))
        setStroke(1, Color.rgb(31, 126, 157))
        cornerRadius = 15f
    }

    private fun margins(w: Int, h: Int, l: Int, t: Int, r: Int, b: Int) =
        LinearLayout.LayoutParams(w, h).apply { setMargins(l, t, r, b) }

    private fun section(parent: LinearLayout, label: String) {
        parent.addView(TextView(this).apply {
            text = label
            textSize = 10f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(77, 207, 242))
            letterSpacing = .13f
            setPadding(2, 19, 0, 8)
        })
    }

    private fun makeButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 12f
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setTextColor(Color.rgb(3, 16, 28))
        background = GradientDrawable().apply {
            setColor(Color.rgb(73, 211, 240))
            cornerRadius = 14f
        }
        isAllCaps = false
        setOnClickListener { action() }
    }

    override fun onDestroy() {
        speechService?.stop()
        speechService = null
        model?.close()
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        super.onDestroy()
    }
}

private class JarvisCoreView(context: android.content.Context) : View(context) {
    @Volatile var listening: Boolean = false
        set(value) { field = value; postInvalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cyan = Color.rgb(70, 220, 255)
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val pulse = (SystemClock.uptimeMillis() % 2200L) / 2200f
        val wave = 0.5f + 0.5f * kotlin.math.sin(pulse * Math.PI * 2).toFloat()
        val base = if (listening) 55f + wave * 12f else 50f + wave * 6f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.6f
        paint.color = Color.argb(65, 70, 220, 255)
        for (i in 0..3) {
            val radius = base + i * 14f + wave * (if (listening) 8f else 3f)
            canvas.drawCircle(cx, cy, radius, paint)
        }
        paint.color = cyan
        paint.strokeWidth = 2.5f
        canvas.drawArc(cx - base, cy - base, cx + base, cy + base,
            pulse * 360f, 235f, false, paint)
        paint.style = Paint.Style.FILL
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx, cy, base, intArrayOf(Color.argb(110, 40, 190, 255), Color.argb(3, 20, 90, 160), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
        }
        canvas.drawCircle(cx, cy, base + 18f, glow)
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 13f
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        canvas.drawText(if (listening) "LISTENING" else "J.A.R.V.I.S", cx, cy + 5f, paint)
        paint.color = Color.rgb(92, 192, 222)
        paint.textSize = 8f
        canvas.drawText(if (listening) "VOICE INPUT ACTIVE" else "OFFLINE CORE", cx, cy + 20f, paint)
        postInvalidateDelayed(45)
    }
}
