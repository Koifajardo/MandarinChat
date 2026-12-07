#!/bin/bash

# Script para descargar modelo ONNX TTS para chino
# Este script ayuda a descargar modelos ONNX TTS desde diferentes fuentes

echo "=== Descargador de Modelo ONNX TTS para Chino ==="
echo ""

# Verificar si Python está instalado
if ! command -v python3 &> /dev/null; then
    echo "❌ Python3 no está instalado. Por favor instálalo primero."
    exit 1
fi

# Verificar si pip está instalado
if ! command -v pip3 &> /dev/null; then
    echo "❌ pip3 no está instalado. Por favor instálalo primero."
    exit 1
fi

echo "Selecciona una opción para descargar el modelo:"
echo "1) MeloTTS-ONNX (Recomendado - soporta chino)"
echo "2) Hugging Face Model Hub (buscar manualmente)"
echo "3) Usar wget/curl para descargar desde URL directa"
echo ""
read -p "Opción (1-3): " option

case $option in
    1)
        echo ""
        echo "Instalando MeloTTS-ONNX..."
        pip3 install melotts-onnx
        
        echo ""
        echo "Exportando modelo para chino..."
        python3 << EOF
from melotts_onnx import export_model
try:
    export_model("zh", "onnx_tts_model.onnx")
    print("✓ Modelo exportado correctamente a onnx_tts_model.onnx")
except Exception as e:
    print(f"✗ Error al exportar modelo: {e}")
    print("Nota: Puede que necesites descargar el modelo manualmente")
EOF
        
        if [ -f "onnx_tts_model.onnx" ]; then
            echo ""
            echo "Moviendo modelo a app/src/main/assets/..."
            mkdir -p app/src/main/assets
            mv onnx_tts_model.onnx app/src/main/assets/
            echo "✓ Modelo copiado a app/src/main/assets/onnx_tts_model.onnx"
        else
            echo "✗ No se pudo generar el modelo. Intenta otra opción."
        fi
        ;;
    2)
        echo ""
        echo "Para descargar desde Hugging Face:"
        echo "1. Visita: https://huggingface.co/models?search=tts+chinese+onnx"
        echo "2. Selecciona un modelo compatible"
        echo "3. Descarga el archivo .onnx"
        echo "4. Renómbralo a 'onnx_tts_model.onnx'"
        echo "5. Cópialo a: app/src/main/assets/onnx_tts_model.onnx"
        echo ""
        echo "O instala huggingface-hub y descarga automáticamente:"
        echo "  pip3 install huggingface-hub"
        echo "  huggingface-cli download <modelo> --include '*.onnx'"
        ;;
    3)
        echo ""
        read -p "Ingresa la URL directa del archivo .onnx: " url
        if [ -z "$url" ]; then
            echo "✗ URL vacía"
            exit 1
        fi
        
        echo "Descargando desde: $url"
        if command -v wget &> /dev/null; then
            wget -O onnx_tts_model.onnx "$url"
        elif command -v curl &> /dev/null; then
            curl -L -o onnx_tts_model.onnx "$url"
        else
            echo "✗ wget o curl no están instalados"
            exit 1
        fi
        
        if [ -f "onnx_tts_model.onnx" ]; then
            echo "✓ Modelo descargado"
            echo "Moviendo a app/src/main/assets/..."
            mkdir -p app/src/main/assets
            mv onnx_tts_model.onnx app/src/main/assets/
            echo "✓ Modelo copiado a app/src/main/assets/onnx_tts_model.onnx"
        else
            echo "✗ Error al descargar el modelo"
        fi
        ;;
    *)
        echo "✗ Opción inválida"
        exit 1
        ;;
esac

echo ""
echo "=== Completado ==="
echo "Si el modelo está en app/src/main/assets/onnx_tts_model.onnx,"
echo "la aplicación lo detectará automáticamente al iniciar."

