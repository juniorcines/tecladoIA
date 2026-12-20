import Foundation

/// Predicción local instantánea: lista de palabras por frecuencia (es/en)
/// con búsqueda binaria de prefijos. Se carga perezosamente por idioma.
final class Predictor {
    struct Entry {
        let word: String
        let freq: Int
    }

    static let shared = Predictor()

    private var cache: [String: (byWord: [Entry], top: [String])] = [:]
    private var language: String = "es"

    func setLanguage(_ lang: String) {
        language = lang
        ensureLoaded()
    }

    private func dictURL(_ lang: String) -> URL? {
        Bundle.main.url(forResource: lang, withExtension: "txt", subdirectory: "dicts")
    }

    private func ensureLoaded() {
        guard cache[language] == nil else { return }
        guard let url = dictURL(language),
              let text = try? String(contentsOf: url, encoding: .utf8) else { return }

        var entries: [Entry] = []
        entries.reserveCapacity(20000)
        for line in text.split(separator: "\n") {
            guard let spaceIdx = line.lastIndex(of: " ") else { continue }
            let word = line[line.startIndex..<spaceIdx].lowercased()
            let freq = Int(line[line.index(after: spaceIdx)...]) ?? 0
            entries.append(Entry(word: word, freq: freq))
        }
        entries.sort { $0.word < $1.word }
        let top = entries.sorted { $0.freq > $1.freq }.prefix(30).map { $0.word }
        cache[language] = (entries, Array(top))
    }

    /// Completion de un prefijo, ordenadas por frecuencia.
    func completions(for prefix: String, limit: Int = 3) -> [String] {
        ensureLoaded()
        guard let (entries, _) = cache[language], prefix.count >= 2 else { return [] }
        let p = prefix.lowercased()

        // Binary search: primera palabra >= prefijo
        var lo = 0, hi = entries.count
        while lo < hi {
            let mid = (lo + hi) / 2
            if entries[mid].word < p { lo = mid + 1 } else { hi = mid }
        }

        var found: [Entry] = []
        found.reserveCapacity(64)
        var i = lo
        while i < entries.count && found.count < 600 {
            let entry = entries[i]
            guard entry.word.hasPrefix(p) else { break }
            found.append(entry)
            i += 1
        }
        found.sort { $0.freq > $1.freq }
        return found.prefix(limit).map { $0.word }
    }

    /// Palabras más frecuentes (cuando no hay prefijo que completar).
    func topWords(limit: Int = 3) -> [String] {
        ensureLoaded()
        guard let (_, top) = cache[language] else { return [] }
        return Array(top.prefix(limit))
    }
}
