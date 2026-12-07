# PHILIPS RETRO OS — v0.1.0 preview

Launcher Android TV de estética Philips de los años 90, pensado para navegación con el mando a distancia.

## Primera preview

- Interfaz horizontal plateada y oscura.
- Aplicaciones Android TV detectadas automáticamente.
- Navegación mediante D-pad / control remoto.
- Acceso a ajustes y a la pantalla de actualizaciones.
- Entrada HOME para solicitar ser el launcher predeterminado.
- Comprobación manual/al reanudar contra GitHub Releases.

## Compilar

El workflow `.github/workflows/build-apk.yml` compila el APK de prueba al hacer push a `main` o manualmente desde Actions.

El artefacto se llama `philips-retro-os-v0.1.0-preview` y contiene `app-debug.apk`.

## Instalar en Flow TV Stick

1. Descargá el ZIP del artefacto de GitHub Actions desde tu teléfono.
2. Extraé `app-debug.apk`.
3. Transferilo al TV Stick por Wi-Fi con una aplicación de transferencia de archivos.
4. Abrilo desde el gestor de archivos del TV Stick y aceptá la instalación si Flow permite instalar APK externos.
5. Si Android lo solicita, autorizá temporalmente la instalación de apps desconocidas para ese gestor.

## Importante: firma y actualizaciones

Esta primera compilación es una **preview de prueba** firmada con la clave debug de Android. No debe considerarse la instalación definitiva para recibir actualizaciones OTA.

Antes de instalar una versión estable que se actualice sobre sí misma, configuraremos una clave de firma privada y persistente mediante GitHub Actions Secrets. La clave no se guardará en este repositorio público. La versión estable deberá instalarse con esa firma y todas las versiones futuras conservarán la misma clave y el mismo identificador de paquete.

El actualizador consulta GitHub Releases. Para que encuentre una actualización, el repositorio deberá publicar una Release con un APK cuyo nombre incluya `philips-retro`. Android seguirá mostrando su confirmación normal antes de instalar.

## Compatibilidad

Flow puede restringir la instalación de APK externos o la selección de launchers de terceros. La compatibilidad final depende del modelo y firmware exactos del TV Stick.