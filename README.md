# PHILIPS RETRO OS

Launcher Android TV de estética retro para pantallas CRT 4:3. Navegación con control remoto.

## Versión 0.3.0 preview

- Conserva la interfaz de menú lateral + panel de aplicaciones.
- Comprueba la última GitHub Release al iniciar y cada seis horas.
- Muestra un indicador NUEVO en «Actualizar» si hay una versión más reciente.
- Permite descargar y pasar el APK al instalador de Android.
- Comprueba que el APK sea de la misma variante/paquete antes de instalar.
- Incluye la acción «Usar PHILIPS RETRO como inicio (HOME)» mediante Android RoleManager o ajustes del sistema.

## Actualizador

El cliente consulta:
`https://api.github.com/repos/bot-seguridad/philips-retro-os/releases/latest`

Una publicación estable debe incluir un asset APK adjunto. Android siempre puede pedir confirmación para instalar.

## Firma estable requerida

Las previews de GitHub Actions usan el paquete `com.philips.retroos.debug` y la firma debug efímera de CI. No son la base de las actualizaciones OTA.

La primera versión estable usa el paquete `com.philips.retroos`. Antes de publicar el primer tag `v0.3.0`, crear una clave privada persistente y guardar estos valores en Settings → Secrets and variables → Actions:

- `ANDROID_KEYSTORE_BASE64`: keystore JKS codificado en Base64.
- `ANDROID_KEYSTORE_PASSWORD`: contraseña del keystore.
- `ANDROID_KEY_ALIAS`: alias de la clave.
- `ANDROID_KEY_PASSWORD`: contraseña de la clave.

No subir el archivo JKS ni contraseñas al repositorio público. Una vez publicada e instalada la primera versión estable firmada, las siguientes Releases deben usar exactamente la misma clave, applicationId y versionCode creciente. El usuario tendrá que instalar esa primera versión estable una vez; a partir de ella podrá actualizar desde el menú.

## Publicar una versión

Actualizar versionCode/versionName en `app/build.gradle`, crear y enviar un tag como `v0.3.1`. GitHub Actions compila el APK firmado y lo adjunta a la Release. El launcher lo detectará en la siguiente comprobación.

## Compatibilidad

Flow puede restringir la selección de un launcher de terceros o la instalación de paquetes. El botón HOME solicita el rol oficial de Android cuando el firmware lo admite; si el operador lo bloquea, la selección no será posible desde la aplicación.
