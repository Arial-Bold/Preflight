package preflight;

import org.tukaani.xz.LZMA2Options;
import org.tukaani.xz.XZInputStream;
import org.tukaani.xz.XZOutputStream;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The C source as this app carries it: packed, then locked with a key made from the whole of the game's program file.
 * Without that file (all 2,571,400 bytes of it, not just its name or a checksum) nothing in here can be read.
 *
 * Layout: "PFLT", 1, 16 bytes of salt, 12 bytes of nonce, then AES-256-GCM over an .xz of the files.
 */
final class Vault {
    private static final byte[] MAGIC = {'P', 'F', 'L', 'T', 1};

    private static SecretKeySpec key(byte[] program, byte[] salt) throws GeneralSecurityException {
        Mac m = Mac.getInstance("HmacSHA256");
        byte[] k = Arrays.copyOf("Preflight source\0".getBytes(StandardCharsets.US_ASCII), 17 + salt.length);
        System.arraycopy(salt, 0, k, 17, salt.length);
        m.init(new SecretKeySpec(k, "HmacSHA256"));
        return new SecretKeySpec(m.doFinal(program), "AES");
    }

    /** The files this copy of the app carries. */
    static Map<String, byte[]> open(byte[] program) throws IOException, Job.Problem {
        try (InputStream in = Vault.class.getResourceAsStream("source.pf")) {
            if (in == null) throw new IOException("this copy of Preflight was built without its source");
            return open(in, program);
        }
    }

    static Map<String, byte[]> open(InputStream in, byte[] program) throws IOException, Job.Problem {
        byte[] all = in.readAllBytes();
        try {
            if (all.length < 33 || !Arrays.equals(Arrays.copyOf(all, 5), MAGIC)) throw new IOException("the packed source is damaged");
            byte[] salt = Arrays.copyOfRange(all, 5, 21), nonce = Arrays.copyOfRange(all, 21, 33);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(program, salt), new GCMParameterSpec(128, nonce));
            c.updateAAD(MAGIC);
            return unpack(c.doFinal(all, 33, all.length - 33));
        } catch (AEADBadTagException e) {
            throw new Job.Problem("The source would not open with this program file.",
                "Your copy of the game may be damaged. Try another copy of the same dump.", e);
        } catch (GeneralSecurityException e) {
            throw new IOException(e);
        }
    }

    static byte[] seal(byte[] program, Map<String, byte[]> files) throws IOException, GeneralSecurityException {
        byte[] salt = new byte[16], nonce = new byte[12];
        SecureRandom r = new SecureRandom();
        r.nextBytes(salt);
        r.nextBytes(nonce);
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        LZMA2Options o = new LZMA2Options(9);
        o.setDictSize(64 << 20);
        try (DataOutputStream d = new DataOutputStream(new XZOutputStream(packed, o))) {
            for (Map.Entry<String, byte[]> e : files.entrySet()) {
                d.writeUTF(e.getKey());
                d.writeInt(e.getValue().length);
                d.write(e.getValue());
            }
            d.writeUTF("");
        }
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key(program, salt), new GCMParameterSpec(128, nonce));
        c.updateAAD(MAGIC);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(MAGIC);
        out.write(salt);
        out.write(nonce);
        out.write(c.doFinal(packed.toByteArray()));
        return out.toByteArray();
    }

    private static Map<String, byte[]> unpack(byte[] b) throws IOException {
        Map<String, byte[]> m = new LinkedHashMap<>();
        try (DataInputStream d = new DataInputStream(new XZInputStream(new ByteArrayInputStream(b)))) {
            for (String n; !(n = d.readUTF()).isEmpty(); ) m.put(n, d.readNBytes(d.readInt()));
        }
        return m;
    }
}
