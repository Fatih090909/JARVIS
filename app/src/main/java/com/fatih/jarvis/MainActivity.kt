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
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.app.AlertDialog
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
    private lateinit var dashboardRoot: LinearLayout
    private var aiWebView: WebView? = null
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
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 10, 16, 12)
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(2, 7, 19), Color.rgb(5, 20, 39), Color.rgb(1, 5, 14)))
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        dashboardRoot = root

        content.addView(TextView(this).apply {
            text = "J.A.R.V.I.S"
            textSize = 30f
            typeface = android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.BOLD)
            setTextColor(Color.rgb(76, 225, 255))
            gravity = Gravity.CENTER
            letterSpacing = .28f
            setShadowLayer(18f, 0f, 0f, Color.rgb(0, 170, 255))
            setPadding(0, 12, 0, 0)
        })
        content.addView(TextView(this).apply {
            text = "PERSONAL AI  //  TACTICAL INTERFACE"
            textSize = 9f
            setTextColor(Color.rgb(105, 174, 207))
            gravity = Gravity.CENTER
            letterSpacing = .19f
            setPadding(0, 3, 0, 4)
        })

        core = JarvisCoreView(this)
        content.addView(core, LinearLayout.LayoutParams(-1, 230))

        status = TextView(this).apply {
            text = "●  CORE INITIALIZING  •  TURKISH MODEL LOADING"
            textSize = 10f
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            letterSpacing = .06f
            setTextColor(Color.rgb(255, 204, 111))
            setPadding(12, 13, 12, 13)
            background = hudPanel(Color.rgb(255, 190, 80))
        }
        content.addView(status, margins(-1, -2, 0, 2, 0, 12))

        val telemetry = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        telemetry.addView(infoTile("AI CORE", "OFFLINE"), LinearLayout.LayoutParams(0, 54, 1f).apply { rightMargin = 5 })
        telemetry.addView(infoTile("VOICE", "TURKISH"), LinearLayout.LayoutParams(0, 54, 1f).apply { leftMargin = 5; rightMargin = 5 })
        telemetry.addView(infoTile("MEMORY", "LOCAL"), LinearLayout.LayoutParams(0, 54, 1f).apply { leftMargin = 5 })
        content.addView(telemetry)

        sectionHud(content, "01  /  VOICE COMMAND")
        command = EditText(this).apply {
            hint = "Bir komut girin..."
            setHintTextColor(Color.rgb(85, 124, 150))
            setTextColor(Color.WHITE)
            textSize = 16f
            minLines = 1
            maxLines = 3
            setPadding(16, 15, 16, 15)
            background = hudPanel(Color.rgb(43, 178, 221))
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) {
                    hideKeyboard()
                    handleCommand(text.toString())
                    true
                } else false
            }
        }
        content.addView(command, margins(-1, -2, 0, 0, 0, 9))

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(hudButton("◉   DİNLE", true) { hideKeyboard(); listenOffline() },
            LinearLayout.LayoutParams(0, 54, 1f).apply { rightMargin = 5 })
        actions.addView(hudButton("➤   GÖNDER", false) { hideKeyboard(); handleCommand(command.text.toString()) },
            LinearLayout.LayoutParams(0, 54, 1f).apply { leftMargin = 5 })
        content.addView(actions)
        content.addView(hudButton("◉  ARKA PLAN DİNLEMESİNİ BAŞLAT", false) { startBackgroundListening() }, margins(-1, 50, 0, 10, 0, 5))
        content.addView(hudButton("■  ARKA PLAN DİNLEMESİNİ DURDUR", false) { stopBackgroundListening() }, margins(-1, 50, 0, 0, 0, 4))

        sectionHud(content, "02  /  SYSTEM RESPONSE")
        answer = TextView(this).apply {
            text = "JARVIS çevrimdışı çekirdeği başlatılıyor. Komutlarınız için hazır olduğumda bildireceğim."
            textSize = 15f
            setTextColor(Color.rgb(215, 237, 249))
            setPadding(17, 17, 17, 17)
            minHeight = 88
            background = hudPanel(Color.rgb(38, 127, 175))
        }
        content.addView(answer)

        sectionHud(content, "03  /  LOCAL MEMORY")
        val memory = EditText(this).apply {
            hint = "Sisteme kaydedilecek not..."
            setHintTextColor(Color.rgb(85, 124, 150))
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(16, 14, 16, 14)
            background = hudPanel(Color.rgb(43, 178, 221))
            setText(prefs.getString("note", ""))
        }
        content.addView(memory, margins(-1, -2, 0, 0, 0, 8))
        content.addView(hudButton("▣   HAFIZAYA KAYDET", false) {
            hideKeyboard()
            prefs.edit().putString("note", memory.text.toString()).apply()
            respond("Bilgi yerel hafızaya kaydedildi.")
        }, margins(-1, 52, 0, 0, 0, 4))

        content.addView(TextView(this).apply {
            text = "SECURE LOCAL SESSION     •     ANDROID DEVICE"
            textSize = 8f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(76, 126, 154))
            letterSpacing = .12f
            setPadding(0, 17, 0, 10)
        })
        root.addView(hudButton("✦  ONLINE AI  /  FREE.AI", true) { openFreeAi() }, margins(-1, 54, 0, 8, 0, 0))
        setContentView(root)
    }

    private fun openFreeAi() {
        AlertDialog.Builder(this)
            .setTitle("ONLINE AI  /  FREE.AI")
            .setMessage("Bu sohbet internet üzerinden çalışır. Yazdıkların Free.ai sunucularına gönderilir. Şifre, adres, telefon numarası veya özel bilgilerini paylaşma. Ücretsiz günlük kullanım sınırı vardır. Devam edilsin mi?")
            .setNegativeButton("VAZGEÇ", null)
            .setPositiveButton("DEVAM ET") { _, _ -> showFreeAiWebView() }
            .show()
    }

    private fun showFreeAiWebView() {
        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 8, 10, 8)
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(2, 7, 19), Color.rgb(5, 20, 39), Color.rgb(1, 5, 14)))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(hudButton("‹  GERİ", false) { closeFreeAi() }, LinearLayout.LayoutParams(100, 48))
        header.addView(TextView(this).apply {
            text = "  J.A.R.V.I.S  /  ONLINE BRAIN"
            textSize = 12f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(76, 225, 255))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        screen.addView(header, LinearLayout.LayoutParams(-1, 52))

        val web = WebView(this)
        aiWebView = web
        web.setBackgroundColor(Color.rgb(2, 7, 19))
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.loadsImagesAutomatically = true
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
        web.settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                return uri.scheme != "https" || (uri.host != "free.ai" && uri.host != "www.free.ai")
            }
        }
        screen.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(screen)
        web.loadUrl("https://free.ai/embed/chat/")
    }

    private fun closeFreeAi() {
        aiWebView?.stopLoading()
        aiWebView?.destroy()
        aiWebView = null
        setContentView(dashboardRoot)
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (aiWebView != null) closeFreeAi() else super.onBackPressed()
    }

    private fun infoTile(label: String, value: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = hudPanel(Color.rgb(30, 112, 153))
        addView(TextView(this@MainActivity).apply {
            text = label
            textSize = 8f
            letterSpacing = .12f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(94, 164, 192))
        })
        addView(TextView(this@MainActivity).apply {
            text = value
            textSize = 10f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(90, 224, 255))
            setPadding(0, 3, 0, 0)
        })
    }

    private fun sectionHud(parent: LinearLayout, label: String) {
        parent.addView(TextView(this).apply {
            text = label
            textSize = 10f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(74, 207, 245))
            letterSpacing = .12f
            setPadding(2, 17, 0, 8)
        })
    }

    private fun hudPanel(accent: Int) = GradientDrawable().apply {
        setColor(Color.argb(175, 6, 23, 41))
        setStroke(1, Color.argb(190, Color.red(accent), Color.green(accent), Color.blue(accent)))
        cornerRadius = 16f
    }

    private fun hudButton(label: String, primary: Boolean, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 11f
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        setTextColor(if (primary) Color.rgb(2, 17, 29) else Color.rgb(91, 224, 255))
        background = GradientDrawable().apply {
            cornerRadius = 15f
            if (primary) setColor(Color.rgb(65, 211, 244))
            else {
                setColor(Color.argb(190, 7, 27, 47))
                setStroke(2, Color.rgb(38, 158, 197))
            }
        }
        isAllCaps = false
        setOnClickListener { action() }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        imm.hideSoftInputFromWindow(command.windowToken, 0)
        command.clearFocus()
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

    private fun startBackgroundListening() {
        val missing = mutableListOf<String>()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.RECORD_AUDIO)
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.POST_NOTIFICATIONS)
        if (missing.isNotEmpty()) {
            requestPermissions(missing.toTypedArray(), 71)
            return
        }
        speechService?.stop()
        speechService = null
        model?.close()
        model = null
        modelReady = false
        val intent = android.content.Intent(this, WakeWordService::class.java).setAction(WakeWordService.ACTION_START)
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
            status.text = "BACKGROUND VOICE  /  STARTING"
            answer.text = "Arka plan dinlemesi etkinleştiriliyor. Bildirimde JARVIS aktif görünecek."
        } catch (error: Exception) {
            answer.text = "Arka plan servisi başlatılamadı: ${error.message ?: "izin veya sistem kısıtlaması"}"
        }
    }

    private fun stopBackgroundListening() {
        stopService(android.content.Intent(this, WakeWordService::class.java))
        status.text = "BACKGROUND VOICE  /  STOPPED"
        answer.text = "Arka plan dinlemesi durduruldu."
    }

    private fun listenOffline() {
        if (!modelReady || model == null) {
            if (model == null) loadOfflineSpeechModel()
            respond("Türkçe ses modeli hazırlanıyor. Hazır olduğunda tekrar DİNLE seçeneğine dokunun.")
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
        if (requestCode == 71) {
            if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) startBackgroundListening()
            else respond("Arka plan dinlemesi için mikrofon ve bildirim izinleri gerekli.")
            return
        }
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
        aiWebView?.stopLoading()
        aiWebView?.destroy()
        aiWebView = null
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
