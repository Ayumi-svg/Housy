package dev.housy;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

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
        Item copper = item("coinsje:copper_coin");
        Item gold = item("coinsje:gold_coin");
        Item goldPile = item("coinsje:gold_coin_pile");
        h.assertTrue(copper != Items.AIR && gold != Items.AIR && goldPile != Items.AIR, "coinsje items missing");
        p.getInventory().setItem(0, new ItemStack(copper, 10)); // 10
        p.getInventory().setItem(1, new ItemStack(gold, 2)); // 162
        p.getInventory().setItem(2, new ItemStack(goldPile, 1)); // 729 -> total 901
        h.assertTrue(c.carriedBalance(p) == 901L, "coinsje carried=" + c.carriedBalance(p));
        h.assertTrue(c.pay(p, 500L), "coinsje hotbar pay failed");
        h.assertTrue(c.available(p) == 401L, "coinsje after hotbar pay=" + c.available(p));
        c.depositAll(p);
        h.assertTrue(c.bankBalance(p) == 401L && c.carriedBalance(p) == 0L, "coinsje deposit failed");
        h.assertTrue(c.pay(p, 50L) && c.bankBalance(p) == 351L, "coinsje bank pay failed");
        h.assertTrue(c.refund(p, 50L) && c.bankBalance(p) == 401L, "coinsje refund failed");
        c.withdraw(p, true); // 4 gold coins = 324, leaves 77 in bank
        h.assertTrue(c.bankBalance(p) == 77L && c.carriedBalance(p) == 324L, "coinsje withdraw failed: bank=" + c.bankBalance(p) + " carried=" + c.carriedBalance(p));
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
            Item gold = item("dotcoinmod:gold_coin");
            h.assertTrue(gold != Items.AIR, "dotcoinmod:gold_coin missing");
            p.getInventory().add(new ItemStack(gold, 2)); // 2 * 100 = 200
            h.assertTrue(c.carriedBalance(p) == 200L, "dotcoin inv carried=" + c.carriedBalance(p));
            h.assertTrue(c.pay(p, 50L), "dotcoin inv pay failed");
            h.assertTrue(c.available(p) == 150L, "dotcoin after inv pay=" + c.available(p));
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
            Item gold = item("lightmanscurrency:coin_gold");
            Item goldPile = item("lightmanscurrency:coinpile_gold");
            Item goldBlock = item("lightmanscurrency:coinblock_gold");
            h.assertTrue(gold != Items.AIR, "lightmanscurrency:coin_gold missing");
            p.getInventory().add(new ItemStack(gold, 5));
            long looseBal = c.available(p);
            h.assertTrue(looseBal > 0, "lightmans loose inventory coins not detected! bal=" + looseBal);
            if (goldPile != Items.AIR) p.getInventory().add(new ItemStack(goldPile, 1));
            if (goldBlock != Items.AIR) p.getInventory().add(new ItemStack(goldBlock, 1));
            long bal = c.available(p);
            h.assertTrue(bal > looseBal, "lightmans coinpile/coinblock not detected! loose=" + looseBal + " total=" + bal);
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
            h.assertTrue(
                    NumismaticOverhaulCurrency.setPurseValue(p, 500L),
                    "numioverhaul capability missing on player");
            h.assertTrue(c.available(p) == 500L, "numioverhaul purse bal=" + c.available(p));
            h.assertTrue(c.pay(p, 200L), "numioverhaul purse pay failed");
            h.assertTrue(c.available(p) == 300L, "numioverhaul after purse pay=" + c.available(p));
            h.assertTrue(c.refund(p, 200L), "numioverhaul refund failed");
            h.assertTrue(c.available(p) == 500L, "numioverhaul after refund=" + c.available(p));
            Item silver = item("numismaticoverhaul:silver_coin");
            h.assertTrue(silver != Items.AIR, "numismaticoverhaul:silver_coin missing");
            p.getInventory().add(new ItemStack(silver, 3)); // +300
            p.getInventory().add(tallestred.numismaticoverhaul.item.MoneyBagItem.create(250L)); // +250
            long withInv = c.available(p);
            h.assertTrue(withInv == 1050L, "numioverhaul loose coins/money bag not detected! expected 1050 got " + withInv);
            h.assertTrue(c.pay(p, 950L), "numioverhaul hybrid pay failed");
            h.assertTrue(c.available(p) == 100L, "numioverhaul after hybrid pay=" + c.available(p));
        }
    }

    private static final class SdmProbe {
        static void run(GameTestHelper h, FakePlayer p) {
            Currency c = CurrencyManager.byId("sdmeconomy");
            h.assertTrue(c != null, "sdmeconomy provider missing");
            var all = net.sixik.sdmeconomy.api.EconomyAPI.getAllCurrency();
            if (all == null || all.value == null || all.value.currencies == null || all.value.currencies.isEmpty()) {
                net.sixik.sdmeconomy.api.EconomyAPI.createCurrencyOnServer(
                        new net.sixik.sdmeconomy.currencies.BaseCurrency("coins"));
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
            h.assertTrue(
                    p instanceof fr.harmex.cobbledollars.common.client.ICobbleDollarsData,
                    "player does not implement ICobbleDollarsData");
            var data = (fr.harmex.cobbledollars.common.client.ICobbleDollarsData) p;
            data.setCobbleDollars(5000);
            h.assertTrue(c.available(p) == 5000L, "cobbledollars bal=" + c.available(p));
            h.assertTrue(c.pay(p, 1500L), "cobbledollars pay failed");
            h.assertTrue(c.available(p) == 3500L, "cobbledollars after pay=" + c.available(p));
            h.assertTrue(c.refund(p, 1500L), "cobbledollars refund failed");
            h.assertTrue(c.available(p) == 5000L, "cobbledollars after refund=" + c.available(p));
        }
    }
}
