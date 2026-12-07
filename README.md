# MandarinChat

Aplicación Android para aprender chino mandarín, con chat asistido por IA, vocabulario HSK, práctica de frases, lectura de EPUB y síntesis de voz (TTS) en varios motores.

> Proyecto personal con fines educativos. Las credenciales de terceros **no** se incluyen en el repositorio.

## Características

- **Chat con IA (DeepSeek)**: conversación en chino/español, separación por frases y explicaciones gramaticales bajo demanda.
- **Vocabulario HSK 1–6**: 5.000 palabras con pinyin y traducción al español, cargadas desde `assets/hsk/`.
- **Sesiones de práctica temporizadas**:
  - Modo **Repaso** y modo **Palabras nuevas**.
  - Tiempo por palabra, número de palabras de repaso y número de palabras nuevas configurables.
  - Las palabras nuevas se repiten para completar el tamaño de la sesión de repaso.
  - Frases de ejemplo y explicaciones generadas por IA, con precarga y reproducción sincronizada.
- **Práctica de frases** con generación de nuevas oraciones.
- **Lector de EPUB** con traducción y explicaciones.
- **TTS con múltiples motores**:
  - Tencent Cloud TTS (alta calidad, requiere credenciales).
  - ONNX Runtime (offline, requiere modelo).
  - TensorFlow Lite (offline, requiere modelos).
  - TTS del sistema / online (con caché).
- **Persistencia local** con `SharedPreferences` (sin base de datos ni backend propio).

## Tecnologías

- Kotlin + Jetpack Compose (Material 3)
- Retrofit / OkHttp / Gson
- Coroutines + StateFlow
- DeepSeek API (chat y generación de frases)
- Tencent Cloud TTS, ONNX Runtime, TensorFlow Lite, TTS del sistema
- HanLP + pinyin4j para pinyin
- JSoup + Apache Commons Compress para EPUB

## Requisitos

- Android Studio (o SDK de Android) con **Android SDK 36**
- **JDK 17** (recomendado para compilar)
- `minSdk 24`, `targetSdk 36`

## Configuración de credenciales

Las claves se leen de `local.properties` en tiempo de compilación y se inyectan vía `BuildConfig`. **`local.properties` está en `.gitignore` y nunca se sube.**

1. Copia la plantilla:

   ```bash
   cp local.properties.example local.properties
   ```

2. Añade la ruta del SDK y tus credenciales:

   ```properties
   sdk.dir=/ruta/a/Android/Sdk

   DEEPSEEK_API_KEY=tu_api_key_de_deepseek
   TENCENT_SECRET_ID=tu_secret_id
   TENCENT_SECRET_KEY=tu_secret_key
   TENCENT_APP_ID=tu_app_id
   ```

3. Vuelve a sincronizar Gradle y compila.

> Si no configuras las claves, la app arranca igualmente, pero el chat/IA y el TTS de Tencent no funcionarán. Puedes usar el TTS del sistema como alternativa.

### Obtener las credenciales

- **DeepSeek**: <https://platform.deepseek.com/>
- **Tencent Cloud TTS**: <https://console.cloud.tencent.com/cam/capi>

## Modelos TTS (no incluidos en el repo)

Los modelos pesados (`*.onnx`, `*.tflite`) se excluyen del repositorio por su tamaño. La app funciona con el TTS del sistema o Tencent sin ellos.

Para el TTS offline:

- **ONNX** (recomendado para offline):
  ```bash
  ./download_onnx_huggingface.sh      # descarga automática desde Hugging Face
  # o
  ./download_onnx_model.sh            # opciones interactivas
  ```
  El modelo debe quedar en `app/src/main/assets/onnx_tts_model.onnx`.

- **TensorFlow Lite**:
  ```bash
  ./setup_tts_models.sh
  ```
  Copia `tacotron2_quan.tflite`, `fastspeech2_quan.tflite` y `mb_melgan.tflite` a `app/src/main/assets/`.

Consulta también `download_onnx_manual.md`, `INSTRUCCIONES_DESCARGA_ONNX.md` y `app/src/main/assets/README_ONNX_TTS.md`.

## Datos HSK

Los archivos `app/src/main/assets/hsk/hsk1.json` … `hsk6.json` contienen el vocabulario HSK 1–6 (simplificado, tradicional, pinyin y traducción al español). Fueron generados con `scripts/scrape_hsk.py` a partir de [hsk.academy](https://hsk.academy/).

## Compilar

```bash
# Depuración
./gradlew assembleDebug

# Solo comprobar la compilación de Kotlin
./gradlew compileDebugKotlin
```

El APK de depuración se genera en `app/build/outputs/apk/debug/`.

## Estructura del proyecto

```
app/src/main/
├── assets/
│   ├── hsk/                     # Vocabulario HSK 1-6 (JSON)
│   ├── baker_mapper.json        # Mapeo para TTS TensorFlow Lite
│   ├── onnx_lexicon.txt         # Léxico para TTS ONNX
│   └── onnx_tokens.txt          # Tokens para TTS ONNX
├── java/com/example/mandarinchat/
│   ├── api/                     # ApiConfig, ApiClient, DeepSeek
│   ├── data/                    # Modelos de datos
│   ├── preferences/             # SharedPreferences
│   ├── tts/                     # Motores TTS
│   ├── ui/chat/                 # Chat y detalle
│   ├── ui/epub/                 # Lector EPUB
│   ├── ui/kanji/                # Tarjetas y sesiones HSK
│   ├── ui/sentence/             # Práctica de frases
│   └── ui/settings/             # Ajustes
└── res/
```

## Seguridad y privacidad

- Ninguna API key ni credencial se guarda en el código ni en el historial del repositorio.
- Las credenciales se leen de `local.properties` (ignorado por git).
- No se recopilan datos personales ni se envía telemetría a servidores propios.
- Las peticiones a DeepSeek/Tencent van directamente a sus APIs con tus propias credenciales.

## Aviso legal

Proyecto educativo sin relación con DeepSeek, Tencent, HSK Academy ni con las marcas mencionadas. El vocabulario HSK pertenece a sus respectivas fuentes.
