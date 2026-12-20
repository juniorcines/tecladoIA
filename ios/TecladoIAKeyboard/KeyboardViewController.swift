import UIKit

final class KeyboardViewController: UIInputViewController {
    private var ui: KeyboardUI!
    private var buffer = ""
    private var shiftState: KeyboardUI.ShiftState = .off
    private var undoOriginal: String?
    private var undoApplied: String?
    private var predictionTask: Task<Void, Never>?
    private var correctionInFlight = false

    override func loadView() {
        ui = KeyboardUI(frame: UIScreen.main.bounds)
        ui.onKey = handleKey
        ui.onCandidate = handleCandidate
        ui.onAI = startCorrection
        ui.onUndo = handleUndo
        view = ui

        Predictor.shared.setLanguage(Settings.shared.language)
        ui.updateLang(Settings.shared.language)
        ui.showCandidates(Predictor.shared.topWords())
    }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        resyncBuffer()
    }

    override func textDidBeginEditing(_ notification: Notification) {
        super.textDidBeginEditing(notification)
        resyncBuffer()
    }

    override func viewWillLayoutSubviews() {
        super.viewWillLayoutSubviews()
        let h = KeyboardUI.preferredHeight(for: view.bounds.width)
        if abs(view.frame.height - h) > 0.5 {
            view.frame.size.height = h
        }
    }

    /// Vuelve a sincronizar el buffer con el texto del campo si el cursor se
    /// movió o el texto cambios desde otra fuente.
    private func resyncBuffer() {
        let ctx = textDocumentProxy.documentContextBeforeInput ?? ""
        if buffer.isEmpty || !ctx.hasSuffix(buffer) {
            buffer = ctx
        }
    }

    // MARK: - Teclas

    private func handleKey(_ spec: KeySpec) {
        switch spec {
        case .letter(let ch):
            var out = ch
            switch shiftState {
            case .once:
                out = ch.uppercased()
                shiftState = .off
                ui.updateShift(.off)
            case .lock:
                out = ch.uppercased()
            case .off:
                break
            }
            typeText(out)
        case .symbol(let s):
            typeText(s)
        case .backspace:
            if !buffer.isEmpty { buffer.removeLast() }
            textDocumentProxy.deleteBackward()
            afterEdit()
        case .space:
            typeText(" ")
        case .ret:
            typeText("\n")
        case .shift:
            switch shiftState {
            case .off: shiftState = .once
            case .once: shiftState = .lock
            case .lock: shiftState = .off
            }
            ui.updateShift(shiftState)
        case .mode123:
            ui.mode = .numbers
        case .modeABC:
            ui.mode = .abc
        case .globe:
            toggleLanguage()
        case .ai:
            startCorrection()
        }
    }

    private func typeText(_ s: String) {
        textDocumentProxy.insertText(s)
        buffer += s
        afterEdit()
    }

    private func afterEdit() {
        updateLocalCandidates()
        schedulePrediction()
    }

    private func toggleLanguage() {
        let newLang = Settings.shared.language == "es" ? "en" : "es"
        Settings.shared.language = newLang
        Predictor.shared.setLanguage(newLang)
        ui.updateLang(newLang)
        ui.showCandidates(Predictor.shared.topWords())
        schedulePrediction()
    }

    // MARK: - Predicción

    /// Palabra actual: segmento final después del último espacio o salto de línea.
    private func currentWord() -> String {
        var word = ""
        for ch in buffer.reversed() {
            if ch == " " || ch == "\n" { break }
            word.insert(ch, at: word.startIndex)
        }
        return word
    }

    private func updateLocalCandidates() {
        let w = currentWord()
        if w.count >= 2 {
            let comps = Predictor.shared.completions(for: w)
            if !comps.isEmpty {
                ui.showCandidates(comps)
                return
            }
        }
        ui.showCandidates(Predictor.shared.topWords())
    }

    /// Predicción por IA con debounce: tras ~550 ms de pausa, pregunta al
    /// modelo la siguiente palabra y la antepone a las candidatas locales.
    private func schedulePrediction() {
        predictionTask?.cancel()
        predictionTask = Task { @MainActor in
            try? await Task.sleep(nanoseconds: 550_000_000)
            if Task.isCancelled { return }
            let tail = String(buffer.suffix(80))
            guard !tail.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
            do {
                let word = try await AIClient.predictNextWord(tail)
                if Task.isCancelled || word.isEmpty { return }
                var list = [word]
                let local = currentWord().count >= 2
                    ? Predictor.shared.completions(for: currentWord())
                    : Predictor.shared.topWords()
                for c in local {
                    if list.count >= 3 { break }
                    if !list.contains(c) { list.append(c) }
                }
                ui.showCandidates(list)
            } catch {
                // Silencioso: las candidatas locales siguen visibles.
            }
        }
    }

    private func handleCandidate(_ word: String) {
        let w = currentWord()
        let keep = w.count >= 2 ? w.count : 0
        for _ in 0..<keep {
            textDocumentProxy.deleteBackward()
            if !buffer.isEmpty { buffer.removeLast() }
        }
        typeText(word + " ")
    }

    // MARK: - Corrección con IA

    /// Texto a corregir: el buffer si contiene al menos lo que hay antes del
    /// cursor; si el campo tiene más texto previo, se usa ese.
    private func correctionSource() -> String {
        let ctx = textDocumentProxy.documentContextBeforeInput ?? ""
        if !buffer.isEmpty && buffer.count >= ctx.count { return buffer }
        return ctx.isEmpty ? buffer : ctx
    }

    private func startCorrection() {
        guard !correctionInFlight else { return }
        let text = correctionSource()
        guard !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            ui.flash("Escribe algo primero")
            return
        }
        correctionInFlight = true
        ui.setBusy(true)
        Task { @MainActor in
            defer {
                correctionInFlight = false
                ui.setBusy(false)
            }
            do {
                let corrected = try await AIClient.correct(text)
                if corrected == text {
                    ui.flash("Sin cambios")
                    return
                }
                applyCorrection(original: text, corrected: corrected)
            } catch {
                ui.flash("Error: \(error.localizedDescription.prefix(80))")
            }
        }
    }

    private func applyCorrection(original: String, corrected: String) {
        let n = original.count
        for _ in 0..<n { textDocumentProxy.deleteBackward() }
        textDocumentProxy.insertText(corrected)
        buffer = corrected
        undoOriginal = original
        undoApplied = corrected
        ui.showUndo()
    }

    private func handleUndo() {
        guard let original = undoOriginal, let applied = undoApplied else { return }
        for _ in 0..<applied.count { textDocumentProxy.deleteBackward() }
        textDocumentProxy.insertText(original)
        buffer = original
        undoOriginal = nil
        undoApplied = nil
        ui.hideUndo()
        updateLocalCandidates()
    }
}
