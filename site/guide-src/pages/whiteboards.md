# Infinite Whiteboards

Sketch architecture diagrams, mind maps, and visual boards directly in Noteelus, either as standalone `.noteeboard` files in your tree or embedded inside any Markdown note.

::media{light="/assets/guide/guide-whiteboard.jpg?v=2" dark="/assets/guide/guide-whiteboard-dark.jpg?v=2" alt="Noteelus Infinite Whiteboard showing grouped shapes, labeled connectors, sticky notes, a linked note card, and the minimap" caption="Architecture Atlas rendered inside Noteelus with frames, shapes, orthogonal connectors, sticky notes, a linked note card, and live minimap controls."}

## What You Can Place on a Canvas

- **Shapes and Frames**: Rectangles, rounded boxes, diamonds, circles, and named frames to group related nodes.
- **Sticky Notes & Text**: Color-coded sticky notes and free-placed text labels.
- **Connectors**: Snap arrows and orthogonal links between nodes with optional labels.
- **Freehand Ink**: Pen tool for quick sketches alongside structured diagrams.
- **Linked Note Cards**: Drop a note onto the canvas as a live preview card to open or reference the underlying Markdown note.
- **Navigation & Minimap**: Pan and zoom across an infinite canvas, toggle the snap grid, and jump back to content using the bottom-right minimap and Fit-to-content button.

## Standalone vs Inline Boards

- **Standalone board**: Create a whiteboard from the sidebar or folder menu; it opens full-width inside your active workspace and syncs alongside your notes.
- **Inline board**: Embed a `.noteeboard` file inside any note so text, tables, and visual diagrams live on the same page. Click to pan and inspect inline, or open the full-screen canvas editor.

## Power & Syntax Reference

Embed an existing board file directly inside a Markdown note with a `board` fenced block:

````markdown
```board Architecture Atlas {file=d4e5f601-7a8b-4c9d-9e0f-112233445566.noteeboard h=320}
```
````

- `file`: The `.noteeboard` filename stored in the active Space's files folder.
- `h`: Optional inline preview height in density-independent pixels (e.g., `240` to `560`).
