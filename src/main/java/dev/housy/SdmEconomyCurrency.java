package dev.housy;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import net.sixik.sdmeconomy.api.EconomyAPI;
import net.sixik.sdmeconomy.currencies.BaseCurrency;
import net.sixik.sdmeconomy.currencies.CurrencySymbol;
import net.sixik.sdmeconomy.currencies.data.CurrencyData;
import net.sixik.sdmeconomy.utils.ErrorCodes;

import java.util.LinkedList;

final class SdmEconomyCurrency implements Currency {
    @Override
    public String id() {
        return "sdmeconomy";
    }

    @Override
    public String name() {
        return "SDM Economy";
    }

    @Override
    public String plural() {
        return "coins";
    }

    @Override
    public String iconItem() {
        var cur = resolveCurrency();
        if (cur != null
                && cur.symbol != null
                && cur.symbol.type == CurrencySymbol.Type.ICON
                && cur.symbol.value != null
                && !cur.symbol.value.isBlank()) {
            var key = ResourceLocation.tryParse(cur.symbol.value.trim());
            if (key != null && BuiltInRegistries.ITEM.containsKey(key)) return key.toString();
        }
        return "minecraft:gold_ingot";
    }

    @Override
    public double defaultRate() {
        return 1.0;
    }

    @Override
    public boolean usesHousyBank() {
        return false;
    }

    private static BaseCurrency resolveCurrency() {
        LinkedList<BaseCurrency> list = null;
        var all = EconomyAPI.getAllCurrency();
        if (all != null
                && all.codes != null
                && all.codes.isSuccess()
                && all.value != null
                && all.value.currencies != null
                && !all.value.currencies.isEmpty()) {
            list = all.value.currencies;
        } else if (CurrencyData.SERVER != null
                && CurrencyData.SERVER.currencies != null
                && !CurrencyData.SERVER.currencies.isEmpty()) {
            list = CurrencyData.SERVER.currencies;
        }
        if (list == null || list.isEmpty()) return null;
        String wanted = CurrencyManager.sdmCurrencyId();
        if (!wanted.isEmpty()) {
            for (var c : list) {
                if (c != null && wanted.equalsIgnoreCase(c.getName())) return c;
            }
        }
        return list.getFirst();
    }

    @Override
    public long bankBalance(Player p) {
        var cur = resolveCurrency();
        var data = EconomyAPI.getPlayerCurrencyServerData();
        if (cur == null || data == null) return 0L;
        var res = data.getBalance(p, cur.getName());
        if (res == null
                || res.codes == null
                || !res.codes.isSuccess()
                || res.value == null
                || res.value <= 0) return 0L;
        return (long) Math.floor(Math.min(res.value, (double) Long.MAX_VALUE));
    }

    @Override
    public long carriedBalance(Player p) {
        return 0L;
    }

    @Override
    public boolean pay(Player p, long amount) {
        if (amount <= 0) return false;
        var cur = resolveCurrency();
        var data = EconomyAPI.getPlayerCurrencyServerData();
        if (cur == null || data == null) return false;
        String name = cur.getName();
        var res = data.getBalance(p, name);
        if (res == null
                || res.codes == null
                || !res.codes.isSuccess()
                || res.value == null
                || res.value < amount) return false;
        ErrorCodes code = data.setCurrencyValue(p, name, res.value - amount);
        if (code != null && code.isSuccess()) {
            if (p instanceof ServerPlayer sp) EconomyAPI.syncPlayer(sp);
            return true;
        }
        return false;
    }

    @Override
    public boolean refund(Player p, long amount) {
        if (amount <= 0) return true;
        var cur = resolveCurrency();
        var data = EconomyAPI.getPlayerCurrencyServerData();
        if (cur == null || data == null) return false;
        ErrorCodes code = data.addCurrencyValue(p, cur.getName(), (double) amount);
        if (code != null && code.isSuccess()) {
            if (p instanceof ServerPlayer sp) EconomyAPI.syncPlayer(sp);
            return true;
        }
        return false;
    }

    private static String charSymbol() {
        var cur = resolveCurrency();
        if (cur != null
                && cur.symbol != null
                && cur.symbol.type == CurrencySymbol.Type.CHAR
                && cur.symbol.value != null) {
            return cur.symbol.value.trim();
        }
        return "";
    }

    private static String applySymbol(String num) {
        String sym = charSymbol();
        if (sym.isEmpty()) return num;
        return sym.length() == 1 ? sym + num : num + " " + sym;
    }

    @Override
    public String format(long amount) {
        return applySymbol(Currency.super.format(amount));
    }

    @Override
    public String formatCompact(long amount) {
        return applySymbol(Currency.super.formatCompact(amount));
    }
}
