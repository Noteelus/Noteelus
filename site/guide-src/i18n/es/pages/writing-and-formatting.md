# Escritura, formato y enlaces

Da formato a tus notas con los botones de la barra inferior o escribe Markdown sencillo directamente en la vista dividida. A diferencia del Markdown estricto, **un solo salto de línea aparece justo donde pulsas Intro**.

## Estilos de texto, colores y resaltados

:::example[Estilos de texto y colores en línea]
**Negrita**, *cursiva*, ***ambos***, ~~tachado~~ y `código en línea`.

:red[Urgente], :green[confirmado], :blue[referencia], :hl[resaltado] y :u[subrayado].

Ruta: París -> Lisboa.
---result---
**Negrita**, *cursiva*, ***ambos***, ~~tachado~~ y `código en línea`.

:red[Urgente], :green[confirmado], :blue[referencia], :hl[resaltado] y :u[subrayado].

Ruta: París -> Lisboa.
:::

> [!note] Símbolos literales
> Coloca una barra invertida `\` delante de un símbolo para conservarlo como texto plano (por ejemplo `\$budget` o `\*no cursiva\*`).

## Títulos, listas y casillas interactivas

Empieza una línea con `#` hasta `######` para títulos, `-` para listas con viñetas, `1.` para listas numeradas y `- [ ]` o `- [x]` para casillas interactivas que puedes marcar directamente en la página renderizada.

:::example[Listas de verificación interactivas]
- [x] Reservar hotel en Alfama
- [ ] Descargar mapa sin conexión
- [ ] Guardar adaptador universal
---result---
- [x] Reservar hotel en Alfama
- [ ] Descargar mapa sin conexión
- [ ] Guardar adaptador universal
:::

## Recuadros de aviso y secciones plegables

Usa recuadros (`tip`, `note`, `important` o `warning`) para destacar puntos clave:

```markdown
> [!tip] Título opcional
> Recordatorio o consejo útil.

> [!warning]
> Revisa este paso antes de continuar.
```

Oculta listas largas o detalles adicionales dentro de un bloque plegable `:::details` (añade `{open}` para que empiece abierto):

```markdown
:::details[Haz clic para abrir la lista de equipaje]
- Chaqueta impermeable
- Cargador de viaje
:::

:::details[Abierto por defecto]{open}
Empieza desplegado automáticamente.
:::
```

## Enlaces web y notas enlazadas

- **Enlaces web**: Pega cualquier dirección `https://...` directamente, o escribe `[Noteelus](https://noteelus.github.io/)`. Puedes elegir qué navegador abre los enlaces por Espacio, Contenedor, Carpeta o Nota (consulta [Espacios, navegadores y búsqueda](/guide/spaces-and-organization/#choose-which-web-browser-opens-your-links)).
- **Enlazar otra nota**: Escribe `::note[` en el editor (o haz clic en **Enlazar una nota** en la barra de herramientas) para elegir cualquier nota de tu espacio de trabajo:

```markdown
::note[Presupuesto mensual]{budget=c436986d-64b8-4c57-91d0-789b124f22ba}
```

Al hacer clic en la tarjeta se abre esa nota, y también puedes leer sus variables (como `$budget.remaining`) dentro de la nota actual.

## Clips web (Tarjetas web) {#web-clips-visual-cards}

Cuando guardas una página con [Webclip desde la barra](/guide/quick-capture-and-clipboard/#4-quick-note-screen-ocr-webclip), Noteelus inserta un bloque contenedor `:::webclip` (`mode="easel"`, `mode="article"` o `mode="bookmark"`):

```markdown
:::webclip[Guía de usuario de Noteelus]{url="https://noteelus.github.io/guide/" mode="easel" vw=1280 vh=800 sy=0 updated="2026-12-11T09:00:00Z" domain="noteelus.github.io"}
![Guía de usuario de Noteelus](webclip_snapshot.png)
:::
```

- **Tarjeta web (`easel`)**: Muestra la captura guardada dentro de una tarjeta interactiva con botón **Actualizar** de un clic y atributos opcionales `crop="left,top,width,height"` o desplazamiento (`vw`, `vh`, `sy`).
- **Artículo (`article`)** y **Marcador (`bookmark`)**: Guardan el cuerpo en Markdown extraído sin conexión o el resumen `excerpt` dentro del mismo bloque `:::webclip` para que todo viaje junto con tu nota.

## Tamaño y disposición de imágenes en el texto

Además de usar el **Editor de fotos**, puedes ajustar cómo se muestra una imagen en la página con atributos opcionales:

```markdown
![Atardecer en Lisboa](photo.png){w=60% align=center}
![Detalle ampliado](photo.png){w=40% crop=50,10,45,60}
![Girada](photo.png){w=30% rot=90}
```

## Imágenes y casillas dentro de tablas

Puedes insertar imágenes incrustadas (`![Alt](photo.png)`) y casillas interactivas (`[ ]` / `[x]`) directamente dentro de las celdas de una tabla para crear listas visuales, comparativas o tablas de equipaje. Las tablas grandes se desplazan y virtualizan con fluidez para seguir siendo rápidas en notas largas.
