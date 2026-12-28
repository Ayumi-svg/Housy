package dev.housy;

import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.*;
import java.nio.file.*;
import java.util.*;

final class Imports {
    static final int LIMIT = 8 << 20, CHUNK = 24000;

    record Upload(String key, ByteArrayOutputStream data) {}

    record Entry(Path path, UUID owner, String user, int mode) {}

    static final Map<String, Entry> entries = new HashMap<>();
    static final Map<ServerPlayer, Upload> active = new WeakHashMap<>();
    static final Map<ServerPlayer, Long> cooldown = new WeakHashMap<>();

    static boolean allowed(ServerPlayer p) {
        return p.hasPermissions(4)
                || p.serverLevel().getServer().isSingleplayerOwner(p.getGameProfile());
    }

    // Restrict untrusted uploads to ordinary building materials and decorations.
    private static final java.util.regex.Pattern MATERIAL =
            java.util.regex.Pattern.compile(
                    "(?:(?:dark_oak|oak|spruce|acacia|birch|cherry|jungle|mangrove|bamboo|crimson|warped|stripped_.*)_(?:wood|log|stem|hyphae|planks|fence|fence_gate|door|trapdoor|button|pressure_plate|leaves|sign|wall_sign)|[a-z_]+_(?:stairs|slab|wall|wool|carpet|terracotta|concrete|bricks|glass|glass_pane|bed|banner|tulip)|(?:polished_|smooth_|chiseled_|cracked_|mossy_)?(?:andesite|diorite|granite|blackstone|stone|sandstone|red_sandstone|deepslate|basalt|tuff|cobblestone|stone_bricks|deepslate_bricks|deepslate_tiles)|air|cave_air|void_air|structure_void|glass|glass_pane|bricks|dirt|coarse_dirt|grass_block|dirt_path|terracotta|clay|moss_block|mud|packed_mud|snow|snow_block|short_grass|tall_grass|fern|torch|wall_torch|lantern|soul_lantern|chain|ladder|bookshelf|crafting_table|furnace|barrel|chest|flower_pot|poppy|dandelion|vine|hay_block|scaffolding|cobblestone|cobbled_deepslate|quartz_block|quartz_pillar|sea_lantern|glowstone|sand|gravel)");

    static boolean safe(String name) {
        return MATERIAL.matcher(name).matches();
    }

    static int used(ServerPlayer p) {
        return (int) entries.values().stream().filter(e -> p.getUUID().equals(e.owner)).count();
    }

    static boolean visible(ServerPlayer p, String id, boolean review) {
        Entry e = entries.get(id);
        if (e == null || e.mode == 1) return true;
        return e.mode == 0 ? p.getUUID().equals(e.owner) : review && allowed(p);
    }

    static Path folder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("housy");
    }

    static void load(MinecraftServer server) {
        active.clear();
        for (int mode = 0; mode < 3; mode++) {
            var dir = folder(server).resolve(Policy.MODES[mode]);
            if (!Files.isDirectory(dir)) continue;
            try (var files = Files.list(dir)) {
                for (Path path : files.filter(f -> Schematics.accepts(f.toString())).toList()) {
                    try {
                        String[] parts = path.getFileName().toString().split("~", 4);
                        String id = "@" + UUID.fromString(parts[0]);
                        var e = new Entry(path, UUID.fromString(parts[1]), parts[2], mode);
                        String key = parts[3].substring(0, parts[3].lastIndexOf('.'));
                        var house =
                                Catalogue.parse(server, id, () -> Files.newInputStream(path), null);
                        if (parts[3].endsWith(".nbt")) {
                            // Sanitized files retain the skipped count across restarts.
                            if (parts[2].contains("+")) {
                                String[] info = parts[2].split("[+]", 2);
                                house.meta().putInt("replaced", Integer.parseInt(info[1]));
                                e = new Entry(path, e.owner, info[0], mode);
                            }
                        }
                        install(id, key, house, e);
                    } catch (Exception ex) {
                        com.mojang.logging.LogUtils.getLogger().warn("Skipping {}", path, ex);
                    }
                }
            } catch (IOException ex) {
                com.mojang.logging.LogUtils.getLogger().warn("Cannot list {}", dir, ex);
            }
        }
    }

    static void install(String id, String key, Catalogue.House house, Entry e) {
        var m = house.meta();
        String title =
                Arrays.stream(key.split("[_-]+"))
                        .filter(v -> !v.isEmpty())
                        .map(v -> Character.toUpperCase(v.charAt(0)) + v.substring(1))
                        .collect(java.util.stream.Collectors.joining(" "));
        m.putString("defaultName", title);
        if (!m.getBoolean("renamed")) m.putString("name", title);
        entries.put(id, e);
        Catalogue.houses.put(id, house);
    }

    static void describe(ServerPlayer p, CompoundTag copy) {
        String id = copy.getString("id");
        if (p.getData(Housy.FAVORITES.get()).contains(id)) copy.putBoolean("favorite", true);
        Entry e = entries.get(id);
        if (e == null) return;
        copy.putBoolean("removable", allowed(p));
        copy.putBoolean("mine", p.getUUID().equals(e.owner));
        copy.putBoolean("review", e.mode == 2);
        copy.putString("uploader", e.user);
        if (e.owner != null
                && e.mode == 1
                && !p.getPersistentData().getCompound("housy_seen").contains(id))
            copy.putBoolean("fresh", true);
    }

    static void seen(ServerPlayer p, String id) {
        var e = entries.get(id);
        if (e == null || e.owner == null || e.mode != 1) return;
        var root = p.getPersistentData();
        var seen = root.getCompound("housy_seen");
        seen.putBoolean(id, true);
        root.put("housy_seen", seen);
    }

    // Unique additions cannot invalidate a purchase. Send just one entry to its audience.
    static void announce(MinecraftServer server, String id) {
        var e = entries.get(id);
        for (var q : server.getPlayerList().getPlayers()) {
            if (!visible(q, id, true) && !q.getUUID().equals(e.owner)) continue;
            var packet = Housy.message("addition");
            packet.putInt("used", used(q));
            if (visible(q, id, true)) {
                var copy = Catalogue.houses.get(id).meta().copy();
                long autoPrice = FixedPrices.automatic(copy);
                Currency c = CurrencyManager.active();
                copy.putLong("automatic", autoPrice);
                copy.putString("formattedPrice", c.format(copy.getLong("price")));
                copy.putString("formattedAuto", c.format(autoPrice));
                describe(q, copy);
                packet.put("entry", copy);
            }
            Housy.send(q, packet);
        }
    }

    static void refresh(MinecraftServer server) {
        Catalogue.revision++;
        server.getPlayerList().getPlayers().forEach(Housy::sync);
    }

    static void notifyMods(MinecraftServer server, String text) {
        for (var p : server.getPlayerList().getPlayers())
            if (allowed(p)) p.sendSystemMessage(Component.literal("Housy • " + text));
    }

    static void moderate(ServerPlayer p, String id, boolean approve) {
        var e = entries.get(id);
        if (!allowed(p) || e == null || !visible(p, id, true) || approve && e.mode != 2) return;
        var server = p.serverLevel().getServer();
        var name = Catalogue.houses.get(id).meta().getString("name");
        try {
            Path dir =
                    approve
                            ? folder(server).resolve("Shared")
                            : e.owner == null
                                    ? Catalogue.dir.resolve("archive")
                                    : folder(server).resolve("archive");
            Files.createDirectories(dir);
            Path dest =
                    dir.resolve((approve ? "" : UUID.randomUUID() + "~") + e.path.getFileName());
            Files.move(e.path, dest);
            if (approve) {
                entries.put(id, new Entry(dest, e.owner, e.user, 1));
                notifyMods(server, e.user + " shared " + name);
            } else {
                entries.remove(id);
                Catalogue.houses.remove(id);
                if (e.owner == null) Catalogue.scan(server);
            }
            if (approve) announce(server, id);
            else refresh(server);
            if (e.owner != null) {
                var owner = server.getPlayerList().getPlayer(e.owner);
                if (owner != null)
                    owner.sendSystemMessage(
                            Component.literal(
                                    "Housy • "
                                            + name
                                            + (approve
                                                    ? " approved"
                                                    : e.mode == 2 ? " declined" : " removed")));
            }
        } catch (IOException ex) {
            p.sendSystemMessage(
                    Component.literal("Housy • File move failed. Check server storage."));
        }
    }

    static void receive(ServerPlayer p, CompoundTag t) {
        if (!Policy.permits(p, 0)) {
            active.remove(p);
            return;
        }
        String key = t.getString("id");
        var reply = Housy.message("result");
        try {
            if (!key.matches("[a-z0-9][a-z0-9_-]{0,79}"))
                throw new IOException("Use a short filename with letters or numbers");
            boolean mod = allowed(p);
            if (!mod && used(p) >= Policy.get(5)) throw new IOException("Import limit reached");
            byte[] part = t.getByteArray("data");
            if (t.getInt("at") == 0) active.put(p, new Upload(key, new ByteArrayOutputStream()));
            var upload = active.get(p);
            if (upload == null
                    || !key.equals(upload.key())
                    || upload.data().size() != t.getInt("at")
                    || part.length < 1
                    || part.length > CHUNK
                    || upload.data().size() + part.length > LIMIT)
                throw new IOException("Invalid upload or file too large");
            upload.data().writeBytes(part);
            if (!t.getBoolean("last")) return;
            active.remove(p);
            var server = p.serverLevel().getServer();
            long now = server.getTickCount();
            if (!mod && cooldown.getOrDefault(p, -1L) > now)
                throw new IOException("Wait a few seconds before importing again");
            if (!mod) cooldown.put(p, now + 100);
            String ext = t.getString("ext");
            if (ext.isEmpty()) ext = ".nbt";
            if (!Set.of(".nbt", ".litematic", ".schem", ".schematic").contains(ext))
                throw new IOException("Unsupported format");
            int mode = mod ? 1 : Policy.get(4);
            String user = p.getGameProfile().getName().replaceAll("[^A-Za-z0-9_-]", "_");
            String file = UUID.randomUUID().toString(), id = "@" + file;
            for (var entry : entries.values())
                if (p.getUUID().equals(entry.owner)
                        && entry.path
                                .getFileName()
                                .toString()
                                .split("~", 4)[3]
                                .startsWith(key + "."))
                    throw new IOException("Rename this file before importing again");
            byte[] bytes = upload.data().toByteArray();
            var house =
                    Catalogue.parse(server, id, () -> new ByteArrayInputStream(bytes), null, !mod);
            var m = house.meta();
            if (m.getInt("w") * m.getInt("h") * m.getInt("l") > Policy.get(6))
                throw new IOException("Above server structure size limit");
            Path dir = folder(server).resolve(Policy.MODES[mode]);
            Files.createDirectories(dir);
            Path dest =
                    dir.resolve(
                            file
                                    + "~"
                                    + p.getUUID()
                                    + "~"
                                    + user
                                    + (mod ? "" : "+" + m.getInt("replaced"))
                                    + "~"
                                    + key
                                    + (mod ? ext : ".nbt"));
            var temp = Files.createTempFile(dir, "import", ".tmp");
            try {
                if (mod) Files.write(temp, bytes);
                else {
                    var clean = house.template().save(new CompoundTag());
                    if (m.contains("author")) clean.putString("author", m.getString("author"));
                    NbtIo.writeCompressed(clean, temp);
                }
                Files.move(temp, dest);
            } finally {
                Files.deleteIfExists(temp);
            }
            install(id, key, house, new Entry(dest, p.getUUID(), user, mode));
            if (mode != 0)
                notifyMods(
                        server,
                        user + (mode == 1 ? " shared " : " submitted ") + m.getString("name"));
            announce(server, id);
            if (mode == 2) reply.putString("notice", "Submitted for admin review");
            else reply.putString("selected", id);
        } catch (Exception ex) {
            active.remove(p);
            reply.putString(
                    "error",
                    ex instanceof IOException
                                    && ex.getMessage() != null
                                    && !(ex instanceof FileSystemException)
                            ? ex.getMessage()
                            : "Cannot import. Check structure format.");
        }
        Housy.send(p, reply);
    }
}
