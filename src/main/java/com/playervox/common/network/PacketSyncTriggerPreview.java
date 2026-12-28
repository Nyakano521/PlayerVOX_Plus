package com.playervox.common.network;

import com.playervox.common.preview.VoxPreviewModels.PreviewEntry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 服务端 → 客户端：同步各语音包触发器的试听数据（trigger 名 → 音效 entries）。
 *
 * 多人联机时客户端没有服务端数据包，无法在本地读取 data/<pack>/vox/triggers 下的 JSON；
 * 因此登录时由服务端把试听所需的轻量数据（sound / weight / subtitle）同步给客户端，
 * 供「语音包预览」界面的 一般 / 自定义 分类构建可试听列表。
 */
public class PacketSyncTriggerPreview {

    /** namespace → (trigger 名 → 试听 entries) */
    private final Map<String, Map<String, List<PreviewEntry>>> previewsByPack;

    public PacketSyncTriggerPreview(Map<String, Map<String, List<PreviewEntry>>> previewsByPack) {
        this.previewsByPack = previewsByPack != null ? previewsByPack : new HashMap<>();
    }

    public static void encode(PacketSyncTriggerPreview pkt, FriendlyByteBuf buf) {
        buf.writeInt(pkt.previewsByPack.size());
        for (Map.Entry<String, Map<String, List<PreviewEntry>>> packEntry : pkt.previewsByPack.entrySet()) {
            buf.writeUtf(packEntry.getKey());
            Map<String, List<PreviewEntry>> triggers = packEntry.getValue();
            int triggerCount = triggers != null ? triggers.size() : 0;
            buf.writeInt(triggerCount);
            if (triggers == null) continue;
            for (Map.Entry<String, List<PreviewEntry>> triggerEntry : triggers.entrySet()) {
                buf.writeUtf(triggerEntry.getKey());
                List<PreviewEntry> entries = triggerEntry.getValue();
                int entryCount = entries != null ? entries.size() : 0;
                buf.writeInt(entryCount);
                if (entries == null) continue;
                for (PreviewEntry entry : entries) {
                    buf.writeResourceLocation(entry.sound);
                    buf.writeInt(entry.weight);
                    boolean hasText = entry.text != null;
                    buf.writeBoolean(hasText);
                    if (hasText) {
                        buf.writeUtf(entry.text);
                    }
                }
            }
        }
    }

    public static PacketSyncTriggerPreview decode(FriendlyByteBuf buf) {
        int packCount = buf.readInt();
        Map<String, Map<String, List<PreviewEntry>>> map = new HashMap<>();
        for (int p = 0; p < packCount; p++) {
            String packId = buf.readUtf();
            int triggerCount = buf.readInt();
            Map<String, List<PreviewEntry>> triggers = new HashMap<>();
            for (int t = 0; t < triggerCount; t++) {
                String triggerName = buf.readUtf();
                int entryCount = buf.readInt();
                List<PreviewEntry> entries = new ArrayList<>(entryCount);
                for (int e = 0; e < entryCount; e++) {
                    ResourceLocation sound = buf.readResourceLocation();
                    int weight = buf.readInt();
                    String text = buf.readBoolean() ? buf.readUtf() : null;
                    entries.add(new PreviewEntry(sound, weight, text));
                }
                triggers.put(triggerName, Collections.unmodifiableList(entries));
            }
            map.put(packId, Collections.unmodifiableMap(triggers));
        }
        return new PacketSyncTriggerPreview(map);
    }

    public static void handle(PacketSyncTriggerPreview pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                        com.playervox.client.VoxClientState.setSyncedTriggerPreviews(pkt.previewsByPack))
        );
        ctx.get().setPacketHandled(true);
    }
}
