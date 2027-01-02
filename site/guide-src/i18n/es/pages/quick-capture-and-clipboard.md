# Capturas en barra y portapapeles

En macOS, Windows y Linux, Noteelus añade un icono `#` a la barra de menús (o a la bandeja del sistema) para capturar pantallas, páginas con desplazamiento, vídeos de pantalla, clips web, notas rápidas y elementos copiados desde cualquier aplicación.

Por defecto, al cerrar la ventana principal de Noteelus la aplicación sigue abierta en segundo plano en la barra del sistema. Elige **Salir** en el menú contextual del icono (o pulsa [[⌘Q]] en macOS) para guardar tu trabajo, completar la sincronización con Google Drive si está activada y cerrar por completo. Puedes activar o desactivar el icono o el cierre en bandeja en **Ajustes → Bandeja, Capturas y Portapapeles**.

## 1. Abre el menú de la bandeja y elige destino

- **Clic izquierdo en `#`**: Abre el menú de la bandeja con dos pestañas: **Capturas** y **Portapapeles**.
- **Clic derecho en `#`**: Abre el menú del sistema (**Abrir Noteelus**, **Ajustes**, **Salir**). El icono de engranaje en la bandeja abre directamente **Ajustes → Bandeja, Capturas y Portapapeles**.
- **Selector Guardar en**: En la parte inferior de la pestaña **Capturas**, las capturas van por defecto al **Portapapeles** para que puedas pegarlas al instante. Abre el menú desplegable cuando quieras para cambiar el destino: **Portapapeles**, **Capturas (nota Inbox)**, **Nota abierta actual**, **Nueva nota** o una **nota específica** elegida en **Ajustes → Bandeja, Capturas y Portapapeles**.
- **Tarjeta de vista previa o guardado directo**: Después de cada captura, una tarjeta flotante te permite confirmar o cambiar el destino, añadir una leyenda, copiar el resultado, pulsar **Editar** para anotar una imagen, pulsar **OCR y traducir** en capturas con el paquete de [IA local](/guide/local-ai/) o cancelar. Si prefieres guardar directamente en tu destino sin vista previa, activa **Guardado directo silencioso** en **Ajustes → Bandeja, Capturas y Portapapeles**.

::media{light="/assets/guide/guide-tray-capture.jpg?v=3" dark="/assets/guide/guide-tray-capture-dark.jpg?v=3" alt="Ventana emergente de la barra de menús de Noteelus mostrando el menú de Capturas con el desplegable Guardar en abierto en Portapapeles y la pestaña compacta Portapapeles al lado." caption="Haz clic izquierdo en # en tu barra del sistema para iniciar capturas, cambiar el destino (Portapapeles por defecto) o revisar tu historial reciente."}

## 2. Capturas de pantalla, anotaciones rápidas y desplazamiento manual

### Captura de pantalla (área, ventana o pantalla completa)

Pulsa [[⌃⇧2]] (o [[Ctrl+Alt+Shift+2]] en Windows/Linux) o elige **Captura de pantalla** en el menú de la bandeja:

- Arrastra sobre la pantalla para capturar un área rectangular, haz clic en una ventana para capturarla o captura toda la pantalla. Pulsa [[Space]] durante la selección para alternar entre los modos **Área** y **Ventana**.
- En la tarjeta de vista previa tras la captura (o desde una imagen ampliada en el historial del portapapeles), haz clic en **Editar** para abrir el **Editor de anotaciones**: dibuja a mano alzada con el **Lápiz**, añade formas editables, **flechas curvas en vivo**, resaltados, desenfoque (para ocultar datos) y etiquetas de texto agrupadas en cápsulas compactas y desplegables.
- Usa la herramienta **Fondo** para enmarcar capturas sobre fondos abstractos con deslizadores en vivo de margen, esquinas y sombra, arrastra la ventana libremente por su borde superior o márgenes y pulsa [[⌘S]] ([[Ctrl+S]] en Windows/Linux) para guardar directamente en disco.

### Captura con desplazamiento manual

Pulsa [[⌃⇧3]] (o [[Ctrl+Alt+Shift+3]] en Windows) o elige **Captura con desplazamiento** en el menú de la bandeja para guardar una página web larga, una conversación o un documento en una sola imagen vertical:

1. Arrastra para seleccionar la zona vertical que quieres capturar.
2. Desplázate **manualmente a tu ritmo** con el trackpad, la rueda del ratón o la barra de desplazamiento (Noteelus nunca hace desplazamiento automático por ti).
3. Observa el progreso de unión en vivo y haz clic en **Detener** cuando llegues al final.

## 3. Grabación de vídeo de pantalla y GIF con audio

Pulsa [[⌃⇧4]] (o [[Ctrl+Alt+Shift+4]] en Windows/Linux) o elige **Grabar vídeo** en el menú de la bandeja para capturar movimiento y sonido:

- Selecciona un **Área**, una **Ventana** o la **Pantalla completa**.
- Elige el formato de salida (**MP4** a 30 fps por defecto, ajustable entre 10 y 60 fps en Ajustes, o un **GIF** corto).
- Elige la fuente de audio: **Sin audio**, **Micrófono**, **Audio del sistema** o **Micrófono + Sistema**.
- Una **cuenta atrás 3-2-1** te avisa antes de empezar a grabar. Mientras grabas, aparece un punto rojo en el icono `#` junto con una barra flotante compacta que muestra el cronómetro en vivo, pausa/reanudación (cuando está disponible), silencio del micro y botón **Detener**.
- Tras guardar, puedes recortar los extremos, quitar pausas, añadir efectos o cambiar de pista de audio dentro de Noteelus con el [Editor de vídeo asistido](/guide/photos-and-video-editor/#assisted-video-editor).

## 4. Nota rápida, OCR en pantalla y Webclip {#4-quick-note-screen-ocr-webclip}

- **Nota rápida** ([[⌃⇧N]] / [[Ctrl+Alt+Shift+N]]): Abre un pequeño editor flotante desde cualquier aplicación, rellenado con el texto seleccionado en la ventana activa cuando está disponible, listo para guardar directamente en tu nota de destino. Con el paquete de [IA local](/guide/local-ai/) instalado, aparecen **Auto-organizar** y **Traducir** en la cabecera.
- **Traductor local**: Abre **Traductor local** desde la bandeja del sistema para traducir texto o imágenes OCR sin conexión. Consulta [IA local, traducción y Borrador mágico](/guide/local-ai/).
- **Extraer texto (OCR)**: Elige **Extraer texto (OCR)** en el menú de la bandeja y arrastra sobre cualquier imagen, diapositiva, PDF escaneado o texto no seleccionable en pantalla. Noteelus lee el texto en local en tu dispositivo (Apple Vision en macOS, Windows OCR en Windows) para que puedas copiarlo o guardarlo en una nota.
- **Webclip** ([[⌃⇧W]] / [[Ctrl+Alt+Shift+W]]): Captura una página web sin instalar ninguna extensión en el navegador. Noteelus detecta la URL y el título de la pestaña activa del navegador (o lee una URL copiada del portapapeles), obtiene automáticamente la primera captura, admite actualización automática opcional por nota y muestra una barra de dirección compacta en tres formatos:
  - **Tarjeta web**: Guarda una captura visual sin conexión dentro de tu nota con el título de la página, dominio, fecha y hora y un botón **Actualizar** de un clic para renovar la vista cuando quieras.
  - **Artículo (Archivo)**: Extrae texto limpio e imágenes en tu nota para leer sin conexión.
  - **Marcador**: Guarda una tarjeta compacta con el enlace, el dominio y un extracto.

Para ver la sintaxis completa de `:::webclip` y sus atributos, consulta [Clips web (Tarjetas web)](/guide/writing-and-formatting/#web-clips-visual-cards).

::media{light="/assets/guide/guide-webclip-easel.jpg?v=3" dark="/assets/guide/guide-webclip-easel-dark.jpg?v=3" alt="Nota de Noteelus mostrando una tarjeta webclip Marcador y una captura visual sin conexión de Tarjeta web." caption="Guarda tarjetas compactas de Marcador o capturas completas de Tarjeta web directamente dentro de cualquier nota."}

## 5. Historial local del portapapeles y nota vinculada opcional

Abre la pestaña **Portapapeles** en el menú de la bandeja o pulsa [[⌃⇧V]] ([[Ctrl+Alt+Shift+V]] en Windows/Linux) desde cualquier sitio para buscar textos, enlaces, imágenes y archivos que hayas copiado:

- **Copiar o pegar al instante**: Haz clic en una fila para copiarla al portapapeles o pulsa [[Enter]] en la paleta para pegarla en la aplicación que estabas usando. Pulsa [[Shift+Enter]] para pegarlo como texto sin formato.
- **Insertar en el cursor**: Pulsa el botón naranja **`+`** de una fila (o pulsa [[⌘Enter]] / [[Ctrl+Enter]]) para insertar el elemento directamente donde está el cursor en cualquier aplicación activa (incluido el propio Noteelus).
- **Fijar elementos importantes**: Pulsa [[⌘P]] ([[Ctrl+P]] en Windows/Linux) o haz clic en el icono de chincheta para mantener arriba tus fragmentos habituales y protegerlos al pulsar **Vaciar**.
- **Traducir copias sin conexión**: Pulsa el botón de traducir en cualquier texto o imagen (las imágenes se leen antes con OCR local) cuando esté instalado el paquete de [IA local](/guide/local-ai/).
- **Privado y solo local**: El historial del portapapeles se guarda en local en tu ordenador y **nunca se sincroniza con Google Drive**. Las entradas de gestores de contraseñas y elementos ocultos se ignoran automáticamente, y puedes pausar el registro, excluir aplicaciones concretas, ajustar el límite del historial (200 elementos por defecto) u ocultarlo cuando Noteelus esté bloqueado en **Ajustes → Bandeja, Capturas y Portapapeles**.

### Vincular el historial del portapapeles a una nota (opcional)

En **Ajustes → Bandeja, Capturas y Portapapeles**, puedes vincular el historial del portapapeles a cualquier nota de Noteelus para registrar automáticamente lo que copias en orden cronológico:

- Elige si los elementos más recientes aparecen arriba o abajo en la nota, y si quieres incluir el nombre de la aplicación de origen y las imágenes copiadas.
- Las contraseñas y elementos ocultos nunca se escriben en la nota vinculada, y vaciar el historial más tarde no borra lo que ya quedó guardado en la nota.

::media{light="/assets/guide/guide-clipboard-palette.jpg?v=3" dark="/assets/guide/guide-clipboard-palette-dark.jpg?v=3" alt="Paleta flotante del historial del portapapeles de Noteelus mostrando búsqueda, elementos fijados, miniatura de imagen, etiqueta de nota vinculada y atajos de pegado." caption="Pulsa ⌃⇧V (o Ctrl+Alt+Shift+V) desde cualquier app para buscar, fijar, pegar al instante o añadir elementos a una nota de Noteelus."}

## 6. Permisos y aplicación bloqueada

> [!note] Permisos de macOS en el primer uso
> macOS solicita permiso una sola vez para **Grabación de pantalla** (capturas, desplazamiento, vídeo y OCR), **Micrófono** (al grabar audio del micro), **Automatización** (para leer la pestaña activa del navegador en Webclip) y **Accesibilidad** (para pegar directamente desde el historial del portapapeles).

> [!tip] Capturar con Noteelus bloqueado
> Puedes seguir haciendo capturas de pantalla, grabando clips, tomando notas rápidas y usando el historial del portapapeles aunque Noteelus esté bloqueado. Al guardar, Noteelus te permite desbloquear en el momento con Touch ID o tu contraseña, o redirigir la captura a un destino sin bloqueo.
