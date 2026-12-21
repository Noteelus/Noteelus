import sqlite3InitModule from "./vendor/sqlite/index.mjs";

// In-memory SQLite Web Worker implementing the androidx.sqlite:sqlite-web (2.7.1) message protocol.
// Runs strictly in RAM (:memory:) — requires ZERO OPFS, ZERO SharedArrayBuffer, ZERO COOP/COEP headers.

let sqlite3Promise = null;
let nextDbId = 1;
let nextStmtId = 1;
const databases = new Map();
const statements = new Map();

function ensureSqlite3() {
    if (!sqlite3Promise) {
        sqlite3Promise = sqlite3InitModule({
            locateFile: (file) => new URL(`./vendor/sqlite/${file}`, import.meta.url).href,
        });
    }
    return sqlite3Promise;
}

async function handleOpen(fileName) {
    const sqlite3 = await ensureSqlite3();
    // Always open :memory: for ephemeral browser sessions (zero disk residue on shared PCs).
    // Omit the 't' trace flag so Room Upsert/INSERT IGNORE constraint codes do not flood DevTools.
    const db = new sqlite3.oo1.DB(":memory:", "c");
    const databaseId = nextDbId++;
    databases.set(databaseId, db);
    return { databaseId };
}

function handlePrepare(databaseId, sql) {
    const db = databases.get(databaseId);
    if (!db) throw new Error(`Unknown databaseId: ${databaseId}`);
    const stmt = db.prepare(sql);
    const statementId = nextStmtId++;
    const columnNames = [];
    const colCount = stmt.columnCount;
    for (let i = 0; i < colCount; i++) {
        columnNames.push(stmt.getColumnName(i));
    }
    statements.set(statementId, { db, stmt, colCount });
    return {
        statementId,
        parameterCount: stmt.parameterCount,
        columnNames,
    };
}

async function handleStep(statementId, bindings) {
    const entry = statements.get(statementId);
    if (!entry) throw new Error(`Unknown statementId: ${statementId}`);
    const sqlite3 = await ensureSqlite3();
    const capi = sqlite3.capi;
    const { stmt, colCount } = entry;

    stmt.reset(true);
    if (Array.isArray(bindings) && bindings.length > 0) {
        for (let i = 0; i < bindings.length; i++) {
            const val = bindings[i];
            if (val === undefined || val === null) {
                stmt.bind(i + 1, null);
            } else {
                stmt.bind(i + 1, val);
            }
        }
    }

    const rows = [];
    const columnTypes = new Array(colCount).fill(5); // SQLITE_NULL = 5
    let typesCaptured = false;

    while (stmt.step()) {
        const row = new Array(colCount);
        for (let i = 0; i < colCount; i++) {
            const colType = capi.sqlite3_column_type(stmt.pointer, i);
            if (!typesCaptured || columnTypes[i] === 5) {
                columnTypes[i] = colType;
            }
            if (colType === 5) {
                row[i] = null;
            } else if (colType === 4) {
                // Copy blob bytes out of WASM linear memory before next step()
                const blob = stmt.getBlob(i);
                row[i] = blob ? new Uint8Array(blob) : new Uint8Array(0);
            } else {
                row[i] = stmt.get(i);
            }
        }
        typesCaptured = true;
        rows.push(row);
    }

    stmt.reset(false);
    return { rows, columnTypes };
}

function handleClose(statementId, databaseId) {
    if (statementId !== null && statementId !== undefined) {
        const entry = statements.get(statementId);
        if (entry) {
            statements.delete(statementId);
            try { entry.stmt.finalize(); } catch (_) {}
        }
    }
    if (databaseId !== null && databaseId !== undefined) {
        const db = databases.get(databaseId);
        if (db) {
            databases.delete(databaseId);
            for (const [sid, entry] of statements.entries()) {
                if (entry.db === db) {
                    statements.delete(sid);
                    try { entry.stmt.finalize(); } catch (_) {}
                }
            }
            try { db.close(); } catch (_) {}
        }
    }
}

self.onmessage = async (event) => {
    const msg = event.data;
    if (!msg || !msg.data) return;
    const { id, data } = msg;
    const cmd = data.cmd;

    if (cmd === "close") {
        handleClose(data.statementId, data.databaseId);
        return;
    }

    try {
        let result;
        if (cmd === "open") {
            result = await handleOpen(data.fileName);
        } else if (cmd === "prepare") {
            result = handlePrepare(data.databaseId, data.sql);
        } else if (cmd === "step") {
            result = await handleStep(data.statementId, data.bindings);
        } else {
            throw new Error(`Unsupported sqlite-web command: ${cmd}`);
        }
        self.postMessage({ id, data: result, error: null });
    } catch (err) {
        const message = (err && err.message) ? String(err.message) : String(err);
        self.postMessage({ id, data: null, error: message });
    }
};
