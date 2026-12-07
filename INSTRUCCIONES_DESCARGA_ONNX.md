# Instrucciones para Descargar Modelo ONNX TTS para Chino

## Opción 1: Sherpa-ONNX (Recomendado - Modelos Pre-entrenados)

Sherpa-ONNX tiene modelos TTS pre-entrenados para chino. Sigue estos pasos:

### Paso 1: Visitar la página de modelos
Abre en tu navegador:
**https://k2-fsa.github.io/sherpa/onnx/tts/pretrained_models/vits.html**

### Paso 2: Buscar modelo para chino
En la página, busca modelos que tengan "zh" (chino) o "mandarin" en el nombre, por ejemplo:
- `vits-zh-hf-theresa`
- `vits-zh-hf-huayan-v2`
- Cualquier modelo que diga "zh" o "Chinese"

### Paso 3: Descargar el modelo
1. Haz clic en el nombre del modelo
2. Busca el archivo `.onnx` en la lista de archivos
3. Haz clic en "Download" para descargar el archivo `.onnx`

### Paso 4: Copiar a assets
```bash
# Renombra el archivo descargado
mv vits-zh-hf-theresa.onnx onnx_tts_model.onnx

# Cópialo a assets
cp onnx_tts_model.onnx app/src/main/assets/
```

## Opción 2: Hugging Face - Modelos Específicos

### Modelo 1: VITS para Chino
1. Visita: **https://huggingface.co/models?search=vits+chinese**
2. Busca modelos que tengan archivos `.onnx`
3. Descarga el archivo `.onnx`

### Modelo 2: Buscar en repositorios específicos
Algunos repositorios conocidos:
- Busca "csukuangfj" en Hugging Face (creador de Sherpa-ONNX)
- Busca "sherpa-onnx" en Hugging Face
- Busca "vits" + "chinese" o "mandarin"

## Opción 3: GitHub Releases

### Sherpa-ONNX Releases
1. Visita: **https://github.com/k2-fsa/sherpa-onnx/releases**
2. Busca releases que incluyan modelos TTS
3. Descarga el archivo ZIP o el modelo `.onnx` directamente

## Opción 4: Usar el modelo de TensorFlow Lite como referencia

Si no encuentras un modelo ONNX, puedes:
1. Usar TensorFlow Lite TTS (ya está implementado)
2. O Enhanced System TTS (ya está implementado)
3. O TTS Online con caché (ya está implementado)

## Verificar después de descargar:

```bash
# Verificar que el archivo existe
ls -lh app/src/main/assets/onnx_tts_model.onnx

# Debe mostrar un archivo de tamaño razonable (50-200 MB típicamente)
```

## Nota Importante:

Si no encuentras modelos ONNX específicos, **no es necesario descargarlo**. La aplicación ya tiene 3 opciones de TTS funcionando:
1. **TTS Online** (por defecto) - Funciona perfectamente
2. **Enhanced System TTS** - Mejor calidad usando el motor nativo
3. **TensorFlow Lite** - Offline con modelos locales

El modelo ONNX es una opción adicional, pero no es obligatorio para que la app funcione.

