#!/bin/bash
set -euo pipefail

VERSION="1.0.0"
MAIN_JAR="open-script-manager-1.0.0.jar"
ICON="src/main/resources/com/openscriptmanager/images/OSM-ICO.png"

cd "$(dirname "$0")"

if [ -z "${JAVA_HOME:-}" ] || [ ! -x "${JAVA_HOME}/bin/jpackage" ]; then
  echo "JAVA_HOME debe apuntar a un JDK 25 con jpackage instalado." >&2
  exit 1
fi

JPACKAGE="${JAVA_HOME}/bin/jpackage"

echo "Limpiando y empaquetando el proyecto con Maven..."
./mvnw -B clean package

if [ ! -f "target/${MAIN_JAR}" ]; then
  echo "No se encontró target/${MAIN_JAR}" >&2
  exit 1
fi

rm -rf output
mkdir -p output

echo "Creando paquete .deb con jpackage..."
"${JPACKAGE}" \
  --input target/ \
  --name open-script-manager \
  --app-version "${VERSION}" \
  --vendor "Jozef Barquero" \
  --description "Gestor local de scripts" \
  --main-jar "${MAIN_JAR}" \
  --main-class com.openscriptmanager.Launcher \
  --type deb \
  --icon "${ICON}" \
  --dest output/ \
  --linux-shortcut \
  --linux-menu-group "Utility" \
  --java-options "--enable-native-access=ALL-UNNAMED"

echo "Paquete generado en output/"
