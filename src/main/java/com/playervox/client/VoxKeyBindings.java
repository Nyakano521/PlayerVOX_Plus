package com.playervox.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

@OnlyIn(Dist.CLIENT)
public class VoxKeyBindings {

    public static final KeyMapping OPEN_VOX_SCREEN = new KeyMapping(
            "key.playervox.open_vox_screen",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V,
            "key.categories.playervox"
    );

    public static final KeyMapping RADIAL_WHEEL = new KeyMapping(
            "key.playervox.radial_wheel",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_C,
            "key.categories.playervox"
    );

    /**
     * 8 个自定义触发快捷键。
     * 默认全部未绑定（InputConstants.UNKNOWN）。
     * 不再注册到原版「选项 → 控制」，键位统一在「快捷键映射」页面（VoxHotkeyScreen）里设置，
     * 并持久化在客户端配置 VoxClientConfig#customTriggerKeys 中。
     * 具体播放哪个 trigger 由 VoxClientConfig 中的全局映射决定（与当前语音包无关）。
     */
    public static final KeyMapping[] CUSTOM_TRIGGERS = new KeyMapping[VoxClientConfig.CUSTOM_TRIGGER_COUNT];

    static {
        for (int i = 0; i < CUSTOM_TRIGGERS.length; i++) {
            CUSTOM_TRIGGERS[i] = new KeyMapping(
                    "key.playervox.custom_trigger_" + (i + 1),
                    KeyConflictContext.IN_GAME,
                    InputConstants.Type.KEYSYM,
                    InputConstants.UNKNOWN.getValue(),
                    "key.categories.playervox"
            );
        }
    }

    /** 应用客户端配置里保存的自定义触发键位（客户端启动时调用一次） */
    public static void applyConfig(VoxClientConfig config) {
        for (int i = 0; i < CUSTOM_TRIGGERS.length; i++) {
            CUSTOM_TRIGGERS[i].setKey(parseKey(config.getCustomTriggerKey(i)));
        }
        KeyMapping.resetMapping();
    }

    /** 把配置里的键位名解析回 InputConstants.Key，空值 / 非法值一律按未绑定处理 */
    private static InputConstants.Key parseKey(String keyName) {
        if (keyName == null || keyName.isEmpty()) return InputConstants.UNKNOWN;
        try {
            return InputConstants.getKey(keyName);
        } catch (RuntimeException e) {
            return InputConstants.UNKNOWN;
        }
    }
}
