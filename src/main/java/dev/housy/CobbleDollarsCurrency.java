package dev.housy;

import fr.harmex.cobbledollars.common.utils.extensions.PlayerExtensionKt;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.math.BigInteger;
import java.util.Locale;

final class CobbleDollarsCurrency implements Currency {
    private static final BigInteger MAX_LONG = BigInteger.valueOf(Long.MAX_VALUE);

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
        return "cobbledollars:cobble_dollars_omnitool";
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
        BigInteger bal = PlayerExtensionKt.getCobbleDollars(p);
        if (bal == null || bal.signum() <= 0) return 0L;
        return bal.compareTo(MAX_LONG) > 0 ? Long.MAX_VALUE : bal.longValue();
    }

    @Override
    public long carriedBalance(Player p) {
        return 0L;
    }

    @Override
    public boolean pay(Player p, long amount) {
        if (amount <= 0) return false;
        BigInteger bal = PlayerExtensionKt.getCobbleDollars(p);
        BigInteger cost = BigInteger.valueOf(amount);
        if (bal == null || bal.compareTo(cost) < 0) return false;
        PlayerExtensionKt.setCobbleDollars(p, bal.subtract(cost));
        if (p instanceof ServerPlayer sp) PlayerExtensionKt.updateCobbleDollarsAccount(sp);
        return true;
    }

    @Override
    public boolean refund(Player p, long amount) {
        if (amount <= 0) return true;
        BigInteger bal = PlayerExtensionKt.getCobbleDollars(p);
        BigInteger base = bal == null ? BigInteger.ZERO : bal;
        PlayerExtensionKt.setCobbleDollars(p, base.add(BigInteger.valueOf(amount)));
        if (p instanceof ServerPlayer sp) PlayerExtensionKt.updateCobbleDollarsAccount(sp);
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
