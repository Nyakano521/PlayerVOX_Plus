package com.playervox.common.network;

import com.playervox.common.handler.VanillaTriggerHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * 客户端 → 服务端：玩家按下某个自定义触发快捷键（8 键之一）。
 *
 * 载荷：trigger 名 + 该槽的触发条件物品 id（requireItem，空串 = 无限制）。
 * 服务端自行校验：
 *   1. 该玩家已选择语音包；
 *   2. 该语音包的 TriggerRegistry 里确实存在这个 trigger；
 *   3. 服务端用玩家真实主/副手再核对 requireItem（不匹配静默忽略）。
 * 校验通过后走 VanillaTriggerHandler.fireForPlayer 的 ignoreConditions 分支：
 * 冷却与全局占用完全沿用原有逻辑，快捷键没有任何特权，也不套用 JSON conditions。
 */
public class PacketFireCustomTrigger {

    /** 与服务端一致的名称长度上限，避免恶意超长字符串 */
    private static final int MAX_TRIGGER_NAME_LENGTH = 64;

    private final String triggerName;
    private final String requireItem;

    public PacketFireCustomTrigger(String triggerName, String requireItem) {
        this.triggerName = triggerName != null ? triggerName : "";
        this.requireItem = requireItem != null ? requireItem : "";
    }

    public static void encode(PacketFireCustomTrigger pkt, FriendlyByteBuf buf) {
        buf.writeUtf(pkt.triggerName, MAX_TRIGGER_NAME_LENGTH);
        buf.writeUtf(pkt.requireItem, MAX_TRIGGER_NAME_LENGTH);
    }

    public static PacketFireCustomTrigger decode(FriendlyByteBuf buf) {
        return new PacketFireCustomTrigger(
                buf.readUtf(MAX_TRIGGER_NAME_LENGTH),
                buf.readUtf(MAX_TRIGGER_NAME_LENGTH));
    }

    public static void handle(PacketFireCustomTrigger pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) {
                VanillaTriggerHandler.fireCustomTrigger(player, pkt.triggerName, pkt.requireItem);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
