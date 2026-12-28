package dev.housy;

import net.minecraft.world.entity.player.Player;

final class Wallet {
    final Player player;
    final Currency currency;

    Wallet(Player p) {
        this(p, CurrencyManager.emeralds());
    }

    Wallet(Player p, Currency currency) {
        this.player = p;
        this.currency = currency;
    }

    long cash() {
        return currency.carriedBalance(player);
    }

    boolean pay(long price) {
        return currency.pay(player, price);
    }

    void deposit() {
        currency.depositAll(player);
    }

    void withdraw(boolean highTier) {
        currency.withdraw(player, highTier);
    }
}
