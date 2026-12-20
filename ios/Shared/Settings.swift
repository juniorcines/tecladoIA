import Foundation

/// Configuración compartida entre la app contenedora y la Keyboard Extension
/// vía App Group.
final class Settings {
    static let shared = Settings()

    private let defaults = UserDefaults(suiteName: "group.com.tecladoia") ?? .standard

    static let defaultBaseURL = "http://100.82.37.45:10100/inference/v1"
    static let defaultAPIKey = "mag-vBVIqB-TKQjRAGBC1Yd5PypRh4SqxhO5"
    static let defaultModel = "hf:OS-Software/Qwen4-35B-A3B-Uncensored-Heretic-v3-GGUF/Qwen4-35B-A3B-Uncensored-Heretic-v3-UD-IQ4_XS-00001-of-00002.gguf"

    var baseURL: String {
        get { defaults.string(forKey: "baseURL") ?? Self.defaultBaseURL }
        set { defaults.set(newValue, forKey: "baseURL") }
    }

    var apiKey: String {
        get { defaults.string(forKey: "apiKey") ?? Self.defaultAPIKey }
        set { defaults.set(newValue, forKey: "apiKey") }
    }

    var model: String {
        get { defaults.string(forKey: "model") ?? Self.defaultModel }
        set { defaults.set(newValue, forKey: "model") }
    }

    var language: String {
        get { defaults.string(forKey: "language") ?? "es" }
        set { defaults.set(newValue, forKey: "language") }
    }
}
