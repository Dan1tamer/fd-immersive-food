package com.fdimmersive.food;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * The Farmer's Delight dishes that get an immersive eating animation.
 * Timings come from the original animation files (animation "eat" + its sound_effects / timeline).
 */
public enum FoodType {
    HAMBURGER("hamburger", 70, new int[]{16, 36, 56}, false, new String[]{}),
    STUFFED_PUMPKIN("stuffed_pumpkin", 126, new int[]{22, 51, 80, 109}, false, new String[]{}),
    BONE_BROTH("bone_broth", 100, new int[]{27, 41, 55, 69}, true, new String[]{}),
    ROAST_CHICKEN("roast_chicken", 188, new int[]{29, 71, 92, 114, 141, 173}, false, new String[]{"kuaizi"}),
    HONEY_GLAZED_HAM("honey_glazed_ham", 188, new int[]{29, 71, 92, 114, 141, 173}, false, new String[]{"kuaizi"});

    public static final String TARGET_MOD = "farmersdelight";

    /** Item path inside Farmer's Delight, e.g. "hamburger" for farmersdelight:hamburger. */
    public final String id;
    /** Eating duration in ticks (replaces the item's own duration while the animation plays). */
    public final int useTicks;
    public final int[] biteTicks;
    public final boolean drink;
    public final String[] hiddenBones;

    FoodType(String id, int useTicks, int[] biteTicks, boolean drink, String[] hiddenBones) {
        this.id = id;
        this.useTicks = useTicks;
        this.biteTicks = biteTicks;
        this.drink = drink;
        this.hiddenBones = hiddenBones;
    }

    public boolean isBoneHidden(String bone) {
        for (String h : hiddenBones) {
            if (h.equals(bone)) return true;
        }
        return false;
    }

    public boolean isBiteTick(int elapsed) {
        for (int t : biteTicks) {
            if (t == elapsed) return true;
        }
        return false;
    }

    @Nullable
    public static FoodType fromStack(ItemStack stack) {
        if (stack.isEmpty()) return null;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (key == null || !key.getNamespace().equals(TARGET_MOD)) return null;
        for (FoodType t : values()) {
            if (t.id.equals(key.getPath())) return t;
        }
        return null;
    }
}
