# Biblioteca de quadrinhos e leitor

Guarde, organize e leia quadrinhos, mangás e álbuns ilustrados no Noteelus. Abra **Biblioteca** pela barra de ferramentas ou menu lateral para ver sua coleção no painel completo, offline, sincronizada pelo Google Drive ou transmitida pelo Wi-Fi local.

::media{light="/assets/guide/guide-library.jpg?v=6" dark="/assets/guide/guide-library-dark.jpg?v=6" alt="Biblioteca de quadrinhos do Noteelus com carrossel infinito Continuar lendo, caixas 3D de pastas, pilhas 3D de séries e filtros de status" caption="A Biblioteca de quadrinhos em painel completo com carrossel Continuar lendo, caixas 3D de pastas, pilhas 3D de séries e filtros de status."}

## Formatos, importação e pastas externas

O Noteelus lê arquivos `.cbz`, `.cbr`, `.cb7`, `.cbt` e `.pdf`.

- **Importar quadrinhos**: clique em **Importar quadrinhos** para adicionar arquivos ao Espaço ativo.
- **Anexos de notas**: qualquer quadrinho ou PDF marcado como quadrinho anexado a uma nota aparece automaticamente na Biblioteca.
- **Pastas externas**: abra **Fontes** para vincular pastas locais sem copiar os arquivos para as notas. Um cache portátil `.noteelus-comics/` evita novas varreduras ao reconectar o disco. Escolha quando atualizar (**Manual**, **Ao abrir**, **Ao fechar** ou **Abrir e fechar**).
- **Detector de duplicados**: sinaliza arquivos repetidos entre pastas em **Fontes** para revisão.

## Organizando e navegando na coleção

- **Carrossel Continuar lendo**: retome leituras recentes no carrossel infinito no topo, com a capa ativa centralizada. Oculte itens individualmente e restaure-os na lista recolhível em **Fontes**.
- **Visualizações Pastas e Tudo**: alterne entre **Pastas** (subpastas exibidas como caixas 3D com caminho de navegação) e **Tudo**. Séries com vários volumes aparecem como pilhas 3D de capas reais.
- **Filtros, ordenação e busca rápida**: filtre por **Todos**, **Favoritos**, **Lendo**, **Não lidos** ou **Lidos**. Ordene por Recentes, Adicionados recentemente, Título (A a Z) ou Progresso. Pesquise quadrinhos também na busca rápida (`⌘P` / `Ctrl+P`).
- **Detalhes da série e do álbum**: abra uma série ou álbum avulso para ver o banner desfocado, sinopse, autores, volumes (Grade ou Lista) e recomendações **No mesmo espírito** (História e tema, Estilo de arte, Mesmos autores).

## Metadados multilíngues e busca semântica

- **Metadados online**: edite manualmente ou preencha em lote em **Fontes**. As fontes se adaptam automaticamente ao idioma do aplicativo (BnF SRU em francês, Apple Books, Google Books, MangaDex, Wikipedia localizada, Open Library e Jikan), com opção de preenchimento automático ao abrir.
- **Busca semântica de quadrinhos (desktop)**: indexa histórias, temas e estilo de desenho (com opção para incluir páginas internas), reindexando automaticamente após alterações e sincronizando vetores para o celular via Google Drive.

## Leitor integrado

- **Modos e direção**: página única, página dupla inteligente e rolagem vertical Webtoon, da esquerda para a direita (LTR) ou direita para a esquerda (RTL, mangá).
- **Navegação por teclado (desktop)**: vire páginas com as setas Esquerda/Direita ou Espaço, vá ao início ou fim com Home/End e feche com Esc.
- **Zoom, marcadores e ajustes**: Ajustar página, largura, altura, Tamanho original e lupa ajustável. Salve marcadores, escolha o fundo e ajuste brilho, contraste, gama ou rotação. Voltar à página 1 mantém o status Lido.

## Tradução local offline (desktop)

Traduza quadrinhos, BD, mangás e webtoons diretamente no computador sem enviar páginas para serviços externos.

- **Instalar um pacote**: abra **Ajustes > Inferência local** ou clique no botão **VO/VF** no leitor para instalar **Quadrinhos e BD** (necessário para texto latino e tradução) e o pacote opcional **Mangá e Manhwa** para japonês vertical, coreano e chinês.
- **Traduzir uma página ou um volume**: abra o painel **VO/VF** (`Shift+V`), escolha os idiomas e traduza a página atual ou o volume inteiro. O interior dos balões é limpo preservando os contornos e logotipos desenhados.
- **Alternar, espiar, retocar ou excluir**: pressione `V` para alternar entre original e tradução, segure `O` para ver o original, troque o estilo de letreiramento, retoque balões ou exclua uma tradução salva com um clique.
- **Exportação e uso no celular**: exporte uma cópia `.cbz` traduzida pelo leitor. Celulares e tablets exibem as camadas traduzidas via Google Drive ou Wi-Fi local (LAN) sem rodar modelos no aparelho.

Instalar o pacote **HQs e Comics** também ativa o tradutor offline, o assistente de escrita, **Perguntar às minhas notas** e a **Borracha mágica**, descritos em [IA local, tradução e Borracha mágica](/guide/local-ai/).

## Sincronização Drive, streaming LAN e backups

- **Sincronização com Google Drive**: progresso, marcadores, favoritos e metadados (`comics-state.json`), catálogos externos (`comics-catalog.json`) e vetores semânticos (`comic-semantic-index.nidx`) sincronizam automaticamente.
- **Streaming por Wi-Fi local (LAN)**: ative o servidor LAN em **Fontes** com o código de 6 dígitos para navegar por capas e ler páginas no iPad, Android ou outro computador mesmo com o HD conectado em uma única máquina.
- **Backups portáteis**: exporte e importe seu progresso e metadados em JSON em **Fontes**.
