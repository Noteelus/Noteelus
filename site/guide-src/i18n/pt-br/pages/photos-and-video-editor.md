# Fotos, vídeos e editor assistido

Solte fotos, GIFs animados, vídeos, áudios de voz e PDFs diretamente em qualquer nota. O Noteelus também traz editores integrados de foto e vídeo para você recortar imagens e cortar trechos de clipes sem sair do app.

## Adicionando e organizando mídias

- **Importação rápida**: Arraste arquivos para uma nota, cole uma captura da área de transferência ou clique em **Mídia** na barra de ferramentas.
- **Galerias lado a lado**: Coloque duas ou mais fotos na mesma linha para organizá-las em uma galeria horizontal.
- **GIFs animados**: Reproduzem direto na nota. Passe o mouse ou toque em um GIF para pausar ou retomar, ou desative a reprodução automática em *Configurações → Aparência*.
- **Extraia o texto de uma imagem**: Abra o menu **•••** da imagem e escolha **Extrair o texto**. O Noteelus lê a imagem no seu dispositivo, mostra o texto para você corrigir e depois o insere abaixo da imagem ou o copia. No computador, com o pacote de [IA local](/guide/local-ai/) instalado, você também pode traduzir o texto extraído na própria janela. No Android ele lê o alfabeto latino, e também chinês quando o celular está em chinês. No Linux, instale antes o Tesseract.
- **Reaproveite sem duplicar**: Usar a mesma imagem ou PDF em várias notas guarda apenas uma cópia. Em **Anexar arquivo(s)**, clique em **Usar arquivos anteriores** para escolher qualquer item que já está no seu espaço de trabalho.

## Editor de foto assistido

Ative **Editar antes de importar** dentro de **Anexar arquivo(s)** para ajustar uma foto antes de colocá-la na nota:

- Arraste a moldura de recorte livremente ou escolha uma proporção pronta (**Original**, **1:1**, **16:9**, **4:3** ou **3:2**).
- Gire 90° para a esquerda ou direita, inverta na horizontal ou na vertical e acompanhe as dimensões de saída ao vivo.
- Digite uma legenda opcional abaixo da prévia antes de clicar em **Adicionar**.
- **Borracha mágica (computador)**: Em uma foto de uma nota, abra **••• → Editar imagem**, ative a **Borracha mágica** e pinte sobre um objeto ou texto para apagá-lo localmente com LaMa. Veja [IA local, tradução e Borracha mágica](/guide/local-ai/).

::media{light="/assets/guide/guide-image-editor.jpg?v=3" dark="/assets/guide/guide-image-editor-dark.jpg?v=3" alt="Editor de foto assistido do Noteelus mostrando uma foto do pôr do sol em Lisboa com moldura de recorte interativa, proporções predefinidas e botões de girar e inverter." caption="Recorte, gire, inverta e adicione legenda às fotos antes de inseri-las em uma nota."}

## Editor de vídeo assistido {#assisted-video-editor}

Apare o início e o fim de um vídeo, corte uma pausa no meio, adicione efeitos visuais ou remova o áudio com ruído direto no Noteelus. O Editor de vídeo funciona tanto **antes da importação** quanto **depois de importar** (clique em **••• → Editar vídeo** em qualquer vídeo já inserido na nota).

::media{light="/assets/guide/guide-video-editor.jpg?v=3" dark="/assets/guide/guide-video-editor-dark.jpg?v=3" alt="Editor de vídeo assistido do Noteelus mostrando uma linha do tempo com trechos mantidos e cortados, controles de Início e Fim, botão de efeitos de vídeo e seletor de faixa de áudio." caption="Apare as pontas, corte trechos do meio, adicione efeitos de zoom, destaque, desfoque ou velocidade, veja a prévia com a barra de espaço e escolha a faixa de áudio."}

### Como aparar, cortar e adicionar efeitos

1. **Definir início e fim**: Arraste as alças na linha do tempo ou mova o cursor e clique em **Iniciar aqui** ([[I]]) e **Terminar aqui** ([[O]]).
2. **Cortar um trecho do meio**: Posicione o cursor onde a parte indesejada começa e clique em **Dividir** ([[S]]), divida novamente onde a parte boa retoma, selecione o trecho indesejado e clique em **Cortar trecho**.
3. **Adicionar efeitos de vídeo**: Passe o mouse sobre o botão de efeitos para escolher **Zoom**, **Destaque**, **Desfoque** ou **Velocidade**, depois posicione e redimensione os efeitos direto na linha do tempo.
4. **Pré-visualizar o resultado**: Pressione [[Space]] (ou clique em **Reproduzir**) para assistir ao vídeo pulando os trechos cortados antes de exportar, e clique no botão de reiniciar para voltar ao início.
5. **Zoom na linha do tempo**: Use `+` / `−` (ou [[⌘]]/[[Ctrl]] + rolagem) para ampliar e fazer cortes precisos.
6. **Faixa de áudio e quadro de capa**: Em vídeos com várias faixas, escolha qual faixa de áudio manter ou selecione **Sem áudio** para silenciar. Depois de inserir na nota, clique em **••• → Escolher prévia** para definir o quadro exato exibido na página.
7. **Avanço e retrocesso por toque duplo no celular**: Na reprodução em tela cheia ou visualização ampla no Android, dê dois toques no lado esquerdo ou direito do vídeo para voltar ou avançar 5 segundos (toque novamente para encadear ±10s, ±15s).

> [!tip] Qualidade original preservada sempre que possível
> O Noteelus evita recodificações desnecessárias em cortes compatíveis e aceita arquivos `.mp4`, `.mov`, `.mkv`, `.webm` e `.avi`.

## Galeria unificada Mídia

Clique em **Mídia** na barra esquerda (ou pressione [[⇧⌘F]] / [[Ctrl+Shift+F]]) para navegar por todos os anexos do seu espaço de trabalho:

- Filtre por **Imagens**, **GIFs**, **Vídeos**, **Sons** ou **PDFs**.
- Escolha um arquivo e clique em **Filtrar** para ver os arquivos semelhantes, ocultá-los ou ocultar todos os arquivos que uma nota usa. As mesmas opções estão no menu `⋮` de cada arquivo. Encontrar arquivos semelhantes requer a Busca semântica.
- Os filtros ativos aparecem primeiro na linha dos tipos de arquivo. Clique em um para removê-lo.
- Veja **quais notas usam cada arquivo** e vá direto para qualquer uma delas.
- **Importar arquivos avulsos** direto para a galeria **Mídia** sem precisar anexá-los a uma nota antes, e **enviar arquivos pela LAN** para outros dispositivos Noteelus na mesma rede Wi-Fi.
- **Diagnóstico e limpeza de arquivos**: Confira a contagem de uso em notas, arquivos corrompidos, restos sem uso (`0 nota`) e duplicatas do Google Drive, com ações de limpeza integradas.
- Clique em **Salvar uma cópia…** em qualquer imagem, vídeo, áudio ou PDF para exportá-lo para fora do Noteelus.

::media{light="/assets/comp-files-gallery.jpg?v=6" dark="/assets/comp-files-gallery-dark.jpg?v=6" alt="Galeria unificada Mídia do Noteelus exibindo fotos, GIFs, vídeos, áudios de voz e PDFs." caption="Navegue por todas as fotos, vídeos, notas de voz e PDFs das suas notas na galeria Mídia."}
