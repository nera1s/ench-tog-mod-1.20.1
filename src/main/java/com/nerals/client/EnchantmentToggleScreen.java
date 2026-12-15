package com.nerals.client;

import com.nerals.EnchantmentController;
import com.nerals.Enchtog;
import com.nerals.ToggleEnchantmentPayload;
import com.nerals.ToggleEnchantmentPayload.Action;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.network.PacketDistributor;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

final class EnchantmentToggleScreen extends Screen {
    private static final int ROW_HEIGHT = 24;
    private static final int HEADER = 31;
    private static final int FOOTER = 37;
    private static final int TOGGLE_WIDTH = 48;
    private static final Component LOCKED = Component.translatable("screen.ench-tag.cannot_toggle");

    private final int slot;
    private final boolean netherite;
    private final ItemStack icon;
    private final List<Row> visible = new ArrayList<>();
    private ItemStack snapshot;
    private List<Holder<Enchantment>> rows = List.of();
    private ItemEnchantments active;
    private ItemEnchantments disabled;
    private EnchantmentController.LevelLimits limits;
    private EnchantmentScroll scroll;
    private int left;
    private int right;

    EnchantmentToggleScreen(Player player) {
        super(Component.translatable("screen.ench-tag.title"));
        slot = player.getInventory().selected;
        netherite = EnchantmentController.isNetherite(player.getMainHandItem());
        icon = (netherite ? Enchtog.NETHERITE_CONTROLLER : Enchtog.CONTROLLER).toStack();
        readItem(player);
    }

    private void readItem(Player player) {
        snapshot = player.getMainHandItem().copy();
        active = EnchantmentController.active(snapshot);
        disabled = EnchantmentController.disabled(snapshot, player.registryAccess());
        limits = new EnchantmentController.LevelLimits(snapshot);
        // Keep the order stable as enchantments move between lists.
        var enchantments = new LinkedHashSet<>(active.keySet());
        enchantments.addAll(disabled.keySet());
        if (rows.size() != enchantments.size() || !enchantments.containsAll(rows)) {
            rows = List.copyOf(enchantments);
        }
    }

    @Override
    protected void init() {
        int count = Math.max(1, Math.min(rows.size(), (height - HEADER - FOOTER - 16) / ROW_HEIGHT));
        int track = count * ROW_HEIGHT;
        int top = (height - HEADER - FOOTER - track) / 2 + HEADER;
        left = Math.max(8, (width - 440) / 2);
        right = width - left;
        scroll = new EnchantmentScroll(right - 16, top, track, count, rows.size(),
                scroll == null ? 0 : scroll.firstRow());
        visible.clear();
        for (int i = 0; i < Math.min(rows.size(), count); i++) {
            visible.add(new Row(top + i * ROW_HEIGHT + 2));
        }
        updateRows();
        addRenderableWidget(Button.builder(Component.translatable("screen.ench-tag.save_and_exit"),
                button -> onClose()).bounds(width / 2 - 90, top + track + 8, 180, 20).build());
    }

    private void updateRows() {
        for (int i = 0; i < visible.size(); i++) {
            visible.get(i).bind(rows.get(scroll.firstRow() + i));
        }
    }

    private final class Row {
        private final int y;
        private final Button toggle;
        private final Button lower;
        private final Button raise;
        private Holder<Enchantment> enchantment;
        private boolean enabled;
        private String name;
        private String label;
        private String levels;

        Row(int y) {
            this.y = y;
            int x = scroll.left - 4 - TOGGLE_WIDTH;
            lower = netherite ? stepButton(x - 94, "-", "screen.ench-tag.lower", Action.LOWER) : null;
            raise = netherite ? stepButton(x - 26, "+", "screen.ench-tag.raise", Action.RAISE) : null;
            toggle = addRenderableWidget(Button.builder(Component.empty(),
                    b -> send(enabled ? Action.DISABLE : Action.ENABLE)).bounds(x, y, TOGGLE_WIDTH, 20).build());
        }

        private Button stepButton(int x, String symbol, String hint, Action action) {
            Button button = addRenderableWidget(Button.builder(Component.literal(symbol), b -> send(action))
                    .tooltip(Tooltip.create(Component.translatable(hint))).bounds(x, y, 20, 20).build());
            button.setTooltipDelay(Duration.ofMillis(600));
            return button;
        }

        private void send(Action action) {
            PacketDistributor.sendToServer(new ToggleEnchantmentPayload(slot,
                    enchantment.unwrapKey().orElseThrow().location(), action));
        }

        void bind(Holder<Enchantment> holder) {
            enchantment = holder;
            enabled = active.getLevel(holder) > 0;
            int level = (enabled ? active : disabled).getLevel(holder);
            toggle.visible = netherite || !holder.is(EnchantmentTags.CURSE);
            toggle.setMessage(Component.translatable(enabled ? "screen.ench-tag.button.off" : "screen.ench-tag.button.on"));
            int end = toggle.visible ? toggle.getX() : scroll.left - 4 - font.width(LOCKED);
            if (netherite) {
                int maximum = limits.maximum(holder, level);
                lower.active = enabled && level > 1;
                raise.active = enabled && level < maximum;
                levels = level + "/" + maximum;
                end = lower.getX();
            }
            name = (netherite ? holder.value().description() : Enchantment.getFullname(holder, level)).getString();
            int available = end - left - 18;
            label = font.width(name) <= available ? name : font.plainSubstrByWidth(name, available - font.width("...")) + "...";
        }

        void draw(GuiGraphics graphics, int mouseX, int mouseY) {
            int textY = y + (20 - font.lineHeight) / 2;
            int color = !toggle.visible ? 0xAAAAAA : (enabled ? 0x80F0AC : 0xFF8585);
            graphics.drawString(font, label, left + 10, textY, color);
            if (netherite) {
                graphics.drawCenteredString(font, levels, lower.getX() + 44, textY, enabled ? 0xFFFFFF : 0xAAAAAA);
            } else if (!toggle.visible) {
                graphics.drawString(font, LOCKED, scroll.left - 4 - font.width(LOCKED), textY, 0xFF8585);
            }
            if (!label.equals(name) && mouseX >= left + 10 && mouseX < left + 10 + font.width(label)
                    && mouseY >= y && mouseY < y + 20) {
                setTooltipForNextRenderPass(Component.literal(name));
            }
        }
    }

    @Override
    public void tick() {
        Player player = minecraft.player;
        if (player == null || player.getInventory().selected != slot) {
            onClose();
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (ItemStack.isSameItemSameComponents(snapshot, held)) {
            return;
        }
        if (!held.is(snapshot.getItem()) || !EnchantmentController.canOpen(held)
                || netherite != EnchantmentController.isNetherite(held)) {
            onClose();
            return;
        }
        int previousSize = rows.size();
        readItem(player);
        if (rows.size() != previousSize) {
            rebuildWidgets();
        } else {
            updateRows();
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        int top = scroll.top - HEADER;
        int bottom = scroll.top + scroll.height + FOOTER;
        int accent = netherite ? 0xFFE694FF : 0xFF6EDFD0;
        graphics.fill(left, top, right, bottom, 0xEB12101D);
        graphics.fill(left, top, right, top + 1, accent);
        graphics.renderItem(icon, left + 8, top + 7);
        graphics.drawString(font, title, left + 30, top + 11, 0xFFFFFF);
        for (int y = scroll.top; y < scroll.top + scroll.height; y += ROW_HEIGHT * 2) {
            graphics.fill(left + 4, y, scroll.left - 2, y + ROW_HEIGHT, 0x0FFFFFFF);
        }
        if (scroll.visible()) {
            int x = scroll.left + 2;
            int y = scroll.thumbTop();
            graphics.fill(x, scroll.top, x + 8, scroll.top + scroll.height, 0xFF383544);
            int color = scroll.dragging() || scroll.contains(mouseX, mouseY) ? 0xFFFFFFFF : accent;
            graphics.fill(x, y, x + 8, y + scroll.thumbHeight, color);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        if (rows.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable("screen.ench-tag.no_enchantments"),
                    width / 2, scroll.top + 7, 0xFFFFFF);
        }
        for (Row row : visible) {
            row.draw(graphics, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && scroll.press(x, y)) {
            setFocused(null);
            setDragging(true);
            updateRows();
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (button == 0 && scroll.dragging()) {
            int previous = scroll.firstRow();
            scroll.drag(y);
            if (previous != scroll.firstRow()) {
                updateRows();
            }
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button == 0 && scroll.dragging()) {
            scroll.release();
            setDragging(false);
            return true;
        }
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!scroll.visible() || vertical == 0) {
            return false;
        }
        scroll.wheel(vertical);
        setFocused(null);
        updateRows();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
