package dev.housy;

import com.google.gson.*;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.file.*;

final class FixedPrices {
    static final long MAX = 999_999_999_999L;

    static long automatic(CompoundTag m) {
        return Catalogue.price(m.getInt("w"), m.getInt("h"), m.getInt("l"), m.getInt("count"));
    }

    // Preserve names, placement offsets and unrelated entries. Reject edits against stale data.
    static JsonObject save(Path file, JsonObject expected, String key, Long price)
            throws IOException {
        return save(file, expected, key, price, CurrencyManager.active().id());
    }

    static JsonObject save(
            Path file, JsonObject expected, String key, Long price, String currencyId)
            throws IOException {
        if (price != null && (price < 1 || price > MAX))
            throw new IllegalArgumentException("Invalid price");
        var disk =
                Files.exists(file)
                        ? JsonParser.parseString(Files.readString(file)).getAsJsonObject()
                        : new JsonObject();
        if (!disk.equals(expected))
            throw new IOException("Overrides changed on disk. Run /housy reload.");
        JsonObject entry = disk.has(key) ? disk.getAsJsonObject(key) : new JsonObject();
        if (price == null) {
            entry.remove("price");
            entry.remove("currency");
        } else {
            entry.addProperty("price", price);
            entry.addProperty("currency", currencyId == null || currencyId.isEmpty() ? "emeralds" : currencyId);
        }
        if (entry.size() == 0) disk.remove(key);
        else disk.add(key, entry);
        writeDisk(file, disk);
        return disk;
    }

    static boolean validName(String name) {
        return !name.isBlank()
                && name.length() <= 48
                && name.codePoints()
                        .noneMatch(
                                c ->
                                        c == 167
                                                || Character.isISOControl(c)
                                                || Character.getType(c) == Character.FORMAT
                                                || Character.getType(c) == Character.SURROGATE
                                                || Character.getType(c) == Character.LINE_SEPARATOR
                                                || Character.getType(c)
                                                        == Character.PARAGRAPH_SEPARATOR);
    }

    static JsonObject saveName(Path file, JsonObject expected, String key, String name)
            throws IOException {
        if (name != null && !validName(name))
            throw new IllegalArgumentException("Invalid house name");
        return write(
                file, expected, key, "name", name == null ? null : new JsonPrimitive(name.strip()));
    }

    private static JsonObject write(
            Path file, JsonObject expected, String key, String field, JsonPrimitive value)
            throws IOException {
        var disk =
                Files.exists(file)
                        ? JsonParser.parseString(Files.readString(file)).getAsJsonObject()
                        : new JsonObject();
        if (!disk.equals(expected))
            throw new IOException("Overrides changed on disk. Run /housy reload.");
        JsonObject entry = disk.has(key) ? disk.getAsJsonObject(key) : new JsonObject();
        if (value == null) entry.remove(field);
        else entry.add(field, value);
        if (entry.size() == 0) disk.remove(key);
        else disk.add(key, entry);
        writeDisk(file, disk);
        return disk;
    }

    private static void writeDisk(Path file, JsonObject disk) throws IOException {
        Path temp = Files.createTempFile(file.getParent(), "prices-", ".tmp");
        try {
            Files.writeString(
                    temp, new GsonBuilder().setPrettyPrinting().create().toJson(disk) + "\n");
            Files.move(
                    temp,
                    file,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static void handle(ServerPlayer p, CompoundTag tag) {

        String key = tag.getString("id");
        var house = Catalogue.houses.get(key);
        if (house == null) return;
        var m = house.meta();
        String action = tag.getString("action");
        boolean naming = action.equals("rename") || action.equals("resetName");
        if (!Policy.permits(p, naming ? 1 : 2) || !Imports.visible(p, key, false)) return;
        var file = Catalogue.dir.resolve("overrides.json");
        try {
            if (naming) {
                String name = action.equals("rename") ? tag.getString("name").strip() : null;
                if (name != null && !validName(name)) return;
                Catalogue.overrides = saveName(file, Catalogue.overrides, key, name);
                m.putBoolean("renamed", name != null);
                m.putString("name", name == null ? m.getString("defaultName") : name);
            } else {
                Long value = null;
                if (action.equals("fixed")) {
                    if (!tag.contains("price", 4) && !tag.contains("price", 3)) return;
                    value = tag.getLong("price");
                    if (value < 1 || value > MAX) return;
                } else if (!action.equals("automatic") || !m.getBoolean("fixed")) return;
                Catalogue.overrides =
                        save(file, Catalogue.overrides, key, value, CurrencyManager.active().id());
                long price = value == null ? automatic(m) : value;
                long base =
                        Catalogue.baseQuote(
                                m.getInt("w"),
                                m.getInt("h"),
                                m.getInt("l"),
                                m.getInt("count"),
                                Housy.PERCENT.get());
                m.putBoolean("fixed", value != null);
                m.putLong("price", price);
                m.putString("tier", Catalogue.tier(base));
            }
        } catch (Exception ex) {
            com.mojang.logging.LogUtils.getLogger().warn("Could not save house settings", ex);
            var failure = Housy.message("priceResult");
            failure.putString("error", "Check overrides.json and reload");
            Housy.send(p, failure);
            return;
        }
        Catalogue.revision++;
        p.serverLevel().getServer().getPlayerList().getPlayers().forEach(Housy::sync);
        var reply = Housy.message("priceResult");
        reply.putString("selected", key);
        reply.putBoolean("naming", naming);
        Housy.send(p, reply);
    }
}
