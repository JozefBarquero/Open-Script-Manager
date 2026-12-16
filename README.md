# Open Script Manager 🚀

![Version](https://img.shields.io/badge/version-1.0.0-blue)
![License](https://img.shields.io/badge/license-MIT-green)
![Java](https://img.shields.io/badge/built%20with-JavaFX-blue)

<img width="200" height="200" alt="OSM-ICO" src="https://github.com/user-attachments/assets/2372a3ed-5ffd-4148-9209-0c2bc2916b65" /> 

*Readme.md by Gemini AI*

**Open Script Manager** es un gestor de scripts de código abierto y ligero, diseñado específicamente para facilitar la ejecución, organización y administración de tus scripts en entornos de desarrollo y sistemas. 

Con una interfaz moderna e intuitiva construida en **JavaFX**, te permite centralizar tus herramientas cotidianas (Bash, Python, etc.), monitorear cuáles están en ejecución y acceder a sus respectivas terminales en tiempo real.

---

## 📸 Capturas de Pantalla

### Interfaz Principal
<img width="1232" height="809" alt="Captura de pantalla_20260630_014656" src="https://github.com/user-attachments/assets/1ebde279-17a9-45c0-ab6c-6b340960bca4" />


---

## ✨ Características Clave

*   **Organización por Categorías y Etiquetas:** Clasifica tus scripts favoritos, visualiza rápidamente cuáles están *En Ejecución* o filtra por etiquetas personalizadas. Puedes renombrar o eliminar etiquetas desde el panel lateral y buscar por nombre, descripción, etiqueta o extensión (`.sh`, `.py`).
*   **Control de Ciclo de Vida:** Inicia y detén scripts con un solo clic a través de una interfaz interactiva.
*   **Terminal Integrada:** Acceso directo al output y comportamiento de cada proceso en ejecución.
*   **Visor de logs:** Consulta el historial de salida de cada script dentro de la aplicación.
*   **API local:** Inicia, detiene y consulta logs de forma remota mediante token, sin exponer la aplicación a la red pública.
*   **Ejecución controlada:** Timeout, argumentos, directorio de trabajo, variables de entorno y ejecución programada por intervalo, con historial de ejecuciones y códigos de salida.
*   **Asignación Automática de Iconos:** Integración opcional y estética con *Simple Icons* analizando tus scripts de manera **100% local** (privacidad garantizada, ningún script se comparte).
*   **Interfaz Adaptable:** Soporte integrado para modo oscuro y diseño limpio.

---

## 🛠️ Requisitos y desarrollo

- **JDK 25** (probado con Temurin 25.0.5.1).
- El proyecto incluye Maven Wrapper; no hace falta instalar Maven.
- Para generar el `.deb` en Debian 13: `sudo apt install openjdk-25-jdk fakeroot binutils` (el launcher nativo queda enlazado contra las librerías del sistema, así que el paquete debe compilarse en la misma versión de Debian donde se va a instalar).

```bash
export JAVA_HOME=/ruta/al/jdk-25
./mvnw javafx:run                 # ejecutar en desarrollo
./mvnw verify                     # compilar y ejecutar tests
./build-for-Debian.sh             # generar el paquete .deb en output/
./scripts/test-deb-debian.sh      # instalar y arrancar el .deb en Debian 13 limpio (requiere Docker)
```

Los datos se guardan siguiendo XDG:

- Configuración: `~/.config/open-script-manager/settings.json`
- Scripts: `~/.local/share/open-script-manager/scripts/`
- Logs: `~/.local/state/open-script-manager/logs/`
- Caché: `~/.cache/open-script-manager/`

La primera ejecución migra automáticamente los datos antiguos de `~/.OpenScriptManager` sin borrarlos.

---

## 🔌 API local

La API está desactivada por defecto. Para usarla:

1. Abre **Ajustes** y activa **API local**.
2. Pulsa **Generar token** y guarda el valor (solo se muestra una vez).
3. La API escucha únicamente en `127.0.0.1` (loopback) y exige `Authorization: Bearer <token>` en todos los endpoints, incluido `/api/v1/health`.

```bash
export OSM_TOKEN="<token>"
curl -H "Authorization: Bearer $OSM_TOKEN" http://127.0.0.1:8765/api/v1/scripts
curl -X POST -H "Authorization: Bearer $OSM_TOKEN" \
  http://127.0.0.1:8765/api/v1/scripts/<id>/start
curl -N -H "Authorization: Bearer $OSM_TOKEN" \
  "http://127.0.0.1:8765/api/v1/scripts/<id>/logs/stream?tail=50"
```

Endpoints principales:

- `GET /api/v1/health`
- `GET /api/v1/scripts` · `GET /api/v1/scripts/{id}`
- `POST /api/v1/scripts/{id}/start|stop|restart|toggle`
- `GET /api/v1/scripts/{id}/status`
- `GET /api/v1/scripts/{id}/logs?tail=200`
- `GET /api/v1/scripts/{id}/logs/stream` (SSE)
- `GET /api/v1/runs?scriptId=&limit=` · `GET /api/v1/runs/{runId}` · `GET /api/v1/runs/{runId}/logs`
- `GET /api/v1/events` (SSE del estado de los scripts)

La API nunca se expone en la red: si necesitas acceso remoto, usa un túnel privado (WireGuard/Tailscale) y mantén el token en secreto. Las acciones de inicio/detención y los intentos de autenticación fallidos quedan registrados en `~/.local/state/open-script-manager/audit.jsonl`.

Las copias de seguridad se crean con permisos privados, pero contienen tus scripts y variables de entorno sin cifrar: guárdalas en un lugar seguro. Al importar una copia, los scripts añadidos no se ejecutan automáticamente ni se programan; deben iniciarse manualmente.

---

## 🛠️ Tecnologías y Créditos

Este proyecto es posible gracias al ecosistema de código abierto:
*   **JavaFX** (GPLv2 + Classpath Exception) - Entorno gráfico base.
*   **Simple Icons** (CC0 1.0 Universal) - Identificadores visuales de marcas y herramientas.
*   **Material Design Icons** (Apache License 2.0) - Paquete de iconografía del sistema.

