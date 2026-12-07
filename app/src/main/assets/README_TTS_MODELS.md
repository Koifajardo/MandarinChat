# TensorFlow Lite TTS - Modelos Requeridos

Para que el TTS offline funcione completamente, necesitas descargar los modelos de TensorFlow Lite.

## Descargar Modelos

1. Descarga el archivo de modelos desde:
   ```
   https://github.com/benjaminwan/ChineseTtsTflite/releases/download/v1.0/models-tflite.7z
   ```

2. Descomprime el archivo y copia los siguientes archivos a esta carpeta (`app/src/main/assets/`):
   - `fastspeech2_quan.tflite` (o `tacotron2_quan.tflite`)
   - `mb_melgan.tflite`
   - `baker_mapper.json`

## Estructura de Archivos

Después de descargar, la carpeta `app/src/main/assets/` debe contener:
```
assets/
├── fastspeech2_quan.tflite
├── mb_melgan.tflite
└── baker_mapper.json
```

## Nota

Si los modelos no están disponibles, la app usará las APIs TTS online como fallback (TTSMaker, ResponsiveVoice, VoiceRSS).

## Alternativa: Usar Proyecto ChineseTtsTflite

Si prefieres una implementación completa, puedes usar el proyecto original:
- Repositorio: https://github.com/benjaminwan/ChineseTtsTflite
- Incluye toda la implementación de TTS offline para chino

