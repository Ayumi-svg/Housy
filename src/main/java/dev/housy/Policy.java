package dev.housy;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.ForgeConfigSpec;

final class Policy {
    static final String[] KEYS = {
        "importLevel",
        "renameLevel",
        "priceLevel",
        "reloadLevel",
        "importMode",
        "maxImports",
        "maxVolume",
        "creativeFree",
        "partialBuild",
        "placementRange"
    };
    static final int[] DEFAULT = {4, 4, 4, 2, 0, 10, 500000, 1, 1, 48};
    static final int[] MIN = {0, 1, 1, 0, 0, 1, 1, 0, 0, 4},
            MAX = {6, 5, 5, 5, 2, 100, 500000, 1, 1, 128};
    static final String[] MODES = {"Personal", "Shared", "Approval"};
    static final ForgeConfigSpec.IntValue[] values = new ForgeConfigSpec.IntValue[KEYS.length];

    static net.minecraftforge.fml.config.ModConfig serverConfig;

    static void init() {
        for (int i = 0; i < 9; i++)
            values[i] =
                    Housy.CONFIG
                            .comment(
                                    i < 4
                                            ? "0 everyone, 1-4 operator level, 5 integrated owner,"
                                                  + " 6 disabled (imports only)"
                                            : i == 4
                                                    ? "0 personal, 1 shared, 2 approval for player"
                                                          + " imports"
                                                    : i == 7 || i == 8
                                                            ? "0 disabled, 1 enabled"
                                                            : KEYS[i])
                            .defineInRange(KEYS[i], DEFAULT[i], MIN[i], MAX[i]);
        values[9] = Housy.RANGE;
    }

    static int[] tabs(boolean canImport, boolean admin, boolean moderate) {
        return java.util.stream.IntStream.of(0, 1, 2, 5, 6)
                .filter(
                        i ->
                                i == 0
                                        || i == 1
                                        || i == 2 && canImport
                                        || i == 5 && admin
                                        || i == 6 && moderate)
                .toArray();
    }

    private static int[] pending;
    private static int ticks;

    static int get(int i) {
        return pending == null ? values[i].get() : pending[i];
    }

    static boolean permits(ServerPlayer p, int i) {
        int level = get(i);
        return level != 6
                && (level == 0
                        || p.serverLevel().getServer().isSingleplayerOwner(p.getGameProfile())
                        || level <= 4 && p.hasPermissions(level));
    }

    static boolean free(ServerPlayer p) {
        return get(7) == 1 && p.isCreative();
    }

    static boolean save(ServerPlayer p, int[] data) {
        if (!Imports.allowed(p) || data.length != KEYS.length) return false;
        for (int i = 0; i < data.length; i++)
            if (data[i] < MIN[i]
                    || data[i] > MAX[i]
                    || (data[i] == 5 && i < 4 && p.serverLevel().getServer().isDedicatedServer()))
                return false;
        // Apply immediately, coalesce rapid edits before Forge autosaves the TOML.
        pending = data.clone();
        ticks = 10;
        return true;
    }

    static void tick() {
        if (pending != null && --ticks <= 0) flush();
    }

    static void flush() {
        if (pending == null) return;
        var rules = new java.util.HashMap<String, Object>();
        for (int i = 0; i < pending.length; i++)
            if (values[i].get() != pending[i]) rules.put(KEYS[i], pending[i]);
        if (!rules.isEmpty()) {
            serverConfig.getConfigData().valueMap().putAll(rules);
            for (var value : values) value.clearCache();
        }
        pending = null;
    }

    static void describe(ServerPlayer p, CompoundTag t) {
        boolean mod = Imports.allowed(p);
        t.putBoolean("moderate", mod);
        t.putBoolean("import", permits(p, 0));
        t.putBoolean("rename", permits(p, 1));
        t.putBoolean("prices", permits(p, 2));
        t.putBoolean("dedicated", p.serverLevel().getServer().isDedicatedServer());
        t.putInt("used", Imports.used(p));
        t.putIntArray("rules", java.util.stream.IntStream.range(0, values.length).map(Policy::get).toArray());
    }
}
