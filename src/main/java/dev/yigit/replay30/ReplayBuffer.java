package dev.yigit.replay30;

import org.lwjgl.BufferUtils;
import org.lwjgl.stb.STBIWriteCallback;
import org.lwjgl.stb.STBImageWrite;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

final class ReplayBuffer {
    record Frame(byte[] jpeg, int width, int height, long time) {}

    private final ArrayDeque<Frame> frames = new ArrayDeque<>();
    private final long keepNanos;
    private ByteBuffer rgb; // encoder thread only

    ReplayBuffer(int seconds) {
        keepNanos = seconds * 1_000_000_000L;
    }

    /** Source is RGBA with the bottom row first; output is a downscaled JPEG, top row first. */
    void add(ByteBuffer rgba, int srcWidth, int srcHeight, int width, int height, long time) {
        if (rgb == null || rgb.capacity() != width * height * 3) {
            rgb = BufferUtils.createByteBuffer(width * height * 3);
        }
        int o = 0;
        for (int y = 0; y < height; y++) {
            int sy = srcHeight - 1 - (int) ((long) y * srcHeight / height);
            for (int x = 0; x < width; x++) {
                int i = (sy * srcWidth + (int) ((long) x * srcWidth / width)) * 4;
                rgb.put(o++, rgba.get(i)).put(o++, rgba.get(i + 1)).put(o++, rgba.get(i + 2));
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (STBIWriteCallback sink = STBIWriteCallback.create((context, data, size) -> {
            ByteBuffer chunk = STBIWriteCallback.getData(data, size);
            byte[] bytes = new byte[size];
            chunk.get(bytes);
            out.write(bytes, 0, size);
        })) {
            STBImageWrite.stbi_write_jpg_to_func(sink, 0L, width, height, 3, rgb, 75);
        }
        if (out.size() > 0) push(new Frame(out.toByteArray(), width, height, time));
    }

    synchronized void push(Frame frame) {
        Frame last = frames.peekLast();
        if (last != null && (last.width() != frame.width() || last.height() != frame.height())) frames.clear();
        frames.addLast(frame);
        while (frame.time() - frames.peekFirst().time() > keepNanos) frames.removeFirst();
    }

    synchronized List<Frame> snapshot() {
        return new ArrayList<>(frames);
    }

    synchronized void clear() {
        frames.clear();
    }
}
