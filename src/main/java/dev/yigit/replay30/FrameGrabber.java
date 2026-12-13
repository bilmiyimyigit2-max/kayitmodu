package dev.yigit.replay30;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Render-thread only. Uses nothing but glReadPixels on the back buffer, because the
 * GL translation layers in mobile launchers differ in what else they support.
 */
final class FrameGrabber {
    static final int FPS = 30;
    private static final int MAX_WIDTH = 854;
    private static final long INTERVAL = 1_000_000_000L / FPS;

    private final ReplayBuffer buffer;
    private final ExecutorService encoder = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "replay30-encoder");
        t.setDaemon(true);
        return t;
    });
    // Three reusable slots bound both memory use and the encoder backlog.
    private final ArrayBlockingQueue<ByteBuffer> free = new ArrayBlockingQueue<>(3);
    private int allocated;
    private long nextCapture;

    FrameGrabber(ReplayBuffer buffer) {
        this.buffer = buffer;
    }

    void capture(int width, int height) {
        long now = System.nanoTime();
        if (now < nextCapture || width < 2 || height < 2) return;
        nextCapture = Math.max(nextCapture + INTERVAL, now);

        int size = width * height * 4;
        ByteBuffer pixels = free.poll();
        if (pixels == null) {
            if (allocated == 3) return; // encoder is behind: drop this frame
            allocated++;
            pixels = BufferUtils.createByteBuffer(size);
        } else if (pixels.capacity() != size) {
            pixels = BufferUtils.createByteBuffer(size);
        }
        GL11.glReadPixels(0, 0, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);

        double scale = Math.min(1.0, (double) MAX_WIDTH / width);
        int outWidth = Math.max(2, (int) (width * scale) & ~1);
        int outHeight = Math.max(2, (int) (height * scale) & ~1);
        ByteBuffer frame = pixels;
        encoder.execute(() -> {
            try {
                buffer.add(frame, width, height, outWidth, outHeight, now);
            } finally {
                free.offer(frame);
            }
        });
    }
}
