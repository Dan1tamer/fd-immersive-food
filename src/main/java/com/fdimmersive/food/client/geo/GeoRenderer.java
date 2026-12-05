package com.fdimmersive.food.client.geo;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Predicate;

/**
 * Draws a {@link BedrockModel}. The caller must already have scaled the pose stack so that one model unit
 * equals the desired size (1/16 for a normal block-sized unit).
 */
public final class GeoRenderer {
    /** One animation sampled at one moment. Later layers override earlier ones, channel by channel. */
    public static final class Layer {
        public final BedrockAnimation anim;
        public final float time;

        public Layer(BedrockAnimation anim, float time) {
            this.anim = anim;
            this.time = anim == null ? 0 : anim.clampTime(time);
        }
    }

    private GeoRenderer() {}

    public static void render(BedrockModel model, List<Layer> layers, PoseStack ps, MultiBufferSource buffers,
                              ResourceLocation foodTexture, @Nullable ResourceLocation skinTexture, boolean slim,
                              Predicate<BedrockModel.Bone> hidden, int light, int overlay) {
        for (BedrockModel.Bone root : model.roots) {
            renderBone(root, layers, ps, buffers, foodTexture, skinTexture, slim, hidden, light, overlay);
        }
    }

    private static void renderBone(BedrockModel.Bone b, List<Layer> layers, PoseStack ps, MultiBufferSource buffers,
                                   ResourceLocation foodTex, @Nullable ResourceLocation skinTex, boolean slim,
                                   Predicate<BedrockModel.Bone> hidden, int light, int overlay) {
        if (hidden.test(b)) return;

        float[] pos = {0, 0, 0};
        float[] rot = {0, 0, 0};
        float[] scl = {1, 1, 1};
        for (Layer l : layers) {
            if (l.anim == null) continue;
            l.anim.position(b.name, l.time, pos);
            l.anim.rotation(b.name, l.time, rot);
            l.anim.scale(b.name, l.time, scl);
        }
        // a scale of 0 means "hidden" in these animations (and would break the normal matrix)
        if (Math.abs(scl[0]) < 1.0E-4F || Math.abs(scl[1]) < 1.0E-4F || Math.abs(scl[2]) < 1.0E-4F) return;

        ps.pushPose();
        ps.translate(b.px + pos[0], b.py + pos[1], b.pz + pos[2]);
        float rx = b.rx + rot[0], ry = b.ry + rot[1], rz = b.rz + rot[2];
        if (rz != 0) ps.mulPose(Axis.ZP.rotation(rz));
        if (ry != 0) ps.mulPose(Axis.YP.rotation(ry));
        if (rx != 0) ps.mulPose(Axis.XP.rotation(rx));
        if (scl[0] != 1 || scl[1] != 1 || scl[2] != 1) ps.scale(scl[0], scl[1], scl[2]);
        ps.translate(-b.px, -b.py, -b.pz);

        for (BedrockModel.Cube cube : b.cubes) {
            renderCube(b, cube, ps, buffers, foodTex, skinTex, slim, light, overlay);
        }
        for (BedrockModel.Bone child : b.children) {
            renderBone(child, layers, ps, buffers, foodTex, skinTex, slim, hidden, light, overlay);
        }
        ps.popPose();
    }

    private static void renderCube(BedrockModel.Bone b, BedrockModel.Cube cube, PoseStack ps,
                                   MultiBufferSource buffers, ResourceLocation foodTex,
                                   @Nullable ResourceLocation skinTex, boolean slim, int light, int overlay) {
        BedrockModel.Face[] faces;
        ResourceLocation tex;
        if (b.arm) {
            if (skinTex == null) return;
            faces = slim ? cube.skinSlim : cube.skinWide;
            tex = skinTex;
        } else {
            faces = cube.faces;
            tex = foodTex;
        }

        ps.pushPose();
        if (cube.rotated) {
            ps.translate(cube.cpx, cube.cpy, cube.cpz);
            if (cube.crz != 0) ps.mulPose(Axis.ZP.rotation(cube.crz));
            if (cube.cry != 0) ps.mulPose(Axis.YP.rotation(cube.cry));
            if (cube.crx != 0) ps.mulPose(Axis.XP.rotation(cube.crx));
            ps.translate(-cube.cpx, -cube.cpy, -cube.cpz);
        }
        // fetch the consumer every time: switching render types ends the previous builder
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(tex));
        PoseStack.Pose pose = ps.last();
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        for (BedrockModel.Face f : faces) {
            for (int i = 0; i < 4; i++) {
                vc.vertex(m, f.pos[i][0], f.pos[i][1], f.pos[i][2])
                        .color(255, 255, 255, 255)
                        .uv(f.uv[i][0], f.uv[i][1])
                        .overlayCoords(overlay)
                        .uv2(light)
                        .normal(n, f.nx, f.ny, f.nz)
                        .endVertex();
            }
        }
        ps.popPose();
    }
}
