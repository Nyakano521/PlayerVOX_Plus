package com.playervox.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.playervox.common.handler.CustomTriggerItems;
import com.playervox.common.network.NetworkHandler;
import com.playervox.common.network.PacketFireCustomTrigger;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * 客户端事件：按键绑定注册 + 按键响应。
 */
public class ClientSetup {

    /** modBus 上注册按键 */
    @Mod.EventBusSubscriber(value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
            event.register(VoxKeyBindings.OPEN_VOX_SCREEN);
            event.register(VoxKeyBindings.RADIAL_WHEEL);
            // 8 个自定义触发快捷键不在这里注册：键位改在「快捷键映射」页面里设置，
            // 由 VoxClientConfig#customTriggerKeys 持久化（见 VoxKeyBindings.applyConfig）。
        }
    }

    /** forgeBus 上监听按键按下 + 轮盘渲染 + 字幕渲染 */
    @Mod.EventBusSubscriber(value = Dist.CLIENT)
    public static class ForgeBusEvents {

        private static boolean radialKeyWasDown = false;
        private static boolean customTriggerKeysLoaded = false;

        @SubscribeEvent
        public static void onRenderGuiOverlay(RenderGuiOverlayEvent.Post event) {
            SubtitleOverlay.onRenderGui(event);
        }

        @SubscribeEvent
        public static void onRenderGui(RenderGuiEvent.Post event) {
            RadialOverlay.onRenderGui(event);
        }

        @SubscribeEvent
        public static void onMouseButton(InputEvent.MouseButton.Pre event) {
            // 轮盘打开时独占鼠标按键：拦截按下事件，阻止攻击 / 使用物品 / 右键等操作；
            // 松开事件放行，让 MouseHandler 内部按下状态能正常复位，避免松开卡键。
            if (RadialOverlay.isActive() && event.getAction() != GLFW.GLFW_RELEASE) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
            if (RadialOverlay.isActive()) {
                RadialOverlay.onScroll(event.getScrollDelta());
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;

            Minecraft mc = Minecraft.getInstance();
            if (!customTriggerKeysLoaded) {
                customTriggerKeysLoaded = true;
                // 自定义触发键位不再注册到原版「选项 → 控制」，启动时从客户端配置恢复
                VoxKeyBindings.applyConfig(VoxClientConfig.get());
            }
            if (mc.player == null) return;

            while (VoxKeyBindings.OPEN_VOX_SCREEN.consumeClick()) {
                mc.setScreen(new VoxSelectScreen());
            }

            handleCustomTriggerKeys(mc);

            // 轮盘按键：按下时打开，松开时关闭（有 Screen 打开时跳过）
            boolean radialKeyDown = mc.screen == null && isRadialKeyDown(mc);
            if (radialKeyDown && !radialKeyWasDown) {
                RadialOverlay.open();
            } else if (!radialKeyDown && radialKeyWasDown) {
                RadialOverlay.close();
            }
            radialKeyWasDown = radialKeyDown;

            // 轮盘打开期间每 tick 重新确保鼠标被抓取（防止其他模组释放鼠标导致光标失效）
            RadialOverlay.enforceCapture();
        }

        /**
         * 8 个自定义触发快捷键。
         * 边沿触发（consumeClick），按住不会连发；有 Screen 打开时不响应。
         */
        private static void handleCustomTriggerKeys(Minecraft mc) {
            for (int i = 0; i < VoxKeyBindings.CUSTOM_TRIGGERS.length; i++) {
                KeyMapping key = VoxKeyBindings.CUSTOM_TRIGGERS[i];
                if (mc.screen != null) {
                    // 界面打开时丢弃排队的点击，避免关闭界面后补触发
                    while (key.consumeClick()) {
                        // ignore
                    }
                    continue;
                }
                while (key.consumeClick()) {
                    fireCustomTrigger(mc, i);
                }
            }
        }

        /**
         * 读配置 → 客户端校验 → 发包。
         * 真正的播放由服务端校验后调用 VanillaTriggerHandler.fireForPlayer 完成（冷却 / 全局占用照旧）。
         *
         * 顺序：trigger 未配置 → 提示；未选包 / 包内无该 trigger → 提示；
         * 触发条件（requireItem）不满足 → **静默 return**（不提示、不发包）。
         */
        private static void fireCustomTrigger(Minecraft mc, int index) {
            VoxClientConfig config = VoxClientConfig.get();
            String triggerName = config.getCustomTrigger(index);

            // 1) 槽位未配置
            if (triggerName.isEmpty()) {
                showActionBar(mc, Component.translatable(
                        "gui.playervox.hotkey.err.not_configured", index + 1), ChatFormatting.YELLOW);
                return;
            }

            // 2) 未选择语音包
            String packId = VoxClientState.getSelectedPackId();
            if (packId == null || packId.isEmpty()) {
                showActionBar(mc, Component.translatable(
                        "gui.playervox.hotkey.err.no_pack"), ChatFormatting.RED);
                return;
            }

            // 3) 当前语音包里没有这个 trigger（严格按 TriggerRegistry 的镜像判断）
            if (!VoxClientState.hasTrigger(packId, triggerName)) {
                showActionBar(mc, Component.translatable(
                        "gui.playervox.hotkey.err.unknown_trigger", triggerName), ChatFormatting.RED);
                return;
            }

            // 4) 触发条件：主手或副手都不是该物品 → 静默无反应
            String requireItem = config.getRequireItem(index);
            if (!requireItem.isEmpty() && !CustomTriggerItems.heldItemMatches(mc.player, requireItem)) {
                return;
            }

            NetworkHandler.INSTANCE.sendToServer(new PacketFireCustomTrigger(triggerName, requireItem));
        }

        /** 短提示：优先 actionbar */
        private static void showActionBar(Minecraft mc, Component message, ChatFormatting color) {
            if (mc.player != null) {
                mc.player.displayClientMessage(message.copy().withStyle(color), true);
            }
        }

        /** 通过 GLFW 直接检测按键是否被按住 */
        private static boolean isRadialKeyDown(Minecraft mc) {
            if (mc.getWindow() == null) return false;
            InputConstants.Key key = VoxKeyBindings.RADIAL_WHEEL.getKey();
            if (key.getType() == InputConstants.Type.KEYSYM) {
                return GLFW.glfwGetKey(mc.getWindow().getWindow(), key.getValue()) == GLFW.GLFW_PRESS;
            }
            return false;
        }
    }
}
