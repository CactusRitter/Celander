# Celander: funciones

Inventario de lo que la app YA hace (2026-11-27). Mirarlo antes de proponer o programar algo; actualizarlo en el mismo commit que añada, cambie o quite una función. Sacado del código y los changelogs, sin probar en dispositivo.
Rutas relativas a `android/app/src/main/java/com/celander/app/`. Lo compartido: `CeKit/docs/FUNCIONES.md`.

## Calendario
- Día, Semana, Mes, Año, Agenda; salto a fecha (calendar/); cajón con calendarios visibles y cuentas
- Búsqueda con rango de fechas y crear desde la búsqueda (search/); atajos de teclado (calendar/KeyboardShortcuts.kt)

## Eventos y tareas
- Evento: todo el día, repetición y series, varios recordatorios (event/); ficha con `ActionPill` de CeKit abajo (Editar, Duplicar, Compartir, Eliminar) y los detalles desplazándose encima (event/EventDetailSheet.kt); sin Editar ni Eliminar en calendarios de solo lectura
- Cambiar de calendario: dentro de una cuenta de Google se mueve el mismo evento (`events.move`, sin correo a los invitados); en Microsoft se crea en el otro y se borra en el primero (event/EventRepository.kt). El color propio de un evento es solo de este dispositivo
- Lugar con sugerencias y abrir en el mapa (event/PlaceSearch.kt); compartir como texto o .ics (event/EventSharing.kt)
- Tareas por grupos, alta rápida, mostrar hechas (task/); sincronizadas con Google Tasks (task/google/): cada minuto con la app abierta, cada 15 con ella cerrada, y al salir se envía lo pendiente
- Tareas que se repiten: solo existe la abierta; al marcarla (app, widget, notificación o Google Tasks) se crea la siguiente y al deshacer se quita; lo marcado en Google se atiende en la siguiente consulta pasados 30 s, por si otro dispositivo con Celander ya la está creando (task/TaskCompletion.kt, core/recurrence/TaskRepeat.kt)
- Línea `[Celander: cada semana, lun y jue · 18:30 · aviso 10 min]` al final de la nota guardada (base de datos, Google y copia): repetición, hora, avisos y lugar (`al llegar a Spar · 47.07,15.44 · 150 m`); siempre en español; `Task.note` va sin ella (core/googletasks/TaskLine.kt)
- Tareas que avisan en un lugar (notifications/TaskPlaces.kt sobre `places` de CeKit; campo en event/EditorPlace.kt): cada vez que se llega o se sale hasta hacerla, con una hora de descanso; con fecha, solo desde ese día. La salida se confirma con una lectura nueva de la ubicación (CeKit) y sin confirmar no hay aviso ni descanso

## Cuentas y orígenes
- Google Calendar, Microsoft, suscripción .ics por URL, calendario local, importar/exportar .ics (account/, core/ical/)
- Cumpleaños de contactos de Google, opcional (account/google/BirthdayEvents.kt)
- Envío de cambios (account/AccountSync.kt, decisiones en account/EventSend.kt): clave fija por evento nuevo para no duplicar si se pierde la respuesta (id en Google, `transactionId` en Microsoft); si el evento cambia mientras se envía, se envía otra vez; un borrado espera 10 s por «Deshacer»
- Cambios que la cuenta no acepta: se apartan (se reintentan una vez al día, al volver a editar o con «Reintentar»), se avisan al abrir la app (calendar/AccountNotice.kt) y se ven en la página de la cuenta, con «Volver a lo que hay en la cuenta»; si el evento cambia en el servidor, gana el servidor
- Avisos que Google no admite (fuera de 0 a 40320 minutos, más de cinco) viajan en `extendedProperties.private.celanderReminders`
- Avisos al instante (push/): Google y Microsoft despiertan el móvil por FCM; las ráfagas se juntan (mínimo 10 s entre sincronizaciones por cuenta, ninguna queda sin atender); calendarios que Google no deja vigilar se saltan 30 días y quedan en sondeo

## Desde otras apps (intake/)
- Calendario del sistema para cualquier app: INSERT / EDIT sin id de eventos (título, lugar, descripción, inicio, fin, todo el día, RRULE, EXTRA_EMAIL como línea «Invitados») abre el editor, con aviso de lo que hay a esa hora
- Abrir .ics (text/calendar, content o file): revisión con calendario y recordatorios; mismo UID = actualizar (respeta SEQUENCE), CANCEL = borrar con confirmación (evento o una fecha), varios = lista; máx. 1 MB y 100 entradas; REPLY no se importa
- El UID original y SEQUENCE viajan con el evento al servidor (Google `extendedProperties.private`, Microsoft propiedad extendida `celanderInvite`): se reconocen en otro dispositivo o tras reinstalar
- Sin UID (INSERT): si hay uno visible con el mismo título normalizado y mismo inicio (todo el día: misma fecha), el editor avisa «Ya está en tu calendario» con «Abrir evento»; no bloquea
- Extra `com.celander.app.extra.ICS` (texto del .ics en el INSERT): manda sobre los extras estándar

## Avisos y accesos
- Notificaciones con posponer y aviso si falta permiso de alarma exacta (notifications/); recordatorios por defecto. Si faltan menos de 5 minutos, la alarma se pone como despertador (`setAlarmClock`) para que el móvil no la retrase
- 5 widgets: mes, día, año, agenda, tareas (widget/); atajos: evento, tarea, agenda

## Ajustes y datos
- Apariencia (kit), calendario por defecto, duración, semana, formato de hora, vista inicial
- Copia .zip manual (settings/Backup.kt), con todos los avisos y los colores de calendarios y eventos locales; Diagnóstico y actualizaciones (kit); datos de ejemplo solo en depuración

## No tiene
Recibir «Compartir» (SEND) de otras apps, invitados/responder invitaciones, tiempo o trayecto, resumen diario, bloqueo con huella, tile, Wear OS, copia automática.
