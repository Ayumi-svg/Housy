package dev.housy;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

final class Placement {
    record Result(boolean built, String message, int missing, UUID token) {
        static Result reject(String reason) {
            return new Result(false, reason, 0, null);
        }
    }

    record Offer(
            UUID token,
            int revision,
            String dimension,
            String id,
            BlockPos origin,
            int rotation,
            boolean mirror,
            boolean creative,
            BitSet blocked,
            long expires) {}

    private static final Map<ServerPlayer, Offer> offers = new WeakHashMap<>();

    // Same integer transform as StructureTemplate, without per-voxel allocations.
    static void locate(
            BlockPos.MutableBlockPos out,
            BlockPos origin,
            int rotation,
            boolean mirror,
            int x,
            int y,
            int z) {
        if (mirror) x = -x;
        int dx =
                switch (rotation) {
                    case 1 -> -z;
                    case 2 -> -x;
                    case 3 -> z;
                    default -> x;
                };
        int dz =
                switch (rotation) {
                    case 1 -> x;
                    case 2 -> -z;
                    case 3 -> -x;
                    default -> z;
                };
        out.setWithOffset(origin, dx, y, dz);
    }

    // Preview protocol 10 packs local coordinates in X:9, Y:8, Z:9 bits.
    static void locateCell(
            BlockPos.MutableBlockPos pos, BlockPos origin, int rotation, boolean mirror, int v) {
        locate(pos, origin, rotation, mirror, v & 511, (v >> 9) & 255, v >>> 17);
    }

    static boolean occupied(LevelReader level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return !state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity();
    }

    // Runtime only. Filter before StructureTemplate clears block entities or writes barriers.
    static final StructureProcessor KEEP_EXISTING =
            new StructureProcessor() {
                @Override
                public StructureBlockInfo process(
                        LevelReader level,
                        BlockPos origin,
                        BlockPos pivot,
                        StructureBlockInfo raw,
                        StructureBlockInfo placed,
                        StructurePlaceSettings settings,
                        StructureTemplate template) {
                    return occupied(level, placed.pos()) ? null : placed;
                }

                @Override
                protected StructureProcessorType<?> getType() {
                    return StructureProcessorType.NOP;
                }
            };

    // Rounding up preserves the inclusive integer limit, even for diagonal approaches.
    static int distance(Vec3 feet, AABB box) {
        return (int) Math.ceil(Math.sqrt(box.distanceToSqr(feet)));
    }

    static String rangeWarning(int excess) {
        return "Too far! Move " + excess + (excess == 1 ? " block" : " blocks") + " closer";
    }

    static Result attempt(
            ServerPlayer p,
            Catalogue.House house,
            BlockPos origin,
            int rotation,
            boolean mirror,
            UUID token) {
        var level = p.serverLevel();
        if (!BuildReview.current(p).isEmpty()) return Result.reject("Review your last build first");
        var prior = offers.remove(p);
        var meta = house.meta();
        String id = meta.getString("id"), dimension = level.dimension().location().toString();
        if (!Imports.visible(p, id, false)) return Result.reject("Build unavailable");
        boolean free = Policy.free(p);
        if (token != null
                && (prior == null
                        || !token.equals(prior.token)
                        || prior.revision != Catalogue.revision
                        || !dimension.equals(prior.dimension)
                        || !id.equals(prior.id)
                        || !origin.equals(prior.origin)
                        || rotation != prior.rotation
                        || mirror != prior.mirror
                        || free != prior.creative
                        || level.getGameTime() > prior.expires))
            return Result.reject("Preview expired. Check the site again.");
        if (!p.isAlive() || p.isSpectator() || !p.mayBuild())
            return Result.reject("You cannot build in this state");
        if (rotation < 0 || rotation > 3) return Result.reject("Invalid rotation");
        var settings = Housy.settings(rotation, mirror);
        var bounds = house.template().getBoundingBox(settings, origin);
        int excess = distance(p.position(), AABB.of(bounds)) - Housy.RANGE.get();
        if (excess > 0) return Result.reject(rangeWarning(excess));
        if (bounds.minY() < level.getMinBuildHeight()
                || bounds.maxY() >= level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(AABB.of(bounds)))
            return Result.reject("Move the preview inside the world border and height limits");
        if (!level.hasChunksAt(bounds.minX(), bounds.minZ(), bounds.maxX(), bounds.maxZ()))
            return Result.reject("Area not loaded • Move closer and wait for chunks");
        if (!level.getEntitiesOfClass(
                        net.minecraft.world.entity.LivingEntity.class,
                        AABB.of(bounds),
                        e -> !e.isSpectator())
                .isEmpty()) return Result.reject("Move players and mobs out of the build area");

        int[] cells = house.cells();
        var blocked = new BitSet(cells.length);
        var cave = new BitSet();
        var emptyVoid = new BitSet();
        var pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < cells.length; i++) {
            locateCell(pos, origin, rotation, mirror, cells[i]);
            if (!level.mayInteract(p, pos))
                return Result.reject("Protected area at " + pos.toShortString());
            if (occupied(level, pos)) blocked.set(i);
            else if (level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.CAVE_AIR))
                cave.set(i);
            else if (level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.VOID_AIR))
                emptyVoid.set(i);
        }
        int count = blocked.cardinality();
        if (count > 0 && Policy.get(8) == 0)
            return Result.reject("Area obstructed • Move the house");
        if (count == cells.length)
            return Result.reject("No room to build. Move the house or raise it.");
        long price = meta.getLong("price");
        if (count > 0 && (token == null || !blocked.equals(prior.blocked))) {
            UUID ticket = UUID.randomUUID();
            offers.put(
                    p,
                    new Offer(
                            ticket,
                            Catalogue.revision,
                            dimension,
                            id,
                            origin,
                            rotation,
                            mirror,
                            free,
                            blocked,
                            level.getGameTime() + 1200));
            return new Result(
                    false,
                    token == null ? "House would be incomplete" : "Obstructions changed",
                    count,
                    ticket);
        }
        Currency currency = CurrencyManager.active();
        if (!free && !currency.pay(p, price))
            return Result.reject("Insufficient " + currency.plural());
        settings.addProcessor(KEEP_EXISTING).setKnownShape(true);
        if (house.template()
                .placeInWorld(
                        level,
                        origin,
                        origin,
                        settings,
                        level.random,
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
            BuildReview.record(
                    p,
                    meta,
                    origin,
                    rotation,
                    mirror,
                    free ? 0L : price,
                    currency.id(),
                    cells,
                    blocked,
                    cave,
                    emptyVoid);
            return new Result(
                    true,
                    "Built "
                            + meta.getString("name")
                            + (count == 0 ? "" : " • " + count + " skipped"),
                    count,
                    null);
        }
        if (!free) CurrencyManager.refund(p, currency.id(), price);
        return Result.reject(
                free
                        ? "Placement failed"
                        : currency.usesHousyBank()
                                ? "Placement failed. Refunded to bank."
                                : "Placement failed. Refunded.");
    }
}
