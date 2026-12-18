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
    boolean simple;

    void prepare(Client.Model model) {
        if (source == model) return;
        close();
        source = model;
        simple = model.blocks().size() > 20000;
        if (simple) return;
        Map<RenderType, ByteBufferBuilder> memory = new HashMap<>();
        Map<RenderType, BufferBuilder> builders = new LinkedHashMap<>();
        MultiBufferSource target =
                type ->
                        builders.computeIfAbsent(
                                type,
                                t -> {
                                    var bytes = new ByteBufferBuilder(32768);
                                    memory.put(t, bytes);
                                    return new BufferBuilder(bytes, t.mode(), t.format());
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
                        var data = builder.build();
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
            memory.values().forEach(ByteBufferBuilder::close);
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
        layers.forEach(
                (type, buffer) -> {
                    type.setupRenderState();
                    buffer.bind();
                    try {
                        buffer.drawWithShader(view, projection, RenderSystem.getShader());
                    } finally {
                        VertexBuffer.unbind();
                        type.clearRenderState();
                    }
                });
    }

    public void close() {
        layers.values().forEach(VertexBuffer::close);
        layers.clear();
        source = null;
    }
}
