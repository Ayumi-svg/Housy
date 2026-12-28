package dev.housy;

import io.github.lightman314.lightmanscurrency.api.capability.money.IMoneyHandler;
import io.github.lightman314.lightmanscurrency.api.money.MoneyAPI;
import io.github.lightman314.lightmanscurrency.api.money.coins.CoinAPI;
import io.github.lightman314.lightmanscurrency.api.money.value.MoneyValue;
import io.github.lightman314.lightmanscurrency.api.money.value.builtin.CoinValue;
import io.github.lightman314.lightmanscurrency.api.money.value.holder.IMoneyHolder;

import net.minecraft.world.entity.player.Player;

final class LightmansCurrency implements Currency {
    @Override
    public String id() {
        return "lightmanscurrency";
    }

    @Override
    public String name() {
        return "Lightman's";
    }

    @Override
    public String plural() {
        return "coins";
    }

    @Override
    public String iconItem() {
        return "lightmanscurrency:coin_gold";
    }

    @Override
    public double defaultRate() {
        return 10.0;
    }

    @Override
    public boolean usesHousyBank() {
        return false;
    }

    private static long coinValue(IMoneyHandler handler) {
        if (handler == null) return 0L;
        for (MoneyValue value : handler.getStoredMoney().allValues()) {
            if (value instanceof CoinValue cv && CoinAPI.MAIN_CHAIN.equals(cv.getChain())) {
                return Math.max(0L, cv.getCoreValue());
            }
        }
        return 0L;
    }

    @Override
    public long bankBalance(Player p) {
        IMoneyHolder wallet = MoneyAPI.getApi().GetPlayersMoneyHandler(p);
        IMoneyHandler inv = MoneyAPI.getApi().GetContainersMoneyHandler(p.getInventory(), p);
        long walletBal = coinValue(wallet);
        long invBal = coinValue(inv);
        return walletBal > Long.MAX_VALUE - invBal ? Long.MAX_VALUE : walletBal + invBal;
    }

    @Override
    public long carriedBalance(Player p) {
        return 0L;
    }

    @Override
    public boolean pay(Player p, long amount) {
        if (amount <= 0) return false;
        IMoneyHolder wallet = MoneyAPI.getApi().GetPlayersMoneyHandler(p);
        IMoneyHandler inv = MoneyAPI.getApi().GetContainersMoneyHandler(p.getInventory(), p);
        long walletBal = coinValue(wallet);
        long invBal = coinValue(inv);
        long total = walletBal > Long.MAX_VALUE - invBal ? Long.MAX_VALUE : walletBal + invBal;
        if (total < amount) return false;
        long fromWallet = Math.min(walletBal, amount);
        long fromInv = amount - fromWallet;
        MoneyValue walletCost =
                fromWallet > 0 ? CoinValue.fromNumber(CoinAPI.MAIN_CHAIN, fromWallet) : MoneyValue.empty();
        MoneyValue invCost =
                fromInv > 0 ? CoinValue.fromNumber(CoinAPI.MAIN_CHAIN, fromInv) : MoneyValue.empty();
        if (fromWallet > 0
                && (wallet == null
                        || walletCost.isEmpty()
                        || !wallet.extractMoney(walletCost, true).isEmpty())) return false;
        if (fromInv > 0
                && (inv == null
                        || invCost.isEmpty()
                        || !inv.extractMoney(invCost, true).isEmpty())) return false;
        if (fromWallet > 0 && !wallet.extractMoney(walletCost, false).isEmpty()) return false;
        if (fromInv > 0) {
            if (!inv.extractMoney(invCost, false).isEmpty()) {
                if (fromWallet > 0) wallet.insertMoney(walletCost, false);
                return false;
            }
            p.getInventory().setChanged();
            p.inventoryMenu.broadcastChanges();
        }
        return true;
    }

    @Override
    public boolean refund(Player p, long amount) {
        if (amount <= 0) return true;
        MoneyValue val = CoinValue.fromNumber(CoinAPI.MAIN_CHAIN, amount);
        if (val.isEmpty()) return true;
        MoneyValue remaining = val;
        IMoneyHolder wallet = MoneyAPI.getApi().GetPlayersMoneyHandler(p);
        if (wallet != null) remaining = wallet.insertMoney(remaining, false);
        if (remaining.isEmpty()) return true;
        IMoneyHandler inv = MoneyAPI.getApi().GetContainersMoneyHandler(p.getInventory(), p);
        if (inv != null) {
            remaining = inv.insertMoney(remaining, false);
            p.getInventory().setChanged();
            p.inventoryMenu.broadcastChanges();
        }
        return remaining.isEmpty();
    }

    @Override
    public String format(long amount) {
        if (amount <= 0) return "0";
        MoneyValue val = CoinValue.fromNumber(CoinAPI.MAIN_CHAIN, amount);
        return val.isEmpty() ? Currency.super.format(amount) : val.getString();
    }

    @Override
    public String formatCompact(long amount) {
        String full = format(amount);
        return full.length() <= 10 ? full : Currency.super.formatCompact(amount);
    }
}
