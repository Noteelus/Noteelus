import com.melanoxy.noteelus.core.crypto.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.Mac;

// The container cipher's classes, as compiled for the desktop (the Android file of the primitives is
// the same code), run on a device's own providers: the published vectors, the vectors of the second
// implementation, round trips, and the time of one unlock at 600 000 iterations
public class AndroidCheck {
    static int failures = 0;
    static final String C = "0b7c9e2a-5d41-4f3e-9a6b-1c2d3e4f5a6b", N = "a7e2c3d4-1111-4222-8333-944455566677";

    static byte[] hex(String s) { byte[] b = new byte[s.length() / 2]; for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16); return b; }
    static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x & 0xFF)); return s.toString(); }
    static void check(String what, boolean ok) { System.out.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) failures++; }
    static void same(String what, String expected, String got) { check(what, expected.equals(got)); if (!expected.equals(got)) System.out.println("      expected " + expected + "\n      got      " + got); }

    static String android_b64(byte[] bytes) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < bytes.length; i += 3) {
            int n = (bytes[i] & 0xFF) << 16 | (i + 1 < bytes.length ? (bytes[i + 1] & 0xFF) << 8 : 0) | (i + 2 < bytes.length ? bytes[i + 2] & 0xFF : 0);
            out.append(alphabet.charAt(n >> 18)).append(alphabet.charAt((n >> 12) & 63)).append(i + 1 < bytes.length ? alphabet.charAt((n >> 6) & 63) : '=').append(i + 2 < bytes.length ? alphabet.charAt(n & 63) : '=');
        }
        return out.toString();
    }

    static CipherSuite pinned(CipherSuite real, byte[]... draws) {
        ArrayDeque<byte[]> queue = new ArrayDeque<>(Arrays.asList(draws));
        return new CipherSuite(count -> queue.removeFirst(), real.getAesGcm(), real.getSha256(), real.getNormalizer());
    }

    public static void main(String[] args) throws Exception {
        System.out.println("sdk " + System.getProperty("java.vm.name") + " " + System.getProperty("java.vm.version") + ", os.arch " + System.getProperty("os.arch"));
        System.out.println("AES/GCM/NoPadding by " + Cipher.getInstance("AES/GCM/NoPadding").getProvider() + ", HmacSHA256 by " + Mac.getInstance("HmacSHA256").getProvider()
            + ", SHA-256 by " + MessageDigest.getInstance("SHA-256").getProvider() + ", SecureRandom " + new SecureRandom().getAlgorithm() + " by " + new SecureRandom().getProvider());
        CipherSuite suite = Primitives_desktopKt.platformCipherSuite();

        // Published vectors
        byte[] plain16 = hex("d9313225f88406e5a55909c5aff5269a86a7a9531534f7da2e4c303d8a318a721c3c0c95956809532fcf0e2449a6b525b16aedf5aa0de657ba637b39");
        byte[] key16 = hex("feffe9928665731c6d6a8f9467308308feffe9928665731c6d6a8f9467308308"), nonce16 = hex("cafebabefacedbaddecaf888"), aad16 = hex("feedfacedeadbeeffeedfacedeadbeefabaddad2");
        byte[] sealed16 = new byte[plain16.length + 16];
        suite.getAesGcm().seal(key16, nonce16, aad16, plain16, 0, plain16.length, sealed16, 0);
        same("AES-256-GCM, test case 16 with associated data", "522dc1f099567d07f47f37a32a84427d643a8cdcbfe5c0c97598a2bd2555d1aa8cb08e48590dbb3da7b08b1056828838c5f61e6393ba7a0abcc9f66276fc6ece0f4e1768cddf8853bb2d551b", hex(sealed16));
        byte[] opened16 = new byte[plain16.length];
        check("GCM opens it", suite.getAesGcm().open(key16, nonce16, aad16, sealed16, 0, sealed16.length, opened16, 0) && Arrays.equals(opened16, plain16));
        sealed16[70] ^= 1;
        check("GCM refuses a changed tag with false, not an exception", !suite.getAesGcm().open(key16, nonce16, aad16, sealed16, 0, sealed16.length, opened16, 0));
        sealed16[70] ^= 1;
        check("GCM refuses other associated data", !suite.getAesGcm().open(key16, nonce16, hex("feedface"), sealed16, 0, sealed16.length, opened16, 0));
        byte[] tag13 = new byte[16];
        suite.getAesGcm().seal(new byte[32], new byte[12], new byte[0], new byte[0], 0, 0, tag13, 0);
        same("GCM test case 13, nothing sealed", "530f8afbc74536b9a963b4f1c4cb738b", hex(tag13));
        check("GCM refuses 16 zeros as the tag of nothing", !suite.getAesGcm().open(new byte[32], new byte[12], new byte[0], new byte[16], 0, 16, new byte[0], 0));
        same("SHA-256 of abc", "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", hex(suite.getSha256().digest("abc".getBytes("UTF-8"))));
        same("HKDF, RFC 5869 A.1", "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
            hex(PrimitivesKt.hkdfSha256(suite.getSha256(), hex("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b"), hex("000102030405060708090a0b0c"), hex("f0f1f2f3f4f5f6f7f8f9"), 42)));
        same("HKDF, RFC 5869 A.3, no salt", "8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d9d201395faa4b61a96c8",
            hex(PrimitivesKt.hkdfSha256(suite.getSha256(), hex("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b"), new byte[0], new byte[0], 42)));
        same("PBKDF2, RFC 7914, 80 000 iterations", "4ddcd8f60b98be21830cee5ef22701f9641a4418d04c0414aeff08876b34ab56a1d425a1225833549adb841b51c9b3176a272bdebba1d078478f62b397f33c8d",
            hex(PrimitivesKt.pbkdf2HmacSha256(suite.getSha256(), "Password".getBytes("UTF-8"), "NaCl".getBytes("UTF-8"), 80000, 64)));
        byte[] salt = "noteelus-salt-16".getBytes("UTF-8");
        same("PBKDF2 of the empty password", "61bd56e11bc59e8b9171c4745207e216fa7908fbb4c7a4608a2b4b1e3ce666e0", hex(PrimitivesKt.pbkdf2HmacSha256(suite.getSha256(), new byte[0], salt, 1000, 32)));
        same("PBKDF2 of a password typed decomposed, with an emoji", "7e3f9e81a2be5a75a5f25df30befe19d1d59aefc17e29bdf64f030b2760cd020",
            hex(PrimitivesKt.pbkdf2HmacSha256(suite.getSha256(), PrimitivesKt.passwordBytes(suite.getNormalizer(), "clé🔑".toCharArray()), salt, 1000, 32)));
        same("NFC of e + accent", "c3a974c3a9", hex(PrimitivesKt.passwordBytes(suite.getNormalizer(), "été".toCharArray())));
        same("PBKDF2 of 200 bytes of password", "1b51f60ccd0d0e472cea7b64e3d2aefe34510ac7b9cb56b4451ee9e9ab5b466d",
            hex(PrimitivesKt.pbkdf2HmacSha256(suite.getSha256(), PrimitivesKt.passwordBytes(suite.getNormalizer(), new String(new char[100]).replace('\0', 'é').toCharArray()), salt, 1000, 32)));

        // The second implementation's vectors
        byte[] keyBytes = new byte[32]; for (int i = 0; i < 32; i++) keyBytes[i] = (byte) (i + 1);
        ContainerKey key = new ContainerKey(C, keyBytes.clone());
        ContainerCipher small = new ContainerCipher(suite, 1000, 1000);
        String keyFile = "{\"noteelus\":\"container-key\",\"v\":1,\"container\":\"0b7c9e2a-5d41-4f3e-9a6b-1c2d3e4f5a6b\",\"kdf\":{\"name\":\"pbkdf2-sha256\",\"iterations\":1000,\"salt\":\"CQkJCQkJCQkJCQkJCQkJCQ==\"},"
            + "\"password\":\"AQMDAwMDAwMDAwMDA5zpaIAnMTJBLU2UCkduys3+a3WAA1Pjzf8VwOCXTBfmJ8jNiSquAt/ATnV471AWXg==\",\"recovery\":\"AQcHBwcHBwcHBwcHB51+Xaj1CgLDQe2TM/Bwn/0ualITUtxOA8HvNTdZ6TWTiy5h5rlGLIMlyvPt290irw==\","
            + "\"changed\":1700000000000,\"mac\":\"TwaZjKa0+ZXnkYkemfxIRm/3EqrnMuZ3XTokQXrUwts=\",\"check\":\"clNxJC1DhKM2mMdCRScko6b5pgXmgBboH7Yq8QBXxAE=\"}";
        char[] composed = "mot de passe à l’été 🔑".toCharArray(), decomposed = "mot de passe à l’été 🔑".toCharArray();
        for (char[] password : new char[][] { composed, decomposed }) {
            KeyFileOpening opening = small.openKeyFile(keyFile, C, password);
            check("the second implementation's key file opens with its password", opening instanceof KeyFileOpening.Opened && ((KeyFileOpening.Opened) opening).getKey().isSameKeyAs(key));
        }
        check("a wrong password is Wrong", small.openKeyFile(keyFile, C, "autre".toCharArray()) == KeyFileOpening.Wrong.INSTANCE);
        check("a damaged key file is Damaged", small.openKeyFile(keyFile.replace("AQMD", "AQMC"), C, composed) == KeyFileOpening.Damaged.INSTANCE);
        String redated = keyFile.substring(0, keyFile.lastIndexOf(",\"check\"")).replace("1700000000000", "1700000000001");
        redated = redated + ",\"check\":\"" + android_b64(MessageDigest.getInstance("SHA-256").digest(redated.getBytes("UTF-8"))) + "\"}";
        check("a key file redated, its sum made again, is Damaged by its mac", small.openKeyFile(redated, C, composed) == KeyFileOpening.Damaged.INSTANCE
            && small.keyFileFacts(redated) instanceof KeyFileFacts.Whole);
        check("the app's own cipher refuses a file at 1 000 iterations", new ContainerCipher(suite, 600000, 600000).openKeyFile(keyFile, C, composed) == KeyFileOpening.Damaged.INSTANCE);
        RecoveryKeyReading reading = RecoveryKey.Companion.read("810MD-4GT4S-8N342-EJ29S-995MQ-RKAEV-9X85A-2MJKW".toCharArray());
        KeyFileOpening byRecovery = small.openKeyFile(keyFile, C, ((RecoveryKeyReading.Read) reading).getKey());
        check("and with its recovery key", byRecovery instanceof KeyFileOpening.Opened && ((KeyFileOpening.Opened) byRecovery).getKey().isSameKeyAs(key));
        byte[] recovery = new byte[20]; for (int i = 0; i < 20; i++) recovery[i] = (byte) (0x40 + i);
        byte[] sevens = new byte[12], nines = new byte[16], threes = new byte[12]; Arrays.fill(sevens, (byte) 7); Arrays.fill(nines, (byte) 9); Arrays.fill(threes, (byte) 3);
        NewContainerKey made = new ContainerCipher(pinned(suite, keyBytes.clone(), recovery, sevens, nines, threes), 1000, 1000).newKey(C, decomposed, 1700000000000L);
        same("the key file written here is the second implementation's", keyFile, made.getKeyFile());
        same("the recovery key shown", "810MD-4GT4S-8N342-EJ29S-995MQ-RKAEV-9X85A-2MJKW", new String(made.getRecoveryKey().formatted()));

        String head = "01cafebabefacedbaddecaf8881ffb0f6685b16c86beb2cab834ed6ec21508a76b2c02a5cab4071cafd25f2e1e4f24e02695afb830705d71d91f";
        PieceOpening openedHead = small.open(key, PieceKind.NoteHead, N, hex(head));
        check("its note head opens", openedHead instanceof PieceOpening.Opened && new String(((PieceOpening.Opened) openedHead).getBytes(), "UTF-8").equals("{\"title\":\"Été comme hiver\"}"));
        check("and is refused as a body", small.open(key, PieceKind.NoteBody, N, hex(head)) == PieceOpening.Damaged.INSTANCE);
        same("a head sealed here with its nonce", head, hex(new ContainerCipher(pinned(suite, hex("cafebabefacedbaddecaf888")), 1000, 1000).seal(key, PieceKind.NoteHead, N, "{\"title\":\"Été comme hiver\"}".getBytes("UTF-8"))));
        PieceOpening emptyBody = small.open(key, PieceKind.NoteBody, N, hex("01000102030405060708090a0bd50d18618867d6d49564b1ed368c4a1a"));
        check("its empty body opens", emptyBody instanceof PieceOpening.Opened && ((PieceOpening.Opened) emptyBody).getBytes().length == 0);

        byte[] fileSalt = new byte[16], prefix = new byte[7]; for (int i = 0; i < 16; i++) fileSalt[i] = (byte) i; for (int i = 0; i < 7; i++) prefix[i] = (byte) (0xA0 + i);
        byte[] plain = new byte[2 * 65536 + 100]; for (int i = 0; i < plain.length; i++) plain[i] = (byte) (i * 31 + 7);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new ContainerCipher(pinned(suite, fileSalt, prefix), 1000, 1000).sealFile(key, N, new ByteArrayInputStream(plain)::read, out::write);
        byte[] sealedFile = out.toByteArray();
        same("a file of three chunks sealed here, its SHA-256", "e6661dab6189887da4bf2c012c31fd890106e24a6fcddcb9faa7211859c079c2", hex(MessageDigest.getInstance("SHA-256").digest(sealedFile)));
        PieceOpening openedFile = small.openFileInMemory(key, N, new ByteArrayInputStream(sealedFile)::read);
        check("it opens", openedFile instanceof PieceOpening.Opened && Arrays.equals(((PieceOpening.Opened) openedFile).getBytes(), plain));
        check("cut at a chunk's end it is refused", small.openFileInMemory(key, N, new ByteArrayInputStream(Arrays.copyOf(sealedFile, 28 + 65552))::read) == PieceOpening.Damaged.INSTANCE);
        out.reset();
        new ContainerCipher(pinned(suite, fileSalt, prefix), 1000, 1000).sealFile(key, N, new ByteArrayInputStream(new byte[0])::read, out::write);
        same("an empty file sealed here", "4e45463101000102030405060708090a0b0c0d0e0fa0a1a2a3a4a5a660679392fd165ea303f80c97897c1d72", hex(out.toByteArray()));

        // The system's random source, and the real count
        byte[] a = suite.getRandom().nextBytes(32), b = suite.getRandom().nextBytes(32);
        check("two draws of the random source differ", !Arrays.equals(a, b) && !Arrays.equals(a, new byte[32]));
        ContainerCipher real = ((CipherAvailability.Available) ContainerCipher.Companion.onThisSystem()).getCipher();
        char[] password = "un mot de passe ordinaire".toCharArray();
        NewContainerKey mine = real.newKey(C, password, 0L);
        for (int round = 0; round < 3; round++) {
            long start = System.nanoTime();
            KeyFileOpening opening = real.openKeyFile(mine.getKeyFile(), C, password);
            long millis = (System.nanoTime() - start) / 1000000;
            check("an unlock at 600 000 iterations: " + millis + " ms", opening instanceof KeyFileOpening.Opened && ((KeyFileOpening.Opened) opening).getKey().isSameKeyAs(mine.getKey()));
        }
        // The platform's own PBKDF2 (Android 8 and later), for its time and its bytes
        try {
            javax.crypto.SecretKeyFactory factory = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] s16 = "noteelus-salt-16".getBytes("UTF-8");
            char[] accents = "mot de passe \u00e0 l\u2019\u00e9t\u00e9 \uD83D\uDD11".toCharArray();
            for (int round = 0; round < 2; round++) {
                long start = System.nanoTime();
                byte[] theirs = factory.generateSecret(new javax.crypto.spec.PBEKeySpec(accents, s16, 600000, 256)).getEncoded();
                long theirMillis = (System.nanoTime() - start) / 1000000;
                start = System.nanoTime();
                byte[] ours = PrimitivesKt.pbkdf2HmacSha256(suite.getSha256(), PrimitivesKt.passwordBytes(suite.getNormalizer(), accents), s16, 600000, 32);
                long ourMillis = (System.nanoTime() - start) / 1000000;
                check("the platform's PBKDF2WithHmacSHA256 (" + factory.getProvider() + ") gives the same bytes: " + theirMillis + " ms, the cipher's loop " + ourMillis + " ms", Arrays.equals(theirs, ours));
            }
        } catch (java.security.NoSuchAlgorithmException none) {
            System.out.println("      no PBKDF2WithHmacSHA256 on this system (before Android 8)");
        }
        System.out.println(failures == 0 ? "ALL PASSED" : failures + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }
}
