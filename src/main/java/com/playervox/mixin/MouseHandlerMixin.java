package com.playervox.mixin;

import com.playervox.client.RadialOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 轮盘打开期间的鼠标处理：
 *   1. 在 turnPlayer 清零 accumulatedDX/DY 之前取出本帧鼠标增量，交给 RadialOverlay 驱动虚拟光标
 *      （不再在渲染事件里轮询 glfwGetCursorPos，避免整合包里鼠标不动 / 渲染事件不触发的兼容问题）；
 *   2. 不 cancel turnPlayer()（让它正常消耗增量以免累积），
 *      而是在 turnPlayer 执行前记住旋转角，执行后恢复，等效于吃掉旋转。
 */
@Mixin(MouseHandler.class)
public class MouseHandlerMixin {

    @Unique
    private float playervox$savedXRot;
    @Unique
    private float playervox$savedYRot;
    @Unique
    private boolean playervox$hasSavedRotation;

    @Inject(method = "turnPlayer", at = @At("HEAD"))
    private void playervox$beforeTurn(CallbackInfo ci) {
        if (!RadialOverlay.isActive()) {
            playervox$hasSavedRotation = false;
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        // HEAD 时 accumulatedDX/DY 还没被 turnPlayer 清零，取出的就是本次鼠标位移
        if (mc.mouseHandler != null) {
            RadialOverlay.onMouseDelta(mc.mouseHandler.getXVelocity(), mc.mouseHandler.getYVelocity());
        }

        LocalPlayer player = mc.player;
        if (player != null) {
            playervox$savedXRot = player.getXRot();
            playervox$savedYRot = player.getYRot();
            playervox$hasSavedRotation = true;
        } else {
            playervox$hasSavedRotation = false;
        }
    }

    @Inject(method = "turnPlayer", at = @At("RETURN"))
    private void playervox$afterTurn(CallbackInfo ci) {
        if (!playervox$hasSavedRotation) return;
        playervox$hasSavedRotation = false;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            player.setXRot(playervox$savedXRot);
            player.setYRot(playervox$savedYRot);
        }
    }
}
