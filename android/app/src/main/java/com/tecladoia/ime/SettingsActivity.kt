package com.tecladoia.ime

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Pantalla de ajustes: servidor Magnitude, API key, modelo y prueba de conexión. */
class SettingsActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var baseUrlInput: EditText
    private lateinit var apiKeyInput: EditText
    private lateinit var modelInput: EditText
    private lateinit var resultText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
            setBackgroundColor(0xFF1C1C1E.toInt())
        }

        fun title(t: String) {
            root.addView(TextView(this).apply {
                text = t
                setTextColor(Color.WHITE)
                textSize = 18f
                setTypeface(typeface, Typeface.BOLD)
            })
        }

        fun field(hint: String, value: String): EditText {
            return EditText(this).apply {
                setHint(hint)
                setText(value)
                textSize = 14f
                setTextColor(Color.WHITE)
                setHintTextColor(0x80FFFFFF.toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 24 }
            }
        }

        title("Servidor Magnitude")

        baseUrlInput = field("URL del servidor", prefs.baseUrl)
        root.addView(baseUrlInput)
        apiKeyInput = field("API key", prefs.apiKey)
        root.addView(apiKeyInput)
        modelInput = field("Modelo", prefs.model)
        root.addView(modelInput)

        root.addView(TextView(this).apply {
            text = "La URL debe ser accesible desde el teléfono (misma red Tailscale o LAN).\nEjemplo: http://100.82.37.45:10100/inference/v1"
            setTextColor(0xAAFFFFFF.toInt())
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 16 }
        })

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 32 }
        }

        buttonRow.addView(Button(this).apply {
            text = "Guardar"
            setOnClickListener {
                prefs.baseUrl = baseUrlInput.text.toString().trim()
                prefs.apiKey = apiKeyInput.text.toString().trim()
                prefs.model = modelInput.text.toString().trim()
                Toast.makeText(this@SettingsActivity, "Guardado", Toast.LENGTH_SHORT).show()
            }
        })

        buttonRow.addView(Button(this).apply {
            text = "Probar conexión"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginStart = 16 }
            setOnClickListener { testConnection() }
        })
        root.addView(buttonRow)

        resultText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 24 }
        }
        root.addView(resultText)

        title("Cómo activar el teclado")
        root.addView(TextView(this).apply {
            text = "1. Ajustes del sistema → Sistema → Idiomas y entrada → Teclados en pantalla.\n" +
                "2. Activa «TecladoIA».\n" +
                "3. En cualquier app, mantén pulsado el icono del teclado (esquina inferior derecha) y elige TecladoIA."
            setTextColor(0xAAFFFFFF.toInt())
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 16 }
        })

        title("Funciones")
        root.addView(TextView(this).apply {
            text = "• Predicción: sugerencias locales al instante + la IA sugiere la siguiente palabra al hacer pausa.\n\n" +
                "• Tecla ✨: la IA corrige ortografía, gramática y puntuación de todo lo escrito y reemplaza el texto. Aparece «Deshacer» para recuperar el original.\n\n" +
                "• Tecla 🌐: cambia entre español e inglés."
            setTextColor(0xAAFFFFFF.toInt())
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 16; bottomMargin = 32 }
        })

        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun testConnection() {
        prefs.baseUrl = baseUrlInput.text.toString().trim()
        prefs.apiKey = apiKeyInput.text.toString().trim()
        prefs.model = modelInput.text.toString().trim()
        resultText.text = "Probando…"
        Thread {
            val result = runCatching { AiClient.connectionTest(prefs) }
            runOnUiThread {
                resultText.text = result.fold(
                    onSuccess = { "✅ Conexión OK: $it modelo(s) disponible(s)" },
                    onFailure = { "❌ ${it.message}" }
                )
            }
        }.start()
    }
}
