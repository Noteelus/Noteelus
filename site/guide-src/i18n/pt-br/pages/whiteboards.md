# Quadros brancos infinitos

Crie diagramas de arquitetura, mapas mentais e painéis visuais direto no Noteelus, como arquivo `.noteeboard` independente na sua árvore ou incorporado dentro de qualquer nota Markdown.

::media{light="/assets/guide/guide-whiteboard.jpg?v=2" dark="/assets/guide/guide-whiteboard-dark.jpg?v=2" alt="Quadro branco infinito do Noteelus com grupos, conectores rotulados, lembretes, cartão de nota vinculada e minimapa" caption="Architecture Atlas no Noteelus com molduras, formas, conectores ortogonais, lembretes, cartão de nota vinculada e controles do minimapa."}

## O que você pode colocar no quadro

- **Formas e molduras**: Retângulos, caixas arredondadas, losangos, círculos e molduras nomeadas para agrupar blocos.
- **Lembretes e texto**: Notas adesivas coloridas e rótulos de texto soltos.
- **Conectores**: Setas e linhas ortogonais conectadas às formas com rótulo opcional.
- **Tinta livre**: Caneta para esboços rápidos ao lado de diagramas estruturados.
- **Cartões de nota vinculados**: Arraste uma nota como cartão interativo para abrir a nota original direto do esquema.
- **Navegação e minimapa**: Dê zoom e navegue por uma tela infinita, alterne a grade e centralize usando o minimapa no canto inferior direito.

## Quadro independente ou incorporado na nota

- **Quadro independente**: Crie pelo menu lateral ou de pasta; ele abre em largura total no Espaço ativo e sincroniza com suas notas.
- **Quadro incorporado**: Exiba um `.noteeboard` dentro de uma nota para manter texto, tabelas e diagramas na mesma página.

## Referência de sintaxe

Incorpore um quadro existente dentro de uma nota Markdown usando um bloco `board`:

````markdown
```board Architecture Atlas {file=d4e5f601-7a8b-4c9d-9e0f-112233445566.noteeboard h=320}
```
````

- `file`: Nome do arquivo `.noteeboard` salvo na pasta de arquivos do Espaço ativo.
- `h`: Altura opcional da prévia dentro da nota (por exemplo, `240` a `560`).
