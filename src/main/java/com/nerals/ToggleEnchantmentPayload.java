package com.nerals;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ToggleEnchantmentPayload(int slot, ResourceLocation enchantment, Action action)
        implements CustomPacketPayload {
    public enum Action {
        ENABLE, DISABLE, LOWER, RAISE
    }

    private static final Type<ToggleEnchantmentPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Enchtog.MOD_ID, "toggle_enchantment"));
    private static final StreamCodec<FriendlyByteBuf, Action> ACTION_CODEC =
            StreamCodec.of(FriendlyByteBuf::writeEnum, buffer -> buffer.readEnum(Action.class));
    private static final StreamCodec<FriendlyByteBuf, ToggleEnchantmentPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ToggleEnchantmentPayload::slot,
            ResourceLocation.STREAM_CODEC, ToggleEnchantmentPayload::enchantment,
            ACTION_CODEC, ToggleEnchantmentPayload::action,
            ToggleEnchantmentPayload::new);

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToServer(TYPE, CODEC, ToggleEnchantmentPayload::handle);
    }

    private void handle(IPayloadContext context) {
        var player = context.player();
        if (player.isSpectator() || slot != player.getInventory().selected) {
            return;
        }

        // Only the server's copy of the held item determines the available levels.
        player.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(ResourceKey.create(Registries.ENCHANTMENT, enchantment))
                .ifPresent(holder -> {
                    var stack = player.getMainHandItem();
                    switch (action) {
                        case ENABLE, DISABLE -> EnchantmentController.setEnabled(stack, holder, action == Action.ENABLE);
                        case LOWER, RAISE -> EnchantmentController.adjustLevel(stack, holder, action == Action.RAISE);
                    }
                });
        player.inventoryMenu.broadcastChanges();
    }

    @Override
    public Type<ToggleEnchantmentPayload> type() {
        return TYPE;
    }
}
