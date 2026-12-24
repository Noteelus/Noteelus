# Atalhos e guia rápido

Atalhos de teclado no computador para macOS e Windows/Linux, seguidos de uma folha de cola compacta da sintaxe.

## Navegação e Espaços

| Ação | macOS | Windows / Linux |
|:-----|:------|:----------------|
| Paleta de comando rápida (buscar notas e ações) | [[⌘P]] | [[Ctrl+P]] |
| Abrir Galeria unificada Mídia | [[⇧⌘F]] | [[Ctrl+Shift+F]] |
| Abrir ou fechar a Agenda semanal | [[⇧⌘A]] | [[Ctrl+Shift+A]] |
| Abrir o Mapa de notas | [[⇧⌘G]] | [[Ctrl+Shift+G]] |
| Nota anterior no histórico | [[⌘[]] | [[Alt+←]] |
| Próxima nota no histórico | [[⌘]]] | [[Alt+→]] |
| Ir para o Espaço 1 a 9 | [[Ctrl+1]] … [[Ctrl+9]] | [[Alt+1]] … [[Alt+9]] |
| Alternar Espaços para esquerda / direita | [[Ctrl+Alt+←]] / [[Ctrl+Alt+→]] | [[Ctrl+Alt+←]] / [[Ctrl+Alt+→]] |

## Captura global e área de transferência (Computador)

Estes atalhos funcionam a partir de qualquer aplicativo enquanto o Noteelus estiver rodando (personalize ou desative cada um em **Configurações → Bandeja, Capturas e Área de transferência**):

| Ação | macOS | Windows / Linux |
|:-----|:------|:----------------|
| Abrir Histórico da área de transferência | [[⌃⇧V]] | [[Ctrl+Alt+Shift+V]] |
| Nota rápida | [[⌃⇧N]] | [[Ctrl+Alt+Shift+N]] |
| Captura de tela (Área / Janela / Tela cheia) | [[⌃⇧2]] | [[Ctrl+Alt+Shift+2]] |
| Alternar Área / Janela na captura | [[Space]] | [[Space]] |
| Salvar captura anotada no disco | [[⌘S]] | [[Ctrl+S]] |
| Captura com rolagem manual | [[⌃⇧3]] | [[Ctrl+Alt+Shift+3]] |
| Gravar vídeo e áudio | [[⌃⇧4]] | [[Ctrl+Alt+Shift+4]] |
| Webclip (Cartão web / Artigo / Marcador) | [[⌃⇧W]] | [[Ctrl+Alt+Shift+W]] |

Dentro da paleta do **Histórico da área de transferência** (`⌃⇧V` / `Ctrl+Alt+Shift+V`):

| Ação | macOS | Windows / Linux |
|:-----|:------|:----------------|
| Colar item selecionado no aplicativo anterior | [[Enter]] | [[Enter]] |
| Colar como texto simples | [[Shift+Enter]] | [[Shift+Enter]] |
| Enviar item selecionado para o Noteelus | [[⌘Enter]] | [[Ctrl+Enter]] |
| Fixar / desafixar item selecionado | [[⌘P]] | [[Ctrl+P]] |

## Escrita, formatação e tabelas

| Ação | macOS | Windows / Linux |
|:-----|:------|:----------------|
| Localizar na nota atual | [[⌘F]] | [[Ctrl+F]] |
| Localizar e substituir na nota atual | [[⌥⌘F]] | [[Ctrl+H]] |
| Negrito / Itálico / Sublinhado | [[⌘B]] / [[⌘I]] / [[⌘U]] | [[Ctrl+B]] / [[Ctrl+I]] / [[Ctrl+U]] |
| Inserir link / link para nota | [[⌘K]] | [[Ctrl+K]] |
| Desfazer / Refazer | [[⌘Z]] / [[⇧⌘Z]] | [[Ctrl+Z]] / [[Ctrl+Y]] |
| Próxima célula / célula anterior da tabela | [[Tab]] / [[Shift+Tab]] | [[Tab]] / [[Shift+Tab]] |
| Inserir linha abaixo na tabela | [[Enter]] | [[Enter]] |

## Editor de vídeo assistido

| Ação | Atalho |
|:-----|:-------|
| Reproduzir / Pausar prévia do corte final | [[Space]] |
| Reiniciar reprodução do início | Botão reiniciar |
| Marcar Iniciar / Terminar aqui | [[I]] / [[O]] |
| Dividir trecho no cursor | [[S]] |
| Efeitos de vídeo (Zoom, Destaque, Desfoque, Velocidade) | Passar o mouse no botão de efeitos |
| Avançar ou voltar quadro / Saltar ±1s | [[←]] / [[→]] (segure [[Shift]] para ±1s) |
| Zoom na linha do tempo | [[⌘]] / [[Ctrl]] + rolagem |

## Guia rápido de sintaxe em uma página

````markdown
# Título 1       ## Título 2
**negrito**  *itálico*  ~~tachado~~  `código`  a -> b
:red[vermelho]  :green[verde]  :blue[azul]  :hl[destaque]  :u[sublinhado]

- [ ] Item de lista de seleção
> [!tip] Título do aviso
> Texto útil da dica.

:::details[Seção recolhível]
Detalhes ocultos aqui.
:::

::var[Orçamento (R$)]{budget=2200}
::var-hide{left=${budget - sum(despesas.gasto)}}
::note[Nota vinculada]{ref=UUID}

Table: Despesas
| Item | Planejado | Gasto | Dif |
|:-----|----------:|------:|----:|
| Alimentação | 420 | 378 {bg=green} | =planejado - gasto |
| **Total** | =sum(despesas.planejado) | =sum(despesas.gasto) | =sum(despesas.dif) |

```graph-bar Orçamento {height=220 colors=blue,orange}
x: despesas.item
y: despesas.planejado
y: despesas.gasto
```

```map-3d Viagem {height=380 style=dots color=orange unit=km}
- Paris
  date: 2026-04-02
  mode: flight
- Tóquio
```
````
