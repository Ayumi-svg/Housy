package dev.housy;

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

    @Override
    public long bankBalance(Player p) {
        IMoneyHolder handler = MoneyAPI.getApi().GetPlayersMoneyHandler(p);
        if (handler == null) return 0L;
        for (MoneyValue value : handler.getStoredMoney().allValues()) {
            if (value instanceof CoinValue cv && CoinAPI.MAIN_CHAIN.equals(cv.getChain())) {
                return Math.max(0L, cv.getCoreValue());
            }
        }
        return 0L;
    }

    @Override
    public long carriedBalance(Player p) {
        return 0L;
    }

    @Override
    public boolean pay(Player p, long amount) {
        if (amount <= 0) return false;
        IMoneyHolder handler = MoneyAPI.getApi().GetPlayersMoneyHandler(p);
        if (handler == null) return false;
        MoneyValue cost = CoinValue.fromNumber(CoinAPI.MAIN_CHAIN, amount);
        if (cost.isEmpty()) return false;
        if (!handler.extractMoney(cost, true).isEmpty()) return false;
        return handler.extractMoney(cost, false).isEmpty();
    }

    @Override
    public boolean refund(Player p, long amount) {
        if (amount <= 0) return true;
        IMoneyHolder handler = MoneyAPI.getApi().GetPlayersMoneyHandler(p);
        if (handler == null) return false;
        MoneyValue val = CoinValue.fromNumber(CoinAPI.MAIN_CHAIN, amount);
        if (val.isEmpty()) return true;
        return handler.insertMoney(val, false).isEmpty();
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
