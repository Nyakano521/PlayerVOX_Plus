package com.playervox.common.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 服务端 → 客户端：同步各语音包内实际存在的 trigger 名（来自 TriggerRegistry）。
 *
 * 客户端本身拿不到服务端数据包里的 trigger 定义，所以由服务端在登录时下发这份名字表；
 * 快捷键映射界面与按键校验都只用这份表，保证「列表严格」：
 * 只出现当前语音包里真实存在的 trigger。
 */
public class PacketSyncTriggerNames {

    /** 语音包 ID（namespace） → 该包内出现过的 trigger 名（已去重） */
    private final Map<String, List<String>> namesByNamespace;

    public PacketSyncTriggerNames(Map<String, List<String>> namesByNamespace) {
        this.namesByNamespace = namesByNamespace != null ? namesByNamespace : new HashMap<>();
    }

    public static void encode(PacketSyncTriggerNames pkt, FriendlyByteBuf buf) {
        buf.writeInt(pkt.namesByNamespace.size());
        for (Map.Entry<String, List<String>> entry : pkt.namesByNamespace.entrySet()) {
            buf.writeUtf(entry.getKey());
            List<String> names = entry.getValue();
            int size = names != null ? names.size() : 0;
            buf.writeInt(size);
            for (int i = 0; i < size; i++) {
                buf.writeUtf(names.get(i));
            }
        }
    }

    public static PacketSyncTriggerNames decode(FriendlyByteBuf buf) {
        int namespaceCount = buf.readInt();
        Map<String, List<String>> map = new HashMap<>();
        for (int n = 0; n < namespaceCount; n++) {
            String namespace = buf.readUtf();
            int nameCount = buf.readInt();
            List<String> names = new ArrayList<>(nameCount);
            for (int i = 0; i < nameCount; i++) {
                names.add(buf.readUtf());
            }
            map.put(namespace, names);
        }
        return new PacketSyncTriggerNames(map);
    }

    public static void handle(PacketSyncTriggerNames pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                        com.playervox.client.VoxClientState.setSyncedTriggerNames(pkt.namesByNamespace))
        );
        ctx.get().setPacketHandled(true);
    }
}
