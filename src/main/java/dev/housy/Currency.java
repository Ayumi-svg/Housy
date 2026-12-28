package dev.housy;

import net.minecraft.world.entity.player.Player;

import java.util.Locale;

interface Currency {
    String id();

    String name();

    default String shortName() {
        return name();
    }

    String plural();

    String iconItem();

    double defaultRate();

    boolean usesHousyBank();

    long bankBalance(Player p);

    long carriedBalance(Player p);

    default long available(Player p) {
        if (!usesHousyBank()) return bankBalance(p);
        long bank = bankBalance(p), cash = carriedBalance(p);
        return bank > Long.MAX_VALUE - cash ? Long.MAX_VALUE : bank + cash;
    }

    boolean pay(Player p, long amount);

    boolean refund(Player p, long amount);

    default void depositAll(Player p) {}

    default void withdraw(Player p, boolean highTier) {}

    default String lowTierItem() {
        return "";
    }

    default String lowTierLabel() {
        return "";
    }

    default String highTierItem() {
        return "";
    }

    default String highTierLabel() {
        return "";
    }

    default long highTierRatio() {
        return 0L;
    }

    default String format(long amount) {
        return String.format(Locale.US, "%,d", amount);
    }

    default String formatCompact(long amount) {
        if (amount >= 1_000_000_000L) return String.format(Locale.US, "%.1fB", amount / 1e9);
        if (amount >= 1_000_000L) return String.format(Locale.US, "%.1fM", amount / 1e6);
        if (amount >= 1_000L) return String.format(Locale.US, "%.1fk", amount / 1e3);
        return format(amount);
    }

    default String formatAvailable(Player p) {
        return "Available  " + format(available(p));
    }

    default String insufficientText() {
        return "Need more " + plural();
    }
}
