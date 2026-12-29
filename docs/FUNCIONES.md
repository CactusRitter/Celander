# Celander: funciones

Inventario de lo que la app YA hace (revisado contra el código el 2026-12-22). Mirarlo antes de proponer o programar algo; actualizarlo en el mismo commit que añada, cambie o quite una función. Sacado del código, los textos y los changelogs, sin probar en dispositivo.
Rutas relativas a `android/app/src/main/java/com/celander/app/`. Lo compartido: `CeKit/docs/FUNCIONES.md`.

## Navegación y pantalla de inicio
- Cinco vistas: Año, Mes, Día, Agenda y Tareas, en una píldora de iconos abajo; la vista activa lleva una flechita que abre el selector de fecha (calendar/NavigationPill.kt)
- Se puede arrastrar el dedo por la píldora para cambiar de vista, con vibración suave en cada tope (CeKit SlidingPill; calendar/NavigationPill.kt)
- Selector de fecha «Ir a»: años en Año, meses en Mes y Agenda, un calendario en Día; no sale en Tareas (calendar/JumpDateSheet.kt)
- Arriba: ☰ a la izquierda, título del periodo en el centro (se encoge antes de descentrarse), y a la derecha «Hoy», buscar y nuevo evento o tarea (calendar/TopBar.kt)
- «Hoy» solo aparece cuando lo que se ve no incluye hoy; en Tareas nunca (calendar/HomeScreen.kt)
- El «nuevo» de arriba crea una tarea si estás en Tareas, un evento hoy si estás en Agenda, y un evento en el día elegido en las demás vistas (calendar/HomeViewModel.kt)
- Pasar de Año a Mes a Día es acercarse (zoom); Agenda y Tareas se cruzan en horizontal; con «Reducir animaciones» o animaciones del sistema a 0 solo hay fundidos (calendar/HomeScreen.kt)
- Deslizar a los lados cambia de año, de mes, o de día (de semana en Día ancho); un salto lejano (décadas) reancla el paginador en vez de pararse (calendar/PeriodPager.kt)
- Si dejas la app abierta pasada la medianoche, o cambias de zona horaria, el día seleccionado que era «hoy» pasa al nuevo hoy; un día elegido a mano se queda (calendar/HomeViewModel.kt)
- El menú ☰ solo se abre con su botón (no deslizando desde el borde); deslizar sí lo cierra. Lleva las vistas, los calendarios con casilla (agrupados por cuenta, los locales primero), Gestionar calendarios, Cuentas y Ajustes (calendar/HomeDrawer.kt)
- Tarjeta de bienvenida mientras no hay ninguna entrada: «Crear primer evento»; el botón de datos de ejemplo solo en compilaciones de depuración (calendar/WelcomeCard.kt)
- Si algo falla al cargar los datos locales, la pantalla ofrece «Reintentar» (calendar/HomeViewModel.kt)
- Avisos abajo con «Deshacer» o «Ver» (tras guardar algo que cae en otro día, «Ver» salta a ese día) (calendar/HomeViewModel.kt)

## Calendario: vistas
- Año: doce meses pequeños con los días con entradas marcados; 3×4, 4×3 o 6×2 según la forma de la pantalla; toque en un mes abre el mes, pulsación larga en un día abre ese día (calendar/year/YearView.kt)
- Mes: rejilla con números de semana opcionales; las entradas salen como barras que, si la fila tiene altura, se convierten en etiquetas con título, y «+N más» cuando no caben (calendar/month/MonthView.kt)
- Mes: tocar un día abre debajo la lista de ese día; tocar otra vez el mismo día abre la vista Día; pulsación larga en un día crea un evento en él (calendar/HomeViewModel.kt)
- Mes: la lista del día se abre y se cierra arrastrando hacia arriba o abajo, siguiendo al dedo, con efecto de goma si te pasas; también con el botón de cerrar o con «atrás» (calendar/month/DayPanelSwipe.kt)
- Mes en pantalla ancha o apaisada: la lista del día va al lado de la rejilla, con ancho máximo legible (calendar/month/MonthView.kt)
- Día: línea horaria con la hora actual, tarjetas que no se pisan (las solapadas van una al lado de otra) y franja de la semana arriba para saltar de día; al abrir se coloca justo antes de ahora, o en la primera entrada, o a las 8 (calendar/day/DayView.kt)
- Día: pulsación larga en la línea horaria crea un evento en esa franja de 30 minutos; el día en que cambia la hora respeta cuál de las dos «2:00» se tocó (calendar/day/DayView.kt)
- Día: los eventos de todo el día y de varios días van en una banda de barras arriba, plegada tras tres filas con «más»; las tareas sin hora van en la columna de su día (calendar/day/DayView.kt)
- Día en ventana ancha (tableta, plegable desplegado): muestra la semana entera en siete columnas (mínimo 88 dp por columna) y pagina de semana en semana; con menos ancho, un solo día (calendar/day/WeekColumns.kt)
- Agenda: lista continua con cabeceras de día fijas, línea «Ahora» dentro de hoy, tramos sin eventos plegados en una línea («Sin eventos hasta…») y «Nada planeado para hoy» con acción «Nuevo evento» (calendar/agenda/AgendaView.kt)
- Agenda: las tareas abiertas ya vencidas aparecen bajo hoy y se pueden marcar ahí; la agenda abre en el día seleccionado (calendar/agenda/AgendaBuilder.kt)
- Entradas: las pasadas se ven atenuadas y el evento en curso resaltado; la tarea vencida enseña su fecha en rojo; los cumpleaños llevan icono de pastel (calendar/components/ItemRows.kt)
- Teclado (tableta, Chromebook): Ctrl+N nuevo, Ctrl+F buscar, Ctrl+T hoy, Ctrl+←/→ periodo anterior/siguiente (en Agenda, una semana), Ctrl+1 a 5 cambian de vista; Meta+/ los lista; no actúan con una hoja abierta (calendar/KeyboardShortcuts.kt)

## Búsqueda
- Pantalla completa sobre la vista actual: resultados mientras se escribe (pausa de 150 ms), agrupados por día, con el contador; la palabra puede ser un principio de palabra y se ignoran mayúsculas y tildes (search/SearchOverlay.kt)
- Busca en títulos, lugares y descripciones de eventos y tareas; hasta 8 palabras, todas deben coincidir; «zahn» encuentra «Zahnarzt» pero «arzt» no (solo principios de palabra); máximo 300 resultados (search/FtsQuery.kt)
- Una serie sale una vez, en su próxima repetición (o la última si ya acabó); una repetición cambiada con textos propios se busca por ellos (search/SearchRepository.kt)
- Filtros: Todo / Próximos / Pasados y, si hay más de un calendario, chips por calendario (search/SearchOverlay.kt)
- Crear desde la búsqueda: sin resultados ofrece «Crear evento “…”» hoy a la siguiente media hora; las tareas se pueden marcar desde los resultados (search/SearchViewModel.kt)

## Eventos y tareas
- Evento: todo el día, repetición y series, varios recordatorios (event/); ficha con `ActionPill` de CeKit abajo (Editar, Duplicar, Compartir, Eliminar) y los detalles desplazándose encima (event/EventDetailSheet.kt); sin Editar ni Eliminar en calendarios de solo lectura
- El mismo editor sirve para evento y tarea y se puede cambiar de uno a otro al crear; los recordatorios por defecto cambian con el tipo y el calendario mientras no los hayas tocado a mano (event/EditorViewModel.kt)
- Editor: cambios sin guardar piden confirmación solo si los hay, con una franja «¿Descartar los cambios?» dentro de la hoja, también si se toca otra cosa en un widget o un aviso (espera a que se cierre el editor); el borrador sobrevive a girar la pantalla o a que Android cierre la app (event/EditorSheet.kt)
- Editor: fecha y hora con chips que abren selectores dentro de la hoja; la hora se elige con ruedas o escribiéndola («1433», «14:33», «9:07»; en 12 h respeta a. m./p. m.) (calendar/components/PickerGrids.kt)
- Editor: al mover el inicio se mantiene la duración; un final anterior al inicio se corrige solo con un aviso; la duración por defecto de los eventos nuevos se cambia en Ajustes (event/EditorViewModel.kt)
- Editor: color propio de cada evento entre 12 colores (el del calendario por defecto); el color propio es solo de este dispositivo (event/EditorFields.kt)
- Repetición: día, semana (con días), mes (por fecha, n-ésimo día de la semana o último día) o año, con intervalo y final (nunca, fecha, nº de veces); reglas ajenas que el editor no muestra se conservan como «Regla personalizada» (event/EditorRepeat.kt)
- Cambiar o borrar una repetición pregunta si es «Este evento», «Este y los siguientes» o «Todos los de la serie»; los calendarios que no admiten alguna opción la quitan (event/ScopeSheet.kt)
- Recordatorios: hasta 4 por entrada, con opciones comunes o cantidad personalizada; en todo el día, «el mismo día a las 9:00» o «el día anterior a las…»; por defecto distintos para eventos, todo el día y tareas, y propios de cada calendario (event/EditorReminders.kt)
- Si faltan permisos o el canal está apagado, el propio editor lo dice junto a los recordatorios, con «Activar»; el permiso de notificaciones se pide la primera vez que se guarda algo con avisos (notifications/ReminderWarning.kt)
- Borrar un evento no pide confirmación: avisa con «Deshacer», que lo devuelve idéntico (con invitados y videollamada); una repetición borrada dice «Repetición eliminada» (event/EventDetailViewModel.kt)
- Duplicar crea una copia de esa repetición (un solo evento); si el calendario original no admite eventos nuevos, la copia va al de uso habitual (event/EditorViewModel.kt)
- Cambiar de calendario: dentro de una cuenta de Google se mueve el mismo evento (`events.move`, sin correo a los invitados); en Microsoft se crea en el otro y se borra en el primero (event/EventRepository.kt). El color propio de un evento es solo de este dispositivo
- Lugar con sugerencias y abrir en el mapa (event/PlaceSearch.kt); el campo sigue siendo texto libre; sugerencias de Photon/OpenStreetMap desde 3 letras y tras una pausa de 0,4 s, enviando solo el texto y el idioma, nunca la posición (event/PlaceSearch.kt)
- Compartir como texto o .ics (event/EventSharing.kt)
- Tareas por grupos (Vencidas, Hoy, Próximas, Sin fecha; sin fecha, la más nueva arriba), alta rápida arriba, mostrar hechas plegadas (task/TaskGroups.kt)
- Marcar una tarea la deja tachada unos 0,45 s antes de salir de su lista y avisa «“…” hecha» con «Deshacer»; igual desde la app, un widget o una notificación (calendar/HomeViewModel.kt)
- Tareas sincronizadas con Google Tasks (task/google/): cada minuto con la app abierta, cada 15 con ella cerrada, y al salir se envía lo pendiente
- Google Tasks solo guarda la fecha (sin hora); título y notas tienen sus límites y el editor avisa de que el texto es demasiado largo y no deja guardar; las listas de Google solo ofrecen tareas, no eventos (event/EditorSheet.kt)
- Tareas que se repiten: solo existe la abierta; al marcarla (app, widget, notificación o Google Tasks) se crea la siguiente y al deshacer se quita; lo marcado en Google se atiende en la siguiente consulta pasados 30 s, por si otro dispositivo con Celander ya la está creando (task/TaskCompletion.kt, core/recurrence/TaskRepeat.kt)
- Línea `[Celander: cada semana, lun y jue · 18:30 · aviso 10 min]` al final de la nota guardada (base de datos, Google y copia): repetición, hora, avisos y lugar (`al llegar a Súper · 40.42,-3.70 · 150 m`); siempre en español; `Task.note` va sin ella (core/googletasks/TaskLine.kt)
- Tareas que avisan en un lugar (notifications/TaskPlaces.kt sobre `places` de CeKit; campo en event/EditorPlace.kt): cada vez que se llega o se sale hasta hacerla, con una hora de descanso; con fecha, solo desde ese día. La salida se confirma con una lectura nueva de la ubicación (CeKit) y sin confirmar no hay aviso ni descanso
- Lugar de una tarea: buscar dirección, «Estoy aquí» o repetir el de otra; sin permiso de ubicación «todo el tiempo» la tarea lo dice con «Permitir»; se vigilan las tareas abiertas con lugar, la más próxima primero (event/EditorPlace.kt)
- Calendario o lista por defecto distintos para eventos y para tareas; una entrada nueva va al último usado, si no al predeterminado (calendar/data/CalendarsRepository.kt)

## Cuentas y orígenes
- Google Calendar, Microsoft, suscripción .ics por URL, calendario local, importar/exportar .ics (account/, core/ical/)
- Suscripción .ics: de solo lectura, acepta https:// o webcal://, nombre opcional, se vuelve a leer con la sincronización normal; máximo 10 MB por archivo (account/ics/IcsUrlProvider.kt)
- Varias cuentas a la vez; cada cuenta se puede sincronizar a mano («Sincronizar ahora»), volver a iniciar sesión o quitar (se borran sus datos del móvil, en la cuenta no cambia nada) (account/ui/AccountsScreen.kt)
- Foto de la cuenta de Google en la lista de cuentas, que se reintenta tras un fallo (CeKit AccountPhotos; account/ui/AccountsViewModel.kt)
- Sincronización de calendarios: cada 15 minutos con la app cerrada, cada minuto con ella abierta (y al volver a ella si pasaron 30 s), y 3 s después de un cambio local (account/AccountRepository.kt, account/AccountSyncScheduler.kt)
- Cada calendario de una cuenta se muestra u oculta al vuelo desde el cajón, y se activa o desactiva del todo en Gestionar calendarios (lo desactivado no sale en vistas, búsqueda ni como predeterminado; sus avisos siguen llegando) (settings/CalendarsScreen.kt)
- Google Tasks se enciende por cuenta de Google con un interruptor en esa cuenta; al apagarlo se quitan sus listas del móvil (las tareas en Google no se tocan) (account/ui/AccountsViewModel.kt)
- Cumpleaños de contactos de Google, opcional (account/google/BirthdayEvents.kt): calendario propio «Cumpleaños» de solo lectura, rosa, «Ana · 34» si hay año; un evento por contacto y año; se relee como mucho una vez al día; si Google rechaza el permiso, el interruptor se apaga con aviso
- Envío de cambios (account/AccountSync.kt, decisiones en account/EventSend.kt): clave fija por evento nuevo para no duplicar si se pierde la respuesta (id en Google, `transactionId` en Microsoft); si el evento cambia mientras se envía, se envía otra vez; un borrado espera 10 s por «Deshacer»
- Cambios que la cuenta no acepta: se apartan (se reintentan una vez al día, al volver a editar o con «Reintentar»), se avisan al abrir la app (calendar/AccountNotice.kt) y se ven en la página de la cuenta, con «Volver a lo que hay en la cuenta»; si el evento cambia en el servidor, gana el servidor
- Aviso de «inicia sesión de nuevo» o de cambios rechazados al abrir la app: una vez por problema y sin repetirse hasta pasado un tiempo; lleva a Cuentas (calendar/AccountNotice.kt)
- Un calendario o una suscripción que falla no frena a los demás; los fallos pasajeros se reintentan con espera creciente y como mucho 3 veces seguidas (account/AccountSyncScheduler.kt)
- Un calendario que desaparece de la cuenta (o deja de compartirse) se va con sus eventos (account/AccountSync.kt)
- Microsoft y las suscripciones .ics admiten un solo aviso por evento (por eso el editor limita los avisos según el calendario) (account/CalendarProvider.kt)
- Avisos que Google no admite (fuera de 0 a 40320 minutos, más de cinco) viajan en `extendedProperties.private.celanderReminders`
- Avisos al instante (push/): Google y Microsoft despiertan el móvil por FCM; las ráfagas se juntan (mínimo 10 s entre sincronizaciones por cuenta, ninguna queda sin atender); calendarios que Google no deja vigilar se saltan 30 días y quedan en sondeo; los canales se renuevan a diario (push/Push.kt)
- Avisos al instante: el servidor solo apunta el móvil a un calendario si Google o Microsoft confirman que la cuenta es suya; se registran una vez al día (push/Push.kt)

## Desde otras apps (intake/)
- Calendario del sistema para cualquier app: INSERT / EDIT sin id de eventos (título, lugar, descripción, inicio, fin, todo el día, RRULE, EXTRA_EMAIL como línea «Invitados») abre el editor, con aviso de lo que hay a esa hora
- Abrir .ics (text/calendar, content o file): revisión con calendario y recordatorios; mismo UID = actualizar (respeta SEQUENCE), CANCEL = borrar con confirmación (evento o una fecha), varios = lista; máx. 1 MB y 100 entradas; REPLY no se importa
- El UID original y SEQUENCE viajan con el evento al servidor (Google `extendedProperties.private`, Microsoft propiedad extendida `celanderInvite`): se reconocen en otro dispositivo o tras reinstalar
- Sin UID (INSERT): si hay uno visible con el mismo título normalizado y mismo inicio (todo el día: misma fecha), el editor avisa «Ya está en tu calendario» con «Abrir evento»; no bloquea
- Extra `com.celander.app.extra.ICS` (texto del .ics en el INSERT): manda sobre los extras estándar
- El aviso de coincidencias dice «También a esa hora» (un evento con hora solo ve los que se solapan) o «También ese día» (todo el día ve todo lo de esos días, cumpleaños y festivos incluidos) (intake/IntakePlan.kt)
- Un archivo más antiguo que lo ya tomado, una cancelación de algo que no está y un evento en un calendario de solo lectura se explican en la revisión en vez de aplicarse (intake/IntakePlan.kt)
- Saltos de línea escapados dos veces por algunos remitentes se corrigen al importar (intake/ImportNotes.kt)

## Avisos y accesos
- Notificaciones con posponer y aviso si falta permiso de alarma exacta (notifications/); recordatorios por defecto. Si faltan menos de 5 minutos, la alarma se pone como despertador (`setAlarmClock`) para que el móvil no la retrase
- Una sola notificación por evento o tarea: un aviso nuevo («10 minutos antes») sustituye al anterior («1 hora antes») en vez de apilarse (notifications/ReminderNotifier.kt)
- Botones de la notificación: «En 10 minutos» (pospone), «Hecha» en tareas y «Detalles» en eventos; tocarla abre el evento o la tarea; «Detalles» además la quita (notifications/ReminderNotifier.kt, MainActivity.kt)
- Canales separados para eventos y para tareas (sonido y vibración se cambian en los ajustes del sistema, enlazados desde Ajustes) (notifications/ReminderNotifier.kt)
- Una sola alarma activa, la del próximo aviso; se replanifica al cambiar datos, al reiniciar, al cambiar la hora, la zona o al actualizar la app (notifications/ReminderScheduler.kt, notifications/ReminderReceiver.kt)
- Los avisos de tareas y de eventos de todo el día siguen la hora del reloj de pared (9:00 es 9:00 en cualquier zona); los de eventos con hora, el instante (notifications/ReminderPlanner.kt)
- Un aviso ya mostrado no se repite, y uno muy atrasado de algo que ya acabó no se muestra; al borrar el evento, cancelar la repetición o hacer la tarea, su notificación se retira sola (notifications/ReminderScheduler.kt)
- Con el reloj retrasado a mano o al arrancar no se reavisa lo ya mostrado (notifications/ReminderScheduler.kt)
- Ajustes avisa de si las notificaciones están apagadas y de si los avisos pueden llegar tarde (sin alarmas exactas o app restringida), con toque para arreglarlo (notifications/ReminderStatus.kt)
- 5 widgets: mes, día, año, agenda, tareas (widget/); atajos: evento, tarea, agenda
- Widget Mes: pasar de mes con flechas, toque en un día abre ese día, título abre el mes, botón de nuevo evento; las tareas del día se marcan tocándolas en la rejilla; pequeño: el mes abreviado, las iniciales de los días y solo las flechas (widget/MonthWidget.kt)
- Widget Día: franja de la semana para ver otro día (hoy la borra y vuelve a seguir la fecha), tarjeta grande con el evento en curso o el siguiente y debajo el resto del día con tareas marcables (widget/DayWidget.kt)
- Widget Año: doce meses con los días con entradas marcados, flechas de año, toque en un mes lo abre en la app (widget/YearWidget.kt)
- Widget Agenda: los próximos tres meses, hoy siempre; eventos y tareas marcables; toque en un día lo abre (widget/AgendaWidget.kt)
- Widget Tareas: abiertas por grupos y las hechas hoy (para deshacer un toque), marcables; botón de nueva tarea (widget/TasksWidget.kt)
- Los widgets se redibujan al cambiar datos o ajustes, a medianoche y al cambiar hora, zona o idioma; sus listas tienen tope de filas con «+N entradas más»; su transparencia tiene ajuste propio (widget/WidgetUpdater.kt). La tarjeta, la cabecera y los botones son del kit (`com.ce.kit.widget`), y los de las otras apps Ce los copian
- Atajos al mantener pulsado el icono: «Nuevo evento», «Nueva tarea» y «Agenda»; tocar un aviso o un widget abre la vista, el evento o el editor correspondiente (MainActivity.kt)

## Ajustes y datos
- Apariencia (kit), calendario por defecto, duración, semana, formato de hora, vista inicial
- Ajustes del calendario: primer día de la semana (sistema, lunes, domingo), números de semana, 12 h/24 h, vista al abrir, duración por defecto de eventos nuevos (settings/SettingsScreen.kt)
- Gestionar calendarios: crear calendarios propios, nombre y color (en los de cuenta el nombre viene de la cuenta y el color solo cambia aquí), predeterminado, avisos propios y eliminar con «Deshacer»; el último no se elimina (settings/CalendarsScreen.kt)
- Copia .zip manual (settings/Backup.kt), con todos los avisos y los colores de calendarios y eventos locales; Diagnóstico y actualizaciones (kit); datos de ejemplo solo en depuración
- La copia lleva, a elegir, los ajustes y los datos (`data.ics`: eventos, repeticiones, tareas y calendarios locales; los de cuentas viven en su servidor y no entran) y al restaurar nunca pisa: lo que ya está se salta (core/ical/LocalDataIcs.kt)
- La copia no incluye los ajustes propios de este móvil (calendarios predeterminados, avisos ya mostrados) ni los datos de ejemplo; una copia de una versión más nueva se rechaza con aviso (settings/SettingsRepository.kt)
- «Importar archivo .ics»: añade a este móvil los eventos y tareas de un .ics de otro calendario y dice cuántos entraron y cuántos ya estaban (settings/Backup.kt)
- «Eliminar todos los datos» (solo depuración): quita calendarios, eventos, tareas y cuentas conectadas, sin tocar nada en Google o Microsoft ni la apariencia (settings/DataReset.kt)
- Control de transparencia de la app y otro aparte para los widgets; «Reducir animaciones» (settings/SettingsScreen.kt)
- Comprobación de versión nueva en GitHub una o dos veces al día (opcional); aviso arriba del calendario (kit)
- En tableta los Ajustes se llevan a la izquierda, al centro o a la derecha con las flechas de los lados y se quedan donde se dejan (CeKit Dockable; settings/SettingsScreen.kt)
- Idiomas: español, inglés y alemán

## No tiene
Recibir «Compartir» (SEND) de otras apps, invitados/responder invitaciones, tiempo o trayecto, resumen diario, bloqueo con huella, tile, Wear OS, copia automática. No bloquea la edición de un evento al que solo estás invitado: lo que la cuenta no acepte sale como cambio rechazado (los textos `event_read_only_guest` están sin uso). Tampoco lee el calendario del propio teléfono (se dejó de leer en la base de datos v5).

## Parece un fallo y no lo es
- El menú ☰ no se abre deslizando desde el borde: solo con su botón (igual en todas las apps Ce); deslizar sí lo cierra (calendar/HomeScreen.kt)
- La tarea que marcas se queda tachada un instante antes de irse de la lista, para que el toque tenga resultado visible (calendar/HomeViewModel.kt)
- Una tarea vencida no pasa sola a «Hoy»: conserva su fecha y sale en Vencidas; en la agenda sí aparece bajo hoy (task/TaskGroups.kt, calendar/agenda/AgendaBuilder.kt)
- «Hoy» desaparece de la barra cuando ya estás viendo hoy (calendar/HomeScreen.kt)
- La búsqueda de «arzt» no encuentra «Zahnarzt»: solo vale el principio de cada palabra (search/TextMatch.kt)
- Un calendario desactivado sigue avisando de sus eventos: se oculta de la vista, no se silencia, para que no se pase nada por error (settings/CalendarsScreen.kt, notifications/ReminderPlanner.kt)
- Un evento borrado no pide confirmación: se deshace con «Deshacer» (event/EventDetailViewModel.kt)
- Un evento recién borrado sigue en el servidor unos 10 s: el borrado espera a que «Deshacer» desaparezca (account/EventSend.kt)
- Aparece un icono de alarma en la barra de estado en los últimos 5 minutos antes de un aviso: es el despertador que evita que el móvil retrase la alarma (notifications/ReminderScheduler.kt)
- Un aviso de tarea «al salir de un lugar» puede no sonar si la ubicación da un salto: se confirma la salida con una lectura nueva antes de avisar (notifications/TaskPlaces.kt)
- La tarea con lugar vuelve a avisar cada vez que cruzas el círculo, pero con una hora de descanso entre avisos (notifications/ReminderScheduler.kt)
- Google Tasks solo guarda la fecha; la hora, la repetición, los avisos y el lugar de una tarea viajan en una línea `[Celander: …]` al final de la nota, que Celander no enseña (core/googletasks/TaskLine.kt)
- Un cambio que la cuenta rechaza se queda solo en este dispositivo hasta que lo reintentes o vuelvas a lo que hay en la cuenta; si el evento cambió en el servidor, gana el servidor (account/AccountSync.kt)
- Un evento de un calendario de solo lectura (festivos, cumpleaños, suscripciones) no ofrece Editar ni Eliminar (event/EventDetailViewModel.kt)
- Un calendario de cuenta no se puede renombrar en Celander, y su color solo cambia aquí (settings/CalendarsScreen.kt)
- Los eventos de Google de tipo cumpleaños se ocultan mientras el calendario propio «Cumpleaños de contactos» está activado, para no verlos dos veces (account/google/BirthdayEvents.kt)
- Las sugerencias de lugares tardan unos instantes en salir y no salen sin conexión: el campo sigue siendo texto libre (event/PlaceSearch.kt)
- Sin datos de ejemplo ni «Eliminar todos los datos» en la app publicada: solo existen en compilaciones de depuración (settings/SettingsScreen.kt)
- La vista Día muestra la semana entera en tableta y un solo día en el móvil: es a propósito, según el ancho (calendar/day/WeekColumns.kt)
- Las flechas a los lados de Ajustes en tableta son para mover el panel a izquierda, centro o derecha (CeKit Dockable; settings/SettingsScreen.kt)
