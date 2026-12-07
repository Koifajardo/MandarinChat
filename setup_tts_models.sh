#!/bin/bash

# Script para descomprimir y copiar modelos TTS de TensorFlow Lite

echo "Configurando modelos TTS de TensorFlow Lite..."

# Verificar si p7zip-full está instalado
if ! command -v 7z &> /dev/null; then
    echo "Instalando p7zip-full..."
    sudo apt-get install -y p7zip-full
fi

# Descomprimir modelos
cd temp_models
echo "Descomprimiendo modelos..."
7z x models-tflite.7z -y

# Verificar qué archivos se extrajeron
echo "Archivos extraídos:"
find . -name "*.tflite" -o -name "*.json" | head -10

# Copiar archivos necesarios a assets
echo "Copiando modelos a app/src/main/assets/..."
mkdir -p ../app/src/main/assets

# Buscar y copiar los archivos necesarios
if [ -f "fastspeech2_quan.tflite" ]; then
    cp fastspeech2_quan.tflite ../app/src/main/assets/
    echo "✓ fastspeech2_quan.tflite copiado"
fi

if [ -f "tacotron2_quan.tflite" ]; then
    cp tacotron2_quan.tflite ../app/src/main/assets/
    echo "✓ tacotron2_quan.tflite copiado"
fi

if [ -f "mb_melgan.tflite" ]; then
    cp mb_melgan.tflite ../app/src/main/assets/
    echo "✓ mb_melgan.tflite copiado"
fi

if [ -f "baker_mapper.json" ]; then
    cp baker_mapper.json ../app/src/main/assets/
    echo "✓ baker_mapper.json copiado"
fi

# Verificar archivos copiados
echo ""
echo "Archivos en app/src/main/assets/:"
ls -lh ../app/src/main/assets/*.tflite ../app/src/main/assets/*.json 2>/dev/null || echo "Algunos archivos no se encontraron"

echo ""
echo "¡Configuración completada!"

