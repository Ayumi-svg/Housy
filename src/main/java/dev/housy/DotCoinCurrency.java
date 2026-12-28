package dev.housy;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class DotCoinCurrency extends ItemCoinCurrency {
    private static final String[] DEFAULT_ORDER = {"copper", "iron", "gold", "platinum"};

    private DotCoinCurrency(
            String icon, List<Denomination> list, Denomination low, Denomination high) {
        super("dotcoinmod", "Dot Coin", "coins", icon, 1.0, list, low, high);
    }

    static DotCoinCurrency create() {
        String[] order = DEFAULT_ORDER;
        int rate = 10;
        try {
            var cfg = ConfigBridge.read();
            if (cfg != null) {
                if (cfg.order() != null && cfg.order().length > 0) order = cfg.order();
                if (cfg.rate() > 1) rate = cfg.rate();
            }
        } catch (Throwable ignored) {
        }
        var list = new ArrayList<Denomination>();
        long value = 1L;
        for (String raw : order) {
            if (raw == null || raw.isBlank()) continue;
            String clean = raw.trim().toLowerCase(Locale.ROOT);
            String path = clean.endsWith("_coin") ? clean : clean + "_coin";
            ResourceLocation key =
                    clean.contains(":")
                            ? ResourceLocation.tryParse(clean)
                            : ResourceLocation.fromNamespaceAndPath("dotcoinmod", path);
            if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) continue;
            Item item = BuiltInRegistries.ITEM.get(key);
            if (item == Items.AIR) continue;
            String baseName = path.endsWith("_coin") ? path.substring(0, path.length() - 5) : path;
            String label =
                    baseName.isEmpty()
                            ? "Coin"
                            : Character.toUpperCase(baseName.charAt(0)) + baseName.substring(1);
            list.add(new Denomination(item, value, true, label));
            if (value > Long.MAX_VALUE / rate) break;
            value *= rate;
        }
        if (list.isEmpty()) return null;
        var low = list.getFirst();
        var high = list.size() >= 3 ? list.get(2) : list.size() == 2 ? list.get(1) : null;
        String icon =
                BuiltInRegistries.ITEM.getKey(high != null ? high.item() : low.item()).toString();
        return new DotCoinCurrency(icon, list, low, high);
    }

    @Override
    public long carriedBalance(Player p) {
        long inv = super.carriedBalance(p);
        long wallet = WalletBridge.total(p, denominations());
        return inv > Long.MAX_VALUE - wallet ? Long.MAX_VALUE : inv + wallet;
    }

    @Override
    public boolean pay(Player p, long amount) {
        if (amount <= 0) return false;
        if (super.pay(p, amount)) return true;
        long bank = bankBalance(p);
        long inv = super.carriedBalance(p);
        long wallet = WalletBridge.total(p, denominations());
        long avail = bank > Long.MAX_VALUE - inv ? Long.MAX_VALUE : bank + inv;
        avail = avail > Long.MAX_VALUE - wallet ? Long.MAX_VALUE : avail + wallet;
        if (avail < amount) return false;
        long fromBank = Math.min(bank, amount);
        long fromInv = Math.min(inv, amount - fromBank);
        long fromWallet = amount - fromBank - fromInv;
        long overflow = 0L;
        if (fromWallet > 0) {
            long walletOverflow = WalletBridge.take(p, fromWallet, denominations(), primaryDescending());
            if (walletOverflow < 0) return false;
            overflow += walletOverflow;
        }
        if (fromInv > 0) {
            long invOverflow = takeInventoryOnly(p, fromInv);
            if (invOverflow < 0) {
                if (fromWallet > 0) WalletBridge.give(p, fromWallet - overflow, primaryDescending());
                return false;
            }
            overflow += invOverflow;
        }
        long nextBank = bank - fromBank;
        CurrencyManager.setBankBalance(
                p, id(), nextBank > Long.MAX_VALUE - overflow ? Long.MAX_VALUE : nextBank + overflow);
        return true;
    }

    @Override
    public void depositAll(Player p) {
        super.depositAll(p);
        long walletSum = WalletBridge.takeAll(p, denominations());
        if (walletSum > 0) {
            long bank = bankBalance(p);
            if (bank <= Long.MAX_VALUE - walletSum) {
                CurrencyManager.setBankBalance(p, id(), bank + walletSum);
            }
        }
    }

    private record ConfigData(String[] order, int rate) {}

    // Isolated inner classes so DCM classes are never referenced unless dotcoinmod is loaded.
    private static final class ConfigBridge {
        static ConfigData read() {
            if (uk.co.dotcode.coin.DCM.modConfig == null
                    || uk.co.dotcode.coin.DCM.modConfig.coinConfig == null) return null;
            var c = uk.co.dotcode.coin.DCM.modConfig.coinConfig;
            return new ConfigData(c.coinConversionOrder, c.conversionRate);
        }
    }

    private static final class WalletBridge {
        private static uk.co.dotcode.coin.entity.CoinData data(Player p) {
            if (p instanceof uk.co.dotcode.coin.entity.PlayerEntityExtension ext) {
                return ext.getCoinData();
            }
            return null;
        }

        static long total(Player p, List<Denomination> denoms) {
            var d = data(p);
            if (d == null) return 0L;
            long sum = 0L;
            for (var denom : denoms) {
                int slot = uk.co.dotcode.coin.CoinUtil.getCoinType(new ItemStack(denom.item()));
                if (slot < 0) continue;
                int count = d.getValue(slot);
                if (count > 0) {
                    long add = (long) count * denom.value();
                    sum = sum > Long.MAX_VALUE - add ? Long.MAX_VALUE : sum + add;
                }
            }
            return sum;
        }

        static long take(
                Player p,
                long need,
                List<Denomination> ascending,
                List<Denomination> descending) {
            var d = data(p);
            if (d == null) return -1L;
            long remaining = need;
            int[] backup = new int[17];
            for (int i = 0; i < 17; i++) backup[i] = d.getValue(i);
            for (var denom : ascending) {
                if (remaining <= 0) break;
                int slot = uk.co.dotcode.coin.CoinUtil.getCoinType(new ItemStack(denom.item()));
                if (slot < 0) continue;
                int have = d.getValue(slot);
                if (have <= 0) continue;
                long neededCount = (remaining + denom.value() - 1) / denom.value();
                int take = (int) Math.min(have, neededCount);
                d.setValue(slot, have - take);
                remaining -= (long) take * denom.value();
            }
            if (remaining > 0) {
                for (int i = 0; i < 17; i++) d.setValue(i, backup[i]);
                return -1L;
            }
            long overflow = remaining < 0 ? giveInternal(d, -remaining, descending) : 0L;
            d.sendChangedData(p);
            return overflow;
        }

        static long give(Player p, long amount, List<Denomination> descending) {
            var d = data(p);
            if (d == null || amount <= 0) return amount;
            long overflow = giveInternal(d, amount, descending);
            d.sendChangedData(p);
            return overflow;
        }

        private static long giveInternal(
                uk.co.dotcode.coin.entity.CoinData d, long amount, List<Denomination> descending) {
            long rem = amount;
            int cap = 999;
            try {
                if (uk.co.dotcode.coin.DCM.modConfig != null
                        && uk.co.dotcode.coin.DCM.modConfig.gui != null
                        && uk.co.dotcode.coin.DCM.modConfig.gui.walletMaxSlotSize > 0) {
                    cap = uk.co.dotcode.coin.DCM.modConfig.gui.walletMaxSlotSize;
                }
            } catch (Throwable ignored) {
            }
            for (var denom : descending) {
                if (rem < denom.value()) continue;
                int slot = uk.co.dotcode.coin.CoinUtil.getCoinType(new ItemStack(denom.item()));
                if (slot < 0) continue;
                int have = d.getValue(slot);
                int space = Math.max(0, cap - have);
                long count = Math.min(space, rem / denom.value());
                if (count > 0) {
                    d.setValue(slot, have + (int) count);
                    rem -= count * denom.value();
                }
            }
            return rem;
        }

        static long takeAll(Player p, List<Denomination> denoms) {
            var d = data(p);
            if (d == null) return 0L;
            long sum = 0L;
            boolean changed = false;
            for (var denom : denoms) {
                int slot = uk.co.dotcode.coin.CoinUtil.getCoinType(new ItemStack(denom.item()));
                if (slot < 0) continue;
                int count = d.getValue(slot);
                if (count > 0) {
                    long add = (long) count * denom.value();
                    if (sum <= Long.MAX_VALUE - add) {
                        sum += add;
                        d.setValue(slot, 0);
                        changed = true;
                    }
                }
            }
            if (changed) d.sendChangedData(p);
            return sum;
        }
    }
}
