# Формулы, поля и живые графики

Полный справочник синтаксиса Noteelus для интерактивных полей, вычислений, таблиц, графиков и карт поездок.

## Интерактивные поля (`::var`)

Каждая строка `::var` превращается в редактируемое поле на готовой странице. При его изменении справа исходный текст слева обновляется автоматически.

```markdown
::var[Имя организатора]{host="Camille"}
::var[Месячный бюджет ($)]{budget=2450}
::var-edit-int[Гостей]{guests=6}
::var[Домашнее тесто?]{homemade=true}
::var[Район]{area=Alfama options=Alfama,Baixa,"Bairro Alto",Belém}
::var-ro[Адрес]{address="12 Maple Street"}
::var[Доля на человека ($)]{share=${budget / guests}}
::var-hide{remaining=${budget - sum(expenses.spent)}}
```

- `::var-edit-int` принимает только целые числа.
- `options=...` выводит выпадающий список вариантов.
- `::var-ro` создаёт поле только для чтения.
- `::var-hide` вычисляет значение без показа карточки поля, чтобы можно было сразу подставить `$remaining` в текст.

## Вычисления в тексте, именованные таблицы и значения из других заметок

- Выводите переменную в тексте через `$name` или вычисляйте выражение внутри `${...}` (например, `${budget - sum(expenses.spent)}`).
- Напишите `Table: Expenses` прямо над таблицей, чтобы задать ей имя. Начинайте формулу в ячейке со знака `=` (можно обращаться к столбцам той же строки, например `=plan - spent`, или ко всему столбцу целиком, как `=sum(expenses.spent)`), а в конце ячейки можно добавить `{bg=green}`, `{bg=red}` или `{bg=blue}` для заливки цветом.
- Получайте значения из связанной заметки (`::note[Budget]{budget=UUID}`) с помощью `$budget.remaining`.

## Все 13 встроенных функций

| Функция | Пример | Что вычисляет |
|:--------|:-------|:--------------|
| `sum(list)` | `=sum(expenses.spent)` | Сумма чисел в столбце или списке |
| `avg(list)` | `=avg(expenses.spent)` | Среднее арифметическое чисел |
| `min(list)` | `=min(expenses.spent)` | Минимальное число |
| `max(list)` | `=max(expenses.spent)` | Максимальное число |
| `count(list)` | `=count(expenses.item)` | Количество непустых элементов |
| `round(x, n)` | `=round(budget / 7, 2)` | Округляет `x` до `n` знаков после запятой |
| `abs(x)` | `=abs(-45)` | Модуль числа (`45`) |
| `floor(x)` | `=floor(7.8)` | Округление вниз (`7`) |
| `ceil(x)` | `=ceil(7.2)` | Округление вверх (`8`) |
| `if(cond, a, b)` | `=if(guests > 4, "Большой стол", "Маленький")` | Выбирает `a`, если условие верно, и `b`, если ложно |
| `len(value)` | `=len(host)` | Число символов в тексте или элементов в списке |
| `upper(text)` | `=upper(host)` | ТЕКСТ В ВЕРХНЕМ РЕГИСТРЕ |
| `lower(text)` | `=lower(host)` | текст в нижнем регистре |

## Живые графики (`graph-line`, `graph-bar`, `graph-pie`)

Передавайте в графики столбцы таблиц или обычные списки и задавайте `{height=120..600 colors=...}` из цветов `orange`, `blue`, `gold`, `green`, `violet`, `pink`, `teal` или `red` (также всё это можно менять визуально, нажав на сам график):

::media{light="/assets/guide/guide-charts.jpg?v=1" dark="/assets/guide/guide-charts-dark.jpg?v=1" alt="Заметка в Noteelus с живым линейным графиком и круговой диаграммой по данным из столбцов таблицы" caption="Блоки graph-line и graph-pie, построенные напрямую по столбцам таблицы внутри заметки."}

````markdown
```graph-bar План и факт ($) {height=220 colors=blue,orange}
x: expenses.item
y: expenses.plan
y: expenses.spent
```

```graph-pie Структура бюджета {colors=violet,green,blue,orange,teal}
x: ["Аренда", "Еда", "Досуг"]
y: [1150, 378, 165]
```
````

## Справочник параметров карт {#map-settings-reference}

Настраивайте любой блок `map-3d` или `map-2d` через его панель при наведении либо редактируйте текст напрямую:

````markdown
```map-3d Поездка по Азии {height=380 style=dots color=orange unit=km}
- Paris
  date: 2026-04-02
  mode: flight
  Вечерний вылет из CDG.

- Hakone
  date: 2026-04-05
  mode: land
  coords: 35.2324, 139.1069
  Рёкан с видом на Фудзи.
```
````

- **Параметры заголовка**: `height=280..680`, `style=dots|wireframe`, `color=orange|blue|gold|green|violet|pink|teal|red`, `unit=km|mi`, `timeline=full|minimal|off`, `route=on|off`, `visited=on|off`, `graticule=on|off`, `shadow=on|off` и сохранённый ракурс камеры `view=lat,lon,zoom`.
- **Поля этапа**: `date:` (`YYYY-MM-DD`), `mode:` (`auto`, `flight`, `land`, `boat`, `walk`), `coords:` (`lat, lon`), `pays:` / `country:` (двухбуквенный код страны), обычные текстовые заметки и `![Подпись](photo.jpg)`.
