package dev.housy;

import net.minecraft.nbt.*;
import net.minecraft.util.datafix.fixes.BlockStateData;

import java.io.*;
import java.util.*;

final class Schematics {
    static boolean accepts(String name) {
        return name.toLowerCase(Locale.ROOT).matches("(?s).+\\.(nbt|litematic|schem|schematic)");
    }

    static CompoundTag convert(CompoundTag root) throws IOException {
        if (root.contains("Regions", 10)) return litematic(root);
        if (root.contains("Schematic", 10)) root = root.getCompound("Schematic");
        if (!root.contains("Width")) return root;
        var box =
                new Schematics(root.getInt("Width"), root.getInt("Height"), root.getInt("Length"));
        int version = root.contains("DataVersion") ? root.getInt("DataVersion") : 1631;
        if (root.contains("Blocks", 7)) {
            byte[] ids = root.getByteArray("Blocks"),
                    meta = root.getByteArray("Data"),
                    hi = root.getByteArray("AddBlocks");
            if (ids.length != box.cells.length
                    || meta.length != ids.length
                    || hi.length != 0 && hi.length < (ids.length + 1) / 2)
                throw new IOException("Invalid MCEdit arrays");
            Map<Integer, CompoundTag> states = new HashMap<>();
            for (int i = 0; i < ids.length; i++) {
                int id = ids[i] & 255;
                if (hi.length > 0) id |= ((hi[i / 2] >> ((i & 1) * 4)) & 15) << 8;
                int code = (id << 4) | (meta[i] & 15);
                box.put(
                        i,
                        states.computeIfAbsent(
                                code,
                                k ->
                                        (CompoundTag)
                                                BlockStateData.getTag(k)
                                                        .convert(NbtOps.INSTANCE)
                                                        .getValue()));
            }
            version = 1519;
        } else {
            var data = root.contains("Blocks", 10) ? root.getCompound("Blocks") : root;
            var palette = data.getCompound("Palette");
            Map<Integer, CompoundTag> states = new HashMap<>();
            for (String name : palette.getAllKeys()) {
                CompoundTag state = new CompoundTag();
                int start = name.indexOf('[');
                state.putString("Name", start < 0 ? name : name.substring(0, start));
                if (start >= 0 && name.endsWith("]")) {
                    CompoundTag props = new CompoundTag();
                    for (String entry : name.substring(start + 1, name.length() - 1).split(",")) {
                        String[] kv = entry.split("=", 2);
                        if (kv.length == 2) props.putString(kv[0], kv[1]);
                    }
                    state.put("Properties", props);
                }
                states.put(palette.getInt(name), state);
            }
            byte[] bytes = data.getByteArray(data == root ? "BlockData" : "Data");
            int off = 0;
            for (int i = 0; i < box.cells.length; i++) {
                int value = 0, shift = 0, b;
                do {
                    if (off >= bytes.length || shift >= 35)
                        throw new IOException("Invalid Sponge block data");
                    b = bytes[off++] & 255;
                    value |= (b & 127) << shift;
                    shift += 7;
                } while ((b & 128) != 0);
                box.put(i, states.get(value));
            }
        }
        return box.finish(version);
    }

    final int w, h, l;
    final CompoundTag[] cells;

    Schematics(int w, int h, int l) throws IOException {
        if (w < 1 || h < 1 || l < 1 || w > 256 || h > 256 || l > 256 || w * h * l > 500000)
            throw new IOException("Max 256 per axis and 500,000 cells");
        this.w = w;
        this.h = h;
        this.l = l;
        cells = new CompoundTag[w * h * l];
    }

    void put(int i, CompoundTag state) throws IOException {
        if (state == null || !state.contains("Name"))
            throw new IOException("Missing palette entry");
        String name = state.getString("Name");
        if (!name.equals("minecraft:air") && !name.equals("minecraft:structure_void"))
            cells[i] = state;
    }

    static ListTag vec(int x, int y, int z) {
        var t = new ListTag();
        for (int n : new int[] {x, y, z}) t.add(IntTag.valueOf(n));
        return t;
    }

    CompoundTag finish(int version) {
        var out = new CompoundTag();
        var blocks = new ListTag();
        var palette = new ListTag();
        Map<CompoundTag, Integer> indices = new IdentityHashMap<>();
        for (int i = 0; i < cells.length; i++)
            if (cells[i] != null) {
                var b = new CompoundTag();
                b.put("pos", vec(i % w, i / (w * l), i / w % l));
                b.putInt(
                        "state",
                        indices.computeIfAbsent(
                                cells[i],
                                s -> {
                                    palette.add(s);
                                    return palette.size() - 1;
                                }));
                blocks.add(b);
            }
        out.put("blocks", blocks);
        out.put("palette", palette);
        out.put("size", vec(w, h, l));
        out.putInt("DataVersion", version);
        return out;
    }

    // Litematica stores signed region extents and continuous packed indices in Y/Z/X order.
    record Region(CompoundTag tag, int[] lo, int[] size) {}

    static CompoundTag litematic(CompoundTag root) throws IOException {
        var regions = root.getCompound("Regions");
        int[] min = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE},
                max = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        var entries = new ArrayList<Region>();
        long total = 0;
        for (String key : new TreeSet<>(regions.getAllKeys())) {
            var tag = regions.getCompound(key);
            int[] lo = new int[3], size = new int[3];
            for (int a = 0; a < 3; a++) {
                String axis = "xyz".substring(a, a + 1);
                int p = tag.getCompound("Position").getInt(axis),
                        n = tag.getCompound("Size").getInt(axis);
                if (n == 0 || Math.abs((long) n) > 256 || Math.abs((long) p) > 30000000)
                    throw new IOException("Invalid region dimensions");
                size[a] = Math.abs(n);
                lo[a] = p + Math.min(0, n + 1);
                min[a] = Math.min(min[a], lo[a]);
                max[a] = Math.max(max[a], lo[a] + size[a]);
            }
            total += size[0] * size[1] * size[2];
            if (total > 1000000) throw new IOException("Too many region cells");
            entries.add(new Region(tag, lo, size));
        }
        if (entries.isEmpty()) throw new IOException("No regions");
        var box = new Schematics(max[0] - min[0], max[1] - min[1], max[2] - min[2]);
        for (var r : entries) {
            var states = r.tag.getList("BlockStatePalette", 10);
            long[] data = r.tag.getLongArray("BlockStates");
            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(states.size() - 1));
            int nx = r.size[0], ny = r.size[1], nz = r.size[2], count = nx * ny * nz;
            if (states.isEmpty() || data.length * 64L < count * bits)
                throw new IOException("Truncated litematic");
            for (int i = 0; i < count; i++) {
                int word = i * bits / 64, shift = i * bits % 64;
                long value = data[word] >>> shift;
                if (shift + bits > 64) value |= data[word + 1] << (64 - shift);
                int index = (int) (value & ((1L << bits) - 1));
                int x = r.lo[0] - min[0] + i % nx,
                        y = r.lo[1] - min[1] + i / (nx * nz),
                        z = r.lo[2] - min[2] + i / nx % nz;
                box.put(x + box.w * (z + box.l * y), states.getCompound(index));
            }
        }
        return box.finish(root.getInt("MinecraftDataVersion"));
    }
}
