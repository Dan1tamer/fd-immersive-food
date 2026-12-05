package com.fdimmersive.food.client.geo;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal Bedrock ("geometry 1.12") model. Everything is converted once, at load time, into the
 * Blockbench display space (x mirrored, rotations (-x,-y,+z)), in which the model's front is -Z and the
 * player's left arm is at -X. Units are 1/16 block; the caller scales the pose stack.
 */
public final class BedrockModel {
    public final int texW, texH;
    public final List<Bone> roots = new ArrayList<>();
    public final Map<String, Bone> byName = new LinkedHashMap<>();

    public static final class Face {
        public final float[][] pos = new float[4][3];
        public final float[][] uv = new float[4][2];
        public float nx, ny, nz;
    }

    public static final class Cube {
        public Face[] faces;
        public Face[] skinWide, skinSlim; // only for arm bones
        public boolean rotated;
        public float cpx, cpy, cpz, crx, cry, crz;
    }

    public static final class Bone {
        public final String name;
        public Bone parent;
        public final List<Bone> children = new ArrayList<>();
        public final List<Cube> cubes = new ArrayList<>();
        public float px, py, pz;
        public float rx, ry, rz;
        public boolean arm;

        Bone(String name) {
            this.name = name;
        }
    }

    private BedrockModel(int w, int h) {
        this.texW = w;
        this.texH = h;
    }

    public static BedrockModel parse(JsonObject root) {
        JsonObject geo = root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        JsonObject desc = geo.getAsJsonObject("description");
        BedrockModel model = new BedrockModel(desc.get("texture_width").getAsInt(), desc.get("texture_height").getAsInt());

        Map<String, String> parents = new HashMap<>();
        for (JsonElement be : geo.getAsJsonArray("bones")) {
            JsonObject bo = be.getAsJsonObject();
            Bone bone = new Bone(bo.get("name").getAsString());
            float[] p = arr(bo.getAsJsonArray("pivot"));
            bone.px = -p[0];
            bone.py = p[1];
            bone.pz = p[2];
            if (bo.has("rotation")) {
                float[] r = arr(bo.getAsJsonArray("rotation"));
                bone.rx = (float) Math.toRadians(-r[0]);
                bone.ry = (float) Math.toRadians(-r[1]);
                bone.rz = (float) Math.toRadians(r[2]);
            }
            bone.arm = bone.name.equals("leftArm") || bone.name.equals("rightArm");
            if (bo.has("parent")) parents.put(bone.name, bo.get("parent").getAsString());
            if (bo.has("cubes")) {
                for (JsonElement ce : bo.getAsJsonArray("cubes")) {
                    bone.cubes.add(model.parseCube(ce.getAsJsonObject(), bone));
                }
            }
            model.byName.put(bone.name, bone);
        }
        for (Bone b : model.byName.values()) {
            String parent = parents.get(b.name);
            Bone pb = parent == null ? null : model.byName.get(parent);
            if (pb == null) {
                model.roots.add(b);
            } else {
                b.parent = pb;
                pb.children.add(b);
            }
        }
        return model;
    }

    private Cube parseCube(JsonObject co, Bone bone) {
        float[] o = arr(co.getAsJsonArray("origin"));
        float[] s = arr(co.getAsJsonArray("size"));
        float x0 = -(o[0] + s[0]), x1 = -o[0];
        float y0 = o[1], y1 = o[1] + s[1];
        float z0 = o[2], z1 = o[2] + s[2];

        Map<String, float[]> uv = new HashMap<>();
        JsonElement ue = co.get("uv");
        if (ue.isJsonArray()) {
            float[] u = arr(ue.getAsJsonArray());
            boxUv(uv, u[0], u[1], s[0], s[1], s[2]);
        } else {
            for (Map.Entry<String, JsonElement> e : ue.getAsJsonObject().entrySet()) {
                JsonObject f = e.getValue().getAsJsonObject();
                float[] a = arr(f.getAsJsonArray("uv"));
                float[] b = arr(f.getAsJsonArray("uv_size"));
                uv.put(e.getKey(), new float[]{a[0], a[1], b[0], b[1]});
            }
        }

        Cube cube = new Cube();
        cube.faces = buildFaces(x0, y0, z0, x1, y1, z1, uv, texW, texH);

        if (co.has("rotation")) {
            float[] r = arr(co.getAsJsonArray("rotation"));
            float[] p = co.has("pivot") ? arr(co.getAsJsonArray("pivot")) : new float[]{0, 0, 0};
            cube.rotated = true;
            cube.cpx = -p[0];
            cube.cpy = p[1];
            cube.cpz = p[2];
            cube.crx = (float) Math.toRadians(-r[0]);
            cube.cry = (float) Math.toRadians(-r[1]);
            cube.crz = (float) Math.toRadians(r[2]);
        }

        if (bone.arm) {
            // Arms are drawn with the player's skin (64x64 layout), exactly like vanilla arms.
            boolean left = bone.name.equals("leftArm");
            float u = left ? 32 : 40, v = left ? 48 : 16;
            Map<String, float[]> wide = new HashMap<>();
            boxUv(wide, u, v, 4, 12, 4);
            cube.skinWide = buildFaces(x0, y0, z0, x1, y1, z1, wide, 64, 64);
            Map<String, float[]> slim = new HashMap<>();
            boxUv(slim, u, v, 3, 12, 4);
            cube.skinSlim = buildFaces(x0 + 0.5f, y0, z0, x1 - 0.5f, y1, z1, slim, 64, 64);
        }
        return cube;
    }

    private static void boxUv(Map<String, float[]> m, float u, float v, float sx, float sy, float sz) {
        m.put("east", new float[]{u, v + sz, sz, sy});
        m.put("north", new float[]{u + sz, v + sz, sx, sy});
        m.put("west", new float[]{u + sz + sx, v + sz, sz, sy});
        m.put("south", new float[]{u + 2 * sz + sx, v + sz, sx, sy});
        m.put("up", new float[]{u + sz, v, sx, sz});
        m.put("down", new float[]{u + sz + sx, v, sx, sz});
    }

    /** Corners are listed top-left, top-right, bottom-right, bottom-left as seen from outside the face. */
    private static Face[] buildFaces(float x0, float y0, float z0, float x1, float y1, float z1,
                                     Map<String, float[]> uv, int tw, int th) {
        List<Face> out = new ArrayList<>();
        addFace(out, uv.get("north"), tw, th, 0, 0, -1, x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0);
        addFace(out, uv.get("south"), tw, th, 0, 0, 1, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1);
        // the file's "west" side (Bedrock +X) ends up at display +X after the mirror, "east" at display -X
        addFace(out, uv.get("west"), tw, th, 1, 0, 0, x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1);
        addFace(out, uv.get("east"), tw, th, -1, 0, 0, x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0);
        addFace(out, uv.get("up"), tw, th, 0, 1, 0, x1, y1, z1, x0, y1, z1, x0, y1, z0, x1, y1, z0);
        addFace(out, uv.get("down"), tw, th, 0, -1, 0, x1, y0, z0, x0, y0, z0, x0, y0, z1, x1, y0, z1);
        return out.toArray(new Face[0]);
    }

    private static void addFace(List<Face> out, float[] r, int tw, int th, float nx, float ny, float nz,
                                float ax, float ay, float az, float bx, float by, float bz,
                                float cx, float cy, float cz, float dx, float dy, float dz) {
        if (r == null) return;
        Face f = new Face();
        f.nx = nx;
        f.ny = ny;
        f.nz = nz;
        float[] p = {ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz};
        for (int i = 0; i < 4; i++) {
            f.pos[i][0] = p[i * 3];
            f.pos[i][1] = p[i * 3 + 1];
            f.pos[i][2] = p[i * 3 + 2];
        }
        float u0 = r[0] / tw, v0 = r[1] / th, u1 = (r[0] + r[2]) / tw, v1 = (r[1] + r[3]) / th;
        f.uv[0][0] = u0; f.uv[0][1] = v0;
        f.uv[1][0] = u1; f.uv[1][1] = v0;
        f.uv[2][0] = u1; f.uv[2][1] = v1;
        f.uv[3][0] = u0; f.uv[3][1] = v1;
        out.add(f);
    }

    private static float[] arr(JsonArray a) {
        float[] r = new float[a.size()];
        for (int i = 0; i < r.length; i++) r[i] = a.get(i).getAsFloat();
        return r;
    }
}
