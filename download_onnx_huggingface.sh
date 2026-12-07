#!/bin/bash

# Script para descargar modelo ONNX TTS desde Hugging Face
# Requiere autenticación en Hugging Face

echo "=== Descargador de Modelo ONNX TTS desde Hugging Face ==="
echo ""

# Verificar si Python está instalado
if ! command -v python3 &> /dev/null; then
    echo "❌ Python3 no está instalado. Por favor instálalo primero."
    exit 1
fi

# Activar entorno virtual si existe
if [ -d "venv_onnx" ]; then
    source venv_onnx/bin/activate
fi

# Solicitar credenciales de Hugging Face
# Pueden venir como parámetros, variables de entorno, o se pedirán interactivamente
if [ -z "$HF_TOKEN" ]; then
    if [ -n "$1" ]; then
        # Token pasado como parámetro
        HF_TOKEN="$1"
    else
        # Pedir token interactivamente
        echo "═══════════════════════════════════════════════════════════"
        echo "  AUTENTICACIÓN EN HUGGING FACE"
        echo "═══════════════════════════════════════════════════════════"
        echo ""
        echo "Para descargar el modelo ONNX TTS, necesitas un token de acceso."
        echo ""
        echo "Si no tienes token, obtén uno en:"
        echo "  https://huggingface.co/settings/tokens"
        echo ""
        echo "Pasos:"
        echo "  1. Inicia sesión en Hugging Face (o crea cuenta gratuita)"
        echo "  2. Ve a Settings > Access Tokens"
        echo "  3. Crea un nuevo token (tipo 'Read' es suficiente)"
        echo "  4. Copia el token (empieza con 'hf_...')"
        echo ""
        echo "═══════════════════════════════════════════════════════════"
        echo ""
        read -p "Ingresa tu token de Hugging Face (hf_...): " HF_TOKEN
        echo ""
        
        if [ -z "$HF_TOKEN" ]; then
            echo "❌ Token no proporcionado. Operación cancelada."
            exit 1
        fi
    fi
fi

echo ""
echo "Instalando huggingface-hub si es necesario..."
pip3 install --quiet huggingface-hub 2>/dev/null || pip install --quiet huggingface-hub 2>/dev/null

echo ""
echo "Autenticando en Hugging Face..."
python3 << EOF
from huggingface_hub import login, hf_hub_download
import os
import shutil

try:
    # Autenticar con el token
    login(token="$HF_TOKEN")
    print("✓ Autenticación exitosa")
    
    # Intentar descargar modelo
    print("\nDescargando modelo ONNX TTS para chino...")
    print("Intentando: csukuangfj/sherpa-onnx-tts-vits-zh-hf-theresa")
    
    model_path = hf_hub_download(
        repo_id="csukuangfj/sherpa-onnx-tts-vits-zh-hf-theresa",
        filename="model.onnx",
        local_dir="./temp_onnx_model"
    )
    
    print(f"✓ Modelo descargado: {model_path}")
    
    # Mover a assets
    os.makedirs("app/src/main/assets", exist_ok=True)
    shutil.copy(model_path, "app/src/main/assets/onnx_tts_model.onnx")
    print("✓ Modelo copiado a app/src/main/assets/onnx_tts_model.onnx")
    
    # Verificar tamaño
    size = os.path.getsize("app/src/main/assets/onnx_tts_model.onnx")
    print(f"✓ Tamaño del modelo: {size / (1024*1024):.2f} MB")
    
except Exception as e:
    print(f"✗ Error: {e}")
    print("\nIntentando repositorio alternativo...")
    try:
        model_path = hf_hub_download(
            repo_id="csukuangfj/sherpa-onnx-tts-vits-zh-hf-huayan-v2",
            filename="model.onnx",
            local_dir="./temp_onnx_model"
        )
        os.makedirs("app/src/main/assets", exist_ok=True)
        shutil.copy(model_path, "app/src/main/assets/onnx_tts_model.onnx")
        print("✓ Modelo alternativo descargado y copiado")
    except Exception as e2:
        print(f"✗ Error con modelo alternativo: {e2}")
        exit(1)
EOF

if [ $? -eq 0 ]; then
    echo ""
    echo "=== ✓ Descarga completada ==="
    echo "El modelo está en: app/src/main/assets/onnx_tts_model.onnx"
    ls -lh app/src/main/assets/onnx_tts_model.onnx
else
    echo ""
    echo "=== ✗ Error en la descarga ==="
    echo "Verifica tus credenciales de Hugging Face"
    echo "Puedes obtener un token en: https://huggingface.co/settings/tokens"
fi

