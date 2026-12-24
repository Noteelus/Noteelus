# Assistentes de IA (MCP)

Conecte assistentes de IA locais como Claude Desktop, Claude Code, Cursor, Gemini CLI ou Antigravity diretamente às suas notas do Noteelus, fórmulas ao vivo, Agenda semanal e anexos no macOS, Windows e Linux.

Tudo roda localmente no seu computador pelo protocolo MCP (Model Context Protocol). Seus dados nunca passam por um servidor do Noteelus, e o MCP permanece desativado até que você o habilite manualmente.

::media{light="/assets/guide/guide-mcp-server.jpg?v=3" dark="/assets/guide/guide-mcp-server-dark.jpg?v=3" alt="Configurações do Conector de IA (MCP) no Noteelus mostrando os controles do servidor, permissões, filtros de Espaços, instalação em um clique para Claude Desktop, Cursor, Claude Code, Antigravity e Gemini CLI, botões de conexão manual, registro de atividade recente e notificação flutuante de edição MCP." caption="Ative o servidor MCP local em Configurações -> Conector de IA (MCP), escolha quais Espaços e permissões liberar e conecte assistentes de IA em um clique."}

## 1. Ativar e conectar em um clique

1. Abra **Configurações → Conector de IA (MCP)** no computador.
2. Ative **Ativar servidor MCP local**. O Noteelus inicia um servidor local restrito a `127.0.0.1` (porta padrão `41731`) e exibe o selo verde **Escutando**.
3. Em **Conectar um assistente de IA**, clique em **Instalar** ao lado de **Claude Desktop**, **Cursor**, **Claude Code**, **Antigravity** ou **Gemini CLI** (o Noteelus também detecta o **Gemini**). O Noteelus atualiza o arquivo de configuração MCP do aplicativo preservando outros servidores MCP já configurados.
4. Reinicie seu assistente de IA (ou recarregue os servidores MCP) para que as ferramentas `noteelus` fiquem disponíveis.

Se o Noteelus estiver fechado quando o assistente chamar uma ferramenta, o iniciador `Noteelus --mcp` abre o Noteelus silenciosamente na barra de menu ou bandeja do sistema e encaminha a solicitação.

## 2. O que o assistente pode fazer

Conforme as permissões escolhidas, um assistente conectado interage com seu caderno em tempo real:

- **Buscar e ler notas**: navegar por Espaços, contêineres e pastas, fazer busca textual completa ignorando acentos ou busca semântica (resultados com `modality` e `page` para PDFs), encontrar notas relacionadas (`find_similar_notes`), pesquisar anexos (`search_attachments`), inspecionar a nota aberta na tela e ler o conteúdo Markdown completo.
- **Editar notas com segurança**: criar notas, ajustar trechos específicos, anexar seções, renomear, mover ou enviar para a Lixeira (nunca excluir permanentemente).
- **Trabalhar com fórmulas e tabelas ao vivo (Notee 1)**: ler valores calculados, atualizar campos `::var` sem quebrar a formatação, inserir uma linha antes do rodapé de totais de uma tabela, alterar uma célula e verificar erros de fórmula na hora.
- **Organizar a Agenda semanal**: consultar tarefas, ímãs, eventos e metas da semana, criar ou atualizar tarefas (incluindo **subtarefas**), posicionar ou marcar ímãs e vincular tarefas a notas.
- **Ler e anexar arquivos**: listar e ler documentos de texto (PDF, DOCX, ODT, RTF, Markdown, código) e imagens anexadas a uma nota, ou anexar arquivos locais do disco sem o limite de tamanho de 50 MiB.
- **Histórico da área de transferência (Maccy) opcional**: desativado por padrão. Ative **Permitir histórico da área de transferência (Maccy)** para pesquisar trechos copiados recentes ou ler imagens copiadas. Itens de gerenciadores de senhas são sempre excluídos.

## 3. Privacidade, escopo e reversibilidade

O Noteelus aplica proteções locais rigorosas em cada chamada MCP:

- **Somente leitura ou Leitura e escrita**: alterne a qualquer momento entre **Somente leitura** (todas as ferramentas de edição somem da lista) e **Leitura e escrita**.
- **Espaços permitidos**: libere **Todos os Espaços** ou escolha apenas Espaços específicos (por exemplo, somente **Trabalho**, mantendo **Pessoal** invisível).
- **O Chaveiro fica sempre bloqueado**: senhas, códigos 2FA e cartões no Chaveiro nunca aparecem para clientes MCP, mesmo quando desbloqueado.
- **Pastas criptografadas trancadas ficam ocultas**: cofres trancados não podem ser lidos nem listados. Notas criptografadas desbloqueadas podem ser editadas no lugar, e o MCP impede movê-las para pastas sem criptografia.
- **Histórico automático e Lixeira**: antes de cada edição feita por IA, o Noteelus cria um instantâneo `MCP_EDIT` no histórico de versões da nota para comparar ou restaurar versões anteriores. Excluir via MCP apenas move a nota para a Lixeira.
- **Bloqueio do app interrompe o acesso**: sempre que o Noteelus estiver bloqueado, o servidor MCP recusa todas as chamadas até o desbloqueio.
- **Acompanhamento ao vivo**: ative **Mostrar notificação em edições de IA** para exibir um aviso flutuante com botão **Abrir** quando o assistente alterar uma nota, e consulte ou limpe o log **Atividade recente** em Configurações.

## 4. Configuração manual (outros clientes MCP)

Em **Configurações → Conector de IA (MCP)**, use **Copiar stdio** ou **Copiar HTTP** para qualquer outro cliente compatível com MCP:

- **Stdio (`Noteelus --mcp`, recomendado)**: funciona mesmo com o Noteelus fechado (inicia em segundo plano) e não exige token no arquivo de configuração do cliente:

```json
{
  "mcpServers": {
    "noteelus": {
      "command": "/Applications/Noteelus.app/Contents/MacOS/Noteelus",
      "args": ["--mcp"]
    }
  }
}
```

- **HTTP Streamable direto (`127.0.0.1`)**: usa um token Bearer de 256 bits salvo no chaveiro do sistema (clique em **Regenerar token** a qualquer momento para revogar tokens anteriores imediatamente):

```json
{
  "mcpServers": {
    "noteelus": {
      "url": "http://127.0.0.1:41731/mcp",
      "headers": {
        "Authorization": "Bearer SEU_TOKEN"
      }
    }
  }
}
```

> [!tip] Sincronização com Google Drive continua automática
> As alterações feitas pelo MCP são salvas localmente na hora e enviadas automaticamente pela sincronização do Google Drive quando ativada.
