package preflight;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** What the person gives: the archive the game came in, a .gdi, its folder or the data track itself. */
final class Input {
    private static final Pattern TRACK3 = Pattern.compile("track0*3\\.(bin|iso|raw)", Pattern.CASE_INSENSITIVE);
    private static final String GIVE =
        "Give Preflight the .7z the game came in, its .gdi file, or the folder with track03.bin in it.";

    /** What kind of thing it is, for the checklist. */
    static String kind(File f) {
        String n = f.getName().toLowerCase(Locale.ROOT);
        return f.isDirectory() ? "Folder" : n.endsWith(".7z") ? "7z archive" : n.endsWith(".zip") ? "Zip archive"
            : n.endsWith(".gdi") ? "GDI" : "Data track";
    }

    static void validate(File f) throws Job.Problem {
        if (!f.exists()) throw new Job.Problem("There is nothing at " + f.getPath() + ".", GIVE);
        String n = f.getName().toLowerCase(Locale.ROOT);
        if (n.endsWith(".cdi"))
            throw new Job.Problem("A .cdi is a rebuilt disc, not the original one.", "Preflight needs the GDI dump: " + GIVE);
        if (n.endsWith(".rar"))
            throw new Job.Problem("Preflight can't open .rar archives.", "Unpack it first, then give Preflight the .gdi file.");
        if (f.isFile() && !n.matches(".*\\.(7z|zip|gdi|bin|iso|raw)$"))
            throw new Job.Problem(f.getName() + " is not a disc dump.", GIVE);
    }

    /** The data track as a file: the one given, or unpacked to `tmp`. */
    static File track(File in, File tmp, Job job) throws IOException, Job.Problem {
        String n = in.getName().toLowerCase(Locale.ROOT);
        if (in.isDirectory()) return inFolder(in);
        if (n.endsWith(".gdi")) return fromGdi(in);
        if (n.endsWith(".7z")) return from7z(in, tmp, job);
        if (n.endsWith(".zip")) return fromZip(in, tmp, job);
        return in;
    }

    private static File inFolder(File dir) throws Job.Problem {
        File[] l = dir.listFiles();
        if (l != null) {
            for (File f : l) if (f.isFile() && TRACK3.matcher(f.getName()).matches()) return f;
            for (File f : l) if (f.isDirectory()) {              // one level down: archives often unpack into a folder of their own
                File[] m = f.listFiles();
                if (m != null) for (File g : m) if (g.isFile() && TRACK3.matcher(g.getName()).matches()) return g;
            }
        }
        throw new Job.Problem("There is no track03.bin in " + dir.getName() + ".", GIVE);
    }

    private static File fromGdi(File gdi) throws IOException, Job.Problem {
        for (String line : new String(Files.readAllBytes(gdi.toPath()), StandardCharsets.ISO_8859_1).split("\\R")) {
            java.util.regex.Matcher m = Pattern.compile("\\s*\\d+\\s+(\\d+)\\s+4\\s+(\\d+)\\s+(\"[^\"]+\"|\\S+).*").matcher(line);
            if (!m.matches() || Integer.parseInt(m.group(1)) != Track.BASE) continue;
            String name = m.group(3).replace("\"", "");
            File t = new File(gdi.getAbsoluteFile().getParentFile(), new File(name).getName());
            if (t.isFile()) return t;
            throw new Job.Problem("The .gdi names " + name + ", but it isn't next to it.",
                "Keep the .gdi and its tracks together in one folder.");
        }
        throw new Job.Problem("This .gdi has no data track at sector 45000.", GIVE);
    }

    private static File from7z(File in, File tmp, Job job) throws IOException, Job.Problem {
        try (SevenZFile z = SevenZFile.builder().setFile(in).get()) {
            SevenZArchiveEntry best = null;
            for (SevenZArchiveEntry e : z.getEntries())
                if (!e.isDirectory() && e.getName() != null && (best == null || better(e.getName(), e.getSize(), best.getName(), best.getSize()))) best = e;
            if (best == null || !usable(best.getName())) throw nothing(in);
            try (InputStream s = z.getInputStream(best)) { copy(s, best.getSize(), tmp, job); }
        } catch (org.apache.commons.compress.PasswordRequiredException e) {
            throw new Job.Problem("This archive has a password.", "Unpack it first, then give Preflight the .gdi file.", e);
        } catch (org.apache.commons.compress.MemoryLimitException | OutOfMemoryError e) {
            throw new Job.Problem("This archive needs more memory than Preflight has.", "Unpack it first, then give Preflight the .gdi file.", e);
        } catch (IOException e) {
            throw damaged(in, tmp, e);
        }
        return tmp;
    }

    private static File fromZip(File in, File tmp, Job job) throws IOException, Job.Problem {
        try (ZipFile z = new ZipFile(in)) {
            ZipEntry best = null;
            for (Enumeration<? extends ZipEntry> l = z.entries(); l.hasMoreElements(); ) {
                ZipEntry e = l.nextElement();
                if (!e.isDirectory() && (best == null || better(e.getName(), e.getSize(), best.getName(), best.getSize()))) best = e;
            }
            if (best == null || !usable(best.getName())) throw nothing(in);
            try (InputStream s = z.getInputStream(best)) { copy(s, best.getSize(), tmp, job); }
        } catch (IOException e) {
            throw damaged(in, tmp, e);
        }
        return tmp;
    }

    /** reading the archive failed: say so, unless it was the disk that is full or the run was stopped */
    private static Job.Problem damaged(File in, File tmp, IOException e) throws IOException {
        if (e instanceof java.io.InterruptedIOException || tmp.getAbsoluteFile().getParentFile().getUsableSpace() < 32L << 20) throw e;
        return new Job.Problem(in.getName() + " can't be unpacked. It may be damaged or cut short.",
            "Download it again, or unpack it yourself and give Preflight the .gdi file.", e);
    }

    private static Job.Problem nothing(File in) {
        return new Job.Problem("There is no disc track in " + in.getName() + ".", GIVE);
    }

    private static String base(String n) { return n.substring(Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\')) + 1); }
    private static boolean usable(String n) { return base(n).toLowerCase(Locale.ROOT).matches(".*\\.(bin|iso|raw)"); }

    /** track03 before anything else, then the largest track */
    private static boolean better(String a, long an, String b, long bn) {
        boolean at = TRACK3.matcher(base(a)).matches(), bt = TRACK3.matcher(base(b)).matches();
        if (at != bt) return at;
        if (usable(a) != usable(b)) return usable(a);
        return an > bn;
    }

    private static void copy(InputStream in, long size, File out, Job job) throws IOException {
        byte[] b = new byte[1 << 20];
        long at = 0;
        Path p = out.toPath();
        try (OutputStream o = Files.newOutputStream(p)) {
            for (int n; (n = in.read(b)) > 0; ) {
                o.write(b, 0, n);
                at += n;
                job.progress(Job.Step.TRACK, at, size);
                Job.check(job);
            }
        }
    }
}
