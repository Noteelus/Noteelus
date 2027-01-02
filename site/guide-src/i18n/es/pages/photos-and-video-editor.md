# Fotos, vídeos y editor asistido

Suelta fotos, GIF animados, vídeos, notas de voz y PDF directamente en cualquier nota. Noteelus también incluye editores integrados de fotos y vídeos para recortar imágenes y clips dentro de la app.

## Añadir y organizar archivos multimedia

- **Importación rápida**: Arrastra archivos a una nota, pega una captura desde el portapapeles o haz clic en **Multimedia** en la barra de herramientas.
- **Galerías lado a lado**: Coloca dos o más fotos en la misma línea para organizarlas en una galería horizontal limpia.
- **GIF animados**: Se reproducen directamente en la nota. Pasa el cursor o toca un GIF para pausarlo o reanudarlo, o desactiva la reproducción automática en *Ajustes → Apariencia*.
- **Extrae el texto de una imagen**: Abre el menú **•••** de la imagen y elige **Extraer el texto**. Noteelus la lee en tu dispositivo, muestra el texto para que puedas corregirlo y luego lo inserta debajo de la imagen o lo copia. En ordenador, con el paquete de [IA local](/guide/local-ai/) instalado, también puedes traducir el texto extraído dentro del mismo cuadro. En Android lee el alfabeto latino, y también chino si el teléfono está en chino. En Linux, instala antes Tesseract.
- **Reutiliza sin duplicados**: Al usar la misma imagen o PDF en varias notas se guarda una sola copia. En **Adjuntar archivo(s)**, haz clic en **Usar archivos anteriores** para elegir cualquier archivo que ya esté en tu espacio de trabajo.

## Editor de fotos asistido

Activa **Editar antes de importar** dentro de **Adjuntar archivo(s)** para ajustar una foto antes de añadirla a tu nota:

- Arrastra el marco de recorte libremente o elige una proporción predefinida (**Original**, **1:1**, **16:9**, **4:3** o **3:2**).
- Gira 90° a la izquierda o a la derecha, voltea horizontal o verticalmente y comprueba el tamaño final en vivo.
- Escribe una leyenda opcional debajo de la vista previa antes de hacer clic en **Añadir**.
- **Borrador mágico (ordenador)**: En una foto de una nota, abre **••• → Editar imagen**, activa **Borrador mágico** y pinta sobre un objeto o texto para borrarlo en local con LaMa. Consulta [IA local, traducción y Borrador mágico](/guide/local-ai/).

::media{light="/assets/guide/guide-image-editor.jpg?v=3" dark="/assets/guide/guide-image-editor-dark.jpg?v=3" alt="Editor de fotos asistido de Noteelus mostrando una foto del atardecer en Lisboa con marco de recorte interactivo, proporciones predefinidas y botones de giro y volteo." caption="Recorta, gira, voltea y añade leyendas a las fotos antes de insertarlas en una nota."}

## Editor de vídeo asistido {#assisted-video-editor}

Recorta el inicio y el final de un clip, elimina una pausa intermedia, añade efectos visuales o silencia un audio ruidoso dentro de Noteelus. El editor de vídeo funciona tanto **antes de importar** como **después de importar** (haz clic en **••• → Editar video** en cualquier vídeo que ya esté en una nota).

::media{light="/assets/guide/guide-video-editor.jpg?v=3" dark="/assets/guide/guide-video-editor-dark.jpg?v=3" alt="Editor de vídeo asistido de Noteelus mostrando una línea de tiempo con fragmentos conservados y cortados, controles de inicio y fin, selector de efectos de vídeo y selector de pista de audio." caption="Recorta los extremos, elimina fragmentos intermedios, añade efectos de zoom, foco, desenfoque o velocidad, previsualiza el corte con Espacio y elige la pista de audio."}

### Cómo recortar, cortar y añadir efectos

1. **Fija inicio y fin**: Arrastra los tiradores en la línea de tiempo, o mueve el cursor y haz clic en **Empezar aquí** ([[I]]) y **Terminar aquí** ([[O]]).
2. **Corta un fragmento intermedio**: Coloca el cursor donde empieza la parte que quieres quitar y haz clic en **Dividir** ([[S]]), vuelve a dividir donde retoma la parte buena, selecciona el fragmento intermedio y haz clic en **Cortar fragmento**.
3. **Añade efectos de vídeo**: Pasa el cursor sobre el botón de efectos para elegir **Zoom**, **Foco**, **Desenfoque** o **Velocidad**, y coloca o ajusta su duración directamente en la línea de tiempo.
4. **Previsualiza el resultado**: Pulsa [[Space]] (o haz clic en **Reproducir**) para ver el vídeo saltando los fragmentos cortados antes de exportar, y pulsa el botón de reiniciar para volver al principio.
5. **Haz zoom en la línea de tiempo**: Usa `+` / `−` (o [[⌘]]/[[Ctrl]] + rueda del ratón) para acercar y cortar con precisión.
6. **Pista de audio y fotograma de portada**: En vídeos con varias pistas, elige qué pista de audio conservar o selecciona **Sin audio** para silenciarlo. Una vez insertado en una nota, haz clic en **••• → Elegir vista previa** para seleccionar el fotograma exacto que se muestra en la página.
7. **Salto con doble toque en móvil**: En pantalla completa y vista ampliada en Android, toca dos veces a la izquierda o a la derecha de un vídeo para retroceder o avanzar 5 segundos (toca de nuevo para encadenar ±10 s, ±15 s).

> [!tip] Calidad original conservada siempre que es posible
> Noteelus evita recodificaciones innecesarias en cortes compatibles y admite archivos `.mp4`, `.mov`, `.mkv`, `.webm` y `.avi`.

## Galería Multimedia unificada

Haz clic en **Multimedia** en la barra izquierda (o pulsa [[⇧⌘F]] / [[Ctrl+Shift+F]]) para explorar todos los adjuntos de tu espacio de trabajo:

- Filtra por **Imágenes**, **GIF**, **Vídeos**, **Sonidos** o **PDF**.
- Elige un archivo y haz clic en **Filtrar** para ver los archivos similares, excluirlos o excluir todos los archivos que usa una nota. Las mismas opciones están en el menú `⋮` de cada archivo. Encontrar archivos similares requiere la búsqueda semántica.
- Los filtros activos aparecen primero en la fila de tipos de archivo. Haz clic en uno para quitarlo.
- Consulta **qué notas usan cada archivo** y salta directamente a cualquiera de ellas.
- **Importa archivos independientes** directamente en la galería Multimedia sin adjuntarlos antes a una nota, y **envía archivos por LAN** a dispositivos Noteelus cercanos en la misma red Wi-Fi.
- **Diagnóstico y limpieza de archivos**: Revisa recuentos de uso en notas, archivos dañados, restos sin usar (`0 notas`) y duplicados de Google Drive, con acciones de limpieza integradas.
- Haz clic en **Guardar una copia…** en cualquier imagen, vídeo, archivo de audio o PDF para exportarlo fuera de Noteelus.

::media{light="/assets/comp-files-gallery.jpg?v=6" dark="/assets/comp-files-gallery-dark.jpg?v=6" alt="Galería Multimedia unificada de Noteelus mostrando fotos, GIF, vídeos, notas de voz y PDF." caption="Explora todas las fotos, vídeos, notas de voz y PDF de tus notas en una sola galería Multimedia."}
