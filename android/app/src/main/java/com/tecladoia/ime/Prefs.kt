package com.tecladoia.ime

import android.content.Context

/** Ajustes compartidos con la app (mismos defaults que la versión iOS). */
class Prefs(context: Context) {
    private val d = context.getSharedPreferences("tecladoia", Context.MODE_PRIVATE)

    var baseUrl: String
        get() = d.getString("baseUrl", DEF_URL)!!
        set(v) = d.edit().putString("baseUrl", v).apply()

    var apiKey: String
        get() = d.getString("apiKey", DEF_KEY)!!
        set(v) = d.edit().putString("apiKey", v).apply()

    var model: String
        get() = d.getString("model", DEF_MODEL)!!
        set(v) = d.edit().putString("model", v).apply()

    var language: String
        get() = d.getString("language", "es")!!
        set(v) = d.edit().putString("language", v).apply()

    companion object {
        const val DEF_URL = "http://100.82.37.45:10100/inference/v1"
        const val DEF_KEY = "mag-vBVIqB-TKQjRAGBC1Yd5PypRh4SqxhO5"
        const val DEF_MODEL =
            "hf:OS-Software/Qwen4-35B-A3B-Uncensored-Heretic-v3-GGUF/Qwen4-35B-A3B-Uncensored-Heretic-v3-UD-IQ4_XS-00001-of-00002.gguf"
    }
}
