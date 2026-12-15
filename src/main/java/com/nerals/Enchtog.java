package com.nerals;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Enchtog.MOD_ID)
public final class Enchtog {
    public static final String MOD_ID = "ench_tog";

    // FML requires an underscore in the mod id, but existing items use the original namespace.
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("ench-tog");
    public static final DeferredItem<Item> CONTROLLER = ITEMS.registerSimpleItem(
            "enchantment_controller", new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> NETHERITE_CONTROLLER = ITEMS.registerSimpleItem(
            "netherite_enchantment_controller", new Item.Properties().stacksTo(1));

    public Enchtog(IEventBus modBus) {
        ITEMS.register(modBus);
        DeferredRegister<CreativeModeTab> tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);
        tabs.register("ench_tag_group", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.ench-tog"))
                .icon(CONTROLLER::toStack)
                .displayItems((parameters, output) -> {
                    output.accept(CONTROLLER.get());
                    output.accept(NETHERITE_CONTROLLER.get());
                })
                .build());
        tabs.register(modBus);
        modBus.addListener(ToggleEnchantmentPayload::register);
        NeoForge.EVENT_BUS.addListener(Enchtog::applyController);
    }

    private static void applyController(AnvilUpdateEvent event) {
        boolean netherite = event.getRight().is(NETHERITE_CONTROLLER.get());
        if (event.getLeft().isEmpty() || (!netherite && !event.getRight().is(CONTROLLER.get()))) {
            return;
        }
        if (EnchantmentController.isApplied(event.getLeft())
                && (!netherite || EnchantmentController.isNetherite(event.getLeft()))) {
            event.setCanceled(true);
            return;
        }
        ItemStack result = event.getLeft().copy();
        EnchantmentController.apply(result, netherite);
        event.setOutput(result);
        event.setCost(netherite ? 15 : 10);
        event.setMaterialCost(1);
    }
}
