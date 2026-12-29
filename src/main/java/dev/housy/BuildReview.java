package dev.housy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.*;

// Only the server owns the undo journal. Capture the actual placement, including partial builds.
final class BuildReview {
    static CompoundTag current(ServerPlayer p) {
        return p.getData(Housy.REVIEW.get());
    }

    static CompoundTag summary(ServerPlayer p) {
        return current(p).getCompound("summary").copy();
    }

    static void record(
            ServerPlayer p,
            CompoundTag meta,
            BlockPos origin,
            int rotation,
            boolean mirror,
            long cost,
            String currencyId,
            int[] cells,
            BitSet blocked,
            BitSet cave,
            BitSet emptyVoid,
            Map<Integer, BlockState> replacedTerrain,
            Map<BlockPos, BlockState> carvedTerrain) {
        var level = p.serverLevel();
        var info = new CompoundTag();
        info.putUUID("build", UUID.randomUUID());
        info.putString("id", meta.getString("id"));
        info.putString("name", meta.getString("name"));
        info.putString("world", level.dimension().location().toString());
        info.putLong("pos", origin.asLong());
        info.putInt("rotation", rotation);
        info.putBoolean("mirror", mirror);
        info.putLong("cost", cost);
        String cid = currencyId == null || currencyId.isEmpty() ? "emeralds" : currencyId;
        info.putString("currency", cid);
        Currency c = CurrencyManager.byId(cid);
        info.putString("formattedCost", cost <= 0 ? "Free" : c != null ? c.format(cost) : Long.toString(cost));
        var journal = new CompoundTag();
        var palette = new ListTag();
        var states = new IdentityHashMap<BlockState, Integer>();
        var entities = new CompoundTag();
        int[] points = new int[(cells.length - blocked.cardinality()) * 2];
        int next = 0;
        var pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < cells.length; i++) {
            if (blocked.get(i)) continue;
            Placement.locateCell(pos, origin, rotation, mirror, cells[i]);
            var state = level.getBlockState(pos);
            if (state.isAir()) continue;
            int index =
                    states.computeIfAbsent(
                            state,
                            s -> {
                                palette.add(NbtUtils.writeBlockState(s));
                                return palette.size() - 1;
                            });
            points[next++] = cells[i];
            points[next++] = (index << 2) | (cave.get(i) ? 1 : emptyVoid.get(i) ? 2 : 0);
            if (state.hasBlockEntity()) {
                var be = level.getBlockEntity(pos);
                if (be != null)
                    entities.put(
                            Integer.toString(cells[i]),
                            be.saveWithFullMetadata(level.registryAccess()));
            }
        }
        journal.put("summary", info);
        journal.put("palette", palette);
        journal.put("entities", entities);
        journal.putIntArray("cells", next == points.length ? points : Arrays.copyOf(points, next));
        if (replacedTerrain != null && !replacedTerrain.isEmpty()) {
            var terrain = new CompoundTag();
            var terrainPalette = new ListTag();
            var terrainStates = new IdentityHashMap<BlockState, Integer>();
            int[] tPoints = new int[replacedTerrain.size() * 2];
            int tNext = 0;
            for (var entry : replacedTerrain.entrySet()) {
                int idx =
                        terrainStates.computeIfAbsent(
                                entry.getValue(),
                                s -> {
                                    terrainPalette.add(NbtUtils.writeBlockState(s));
                                    return terrainPalette.size() - 1;
                                });
                tPoints[tNext++] = entry.getKey();
                tPoints[tNext++] = idx;
            }
            terrain.put("palette", terrainPalette);
            terrain.putIntArray("cells", tPoints);
            journal.put("terrain", terrain);
        }
        if (carvedTerrain != null && !carvedTerrain.isEmpty()) {
            var carved = new CompoundTag();
            var carvedPalette = new ListTag();
            var carvedStates = new IdentityHashMap<BlockState, Integer>();
            long[] cPos = new long[carvedTerrain.size()];
            int[] cIdx = new int[carvedTerrain.size()];
            int cNext = 0;
            for (var entry : carvedTerrain.entrySet()) {
                int idx =
                        carvedStates.computeIfAbsent(
                                entry.getValue(),
                                s -> {
                                    carvedPalette.add(NbtUtils.writeBlockState(s));
                                    return carvedPalette.size() - 1;
                                });
                cPos[cNext] = entry.getKey().asLong();
                cIdx[cNext] = idx;
                cNext++;
            }
            carved.put("palette", carvedPalette);
            carved.putLongArray("pos", cPos);
            carved.putIntArray("states", cIdx);
            journal.put("carved", carved);
        }
        for (String k : List.of("w", "h", "l")) journal.putInt(k, meta.getInt(k));
        p.setData(Housy.REVIEW.get(), journal);
    }

    // A door can open, crops can grow and redstone can change during inspection.
    // Keep checking identity and structural properties, including double slabs and waterlogging.
    private static final Set<String> VOLATILE =
            Set.of("open", "powered", "power", "distance", "moisture", "age", "snowy", "lit");

    private static boolean matches(BlockState state, BlockState expected) {
        if (state == expected) return true;
        if (state.getBlock() != expected.getBlock()) return false;
        for (var prop : state.getProperties()) {
            if (!VOLATILE.contains(prop.getName())
                    && !state.getValue(prop).equals(expected.getValue(prop))) return false;
        }
        return true;
    }

    // Null means success. Never trust a client-provided price, coordinate or schematic.
    static String resolve(ServerPlayer p, UUID build, boolean undo) {
        var journal = current(p);
        var info = journal.getCompound("summary");
        if (!info.hasUUID("build") || !info.getUUID("build").equals(build)) return "Review expired";
        if (!undo) {
            p.removeData(Housy.REVIEW.get());
            return null;
        }
        var level = p.serverLevel();
        if (!p.isAlive() || p.isSpectator() || !p.mayBuild()) return "Building permission required";
        if (!level.dimension().location().toString().equals(info.getString("world")))
            return "Return to the original dimension";
        var origin = BlockPos.of(info.getLong("pos"));
        int rot = info.getInt("rotation");
        boolean mirror = info.getBoolean("mirror");
        var pos = new BlockPos.MutableBlockPos();
        Placement.locate(
                pos,
                origin,
                rot,
                mirror,
                journal.getInt("w") - 1,
                journal.getInt("h") - 1,
                journal.getInt("l") - 1);
        var box = AABB.encapsulatingFullBlocks(origin, pos);
        if (Placement.distance(p.position(), box) > Housy.RANGE.get())
            return "Move closer to the house";
        if (!level.getWorldBorder().isWithinBounds(box)
                || !level.hasChunksAt(
                        Math.min(origin.getX(), pos.getX()),
                        Math.min(origin.getZ(), pos.getZ()),
                        Math.max(origin.getX(), pos.getX()),
                        Math.max(origin.getZ(), pos.getZ()))) return "Load the entire build area";
        if (!level.getEntitiesOfClass(
                        net.minecraft.world.entity.player.Player.class, box, e -> !e.isSpectator())
                .isEmpty()) return "Move players outside the house";
        long cost = info.getLong("cost");
        String currencyId = info.contains("currency") ? info.getString("currency") : "emeralds";
        Currency target = CurrencyManager.byId(currencyId);
        long bank = CurrencyManager.bankBalance(p, currencyId);
        if (cost < 0 || ((target == null || target.usesHousyBank()) && bank > Long.MAX_VALUE - cost))
            return "Make room in your bank";
        var palette = journal.getList("palette", 10);
        var states = new BlockState[palette.size()];
        for (int i = 0; i < states.length; i++)
            states[i] =
                    NbtUtils.readBlockState(
                            BuiltInRegistries.BLOCK.asLookup(), palette.getCompound(i));
        var entities = journal.getCompound("entities");
        int[] points = journal.getIntArray("cells");
        // Complete validation before touching a single block.
        for (int i = 0; i < points.length; i += 2) {
            Placement.locateCell(pos, origin, rot, mirror, points[i]);
            if (!level.mayInteract(p, pos)) return "Protected at " + pos.toShortString();
            var state = level.getBlockState(pos);
            var expected = states[points[i + 1] >>> 2];
            if (expected.isAir() || !matches(state, expected))
                return "Block changed at " + pos.toShortString();
            if (state.hasBlockEntity()) {
                var be = level.getBlockEntity(pos);
                if (be == null
                        || !be.saveWithFullMetadata(level.registryAccess())
                                .equals(entities.get(Integer.toString(points[i]))))
                    return "Contents changed at " + pos.toShortString();
            }
        }
        var restoreTerrain = new HashMap<Integer, BlockState>();
        if (journal.contains("terrain", 10)) {
            var terrain = journal.getCompound("terrain");
            var tp = terrain.getList("palette", 10);
            var tStates = new BlockState[tp.size()];
            for (int i = 0; i < tStates.length; i++)
                tStates[i] =
                        NbtUtils.readBlockState(
                                BuiltInRegistries.BLOCK.asLookup(), tp.getCompound(i));
            int[] tPoints = terrain.getIntArray("cells");
            for (int i = 0; i + 1 < tPoints.length; i += 2) {
                int idx = tPoints[i + 1];
                if (idx >= 0 && idx < tStates.length) restoreTerrain.put(tPoints[i], tStates[idx]);
            }
        }
        var restoreCarvedPos = new long[0];
        var restoreCarvedIdx = new int[0];
        var restoreCarvedStates = new BlockState[0];
        if (journal.contains("carved", 10)) {
            var carved = journal.getCompound("carved");
            var cp = carved.getList("palette", 10);
            restoreCarvedStates = new BlockState[cp.size()];
            for (int i = 0; i < restoreCarvedStates.length; i++)
                restoreCarvedStates[i] =
                        NbtUtils.readBlockState(
                                BuiltInRegistries.BLOCK.asLookup(), cp.getCompound(i));
            restoreCarvedPos = carved.getLongArray("pos");
            restoreCarvedIdx = carved.getIntArray("states");
            for (long packed : restoreCarvedPos) {
                var cpos = BlockPos.of(packed);
                if (!level.mayInteract(p, cpos)) return "Protected at " + cpos.toShortString();
            }
        }
        p.removeData(Housy.REVIEW.get());
        for (int i = points.length - 2; i >= 0; i -= 2) {
            Placement.locateCell(pos, origin, rot, mirror, points[i]);
            // This pass runs synchronously. Removing supports can change adjacent states
            // after validation. Restore all owned positions, including those neighbors.
            if (level.getBlockState(pos).hasBlockEntity()) level.removeBlockEntity(pos);
            var restore = restoreTerrain.get(points[i]);
            if (restore == null) {
                var air =
                        switch (points[i + 1] & 3) {
                            case 1 -> Blocks.CAVE_AIR;
                            case 2 -> Blocks.VOID_AIR;
                            default -> Blocks.AIR;
                        };
                restore = air.defaultBlockState();
            }
            level.setBlock(
                    pos,
                    restore,
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
        }
        for (int i = 0; i < restoreCarvedPos.length && i < restoreCarvedIdx.length; i++) {
            int idx = restoreCarvedIdx[i];
            if (idx < 0 || idx >= restoreCarvedStates.length) continue;
            level.setBlock(
                    BlockPos.of(restoreCarvedPos[i]),
                    restoreCarvedStates[idx],
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
        }
        if (cost > 0) {
            if (!CurrencyManager.refund(p, currencyId, cost))
                p.sendSystemMessage(
                        net.minecraft.network.chat.Component.literal(
                                "Housy • Could not refund " + cost + " (" + currencyId + ")"));
            else if (target == null)
                p.sendSystemMessage(
                        net.minecraft.network.chat.Component.literal(
                                "Housy • Original currency unavailable; saved in "
                                        + currencyId
                                        + " bank."));
        }
        return null;
    }
}
