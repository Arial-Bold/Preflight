package preflight;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * java -jar preflight.jar --seal GAME SOURCE_FOLDER source.pf
 * Packs and locks a changed source tree again, for whoever looks after this repository. SOURCE_FOLDER is a folder Preflight made;
 * its data/ (which holds the game's own data) stays out, but for the two lists Preflight needs to write it.
 */
final class Seal {
    static int run(List<String> a) {
        if (a.size() != 3) { System.err.println("preflight --seal GAME SOURCE_FOLDER source.pf"); return 2; }
        Path tmp = null;
        try {
            tmp = Files.createTempFile("preflight", ".tmp");
            byte[] program;
            try (Track t = new Track(Input.track(new File(a.get(0)), tmp.toFile(), Job.QUIET))) { program = Runner.program(t, new Iso(t)); }
            Path root = Path.of(a.get(1));
            Map<String, byte[]> files = new LinkedHashMap<>();
            List<Path> all;
            try (Stream<Path> s = Files.walk(root)) { all = s.filter(Files::isRegularFile).sorted().toList(); }
            for (Path p : all) {
                String n = root.relativize(p).toString().replace('\\', '/');
                if (n.startsWith("data/") || n.startsWith("build/") || n.startsWith(".")) continue;
                files.put(n, Files.readAllBytes(p));
            }
            files.put("!prog_regions.txt", Files.readAllBytes(root.resolve("data/program/prog_regions.txt")));
            files.put("!disc.sha256", sums(root));
            byte[] out = Vault.seal(program, files);
            Files.write(Path.of(a.get(2)), out);
            System.out.printf("%,d files, %,d bytes%n", files.size() - 2, out.length);
            return 0;
        } catch (Job.Problem e) {
            System.err.println(e.getMessage() + "\n" + e.todo);
        } catch (IOException | GeneralSecurityException e) {
            System.err.println("Stopped: " + e);
        } finally {
            if (tmp != null) try { Files.deleteIfExists(tmp); } catch (IOException e) { /* only a temporary file */ }
        }
        return 1;
    }

    /** "sha256  /PATH" for every file of the disc, by data/disc/layout.txt */
    private static byte[] sums(Path root) throws IOException {
        StringBuilder b = new StringBuilder();
        for (String l : Files.readAllLines(root.resolve("data/disc/layout.txt"), StandardCharsets.US_ASCII)) {
            String[] w = l.split(" ", 3);
            if (w.length < 3 || l.startsWith("#")) continue;
            b.append(Runner.hex(Runner.sha().digest(Files.readAllBytes(root.resolve("data/disc/files" + w[2]))))).append("  ").append(w[2]).append('\n');
        }
        return b.toString().getBytes(StandardCharsets.UTF_8);
    }
}
