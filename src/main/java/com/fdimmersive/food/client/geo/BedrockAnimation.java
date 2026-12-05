package com.fdimmersive.food.client.geo;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Bedrock animation (format 1.8): position / rotation / scale channels with linear + easing interpolation. */
public final class BedrockAnimation {
    public final float length;
    public final boolean loop;
    private final Map<String, Channel[]> bones = new HashMap<>(); // [position, rotation, scale]

    private static final class Channel {
        float[] times;
        float[][] pre, post;
        String[] easing;

        float[] sample(float t) {
            int n = times.length;
            if (t <= times[0]) return post[0];
            if (t >= times[n - 1]) return post[n - 1];
            int i = 0;
            while (i < n - 2 && t >= times[i + 1]) i++;
            float span = times[i + 1] - times[i];
            float f = span <= 0 ? 1 : (t - times[i]) / span;
            f = ease(easing[i], f);
            float[] a = post[i], b = pre[i + 1];
            return new float[]{a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f};
        }
    }

    private BedrockAnimation(float length, boolean loop) {
        this.length = length;
        this.loop = loop;
    }

    public static BedrockAnimation parse(JsonObject o) {
        float len = o.has("animation_length") ? o.get("animation_length").getAsFloat() : 0;
        boolean loop = o.has("loop") && o.get("loop").isJsonPrimitive()
                && o.get("loop").getAsJsonPrimitive().isBoolean() && o.get("loop").getAsBoolean();
        BedrockAnimation anim = new BedrockAnimation(len, loop);
        if (o.has("bones")) {
            for (Map.Entry<String, JsonElement> be : o.getAsJsonObject("bones").entrySet()) {
                JsonObject bo = be.getValue().getAsJsonObject();
                Channel[] ch = new Channel[3];
                ch[0] = channel(bo.get("position"));
                ch[1] = channel(bo.get("rotation"));
                ch[2] = channel(bo.get("scale"));
                anim.bones.put(be.getKey(), ch);
            }
        }
        return anim;
    }

    public float clampTime(float t) {
        if (length <= 0) return 0;
        if (loop) return t % length;
        return Math.max(0, Math.min(t, length));
    }

    /** Fills {@code out} (display space, model units) if the bone has a position channel. */
    public void position(String bone, float t, float[] out) {
        float[] v = raw(bone, 0, t);
        if (v == null) return;
        out[0] = -v[0];
        out[1] = v[1];
        out[2] = v[2];
    }

    /** Fills {@code out} (display space, radians) if the bone has a rotation channel. */
    public void rotation(String bone, float t, float[] out) {
        float[] v = raw(bone, 1, t);
        if (v == null) return;
        out[0] = (float) Math.toRadians(-v[0]);
        out[1] = (float) Math.toRadians(-v[1]);
        out[2] = (float) Math.toRadians(v[2]);
    }

    public void scale(String bone, float t, float[] out) {
        float[] v = raw(bone, 2, t);
        if (v == null) return;
        out[0] = v[0];
        out[1] = v[1];
        out[2] = v[2];
    }

    /** Rotation exactly as written in the file (degrees), or null. */
    public float[] rawRotationDeg(String bone, float t) {
        return raw(bone, 1, t);
    }

    private float[] raw(String bone, int channel, float t) {
        Channel[] ch = bones.get(bone);
        if (ch == null || ch[channel] == null) return null;
        return ch[channel].sample(t);
    }

    // ---------------------------------------------------------------- parsing

    private static Channel channel(JsonElement e) {
        if (e == null || e.isJsonNull()) return null;
        List<float[]> pre = new ArrayList<>(), post = new ArrayList<>();
        List<Float> times = new ArrayList<>();
        List<String> easing = new ArrayList<>();
        if (e.isJsonArray() || e.isJsonPrimitive()) {
            float[] v = vec(e);
            times.add(0f);
            pre.add(v);
            post.add(v);
            easing.add("linear");
        } else {
            List<Map.Entry<String, JsonElement>> entries = new ArrayList<>(e.getAsJsonObject().entrySet());
            entries.sort(Comparator.comparingDouble(en -> Double.parseDouble(en.getKey())));
            for (Map.Entry<String, JsonElement> en : entries) {
                times.add(Float.parseFloat(en.getKey()));
                JsonElement k = en.getValue();
                String ease = "linear";
                float[] a, b;
                if (k.isJsonObject()) {
                    JsonObject ko = k.getAsJsonObject();
                    if (ko.has("easing")) ease = ko.get("easing").getAsString();
                    if (ko.has("post")) {
                        b = vec(ko.get("post"));
                        a = ko.has("pre") ? vec(ko.get("pre")) : b;
                    } else {
                        a = b = vec(ko.get("vector"));
                    }
                } else {
                    a = b = vec(k);
                }
                pre.add(a);
                post.add(b);
                easing.add(ease);
            }
        }
        Channel c = new Channel();
        int n = times.size();
        c.times = new float[n];
        for (int i = 0; i < n; i++) c.times[i] = times.get(i);
        c.pre = pre.toArray(new float[0][]);
        c.post = post.toArray(new float[0][]);
        c.easing = easing.toArray(new String[0]);
        return c;
    }

    private static float[] vec(JsonElement e) {
        if (e.isJsonObject()) e = e.getAsJsonObject().get("vector");
        if (e.isJsonPrimitive()) {
            float f = num(e);
            return new float[]{f, f, f};
        }
        JsonArray a = e.getAsJsonArray();
        return new float[]{num(a.get(0)), num(a.get(1)), num(a.get(2))};
    }

    private static float num(JsonElement e) {
        try {
            return e.getAsFloat();
        } catch (RuntimeException ex) {
            return 0f; // Molang expressions are not supported
        }
    }

    private static float ease(String name, float f) {
        switch (name) {
            case "easeInSine": return 1 - (float) Math.cos(f * Math.PI / 2);
            case "easeOutSine": return (float) Math.sin(f * Math.PI / 2);
            case "easeInOutSine": return -((float) Math.cos(Math.PI * f) - 1) / 2;
            case "easeInQuad": return f * f;
            case "easeOutQuad": return 1 - (1 - f) * (1 - f);
            case "easeInOutQuad": return f < 0.5f ? 2 * f * f : 1 - (float) Math.pow(-2 * f + 2, 2) / 2;
            case "easeInCubic": return f * f * f;
            case "easeOutCubic": return 1 - (float) Math.pow(1 - f, 3);
            case "easeInOutCubic": return f < 0.5f ? 4 * f * f * f : 1 - (float) Math.pow(-2 * f + 2, 3) / 2;
            default: return f; // linear / catmullrom fall back to linear
        }
    }
}
