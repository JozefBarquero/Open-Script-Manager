#!/usr/bin/env bash
set -Eeuo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd -- "${SCRIPT_DIR}/.." && pwd)"
DOCKER_BIN="${DOCKER:-docker}"
DEBIAN_IMAGE="${DEBIAN_IMAGE:-debian:trixie}"

die() {
  printf 'Error: %s\n' "$*" >&2
  exit 1
}

command -v "${DOCKER_BIN}" >/dev/null 2>&1 || die "No se encontró '${DOCKER_BIN}'. Instala Docker o define DOCKER=podman."

DEB_PATH="${1:-}"
if [[ -z "${DEB_PATH}" ]]; then
  shopt -s nullglob
  debs=("${REPO_ROOT}"/output/*.deb)
  shopt -u nullglob
  (( ${#debs[@]} == 1 )) || die "Uso: $0 <ruta-al-.deb> (o deja exactamente un .deb en ${REPO_ROOT}/output/)"
  DEB_PATH="${debs[0]}"
fi
[[ -f "${DEB_PATH}" ]] || die "No existe el archivo: ${DEB_PATH}"
DEB_PATH="$(realpath -- "${DEB_PATH}")"
DEB_NAME="$(basename -- "${DEB_PATH}")"

printf 'Probando %s en %s limpio...\n' "${DEB_NAME}" "${DEBIAN_IMAGE}"

"${DOCKER_BIN}" run --rm -i \
  -v "${DEB_PATH}:/tmp/${DEB_NAME}:ro" \
  -e DEB_NAME="${DEB_NAME}" \
  -e DEBIAN_IMAGE="${DEBIAN_IMAGE}" \
  "${DEBIAN_IMAGE}" bash -Eeuo pipefail -s <<'CONTAINER_SCRIPT'
deb="/tmp/${DEB_NAME}"

fail() {
  printf 'FALLO: %s\n' "$*" >&2
  exit 1
}

export DEBIAN_FRONTEND=noninteractive
apt-get update -qq
apt-get install -y -qq --no-install-recommends \
  xvfb xauth xdg-utils libgtk-3-0 libgl1 libx11-6 libxext6 libxrender1 \
  libxtst6 libxi6 fontconfig libasound2t64 libgif7 libpcsclite1 \
  ca-certificates >/dev/null

printf '==> Comprobando contenido del paquete\n'
mapfile -t runtime_entries < <(
  dpkg-deb -c "$deb" \
    | awk '{print $6}' \
    | sed 's|^\.||; s|/$||' \
    | grep -E '/runtime$' || true
)
(( ${#runtime_entries[@]} == 1 )) \
  || fail "Se esperaba una sola ruta terminada en /runtime y hay ${#runtime_entries[@]}: ${runtime_entries[*]:-ninguna}"
[[ "${runtime_entries[0]}" == "/opt/open-script-manager/lib/runtime" ]] \
  || fail "Runtime inesperado: ${runtime_entries[0]}"

deb_entries="$(dpkg-deb -c "$deb" | awk '{print $6}' | sed 's|^\.||')"
for required in \
  "${runtime_entries[0]}/lib/libjli.so" \
  "${runtime_entries[0]}/lib/server/libjvm.so"; do
  grep -Fx "$required" <<<"$deb_entries" >/dev/null || fail "Falta $required en el paquete"
done

printf '==> Instalando en el sistema limpio\n'
useradd -m osmtest
# Directorios que existen en un Debian de escritorio y que xdg-desktop-menu
# necesita en el postinst (la imagen base no los trae).
mkdir -p /usr/share/applications /usr/share/desktop-directories
if ! apt-get install -y -qq "$deb" >/tmp/install.log 2>&1; then
  tail -n 30 /tmp/install.log >&2
  fail "No se pudo instalar el .deb"
fi
status="$(dpkg-query -W -f='${Status}' open-script-manager)"
[[ "$status" == "install ok installed" ]] || fail "Estado de dpkg inesperado: ${status}"

desktop="$(find /usr/share/applications -name '*open-script-manager*.desktop' -print -quit 2>/dev/null || true)"
[[ -n "$desktop" ]] || fail "No se registró la entrada de menú en /usr/share/applications"

printf '==> Arrancando como usuario no root con Xvfb\n'
log="$(mktemp)"
set +e
su - osmtest -c "timeout -k 5 20 xvfb-run -a /opt/open-script-manager/bin/open-script-manager" >"$log" 2>&1
rc=$?
set -e
cat "$log"

grep -q "Failed to find JVM" "$log" && fail "El launcher no encuentra el JVM"
grep -q "Exception in thread" "$log" && fail "Excepción al arrancar la aplicación"
[[ -d /home/osmtest/.config/open-script-manager ]] \
  || fail "No se creó ~/.config/open-script-manager (rc=${rc})"
grep -q "Scheduler recargado" "$log" \
  || fail "La aplicación no llegó a inicializarse (rc=${rc})"

printf 'OK: %s instala y arranca en %s\n' "${DEB_NAME}" "${DEBIAN_IMAGE}"
CONTAINER_SCRIPT
