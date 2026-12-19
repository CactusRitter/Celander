# Material movido desde CLAUDE.md (2026-12-19), tal cual

## Primer trabajo (acordado con César el 2026-11-17)
1. **Estudiar** cómo funciona el cristal de Celander (Haze, capas `GlassLayers`, `GlassTokens`, `softShadow`, tokens) y compararlo con las versiones de Cenotes y Cemail (`ui/glass/*`, `ui/theme/Skin.kt`, `Theme.kt` en cada repo). Idea de César: un **«Glass V2»** común a las tres apps.
2. Hacer que el proyecto compile y arranque en el emulador (comandos en `android/`; ver `android/scripts/preview.sh`; Windows: `gradlew.bat`). Anotar aquí los comandos que funcionen.
3. Plan para llevar a Celander lo de Cenotes y Cemail (actualizaciones en la app con barra de progreso, copias de seguridad, selección, `TopScrim`, diseños alternativos…), sin tocar código hasta que la líder confirme el plan con César.

## Comandos que funcionan (Windows, probado 2026-11-17)
- `android/local.properties` (ignorado por git): `sdk.dir=C:/Users/cesar/AppData/Local/Android/Sdk` (barras normales; con `\` falla con «El nombre de archivo… no son correctos»).
- Compilar: `cd android && ./gradlew.bat :app:assembleDebug` (JDK 17; la primera vez ~5 min).
- Emulador: SIEMPRE SIN VENTANA (orden de César, 2026-11-21): `powershell -NoProfile -ExecutionPolicy Bypass -File android\scripts\emulator.ps1 start` (lleva `-no-window -gpu swiftshader_indirect`), `stop` y `shot out.png`; con turno de `emu-lock`. NUNCA lanzar `emulator.exe` a mano ni con `-gpu host` (abre ventana) ni usar `window` salvo que César lo pida. Si adb se cuelga: `stop` y `start` de nuevo.
- Instalar SIEMPRE con `adb -s emulator-5554 install -r android/app/build/outputs/apk/debug/app-debug.apk` (hay dos dispositivos reales conectados). `scripts/preview.sh` es de macOS.
- Plan por fases (borrador): `docs/PLAN.md`.

## Ahorro de tokens (norma de César para todas las apps Ce)
Lee `D:\cesar\Documents\Claude Projects\Ce\docs\AHORRO.md`: subagentes para leer/comparar/buscar (resumen de 10-15 líneas), salidas siempre recortadas, mensajes cortos entre sesiones, modelo barato en tareas mecánicas, y mantener `docs/TRASPASO.md` de esta app al día (aviso a César «conviene /clear» al cerrar un bloque grande).

**Informar a la líder:** al cerrar cada bloque, `SendMessage` a «Ce Líder» con un resumen de máximo 6 líneas (qué hiciste y commit, decisiones de diseño que tomaste, qué no probaste, qué le pides a César). César no debe ser el único que se entera.

**Consolas y cuentas:** lo ya hecho (Google Cloud, Entra, claves, webs, dispositivos) está en `D:\cesar\Documents\Claude Projects\Ce\docs\NUBE.md`; mírelo antes de abrir una consola o preguntar a César, y anota allí lo nuevo.

**Reutilizar antes de inventar:** antes de decir «no se puede» o diseñar algo, busca si otra app Ce ya lo resuelve (`Ce/docs/NUBE.md`, `Ce/docs/ECOSYSTEM.md`, `docs/` de las otras apps; un subagente barato con resumen de 5 líneas). Lo que una app ya sabe hacer, las demás lo copian.

## Dispositivos reales y mensajes entre sesiones (César, 2026-11-21: vale sin volver a preguntar)
- Se puede instalar y probar en el **S26** `RFGL107KERL` (`--user 0`) y en la **tableta** `R52Y806MWSP` con `adb -s <serie> install -r` (nunca desinstalar ni borrar datos; nunca `installDebug` ni `connectedAndroidTest` sin `ANDROID_SERIAL`). Con la pantalla SIEMPRE encendida durante la prueba: `adb -s <serie> shell svc power stayon true` y `false` al terminar. El **OPPO** `3B165C00LH900000` es el móvil principal de César: NO tocarlo sin que él lo pida. Correos de prueba: solo entre cuentas propias de César, con asunto de prueba. Si dos sesiones usan el mismo móvil, mirar antes `topResumedActivity` y esperar.
- Enviar mensajes a «Ce Líder» y a las demás sesiones Ce con `SendMessage` está permitido y esperado (resúmenes, preguntas, avisos): no hace falta pedir permiso a César.

## Normas comunes, turnos y traspaso (César, 2026-11-22)
- Las normas de toda la familia Ce están en `D:\cesar\Documents\Claude Projects\Ce\CLAUDE.md`; léelo al empezar. El estado y los pendientes de esta app, en `docs/TRASPASO.md`.
- **Turnos**: emulador, S26 y tableta son de uno solo a la vez: `powershell -NoProfile -ExecutionPolicy Bypass -File "D:\cesar\Documents\Claude Projects\Ce\scripts\emu-lock.ps1" acquire Celander` (añade `-Dev s26` o `-Dev tableta` para esos), y `release Celander` al acabar.
- **Burn-in**: pantalla del móvil encendida solo mientras se prueba; al acabar `stayon false` y `input keyevent KEYCODE_SLEEP`.
- **Sesiones bajo demanda**: la sesión se cierra al terminar la tarea (deja `docs/TRASPASO.md` al día) y se abre otra nueva cuando haga falta.

## Inventario de funciones
`docs/FUNCIONES.md` (y `CeKit/docs/FUNCIONES.md` para lo común): leerlo antes de proponer o programar algo y actualizarlo en el mismo commit que añada, cambie o quite una función.
