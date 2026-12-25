package preflight;

import java.io.Closeable;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/**
 * The game's data track (the high-density area, from sector 45000 on) as a run of 2048-byte sectors, from a raw dump
 * (2352 bytes a sector) or a plain one.
 */
final class Track implements Closeable {
    static final int BASE = 45000, SECTOR = 2048;
    private static final int BLOCK = 128;                       // sectors read from the file at a time

    private final RandomAccessFile file;
    private final int stride, offset;
    final int sectors;
    private final byte[] block;
    private int blockAt = -1, blockLen;

    Track(File f) throws IOException {
        file = new RandomAccessFile(f, "r");
        byte[] head = new byte[16];
        if (file.length() < 64L * SECTOR) { file.close(); throw new EOFException("too short for a disc track"); }
        file.readFully(head);
        boolean raw = head[0] == 0 && head[11] == 0;
        for (int i = 1; i <= 10; i++) raw &= head[i] == (byte) 0xFF;
        stride = raw ? 2352 : SECTOR;
        offset = !raw ? 0 : head[15] == 2 ? 24 : 16;            // mode 2 has eight bytes more in front
        sectors = (int) (file.length() / stride);
        block = new byte[BLOCK * stride];
    }

    void read(int i, byte[] out, int at) throws IOException {
        if (i < 0 || i >= sectors) throw new EOFException("sector " + (i + BASE) + " is past the end of the track");
        int b = i / BLOCK;
        if (b != blockAt) {
            file.seek((long) b * BLOCK * stride);
            blockLen = 0;
            int want = (int) Math.min(block.length, (long) sectors * stride - (long) b * BLOCK * stride);
            while (blockLen < want) {
                int n = file.read(block, blockLen, want - blockLen);
                if (n < 0) throw new EOFException();
                blockLen += n;
            }
            blockAt = b;
        }
        System.arraycopy(block, (i % BLOCK) * stride + offset, out, at, SECTOR);
    }

    byte[] read(int first, int bytes) throws IOException {
        int n = (bytes + SECTOR - 1) / SECTOR;
        byte[] buf = new byte[n * SECTOR];
        for (int k = 0; k < n; k++) read(first + k, buf, k * SECTOR);
        return n * SECTOR == bytes ? buf : java.util.Arrays.copyOf(buf, bytes);
    }

    @Override public void close() throws IOException { file.close(); }
}
