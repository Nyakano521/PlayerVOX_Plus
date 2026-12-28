package com.playervox.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.playervox.PlayerVoxMod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * PlayerVOX 客户端配置，存储在 config/playervox-client.json。
 * 合并字幕设置与轮盘设置，以及自定义触发快捷键映射。
 */
@OnlyIn(Dist.CLIENT)
public class VoxClientConfig {

    /** 自定义触发快捷键数量（固定 8 个） */
    public static final int CUSTOM_TRIGGER_COUNT = 8;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = Path.of("config", "playervox-client.json");

    private static VoxClientConfig instance;

    // ---- 字幕设置 ----
    public boolean showOwn = true;
    public boolean showOther = true;
    public int x = -1; // -1 = 居中
    public int y = -1; // -1 = 物品栏上方
    public float scale = 1.0f;
    public String nameColor = "FFAA00"; // 玩家名颜色，十六进制 RGB

    // ---- 轮盘设置 ----
    /** 鼠标灵敏度（0.1~3.0），影响虚拟光标移动速度 */
    public float sensitivity = 0.6f;

    // ---- 音量调节 ----
    /**
     * 语音包音量倍率（0.0~2.0，默认 1.0）。
     * 0 = 静音，1 = 100%，2 = 200%（翻倍）。
     * 超过 100% 的放大由音频 PCM 采样增益实现（见 VoxSoundAssetsManager#createSoundBuffer），
     * 因为原版 SoundEngine 会把通道音量钳制在 0~1。
     */
    public float voiceVolume = 1.0f;

    // ---- 自定义触发快捷键 ----
    /**
     * 8 个快捷键各自绑定的 trigger 名（全局映射，与当前选择哪个语音包无关）。
     * 下标 = 快捷键序号；空字符串 = 未配置。
     * 只允许存 trigger 名，不允许存轮盘槽 ID。
     */
    public String[] customTriggers = emptySlots();

    /**
     * 8 个快捷键各自的「触发条件」物品 id（精确 id，如 "minecraft:diamond_sword"）。
     * 下标 = 快捷键序号；空字符串 = 无条件限制（不限制手持物品）。
     * 判定规则：主手或副手任一物品 id 相同即通过。
     */
    public String[] requireItems = emptySlots();

    /**
     * 8 个快捷键各自的键位名（InputConstants.Key#getName()，如 "key.keyboard.g" / "key.mouse.left"）。
     * 下标 = 快捷键序号；空字符串 = 未绑定。
     * 键位不再注册到原版「选项 → 控制」，而是在「快捷键映射」页面里设置。
     */
    public String[] customTriggerKeys = emptySlots();

    public static VoxClientConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    public static VoxClientConfig load() {
        try {
            if (Files.exists(CONFIG_PATH)) {
                String json = Files.readString(CONFIG_PATH);
                instance = GSON.fromJson(json, VoxClientConfig.class);
                if (instance == null) instance = new VoxClientConfig();
                instance.clamp();
                return instance;
            }
        } catch (Exception e) {
            PlayerVoxMod.LOGGER.error("PlayerVOX: failed to load client config", e);
        }
        instance = new VoxClientConfig();
        instance.clamp();
        instance.save();
        return instance;
    }

    public void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(this));
        } catch (IOException e) {
            PlayerVoxMod.LOGGER.error("PlayerVOX: failed to save client config", e);
        }
    }

    private void clamp() {
        sensitivity = Math.max(0.1f, Math.min(3.0f, sensitivity));
        if (Float.isNaN(voiceVolume)) voiceVolume = 1.0f;
        voiceVolume = Math.max(0.0f, Math.min(2.0f, voiceVolume));
        customTriggers = normalizeSlots(customTriggers);
        requireItems = normalizeSlots(requireItems);
        customTriggerKeys = normalizeSlots(customTriggerKeys);
    }

    // ---- 音量调节：换算成 SoundInstance 音量 + PCM 增益 ----

    /**
     * 传给 SoundInstance 的通道音量（0~1）。
     * total = 服务端基础音量 × 玩家设置的语音包音量；超过 1 的部分由 PCM 增益补足。
     */
    public static float channelVolumeFor(float baseVolume) {
        float total = baseVolume * get().voiceVolume;
        return Math.max(0.0f, Math.min(1.0f, total));
    }

    /** 超过 100% 时施加到 PCM 采样上的额外增益（1.0 表示不放大） */
    public static float pcmGainFor(float baseVolume) {
        float total = baseVolume * get().voiceVolume;
        return total > 1.0f ? total : 1.0f;
    }

    // ---- 自定义触发快捷键：读写 ----

    /** 读取第 index 个快捷键绑定的 trigger 名，未配置返回空字符串 */
    public String getCustomTrigger(int index) {
        return getSlot(customTriggers, index);
    }

    /** 写入第 index 个快捷键绑定的 trigger 名，传 null / 空字符串表示清空 */
    public void setCustomTrigger(int index, String triggerName) {
        if (index < 0 || index >= CUSTOM_TRIGGER_COUNT) return;
        customTriggers = normalizeSlots(customTriggers);
        customTriggers[index] = triggerName == null ? "" : triggerName.trim();
    }

    /** 清空某一个快捷键的 trigger 名 */
    public void clearCustomTrigger(int index) {
        setCustomTrigger(index, "");
    }

    /** 读取第 index 个快捷键的触发条件物品 id，无条件限制返回空字符串 */
    public String getRequireItem(int index) {
        return getSlot(requireItems, index);
    }

    /** 写入第 index 个快捷键的触发条件物品 id（精确 id），传 null / 空字符串表示无条件限制 */
    public void setRequireItem(int index, String itemId) {
        if (index < 0 || index >= CUSTOM_TRIGGER_COUNT) return;
        requireItems = normalizeSlots(requireItems);
        requireItems[index] = itemId == null ? "" : itemId.trim();
    }

    /** 清空某一个快捷键的触发条件 */
    public void clearRequireItem(int index) {
        setRequireItem(index, "");
    }

    /** 读取第 index 个快捷键的键位名，未绑定返回空字符串 */
    public String getCustomTriggerKey(int index) {
        return getSlot(customTriggerKeys, index);
    }

    /** 写入第 index 个快捷键的键位名，传 null / 空字符串表示解除绑定 */
    public void setCustomTriggerKey(int index, String keyName) {
        if (index < 0 || index >= CUSTOM_TRIGGER_COUNT) return;
        customTriggerKeys = normalizeSlots(customTriggerKeys);
        customTriggerKeys[index] = keyName == null ? "" : keyName.trim();
    }

    // ---- 槽位数组通用处理 ----

    private static String getSlot(String[] source, int index) {
        if (index < 0 || index >= CUSTOM_TRIGGER_COUNT) return "";
        if (source == null || index >= source.length || source[index] == null) return "";
        return source[index];
    }

    /** 补齐 / 截断到固定 8 项，null 归一为空字符串 */
    private static String[] normalizeSlots(String[] source) {
        String[] result = emptySlots();
        if (source != null) {
            int count = Math.min(source.length, CUSTOM_TRIGGER_COUNT);
            for (int i = 0; i < count; i++) {
                String value = source[i];
                result[i] = value == null ? "" : value.trim();
            }
        }
        return result;
    }

    private static String[] emptySlots() {
        String[] arr = new String[CUSTOM_TRIGGER_COUNT];
        Arrays.fill(arr, "");
        return arr;
    }

    /**
     * 解析 nameColor 为 0xRRGGBB int 值。
     */
    public int getNameColorInt() {
        try {
            return Integer.parseInt(nameColor, 16);
        } catch (NumberFormatException e) {
            return 0xFFAA00;
        }
    }
}
