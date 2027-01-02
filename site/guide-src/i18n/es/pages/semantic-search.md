# Búsqueda semántica y visual

Encuentra notas, documentos PDF, fotos, vídeos, grabaciones de voz y elementos copiados por su significado en macOS, Windows y Linux, incluso cuando no recuerdas las palabras exactas.

La búsqueda funciona de forma local en tu ordenador con **EmbeddingGemma 2 (Q4, Apache 2.0)** sobre ONNX Runtime. Tus datos no se envían a ningún servicio de IA externo y la función permanece desactivada hasta que decides activarla y descargar un paquete.

::media{light="/assets/guide/guide-semantic-search.jpg?v=3" dark="/assets/guide/guide-semantic-search-dark.jpg?v=3" alt="Ajustes de Búsqueda semántica en Noteelus con los paquetes modulares de Texto, Visión y Audio, sincronización de índice en Google Drive, resultados híbridos de Búsqueda rápida y la tarjeta del Mapa de notas." caption="Activa la búsqueda semántica en Ajustes → Inferencia local, elige los paquetes que necesitas y explora notas relacionadas en Búsqueda rápida y Mapa de notas en ordenador y móvil."}

## 1. Activar y descargar paquetes del modelo

1. Abre **Ajustes → Inferencia local** en el ordenador.
2. Activa **Activar búsqueda semántica**.
3. Descarga bajo demanda los paquetes que necesites:
   - **Texto y documentos (~206 MB)**: indexa notas, pizarras, tarjetas `:::webclip`, bloques de código, PDF página por página, archivos de Office (DOCX, XLSX, PPTX, ODT, ODS, ODP), RTF, Markdown, código fuente adjunto, la búsqueda MCP y el texto del portapapeles.
   - **Visión (+109 MB, opcional)**: indexa fotos, GIF, fotogramas de vídeo, imágenes copiadas y PDF escaneados (primeras 3 páginas) para encontrarlos por descripción sin añadir pies de foto.
   - **Audio (+189 MB, opcional)**: indexa notas de voz y archivos de audio por significado.

Cada archivo descargado se verifica con suma SHA-256. Cuando aparece una versión nueva del modelo, un aviso te permite actualizar o posponerlo.

Después de 5 minutos sin actividad, el motor se descarga automáticamente de la RAM para mantener el consumo en reposo en 0 MB.

## 2. Dónde funciona la búsqueda semántica

Una vez instalada, la búsqueda por significado se combina con la búsqueda por palabras clave en cinco lugares de Noteelus:

- **Búsqueda rápida (`⌘P` / `Ctrl+P`) y Explorador**: los resultados exactos aparecen al instante, seguidos tras una breve pausa por coincidencias semánticas con las etiquetas **Semántica**, **Visual** o **Audio**. Los PDF coincidentes muestran la página (`p.N`) y abren directamente esa página. Al combinarla con el paquete de [IA local](/guide/local-ai/), también se activa **Preguntar a mis notas** dentro de `⌘P` / `Ctrl+P`.
- **Mapa de notas (`⇧⌘G` / `Ctrl+Shift+G`)**: abre el icono del mapa en la barra lateral para explorar tus notas y documentos indexados como un mapa topográfico de curvas de nivel con etiquetas de grupo, enlaces `::note`, vista radar Local centrada en una nota, conceptos clave, notas más cercanas y bloques vectorizados.
- **Galería Multimedia**: abre la galería **Multimedia** desde la barra de herramientas o la barra lateral y describe el contenido de una foto, vídeo, audio o PDF, o elige un archivo y luego **Filtrar** y **Ver similares** o **Excluir similares**.
- **Historial del portapapeles (Maccy)**: busca por idea entre textos, enlaces y capturas copiadas (los vectores solo se guardan en local en `clipboard-history/vectors.bin`, nunca en Drive, y se eliminan en cuanto caducan o se borran).
- **Asistentes de IA (MCP)**: con el servidor MCP local activo, `search_notes` admite los modos `hybrid` (predeterminado), `lexical` y `semantic` con metadatos `modality` y `page` de PDF, junto a `find_similar_notes` y `search_attachments`.

## 3. Explora el Mapa de notas

::media{light="/assets/guide/guide-notes-map.jpg?v=3" dark="/assets/guide/guide-notes-map-dark.jpg?v=3" alt="Mapa de notas interactivo en Noteelus con curvas topográficas de grupos temáticos, conexiones semánticas, enlaces ::note, documentos y adjuntos indexados e inspector flotante con conceptos clave, notas más cercanas, onda vectorial 256D y bloques vectorizados." caption="Abre el Mapa de notas desde la barra lateral o con ⇧⌘G / Ctrl+Shift+G para explorar grupos topográficos semánticos, conexiones y bloques vectorizados."}

- **Abrir el mapa**: pulsa el icono de mapa en la barra lateral o usa `⇧⌘G` (`Ctrl+Shift+G` en Windows y Linux).
- **Vistas Todo y Local**: alterna entre **Todo** (un mapa topográfico de curvas de nivel que agrupa grupos semánticos, enlaces `::note` y nodos opcionales de documentos, multimedia o notas sin indexar filtrados por Espacio y similitud) y **Local** (anillos concéntricos de cercanía centrados en la nota seleccionada). En teléfonos, la cabecera compacta de dos filas mantiene accesibles Búsqueda, Espacios y Filtros en vertical.
- **Inspector flotante**: selecciona cualquier nodo para ver sus conceptos clave, las notas más cercanas con porcentaje de similitud, la huella vectorial 256D y los bloques vectorizados, abrir la nota o pasar a la vista Local.
- **Reindexación automática**: al editar una nota, el motor actualiza sus vectores en segundo plano. También puedes lanzar una reindexación manual desde el indicador superior izquierdo del mapa o en **Ajustes → Inferencia local**.

## 4. Móvil y sincronización con Google Drive

Los teléfonos no descargan los modelos ONNX ni calculan embeddings en local. Activa **Sincronizar índice mediante Google Drive** en tu ordenador:

- El ordenador calcula vectores cuantizados ligeros (256 dimensiones, `int8`) y los sincroniza comprimidos mediante tu propio Google Drive (`semantic-index.nidx`).
- Android e iOS leen directamente ese índice para abrir el **Mapa de notas** en el móvil sin descargar modelos ni consumir batería en cálculos locales.
- En la misma red Wi-Fi, también puedes activar el **relé LAN de consultas** autenticado (opcional) para que tu teléfono envíe búsquedas al motor local de tu ordenador.

## 5. Privacidad, carpetas bloqueadas y Llavero

- **100 % local**: textos, imágenes y audios permanecen en tu ordenador sin llamadas a API externas.
- **Carpetas cifradas**: las carpetas cifradas desbloqueadas guardan vectores sellados con AES-GCM (`sealed-semantic-index.nidx` en Drive) y el audio cifrado se decodifica solo en memoria sin archivos temporales.
- **Exclusión estricta**: las carpetas bloqueadas siguen invisibles y el **Llavero** (contraseñas, códigos 2FA y tarjetas) nunca se indexa. La indexación también se pausa cuando **Bloqueo de la app** está activo.

> [!tip] Fácil de desactivar o limpiar
> Puedes desactivar la búsqueda semántica o borrar los paquetes de Visión, Audio o Texto en cualquier momento desde **Ajustes → Inferencia local** sin modificar ninguna nota ni archivo.
