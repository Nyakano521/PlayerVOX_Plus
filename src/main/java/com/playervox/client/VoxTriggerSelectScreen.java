package com.playervox.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 「选择 trigger」列表页：给某个快捷键绑定一个 trigger 名。
 *
 * 列表严格来自当前已选语音包在 TriggerRegistry 里真实存在的 trigger 名
 * （客户端用服务端同步下来的名字表）。包里没写的不会出现，也不会出现轮盘槽。
 */
@OnlyIn(Dist.CLIENT)
public class VoxTriggerSelectScreen extends Screen {

    private final Screen parent;
    private final int slotIndex;
    private TriggerList triggerList;

    public VoxTriggerSelectScreen(Screen parent, int slotIndex) {
        super(Component.translatable("gui.playervox.hotkey.picker_title", slotIndex + 1));
        this.parent = parent;
        this.slotIndex = slotIndex;
    }

    @Override
    protected void init() {
        super.init();

        this.triggerList = new TriggerList(this.minecraft, this.width, this.height, 40, this.height - 30, 22);
        this.addWidget(this.triggerList);

        String packId = VoxClientState.getSelectedPackId();
        List<String> names = VoxClientState.getTriggerNames(packId);
        String current = VoxClientConfig.get().getCustomTrigger(this.slotIndex);
        for (String name : names) {
            TriggerEntry entry = new TriggerEntry(name);
            this.triggerList.addEntry(entry);
            if (name.equals(current)) {
                // 只做高亮，不写配置
                this.triggerList.setSelected(entry);
            }
        }

        this.addRenderableWidget(Button.builder(
                        Component.translatable("gui.playervox.hotkey.back"),
                        b -> {
                            if (this.minecraft != null) {
                                this.minecraft.setScreen(this.parent);
                            }
                        }
                ).pos(this.width / 2 - 60, this.height - 26).size(120, 20).build()
        );
    }

    /** 写入全局映射并返回上一页 */
    private void applyTrigger(String triggerName) {
        VoxClientConfig config = VoxClientConfig.get();
        config.setCustomTrigger(this.slotIndex, triggerName);
        config.save();
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics);
        this.triggerList.render(graphics, mouseX, mouseY, partialTick);

        graphics.drawCenteredString(this.font, this.title, this.width / 2, 15, 0xFFFFFF);

        if (this.triggerList.children().isEmpty()) {
            String packId = VoxClientState.getSelectedPackId();
            Component hint = (packId == null || packId.isEmpty())
                    ? Component.translatable("gui.playervox.hotkey.no_pack_hint")
                    : Component.translatable("gui.playervox.hotkey.empty_list");
            graphics.drawCenteredString(this.font, hint, this.width / 2, this.height / 2, 0xFF8855);
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- 内部类：列表 ----

    @OnlyIn(Dist.CLIENT)
    class TriggerList extends ObjectSelectionList<TriggerEntry> {

        public TriggerList(Minecraft mc, int width, int height, int y0, int y1, int itemHeight) {
            super(mc, width, height, y0, y1, itemHeight);
            this.setRenderBackground(true);
            this.setRenderTopAndBottom(true);
        }

        @Override
        public int addEntry(TriggerEntry entry) {
            return super.addEntry(entry);
        }

        @Override
        protected int getScrollbarPosition() {
            return this.width / 2 + 124;
        }

        @Override
        public int getRowWidth() {
            return 240;
        }
    }

    // ---- 内部类：列表项 ----

    @OnlyIn(Dist.CLIENT)
    class TriggerEntry extends ObjectSelectionList.Entry<TriggerEntry> {

        final String name;

        TriggerEntry(String name) {
            this.name = name;
        }

        @Override
        public void render(GuiGraphics graphics, int index, int top, int left,
                           int width, int height, int mouseX, int mouseY,
                           boolean hovered, float partialTick) {
            boolean selected = name.equals(VoxClientConfig.get().getCustomTrigger(slotIndex));
            int color = selected ? 0x55FF55 : (hovered ? 0xFFFFFF : 0xCCCCCC);
            String prefix = selected ? "\u25b6 " : "  ";
            String text = VoxTriggerSelectScreen.this.font.plainSubstrByWidth(prefix + name, width - 8);
            graphics.drawString(VoxTriggerSelectScreen.this.font, text, left + 4, top + 7, color, false);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            VoxTriggerSelectScreen.this.applyTrigger(this.name);
            return true;
        }

        @Override
        public Component getNarration() {
            return Component.literal(name);
        }
    }
}
