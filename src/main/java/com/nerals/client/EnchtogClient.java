package com.nerals.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.nerals.EnchantmentController;
import com.nerals.Enchtog;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.lwjgl.glfw.GLFW;

@Mod(value = Enchtog.MOD_ID, dist = Dist.CLIENT)
public final class EnchtogClient {
    private final KeyMapping openScreen = new KeyMapping("key.ench-tag.open_screen",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.ench-tag");

    public EnchtogClient(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent event) -> event.register(openScreen));
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
        NeoForge.EVENT_BUS.addListener(EnchtogClient::addTooltip);
    }

    private void onClientTick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        while (openScreen.consumeClick()) {
            if (client.player == null || client.screen != null || client.player.isSpectator()) {
                continue;
            }

            ItemStack held = client.player.getMainHandItem();
            if (EnchantmentController.canOpen(held)) {
                client.setScreen(new EnchantmentToggleScreen(client.player));
            } else if (!EnchantmentController.active(held).isEmpty()) {
                client.player.displayClientMessage(Component.translatable("message.ench-tag.controller_not_applied")
                        .withStyle(ChatFormatting.RED), true);
            }
        }
    }

    private static void addTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        var lines = event.getToolTip();
        if (lines.isEmpty() || !EnchantmentController.isApplied(stack)) {
            return;
        }
        boolean netherite = EnchantmentController.isNetherite(stack);
        lines.add(1, Component.translatable(netherite
                ? "tooltip.ench-tag.netherite_applied" : "tooltip.ench-tag.controller_applied")
                .withStyle(netherite ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.YELLOW));

        var player = event.getEntity();
        if (player == null) {
            return;
        }
        var active = EnchantmentController.active(stack);
        int index = 2;
        for (var entry : EnchantmentController.disabled(stack, player.registryAccess()).entrySet()) {
            if (active.getLevel(entry.getKey()) == 0) {
                lines.add(index++, Enchantment.getFullname(entry.getKey(), entry.getIntValue()).copy()
                        .append(Component.literal(" <").withStyle(ChatFormatting.GOLD))
                        .append(Component.translatable("enchantment.disabled").withStyle(ChatFormatting.WHITE))
                        .append(Component.literal(">").withStyle(ChatFormatting.GOLD)));
            }
        }
    }
}
