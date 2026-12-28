package dev.housy;

import com.mojang.logging.LogUtils;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.*;

final class CurrencyManager {
    static final List<String> AUTO_PRIORITY =
            List.of(
                    "lightmanscurrency",
                    "numismatics",
                    "numismaticoverhaul",
                    "sdmeconomy",
                    "cobbledollars",
                    "dotcoinmod",
                    "coinsje",
                    "custom",
                    "emeralds");

    static ModConfigSpec.ConfigValue<String> CURRENCY;
    static ModConfigSpec.DoubleValue CURRENCY_RATE;
    static ModConfigSpec.BooleanValue AUTO_RATE;
    static ModConfigSpec.ConfigValue<List<? extends String>> CUSTOM_COINS;
    static ModConfigSpec.ConfigValue<String> SDM_CURRENCY_ID;

    private static final EmeraldCurrency EMERALDS = new EmeraldCurrency();
    private static final Map<String, Currency> providers = new LinkedHashMap<>();
    private static boolean initialized;
    private static Currency testOverride;

    static void init() {
        CURRENCY =
                Housy.CONFIG
                        .comment(
                                "Active currency provider: auto, emeralds, lightmanscurrency,"
                                        + " numismatics, numismaticoverhaul, sdmeconomy,"
                                        + " cobbledollars, dotcoinmod, coinsje, custom")
                        .define("currency", "auto");
        CURRENCY_RATE =
                Housy.CONFIG
                        .comment("Manual price multiplier relative to base emerald prices")
                        .defineInRange("currencyRate", 1.0, 0.01, 100000.0);
        AUTO_RATE =
                Housy.CONFIG
                        .comment("When true, automatically use each currency's default price rate")
                        .define("autoRate", true);
        CUSTOM_COINS =
                Housy.CONFIG
                        .comment(
                                "Custom item-coin denominations for the 'custom' provider,"
                                        + " e.g. [\"modid:copper_coin=1\", \"modid:gold_coin=100\"]")
                        .defineListAllowEmpty(
                                "customCoins", List.of(), () -> "", o -> o instanceof String);
        SDM_CURRENCY_ID =
                Housy.CONFIG
                        .comment(
                                "Optional SDM Economy currency name/ID (blank = first registered"
                                        + " SDM currency)")
                        .define("sdmCurrencyId", "");
    }

    static String sdmCurrencyId() {
        try {
            String s = SDM_CURRENCY_ID != null ? SDM_CURRENCY_ID.get() : "";
            return s == null ? "" : s.trim();
        } catch (IllegalStateException e) {
            return "";
        }
    }

    static EmeraldCurrency emeralds() {
        return EMERALDS;
    }

    static void setTestOverride(Currency override) {
        testOverride = override;
    }

    static void refreshProviders() {
        providers.clear();
        providers.put("emeralds", EMERALDS);
        var mods = ModList.get();
        if (mods != null) {
            if (mods.isLoaded("lightmanscurrency")) tryRegister("lightmanscurrency", LightmansCurrency::new);
            if (mods.isLoaded("numismatics")) tryRegister("numismatics", NumismaticsCurrency::new);
            if (mods.isLoaded("numismaticoverhaul"))
                tryRegister("numismaticoverhaul", NumismaticOverhaulCurrency::new);
            if (mods.isLoaded("sdmeconomy")) tryRegister("sdmeconomy", SdmEconomyCurrency::new);
            if (mods.isLoaded("cobbledollars")) tryRegister("cobbledollars", CobbleDollarsCurrency::new);
            if (mods.isLoaded("dotcoinmod")) tryRegister("dotcoinmod", DotCoinCurrency::create);
            if (mods.isLoaded("coinsje")) tryRegister("coinsje", CoinsJeCurrency::create);
        }
        if (CUSTOM_COINS != null) {
            try {
                Currency custom = CustomItemCurrency.create(CUSTOM_COINS.get());
                if (custom != null) providers.put("custom", custom);
            } catch (Exception e) {
                LogUtils.getLogger().warn("Failed to parse customCoins", e);
            }
        }
        initialized = true;
    }

    private static void tryRegister(String id, java.util.function.Supplier<Currency> factory) {
        try {
            Currency c = factory.get();
            if (c != null) providers.put(id, c);
        } catch (Throwable t) {
            LogUtils.getLogger().warn("Failed to initialize currency adapter {}", id, t);
        }
    }

    private static void ensureInit() {
        if (!initialized) refreshProviders();
    }

    static Currency autoResolved() {
        ensureInit();
        for (String id : AUTO_PRIORITY) {
            Currency c = providers.get(id);
            if (c != null) return c;
        }
        return EMERALDS;
    }

    static Currency active() {
        if (testOverride != null) return testOverride;
        ensureInit();
        String setting = setting();
        if ("auto".equals(setting)) return autoResolved();
        return providers.getOrDefault(setting, EMERALDS);
    }

    static Currency byId(String id) {
        if (testOverride != null && testOverride.id().equals(id)) return testOverride;
        ensureInit();
        if (id == null || id.isEmpty() || "emeralds".equals(id)) return EMERALDS;
        return providers.get(id);
    }

    static String setting() {
        try {
            String s = CURRENCY != null ? CURRENCY.get() : "auto";
            return s == null || s.isBlank() ? "auto" : s.trim().toLowerCase(Locale.ROOT);
        } catch (IllegalStateException e) {
            return "auto";
        }
    }

    static boolean autoRate() {
        try {
            return AUTO_RATE == null || AUTO_RATE.get();
        } catch (IllegalStateException e) {
            return true;
        }
    }

    static double configuredRate() {
        try {
            return CURRENCY_RATE == null ? 1.0 : CURRENCY_RATE.get();
        } catch (IllegalStateException e) {
            return 1.0;
        }
    }

    static double effectiveRate() {
        return autoRate() ? active().defaultRate() : configuredRate();
    }

    static List<Currency> available() {
        ensureInit();
        var result = new ArrayList<Currency>();
        result.add(EMERALDS);
        for (String id : AUTO_PRIORITY) {
            if ("emeralds".equals(id)) continue;
            Currency c = providers.get(id);
            if (c != null) result.add(c);
        }
        return result;
    }

    static boolean isValidSetting(String id) {
        ensureInit();
        return "auto".equals(id) || providers.containsKey(id);
    }

    static long bankBalance(net.minecraft.world.entity.player.Player p, String currencyId) {
        if (currencyId == null || currencyId.isEmpty() || "emeralds".equals(currencyId)) {
            return Math.max(0L, p.getData(Housy.BANK.get()));
        }
        return Math.max(0L, p.getData(Housy.BANKS.get()).getLong(currencyId));
    }

    static void setBankBalance(
            net.minecraft.world.entity.player.Player p, String currencyId, long value) {
        long clamped = Math.max(0L, value);
        if (currencyId == null || currencyId.isEmpty() || "emeralds".equals(currencyId)) {
            p.setData(Housy.BANK.get(), clamped);
            return;
        }
        var copy = p.getData(Housy.BANKS.get()).copy();
        if (clamped == 0L) copy.remove(currencyId);
        else copy.putLong(currencyId, clamped);
        p.setData(Housy.BANKS.get(), copy);
    }

    static boolean refund(ServerPlayer p, String currencyId, long amount) {
        if (amount <= 0) return true;
        String key = (currencyId == null || currencyId.isEmpty()) ? "emeralds" : currencyId;
        Currency target = byId(key);
        if (target != null && target.refund(p, amount)) return true;
        // Safe fallback if mod was removed or account full: store under the original currency ID
        // (never credit unconverted into another currency's bank).
        long bank = bankBalance(p, key);
        if (bank <= Long.MAX_VALUE - amount) {
            setBankBalance(p, key, bank + amount);
            return true;
        }
        return false;
    }

    static void describe(ServerPlayer p, CompoundTag tag) {
        Currency c = active();
        boolean usesBank = c.usesHousyBank();
        long legacyBank = usesBank ? 0L : bankBalance(p, "emeralds");
        long bankBal = c.bankBalance(p);
        long carriedBal = c.carriedBalance(p);
        tag.putString("currencyId", c.id());
        tag.putString("currencySetting", setting());
        tag.putString("currencyName", c.name());
        tag.putString("currencyPlural", c.plural());
        tag.putString("currencyIcon", c.iconItem());
        tag.putBoolean("usesBank", usesBank);
        tag.putLong("legacyBank", legacyBank);
        tag.putString("lowTierItem", usesBank ? c.lowTierItem() : EMERALDS.lowTierItem());
        tag.putString("lowTierLabel", usesBank ? c.lowTierLabel() : EMERALDS.lowTierLabel());
        tag.putString("highTierItem", usesBank ? c.highTierItem() : EMERALDS.highTierItem());
        tag.putString("highTierLabel", usesBank ? c.highTierLabel() : EMERALDS.highTierLabel());
        tag.putLong("highTierRatio", usesBank ? c.highTierRatio() : EMERALDS.highTierRatio());
        tag.putString("formattedBalance", c.format(bankBal));
        tag.putString("formattedCompactBalance", c.formatCompact(bankBal));
        tag.putString("formattedSaved", usesBank ? c.format(bankBal) : EMERALDS.format(legacyBank));
        tag.putString("formattedCarried", usesBank ? c.format(carriedBal) : "");
        tag.putString("formattedAvailable", c.formatAvailable(p));
        tag.putString("insufficientText", c.insufficientText());
        tag.putDouble("currencyRate", effectiveRate());
        tag.putDouble("configuredRate", configuredRate());
        tag.putBoolean("autoRate", autoRate());
        tag.putLong("bank", bankBal);
        tag.putLong("cash", carriedBal);
        var opts = new ListTag();
        Currency autoRes = autoResolved();
        var autoTag = new CompoundTag();
        autoTag.putString("id", "auto");
        autoTag.putString("label", "Auto (" + autoRes.name() + ")");
        autoTag.putString("shortLabel", "Auto (" + autoRes.shortName() + ")");
        autoTag.putString("icon", autoRes.iconItem());
        autoTag.putDouble("defaultRate", autoRes.defaultRate());
        opts.add(autoTag);
        for (Currency prov : available()) {
            var opt = new CompoundTag();
            opt.putString("id", prov.id());
            opt.putString("label", prov.name());
            opt.putString("shortLabel", prov.shortName());
            opt.putString("icon", prov.iconItem());
            opt.putDouble("defaultRate", prov.defaultRate());
            opts.add(opt);
        }
        tag.put("currencyOptions", opts);
    }

    private CurrencyManager() {}
}
