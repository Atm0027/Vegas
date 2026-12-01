<div align="center">

<img src="assets/ic_launcher-playstore.png" alt="Icono de Vegas" width="160" />

# Vegas

### Reproductor de música personal para Android y Windows

[![Última versión](https://img.shields.io/github/v/release/Atm0027/Vegas?label=%C3%BAltima%20versi%C3%B3n&style=for-the-badge&labelColor=0d1117)](https://github.com/Atm0027/Vegas/releases/latest)
[![Licencia: GPL-3.0](https://img.shields.io/badge/licencia-GPL--3.0-blue?style=for-the-badge&labelColor=0d1117)](LICENSE)

<a href="https://github.com/Atm0027/Vegas/releases/latest/download/Vegas-Android.apk"><img alt="Descargar para Android" src="https://img.shields.io/badge/Descargar-Android%20(APK)-3DDC84?style=for-the-badge&logo=android&logoColor=white&labelColor=0d1117" /></a>
<a href="https://github.com/Atm0027/Vegas/releases/latest/download/Vegas-Windows.msi"><img alt="Descargar para Windows" src="https://img.shields.io/badge/Descargar-Windows%20(MSI)-0078D4?style=for-the-badge&logoColor=white&labelColor=0d1117" /></a>

</div>

> [!IMPORTANT]
> Vegas es un **proyecto personal**, hecho para uso propio y compartido tal cual, sin soporte ni compromiso de mantenimiento. Es una **versión modificada de [Metrolist](https://github.com/MetrolistGroup/Metrolist)** y no está afiliada a Metrolist, YouTube ni Google.

## Qué es

Vegas es un cliente de YouTube Music escrito en Kotlin con Material 3. Parte de Metrolist y cambia el enfoque hacia un uso personal y sencillo:

- **Sin cuenta por defecto.** Biblioteca, listas y «Me gusta» se guardan en el dispositivo. La cuenta de Google es opcional y solo sirve para reproducir canciones con restricción de edad; no se sincroniza nada con ella.
- **App de escritorio para Windows** (módulo `desktop`, Compose Multiplatform) con su propio reproductor (FFmpeg), descargas y modo sin conexión.
- **Sincronización móvil ↔ PC en la red de casa** (módulo `synccore`): emparejamiento, HTTPS en la LAN y descubrimiento por mDNS, sin servidores externos.
- **Descargas y modo sin conexión**, listas propias y mejoras de reproducción (recuperación de cortes, elección de cliente de streaming).
- **API local de control** en el PC (puerto 47322, con token) para manejar la reproducción desde otras apps de casa.
- Nombre, icono y textos propios: la marca Metrolist solo aparece en los créditos.

## Descargar e instalar

Todas las versiones están en **[Releases](https://github.com/Atm0027/Vegas/releases/latest)**. Cada una trae dos archivos:

| Plataforma | Archivo | Requisitos |
|---|---|---|
| 📱 Android | [`Vegas-Android.apk`](https://github.com/Atm0027/Vegas/releases/latest/download/Vegas-Android.apk) | Android 8.0 o superior |
| 💻 Windows | [`Vegas-Windows.msi`](https://github.com/Atm0027/Vegas/releases/latest/download/Vegas-Windows.msi) | Windows 10 u 11 de 64 bits |

Los enlaces de la tabla descargan siempre la última versión.

### Android

1. Desde el móvil, descarga [`Vegas-Android.apk`](https://github.com/Atm0027/Vegas/releases/latest/download/Vegas-Android.apk).
2. Ábrelo desde la notificación de descarga o desde la app **Archivos**.
3. La primera vez, Android avisa de que tu navegador no puede instalar apps. Pulsa **Ajustes**, activa **Permitir de esta fuente** y vuelve atrás. (En algunos móviles está en Ajustes → Aplicaciones → Acceso especial → *Instalar apps desconocidas*.)
4. Pulsa **Instalar**. Si Google Play Protect muestra un aviso, elige **Más detalles → Instalar de todas formas**: sale con cualquier app que no viene de Play Store.
5. Abre Vegas. No hace falta cuenta: la biblioteca y las listas se guardan en el móvil.

**Actualizar:** descarga el APK nuevo e instálalo encima. Se conservan tus listas, descargas y ajustes.

### Windows

1. Descarga [`Vegas-Windows.msi`](https://github.com/Atm0027/Vegas/releases/latest/download/Vegas-Windows.msi).
2. Ábrelo. Si aparece **«Windows protegió su PC»** (SmartScreen), pulsa **Más información → Ejecutar de todas formas**. Sale porque el instalador no está firmado con un certificado de pago, no porque tenga nada malo.
3. El instalador no pide permisos de administrador: se instala solo para tu usuario en `%LOCALAPPDATA%\Vegas` y crea accesos en el menú Inicio y en el escritorio.
4. La primera vez, si el Firewall de Windows pregunta, permite Vegas en **redes privadas** (lo usa para sincronizarse con el móvil).

**Actualizar:** abre el MSI nuevo; sustituye la versión anterior y conserva tus datos de `%APPDATA%\Vegas`.

<details>
<summary>Windows Defender bloquea o borra el instalador</summary>

Algunos antivirus marcan como sospechosos los instaladores creados con `jpackage` (Java) que no llevan firma de pago. Es un falso positivo conocido. Si te pasa:

1. Comprueba que el archivo es el original: en PowerShell, `Get-FileHash .\Vegas-Windows.msi` debe dar el mismo SHA-256 que `SHA256SUMS.txt` de la versión.
2. Recupéralo en **Seguridad de Windows → Protección antivirus y contra amenazas → Historial de protección → Restaurar**.
3. Si quieres, excluye la carpeta de Vegas en PowerShell como administrador:

   ```powershell
   Add-MpPreference -ExclusionPath "$env:LOCALAPPDATA\Vegas"
   ```

Solo hazlo si el archivo viene de la página de Releases de este repositorio.
</details>

<details>
<summary>¿Es seguro? ¿Por qué no está en Google Play?</summary>

- El código de cada versión está en este repositorio, en la etiqueta con su número, y los archivos los compila GitHub Actions a partir de ese código ([workflow](.github/workflows/publicar.yml)).
- Google Play no admite apps que reproducen YouTube sin la API oficial, así que ningún cliente de este tipo está allí.
- Vegas no tiene publicidad ni rastreo. La cuenta de Google es opcional y solo sirve para canciones con restricción de edad.
</details>

## Estructura

| Módulo | Qué contiene |
|---|---|
| `app` | App de Android. Un único flavor, `personal` (sin servicios de Google ni actualizador). |
| `desktop` | App de Windows (Kotlin/JVM + Compose Multiplatform), instalador MSI. |
| `synccore` | Protocolo de sincronización compartido entre móvil y PC. |
| `innertube` | Acceso a YouTube Music (heredado de Metrolist). |
| `docs/vegas` | Documentación de la app de Windows y de la API de control. |

## Compilar

Requisitos: JDK 21 y Android SDK (para la app de Android).

```bash
# Android (flavor personal, depuración)
./gradlew :app:assemblePersonalDebug

# Windows
./gradlew :desktop:run          # abrir sin instalar
./gradlew :desktop:packageMsi   # instalador en desktop/build/compose/binaries/main/msi/

# Tests
./gradlew :importcore:test :synccore:test :desktop:test :app:testPersonalDebugUnitTest
```

Para publicar una versión (APK firmado y MSI en Releases), ver [docs/vegas/publicar.md](docs/vegas/publicar.md).

Last.fm permanece desactivado en la compilación personal: no se empaquetan `LASTFM_API_KEY` ni `LASTFM_SECRET` en el APK. Más detalles del escritorio en [docs/vegas/escritorio.md](docs/vegas/escritorio.md).

## Aviso legal

- Vegas **no está afiliada, patrocinada ni respaldada** por YouTube, Google LLC, Metrolist Group LLC ni ninguna de sus filiales. Todas las marcas pertenecen a sus dueños.
- Vegas accede a YouTube Music sin la API oficial, lo que va contra las Condiciones de servicio de YouTube. Úsala bajo tu responsabilidad y respeta los derechos de autor del contenido que escuches o descargues.
- El software se ofrece **sin ninguna garantía**, según la licencia GPL-3.0.

## Licencia y créditos

Vegas se distribuye bajo la **GNU General Public License v3.0**; el texto completo está en [LICENSE](LICENSE).

Es una obra derivada de **[Metrolist](https://github.com/MetrolistGroup/Metrolist)** (GPL-3.0), de [Mo Agamy](https://github.com/mostafaalagamy) y sus colaboradores, modificada desde octubre de 2026. El historial de git conserva todos los cambios de Metrolist y los de Vegas, con sus autores y fechas. Se mantienen los avisos de copyright de los archivos originales.

Gracias también a los proyectos y personas que Metrolist ya reconocía: [z-huang](https://github.com/z-huang), [Malopieds](https://github.com/Malopieds), [DD3Boh](https://github.com/DD3Boh), [mikooomich](https://github.com/mikooomich), [Better Lyrics](https://better-lyrics.boidu.dev), [MusicRecognizer](https://github.com/aleksey-saenko/MusicRecognizer), [zemer-cipher](https://github.com/ZemerTeam/zemer-cipher) y a quienes traducen la app.

Las dependencias de terceros (AndroidX, Media3, Ktor, Coil, JavaCV/FFmpeg, etc.) conservan sus propias licencias, compatibles con GPL-3.0.
