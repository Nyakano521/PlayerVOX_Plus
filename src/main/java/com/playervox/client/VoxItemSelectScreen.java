package com.playervox.client;

import com.playervox.common.handler.CustomTriggerItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.Map;
import java.util.TreeMap;

/**
 * 「从背包选择」物品页：给某个快捷键设置触发条件物品。
 *
 * 数据来自玩家当前背包（主背包 36 格 + 副手），按物品 id 去重、按 id 排序，
 * 点选后自动写入精确 id（namespace:path）。玩家不需要手打 id。
 */
@OnlyIn(Dist.CLIENT)
public class VoxItemSelectScreen extends Screen {

    private final Screen parent;
    private final int slotIndex;
    private ItemList itemList;

    public VoxItemSelectScreen(Screen parent, int slotIndex) {
        super(Component.translatable("gui.playervox.hotkey.item_picker_title", slotIndex + 1));
        this.parent = parent;
        this.slotIndex = slotIndex;
    }

    @Override
    protected void init() {
        super.init();

        this.itemList = new ItemList(this.minecraft, this.width, this.height, 40, this.height - 30, 24);
        this.addWidget(this.itemList);

        String current = VoxClientConfig.get().getRequireItem(this.slotIndex);
        for (Map.Entry<String, ItemStack> entry : collectInventoryItems().entrySet()) {
            ItemEntry itemEntry = new ItemEntry(entry.getKey(), entry.getValue());
            this.itemList.addEntry(itemEntry);
            if (entry.getKey().equals(current)) {
                // 只做高亮，不写配置
                this.itemList.setSelected(itemEntry);
            }
        }

        this.addRenderableWidget(Button.builder(
                        Component.translatable("gui.playervox.hotkey.back"),
                        b -> {
                            if (this.minecraft != null) {
                                this.minecraft.setScreen(this.parent);
                            }
                        })
                .pos(this.width / 2 - 60, this.height - 26).size(120, 20).build()
        );
    }

    /**
     * 收集背包里出现过的物品（主背包 + 副手），按物品 id 去重并按 id 排序。
     * 玩家不存在（极端边界）时返回空表，界面只显示空提示，不会崩溃。
     */
    private Map<String, ItemStack> collectInventoryItems() {
        Map<String, ItemStack> byId = new TreeMap<>();
        if (this.minecraft == null || this.minecraft.player == null) return byId;

        Inventory inventory = this.minecraft.player.getInventory();
        for (ItemStack stack : inventory.items) {
            putStack(byId, stack);
        }
        putStack(byId, this.minecraft.player.getOffhandItem());
        return byId;
    }

    private void putStack(Map<String, ItemStack> byId, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        String itemId = CustomTriggerItems.itemIdOf(stack);
        if (itemId.isEmpty()) return;
        byId.putIfAbsent(itemId, stack.copy());
    }

    /** 写入触发条件并返回映射页 */
    private void applyItem(String itemId) {
        VoxClientConfig config = VoxClientConfig.get();
        config.setRequireItem(this.slotIndex, itemId);
        config.save();
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics);
        this.itemList.render(graphics, mouseX, mouseY, partialTick);

        graphics.drawCenteredString(this.font, this.title, this.width / 2, 15, 0xFFFFFF);

        if (this.itemList.children().isEmpty()) {
            graphics.drawCenteredString(this.font,
                    Component.translatable("gui.playervox.hotkey.item_empty"),
                    this.width / 2, this.height / 2, 0xFF8855);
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
    class ItemList extends ObjectSelectionList<ItemEntry> {

        public ItemList(Minecraft mc, int width, int height, int y0, int y1, int itemHeight) {
            super(mc, width, height, y0, y1, itemHeight);
            this.setRenderBackground(true);
            this.setRenderTopAndBottom(true);
        }

        @Override
        public int addEntry(ItemEntry entry) {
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
    class ItemEntry extends ObjectSelectionList.Entry<ItemEntry> {

        final String itemId;
        final ItemStack stack;

        ItemEntry(String itemId, ItemStack stack) {
            this.itemId = itemId;
            this.stack = stack;
        }

        @Override
        public void render(GuiGraphics graphics, int index, int top, int left,
                           int width, int height, int mouseX, int mouseY,
                           boolean hovered, float partialTick) {
            boolean selected = itemId.equals(VoxClientConfig.get().getRequireItem(slotIndex));
            int color = selected ? 0x55FF55 : (hovered ? 0xFFFFFF : 0xCCCCCC);
            String prefix = selected ? "\u25b6 " : "  ";

            Font font = VoxItemSelectScreen.this.font;
            graphics.renderItem(stack, left + 2, top + 3);
            String name = font.plainSubstrByWidth(prefix + stack.getHoverName().getString(), width - 26);
            graphics.drawString(font, name, left + 22, top + 3, color, false);
            String id = font.plainSubstrByWidth(itemId, width - 26);
            graphics.drawString(font, id, left + 22, top + 13, 0x888888, false);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            VoxItemSelectScreen.this.applyItem(this.itemId);
            return true;
        }

        @Override
        public Component getNarration() {
            return Component.literal(itemId);
        }
    }
}
