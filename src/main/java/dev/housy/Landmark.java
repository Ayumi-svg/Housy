package dev.housy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;

import java.io.*;
import java.util.*;

// Only read packaged resources. Never expand upload limits or accept packed points from players.
final class Landmark extends StructureTemplate {
    private static final Map<String, Landmark> cache = new HashMap<>();
    private final int[] cells;
    private final short[] indices;
    private final BlockState[] palette;
    private final byte[] preview;
    private final String author;

    static Catalogue.House house(String key) throws IOException {
        var template = cache.get(key);
        if (template == null) {
            template = new Landmark(key);
            cache.put(key, template);
        }
        var size = template.getSize();
        var meta =
                Catalogue.metadata(
                        key,
                        template.author,
                        size.getX(),
                        size.getY(),
                        size.getZ(),
                        template.cells.length,
                        0);
        return new Catalogue.House(meta, template, template.preview, null, template.cells);
    }

    private Landmark(String key) throws IOException {
        try (var in = Landmark.class.getResourceAsStream("/data/housy/landmarks/" + key + ".nbt")) {
            if (in == null) throw new IOException("Missing landmark");
            preview = in.readAllBytes();
        }
        var root =
                NbtIo.readCompressed(
                        new ByteArrayInputStream(preview), NbtAccounter.create(16L << 20));
        author = Catalogue.credit(root);
        var states = root.getList("palette", 10);
        var registry = BuiltInRegistries.BLOCK.asLookup();
        palette = new BlockState[states.size()];
        for (int i = 0; i < palette.length; i++)
            palette[i] = NbtUtils.readBlockState(registry, states.getCompound(i));
        // Load just the dimensions for vanilla's rotation and bounding box logic.
        var header = new CompoundTag();
        header.put("size", root.getList("size", 3));
        load(registry, header);
        var size = getSize();
        int[] points = root.getIntArray("points");
        if (points.length == 0 || points.length % 2 != 0) throw new IOException("Invalid landmark");
        cells = new int[points.length / 2];
        indices = new short[cells.length];
        var seen = new BitSet();
        for (int i = 0; i < cells.length; i++) {
            int pos = points[2 * i], state = points[2 * i + 1];
            if (pos < 0
                    || (pos & 511) >= size.getX()
                    || ((pos >> 9) & 255) >= size.getY()
                    || (pos >>> 17) >= size.getZ()
                    || state < 0
                    || state >= palette.length
                    || state > Short.MAX_VALUE
                    || palette[state].isAir()
                    || seen.get(pos)) throw new IOException("Invalid landmark cell " + i);
            seen.set(pos);
            cells[i] = pos;
            indices[i] = (short) state;
        }
    }

    // The full protection, collision, confirmation and payment checks run in Placement first.
    // Transform the palette once and avoid allocating millions of StructureBlockInfo objects.
    @Override
    public boolean placeInWorld(
            ServerLevelAccessor level,
            BlockPos origin,
            BlockPos pivot,
            StructurePlaceSettings settings,
            RandomSource random,
            int flags) {
        var states = palette.clone();
        for (int i = 0; i < states.length; i++)
            states[i] = states[i].mirror(settings.getMirror()).rotate(settings.getRotation());
        var pos = new BlockPos.MutableBlockPos();
        int rotation = settings.getRotation().ordinal();
        boolean mirror = settings.getMirror() == net.minecraft.world.level.block.Mirror.FRONT_BACK;
        boolean placed = false;
        for (int i = 0; i < cells.length; i++) {
            Placement.locateCell(pos, origin, rotation, mirror, cells[i]);
            if (!Placement.occupied(level, pos))
                placed |= level.setBlock(pos, states[indices[i]], flags);
        }
        return placed;
    }
}
