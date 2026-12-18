# Busca semântica e visual

Encontre notas, documentos PDF, fotos, vídeos, gravações de voz e itens copiados pelo significado no macOS e no Windows, mesmo quando você não lembra as palavras exatas.

Tudo roda localmente no seu computador com o modelo **EmbeddingGemma 2 (Q4, Apache 2.0)** via ONNX Runtime. Nada é enviado a servidores externos de IA e o recurso permanece desativado até que você escolha ativá-lo e baixar um pacote.

::media{light="/assets/guide/guide-semantic-search.jpg?v=2" dark="/assets/guide/guide-semantic-search-dark.jpg?v=2" alt="Configurações de Busca semântica do Noteelus mostrando os pacotes Texto, Visão e Áudio, sincronização de índice no Google Drive, resultados híbridos da Busca rápida e o cartão Mapa de notas." caption="Ative a busca semântica em Configurações -> Busca semântica, baixe os pacotes desejados e explore notas relacionadas na Busca rápida e no Mapa de notas no computador e no celular."}

## 1. Ativar e baixar pacotes do modelo

1. Abra **Configurações → Busca semântica** no computador.
2. Ative **Ativar busca semântica**.
3. Baixe sob demanda apenas os pacotes de que precisa:
   - **Texto e documentos (~206 MB)**: indexa notas, blocos de código, anexos PDF/DOCX/ODT/RTF/Markdown, busca MCP e texto da área de transferência.
   - **Visão (+109 MB, opcional)**: indexa fotos, GIFs, quadros de vídeo e imagens copiadas para buscar por descrição sem depender de legendas.
   - **Áudio (+189 MB, opcional)**: indexa gravações de voz e arquivos de áudio pelo sentido.

Cada arquivo baixado é validado por soma SHA-256. Quando uma nova versão do modelo fica disponível, um banner permite atualizar ou adiar.

Após 5 minutos de inatividade, o motor descarrega automaticamente da memória RAM para voltar a 0 MB em repouso.

## 2. Onde a busca semântica funciona

Depois de instalada, a busca por significado complementa a busca por palavras-chave em cinco pontos do Noteelus:

- **Busca rápida (`⌘P` / `Ctrl+P`) e Explorador**: resultados exatos aparecem imediatamente, seguidos após uma breve pausa por correspondências semânticas marcadas com **Semântica**, **Visual** ou **Áudio**.
- **Mapa de notas (`⇧⌘G` / `Ctrl+Shift+G`)**: abra o ícone de mapa na barra lateral para explorar suas notas indexadas em uma constelação 2D com grupos temáticos, links `::note`, visão de radar Local em torno de uma nota selecionada, conceitos-chave, notas mais próximas e blocos vetorizados.
- **Biblioteca de Arquivos**: abra a galeria e descreva o conteúdo de uma foto, vídeo, som ou PDF para encontrá-lo sem saber o nome exato do arquivo.
- **Histórico da área de transferência (Maccy)**: pesquise por ideia entre textos e capturas copiadas (os vetores ficam apenas localmente em `clipboard-history/vectors.bin`, nunca no Drive, e são removidos assim que o item expira ou é apagado).
- **Assistentes de IA (MCP)**: quando o servidor MCP local está ativo, a ferramenta `search_notes` aceita os modos `hybrid` (padrão), `lexical` e `semantic`.

## 3. Explore seu Mapa de notas

::media{light="/assets/guide/guide-notes-map.jpg?v=2" dark="/assets/guide/guide-notes-map-dark.jpg?v=2" alt="Mapa de notas interativo no Noteelus exibindo nebulosas de grupos temáticos, conexões semânticas, links ::note, mídias indexadas e o inspetor flutuante com conceitos-chave, notas mais próximas, onda vetorial 256D e blocos vetorizados." caption="Abra o Mapa de notas pela barra lateral ou com ⇧⌘G / Ctrl+Shift+G para explorar grupos semânticos, conexões e blocos vetorizados."}

- **Abrir o mapa**: clique no ícone do mapa na barra lateral ou pressione `⇧⌘G` (`Ctrl+Shift+G` no Windows e Linux).
- **Modos Tudo e Local**: alterne entre **Tudo** (constelação 2D completa com nebulosas temáticas, conexões semânticas, links `::note` e filtros por Espaço ou similaridade) e **Local** (anéis concêntricos de proximidade centralizados na nota selecionada).
- **Inspetor flutuante**: selecione qualquer nó para ver seus conceitos-chave, notas mais próximas com percentual de similaridade, forma de onda vetorial 256D e blocos vetorizados, abrir a nota ou ativar a visão Local.
- **Reindexação automática**: sempre que você edita uma nota, seus vetores são atualizados em segundo plano. Você também pode reindexar sob demanda pelo indicador de cobertura no topo do mapa ou em **Configurações → Busca semântica**.

## 4. Celular e sincronização pelo Google Drive

Os celulares não baixam modelos ONNX nem executam cálculos pesados de IA. Ative **Sincronizar índice via Google Drive** no computador:

- O computador calcula vetores quantizados compactos (256 dimensões, `int8`) e os sincroniza pelo seu próprio Google Drive (`semantic-index.nidx`).
- Android e iOS leem diretamente esse índice para exibir o **Mapa de notas** no celular com zero download de modelo ou cálculo local.

## 5. Privacidade, pastas bloqueadas e Cofre de senhas

- **Processamento 100% local**: textos, imagens e áudios permanecem no seu computador sem chamadas a APIs externas.
- **Pastas criptografadas**: pastas desbloqueadas armazenam apenas vetores selados com AES-GCM (`sealed-semantic-index.nidx` no Drive), e áudios criptografados são decodificados apenas em memória sem gravar arquivos temporários.
- **Exclusão rigorosa**: pastas bloqueadas permanecem invisíveis e o **Cofre** (senhas, códigos 2FA e cartões) nunca é indexado. A indexação também pausa quando o **Bloqueio do app** está ativo.

> [!tip] Fácil de desativar ou remover
> Você pode desligar a busca semântica ou excluir os pacotes de Visão, Áudio ou Texto a qualquer momento em **Configurações → Busca semântica** sem afetar suas notas ou arquivos.
