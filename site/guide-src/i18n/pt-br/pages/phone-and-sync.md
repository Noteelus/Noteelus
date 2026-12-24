# Sincronização entre computador e celular

Escreva na mesa no Mac, Windows ou Linux, abra as mesmas notas no celular Android ou acesse pelo navegador com o **Noteelus Anywhere** (`/anywhere/`).

## 1. Instale o Noteelus no celular Android por código QR

Se o Noteelus já estiver instalado no seu computador Mac, Windows ou Linux, você pode transferir o app Android diretamente pela rede Wi-Fi de casa:

1. Abra **Configurações → Instalar no meu celular** no computador.
2. Escaneie o código QR com a câmera do Android (os dois dispositivos precisam estar na mesma rede Wi-Fi).
3. Abra o link, permita a instalação quando solicitado e abra o Noteelus.
4. Se o computador estiver conectado ao Google Drive, entre na mesma conta do Google no celular para baixar suas notas.

No celular e na web, abra **Configurações → Notas e dados → Instalar no meu computador** para compartilhar, copiar ou abrir links diretos dos instaladores para macOS, Windows e Linux.

::media{light="/assets/guide/guide-phone-install.jpg?v=3" dark="/assets/guide/guide-phone-install-dark.jpg?v=3" alt="Janela Instalar no meu celular do Noteelus exibindo um código QR e instruções passo a passo para instalação no Android." caption="Envie o instalador Android direto do computador pelo Wi-Fi local usando um código QR."}

## 2. Noteelus Anywhere (App na web)

Abra o [Noteelus Anywhere](/anywhere/) em qualquer navegador moderno para ler e editar suas notas sincronizadas no Google Drive e cofres criptografados sem instalar um app:

- **Sessão restrita à aba**: Recarregar a página mantém a sessão ativa na mesma aba, com a opção **Lembrar este dispositivo** (desativada por padrão) para reconexão em um clique.
- **Reprodução criptografada em memória**: Fotos, áudios e vídeos criptografados são descriptografados diretamente na RAM, sem cache descriptografado em disco.

## 3. Sincronize entre dispositivos com Google Drive e Agenda

A sincronização com Google Drive e Google Agenda é opcional. Ao ativá-la em **Configurações → Google Drive e Agenda**:

- **Privada no seu próprio Drive**: O Noteelus cria uma única pasta `Noteelus` no seu Google Drive e só acessa os arquivos que ele próprio cria ali dentro. Ele não vê seus outros arquivos nem suas fotos do Drive.
- **Sincronização direta**: Os dados trafegam diretamente entre seus dispositivos e o Google Drive, sem nenhum servidor intermediário do Noteelus.
- **Uma conta Google por Espaço**: Sincronize **Pessoal** com seu Gmail pessoal, **Trabalho** com sua conta profissional e mantenha um Espaço privado estritamente **Apenas local**.
- **Login único para Drive e Agenda**: Um único login no Google conecta Drive e Google Agenda juntos (ou você pode adicionar contas exclusivas para calendário). Ímãs, tarefas, metas semanais e notas fixadas sincronizam em privado dentro da pasta `Noteelus` no Drive.
- **Proteção contra conflitos**: Se você editar a mesma nota offline em dois dispositivos, o Noteelus preserva as duas versões em vez de sobrescrever suas edições sem avisar.

> [!tip] Desconexão por dispositivo
> Desconectar o Google Drive nas Configurações desconecta apenas aquele dispositivo. Uma opção permite escolher se deseja manter as notas locais naquele aparelho ou removê-las com segurança.

## 4. Economize espaço no celular com armazenamento inteligente de mídia

Em **Configurações → Google Drive → Armazenamento padrão de mídia**, defina como os anexos são guardados em cada aparelho:

- **Local**: Mantém todas as fotos, vídeos e PDFs baixados offline no dispositivo.
- **Mídias grandes (≥ 3 MB no Drive)**: Mantém fotos pequenas localmente e guarda vídeos e arquivos maiores no Drive, reproduzindo vídeos sob demanda quando você toca em Reproduzir.
- **Tudo online**: Reduz ao máximo o uso do armazenamento local buscando anexos apenas quando você os abre.

::media{light="/assets/comp-mobile.jpg?v=7" dark="/assets/comp-mobile-dark.jpg?v=7" alt="Noteelus no Android exibindo uma nota de viagem sincronizada." caption="Veja e edite notas sincronizadas em celulares e tablets Android, com suporte para iPhone e iPad em desenvolvimento."}

## 5. Atualizações delta rápidas e backups locais em ZIP

No macOS, Windows, Linux e Android, o Noteelus baixa **atualizações delta** compactas automaticamente ao atualizar entre versões recentes, usando o instalador completo sempre que necessário.

Mesmo sem Google Drive, você pode fazer backup ou exportar tudo a qualquer momento:

- **Backups locais automáticos em ZIP**: Escolha qualquer pasta no computador ou em um disco externo em **Configurações → Backup automático** para salvar arquivos `.zip` regularmente.
- **Exportar como PDF ou imagem**: Salve qualquer nota como PDF pronto para impressão (preservando tabelas, gráficos e mapas enquadrados) ou como imagem em alta resolução.
- **Baixar como Markdown + `media/`**: Exporte uma nota, pasta, contêiner ou Espaço inteiro. Fotos, vídeos ou PDFs referenciados são incluídos automaticamente em uma pasta `media/` dentro de um arquivo `.zip`, mantendo seus arquivos legíveis em qualquer lugar.
