package dev.yigit.replay30.mixin;

import dev.yigit.replay30.Replay30Client;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {
    // Runs when the finished frame (world, HUD, screens) is in the back buffer.
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/Window;swapBuffers()V"))
    private void replay30$capture(boolean tick, CallbackInfo ci) {
        Replay30Client.onFrame((MinecraftClient) (Object) this);
    }
}
