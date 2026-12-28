# Sonora Android

Cliente Android no oficial para [Sonora](https://github.com/sonorahq/sonora), enlazado al motor compartido oficial [sonorahq/sonora-core](https://github.com/sonorahq/sonora-core).

## Estado

La aplicación ya tiene una interfaz Android nativa con navegación, identidad visual propia, puente JNI y un controlador para inicializar Sonora Core. El flujo de compilación construye el motor Rust para Android y genera los bindings Kotlin con UniFFI en lugar de usar un reproductor sustituto.

Funciones conectadas en esta etapa:
- Inicialización del motor oficial y restauración de sesiones guardadas.
- Catálogo de servicios y métodos de acceso.
- Inicio de sesión anónimo cuando el proveedor lo permite (por ejemplo, YouTube Music).
- Búsqueda de canciones en la cuenta disponible y envío de pistas al motor de reproducción.
- Pantallas Inicio, Buscar, Biblioteca y Ajustes.

La conexión de cuentas que requieren OAuth, cookies, credenciales o selección de perfiles todavía necesita su interfaz completa. También faltan las pruebas de reproducción sostenida, controles multimedia del sistema, notificaciones y pruebas en dispositivos reales. No considerar esta versión una versión estable.

## Construcción

La compilación de GitHub Actions prepara:
- JDK 17 y Gradle 8.9.
- Android SDK API 35 y NDK.
- Rust estable con destino `aarch64-linux-android`.
- La biblioteca nativa `libsonora_core.so` y bindings Kotlin desde la revisión fijada del core.

El artefacto de depuración, cuando la compilación termine correctamente, se publica como `sonora-android-debug` en la pestaña Actions del repositorio.

## Compatibilidad actual

- ABI: ARM64 (`arm64-v8a`).
- Android mínimo: API 26 (Android 8.0).
- La aplicación no añade suscripciones ni cobra por sí misma. Cada servicio musical conserva sus propios requisitos, restricciones regionales y planes.

## Licencia

Sonora está bajo GPL-3.0-or-later. Esta adaptación conserva la licencia y debe distribuir su código fuente correspondiente junto con cualquier binario distribuido. Consulte [COPYING](COPYING) y las licencias de terceros generadas durante la compilación.

Este proyecto es no oficial y no está afiliado a los proveedores musicales ni a los mantenedores de Sonora.
