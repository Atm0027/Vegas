# Publicar una versión de Vegas

El workflow [`publicar.yml`](../../.github/workflows/publicar.yml) compila en GitHub Actions el APK de Android (flavor `personal`, `release`) y el instalador MSI de Windows, y los publica como versión (Release) de GitHub. Se hace solo cada vez que llegan a `main` commits `feat`/`fix`/`perf`/`revert`.

## Preparación, una sola vez: la clave de firma del APK

Android solo actualiza una app si el APK nuevo está firmado con la misma clave que el instalado. Por eso las versiones usan una clave propia, fija, que **no** se sube al repo: vive en los secretos de GitHub.

1. Crea la clave en tu PC (PowerShell; `keytool` viene con el JDK 21). Pide dos contraseñas; usa la misma en ambas si quieres:

   ```powershell
   keytool -genkeypair -v -keystore vegas-release.keystore -alias vegas -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=Vegas"
   ```

2. Guarda `vegas-release.keystore` y sus contraseñas en un sitio seguro **fuera del repo** (gestor de contraseñas y una copia de seguridad). Si la pierdes, quien tenga Vegas tendrá que desinstalarla para instalar la siguiente versión.
3. Conviértela a base64 y cópiala al portapapeles:

   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("vegas-release.keystore")) | Set-Clipboard
   ```

4. En GitHub: **Settings → Secrets and variables → Actions → New repository secret**, crea estos cuatro:

   | Secreto | Valor |
   |---|---|
   | `ANDROID_KEYSTORE_BASE64` | Lo copiado en el paso 3 |
   | `ANDROID_KEYSTORE_PASSWORD` | Contraseña del almacén |
   | `ANDROID_KEY_ALIAS` | `vegas` (o el alias que usaste) |
   | `ANDROID_KEY_PASSWORD` | Contraseña de la clave |

Para firmar en local en vez de en GitHub: copia la clave a `app/keystore/release.keystore` (está en `.gitignore`), define `STORE_PASSWORD`, `KEY_ALIAS` y `KEY_PASSWORD` y ejecuta `./gradlew :app:assemblePersonalRelease`.

> El APK de versión se instala como **Vegas** (`dev.alextorres.vegas`). La compilación de depuración (`dev.alextorres.vegas.debug`, «Vegas Debug») es otra app: pueden convivir en el mismo móvil.

## Publicar

Es automático: basta con fusionar en `main` (por ejemplo, aceptar una PR).

1. En cada push a `main`, el workflow calcula la versión a partir de los commits desde la última etiqueta (`feat:` sube la minor, `fix:`/`perf:`/`revert:` la patch, `!` o `BREAKING CHANGE:` la major). Si solo hay `docs`, `ci`, `chore`, `test`…, no publica nada.
2. Si toca versión nueva, compila el APK firmado y el MSI (tarda unos 10–15 minutos), crea la etiqueta `vX.Y.Z-N` sobre ese commit y publica la versión en **Releases** como «Latest», con:
   - `Vegas-Android.apk` y `Vegas-Windows.msi` (nombres fijos, para que los enlaces de «última versión» del README sirvan siempre),
   - `SHA256SUMS.txt`,
   - notas generadas con [`plantilla-notas-version.md`](../../.github/plantilla-notas-version.md) y la lista de `feat`/`fix` desde la etiqueta anterior.
3. Si algo falla, la versión no se publica: relanza el workflow desde **Actions** (si la versión ya existe, sustituye los archivos).

Para forzar una versión concreta sigue funcionando la vía manual: `./gradlew publicarVersion` crea la etiqueta en local y `git push origin <etiqueta>` lanza la misma publicación. `./gradlew :app:imprimirEtiqueta` muestra qué etiqueta tocaría sin crearla.

## Comprobar sin publicar

- **Actions → Publicar Vegas → Run workflow** compila los dos archivos y los deja como artefactos del workflow, sin crear versión.
- Las PR que tocan el empaquetado (`app/build.gradle.kts`, `desktop/build.gradle.kts`, `buildSrc/`, `gradle/` o el propio workflow) lo ejecutan solas.

## Notas

- **Versión de Windows:** `1.2.<número de commits>` (ver `desktop/build.gradle.kts`); sube sola con cada commit, así el MSI nuevo siempre sustituye al anterior.
- **Aviso de SmartScreen y Defender:** el MSI no lleva firma Authenticode. Firmarlo exige un certificado de pago; mientras tanto el README explica cómo instalar igualmente.
- **Capturas:** el README no tiene capturas todavía. Si se añaden, van en `assets/capturas/` y se enlazan en la sección «Descargar e instalar».
