package dev.housy;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

final class Placement {
    record Result(
            boolean built,
            String message,
            int missing,
            UUID token,
            String entities,
            int[] entityIds) {
        static Result reject(String reason) {
            return new Result(false, reason, 0, null, "", new int[0]);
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
            boolean forceEntities,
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

    static boolean clearable(BlockState state) {
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity())
            return false;
        var block = state.getBlock();
        if (block instanceof SnowLayerBlock)
            return state.getValue(SnowLayerBlock.LAYERS) < SnowLayerBlock.MAX_HEIGHT;
        if (block instanceof CropBlock
                || block instanceof StemBlock
                || block instanceof NetherWartBlock
                || block instanceof SweetBerryBushBlock) return false;
        return state.canBeReplaced()
                || state.is(BlockTags.FLOWERS)
                || state.is(BlockTags.SAPLINGS)
                || block instanceof MushroomBlock;
    }

    static boolean replaceableTerrain(BlockState state) {
        if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity())
            return false;
        return state.is(BlockTags.DIRT)
                || state.is(BlockTags.SAND)
                || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.GRAVEL)
                || state.is(Blocks.CLAY)
                || state.is(Blocks.SANDSTONE)
                || state.is(Blocks.RED_SANDSTONE)
                || state.is(Blocks.ICE)
                || state.is(Blocks.PACKED_ICE)
                || state.is(Blocks.BLUE_ICE);
    }

    static boolean occupied(LevelReader level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return (!state.isAir() && !clearable(state))
                || !state.getFluidState().isEmpty()
                || state.hasBlockEntity();
    }

    static boolean keepBlocked(LevelReader level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.isAir()) return false;
        if (!state.getFluidState().isEmpty() || state.hasBlockEntity()) return true;
        return !clearable(state) && !replaceableTerrain(state);
    }

    private static void clearClutter(ServerPlayer p, ServerLevel level, BoundingBox bounds) {
        var pos = new BlockPos.MutableBlockPos();
        for (int y = bounds.minY(); y <= bounds.maxY(); y++) {
            for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
                for (int x = bounds.minX(); x <= bounds.maxX(); x++) {
                    pos.set(x, y, z);
                    var state = level.getBlockState(pos);
                    if (!clearable(state) || !level.mayInteract(p, pos)) continue;
                    if (state.getBlock() instanceof DoublePlantBlock
                            && state.hasProperty(DoublePlantBlock.HALF)
                            && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER) {
                        var below = pos.below();
                        if (clearable(level.getBlockState(below)) && level.mayInteract(p, below)) {
                            level.destroyBlock(below, true);
                        } else {
                            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                        }
                        continue;
                    }
                    level.destroyBlock(pos, true);
                }
            }
        }
    }

    static List<LivingEntity> blockingEntities(Level level, AABB box) {
        return level.getEntitiesOfClass(
                LivingEntity.class, box, e -> e.isAlive() && !e.isSpectator());
    }

    private static String pluralize(String singular) {
        String lower = singular.toLowerCase(Locale.ROOT);
        if (lower.endsWith("sheep")
                || lower.endsWith("fish")
                || lower.endsWith("squid")
                || lower.equals("cod")
                || lower.equals("salmon")) return singular;
        if (lower.endsWith("wolf")) return singular.substring(0, singular.length() - 1) + "ves";
        if (lower.endsWith("s")
                || lower.endsWith("x")
                || lower.endsWith("z")
                || lower.endsWith("ch")
                || lower.endsWith("sh")) return singular + "es";
        if (lower.endsWith("y")
                && singular.length() > 1
                && "aeiou".indexOf(lower.charAt(lower.length() - 2)) < 0)
            return singular.substring(0, singular.length() - 1) + "ies";
        return singular + "s";
    }

    static String summarizeEntities(List<? extends LivingEntity> entities) {
        if (entities.isEmpty()) return "";
        var counts = new LinkedHashMap<String, Integer>();
        var customFlags = new HashMap<String, Boolean>();
        for (var e : entities) {
            boolean custom = e.hasCustomName();
            String key;
            if (custom) {
                key =
                        e.getCustomName().getString()
                                + " ("
                                + e.getType().getDescription().getString()
                                + ")";
            } else if (e instanceof Player) {
                key = "Player";
            } else {
                key = e.getType().getDescription().getString();
            }
            counts.merge(key, 1, Integer::sum);
            customFlags.putIfAbsent(key, custom);
        }
        var out = new StringBuilder();
        for (var entry : counts.entrySet()) {
            if (!out.isEmpty()) out.append(", ");
            int n = entry.getValue();
            String name = entry.getKey();
            boolean custom = customFlags.getOrDefault(name, false);
            out.append(n).append(' ').append(n == 1 || custom ? name : pluralize(name));
        }
        return out.toString();
    }

    private static boolean isHazard(BlockState state) {
        if (state.getFluidState().is(FluidTags.LAVA)) return true;
        var b = state.getBlock();
        return b instanceof BaseFireBlock
                || b instanceof CampfireBlock
                || b instanceof MagmaBlock
                || b instanceof CactusBlock
                || b instanceof WitherRoseBlock
                || b instanceof SweetBerryBushBlock
                || b instanceof PowderSnowBlock;
    }

    private static boolean isSafeStandingSpot(
            ServerLevel level, BoundingBox bounds, LivingEntity entity, int cx, int cy, int cz) {
        int ceilH = Math.max(1, (int) Math.ceil(entity.getBbHeight()));
        if (cy <= level.getMinBuildHeight() || cy + ceilH >= level.getMaxBuildHeight())
            return false;
        var groundPos = new BlockPos(cx, cy - 1, cz);
        if (!level.hasChunkAt(groundPos)) return false;
        var ground = level.getBlockState(groundPos);
        if (ground.getCollisionShape(level, groundPos).isEmpty()
                || !ground.getFluidState().isEmpty()
                || ground.is(Blocks.BARRIER)
                || isHazard(ground)) return false;
        var dims = entity.getDimensions(entity.getPose());
        var targetBox = dims.makeBoundingBox(cx + 0.5, cy, cz + 0.5);
        if (targetBox.intersects(AABB.of(bounds).inflate(0.1))) return false;
        if (!level.getWorldBorder().isWithinBounds(targetBox)) return false;
        if (!level.noCollision(entity, targetBox)) return false;
        boolean aquatic = entity instanceof net.minecraft.world.entity.animal.WaterAnimal;
        if (!aquatic && level.containsAnyLiquid(targetBox)) return false;
        int minX = (int) Math.floor(targetBox.minX);
        int maxX = (int) Math.floor(targetBox.maxX - 1e-6);
        int minY = (int) Math.floor(targetBox.minY);
        int maxY = (int) Math.floor(targetBox.maxY - 1e-6);
        int minZ = (int) Math.floor(targetBox.minZ);
        int maxZ = (int) Math.floor(targetBox.maxZ - 1e-6);
        var check = new BlockPos.MutableBlockPos();
        for (int z = minZ; z <= maxZ; z++) {
            for (int x = minX; x <= maxX; x++) {
                check.set(x, cy - 1, z);
                if (!level.hasChunkAt(check)) return false;
                if (isHazard(level.getBlockState(check))) return false;
            }
        }
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    check.set(x, y, z);
                    if (!level.hasChunkAt(check)) return false;
                    var s = level.getBlockState(check);
                    if (isHazard(s)) return false;
                    if (!aquatic && !s.getFluidState().isEmpty()) return false;
                }
            }
        }
        return true;
    }

    static Vec3 findSafeNudgePos(ServerLevel level, BoundingBox bounds, LivingEntity entity) {
        double ex = entity.getX(), ez = entity.getZ();
        int ey = entity.getBlockY();
        int baseX = Mth.clamp(entity.getBlockX(), bounds.minX(), bounds.maxX());
        int baseZ = Mth.clamp(entity.getBlockZ(), bounds.minZ(), bounds.maxZ());
        double[] dists = {
            ex - bounds.minX(),
            (bounds.maxX() + 1.0) - ex,
            ez - bounds.minZ(),
            (bounds.maxZ() + 1.0) - ez
        };
        Integer[] order = {0, 1, 2, 3};
        Arrays.sort(order, Comparator.comparingDouble(i -> dists[i]));
        int[] lateral = {0, -1, 1, -2, 2, -3, 3};
        int[] vertical = {0, 1, -1, 2, -2, 3, -3, 4, -4};
        for (int d = 1; d <= 6; d++) {
            for (int side : order) {
                for (int lat : lateral) {
                    int cx, cz;
                    switch (side) {
                        case 0 -> {
                            cx = bounds.minX() - d;
                            cz = Mth.clamp(baseZ + lat, bounds.minZ() - d, bounds.maxZ() + d);
                        }
                        case 1 -> {
                            cx = bounds.maxX() + d;
                            cz = Mth.clamp(baseZ + lat, bounds.minZ() - d, bounds.maxZ() + d);
                        }
                        case 2 -> {
                            cx = Mth.clamp(baseX + lat, bounds.minX() - d, bounds.maxX() + d);
                            cz = bounds.minZ() - d;
                        }
                        default -> {
                            cx = Mth.clamp(baseX + lat, bounds.minX() - d, bounds.maxX() + d);
                            cz = bounds.maxZ() + d;
                        }
                    }
                    for (int dy : vertical) {
                        int cy = ey + dy;
                        if (isSafeStandingSpot(level, bounds, entity, cx, cy, cz))
                            return new Vec3(cx + 0.5, cy, cz + 0.5);
                    }
                    if (level.hasChunkAt(new BlockPos(cx, ey, cz))) {
                        int hy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz);
                        if (Math.abs(hy - ey) <= 8
                                && isSafeStandingSpot(level, bounds, entity, cx, hy, cz))
                            return new Vec3(cx + 0.5, hy, cz + 0.5);
                    }
                }
            }
        }
        return null;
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
                    return keepBlocked(level, placed.pos()) ? null : placed;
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
        return attempt(p, house, origin, rotation, mirror, token, false);
    }

    static Result attempt(
            ServerPlayer p,
            Catalogue.House house,
            BlockPos origin,
            int rotation,
            boolean mirror,
            UUID token,
            boolean forceEntities) {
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
        var box = AABB.of(bounds);
        int excess = distance(p.position(), box) - Policy.get(9);
        if (excess > 0) return Result.reject(rangeWarning(excess));
        if (bounds.minY() < level.getMinBuildHeight()
                || bounds.maxY() >= level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(box))
            return Result.reject("Move the preview inside the world border and height limits");
        if (!level.hasChunksAt(bounds.minX(), bounds.minZ(), bounds.maxX(), bounds.maxZ()))
            return Result.reject("Area not loaded • Move closer and wait for chunks");

        int[] cells = house.cells();
        var blocked = new BitSet(cells.length);
        var skipped = new BitSet(cells.length);
        var cave = new BitSet();
        var emptyVoid = new BitSet();
        var replacedTerrain = new LinkedHashMap<Integer, BlockState>();
        int minX = bounds.minX(), minY = bounds.minY(), minZ = bounds.minZ();
        int bw = bounds.getXSpan(), bh = bounds.getYSpan(), bd = bounds.getZSpan();
        int layerSize = bw * bd;
        var isSchematicCell = new BitSet(layerSize * bh);
        var pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < cells.length; i++) {
            locateCell(pos, origin, rotation, mirror, cells[i]);
            if (!level.mayInteract(p, pos))
                return Result.reject("Protected area at " + pos.toShortString());
            int localIdx =
                    ((pos.getY() - minY) * bd + (pos.getZ() - minZ)) * bw + (pos.getX() - minX);
            isSchematicCell.set(localIdx);
            if (occupied(level, pos)) {
                blocked.set(i);
                var existing = level.getBlockState(pos);
                if (replaceableTerrain(existing)) {
                    replacedTerrain.put(cells[i], existing);
                } else {
                    skipped.set(i);
                }
            } else {
                var existing = level.getBlockState(pos);
                if (existing.is(Blocks.CAVE_AIR)) cave.set(i);
                else if (existing.is(Blocks.VOID_AIR)) emptyVoid.set(i);
            }
        }
        var carvedTerrain = new LinkedHashMap<BlockPos, BlockState>();
        boolean[] exterior = new boolean[layerSize];
        int[] queue = new int[layerSize];
        for (int ly = 0; ly < bh; ly++) {
            Arrays.fill(exterior, false);
            int layerOffset = ly * layerSize;
            int head = 0, tail = 0;
            for (int lz = 0; lz < bd; lz++) {
                for (int lx = 0; lx < bw; lx++) {
                    if (lx != 0 && lx != bw - 1 && lz != 0 && lz != bd - 1) continue;
                    int flat = lz * bw + lx;
                    if (!exterior[flat] && !isSchematicCell.get(layerOffset + flat)) {
                        exterior[flat] = true;
                        queue[tail++] = flat;
                    }
                }
            }
            while (head < tail) {
                int cur = queue[head++];
                int lx = cur % bw, lz = cur / bw;
                if (lx > 0) {
                    int nxt = cur - 1;
                    if (!exterior[nxt] && !isSchematicCell.get(layerOffset + nxt)) {
                        exterior[nxt] = true;
                        queue[tail++] = nxt;
                    }
                }
                if (lx + 1 < bw) {
                    int nxt = cur + 1;
                    if (!exterior[nxt] && !isSchematicCell.get(layerOffset + nxt)) {
                        exterior[nxt] = true;
                        queue[tail++] = nxt;
                    }
                }
                if (lz > 0) {
                    int nxt = cur - bw;
                    if (!exterior[nxt] && !isSchematicCell.get(layerOffset + nxt)) {
                        exterior[nxt] = true;
                        queue[tail++] = nxt;
                    }
                }
                if (lz + 1 < bd) {
                    int nxt = cur + bw;
                    if (!exterior[nxt] && !isSchematicCell.get(layerOffset + nxt)) {
                        exterior[nxt] = true;
                        queue[tail++] = nxt;
                    }
                }
            }
            int y = minY + ly;
            for (int lz = 0; lz < bd; lz++) {
                for (int lx = 0; lx < bw; lx++) {
                    int flat = lz * bw + lx;
                    if (exterior[flat] || isSchematicCell.get(layerOffset + flat)) continue;
                    pos.set(minX + lx, y, minZ + lz);
                    var existing = level.getBlockState(pos);
                    if (replaceableTerrain(existing)) {
                        if (!level.mayInteract(p, pos))
                            return Result.reject("Protected area at " + pos.toShortString());
                        carvedTerrain.put(pos.immutable(), existing);
                    }
                }
            }
        }
        int count = blocked.cardinality();
        int skippedCount = skipped.cardinality();
        if (count > 0 && Policy.get(8) == 0)
            return Result.reject("Area obstructed • Move the house");
        if (skippedCount == cells.length)
            return Result.reject("No room to build. Move the house or raise it.");

        var entities = blockingEntities(level, box);
        int entityMode = Policy.get(10);
        boolean entitiesConfirmed =
                token != null && forceEntities && prior != null && prior.forceEntities;
        Map<LivingEntity, Vec3> nudges = null;
        boolean needEntityConfirm = false;
        if (!entities.isEmpty() && entityMode != 2) {
            if (entityMode == 0) {
                nudges = new LinkedHashMap<>();
                for (var e : entities) {
                    var safe =
                            (e.isPassenger() || e.isVehicle())
                                    ? null
                                    : findSafeNudgePos(level, bounds, e);
                    if (safe != null) nudges.put(e, safe);
                    else if (!entitiesConfirmed) needEntityConfirm = true;
                }
            } else if (!entitiesConfirmed) {
                needEntityConfirm = true;
            }
        }
        boolean needBlockConfirm = count > 0 && (token == null || !blocked.equals(prior.blocked));
        if (needBlockConfirm && !entities.isEmpty() && entityMode == 1) needEntityConfirm = true;
        if (needBlockConfirm || needEntityConfirm) {
            UUID ticket = UUID.randomUUID();
            String entitySummary = "";
            int[] entityIds = new int[0];
            if (needEntityConfirm) {
                for (var e : entities) {
                    e.addEffect(
                            new MobEffectInstance(MobEffects.GLOWING, 120, 0, true, false, false));
                }
                entitySummary = summarizeEntities(entities);
                entityIds = entities.stream().mapToInt(Entity::getId).toArray();
            }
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
                            needEntityConfirm,
                            level.getGameTime() + 1200));
            String msg =
                    needBlockConfirm && needEntityConfirm
                            ? "Area & entities obstructed"
                            : needEntityConfirm
                                    ? "Entities in build area"
                                    : token == null
                                            ? "House would be incomplete"
                                            : "Obstructions changed";
            return new Result(false, msg, count, ticket, entitySummary, entityIds);
        }

        long price = meta.getLong("price");
        Currency currency = CurrencyManager.active();
        if (!free && !currency.pay(p, price))
            return Result.reject("Insufficient " + currency.plural());

        if (nudges != null) {
            for (var entry : nudges.entrySet()) {
                var e = entry.getKey();
                var dest = entry.getValue();
                if (e.isAlive()) {
                    e.teleportTo(dest.x, dest.y, dest.z);
                    e.setDeltaMovement(Vec3.ZERO);
                    e.resetFallDistance();
                }
            }
        }

        clearClutter(p, level, bounds);
        if (token != null) {
            for (var carvedPos : carvedTerrain.keySet()) {
                level.setBlock(
                        carvedPos,
                        Blocks.AIR.defaultBlockState(),
                        Block.UPDATE_CLIENTS
                                | Block.UPDATE_KNOWN_SHAPE
                                | Block.UPDATE_SUPPRESS_DROPS);
            }
        } else {
            carvedTerrain.clear();
        }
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
                    skipped,
                    cave,
                    emptyVoid,
                    replacedTerrain,
                    carvedTerrain);
            return new Result(
                    true,
                    "Built "
                            + meta.getString("name")
                            + (skippedCount == 0 ? "" : " • " + skippedCount + " skipped"),
                    skippedCount,
                    null,
                    "",
                    new int[0]);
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
