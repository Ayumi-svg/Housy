package dev.housy;

import fr.harmex.cobbledollars.common.client.ICobbleDollarsData;

import net.minecraft.world.entity.player.Player;

import java.util.Locale;

final class CobbleDollarsCurrency implements Currency {
    @Override
    public String id() {
        return "cobbledollars";
    }

    @Override
    public String name() {
        return "CobbleDollars";
    }

    @Override
    public String plural() {
        return "CobbleDollars";
    }

    @Override
    public String iconItem() {
        return "minecraft:gold_ingot";
    }

    @Override
    public double defaultRate() {
        return 50.0;
    }

    @Override
    public boolean usesHousyBank() {
        return false;
    }

    @Override
    public long bankBalance(Player p) {
        if (!(p instanceof ICobbleDollarsData data)) return 0L;
        return Math.max(0L, data.getCobbleDollars());
    }

    @Override
    public long carriedBalance(Player p) {
        return 0L;
    }

    @Override
    public boolean pay(Player p, long amount) {
        if (amount <= 0 || amount > Integer.MAX_VALUE || !(p instanceof ICobbleDollarsData data))
            return false;
        int bal = data.getCobbleDollars();
        if (bal < amount) return false;
        data.setCobbleDollars(bal - (int) amount);
        return true;
    }

    @Override
    public boolean refund(Player p, long amount) {
        if (amount <= 0) return true;
        if (!(p instanceof ICobbleDollarsData data)) return false;
        long bal = Math.max(0L, data.getCobbleDollars());
        if (bal > Integer.MAX_VALUE - amount) return false;
        data.setCobbleDollars((int) (bal + amount));
        return true;
    }

    @Override
    public String format(long amount) {
        return "$" + String.format(Locale.US, "%,d", amount);
    }

    @Override
    public String formatCompact(long amount) {
        return "$" + Currency.super.formatCompact(amount);
    }
}
