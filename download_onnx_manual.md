# Instrucciones para Descargar Modelo ONNX Manualmente

## Método más simple:

1. **Abre tu navegador** y visita:
   - https://huggingface.co/models?search=tts+chinese+onnx
   - O: https://huggingface.co/models?search=vits+mandarin

2. **Selecciona un modelo** que tenga archivos `.onnx` disponibles

3. **Descarga el archivo `.onnx`**:
   - Haz clic en el archivo `.onnx` en la página del modelo
   - Haz clic en "Download" o el botón de descarga

4. **Renombra y copia**:
   ```bash
   # Renombra el archivo descargado a:
   mv archivo_descargado.onnx onnx_tts_model.onnx
   
   # Cópialo a assets:
   cp onnx_tts_model.onnx app/src/main/assets/
   ```

## Alternativa: Usar wget/curl con URL directa

Si encuentras una URL directa al archivo `.onnx`, puedes usar:

```bash
cd app/src/main/assets
wget -O onnx_tts_model.onnx "URL_DIRECTA_AQUI"
# O con curl:
curl -L -o onnx_tts_model.onnx "URL_DIRECTA_AQUI"
```

## Verificar:

```bash
ls -lh app/src/main/assets/onnx_tts_model.onnx
```

Si el archivo existe y tiene un tamaño razonable (50-200 MB), está listo para usar.
