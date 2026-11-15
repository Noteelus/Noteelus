import re, sys, zlib, os

# Dumps a PDF as readable text: every object's dictionary, inflated streams (content streams cut at 3000 bytes,
# CMaps whole), binary streams as a size only.
src_dir, out_dir = sys.argv[1], sys.argv[2]
os.makedirs(out_dir, exist_ok=True)

def readable(b):
    return ''.join(chr(c) if 32 <= c < 127 or c in (10, 13, 9) else '\\x%02x' % c for c in b)

for name in sorted(os.listdir(src_dir)):
    if not name.endswith('.pdf'):
        continue
    d = open(os.path.join(src_dir, name), 'rb').read()
    out = []
    out.append('FILE %s  (%d bytes)' % (name, len(d)))
    out.append('HEADER: ' + readable(d[:20]))
    out.append('TAIL: ' + readable(d[-300:]))
    for m in re.finditer(rb'(?<![0-9])(\d+) (\d+) obj\b', d):
        start = m.end()
        end = d.find(b'endobj', start)
        body = d[start:end] if end >= 0 else d[start:start + 2000]
        s = body.find(b'stream')
        head = body[:s] if s >= 0 else body
        out.append('--- obj %s %s' % (m.group(1).decode(), m.group(2).decode()))
        out.append(readable(head.strip())[:1500])
        if s >= 0:
            data = body[s + 6:]
            data = data[1:] if data[:1] == b'\n' else (data[2:] if data[:2] == b'\r\n' else data)
            e = data.rfind(b'endstream')
            data = data[:e] if e >= 0 else data
            raw = None
            if b'FlateDecode' in head:
                try:
                    raw = zlib.decompress(data)
                except Exception as ex:
                    out.append('(Flate failed: %s)' % ex)
            elif b'DCTDecode' not in head and b'Subtype /Image' not in head and b'FontFile' not in head:
                raw = data
            if raw is not None and (b'beginbfchar' in raw or b'begincmap' in raw or b'/Type /XRef' in head or b'/ObjStm' in head):
                out.append('[inflated, %d bytes]' % len(raw))
                out.append(readable(raw)[:6000] if b'/XRef' not in head else '(xref stream)')
            elif raw is not None and len(raw) < 60000 and (b' Tf' in raw or b'BT' in raw[:4000] or b' re' in raw[:200] or b' cm' in raw[:200]):
                out.append('[inflated content stream, %d bytes; first 3000]' % len(raw))
                out.append(readable(raw)[:3000])
            else:
                out.append('[stream, %d bytes on disk, %s]' % (len(data), 'inflated %d' % len(raw) if raw is not None else 'not shown'))
    open(os.path.join(out_dir, name.replace('.pdf', '.txt')), 'w').write('\n'.join(out) + '\n')
    print(name, 'dumped')
