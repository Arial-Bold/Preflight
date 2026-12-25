package preflight;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/** The whole run, from the file the person gives to the folder they get. */
final class Runner {
    /** The build this source was made from: V1.006 of 11 September 2001, by the SHA-256 of its 1ST_READ.BIN. */
    static final String PROGRAM_SHA256 = "b61d9a8e492ca37f02cab6b946941f28f6bc9227ed6fa816e34391795ca0fb09";
    static final int PROGRAM_SIZE = 2571400;
    static final String FOLDER = "Propeller Arena source";

    record Result(Path folder, int sourceFiles, int discFiles, List<String> differing) { }

    private final Job job;
    Runner(Job job) { this.job = job; }

    Result run(File in, File saveTo, boolean withDisc) throws IOException, Job.Problem {
        job.start(Job.Step.FILE);
        Input.validate(in);
        Path parent = saveTo.toPath();
        try { Files.createDirectories(parent); } catch (IOException e) {
            throw new Job.Problem("Nothing can be saved in " + saveTo.getPath() + ".", "Choose another folder to save to.", e);
        }
        if (!Files.isWritable(parent)) throw new Job.Problem("Nothing can be saved in " + saveTo.getPath() + ".", "Choose another folder to save to.");
        job.done(Job.Step.FILE, Input.kind(in));

        Path tmp = Files.createTempFile(parent, ".preflight-", ".tmp"), work = null;
        try {
            job.start(Job.Step.TRACK);
            boolean packed = in.isFile() && in.getName().toLowerCase(java.util.Locale.ROOT).matches(".*\\.(7z|zip)");
            room(parent, (packed ? 1300L : 0) + (withDisc ? 450 : 40));
            File trackFile = Input.track(in, tmp.toFile(), job);
            try (Track track = new Track(trackFile)) {
                job.done(Job.Step.TRACK, String.format("%,d sectors", track.sectors));

                job.start(Job.Step.PROGRAM);
                Iso iso = new Iso(track);
                byte[] program = program(track, iso);
                job.done(Job.Step.PROGRAM, iso.version + " confirmed");

                job.start(Job.Step.SOURCE);
                Map<String, byte[]> source = Vault.open(program);
                byte[] regions = source.remove("!prog_regions.txt"), sums = source.remove("!disc.sha256");
                work = Files.createDirectory(parent.resolve(".preflight-" + Long.toHexString(System.nanoTime())));
                int n = 0;
                for (Map.Entry<String, byte[]> e : source.entrySet()) {
                    Job.check(job);
                    write(work, e.getKey(), e.getValue());
                    job.progress(Job.Step.SOURCE, ++n, source.size());
                }
                job.done(Job.Step.SOURCE, String.format("%,d files", source.size()));

                job.start(Job.Step.IMAGE);
                Path data = Files.createDirectories(work.resolve("data/program"));
                Files.write(data.resolve("prog_regions.txt"), regions);
                ProgramImage.write(program, regions, data.resolve("prog_image.c"));
                job.done(Job.Step.IMAGE, "written");
                Job.check(job);

                List<String> differing = new ArrayList<>();
                int discFiles = 0;
                if (withDisc) {
                    job.start(Job.Step.DISC);
                    Map<String, String> known = new HashMap<>();
                    for (String l : new String(sums, StandardCharsets.UTF_8).split("\n")) if (l.length() > 66) known.put(l.substring(66), l.substring(0, 64));
                    discFiles = disc(track, iso, Files.createDirectories(work.resolve("data/disc")), known, differing);
                    job.done(Job.Step.DISC, String.format("%,d files", discFiles));
                } else job.skipped(Job.Step.DISC, "left out");

                job.start(Job.Step.CHECK);
                n = 0;
                for (Map.Entry<String, byte[]> e : source.entrySet()) {       // what is on the drive now against what was to be written
                    Job.check(job);
                    if (!Arrays.equals(Files.readAllBytes(work.resolve(e.getKey())), e.getValue()))
                        throw new IOException(e.getKey() + " was not saved correctly");
                    job.progress(Job.Step.CHECK, ++n, source.size());
                }
                Path out = free(parent);
                Files.move(work, out);
                work = null;
                job.done(Job.Step.CHECK, differing.isEmpty() ? "all match" : differing.size() + " differ");
                return new Result(out, source.size(), discFiles, differing);
            }
        } catch (java.io.EOFException e) {
            throw new Job.Problem("The data track is cut short: part of the disc is missing.", "Get track03.bin again, or the archive it came in.", e);
        } finally {
            Files.deleteIfExists(tmp);
            if (work != null) delete(work);
        }
    }

    /** The game's program from the disc, if it is the right one. */
    static byte[] program(Track track, Iso iso) throws IOException, Job.Problem {
        Iso.Entry e = iso.find("/1ST_READ.BIN");
        if (e == null || !iso.product.startsWith("MK-51162"))
            throw new Job.Problem("This disc is not Propeller Arena.", "Preflight is made for one game and one build of it: Propeller Arena V1.006.");
        byte[] p = track.read(e.lba() - Track.BASE, e.size());
        if (p.length != PROGRAM_SIZE || !hex(sha().digest(p)).equals(PROGRAM_SHA256))
            throw new Job.Problem("This is another build of Propeller Arena (" + iso.version + ", " + iso.date + "), or its program is damaged.",
                "The source belongs to V1.006 of 11 September 2001, the first GDI dump. It would not match this one.");
        return p;
    }

    /** The data track as a folder: the files as they are, and what else the track holds, so that it can be put together again. */
    private int disc(Track track, Iso iso, Path out, Map<String, String> known, List<String> differing) throws IOException {
        long total = track.sectors, at = 0;
        boolean[] owned = new boolean[track.sectors];
        StringBuilder layout = new StringBuilder("# The data track (from sector 45000 on), " + track.sectors
            + " sectors of 2048 bytes; then first sector, size, path\nsectors " + track.sectors + "\n");
        byte[] s = new byte[Track.SECTOR];
        MessageDigest sha = sha();
        for (Iso.Entry e : iso.files) {
            Path p = out.resolve("files" + e.path());
            Files.createDirectories(p.getParent());
            try (OutputStream o = new BufferedOutputStream(Files.newOutputStream(p), 1 << 20)) {
                int left = e.size();
                for (int k = e.lba() - Track.BASE; left > 0; k++, left -= Track.SECTOR) {
                    track.read(k, s, 0);
                    owned[k] = true;
                    int n = Math.min(left, Track.SECTOR);
                    o.write(s, 0, n);
                    sha.update(s, 0, n);
                    if ((++at & 1023) == 0) { job.progress(Job.Step.DISC, at, total); Job.check(job); }
                }
            }
            if (!hex(sha.digest()).equals(known.get(e.path()))) differing.add(e.path());
            layout.append(e.lba()).append(' ').append(e.size()).append(' ').append(e.path()).append('\n');
        }
        Files.writeString(out.resolve("layout.txt"), layout, StandardCharsets.US_ASCII);
        ByteArrayOutputStream rest = new ByteArrayOutputStream();
        byte[] zero = new byte[Track.SECTOR];
        for (int i = 0; i < track.sectors; i++) {
            if (owned[i]) continue;
            if ((++at & 4095) == 0) { job.progress(Job.Step.DISC, Math.min(at, total), total); Job.check(job); }
            track.read(i, s, 0);
            if (Arrays.equals(s, zero)) continue;
            int lba = i + Track.BASE;
            rest.write(lba); rest.write(lba >> 8); rest.write(lba >> 16); rest.write(lba >> 24);
            rest.write(s);
        }
        Files.write(out.resolve("sectors.bin"), rest.toByteArray());
        return iso.files.size();
    }

    private static void write(Path root, String name, byte[] data) throws IOException {
        Path p = root.resolve(name).normalize();
        if (!p.startsWith(root)) throw new IOException("bad name " + name);
        Files.createDirectories(p.getParent());
        Files.write(p, data);
    }

    private static void room(Path p, long mb) throws IOException, Job.Problem {
        long have = Files.getFileStore(p).getUsableSpace() >> 20;
        if (have > 0 && have < mb)
            throw new Job.Problem(String.format("There isn't enough room: %,d MB are free, %,d MB are needed.", have, mb),
                "Free some space or choose a folder on another drive.");
    }

    private static Path free(Path parent) {
        Path p = parent.resolve(FOLDER);
        for (int i = 2; Files.exists(p); i++) p = parent.resolve(FOLDER + " " + i);
        return p;
    }

    private static void delete(Path root) throws IOException {
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException { Files.delete(f); return FileVisitResult.CONTINUE; }
            @Override public FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException { Files.delete(d); return FileVisitResult.CONTINUE; }
        });
    }

    static MessageDigest sha() {
        try { return MessageDigest.getInstance("SHA-256"); } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    static String hex(byte[] b) { return HexFormat.of().formatHex(b); }
}
