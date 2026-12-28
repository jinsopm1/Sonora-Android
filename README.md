# Sonora Android

Cliente Android no oficial para [Sonora](https://github.com/sonorahq/sonora), enlazado al motor compartido oficial [sonorahq/sonora-core](https://github.com/sonorahq/sonora-core).

## Estado

La aplicación utiliza una interfaz Android nativa y el motor Rust oficial de Sonora mediante JNI/UniFFI. La compilación de Android se ejecuta en GitHub Actions.

Funciones implementadas en el cliente:
- Inicio del motor oficial y restauración de sesiones guardadas.
- Catálogo de servicios y acceso como invitado cuando el proveedor lo permite.
- Flujo de vinculación de YouTube Music mediante la página de inicio de sesión de Google en WebView.
- Captura local de la cookie de sesión de YouTube Music y entrega directa al motor oficial; no se solicita ni almacena la contraseña de Google.
- Selección de cuenta/canal de Google cuando el proveedor devuelve varias opciones.
- Búsqueda de canciones y envío de pistas al motor de reproducción.
- Pantallas Inicio, Buscar, Biblioteca y Ajustes.

La vinculación de YouTube Music requiere que Google permita iniciar sesión en el navegador integrado del dispositivo. Si Google bloquea el acceso integrado o cambia su flujo, habrá que adaptar el método de autenticación. No se promete compatibilidad hasta probarlo en un dispositivo real.

## Construcción

La compilación de GitHub Actions prepara:
- JDK 17 y Gradle 8.9.
- Android SDK API 35 y NDK.
- Rust estable con destino `aarch64-linux-android`.
- La biblioteca nativa `libsonora_core.so` y bindings Kotlin desde la revisión fijada del core.

El artefacto de depuración, cuando la compilación termine correctamente, se publica como `sonora-android-debug` en la pestaña Actions del repositorio.

## Compatibilidad

- ABI: ARM64 (`arm64-v8a`).
- Android mínimo: API 26 (Android 8.0).
- La aplicación no añade suscripciones ni cobra por sí misma. Cada servicio conserva sus propios requisitos, restricciones regionales y planes.
- El uso de YouTube Music no debe interpretarse como una forma de eliminar anuncios o restricciones impuestas por el proveedor.

## Privacidad y licencia

Las cookies de sesión se transfieren directamente desde el WebView al motor local y las gestiona Sonora Core. No se registran en logs ni se envían a servidores operados por esta adaptación. Son credenciales sensibles: no deben compartirse ni copiarse fuera de la aplicación.

Sonora está bajo GPL-3.0-or-later. Esta adaptación conserva la licencia y debe distribuir su código fuente correspondiente junto con cualquier binario distribuido. Consulte [COPYING](COPYING) y las licencias de terceros generadas durante la compilación.

Este proyecto es no oficial y no está afiliado a los proveedores musicales ni a los mantenedores de Sonora.
