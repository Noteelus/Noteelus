# Fórmulas, campos e gráficos ao vivo

Referência completa da sintaxe para campos interativos, cálculos, tabelas, gráficos e mapas de viagem no Noteelus.

## Campos interativos (`::var`)

Cada linha `::var` vira um campo editável na página renderizada. Alterar o campo à direita atualiza automaticamente o texto simples à esquerda.

```markdown
::var[Anfitrião]{host="Camille"}
::var[Orçamento mensal (R$)]{budget=2450}
::var-edit-int[Convidados]{guests=6}
::var[Massa caseira?]{homemade=true}
::var[Bairro]{area=Alfama options=Alfama,Baixa,"Bairro Alto",Belém}
::var-ro[Endereço]{address="Rua das Flores, 12"}
::var[Parte por pessoa (R$)]{share=${budget / guests}}
::var-hide{remaining=${budget - sum(expenses.spent)}}
```

- `::var-edit-int` aceita apenas números inteiros.
- `options=...` cria uma lista suspensa de escolha.
- `::var-ro` exibe um campo somente leitura.
- `::var-hide` calcula um valor sem exibir cartão de campo, permitindo usar `$remaining` diretamente no texto.

## Cálculos no texto, tabelas nomeadas e valores entre notas

- Exiba uma variável no meio do texto com `$name`, ou calcule uma expressão dentro de `${...}` (por exemplo `${budget - sum(expenses.spent)}`).
- Escreva `Table: Expenses` (ou `Table: Despesas`) logo acima de uma tabela para dar nome a ela. Comece células com `=` para criar fórmulas (referenciando outras colunas da mesma linha, como `=plan - spent`, ou colunas inteiras, como `=sum(expenses.spent)`), e adicione `{bg=green}`, `{bg=red}` ou `{bg=blue}` ao final de uma célula para colori-la.
- Leia valores de uma nota vinculada (`::note[Orçamento]{budget=UUID}`) usando `$budget.remaining`.

## Todas as 13 funções integradas

| Função | Exemplo | O que calcula |
|:-------|:--------|:--------------|
| `sum(list)` | `=sum(expenses.spent)` | Soma dos números em uma coluna ou lista |
| `avg(list)` | `=avg(expenses.spent)` | Média dos números |
| `min(list)` | `=min(expenses.spent)` | Menor número |
| `max(list)` | `=max(expenses.spent)` | Maior número |
| `count(list)` | `=count(expenses.item)` | Quantidade de itens não vazios |
| `round(x, n)` | `=round(budget / 7, 2)` | Arredonda `x` para `n` casas decimais |
| `abs(x)` | `=abs(-45)` | Valor absoluto (`45`) |
| `floor(x)` | `=floor(7.8)` | Arredonda para baixo (`7`) |
| `ceil(x)` | `=ceil(7.2)` | Arredonda para cima (`8`) |
| `if(cond, a, b)` | `=if(guests > 4, "Mesa grande", "Pequena")` | Escolhe `a` se verdadeiro, `b` se falso |
| `len(value)` | `=len(host)` | Caracteres de um texto ou itens de uma lista |
| `upper(text)` | `=upper(host)` | Texto em MAIÚSCULAS |
| `lower(text)` | `=lower(host)` | texto em minúsculas |

## Gráficos ao vivo (`graph-line`, `graph-bar`, `graph-pie`)

Alimente gráficos com colunas de tabela ou listas simples e defina `{height=120..600 colors=...}` usando `orange`, `blue`, `gold`, `green`, `violet`, `pink`, `teal` ou `red` (ou ajuste visualmente clicando no gráfico renderizado):

::media{light="/assets/guide/guide-charts.jpg?v=2" dark="/assets/guide/guide-charts-dark.jpg?v=2" alt="Nota no Noteelus exibindo gráficos de linha e pizza em tempo real alimentados por colunas de tabela" caption="Blocos graph-line e graph-pie gerados diretamente das colunas de uma tabela dentro da nota."}

````markdown
```graph-bar Planejado vs Gasto (R$) {height=220 colors=blue,orange}
x: expenses.item
y: expenses.plan
y: expenses.spent
```

```graph-pie Divisão do orçamento {colors=violet,green,blue,orange,teal}
x: ["Aluguel", "Alimentação", "Lazer"]
y: [1150, 378, 165]
```
````

## Referência de configurações do mapa {#map-settings-reference}

Ajuste qualquer bloco `map-3d` ou `map-2d` pela barra ao passar o mouse, ou edite o texto diretamente:

````markdown
```map-3d Viagem à Ásia {height=380 style=dots color=orange unit=km}
- Paris
  date: 2026-04-02
  mode: flight
  Partida à noite de CDG.

- Hakone
  date: 2026-04-05
  mode: land
  coords: 35.2324, 139.1069
  Ryokan com vista para o Monte Fuji.
```
````

- **Opções do cabeçalho**: `height=280..680`, `style=dots|wireframe`, `color=orange|blue|gold|green|violet|pink|teal|red`, `unit=km|mi`, `timeline=full|minimal|off`, `route=on|off`, `visited=on|off`, `graticule=on|off`, `shadow=on|off` e visão salva da câmera `view=lat,lon,zoom`.
- **Campos de etapa**: `date:` (`AAAA-MM-DD`), `mode:` (`auto`, `flight`, `land`, `boat`, `walk`), `coords:` (`lat, lon`), `pays:` / `country:` (código de 2 letras), notas em texto simples e `![Legenda](photo.jpg)`.
