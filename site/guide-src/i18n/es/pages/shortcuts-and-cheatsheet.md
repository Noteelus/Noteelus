# Atajos y guía rápida

Atajos de teclado para macOS y Windows/Linux, seguidos de una hoja resumen de sintaxis en una página.

## Navegación y Espacios

| Acción | macOS | Windows / Linux |
|:-------|:------|:----------------|
| Paleta rápida de comandos (buscar notas y acciones) | [[⌘P]] | [[Ctrl+P]] |
| Abrir galería Multimedia unificada | [[⇧⌘F]] | [[Ctrl+Shift+F]] |
| Abrir o cerrar la Agenda semanal | [[⇧⌘A]] | [[Ctrl+Shift+A]] |
| Abrir el Mapa de notas | [[⇧⌘G]] | [[Ctrl+Shift+G]] |
| Nota anterior en el historial | [[⌘[]] | [[Alt+←]] |
| Nota siguiente en el historial | [[⌘]]] | [[Alt+→]] |
| Ir al Espacio 1-9 | [[Ctrl+1]] … [[Ctrl+9]] | [[Alt+1]] … [[Alt+9]] |
| Cambiar de Espacio izquierda / derecha | [[Ctrl+Alt+←]] / [[Ctrl+Alt+→]] | [[Ctrl+Alt+←]] / [[Ctrl+Alt+→]] |

## Capturas globales y portapapeles (escritorio)

Estos atajos funcionan desde cualquier aplicación mientras Noteelus está abierto (personaliza o desactiva cada atajo en **Ajustes → Bandeja, Capturas y Portapapeles**):

| Acción | macOS | Windows / Linux |
|:-------|:------|:----------------|
| Abrir historial del portapapeles | [[⌃⇧V]] | [[Ctrl+Alt+Shift+V]] |
| Nota rápida | [[⌃⇧N]] | [[Ctrl+Alt+Shift+N]] |
| Captura de pantalla (área / ventana / pantalla completa) | [[⌃⇧2]] | [[Ctrl+Alt+Shift+2]] |
| Alternar Área / Ventana durante la captura | [[Space]] | [[Space]] |
| Guardar captura anotada en disco | [[⌘S]] | [[Ctrl+S]] |
| Captura con desplazamiento manual | [[⌃⇧3]] | [[Ctrl+Alt+Shift+3]] |
| Grabar vídeo y audio | [[⌃⇧4]] | [[Ctrl+Alt+Shift+4]] |
| Webclip (Tarjeta web / Artículo / Marcador) | [[⌃⇧W]] | [[Ctrl+Alt+Shift+W]] |

Dentro de la paleta de **Historial del portapapeles** (`⌃⇧V` / `Ctrl+Alt+Shift+V`):

| Acción | macOS | Windows / Linux |
|:-------|:------|:----------------|
| Pegar elemento seleccionado en la app anterior | [[Enter]] | [[Enter]] |
| Pegar como texto sin formato | [[Shift+Enter]] | [[Shift+Enter]] |
| Enviar elemento seleccionado a Noteelus | [[⌘Enter]] | [[Ctrl+Enter]] |
| Fijar / desfijar elemento seleccionado | [[⌘P]] | [[Ctrl+P]] |

## Escritura, formato y tablas

| Acción | macOS | Windows / Linux |
|:-------|:------|:----------------|
| Buscar en la nota actual | [[⌘F]] | [[Ctrl+F]] |
| Buscar y reemplazar en la nota actual | [[⌥⌘F]] | [[Ctrl+H]] |
| Negrita / Cursiva / Subrayado | [[⌘B]] / [[⌘I]] / [[⌘U]] | [[Ctrl+B]] / [[Ctrl+I]] / [[Ctrl+U]] |
| Insertar enlace / enlace a nota | [[⌘K]] | [[Ctrl+K]] |
| Deshacer / Rehacer | [[⌘Z]] / [[⇧⌘Z]] | [[Ctrl+Z]] / [[Ctrl+Y]] |
| Celda siguiente / anterior de la tabla | [[Tab]] / [[Shift+Tab]] | [[Tab]] / [[Shift+Tab]] |
| Insertar fila de tabla debajo | [[Enter]] | [[Enter]] |

## Editor de vídeo asistido

| Acción | Atajo |
|:-------|:------|
| Reproducir / Pausar vista previa del corte | [[Space]] |
| Reiniciar reproducción desde el principio | Botón de reiniciar |
| Fijar Empezar aquí / Terminar aquí | [[I]] / [[O]] |
| Dividir fragmento en el cursor | [[S]] |
| Efectos de vídeo (Zoom, Foco, Desenfoque, Velocidad) | Botón de efectos al pasar el cursor |
| Avanzar o retroceder fotograma / ±1 s | [[←]] / [[→]] (mantén [[Shift]] para ±1 s) |
| Zoom de la línea de tiempo | [[⌘]] / [[Ctrl]] + rueda |

## Hoja resumen de sintaxis en una página

````markdown
# Título 1        ## Título 2
**negrita**  *cursiva*  ~~tachado~~  `código`  a -> b
:red[rojo]  :green[verde]  :blue[azul]  :hl[resaltado]  :u[subrayado]

- [ ] Elemento de lista
> [!tip] Título del recuadro
> Texto del consejo.

:::details[Sección plegable]
Detalles ocultos aquí.
:::

::var[Presupuesto ($)]{budget=2200}
::var-hide{left=${budget - sum(expenses.spent)}}
::note[Nota enlazada]{ref=UUID}

Table: Expenses
| Concepto | Plan | Gastado | Dif |
|:---------|-----:|--------:|----:|
| Comida | 420 | 378 {bg=green} | =plan - spent |
| **Total** | =sum(expenses.plan) | =sum(expenses.spent) | =sum(expenses.diff) |

```graph-bar Presupuesto {height=220 colors=blue,orange}
x: expenses.item
y: expenses.plan
y: expenses.spent
```

```map-3d Viaje {height=380 style=dots color=orange unit=km}
- París
  date: 2026-04-02
  mode: flight
- Tokio
```
````
