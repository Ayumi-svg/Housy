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
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.*;
import java.util.*;

@EventBusSubscriber(modid = "housy", value = Dist.CLIENT)
public class Client {
    static final Minecraft mc = Minecraft.getInstance();
    static final String[] names = {
        "west", "east", "north", "south", "up", "down", "rotate", "mirror", "build", "cancel",
        "reset"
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
        GLFW_KEY_HOME
    };
    static final List<KeyMapping> keys = new ArrayList<>();

    @EventBusSubscriber(modid = "housy", value = Dist.CLIENT)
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
    static ListTag houses = new ListTag();
    static int revision, rotation, percent = 100;
    static long bank, cash;
    static boolean admin;
    static CompoundTag selected;
    static BlockPos origin;
    static boolean mirrored;

    static void clear() {
        Blueprint.release();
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
        var t = new CompoundTag();
        t.putString("action", action);
        t.putString("id", id);
        t.putInt("rev", revision);
        if (action.equals("build")) {
            t.putLong("pos", origin.asLong());
            t.putInt("rotation", rotation);
            t.putBoolean("mirror", mirrored);
        }
        PacketDistributor.sendToServer(new Housy.Request(t));
    }

    static void receive(CompoundTag tag) {
        switch (tag.getString("action")) {
            case "list" -> {
                clear();
                revision = tag.getInt("rev");
                percent = tag.getInt("percent");
                houses = tag.getList("houses", 10);
                if (mc.screen instanceof BookScreen) mc.setScreen(new BookScreen());
            }
            case "funds", "open" -> {
                admin = tag.getBoolean("admin");
                bank = tag.getLong("bank");
                cash = tag.getLong("cash");
                if (tag.getString("action").equals("open") && selected == null)
                    mc.setScreen(new BookScreen());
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
        var data = NbtIo.readCompressed(in, NbtAccounter.create(16L << 20));
        var palette = data.getList("palette", 10);
        var states = new BlockState[palette.size()];
        for (int i = 0; i < states.length; i++)
            states[i] =
                    NbtUtils.readBlockState(
                            BuiltInRegistries.BLOCK.asLookup(), palette.getCompound(i));
        var points = data.getIntArray("points");
        var blocks = new ArrayList<Voxel>();
        for (int i = 0; i < points.length; i += 2) {
            int pos = points[i];
            blocks.add(new Voxel(pos & 255, (pos >> 8) & 255, pos >> 16, states[points[i + 1]]));
        }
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
        request("build", selected.getString("id"));
        selected = null;
    }

    static final int[] held = new int[6];

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (mc.player == null || !mc.player.isHolding(Housy.BOOK.get()) || !mc.player.isAlive())
            selected = null;
        if (selected == null && !(mc.screen instanceof BookScreen)) Blueprint.release();
        for (int i = 0; i < keys.size(); i++) {
            var binding = keys.get(i);
            boolean click = binding.consumeClick();
            while (binding
                    .consumeClick()) {} // ignore OS auto-repeat, including repeated confirm/rotate
            boolean ready = selected != null && mc.screen == null;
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
            }
        }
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
        }
    }

    static String key(int i) {
        return keys.get(i).getTranslatedKeyMessage().getString();
    }

    @SubscribeEvent
    public static void hint(RenderGuiEvent.Post event) {
        if (selected == null) return;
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
        String info =
                origin.toShortString()
                        + "   "
                        + (Math.abs(corner().getX()) + 1)
                        + "×"
                        + selected.getInt("h")
                        + "×"
                        + (Math.abs(corner().getZ()) + 1);
        g.drawCenteredString(
                mc.font,
                mc.font.plainSubstrByWidth(selected.getString("name"), g.guiWidth() - 20),
                g.guiWidth() / 2,
                5,
                Cozy.GOLD_HI);
        g.drawCenteredString(mc.font, info, g.guiWidth() / 2, 16, Cozy.CREAM_HI);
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
            Blueprint.prepare(model.blocks(), w, h, l);
            var view = new org.joml.Matrix4f(event.getModelViewMatrix()).mul(stack.last().pose());
            view.translate(.5f, 0, .5f)
                    .rotateY((float) (-rotation * Math.PI / 2))
                    .scale(mirrored ? -1 : 1, 1, 1)
                    .translate(-.5f, 0, -.5f);
            Blueprint.draw(view, event.getProjectionMatrix());
        }
        var buffers = mc.renderBuffers().bufferSource();
        var lines = buffers.getBuffer(RenderType.lines());
        LevelRenderer.renderLineBox(
                stack,
                lines,
                AABB.encapsulatingFullBlocks(BlockPos.ZERO, corner()),
                0.2f,
                1f,
                0.76f,
                0.9f);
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
