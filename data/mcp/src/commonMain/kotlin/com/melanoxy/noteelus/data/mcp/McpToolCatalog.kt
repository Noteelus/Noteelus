package com.melanoxy.noteelus.data.mcp

object McpToolCatalog {

    val WRITE_TOOL_NAMES: Set<String> = setOf(
        "create_note",
        "patch_note",
        "append_note",
        "overwrite_note",
        "set_field",
        "append_table_row",
        "update_table_cell",
        "rename_note",
        "move_note",
        "trash_note",
        "create_folder",
        "create_container",
        "add_agenda_task",
        "update_agenda_task",
        "delete_agenda_task",
        "set_weekly_goal",
        "place_agenda_magnet",
        "toggle_agenda_magnet",
        "attach_file",
        "create_whiteboard",
        "update_whiteboard",
        "sync_comic_library",
        "upsert_comic_reading_order",
        "delete_comic_reading_order",
        "update_comic_metadata",
    )

    val CLIPBOARD_TOOL_NAMES: Set<String> = setOf(
        "search_clipboard",
        "read_clipboard_image",
    )

    val COMIC_TOOL_NAMES: Set<String> = setOf(
        "get_comic_library_status",
        "list_comic_collections",
        "search_comics",
        "list_comic_reading_orders",
        "sync_comic_library",
        "upsert_comic_reading_order",
        "delete_comic_reading_order",
        "update_comic_metadata",
    )

    private val allTools: List<McpToolDefinition> = listOf(
        // ---- DISCOVERY, CONTEXT & NOTEE 1 READS ----
        McpToolDefinition(
            name = "get_workspace_tree",
            description = "List allowed Spaces, Containers (colour, encrypted/locked flags; Keychain excluded), Folders, and Notes.",
            inputSchema = schemaObject {
                put("space", propString("Optional Space name or UUID to filter results."))
                put("include_notes", propBool("Include notes under each folder/container (default true)."))
            },
            annotations = McpToolAnnotations(title = "Get Workspace Tree", readOnlyHint = true, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "get_active_context",
            description = "Return the currently active Space, the note currently open in Noteelus (with content_hash and optional content), and the current ISO week.",
            inputSchema = schemaObject {
                put("include_content", propBool("Include full content of the open note (default true)."))
            },
            annotations = McpToolAnnotations(title = "Get Active Context", readOnlyHint = true, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "search_notes",
            description = "Accent- and case-insensitive deep search across allowed Spaces (titles, paths, note bodies, attached file names), optionally fused with local multimodal semantic search (EmbeddingGemma 2) when enabled.",
            inputSchema = schemaObject(required = listOf("query")) {
                put("query", propString("Search query text."))
                put("space", propString("Optional Space name or UUID to scope search."))
                put("max_results", propInt("Maximum occurrences to return (default 30, max 100)."))
                put("mode", propString("Search mode: 'hybrid' (default, lexical + semantic RRF), 'lexical', or 'semantic'.", enum = listOf("hybrid", "lexical", "semantic")))
            },
            annotations = McpToolAnnotations(title = "Search Notes", readOnlyHint = true, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "find_similar_notes",
            description = "Find semantically related notes for a given note using local EmbeddingGemma 2 vectors (with anisotropy removal), scoped strictly to allowed Spaces.",
            inputSchema = schemaObject {
                put("uuid", propString("Source note UUID (preferred)."))
                put("note_id", propInt("Local numeric note ID (alternative to uuid)."))
                put("limit", propInt("Maximum similar notes to return (default 5, max 20)."))
            },
            annotations = McpToolAnnotations(title = "Find Similar Notes", readOnlyHint = true, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "search_attachments",
            description = "Multimodal semantic search across attached documents, images, scanned PDFs, audio, and videos in allowed Spaces.",
            inputSchema = schemaObject(required = listOf("query")) {
                put("query", propString("Natural language description or keywords to match attachments."))
                put("space", propString("Optional Space name or UUID to scope search."))
                put("modality", propString("Optional modality filter: 'all' (default), 'text', 'image', 'video', or 'audio'.", enum = listOf("all", "text", "image", "video", "audio")))
                put("limit", propInt("Maximum attachment matches to return (default 20, max 60)."))
            },
            annotations = McpToolAnnotations(title = "Search Attachments", readOnlyHint = true, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "read_note",
            description = "Read a note by UUID or numeric note_id, including content_hash, evaluated Notee 1 fields/tables, diagnostics, and embedded attachments.",
            inputSchema = schemaObject {
                put("uuid", propString("Note UUID (preferred)."))
                put("note_id", propInt("Local numeric note ID (alternative to uuid)."))
                put("include_notee", propBool("Include evaluated ::var fields, Table: values, and diagnostics (default true)."))
            },
            annotations = McpToolAnnotations(title = "Read Note", readOnlyHint = true, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "evaluate_note",
            description = "Evaluate Notee 1 ::var fields, 1-hop ::note links, Table: formulas, and syntax diagnostics for an existing note or a raw markdown snippet.",
            inputSchema = schemaObject {
                put("uuid", propString("Existing note UUID to evaluate."))
                put("note_id", propInt("Existing numeric note ID to evaluate."))
                put("markdown", propString("Raw Notee 1 Markdown snippet to evaluate as a dry-run."))
            },
            annotations = McpToolAnnotations(title = "Evaluate Notee 1", readOnlyHint = true, idempotentHint = true),
        ),

        // ---- ATOMIC NOTE & STRUCTURE EDITING ----
        McpToolDefinition(
            name = "create_note",
            description = "Create a new note in Noteelus (auto-creating missing plain container/folder if named, or using Inbox/active Space).",
            inputSchema = schemaObject(required = listOf("title")) {
                put("title", propString("Title of the new note."))
                put("content", propString("Notee 1 Markdown content (default empty)."))
                put("space", propString("Target Space name or UUID (default active Space)."))
                put("container", propString("Target Container name or UUID (auto-created as plain if absent)."))
                put("container_color", propString("Optional colour when auto-creating a container.", enum = listOf("Grey", "Coral", "Blue", "Green", "Violet", "Gold")))
                put("folder", propString("Target Folder name or UUID inside container or Space root (auto-created if absent)."))
                put("favorite", propBool("Mark note as favorite (default false)."))
                put("icon", propString("Optional NoteIcon key (e.g. 'book', 'rocket', 'calendar')."))
                put("open", propBool("Open the newly created note in Noteelus (default false)."))
            },
            annotations = McpToolAnnotations(title = "Create Note", readOnlyHint = false, destructiveHint = false),
        ),
        McpToolDefinition(
            name = "patch_note",
            description = "Targeted search-and-replace inside a note. Creates an automatic version snapshot and live Undo step.",
            inputSchema = schemaObject(required = listOf("old_text", "new_text")) {
                put("uuid", propString("Note UUID."))
                put("note_id", propInt("Local numeric note ID."))
                put("old_text", propString("Exact substring to replace (must be unique unless replace_all=true)."))
                put("new_text", propString("Replacement text."))
                put("replace_all", propBool("Replace every occurrence instead of requiring a single unique match (default false)."))
                put("base_hash", propString("Optional content_hash from read_note to prevent overwriting concurrent edits."))
            },
            annotations = McpToolAnnotations(title = "Patch Note", readOnlyHint = false, destructiveHint = false),
        ),
        McpToolDefinition(
            name = "append_note",
            description = "Append (or prepend) Notee 1 Markdown to a note. Creates an automatic version snapshot and live Undo step.",
            inputSchema = schemaObject(required = listOf("markdown")) {
                put("uuid", propString("Note UUID."))
                put("note_id", propInt("Local numeric note ID."))
                put("markdown", propString("Markdown snippet to append or prepend."))
                put("prepend", propBool("Prepend to top of note instead of appending to bottom (default false)."))
                put("base_hash", propString("Optional content_hash from read_note for optimistic locking."))
            },
            annotations = McpToolAnnotations(title = "Append to Note", readOnlyHint = false, destructiveHint = false),
        ),
        McpToolDefinition(
            name = "overwrite_note",
            description = "Replace the entire content of a note. Requires base_hash from read_note and saves a version snapshot.",
            inputSchema = schemaObject(required = listOf("content", "base_hash")) {
                put("uuid", propString("Note UUID."))
                put("note_id", propInt("Local numeric note ID."))
                put("content", propString("Complete new Notee 1 Markdown content."))
                put("base_hash", propString("Required content_hash returned by read_note to prevent blind clobbering."))
            },
            annotations = McpToolAnnotations(title = "Overwrite Note", readOnlyHint = false, destructiveHint = true),
        ),
        McpToolDefinition(
            name = "set_field",
            description = "Update an editable Notee 1 ::var field by name while preserving quotes, formatting, and type rules.",
            inputSchema = schemaObject(required = listOf("field_name", "value")) {
                put("uuid", propString("Note UUID."))
                put("note_id", propInt("Local numeric note ID."))
                put("field_name", propString("Name of the ::var field (case-insensitive)."))
                put("value", propString("New value as text (e.g. '120', 'true', 'Market')."))
                put("base_hash", propString("Optional content_hash from read_note."))
            },
            annotations = McpToolAnnotations(title = "Set Notee Field", readOnlyHint = false, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "append_table_row",
            description = "Append a new row to a Notee 1 Table: (automatically inserted before any footer/total row).",
            inputSchema = schemaObject {
                put("uuid", propString("Note UUID."))
                put("note_id", propInt("Local numeric note ID."))
                put("table_name", propString("Caption name from 'Table: name' (case-insensitive)."))
                put("table_index", propInt("0-based table index if table has no name (default 0)."))
                put("values", propStringMap("Map of column slug/header -> cell text or formula (e.g. {\"item\": \"Pasta\", \"total\": \"=qty * price\"})."))
                put("cells", propStringArray("Alternative positional list of cell texts in column order."))
                put("base_hash", propString("Optional content_hash from read_note."))
            },
            annotations = McpToolAnnotations(title = "Append Table Row", readOnlyHint = false),
        ),
        McpToolDefinition(
            name = "update_table_cell",
            description = "Update a single cell (value or =formula) in a Notee 1 Table: while preserving table structure and escaping.",
            inputSchema = schemaObject(required = listOf("row_index", "column", "value")) {
                put("uuid", propString("Note UUID."))
                put("note_id", propInt("Local numeric note ID."))
                put("table_name", propString("Caption name from 'Table: name' (case-insensitive)."))
                put("table_index", propInt("0-based table index if table has no name (default 0)."))
                put("row_index", propInt("0-based body row index."))
                put("column", propString("Column slug, header text, or 0-based column index."))
                put("value", propString("New cell text or formula starting with '='."))
                put("base_hash", propString("Optional content_hash from read_note."))
            },
            annotations = McpToolAnnotations(title = "Update Table Cell", readOnlyHint = false, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "rename_note",
            description = "Rename a note and/or update its favorite status or icon.",
            inputSchema = schemaObject {
                put("uuid", propString("Note UUID."))
                put("note_id", propInt("Local numeric note ID."))
                put("title", propString("New title."))
                put("favorite", propBool("Set favorite flag."))
                put("icon", propString("NoteIcon key, or empty string to clear."))
            },
            annotations = McpToolAnnotations(title = "Rename / Update Note Metadata", readOnlyHint = false, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "move_note",
            description = "Move a note into another folder, container, or Space (refuses leaving an encrypted container or targeting Keychain).",
            inputSchema = schemaObject {
                put("uuid", propString("Note UUID."))
                put("note_id", propInt("Local numeric note ID."))
                put("space", propString("Target Space name or UUID (default note's current Space)."))
                put("container", propString("Target Container name or UUID."))
                put("folder", propString("Target Folder name or UUID."))
            },
            annotations = McpToolAnnotations(title = "Move Note", readOnlyHint = false),
        ),
        McpToolDefinition(
            name = "trash_note",
            description = "Move a note to the recoverable Corbeille (Trash). Permanent deletion is never performed via MCP.",
            inputSchema = schemaObject {
                put("uuid", propString("Note UUID."))
                put("note_id", propInt("Local numeric note ID."))
            },
            annotations = McpToolAnnotations(title = "Move Note to Trash", readOnlyHint = false, destructiveHint = true),
        ),
        McpToolDefinition(
            name = "create_folder",
            description = "Create a new folder at a Space root or inside a plain/unlocked container.",
            inputSchema = schemaObject(required = listOf("name")) {
                put("name", propString("Folder name."))
                put("space", propString("Target Space name or UUID (default active Space)."))
                put("container", propString("Optional parent Container name or UUID."))
            },
            annotations = McpToolAnnotations(title = "Create Folder", readOnlyHint = false),
        ),
        McpToolDefinition(
            name = "create_container",
            description = "Create a new plain coloured container in a Space.",
            inputSchema = schemaObject(required = listOf("name")) {
                put("name", propString("Container name."))
                put("color", propString("Container colour.", enum = listOf("Grey", "Coral", "Blue", "Green", "Violet", "Gold")))
                put("space", propString("Target Space name or UUID (default active Space)."))
            },
            annotations = McpToolAnnotations(title = "Create Container", readOnlyHint = false),
        ),

        // ---- UI NAVIGATION ----
        McpToolDefinition(
            name = "open_note",
            description = "Open a specific note inside the Noteelus desktop window.",
            inputSchema = schemaObject {
                put("uuid", propString("Note UUID."))
                put("note_id", propInt("Local numeric note ID."))
                put("focus_window", propBool("Show and bring Noteelus window to foreground (default true)."))
            },
            annotations = McpToolAnnotations(title = "Open Note in Noteelus", readOnlyHint = true, idempotentHint = true),
        ),

        // ---- WEEKLY AGENDA ----
        McpToolDefinition(
            name = "get_agenda_week",
            description = "Read the Weekly Agenda snapshot (weekly goal, day tasks, weekly tasks, Kanban board tasks, magnets & templates, pinned notes, cached Google Calendar events).",
            inputSchema = schemaObject {
                put("date", propString("Optional ISO date 'YYYY-MM-DD' within the desired week (default today)."))
                put("space", propString("Optional Space name or UUID (default all allowed Spaces, primary = active Space)."))
            },
            annotations = McpToolAnnotations(title = "Get Agenda Week", readOnlyHint = true, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "add_agenda_task",
            description = "Create a day task (with date), weekly task (with week_iso), or Kanban board task (with board_status).",
            inputSchema = schemaObject(required = listOf("title")) {
                put("title", propString("Task title."))
                put("space", propString("Target Space name or UUID (default active Space)."))
                put("date", propString("ISO date 'YYYY-MM-DD' for a day task."))
                put("week_iso", propString("ISO week 'YYYY-Www' for a weekly task (if date is omitted)."))
                put("board_status", propString("Kanban board column for a board task.", enum = listOf("TODO", "WAITING", "DONE")))
                put("due_date", propString("Optional ISO due date 'YYYY-MM-DD' for a board task."))
                put("priority", propBool("Mark task as high priority (default false)."))
                put("linked_note_uuid", propString("Optional UUID of a note to link to this task."))
                put("subtasks", propObjectArray("Optional ordered subtasks array: {title, done?, due_date?, id?, linked_note_uuid?, linked_event_calendar_id?, linked_event_id?, linked_event_title?, linked_task_uuid?, linked_task_title?, linked_attachment_name?, linked_attachment_label?, reminders_enabled?}."))
            },
            annotations = McpToolAnnotations(title = "Add Agenda Task", readOnlyHint = false),
        ),
        McpToolDefinition(
            name = "update_agenda_task",
            description = "Update an existing agenda task (done state, board status, title, priority, due date, linked note, subtasks).",
            inputSchema = schemaObject(required = listOf("task_uuid")) {
                put("task_uuid", propString("UUID of the agenda task."))
                put("done", propBool("Set completion state."))
                put("board_status", propString("Move board task to column.", enum = listOf("TODO", "WAITING", "DONE")))
                put("title", propString("Updated task title."))
                put("priority", propBool("Set priority flag."))
                put("due_date", propString("Set ISO due date 'YYYY-MM-DD', or empty string to clear."))
                put("linked_note_uuid", propString("Set linked note UUID, or empty string to unlink."))
                put("subtasks", propObjectArray("Replace task subtasks list: {title, done?, due_date?, id?, linked_note_uuid?, linked_event_calendar_id?, linked_event_id?, linked_event_title?, linked_task_uuid?, linked_task_title?, linked_attachment_name?, linked_attachment_label?, reminders_enabled?}."))
            },
            annotations = McpToolAnnotations(title = "Update Agenda Task", readOnlyHint = false, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "delete_agenda_task",
            description = "Delete an agenda task by its UUID.",
            inputSchema = schemaObject(required = listOf("task_uuid")) {
                put("task_uuid", propString("UUID of the agenda task."))
            },
            annotations = McpToolAnnotations(title = "Delete Agenda Task", readOnlyHint = false, destructiveHint = true),
        ),
        McpToolDefinition(
            name = "set_weekly_goal",
            description = "Set the weekly focus goal text for a week in a Space.",
            inputSchema = schemaObject(required = listOf("goal")) {
                put("goal", propString("Weekly goal text (empty string clears it)."))
                put("date", propString("Optional ISO date 'YYYY-MM-DD' in the target week (default today)."))
                put("week_iso", propString("Optional ISO week 'YYYY-Www' (overrides date)."))
                put("space", propString("Target Space name or UUID (default active Space)."))
            },
            annotations = McpToolAnnotations(title = "Set Weekly Goal", readOnlyHint = false, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "place_agenda_magnet",
            description = "Place a magnet (e.g. Sport, Focus, Courses) on a specific day in the Weekly Agenda.",
            inputSchema = schemaObject(required = listOf("date")) {
                put("date", propString("ISO date 'YYYY-MM-DD'."))
                put("template_uuid", propString("Magnet template UUID (from get_agenda_week)."))
                put("template_label", propString("Magnet template label (case-insensitive alternative to template_uuid)."))
                put("detail", propString("Optional short detail/time note (e.g. '18h · Escalade')."))
                put("weekly_recurring", propBool("Repeat every week on this weekday (default false)."))
                put("space", propString("Target Space name or UUID (default active Space)."))
            },
            annotations = McpToolAnnotations(title = "Place Agenda Magnet", readOnlyHint = false),
        ),
        McpToolDefinition(
            name = "toggle_agenda_magnet",
            description = "Toggle completion, update detail, or remove an existing placed magnet instance.",
            inputSchema = schemaObject(required = listOf("instance_uuid")) {
                put("instance_uuid", propString("UUID of the magnet instance."))
                put("done", propBool("Set done state (if omitted and no detail/delete given, toggles done)."))
                put("detail", propString("Update magnet detail text."))
                put("delete", propBool("Remove this magnet instance if true."))
            },
            annotations = McpToolAnnotations(title = "Update / Toggle Agenda Magnet", readOnlyHint = false),
        ),

        // ---- ATTACHMENTS ----
        McpToolDefinition(
            name = "list_attachments",
            description = "List all embedded files/media referenced in a note (stored name, original display name, legend, MIME type, size).",
            inputSchema = schemaObject {
                put("uuid", propString("Note UUID."))
                put("note_id", propInt("Local numeric note ID."))
            },
            annotations = McpToolAnnotations(title = "List Note Attachments", readOnlyHint = true, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "read_attachment",
            description = "Read an attachment of a note: extracts text from PDF/DOCX/ODT/RTF/HTML/plain text, returns native MCP image for pictures, or metadata for other binaries.",
            inputSchema = schemaObject(required = listOf("stored_name")) {
                put("uuid", propString("Note UUID."))
                put("note_id", propInt("Local numeric note ID."))
                put("stored_name", propString("Stored attachment filename (e.g. '<uuid>.pdf' from list_attachments or note Markdown)."))
            },
            annotations = McpToolAnnotations(title = "Read Note Attachment", readOnlyHint = true, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "attach_file",
            description = "Attach a local file from disk to a note (copied/sealed into Noteelus storage; sensitive system paths are blocked) and optionally append its Markdown embed.",
            inputSchema = schemaObject(required = listOf("local_path")) {
                put("uuid", propString("Note UUID."))
                put("note_id", propInt("Local numeric note ID."))
                put("local_path", propString("Absolute local file path on disk."))
                put("legend", propString("Optional caption/legend for the attachment."))
                put("append_to_note", propBool("Append the Markdown embed line to the note automatically (default true)."))
            },
            annotations = McpToolAnnotations(title = "Attach Local File", readOnlyHint = false),
        ),

        // ---- CLIPBOARD HISTORY (MACCY — OPT-IN) ----
        McpToolDefinition(
            name = "search_clipboard",
            description = "Search or list recent entries in Noteelus's local Maccy clipboard history (requires clipboard opt-in enabled in Settings > MCP).",
            inputSchema = schemaObject {
                put("query", propString("Optional search query."))
                put("kind", propString("Optional entry kind filter.", enum = listOf("text", "url", "image", "files")))
                put("pinned_only", propBool("Return only pinned clipboard entries (default false)."))
                put("limit", propInt("Maximum entries to return (default 20, max 100)."))
            },
            annotations = McpToolAnnotations(title = "Search Clipboard History", readOnlyHint = true, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "read_clipboard_image",
            description = "Read the image of an IMAGE clipboard history entry as native MCP image content.",
            inputSchema = schemaObject(required = listOf("entry_id")) {
                put("entry_id", propString("Clipboard entry ID from search_clipboard."))
            },
            annotations = McpToolAnnotations(title = "Read Clipboard Image", readOnlyHint = true, idempotentHint = true),
        ),

        // ---- WHITEBOARD TOOLS ----
        McpToolDefinition(
            name = "read_whiteboard",
            description = "Read structured Whiteboard JSON (elements, shapes, connectors, sticky notes, frames, note cards) from a standalone whiteboard note or an inline whiteboard block.",
            inputSchema = schemaObject {
                put("uuid", propString("Note UUID (preferred)."))
                put("note_id", propInt("Local numeric note ID (alternative to uuid)."))
                put("board_index", propInt("Zero-based index if the note contains multiple inline whiteboards (default 0)."))
            },
            annotations = McpToolAnnotations(title = "Read Whiteboard", readOnlyHint = true, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "create_whiteboard",
            description = "Create a new standalone canvas-first whiteboard note (auto-creating missing plain container/folder if named, or using Inbox/active Space).",
            inputSchema = schemaObject(required = listOf("title")) {
                put("title", propString("Title of the new standalone whiteboard."))
                put("space", propString("Target Space name or UUID (default active Space)."))
                put("container", propString("Target Container name or UUID (auto-created as plain if absent)."))
                put("container_color", propString("Optional colour when auto-creating a container.", enum = listOf("Grey", "Coral", "Blue", "Green", "Violet", "Gold")))
                put("folder", propString("Target Folder name or UUID inside container or Space root (auto-created if absent)."))
                put("document", propObject("Optional full WhiteboardDocument JSON object."))
                put("elements", propObjectArray("Optional initial BoardElement JSON array (used if document is omitted)."))
                put("open", propBool("Open the newly created whiteboard in Noteelus (default false)."))
            },
            annotations = McpToolAnnotations(title = "Create Whiteboard", readOnlyHint = false, destructiveHint = false),
        ),
        McpToolDefinition(
            name = "update_whiteboard",
            description = "Update a standalone or inline whiteboard via full replacement (`document`) or incremental element operations (`add_elements`, `update_elements`, `remove_element_ids`, `backdrop`). Respects base_hash and saves a version snapshot.",
            inputSchema = schemaObject {
                put("uuid", propString("Note UUID (preferred)."))
                put("note_id", propInt("Local numeric note ID (alternative to uuid)."))
                put("board_index", propInt("Zero-based index if updating one of multiple inline whiteboards (default 0)."))
                put("base_hash", propString("Optional content_hash from read_whiteboard/read_note for optimistic locking."))
                put("document", propObject("Full replacement WhiteboardDocument JSON object."))
                put("add_elements", propObjectArray("BoardElement JSON objects to append."))
                put("update_elements", propObjectArray("BoardElement JSON objects matched by id to replace/update."))
                put("remove_element_ids", propStringArray("Element IDs to remove."))
                put("backdrop", propString("Optional canvas background: 'dots', 'grid', or 'blank'.", enum = listOf("dots", "grid", "blank")))
            },
            annotations = McpToolAnnotations(title = "Update Whiteboard", readOnlyHint = false, destructiveHint = false),
        ),

        // ---- COMIC / BD LIBRARY ----
        McpToolDefinition(
            name = "get_comic_library_status",
            description = "Return Comic Library status: external sources, total/read/reading/favorite counts, reading orders count, active scan/metadata/semantic jobs, Drive sync state, and last MCP sync summary.",
            inputSchema = schemaObject {},
            annotations = McpToolAnnotations(title = "Get Comic Library Status", readOnlyHint = true, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "list_comic_collections",
            description = "Browse the hierarchical Comic Library folder/collection view (subfolders, series stacks, standalone albums, and matching reading orders).",
            inputSchema = schemaObject {
                put("folder_path", propString("Collection path separated by '/', e.g. 'Carmen & Travis' or 'Terre d'Arran' (empty/omitted for root)."))
                put("include_items", propBool("Include individual album entries inside each series (default false)."))
                put("limit", propInt("Maximum entries returned (default 100, max 500)."))
            },
            annotations = McpToolAnnotations(title = "List Comic Collections", readOnlyHint = true, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "search_comics",
            description = "Search the Comic Library by title, series, author, path, or natural language using lexical and/or local EmbeddingGemma 2 semantic search.",
            inputSchema = schemaObject(required = listOf("query")) {
                put("query", propString("Search query text or natural-language theme description."))
                put("mode", propString("Search mode: 'hybrid' (default), 'lexical', or 'semantic'.", enum = listOf("hybrid", "lexical", "semantic")))
                put("filter", propString("Optional read-status filter: 'all' (default), 'favorites', 'reading', 'unread', or 'read'.", enum = listOf("all", "favorites", "reading", "unread", "read")))
                put("limit", propInt("Maximum results returned (default 30, max 100)."))
            },
            annotations = McpToolAnnotations(title = "Search Comics", readOnlyHint = true, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "list_comic_reading_orders",
            description = "List saved Comic reading orders with resolved owned/missing/read counts and frontier item, or inspect full entries for one reading order.",
            inputSchema = schemaObject {
                put("order_id", propString("Optional reading order ID to inspect in detail."))
                put("include_entries", propBool("Include full resolved entries list (default false unless order_id is provided)."))
            },
            annotations = McpToolAnnotations(title = "List Comic Reading Orders", readOnlyHint = true, idempotentHint = true),
        ),
        McpToolDefinition(
            name = "sync_comic_library",
            description = "Trigger a sequential Comic Library resync pipeline: rescan external folders, enrich missing metadata online, re-index multimodal semantic vectors, and sync with Google Drive.",
            inputSchema = schemaObject {
                put("rescan_sources", propBool("Rescan external comic folder sources (default true)."))
                put("source_id", propString("Optional single external source ID to rescan instead of all sources."))
                put("sync_drive", propBool("Sync comic catalog, states, reading orders, and semantic vectors with Google Drive (default true)."))
                put("enrich_metadata", propBool("Run batch online metadata enrichment for uncovered series (default false)."))
                put("reset_checked_metadata", propBool("Clear previously checked metadata series before enriching so all uncovered series are retried (default false)."))
                put("index_semantic", propBool("Rebuild/update comic series semantic vectors with EmbeddingGemma 2 (default false)."))
                put("include_interior_pages", propBool("Optional override for sampling interior pages during semantic indexing."))
                put("wait", propBool("Wait for the pipeline to complete before returning (default false; runs in background)."))
            },
            annotations = McpToolAnnotations(title = "Sync Comic Library", readOnlyHint = false, destructiveHint = false),
        ),
        McpToolDefinition(
            name = "upsert_comic_reading_order",
            description = "Create or replace a saved Comic reading order. Missing comic_key values are auto-matched against the indexed library.",
            inputSchema = schemaObject(required = listOf("id", "title", "entries")) {
                put("id", propString("Stable reading order identifier (e.g. 'carmen-mc-callum-travis')."))
                put("title", propString("Display title of the reading order."))
                put("sort_rule", propString("Sort mode: 'DATE' (default), 'CHRONOLOGICAL', 'MANUAL', or 'SERIES'.", enum = listOf("DATE", "CHRONOLOGICAL", "MANUAL", "SERIES")))
                put("include_missing", propBool("Include missing/unowned entries in the timeline (default true)."))
                put("entries", propObjectArray("Ordered list of entries ({series_name, tome_number, title, comic_key?, uid?, sub_series?, release_date_iso?, marked_read?, manual_order?, timeline_order?, era_label?})."))
            },
            annotations = McpToolAnnotations(title = "Upsert Comic Reading Order", readOnlyHint = false, destructiveHint = false),
        ),
        McpToolDefinition(
            name = "delete_comic_reading_order",
            description = "Soft-delete a saved Comic reading order by ID.",
            inputSchema = schemaObject(required = listOf("order_id")) {
                put("order_id", propString("Reading order ID to delete."))
            },
            annotations = McpToolAnnotations(title = "Delete Comic Reading Order", readOnlyHint = false, destructiveHint = true),
        ),
        McpToolDefinition(
            name = "update_comic_metadata",
            description = "Update metadata overrides, favorite flag, or read status on a comic by comic_key while preserving any unspecified fields.",
            inputSchema = schemaObject(required = listOf("comic_key")) {
                put("comic_key", propString("Portable comic fingerprint key (storedName, e.g. 'fp_...')."))
                put("title", propString("Title override."))
                put("series", propString("Series override."))
                put("issue_number", propString("Issue/tome number override."))
                put("summary", propString("Synopsis/summary override."))
                put("writer", propString("Writer override."))
                put("penciller", propString("Penciller/artist override."))
                put("publisher", propString("Publisher override."))
                put("year", propInt("Publication year override."))
                put("genre", propString("Genre override."))
                put("is_manga", propBool("True for RTL manga reading direction, false for LTR."))
                put("is_favorite", propBool("Favorite flag."))
                put("is_read", propBool("Read completion flag."))
            },
            annotations = McpToolAnnotations(title = "Update Comic Metadata", readOnlyHint = false, idempotentHint = true),
        ),
    )

    val RESOURCES: List<McpResourceDefinition> = listOf(
        McpResourceDefinition(
            uri = "noteelus://guide/notee1",
            name = "Notee 1 Syntax Reference",
            description = "Complete Notee 1 Markdown, ::var fields, Table: formulas, ::note links, charts, and travel maps syntax guide.",
            mimeType = "text/markdown",
        ),
        McpResourceDefinition(
            uri = "noteelus://workspace/index",
            name = "Workspace Tree Index",
            description = "Live JSON overview of allowed Spaces, Containers, Folders, and Notes.",
            mimeType = "application/json",
        ),
        McpResourceDefinition(
            uri = "noteelus://active-note",
            name = "Currently Open Note",
            description = "Content and metadata of the note currently open in Noteelus.",
            mimeType = "text/markdown",
        ),
        McpResourceDefinition(
            uri = "noteelus://agenda/this-week",
            name = "This Week's Agenda",
            description = "Live JSON snapshot of the current week's goal, tasks, board, magnets, and calendar events.",
            mimeType = "application/json",
        ),
    )

    val PROMPTS: List<McpPromptDefinition> = listOf(
        McpPromptDefinition(
            name = "summarize_active_note",
            description = "Summarize the note currently open in Noteelus, highlighting key decisions, open tasks, and computed formula values.",
            arguments = listOf(
                McpPromptArgument("style", "Optional summary style (e.g. 'bullet points', 'executive', 'action items').", required = false),
            ),
        ),
        McpPromptDefinition(
            name = "weekly_review",
            description = "Review this week's Noteelus Agenda (goal, unfinished tasks, Kanban board, calendar events) and propose a prioritized plan.",
            arguments = listOf(
                McpPromptArgument("date", "Optional ISO date 'YYYY-MM-DD' within the target week.", required = false),
            ),
        ),
        McpPromptDefinition(
            name = "create_structured_note",
            description = "Draft and save a rich Notee 1 note (using ::var fields, Table: formulas, callouts, or :::details sections) into Noteelus.",
            arguments = listOf(
                McpPromptArgument("topic", "Topic or goal of the note to create.", required = true),
                McpPromptArgument("destination", "Optional Space / Container / Folder target.", required = false),
            ),
        ),
    )

    fun toolsFor(
        writeEnabled: Boolean,
        clipboardEnabled: Boolean,
        comicLibraryEnabled: Boolean = true,
    ): List<McpToolDefinition> =
        allTools.filter { tool ->
            (writeEnabled || tool.name !in WRITE_TOOL_NAMES) &&
                (clipboardEnabled || tool.name !in CLIPBOARD_TOOL_NAMES) &&
                (comicLibraryEnabled || tool.name !in COMIC_TOOL_NAMES)
        }

    fun isWriteTool(toolName: String): Boolean = toolName in WRITE_TOOL_NAMES
    fun isClipboardTool(toolName: String): Boolean = toolName in CLIPBOARD_TOOL_NAMES
    fun isComicTool(toolName: String): Boolean = toolName in COMIC_TOOL_NAMES
}
