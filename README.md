# PHILIPS RETRO OS

Launcher Android TV de estética retro para pantallas CRT 4:3, control remoto y navegación por foco.

## Estado del proyecto

- Versión estable actual: **0.4.2 (en publicación)**.
- Release: https://github.com/bot-seguridad/philips-retro-os/releases/tag/v0.4.2
- APK: https://github.com/bot-seguridad/philips-retro-os/releases/download/v0.4.2/app-release.apk
- Repositorio: https://github.com/bot-seguridad/philips-retro-os
- Rama principal: `main`.
- Aplicación Android: `com.philips.retroos`.

## Cambios de 0.4.2

- Quita el acceso **ADMINISTRAR FLOW** y lo reemplaza por **CONFIGURAR BUTTON MAPPER**.
- Abre Button Mapper si está instalado; si falta, ofrece abrir su ficha en Google Play.
- Agrega soporte para la rueda vertical del mouse y gestos de scroll del touchpad en Aplicaciones, Multimedia y Favoritos.
- Mantiene Flow y los componentes de Android intactos; no intenta deshabilitar ni borrar aplicaciones.

Para asignar el acceso rápido: abrir **Ajustes → CONFIGURAR BUTTON MAPPER**, elegir un botón físico libre del control remoto, activar su personalización y asignar **Single tap → Application → PHILIPS RETRO OS**. Se recomienda no remapear HOME al principio; usar una tecla libre para conservar una vía segura de regreso.

## Nota sobre HOME y Flow

El usuario decidió dejar de intentar deshabilitar Flow. No borrar datos, no deshabilitar Flow ni servicios de Android y no seguir probando métodos invasivos. El objetivo actual es abrir PHILIPS RETRO OS mediante un botón dedicado del control remoto y corregir el scroll con mouse.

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

La app se registra como HOME y DEFAULT en el Manifest, usa `RoleManager.ROLE_HOME` cuando está disponible y procesa el intent HOME. La versión 0.4.1 agrega un acceso directo a la información Android de la aplicación Flow principal.

Pasos para probar:

1. Abrir **Ajustes → ADMINISTRAR FLOW**.
2. Comprobar que Android abre la información de la aplicación Flow (no Flow Protection Check).
3. Revisar si aparece **Deshabilitar**. No pulsarlo todavía; primero confirmar el package ID y compartir una foto de esa pantalla.
4. Si no aparece Flow o hay varias coincidencias, revisar la lista y elegir únicamente la aplicación principal identificada como Flow.
5. Después de revisar App Info, volver a PHILIPS RETRO OS y probar el botón físico HOME.

Android puede impedir deshabilitar aplicaciones preinstaladas. Si el botón físico sigue abriendo Flow aunque PHILIPS RETRO OS sea el launcher predeterminado, investigar el firmware y las opciones del fabricante. No rootear, borrar paquetes del sistema ni ejecutar comandos ADB destructivos sin identificar el paquete exacto, explicar el riesgo y obtener aprobación del usuario.

## Reglas para cualquier asistente que continúe el proyecto

- Trabajar exclusivamente en `bot-seguridad/philips-retro-os`; no crear otro repositorio ni tocar otros bots.
- Leer esta guía, el README, MainActivity, AndroidManifest, app/build.gradle, workflow y manifiesto OTA antes de modificar.
- Mantener Java/Android nativo y el estilo actual del launcher, salvo que el usuario pida otra cosa.
- No cambiar `applicationId`, la firma estable ni los secretos.
- Incrementar versión en cada publicación estable.
- No decir que una compilación o actualización terminó hasta comprobar GitHub Actions, la Release y el manifiesto OTA.
- Para el problema HOME, distinguir entre el launcher predeterminado de Android y una tecla física interceptada por el firmware.
- Explicar los límites de Android con honestidad y priorizar una ruta de recuperación segura.
