package dev.housy;

import static org.lwjgl.glfw.GLFW.*;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.*;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.client.event.*;

import java.io.*;
import java.util.*;

@EventBusSubscriber(modid = "housy", value = Dist.CLIENT)
public class Client {
    static final Minecraft mc = Minecraft.getInstance();
    static final String[] names = {
        "west", "east", "north", "south", "up", "down", "rotate", "mirror", "build", "cancel",
        "reset", "style"
    };
    static final int[] defaults = {
        GLFW_KEY_LEFT,
        GLFW_KEY_RIGHT,
        GLFW_KEY_UP,
        GLFW_KEY_DOWN,
        GLFW_KEY_PAGE_UP,
        GLFW_KEY_PAGE_DOWN,
        GLFW_KEY_R,
        GLFW_KEY_M,
        GLFW_KEY_ENTER,
        GLFW_KEY_X,
        GLFW_KEY_HOME,
        GLFW_KEY_V
    };
    static final List<KeyMapping> keys = new ArrayList<>();

    @EventBusSubscriber(modid = "housy", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class Bindings {
        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent event) {
            for (int i = 0; i < names.length; i++) {
                var key =
                        new KeyMapping(
                                "key.housy." + names[i], defaults[i], "key.categories.housy");
                keys.add(key);
                event.register(key);
            }
        }
    }

    record Voxel(int x, int y, int z, BlockState state) {}

    record Model(List<Voxel> blocks, ResourceLocation image, int width, int height) {}

    static final Map<String, Model> models = new HashMap<>();
    static final Set<String> pending = new HashSet<>();
    static final ByteArrayOutputStream incoming = new ByteArrayOutputStream();
    static ListTag houses = new ListTag(), staged = new ListTag();
    static int revision, rotation, percent = 100;
    static long bank, cash, legacyBank, highTierRatio = 9L;
    static boolean admin, moderate, canImport, canPrice, canRename, dedicated;
    static boolean usesBank = true, autoRate = true;
    static double currencyRate = 1.0, configuredRate = 1.0;
    static String currencyId = "emeralds",
            currencySetting = "auto",
            currencyName = "Emerald",
            currencyPlural = "emeralds",
            currencyIcon = "minecraft:emerald",
            lowTierItem = "minecraft:emerald",
            lowTierLabel = "Emeralds",
            highTierItem = "minecraft:emerald_block",
            highTierLabel = "Blocks",
            formattedBalance = "0",
            formattedCompactBalance = "0",
            formattedSaved = "0",
            formattedCarried = "0",
            formattedAvailable = "Available  0",
            insufficientText = "Need more emeralds";
    static ListTag currencyOptions = new ListTag();
    static int used;
    static int[] rules = Policy.DEFAULT.clone();

    static net.minecraft.world.item.ItemStack itemIcon(
            String id, net.minecraft.world.item.Item fallback) {
        var key = id == null || id.isEmpty() ? null : ResourceLocation.tryParse(id);
        var item =
                key != null && BuiltInRegistries.ITEM.containsKey(key)
                        ? BuiltInRegistries.ITEM.get(key)
                        : fallback;
        return item == null || item == net.minecraft.world.item.Items.AIR
                ? net.minecraft.world.item.ItemStack.EMPTY
                : new net.minecraft.world.item.ItemStack(item);
    }

    static void currency(CompoundTag t) {
        if (!t.contains("currencyId")) return;
        currencyId = t.getString("currencyId");
        currencySetting = t.getString("currencySetting");
        currencyName = t.getString("currencyName");
        currencyPlural = t.getString("currencyPlural");
        currencyIcon = t.getString("currencyIcon");
        usesBank = t.getBoolean("usesBank");
        legacyBank = t.getLong("legacyBank");
        lowTierItem = t.getString("lowTierItem");
        lowTierLabel = t.getString("lowTierLabel");
        highTierItem = t.getString("highTierItem");
        highTierLabel = t.getString("highTierLabel");
        highTierRatio = t.getLong("highTierRatio");
        formattedBalance = t.getString("formattedBalance");
        formattedCompactBalance = t.getString("formattedCompactBalance");
        formattedSaved = t.getString("formattedSaved");
        formattedCarried = t.getString("formattedCarried");
        formattedAvailable = t.getString("formattedAvailable");
        insufficientText = t.getString("insufficientText");
        currencyRate = t.getDouble("currencyRate");
        configuredRate = t.getDouble("configuredRate");
        autoRate = t.getBoolean("autoRate");
        if (t.contains("bank")) bank = t.getLong("bank");
        if (t.contains("cash")) cash = t.getLong("cash");
        if (t.contains("currencyOptions", 9)) currencyOptions = t.getList("currencyOptions", 10);
    }

    static void permissions(CompoundTag t) {
        rules = t.getIntArray("rules");
        moderate = t.getBoolean("moderate");
        canImport = t.getBoolean("import");
        canPrice = t.getBoolean("prices");
        canRename = t.getBoolean("rename");
        admin = moderate || canPrice || canRename;
        dedicated = t.getBoolean("dedicated");
        used = t.getInt("used");
        currency(t);
    }

    static CompoundTag selected;
    static BlockPos origin;
    static boolean mirrored, detailed;
    static final Miniature ghost = new Miniature();

    static void releasePreview() {
        Blueprint.release();
        ghost.close();
    }

    static void style() {
        if (selected != null && waitingUntil == 0 && mc.screen == null) {
            new UiSounds().click();
            mc.setScreen(new SiteScreen(null));
        }
    }

    static long sequence, waitingUntil;
    static final BitSet conflicts = new BitSet();
    static final Set<Integer> clientGlowing = new HashSet<>();
    static final List<net.minecraft.world.entity.LivingEntity> entityConflicts = new ArrayList<>();
    static String entitySummary = "";
    static BlockPos checked;
    static int checkedRotation;
    static boolean checkedMirror;
    static long nextScan;
    static int scanCursor;
    static final BitSet scanning = new BitSet();

    private static final java.lang.reflect.Method SET_SHARED_FLAG = resolveSetSharedFlag();

    private static java.lang.reflect.Method resolveSetSharedFlag() {
        try {
            return net.minecraftforge.fml.util.ObfuscationReflectionHelper.findMethod(
                    net.minecraft.world.entity.Entity.class, "m_20115_", int.class, boolean.class);
        } catch (Throwable ignored) {
            try {
                var m =
                        net.minecraft.world.entity.Entity.class.getDeclaredMethod(
                                "setSharedFlag", int.class, boolean.class);
                m.setAccessible(true);
                return m;
            } catch (ReflectiveOperationException ex) {
                return null;
            }
        }
    }

    private static void setClientGlow(net.minecraft.world.entity.Entity entity, boolean glowing) {
        if (SET_SHARED_FLAG == null) return;
        try {
            SET_SHARED_FLAG.invoke(entity, 6, glowing);
        } catch (ReflectiveOperationException ignored) {
        }
    }

    static void clearEntityGlow() {
        if (mc.level != null && !clientGlowing.isEmpty()) {
            for (int id : clientGlowing) {
                var e = mc.level.getEntity(id);
                if (e != null) setClientGlow(e, false);
            }
        }
        clientGlowing.clear();
        entityConflicts.clear();
        entitySummary = "";
    }

    static void clear() {
        waitingUntil = 0;
        checked = null;
        conflicts.clear();
        clearEntityGlow();
        if (mc.screen instanceof ObstructionScreen || mc.screen instanceof SiteScreen)
            mc.setScreen(null);
        releasePreview();
        selected = null;
        for (var m : models.values())
            if (m.image() != null) mc.getTextureManager().release(m.image());
        models.clear();
        pending.clear();
        houses = new ListTag();
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        clear();
    }

    static void request(String action, String id) {
        request(action, id, null, false);
    }

    static void request(String action, String id, UUID ticket) {
        request(action, id, ticket, false);
    }

    static void request(String action, String id, UUID ticket, boolean forceEntities) {
        var t = new CompoundTag();
        t.putString("action", action);
        t.putString("id", id);
        t.putInt("rev", revision);
        if (ticket != null && !action.equals("build")) t.putUUID("build", ticket);
        if (action.equals("build")) {
            t.putLong("request", ++sequence);
            if (ticket != null) t.putUUID("ticket", ticket);
            if (forceEntities) t.putBoolean("forceEntities", true);
            t.putLong("pos", origin.asLong());
            t.putInt("rotation", rotation);
            t.putBoolean("mirror", mirrored);
        }
        Housy.CHANNEL.sendToServer(new Housy.Request(t));
    }

    static void receive(CompoundTag tag) {
        switch (tag.getString("action")) {
            case "reviewResult" -> {
                var review = tag.getCompound("review");
                if (tag.contains("error")) {
                    if (!review.isEmpty()) {
                        var screen = new SiteScreen(review);
                        screen.error = tag.getString("error");
                        mc.setScreen(screen);
                    }
                    return;
                }
                boolean undo = tag.getBoolean("undo");
                if (undo && mc.player.isHolding(Housy.BOOK.get())) {
                    String id = review.getString("id");
                    for (int j = 0; j < houses.size(); j++) {
                        var m = houses.getCompound(j);
                        if (!id.equals(m.getString("id"))) continue;
                        start(m);
                        origin = BlockPos.of(review.getLong("pos"));
                        mirrored = review.getBoolean("mirror");
                        rotation = review.getInt("rotation");
                        if (!models.containsKey(id) && pending.add(id)) request("preview", id);
                        break;
                    }
                }
                mc.player.displayClientMessage(
                        net.minecraft.network.chat.Component.literal(
                                undo
                                        ? (review.getLong("cost") > 0
                                                ? (usesBank
                                                        ? "Undone • Refunded to bank"
                                                        : "Undone • Refunded")
                                                : "Build undone")
                                        : "Build kept • Undo closed"),
                        true);
            }
            case "placement" -> {
                if (selected == null
                        || tag.getInt("rev") != revision
                        || tag.getLong("request") != sequence) return;
                waitingUntil = 0;
                if (tag.hasUUID("ticket")) {
                    if (tag.contains("entityIds")) {
                        for (int eid : tag.getIntArray("entityIds")) clientGlowing.remove(eid);
                    }
                    if (mc.screen == null) mc.setScreen(new ObstructionScreen(tag));
                } else {
                    if (!tag.getCompound("review").isEmpty()) {
                        selected = null;
                        clearEntityGlow();
                        if (mc.screen == null)
                            mc.setScreen(new SiteScreen(tag.getCompound("review")));
                    }
                    mc.player.displayClientMessage(
                            net.minecraft.network.chat.Component.literal(tag.getString("message")),
                            true);
                }
            }
            case "favorite" -> {
                if (tag.getInt("rev") != revision) return;
                for (int i = 0; i < houses.size(); i++) {
                    var entry = houses.getCompound(i);
                    if (!entry.getString("id").equals(tag.getString("id"))) continue;
                    entry.putBoolean("favorite", tag.getBoolean("favorite"));
                    if (mc.screen instanceof BookScreen b
                            && b.tab == 0
                            && b.filter == HomeFilter.FAVORITES) b.addition();
                    break;
                }
            }
            case "addition" -> {
                if (tag.getInt("rev") != revision) return;
                used = tag.getInt("used");
                if (!tag.contains("entry")) return;
                var entry = tag.getCompound("entry");
                houses.removeIf(
                        v -> ((CompoundTag) v).getString("id").equals(entry.getString("id")));
                int at = 0;
                while (at < houses.size()
                        && houses.getCompound(at).getLong("price") <= entry.getLong("price")) at++;
                houses.add(at, entry);
                if (mc.screen instanceof BookScreen b) b.addition();
            }
            case "listPart" -> {
                if (tag.getBoolean("first")) staged.clear();
                staged.addAll(tag.getList("houses", 10));
            }
            case "list" -> {
                clear();
                revision = tag.getInt("rev");
                percent = tag.getInt("percent");
                permissions(tag);
                houses = tag.getBoolean("paged") ? staged : tag.getList("houses", 10);
                staged = new ListTag();
                if (mc.screen instanceof BookScreen old) mc.setScreen(new BookScreen(old));
            }
            case "funds", "open" -> {
                if (tag.contains("rules")) permissions(tag);
                else currency(tag);
                bank = tag.getLong("bank");
                cash = tag.getLong("cash");
                if (tag.getString("action").equals("open") && selected == null)
                    mc.setScreen(
                            tag.getCompound("review").isEmpty()
                                    ? new BookScreen()
                                    : new SiteScreen(tag.getCompound("review")));
            }
            case "priceResult" -> {
                if (mc.screen instanceof BookScreen b && admin) b.priceResult(tag);
            }
            case "result" -> {
                if (mc.screen instanceof BookScreen b) b.result(tag);
            }
            case "preview" -> {
                if (tag.getInt("rev") != revision) return;
                String id = tag.getString("id");
                if (tag.getBoolean("first")) incoming.reset();
                incoming.writeBytes(tag.getByteArray("data"));
                if (!tag.getBoolean("last")) return;
                pending.remove(id);
                try {
                    var decoded = decode(incoming.toByteArray(), tag.getBoolean("png"));
                    if (decoded.image() != null && models.containsKey(id))
                        decoded =
                                new Model(
                                        models.get(id).blocks(),
                                        decoded.image(),
                                        decoded.width(),
                                        decoded.height());
                    models.put(id, decoded);
                } catch (Exception ex) {
                    com.mojang.logging.LogUtils.getLogger().warn("Preview unavailable", ex);
                }
            }
        }
    }

    static Model decode(byte[] bytes, boolean png) throws IOException {
        var in = new ByteArrayInputStream(bytes);
        if (png) {
            var image = NativeImage.read(in);
            var texture = mc.getTextureManager().register("housy", new DynamicTexture(image));
            return new Model(List.of(), texture, image.getWidth(), image.getHeight());
        }
        var data = Housy.readPreview(in, new NbtAccounter(16L << 20));
        var palette = data.getList("palette", 10);
        var states = new BlockState[palette.size()];
        for (int i = 0; i < states.length; i++)
            states[i] =
                    NbtUtils.readBlockState(
                            BuiltInRegistries.BLOCK.asLookup(), palette.getCompound(i));
        var points = data.getIntArray("points");
        if ((points.length & 1) != 0) throw new IOException("Incomplete preview");
        for (int i = 1; i < points.length; i += 2)
            if (points[i] < 0 || points[i] >= states.length)
                throw new IOException("Invalid preview palette index");
        // Keep the packed preview in memory instead of a persistent object per voxel.
        List<Voxel> blocks =
                new java.util.AbstractList<>() {
                    public int size() {
                        return points.length / 2;
                    }

                    public Voxel get(int i) {
                        int pos = points[i * 2];
                        return new Voxel(
                                pos & 511, (pos >> 9) & 255, pos >>> 17, states[points[i * 2 + 1]]);
                    }
                };
        return new Model(blocks, null, 0, 0);
    }

    static BlockPos corner() {
        return StructureTemplate.transform(
                new BlockPos(
                        selected.getInt("w") - 1,
                        selected.getInt("h") - 1,
                        selected.getInt("l") - 1),
                Housy.settings(rotation, mirrored).getMirror(),
                net.minecraft.world.level.block.Rotation.values()[rotation],
                BlockPos.ZERO);
    }

    static BlockPos half() {
        var c = corner();
        return new BlockPos(c.getX() / 2, 0, c.getZ() / 2);
    }

    static void start(CompoundTag house) {
        mc.setScreen(null);
        selected = house;
        detailed = Housy.DETAILED.get();
        waitingUntil = 0;
        checked = null;
        conflicts.clear();
        mirrored = false;
        var face = mc.player.getDirection();
        rotation =
                switch (face) {
                    case SOUTH -> 0;
                    case WEST -> 1;
                    case NORTH -> 2;
                    default -> 3;
                };
        origin =
                mc.player
                        .blockPosition()
                        .relative(face, 3 + house.getInt("l") / 2)
                        .above(house.getInt("offset"))
                        .subtract(half());
    }

    static void confirm() {
        submit(null, false);
    }

    static void submit(UUID ticket) {
        submit(ticket, false);
    }

    static void submit(UUID ticket, boolean forceEntities) {
        if (selected == null || waitingUntil != 0 || mc.screen != null) return;
        waitingUntil = net.minecraft.Util.getMillis() + 10000;
        request("build", selected.getString("id"), ticket, forceEntities);
    }

    static void scanEntities() {
        if (selected == null || mc.level == null) {
            if (!clientGlowing.isEmpty() || !entityConflicts.isEmpty()) clearEntityGlow();
            return;
        }
        var box = Housy.bounds(origin, origin.offset(corner()));
        var inside = Placement.blockingEntities(mc.level, box);
        var nowIds = new HashSet<Integer>(inside.size());
        for (var e : inside) {
            int id = e.getId();
            nowIds.add(id);
            if (clientGlowing.contains(id)) {
                if (!e.isCurrentlyGlowing()) setClientGlow(e, true);
            } else if (!e.isCurrentlyGlowing()) {
                clientGlowing.add(id);
                setClientGlow(e, true);
            }
        }
        var it = clientGlowing.iterator();
        while (it.hasNext()) {
            int id = it.next();
            if (!nowIds.contains(id)) {
                var e = mc.level.getEntity(id);
                if (e != null) setClientGlow(e, false);
                it.remove();
            }
        }
        entityConflicts.clear();
        entityConflicts.addAll(inside);
        entitySummary = Placement.summarizeEntities(inside);
    }

    static void scanSite() {
        scanEntities();
        if (selected == null || mc.level == null) return;
        var model = models.get(selected.getString("id"));
        if (model == null) return;
        long now = mc.level.getGameTime();
        if (!origin.equals(checked) || rotation != checkedRotation || mirrored != checkedMirror) {
            checked = origin;
            checkedRotation = rotation;
            checkedMirror = mirrored;
            scanCursor = 0;
            nextScan = now;
            conflicts.clear();
        }
        if (now < nextScan) return;
        // Keep frame work bounded for very large imports. Publish only complete scans.
        if (scanCursor == 0) scanning.clear();
        var pos = new BlockPos.MutableBlockPos();
        var blocks = model.blocks();
        int end = Math.min(scanCursor + 32768, blocks.size());
        for (; scanCursor < end; scanCursor++) {
            var b = blocks.get(scanCursor);
            Placement.locate(pos, origin, rotation, mirrored, b.x(), b.y(), b.z());
            if (!mc.level.isOutsideBuildHeight(pos)
                    && mc.level.hasChunkAt(pos)
                    && Placement.occupied(mc.level, pos)) scanning.set(scanCursor);
        }
        if (scanCursor == blocks.size()) {
            conflicts.clear();
            conflicts.or(scanning);
            scanCursor = 0;
            nextScan = now + 5;
        }
    }

    static final int[] held = new int[6];

    @SubscribeEvent
    public static void tick(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if(event.phase!=net.minecraftforge.event.TickEvent.Phase.END)return;
        if (mc.player == null || !mc.player.isHolding(Housy.BOOK.get()) || !mc.player.isAlive())
            selected = null;
        if (selected == null && mc.screen instanceof ObstructionScreen) mc.setScreen(null);
        if (waitingUntil != 0 && net.minecraft.Util.getMillis() > waitingUntil) {
            waitingUntil = 0;
            selected = null;
        }
        if (selected == null && mc.screen instanceof SiteScreen s && s.info == null)
            mc.setScreen(null);
        if (selected == null && !(mc.screen instanceof BookScreen)) releasePreview();
        else if (!detailed && ghost.source != null) ghost.close();
        for (int i = 0; i < keys.size(); i++) {
            var binding = keys.get(i);
            boolean click = binding.consumeClick();
            while (binding
                    .consumeClick()) {} // ignore OS auto-repeat, including repeated confirm/rotate
            boolean ready = selected != null && mc.screen == null && waitingUntil == 0;
            if (i < 6) {
                held[i] = ready && binding.isDown() ? held[i] + 1 : 0;
                if (held[i] > 1) click = held[i] >= 8 && (held[i] - 8) % 3 == 0;
            }
            if (!ready || !click) continue;
            var center = origin.offset(half());
            switch (i) {
                case 0, 1, 2, 3 ->
                        origin =
                                origin.relative(
                                        Housy.movement(
                                                net.minecraft.core.Direction.fromYRot(
                                                        mc.gameRenderer.getMainCamera().getYRot()),
                                                i));
                case 4 -> origin = origin.above();
                case 5 -> origin = origin.below();
                case 6 -> {
                    rotation = (rotation + 1) % 4;
                    origin = center.subtract(half());
                }
                case 7 -> {
                    mirrored = !mirrored;
                    origin = center.subtract(half());
                }
                case 8 -> confirm();
                case 9 -> selected = null;
                case 10 -> start(selected);
                case 11 -> style();
            }
        }
        scanSite();
    }

    @SubscribeEvent
    public static void pause(ScreenEvent.Opening event) {
        if (selected != null && event.getNewScreen() instanceof PauseScreen) {
            event.setCanceled(true);
            selected = null;
        }
    }

    @SubscribeEvent
    public static void use(InputEvent.InteractionKeyMappingTriggered event) {
        if (selected != null && event.isUseItem()) {
            event.setCanceled(true);
            if (mc.player.isShiftKeyDown()) confirm();
            else style();
        }
    }

    static String key(int i) {
        return keys.get(i).getTranslatedKeyMessage().getString();
    }

    @SubscribeEvent
    public static void hint(RenderGuiEvent.Post event) {
        if (selected == null || mc.screen != null || mc.player == null) return;
        var g = event.getGuiGraphics();
        int y = Math.max(5, (g.guiHeight() - 128) / 2);
        int right = g.guiWidth() - 93;
        Cozy.wood(g, 4, y, 89, 112);
        Cozy.wood(g, right, y, 89, 112);
        Cozy.title(g, mc.font, "Move", 12, y + 8);
        Cozy.title(g, mc.font, "Build", right + 8, y + 8);
        String[] labels = {
            "Left",
            "Right",
            "Forward",
            "Back",
            "Raise",
            "Lower",
            "Rotate",
            "Mirror",
            "Build",
            "Cancel",
            "Recenter"
        };
        for (int i = 0; i < labels.length; i++) {
            int x = i < 6 ? 9 : right + 5, row = y + 22 + (i % 6) * 14;
            Cozy.well(g, x, row, 32, 12, Cozy.TEAL);
            String binding = key(i);
            if (i < 4 && binding.startsWith("key.keyboard."))
                binding = new String[] {"←", "→", "↑", "↓"}[i];
            if (binding.equals("Page Up")) binding = "PgUp";
            if (binding.equals("Page Down")) binding = "PgDn";
            Cozy.center(
                    g,
                    mc.font,
                    mc.font.plainSubstrByWidth(binding, 31),
                    x + 16,
                    row + 2,
                    Cozy.TEXT_LIGHT);
            Cozy.text(g, mc.font, labels[i], x + 35, row + 2, Cozy.CREAM_HI);
        }
        Cozy.center(
                g,
                mc.font,
                rotation * 90 + "°" + (mirrored ? " • mirrored" : ""),
                right + 44,
                y + 95,
                Cozy.GOLD_HI);
        String mode =
                detailed && selected.getInt("count") <= Miniature.LIMIT && !ghost.simple
                        ? "Detailed"
                        : "Blueprint";
        Cozy.wood(g, right, y + 115, 89, 21);
        Cozy.center(
                g,
                mc.font,
                mc.font.plainSubstrByWidth(key(11) + " • " + mode, 80),
                right + 44,
                y + 122,
                Cozy.CREAM_HI);
        var opposite = corner();
        String info =
                origin.toShortString()
                        + "   "
                        + (Math.abs(opposite.getX()) + 1)
                        + "×"
                        + selected.getInt("h")
                        + "×"
                        + (Math.abs(opposite.getZ()) + 1);
        g.drawCenteredString(
                mc.font,
                mc.font.plainSubstrByWidth(selected.getString("name"), g.guiWidth() - 20),
                g.guiWidth() / 2,
                5,
                Cozy.GOLD_HI);
        g.drawCenteredString(mc.font, info, g.guiWidth() / 2, 16, Cozy.CREAM_HI);
        int limit = rules[9];
        int distance =
                Placement.distance(
                        mc.player.position(),
                        Housy.bounds(origin, origin.offset(opposite)));
        int statusY = 27;
        if (distance * 4 >= limit * 3) {
            boolean far = distance > limit;
            String label =
                    far
                            ? Placement.rangeWarning(distance - limit)
                            : "Distance " + distance + " • Limit " + limit;
            int cx = g.guiWidth() / 2, span = mc.font.width(label) / 2 + 5;
            Cozy.round(g, cx - span, statusY, span * 2, 14, far ? Cozy.RED_LO : Cozy.TEAL_LO);
            Cozy.center(g, mc.font, label, cx, statusY + 3, far ? Cozy.CREAM_HI : Cozy.GOLD_HI);
            statusY += 16;
        }
        if (scanCursor > 0 && conflicts.isEmpty())
            g.drawCenteredString(
                    mc.font, "Checking site…", g.guiWidth() / 2, statusY + 2, Cozy.GOLD_HI);
        if (!conflicts.isEmpty()) {
            int n = conflicts.cardinality();
            String warning =
                    n
                            + " blocked • "
                            + (rules[8] == 0 || n == selected.getInt("count")
                                    ? "Move house"
                                    : "Partial build");
            int cx = g.guiWidth() / 2, span = mc.font.width(warning) / 2 + 5;
            Cozy.round(g, cx - span, statusY, span * 2, 14, Cozy.RED_LO);
            Cozy.center(g, mc.font, warning, cx, statusY + 3, Cozy.CREAM_HI);
            statusY += 16;
        }
        if (!entitySummary.isEmpty()) {
            int entityMode = rules.length > 10 ? rules[10] : 0;
            String suffix =
                    entityMode == 0
                            ? " • Will nudge outside"
                            : entityMode == 1 ? " • Confirm to build" : " • May suffocate or die!";
            int maxW = Math.max(120, g.guiWidth() - 200);
            String label = mc.font.plainSubstrByWidth(entitySummary + suffix, maxW);
            int cx = g.guiWidth() / 2, span = mc.font.width(label) / 2 + 5;
            Cozy.round(
                    g,
                    cx - span,
                    statusY,
                    span * 2,
                    14,
                    entityMode == 0 ? Cozy.GOLD_LO : Cozy.RED_LO);
            Cozy.center(g, mc.font, label, cx, statusY + 3, Cozy.CREAM_HI);
        }
    }

    @SubscribeEvent
    public static void outline(RenderLevelStageEvent event) {
        if (selected == null
                || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var stack = event.getPoseStack();
        var camera = event.getCamera().getPosition();
        stack.pushPose();
        stack.translate(
                origin.getX() - camera.x, origin.getY() - camera.y, origin.getZ() - camera.z);
        int w = selected.getInt("w"), h = selected.getInt("h"), l = selected.getInt("l");
        var model = models.get(selected.getString("id"));
        if (model != null) {
            boolean textured = detailed && model.blocks().size() <= Miniature.LIMIT;
            if (textured) {
                ghost.prepare(model);
                textured = !ghost.simple;
            }
            if (!textured) Blueprint.prepare(model.blocks(), w, h, l);
            var view = new org.joml.Matrix4f(stack.last().pose());
            view.translate(.5f, 0, .5f)
                    .rotateY((float) (-rotation * Math.PI / 2))
                    .scale(mirrored ? -1 : 1, 1, 1)
                    .translate(-.5f, 0, -.5f);
            if (textured) ghost.draw(view, event.getProjectionMatrix(), true);
            else Blueprint.draw(view, event.getProjectionMatrix());
            Blueprint.markBlocked(
                    model.blocks(), conflicts, w, h, l, view, event.getProjectionMatrix());
        }
        var buffers = mc.renderBuffers().bufferSource();
        var lines = buffers.getBuffer(RenderType.lines());
        LevelRenderer.renderLineBox(
                stack,
                lines,
                Housy.bounds(BlockPos.ZERO, corner()),
                0.2f,
                1f,
                0.76f,
                0.9f);
        if (!entityConflicts.isEmpty()) {
            float pt = event.getPartialTick();
            int entityMode = rules.length > 10 ? rules[10] : 0;
            float cr = 1f,
                    cg = entityMode == 0 ? 0.78f : 0.30f,
                    cb = entityMode == 0 ? 0.18f : 0.24f;
            for (var e : entityConflicts) {
                if (!e.isAlive() || e.isRemoved()) continue;
                double dx = net.minecraft.util.Mth.lerp(pt, e.xo, e.getX()) - e.getX();
                double dy = net.minecraft.util.Mth.lerp(pt, e.yo, e.getY()) - e.getY();
                double dz = net.minecraft.util.Mth.lerp(pt, e.zo, e.getZ()) - e.getZ();
                var box =
                        e.getBoundingBox()
                                .move(dx - origin.getX(), dy - origin.getY(), dz - origin.getZ())
                                .inflate(0.03);
                LevelRenderer.renderLineBox(stack, lines, box, cr, cg, cb, 0.95f);
            }
        }
        LevelRenderer.renderLineBox(stack, lines, new AABB(BlockPos.ZERO), 1f, 0.72f, 0.19f, 1f);
        // Gold marker at the midpoint of the template's local north edge.
        stack.pushPose();
        stack.translate(.5f, 0, .5f);
        stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-90 * rotation));
        stack.translate((mirrored ? -1 : 1) * (w - 1) * .5f, 0, -.5f);
        LevelRenderer.renderLineBox(
                stack, lines, new AABB(-.16, .04, -2, .16, .26, 0), 1f, .74f, .1f, 1f);
        for (int i = 0; i < 4; i++) {
            double a = .8 - .19 * i;
            LevelRenderer.renderLineBox(
                    stack,
                    lines,
                    new AABB(-a, .04, -2.25 - .25 * i, a, .26, -2 - .25 * i),
                    1f,
                    .74f,
                    .1f,
                    1f);
        }
        stack.popPose();
        buffers.endBatch(RenderType.lines());
        stack.popPose();
    }
}
