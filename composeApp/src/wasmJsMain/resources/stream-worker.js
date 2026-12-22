// Noteelus Anywhere — RAM-only HTTP Range streaming Service Worker for large Drive media.
// Never uses Cache Storage, IndexedDB, or localStorage: all stream tokens and non-extractable
// AES-256-GCM CryptoKeys live strictly in ephemeral memory and are wiped on lock, sign-out,
// stream close, or tab unload.

const STREAM_MARKER = '/__noteelus_stream/';
const DRIVE_FILES_URL = 'https://www.googleapis.com/drive/v3/files';
const CHUNK_BYTES = 65536;          // 64 KiB plaintext chunk (SealedFileStream.CHUNK_BYTES)
const TAG_BYTES = 16;               // AES-GCM 128-bit auth tag
const SEALED_CHUNK_BYTES = CHUNK_BYTES + TAG_BYTES; // 65552 bytes
const FILE_HEADER_BYTES = 28;       // "NEF1"(4) + version(1) + salt(16) + prefix(7)
const SMALL_RANGE_THRESHOLD = 1024 * 1024; // <= 1 MiB served in one buffered 206 (Safari probes / moov)
const PULL_WINDOW = 512 * 1024;            // 512 KiB (8 sealed chunks) per ReadableStream pull
const MAX_CACHED_CHUNKS_PER_STREAM = 48;   // <= 3 MiB bounded LRU cache per open sealed stream

/** @type {Map<string, any>} */
const streams = new Map();

self.addEventListener('install', () => {
    self.skipWaiting();
});

self.addEventListener('activate', (event) => {
    event.waitUntil(self.clients.claim());
});

function wipeStreamEntry(entry) {
    if (!entry) return;
    entry.token = '';
    entry.aesKey = null;
    if (entry.prefix) entry.prefix.fill(0);
    if (entry.associatedData) entry.associatedData.fill(0);
    if (entry.chunkCache) {
        for (const buf of entry.chunkCache.values()) {
            try { buf.fill(0); } catch (_) {}
        }
        entry.chunkCache.clear();
    }
}

function deleteStream(id) {
    const entry = streams.get(id);
    if (entry) {
        wipeStreamEntry(entry);
        streams.delete(id);
    }
}

async function requestFreshToken(entry) {
    if (!entry || !entry.clientId) return null;
    try {
        const client = await self.clients.get(entry.clientId);
        if (!client) return null;
        return await new Promise((resolve) => {
            const channel = new MessageChannel();
            const timer = setTimeout(() => resolve(null), 8000);
            channel.port1.onmessage = (ev) => {
                clearTimeout(timer);
                const tok = ev && ev.data && typeof ev.data.token === 'string' ? ev.data.token : null;
                resolve(tok && tok.length > 0 ? tok : null);
            };
            client.postMessage(
                { type: 'noteelus-refresh-stream-token', streamId: entry.id },
                [channel.port2]
            );
        });
    } catch (_) {
        return null;
    }
}

async function fetchDriveRangeBytes(entry, start, end, signal) {
    const doFetch = async (token) => {
        const url = `${DRIVE_FILES_URL}/${encodeURIComponent(entry.fileId)}?alt=media`;
        return fetch(url, {
            method: 'GET',
            headers: {
                Authorization: `Bearer ${token}`,
                Range: `bytes=${start}-${end}`,
            },
            cache: 'no-store',
            redirect: 'error',
            signal,
        });
    };

    let resp = await doFetch(entry.token);
    if (resp.status === 401) {
        const fresh = await requestFreshToken(entry);
        if (fresh) {
            entry.token = fresh;
            resp = await doFetch(fresh);
        }
    }
    if (resp.status !== 206 && resp.status !== 200) {
        throw new Error(`drive_http_${resp.status}`);
    }
    const raw = new Uint8Array(await resp.arrayBuffer());
    const expectedLen = end - start + 1;
    if (resp.status === 200) {
        if (start >= raw.length) return new Uint8Array(0);
        return raw.slice(start, Math.min(raw.length, end + 1));
    }
    if (raw.length > expectedLen) {
        return raw.slice(0, expectedLen);
    }
    return raw;
}

function buildChunkNonce(prefix, chunkIndex, isLast) {
    const nonce = new Uint8Array(12);
    nonce.set(prefix, 0);
    // Big-endian unsigned 32-bit chunk index at bytes 7..10
    nonce[7] = (chunkIndex >>> 24) & 0xff;
    nonce[8] = (chunkIndex >>> 16) & 0xff;
    nonce[9] = (chunkIndex >>> 8) & 0xff;
    nonce[10] = chunkIndex & 0xff;
    nonce[11] = isLast ? 1 : 0;
    return nonce;
}

async function decryptSealedChunk(entry, chunkIndex, sealedChunkBytes) {
    const isLast = chunkIndex === entry.chunkCount - 1;
    const nonce = buildChunkNonce(entry.prefix, chunkIndex, isLast);
    const plainBuf = await crypto.subtle.decrypt(
        {
            name: 'AES-GCM',
            iv: nonce,
            additionalData: entry.associatedData,
            tagLength: 128,
        },
        entry.aesKey,
        sealedChunkBytes,
    );
    return new Uint8Array(plainBuf);
}

function cacheChunk(entry, chunkIndex, plainBytes) {
    if (entry.chunkCache.has(chunkIndex)) {
        entry.chunkCache.delete(chunkIndex);
    }
    entry.chunkCache.set(chunkIndex, plainBytes);
    while (entry.chunkCache.size > MAX_CACHED_CHUNKS_PER_STREAM) {
        const oldestKey = entry.chunkCache.keys().next().value;
        // Do not zero the evicted array in-place here because another concurrent Range request
        // may still hold a reference to it in localChunks; wipeStreamEntry() zeroes all remaining
        // buffers when the stream is closed, locked, or revoked.
        entry.chunkCache.delete(oldestKey);
    }
}

function sealedChunkLength(entry, chunkIndex) {
    if (chunkIndex === entry.chunkCount - 1 && entry.lastChunkSealedBytes > 0) {
        return entry.lastChunkSealedBytes;
    }
    return SEALED_CHUNK_BYTES;
}

async function readSealedPlainRange(entry, start, end, signal) {
    const firstChunk = Math.floor(start / CHUNK_BYTES);
    const lastChunk = Math.floor(end / CHUNK_BYTES);

    // Keep decrypted chunks for this call in a local map so LRU eviction can never drop a needed chunk.
    /** @type {Map<number, Uint8Array>} */
    const localChunks = new Map();
    let missFirst = -1;
    let missLast = -1;
    for (let idx = firstChunk; idx <= lastChunk; idx++) {
        const cached = entry.chunkCache.get(idx);
        if (cached) {
            localChunks.set(idx, cached);
        } else {
            if (missFirst === -1) missFirst = idx;
            missLast = idx;
        }
    }

    if (missFirst !== -1) {
        const driveStart = FILE_HEADER_BYTES + missFirst * SEALED_CHUNK_BYTES;
        const driveEnd = FILE_HEADER_BYTES + missLast * SEALED_CHUNK_BYTES + sealedChunkLength(entry, missLast) - 1;
        const sealedSpan = await fetchDriveRangeBytes(entry, driveStart, driveEnd, signal);
        for (let idx = missFirst; idx <= missLast; idx++) {
            if (localChunks.has(idx)) continue;
            const relStart = (idx - missFirst) * SEALED_CHUNK_BYTES;
            const len = sealedChunkLength(entry, idx);
            if (relStart + len > sealedSpan.length) {
                throw new Error(`sealed_chunk_truncated(idx=${idx},need=${relStart + len},got=${sealedSpan.length})`);
            }
            const chunkSlice = sealedSpan.subarray(relStart, relStart + len);
            const plain = await decryptSealedChunk(entry, idx, chunkSlice);
            localChunks.set(idx, plain);
            cacheChunk(entry, idx, plain);
        }
    }

    const outLen = end - start + 1;
    const out = new Uint8Array(outLen);
    let written = 0;
    for (let idx = firstChunk; idx <= lastChunk; idx++) {
        const plain = localChunks.get(idx);
        if (!plain) throw new Error(`sealed_chunk_missing(idx=${idx})`);
        const chunkStartPos = idx * CHUNK_BYTES;
        const sliceFrom = Math.max(0, start - chunkStartPos);
        const sliceTo = Math.min(plain.length, end - chunkStartPos + 1);
        if (sliceTo > sliceFrom) {
            out.set(plain.subarray(sliceFrom, sliceTo), written);
            written += sliceTo - sliceFrom;
        }
    }
    return written === outLen ? out : out.subarray(0, written);
}

async function registerSealedStream(msg, clientId) {
    const keyBytes = msg.keyBytes instanceof Uint8Array
        ? msg.keyBytes
        : new Uint8Array(msg.keyBytes);
    try {
        const sealedSize = Number(msg.sealedSize);
        if (!Number.isFinite(sealedSize) || sealedSize < FILE_HEADER_BYTES + TAG_BYTES) {
            return { ok: false, error: 'damaged_size' };
        }
        const bodyLength = sealedSize - FILE_HEADER_BYTES;
        const fullChunks = Math.floor(bodyLength / SEALED_CHUNK_BYTES);
        const remainder = bodyLength % SEALED_CHUNK_BYTES;
        if (remainder > 0 && remainder < TAG_BYTES) {
            return { ok: false, error: 'damaged_remainder' };
        }
        const chunkCount = remainder === 0 ? fullChunks : fullChunks + 1;
        if (chunkCount <= 0) {
            return { ok: false, error: 'damaged_chunks' };
        }
        const plainSize = bodyLength - chunkCount * TAG_BYTES;

        const probeEntry = {
            id: msg.id,
            fileId: msg.fileId,
            token: msg.token,
            clientId,
        };
        const header = await fetchDriveRangeBytes(probeEntry, 0, FILE_HEADER_BYTES - 1);
        if (
            header.length < FILE_HEADER_BYTES ||
            header[0] !== 0x4e || // 'N'
            header[1] !== 0x45 || // 'E'
            header[2] !== 0x46 || // 'F'
            header[3] !== 0x31 || // '1'
            header[4] !== 1
        ) {
            return { ok: false, error: 'bad_header' };
        }

        const salt = header.slice(5, 21);
        const prefix = header.slice(21, 28);
        const bindingBytes = new TextEncoder().encode(String(msg.binding));
        const associatedData = new Uint8Array(FILE_HEADER_BYTES + bindingBytes.length);
        associatedData.set(header, 0);
        associatedData.set(bindingBytes, FILE_HEADER_BYTES);

        const hkdfBase = await crypto.subtle.importKey('raw', keyBytes, 'HKDF', false, ['deriveKey']);
        const aesKey = await crypto.subtle.deriveKey(
            { name: 'HKDF', hash: 'SHA-256', salt, info: bindingBytes },
            hkdfBase,
            { name: 'AES-GCM', length: 256 },
            false,
            ['decrypt'],
        );

        const entry = {
            kind: 'sealed',
            id: msg.id,
            fileId: msg.fileId,
            sealedSize,
            plainSize,
            mimeType: msg.mimeType || 'application/octet-stream',
            token: probeEntry.token,
            containerUuid: msg.containerUuid,
            prefix,
            associatedData,
            aesKey,
            chunkCount,
            lastChunkSealedBytes: remainder,
            clientId,
            chunkCache: new Map(),
        };

        // Authenticate the final chunk upfront (matches SealedFileReader.verifyLastChunk)
        const lastIdx = chunkCount - 1;
        const lastStart = FILE_HEADER_BYTES + lastIdx * SEALED_CHUNK_BYTES;
        const lastSealed = await fetchDriveRangeBytes(entry, lastStart, sealedSize - 1);
        const lastPlain = await decryptSealedChunk(entry, lastIdx, lastSealed);
        cacheChunk(entry, lastIdx, lastPlain);

        streams.set(msg.id, entry);
        return { ok: true, plainSize };
    } catch (err) {
        const msgStr = (err && err.message) ? String(err.message) : 'register_sealed_failed';
        try { console.error('[Noteelus Stream SW] register-sealed failed:', msgStr); } catch (_) {}
        return { ok: false, error: msgStr };
    } finally {
        try { keyBytes.fill(0); } catch (_) {}
    }
}

self.addEventListener('message', (event) => {
    const msg = event.data || {};
    const port = event.ports && event.ports[0];
    const reply = (payload) => {
        if (port) {
            try { port.postMessage(payload); } catch (_) {}
        }
    };
    const clientId = event.source && event.source.id ? event.source.id : null;

    if (msg.type === 'ping') {
        reply({ ok: true });
        return;
    }

    if (msg.type === 'register-plain') {
        const size = Number(msg.size);
        if (!msg.id || !msg.fileId || !Number.isFinite(size) || size < 0) {
            reply({ ok: false, error: 'invalid_plain_args' });
            return;
        }
        streams.set(msg.id, {
            kind: 'plain',
            id: msg.id,
            fileId: msg.fileId,
            plainSize: size,
            mimeType: msg.mimeType || 'application/octet-stream',
            token: msg.token || '',
            clientId,
        });
        reply({ ok: true, plainSize: size });
        return;
    }

    if (msg.type === 'register-sealed') {
        event.waitUntil(
            registerSealedStream(msg, clientId).then(reply, (err) => {
                reply({ ok: false, error: (err && err.message) ? String(err.message) : 'sealed_exception' });
            })
        );
        return;
    }

    if (msg.type === 'update-token') {
        if (typeof msg.token === 'string' && msg.token.length > 0) {
            for (const entry of streams.values()) {
                entry.token = msg.token;
            }
        }
        reply({ ok: true });
        return;
    }

    if (msg.type === 'revoke-stream') {
        deleteStream(msg.id);
        reply({ ok: true });
        return;
    }

    if (msg.type === 'revoke-container') {
        const target = msg.containerUuid;
        for (const [id, entry] of Array.from(streams.entries())) {
            if (entry.kind === 'sealed' && entry.containerUuid === target) {
                deleteStream(id);
            }
        }
        reply({ ok: true });
        return;
    }

    if (msg.type === 'clear-all') {
        for (const id of Array.from(streams.keys())) {
            deleteStream(id);
        }
        reply({ ok: true });
    }
});

// Honors exact requested [start, end] so Safari AVFoundation never rejects a shortened 206 Content-Length.
function parseRangeHeader(rangeHeader, totalSize) {
    if (!rangeHeader || typeof rangeHeader !== 'string') return null;
    const match = /^bytes=(\d*)-(\d*)$/i.exec(rangeHeader.trim());
    if (!match) return null;
    const startStr = match[1];
    const endStr = match[2];
    if (startStr === '' && endStr === '') return null;
    let start;
    let end;
    if (startStr === '') {
        const suffix = parseInt(endStr, 10);
        if (!Number.isFinite(suffix) || suffix <= 0) return null;
        start = Math.max(0, totalSize - suffix);
        end = totalSize - 1;
    } else {
        start = parseInt(startStr, 10);
        if (!Number.isFinite(start) || start < 0) return null;
        if (endStr === '') {
            end = totalSize - 1;
        } else {
            const parsedEnd = parseInt(endStr, 10);
            if (!Number.isFinite(parsedEnd) || parsedEnd < start) return null;
            end = Math.min(totalSize - 1, parsedEnd);
        }
    }
    if (start >= totalSize) {
        return { unsatisfiable: true };
    }
    return { start, end, unsatisfiable: false };
}

function createProgressiveBody(streamId, entry, start, end) {
    let cursor = start;
    let aborted = false;
    let activeAbort = null;
    return new ReadableStream({
        async pull(controller) {
            if (aborted || cursor > end || !streams.has(streamId)) {
                try { controller.close(); } catch (_) {}
                return;
            }
            const windowEnd = Math.min(end, cursor + PULL_WINDOW - 1);
            const ac = typeof AbortController !== 'undefined' ? new AbortController() : null;
            activeAbort = ac;
            try {
                const bytes = entry.kind === 'sealed'
                    ? await readSealedPlainRange(entry, cursor, windowEnd, ac ? ac.signal : undefined)
                    : await fetchDriveRangeBytes(entry, cursor, windowEnd, ac ? ac.signal : undefined);
                activeAbort = null;
                if (aborted) return;
                if (bytes.length === 0) {
                    controller.close();
                    return;
                }
                cursor += bytes.length;
                controller.enqueue(bytes);
                if (cursor > end) {
                    controller.close();
                }
            } catch (err) {
                activeAbort = null;
                if (aborted) return;
                try { console.error('[Noteelus Stream SW] pull error:', streamId, err && err.message ? err.message : err); } catch (_) {}
                controller.error(err);
            }
        },
        cancel() {
            aborted = true;
            if (activeAbort) {
                try { activeAbort.abort(); } catch (_) {}
                activeAbort = null;
            }
        },
    });
}

async function handleStreamFetch(request, streamId) {
    const entry = streams.get(streamId);
    if (!entry) {
        return new Response('Stream not found', { status: 404, headers: { 'Cache-Control': 'no-store' } });
    }
    const totalSize = entry.plainSize;
    const rawMime = String(entry.mimeType || '').split(';', 1)[0].trim().toLowerCase();
    const safeMime = (rawMime.startsWith('video/') || rawMime.startsWith('audio/') || rawMime === 'application/pdf' || (rawMime.startsWith('image/') && rawMime !== 'image/svg+xml'))
        ? rawMime
        : 'application/octet-stream';
    const baseHeaders = {
        'Content-Type': safeMime,
        'Accept-Ranges': 'bytes',
        'Cache-Control': 'no-store',
        'X-Content-Type-Options': 'nosniff',
        'Cross-Origin-Resource-Policy': 'same-origin',
        'Content-Security-Policy': 'sandbox',
    };

    if (request.method === 'HEAD') {
        return new Response(null, {
            status: 200,
            headers: {
                ...baseHeaders,
                'Content-Length': String(totalSize),
            },
        });
    }

    const rangeHeader = request.headers.get('Range');
    if (rangeHeader) {
        if (totalSize === 0) {
            return new Response(null, {
                status: 416,
                headers: { ...baseHeaders, 'Content-Range': 'bytes */0' },
            });
        }
        const parsed = parseRangeHeader(rangeHeader, totalSize);
        if (!parsed || parsed.unsatisfiable) {
            return new Response(null, {
                status: 416,
                headers: { ...baseHeaders, 'Content-Range': `bytes */${totalSize}` },
            });
        }
        const requestedLen = parsed.end - parsed.start + 1;
        if (requestedLen <= SMALL_RANGE_THRESHOLD) {
            try {
                const bytes = entry.kind === 'sealed'
                    ? await readSealedPlainRange(entry, parsed.start, parsed.end)
                    : await fetchDriveRangeBytes(entry, parsed.start, parsed.end);
                const actualEnd = parsed.start + bytes.length - 1;
                return new Response(bytes, {
                    status: 206,
                    headers: {
                        ...baseHeaders,
                        'Content-Range': `bytes ${parsed.start}-${actualEnd}/${totalSize}`,
                        'Content-Length': String(bytes.length),
                    },
                });
            } catch (err) {
                const msgStr = err && err.message ? err.message : 'failed';
                try { console.error('[Noteelus Stream SW] 502 range error:', streamId, rangeHeader, msgStr); } catch (_) {}
                return new Response(`Stream error: ${msgStr}`, {
                    status: 502,
                    headers: { 'Cache-Control': 'no-store' },
                });
            }
        }
        // Large Range (e.g. Safari AVFoundation `bytes=0-<size-1>` or Chrome `bytes=0-`):
        // Stream progressively in 512 KiB pulls with exact Content-Range & Content-Length.
        const body = createProgressiveBody(streamId, entry, parsed.start, parsed.end);
        return new Response(body, {
            status: 206,
            headers: {
                ...baseHeaders,
                'Content-Range': `bytes ${parsed.start}-${parsed.end}/${totalSize}`,
                'Content-Length': String(requestedLen),
            },
        });
    }

    // Non-Range GET: stream lazily in 512 KiB windows via ReadableStream so huge files never buffer whole.
    const body = createProgressiveBody(streamId, entry, 0, Math.max(0, totalSize - 1));
    return new Response(body, {
        status: 200,
        headers: {
            ...baseHeaders,
            'Content-Length': String(totalSize),
        },
    });
}

self.addEventListener('fetch', (event) => {
    try {
        const url = new URL(event.request.url);
        const idx = url.pathname.indexOf(STREAM_MARKER);
        if (idx === -1) return;
        const rest = url.pathname.slice(idx + STREAM_MARKER.length);
        const streamId = rest.split('/')[0];
        if (!streamId) return;
        event.respondWith(handleStreamFetch(event.request, streamId));
    } catch (_) {
        // Ignore unrelated requests
    }
});
