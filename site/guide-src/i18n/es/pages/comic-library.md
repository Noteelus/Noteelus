# Biblioteca de cómics y lector

Guarda, organiza y lee cómics, manga y álbumes ilustrados en Noteelus. Abre **Biblioteca** desde la barra de herramientas o el menú lateral para ver tu colección a pantalla completa en el panel principal, sin conexión, sincronizada por Google Drive o en streaming por Wi-Fi local.

::media{light="/assets/guide/guide-library.jpg?v=6" dark="/assets/guide/guide-library-dark.jpg?v=6" alt="Biblioteca de cómics de Noteelus con el carrusel infinito Seguir leyendo, estuches 3D de carpetas, pilas 3D de series y filtros de estado" caption="La Biblioteca de cómics a panel completo con carrusel Seguir leyendo, estuches 3D de carpetas, pilas 3D de series y filtros de estado."}

## Formatos, importación y carpetas externas

Noteelus admite archivos `.cbz`, `.cbr`, `.cb7`, `.cbt` y `.pdf`.

- **Importar cómics**: pulsa **Importar cómics** para añadir archivos directamente a tu Espacio activo.
- **Adjuntos de notas**: cualquier cómic o PDF marcado como cómic que adjuntes a una nota aparece automáticamente en la Biblioteca.
- **Carpetas externas**: abre **Orígenes** para vincular carpetas locales sin copiar los archivos a tus notas. Una caché portátil `.noteelus-comics/` evita reescaneos innecesarios al reconectar el disco. Elige cuándo actualizar (**Manual**, **Al abrir**, **Al cerrar** o **Abrir y cerrar**).
- **Detector de duplicados**: detecta archivos repetidos entre carpetas en **Orígenes** para revisarlos y limpiarlos.

## Organizar y explorar tu colección

- **Carrusel Seguir leyendo**: retoma tus lecturas recientes desde el carrusel infinito superior con la portada activa centrada. Oculta elementos individualmente y recupéralos desde la lista desplegable de **Orígenes**.
- **Vistas Carpetas y Todo**: alterna entre **Carpetas** (subcarpetas mostradas como estuches 3D con migas de pan) y **Todo**. Las series con varios tomos aparecen como pilas 3D de portadas reales.
- **Filtros, orden y búsqueda rápida**: filtra por **Todos**, **Favoritos**, **Leyendo**, **Sin leer** o **Leídos**. Ordena por Reciente, Añadido recientemente, Título (A a Z) o Progreso. También puedes buscar cómics desde la búsqueda rápida (`⌘P` / `Ctrl+P`).
- **Detalle de serie y álbum**: abre cualquier serie o álbum individual para ver la cabecera desenfocada, sinopsis, autores, tomos (Cuadrícula o Lista) y recomendaciones **En la misma línea** (Historia y tema, Estilo de dibujo, Mismos autores).

## Metadatos multilingües y búsqueda semántica

- **Metadatos en línea**: completa fichas manualmente o por lotes desde **Orígenes**. Las fuentes se adaptan automáticamente al idioma de la aplicación (BnF SRU en francés, Apple Books, Google Books, MangaDex, Wikipedia localizada, Open Library y Jikan), con opción de autocompletado al abrir.
- **Búsqueda semántica de cómics (escritorio)**: indexa historias, temas y estilo de dibujo (con opción para incluir páginas interiores). Se actualiza automáticamente cuando cambian los archivos o metadatos y se sincroniza con móviles por Google Drive.

## Lector integrado

- **Diseños y dirección**: página simple, doble página inteligente y desplazamiento vertical Webtoon, de izquierda a derecha (LTR) o derecha a izquierda (RTL, manga).
- **Navegación por teclado (escritorio)**: pasa páginas con flechas Izquierda/Derecha o Espacio, ve al principio o final con Inicio/Fin y cierra con Escape.
- **Zoom, marcadores y ajustes**: Ajustar página, ancho, alto, Tamaño original y lupa ajustable. Guarda marcadores, elige un fondo y ajusta brillo, contraste, gamma o rotación. Volver a la página 1 mantiene el estado Leído.

## Traducción local sin conexión (escritorio)

Traduce cómics, BD, manga y webtoons directamente en tu ordenador sin enviar páginas a ningún servicio externo.

- **Instalar un paquete**: abre **Ajustes > Inferencia local** o pulsa el botón **VO/VF** en el lector para instalar **Cómics y BD** (necesario para escritura latina y traducción) y el paquete opcional **Manga y Manhwa** para japonés vertical, coreano y chino.
- **Traducir una página o un tomo**: abre el panel **VO/VF** (`Shift+V`), elige los idiomas y traduce la página actual o todo el volumen. El interior de los bocadillos se limpia conservando los trazos y logotipos dibujados.
- **Alternar, previsualizar, retocar o borrar**: pulsa `V` para alternar entre original y traducción, mantén `O` para ver el original, cambia el estilo de rotulación, retoca burbujas o elimina una traducción guardada con un clic.
- **Exportación y lectura móvil**: exporta una copia `.cbz` traducida desde el lector. Móviles y tabletas muestran las capas traducidas por Google Drive o Wi-Fi local (LAN) sin ejecutar modelos en el dispositivo.

Instalar el paquete **BD y Comics** también activa el traductor sin conexión, el asistente de escritura, **Preguntar a mis notas** y **Borrador mágico**, explicados en [IA local, traducción y Borrador mágico](/guide/local-ai/).

## Sincronización Drive, streaming LAN y copias

- **Sincronización con Google Drive**: progreso, marcadores, favoritos y metadatos (`comics-state.json`), catálogos externos (`comics-catalog.json`) y vectores semánticos (`comic-semantic-index.nidx`) se sincronizan automáticamente.
- **Streaming por Wi-Fi local (LAN)**: activa el servidor LAN en **Orígenes** con su código de 6 dígitos para explorar portadas y leer páginas desde tu iPad, Android u otro ordenador aunque el disco duro esté conectado en un solo equipo.
- **Copias portátiles**: exporta e importa tu progreso y metadatos en JSON desde **Orígenes**.
