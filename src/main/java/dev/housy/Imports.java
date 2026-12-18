package dev.housy;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

import java.io.*;
import java.nio.file.*;
import java.util.*;

final class Imports {
    static final int LIMIT = 8 << 20, CHUNK = 24000;

    record Upload(String key, ByteArrayOutputStream data) {}

    static final Map<ServerPlayer, Upload> active = new WeakHashMap<>();

    static boolean allowed(ServerPlayer p) {
        return p.hasPermissions(4)
                || p.serverLevel().getServer().isSingleplayerOwner(p.getGameProfile());
    }

    static void receive(ServerPlayer p, CompoundTag t) {
        if (!allowed(p)) return;
        String key = t.getString("id");
        var reply = Housy.message("result");
        try {
            if (!key.matches("[a-z0-9][a-z0-9_-]{0,79}"))
                throw new IOException("Use a short filename with letters or numbers");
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
            if (Catalogue.houses.containsKey(key))
                throw new IOException("Name already used. Rename your file.");
            byte[] bytes = upload.data().toByteArray();
            var house = Catalogue.parse(server, key, () -> new ByteArrayInputStream(bytes), null);
            String ext = t.getString("ext");
            if (ext.isEmpty()) ext = ".nbt";
            if (!Set.of(".nbt", ".litematic", ".schem", ".schematic").contains(ext))
                throw new IOException("Unsupported format");
            Path dest = Catalogue.dir.resolve("structures").resolve(key + ext);
            Files.write(dest, bytes, StandardOpenOption.CREATE_NEW);
            Catalogue.houses.put(key, house);
            Catalogue.revision++;
            server.getPlayerList().getPlayers().forEach(Housy::sync);
            reply.putString("selected", key);
        } catch (Exception ex) {
            active.remove(p);
            com.mojang.logging.LogUtils.getLogger().warn("Cannot import {}", key, ex);
            reply.putString(
                    "error",
                    ex instanceof IOException
                                    && ex.getMessage() != null
                                    && !(ex instanceof FileSystemException)
                            ? ex.getMessage()
                            : "Cannot import. Check structure format and server log.");
        }
        Housy.send(p, reply);
    }
}
