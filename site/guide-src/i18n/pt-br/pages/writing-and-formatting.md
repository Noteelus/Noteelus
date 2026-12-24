# Escrita, formatação e links entre notas

Formate notas usando os botões da barra inferior ou digite Markdown simples diretamente na tela dividida. Ao contrário do Markdown estrito, **uma única quebra de linha aparece exatamente onde você pressiona Enter**.

## Estilos de texto, cores e destaques

:::example[Estilos de texto e cores em linha]
**Negrito**, *itálico*, ***ambos***, ~~tachado~~ e `código em linha`.

:red[Urgente], :green[confirmado], :blue[referência], :hl[destacado] e :u[sublinhado].

Rota: Paris -> Lisboa.
---result---
**Negrito**, *itálico*, ***ambos***, ~~tachado~~ e `código em linha`.

:red[Urgente], :green[confirmado], :blue[referência], :hl[destacado] e :u[sublinhado].

Rota: Paris -> Lisboa.
:::

> [!note] Símbolos literais
> Coloque uma barra invertida `\` antes de um símbolo para mantê-lo como texto comum (por exemplo `\$budget` ou `\*sem itálico\*`).

## Títulos, listas e caixas de seleção interativas

Comece uma linha com `#` até `######` para títulos, `-` para listas com marcadores, `1.` para listas numeradas e `- [ ]` ou `- [x]` para caixas de seleção interativas que você marca direto na página renderizada.

:::example[Listas de seleção interativas]
- [x] Reservar hotel em Alfama
- [ ] Baixar mapa offline
- [ ] Separar adaptador universal
---result---
- [x] Reservar hotel em Alfama
- [ ] Baixar mapa offline
- [ ] Separar adaptador universal
:::

## Blocos de aviso e seções recolhíveis

Use blocos de aviso (`tip`, `note`, `important` ou `warning`) para destacar pontos importantes:

```markdown
> [!tip] Título opcional
> Lembrete útil ou dica rápida.

> [!warning]
> Tenha atenção antes de fazer isso.
```

Oculte listas longas ou detalhes extras dentro de um bloco recolhível `:::details` (adicione `{open}` para iniciar aberto):

```markdown
:::details[Clique para abrir a lista de bagagem]
- Capa de chuva
- Carregador de viagem
:::

:::details[Aberto por padrão]{open}
Começa expandido automaticamente.
:::
```

## Links da web e notas vinculadas

- **Links da web**: Cole qualquer endereço `https://...` diretamente, ou escreva `[Noteelus](https://noteelus.github.io/)`. Você pode escolher qual navegador abre os links por Espaço, Contêiner, Pasta ou Nota (veja [Espaços, navegadores e busca rápida](/guide/spaces-and-organization/#choose-which-web-browser-opens-your-links)).
- **Vincular outra nota**: Digite `::note[` no editor (ou clique em **Vincular nota** na barra de ferramentas) para escolher qualquer nota do seu espaço de trabalho:

```markdown
::note[Orçamento mensal]{budget=c436986d-64b8-4c57-91d0-789b124f22ba}
```

Clicar no cartão abre essa nota, e você também pode ler as variáveis dela (como `$budget.remaining`) dentro da nota atual.

## Web Clips (Cartões web) {#web-clips-visual-cards}

Quando você salva uma página com o [Webclip da barra](/guide/quick-capture-and-clipboard/#4-quick-note-screen-ocr-webclip), o Noteelus insere um bloco contêiner `:::webclip` (`mode="easel"`, `mode="article"` ou `mode="bookmark"`):

```markdown
:::webclip[Guia do usuário do Noteelus]{url="https://noteelus.github.io/guide/" mode="easel" vw=1280 vh=800 sy=0 updated="2026-12-11T09:00:00Z" domain="noteelus.github.io"}
![Guia do usuário do Noteelus](webclip_snapshot.png)
:::
```

- **Cartão web (`easel`)**: Renderiza o registro capturado dentro de um cartão interativo com um botão **Atualizar** de um clique e atributos opcionais `crop="left,top,width,height"` / rolagem (`vw`, `vh`, `sy`).
- **Artigo (`article`)** e **Marcador (`bookmark`)**: Mantêm o texto Markdown extraído para leitura offline ou o resumo `excerpt` dentro do mesmo bloco `:::webclip`, viajando junto com a nota.

## Tamanho e disposição de imagens no texto

Além de usar o **Editor de foto** visual, você pode ajustar como uma foto inserida aparece na página com atributos opcionais:

```markdown
![Pôr do sol em Lisboa](photo.png){w=60% align=center}
![Detalhe ampliado](photo.png){w=40% crop=50,10,45,60}
![Girada](photo.png){w=30% rot=90}
```

## Imagens e caixas de seleção dentro de tabelas

Você pode colocar imagens incorporadas (`![Alt](photo.png)`) e caixas de seleção interativas (`[ ]` / `[x]`) diretamente dentro das células de uma tabela para montar listas visuais, quadros comparativos ou tabelas de bagagem. Tabelas grandes rolam e são virtualizadas com fluidez para manter notas longas rápidas.
