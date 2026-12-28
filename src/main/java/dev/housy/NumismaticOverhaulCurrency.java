package dev.housy;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import tallestred.numismaticoverhaul.init.ItemInit;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Locale;

final class NumismaticOverhaulCurrency implements Currency {
    private static final long GOLD = 10_000L;
    private static final long SILVER = 100L;

    private static final Method GET_HOLDER;
    private static final Method GET_VALUE;
    private static final Method SET_VALUE;

    static {
        Method gh = null, gv = null, sv = null;
        try {
            Class<?> attacher =
                    Class.forName("tallestred.numismaticoverhaul.cap.CurrencyHolderAttacher");
            Class<?> holder = Class.forName("tallestred.numismaticoverhaul.cap.CurrencyHolder");
            gh = attacher.getMethod("getExampleHolderUnwrap", Entity.class);
            gv = holder.getMethod("getValue");
            sv = holder.getMethod("setValue", long.class);
        } catch (Throwable ignored) {
        }
        GET_HOLDER = gh;
        GET_VALUE = gv;
        SET_VALUE = sv;
    }

    private final ItemCoinCurrency inventoryCoins;

    NumismaticOverhaulCurrency() {
        var denoms = new ArrayList<ItemCoinCurrency.Denomination>();
        addCoin(denoms, ItemInit.BRONZE_COIN.get(), 1L, "Bronze");
        addCoin(denoms, ItemInit.SILVER_COIN.get(), SILVER, "Silver");
        addCoin(denoms, ItemInit.GOLD_COIN.get(), GOLD, "Gold");
        this.inventoryCoins =
                new ItemCoinCurrency(
                        "numismaticoverhaul",
                        "Numismatic Overhaul",
                        "coins",
                        "numismaticoverhaul:gold_coin",
                        10.0,
                        denoms,
                        null,
                        null);
    }

    private static void addCoin(
            ArrayList<ItemCoinCurrency.Denomination> list, Item item, long val, String label) {
        if (item != null && item != Items.AIR)
            list.add(new ItemCoinCurrency.Denomination(item, val, true, label));
    }

    @Override
    public String id() {
        return "numismaticoverhaul";
    }

    @Override
    public String name() {
        return "Numismatic Overhaul";
    }

    @Override
    public String shortName() {
        return "Numi. Overhaul";
    }

    @Override
    public String plural() {
        return "coins";
    }

    @Override
    public String iconItem() {
        try {
            var key = BuiltInRegistries.ITEM.getKey(ItemInit.GOLD_COIN.get());
            if (key != null) return key.toString();
        } catch (Throwable ignored) {
        }
        return "numismaticoverhaul:gold_coin";
    }

    @Override
    public double defaultRate() {
        return 10.0;
    }

    @Override
    public boolean usesHousyBank() {
        return false;
    }

    private static Object holder(Player p) {
        if (GET_HOLDER == null) return null;
        try {
            return GET_HOLDER.invoke(null, p);
        } catch (Throwable t) {
            return null;
        }
    }

    static long purseValue(Player p) {
        Object h = holder(p);
        if (h == null || GET_VALUE == null) return 0L;
        try {
            return Math.max(0L, ((Number) GET_VALUE.invoke(h)).longValue());
        } catch (Throwable t) {
            return 0L;
        }
    }

    static boolean setPurseValue(Player p, long value) {
        Object h = holder(p);
        if (h == null || SET_VALUE == null) return false;
        try {
            SET_VALUE.invoke(h, value);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public long bankBalance(Player p) {
        long purse = purseValue(p);
        long inv = inventoryCoins.carriedBalance(p);
        return purse > Long.MAX_VALUE - inv ? Long.MAX_VALUE : purse + inv;
    }

    @Override
    public long carriedBalance(Player p) {
        return 0L;
    }

    @Override
    public boolean pay(Player p, long amount) {
        if (amount <= 0) return false;
        long purse = purseValue(p);
        long inv = inventoryCoins.carriedBalance(p);
        long total = purse > Long.MAX_VALUE - inv ? Long.MAX_VALUE : purse + inv;
        if (total < amount) return false;
        long fromPurse = Math.min(purse, amount);
        long fromInv = amount - fromPurse;
        if (fromInv > 0) {
            long overflow = inventoryCoins.takeInventoryOnly(p, fromInv);
            if (overflow < 0) return false;
            long nextPurse = purse - fromPurse;
            if (fromPurse > 0 || overflow > 0) {
                setPurseValue(
                        p, nextPurse > Long.MAX_VALUE - overflow ? Long.MAX_VALUE : nextPurse + overflow);
            }
        } else {
            return setPurseValue(p, purse - fromPurse);
        }
        return true;
    }

    @Override
    public boolean refund(Player p, long amount) {
        if (amount <= 0) return true;
        if (holder(p) == null) return false;
        long bal = purseValue(p);
        if (bal > Long.MAX_VALUE - amount) return false;
        return setPurseValue(p, bal + amount);
    }

    @Override
    public String format(long amount) {
        if (amount <= 0) return "0b";
        long g = amount / GOLD;
        long s = (amount % GOLD) / SILVER;
        long b = amount % SILVER;
        var sb = new StringBuilder();
        if (g > 0) sb.append(String.format(Locale.US, "%,dg", g));
        if (s > 0) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(s).append('s');
        }
        if (b > 0) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(b).append('b');
        }
        return sb.toString();
    }

    @Override
    public String formatCompact(long amount) {
        if (amount <= 0) return "0b";
        if (amount >= GOLD) {
            if (amount >= 100 * GOLD || amount % GOLD == 0)
                return String.format(Locale.US, "%,dg", amount / GOLD);
            String s = String.format(Locale.US, "%.1fg", amount / (double) GOLD);
            return s.endsWith(".0g") ? s.substring(0, s.length() - 3) + "g" : s;
        }
        if (amount >= SILVER) {
            if (amount >= 10 * SILVER || amount % SILVER == 0) return (amount / SILVER) + "s";
            String s = String.format(Locale.US, "%.1fs", amount / (double) SILVER);
            return s.endsWith(".0s") ? s.substring(0, s.length() - 3) + "s" : s;
        }
        return amount + "b";
    }
}
