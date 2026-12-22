package dev.housy;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;

import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.RenderShape;

import org.joml.Matrix4f;

import java.util.*;

// Bake the selected model once per screen. Retain only the GPU buffers between frames.
final class Miniature implements AutoCloseable {
    final Map<RenderType, VertexBuffer> layers = new LinkedHashMap<>();
    Client.Model source;
    static final int LIMIT = 20000;
    boolean simple;

    void prepare(Client.Model model) {
        if (source == model) return;
        close();
        source = model;
        simple = model.blocks().size() > LIMIT;
        if (simple) return;
        Map<RenderType, BufferBuilder> builders = new LinkedHashMap<>();
        MultiBufferSource target =
                type ->
                        builders.computeIfAbsent(
                                type,
                                t -> {
                                    var b = new BufferBuilder(32768);
                                    b.begin(t.mode(), t.format());
                                    return b;
                                });
        try {
            var renderer = Client.mc.getBlockRenderer();
            var pose = new PoseStack();
            for (var v : model.blocks()) {
                if (v.state().getRenderShape() != RenderShape.MODEL) continue;
                pose.pushPose();
                pose.translate(v.x(), v.y(), v.z());
                renderer.renderSingleBlock(
                        v.state(),
                        pose,
                        target,
                        LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
            builders.forEach(
                    (type, builder) -> {
                        var data = builder.endOrDiscardIfEmpty();
                        if (data == null) return;
                        var buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
                        layers.put(type, buffer);
                        buffer.bind();
                        buffer.upload(data);
                    });
            simple = layers.isEmpty();
        } catch (RuntimeException ex) {
            com.mojang.logging.LogUtils.getLogger().warn("Falling back to blueprint", ex);
            simple = true;
        } finally {
            VertexBuffer.unbind();
        }
    }

    void render(PoseStack pose, int w, int h, int l) {
        var view = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose());
        var projection = RenderSystem.getProjectionMatrix();
        if (simple) {
            Blueprint.prepare(source.blocks(), w, h, l);
            Blueprint.draw(view, projection);
            return;
        }
        // Cached vertices retain model-space normals. Light the roof and side
        // faces consistently, independent of the last GUI item rendered.
        RenderSystem.setShaderLights(
                new org.joml.Vector3f(.55f, .85f, .38f).normalize(),
                new org.joml.Vector3f(-.36f, .55f, -.62f).normalize());
        try {
            draw(view, projection, false);
        } finally {
            com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
        }
    }

    void draw(Matrix4f view, Matrix4f projection, boolean ghost) {
        float[] previous = RenderSystem.getShaderColor().clone();
        layers.forEach(
                (type, buffer) -> {
                    type.setupRenderState();
                    if (ghost) {
                        RenderSystem.enableBlend();
                        RenderSystem.defaultBlendFunc();
                        RenderSystem.disableCull();
                        RenderSystem.setShaderColor(.82f, 1f, 1f, .69f);
                    }
                    buffer.bind();
                    try {
                        buffer.drawWithShader(view, projection, RenderSystem.getShader());
                    } finally {
                        VertexBuffer.unbind();
                        type.clearRenderState();
                        if (ghost) {
                            RenderSystem.setShaderColor(
                                    previous[0], previous[1], previous[2], previous[3]);
                            RenderSystem.enableCull();
                            RenderSystem.disableBlend();
                        }
                    }
                });
    }

    public void close() {
        layers.values().forEach(VertexBuffer::close);
        layers.clear();
        source = null;
    }
}
