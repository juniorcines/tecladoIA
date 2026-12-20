import UIKit

enum KeySpec: Equatable {
    case letter(String)   // se aplica mayúscula según shift/caps
    case symbol(String)   // se inserta literal
    case shift
    case backspace
    case space
    case ret
    case mode123
    case modeABC
    case globe
    case ai
}

final class KeyboardKey: UIButton {
    let spec: KeySpec

    init(_ spec: KeySpec) {
        self.spec = spec
        super.init(frame: .zero)
        switch spec {
        case .letter(let s): setTitle(s, for: .normal)
        case .symbol(let s): setTitle(s, for: .normal)
        case .shift: setTitle("⇧", for: .normal)
        case .backspace: setTitle("⌫", for: .normal)
        case .space: setTitle("ES", for: .normal)
        case .ret: setTitle("⏎", for: .normal)
        case .mode123: setTitle("123", for: .normal)
        case .modeABC: setTitle("ABC", for: .normal)
        case .globe: setTitle("🌐", for: .normal)
        case .ai: setTitle("✨", for: .normal)
        }
        titleLabel?.font = .systemFont(ofSize: 22, weight: .medium)
        titleLabel?.textColor = .white
        backgroundColor = UIColor(red: 0.17, green: 0.17, blue: 0.18, alpha: 1)
        layer.cornerRadius = 6
        clipsToBounds = true
        isAdjustsFontSizeToFitWidth = true
        minimumScaleFactor = 0.6
    }

    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }
}

/// UI del teclado: barra de candidatos + filas de teclas (QWERTY o números).
final class KeyboardUI: UIView {
    enum Mode { case abc, numbers }
    enum ShiftState { case off, once, lock }

    var onKey: ((KeySpec) -> Void)?
    var onCandidate: ((String) -> Void)?
    var onAI: (() -> Void)?
    var onUndo: (() -> Void)?

    private(set) var mode: Mode = .abc {
        didSet { if mode != oldValue { rebuildKeys() } }
    }
    private(set) var currentCandidates: [String] = []

    private let candidateBar = UIView()
    private var candidateButtons: [UIButton] = []
    private let aiButton = KeyboardKey(.ai)
    private let undoButton = UIButton(type: .system)
    private let activity = UIActivityIndicatorView(style: .medium)
    private let statusLabel = UILabel()
    private let statusOverlay = UIStackView()

    private let keysContainer = UIView()
    private var keyRows: [[(spec: KeySpec, weight: CGFloat)]] = []
    private var keyButtons: [[KeyboardKey]] = []
    private var shiftButton: KeyboardKey?
    private var spaceButton: KeyboardKey?

    private var undoHideTask: Task<Void, Never>?
    private var statusHideTask: Task<Void, Never>?

    private static let barHeight: CGFloat = 42

    static func preferredHeight(for width: CGFloat) -> CGFloat {
        let rowH = min(58, max(46, width * 0.125))
        return Self.barHeight + 4 + rowH * 4 + 6
    }

    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = UIColor(red: 0.11, green: 0.11, blue: 0.12, alpha: 1)
        setupCandidateBar()
        keysContainer.backgroundColor = .clear
        addSubview(keysContainer)
        rebuildKeys()
    }

    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    // MARK: - Setup

    private func setupCandidateBar() {
        addSubview(candidateBar)

        for _ in 0..<3 {
            let b = UIButton(type: .system)
            b.titleLabel?.font = .systemFont(ofSize: 17, weight: .medium)
            b.setTitleColor(.white, for: .normal)
            b.backgroundColor = UIColor(white: 0.16, alpha: 1)
            b.layer.cornerRadius = 6
            b.addTarget(self, action: #selector(candidateTapped(_:)), for: .touchUpInside)
            candidateBar.addSubview(b)
            candidateButtons.append(b)
        }

        aiButton.addTarget(self, action: #selector(aiTapped), for: .touchUpInside)
        candidateBar.addSubview(aiButton)

        undoButton.setTitle("↩︎  Deshacer", for: .normal)
        undoButton.titleLabel?.font = .systemFont(ofSize: 16, weight: .semibold)
        undoButton.setTitleColor(.white, for: .normal)
        undoButton.backgroundColor = .systemBlue
        undoButton.layer.cornerRadius = 8
        undoButton.isHidden = true
        undoButton.addTarget(self, action: #selector(undoTapped), for: .touchUpInside)
        candidateBar.addSubview(undoButton)

        activity.hidesWhenStopped = true
        statusLabel.font = .systemFont(ofSize: 15, weight: .medium)
        statusLabel.textColor = .white
        statusLabel.isHidden = true
        statusOverlay.axis = .horizontal
        statusOverlay.spacing = 8
        statusOverlay.alignment = .center
        statusOverlay.addArrangedSubview(activity)
        statusOverlay.addArrangedSubview(statusLabel)
        statusOverlay.isHidden = true
        candidateBar.addSubview(statusOverlay)
    }

    private static func letters(_ s: String) -> [(spec: KeySpec, weight: CGFloat)] {
        s.map { (spec: .letter(String($0)), weight: 1.0) }
    }

    private static func symbols(_ s: String) -> [(spec: KeySpec, weight: CGFloat)] {
        s.map { (spec: .symbol(String($0)), weight: 1.0) }
    }

    private func rebuildKeys() {
        for row in keyButtons { for b in row { b.removeFromSuperview() } }
        keyButtons = []

        switch mode {
        case .abc:
            keyRows = [
                Self.letters("qwertyuiop"),
                [(spec: .shift, weight: 1.4)] + Self.letters("asdfghjkl") + [(spec: .backspace, weight: 1.4)],
                Self.letters("zxcvbnm") + Self.symbols(",.?'" ),
                [(spec: .mode123, weight: 1.3), (.globe, 1.1), (.space, 4.6), (.ai, 1.1), (.ret, 1.3)],
            ]
        case .numbers:
            keyRows = [
                Self.symbols("1234567890"),
                Self.symbols("-/:;()$&@\""),
                Self.symbols("#%*+=_\\|~`"),
                [(spec: .modeABC, weight: 1.3), (.globe, 1.1), (.space, 4.6), (.ai, 1.1), (.ret, 1.3)],
            ]
        }

        keyButtons = keyRows.map { row in
            row.map { item in
                let b = KeyboardKey(item.spec)
                b.addTarget(self, action: #selector(keyTapped(_:)), for: .touchUpInside)
                keysContainer.addSubview(b)
                return b
            }
        }

        let flat = keyButtons.flatMap { $0 }
        shiftButton = flat.first { $0.spec == .shift }
        spaceButton = flat.first { $0.spec == .space }
        setNeedsLayout()
    }

    // MARK: - Layout

    override func layoutSubviews() {
        super.layoutSubviews()
        let w = bounds.width
        let barH = Self.barHeight

        candidateBar.frame = CGRect(x: 0, y: 0, width: w, height: barH)

        let aiW: CGFloat = 54
        let gap: CGFloat = 3
        let btnW = (w - aiW - 4 * 2 - gap * 3) / 3
        for (i, b) in candidateButtons.enumerated() {
            b.frame = CGRect(x: 4 + CGFloat(i) * (btnW + gap), y: 4, width: btnW, height: barH - 8)
        }
        aiButton.frame = CGRect(x: w - aiW - 4, y: 4, width: aiW, height: barH - 8)
        undoButton.frame = candidateBar.bounds.insetBy(dx: 4, dy: 4)
        statusOverlay.sizeToFit()
        statusOverlay.center = CGPoint(x: w / 2, y: barH / 2)

        let rowsTop = barH + 4
        keysContainer.frame = CGRect(x: 0, y: rowsTop, width: w, height: bounds.height - rowsTop - 6)

        let rowH = keysContainer.bounds.height / CGFloat(max(keyRows.count, 1))
        let sidePad: CGFloat = 4
        let keyGap: CGFloat = 5
        for (r, row) in keyRows.enumerated() {
            let totalWeight = row.reduce(CGFloat(0)) { $0 + $1.weight }
            let availW = w - sidePad * 2 - keyGap * CGFloat(max(row.count - 1, 0))
            var x = sidePad
            let y = CGFloat(r) * rowH
            for (c, item) in row.enumerated() {
                let kw = availW * item.weight / totalWeight
                keyButtons[r][c].frame = CGRect(x: x, y: y + 2, width: kw, height: rowH - 6)
                x += kw + keyGap
            }
        }
    }

    // MARK: - API para el controlador

    func showCandidates(_ words: [String]) {
        currentCandidates = words
        undoHideTask?.cancel()
        undoButton.isHidden = true
        for (i, b) in candidateButtons.enumerated() {
            let word = i < words.count ? words[i] : nil
            b.setTitle(word ?? "", for: .normal)
            b.isHidden = word == nil
        }
    }

    func showUndo() {
        candidateButtons.forEach { $0.isHidden = true }
        statusOverlay.isHidden = true
        activity.stopAnimating()
        undoButton.isHidden = false
        undoHideTask?.cancel()
        undoHideTask = Task { @MainActor [weak self] in
            try? await Task.sleep(nanoseconds: 8_000_000_000)
            if Task.isCancelled { return }
            self?.hideUndo()
        }
    }

    func hideUndo() {
        undoHideTask?.cancel()
        undoButton.isHidden = true
        for (i, b) in candidateButtons.enumerated() {
            b.isHidden = i >= currentCandidates.count
        }
    }

    func setBusy(_ busy: Bool) {
        if busy {
            statusLabel.text = "Corrigiendo…"
            statusOverlay.isHidden = false
            activity.startAnimating()
        } else {
            activity.stopAnimating()
            statusOverlay.isHidden = true
        }
    }

    func flash(_ message: String) {
        statusHideTask?.cancel()
        activity.stopAnimating()
        statusLabel.text = message
        statusOverlay.isHidden = message.isEmpty
        guard !message.isEmpty else { return }
        statusHideTask = Task { @MainActor [weak self] in
            try? await Task.sleep(nanoseconds: 1_800_000_000)
            if Task.isCancelled { return }
            self?.statusOverlay.isHidden = true
        }
    }

    func updateShift(_ state: ShiftState) {
        guard let b = shiftButton else { return }
        let active = state != .off
        b.backgroundColor = active ? .systemBlue : UIColor(red: 0.17, green: 0.17, blue: 0.18, alpha: 1)
        b.setTitle(state == .lock ? "⇪" : "⇧", for: .normal)
    }

    func updateLang(_ lang: String) {
        spaceButton?.setTitle(lang.uppercased(), for: .normal)
    }

    // MARK: - Acciones

    @objc private func keyTapped(_ sender: KeyboardKey) {
        onKey?(sender.spec)
    }

    @objc private func candidateTapped(_ sender: UIButton) {
        guard let idx = candidateButtons.firstIndex(of: sender),
              idx < currentCandidates.count else { return }
        onCandidate?(currentCandidates[idx])
    }

    @objc private func aiTapped() {
        onAI?()
    }

    @objc private func undoTapped() {
        onUndo?()
    }
}
