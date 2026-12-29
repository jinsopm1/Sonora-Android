# Sonora Android

Cliente Android no oficial para [Sonora](https://github.com/sonorahq/sonora), enlazado al motor compartido oficial [sonorahq/sonora-core](https://github.com/sonorahq/sonora-core).

## Estado de esta adaptación

La aplicación utiliza una interfaz Android nativa con Jetpack Compose y el motor Rust oficial de Sonora mediante JNI/UniFFI. La compilación de Android se ejecuta en GitHub Actions.

### Funciones presentes en la rama de trabajo

- Inicio del motor oficial y restauración de sesiones guardadas.
- Catálogo de servicios y acceso como invitado cuando el proveedor lo permite.
- La búsqueda intenta iniciar una sesión anónima si todavía no existe una cuenta conectada; no exige vincular Google para ese flujo.
- Vinculación opcional de YouTube Music mediante el flujo de inicio de sesión del proveedor.
- Búsqueda de canciones y reproducción de pistas compatibles.
- Portada ampliada cuando el proveedor la facilita; carga de portada fuera del hilo visual y protección frente a letras tardías de una canción anterior.
- Controles de reproducción anterior, reproducir/pausar y siguiente, habilitados según el estado real del motor.
- Modos aleatorio, repetición (apagada/todas/una) y reproducción automática conectados al motor oficial.
- Cola en vivo: muestra las próximas canciones, permite saltar a una canción, quitarla y vaciar las próximas.
- Descarga de canciones desde resultados cuando el proveedor lo admite; el motor oficial gestiona la disponibilidad sin conexión.
- Ecualizador nativo conectado al motor: perfiles Plano, Rock, Pop, Jazz, Graves+ y Voz; curva gráfica de diez bandas, graves/agudos y limitador anti-saturación.
- Letras del motor oficial: desplazamiento automático con la canción, resaltado karaoke por palabra cuando la fuente aporta tiempos, romanización y voces de fondo cuando están disponibles. Ajustes para activar/desactivar letras, karaoke, romanización y priorizar fuentes sincronizadas.
- Tocar una línea de la letra permite saltar a ese punto de la canción.
- Pantallas Inicio, Buscar, Biblioteca y Ajustes. La biblioteca muestra cuentas y permite consultar descargas por servicio, reproducir pistas guardadas, eliminar descargas y reintentar/cancelar tareas en curso.
- Biblioteca local Android mediante MediaStore: solicita permiso de audio, indexa canciones del teléfono y reproduce archivos compatibles con controles básicos anterior/play-pausa/siguiente. Esta reproducción local es independiente de las cuentas de streaming.
- Playlists locales guardadas en el dispositivo, creación rápida a partir de la biblioteca y lectura/escritura M3U mediante el selector de documentos de Android. La exportación usa URI `content://` del dispositivo, por lo que está pensada para reimportarse en el mismo teléfono; no es una lista portable de rutas para reproductores de escritorio.

### Funciones de escritorio aún pendientes de adaptación

Esta rama todavía no ofrece paridad completa con Sonora de escritorio. Siguen pendientes el selector SAF para añadir ubicaciones externas persistentes, edición de etiquetas, AutoEQ, scrobbling y vinculación de servicios de scrobbling, casting y selección de dispositivos, Sonora Sessions/Spotify Jams, reordenamiento de cola mediante arrastre, reproducción en segundo plano con servicio multimedia y personalización avanzada. La gestión de descargas expone lo que el motor oficial permite, pero la reproducción sin conexión debe verificarse en el dispositivo y con cada proveedor. La biblioteca local usa el índice de medios de Android y no sustituye todavía un gestor de biblioteca completo de escritorio. Estas funciones no se consideran disponibles por el mero hecho de existir en el producto de escritorio.

## Acceso y restricciones de proveedores

La aplicación no exige una cuenta de Google para iniciar el motor ni para probar los servicios que admitan acceso anónimo. El modo invitado no garantiza que todos los proveedores permitan buscar o reproducir sin cuenta. YouTube Music y otros servicios pueden exigir autenticación, suscripción, disponibilidad regional o imponer límites propios. Esta adaptación no elimina anuncios ni evita restricciones de los proveedores.

La vinculación de YouTube Music depende de que Google permita completar su flujo de autenticación en el dispositivo. No se promete compatibilidad hasta probarla en un teléfono real.

## Construcción

La compilación de GitHub Actions prepara:
- JDK 17 y Gradle 8.9.
- Android SDK API 35 y NDK.
- Rust estable con destinos `aarch64-linux-android` y `armv7-linux-androideabi`.
- La biblioteca nativa `libsonora_core.so` y bindings Kotlin desde la revisión fijada del core.

El artefacto de depuración, cuando una compilación autorizada termine correctamente, se publica como `sonora-android-debug` en la pestaña Actions del repositorio.

## Compatibilidad

- ABI: ARM64 (`arm64-v8a`) y ARM de 32 bits (`armeabi-v7a`).
- Android mínimo: API 26 (Android 8.0).
- La aplicación no añade suscripciones ni cobra por sí misma. Cada servicio conserva sus propios requisitos, restricciones regionales y planes.

## Privacidad y licencia

Las cookies de sesión se transfieren desde el WebView al motor local y las gestiona Sonora Core. No se deben registrar en logs ni compartir fuera de la aplicación.

Sonora está bajo GPL-3.0-or-later. Esta adaptación conserva la licencia y debe distribuir su código fuente correspondiente junto con cualquier binario distribuido. Consulte [COPYING](COPYING) y las licencias de terceros generadas durante la compilación.

Este proyecto es no oficial y no está afiliado a los proveedores musicales ni a los mantenedores de Sonora.
