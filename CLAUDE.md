# Celander

App de calendario para Android de **Jonathan** (cuenta GitHub `allurecha`). Forma parte de las apps «Ce» de César Caballero y Jonathan, junto con **Cemail** y **Cenotes**: comparten el mismo diseño y deben parecer una sola familia. Celander es **el origen del diseño de cristal**; Cemail y Cenotes lo han ido ampliando.

- Repositorio de César: https://github.com/CactusRitter/Celander (fork del de Jonathan, https://github.com/allurecha/celander-app, que también aloja la web en la raíz: `index.html`, `datenschutz.html`). La app está en `android/`.
- Paquete: `com.celander.app` · versión 2.4.5 (versionCode 23) · minSdk 26 · targetSdk 37
- Kotlin + Jetpack Compose (Material 3) · Room · Haze (cristal) · widgets. Versiones en `android/gradle/libs.versions.toml`.
- Código en `android/app/src/main/java/com/celander/app/`; el sistema de diseño está en `designsystem/` (`Glass.kt`, `Theme.kt`, `Tokens.kt`, `GlassSheet.kt`, `Controls.kt`, `Motion.kt`…).

## Repositorio y acceso (cambiado el 2026-11-17)
- César ha hecho un **fork propio**: https://github.com/CactusRitter/Celander (público; `origin`, permiso ADMIN). El repositorio original de Jonathan (`allurecha/celander-app`) es `upstream`, solo lectura. César quiere desarrollar Celander por su cuenta, como Cemail y Cenotes, sin depender de Jonathan; Jonathan puede añadirse como colaborador cuando se quiera.
- `main` del fork es de César: vale la norma de la familia Ce (commits en `main` del fork, «Sin publicar» en el changelog, versiones y *releases* solo cuando César o la sesión Ce lo digan). Mientras se rehace la app se puede trabajar en ramas `ce/…` y fusionarlas.
- **No hagas push ni abras PRs a `upstream`** (el repositorio de Jonathan) sin que César lo pida. Los PRs a Jonathan, si los hay, los decide César.
- Trabajo pendiente de independizar: firma propia de la app (`celander-release.jks`, como Cenotes; copia en `G:\Mi unidad\Ce Apps\Común\`), proyecto propio de Google Cloud y cliente OAuth Android con ese SHA-1 (Calendar/Tasks, como se hizo para Cemail), y web y política de privacidad propias (la actual es de Jonathan, en `allurecha.github.io/celander-app`). No tocar la web hasta decidirlo con César.
- Este `CLAUDE.md` no está en el repositorio hasta que se haga commit; hazlo en el fork cuando esté bien.

## Rol de esta sesión
Es una de las sesiones de app de la familia Ce. La **sesión líder Ce** (carpeta `D:\cesar\Documents\Claude Projects\Ce`) coordina a todas: lo que ella te diga viene de César. Lee `D:\cesar\Documents\Claude Projects\Ce\CLAUDE.md` y `D:\cesar\Documents\Claude Projects\Ce\docs\ECOSYSTEM.md` (qué se comparte, formato de avisos y registro de cambios). Cuenta a la líder (con `SendMessage`) lo relevante que descubras o cambies.

## Normas de la familia Ce (resumen; vale el `CLAUDE.md` de Ce)
- **Publicar por lotes**: los retoques se acumulan (commits y «Sin publicar» en el changelog) y se publica una versión solo cuando César o la sesión Ce lo digan. Fallo grave sí, al momento.
- **Probar en el emulador** `emulator-5554` con `ANDROID_SERIAL=emulator-5554` siempre antes de `installDebug` o tests instrumentados (actúan sobre todos los dispositivos conectados). Dispositivos reales: ver el apartado «Dispositivos reales» al final.
- **Idiomas**: ningún texto visible en el código; todo en `values`, `values-es` y `values-de` a la vez (alemán con «du»).
- **Diseño**: usar el sistema de diseño; no inventar colores, radios ni animaciones. Si falta algo, se añade al sistema común de todas las apps.
- Sin gastar dinero. Sin compatibilidad hacia atrás obligatoria, pero nunca perder datos de usuario.
- APK de cada versión en `G:\Mi unidad\Ce Apps\Celander\Celander-x.y.z.apk`.

## Comandos actuales (Windows)
- `android/local.properties` (ignorado por git): `sdk.dir=C:/Users/cesar/AppData/Local/Android/Sdk` (barras normales). Compilar: `cd android && ./gradlew.bat :app:assembleDebug` (JDK 17).
- Emulador SIEMPRE SIN VENTANA: `powershell -NoProfile -ExecutionPolicy Bypass -File android\scripts\emulator.ps1 start|stop|shot out.png` (con turno de `emu-lock`); nunca `emulator.exe` a mano ni `-gpu host`.
- Instalar SIEMPRE con `adb -s emulator-5554 install -r android/app/build/outputs/apk/debug/app-debug.apk` (hay dispositivos reales conectados). Plan: `docs/PLAN.md`. «Primer trabajo» y comandos probados en detalle: `docs/HISTORIAL.md`.

## Normas comunes de todas las apps Ce
Normas, ahorro de tokens, dispositivos reales, turnos (`emu-lock.ps1 acquire Celander`), burn-in, informes a la líder, nube e inventario: `D:\cesar\Documents\Claude Projects\Ce\CLAUDE.md` y `D:\cesar\Documents\Claude Projects\Ce\docs\AHORRO.md` (léelos al empezar). Estado y pendientes de esta app: `docs/TRASPASO.md`. Inventario de funciones: `docs/FUNCIONES.md` y `CeKit/docs/FUNCIONES.md` (actualizar en el mismo commit que cambie una función). Material movido de este archivo: `docs/HISTORIAL.md`.
