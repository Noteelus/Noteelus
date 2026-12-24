# Asistentes de IA (MCP)

Conecta asistentes de IA locales como Claude Desktop, Claude Code, Cursor, Gemini CLI o Antigravity directamente a tus notas de Noteelus, fórmulas en vivo, Agenda semanal y archivos adjuntos en macOS, Windows y Linux.

Todo se ejecuta de forma local en tu ordenador mediante el protocolo MCP (Model Context Protocol). Tus datos nunca pasan por un servidor de Noteelus y MCP permanece desactivado hasta que lo actives expresamente.

::media{light="/assets/guide/guide-mcp-server.jpg?v=3" dark="/assets/guide/guide-mcp-server-dark.jpg?v=3" alt="Ajustes del Conector IA (MCP) en Noteelus mostrando los controles del servidor, permisos, filtros de Espacios, configuración en un clic para Claude Desktop, Cursor, Claude Code, Antigravity y Gemini CLI, botones de conexión manual, actividad reciente y notificación flotante de edición MCP." caption="Activa el servidor MCP local en Ajustes -> Conector IA (MCP), elige qué Espacios y permisos compartir y conecta tus asistentes de IA en un clic."}

## 1. Activar y conectar en un clic

1. Abre **Ajustes → Conector IA (MCP)** en el ordenador.
2. Activa **Activar servidor MCP local**. Noteelus inicia un servidor local vinculado solo a `127.0.0.1` (puerto `41731` por defecto) y muestra el indicador verde **Escuchando**.
3. En **Conectar un asistente de IA**, haz clic en **Instalar** junto a **Claude Desktop**, **Cursor**, **Claude Code**, **Antigravity** o **Gemini CLI** (Noteelus también detecta **Gemini**). Noteelus actualiza el archivo de configuración MCP de esa aplicación conservando los demás servidores MCP que ya tengas.
4. Reinicia tu asistente de IA (o recarga sus servidores MCP) para que aparezcan las herramientas de `noteelus`.

Si Noteelus está cerrado cuando tu asistente invoca una herramienta, el lanzador `Noteelus --mcp` inicia Noteelus discretamente en la barra de menú o bandeja del sistema y reenvía la solicitud.

## 2. Qué puede hacer tu asistente

Según los permisos elegidos, un asistente conectado puede trabajar con tu cuaderno en tiempo real:

- **Buscar y leer notas**: explorar Espacios, contenedores y carpetas, realizar búsquedas de texto completo sin distinción de tildes o búsqueda semántica (resultados con `modality` y número de página `page` en PDF), encontrar notas relacionadas (`find_similar_notes`), buscar adjuntos (`search_attachments`), inspeccionar la nota abierta en pantalla y leer el contenido Markdown completo.
- **Editar notas con seguridad**: crear notas, modificar fragmentos concretos, añadir secciones, renombrar, mover o enviar a la Papelera (sin borrado permanente).
- **Trabajar con fórmulas y tablas en vivo (Notee 1)**: leer valores calculados, actualizar un campo `::var` sin romper el formato, añadir una fila antes del pie de totales de una tabla, editar una celda concreta y comprobar errores de fórmula al instante.
- **Organizar tu Agenda semanal**: consultar tareas, imanes, eventos y objetivos de la semana, añadir o actualizar tareas (incluidas **subtareas**), colocar o marcar imanes y vincular tareas a notas.
- **Ver y adjuntar archivos**: listar y leer documentos de texto (PDF, DOCX, ODT, RTF, Markdown, código) e imágenes adjuntas a una nota, o adjuntar archivos locales desde tu disco sin límite de tamaño de 50 MiB.
- **Historial del portapapeles (Maccy) opcional**: desactivado por defecto. Activa **Permitir historial del portapapeles (Maccy)** si quieres que el asistente busque fragmentos copiados recientes o revise imágenes copiadas. Los elementos de gestores de contraseñas quedan siempre excluidos.

## 3. Privacidad, alcance y reversibilidad

Noteelus aplica controles locales estrictos en cada petición MCP:

- **Solo lectura o Lectura y escritura**: cambia en cualquier momento entre **Solo lectura** (todas las herramientas de escritura desaparecen de la lista) y **Lectura y escritura**.
- **Espacios permitidos**: concede acceso a **Todos los Espacios** o selecciona solo determinados Espacios (por ejemplo **Trabajo**, manteniendo **Personal** oculto).
- **El Llavero queda siempre excluido**: contraseñas, códigos 2FA y tarjetas guardadas en tu Llavero nunca se muestran a clientes MCP, ni siquiera cuando está desbloqueado.
- **Las carpetas cifradas bloqueadas permanecen ocultas**: las bóvedas cerradas no se pueden leer ni listar. Las notas cifradas desbloqueadas pueden editarse en su sitio, y MCP impide moverlas a una carpeta sin cifrar.
- **Historial automático y Papelera**: antes de cada edición de IA, Noteelus guarda una copia `MCP_EDIT` en el historial de versiones de la nota para que puedas comparar o restaurar versiones anteriores. Borrar mediante MCP solo mueve la nota a la Papelera.
- **El bloqueo de la app detiene todo acceso**: mientras Noteelus esté bloqueado, el servidor MCP rechaza todas las solicitudes hasta que lo desbloquees.
- **Visibilidad en directo**: activa **Mostrar notificación en ediciones de IA** para ver un aviso flotante con un botón **Abrir** cada vez que un asistente modifique una nota, y revisa o limpia el registro de **Actividad reciente** en Ajustes.

## 4. Configuración manual (otros clientes MCP)

En **Ajustes → Conector IA (MCP)**, usa **Copiar stdio** o **Copiar HTTP** para cualquier otro cliente compatible con MCP:

- **Stdio (`Noteelus --mcp`, recomendado)**: funciona aunque Noteelus esté cerrado (se inicia en segundo plano) y no requiere incluir ningún token en el archivo de configuración del cliente:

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

- **HTTP Streamable directo (`127.0.0.1`)**: utiliza un token Bearer de 256 bits guardado en el llavero del sistema (pulsa **Regenerar token** en cualquier momento para revocar de inmediato los tokens anteriores):

```json
{
  "mcpServers": {
    "noteelus": {
      "url": "http://127.0.0.1:41731/mcp",
      "headers": {
        "Authorization": "Bearer TU_TOKEN"
      }
    }
  }
}
```

> [!tip] Sincronización con Google Drive automática
> Los cambios realizados por MCP se guardan de inmediato en local y se sincronizan automáticamente con Google Drive si tienes la sincronización activada.
