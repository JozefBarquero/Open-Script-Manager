#!/bin/bash
set -e

#By Gemini AI

echo "📦 Limpiando y empaquetando el proyecto con Maven..."
mvn clean package

echo "📁 Creando directorio de salida..."
mkdir -p output/

echo "🚀 Ejecutando jpackage para crear el paquete .deb..."
jpackage \
  --input target/ \
  --name scriptmanager \
  --main-jar Open-Script-Managaer-0.1-BETA.jar \
  --main-class com.open.ScriptManager.Launcher \
  --type deb \
  --dest output/ \
  --linux-shortcut \
  --linux-menu-group "Utility"
