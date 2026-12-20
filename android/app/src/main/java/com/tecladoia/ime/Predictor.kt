package com.tecladoia.ime

import android.content.Context

/**
 * Predicción local instantánea: palabras por frecuencia (es/en) con búsqueda
 * binaria de prefijos. Se carga perezosamente desde assets y se cachea por idioma.
 */
class Predictor(private val ctx: Context) {

    data class Entry(val word: String, val freq: Int)

    private var language = "es"
    private var byWord: List<Entry> = emptyList()
    private var top: List<String> = emptyList()
    private val cache = HashMap<String, Pair<List<Entry>, List<String>>>()

    fun setLanguage(lang: String) {
        if (lang != language || byWord.isEmpty()) {
            language = lang
            ensureLoaded()
        }
    }

    private fun ensureLoaded() {
        cache[language]?.let {
            byWord = it.first
            top = it.second
            return
        }
        val entries = ctx.assets.open("$language.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.mapNotNull { line ->
                val i = line.lastIndexOf(' ')
                if (i <= 0) return@mapNotNull null
                val freq = line.substring(i + 1).toIntOrNull() ?: 0
                Entry(line.substring(0, i).lowercase(), freq)
            }
        }.toList().sortedBy { it.word }
        val topList = entries.sortedByDescending { it.freq }.take(30).map { it.word }
        cache[language] = entries to topList
        byWord = entries
        top = topList
    }

    /** Completion de un prefijo (mínimo 2 caracteres), ordenadas por frecuencia. */
    fun completions(prefix: String, limit: Int = 3): List<String> {
        ensureLoaded()
        if (prefix.length < 2) return emptyList()
        val p = prefix.lowercase()
        var lo = 0
        var hi = byWord.size
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (byWord[mid].word < p) lo = mid + 1 else hi = mid
        }
        val out = ArrayList<Entry>(64)
        var i = lo
        while (i < byWord.size && out.size < 600) {
            val w = byWord[i].word
            if (!w.startsWith(p)) break
            out.add(byWord[i])
            i++
        }
        out.sortByDescending { it.freq }
        return out.take(limit).map { it.word }
    }

    /** Palabras más frecuentes (cuando no hay prefijo que completar). */
    fun topWords(limit: Int = 3): List<String> {
        ensureLoaded()
        return top.take(limit)
    }
}
