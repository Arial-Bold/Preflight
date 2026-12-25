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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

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
        if (in.isDirectory()) return inFolder(in, tmp, job);
        if (n.endsWith(".gdi")) return fromGdi(in);
        if (!archive(n)) return in;
        if (!unpack(in, in.getName(), tmp, job, 1)) throw nothing(in);
        return tmp;
    }

    private static File inFolder(File dir, File tmp, Job job) throws IOException, Job.Problem {
        List<File> places = new ArrayList<>(List.of(dir)), archives = new ArrayList<>();
        for (File f : list(dir)) if (f.isDirectory()) places.add(f);        // one level down: archives often unpack into a folder of their own
        for (File d : places) for (File f : list(d)) {
            if (f.isFile() && TRACK3.matcher(f.getName()).matches()) return f;
            if (f.isFile() && archive(f.getName())) archives.add(f);
        }
        archives.sort(Comparator.comparingLong(File::length).reversed());
        for (File f : archives) if (unpack(f, f.getName(), tmp, job, 1)) return tmp;
        throw new Job.Problem("There is no track03.bin in " + dir.getName() + ".", GIVE);
    }

    private static File[] list(File dir) {
        File[] l = dir.listFiles();
        return l == null ? new File[0] : l;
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

    /** One file in an archive, whatever kind of archive that is. */
    private record Item(String name, long size, Source source) {
        boolean track3() { return TRACK3.matcher(base(name)).matches(); }
    }
    private interface Source { InputStream open() throws IOException; }

    /**
     * Unpacks the data track from an archive to `tmp`: track03 if there is one, else what is in an archive inside this one (the game is
     * also shared as a .zip in a .7z), else the largest track. False if there is none of these.
     */
    private static boolean unpack(File in, String name, File tmp, Job job, int depth) throws IOException, Job.Problem {
        try {
            if (in.getName().toLowerCase(Locale.ROOT).endsWith(".7z")) try (SevenZFile z = SevenZFile.builder().setFile(in).get()) {
                List<Item> l = new ArrayList<>();
                for (SevenZArchiveEntry e : z.getEntries())
                    if (!e.isDirectory() && e.hasStream() && e.getName() != null) l.add(new Item(e.getName(), e.getSize(), () -> z.getInputStream(e)));
                return unpack(l, tmp, job, depth);
            }
            try (ZipFile z = new ZipFile(in, StandardCharsets.ISO_8859_1)) {
                List<Item> l = new ArrayList<>();
                for (Enumeration<? extends ZipEntry> i = z.entries(); i.hasMoreElements(); ) {
                    ZipEntry e = i.nextElement();
                    if (!e.isDirectory()) l.add(new Item(e.getName(), e.getSize(), () -> z.getInputStream(e)));
                }
                return unpack(l, tmp, job, depth);
            }
        } catch (org.apache.commons.compress.PasswordRequiredException e) {
            throw new Job.Problem("This archive has a password.", "Unpack it first, then give Preflight the .gdi file.", e);
        } catch (org.apache.commons.compress.MemoryLimitException | OutOfMemoryError e) {
            throw new Job.Problem("This archive needs more memory than Preflight has.", "Unpack it first, then give Preflight the .gdi file.", e);
        } catch (IOException e) {
            String m = String.valueOf(e.getMessage());
            if (m.startsWith("Unsupported compression method") || m.contains("not yet supported") || m.contains("compression method"))
                throw new Job.Problem("This archive is packed in a way that Preflight can't read.", "Unpack it first, then give Preflight the .gdi file.", e);
            throw damaged(name, tmp, e);
        }
    }

    private static boolean unpack(List<Item> l, File tmp, Job job, int depth) throws IOException, Job.Problem {
        l.sort(Comparator.comparingLong(Item::size).reversed());
        for (Item i : l) if (i.track3()) {
            try (InputStream s = i.source.open()) { copy(s, i.size, tmp, job); }
            return true;
        }
        if (depth < 4) for (Item i : l) if (archive(i.name) && inner(i, tmp, job, depth)) return true;
        for (Item i : l) if (usable(i.name)) {
            try (InputStream s = i.source.open()) { copy(s, i.size, tmp, job); }
            return true;
        }
        return false;
    }

    /** the same from an archive inside an archive */
    private static boolean inner(Item a, File tmp, Job job, int depth) throws IOException, Job.Problem {
        boolean zip = a.name.toLowerCase(Locale.ROOT).endsWith(".zip");
        if (zip) try (InputStream raw = a.source.open(); Counter c = new Counter(raw); ZipInputStream z = new ZipInputStream(c, StandardCharsets.ISO_8859_1)) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {        // straight from one into the other, so that it takes no room on the drive
                Job.check(job);
                if (e.isDirectory() || !TRACK3.matcher(base(e.getName())).matches()) continue;
                copy(z, -1, tmp, new Part(job, c, a.size));
                return true;
            }
        } catch (ZipException | IllegalArgumentException e) { /* some kinds of .zip can only be read as a file */ }
        Path parent = tmp.getAbsoluteFile().toPath().getParent(), p = Files.createTempFile(parent, ".preflight-", zip ? ".zip" : ".7z");
        try {
            Runner.room(parent, (a.size >> 20) + (a.size > 64 << 20 ? 1300 : 0));       // (a small one can't have the track in it)
            try (InputStream s = a.source.open()) { copy(s, a.size, p.toFile(), job); }
            return unpack(p.toFile(), base(a.name), tmp, job, depth + 1);
        } finally { Files.deleteIfExists(p); }
    }

    /** counts what is read from the inner archive: its files don't always say how long they are */
    private static final class Counter extends java.io.FilterInputStream {
        long at;
        Counter(InputStream in) { super(in); }
        @Override public int read() throws IOException { int c = in.read(); if (c >= 0) at++; return c; }
        @Override public int read(byte[] b, int o, int n) throws IOException { int k = in.read(b, o, n); if (k > 0) at += k; return k; }
    }
    private record Part(Job job, Counter c, long size) implements Job {
        @Override public void start(Step s) { }
        @Override public void progress(Step s, long done, long total) { job.progress(s, c.at, size); }
        @Override public void done(Step s, String a) { }
        @Override public void skipped(Step s, String a) { }
        @Override public boolean cancelled() { return job.cancelled(); }
    }

    /** reading the archive failed: say so, unless it was the disk that is full or the run was stopped */
    private static Job.Problem damaged(String name, File tmp, IOException e) throws IOException {
        if (e instanceof java.io.InterruptedIOException || tmp.getAbsoluteFile().getParentFile().getUsableSpace() < 32L << 20) throw e;
        return new Job.Problem(name + " can't be unpacked. It may be damaged or cut short.",
            "Download it again, or unpack it yourself and give Preflight the .gdi file.", e);
    }

    private static Job.Problem nothing(File in) {
        return new Job.Problem("There is no disc track in " + in.getName() + ".", GIVE);
    }

    private static String base(String n) { return n.substring(Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\')) + 1); }
    private static boolean archive(String n) { return n.toLowerCase(Locale.ROOT).matches(".*\\.(7z|zip)"); }
    /** whether it has to be unpacked first, which takes time and room */
    static boolean packed(File f) {
        if (!f.isDirectory()) return archive(f.getName());
        for (File x : list(f)) {
            if (TRACK3.matcher(x.getName()).matches()) return false;
            for (File y : list(x)) if (TRACK3.matcher(y.getName()).matches()) return false;
        }
        return true;
    }
    private static boolean usable(String n) { return base(n).toLowerCase(Locale.ROOT).matches(".*\\.(bin|iso|raw)"); }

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
