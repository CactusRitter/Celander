# Historial de versiones de Celander

Cada versión se guarda en Google Drive (`Mi unidad/Ce Apps/Celander/Celander-x.y.z.apk`, sin reemplazar la anterior) y, desde la 2.1.2, se publica en GitHub (la app avisa leyendo la última release). Las versiones anteriores están en las releases de GitHub y en `res/raw*/changelog.txt`.

## Sin publicar

## 3.9.2 — 2026-12-29
- Si estás escribiendo un evento o una tarea y tocas otra cosa en un widget o un aviso, Celander pregunta antes de descartar los cambios. Antes se perdían sin avisar.
- «Nuevo evento» desde un widget sale siempre delante. Si la app se había cerrado en segundo plano con los Ajustes abiertos, quedaba debajo de ellos; lo mismo al tocar un aviso, un evento o un día. También se cierran el menú y «Ir a fecha» si estaban abiertos.

## 3.9.1 — 2026-12-26
- Leer listas largas ya no puede cerrar la app si se borra un evento en ese mismo momento (pasó en Cemail).

## 3.9.0 — 2026-12-24
- Ajustes: lo que pasa por debajo de la cabecera al deslizar se desenfoca en vez de cortarse.
- Al escribir en un campo, sube entero por encima del teclado en vez de quedar medio tapado.

## 3.8.0 — 2026-12-23
- Widgets de Agenda y Tareas al tamaño mínimo: la segunda línea del título ya no se corta.
- Brutalista: ya no sale un hilo blanco en la esquina de abajo a la derecha de tarjetas y botones.

## 3.7.0 — 2026-12-23
- Widgets de Mes y Año pequeños: dicen qué mes o año es (antes no cabía) y enseñan las iniciales de los días en vez de nombres que se tocaban. Sin sitio para todo, quedan las flechas.
- Las listas de los widgets (Agenda, Día y Tareas) llegan hasta el borde en vez de cortarse un poco antes; en el de Día estrecho, la fecha abreviada.
- La tarjeta, la cabecera y los botones de los widgets pasan a CeKit: las otras apps Ce los usan ahora con el mismo aspecto.

## 3.6.0 — 2026-12-22
- Tableta: el calendario y los botones de arriba llegan a la misma distancia del borde que en las demás apps.
- Diseño Brutalista: la sombra de los botones de arriba es cuadrada, como el botón, y no redonda. En los demás diseños esa sombra ya no se corta en círculo.

## 3.5.0 — 2026-12-22
- Ajustes: las tarjetas dejan ver el fondo, como en el resto de la app, y los botones para elegir tienen un borde que se nota. Las páginas largas siguen hasta el borde de abajo en vez de cortarse en seco.
- Ajustes, igual en todas las apps: los mismos iconos en «Copia de seguridad» y «Diagnóstico», y los botones «Crear copia» y «Restaurar copia».
- El botón del menú está en el mismo sitio que el de volver de Ajustes, y que en las otras apps.
- En la tableta, la barra de acciones de un evento se queda en el centro con el tamaño del móvil.
- Cuentas: la explicación va en su tarjeta y no suelta sobre el fondo.

## 3.4.2 — 2026-12-22
- Avisos instantáneos: el servidor solo apunta un móvil a un calendario si Google o Microsoft confirman que la cuenta es suya (antes bastaba con conocer la dirección). Las versiones anteriores dejan de recibir cambios al instante hasta que se actualizan. Se registran una vez al día y no en cada arranque.
- Suscripciones: un calendario que manda un archivo gigante ya no agota la memoria ni frena a los demás (tope de 10 MB).
- Actualizaciones: antes de abrir el instalador se comprueba que el archivo es una versión más nueva de esta misma app, con su firma. Si no, se borra.
- Copias de seguridad: un archivo dañado o manipulado ya no puede dejar la app sin arrancar.
- Diagnóstico: el registro ya no guarda direcciones de correo ni trozos de contenido en los errores.

## 3.4.1 — 2026-12-22
- Cambiar o borrar un evento justo mientras se está enviando ya no pierde el cambio: se envía después.
- Si se corta la conexión al crear un evento, ya no aparece dos veces.
- Los eventos de todo el día con el aviso «El mismo día a las 9:00» (y los avisos de más de cuatro semanas) ya llegan a Google; antes se quedaban solo en el móvil. El aviso llega también a los demás dispositivos.
- Si una cuenta no acepta un cambio, o hay que volver a iniciar sesión, Celander lo dice al abrirlo. En la página de la cuenta se ve qué falta por guardar, con «Reintentar» y «Volver a lo que hay en la cuenta». Un cambio que la cuenta no acepta ya no tapa lo que pasa después con ese evento.
- Un calendario o una suscripción que falla ya no frena a los demás.
- Festivos, cumpleaños, suscripciones y otros calendarios de solo lectura: sus eventos ya no ofrecen Editar ni Eliminar. Los que se borraron por error vuelven a aparecer.
- «Este y siguientes» en una serie con fechas cambiadas una a una ya no hace reaparecer fechas borradas.
- «Deshacer» un borrado devuelve el mismo evento, con sus invitados y su videollamada (antes se creaba una copia en la cuenta, y a veces quedaban los dos): el borrado espera a que «Deshacer» desaparezca.
- Cambiar un evento a otro calendario de la cuenta funciona (antes volvía solo al anterior), y el color propio de un evento ya no se pierde al sincronizar.
- Las tareas que se repiten siguen también cuando se marcan en Google Tasks o en Google Calendar.
- Tareas que avisan al salir de un lugar: la salida se comprueba antes de avisar, así que un salto de la ubicación ya no da un aviso falso ni tapa el de verdad.
- Copia de seguridad: guarda todos los avisos de cada evento y los colores, y al restaurar vuelven todas las tareas aunque se llamen igual.
- Recordatorios más puntuales en móviles que retrasan las alarmas (OPPO): si la alarma suena antes de tiempo, los últimos minutos se programan como un despertador; durante ese rato puede verse el icono de alarma arriba.
- Diagnóstico: el registro dice qué cambió en cada calendario al sincronizar y qué eventos no se pudieron enviar, con el motivo.

## 3.4.0 — 2026-12-22
- La ficha de un evento tiene abajo la misma barra de acciones que un correo de Cemail: Editar, Duplicar, Compartir y Eliminar, siempre a la vista aunque el evento tenga mucho texto.

## 3.3.1 — 2026-12-20
- Las tareas de Google pasan antes de un dispositivo a otro: se miran cada minuto con la app abierta (antes, al volver a ella si habían pasado 5 minutos) y cada 15 minutos con ella cerrada (antes, cada hora). Los cambios y borrados salen a los pocos segundos, o en cuanto se sale de la app.

## 3.3.0 — 2026-12-20
- Tareas que se repiten: cada día, semana (con días), mes o año, con intervalo y final. Al marcar una como hecha aparece la siguiente; al deshacer, se quita. La repetición, la hora y los avisos de esas tareas viajan a los demás dispositivos en una línea al final de la nota en Google Tasks, que Celander no enseña.
- Tareas que avisan en un lugar, al llegar o al salir, con o sin fecha: avisan cada vez hasta que la tarea esté hecha (con fecha, desde ese día). Se busca una dirección, se usa «Estoy aquí» o se repite un lugar de otra tarea. El lugar viaja en la misma línea de la nota. Necesita el permiso de ubicación «todo el tiempo»; si falta, la tarea lo dice.

## 3.2.1 — 2026-12-20
- Ajustes: «Copia de seguridad» pasa al final, justo antes de «Diagnóstico».
- Ajustes: la sombra de la primera tarjeta ya no sale cortada por arriba.
- Mes: la tarjeta del día se abre y se cierra con fluidez; sube entera desde abajo en vez de estirarse.
- Los avisos de abajo ocupan solo lo que su texto y, si no tienen «Deshacer», dejan tocar lo de debajo.

## 3.2.0 — 2026-12-20
- Animaciones en lo que aparecía de golpe: «ver más» en los eventos de todo el día, la franja de la semana, cambiar entre cuentas y los diálogos al abrirse.
- La búsqueda y la pastilla de arriba tienen la misma forma y altura que en las demás apps.
- Diseño: botones redondos más pequeños y en el mismo sitio en todas las pantallas, Ajustes sin barra y con todas las filas iguales.

## 3.1.1 — 2026-12-19
- El aviso de actualización decía siempre «Cenotes … está disponible» (y el permiso de instalar, «apps desde Cenotes»): ahora pone el nombre de la propia app, en los tres idiomas.

## 3.1.0 — 2026-12-19
- Por dentro: la píldora de navegación inferior pasa a CeKit (`SlidingPill`); mismo aspecto y mismo arrastre.
- Ajustes: la lista principal sigue el mismo orden en todas las apps (Apariencia, Copia de seguridad, lo propio de la app, Actualizaciones y, al final, Diagnóstico). Solo cambia el orden, no los textos.

## 3.0.0 — 2026-12-18
- Los títulos de grupo del menú lateral se ven como en Cemail: en el color de acento y sin mayúsculas. Por dentro, la fila de restaurar copia sale de CeKit.
- Por dentro: la pantalla de copia de seguridad (botones, diálogos, mensajes) sale de CeKit.

## 2.5.4 — 2026-12-18
- Tableta: los Ajustes se pueden llevar a la izquierda, al centro o a la derecha con las flechas de los lados (deslizando en el espacio libre), igual en todas las apps Ce; se quedan donde los dejes. Viene de CeKit (`Dockable`).
- El menú (☰) ya no se abre deslizando desde el borde: solo con su botón, igual en todas las apps Ce. Deslizar sí lo cierra.

## 2.5.3 — 2026-12-18
- Icono nuevo: símbolo centrado y punto coral arriba a la derecha, igual en todas las apps Ce.

## 2.5.2 — 2026-12-11
- Añadir al calendario desde un .ics o desde Cemail: los saltos de línea que algunos remitentes escapan dos veces ya no salen escritos como «\n» en las notas.

## 2.5.1 — 2026-12-03
- Avisos al instante: una ráfaga de avisos (4-8 tras crear un evento) ya no lanza una sincronización por aviso: la primera es inmediata y las demás se juntan en otra unos 10 s después; ninguno queda sin atender. Tests unitarios; sin probar con avisos reales.
- Avisos al instante: los calendarios que Google no permite vigilar (`pushNotSupportedForRequestedResource`) se recuerdan y no se vuelven a pedir en 30 días (o hasta volver a iniciar sesión en la cuenta); siguen sincronizándose por sondeo. Tests unitarios; sin probar con la cuenta real.

## 2.5.0 — 2026-11-29
- Diseño Brutalista: el texto de color sobre el amarillo ahora se lee bien con cualquier acento (CeKit).
- Invitaciones en otro dispositivo o tras reinstalar: el UID original (y su SEQUENCE) viaja con el evento sincronizado (Google: propiedades privadas; Microsoft: propiedad extendida), así que su actualización o cancelación se sigue reconociendo. Tests unitarios; sin probar con cuentas reales.
- Citas sin UID (el «nuevo evento» de otra app): si ya hay una con el mismo título y mismo inicio (todo el día: misma fecha), el editor lo dice y permite abrirla; guardar la añade igualmente.
- Celander es el calendario de cualquier app: acepta el «nuevo evento» estándar de Android (INSERT, y EDIT sin id) y abre archivos .ics. Siempre se revisa antes de guardar, con aviso de lo que hay a esa hora. Reconoce el UID: ofrece actualizar en vez de duplicar (no retrocede de SEQUENCE) o borrar si está cancelado (METHOD:CANCEL, con confirmación); varios eventos salen en lista. Contrato con Cemail: extra `com.celander.app.extra.ICS`.
- Ajustes: la sección «Datos» (datos de ejemplo y «Borrar todos los datos») y el botón de datos de ejemplo de la tarjeta de bienvenida solo existen en las compilaciones de depuración; la app publicada ya no los muestra.

## 2.4.5 — 2026-11-23
- Notificaciones: el icono pequeño de la barra de estado y el de la tarjeta de bienvenida pasan a ser el calendario con el punto (como el icono de la app), en vez de la «C» antigua.
- Diagnóstico: el registro anota cada alarma de recordatorio que se programa (exacta o aproximada) y cuántos segundos tarde llega cada aviso, para saber si el móvil los retrasa.
- Atajos al mantener pulsado el icono: «Nuevo evento», «Nueva tarea» y «Agenda» (mismas acciones que los widgets). Probados en emulador.

## 2.4.4 — 2026-11-23
- Ajustes: se quitan «Licencias de código abierto» y el logo con la versión del final (como en Cemail y Cenotes; la versión sigue en Actualizaciones).
- Recordatorios: un evento (o tarea) tiene una sola notificación; si tiene varios avisos («1 hora antes» y «10 minutos antes») el nuevo sustituye al anterior en vez de apilarse. Tests unitarios; sin probar en móvil.

## 2.4.3 — 2026-11-22
- Cuentas y red (CeKit F4, parte 2): la foto de cuenta pasa al kit (AccountPhotos, con el reintento a las 6 h y la clave `checked_v2_` de la 2.4.2), el proveedor de tokens (TokenProvider; el consentimiento incremental de contactos va ahora en el GoogleAuth del kit), un único cliente HTTP (CeHttp: IPv4 primero, tiempos de espera y User-Agent «Celander/versión (Android)») y los canales/permiso de notificaciones (Notifications). Compila y pasan los tests; sin probar en emulador ni móvil.
- Inicio de sesión (Google, Microsoft) y almacén de tokens pasan al kit (CeKit F4): mismo cifrado, mismo alias del Keystore (`celander_tokens`), mismas preferencias (`account_tokens`) y claves: las sesiones existentes no se cierran. Sin probar con un inicio de sesión real tras el cambio.

## 2.4.2 — 2026-11-22
- Arreglo: los cumpleaños de Google ya guardados desaparecen siempre al activar «Cumpleaños de los contactos», aunque la sincronización larga de una cuenta recién añadida acabe después (antes podían quedar duplicados). Probado en el S26.
- Arreglo: la foto de la cuenta de Google no salía en algún móvil (un intento fallido se daba por bueno durante 7 días). Ahora un fallo se reintenta a las 6 horas y el motivo queda en Diagnóstico. Probado en la OPPO: la foto aparece.

## 2.4.1 — 2026-11-22
- Arreglo: al activar «Cumpleaños de los contactos» se vuelve a leer todo el calendario de la cuenta, para que los cumpleaños de Google ya guardados desaparezcan (antes se duplicaban). Compila; sin probar en dispositivo.

## 2.4.0 — 2026-11-22
- Cumpleaños de los contactos (Ajustes > Cuentas > cuenta Google, apagado por defecto): pide aparte el permiso `contacts.readonly` (AppAuth, sin tocar el login base ni los tokens existentes), lee nombres y fechas con la People API como mucho una vez al día y los muestra en un calendario propio «Cumpleaños» (solo lectura, rosa, icono de pastel, «Ana · 34» si hay año) en cajón, Gestionar calendarios, vistas, búsqueda y widgets. Un evento de Google `eventType=birthday` se descarta mientras esté activo (sin duplicados). Si la People API falla (401/403) el interruptor se apaga con aviso y la sincronización sigue. Sin cambios de BD (sin migración). Política de privacidad en en/es/de. Tests unitarios; sin probar en emulador ni móvil. Requiere habilitar People API y el ámbito en Google Cloud (ver `Ce/docs/NUBE.md`).
- Cajón ☰: la lista de calendarios muestra solo los activados en Cuentas → Gestionar calendarios; la casilla del cajón sigue siendo solo para mostrar u ocultar al vuelo. «Gestionar calendarios» tiene ahora su propio interruptor (`enabled`, BD v6; lo que estaba apagado sigue apagado); lo desactivado no sale en cajón, vistas, búsqueda ni lo ofrece como calendario o lista predeterminados (sus avisos siguen llegando). Tests unitarios y de migración; sin probar en emulador.
- Ajustes: Datos ya no se corta por abajo (la tarjeta espera a saber si hay datos de ejemplo); la fila de Calendario es una fila normal de la tarjeta; se quita el interruptor del push (siempre activo, con el sondeo de respaldo); quitar una cuenta o «Borrar todos los datos» detiene los canales/suscripciones y llama a /cal/unregister.
- Arreglo: las novedades de la versión actual salían vacías en Actualizaciones (el changelog empezaba con BOM y la versión más nueva no se leía). El kit ignora el BOM y release.ps1 escribe sin BOM. Probado en emulador.

## 2.3.0 — 2026-11-22
- Copia de seguridad: usa el contenedor común del kit (BackupFormat: manifiesto, límites, comprobaciones), sin cambiar el formato del zip. Probado en S26: crear y restaurar.

## 2.2.0 — 2026-11-21
- Pasada de temas: «Todo el día», calendarios y recordatorios por defecto con GlassSwitch del kit; copia de seguridad con GlassDialog del kit (estado en BackupController); chips de fecha y hora con SelectableChip; Retro 98: Guardar legible y selector Evento/Tarea biselado (kit). Sin probar en emulador.
- Módulo común CeKit (submódulo git `android/CeKit/`): `ui/glass`, tema, GlassDialog/GlassSheet/Controls/WheelPicker, movimiento, Apariencia y componentes de Ajustes, Actualizaciones (aviso, Novedades, página), Diagnóstico, AppLog/CrashLog/Updates; textos comunes en en/es/de. Los acentos pasan a llamarse Ocre y Herrumbre (como en Cemail y Cenotes).
- Retro 98: chips «10 minutos antes» y «+ Añadir» como botones rectos biselados (del kit).
- Proceso: `CHANGELOG.md`, `android/scripts/emulator.ps1` (se borra `preview.sh` de macOS), `.gitignore` con `*.jks` y `.claude/settings.local.json`.
