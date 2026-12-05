package com.fdimmersive.food.client;

import com.fdimmersive.food.FoodType;
import com.fdimmersive.food.ImmersiveFoodMod;
import com.fdimmersive.food.client.geo.BedrockAnimation;
import com.fdimmersive.food.client.geo.BedrockModel;
import com.fdimmersive.food.client.geo.GeoRenderer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import javax.annotation.Nullable;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Lazily loads the geo / animation JSON of each dish from the mod's assets (cleared on resource reload). */
public final class ModelCache {
    private static final Map<FoodType, Optional<BedrockModel>> MODELS = new EnumMap<>(FoodType.class);
    private static final Map<FoodType, Map<String, BedrockAnimation>> ANIMS = new EnumMap<>(FoodType.class);

    private ModelCache() {}

    public static void clear() {
        MODELS.clear();
        ANIMS.clear();
    }

    public static ResourceLocation texture(FoodType t) {
        return new ResourceLocation(ImmersiveFoodMod.MODID, "textures/item/" + t.id + ".png");
    }

    @Nullable
    public static BedrockModel model(FoodType t) {
        return MODELS.computeIfAbsent(t, k -> {
            try {
                return Optional.of(BedrockModel.parse(readJson(
                        new ResourceLocation(ImmersiveFoodMod.MODID, "geo/" + k.id + ".geo.json"))));
            } catch (Exception e) {
                LogUtils.getLogger().error("Could not load model for {}", k.id, e);
                return Optional.empty();
            }
        }).orElse(null);
    }

    @Nullable
    public static BedrockAnimation anim(FoodType t, String name) {
        return ANIMS.computeIfAbsent(t, k -> {
            Map<String, BedrockAnimation> map = new HashMap<>();
            try {
                JsonObject root = readJson(new ResourceLocation(ImmersiveFoodMod.MODID,
                        "animations/" + k.id + ".animation.json"));
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("animations").entrySet()) {
                    map.put(e.getKey(), BedrockAnimation.parse(e.getValue().getAsJsonObject()));
                }
            } catch (Exception e) {
                LogUtils.getLogger().error("Could not load animations for {}", k.id, e);
            }
            return map;
        }).get(name);
    }

    // ---------------------------------------------------------------- poses

    /** Animation layers for "food in hand, not eating yet" (plays the switch-in animation, then holds it). */
    public static List<GeoRenderer.Layer> idleLayers(FoodType t, float seconds) {
        List<GeoRenderer.Layer> l = new ArrayList<>(2);
        l.add(new GeoRenderer.Layer(anim(t, "eat"), 0));
        l.add(new GeoRenderer.Layer(anim(t, "switchin"), seconds));
        return l;
    }

    /** Animation layers while eating. */
    public static List<GeoRenderer.Layer> eatLayers(FoodType t, float seconds) {
        List<GeoRenderer.Layer> l = new ArrayList<>(2);
        BedrockAnimation in = anim(t, "switchin");
        if (in != null) l.add(new GeoRenderer.Layer(in, in.length));
        l.add(new GeoRenderer.Layer(anim(t, "eat"), seconds));
        return l;
    }

    /** Static pose used for inventory / dropped / third-person display. */
    public static List<GeoRenderer.Layer> displayLayers(FoodType t) {
        List<GeoRenderer.Layer> l = new ArrayList<>(2);
        l.add(new GeoRenderer.Layer(anim(t, "eat"), 0));
        BedrockAnimation in = anim(t, "switchin");
        if (in != null) l.add(new GeoRenderer.Layer(in, in.length));
        return l;
    }

    private static JsonObject readJson(ResourceLocation rl) throws Exception {
        Resource res = Minecraft.getInstance().getResourceManager().getResourceOrThrow(rl);
        try (Reader in = new InputStreamReader(res.open(), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        }
    }
}
