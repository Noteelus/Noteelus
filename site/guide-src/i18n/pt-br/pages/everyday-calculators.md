# Orçamentos, receitas e listas ao vivo

O Noteelus calcula totais, escala quantidades e atualiza gráficos dentro de notas comuns, sem precisar abrir uma planilha separada para contas do dia a dia.

## Escale receitas automaticamente

Coloque um contador de **Porções** no topo de uma nota de receita. Sempre que você mudar esse número para 2, 6 ou 10 pessoas, o peso de cada ingrediente na tabela se atualiza na hora. Você também pode incluir um seletor Sim / Não (como *Massa caseira?*) para exibir instruções correspondentes.

::media{light="/assets/guide/guide-recipe.jpg?v=3" dark="/assets/guide/guide-recipe-dark.jpg?v=3" alt="Nota de receita Torta de Maçã da Vovó no Noteelus com contador de porções, seletor de massa caseira e tabela de ingredientes com escala automática." caption="Altere 'Quantas porções?' na página para recalcular automaticamente a quantidade de cada ingrediente."}

> [!tip] Prático na cozinha
> Fixe a janela no topo no computador (*Sempre no topo*) ou abra a receita no celular Android via [Sincronização entre computador e celular](/guide/phone-and-sync/). Você pode até anexar um áudio curto de timer logo abaixo dos passos.

## Acompanhe orçamentos mensais e de viagem

Anote despesas planejadas e reais em uma tabela simples. Sempre que você altera um número, as diferenças por linha, os totais das colunas, o saldo restante e os gráficos embutidos são atualizados imediatamente.

::media{light="/assets/guide/guide-smart-notes.jpg?v=3" dark="/assets/guide/guide-smart-notes-dark.jpg?v=3" alt="Nota de Orçamento Mensal no Noteelus em tela dividida com cartão interativo de orçamento, tabela Despesas calculada e gráfico de barras Planejado vs Gasto." caption="Edite um número na nota ou na tabela para atualizar totais, saldo restante e gráficos de barras imediatamente."}

:::example[Exemplo de orçamento mensal ao vivo]
::var[Orçamento mensal (R$)]{budget=2200}

Table: Despesas
| Item | Planejado | Gasto | Dif |
|:-----|----------:|------:|----:|
| Aluguel | 1150 | 1150 | =planejado - gasto |
| Alimentação | 420 | 378 {bg=green} | =planejado - gasto |
| Lazer | 120 | 165 {bg=red} | =planejado - gasto |
| **Total** | =sum(despesas.planejado) | =sum(despesas.gasto) | =sum(despesas.dif) |

Restante: **${budget - sum(despesas.gasto)} BRL**
---result---
::var[Orçamento mensal (R$)]{budget=2200}

| Item | Planejado | Gasto | Dif |
|:-----|----------:|------:|----:|
| Aluguel | 1150 | 1150 | 0 |
| Alimentação | 420 | 378 {bg=green} | 42 |
| Lazer | 120 | 165 {bg=red} | -45 |
| **Total** | 1690 | 1693 | -3 |

Restante: **507 BRL**
:::

## Crie tabelas e gráficos pela barra de ferramentas

Você não precisa decorar sintaxe para usar notas ao vivo:

- **Insira blocos prontos**: Clique em **Campo**, **Tabela** ou **Gráfico** na barra inferior (ou clique com o botão direito na nota) para inserir um modelo inicial.
- **Edição rápida de tabelas**: Passe o mouse sobre uma tabela e clique nos botões **+** na borda direita ou inferior para adicionar colunas e linhas. Pressione [[Tab]] para avançar entre células, [[Enter]] para adicionar uma nova linha abaixo, ou clique com o botão direito em uma célula para colorir de verde, vermelho ou azul. Você também pode colocar **imagens incorporadas e caixas de seleção interativas** direto nas células da tabela.
- **Controles visuais de gráfico**: Clique ou passe o mouse sobre qualquer gráfico (**Linha**, **Barras** ou **Pizza**) para mudar tipo, cores, título ou altura sem editar texto.

*(Para ver todas as 13 funções integradas, campos de seleção e totais entre notas, consulte [Fórmulas, campos e gráficos ao vivo](/guide/formulas-and-charts/).)*
