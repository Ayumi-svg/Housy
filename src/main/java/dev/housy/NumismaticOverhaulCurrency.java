package dev.housy;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;

import tallestred.numismaticoverhaul.cap.CurrencyHolder;
import tallestred.numismaticoverhaul.init.ItemInit;

import java.util.Locale;

final class NumismaticOverhaulCurrency implements Currency {
    private static final long GOLD = 10_000L;
    private static final long SILVER = 100L;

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

    @Override
    public long bankBalance(Player p) {
        return Math.max(0L, CurrencyHolder.getValue(p));
    }

    @Override
    public long carriedBalance(Player p) {
        return 0L;
    }

    @Override
    public boolean pay(Player p, long amount) {
        if (amount <= 0) return false;
        long bal = CurrencyHolder.getValue(p);
        if (bal < amount) return false;
        CurrencyHolder.setValue(p, bal - amount);
        return true;
    }

    @Override
    public boolean refund(Player p, long amount) {
        if (amount <= 0) return true;
        long bal = CurrencyHolder.getValue(p);
        if (bal > Long.MAX_VALUE - amount) return false;
        CurrencyHolder.setValue(p, bal + amount);
        return true;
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
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(s).append('s');
        }
        if (b > 0) {
            if (!sb.isEmpty()) sb.append(' ');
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
