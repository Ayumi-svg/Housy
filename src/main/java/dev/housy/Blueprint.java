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
    static VertexBuffer mesh, overlay, overlayLines;
    static BitSet previous = new BitSet();
    static List<Client.Voxel> source, overlaySource;
    static final int BLOCKED_FILL = 0x3DD74842;
    static final int BLOCKED_LINE = 0xC2E15C52;
    static final int[][] faces = {
        {0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}
    };
    static final int[][] edgeDirs = {
        {2, 5, 3, 4},
        {4, 3, 5, 2},
        {4, 1, 5, 0},
        {0, 5, 1, 4},
        {0, 3, 1, 2},
        {2, 1, 3, 0}
    };

    static void release() {
        if (mesh != null) mesh.close();
        if (overlay != null) overlay.close();
        if (overlayLines != null) overlayLines.close();
        overlay = null;
        overlayLines = null;
        overlaySource = null;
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

    // A separate warm-red shell keeps the base geometry cached and marks buried collisions cleanly.
    static void markBlocked(
            List<Client.Voxel> blocks,
            BitSet mask,
            int w,
            int h,
            int l,
            Matrix4f view,
            Matrix4f projection) {
        if (overlaySource != blocks || !previous.equals(mask)) {
            if (overlay != null) overlay.close();
            if (overlayLines != null) overlayLines.close();
            if (mask.isEmpty()) {
                overlay = null;
                overlayLines = null;
            } else {
                overlay = bake(blocks, w, h, l, mask);
                overlayLines = bakeOutline(blocks, w, h, l, mask);
            }
            overlaySource = blocks;
            previous = (BitSet) mask.clone();
        }
        if (overlay == null && overlayLines == null) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableCull();
        try {
            if (overlay != null) {
                overlay.bind();
                overlay.drawWithShader(view, projection, GameRenderer.getPositionColorShader());
                VertexBuffer.unbind();
            }
            if (overlayLines != null) {
                overlayLines.bind();
                overlayLines.drawWithShader(
                        view, projection, GameRenderer.getPositionColorShader());
                VertexBuffer.unbind();
            }
        } finally {
            VertexBuffer.unbind();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
        }
    }

    private static int chooseStep(int count, int w, int h, int l) {
        int step = 1;
        // Bound geometry even for pathological checkerboards.
        while (count > 40000
                && ((w + step - 1) / step) * ((h + step - 1) / step) * ((l + step - 1) / step)
                        > 40000) step++;
        return step;
    }

    static VertexBuffer bake(List<Client.Voxel> blocks, int w, int h, int l, BitSet mask) {
        int count = mask == null ? blocks.size() : mask.cardinality();
        int step = chooseStep(count, w, h, l);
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
                                    ? BLOCKED_FILL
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
            var built = out.build();
            if (built == null) return null;
            var mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
            mesh.bind();
            try {
                mesh.upload(built);
            } finally {
                VertexBuffer.unbind();
            }
            return mesh;
        }
    }

    static VertexBuffer bakeOutline(List<Client.Voxel> blocks, int w, int h, int l, BitSet mask) {
        int step = chooseStep(mask.cardinality(), w, h, l);
        int nx = (w + step - 1) / step + 2,
                ny = (h + step - 1) / step + 2,
                nz = (l + step - 1) / step + 2;
        int[] offsets = {-1, 1, -nx, nx, -nx * ny, nx * ny};
        byte[] grid = new byte[nx * ny * nz];
        for (int j = mask.nextSetBit(0);
                j >= 0 && j < blocks.size();
                j = mask.nextSetBit(j + 1)) {
            var b = blocks.get(j);
            int k = 1 + b.x() / step + nx * (1 + b.y() / step + ny * (1 + b.z() / step));
            grid[k] = 1;
        }
        try (var memory = new ByteBufferBuilder(65536)) {
            var out =
                    new BufferBuilder(
                            memory,
                            VertexFormat.Mode.DEBUG_LINES,
                            DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i < grid.length; i++) {
                if (grid[i] == 0) continue;
                int x = (i % nx - 1) * step,
                        y = (i / nx % ny - 1) * step,
                        z = (i / (nx * ny) - 1) * step;
                int x1 = Math.min(x + step, w),
                        y1 = Math.min(y + step, h),
                        z1 = Math.min(z + step, l);
                for (int f = 0; f < 6; f++) {
                    int frontOff = offsets[f];
                    if (grid[i + frontOff] != 0) continue;
                    int[] fv = faces[f];
                    int[] dirs = edgeDirs[f];
                    for (int e = 0; e < 4; e++) {
                        int dOff = offsets[dirs[e]];
                        if (grid[i + dOff] != 0 && grid[i + dOff + frontOff] == 0) continue;
                        int va = fv[e], vb = fv[(e + 1) & 3];
                        out.addVertex(
                                        (va & 1) == 0 ? x : x1,
                                        (va & 2) == 0 ? y : y1,
                                        (va & 4) == 0 ? z : z1)
                                .setColor(BLOCKED_LINE);
                        out.addVertex(
                                        (vb & 1) == 0 ? x : x1,
                                        (vb & 2) == 0 ? y : y1,
                                        (vb & 4) == 0 ? z : z1)
                                .setColor(BLOCKED_LINE);
                    }
                }
            }
            var built = out.build();
            if (built == null) return null;
            var lines = new VertexBuffer(VertexBuffer.Usage.STATIC);
            lines.bind();
            try {
                lines.upload(built);
            } finally {
                VertexBuffer.unbind();
            }
            return lines;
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
