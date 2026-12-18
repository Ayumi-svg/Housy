package dev.housy;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.*;
import net.neoforged.neoforge.gametest.*;

import java.nio.file.*;
import java.util.UUID;

@GameTestHolder("housy")
@PrefixGameTestTemplate(false)
public class HousyTests {
    static FakePlayer player(GameTestHelper h) {
        return FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "Builder"));
    }

    @GameTest(template = "test")
    public static void externalScan(GameTestHelper h) throws Exception {
        var server = h.getLevel().getServer();
        var file =
                Files.createTempFile(Catalogue.dir.resolve("structures"), "sample_cabin_", ".nbt");
        try {
            CompoundTag root =
                    Catalogue.houses.get("pine_lodge").template().save(new CompoundTag());
            var palette = root.getList("palette", 10);
            var blocks = root.getList("blocks", 10);
            int x = 0;
            for (String ignored : new String[] {"air", "cave_air", "void_air", "structure_void"}) {
                var state = new CompoundTag();
                state.putString("Name", "minecraft:" + ignored);
                var b = new CompoundTag();
                b.putInt("state", palette.size());
                palette.add(state);
                var pos = new ListTag();
                pos.add(IntTag.valueOf(x++));
                pos.add(IntTag.valueOf(12));
                pos.add(IntTag.valueOf(0));
                b.put("pos", pos);
                blocks.add(b);
            }
            NbtIo.writeCompressed(root, file);
            Catalogue.scan(server);
            var key = file.getFileName().toString().replace(".nbt", "");
            var m = Catalogue.houses.get(key).meta();
            h.assertTrue(
                    m.getInt("count") == 237
                            && m.getInt("price") == 500
                            && m.getString("name").startsWith("Sample Cabin "),
                    m.toString());
        } finally {
            Files.deleteIfExists(file);
            Catalogue.scan(server);
        }
        h.succeed();
    }

    @GameTest(template = "test")
    public static void catalogue(GameTestHelper h) {
        String[] ids = {"pine_lodge", "birch_hall", "cherry_villa", "grand_oak_mansion"};
        int[] counts = {237, 1090, 3343, 10856};
        int[] min = {450, 3000, 10000, 50000}, max = {550, 9000, 25000, 110000};
        for (int i = 0; i < 4; i++) {
            var m = Catalogue.houses.get(ids[i]).meta();
            int price = m.getInt("price");
            h.assertTrue(
                    m.getInt("count") == counts[i]
                            && price >= min[i]
                            && price <= max[i]
                            && m.getString("tier")
                                    .equals(
                                            new String[] {"Small", "Medium", "Large", "Mansion"}
                                                    [i]),
                    m.toString());
        }
        h.succeed();
    }

    @GameTest(template = "test")
    public static void payment(GameTestHelper h) {
        var p = player(h);
        p.setData(Housy.BANK.get(), 10L);
        var box = new ItemStack(Items.SHULKER_BOX);
        box.set(
                DataComponents.CONTAINER,
                ItemContainerContents.fromItems(
                        java.util.List.of(new ItemStack(Items.EMERALD_BLOCK))));
        p.getInventory().setItem(0, new ItemStack(Items.EMERALD, 2));
        p.getInventory().setItem(1, box);
        h.assertTrue(
                !new Wallet(p).pay(22)
                        && new Wallet(p).cash() == 11
                        && p.getData(Housy.BANK.get()) == 10,
                "Failed payment changed funds");
        h.assertTrue(
                new Wallet(p).pay(16)
                        && p.getData(Housy.BANK.get()) == 0
                        && new Wallet(p).cash() == 5,
                "Wrong change");
        new Wallet(p).deposit();
        h.assertTrue(p.getData(Housy.BANK.get()) == 5 && new Wallet(p).cash() == 0, "Deposit");
        new Wallet(p).withdraw(false);
        h.assertTrue(new Wallet(p).cash() == 5 && p.getData(Housy.BANK.get()) == 0, "Withdrawal");
        h.succeed();
    }

    @GameTest(template = "test")
    public static void placement(GameTestHelper h) {
        var p = player(h);
        var house = Catalogue.houses.get("pine_lodge");
        var origin = h.absolutePos(new BlockPos(11, 2, 2));
        p.setPos(origin.getX() + 2, origin.getY(), origin.getZ());
        p.setData(Housy.BANK.get(), (long) house.meta().getInt("price"));
        long before = p.getData(Housy.BANK.get());
        Housy.build(p, house, origin.above(60), 1, false);
        h.assertTrue(p.getData(Housy.BANK.get()) == before, "Charged for distant build");
        h.getLevel().setBlockAndUpdate(origin, Blocks.STONE.defaultBlockState());
        Housy.build(p, house, origin, 1, false);
        h.assertTrue(
                p.getData(Housy.BANK.get()) == before
                        && h.getLevel().getBlockState(origin).is(Blocks.STONE),
                "Overwrote occupied area");
        h.getLevel().setBlockAndUpdate(origin, Blocks.AIR.defaultBlockState());
        String result = Housy.build(p, house, origin, 1, false);
        h.assertTrue(
                h.getLevel().getBlockState(origin.offset(0, 0, 4)).is(Blocks.STONE_BRICK_STAIRS)
                        && p.getData(Housy.BANK.get()) == 0,
                result);
        h.succeed();
    }

    @GameTest(template = "test")
    public static void freeCreative(GameTestHelper h) {
        var p = player(h);
        p.gameMode.changeGameModeForPlayer(net.minecraft.world.level.GameType.CREATIVE);
        var origin = h.absolutePos(new BlockPos(11, 2, 2));
        p.setPos(origin.getX() + 2, origin.getY(), origin.getZ());
        var result = Housy.build(p, Catalogue.houses.get("pine_lodge"), origin, 1, false);
        h.assertTrue(
                result.startsWith("Built ")
                        && p.getData(Housy.BANK.get()) == 0
                        && new Wallet(p).cash() == 0,
                result);
        h.succeed();
    }

    @GameTest(template = "test")
    public static void compatibility(GameTestHelper h) throws Exception {
        var root = Catalogue.houses.get("pine_lodge").template().save(new CompoundTag());
        root.putInt("DataVersion", 2586);
        var palette = root.getList("palette", 10);
        palette.getCompound(0).putString("Name", "minecraft:grass_path");
        palette.getCompound(1).putString("Name", "removedmod:polished_tiles");
        for (int i = 0; i < 3; i++) {
            var out = new java.io.ByteArrayOutputStream();
            try (var encoded =
                    new java.io.DataOutputStream(
                            switch (i) {
                                case 1 -> new java.util.zip.GZIPOutputStream(out);
                                case 2 -> new java.util.zip.DeflaterOutputStream(out);
                                default -> out;
                            })) {
                NbtIo.write(root, encoded);
            }
            var parsed =
                    Catalogue.parse(
                            h.getLevel().getServer(),
                            "legacy",
                            () -> new java.io.ByteArrayInputStream(out.toByteArray()),
                            null);
            h.assertTrue(parsed.meta().getInt("replaced") > 0, "Expected missing mod fallback");
            var saved = parsed.template().save(new CompoundTag()).getList("palette", 10).toString();
            h.assertTrue(
                    saved.contains("minecraft:dirt_path") && saved.contains("minecraft:oak_planks"),
                    saved);
        }
        h.succeed();
    }

    @GameTest(template = "test")
    public static void importAccess(GameTestHelper h) throws Exception {
        var testAdmin =
                new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "Architect")) {
                    @Override
                    public boolean hasPermissions(int level) {
                        return level <= 4;
                    }
                };
        var id = "test_" + UUID.randomUUID();
        var path = Catalogue.dir.resolve("structures").resolve(id + ".nbt");
        var data = new java.io.ByteArrayOutputStream();
        NbtIo.writeCompressed(
                Catalogue.houses.get("pine_lodge").template().save(new CompoundTag()), data);
        var msg = new CompoundTag();
        msg.putString("id", id);
        msg.putByteArray("data", data.toByteArray());
        msg.putBoolean("last", true);
        try {
            Imports.receive(player(h), msg);
            h.assertTrue(!Files.exists(path), "Unprivileged upload");
            Imports.receive(testAdmin, msg);
            h.assertTrue(Files.exists(path) && Catalogue.houses.containsKey(id), "Import missing");
            msg.putByteArray("data", new byte[] {0});
            Imports.receive(testAdmin, msg);
            h.assertTrue(Files.size(path) == data.size(), "Import overwrote a file");
        } finally {
            Files.deleteIfExists(path);
            Catalogue.houses.remove(id);
        }
        h.succeed();
    }
}
