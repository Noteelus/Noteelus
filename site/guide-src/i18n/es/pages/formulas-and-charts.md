# Fórmulas, campos y gráficos

Referencia completa de sintaxis para campos interactivos, cálculos, tablas, gráficos y mapas de viaje en Noteelus.

## Campos interactivos (`::var`)

Cada línea `::var` se convierte en un campo editable en la página renderizada. Al cambiarlo a la derecha se actualiza el texto plano a la izquierda automáticamente.

```markdown
::var[Nombre anfitrión]{host="Camille"}
::var[Presupuesto mensual ($)]{budget=2450}
::var-edit-int[Comensales]{guests=6}
::var[¿Masa casera?]{homemade=true}
::var[Barrio]{area=Alfama options=Alfama,Baixa,"Bairro Alto",Belém}
::var-ro[Dirección]{address="12 Maple Street"}
::var[Parte por persona ($)]{share=${budget / guests}}
::var-hide{remaining=${budget - sum(expenses.spent)}}
```

- `::var-edit-int` acepta únicamente números enteros.
- `options=...` muestra un selector desplegable de opciones.
- `::var-ro` muestra un campo de solo lectura.
- `::var-hide` calcula un valor sin mostrar una tarjeta de campo, para que puedas usar `$remaining` directamente en el texto.

## Cálculo en línea, tablas con nombre y valores entre notas

- Muestra una variable en línea con `$name`, o calcula una expresión dentro de `${...}` (por ejemplo `${budget - sum(expenses.spent)}`).
- Escribe `Table: Expenses` justo encima de una tabla para darle nombre. Empieza las celdas con `=` para usar fórmulas (haciendo referencia a otras columnas de la misma fila como `=plan - spent`, o a columnas completas como `=sum(expenses.spent)`), y añade `{bg=green}`, `{bg=red}` o `{bg=blue}` al final de una celda para darle color de fondo.
- Lee valores de una nota enlazada (`::note[Presupuesto]{budget=UUID}`) con `$budget.remaining`.

## Las 13 funciones integradas

| Función | Ejemplo | Qué calcula |
|:--------|:--------|:------------|
| `sum(lista)` | `=sum(expenses.spent)` | Suma de los números de una columna o lista |
| `avg(lista)` | `=avg(expenses.spent)` | Media aritmética de los números |
| `min(lista)` | `=min(expenses.spent)` | Número más pequeño |
| `max(lista)` | `=max(expenses.spent)` | Número más grande |
| `count(lista)` | `=count(expenses.item)` | Cantidad de elementos no vacíos |
| `round(x, n)` | `=round(budget / 7, 2)` | Redondea `x` a `n` decimales |
| `abs(x)` | `=abs(-45)` | Valor absoluto (`45`) |
| `floor(x)` | `=floor(7.8)` | Redondea hacia abajo (`7`) |
| `ceil(x)` | `=ceil(7.2)` | Redondea hacia arriba (`8`) |
| `if(cond, a, b)` | `=if(guests > 4, "Mesa grande", "Pequeña")` | Elige `a` si se cumple, `b` si no |
| `len(valor)` | `=len(host)` | Caracteres de un texto o elementos de una lista |
| `upper(texto)` | `=upper(host)` | Texto en MAYÚSCULAS |
| `lower(texto)` | `=lower(host)` | texto en minúsculas |

## Gráficos en vivo (`graph-line`, `graph-bar`, `graph-pie`)

Alimenta gráficos desde columnas de tablas o listas simples, y configura `{height=120..600 colors=...}` con `orange`, `blue`, `gold`, `green`, `violet`, `pink`, `teal` o `red` (o cambia estos ajustes de forma visual haciendo clic en el gráfico renderizado):

::media{light="/assets/guide/guide-charts.jpg?v=2" dark="/assets/guide/guide-charts-dark.jpg?v=2" alt="Nota en Noteelus con un gráfico de líneas y un gráfico circular alimentados por columnas de tabla" caption="Bloques graph-line y graph-pie generados directamente desde columnas de tablas dentro de una nota."}

````markdown
```graph-bar Previsto vs Gastado ($) {height=220 colors=blue,orange}
x: expenses.item
y: expenses.plan
y: expenses.spent
```

```graph-pie Reparto del presupuesto {colors=violet,green,blue,orange,teal}
x: ["Alquiler", "Comida", "Ocio"]
y: [1150, 378, 165]
```
````

## Referencia de ajustes del mapa {#map-settings-reference}

Ajusta cualquier bloque `map-3d` o `map-2d` desde su barra flotante al pasar el cursor, o edita su texto directamente:

````markdown
```map-3d Viaje a Asia {height=380 style=dots color=orange unit=km}
- París
  date: 2026-04-02
  mode: flight
  Salida nocturna desde CDG.

- Hakone
  date: 2026-04-05
  mode: land
  coords: 35.2324, 139.1069
  Ryokan con vistas al monte Fuji.
```
````

- **Opciones de cabecera**: `height=280..680`, `style=dots|wireframe`, `color=orange|blue|gold|green|violet|pink|teal|red`, `unit=km|mi`, `timeline=full|minimal|off`, `route=on|off`, `visited=on|off`, `graticule=on|off`, `shadow=on|off` y vista guardada de cámara `view=lat,lon,zoom`.
- **Campos de etapa**: `date:` (`AAAA-MM-DD`), `mode:` (`auto`, `flight`, `land`, `boat`, `walk`), `coords:` (`lat, lon`), `pays:` / `country:` (código de 2 letras), notas en texto plano y `![Leyenda](photo.jpg)`.
