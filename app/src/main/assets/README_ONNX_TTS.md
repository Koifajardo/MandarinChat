# Modelo ONNX TTS para Chino

Para que la funcionalidad de TTS offline con ONNX Runtime funcione, necesitas descargar un modelo ONNX preentrenado para síntesis de voz en chino y colocarlo en este directorio (`app/src/main/assets/`).

## Opciones de Modelos ONNX TTS para Chino:

### Opción 1: Sherpa-ONNX (Recomendado - Más fácil)

**Sherpa-ONNX tiene modelos pre-entrenados específicos para chino:**

1. **Visita la página de modelos pre-entrenados:**
   - Abre en tu navegador: **https://k2-fsa.github.io/sherpa/onnx/tts/pretrained_models/vits.html**

2. **Busca modelos para chino:**
   - Busca modelos que tengan "zh" (chino) en el nombre
   - Ejemplos: `vits-zh-hf-theresa`, `vits-zh-hf-huayan-v2`
   - Cualquier modelo que diga "zh" o "Chinese"

3. **Descargar:**
   - Haz clic en el nombre del modelo
   - Busca el archivo `.onnx` en la lista
   - Haz clic en "Download"
   - Renómbralo a `onnx_tts_model.onnx`
   - Cópialo a `app/src/main/assets/onnx_tts_model.onnx`

## Opción 2: Hugging Face

1. **Buscar modelos:**
   - Visita: https://huggingface.co/models?search=vits+chinese
   - O: https://huggingface.co/models?search=sherpa-onnx+chinese

2. **Descargar:**
   - Selecciona un modelo que tenga archivo `.onnx`
   - Descarga el archivo `.onnx`
   - Renómbralo y copia a `app/src/main/assets/`

## Opción 2: MeloTTS-ONNX (Requiere Python)

1. **Crear entorno virtual:**
   ```bash
   python3 -m venv venv_onnx
   source venv_onnx/bin/activate
   ```

2. **Instalar MeloTTS-ONNX:**
   ```bash
   pip install melotts-onnx
   ```

3. **Nota:** El paquete melotts-onnx puede requerir configuración adicional. 
   Si tienes problemas, usa la Opción 1 (Hugging Face).

### Opción 2: Hugging Face Model Hub

1. **Buscar modelos en Hugging Face:**
   - Visita: https://huggingface.co/models?search=tts+chinese+onnx
   - O busca: "chinese tts onnx" o "mandarin tts onnx"

2. **Modelos recomendados:**
   - `willwade/mms-tts-multilingual-models-onnx` (multilingüe, incluye chino)
   - Busca modelos específicos de VITS o FastSpeech2 para chino

3. **Descargar:**
   - Haz clic en el modelo
   - Busca el archivo `.onnx` en los archivos del modelo
   - Haz clic en "Download" para descargar el archivo

### Opción 3: GitHub Repositorios

1. **Kokoro-ONNX:**
   - Repositorio: https://github.com/thewh1teagle/kokoro-onnx
   - Descarga los archivos del modelo desde las releases

2. **Sherpa-ONNX:**
   - Repositorio: https://github.com/k2-fsa/sherpa-onnx
   - Busca modelos TTS para chino en las releases

## Instrucciones de Instalación:

1. **Descargar el modelo:**
   - Descarga el archivo `.onnx` del modelo que elijas
   - Asegúrate de que sea compatible con chino mandarín

2. **Renombrar el archivo:**
   - El archivo debe llamarse exactamente: `onnx_tts_model.onnx`

3. **Colocar en assets:**
   - Copia el archivo a: `app/src/main/assets/onnx_tts_model.onnx`
   - Asegúrate de que el archivo esté en el directorio correcto

4. **Verificar:**
   - El archivo debe estar en: `app/src/main/assets/onnx_tts_model.onnx`
   - La aplicación detectará automáticamente el modelo al iniciar

## Notas Importantes:

- ⚠️ El modelo debe ser compatible con ONNX Runtime para Android
- ⚠️ Debe soportar síntesis de voz en chino mandarín
- ⚠️ El tamaño del modelo puede ser grande (50-200 MB típicamente)
- ⚠️ La estructura de entrada/salida del modelo debe ser compatible con la implementación actual

## Script de Ayuda (Opcional):

Puedes usar el siguiente comando para descargar un modelo desde Hugging Face:

```bash
# Instalar huggingface-hub
pip install huggingface-hub

# Descargar modelo (ejemplo - ajusta según el modelo que elijas)
huggingface-cli download willwade/mms-tts-multilingual-models-onnx --local-dir ./models --include "*.onnx"
```

Una vez que el modelo esté en este directorio, la aplicación podrá cargarlo y utilizar ONNX Runtime para la síntesis de voz offline en chino con mejor calidad que TensorFlow Lite.

