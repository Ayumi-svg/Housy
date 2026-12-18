package dev.housy;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.level.block.*;

import org.joml.Matrix4f;

import java.util.BitSet;
import java.util.List;

// Keep the house mesh independent of the obstruction overlay.
final class Blueprint {
    static VertexBuffer mesh, overlay;
    static BitSet previous = new BitSet();
    static List<Client.Voxel> source;
    static final int[][] faces = {
        {0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}
    };

    static void release() {
        if (mesh != null) mesh.close();
        if (overlay != null) overlay.close();
        overlay = null;
        previous.clear();
        mesh = null;
        source = null;
    }

    static void prepare(List<Client.Voxel> blocks, int w, int h, int l) {
        if (source == blocks) return;
        release();
        if (blocks.isEmpty()) return;
        mesh = bake(blocks, w, h, l, null);
        source = blocks;
    }

    // A separate red layer keeps the base geometry cached and marks buried collisions.
    static void markBlocked(
            List<Client.Voxel> blocks,
            BitSet mask,
            int w,
            int h,
            int l,
            Matrix4f view,
            Matrix4f projection) {
        if (!previous.equals(mask)) {
            if (overlay != null) overlay.close();
            overlay = mask.isEmpty() ? null : bake(blocks, w, h, l, mask);
            previous = (BitSet) mask.clone();
        }
        if (overlay == null) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableCull();
        overlay.bind();
        try {
            overlay.drawWithShader(view, projection, GameRenderer.getPositionColorShader());
        } finally {
            VertexBuffer.unbind();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
        }
    }

    static VertexBuffer bake(List<Client.Voxel> blocks, int w, int h, int l, BitSet mask) {
        int step = 1;
        // Bound geometry even for pathological checkerboards.
        int count = mask == null ? blocks.size() : mask.cardinality();
        while (count > 40000
                && ((w + step - 1) / step) * ((h + step - 1) / step) * ((l + step - 1) / step)
                        > 40000) step++;
        int nx = (w + step - 1) / step + 2,
                ny = (h + step - 1) / step + 2,
                nz = (l + step - 1) / step + 2;
        int[] offsets = {-1, 1, -nx, nx, -nx * ny, nx * ny};
        byte[] grid = new byte[nx * ny * nz];
        for (int j = mask == null ? 0 : mask.nextSetBit(0);
                j >= 0 && j < blocks.size();
                j = mask == null ? j + 1 : mask.nextSetBit(j + 1)) {
            var b = blocks.get(j);
            int k = 1 + b.x() / step + nx * (1 + b.y() / step + ny * (1 + b.z() / step));
            var block = b.state().getBlock();
            byte kind =
                    (byte)
                            (block instanceof DoorBlock
                                    ? 4
                                    : block instanceof TransparentBlock
                                                    || block instanceof IronBarsBlock
                                                    || block instanceof StainedGlassBlock
                                            ? 3
                                            : b.state().canOcclude() ? 1 : 2);
            if (kind > grid[k]) grid[k] = kind;
        }
        try (var memory = new ByteBufferBuilder(65536)) {
            var out =
                    new BufferBuilder(
                            memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < grid.length; i++) {
                if (grid[i] == 0) continue;
                int x = (i % nx - 1) * step,
                        y = (i / nx % ny - 1) * step,
                        z = (i / (nx * ny) - 1) * step;
                for (int f = 0; f < 6; f++) {
                    if (grid[i + offsets[f]] != 0) continue;
                    int color =
                            mask != null
                                    ? (f == 3 ? 0xceff594f : f < 2 ? 0xc5dc182d : 0xcfff263b)
                                    : switch (grid[i]) {
                                        case 4 -> 0xedffb436;
                                        case 3 -> 0x6895f7ff;
                                        case 2 -> 0xac81e4cd;
                                        default ->
                                                f == 3
                                                        ? 0xb497ffef
                                                        : f < 2 ? 0xa32999be : 0xa333d7d1;
                                    };
                    for (int v : faces[f])
                        out.addVertex(
                                        (v & 1) == 0 ? x : Math.min(x + step, w),
                                        (v & 2) == 0 ? y : Math.min(y + step, h),
                                        (v & 4) == 0 ? z : Math.min(z + step, l))
                                .setColor(color);
                }
            }
            var mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
            mesh.bind();
            try {
                mesh.upload(out.buildOrThrow());
            } finally {
                VertexBuffer.unbind();
            }
            return mesh;
        }
    }

    static void draw(Matrix4f view, Matrix4f projection) {
        if (mesh == null) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        mesh.bind();
        try {
            mesh.drawWithShader(view, projection, GameRenderer.getPositionColorShader());
        } finally {
            VertexBuffer.unbind();
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }
}
