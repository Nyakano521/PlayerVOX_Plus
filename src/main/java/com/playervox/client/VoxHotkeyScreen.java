package com.playervox.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 自定义触发快捷键映射界面（独立配置页）。
 *
 * 每槽两行，左侧是文本，右侧是统一尺寸的按钮列（宽 62、高 17、列间距 4）：
 *   第一行：[trigger 名]        | [选择]     [清空]     [键位]
 *   第二行：[触发条件 + 物品 id] | [从背包选择] [清空条件]
 * 键位按钮固定在最右侧一列，与各自槽位的第一行对齐；点击后按下任意键 / 鼠标键即可绑定，
 * 按 Esc 解绑。键位保存在客户端配置 customTriggerKeys 里（不再注册到原版「选项 → 控制」）。
 *
 * 映射与条件都是全局的（存在客户端配置里），与当前选择哪个语音包无关；
 * 可选 trigger 列表严格来自「当前语音包」在 TriggerRegistry 里真实存在的 trigger。
 * 内容区可滚动（scissor + 滚轮），底部「完成」按钮固定。
 */
@OnlyIn(Dist.CLIENT)
public class VoxHotkeyScreen extends Screen {

    private static final int ROW_H = 38;
    private static final int TOP = 34;
    private static final int BOTTOM_H = 30;
    private static final int BTN_H = 17;
    private static final int SCROLL_STEP = 20;

    /** 所有按钮统一宽度与列间距 */
    private static final int BTN_W = 62;
    private static final int BTN_GAP = 4;
    /** 同一槽位两行按钮之间的垂直间距 */
    private static final int ROW_GAP = 2;

    /** 右侧按钮列数（第一行 3 个：选择 / 清空 / 键位；第二行 2 个：从背包选择 / 清空条件） */
    private static final int BTN_COLS = 3;

    /** 左侧文字区：标签列 + 值列 */
    private static final int LABEL_W = 58;
    private static final int TEXT_W = 90;
    private static final int TEXT_GAP = 8;

    /** 内容块总宽：左侧 58 + 90 + 间隔 8 + 右侧 62*3 + 4*2 = 350 */
    private static final int CONTENT_W = LABEL_W + TEXT_W + TEXT_GAP
            + BTN_COLS * BTN_W + (BTN_COLS - 1) * BTN_GAP;

    private final Screen parent;

    /** 可滚动控件 + 各自的虚拟 Y */
    private final List<Scrollable> scrollables = new ArrayList<>();
    /** 可滚动控件集合（用于区分固定按钮） */
    private final Set<AbstractWidget> scrollableLookup = new HashSet<>();
    /** 当前应禁用的控件（对应值为空时的「清空」按钮） */
    private final Set<AbstractWidget> disabledWidgets = new HashSet<>();
    /** 每槽最右侧的键位按钮 */
    private final Button[] keyButtons = new Button[VoxClientConfig.CUSTOM_TRIGGER_COUNT];

    /** 正在等待按键的槽位下标，-1 = 没有在监听 */
    private int listeningSlot = -1;

    private int scrollOffset;
    private int contentTotalH;
    private int scrollTop;
    private int scrollBottom;

    private record Scrollable(AbstractWidget widget, int virtualY) {}

    public VoxHotkeyScreen(@Nullable Screen parent) {
        super(Component.translatable("gui.playervox.hotkey.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        this.scrollables.clear();
        this.scrollableLookup.clear();
        this.disabledWidgets.clear();
        this.listeningSlot = -1;
        java.util.Arrays.fill(this.keyButtons, null);

        this.scrollTop = TOP;
        this.scrollBottom = this.height - BOTTOM_H;
        this.contentTotalH = VoxClientConfig.CUSTOM_TRIGGER_COUNT * ROW_H;

        int cx = this.width / 2;
        int contentLeft = cx - CONTENT_W / 2;
        int col1X = contentLeft + LABEL_W + TEXT_W + TEXT_GAP;
        int col2X = col1X + BTN_W + BTN_GAP;
        int col3X = col2X + BTN_W + BTN_GAP;
        int row1Offset = 1;
        int row2Offset = row1Offset + BTN_H + ROW_GAP;
        VoxClientConfig config = VoxClientConfig.get();

        for (int i = 0; i < VoxClientConfig.CUSTOM_TRIGGER_COUNT; i++) {
            final int index = i;
            int vy = i * ROW_H;

            // 第一行：trigger 选择 / 清空 / 键位（键位固定在最右侧一列）
            Button triggerSelect = Button.builder(
                            Component.translatable("gui.playervox.hotkey.select"),
                            b -> openScreen(new VoxTriggerSelectScreen(this, index)))
                    .pos(col1X, 0).size(BTN_W, BTN_H).build();
            addScrollable(triggerSelect, vy + row1Offset, false);

            Button triggerClear = Button.builder(
                            Component.translatable("gui.playervox.hotkey.clear"),
                            b -> {
                                VoxClientConfig cfg = VoxClientConfig.get();
                                cfg.clearCustomTrigger(index);
                                cfg.save();
                                disabledWidgets.add(b);
                                applyScroll();
                            })
                    .pos(col2X, 0).size(BTN_W, BTN_H).build();
            addScrollable(triggerClear, vy + row1Offset, config.getCustomTrigger(index).isEmpty());

            Button keyButton = Button.builder(keyButtonMessage(index), b -> {
                        this.listeningSlot = index;
                        refreshKeyButtons();
                    })
                    .pos(col3X, 0).size(BTN_W, BTN_H).build();
            this.keyButtons[index] = keyButton;
            addScrollable(keyButton, vy + row1Offset, false);

            // 第二行：触发条件（从背包选择 / 清空条件）
            Button itemPick = Button.builder(
                            Component.translatable("gui.playervox.hotkey.pick_item"),
                            b -> openScreen(new VoxItemSelectScreen(this, index)))
                    .pos(col1X, 0).size(BTN_W, BTN_H).build();
            addScrollable(itemPick, vy + row2Offset, false);

            Button itemClear = Button.builder(
                            Component.translatable("gui.playervox.hotkey.clear_condition"),
                            b -> {
                                VoxClientConfig cfg = VoxClientConfig.get();
                                cfg.clearRequireItem(index);
                                cfg.save();
                                disabledWidgets.add(b);
                                applyScroll();
                            })
                    .pos(col2X, 0).size(BTN_W, BTN_H).build();
            addScrollable(itemClear, vy + row2Offset, config.getRequireItem(index).isEmpty());
        }

        this.addRenderableWidget(Button.builder(
                        Component.translatable("gui.playervox.done"),
                        b -> openScreen(this.parent))
                .pos(cx - 60, this.height - 26).size(120, 20).build()
        );

        clampScroll();
        applyScroll();
    }

    // ── 滚动辅助 ──

    private void addScrollable(AbstractWidget widget, int virtualY, boolean startDisabled) {
        this.addRenderableWidget(widget);
        this.scrollables.add(new Scrollable(widget, virtualY));
        this.scrollableLookup.add(widget);
        if (startDisabled) this.disabledWidgets.add(widget);
    }

    /** 把虚拟 Y 映射到屏幕 Y，并同步可见 / 可用状态 */
    private void applyScroll() {
        for (Scrollable scrollable : scrollables) {
            AbstractWidget widget = scrollable.widget();
            int screenY = scrollTop + scrollable.virtualY() - scrollOffset;
            widget.setY(screenY);
            boolean inView = screenY + widget.getHeight() > scrollTop && screenY < scrollBottom;
            widget.visible = inView;
            widget.active = inView && !disabledWidgets.contains(widget);
        }
    }

    private void clampScroll() {
        int visibleH = this.scrollBottom - this.scrollTop;
        int maxScroll = Math.max(0, contentTotalH - visibleH);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));
    }

    private void openScreen(@Nullable Screen screen) {
        if (this.minecraft != null) {
            this.minecraft.setScreen(screen);
        }
    }

    // ── 键位绑定 ──

    /** 键位按钮显示文本：未绑定时显示「未绑定」，监听时用 > 键名 < 高亮 */
    private Component keyButtonMessage(int index) {
        KeyMapping mapping = VoxKeyBindings.CUSTOM_TRIGGERS[index];
        String keyText = mapping.isUnbound()
                ? Component.translatable("gui.playervox.hotkey.unbound").getString()
                : mapping.getTranslatedKeyMessage().getString();
        if (this.listeningSlot == index) {
            keyText = this.font.plainSubstrByWidth(keyText, BTN_W - 22);
            return Component.literal("> ")
                    .append(Component.literal(keyText).withStyle(ChatFormatting.WHITE, ChatFormatting.UNDERLINE))
                    .append(" <").withStyle(ChatFormatting.YELLOW);
        }
        keyText = this.font.plainSubstrByWidth(keyText, BTN_W - 8);
        return Component.literal(keyText);
    }

    private void refreshKeyButtons() {
        for (int i = 0; i < this.keyButtons.length; i++) {
            if (this.keyButtons[i] != null) {
                this.keyButtons[i].setMessage(keyButtonMessage(i));
            }
        }
    }

    /** 应用一个键位：更新 KeyMapping + 写入客户端配置并保存 */
    private void applyKeyBinding(int index, InputConstants.Key key) {
        KeyMapping mapping = VoxKeyBindings.CUSTOM_TRIGGERS[index];
        mapping.setKey(key);
        KeyMapping.resetMapping();
        // 清掉排队中的点击，避免关闭界面后补触发
        while (mapping.consumeClick()) {
            // ignore
        }
        VoxClientConfig config = VoxClientConfig.get();
        config.setCustomTriggerKey(index, key.equals(InputConstants.UNKNOWN) ? "" : key.getName());
        config.save();
        this.listeningSlot = -1;
        refreshKeyButtons();
    }

    // ── 输入 ──

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (mouseY >= scrollTop && mouseY <= scrollBottom) {
            scrollOffset -= (int) Math.round(delta * SCROLL_STEP);
            clampScroll();
            applyScroll();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.listeningSlot >= 0) {
            InputConstants.Key key = keyCode == GLFW.GLFW_KEY_ESCAPE
                    ? InputConstants.UNKNOWN
                    : InputConstants.getKey(keyCode, scanCode);
            applyKeyBinding(this.listeningSlot, key);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.listeningSlot >= 0) {
            applyKeyBinding(this.listeningSlot, InputConstants.Type.MOUSE.getOrCreate(button));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    // ── 渲染 ──

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics);

        int cx = this.width / 2;
        String packId = VoxClientState.getSelectedPackId();
        List<String> available = VoxClientState.getTriggerNames(packId);

        // 标题 + 状态提示（固定）
        graphics.drawCenteredString(this.font, this.title, cx, 8, 0xFFFFFF);
        Component hint;
        int hintColor;
        if (packId == null || packId.isEmpty()) {
            hint = Component.translatable("gui.playervox.hotkey.no_pack_hint");
            hintColor = 0xFF8855;
        } else if (available.isEmpty()) {
            hint = Component.translatable("gui.playervox.hotkey.empty_list");
            hintColor = 0xFF8855;
        } else {
            hint = Component.translatable("gui.playervox.hotkey.current_pack", packId);
            hintColor = 0xAAAAAA;
        }
        graphics.drawCenteredString(this.font, hint, cx, 22, hintColor);

        // ── 可滚动区域 ──
        graphics.enableScissor(0, scrollTop, this.width, scrollBottom);
        renderRows(graphics, available);
        for (Scrollable scrollable : scrollables) {
            AbstractWidget widget = scrollable.widget();
            if (widget.visible) {
                widget.render(graphics, mouseX, mouseY, partialTick);
            }
        }
        renderScrollbar(graphics);
        graphics.disableScissor();

        // ── 固定底部 ──
        for (var renderable : this.renderables) {
            if (renderable instanceof AbstractWidget widget && !scrollableLookup.contains(widget)) {
                widget.render(graphics, mouseX, mouseY, partialTick);
            }
        }
        String keyHint = Component.translatable("gui.playervox.hotkey.key_hint").getString();
        keyHint = this.font.plainSubstrByWidth(keyHint, Math.max(40, cx - 66));
        graphics.drawString(this.font, keyHint, 6, this.height - 18, 0x808080, false);
    }

    private void renderRows(GuiGraphics graphics, List<String> available) {
        VoxClientConfig config = VoxClientConfig.get();

        int contentLeft = this.width / 2 - CONTENT_W / 2;
        int labelX = contentLeft;
        int valueX = contentLeft + LABEL_W;

        for (int i = 0; i < VoxClientConfig.CUSTOM_TRIGGER_COUNT; i++) {
            int rowY = scrollTop + i * ROW_H - scrollOffset;
            if (rowY + ROW_H < scrollTop || rowY > scrollBottom) continue;

            // 第一行：序号 + trigger 名（键位在右侧按钮列里显示）
            graphics.drawString(this.font, (i + 1) + ".", labelX, rowY + 5, 0xAAAAAA, false);

            String triggerName = config.getCustomTrigger(i);
            String triggerText;
            int triggerColor;
            if (triggerName.isEmpty()) {
                triggerText = Component.translatable("gui.playervox.hotkey.unset").getString();
                triggerColor = 0x777777;
            } else if (!available.contains(triggerName)) {
                // 已绑定但当前语音包里没有：红字提示（按键时会给出 actionbar 提示）
                triggerText = triggerName;
                triggerColor = 0xFF5555;
            } else {
                triggerText = triggerName;
                triggerColor = 0x55FF55;
            }
            triggerText = this.font.plainSubstrByWidth(triggerText, TEXT_W);
            graphics.drawString(this.font, triggerText, valueX, rowY + 5, triggerColor, false);

            // 第二行：触发条件
            String condLabel = this.font.plainSubstrByWidth(
                    Component.translatable("gui.playervox.hotkey.require_item").getString(), LABEL_W);
            graphics.drawString(this.font, condLabel, labelX, rowY + 24, 0xE0E0E0, false);

            String requireItem = config.getRequireItem(i);
            boolean unlimited = requireItem.isEmpty();
            String condText = unlimited
                    ? Component.translatable("gui.playervox.hotkey.condition_none").getString()
                    : requireItem;
            condText = this.font.plainSubstrByWidth(condText, TEXT_W);
            graphics.drawString(this.font, condText, valueX, rowY + 24,
                    unlimited ? 0x777777 : 0xFFD070, false);
        }
    }

    private void renderScrollbar(GuiGraphics graphics) {
        int visibleH = scrollBottom - scrollTop;
        if (contentTotalH <= visibleH) return;

        int maxScroll = contentTotalH - visibleH;
        int barX = this.width - 6;
        int thumbH = Math.max(10, visibleH * visibleH / contentTotalH);
        int thumbY = scrollTop + (int) ((long) scrollOffset * (visibleH - thumbH) / maxScroll);
        graphics.fill(barX, scrollTop, barX + 3, scrollBottom, 0x44FFFFFF);
        graphics.fill(barX, thumbY, barX + 3, thumbY + thumbH, 0xAAFFFFFF);
    }

    @Override
    public void onClose() {
        openScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
