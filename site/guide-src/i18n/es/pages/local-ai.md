# IA local, traducción y Borrador mágico

En macOS, Windows y Linux, Noteelus incluye herramientas opcionales de IA local que funcionan completamente sin conexión en tu ordenador: un traductor local, un asistente de escritura en el editor, **Preguntar a mis notas**, **Borrador mágico** para fotos y traducción OCR integrada.

Estas funciones usan modelos ONNX locales (**Qwen3-1.7B INT4**, **LaMa**, **RT-DETR-v2** y **PP-OCRv5 / Apple Vision / Manga-OCR**) sin llamadas a la nube. Todo permanece desactivado hasta que descargas el paquete.

## 1. Activar y descargar el paquete de IA local

1. Abre **Ajustes → Inferencia local** en ordenador.
2. Instala **BD y Comics (~1,7 GB)**. Este único paquete activa tanto la traducción de cómics sin conexión como todas las herramientas de IA local de esta página. Activa también el interruptor de traducción si vas a traducir cómics.
3. Opcional: añade **Manga y Manhwa (~535 MB)** para OCR vertical en japonés, coreano y chino.

Si abres una herramienta de IA local antes de instalar el paquete, Noteelus muestra un aviso de descarga en un clic dentro del propio cuadro de diálogo. Cada archivo descargado se verifica mediante suma SHA-256.

La inferencia ONNX local se ejecuta solo en ordenador. En Android e iOS, los índices semánticos y las traducciones de cómics creadas en tu ordenador se sincronizan por Google Drive o LAN para consultarlos en el teléfono.

## 2. Traductor local sin conexión

Traduce texto entre 14 idiomas con detección automática del idioma de origen, intercambio de idiomas, pegado del portapapeles, **OCR de imagen**, copia y **Guardar como nota**.

Abre **Traductor local** desde cualquiera de estos accesos:

- **Búsqueda rápida (`⌘P` / `Ctrl+P`)**: elige **Traductor local**.
- **Barra del editor**: haz clic en **IA local** y después en **Traductor local**.
- **Barra de menú / bandeja del sistema**: haz clic izquierdo en `#` y abre **Traductor local**.
- **Tiny Noteelus**: pulsa el botón **Traductor local** para traducir el texto de la pestaña activa.
- **Historial del portapapeles**: pulsa el botón de traducir en cualquier texto o imagen copiada (las imágenes se leen primero con OCR local).

## 3. Asistente de escritura y organización de notas

En la barra de herramientas del editor, abre el menú **IA local** para transformar el texto seleccionado, el párrafo actual o toda la nota:

- **Traducir selección / párrafo**: previsualiza la traducción, reemplaza el texto o insértalo debajo en modo bilingüe.
- **Traducir toda la nota**: traduce bloque por bloque manteniendo el formato de Noteelus. Reemplaza la nota o guarda una **Nueva nota copiada**.
- **Corregir ortografía y gramática**: corrige erratas y redacción.
- **Reescribir**: elige **Más conciso**, **Más claro** o **Más formal**.
- **Limpiar texto pegado / OCR**: elimina saltos de línea innecesarios y errores de reconocimiento.
- **Resumir puntos clave**: convierte una nota larga en una lista breve.
- **Estructurar acta de reunión**: organiza apuntes en secciones claras.
- **Extraer tareas → Agenda**: detecta tareas, fechas y prioridades para añadir las que elijas a tu [Agenda semanal](/guide/weekly-agenda/).
- **Auto-organizar (título, resumen, etiquetas)**: sugiere título, resumen breve y etiquetas para aplicarlos en un clic.

## 4. Preguntar a mis notas (Mini-RAG local)

Pulsa [[⌘P]] ([[Ctrl+P]] en Windows y Linux), escribe una pregunta en lenguaje natural sobre tus notas y haz clic en **Preguntar a mis notas**.

Noteelus reúne los pasajes relevantes combinando la [Búsqueda semántica y visual](/guide/semantic-search/) (EmbeddingGemma 2) con búsqueda léxica y genera una respuesta local con Qwen3-1.7B. Las etiquetas de fuentes bajo la respuesta abren directamente cada nota citada.

## 5. Borrador mágico en fotos (LaMa)

Elimina objetos, detalles o texto no deseados de una foto localmente con LaMa:

1. Abre el menú **•••** de una foto dentro de una nota y elige **Editar imagen** (o activa la herramienta en el editor de fotos en ordenador).
2. Selecciona **Borrador mágico** y ajusta el tamaño del **Pincel**.
3. Pinta sobre el elemento o texto que quieras quitar y pulsa **Borrar**.
4. Usa **Deshacer borrado** para revertir o **Limpiar máscara** para volver a pintar.

## 6. Traducción OCR, captura rápida y cómics

- **Imágenes dentro de notas**: abre **••• → Extraer texto** y usa la barra **Traducir** integrada para traducir el texto reconocido, con botones para **Copiar** o **Insertar traducción**.
- **Tarjeta de vista previa tras capturar**: en una captura de pantalla, pulsa **OCR y traducir** para leer y traducir texto al instante.
- **Nota rápida**: usa las opciones **Auto-organizar** y **Traducir** antes de guardar.
- **Traducción de cómics**: el mismo paquete de IA local alimenta la traducción de bocadillos sin conexión, el cambio VO/VF y el retoque en [Biblioteca de cómics y lector](/guide/comic-library/).

## 7. Privacidad y carpetas bloqueadas

- **Procesamiento 100 % local**: textos, capturas, fotos y preguntas se procesan en tu ordenador y nunca salen a un servidor de IA externo.
- **Carpetas selladas y bloqueadas**: los contenedores bloqueados no se abren. Las cachés asociadas a carpetas cifradas permanecen cifradas y se purgan al bloquear.

> [!tip] Fácil de desactivar o eliminar
> Puedes borrar los paquetes descargados o vaciar la caché de traducción en cualquier momento desde **Ajustes → Inferencia local** sin afectar a tus notas ni a tus archivos.
