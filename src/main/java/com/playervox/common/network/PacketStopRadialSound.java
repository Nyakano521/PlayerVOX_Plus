package com.playervox.common.network;

import com.playervox.client.RadialSoundTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 服务端 → 客户端：停止某个玩家某个轮盘槽正在播放的语音。
 * 由客户端再次选择同一槽位（手动停止）时经 PacketRadialSelect(stop=true) 触发，
 * 服务端广播给附近（含操作者自己）的所有客户端。
 */
public class PacketStopRadialSound {

    private final int entityId;
    private final String slotId;

    public PacketStopRadialSound(int entityId, String slotId) {
        this.entityId = entityId;
        this.slotId = slotId;
    }

    public static void encode(PacketStopRadialSound pkt, FriendlyByteBuf buf) {
        buf.writeInt(pkt.entityId);
        buf.writeUtf(pkt.slotId);
    }

    public static PacketStopRadialSound decode(FriendlyByteBuf buf) {
        return new PacketStopRadialSound(buf.readInt(), buf.readUtf());
    }

    public static void handle(PacketStopRadialSound pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> stopOnClient(pkt))
        );
        ctx.get().setPacketHandled(true);
    }

    @OnlyIn(Dist.CLIENT)
    private static void stopOnClient(PacketStopRadialSound pkt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        RadialSoundTracker.stop(mc, pkt.entityId, pkt.slotId);
    }
}
