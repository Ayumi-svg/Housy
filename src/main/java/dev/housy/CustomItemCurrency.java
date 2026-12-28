package dev.housy;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class CustomItemCurrency {
    static ItemCoinCurrency create(List<? extends String> entries) {
        if (entries == null || entries.isEmpty()) return null;
        var list = new ArrayList<ItemCoinCurrency.Denomination>();
        for (String raw : entries) {
            if (raw == null) continue;
            int eq = raw.indexOf('=');
            if (eq <= 0 || eq >= raw.length() - 1) continue;
            String itemId = raw.substring(0, eq).trim();
            long value;
            try {
                value = Long.parseLong(raw.substring(eq + 1).trim());
            } catch (NumberFormatException e) {
                continue;
            }
            if (value <= 0) continue;
            ResourceLocation key = ResourceLocation.tryParse(itemId);
            if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) continue;
            Item item = BuiltInRegistries.ITEM.get(key);
            if (item == Items.AIR) continue;
            String label = new ItemStack(item).getHoverName().getString();
            list.add(new ItemCoinCurrency.Denomination(item, value, true, label));
        }
        if (list.isEmpty()) return null;
        list.sort(Comparator.comparingLong(ItemCoinCurrency.Denomination::value));
        var low = list.get(0);
        var high = list.size() > 1 ? list.get(list.size() - 1) : null;
        String icon = BuiltInRegistries.ITEM.getKey(low.item()).toString();
        return new ItemCoinCurrency("custom", "Custom", "coins", icon, 1.0, list, low, high);
    }

    private CustomItemCurrency() {}
}
