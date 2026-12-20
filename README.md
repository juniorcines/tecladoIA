# TecladoIA — teclado con IA para iPhone y Android

Beta de teclado estilo SwiftKey con dos funciones principales:

1. **Predicción de palabras (híbrida):** sugerencias locales instantáneas desde un diccionario de frecuencia (es/en, 20 000 palabras cada uno) + sugerencia de la siguiente palabra con IA (Magnitude / Qwen4 35B A3B) al hacer ~550 ms de pausa.
2. **Corrección con IA:** tecla ✨ → la IA corrige ortografía, gramática y puntuación de todo el texto escrito, lo reemplaza en el campo, y muestra un botón **Deshacer** (8 s) para recuperar el texto original.

La tecla 🌐 cambia entre español e inglés.

## IA por defecto (Magnitude)

| Ajuste | Valor |
|---|---|
| Servidor | `http://100.82.37.45:10100/inference/v1` (Tailscale; también funciona por LAN con la IP local) |
| API key | incluida por defecto (la de `~/.magnitude/config.json`) |
| Modelo | `hf:OS-Software/Qwen4-35B-A3B-Uncensored-Heretic-v3-GGUF/Qwen4-35B-A3B-Uncensored-Heretic-v3-UD-IQ4_XS-00001-of-00002.gguf` |

Todo es editable desde la pantalla de ajustes de la app (URL, key, modelo) y hay un botón **Probar conexión**.

**Requisitos del servidor:** Magnitude corriendo en tu PC con *Acceso de red* activado (ya lo está en tu config). El teléfono debe llegar a esa IP: misma red Tailscale, o LAN si cambias la URL a `http://192.168.50.x:10100/inference/v1`.

## Estructura

```
├── dicts/                  # diccionarios de frecuencia (es.txt, en.txt) — compartidos
├── ios/                    # proyecto Xcode (2 targets)
│   ├── TecladoIA/          #   app contenedora (SwiftUI): ajustes + prueba de conexión
│   ├── TecladoIAKeyboard/  #   Keyboard Extension: QWERTY, candidatos, ✨, deshacer
│   └── Shared/             #   AiClient, Predictor, Settings (compilados en ambos targets)
├── android/                # IME en Kotlin (InputMethodService), cero dependencias
├── TecladoIA-debug.apk     # APK de Android ya compilado
└── builder.json            # config de ios-builder (MobAI)
```

## iOS — build con ios-builder (sin Mac)

1. Instala el CLI: `curl -sSL https://raw.githubusercontent.com/MobAI-App/ios-builder/main/install.sh | bash` (o `brew install mobai-app/tap/ios-builder`).
2. Autentica: `builder auth github`.
3. En este repo: `builder init` (genera `.github/workflows/ios-build.yml`).
4. Firma — dos caminos:
   - **Cuenta de desarrollador pagada:** `builder auth apple` y luego `builder signing setup --distribution development --devices-from-mobai` (registra certificados, dispositivos y perfiles automáticamente).
   - **Cuenta gratuita:** ruta manual con `.p12` + perfil de desarrollo (ver docs de ios-builder, sección *Code signing*), o sideload con SideStore/AltStore re-firmando el IPA. Los perfiles gratuitos expiran en 7 días.
5. Build e instalación OTA (QR en el iPhone, sin cable):
   ```
   builder ios build --profile development --distribute
   ```
   (sin `--distribute` solo descarga el IPA a `./dist/`).

### Activar el teclado en el iPhone

1. Ajustes → General → Teclado → Teclados → **TecladoIA**.
2. Entra en TecladoIA y activa **Permitir acceso completo** — obligatorio: sin eso la extensión de teclado no tiene acceso a la red y la IA no responde.
3. En Mensajes/Safari/etc., toca el icono 🌐 del teclado y elige **TecladoIA**.

## Android — instalar el APK

1. Copia `TecladoIA-debug.apk` al teléfono e instálalo (activa "fuentes desconocidas" si pregunta).
2. Ajustes → Sistema → Idiomas y entrada → **Teclados en pantalla** → activa **TecladoIA**.
3. En cualquier app, mantén pulsado el icono de teclado (esquina inferior derecha) y elige TecladoIA.
4. Abre la app TecladoIA para ajustar servidor/key/modelo y probar la conexión.

Para recompilar tras cambios:
```
cd android && ./gradlew assembleDebug
# APK en app/build/outputs/apk/debug/app-debug.apk
```

## Notas y limitaciones de la beta

- **Deshacer en iOS** es heurístico: borra el texto corregido y re-escribe el original. Funciona si no editaste el campo después de la corrección.
- El texto que corrige la IA es lo que hay **antes del cursor** (lo que la API del teclado permite); en la práctica es todo el mensaje que escribiste.
- La primera petición después de inactividad puede tardar unos segundos mientras Magnitude carga el modelo; las siguientes son rapidísimas (~250 ms predicción, ~2 s corrección).
- La key de Magnitude queda embebida en los binarios (aceptable en beta LAN/Tailscale; cámbiala si expones el repo).
- Sin historial, sin aprendizaje personalizado, sin modos de teclado deslizante: eso vendría después.
