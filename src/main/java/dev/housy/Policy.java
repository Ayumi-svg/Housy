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
        "placementRange",
        "entityMode"
    };
    static final int[] DEFAULT = {4, 4, 4, 2, 0, 10, 500000, 1, 1, 48, 0};
    static final int[] MIN = {0, 1, 1, 0, 0, 1, 1, 0, 0, 4, 0},
            MAX = {6, 5, 5, 5, 2, 100, 500000, 1, 1, 128, 2};
    static final String[] MODES = {"Personal", "Shared", "Approval"};
    static final String[] ENTITY_MODES = {"Nudge", "Warn", "Build anyway"};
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
        values[10] =
                Housy.CONFIG
                        .comment("0 nudge entities outside, 1 warn and confirm, 2 build anyway")
                        .defineInRange(KEYS[10], DEFAULT[10], MIN[10], MAX[10]);
    }

    static int[] tabs(boolean canImport, boolean admin, boolean moderate) {
        return tabs(canImport, admin, moderate, true);
    }

    static int[] tabs(boolean canImport, boolean admin, boolean moderate, boolean showBank) {
        return java.util.stream.IntStream.of(0, 1, 2, 5, 6)
                .filter(
                        i ->
                                i == 0
                                        || i == 1 && showBank
                                        || i == 2 && canImport
                                        || i == 5 && admin
                                        || i == 6 && moderate)
                .toArray();
    }

    private static int[] pending;
    static String pendingCurrency;
    static Double pendingRate;
    static Boolean pendingAutoRate;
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
        return save(p, data, null, -1, null);
    }

    static boolean save(
            ServerPlayer p,
            int[] data,
            String currencySetting,
            double currencyRate,
            Boolean autoRate) {
        if (!Imports.allowed(p) || data.length != KEYS.length) return false;
        for (int i = 0; i < data.length; i++)
            if (data[i] < MIN[i]
                    || data[i] > MAX[i]
                    || (data[i] == 5 && i < 4 && p.serverLevel().getServer().isDedicatedServer()))
                return false;
        if (currencySetting != null && !CurrencyManager.isValidSetting(currencySetting)) return false;
        if (currencyRate >= 0
                && (Double.isNaN(currencyRate) || currencyRate < 0.01 || currencyRate > 100000.0))
            return false;
        // Apply immediately, coalesce rapid edits before Forge autosaves the TOML.
        pending = data.clone();
        boolean repriced = false;
        if (currencySetting != null && CurrencyManager.CURRENCY != null) {
            pendingCurrency = currencySetting;
            repriced = true;
        }
        if (currencyRate >= 0 && CurrencyManager.CURRENCY_RATE != null) {
            pendingRate = currencyRate;
            repriced = true;
        }
        if (autoRate != null && CurrencyManager.AUTO_RATE != null) {
            pendingAutoRate = autoRate;
            repriced = true;
        }
        ticks = 10;
        if (repriced) Catalogue.repriceAll();
        return true;
    }

    static void tick() {
        if ((pending != null || pendingCurrency != null || pendingRate != null || pendingAutoRate != null)
                && --ticks <= 0) flush();
    }

    static void flush() {
        if (pending == null && pendingCurrency == null && pendingRate == null && pendingAutoRate == null)
            return;
        var rules = new java.util.HashMap<String, Object>();
        if (pending != null) {
            for (int i = 0; i < pending.length; i++)
                if (values[i].get() != pending[i]) rules.put(KEYS[i], pending[i]);
        }
        if (pendingCurrency != null && CurrencyManager.CURRENCY != null)
            rules.put("currency", pendingCurrency);
        if (pendingRate != null && CurrencyManager.CURRENCY_RATE != null)
            rules.put("currencyRate", pendingRate);
        if (pendingAutoRate != null && CurrencyManager.AUTO_RATE != null)
            rules.put("autoRate", pendingAutoRate);
        if (!rules.isEmpty()) {
            if (serverConfig != null) {
                serverConfig.getConfigData().valueMap().putAll(rules);
                for (var value : values) value.clearCache();
                if (CurrencyManager.CURRENCY != null) CurrencyManager.CURRENCY.clearCache();
                if (CurrencyManager.CURRENCY_RATE != null) CurrencyManager.CURRENCY_RATE.clearCache();
                if (CurrencyManager.AUTO_RATE != null) CurrencyManager.AUTO_RATE.clearCache();
                serverConfig.save();
            } else {
                if (pending != null) {
                    for (int i = 0; i < pending.length; i++) values[i].set(pending[i]);
                }
                if (pendingCurrency != null && CurrencyManager.CURRENCY != null)
                    CurrencyManager.CURRENCY.set(pendingCurrency);
                if (pendingRate != null && CurrencyManager.CURRENCY_RATE != null)
                    CurrencyManager.CURRENCY_RATE.set(pendingRate);
                if (pendingAutoRate != null && CurrencyManager.AUTO_RATE != null)
                    CurrencyManager.AUTO_RATE.set(pendingAutoRate);
            }
        }
        pending = null;
        pendingCurrency = null;
        pendingRate = null;
        pendingAutoRate = null;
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
        CurrencyManager.describe(p, t);
    }
}
