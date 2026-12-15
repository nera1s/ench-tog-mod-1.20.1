package com.nerals;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ToggleEnchantmentPayload(int slot, ResourceLocation enchantment, boolean enable)
        implements CustomPacketPayload {
    private static final Type<ToggleEnchantmentPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Enchtog.MOD_ID, "toggle_enchantment"));
    private static final StreamCodec<ByteBuf, ToggleEnchantmentPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ToggleEnchantmentPayload::slot,
            ResourceLocation.STREAM_CODEC, ToggleEnchantmentPayload::enchantment,
            ByteBufCodecs.BOOL, ToggleEnchantmentPayload::enable,
            ToggleEnchantmentPayload::new);

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, ToggleEnchantmentPayload::handle);
    }

    private void handle(IPayloadContext context) {
        var player = context.player();
        if (player.isSpectator() || slot != player.getInventory().selected) {
            return;
        }

        // Only the server's copy of the held item determines the available levels.
        player.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(ResourceKey.create(Registries.ENCHANTMENT, enchantment))
                .ifPresent(holder -> EnchantmentController.setEnabled(player.getMainHandItem(), holder, enable));
        player.inventoryMenu.broadcastChanges();
    }

    @Override
    public Type<ToggleEnchantmentPayload> type() {
        return TYPE;
    }
}
