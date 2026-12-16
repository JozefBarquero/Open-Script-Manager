#!/usr/bin/env bash
set -Eeuo pipefail

APP_NAME="open-script-manager"
MAIN_CLASS="com.openscriptmanager.Launcher"
ICON="src/main/resources/com/openscriptmanager/images/OSM-ICO.png"
VENDOR="Jozef Barquero"
MAINTAINER="olbido234@gmail.com"
DESCRIPTION="Gestor local de scripts"

cd -- "$(dirname -- "${BASH_SOURCE[0]}")"

die() {
  printf 'Error: %s\n' "$*" >&2
  exit 1
}

trap 'printf "Error: el comando \"%s\" falló en la línea %s\n" "${BASH_COMMAND}" "${LINENO}" >&2' ERR

if [[ ! -r /etc/debian_version ]]; then
  printf 'Aviso: no se está compilando en Debian; el launcher y las dependencias del .deb pueden no coincidir con Debian 13. Usa Debian 13 (o el contenedor debian:trixie) para generar releases.\n' >&2
fi

# Versión y artifactId propios del proyecto (primeras etiquetas del pom.xml).
VERSION="$(sed -n 's|.*<version>\([^<]*\)</version>.*|\1|p' pom.xml | head -n1)"
ARTIFACT_ID="$(sed -n 's|.*<artifactId>\([^<]*\)</artifactId>.*|\1|p' pom.xml | head -n1)"
[[ -n "${VERSION}" && -n "${ARTIFACT_ID}" ]] || die "No se pudo leer artifactId/version de pom.xml"

MAIN_JAR="${ARTIFACT_ID}-${VERSION}.jar"
STAGE_DIR="target/package-input"

if [[ -z "${JAVA_HOME:-}" || ! -x "${JAVA_HOME}/bin/jpackage" ]]; then
  die "JAVA_HOME debe apuntar a un JDK 25 con jpackage instalado (p. ej. export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64)."
fi
JPACKAGE="${JAVA_HOME}/bin/jpackage"

command -v objcopy >/dev/null 2>&1 || die "Falta 'objcopy'. Instálalo con: sudo apt install binutils"
command -v fakeroot >/dev/null 2>&1 || die "Falta 'fakeroot'. Instálalo con: sudo apt install fakeroot"
command -v dpkg-deb >/dev/null 2>&1 || die "Falta 'dpkg-deb' (paquete dpkg)"
[[ -f "${ICON}" ]] || die "No se encontró el icono: ${ICON}"

printf 'Limpiando y empaquetando el proyecto con Maven...\n'
./mvnw -B clean package

[[ -f "target/${MAIN_JAR}" ]] || die "No se encontró target/${MAIN_JAR}"

# jpackage busca el runtime ejecutando `dpkg -L` y eligiendo la primera ruta que
# termine en /runtime o /app. Empaquetar target/ entero metía directorios como
# classes/com/openscriptmanager/runtime y rompía el arranque ("Failed to find JVM").
# Por eso se copia solo el jar sombreado a un directorio de entrada limpio.
rm -rf -- "${STAGE_DIR}"
mkdir -p -- "${STAGE_DIR}"
cp -- "target/${MAIN_JAR}" "${STAGE_DIR}/"

contaminated="$(find "${STAGE_DIR}" -type d \( -name runtime -o -name app \) -print -quit)"
[[ -z "${contaminated}" ]] || die "El directorio de entrada contiene '${contaminated}'; el launcher elegiría esa ruta como JVM."

rm -rf -- output
mkdir -p -- output

printf 'Creando paquete .deb con jpackage...\n'
"${JPACKAGE}" \
  --input "${STAGE_DIR}" \
  --name "${APP_NAME}" \
  --app-version "${VERSION}" \
  --vendor "${VENDOR}" \
  --description "${DESCRIPTION}" \
  --main-jar "${MAIN_JAR}" \
  --main-class "${MAIN_CLASS}" \
  --type deb \
  --icon "${ICON}" \
  --dest output/ \
  --linux-shortcut \
  --linux-menu-group "Utility" \
  --linux-deb-maintainer "${MAINTAINER}" \
  --java-options "--enable-native-access=ALL-UNNAMED"

shopt -s nullglob
deb_files=(output/*.deb)
shopt -u nullglob
(( ${#deb_files[@]} == 1 )) || die "Se esperaba un único .deb en output/ y hay ${#deb_files[@]}"
DEB_FILE="${deb_files[0]}"

# Verifica que el launcher resolverá el runtime correcto al arrancar.
expected_runtime="/opt/${APP_NAME}/lib/runtime"
mapfile -t runtime_dirs < <(
  dpkg-deb -c "${DEB_FILE}" \
    | awk '{print $6}' \
    | sed 's|^\.||; s|/$||' \
    | grep -E '/runtime$' || true
)
if (( ${#runtime_dirs[@]} != 1 )); then
  die "El .deb contiene ${#runtime_dirs[@]} rutas terminadas en /runtime (debe haber 1): ${runtime_dirs[*]:-ninguna}"
fi
[[ "${runtime_dirs[0]}" == "${expected_runtime}" ]] || die "Runtime inesperado en el .deb: ${runtime_dirs[0]}"

deb_entries="$(dpkg-deb -c "${DEB_FILE}" | awk '{print $6}' | sed 's|^\.||')"
for required in "${expected_runtime}/lib/libjli.so" "${expected_runtime}/lib/server/libjvm.so"; do
  grep -Fx "${required}" <<<"${deb_entries}" >/dev/null || die "Falta ${required} en el .deb"
done

printf 'Paquete generado en %s\n' "${DEB_FILE}"
