package com.fatih.jarvis

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object JarvisBrain {
    private val main = Handler(Looper.getMainLooper())

    fun hasApiKey(context: Context): Boolean = !SecureKeyStore.load(context).isNullOrBlank()

    fun ask(context: Context, prompt: String, callback: (String, Boolean) -> Unit) {
        val app = context.applicationContext
        val key = SecureKeyStore.load(app)
        if (key.isNullOrBlank() || !hasInternet(app)) {
            main.post { callback(offlineReply(app, prompt), false) }
            return
        }
        Thread {
            var connection: HttpURLConnection? = null
            try {
                val prefs = app.getSharedPreferences("jarvis_ai_settings", Context.MODE_PRIVATE)
                val model = prefs.getString("model", "gpt-5.5") ?: "gpt-5.5"
                val history = app.getSharedPreferences("jarvis_chat", Context.MODE_PRIVATE)
                    .getString("history", "[]") ?: "[]"
                val input = JSONArray()
                val old = try { JSONArray(history) } catch (_: Exception) { JSONArray() }
                val first = (old.length() - 10).coerceAtLeast(0)
                for (i in first until old.length()) input.put(old.getJSONObject(i))
                input.put(JSONObject().put("role", "user").put("content", prompt))

                val payload = JSONObject()
                    .put("model", model)
                    .put("instructions", "Sen J.A.R.V.I.S adlı ciddi, sakin, profesyonel ve yardımsever bir Türkçe kişisel asistansın. Kısa ve açık cevap ver. Yapmadığın işlemi yaptığını söyleme.")
                    .put("input", input)
                connection = (URL("https://api.openai.com/v1/responses").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 45000
                    doOutput = true
                    setRequestProperty("Authorization", "Bearer $key")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                if (code !in 200..299) {
                    val message = try { JSONObject(body).getJSONObject("error").optString("message") } catch (_: Exception) { "HTTP $code" }
                    throw IllegalStateException(message.ifBlank { "HTTP $code" })
                }
                val root = JSONObject(body)
                var answer = root.optString("output_text")
                if (answer.isBlank()) {
                    val output = root.optJSONArray("output") ?: JSONArray()
                    val pieces = mutableListOf<String>()
                    for (i in 0 until output.length()) {
                        val item = output.optJSONObject(i) ?: continue
                        val content = item.optJSONArray("content") ?: continue
                        for (j in 0 until content.length()) {
                            val part = content.optJSONObject(j) ?: continue
                            if (part.optString("type") == "output_text") pieces.add(part.optString("text"))
                        }
                    }
                    answer = pieces.joinToString("\n").trim()
                }
                if (answer.isBlank()) answer = "Yanıt alınamadı. Tekrar deneyebilir misiniz?"
                saveTurn(app, prompt, answer)
                main.post { callback(answer, true) }
            } catch (e: Exception) {
                val fallback = offlineReply(app, prompt) + "\n\nÇevrimiçi beyin bağlantısı kurulamadı: " +
                    (e.message ?: "bağlantı hatası")
                main.post { callback(fallback, false) }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

    private fun saveTurn(context: Context, prompt: String, answer: String) {
        val prefs = context.getSharedPreferences("jarvis_chat", Context.MODE_PRIVATE)
        val history = try { JSONArray(prefs.getString("history", "[]")) } catch (_: Exception) { JSONArray() }
        history.put(JSONObject().put("role", "user").put("content", prompt))
        history.put(JSONObject().put("role", "assistant").put("content", answer))
        val trimmed = JSONArray()
        val start = (history.length() - 12).coerceAtLeast(0)
        for (i in start until history.length()) trimmed.put(history.getJSONObject(i))
        prefs.edit().putString("history", trimmed.toString()).apply()
    }

    fun offlineReply(context: Context, raw: String): String {
        val text = raw.lowercase(Locale("tr", "TR"))
        val prefs = context.getSharedPreferences("jarvis_memory", Context.MODE_PRIVATE)
        return when {
            text.contains("saat") ->
                "Şu an saat " + SimpleDateFormat("HH:mm", Locale("tr", "TR")).format(Date()) + "."
            text.contains("tarih") ->
                "Bugünün tarihi " + SimpleDateFormat("d MMMM yyyy", Locale("tr", "TR")).format(Date()) + "."
            text.contains("notum") || text.contains("hafızam") ->
                "Kayıtlı notunuz: " + (prefs.getString("note", null) ?: "Henüz kayıtlı not yok.")
            text.contains("merhaba") || text.contains("selam") -> "Merhaba. Sistemler çalışır durumda."
            text.contains("nasılsın") -> "Tüm sistemler normal. Teşekkür ederim."
            else -> "Çevrimdışı moddayım. Saat, tarih ve kayıtlı notlar gibi temel komutlarda yardımcı olabilirim. Daha kapsamlı sohbet için çevrimiçi beyin gerekir."
        }
    }

    private fun hasInternet(context: Context): Boolean {
        return try {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = manager.activeNetwork ?: return false
            val caps = manager.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) { false }
    }
}
