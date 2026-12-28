package com.playervox.client;

import com.playervox.common.loader.VoxPackMeta;
import com.playervox.common.preview.VoxPreviewModels.PreviewEntry;
import com.playervox.common.trigger.TriggerRegistry;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 客户端本地状态：当前选择的语音包、服务端可用的语音包列表、各语音包实际存在的 trigger 名。
 */
@OnlyIn(Dist.CLIENT)
public class VoxClientState {

    /** 当前选择的语音包 ID（空字符串 = 未选择） */
    private static String selectedPackId = "";

    /** 服务端同步过来的可用语音包列表 */
    private static List<VoxPackMeta> availablePacks = Collections.emptyList();

    /** 服务端 TriggerRegistry 的镜像：语音包 ID → 该包内实际存在的 trigger 名（去重、已排序） */
    private static Map<String, List<String>> triggerNamesByPack = Collections.emptyMap();

    /** 是否已收到过服务端的 trigger 名同步包 */
    private static boolean triggerNamesSynced = false;

    /**
     * 服务端 TriggerRegistry 的试听数据镜像（PacketSyncTriggerPreview）：
     * 语音包 ID → (trigger 名 → 该 trigger 的试听 entries)。
     * 多人联机时客户端没有服务端数据包，必须靠这份同步数据构建试听列表。
     */
    private static Map<String, Map<String, List<PreviewEntry>>> triggerPreviewsByPack = Collections.emptyMap();

    /** 是否已收到过服务端的 trigger 试听数据同步包 */
    private static boolean triggerPreviewsSynced = false;

    public static String getSelectedPackId() {
        return selectedPackId;
    }

    public static void setSelectedPack(String packId) {
        selectedPackId = packId != null ? packId : "";
    }

    public static List<VoxPackMeta> getAvailablePacks() {
        return availablePacks;
    }

    public static void setAvailablePacks(List<VoxPackMeta> packs) {
        availablePacks = Collections.unmodifiableList(new ArrayList<>(packs));
    }

    // ---- trigger 名（严格来源） ----

    /** 服务端下发 trigger 名表后填充（PacketSyncTriggerNames） */
    public static void setSyncedTriggerNames(Map<String, List<String>> namesByPack) {
        Map<String, List<String>> copy = new HashMap<>();
        if (namesByPack != null) {
            for (Map.Entry<String, List<String>> entry : namesByPack.entrySet()) {
                List<String> names = new ArrayList<>(entry.getValue());
                Collections.sort(names);
                copy.put(entry.getKey(), Collections.unmodifiableList(names));
            }
        }
        triggerNamesByPack = Collections.unmodifiableMap(copy);
        triggerNamesSynced = true;
    }

    /**
     * 指定语音包内实际存在的 trigger 名。
     * 优先使用服务端同步过来的名字表（TriggerRegistry 的镜像）；
     * 若尚未收到同步包（例如同 JVM 的单人游戏），回退到本地 TriggerRegistry。
     * 语音包未选择时返回空列表。
     */
    public static List<String> getTriggerNames(String packId) {
        if (packId == null || packId.isEmpty()) return Collections.emptyList();
        if (triggerNamesSynced) {
            List<String> names = triggerNamesByPack.get(packId);
            return names != null ? names : Collections.emptyList();
        }
        List<String> local = new ArrayList<>(TriggerRegistry.getTriggerNames(packId));
        Collections.sort(local);
        return Collections.unmodifiableList(local);
    }

    /** 该语音包里是否真实存在这个 trigger（快捷键列表 / 按键校验共用） */
    public static boolean hasTrigger(String packId, String triggerName) {
        if (triggerName == null || triggerName.isEmpty()) return false;
        return getTriggerNames(packId).contains(triggerName);
    }

    // ---- trigger 试听数据（服务端同步） ----

    /** 服务端下发 trigger 试听数据后填充（PacketSyncTriggerPreview） */
    public static void setSyncedTriggerPreviews(Map<String, Map<String, List<PreviewEntry>>> previewsByPack) {
        Map<String, Map<String, List<PreviewEntry>>> copy = new HashMap<>();
        if (previewsByPack != null) {
            for (Map.Entry<String, Map<String, List<PreviewEntry>>> packEntry : previewsByPack.entrySet()) {
                Map<String, List<PreviewEntry>> triggers = new HashMap<>();
                if (packEntry.getValue() != null) {
                    for (Map.Entry<String, List<PreviewEntry>> triggerEntry : packEntry.getValue().entrySet()) {
                        List<PreviewEntry> entries = triggerEntry.getValue() != null
                                ? new ArrayList<>(triggerEntry.getValue())
                                : new ArrayList<>();
                        triggers.put(triggerEntry.getKey(), Collections.unmodifiableList(entries));
                    }
                }
                copy.put(packEntry.getKey(), Collections.unmodifiableMap(triggers));
            }
        }
        triggerPreviewsByPack = Collections.unmodifiableMap(copy);
        triggerPreviewsSynced = true;
    }

    public static boolean areTriggerPreviewsSynced() {
        return triggerPreviewsSynced;
    }

    /**
     * 指定语音包指定 trigger 的试听 entries。
     * 未同步数据 / 该包或 trigger 不存在时返回 null。
     */
    @Nullable
    public static List<PreviewEntry> getTriggerPreviewEntries(String packId, String triggerName) {
        if (packId == null || packId.isEmpty() || triggerName == null) return null;
        Map<String, List<PreviewEntry>> triggers = triggerPreviewsByPack.get(packId);
        if (triggers == null) return null;
        return triggers.get(triggerName);
    }

    public static void reset() {
        selectedPackId = "";
        availablePacks = Collections.emptyList();
        triggerNamesByPack = Collections.emptyMap();
        triggerNamesSynced = false;
        triggerPreviewsByPack = Collections.emptyMap();
        triggerPreviewsSynced = false;
    }
}
