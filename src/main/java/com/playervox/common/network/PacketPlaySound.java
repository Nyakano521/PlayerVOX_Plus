package com.playervox.common.network;

import com.playervox.client.ClientVoxSoundTracker;
import com.playervox.client.RadialSoundTracker;
import com.playervox.client.SubtitleOverlay;
import com.playervox.client.VoxClientConfig;
import com.playervox.client.VoxPositionedSoundInstance;
import com.playervox.client.VoxSoundInstance;
import com.playervox.common.init.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务端 → 客户端：播放绑定在实体上的语音。
 * 声音会跟随实体移动。客户端收到新语音时自动打断旧语音。
 */
public class PacketPlaySound {

    private final ResourceLocation sound;
    private final int entityId;
    private final float volume;
    private final float pitch;
    private final String subtitle;   // nullable
    private final String playerName; // 发声玩家的游戏名
    private final double posX, posY, posZ; // 实体坐标，用于 entity==null 时的 fallback
    private final String slotId;     // 轮盘语音的槽位 ID（nullable，普通触发器为 null）

    public PacketPlaySound(ResourceLocation sound, int entityId, float volume, float pitch,
                           String subtitle, String playerName,
                           double posX, double posY, double posZ) {
        this(sound, entityId, volume, pitch, subtitle, playerName, posX, posY, posZ, null);
    }

    public PacketPlaySound(ResourceLocation sound, int entityId, float volume, float pitch,
                           String subtitle, String playerName,
                           double posX, double posY, double posZ,
                           String slotId) {
        this.sound = sound;
        this.entityId = entityId;
        this.volume = volume;
        this.pitch = pitch;
        this.subtitle = subtitle;
        this.playerName = playerName;
        this.posX = posX;
        this.posY = posY;
        this.posZ = posZ;
        this.slotId = slotId;
    }

    public static void encode(PacketPlaySound pkt, FriendlyByteBuf buf) {
        buf.writeResourceLocation(pkt.sound);
        buf.writeInt(pkt.entityId);
        buf.writeFloat(pkt.volume);
        buf.writeFloat(pkt.pitch);
        buf.writeBoolean(pkt.subtitle != null);
        if (pkt.subtitle != null) {
            buf.writeUtf(pkt.subtitle);
        }
        buf.writeUtf(pkt.playerName);
        buf.writeDouble(pkt.posX);
        buf.writeDouble(pkt.posY);
        buf.writeDouble(pkt.posZ);
        buf.writeBoolean(pkt.slotId != null);
        if (pkt.slotId != null) {
            buf.writeUtf(pkt.slotId);
        }
    }

    public static PacketPlaySound decode(FriendlyByteBuf buf) {
        ResourceLocation sound = buf.readResourceLocation();
        int entityId = buf.readInt();
        float volume = buf.readFloat();
        float pitch = buf.readFloat();
        boolean hasSubtitle = buf.readBoolean();
        String subtitle = hasSubtitle ? buf.readUtf() : null;
        String playerName = buf.readUtf();
        double posX = buf.readDouble();
        double posY = buf.readDouble();
        double posZ = buf.readDouble();
        String slotId = buf.readBoolean() ? buf.readUtf() : null;
        return new PacketPlaySound(sound, entityId, volume, pitch, subtitle, playerName, posX, posY, posZ, slotId);
    }

    public static void handle(PacketPlaySound pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> playOnClient(pkt))
        );
        ctx.get().setPacketHandled(true);
    }

    @OnlyIn(Dist.CLIENT)
    private static void playOnClient(PacketPlaySound pkt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        // 打断该实体正在播放的旧 VOX 语音（不影响其他实体的语音）
        SoundInstance old = ClientVoxSoundTracker.get(pkt.entityId);
        if (old != null) {
            mc.getSoundManager().stop(old);
        }

        // 清理已停止播放的条目，防止 Map 无限增长
        ClientVoxSoundTracker.cleanupStopped(mc);

        Entity entity = mc.level.getEntity(pkt.entityId);

        // 客户端语音包音量：通道音量限制在 0~1，超过 100% 的部分走 PCM 增益
        float clientVolume = VoxClientConfig.channelVolumeFor(pkt.volume);
        float pcmGain = VoxClientConfig.pcmGainFor(pkt.volume);

        SoundInstance instance;
        if (entity != null) {
            // 实体存在：绑定实体，跟踪位置（实体移除后自动冻结坐标）
            instance = new VoxSoundInstance(
                    ModSounds.VOX.get(), SoundSource.PLAYERS,
                    clientVolume, pkt.pitch, entity, pkt.sound, pcmGain
            );
        } else {
            // 实体不存在（如死亡后已移除）：用服务端发来的坐标固定播放
            instance = new VoxPositionedSoundInstance(
                    ModSounds.VOX.get(), SoundSource.PLAYERS,
                    clientVolume, pkt.pitch,
                    pkt.posX, pkt.posY, pkt.posZ, pkt.sound, pcmGain
            );
        }

        ClientVoxSoundTracker.put(pkt.entityId, instance);
        mc.getSoundManager().play(instance);

        // 轮盘语音：登记 玩家 + 槽位 → 实例，供“再次选择同一槽位时停止”使用
        if (pkt.slotId != null) {
            RadialSoundTracker.register(mc, pkt.entityId, pkt.slotId, instance, pkt.sound);
        }

        // 字幕处理
        if (pkt.subtitle != null) {
            boolean isOwn = (pkt.entityId == (mc.player != null ? mc.player.getId() : -1));
            double distance = mc.player != null
                    ? mc.player.position().distanceTo(new net.minecraft.world.phys.Vec3(pkt.posX, pkt.posY, pkt.posZ))
                    : 0;
            SubtitleOverlay.onSubtitle(pkt.playerName, pkt.subtitle, isOwn, distance);
        }

        com.playervox.PlayerVoxMod.LOGGER.info("PlayerVOX: 客户端播放 {} (实体ID={}, 坐标=[{},{},{}])",
                pkt.sound, pkt.entityId, pkt.posX, pkt.posY, pkt.posZ);
    }
}