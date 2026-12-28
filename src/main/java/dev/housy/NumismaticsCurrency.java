package dev.housy;

import dev.ithundxr.createnumismatics.Numismatics;
import dev.ithundxr.createnumismatics.content.backend.BankAccount;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;

final class NumismaticsCurrency implements Currency {
    private static final String[] COIN_IDS = {
        "numismatics:spur",
        "numismatics:bevel",
        "numismatics:sprocket",
        "numismatics:cog",
        "numismatics:crown",
        "numismatics:sun"
    };
    private static final long[] COIN_VALUES = {1L, 8L, 16L, 64L, 512L, 4096L};
    private static final String[] COIN_LABELS = {"Spur", "Bevel", "Sprocket", "Cog", "Crown", "Sun"};

    private final ItemCoinCurrency inventoryCoins;

    NumismaticsCurrency() {
        var denoms = new ArrayList<ItemCoinCurrency.Denomination>();
        for (int i = 0; i < COIN_IDS.length; i++) {
            var key = ResourceLocation.tryParse(COIN_IDS[i]);
            if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) continue;
            Item item = BuiltInRegistries.ITEM.get(key);
            if (item != Items.AIR)
                denoms.add(
                        new ItemCoinCurrency.Denomination(item, COIN_VALUES[i], true, COIN_LABELS[i]));
        }
        this.inventoryCoins =
                new ItemCoinCurrency(
                        "numismatics", "Numismatics", "Spurs", "numismatics:cog", 1.0, denoms, null, null);
    }

    @Override
    public String id() {
        return "numismatics";
    }

    @Override
    public String name() {
        return "Create: Numismatics";
    }

    @Override
    public String shortName() {
        return "Create: Numi.";
    }

    @Override
    public String plural() {
        return "Spurs";
    }

    @Override
    public String iconItem() {
        return "numismatics:cog";
    }

    @Override
    public double defaultRate() {
        return 1.0;
    }

    @Override
    public boolean usesHousyBank() {
        return false;
    }

    @Override
    public long bankBalance(Player p) {
        BankAccount acc = Numismatics.BANK.getAccount(p);
        long bank = acc == null ? 0L : Math.max(0L, acc.getBalance());
        long inv = inventoryCoins.carriedBalance(p);
        return bank > Long.MAX_VALUE - inv ? Long.MAX_VALUE : bank + inv;
    }

    @Override
    public long carriedBalance(Player p) {
        return 0L;
    }

    @Override
    public boolean pay(Player p, long amount) {
        if (amount <= 0) return false;
        BankAccount acc = Numismatics.BANK.getAccount(p);
        long bank = acc == null ? 0L : Math.max(0L, acc.getBalance());
        long inv = inventoryCoins.carriedBalance(p);
        if (bank + inv < amount) return false;
        long fromBank = Math.min(bank, Math.min(amount, Integer.MAX_VALUE));
        long fromInv = amount - fromBank;
        if (fromInv > inv) return false;
        if (fromBank > 0 && (acc == null || !acc.deduct((int) fromBank, false))) return false;
        if (fromInv > 0) {
            long overflow = inventoryCoins.takeInventoryOnly(p, fromInv);
            if (overflow < 0) {
                if (fromBank > 0 && acc != null) acc.deposit((int) fromBank);
                return false;
            }
            if (overflow > 0) depositAccount(p, overflow);
        }
        return true;
    }

    @Override
    public boolean refund(Player p, long amount) {
        if (amount <= 0) return true;
        depositAccount(p, amount);
        return true;
    }

    private static void depositAccount(Player p, long amount) {
        BankAccount acc = Numismatics.BANK.getOrCreateAccount(p.getUUID(), BankAccount.Type.PLAYER);
        long remaining = amount;
        while (remaining > 0) {
            int chunk = (int) Math.min(Integer.MAX_VALUE, remaining);
            acc.deposit(chunk);
            remaining -= chunk;
        }
    }

    @Override
    public String format(long amount) {
        if (amount <= 0) return "0 Spurs";
        long[] vals = {4096L, 512L, 64L, 1L};
        String[] singular = {"Sun", "Crown", "Cog", "Spur"};
        String[] plural = {"Suns", "Crowns", "Cogs", "Spurs"};
        StringBuilder sb = new StringBuilder();
        long rem = amount;
        int parts = 0;
        for (int i = 0; i < vals.length && rem > 0 && parts < 2; i++) {
            long count = rem / vals[i];
            if (count <= 0) continue;
            rem %= vals[i];
            if (parts++ > 0) sb.append(' ');
            sb.append(count).append(' ').append(count == 1 ? singular[i] : plural[i]);
        }
        return sb.length() == 0 ? "0 Spurs" : sb.toString();
    }

    @Override
    public String formatCompact(long amount) {
        if (amount >= 4096L) return (amount / 4096L) + " Suns";
        if (amount >= 512L) return (amount / 512L) + " Crowns";
        if (amount >= 64L) return (amount / 64L) + " Cogs";
        return amount + " Spurs";
    }
}
