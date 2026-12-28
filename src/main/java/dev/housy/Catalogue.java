package dev.housy;

import com.google.gson.*;
import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

final class Catalogue {
    record House(
            CompoundTag meta,
            StructureTemplate template,
            byte[] preview,
            byte[] png,
            int[] cells) {}

    static final Map<String, House> houses = new TreeMap<>();
    static final Path dir = FMLPaths.CONFIGDIR.get().resolve("housy");
    static int revision;
    static JsonObject overrides;

    static String tier(long baseEmeraldPrice) {
        return baseEmeraldPrice < 2500
                ? "Small"
                : baseEmeraldPrice < 10000 ? "Medium" : baseEmeraldPrice < 40000 ? "Large" : "Mansion";
    }

    static long baseQuote(int w, int h, int l, int count, int percent) {
        double score = count + Housy.FOOT.get() * w * l + Housy.VOL.get() * w * h * l;
        double raw = percent * 0.01 * Housy.BASE.get() * Math.pow(score / 340, Housy.POWER.get());
        int step = raw < 2500 ? 50 : raw < 10000 ? 100 : raw < 40000 ? 500 : 1000;
        return Math.max(50L, Math.round(Math.min(2e9, raw) / step) * step);
    }

    static long scalePrice(long baseEmerald, double rate) {
        if (Math.abs(rate - 1.0) < 1e-9) return baseEmerald;
        double scaled = baseEmerald * rate;
        if (scaled >= FixedPrices.MAX) return FixedPrices.MAX;
        return Math.max(1L, Math.round(scaled));
    }

    static long price(int w, int h, int l, int count) {
        return quote(w, h, l, count, Housy.PERCENT.get());
    }

    static long quote(int w, int h, int l, int count, int percent) {
        return scalePrice(baseQuote(w, h, l, count, percent), CurrencyManager.effectiveRate());
    }

    static void repriceAll() {
        String activeId = CurrencyManager.active().id();
        for (var entry : houses.values()) {
            var m = entry.meta();
            String key = m.getString("id");
            JsonObject o =
                    overrides != null && overrides.has(key)
                            ? overrides.getAsJsonObject(key)
                            : null;
            long base =
                    baseQuote(
                            m.getInt("w"),
                            m.getInt("h"),
                            m.getInt("l"),
                            m.getInt("count"),
                            Housy.PERCENT.get());
            boolean hasFixed = false;
            long cost = scalePrice(base, CurrencyManager.effectiveRate());
            if (o != null && o.has("price")) {
                String tagCurrency = o.has("currency") ? o.get("currency").getAsString() : "emeralds";
                if (activeId.equals(tagCurrency)) {
                    long fixedVal = o.get("price").getAsLong();
                    if (fixedVal > 0) {
                        cost = fixedVal;
                        hasFixed = true;
                    }
                }
            }
            m.putBoolean("fixed", hasFixed);
            m.putLong("price", cost);
            m.putString("tier", tier(base));
        }
    }

    static void scan(MinecraftServer server) {
        CurrencyManager.refreshProviders();
        revision++;
        houses.clear();
        Imports.entries.clear();
        overrides = new JsonObject();
        Path folder = dir.resolve("structures"), file = dir.resolve("overrides.json");
        try {
            Files.createDirectories(folder);
            if (Files.exists(file))
                overrides = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        } catch (Exception e) {
            LogUtils.getLogger().warn("Cannot read Housy configuration", e);
        }
        var manager = server.getResourceManager();
        manager.listResources(
                        "structures",
                        id -> id.getNamespace().equals("housy") && !id.getPath().equals("structures/test.nbt") && Schematics.accepts(id.getPath()))
                .forEach(
                        (id, res) -> {
                            String key = id.getPath().substring(11, id.getPath().lastIndexOf('.'));
                            var png =
                                    manager.getResource(id.withPath("structures/" + key + ".png"));
                            read(server, key, res::open, png.isPresent() ? png.get()::open : null);
                        });
        try (var paths = Files.walk(folder)) {
            paths.filter(p -> Files.isRegularFile(p) && Schematics.accepts(p.toString()))
                    .sorted()
                    .forEach(
                            p -> {
                                String rel = folder.relativize(p).toString().replace('\\', '/');
                                String key = rel.substring(0, rel.lastIndexOf(46));
                                Path png = folder.resolve(key + ".png");
                                if (key.startsWith("@")) return;
                                var before = houses.get(key);
                                read(
                                        server,
                                        key,
                                        () -> Files.newInputStream(p),
                                        Files.exists(png) ? () -> Files.newInputStream(png) : null);
                                if (houses.get(key) != before)
                                    Imports.entries.put(
                                            key, new Imports.Entry(p, null, "Server", 1));
                            });
        } catch (IOException e) {
            LogUtils.getLogger().warn("Cannot scan {}", folder, e);
        }
        Imports.load(server);
    }

    interface Source {
        InputStream open() throws IOException;
    }

    static void read(MinecraftServer server, String key, Source data, Source image) {
        try {
            houses.put(key, parse(server, key, data, image));
        } catch (Exception e) {
            LogUtils.getLogger().warn("Skipping house {}", key, e);
        }
    }

    static String credit(CompoundTag file) {
        var root = file.contains("Schematic", 10) ? file.getCompound("Schematic") : file;
        for (var source : List.of(root.getCompound("Metadata"), root, file)) {
            for (String key : List.of("Author", "author")) {
                String value = source.getString(key).strip();
                if (!value.isEmpty()
                        && !Set.of("unknown", "?", "anonymous", "none", "n/a")
                                .contains(value.toLowerCase(Locale.ROOT))) return value;
            }
        }
        return "";
    }

    static House parse(MinecraftServer server, String key, Source data, Source image)
            throws IOException {
        return parse(server, key, data, image, false);
    }

    static House parse(
            MinecraftServer server, String key, Source data, Source image, boolean playerUpload)
            throws IOException {
        try (var stream = new BufferedInputStream(data.open())) {
            stream.mark(2);
            int magic = stream.read();
            stream.reset();
            var budget = new NbtAccounter(64L << 20);
            InputStream decoded =
                    switch (magic) {
                        case 0x1f -> new java.util.zip.GZIPInputStream(stream);
                        case 0x78 -> new java.util.zip.InflaterInputStream(stream);
                        default -> stream;
                    };
            CompoundTag root;
            String author;
            try (var input = new DataInputStream(decoded)) {
                var file = NbtIo.read(input, budget);
                author = credit(file);
                root = Schematics.convert(file);
            }
            if (!root.contains("blocks", 9)
                    || !root.contains("size", 9)
                    || (!root.contains("palette", 9) && !root.contains("palettes", 9)))
                throw new IOException("Expected a Java structure with size, blocks and palette");
            int version = NbtUtils.getDataVersion(root, 500);
            int current =
                    net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion();
            root.remove("entities");
            if (playerUpload) {
                for (var block : root.getList("blocks", 10)) ((CompoundTag) block).remove("nbt");
            }
            if (version < current) {
                try {
                    root =
                            net.minecraft.util.datafix.DataFixTypes.STRUCTURE
                                    .updateToCurrentVersion(
                                            server.getFixerUpper(), root.copy(), version);
                } catch (RuntimeException ex) {
                    LogUtils.getLogger()
                            .warn("Version conversion failed for {}, trying raw palette", key, ex);
                }
            }
            ListTag size = root.getList("size", 3);
            int w = size.getInt(0), h = size.getInt(1), l = size.getInt(2);
            if (w < 1 || h < 1 || l < 1 || w > 256 || l > 256 || h > 256 || w * h * l > 500000)
                throw new IOException("Invalid dimensions");
            if (root.contains("palettes")) {
                root.put("palette", root.getList("palettes", 9).getList(0));
                root.remove("palettes");
            }
            root.remove("entities");
            ListTag palette = root.getList("palette", 10), blocks = root.getList("blocks", 10);
            if (playerUpload && (palette.size() > 4096 || w * h * l > Policy.get(6)))
                throw new IOException("Above server structure size limit");
            var replaced = new BitSet();
            int substitutions = 0;
            for (int i = 0; i < palette.size(); i++) {
                var id = new ResourceLocation(palette.getCompound(i).getString("Name"));
                // Match the shapes of newer vanilla blocks on 1.20.1.
                if (id.getNamespace().equals("minecraft")) {
                    String legacy = switch (id.getPath()) {
                        case "short_grass" -> "grass";
                        case "chiseled_tuff_bricks" -> "chiseled_stone_bricks";
                        case "polished_tuff" -> "polished_andesite";
                        case "polished_tuff_slab" -> "polished_andesite_slab";
                        case "polished_tuff_stairs" -> "polished_andesite_stairs";
                        case "polished_tuff_wall", "tuff_wall" -> "andesite_wall";
                        case "tuff_brick_stairs" -> "stone_brick_stairs";
                        case "tuff_bricks" -> "stone_bricks";
                        case "tuff_stairs" -> "andesite_stairs";
                        case "waxed_copper_bulb" -> "shroomlight";
                        case "waxed_exposed_copper_door" -> "jungle_door";
                        case "waxed_exposed_copper_trapdoor" -> "jungle_trapdoor";
                        default -> null;
                    };
                    if (legacy != null) {
                        id = new ResourceLocation("minecraft", legacy);
                        palette.getCompound(i).putString("Name", id.toString());
                        if (legacy.equals("shroomlight")) palette.getCompound(i).remove("Properties");
                    }
                }
                if (playerUpload) {
                    if (id.getPath().length() > 128
                            || id.getPath().contains("command_block")
                            || Set.of(
                                            "structure_block",
                                            "jigsaw",
                                            "tnt",
                                            "spawner",
                                            "lava",
                                            "fire",
                                            "end_portal",
                                            "bedrock",
                                            "barrier")
                                    .contains(id.getPath()))
                        throw new IOException("Restricted block in player upload");
                    if (!id.getNamespace().equals("minecraft") || !Imports.safe(id.getPath())) {
                        var air = new CompoundTag();
                        air.putString("Name", "minecraft:air");
                        palette.set(i, air);
                        replaced.set(i);
                        continue;
                    }
                    var state = palette.getCompound(i);
                    var clean = new CompoundTag();
                    clean.putString("Name", id.toString());
                    var props = state.getCompound("Properties");
                    if (props.size() > 32) throw new IOException("Invalid block properties");
                    for (String k : props.getAllKeys())
                        if (k.length() > 64
                                || !props.contains(k, 8)
                                || props.getString(k).length() > 64)
                            throw new IOException("Invalid block properties");
                    if (!props.isEmpty()) clean.put("Properties", props);
                    palette.set(i, clean);
                }
                if (!BuiltInRegistries.BLOCK.containsKey(id)) {
                    LogUtils.getLogger().warn("{}: omitting {}", key, id);
                    var fallback = new CompoundTag();
                    fallback.putString("Name", "minecraft:air");
                    palette.set(i, fallback);
                    replaced.set(i);
                }
            }
            var seen = new BitSet();
            var kept = new ListTag();
            for (int i = 0; i < blocks.size(); i++) {
                var block = blocks.getCompound(i);
                int state = block.getInt("state");
                if (state < 0 || state >= palette.size())
                    throw new IOException("Invalid palette index");
                if (replaced.get(state)) {
                    block.remove("nbt");
                    substitutions++;
                }
                String name = palette.getCompound(state).getString("Name");
                if (Set.of("air", "cave_air", "void_air", "structure_void")
                        .contains(name.replace("minecraft:", ""))) {

                    continue;
                }
                var pos = block.getList("pos", 3);
                int x = pos.getInt(0),
                        y = pos.getInt(1),
                        z = pos.getInt(2),
                        index = (x * h + y) * l + z;
                if (pos.size() != 3
                        || x < 0
                        || x >= w
                        || y < 0
                        || y >= h
                        || z < 0
                        || z >= l
                        || seen.get(index)) throw new IOException("Invalid block position");
                seen.set(index);
                kept.add(block);
            }
            blocks = kept;
            root.put("blocks", kept);
            if (blocks.isEmpty()) throw new IOException("No supported building blocks");
            var template = new StructureTemplate();
            template.load(server.registryAccess().lookupOrThrow(Registries.BLOCK), root);
            var meta = metadata(key, author, w, h, l, blocks.size(), substitutions);
            var preview = new CompoundTag();
            preview.put("palette", palette);
            int[] points = new int[blocks.size() * 2];
            for (int i = 0; i < blocks.size(); i++) {
                var b = blocks.getCompound(i);
                var pos = b.getList("pos", 3);
                points[i * 2] = pos.getInt(0) | (pos.getInt(1) << 9) | (pos.getInt(2) << 17);
                points[i * 2 + 1] = b.getInt("state");
            }
            preview.putIntArray("points", points);
            var out = new ByteArrayOutputStream();
            NbtIo.writeCompressed(preview, out);
            byte[] png = null;
            if (image != null)
                try (var in = image.open()) {
                    byte[] bytes = in.readNBytes(800001);
                    if (bytes.length >= 24 && bytes.length <= 800000) {
                        var header = java.nio.ByteBuffer.wrap(bytes);
                        int width = header.getInt(16), height = header.getInt(20);
                        if (header.getLong(0) == 0x89504E470D0A1A0AL
                                && width > 0
                                && height > 0
                                && width <= 4096
                                && height <= 4096) png = bytes;
                    }
                } catch (IOException ignored) {
                }
            int[] cells = new int[blocks.size()];
            for (int i = 0; i < cells.length; i++) cells[i] = points[i * 2];
            return new House(meta, template, out.toByteArray(), png, cells);
        }
    }

    static CompoundTag metadata(
            String key, String author, int w, int h, int l, int count, int substitutions)
            throws IOException {
        var meta = new CompoundTag();
        JsonObject o = overrides.has(key) ? overrides.getAsJsonObject(key) : new JsonObject();
        String title =
                Arrays.stream(key.split("[_ /.-]+"))
                        .filter(s -> !s.isBlank())
                        .map(s -> Character.toUpperCase(s.charAt(0)) + s.substring(1))
                        .collect(Collectors.joining(" "));
        if (key.equals("ivy_overgrown_house")) title = "Ivy’s Overgrown House";
        if (key.equals("ivy_starter_house")) title = "Ivy’s Starter House";
        if (key.equals("medieval_town_hall")) title = "Medieval Town Hall & Watchtower";
        long base = baseQuote(w, h, l, count, Housy.PERCENT.get());
        boolean fixed = false;
        long price = scalePrice(base, CurrencyManager.effectiveRate());
        if (o.has("price")) {
            String overrideCurrency =
                    o.has("currency") ? o.get("currency").getAsString() : "emeralds";
            if (CurrencyManager.active().id().equals(overrideCurrency)) {
                price = o.get("price").getAsLong();
                fixed = true;
            }
        }
        if (price <= 0) throw new IOException("Invalid price");
        if (o.has("author")) author = o.get("author").getAsString().strip();
        if (author.length() <= 64
                && !author.isBlank()
                && author.indexOf('§') < 0
                && author.codePoints()
                        .noneMatch(
                                c ->
                                        Character.isISOControl(c)
                                                || Character.getType(c) == Character.FORMAT))
            meta.putString("author", author);
        meta.putInt("replaced", substitutions);
        meta.putBoolean("fixed", fixed);
        meta.putString("id", key);
        meta.putString("defaultName", title);
        meta.putBoolean("renamed", o.has("name"));
        meta.putString("name", o.has("name") ? o.get("name").getAsString() : title);
        meta.putInt("offset", o.has("yOffset") ? o.get("yOffset").getAsInt() : 0);
        meta.putString("tier", tier(base));
        meta.putLong("price", price);
        meta.putInt("count", count);
        meta.putInt("w", w);
        meta.putInt("h", h);
        meta.putInt("l", l);
        return meta;
    }
}
