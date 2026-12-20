import SwiftUI

struct SettingsView: View {
    @State private var baseURL = Settings.shared.baseURL
    @State private var apiKey = Settings.shared.apiKey
    @State private var model = Settings.shared.model
    @State private var testResult: String?
    @State private var testing = false

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("URL del servidor", text: $baseURL)
                        .textContentType(.URL)
                        .autocorrectionDisabled()
                        .keyboardType(.URL)
                    SecureField("API key", text: $apiKey)
                        .autocorrectionDisabled()
                    TextField("Modelo", text: $model)
                        .autocorrectionDisabled()
                        .font(.caption)
                } header: {
                    Text("Servidor Magnitude")
                } footer: {
                    Text("La URL debe ser accesible desde el iPhone (misma red Tailscale o LAN). Ejemplo: http://100.82.37.45:10100/inference/v1")
                }

                Section {
                    Button {
                        testConnection()
                    } label: {
                        HStack {
                            Text(testing ? "Probando…" : "Probar conexión")
                            Spacer()
                            if testing { ProgressView() }
                        }
                    }
                    .disabled(testing)

                    if let testResult {
                        Text(testResult)
                            .font(.callout)
                    }
                }

                Section("Cómo activar el teclado") {
                    Text("1. Ve a Ajustes → General → Teclado → Teclados → agregar «TecladoIA».\n\n2. Entra en TecladoIA y activa «Permitir acceso completo» (es obligatorio para que la IA pueda responder).\n\n3. En cualquier app (Mensajes, Safari…), toca el icono 🌐 del teclado y elige TecladoIA.")
                }

                Section("Funciones") {
                    Text("• Predicción de palabras: sugerencias locales al instante + la IA sugiere la siguiente palabra al hacer una pausa.\n\n• Tecla ✨: la IA corrige ortografía, gramática y puntuación de todo lo escrito y reemplaza el texto. Aparece un botón «Deshacer» para recuperar el original.\n\n• Tecla 🌐: cambia entre español e inglés.")
                }

                Section("Servidor") {
                    Text("Magnitude debe estar corriendo en tu PC con «Acceso de red» activado. Si la IP de tu PC cambia, actualiza la URL arriba.")
                }
            }
            .navigationTitle("TecladoIA")
            .onChange(of: baseURL) { _, _ in save() }
            .onChange(of: apiKey) { _, _ in save() }
            .onChange(of: model) { _, _ in save() }
        }
    }

    private func save() {
        Settings.shared.baseURL = baseURL.trimmingCharacters(in: .whitespaces)
        Settings.shared.apiKey = apiKey.trimmingCharacters(in: .whitespaces)
        Settings.shared.model = model.trimmingCharacters(in: .whitespaces)
    }

    private func testConnection() {
        save()
        testing = true
        testResult = nil
        Task {
            do {
                let count = try await AIClient.connectionTest()
                testResult = "✅ Conexión OK: \(count) modelo(s) disponible(s)"
            } catch {
                testResult = "❌ \(error.localizedDescription)"
            }
            testing = false
        }
    }
}

#Preview {
    SettingsView()
}
