package dev.yigit.replay30;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public class Replay30Client implements ClientModInitializer {
    private static final ReplayBuffer BUFFER = new ReplayBuffer(30);
    private static final FrameGrabber GRABBER = new FrameGrabber(BUFFER);
    private static final AtomicBoolean SAVING = new AtomicBoolean();

    @Override
    public void onInitializeClient() {
        KeyBinding saveKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.replay30.save", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F8, "category.replay30"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (saveKey.wasPressed()) save(client);
        });
    }

    public static void onFrame(MinecraftClient client) {
        if (client.world == null) {
            BUFFER.clear();
            return;
        }
        GRABBER.capture(client.getWindow().getFramebufferWidth(), client.getWindow().getFramebufferHeight());
    }

    private static void save(MinecraftClient client) {
        if (!SAVING.compareAndSet(false, true)) {
            say(client, Text.translatable("replay30.busy"));
            return;
        }
        List<ReplayBuffer.Frame> frames = BUFFER.snapshot();
        if (frames.isEmpty()) {
            SAVING.set(false);
            say(client, Text.translatable("replay30.empty"));
            return;
        }
        String name = "replay-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS")) + ".avi";
        Path file = client.runDirectory.toPath().resolve("replays30").resolve(name);
        Thread writer = new Thread(() -> {
            Text result;
            try {
                AviWriter.write(file, frames, FrameGrabber.FPS);
                result = Text.translatable("replay30.saved", "replays30/" + name);
            } catch (Exception e) {
                result = Text.translatable("replay30.failed", String.valueOf(e.getMessage()));
            } finally {
                SAVING.set(false);
            }
            Text message = result;
            client.execute(() -> say(client, message));
        }, "replay30-writer");
        writer.start();
    }

    private static void say(MinecraftClient client, Text text) {
        if (client.player != null) client.player.sendMessage(text, false);
    }
}
