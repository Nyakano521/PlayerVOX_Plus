package com.playervox.common.network;

import com.playervox.common.handler.RadialHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 → 服务端：玩家在轮盘中选择了一个扇区（或请求停止该槽正在播放的语音）。
 * 服务端收到后走 RadialHandler 处理冷却、随机选音效、广播；
 * stop=true 时只广播停止指令，不播放新语音、不进入冷却。
 */
public class PacketRadialSelect {

    private final String slotId; // 扇区完整ID，如 "takina:regroup"
    private final boolean stop;  // true = 再次选择同一槽位，停止正在播放的语音

    public PacketRadialSelect(String slotId, boolean stop) {
        this.slotId = slotId;
        this.stop = stop;
    }

    public static void encode(PacketRadialSelect pkt, FriendlyByteBuf buf) {
        buf.writeUtf(pkt.slotId);
        buf.writeBoolean(pkt.stop);
    }

    public static PacketRadialSelect decode(FriendlyByteBuf buf) {
        String slotId = buf.readUtf();
        boolean stop = buf.readBoolean();
        return new PacketRadialSelect(slotId, stop);
    }

    public static void handle(PacketRadialSelect pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                RadialHandler.handleRadialSelect(player, pkt.slotId, pkt.stop);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
