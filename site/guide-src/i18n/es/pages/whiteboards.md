# Pizarras infinitas

Dibuja diagramas de arquitectura, mapas mentales y tableros visuales directamente en Noteelus, ya sea como archivo `.noteeboard` independiente en tu árbol o incrustado dentro de cualquier nota Markdown.

::media{light="/assets/guide/guide-whiteboard.jpg?v=2" dark="/assets/guide/guide-whiteboard-dark.jpg?v=2" alt="Pizarra infinita de Noteelus con formas agrupadas, conectores con etiquetas, notas adhesivas, tarjeta de nota y minimapa" caption="Architecture Atlas en Noteelus con marcos, formas, conectores ortogonales, notas adhesivas, tarjeta de nota vinculada y minimapa en vivo."}

## Qué puedes colocar en el lienzo

- **Formas y marcos**: Rectángulos, cajas redondeadas, rombos, círculos y marcos con título para agrupar nodos.
- **Notas adhesivas y texto**: Post-its de colores y etiquetas de texto libres.
- **Conectores**: Flechas y uniones ortogonales ajustadas a los bordes con etiqueta opcional.
- **Trazo libre**: Herramienta de lápiz para bocetos rápidos junto a diagramas ordenados.
- **Tarjetas de nota vinculadas**: Inserta cualquier nota como tarjeta interactiva para abrir el documento original desde el diagrama.
- **Navegación y minimapa**: Haz zoom y desplázate por un lienzo infinito, activa la cuadrícula y vuelve al contenido con el minimapa inferior derecho.

## Pizarra independiente o incrustada en una nota

- **Pizarra independiente**: Créala desde la barra lateral o el menú de carpeta; se abre a ancho completo y se sincroniza junto con tus notas.
- **Pizarra incrustada**: Muestra un `.noteeboard` dentro de cualquier nota para combinar texto, tablas y diagramas en la misma página.

## Referencia de sintaxis

Incrusta un archivo de pizarra existente en una nota Markdown con un bloque `board`:

````markdown
```board Architecture Atlas {file=d4e5f601-7a8b-4c9d-9e0f-112233445566.noteeboard h=320}
```
````

- `file`: Nombre del archivo `.noteeboard` guardado en los archivos del Espacio activo.
- `h`: Altura opcional de la vista previa dentro de la nota (por ejemplo, de `240` a `560`).
