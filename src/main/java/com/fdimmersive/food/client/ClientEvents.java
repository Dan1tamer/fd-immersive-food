package com.fdimmersive.food.client;

import com.fdimmersive.food.FoodType;
import com.fdimmersive.food.ImmersiveFoodMod;
import com.fdimmersive.food.client.geo.BedrockAnimation;
import com.fdimmersive.food.client.geo.BedrockModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

public final class ClientEvents {
    private ClientEvents() {}

    /** First-person position of the model's origin relative to the camera (blocks). Tweak to taste. */
    private static final double OFFSET_X = 0.0, OFFSET_Y = -0.78, OFFSET_Z = -1.5;

    private static Item lastMain = null;
    private static int heldTicks = 0;
    private static boolean wasEating = false;
    private static boolean ownSound = false;

    @Mod.EventBusSubscriber(modid = ImmersiveFoodMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void onRegisterReload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) manager -> ModelCache.clear());
        }
    }

    @Mod.EventBusSubscriber(modid = ImmersiveFoodMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBus {

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) {
                lastMain = null;
                heldTicks = 0;
                wasEating = false;
                return;
            }
            Item current = player.getMainHandItem().getItem();
            boolean eating = player.isUsingItem() && FoodType.fromStack(player.getUseItem()) != null;
            if (current != lastMain || (wasEating && !eating)) {
                lastMain = current;
                heldTicks = 0; // replays the "switch in" animation
            } else {
                heldTicks++;
            }
            wasEating = eating;
            playBiteSounds();
        }

        /** Vanilla chewing is muted (see onPlaySound); bites are played at the moments the animation defines. */
        private static void playBiteSounds() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            for (AbstractClientPlayer p : mc.level.players()) {
                if (!p.isUsingItem()) continue;
                FoodType t = FoodType.fromStack(p.getUseItem());
                if (t == null) continue;
                int elapsed = t.useTicks - p.getUseItemRemainingTicks();
                if (t.isBiteTick(elapsed)) {
                    ownSound = true;
                    try {
                        mc.level.playLocalSound(p.getX(), p.getEyeY(), p.getZ(),
                                t.drink ? SoundEvents.GENERIC_DRINK : SoundEvents.GENERIC_EAT, SoundSource.PLAYERS,
                                0.9F, 0.9F + mc.level.random.nextFloat() * 0.2F, false);
                    } finally {
                        ownSound = false;
                    }
                }
            }
        }

        @SubscribeEvent
        public static void onPlaySound(PlaySoundEvent event) {
            if (ownSound) return;
            SoundInstance sound = event.getSound();
            if (sound == null) return;
            if (!sound.getLocation().equals(SoundEvents.GENERIC_EAT.getLocation())
                    && !sound.getLocation().equals(SoundEvents.GENERIC_DRINK.getLocation())) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            for (AbstractClientPlayer p : mc.level.players()) {
                if (p.isUsingItem() && FoodType.fromStack(p.getUseItem()) != null
                        && p.distanceToSqr(sound.getX(), sound.getY(), sound.getZ()) < 9.0) {
                    event.setSound(null);
                    return;
                }
            }
        }

        @SubscribeEvent
        public static void onRenderHand(RenderHandEvent event) {
            ItemStack stack = event.getItemStack();
            FoodType type = FoodType.fromStack(stack);
            if (type == null) return;
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) return;

            InteractionHand hand = event.getHand();
            if (hand == InteractionHand.OFF_HAND && FoodType.fromStack(player.getMainHandItem()) != null) {
                event.setCanceled(true); // never draw two dishes at once
                return;
            }

            BedrockModel model = ModelCache.model(type);
            if (model == null) return; // fall back to vanilla rendering

            boolean eating = player.isUsingItem() && player.getUsedItemHand() == hand;
            float partial = event.getPartialTick();
            var layers = eating
                    ? ModelCache.eatLayers(type, (type.useTicks - player.getUseItemRemainingTicks() + partial) / 20.0F)
                    : ModelCache.idleLayers(type, (heldTicks + partial) / 20.0F);

            PoseStack ps = event.getPoseStack();
            ps.pushPose();
            ps.translate(OFFSET_X, OFFSET_Y, OFFSET_Z);
            ps.scale(1 / 16.0F, 1 / 16.0F, 1 / 16.0F);
            com.fdimmersive.food.client.geo.GeoRenderer.render(model, layers, ps, event.getMultiBufferSource(),
                    ModelCache.texture(type), player.getSkinTextureLocation(), isSlim(player),
                    bone -> type.isBoneHidden(bone.name), event.getPackedLight(), OverlayTexture.NO_OVERLAY);
            ps.popPose();
            event.setCanceled(true);
        }

        /** Small head movement that the original animations define on their "camera" bone. */
        @SubscribeEvent
        public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer player = mc.player;
            if (player == null || mc.options.getCameraType() != CameraType.FIRST_PERSON) return;
            if (!player.isUsingItem()) return;
            FoodType type = FoodType.fromStack(player.getUseItem());
            if (type == null) return;
            BedrockAnimation eat = ModelCache.anim(type, "eat");
            if (eat == null) return;
            float t = eat.clampTime((type.useTicks - player.getUseItemRemainingTicks() + (float) event.getPartialTick()) / 20.0F);
            float[] rot = eat.rawRotationDeg("camera", t);
            if (rot == null) return;
            event.setPitch(event.getPitch() + rot[0]);
            event.setYaw(event.getYaw() + rot[1]);
        }
    }

    private static boolean isSlim(LocalPlayer player) {
        return ((AbstractClientPlayer) player).getModelName().equals("slim");
    }
}
