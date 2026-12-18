package dev.housy;

import com.google.gson.*;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.file.*;

final class FixedPrices {
    static final int MAX = 2_000_000_000;

    static int automatic(CompoundTag m) {
        return Catalogue.price(m.getInt("w"), m.getInt("h"), m.getInt("l"), m.getInt("count"));
    }

    // Preserve names, placement offsets and unrelated entries. Reject edits against stale data.
    static JsonObject save(Path file, JsonObject expected, String key, Integer price)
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
        if (price == null) entry.remove("price");
        else entry.addProperty("price", price);
        if (entry.size() == 0) disk.remove(key);
        else disk.add(key, entry);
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
        return disk;
    }

    static void handle(ServerPlayer p, CompoundTag tag) {
        if (!Imports.allowed(p)) return;
        String key = tag.getString("id");
        var house = Catalogue.houses.get(key);
        if (house == null) return;
        var m = house.meta();
        Integer value = null;
        if (tag.getString("action").equals("fixed")) {
            if (!tag.contains("price", 3)) return;
            value = tag.getInt("price");
            if (value < 1 || value > MAX) return;
        } else if (!m.getBoolean("fixed")) return;
        try {
            Catalogue.overrides =
                    save(Catalogue.dir.resolve("overrides.json"), Catalogue.overrides, key, value);
        } catch (Exception ex) {
            com.mojang.logging.LogUtils.getLogger().warn("Could not save house price", ex);
            var failure = Housy.message("priceResult");
            failure.putString("error", "Check overrides.json and reload");
            Housy.send(p, failure);
            return;
        }
        int price = value == null ? automatic(m) : value;
        m.putBoolean("fixed", value != null);
        m.putInt("price", price);
        m.putString("tier", Catalogue.tier(price));
        Catalogue.revision++;
        p.serverLevel().getServer().getPlayerList().getPlayers().forEach(Housy::sync);
        var reply = Housy.message("priceResult");
        reply.putString("selected", key);
        Housy.send(p, reply);
    }
}
