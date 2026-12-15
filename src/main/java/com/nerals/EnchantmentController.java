package com.nerals;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;

public final class EnchantmentController {
    // Preserve the original keys and id/lvl format in Minecraft's custom_data component.
    private static final String APPLIED = "ench-tag:controller_applied";
    private static final String DISABLED = "ench-tag:disabled_enchantments";
    private static final String NETHERITE = "ench_tog:netherite_controller";
    private static final String ORIGINAL_LEVELS = "ench_tog:original_levels";

    private EnchantmentController() {}

    static void apply(ItemStack stack, boolean netherite) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putBoolean(APPLIED, true);
            if (netherite) {
                tag.putBoolean(NETHERITE, true);
            }
        });
    }

    public static boolean isApplied(ItemStack stack) {
        CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        return data.contains(APPLIED) && data.copyTag().getBoolean(APPLIED);
    }

    public static boolean isNetherite(ItemStack stack) {
        CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        return data.contains(NETHERITE) && data.copyTag().getBoolean(NETHERITE);
    }

    // At full strength the item itself is the source of truth. Only reduced levels
    // need a saved ceiling, which remains in place while the enchantment is off.
    public static final class LevelLimits {
        private final CompoundTag levels;

        public LevelLimits(ItemStack stack) {
            CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
            levels = data.contains(ORIGINAL_LEVELS) ? data.copyTag().getCompound(ORIGINAL_LEVELS) : new CompoundTag();
        }

        public int maximum(Holder<Enchantment> enchantment, int current) {
            String id = enchantment.unwrapKey().orElseThrow().location().toString();
            return Math.max(current, levels.getInt(id));
        }
    }

    static void adjustLevel(ItemStack stack, Holder<Enchantment> enchantment, boolean increase) {
        if (!isApplied(stack) || !isNetherite(stack)) {
            return;
        }
        ItemEnchantments active = active(stack);
        int current = active.getLevel(enchantment);
        if (current == 0) {
            return;
        }
        int maximum = new LevelLimits(stack).maximum(enchantment, current);
        int next = current + (increase ? 1 : -1);
        if (next < 1 || next > maximum) {
            return;
        }

        var updated = new ItemEnchantments.Mutable(active);
        updated.set(enchantment, next);
        EnchantmentHelper.setEnchantments(stack, updated.toImmutable());
        String id = enchantment.unwrapKey().orElseThrow().location().toString();
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            CompoundTag limits = tag.getCompound(ORIGINAL_LEVELS);
            if (next < maximum) {
                limits.putInt(id, maximum);
            } else {
                limits.remove(id);
            }
            if (limits.isEmpty()) {
                tag.remove(ORIGINAL_LEVELS);
            } else {
                tag.put(ORIGINAL_LEVELS, limits);
            }
        });
    }

    public static boolean canOpen(ItemStack stack) {
        return !stack.isEmpty() && isApplied(stack)
                && (!active(stack).isEmpty() || !disabledTags(stack).isEmpty());
    }

    public static ItemEnchantments active(ItemStack stack) {
        // Enchanted books use stored_enchantments instead of enchantments.
        return EnchantmentHelper.getEnchantmentsForCrafting(stack);
    }

    private static ListTag disabledTags(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .copyTag().getList(DISABLED, Tag.TAG_COMPOUND);
    }

    public static ItemEnchantments disabled(ItemStack stack, RegistryAccess registries) {
        var registry = registries.registryOrThrow(Registries.ENCHANTMENT);
        var result = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        for (Tag tag : disabledTags(stack)) {
            CompoundTag entry = (CompoundTag) tag;
            ResourceLocation id = ResourceLocation.tryParse(entry.getString("id"));
            int level = entry.getShort("lvl");
            if (id != null && level > 0) {
                registry.getHolder(ResourceKey.create(Registries.ENCHANTMENT, id))
                        .ifPresent(holder -> result.upgrade(holder, level));
            }
        }
        return result.toImmutable();
    }

    static void setEnabled(ItemStack stack, Holder<Enchantment> enchantment, boolean enable) {
        if (!isApplied(stack) || (enchantment.is(EnchantmentTags.CURSE) && !isNetherite(stack))) {
            return;
        }

        String id = enchantment.unwrapKey().orElseThrow().location().toString();
        ItemEnchantments active = active(stack);
        int level = active.getLevel(enchantment);
        if (enable == (level > 0)) {
            return;
        }

        // Change just this entry, keeping data for enchantments absent from the current registry.
        ListTag disabled = disabledTags(stack);
        for (int i = disabled.size() - 1; i >= 0; i--) {
            CompoundTag entry = disabled.getCompound(i);
            if (id.equals(entry.getString("id"))) {
                level = Math.max(level, entry.getShort("lvl"));
                disabled.remove(i);
            }
        }
        if (level <= 0) {
            return;
        }
        if (!enable) {
            CompoundTag entry = new CompoundTag();
            entry.putString("id", id);
            entry.putShort("lvl", (short) level);
            disabled.add(entry);
        }

        var updated = new ItemEnchantments.Mutable(active);
        updated.set(enchantment, enable ? level : 0);
        EnchantmentHelper.setEnchantments(stack, updated.toImmutable());
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (disabled.isEmpty()) {
                tag.remove(DISABLED);
            } else {
                tag.put(DISABLED, disabled);
            }
        });
    }
}
