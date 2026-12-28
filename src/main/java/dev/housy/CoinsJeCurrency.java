package dev.housy;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

final class CoinsJeCurrency {
    static ItemCoinCurrency create() {
        var list = new ArrayList<ItemCoinCurrency.Denomination>();
        Item copper = item("coinsje:copper_coin");
        Item iron = item("coinsje:iron_coin");
        Item gold = item("coinsje:gold_coin");
        Item diamond = item("coinsje:diamond_coin");
        Item netherite = item("coinsje:netherite_coin");
        add(list, copper, 1L, true, "Copper");
        add(list, item("coinsje:copper_coin_pile"), 9L, false, "Copper Pile");
        add(list, iron, 9L, true, "Iron");
        add(list, item("coinsje:iron_coin_pile"), 81L, false, "Iron Pile");
        add(list, gold, 81L, true, "Gold");
        add(list, item("coinsje:gold_coin_pile"), 729L, false, "Gold Pile");
        add(list, diamond, 729L, true, "Diamond");
        add(list, item("coinsje:diamond_coin_pile"), 6561L, false, "Diamond Pile");
        add(list, netherite, 6561L, true, "Netherite");
        add(list, item("coinsje:netherite_coin_pile"), 59049L, false, "Netherite Pile");
        if (list.isEmpty()) return null;
        var low = new ItemCoinCurrency.Denomination(copper, 1L, true, "Copper");
        var high =
                gold != Items.AIR
                        ? new ItemCoinCurrency.Denomination(gold, 81L, true, "Gold")
                        : iron != Items.AIR
                                ? new ItemCoinCurrency.Denomination(iron, 9L, true, "Iron")
                                : null;
        String icon = gold != Items.AIR ? "coinsje:gold_coin" : "coinsje:copper_coin";
        return new ItemCoinCurrency("coinsje", "Coins JE", "coins", icon, 1.0, list, low, high);
    }

    private static Item item(String id) {
        var key = ResourceLocation.tryParse(id);
        return key != null && BuiltInRegistries.ITEM.containsKey(key)
                ? BuiltInRegistries.ITEM.get(key)
                : Items.AIR;
    }

    private static void add(
            List<ItemCoinCurrency.Denomination> list,
            Item item,
            long value,
            boolean primary,
            String label) {
        if (item != Items.AIR) list.add(new ItemCoinCurrency.Denomination(item, value, primary, label));
    }

    private CoinsJeCurrency() {}
}
