package com.playervox.client;

import com.playervox.common.preview.VoxPreviewIndex;
import com.playervox.common.preview.VoxPreviewModels.PreviewEntry;
import com.playervox.common.preview.VoxPreviewModels.RadialLine;
import com.playervox.common.preview.VoxPreviewModels.TriggerLine;
import com.playervox.common.trigger.TriggerDefinition;
import com.playervox.common.trigger.TriggerEntry;
import com.playervox.common.trigger.TriggerRegistry;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 客户端侧的试听列表构建器。
 *
 * 与 VoxPreviewIndex（服务端/本地直接读 TriggerRegistry）不同，
 * 这里优先使用服务端登录时同步下来的试听数据（VoxClientState），
 * 这样多人联机时客户端即使没有服务端数据包也能正确列出内置 / 自定义触发器。
 * 若尚未收到同步包（例如刚进入世界的一瞬间），退回本地 TriggerRegistry。
 */
@OnlyIn(Dist.CLIENT)
public final class VoxClientPreviewIndex {

    private VoxClientPreviewIndex() {}

    /** 一般：白名单全列出；未配置则 configured=false、playable=false */
    public static List<TriggerLine> buildGeneral(String packId) {
        List<TriggerLine> lines = new ArrayList<>();
        for (String name : VoxPreviewIndex.GENERAL_TRIGGERS) {
            lines.add(buildTriggerLine(packId, name));
        }
        return Collections.unmodifiableList(lines);
    }

    /** 自定义：包内有、且不在一般白名单的触发器名（来自服务端同步的 trigger 名表） */
    public static List<TriggerLine> buildCustom(String packId) {
        List<TriggerLine> lines = new ArrayList<>();
        for (String name : VoxClientState.getTriggerNames(packId)) {
            if (VoxPreviewIndex.isGeneralTrigger(name)) continue;
            lines.add(buildTriggerLine(packId, name));
        }
        return Collections.unmodifiableList(lines);
    }

    /** 轮盘：RadialRegistry 已由 PacketSyncRadialSlots 同步，可直接构建 */
    public static List<RadialLine> buildRadial(String packId) {
        return VoxPreviewIndex.buildRadial(packId);
    }

    private static TriggerLine buildTriggerLine(String packId, String triggerName) {
        List<PreviewEntry> entries = new ArrayList<>();
        boolean configured;

        if (VoxClientState.areTriggerPreviewsSynced()) {
            // 联机：以服务端同步下来的数据为准
            List<PreviewEntry> synced = VoxClientState.getTriggerPreviewEntries(packId, triggerName);
            configured = VoxClientState.hasTrigger(packId, triggerName) || synced != null;
            if (synced != null) {
                entries.addAll(synced);
            }
        } else {
            // 回退：本地 TriggerRegistry（单人集成服务器共享同 JVM 静态注册表）
            List<TriggerDefinition> defs = TriggerRegistry.getByTrigger(packId, triggerName);
            configured = !defs.isEmpty();
            for (TriggerDefinition def : defs) {
                for (TriggerEntry entry : def.entries) {
                    if (entry.sound != null) {
                        entries.add(new PreviewEntry(entry.sound, Math.max(1, entry.weight), entry.subtitle));
                    }
                }
            }
        }

        boolean playable = configured && !entries.isEmpty();
        return new TriggerLine(triggerName, configured, playable,
                Collections.unmodifiableList(entries));
    }
}
