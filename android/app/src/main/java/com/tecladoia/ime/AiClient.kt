package com.tecladoia.ime

import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/** Cliente mínimo para la API OpenAI-compatible de Magnitude (misma lógica que iOS). */
object AiClient {

    fun predictNextWord(prefs: Prefs, context: String): String {
        val system = "Eres el motor de autocompletado de un teclado móvil. Con el texto parcial que te doy, " +
            "responde SOLO con la siguiente palabra más probable: una sola palabra, en el mismo idioma del texto, " +
            "sin puntuación, sin comillas y sin explicación."
        val raw = chat(prefs, system, context, 12, 0.2)
        val firstWord = raw.trim().lineSequence().firstOrNull()?.trim().orEmpty()
            .trim(' ', '.', ',', '!', '?', '¿', '¡', '«', '»', '"', '\'', '·', ':', ';')
        return firstWord.take(24)
    }

    fun correct(prefs: Prefs, text: String): String {
        val system = "Corrige la ortografía, la gramática y la puntuación del texto que recibes, manteniendo su " +
            "idioma, tono y significado. Responde SOLO con el texto corregido, sin comillas ni explicaciones."
        return chat(prefs, system, text, 1024, 0.3).trim()
    }

    /** Devuelve cuántos modelos reporta el servidor. Lanza excepción si falla. */
    fun connectionTest(prefs: Prefs): Int {
        val url = URL("${prefs.baseUrl.trimEnd('/')}/models")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 30000
            setRequestProperty("Authorization", "Bearer ${prefs.apiKey}")
        }
        val code = conn.responseCode
        val body = readBody(conn, code)
        if (code !in 200..299) throw RuntimeException("HTTP $code: ${body.take(160)}")
        return JSONObject(body).getJSONArray("data").length()
    }

    private fun chat(prefs: Prefs, system: String, user: String, maxTokens: Int, temperature: Double): String {
        val url = URL("${prefs.baseUrl.trimEnd('/')}/chat/completions")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 120000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer ${prefs.apiKey}")
        }
        val body = JSONObject()
            .put("model", prefs.model)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", system))
                    .put(JSONObject().put("role", "user").put("content", user))
            )
            .put("max_tokens", maxTokens)
            .put("temperature", temperature)
            .put("stream", false)
            .put("reasoning_effort", "none")
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }

        val code = conn.responseCode
        val text = readBody(conn, code)
        if (code !in 200..299) throw RuntimeException("HTTP $code: ${text.take(160)}")
        return JSONObject(text)
            .getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
    }

    private fun readBody(conn: HttpURLConnection, code: Int): String {
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }
}
