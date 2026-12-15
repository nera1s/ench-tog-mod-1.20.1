package com.nerals;

import io.netty.buffer.Unpooled;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.testframework.junit.EphemeralTestServerProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(EphemeralTestServerProvider.class)
class EnchantmentControllerTest {
    @Test
    void canReopenAfterDisablingEverythingAndRestoreOriginalLevels(MinecraftServer server) {
        var access = server.registryAccess();
        var registry = access.registryOrThrow(Registries.ENCHANTMENT);
        var sharpness = registry.getHolderOrThrow(Enchantments.SHARPNESS);
        var mending = registry.getHolderOrThrow(Enchantments.MENDING);
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(sharpness, 4);
        sword.enchant(mending, 1);
        CustomData.update(DataComponents.CUSTOM_DATA, sword, data -> data.putString("other_mod", "keep"));
        EnchantmentController.apply(sword, false);

        assertTrue(EnchantmentController.canOpen(sword));
        EnchantmentController.setEnabled(sword, sharpness, false);
        assertEquals(1, EnchantmentController.active(sword).getLevel(mending));
        EnchantmentController.setEnabled(sword, mending, false);
        assertTrue(EnchantmentController.active(sword).isEmpty());

        ItemStack saved = ItemStack.parse(access, sword.save(access)).orElseThrow();
        assertTrue(EnchantmentController.canOpen(saved));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), access, ConnectionType.NEOFORGE);
        try {
            ItemStack.STREAM_CODEC.encode(buffer, saved);
            ItemStack clientCopy = ItemStack.STREAM_CODEC.decode(buffer);
            assertTrue(EnchantmentController.canOpen(clientCopy));
            var disabled = EnchantmentController.disabled(clientCopy, access);
            assertEquals(2, disabled.size());
            assertEquals(4, disabled.getLevel(sharpness));
            assertEquals(1, disabled.getLevel(mending));
        } finally {
            buffer.release();
        }

        EnchantmentController.setEnabled(saved, sharpness, true);
        assertEquals(1, EnchantmentController.disabled(saved, access).size());
        EnchantmentController.setEnabled(saved, mending, true);
        assertEquals(4, EnchantmentController.active(saved).getLevel(sharpness));
        assertEquals(1, EnchantmentController.active(saved).getLevel(mending));
        assertTrue(EnchantmentController.disabled(saved, access).isEmpty());
        assertEquals("keep", saved.get(DataComponents.CUSTOM_DATA).copyTag().getString("other_mod"));
    }

    @Test
    void singleDataPackEnchantmentCanBeRestored(MinecraftServer server) {
        var access = server.registryAccess();
        var key = ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.parse("test_pack:example"));
        var enchantment = access.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key);
        ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
        pickaxe.enchant(enchantment, 3);
        EnchantmentController.apply(pickaxe, false);
        EnchantmentController.setEnabled(pickaxe, enchantment, false);

        assertTrue(EnchantmentController.active(pickaxe).isEmpty());
        assertTrue(EnchantmentController.canOpen(pickaxe));
        assertEquals(3, EnchantmentController.disabled(pickaxe, access).getLevel(enchantment));
        EnchantmentController.setEnabled(pickaxe, enchantment, true);
        assertEquals(3, EnchantmentController.active(pickaxe).getLevel(enchantment));
    }

    @Test
    void rejectsMissingControllerCursesAndUnownedEnchantments(MinecraftServer server) {
        var registry = server.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        var curse = registry.getHolderOrThrow(Enchantments.VANISHING_CURSE);
        var sharpness = registry.getHolderOrThrow(Enchantments.SHARPNESS);
        var mending = registry.getHolderOrThrow(Enchantments.MENDING);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.enchant(sharpness, 2);
        sword.enchant(curse, 1);
        assertFalse(EnchantmentController.canOpen(sword));
        EnchantmentController.setEnabled(sword, sharpness, false);
        assertEquals(2, EnchantmentController.active(sword).getLevel(sharpness));

        EnchantmentController.apply(sword, false);
        EnchantmentController.setEnabled(sword, curse, false);
        EnchantmentController.setEnabled(sword, mending, true);
        assertEquals(1, EnchantmentController.active(sword).getLevel(curse));
        assertEquals(0, EnchantmentController.active(sword).getLevel(mending));
        assertTrue(EnchantmentController.disabled(sword, server.registryAccess()).isEmpty());
    }

    @Test
    void bookUsesStoredEnchantmentsAndIgnoresRepeatedRequests(MinecraftServer server) {
        var efficiency = server.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(Enchantments.EFFICIENCY);
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        book.enchant(efficiency, 5);
        EnchantmentController.apply(book, false);
        EnchantmentController.setEnabled(book, efficiency, false);
        EnchantmentController.setEnabled(book, efficiency, false);
        assertTrue(EnchantmentController.canOpen(book));
        assertTrue(book.get(DataComponents.STORED_ENCHANTMENTS).isEmpty());
        EnchantmentController.setEnabled(book, efficiency, true);
        EnchantmentController.setEnabled(book, efficiency, true);
        assertEquals(5, book.get(DataComponents.STORED_ENCHANTMENTS).getLevel(efficiency));
        assertTrue(book.getTagEnchantments().isEmpty());
    }

    @Test
    void recipeAndAnvilWorkOnUnenchantedItems(MinecraftServer server) {
        var recipe = server.getRecipeManager().byKey(
                ResourceLocation.fromNamespaceAndPath(Enchtog.MOD_ID, "enchantment_controller")).orElseThrow();
        var controller = recipe.value().getResultItem(server.registryAccess());
        assertTrue(controller.is(Enchtog.CONTROLLER.get()));
        assertEquals(1, controller.getMaxStackSize());

        var left = new ItemStack(Items.STONE);
        var event = new AnvilUpdateEvent(left, controller, null, 0, null);
        NeoForge.EVENT_BUS.post(event);
        assertEquals(10, event.getCost());
        assertEquals(1, event.getMaterialCost());
        assertTrue(event.getOutput().is(Items.STONE));
        assertTrue(EnchantmentController.isApplied(event.getOutput()));
        assertFalse(EnchantmentController.canOpen(event.getOutput()));
        assertFalse(EnchantmentController.isApplied(left));
        assertEquals(1, controller.getCount());
    }

    @Test
    void netheriteRecipeAndDirectApplicationCostFifteen(MinecraftServer server) {
        var recipe = server.getRecipeManager().byKey(
                ResourceLocation.fromNamespaceAndPath(Enchtog.MOD_ID, "netherite_enchantment_controller"))
                .orElseThrow().value();
        var shaped = assertInstanceOf(ShapedRecipe.class, recipe);
        var ingot = new ItemStack(Items.NETHERITE_INGOT);
        var block = new ItemStack(Items.DIAMOND_BLOCK);
        var star = new ItemStack(Items.NETHER_STAR);
        var grid = CraftingInput.of(3, 3, List.of(ingot, block, ingot, block, star, block, ingot, block, ingot));
        assertTrue(shaped.matches(grid, server.overworld()));
        ItemStack controller = shaped.assemble(grid, server.registryAccess());
        assertTrue(controller.is(Enchtog.NETHERITE_CONTROLLER.get()));
        var event = new AnvilUpdateEvent(new ItemStack(Items.STONE), controller, null, 0, null);
        NeoForge.EVENT_BUS.post(event);
        assertEquals(15, event.getCost());
        assertEquals(1, event.getMaterialCost());
        assertTrue(EnchantmentController.isApplied(event.getOutput()));
        assertTrue(EnchantmentController.isNetherite(event.getOutput()));
    }

    @Test
    void upgradeKeepsDisabledEnchantmentsAndUnlocksCurses(MinecraftServer server) {
        var access = server.registryAccess();
        var registry = access.registryOrThrow(Registries.ENCHANTMENT);
        var sharpness = registry.getHolderOrThrow(Enchantments.SHARPNESS);
        var curse = registry.getHolderOrThrow(Enchantments.VANISHING_CURSE);
        var sword = new ItemStack(Items.IRON_SWORD);
        sword.enchant(sharpness, 3);
        sword.enchant(curse, 1);
        EnchantmentController.apply(sword, false);
        EnchantmentController.setEnabled(sword, sharpness, false);
        var upgrade = new AnvilUpdateEvent(sword, Enchtog.NETHERITE_CONTROLLER.toStack(), null, 0, null);
        NeoForge.EVENT_BUS.post(upgrade);
        assertEquals(15, upgrade.getCost());
        assertEquals(1, upgrade.getMaterialCost());
        assertFalse(EnchantmentController.isNetherite(sword));
        var upgraded = upgrade.getOutput();
        assertTrue(EnchantmentController.isNetherite(upgraded));
        assertEquals(3, EnchantmentController.disabled(upgraded, access).getLevel(sharpness));
        assertEquals(1, EnchantmentController.active(upgraded).getLevel(curse));
        EnchantmentController.setEnabled(upgraded, curse, false);
        assertTrue(EnchantmentController.active(upgraded).isEmpty());
        assertTrue(EnchantmentController.canOpen(upgraded));
        assertEquals(1, EnchantmentController.disabled(upgraded, access).getLevel(curse));
        EnchantmentController.setEnabled(upgraded, curse, true);
        assertEquals(1, EnchantmentController.active(upgraded).getLevel(curse));
        var downgrade = new AnvilUpdateEvent(upgraded, Enchtog.CONTROLLER.toStack(), null, 0, null);
        NeoForge.EVENT_BUS.post(downgrade);
        assertTrue(downgrade.getOutput().isEmpty());
    }

    @Test
    void levelBoundIsPerEnchantmentAndSurvivesToggleAndSave(MinecraftServer server) {
        var access = server.registryAccess();
        var registry = access.registryOrThrow(Registries.ENCHANTMENT);
        var sharpness = registry.getHolderOrThrow(Enchantments.SHARPNESS);
        var efficiency = registry.getHolderOrThrow(Enchantments.EFFICIENCY);
        var book = new ItemStack(Items.ENCHANTED_BOOK);
        book.enchant(sharpness, 3);
        book.enchant(efficiency, 5);
        EnchantmentController.apply(book, true);
        EnchantmentController.adjustLevel(book, sharpness, true);
        assertEquals(3, EnchantmentController.active(book).getLevel(sharpness));
        for (int i = 0; i < 6; i++) {
            EnchantmentController.adjustLevel(book, sharpness, false);
        }
        assertEquals(1, EnchantmentController.active(book).getLevel(sharpness));
        EnchantmentController.adjustLevel(book, efficiency, false);
        EnchantmentController.setEnabled(book, sharpness, false);
        EnchantmentController.adjustLevel(book, sharpness, true);
        assertEquals(0, EnchantmentController.active(book).getLevel(sharpness));

        var saved = ItemStack.parse(access, book.save(access)).orElseThrow();
        EnchantmentController.setEnabled(saved, sharpness, true);
        assertEquals(1, EnchantmentController.active(saved).getLevel(sharpness));
        for (int i = 0; i < 12; i++) {
            EnchantmentController.adjustLevel(saved, sharpness, true);
        }
        assertEquals(3, EnchantmentController.active(saved).getLevel(sharpness));
        assertEquals(4, EnchantmentController.active(saved).getLevel(efficiency));
        EnchantmentController.adjustLevel(saved, efficiency, true);
        assertEquals(5, EnchantmentController.active(saved).getLevel(efficiency));
    }

    @Test
    void levelRequestsCannotAddEnchantmentsOrBypassControllerTier(MinecraftServer server) {
        var registry = server.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        var sharpness = registry.getHolderOrThrow(Enchantments.SHARPNESS);
        var mending = registry.getHolderOrThrow(Enchantments.MENDING);
        var sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(sharpness, 3);
        EnchantmentController.adjustLevel(sword, sharpness, false);
        assertEquals(3, EnchantmentController.active(sword).getLevel(sharpness));
        EnchantmentController.apply(sword, false);
        EnchantmentController.adjustLevel(sword, sharpness, false);
        assertEquals(3, EnchantmentController.active(sword).getLevel(sharpness));
        EnchantmentController.apply(sword, true);
        EnchantmentController.adjustLevel(sword, mending, true);
        assertEquals(0, EnchantmentController.active(sword).getLevel(mending));
    }
}
