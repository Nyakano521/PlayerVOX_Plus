package com.playervox.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nullable;
import javax.sound.sampled.AudioFormat;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 轮盘语音播放跟踪（客户端）。
 *
 * 记录「某个玩家（实体 ID）+ 某个轮盘槽」当前正在播放的语音实例。
 * 再次选择同一个轮盘槽时，如果该槽的语音还没放完，就立即停止它（见 stopIfPlaying）；
 * 已经自然放完的则允许重新播放。
 *
 * 自己的语音由 PacketRadialAck 注册，其他玩家的语音由带 slotId 的 PacketPlaySound 注册；
 * 服务端的停止广播 PacketStopRadialSound 会让所有听到的客户端停止对应实例。
 */
@OnlyIn(Dist.CLIENT)
public final class RadialSoundTracker {

    private RadialSoundTracker() {}

    private static final class Playback {
        final SoundInstance instance;
        final long endTimeMillis;

        Playback(SoundInstance instance, long endTimeMillis) {
            this.instance = instance;
            this.endTimeMillis = endTimeMillis;
        }
    }

    private static final Map<String, Playback> active = new HashMap<>();

    private static String key(int entityId, String slotId) {
        return entityId + "|" + slotId;
    }

    /** 注册一次轮盘语音播放；同一玩家同一槽如果还有旧实例在播会先停掉 */
    public static void register(Minecraft mc, int entityId, String slotId,
                                SoundInstance instance, ResourceLocation sound) {
        if (slotId == null || slotId.isEmpty()) return;
        long duration = durationMillis(sound);
        if (duration <= 0L) return; // 无音频数据 / 时长未知：不参与停止切换
        cleanupExpired();
        Playback old = active.put(key(entityId, slotId),
                new Playback(instance, System.currentTimeMillis() + duration + 100L));
        if (old != null && isStillPlaying(mc, old)) {
            mc.getSoundManager().stop(old.instance);
        }
    }

    /**
     * 若该玩家该轮盘槽的语音仍在播放，则立即停止并返回 true；
     * 没在播（已放完 / 没有记录）返回 false，调用方应走正常播放流程。
     */
    public static boolean stopIfPlaying(Minecraft mc, int entityId, String slotId) {
        if (slotId == null || slotId.isEmpty()) return false;
        Playback playback = active.remove(key(entityId, slotId));
        if (playback == null) return false;
        if (!isStillPlaying(mc, playback)) return false;
        mc.getSoundManager().stop(playback.instance);
        return true;
    }

    /** 收到服务端停止广播时调用 */
    public static void stop(Minecraft mc, int entityId, String slotId) {
        stopIfPlaying(mc, entityId, slotId);
    }

    private static boolean isStillPlaying(Minecraft mc, Playback playback) {
        if (System.currentTimeMillis() >= playback.endTimeMillis) return false;
        return mc.getSoundManager() != null && mc.getSoundManager().isActive(playback.instance);
    }

    private static void cleanupExpired() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, Playback>> it = active.entrySet().iterator();
        while (it.hasNext()) {
            if (now >= it.next().getValue().endTimeMillis) {
                it.remove();
            }
        }
    }

    /** 根据解码后的 PCM 长度计算音频时长（毫秒） */
    private static long durationMillis(ResourceLocation sound) {
        VoxSoundAssetsManager.SoundData data = VoxSoundAssetsManager.INSTANCE.getSoundData(sound);
        if (data == null) return 0L;
        AudioFormat format = data.audioFormat();
        int frameSize = format.getFrameSize();
        float sampleRate = format.getSampleRate();
        if (frameSize <= 0 || sampleRate <= 0.0f) return 0L;
        long frames = data.byteBuffer().remaining() / frameSize;
        return Math.max(0L, (long) (frames * 1000.0 / sampleRate));
    }
}
