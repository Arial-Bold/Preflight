package preflight;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Map;
import java.util.Random;

/** java -jar preflight.jar --selftest: what the build checks before it packs the app. It needs neither the game nor a screen. */
final class Selftest {
    static int run() {
        try {
            byte[] some = new byte[300_000];
            new Random(1).nextBytes(some);

            Map<String, byte[]> back = Vault.open(new ByteArrayInputStream(Vault.seal(some, Map.of("a/b.c", some))), some);
            check(Arrays.equals(back.get("a/b.c"), some), "the lock");

            File z = File.createTempFile("preflight", ".7z"), t = File.createTempFile("preflight", ".bin");
            try {
                try (SevenZOutputFile o = new SevenZOutputFile(z)) {
                    SevenZArchiveEntry e = new SevenZArchiveEntry();
                    e.setName("disc/track03.bin");
                    e.setSize(some.length);
                    o.putArchiveEntry(e);
                    o.write(some);
                    o.closeArchiveEntry();
                }
                Input.track(z, t, Job.QUIET);
                check(Arrays.equals(Files.readAllBytes(t.toPath()), some), ".7z archives");
            } finally {
                Files.deleteIfExists(z.toPath());
                Files.deleteIfExists(t.toPath());
            }

            for (String r : new String[] {"source.pf", "icon-16.png", "icon-256.png", "fonts/B612-Regular.ttf", "fonts/B612Mono-Regular.ttf"})
                try (InputStream in = Selftest.class.getResourceAsStream(r)) { check(in != null && in.read() >= 0, r); }
            check(Look.TEXT.getFamily().startsWith("B612") && Look.MONO.getFamily().startsWith("B612"), "the fonts");
            System.out.println("All right.");
            return 0;
        } catch (Exception | Error e) {
            System.err.println("Not all right: " + e);
            return 1;
        }
    }

    private static void check(boolean ok, String what) throws IOException {
        System.out.println((ok ? "  ok   " : "  BAD  ") + what);
        if (!ok) throw new IOException(what);
    }
}
