# Publicar una versión de Vegas

El workflow [`publicar.yml`](../../.github/workflows/publicar.yml) compila en GitHub Actions el APK de Android (flavor `personal`, `release`) y el instalador MSI de Windows, y los deja en un **borrador** de versión (Release). Nada se publica hasta que lo apruebas en GitHub.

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

1. Fusiona los cambios en `main`. El workflow [`etiquetar.yml`](../../.github/workflows/etiquetar.yml) («Etiquetar versión») calcula la etiqueta `vX.Y.Z-N` a partir de los commits (`feat:` sube la minor, `fix:`/`perf:`/`revert:` la patch, `!` la major), la sube y lanza «Publicar Vegas» para ella. Si desde la última versión solo hay `docs:`, `chore:`, `ci:`… no crea versión. Ojo: con «Squash and merge» manda el título de la PR, así que debe empezar por `feat:` o `fix:`.

   También se puede etiquetar a mano, como antes:

   ```bash
   ./gradlew publicarVersion   # crea la etiqueta vX.Y.Z-N
   git push origin --tags
   ```

2. Al llegar la etiqueta, el workflow compila el APK y el MSI (tarda un rato) y crea un borrador en **Releases** con:
   - `Vegas-Android.apk` y `Vegas-Windows.msi` (nombres fijos, para que los enlaces de «última versión» del README sirvan siempre),
   - `SHA256SUMS.txt`,
   - notas generadas con [`plantilla-notas-version.md`](../../.github/plantilla-notas-version.md) y la lista de `feat`/`fix` desde la etiqueta anterior.
3. Revisa el borrador: instala el APK en el móvil y el MSI en el PC, retoca las notas si hace falta y pulsa **Publish release**.

Si el workflow falla, se puede relanzar desde **Actions**; si el borrador ya existe, sustituye los archivos.

## Comprobar sin publicar

- **Actions → Publicar Vegas → Run workflow** compila los dos archivos y los deja como artefactos del workflow, sin crear versión.
- Las PR que tocan el empaquetado (`app/build.gradle.kts`, `desktop/build.gradle.kts`, `buildSrc/`, `gradle/` o el propio workflow) lo ejecutan solas.

## Notas

- **Versión de Windows:** `1.2.<número de commits>` (ver `desktop/build.gradle.kts`); sube sola con cada commit, así el MSI nuevo siempre sustituye al anterior.
- **Aviso de SmartScreen y Defender:** el MSI no lleva firma Authenticode. Firmarlo exige un certificado de pago; mientras tanto el README explica cómo instalar igualmente.
- **Capturas:** el README no tiene capturas todavía. Si se añaden, van en `assets/capturas/` y se enlazan en la sección «Descargar e instalar».
