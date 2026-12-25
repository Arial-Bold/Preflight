package preflight;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The track's file system (ISO 9660): its files with where they start and how long they are. */
final class Iso {
    record Entry(int lba, int size, String path) { }

    final List<Entry> files = new ArrayList<>();
    /** What the disc says about itself: its product number, version and date. */
    final String product, version, date;
    private final Track track;

    Iso(Track t) throws IOException, Job.Problem {
        track = t;
        byte[] boot = t.read(0, Track.SECTOR), pvd = t.read(16, Track.SECTOR);
        if (!text(pvd, 1, 5).equals("CD001"))
            throw new Job.Problem("There is no file system on this data track.",
                "Use the disc's third track (track03.bin), or the .gdi file or the archive it came in.");
        product = text(boot, 0x40, 10).trim();
        version = text(boot, 0x4A, 6).trim();
        date = text(boot, 0x50, 8).trim();
        walk(le32(pvd, 156 + 2), le32(pvd, 156 + 10), "", 0);
        files.sort(Comparator.comparingInt(Entry::lba).thenComparingInt(Entry::size).thenComparing(Entry::path));
    }

    private void walk(int lba, int length, String path, int depth) throws IOException {
        if (depth > 16 || length < 0 || length > 1 << 24) throw new IOException("damaged folder on the disc: " + path);
        byte[] d = track.read(lba - Track.BASE, length);
        for (int o = 0; o < d.length; ) {
            int n = d[o] & 255;
            if (n == 0) { o = (o / Track.SECTOR + 1) * Track.SECTOR; continue; }
            int ext = le32(d, o + 2), size = le32(d, o + 10), flags = d[o + 25], nl = d[o + 32] & 255;
            if (!(nl == 1 && d[o + 33] <= 1)) {
                String name = text(d, o + 33, nl);
                if (name.indexOf(';') >= 0) name = name.substring(0, name.indexOf(';'));
                if (name.contains("/") || name.contains("\\") || name.equals("..") || name.isEmpty())
                    throw new IOException("a name on the disc cannot be used: " + name);
                if ((flags & 2) != 0) walk(ext, size, path + "/" + name, depth + 1);
                else files.add(new Entry(ext, size, path + "/" + name));
            }
            o += n;
        }
    }

    Entry find(String path) {
        for (Entry e : files) if (e.path().equalsIgnoreCase(path)) return e;
        return null;
    }

    static int le32(byte[] b, int o) { return b[o] & 255 | (b[o + 1] & 255) << 8 | (b[o + 2] & 255) << 16 | b[o + 3] << 24; }
    private static String text(byte[] b, int o, int n) { return new String(b, o, n, StandardCharsets.US_ASCII); }
}
