# Capturas da barra e área de transferência

No macOS, Windows e Linux, o Noteelus adiciona um ícone `#` à barra de menus (ou à bandeja do sistema) para que você capture telas, páginas com rolagem, vídeos da tela, web clips, notas rápidas e itens copiados a partir de qualquer aplicativo.

Por padrão, fechar a janela principal mantém o Noteelus rodando em segundo plano na barra do sistema. Escolha **Sair** no menu de clique direito do ícone (ou pressione [[⌘Q]] no macOS) para salvar tudo, concluir a sincronização com o Google Drive se estiver ativa e encerrar. Você pode ativar ou desativar o ícone na barra e o fechamento para a bandeja em **Configurações → Bandeja, Capturas e Área de transferência**.

## 1. Abra o menu da bandeja e escolha um destino

- **Clique esquerdo em `#`**: Abre o menu da bandeja com duas abas: **Capturas** e **Área de transferência**.
- **Clique direito em `#`**: Abre o menu do sistema (**Abrir Noteelus**, **Configurações**, **Sair**). O ícone de engrenagem na bandeja abre **Configurações → Bandeja, Capturas e Área de transferência** diretamente.
- **Seletor Salvar em**: Na parte inferior da aba **Capturas**, as capturas vão por padrão para a **Área de transferência** para ficarem prontas para colar na hora. Abra o menu **Salvar em** quando quiser mudar o destino: **Área de transferência**, **Capturas (nota Inbox)**, **Nota aberta atual**, **Nova nota** ou uma **nota específica** escolhida em **Configurações → Bandeja, Capturas e Área de transferência**.
- **Cartão de prévia ou gravação direta**: Após cada captura, um cartão flutuante permite confirmar ou trocar o destino, adicionar legenda, copiar o resultado, clicar em **Editar** para anotar uma imagem, clicar em **OCR e Traduzir** em capturas com o pacote de [IA local](/guide/local-ai/) ou cancelar. Se preferir salvar direto no destino sem prévia, ative **Gravação direta silenciosa** em **Configurações → Bandeja, Capturas e Área de transferência**.

::media{light="/assets/guide/guide-tray-capture.jpg?v=3" dark="/assets/guide/guide-tray-capture-dark.jpg?v=3" alt="Menu da bandeja do Noteelus na barra de menus mostrando a aba Capturas com o menu Salvar em aberto em Área de transferência e a aba compacta Área de transferência lado a lado." caption="Clique com o botão esquerdo em # na barra para iniciar capturas, trocar o destino em Salvar em (Área de transferência por padrão) ou consultar seus itens copiados recentemente."}

## 2. Capturas de tela, anotações rápidas e captura com rolagem manual

### Captura de tela (Área, Janela ou Tela cheia)

Pressione [[⌃⇧2]] (ou [[Ctrl+Alt+Shift+2]] no Windows/Linux) ou escolha **Captura de tela** no menu da bandeja:

- Arraste na tela para capturar uma área retangular, clique em uma janela para capturá-la ou capture a tela inteira. Pressione [[Space]] durante a seleção para alternar entre os modos **Área** e **Janela**.
- No cartão de prévia após a captura (ou em uma imagem ampliada no Histórico da área de transferência), clique em **Editar** para abrir o **Editor de anotação**: desenhe à mão livre com a ferramenta **Caneta**, adicione formas móveis e editáveis, **setas curvas ao vivo**, destaques, desfoque (ocultação) e rótulos de texto agrupados em cápsulas compactas de ferramentas e menus suspensos.
- Use a **Ferramenta de Fundo** para enquadrar capturas sobre papéis de parede abstratos com controles ao vivo de espaçamento, cantos e sombra, arraste a janela livremente pela alça superior ou margens e pressione [[⌘S]] ([[Ctrl+S]] no Windows/Linux) para salvar direto no disco.

### Captura com rolagem manual

Pressione [[⌃⇧3]] (ou [[Ctrl+Alt+Shift+3]] no Windows) ou escolha **Captura com rolagem** no menu da bandeja para transformar uma página longa, conversa ou documento em uma única imagem vertical:

1. Arraste para selecionar a região vertical que deseja registrar.
2. Role **manualmente no seu ritmo** usando o trackpad, a roda do mouse ou a barra de rolagem (o Noteelus nunca rola a página sozinho).
3. Acompanhe a junção ao vivo e clique em **Parar** ao chegar ao final.

## 3. Gravação de vídeo da tela e GIF com áudio

Pressione [[⌃⇧4]] (ou [[Ctrl+Alt+Shift+4]] no Windows/Linux) ou escolha **Gravar vídeo** no menu da bandeja para capturar movimento e som:

- Selecione uma **Área**, uma **Janela** ou a **Tela cheia**.
- Escolha o formato de saída (**MP4** a 30 fps por padrão, ajustável de 10 a 60 fps em Configurações, ou um **GIF** curto).
- Selecione a fonte de áudio: **Sem áudio**, **Microfone**, **Áudio do sistema** ou **Microfone + Sistema**.
- Uma **contagem regressiva 3-2-1** na tela prepara você antes do início da gravação. Durante a gravação, um ponto vermelho aparece no ícone `#` da barra junto com uma barra flutuante compacta com cronômetro, pausar/retomar (quando suportado), silenciar e botão **Parar**.
- Depois de salvar, você pode aparar as pontas, cortar pausas, adicionar efeitos ou trocar faixas de áudio no Noteelus usando o [Editor de vídeo assistido](/guide/photos-and-video-editor/#assisted-video-editor).

## 4. Nota rápida, OCR de tela e Webclip {#4-quick-note-screen-ocr-webclip}

- **Nota rápida** ([[⌃⇧N]] / [[Ctrl+Alt+Shift+N]]): Abre um pequeno editor flutuante de qualquer aplicativo, já preenchido com o texto selecionado no app em foco quando disponível, pronto para salvar direto na nota de destino. Com o pacote de [IA local](/guide/local-ai/) instalado, os botões **Auto-organizar** e **Traduzir** ficam disponíveis no cabeçalho.
- **Tradutor local**: Abra o **Tradutor local** no menu da bandeja para traduzir textos ou imagens OCR offline. Veja [IA local, tradução e Borracha mágica](/guide/local-ai/).
- **Extrair texto (OCR)**: Escolha **Extrair texto (OCR)** no menu da bandeja e arraste sobre qualquer imagem, slide, PDF digitalizado ou texto não selecionável na tela. O Noteelus lê o texto localmente no seu dispositivo (Apple Vision no macOS, Windows OCR no Windows) para você copiar ou salvar em uma nota.
- **Webclip** ([[⌃⇧W]] / [[Ctrl+Alt+Shift+W]]): Captura uma página da web sem precisar de extensão no navegador. O Noteelus detecta a URL e o título da aba ativa do navegador (ou lê uma URL copiada da área de transferência), busca o registro inicial automaticamente, oferece ressincronização automática opcional por nota e exibe uma barra de endereço compacta estilo mininavegador em três formatos:
  - **Cartão web**: Salva um cartão visual offline na sua nota com título da página, domínio, data e hora, além de um botão **Atualizar** de um clique para renovar o registro quando quiser.
  - **Artigo (Arquivo)**: Extrai texto limpo e imagens para a sua nota para leitura offline.
  - **Marcador**: Salva um cartão compacto com o link, o domínio e um resumo.

Para ver a sintaxe `:::webclip` e os atributos, consulte [Web Clips (Cartões web)](/guide/writing-and-formatting/#web-clips-visual-cards).

::media{light="/assets/guide/guide-webclip-easel.jpg?v=3" dark="/assets/guide/guide-webclip-easel-dark.jpg?v=3" alt="Nota do Noteelus exibindo um cartão de web clip no formato Marcador e um cartão visual offline no formato Cartão web." caption="Salve Marcadores compactos ou capturas completas de Cartão web dentro de qualquer nota."}

## 5. Histórico local da área de transferência e nota vinculada opcional

Abra a aba **Área de transferência** no menu da bandeja ou pressione [[⌃⇧V]] ([[Ctrl+Alt+Shift+V]] no Windows/Linux) de qualquer lugar para buscar textos, links, imagens e arquivos copiados:

- **Copiar ou colar de volta na hora**: Clique em uma linha para copiar para a área de transferência ou pressione [[Enter]] na paleta para colar no aplicativo que você estava usando. Pressione [[Shift+Enter]] para colar como texto simples sem formatação.
- **Inserir no cursor**: Clique no botão laranja **`+`** em uma linha (ou pressione [[⌘Enter]] / [[Ctrl+Enter]]) para inserir o item diretamente no cursor em qualquer aplicativo ativo (incluindo o próprio Noteelus).
- **Fixar itens importantes**: Pressione [[⌘P]] ([[Ctrl+P]] no Windows/Linux) ou clique no ícone de alfinete para manter trechos frequentes no topo e protegidos quando você clicar em **Limpar**.
- **Traduzir itens copiados offline**: Clique no botão de traduzir em qualquer texto ou imagem (imagens passam primeiro por OCR local) quando o pacote de [IA local](/guide/local-ai/) estiver instalado.
- **Privado e apenas local**: O histórico da área de transferência fica salvo localmente no computador e **nunca é sincronizado com o Google Drive**. Itens de gerenciadores de senhas e conteúdos ocultos são ignorados automaticamente, e você pode pausar o registro, excluir aplicativos específicos, ajustar o limite do histórico (padrão de 200 itens) ou ocultar o histórico enquanto o Noteelus estiver bloqueado em **Configurações → Bandeja, Capturas e Área de transferência**.

### Vincular o histórico da área de transferência a uma nota (Opcional)

Em **Configurações → Bandeja, Capturas e Área de transferência**, você pode vincular o histórico da área de transferência a uma nota escolhida no Noteelus para registrar itens copiados em ordem cronológica:

- Escolha se os itens mais novos aparecem no topo ou no final da nota, e se deseja incluir o nome do aplicativo de origem e imagens copiadas.
- Senhas e itens ocultos nunca são gravados na nota vinculada, e limpar o histórico depois não apaga os registros já salvos na nota.

::media{light="/assets/guide/guide-clipboard-palette.jpg?v=3" dark="/assets/guide/guide-clipboard-palette-dark.jpg?v=3" alt="Paleta flutuante do Histórico da área de transferência do Noteelus mostrando busca, itens fixados, miniatura de imagem, rótulo da nota vinculada e atalhos de colagem pelo teclado." caption="Pressione ⌃⇧V (ou Ctrl+Alt+Shift+V) de qualquer aplicativo para pesquisar, fixar, colar na hora ou enviar itens para uma nota do Noteelus."}

## 6. Permissões e aplicativo bloqueado

> [!note] Permissões do macOS no primeiro uso
> O macOS solicita uma única vez permissão para **Gravação de Tela** (capturas de tela, captura com rolagem, vídeo, OCR), **Microfone** (ao gravar áudio do microfone), **Automação** (ler a aba ativa do navegador para o Webclip) e **Acessibilidade** (colar de volta diretamente pelo Histórico da área de transferência).

> [!tip] Capturando com o Noteelus bloqueado
> Você ainda pode tirar capturas de tela, gravar vídeos, anotar lembretes rápidos e usar o histórico da área de transferência com o Noteelus bloqueado. Na hora de salvar, o Noteelus permite desbloquear ali mesmo com Touch ID ou sua senha, ou enviar a captura para um destino desbloqueado.
