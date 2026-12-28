package dev.housy;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class DotCoinCurrency {
    private static final String[] DEFAULT_ORDER = {"copper", "iron", "gold", "platinum"};

    static ItemCoinCurrency create() {
        String[] order = DEFAULT_ORDER;
        int rate = 10;
        try {
            var cfg = ConfigBridge.read();
            if (cfg != null) {
                if (cfg.order() != null && cfg.order().length > 0) order = cfg.order();
                if (cfg.rate() > 1) rate = cfg.rate();
            }
        } catch (Throwable ignored) {
        }
        var list = new ArrayList<ItemCoinCurrency.Denomination>();
        long value = 1L;
        for (String raw : order) {
            if (raw == null || raw.isBlank()) continue;
            String clean = raw.trim().toLowerCase(Locale.ROOT);
            String path = clean.endsWith("_coin") ? clean : clean + "_coin";
            ResourceLocation key =
                    clean.contains(":")
                            ? ResourceLocation.tryParse(clean)
                            : ResourceLocation.fromNamespaceAndPath("dotcoinmod", path);
            if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) continue;
            Item item = BuiltInRegistries.ITEM.get(key);
            if (item == Items.AIR) continue;
            String baseName = path.endsWith("_coin") ? path.substring(0, path.length() - 5) : path;
            String label =
                    baseName.isEmpty()
                            ? "Coin"
                            : Character.toUpperCase(baseName.charAt(0)) + baseName.substring(1);
            list.add(new ItemCoinCurrency.Denomination(item, value, true, label));
            if (value > Long.MAX_VALUE / rate) break;
            value *= rate;
        }
        if (list.isEmpty()) return null;
        var low = list.getFirst();
        var high = list.size() >= 3 ? list.get(2) : list.size() == 2 ? list.get(1) : null;
        String icon =
                BuiltInRegistries.ITEM.getKey(high != null ? high.item() : low.item()).toString();
        return new ItemCoinCurrency("dotcoinmod", "Dot Coin", "coins", icon, 1.0, list, low, high);
    }

    private record ConfigData(String[] order, int rate) {}

    // Isolated inner class so DCM classes are never referenced unless dotcoinmod is loaded.
    private static final class ConfigBridge {
        static ConfigData read() {
            if (uk.co.dotcode.coin.DCM.modConfig == null
                    || uk.co.dotcode.coin.DCM.modConfig.coinConfig == null) return null;
            var c = uk.co.dotcode.coin.DCM.modConfig.coinConfig;
            return new ConfigData(c.coinConversionOrder, c.conversionRate);
        }
    }

    private DotCoinCurrency() {}
}
