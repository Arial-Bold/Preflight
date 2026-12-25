package preflight;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * data/program/prog_image.c: the program file as the memory the game starts with, word by word, with every run of it
 * marked as code or data (prog_regions.txt has the list).
 */
final class ProgramImage {
    static final int LOAD = 0x0C010000;
    private record Run(int at, int end, String what, String name) { }

    static void write(byte[] d, byte[] regions, Path out) throws IOException {
        Map<Integer, List<Run>> starts = new HashMap<>();
        for (String l : new String(regions, StandardCharsets.US_ASCII).split("\n")) {
            if (l.isEmpty() || l.charAt(0) == '#') continue;
            String[] p = l.split(" ");
            int a = Integer.parseInt(p[0], 16) - LOAD, b = Integer.parseInt(p[1], 16) + 1 - LOAD;
            starts.computeIfAbsent(a & ~3, k -> new ArrayList<>()).add(new Run(a, b, p[2], p.length > 3 ? " " + p[3] : ""));
        }
        int words = d.length / 4;
        try (Writer w = Files.newBufferedWriter(out, StandardCharsets.US_ASCII)) {
            w.write(String.format("""
                // The program's memory image, 0C010000-%08X (%d bytes), written by Preflight from 1ST_READ.BIN.
                // It is copied to the game's memory at 0C010000 (host/runtime.c). The game runs the C in game/, so the runs of code below
                // are only what that memory held; its numbers, tables and texts are the runs of data in between.
                // Words are in the Dreamcast's order (little-endian). prog_regions.txt lists the runs.
                #include <stdint.h>
                const uint32_t prog_image_size = %du;
                const uint32_t prog_image[%d] = {
                """, LOAD + d.length - 1, d.length, d.length, words));
            int[] line = new int[8];
            int n = 0, at = 0;
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < words; i++) {
                int o = i * 4;
                List<Run> here = starts.get(o);
                if (here != null) {
                    if (n > 0) { row(w, s, line, n, at); n = 0; }
                    for (Run r : here)
                        w.write(String.format("// %08X-%08X %s, %d bytes%s\n", LOAD + r.at, LOAD + r.end - 1, r.what, r.end - r.at, r.name));
                }
                if (n == 0) at = o;
                line[n++] = Iso.le32(d, o);
                if (n == 8 || starts.containsKey(o + 4)) { row(w, s, line, n, at); n = 0; }
            }
            if (n > 0) row(w, s, line, n, at);
            w.write("};\n");
        }
    }

    private static final char[] HEX = "0123456789ABCDEF".toCharArray();
    private static void hex(StringBuilder s, int v) { for (int k = 28; k >= 0; k -= 4) s.append(HEX[v >>> k & 15]); }

    private static void row(Writer w, StringBuilder s, int[] line, int n, int at) throws IOException {
        s.setLength(0);
        s.append("/*");
        hex(s, LOAD + at);
        s.append("*/ ");
        for (int i = 0; i < n; i++) { s.append(i > 0 ? ", 0x" : "0x"); hex(s, line[i]); s.append('u'); }
        s.append(",  /* ");
        for (int i = 0; i < n; i++) for (int k = 0; k < 32; k += 8) {
            int c = line[i] >>> k & 255;
            s.append(c >= 32 && c < 127 && c != '*' && c != '/' && c != '\\' ? (char) c : '.');
        }
        s.append(" */\n");
        w.append(s);
    }
}
