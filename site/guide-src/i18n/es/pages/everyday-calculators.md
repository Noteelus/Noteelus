# Presupuestos, recetas y listas

Noteelus puede calcular totales, adaptar cantidades y actualizar gráficos dentro de notas corrientes, así que no necesitas abrir una hoja de cálculo aparte para las cuentas de cada día.

## Adapta recetas automáticamente

Coloca un contador de **Raciones** al principio de una nota de receta. Cada vez que cambias ese número para 2, 6 o 10 personas, el peso de cada ingrediente en la tabla se actualiza al momento. También puedes añadir un interruptor Sí/No (por ejemplo *¿Masa casera?*) para mostrar las instrucciones correspondientes.

::media{light="/assets/guide/guide-recipe.jpg?v=3" dark="/assets/guide/guide-recipe-dark.jpg?v=3" alt="Nota de receta de tarta de manzana en Noteelus con contador de raciones, interruptor de masa casera y tabla de ingredientes autoescalable." caption="Cambia el número de raciones en la página para recalcular automáticamente todas las cantidades."}

> [!tip] Útil mientras cocinas
> Fija la ventana encima de las demás en el ordenador (*Mantener encima de otras ventanas*) o abre la receta en tu teléfono Android mediante [Sincronización entre ordenador y móvil](/guide/phone-and-sync/). Incluso puedes adjuntar un audio corto de temporizador justo debajo de los pasos.

## Sigue presupuestos mensuales y de viaje

Anota los gastos previstos y reales en una tabla sencilla. Al cambiar cualquier cifra, se actualizan al instante las diferencias por fila, los totales por columna, tu saldo restante y los gráficos incrustados.

::media{light="/assets/guide/guide-smart-notes.jpg?v=3" dark="/assets/guide/guide-smart-notes-dark.jpg?v=3" alt="Nota de presupuesto mensual en Noteelus en vista dividida con tarjeta interactiva, tabla de gastos calculada y gráfico de barras." caption="Edita cualquier número en la nota o en la tabla para actualizar totales, saldo restante y gráficos de barras al momento."}

:::example[Ejemplo de presupuesto mensual en vivo]
::var[Presupuesto mensual ($)]{budget=2200}

Table: Gastos
| Concepto | Plan | Gastado | Dif |
|:---------|-----:|--------:|----:|
| Alquiler | 1150 | 1150 | =plan - gastado |
| Comida | 420 | 378 {bg=green} | =plan - gastado |
| Ocio | 120 | 165 {bg=red} | =plan - gastado |
| **Total** | =sum(gastos.plan) | =sum(gastos.gastado) | =sum(gastos.dif) |

Restante: **${budget - sum(gastos.gastado)} USD**
---result---
::var[Presupuesto mensual ($)]{budget=2200}

| Concepto | Plan | Gastado | Dif |
|:---------|-----:|--------:|----:|
| Alquiler | 1150 | 1150 | 0 |
| Comida | 420 | 378 {bg=green} | 42 |
| Ocio | 120 | 165 {bg=red} | -45 |
| **Total** | 1690 | 1693 | -3 |

Restante: **507 USD**
:::

## Crea tablas y gráficos con la barra de herramientas

No hace falta memorizar ninguna sintaxis para usar notas interactivas:

- **Inserta bloques listos para usar**: Haz clic en **Campo**, **Tabla** o **Gráfico** en la barra inferior (o haz clic derecho dentro de una nota) para insertar una plantilla inicial.
- **Edición rápida de tablas**: Pasa el cursor por una tabla y haz clic en los botones **+** de su borde derecho o inferior para añadir columnas y filas. Pulsa [[Tab]] para pasar de celda, [[Enter]] para añadir una fila debajo o haz clic derecho en una celda para colorearla en verde, rojo o azul. También puedes insertar **imágenes incrustadas y casillas interactivas** directamente dentro de las celdas.
- **Controles visuales para gráficos**: Haz clic o pasa el cursor sobre cualquier gráfico (**Líneas**, **Barras** o **Circular**) para cambiar su tipo, colores, título o altura sin editar texto.

*(Para ver las 13 funciones integradas, los campos desplegables y los totales entre notas, consulta [Fórmulas, campos y gráficos](/guide/formulas-and-charts/).)*
