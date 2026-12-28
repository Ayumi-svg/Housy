package dev.housy;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.math.BigInteger;
import java.util.UUID;

@GameTestHolder("housy")
@PrefixGameTestTemplate(false)
public class HousyTestsCurrencyMods {
    private static FakePlayer player(GameTestHelper h) {
        return FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "CurTester"));
    }

    private static Item item(String id) {
        var key = ResourceLocation.tryParse(id);
        return key != null && BuiltInRegistries.ITEM.containsKey(key)
                ? BuiltInRegistries.ITEM.get(key)
                : Items.AIR;
    }

    @GameTest(template = "test")
    public static void liveCoinsJe(GameTestHelper h) {
        if (!ModList.get().isLoaded("coinsje")) {
            h.succeed();
            return;
        }
        Currency c = CurrencyManager.byId("coinsje");
        h.assertTrue(c != null, "coinsje provider missing");
        var p = player(h);
        Item gold = item("coinsje:gold_coin");
        h.assertTrue(gold != Items.AIR, "coinsje:gold_coin missing");
        p.getInventory().add(new ItemStack(gold, 2)); // 2 * 81 = 162
        h.assertTrue(c.carriedBalance(p) == 162L, "coinsje carried=" + c.carriedBalance(p));
        c.depositAll(p);
        h.assertTrue(c.bankBalance(p) == 162L && c.carriedBalance(p) == 0L, "coinsje deposit failed");
        h.assertTrue(c.pay(p, 50L) && c.bankBalance(p) == 112L, "coinsje pay failed");
        h.assertTrue(c.refund(p, 50L) && c.bankBalance(p) == 162L, "coinsje refund failed");
        c.withdraw(p, true); // 2 gold coins
        h.assertTrue(c.bankBalance(p) == 0L && c.carriedBalance(p) == 162L, "coinsje withdraw failed");
        h.succeed();
    }

    @GameTest(template = "test")
    public static void liveDotCoin(GameTestHelper h) {
        if (!ModList.get().isLoaded("dotcoinmod")) {
            h.succeed();
            return;
        }
        DotCoinProbe.run(h, player(h));
        h.succeed();
    }

    @GameTest(template = "test")
    public static void liveLightmans(GameTestHelper h) {
        if (!ModList.get().isLoaded("lightmanscurrency")) {
            h.succeed();
            return;
        }
        LightmansProbe.run(h, player(h));
        h.succeed();
    }

    @GameTest(template = "test")
    public static void liveNumismatics(GameTestHelper h) {
        if (!ModList.get().isLoaded("numismatics")) {
            h.succeed();
            return;
        }
        NumismaticsProbe.run(h, player(h));
        h.succeed();
    }

    @GameTest(template = "test")
    public static void liveNumismaticOverhaul(GameTestHelper h) {
        if (!ModList.get().isLoaded("numismaticoverhaul")) {
            h.succeed();
            return;
        }
        NumismaticOverhaulProbe.run(h, player(h));
        h.succeed();
    }

    @GameTest(template = "test")
    public static void liveSdmEconomy(GameTestHelper h) {
        if (!ModList.get().isLoaded("sdmeconomy")) {
            h.succeed();
            return;
        }
        SdmProbe.run(h, player(h));
        h.succeed();
    }

    @GameTest(template = "test")
    public static void liveCobbleDollars(GameTestHelper h) {
        if (!ModList.get().isLoaded("cobbledollars")) {
            h.succeed();
            return;
        }
        CobbleDollarsProbe.run(h, player(h));
        h.succeed();
    }

    private static final class DotCoinProbe {
        static void run(GameTestHelper h, FakePlayer p) {
            Currency c = CurrencyManager.byId("dotcoinmod");
            h.assertTrue(c != null, "dotcoinmod provider missing");
            // 1) Loose inventory coins
            Item gold = item("dotcoinmod:gold_coin");
            h.assertTrue(gold != Items.AIR, "dotcoinmod:gold_coin missing");
            p.getInventory().add(new ItemStack(gold, 2)); // 2 * 100 = 200
            h.assertTrue(c.carriedBalance(p) == 200L, "dotcoin inv carried=" + c.carriedBalance(p));
            h.assertTrue(c.pay(p, 50L), "dotcoin inv pay failed");
            h.assertTrue(c.available(p) == 150L, "dotcoin after inv pay=" + c.available(p));
            // 2) Built-in Dot Coin wallet
            var ext = (uk.co.dotcode.coin.entity.PlayerEntityExtension) p;
            int goldSlot = uk.co.dotcode.coin.CoinUtil.getCoinType(new ItemStack(gold));
            ext.getCoinData().setValue(goldSlot, 3); // +300 in built-in wallet
            long avail = c.available(p);
            h.assertTrue(avail == 450L, "dotcoin wallet not counted! expected 450, got " + avail);
            h.assertTrue(c.pay(p, 400L), "dotcoin wallet pay failed");
            h.assertTrue(c.available(p) == 50L, "dotcoin after wallet pay=" + c.available(p));
        }
    }

    private static final class LightmansProbe {
        static void run(GameTestHelper h, FakePlayer p) {
            Currency c = CurrencyManager.byId("lightmanscurrency");
            h.assertTrue(c != null, "lightmanscurrency provider missing");
            // 1) Loose coins in player inventory (no wallet equipped)
            Item gold = item("lightmanscurrency:coin_gold");
            h.assertTrue(gold != Items.AIR, "lightmanscurrency:coin_gold missing");
            p.getInventory().add(new ItemStack(gold, 5));
            long bal = c.available(p);
            h.assertTrue(bal > 0, "lightmans loose inventory coins not detected! bal=" + bal);
            long cost = bal / 2;
            h.assertTrue(c.pay(p, cost), "lightmans loose coin pay failed for cost=" + cost);
            long afterPay = c.available(p);
            h.assertTrue(afterPay == bal - cost, "lightmans after pay expected " + (bal - cost) + " got " + afterPay);
            h.assertTrue(c.refund(p, cost), "lightmans refund failed");
            h.assertTrue(c.available(p) == bal, "lightmans after refund expected " + bal + " got " + c.available(p));
        }
    }

    private static final class NumismaticsProbe {
        static void run(GameTestHelper h, FakePlayer p) {
            Currency c = CurrencyManager.byId("numismatics");
            h.assertTrue(c != null, "numismatics provider missing");
            Item cog = item("numismatics:cog");
            h.assertTrue(cog != Items.AIR, "numismatics:cog missing");
            p.getInventory().add(new ItemStack(cog, 2)); // 128 spurs
            h.assertTrue(c.available(p) == 128L, "numismatics inv bal=" + c.available(p));
            h.assertTrue(c.pay(p, 100L), "numismatics pay failed");
            h.assertTrue(c.available(p) == 28L, "numismatics after pay=" + c.available(p));
            h.assertTrue(c.refund(p, 100L), "numismatics refund failed");
            h.assertTrue(c.available(p) == 128L, "numismatics after refund=" + c.available(p));
        }
    }

    private static final class NumismaticOverhaulProbe {
        static void run(GameTestHelper h, FakePlayer p) {
            Currency c = CurrencyManager.byId("numismaticoverhaul");
            h.assertTrue(c != null, "numismaticoverhaul provider missing");
            // 1) Purse balance
            tallestred.numismaticoverhaul.cap.CurrencyHolder.setValue(p, 500L);
            h.assertTrue(c.available(p) == 500L, "numioverhaul purse bal=" + c.available(p));
            h.assertTrue(c.pay(p, 200L), "numioverhaul purse pay failed");
            h.assertTrue(c.available(p) == 300L, "numioverhaul after purse pay=" + c.available(p));
            h.assertTrue(c.refund(p, 200L), "numioverhaul refund failed");
            h.assertTrue(c.available(p) == 500L, "numioverhaul after refund=" + c.available(p));
            // 2) Loose coins in inventory
            Item silver = item("numismaticoverhaul:silver_coin");
            h.assertTrue(silver != Items.AIR, "numismaticoverhaul:silver_coin missing");
            p.getInventory().add(new ItemStack(silver, 3)); // +300
            long withInv = c.available(p);
            h.assertTrue(withInv == 800L, "numioverhaul loose inventory coins not detected! expected 800 got " + withInv);
            h.assertTrue(c.pay(p, 700L), "numioverhaul hybrid pay failed");
            h.assertTrue(c.available(p) == 100L, "numioverhaul after hybrid pay=" + c.available(p));
        }
    }

    private static final class SdmProbe {
        static void run(GameTestHelper h, FakePlayer p) {
            Currency c = CurrencyManager.byId("sdmeconomy");
            h.assertTrue(c != null, "sdmeconomy provider missing");
            // Ensure at least one currency exists in SDM Economy
            var all = net.sixik.sdmeconomy.api.EconomyAPI.getAllCurrency();
            if (all == null || all.value == null || all.value.currencies == null || all.value.currencies.isEmpty()) {
                net.sixik.sdmeconomy.api.EconomyAPI.createCurrencyOnServer(
                        new net.sixik.sdmeconomy.economy.Currency("coins"));
            }
            var data = net.sixik.sdmeconomy.api.EconomyAPI.getPlayerCurrencyServerData();
            h.assertTrue(data != null, "sdmeconomy server data null");
            var list = net.sixik.sdmeconomy.api.EconomyAPI.getAllCurrency().value.currencies;
            h.assertTrue(!list.isEmpty(), "sdmeconomy still has no currencies after create");
            String name = list.getFirst().getName();
            data.setCurrencyValue(p, name, 1000.0);
            h.assertTrue(c.available(p) == 1000L, "sdmeconomy bal=" + c.available(p));
            h.assertTrue(c.pay(p, 350L), "sdmeconomy pay failed");
            h.assertTrue(c.available(p) == 650L, "sdmeconomy after pay=" + c.available(p));
            h.assertTrue(c.refund(p, 350L), "sdmeconomy refund failed");
            h.assertTrue(c.available(p) == 1000L, "sdmeconomy after refund=" + c.available(p));
        }
    }

    private static final class CobbleDollarsProbe {
        static void run(GameTestHelper h, FakePlayer p) {
            Currency c = CurrencyManager.byId("cobbledollars");
            h.assertTrue(c != null, "cobbledollars provider missing");
            fr.harmex.cobbledollars.common.utils.extensions.PlayerExtensionKt.setCobbleDollars(
                    p, BigInteger.valueOf(5000L));
            h.assertTrue(c.available(p) == 5000L, "cobbledollars bal=" + c.available(p));
            h.assertTrue(c.pay(p, 1500L), "cobbledollars pay failed");
            h.assertTrue(c.available(p) == 3500L, "cobbledollars after pay=" + c.available(p));
            h.assertTrue(c.refund(p, 1500L), "cobbledollars refund failed");
            h.assertTrue(c.available(p) == 5000L, "cobbledollars after refund=" + c.available(p));
        }
    }
}
