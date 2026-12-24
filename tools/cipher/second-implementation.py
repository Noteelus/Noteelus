#!/usr/bin/env python3
# The cipher of encrypted containers written a second time, from docs/design/encrypted-containers.md
# (section 2 and « Decided while building K1 ») and nothing else: Python's hashlib for SHA-256, HMAC
# and PBKDF2, and an AES-256-GCM written here from FIPS 197 and NIST SP 800-38D. It shares no code
# with the app, nor Java's providers. It prints the vectors frozen in
# core/crypto/src/desktopTest/kotlin/com/melanoxy/noteelus/core/crypto/SecondImplementationTest.kt:
# a key file, its recovery key as shown, three sealed pieces, three sealed files, and PBKDF2 of odd
# passwords. A change of the format must change this file first, then the test.
#
#   python3 tools/cipher/second-implementation.py
import base64, hashlib, hmac, json, unicodedata

# ---- AES-256-GCM ----

SBOX = [0]*256
def _init():
    p = q = 1
    while True:
        p = p ^ ((p << 1) & 0xFF) ^ (0x1B if p & 0x80 else 0)
        q ^= q << 1; q ^= q << 2; q ^= q << 4; q &= 0xFF
        if q & 0x80: q ^= 0x09
        x = q ^ ((q << 1 | q >> 7) & 0xFF) ^ ((q << 2 | q >> 6) & 0xFF) ^ ((q << 3 | q >> 5) & 0xFF) ^ ((q << 4 | q >> 4) & 0xFF)
        SBOX[p] = (x ^ 0x63) & 0xFF
        if p == 1: break
    SBOX[0] = 0x63
_init()
def xt(a): return ((a << 1) ^ 0x1B) & 0xFF if a & 0x80 else a << 1
def expand(key):
    nk = len(key) // 4; nr = nk + 6
    w = [list(key[4*i:4*i+4]) for i in range(nk)]
    rcon = 1
    for i in range(nk, 4 * (nr + 1)):
        t = list(w[i-1])
        if i % nk == 0:
            t = [SBOX[t[1]] ^ rcon, SBOX[t[2]], SBOX[t[3]], SBOX[t[0]]]; rcon = xt(rcon)
        elif nk > 6 and i % nk == 4:
            t = [SBOX[b] for b in t]
        w.append([a ^ b for a, b in zip(w[i-nk], t)])
    return [sum(w[4*r:4*r+4], []) for r in range(nr + 1)]
def encrypt_block(rk, block):
    s = [a ^ b for a, b in zip(block, rk[0])]
    for r in range(1, len(rk)):
        s = [SBOX[b] for b in s]
        s = [s[(i + 4 * (i % 4)) % 16] for i in range(16)]  # shift rows (column-major state)
        if r != len(rk) - 1:
            n = []
            for c in range(4):
                a = s[4*c:4*c+4]; t = a[0] ^ a[1] ^ a[2] ^ a[3]
                n += [a[i] ^ t ^ xt(a[i] ^ a[(i+1) % 4]) for i in range(4)]
            s = n
        s = [a ^ b for a, b in zip(s, rk[r])]
    return bytes(s)
def gmul(x, y):
    z = 0; v = y
    for i in range(127, -1, -1):
        if (x >> i) & 1: z ^= v
        v = (v >> 1) ^ (0xE1 << 120) if v & 1 else v >> 1
    return z
def ghash(h, aad, ct):
    def blocks(d):
        d = d + b'\0' * (-len(d) % 16)
        return [int.from_bytes(d[i:i+16], 'big') for i in range(0, len(d), 16)]
    y = 0
    for b in blocks(aad) + blocks(ct) + [(len(aad) * 8) << 64 | (len(ct) * 8)]:
        y = gmul(y ^ b, h)
    return y
def gcm(key, nonce, aad, plain):
    assert len(key) == 32 and len(nonce) == 12
    rk = expand(key)
    h = int.from_bytes(encrypt_block(rk, bytes(16)), 'big')
    ct = bytearray()
    for i in range(0, len(plain), 16):
        ks = encrypt_block(rk, nonce + (i // 16 + 2).to_bytes(4, 'big'))
        ct += bytes(a ^ b for a, b in zip(plain[i:i+16], ks))
    tag = ghash(h, aad, bytes(ct)) ^ int.from_bytes(encrypt_block(rk, nonce + b'\0\0\0\1'), 'big')
    return bytes(ct) + tag.to_bytes(16, 'big')

# McGrew and Viega's test cases 13, 14 and 16, before anything is trusted to it
def check_gcm():
    z = bytes(32)
    assert gcm(z, bytes(12), b'', b'').hex() == '530f8afbc74536b9a963b4f1c4cb738b'
    assert gcm(z, bytes(12), b'', bytes(16)).hex() == 'cea7403d4d606b6e074ec5d3baf39d18d0d1c8a799996bf0265b98b5d48ab919'
    k = bytes.fromhex('feffe9928665731c6d6a8f9467308308' * 2)
    p = bytes.fromhex('d9313225f88406e5a55909c5aff5269a86a7a9531534f7da2e4c303d8a318a721c3c0c95956809532fcf0e2449a6b525b16aedf5aa0de657ba637b39')
    out = gcm(k, bytes.fromhex('cafebabefacedbaddecaf888'), bytes.fromhex('feedfacedeadbeeffeedfacedeadbeefabaddad2'), p).hex()
    assert out == '522dc1f099567d07f47f37a32a84427d643a8cdcbfe5c0c97598a2bd2555d1aa8cb08e48590dbb3da7b08b1056828838c5f61e6393ba7a0abcc9f66276fc6ece0f4e1768cddf8853bb2d551b', out

check_gcm()

# ---- The construction ----

C = '0b7c9e2a-5d41-4f3e-9a6b-1c2d3e4f5a6b'; N = 'a7e2c3d4-1111-4222-8333-944455566677'
def hkdf(ikm, salt, info, n=32):
    prk = hmac.new(salt or bytes(32), ikm, 'sha256').digest(); t = b''; out = b''; i = 1
    while len(out) < n:
        t = hmac.new(prk, t + info + bytes([i]), 'sha256').digest(); out += t; i += 1
    return out[:n]
def piece(ck, kind, item, nonce, plain):
    ad = f'noteelus/1/{C}/{kind}/{item}'.encode()
    return b'\x01' + nonce + gcm(hkdf(ck, b'', ad), nonce, ad, plain)
def wrap(key, name, nonce, ck):
    return b'\x01' + nonce + gcm(key, nonce, f'noteelus/1/{C}/{name}'.encode(), ck)
def sealed_file(ck, file, salt, prefix, plain):
    binding = f'noteelus/1/{C}/file/{file}'.encode()
    header = b'NEF1\x01' + salt + prefix
    fk = hkdf(ck, salt, binding)
    chunks = [plain[i:i+65536] for i in range(0, len(plain), 65536)] or [b'']
    out = header
    for i, c in enumerate(chunks):
        last = i == len(chunks) - 1
        out += gcm(fk, prefix + i.to_bytes(4, 'big') + (b'\x01' if last else b'\x00'), header + binding, c)
    return out
ALPHABET = '0123456789ABCDEFGHJKMNPQRSTVWXYZ'
def recovery_text(key):
    bits = ''.join(f'{b:08b}' for b in key); values = [int(bits[i:i+5], 2) for i in range(0, 160, 5)]
    groups = []
    for g in range(8):
        v = values[4*g:4*g+4]; total = 0
        for k, x in enumerate(reversed(v)):
            a = x * (2 if k % 2 == 0 else 1); total += a // 32 + a % 32
        groups.append(''.join(ALPHABET[x] for x in v) + ALPHABET[(32 - total % 32) % 32])
    return '-'.join(groups)
def key_file(ck, password, recovery, recovery_nonce, salt, password_nonce, changed, iterations):
    pw = unicodedata.normalize('NFC', password).encode('utf-8')
    b64 = lambda b: base64.b64encode(b).decode()
    rw = wrap(hkdf(recovery, C.encode(), b'noteelus/1/recovery'), 'key-recovery', recovery_nonce, ck)
    pwrap = wrap(hashlib.pbkdf2_hmac('sha256', pw, salt, iterations, 32), 'key-password', password_nonce, ck)
    body = ('{"noteelus":"container-key","v":1,"container":"%s","kdf":{"name":"pbkdf2-sha256","iterations":%d,"salt":"%s"},"password":"%s","recovery":"%s","changed":%d'
            % (C, iterations, b64(salt), b64(pwrap), b64(rw), changed))
    # The seal of the whole file under the container key: HMAC-SHA-256, its key by HKDF
    mac = hmac.new(hkdf(ck, b'', f'noteelus/1/{C}/key-file'.encode()), body.encode(), 'sha256').digest()
    body += ',"mac":"' + b64(mac) + '"'
    text = body + ',"check":"' + b64(hashlib.sha256(body.encode()).digest()) + '"}'
    json.loads(text)
    return text
ck = bytes(range(1, 33)); recovery = bytes(range(0x40, 0x54))
print('KEYFILE', key_file(ck, 'mot de passe à l’été \U0001F511', recovery, bytes([7]) * 12, bytes([9]) * 16, bytes([3]) * 12, 1700000000000, 1000))
print('RECOVERY', recovery_text(recovery))
print('HEAD', piece(ck, 'note-head', N, bytes.fromhex('cafebabefacedbaddecaf888'), '{"title":"Été comme hiver"}'.encode()).hex())
print('BODY', piece(ck, 'note-body', N, bytes.fromhex('000102030405060708090a0b'), b'').hex())
print('FOLDER', piece(ck, 'folder-head', N, bytes.fromhex('0b0a09080706050403020100'), b'Dossier').hex())
salt = bytes(range(16)); prefix = bytes(range(0xA0, 0xA7))
print('EMPTYFILE', sealed_file(ck, N, salt, prefix, b'').hex())
plain = bytes((i * 31 + 7) & 0xFF for i in range(2 * 65536 + 100))
f = sealed_file(ck, N, salt, prefix, plain)
print('FILE', len(f), hashlib.sha256(f).hexdigest(), f[:44].hex(), f[-24:].hex())
one = sealed_file(ck, N, salt, prefix, plain[:65536])
print('ONECHUNK', len(one), hashlib.sha256(one).hexdigest())
# PBKDF2 of odd passwords, by hashlib
s = b'noteelus-salt-16'
for name, p in [('empty', b''), ('nul', 'a\0b'.encode()), ('nul-end', b'abc\0'), ('abc', b'abc'), ('fffd', 'a�b'.encode()), ('long', ('é' * 100).encode())]:
    print('PBKDF2', name, hashlib.pbkdf2_hmac('sha256', p, s, 1000, 32).hex())
