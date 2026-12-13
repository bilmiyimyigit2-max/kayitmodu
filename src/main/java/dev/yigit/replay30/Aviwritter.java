package dev.yigit.replay30;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/** Motion-JPEG AVI, constant frame rate. */
final class AviWriter {
    static void write(Path file, List<ReplayBuffer.Frame> source, int fps) throws IOException {
        // Repeat frames over gaps so playback speed matches real time.
        List<byte[]> frames = new ArrayList<>();
        long start = source.get(0).time();
        long step = 1_000_000_000L / fps;
        int index = 0;
        for (long t = start; t <= source.get(source.size() - 1).time(); t += step) {
            while (index + 1 < source.size() && source.get(index + 1).time() <= t) index++;
            frames.add(source.get(index).jpeg());
        }
        int width = source.get(0).width(), height = source.get(0).height();
        int count = frames.size(), largest = 0, movi = 4;
        for (byte[] f : frames) {
            largest = Math.max(largest, f.length);
            movi = Math.addExact(movi, 8 + f.length + (f.length & 1));
        }

        ByteBuffer head = le(224);
        tag(head, "RIFF").putInt(Math.addExact(224 - 8 - 12 + 8 + movi, 8 + count * 16));
        tag(head, "AVI ");
        tag(head, "LIST").putInt(192);
        tag(head, "hdrl");
        tag(head, "avih").putInt(56);
        head.putInt(1_000_000 / fps).putInt(largest * fps).putInt(0).putInt(0x10)
                .putInt(count).putInt(0).putInt(1).putInt(largest).putInt(width).putInt(height)
                .putInt(0).putInt(0).putInt(0).putInt(0);
        tag(head, "LIST").putInt(116);
        tag(head, "strl");
        tag(head, "strh").putInt(56);
        tag(head, "vids");
        tag(head, "MJPG").putInt(0).putInt(0).putInt(0).putInt(1).putInt(fps).putInt(0).putInt(count)
                .putInt(largest).putInt(-1).putInt(0)
                .putShort((short) 0).putShort((short) 0).putShort((short) width).putShort((short) height);
        tag(head, "strf").putInt(40);
        head.putInt(40).putInt(width).putInt(height).putShort((short) 1).putShort((short) 24);
        tag(head, "MJPG").putInt(width * height * 3).putInt(0).putInt(0).putInt(0).putInt(0);
        tag(head, "LIST").putInt(movi);
        tag(head, "movi");

        Files.createDirectories(file.getParent());
        Path part = file.resolveSibling(file.getFileName() + ".part");
        ByteBuffer idx = le(8 + count * 16);
        tag(idx, "idx1").putInt(count * 16);
        try (FileChannel out = FileChannel.open(part, StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            put(out, head.flip());
            int offset = 4;
            for (byte[] f : frames) {
                ByteBuffer chunk = le(8 + f.length + (f.length & 1));
                tag(chunk, "00dc").putInt(f.length).put(f);
                tag(idx, "00dc").putInt(0x10).putInt(offset).putInt(f.length);
                offset += chunk.capacity();
                put(out, chunk.position(chunk.capacity()).flip());
            }
            put(out, idx.flip());
        }
        Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
    }

    private static ByteBuffer le(int size) {
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static ByteBuffer tag(ByteBuffer b, String fourcc) {
        return b.put(fourcc.getBytes(StandardCharsets.US_ASCII));
    }

    private static void put(FileChannel out, ByteBuffer b) throws IOException {
        while (b.hasRemaining()) out.write(b);
    }
}
