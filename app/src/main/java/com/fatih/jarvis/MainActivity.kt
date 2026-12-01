package com.fatih.jarvis

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var tts: TextToSpeech
    private lateinit var status: TextView
    private lateinit var answer: TextView
    private lateinit var command: EditText
    private lateinit var memory: EditText
    private var ttsReady = false
    private val prefs by lazy { getSharedPreferences("jarvis_memory", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(4, 10, 20)
        window.navigationBarColor = Color.rgb(4, 10, 20)
        tts = TextToSpeech(this, this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 24, 22, 20)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(4, 10, 22), Color.rgb(8, 24, 42), Color.rgb(3, 8, 18))
            )
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val brand = TextView(this).apply {
            text = "J.A.R.V.I.S"
            textSize = 30f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.rgb(65, 220, 255))
            gravity = Gravity.CENTER
            letterSpacing = 0.18f
            setPadding(0, 20, 0, 4)
        }
        content.addView(brand)
        val subtitle = TextView(this).apply {
            text = "PERSONAL AI SYSTEM  •  MOBILE CORE"
            textSize = 10f
            setTextColor(Color.rgb(120, 180, 205))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 26)
        }
        content.addView(subtitle)

        status = TextView(this).apply {
            text = "SYSTEM ONLINE  /  READY"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(80, 255, 190))
            setPadding(12, 14, 12, 14)
            background = panel()
        }
        content.addView(status, marginParams( -1, -2, 0, 0, 0, 18))

        section(content, "VOICE COMMAND")
        command = EditText(this).apply {
            hint = "Jarvis'e bir komut yaz..."
            setHintTextColor(Color.rgb(100, 130, 150))
            setTextColor(Color.WHITE)
            textSize = 16f
            setSingleLine(false)
            minLines = 2
            setPadding(16, 12, 16, 12)
            background = panel()
        }
        content.addView(command, marginParams(-1, -2, 0, 0, 0, 10))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val listen = makeButton("🎙  DİNLE")
        listen.setOnClickListener { listenNow() }
        val send = makeButton("GÖNDER")
        send.setOnClickListener { handleCommand(command.text.toString()) }
        row.addView(listen, LinearLayout.LayoutParams(0, 54, 1f).apply { rightMargin = 6 })
        row.addView(send, LinearLayout.LayoutParams(0, 54, 1f).apply { leftMargin = 6 })
        content.addView(row)

        section(content, "JARVIS RESPONSE")
        answer = TextView(this).apply {
            text = "Merhaba. Sistemler hazır. Size nasıl yardımcı olabilirim?"
            textSize = 15f
            setTextColor(Color.rgb(220, 238, 248))
            setPadding(16, 18, 16, 18)
            minHeight = 94
            background = panel()
        }
        content.addView(answer)

        section(content, "LOCAL MEMORY")
        memory = EditText(this).apply {
            hint = "Saklamak istediğin not..."
            setHintTextColor(Color.rgb(100, 130, 150))
            setTextColor(Color.WHITE)
            setPadding(16, 12, 16, 12)
            background = panel()
            setText(prefs.getString("note", ""))
        }
        content.addView(memory, marginParams(-1, -2, 0, 0, 0, 10))
        val save = makeButton("NOTU KAYDET")
        save.setOnClickListener {
            prefs.edit().putString("note", memory.text.toString()).apply()
            respond("Notunuz bu telefona kaydedildi.")
        }
        content.addView(save)
        val footer = TextView(this).apply {
            text = "OFFLINE CORE  •  VOICE SERVICES REQUIRE DEVICE SUPPORT"
            textSize = 9f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(90, 130, 155))
            setPadding(0, 24, 0, 8)
        }
        content.addView(footer)
        setContentView(root)
    }

    private fun panel() = GradientDrawable().apply {
        setColor(Color.argb(150, 12, 30, 48))
        setStroke(1, Color.rgb(28, 115, 145))
        cornerRadius = 16f
    }

    private fun marginParams(w: Int, h: Int, l: Int, t: Int, r: Int, b: Int) =
        LinearLayout.LayoutParams(w, h).apply { setMargins(l, t, r, b) }

    private fun section(parent: LinearLayout, title: String) {
        parent.addView(TextView(this).apply {
            text = title
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(70, 205, 240))
            setPadding(2, 22, 0, 9)
            letterSpacing = 0.12f
        })
    }

    private fun makeButton(label: String) = Button(this).apply {
        text = label
        textSize = 12f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.rgb(3, 16, 28))
        background = GradientDrawable().apply {
            setColor(Color.rgb(65, 210, 240))
            cornerRadius = 14f
        }
        isAllCaps = false
    }

    private fun listenNow() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "JARVIS sizi dinliyor...")
            }
            startActivityForResult(intent, 41)
        } catch (_: Exception) {
            respond("Bu cihazda kullanılabilir bir ses tanıma hizmeti bulunamadı.")
        }
    }

    @Deprecated("Deprecated by Android, retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 41 && resultCode == RESULT_OK) {
            val words = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = words?.firstOrNull().orEmpty()
            command.setText(spoken)
            handleCommand(spoken)
        }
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
                val time = java.text.SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(java.util.Date())
                respond("Şu an saat $time.")
            }
            text.contains("nasılsın") -> respond("Tüm sistemler normal. Teşekkür ederim.")
            else -> respond("Komut alındı. Çevrim içi yapay zekâ bağlantısı sonraki geliştirme aşamasında eklenecek.")
        }
    }

    private fun respond(message: String) {
        answer.text = message
        status.text = "SYSTEM ONLINE  /  RESPONSE READY"
        if (ttsReady) tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply")
    }

    override fun onInit(result: Int) {
        ttsReady = result == TextToSpeech.SUCCESS
        if (ttsReady) tts.language = Locale("tr", "TR")
    }

    override fun onDestroy() {
        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        super.onDestroy()
    }
}
