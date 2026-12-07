# PHILIPS RETRO OS

Launcher Android TV de estética retro para pantallas CRT 4:3, control remoto y navegación por foco.

## Estado del proyecto

- Versión estable actual: **0.4.0 (publicada)**.
- Release: https://github.com/bot-seguridad/philips-retro-os/releases/tag/v0.4.0
- APK: https://github.com/bot-seguridad/philips-retro-os/releases/download/v0.4.0/app-release.apk
- Repositorio: https://github.com/bot-seguridad/philips-retro-os
- Rama principal: `main`.
- Aplicación Android: `com.philips.retroos`.

## Cambios de 0.4.0

- Diagnóstico del launcher HOME predeterminado.
- Detección de aplicaciones instaladas cuyo nombre o paquete contiene FLOW.
- Acceso a la pantalla de información de Flow o del launcher actual para revisar si Android ofrece la opción Deshabilitar.
- Verificación del launcher al regresar de Ajustes de Android.
- Prueba de la resolución HOME de Android.
- Conserva el registro HOME/DEFAULT de Android y la actividad `singleTask`.

**Límite importante:** una aplicación Android normal no puede deshabilitar por sí sola otra aplicación ni interceptar la tecla HOME protegida. Si Android ya reconoce PHILIPS RETRO OS como launcher pero el botón físico abre Flow, el firmware puede estar interceptando la tecla. El diagnóstico ayuda a separar ambos casos; no garantiza saltarse una restricción del fabricante.

## Rutas importantes

- Actividad principal: `app/src/main/java/com/philips/retroos/MainActivity.java`
- Manifest y registro como launcher HOME: `app/src/main/AndroidManifest.xml`
- Versión, SDK y firma: `app/build.gradle`
- Compilación y publicación OTA: `.github/workflows/build-apk.yml`
- Manifiesto de actualización: `updates/latest.json`
- Guía para continuar en otro chat: `docs/CONTINUITY_GUIDE.md`

## Cómo se publican actualizaciones

1. Modificar el código en el repositorio existente.
2. Incrementar `versionCode` y `versionName` en `app/build.gradle`.
3. Actualizar las notas de versión del paso OTA en `.github/workflows/build-apk.yml`.
4. Enviar el commit a `main`.
5. GitHub Actions compila el APK Release, verifica la firma, crea una GitHub Release y publica `updates/latest.json`.
6. La aplicación consulta ese manifiesto y ofrece la actualización desde el menú **Actualizar**.

No se debe publicar una versión estable con una clave nueva. La misma firma, el mismo `applicationId` (`com.philips.retroos`) y un `versionCode` creciente son necesarios para actualizar la instalación estable sin desinstalarla.

## Firma y secretos

El workflow requiere estos secretos de GitHub Actions, ya configurados en el repositorio:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

No imprimir, copiar al código, subir al repositorio ni regenerar esos secretos. No reemplazar la keystore estable.

## Instalación y actualización

- Para una instalación estable ya firmada, abrir PHILIPS RETRO OS → **Actualizar** → **Buscar actualizaciones** → **Instalar**.
- Android puede solicitar confirmación del instalador.
- No usar el APK `debug` como actualización de la versión estable: tiene otro identificador de paquete y una firma distinta.
- Si OTA no detecta la versión, revisar primero GitHub Actions, la GitHub Release y `updates/latest.json`.

## Trabajo pendiente: botón HOME y Flow

La app se registra como HOME y DEFAULT en el Manifest, usa `RoleManager.ROLE_HOME` cuando está disponible y procesa el intent HOME. La versión 0.4.0 agrega diagnóstico de launcher, búsqueda de Flow y acceso a información de aplicaciones.

Pasos para probar:

1. Abrir **Ajustes → Diagnóstico y reparar HOME / Flow**.
2. Leer el launcher y paquete que Android reconoce como predeterminado.
3. Abrir la información de Flow si aparece en la lista.
4. Si Android muestra **Deshabilitar**, el usuario puede decidir deshabilitarlo manualmente; no deshabilitar paquetes desconocidos ni servicios esenciales.
5. Volver a seleccionar PHILIPS RETRO OS como inicio.
6. Regresar a la app, leer la verificación y probar el botón físico HOME.

Si el diagnóstico confirma que PHILIPS RETRO OS ya es el launcher predeterminado, pero la tecla física sigue abriendo Flow, investigar el firmware y las opciones del fabricante. No afirmar que una app normal puede interceptar HOME. No rootear, borrar paquetes del sistema ni ejecutar comandos ADB destructivos sin identificar el paquete exacto, explicar el riesgo y obtener aprobación del usuario.

## Reglas para cualquier asistente que continúe el proyecto

- Trabajar exclusivamente en `bot-seguridad/philips-retro-os`; no crear otro repositorio ni tocar otros bots.
- Leer esta guía, el README, MainActivity, AndroidManifest, app/build.gradle, workflow y manifiesto OTA antes de modificar.
- Mantener Java/Android nativo y el estilo actual del launcher, salvo que el usuario pida otra cosa.
- No cambiar `applicationId`, la firma estable ni los secretos.
- Incrementar versión en cada publicación estable.
- No decir que una compilación o actualización terminó hasta comprobar GitHub Actions, la Release y el manifiesto OTA.
- Para el problema HOME, distinguir entre el launcher predeterminado de Android y una tecla física interceptada por el firmware.
- Explicar los límites de Android con honestidad y priorizar una ruta de recuperación segura.
