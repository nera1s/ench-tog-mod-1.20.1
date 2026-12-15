package com.nerals.client;

import com.nerals.EnchantmentController;
import com.nerals.ToggleEnchantmentPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

final class EnchantmentToggleScreen extends Screen {
    private static final int TOP = 30;
    private static final int ROW_HEIGHT = 25;
    private static final int BUTTON_WIDTH = 54;
    private static final Component LOCKED = Component.translatable("screen.ench-tag.cannot_toggle");

    private final int slot;
    private ItemStack snapshot;
    private List<Holder<Enchantment>> rows;
    private final List<Button> buttons = new ArrayList<>();
    private ItemEnchantments active;
    private ItemEnchantments disabled;
    private int firstRow;
    private int visibleRows;

    EnchantmentToggleScreen(Player player) {
        super(Component.translatable("screen.ench-tag.title"));
        slot = player.getInventory().selected;
        readItem(player);
    }

    private void readItem(Player player) {
        snapshot = player.getMainHandItem().copy();
        active = EnchantmentController.active(snapshot);
        disabled = EnchantmentController.disabled(snapshot, player.registryAccess());
        // Keep the order stable as enchantments move between lists.
        var enchantments = new LinkedHashSet<>(active.keySet());
        enchantments.addAll(disabled.keySet());
        if (rows == null || rows.size() != enchantments.size() || !enchantments.containsAll(rows)) {
            rows = List.copyOf(enchantments);
        }
    }

    @Override
    protected void init() {
        visibleRows = Math.max(1, (height - TOP - 40) / ROW_HEIGHT);
        firstRow = Mth.clamp(firstRow, 0, maxScroll());
        buttons.clear();
        for (int i = 0; i < Math.min(rows.size(), visibleRows); i++) {
            int row = i;
            buttons.add(addRenderableWidget(Button.builder(Component.empty(), button -> toggle(row))
                    .bounds(width - 20 - BUTTON_WIDTH, TOP + i * ROW_HEIGHT, BUTTON_WIDTH, 20).build()));
        }
        updateButtons();
        addRenderableWidget(Button.builder(Component.translatable("screen.ench-tag.save_and_exit"),
                button -> onClose()).bounds(width / 2 - 100, height - 35, 200, 20).build());
    }

    private void updateButtons() {
        for (int row = 0; row < buttons.size(); row++) {
            var enchantment = rows.get(firstRow + row);
            Button button = buttons.get(row);
            button.visible = !enchantment.is(EnchantmentTags.CURSE);
            button.setMessage(Component.translatable(active.getLevel(enchantment) > 0
                    ? "screen.ench-tag.button.off" : "screen.ench-tag.button.on"));
        }
    }

    private void toggle(int row) {
        var enchantment = rows.get(firstRow + row);
        if (!enchantment.is(EnchantmentTags.CURSE)) {
            PacketDistributor.sendToServer(new ToggleEnchantmentPayload(slot,
                    enchantment.unwrapKey().orElseThrow().location(), active.getLevel(enchantment) == 0));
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
        if (!held.is(snapshot.getItem()) || !EnchantmentController.canOpen(held)) {
            onClose();
            return;
        }
        int previousSize = rows.size();
        readItem(player);
        if (rows.size() != previousSize) {
            rebuildWidgets();
        } else {
            updateButtons();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        graphics.drawString(font, title, 10, 10, 0xFFFFFF);
        if (rows.isEmpty()) {
            graphics.drawCenteredString(font, Component.translatable("screen.ench-tag.no_enchantments"),
                    width / 2, height / 2, 0xFFFFFF);
        }
        for (int row = 0; row < buttons.size(); row++) {
            var enchantment = rows.get(firstRow + row);
            boolean enabled = active.getLevel(enchantment) > 0;
            int level = (enabled ? active : disabled).getLevel(enchantment);
            String name = Enchantment.getFullname(enchantment, level).getString();
            int y = TOP + row * ROW_HEIGHT + (20 - font.lineHeight) / 2;
            boolean curse = enchantment.is(EnchantmentTags.CURSE);
            int right = width - 20 - (curse ? font.width(LOCKED) : BUTTON_WIDTH);
            int color = curse ? 0xAAAAAA : (enabled ? 0x55FF55 : 0xFF5555);
            graphics.drawString(font, font.plainSubstrByWidth(name, right - 18), 10, y, color);
            if (curse) {
                graphics.drawString(font, LOCKED, right, y, 0xFF5555);
            }
        }
        if (maxScroll() > 0) {
            int track = visibleRows * ROW_HEIGHT;
            int thumb = Math.max(5, track * visibleRows / rows.size());
            int top = TOP + firstRow * (track - thumb) / maxScroll();
            graphics.fill(width - 10, TOP, width - 5, TOP + track, 0xFF555555);
            graphics.fill(width - 10, top, width - 5, top + thumb, 0xFFAAAAAA);
        }
    }

    private int maxScroll() {
        return Math.max(0, rows.size() - visibleRows);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (maxScroll() == 0 || vertical == 0) {
            return false;
        }
        firstRow = Mth.clamp(firstRow - (int) Math.signum(vertical), 0, maxScroll());
        setFocused(null);
        updateButtons();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
