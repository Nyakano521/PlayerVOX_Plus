package com.playervox.common.network;

import com.playervox.PlayerVoxMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public class NetworkHandler {

    private static final String PROTOCOL_VERSION = "10";
    public static SimpleChannel INSTANCE;
    private static int packetId = 0;

    private static int nextId() { return packetId++; }

    public static void register() {
        INSTANCE = NetworkRegistry.newSimpleChannel(
                new ResourceLocation(PlayerVoxMod.MOD_ID, "main"),
                () -> PROTOCOL_VERSION,
                PROTOCOL_VERSION::equals,
                PROTOCOL_VERSION::equals
        );

        INSTANCE.registerMessage(nextId(),
                PacketPlaySound.class, PacketPlaySound::encode, PacketPlaySound::decode, PacketPlaySound::handle);

        INSTANCE.registerMessage(nextId(),
                PacketSelectVoxPack.class, PacketSelectVoxPack::encode, PacketSelectVoxPack::decode, PacketSelectVoxPack::handle);

        INSTANCE.registerMessage(nextId(),
                PacketSyncVoxSelection.class, PacketSyncVoxSelection::encode, PacketSyncVoxSelection::decode, PacketSyncVoxSelection::handle);

        INSTANCE.registerMessage(nextId(),
                PacketSyncVoxPackList.class, PacketSyncVoxPackList::encode, PacketSyncVoxPackList::decode, PacketSyncVoxPackList::handle);

        INSTANCE.registerMessage(nextId(),
                PacketRadialSelect.class, PacketRadialSelect::encode, PacketRadialSelect::decode, PacketRadialSelect::handle);

        INSTANCE.registerMessage(nextId(),
                PacketRadialAck.class, PacketRadialAck::encode, PacketRadialAck::decode, PacketRadialAck::handle);

        INSTANCE.registerMessage(nextId(),
                PacketSyncRadialSlots.class, PacketSyncRadialSlots::encode, PacketSyncRadialSlots::decode, PacketSyncRadialSlots::handle);

        // 自定义触发快捷键：C→S 请求播放 / S→C 同步各包可用的 trigger 名
        INSTANCE.registerMessage(nextId(),
                PacketFireCustomTrigger.class, PacketFireCustomTrigger::encode, PacketFireCustomTrigger::decode, PacketFireCustomTrigger::handle);

        INSTANCE.registerMessage(nextId(),
                PacketSyncTriggerNames.class, PacketSyncTriggerNames::encode, PacketSyncTriggerNames::decode, PacketSyncTriggerNames::handle);

        // 轮盘手动停止：再次选择同一槽位时停止正在播放的语音
        INSTANCE.registerMessage(nextId(),
                PacketStopRadialSound.class, PacketStopRadialSound::encode, PacketStopRadialSound::decode, PacketStopRadialSound::handle);

        // 触发器试听数据同步（多人联机试听内置 / 自定义触发器）
        INSTANCE.registerMessage(nextId(),
                PacketSyncTriggerPreview.class, PacketSyncTriggerPreview::encode, PacketSyncTriggerPreview::decode, PacketSyncTriggerPreview::handle);
    }
}
