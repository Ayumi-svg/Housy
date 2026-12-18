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
        h.getLevel().setBlockAndUpdate(origin.offset(0, 0, 4), Blocks.STONE.defaultBlockState());
        Housy.build(p, house, origin, 1, false);
        h.assertTrue(
                p.getData(Housy.BANK.get()) == before
                        && h.getLevel().getBlockState(origin.offset(0, 0, 4)).is(Blocks.STONE),
                "Overwrote occupied area");
        h.getLevel().setBlockAndUpdate(origin.offset(0, 0, 4), Blocks.AIR.defaultBlockState());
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
                    saved.contains("minecraft:dirt_path") && !saved.contains("removedmod:"), saved);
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

    @GameTest(template = "test")
    public static void cameraControls(GameTestHelper h) {
        for (var dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            h.assertTrue(
                    Housy.movement(dir, 0) == dir.getCounterClockWise()
                            && Housy.movement(dir, 1) == dir.getClockWise()
                            && Housy.movement(dir, 2) == dir
                            && Housy.movement(dir, 3) == dir.getOpposite(),
                    "Wrong nudge for " + dir);
        }
        h.succeed();
    }

    static Catalogue.House load(GameTestHelper h, CompoundTag root) throws Exception {
        var bytes = new java.io.ByteArrayOutputStream();
        NbtIo.writeCompressed(root, bytes);
        return Catalogue.parse(
                h.getLevel().getServer(),
                "converted",
                () -> new java.io.ByteArrayInputStream(bytes.toByteArray()),
                null);
    }

    @GameTest(template = "test")
    public static void spongeAndLegacy(GameTestHelper h) throws Exception {
        var base = new CompoundTag();
        base.putShort("Width", (short) 2);
        base.putShort("Height", (short) 1);
        base.putShort("Length", (short) 1);
        base.putInt("DataVersion", 3955);
        var palette = new CompoundTag();
        palette.putInt("minecraft:air", 0);
        palette.putInt("minecraft:oak_stairs[facing=east]", 132);
        byte[] encoded = {0, (byte) 132, 1};
        for (int version = 1; version <= 3; version++) {
            var r = base.copy();
            r.putInt("Version", version);
            var data = version == 3 ? new CompoundTag() : r;
            data.put("Palette", palette);
            data.putByteArray(version == 3 ? "Data" : "BlockData", encoded);
            if (version == 3) {
                r.put("Blocks", data);
                var outer = new CompoundTag();
                outer.put("Schematic", r);
                r = outer;
            }
            var house = load(h, r);
            h.assertTrue(
                    house.meta().getInt("count") == 1
                            && house.template().save(new CompoundTag()).toString().contains("east"),
                    "Sponge " + version);
        }
        base.putByteArray("Blocks", new byte[] {1, 0});
        base.putByteArray("Data", new byte[] {0, 0});
        h.assertTrue(
                load(h, base)
                        .template()
                        .save(new CompoundTag())
                        .toString()
                        .contains("minecraft:stone"),
                "MCEdit stone conversion");
        h.succeed();
    }

    @GameTest(template = "test")
    public static void litematica(GameTestHelper h) throws Exception {
        var root = new CompoundTag();
        root.putInt("MinecraftDataVersion", 3955);
        var regions = new CompoundTag();
        root.put("Regions", regions);
        var palette = new ListTag();
        for (String name : new String[] {"air", "stone", "glass", "sand", "bricks"}) {
            var state = new CompoundTag();
            state.putString("Name", "minecraft:" + name);
            palette.add(state);
        }
        for (int i = 0; i < 2; i++) {
            var r = new CompoundTag();
            regions.put("part" + i, r);
            var pos = new CompoundTag();
            pos.putInt("x", 21 + i * 23);
            r.put("Position", pos);
            var size = new CompoundTag();
            size.putInt("x", -22);
            size.putInt("y", 1);
            size.putInt("z", 1);
            r.put("Size", size);
            r.put("BlockStatePalette", palette);
            // Index 21 starts at bit 63 and crosses a word boundary.
            r.putLongArray("BlockStates", new long[] {Long.MIN_VALUE | 1, 1});
        }
        var house = load(h, root);
        h.assertTrue(
                house.meta().getInt("count") == 4
                        && house.meta().getInt("w") == 45
                        && house.template()
                                .save(new CompoundTag())
                                .toString()
                                .contains("minecraft:sand"),
                "Litematic regions or packed indices");
        h.succeed();
    }

    @GameTest(template = "test")
    public static void priceSettings(GameTestHelper h) {
        int normal = Catalogue.quote(9, 13, 9, 237, 100);
        h.assertTrue(
                normal == 500
                        && Catalogue.quote(9, 13, 9, 237, 50) == 250
                        && Catalogue.quote(9, 13, 9, 237, 200) == 1000,
                "Price scaling");
        var p = player(h);
        p.getInventory().setItem(0, new ItemStack(Housy.BOOK.get()));
        var request = Housy.message("prices");
        request.putInt("percent", 25);
        int before = Housy.PERCENT.get();
        Housy.handle(p, request);
        h.assertTrue(Housy.PERCENT.get() == before, "Unprivileged pricing change");
        h.succeed();
    }

    @GameTest(template = "test")
    public static void fixedPrices(GameTestHelper h) throws Exception {
        var file = Files.createTempFile("housy-price-", ".json");
        try {
            String key = "pine_lodge";
            Files.writeString(
                    file,
                    "{\"pine_lodge\":{\"name\":\"Lodge\",\"yOffset\":2},\"other\":{\"price\":900}}");
            var original =
                    com.google.gson.JsonParser.parseString(Files.readString(file))
                            .getAsJsonObject();
            var updated = FixedPrices.save(file, original, key, 3456);
            h.assertTrue(
                    updated.getAsJsonObject(key).get("price").getAsInt() == 3456,
                    "Fixed price missing");
            try {
                FixedPrices.save(file, original, key, 200);
                h.fail("Overwrote a newer edit");
            } catch (java.io.IOException expected) {
            }
            for (int n : new int[] {0, -1, Integer.MAX_VALUE}) {
                try {
                    FixedPrices.save(file, updated, key, n);
                    h.fail("Invalid fixed price");
                } catch (IllegalArgumentException expected) {
                }
            }
            FixedPrices.save(file, updated, key, null);
            h.assertTrue(
                    com.google.gson.JsonParser.parseString(Files.readString(file)).equals(original),
                    "Reset damaged other overrides");
            var p = player(h);
            p.getInventory().setItem(0, new ItemStack(Housy.BOOK.get()));
            var request = Housy.message("fixed");
            request.putString("id", key);
            request.putInt("price", 12345);
            int rev = Catalogue.revision;
            Housy.handle(p, request);
            h.assertTrue(
                    Catalogue.revision == rev
                            && !Catalogue.houses.get(key).meta().getBoolean("fixed"),
                    "Non-admin edited price");
        } finally {
            Files.deleteIfExists(file);
        }
        h.succeed();
    }

    @GameTest(template = "test")
    public static void houseNames(GameTestHelper h) throws Exception {
        var file = Files.createTempFile("housy-name-", ".json");
        try {
            var original =
                    com.google.gson.JsonParser.parseString(
                                    "{\"pine_lodge\":{\"price\":675,\"yOffset\":1}}")
                            .getAsJsonObject();
            Files.writeString(file, original.toString());
            var saved = FixedPrices.saveName(file, original, "pine_lodge", "  Ivy Cottage  ");
            var disk =
                    com.google.gson.JsonParser.parseString(Files.readString(file))
                            .getAsJsonObject();
            h.assertTrue(
                    disk.getAsJsonObject("pine_lodge")
                            .get("name")
                            .getAsString()
                            .equals("Ivy Cottage"),
                    "Name not persisted");
            FixedPrices.saveName(file, saved, "pine_lodge", null);
            h.assertTrue(
                    original.equals(com.google.gson.JsonParser.parseString(Files.readString(file))),
                    "Rename damaged other settings");
            for (String invalid : new String[] {"  ", "bad\nname", "§aColor", "x".repeat(49)})
                h.assertTrue(!FixedPrices.validName(invalid), "Invalid display name accepted");
            var p = player(h);
            p.getInventory().setItem(0, new ItemStack(Housy.BOOK.get()));
            var request = Housy.message("rename");
            request.putString("id", "pine_lodge");
            request.putString("name", "No permission");
            int revision = Catalogue.revision;
            Housy.handle(p, request);
            h.assertTrue(Catalogue.revision == revision, "Unprivileged rename");
        } finally {
            Files.deleteIfExists(file);
        }
        h.succeed();
    }

    @GameTest(template = "test")
    public static void partialPlacement(GameTestHelper h) {
        var p = player(h);
        var level = h.getLevel();
        var house = Catalogue.houses.get("pine_lodge");
        var origin = h.absolutePos(new BlockPos(11, 2, 2));
        p.setPos(origin.getX() + 2, origin.getY(), origin.getZ());
        long cost = house.meta().getInt("price");
        p.setData(Housy.BANK.get(), 2 * cost);
        var chest = origin.offset(-1, 0, 1);
        var stone = origin.offset(-1, 0, 2);
        var inside = origin.offset(-3, 1, 3);
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        var box =
                (net.minecraft.world.level.block.entity.ChestBlockEntity)
                        level.getBlockEntity(chest);
        box.setItem(0, new ItemStack(Items.DIAMOND, 7));
        level.setBlockAndUpdate(inside, Blocks.GOLD_BLOCK.defaultBlockState());
        var warning = Placement.attempt(p, house, origin, 1, false, null);
        h.assertTrue(
                warning.token() != null
                        && warning.missing() == 1
                        && p.getData(Housy.BANK.get()) == 2 * cost
                        && level.isEmptyBlock(origin.offset(0, 0, 4)),
                "Expected warning without charge or placement");
        level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        var revised = Placement.attempt(p, house, origin, 1, false, warning.token());
        h.assertTrue(
                revised.token() != null
                        && revised.missing() == 2
                        && p.getData(Housy.BANK.get()) == 2 * cost,
                "Stale confirmation accepted");
        var result = Placement.attempt(p, house, origin, 1, false, revised.token());
        h.assertTrue(
                result.built() && result.missing() == 2 && p.getData(Housy.BANK.get()) == cost,
                "Partial build payment");
        h.assertTrue(
                level.getBlockEntity(chest) == box
                        && box.getItem(0).getCount() == 7
                        && level.getBlockState(stone).is(Blocks.STONE)
                        && level.getBlockState(inside).is(Blocks.GOLD_BLOCK)
                        && level.getBlockState(origin.offset(0, 0, 4))
                                .is(Blocks.STONE_BRICK_STAIRS),
                "Existing blocks damaged or clear cells missing");
        h.assertTrue(
                !Placement.attempt(p, house, origin, 1, false, revised.token()).built(),
                "Reused ticket");
        var full = Placement.attempt(p, house, origin, 1, false, null);
        h.assertTrue(
                !full.built() && full.token() == null && p.getData(Housy.BANK.get()) == cost,
                "Fully blocked structure charged");
        h.succeed();
    }

    @GameTest(template = "test")
    public static void collisionTransform(GameTestHelper h) {
        var mutable = new BlockPos.MutableBlockPos();
        var origin = new BlockPos(17, 70, -30);
        for (int i = 0; i < 4; i++)
            for (boolean mirror : new boolean[] {true, false}) {
                Placement.locate(mutable, origin, i, mirror, 3, 7, 9);
                var expected =
                        net.minecraft.world.level.levelgen.structure.templatesystem
                                .StructureTemplate.calculateRelativePosition(
                                Housy.settings(i, mirror), new BlockPos(3, 7, 9));
                h.assertTrue(
                        mutable.equals(origin.offset(expected)), "Collision transform mismatch");
            }
        h.succeed();
    }
}
