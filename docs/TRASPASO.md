# Traspaso de Celander (al día 2026-12-19)

Léelo junto a `CLAUDE.md`; inventario de funciones en `docs/FUNCIONES.md`. El traspaso anterior (hasta 2026-12-01, muy desfasado, con arquitectura de cuentas y lista de privacidad) está en `docs/archivo/`.

## Estado
- Rama de trabajo y de push: **`ce/estilo-ce`** (repo `CactusRitter/Celander`, `origin`; `upstream` es de Jonathan: nunca push, y no tocar su `main`).
- Publicada: **3.1.0** (versionCode 30, release `v3.1.0`, 2026-12-19); antes 3.0.0 y 2.5.4. Hay avisos al instante (push de calendario, 2.5.0/2.5.1) y entrada desde otras apps/.ics (2.5.0).
- 3.0.0/3.1.0: copia de seguridad desde **CeKit** (submódulo `android/CeKit`), orden común de Ajustes, `SlidingPill` en la píldora inferior, menú ☰ solo con su botón.
- **Sin publicar** (CHANGELOG): el aviso de actualización decía siempre «Cenotes…»; ahora pone el nombre de la propia app. Publicar solo cuando César o Ce Líder lo digan.

## A confirmar con César (venían del traspaso viejo; no hay constancia de que se cerraran)
- Pruebas en el S26 con cuentas reales: login Microsoft, series con ocurrencias movidas, cambios hechos en Google Calendar web llegando en ≤60 s, widgets.
- Push con Microsoft (`mscal`) y renovación a las 24 h; qué 2 calendarios de Google dan 400 en `watch` (quedan en sondeo).
- Temas Retro 98, Paper y AMOLED, y fondo único con ×1, sin revisar.
- Verificación final de la lista de privacidad (`Ce/docs/CELANDER-PRIVACIDAD.md`): leer código y manifiesto.

## Decisiones de César que siguen valiendo
- Publicar por lotes. Yahoo descartado. Conflicto con el servidor: gana lo local.
- Datos reales de César (evento «Quedada con Gloria»): no tocar; para probar, evento propio que se crea y se borra.
- Si se activa R8: copiar la regla `-keep` de `InputMerger` de WorkManager de Cenotes (4289ccb) o los widgets quedan cargando (Cenotes y Cemail ya la llevan).
- Gradle siempre desde `android/` con salida recortada. Emulador/S26/tableta con turno (`emu-lock.ps1 acquire Celander`), `ANDROID_SERIAL` siempre; OPPO no. Normas en `Ce/CLAUDE.md`.
- Informar a «Ce Líder» (≤6 líneas) al cerrar cada bloque. Textos en en/es/de (alemán «du»).
