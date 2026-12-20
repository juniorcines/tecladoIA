import Foundation

enum AIClientError: LocalizedError {
    case badURL(String)
    case http(Int, String)
    case badResponse(String)

    var errorDescription: String? {
        switch self {
        case .badURL(let s): return "URL inválida: \(s)"
        case .http(let code, let body): return "HTTP \(code): \(body.prefix(160))"
        case .badResponse(let s): return "Respuesta inválida: \(s.prefix(160))"
        }
    }
}

/// Cliente mínimo para la API OpenAI-compatible de Magnitude.
enum AIClient {

    // MARK: - Predicción de siguiente palabra

    static func predictNextWord(_ context: String) async throws -> String {
        let system = "Eres el motor de autocompletado de un teclado móvil. Con el texto parcial que te doy, responde SOLO con la siguiente palabra más probable: una sola palabra, en el mismo idioma del texto, sin puntuación, sin comillas y sin explicación."
        let raw = try await chat(system: system, user: context, maxTokens: 12, temperature: 0.2)
        return cleanWord(raw)
    }

    // MARK: - Corrección de texto completo

    static func correct(_ text: String) async throws -> String {
        let system = "Corrige la ortografía, la gramática y la puntuación del texto que recibes, manteniendo su idioma, tono y significado. Responde SOLO con el texto corregido, sin comillas ni explicaciones."
        let raw = try await chat(system: system, user: text, maxTokens: 1024, temperature: 0.3)
        return raw.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    // MARK: - Test de conexión (app contenedora)

    static func connectionTest() async throws -> Int {
        let cfg = Settings.shared
        let base = cfg.baseURL.hasSuffix("/") ? String(cfg.baseURL.dropLast()) : cfg.baseURL
        guard let url = URL(string: base + "/models") else { throw AIClientError.badURL(base) }
        var req = URLRequest(url: url)
        req.setValue("Bearer \(cfg.apiKey)", forHTTPHeaderField: "Authorization")
        req.timeoutInterval = 30
        let (data, resp) = try await session.data(for: req)
        guard let http = resp as? HTTPURLResponse else { throw AIClientError.badResponse("sin respuesta HTTP") }
        guard (200..<300).contains(http.statusCode) else {
            throw AIClientError.http(http.statusCode, String(data: data, encoding: .utf8) ?? "")
        }
        struct Models: Decodable {
            struct Item: Decodable { let id: String }
            let data: [Item]
        }
        let models = try JSONDecoder().decode(Models.self, from: data)
        return models.data.count
    }

    // MARK: - Chat completions

    private static func chat(system: String, user: String, maxTokens: Int, temperature: Double) async throws -> String {
        let cfg = Settings.shared
        let base = cfg.baseURL.hasSuffix("/") ? String(cfg.baseURL.dropLast()) : cfg.baseURL
        guard let url = URL(string: base + "/chat/completions") else { throw AIClientError.badURL(base) }

        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue("Bearer \(cfg.apiKey)", forHTTPHeaderField: "Authorization")
        req.timeoutInterval = 120

        let body: [String: Any] = [
            "model": cfg.model,
            "messages": [
                ["role": "system", "content": system],
                ["role": "user", "content": user],
            ],
            "max_tokens": maxTokens,
            "temperature": temperature,
            "stream": false,
            "reasoning_effort": "none",
        ]
        req.httpBody = try JSONSerialization.data(withJSONObject: body)

        let (data, resp) = try await session.data(for: req)
        guard let http = resp as? HTTPURLResponse else { throw AIClientError.badResponse("sin respuesta HTTP") }
        guard (200..<300).contains(http.statusCode) else {
            throw AIClientError.http(http.statusCode, String(data: data, encoding: .utf8) ?? "")
        }

        struct Chat: Decodable {
            struct Choice: Decodable {
                struct Message: Decodable { let content: String }
                let message: Message
            }
            let choices: [Choice]
        }
        guard let chat = try? JSONDecoder().decode(Chat.self, from: data),
              let content = chat.choices.first?.message.content else {
            throw AIClientError.badResponse(String(data: data, encoding: .utf8) ?? "")
        }
        return content
    }

    /// Devuelve la primera palabra limpia de la respuesta.
    private static func cleanWord(_ raw: String) -> String {
        let firstToken = raw
            .split(whereSeparator: { $0.isWhitespace || $0 == "\n" })
            .first
            .map(String.init) ?? raw
        let trimmed = firstToken.trimmingCharacters(in: CharacterSet.alphanumerics.inverted)
        return String(trimmed.prefix(24))
    }

    private static let session: URLSession = {
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 120
        config.timeoutIntervalForResource = 180
        return URLSession(configuration: config)
    }()
}
