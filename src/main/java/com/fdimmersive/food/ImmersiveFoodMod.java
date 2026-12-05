package com.fdimmersive.food;

import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Addon for Farmer's Delight: replaces the eating animation of five dishes. Registers no items of its own. */
@Mod(ImmersiveFoodMod.MODID)
public class ImmersiveFoodMod {
    public static final String MODID = "fdimmersivefood";

    @Mod.EventBusSubscriber(modid = MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Events {
        /** Stretches eating to the length of the animation (both on the client and on the server). */
        @SubscribeEvent
        public static void onUseStart(LivingEntityUseItemEvent.Start event) {
            FoodType type = FoodType.fromStack(event.getItem());
            if (type != null) event.setDuration(type.useTicks);
        }
    }
}
