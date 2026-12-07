# PHILIPS RETRO OS — GUÍA MAESTRA PARA CONTINUAR EL PROYECTO

Esta guía conserva el contexto técnico y operativo para retomar el desarrollo desde otro chat sin depender de conversaciones anteriores.

## 1. Identidad y ubicación del proyecto

- Nombre: PHILIPS RETRO OS.
- Tipo: launcher nativo para Android TV / TV Stick, con estética de televisor Philips retro y uso con control remoto.
- Repositorio único: https://github.com/bot-seguridad/philips-retro-os
- Rama de trabajo y publicación: `main`.
- No crear otro repositorio, no clonar el proyecto en otro producto y no modificar otros bots o aplicaciones.
- Aplicación Android estable: `com.philips.retroos`.
- Lenguaje: Java.
- Gradle: 8.7 en GitHub Actions.
- JDK: 17.
- compileSdk: 35.
- minSdk: 23.
- targetSdk: 28 (mantenido por compatibilidad con TV Stick antiguos).

## 2. Archivos esenciales

| Archivo | Función |
|---|---|
| `app/src/main/java/com/philips/retroos/MainActivity.java` | Interfaz, navegación DPAD, apps, ajustes, HOME y actualizador |
| `app/src/main/AndroidManifest.xml` | Registro de la app como launcher y receptor de intents |
| `app/build.gradle` | applicationId, versión, SDK y firma |
| `.github/workflows/build-apk.yml` | Compila APK estable, verifica firma, publica Release y manifiesto OTA |
| `updates/latest.json` | Versión disponible, URL del APK y notas |
| `README.md` | Resumen del proyecto |
| `docs/CONTINUITY_GUIDE.md` | Esta guía de continuidad |

## 3. Cómo funciona la publicación

Cada push a `main` activa GitHub Actions. El workflow:

1. Configura Java 17, Android SDK y Gradle 8.7.
2. Recupera la keystore estable desde GitHub Secrets.
3. Compila `assembleRelease`.
4. Verifica la firma del APK con `apksigner`.
5. Publica una GitHub Release etiquetada `vX.Y.Z` con `app-release.apk`.
6. Actualiza `updates/latest.json` después de que la Release esté disponible.

Workflow:
https://github.com/bot-seguridad/philips-retro-os/actions

Releases:
https://github.com/bot-seguridad/philips-retro-os/releases

Manifiesto OTA:
https://raw.githubusercontent.com/bot-seguridad/philips-retro-os/main/updates/latest.json

## 4. Reglas críticas de firma y versiones

La instalación estable depende de que todas las versiones futuras usen exactamente:

- `applicationId = com.philips.retroos`
- La misma keystore de producción.
- El mismo alias y contraseñas de firma almacenados en GitHub Secrets.
- Un `versionCode` mayor que el de la versión estable anterior.

Secretos que el workflow espera (ya configurados en el repositorio):

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

No revelar, descargar, regenerar, sobrescribir ni subir al repositorio la keystore o las contraseñas. No cambiar el applicationId ni la firma: eso puede impedir instalar OTA sobre la versión existente.

Los APK de preview/debug usan `com.philips.retroos.debug` y una firma temporal. No sirven como actualización de la versión estable.

## 5. Cómo preparar una nueva actualización

1. Leer el estado actual de `main` y comprobar qué versión está instalada/publicada.
2. Leer los archivos que se van a modificar antes de editar.
3. Modificar solo los archivos necesarios.
4. Incrementar `versionCode` y `versionName` en `app/build.gradle`.
5. Cambiar las notas de versión del workflow en el comando que genera `updates/latest.json`.
6. Crear un commit sobre el HEAD actual de `main`, sin sobrescribir commits nuevos.
7. Esperar GitHub Actions.
8. Verificar que el job `stable-release` terminó con `success`.
9. Comprobar que existe la Release `vX.Y.Z` y que contiene `app-release.apk`.
10. Comprobar que `updates/latest.json` contiene exactamente la versión y URL del APK publicado.
11. Solo entonces informar que la actualización está publicada.

En la app, el usuario entra en **Actualizar**, pulsa **Buscar actualizaciones** y luego **Instalar**. Android puede pedir autorización/confirmación para instalar el paquete.

## 6. Estado de la versión estable actual

- Versión estable actual: **0.4.2 (publicada)**.
- versionCode: 15.
- Release: https://github.com/bot-seguridad/philips-retro-os/releases/tag/v0.4.2
- APK firmado: https://github.com/bot-seguridad/philips-retro-os/releases/download/v0.4.2/app-release.apk
- GitHub Actions terminó con éxito: compilación, verificación de firma, Release y manifiesto OTA.
- `updates/latest.json` fue verificado y apunta a la URL del APK 0.4.2.
- Para la próxima publicación, usar un `versionCode` superior a 15 y acordar la siguiente versión semántica.

## 7. Objetivo actual: acceso rápido con Button Mapper y scroll del mouse

El usuario decidió detener los intentos de deshabilitar Flow. No sugerir borrar datos, deshabilitar Flow, desactivar la interfaz de Android, usar root ni ejecutar ADB para alterar servicios del sistema. Flow y Android deben quedar intactos.

### Button Mapper

- En Ajustes, el botón **ADMINISTRAR FLOW** se reemplaza por **CONFIGURAR BUTTON MAPPER**.
- La app intenta abrir el paquete de Button Mapper `flar2.homebutton`.
- Si no está instalado, ofrece abrir su ficha en Google Play.
- La app no puede elegir automáticamente qué tecla física remapear: el usuario debe abrir Button Mapper, agregar una tecla libre del control remoto y asignar su acción de un solo toque a **Application → PHILIPS RETRO OS**.
- Preferir una tecla libre (por ejemplo, una tecla de color o de aplicación no utilizada) en vez de HOME, para conservar una forma segura de volver al sistema.
- Si Button Mapper solicita permiso de Accesibilidad, explicar que es necesario para detectar las pulsaciones del control y que debe activarlo el usuario desde Android.

### Mouse y desplazamiento vertical

- La lista de Aplicaciones, Multimedia y Favoritos usa un `ScrollView`.
- La versión 0.4.2 agrega manejo de `MotionEvent.ACTION_SCROLL` y `AXIS_VSCROLL` para eventos de clase pointer, desplazando la lista con la rueda del mouse o un gesto vertical de touchpad.
- Probar con una lista que tenga más elementos que el alto visible. Si el scroll sigue sin responder, pedir un video corto mostrando el mouse y la lista, y revisar el source del dispositivo y eventos genéricos recibidos.
- No confundir mover el cursor con desplazar la lista: la solución cubre rueda/gesto de scroll, no convierte el movimiento normal del cursor en scroll.

## 8. Procedimiento de prueba para el usuario

1. Abrir **Ajustes → CONFIGURAR BUTTON MAPPER**.
2. Si Button Mapper no está instalado, pulsar **ABRIR GOOGLE PLAY**, instalarlo y volver al launcher.
3. En Button Mapper, agregar una tecla libre del control remoto.
4. Activar la personalización de esa tecla.
5. Configurar **Single tap → Application → PHILIPS RETRO OS**.
6. Si solicita Accesibilidad, habilitar el servicio desde Ajustes de Android.
7. Probar la tecla asignada. No cambiar HOME al principio.
8. Entrar en **Aplicaciones** y probar la rueda del mouse hacia arriba y abajo. Repetir en Multimedia y Favoritos.
9. Confirmar que Flow y la interfaz de Android siguen intactos.

## 9. Instrucciones para el próximo asistente

Al abrir un chat nuevo, leer esta guía y el estado actual del repositorio antes de responder. No confiar ciegamente en una versión o SHA guardados en una conversación antigua.

- Confirmar el HEAD actual de `main`.
- Leer MainActivity, Manifest, Gradle, workflow, README y latest.json.
- Verificar la última GitHub Release y las ejecuciones de Actions.
- Trabajar directamente en el repositorio existente.
- No crear un proyecto nuevo.
- No tocar otros bots.
- No cambiar la clave de firma, secretos ni applicationId.
- No decir que un APK está listo hasta que la compilación firmada haya terminado correctamente.
- No decir que OTA está lista hasta verificar el manifiesto.
- Para HOME, identificar primero el paquete que Android reconoce y diferenciarlo del comportamiento del botón físico.
- Priorizar soluciones reversibles y explicar los límites del firmware.

## 10. Prompt para continuar desde otro chat

Actuá como desarrollador principal de PHILIPS RETRO OS. Continuá el trabajo directamente sobre el repositorio existente https://github.com/bot-seguridad/philips-retro-os, rama main. No crees otro repositorio ni modifiques otros proyectos.

Antes de editar, leé docs/CONTINUITY_GUIDE.md, README.md, MainActivity.java, AndroidManifest.xml, app/build.gradle, .github/workflows/build-apk.yml y updates/latest.json. Confirmá la versión publicada, el HEAD de main y el estado de GitHub Actions.

Es una aplicación Android TV nativa en Java para un TV Stick y una pantalla CRT 4:3. La app estable usa package ID com.philips.retroos y una keystore persistente guardada en GitHub Secrets. Nunca cambies el applicationId, la firma ni los secretos. Para cada release, incrementá versionCode/versionName y mantené el flujo de publicación de GitHub Actions y OTA.

El problema pendiente es que el botón HOME físico sigue abriendo Flow. La versión estable actual es 0.4.1. Incluye el botón ADMINISTRAR FLOW, que abre App Info de la aplicación principal para revisar si el fabricante permite deshabilitarla. Diferenciá el launcher predeterminado que informa Android de una posible interceptación de la tecla por el firmware. No afirmes que una app normal puede interceptar HOME ni deshabilitar otra app. No uses root o ADB destructivo sin identificar el paquete exacto, explicar el riesgo y pedir autorización.

Seguí desarrollando con cambios concretos, compilables y reversibles. Publicá solo después de verificar que GitHub Actions compiló y firmó el APK, que la Release existe y que updates/latest.json apunta al APK correcto. Explicame qué cambiaste y dame los pasos exactos de prueba en el TV Stick.
