# IA local, tradução e Borracha mágica

No macOS, Windows e Linux, o Noteelus inclui ferramentas opcionais de IA local que funcionam totalmente offline no seu computador: um tradutor local, um assistente de escrita no editor, **Perguntar às minhas notas**, **Borracha mágica** para fotos e tradução OCR integrada.

Esses recursos usam modelos ONNX locais (**Qwen3-1.7B INT4**, **LaMa**, **RT-DETR-v2** e **PP-OCRv5 / Apple Vision / Manga-OCR**) sem chamadas para serviços na nuvem. Tudo fica desativado até você baixar o pacote.

## 1. Ativar e baixar o pacote de IA local

1. Abra **Configurações → Inferência local** no computador.
2. Instale **HQs e Comics (~1,7 GB)**. Esse único pacote ativa tanto a tradução offline de quadrinhos quanto todas as ferramentas de IA local desta página. Ative também a opção de tradução se você for traduzir quadrinhos.
3. Opcional: adicione **Mangá e Manhwa (~535 MB)** para OCR vertical em japonês, coreano e chinês.

Se você abrir uma ferramenta de IA local antes de instalar o pacote, o Noteelus exibe um aviso de download em um clique dentro da própria janela. Cada arquivo baixado é verificado por hash SHA-256.

A inferência ONNX local roda apenas no computador. No Android e no iOS, índices semânticos e traduções de quadrinhos gerados no computador são sincronizados pelo Google Drive ou LAN para leitura no celular.

## 2. Tradutor local offline

Traduza textos entre 14 idiomas com detecção automática do idioma de origem, troca de idiomas, colagem da área de transferência, **OCR de imagem**, cópia e **Salvar como nota**.

Abra o **Tradutor local** em qualquer um destes pontos:

- **Busca rápida (`⌘P` / `Ctrl+P`)**: selecione **Tradutor local**.
- **Barra do editor**: clique em **IA local** e depois em **Tradutor local**.
- **Barra de menus / bandeja do sistema**: clique com o botão esquerdo em `#` e abra **Tradutor local**.
- **Tiny Noteelus**: clique no botão **Tradutor local** para traduzir o texto da aba ativa.
- **Histórico da área de transferência**: clique no botão de traduzir em qualquer texto ou imagem copiada (imagens passam primeiro por OCR local).

## 3. Assistente de escrita e organização de notas

Na barra de ferramentas do editor, abra o menu **IA local** para transformar o texto selecionado, o parágrafo atual ou toda a nota:

- **Traduzir seleção / parágrafo**: visualize a tradução, substitua no lugar ou insira abaixo em modo bilíngue.
- **Traduzir toda a nota**: tradução bloco por bloco preservando a formatação do Noteelus. Substitua a nota ou crie uma **Nova nota copiada**.
- **Corrigir ortografia e gramática**: corrige erros de digitação e redação.
- **Reescrever**: escolha **Mais conciso**, **Mais claro** ou **Mais formal**.
- **Limpar texto colado / OCR**: remove quebras de linha indesejadas e falhas de reconhecimento.
- **Resumir pontos-chave**: transforma uma nota longa em tópicos curtos.
- **Estruturar ata de reunião**: organiza anotações em seções claras.
- **Extrair tarefas → Agenda**: detecta tarefas, prazos e prioridades para adicionar as selecionadas à sua [Agenda semanal](/guide/weekly-agenda/).
- **Auto-organizar (título, resumo, tags)**: sugere título, resumo curto e tags para aplicar em um clique.

## 4. Perguntar às minhas notas (Mini-RAG local)

Pressione [[⌘P]] ([[Ctrl+P]] no Windows e Linux), digite uma pergunta em linguagem natural sobre suas notas e clique em **Perguntar às minhas notas**.

O Noteelus reúne os trechos mais relevantes combinando a [Busca semântica e visual](/guide/semantic-search/) (EmbeddingGemma 2) com busca lexical e gera uma resposta local com Qwen3-1.7B. Os cartões de fonte clicáveis abaixo da resposta abrem cada nota citada diretamente.

## 5. Borracha mágica em fotos (LaMa)

Apague objetos, detalhes ou textos indesejados de uma foto localmente com o modelo LaMa:

1. Abra o menu **•••** de uma foto em uma nota e escolha **Editar imagem** (ou ative a ferramenta no editor de fotos no computador).
2. Selecione **Borracha mágica** e ajuste o tamanho do **Pincel**.
3. Pinte sobre o item ou texto que deseja remover e clique em **Apagar**.
4. Use **Desfazer** para reverter ou **Limpar máscara** para refazer a seleção.

## 6. Tradução OCR, captura rápida e quadrinhos

- **Imagens nas notas**: abra **••• → Extrair texto** e use a barra **Traduzir** integrada para traduzir o texto reconhecido, com opções para **Copiar** ou **Inserir tradução**.
- **Cartão de prévia após captura**: em capturas de tela, clique em **OCR e Traduzir** para ler e traduzir o texto na hora.
- **Nota rápida**: use **Auto-organizar** e **Traduzir** antes de salvar.
- **Tradução de quadrinhos**: o mesmo pacote de IA local alimenta a tradução offline de balões, troca VO/VF e retoque na [Biblioteca de quadrinhos e leitor](/guide/comic-library/).

## 7. Privacidade e pastas bloqueadas

- **Processamento 100% local**: textos, capturas, fotos e perguntas são processados no seu computador e nunca enviados para um servidor de IA externo.
- **Pastas seladas e bloqueadas**: contêineres bloqueados não são abertos. Caches ligados a pastas criptografadas permanecem criptografados e são apagados ao bloquear.

> [!tip] Fácil de remover quando quiser
> Você pode excluir os pacotes baixados ou limpar o cache de tradução a qualquer momento em **Configurações → Inferência local** sem afetar suas notas nem seus anexos.
