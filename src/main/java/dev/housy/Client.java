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
        "west", "east", "north", "south", "up", "down", "rotate", "mirror", "build", "cancel"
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
        GLFW_KEY_X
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
    static int revision, rotation;
    static long bank, cash;
    static boolean admin;
    static CompoundTag selected;
    static BlockPos origin;
    static boolean mirrored;

    static void clear() {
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
                    models.put(id, decode(incoming.toByteArray(), tag.getBoolean("png")));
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

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (mc.player == null || !mc.player.isHolding(Housy.BOOK.get()) || !mc.player.isAlive())
            selected = null;
        for (int i = 0; i < keys.size(); i++)
            while (keys.get(i).consumeClick()) {
                if (selected == null || mc.screen != null) continue;
                var center = origin.offset(half());
                switch (i) {
                    case 0 -> origin = origin.west();
                    case 1 -> origin = origin.east();
                    case 2 -> origin = origin.north();
                    case 3 -> origin = origin.south();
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
        int x = g.guiWidth() / 2;
        g.drawCenteredString(
                mc.font,
                selected.getString("name")
                        + "  "
                        + origin.toShortString()
                        + "  "
                        + rotation * 90
                        + "°"
                        + (mirrored ? "  Mirrored" : ""),
                x,
                8,
                0x71ffce);
        g.drawCenteredString(
                mc.font,
                key(0)
                        + "/"
                        + key(1)
                        + " X   "
                        + key(2)
                        + "/"
                        + key(3)
                        + " Z   "
                        + key(4)
                        + "/"
                        + key(5)
                        + " Y   "
                        + key(6)
                        + " Rotate   "
                        + key(7)
                        + " Mirror",
                x,
                20,
                0xffffff);
        g.drawCenteredString(
                mc.font,
                key(8) + " or Shift + Use to build   Esc / " + key(9) + " cancel",
                x,
                32,
                0xffffff);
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
        buffers.endBatch(RenderType.lines());
        stack.popPose();
    }
}
