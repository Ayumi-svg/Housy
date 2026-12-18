package dev.housy;

import com.mojang.serialization.Codec;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.*;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.*;

import java.util.*;
import java.util.function.Supplier;

@Mod("housy")
public class Housy {
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("housy");
    static final Supplier<Item> BOOK =
            ITEMS.register(
                    "house_catalogue",
                    () ->
                            new Item(new Item.Properties().stacksTo(1)) {
                                @Override
                                public InteractionResultHolder<ItemStack> use(
                                        Level level, Player player, InteractionHand hand) {
                                    if (player instanceof ServerPlayer p) funds(p, "open");
                                    return InteractionResultHolder.sidedSuccess(
                                            player.getItemInHand(hand), level.isClientSide);
                                }
                            });
    static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, "housy");
    static final Supplier<AttachmentType<Long>> BANK =
            TYPES.register(
                    "bank",
                    () ->
                            AttachmentType.builder(() -> 0L)
                                    .serialize(Codec.LONG)
                                    .copyOnDeath()
                                    .build());
    static final ModConfigSpec.Builder CONFIG = new ModConfigSpec.Builder();
    static final ModConfigSpec.DoubleValue BASE =
            CONFIG.defineInRange("basePrice", 500d, 1, 1000000);
    static final ModConfigSpec.DoubleValue FOOT =
            CONFIG.defineInRange("footprintWeight", 1d, 0, 100);
    static final ModConfigSpec.DoubleValue VOL =
            CONFIG.defineInRange("volumeWeight", 0.02d, 0, 100);
    static final ModConfigSpec.DoubleValue POWER = CONFIG.defineInRange("exponent", 1.4d, 0.1, 4);
    static final ModConfigSpec.IntValue PERCENT =
            CONFIG.defineInRange("pricePercent", 100, 25, 200);
    static final ModConfigSpec.IntValue RANGE = CONFIG.defineInRange("placementRange", 48, 4, 128);

    record Request(CompoundTag tag) implements CustomPacketPayload {
        static final Type<Request> ID = new Type<>(ResourceLocation.parse("housy:request"));

        public Type<Request> type() {
            return ID;
        }
    }

    record Reply(CompoundTag tag) implements CustomPacketPayload {
        static final Type<Reply> ID = new Type<>(ResourceLocation.parse("housy:reply"));

        public Type<Reply> type() {
            return ID;
        }
    }

    public Housy(IEventBus bus, ModContainer container) {
        ITEMS.register(bus);
        bus.addListener(
                (net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent e) -> {
                    if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) e.accept(BOOK.get());
                });
        TYPES.register(bus);
        container.registerConfig(ModConfig.Type.SERVER, CONFIG.build());
        bus.addListener(Housy::packets);
        var events = NeoForge.EVENT_BUS;
        events.addListener((ServerStartedEvent e) -> Catalogue.scan(e.getServer()));
        events.addListener(
                (PlayerEvent.PlayerLoggedInEvent e) -> sync((ServerPlayer) e.getEntity()));
        events.addListener(
                (RegisterCommandsEvent e) ->
                        e.getDispatcher()
                                .register(
                                        Commands.literal("housy")
                                                .then(
                                                        Commands.literal("reload")
                                                                .requires(s -> s.hasPermission(2))
                                                                .executes(
                                                                        ctx -> {
                                                                            var server =
                                                                                    ctx.getSource()
                                                                                            .getServer();
                                                                            Catalogue.scan(server);
                                                                            server.getPlayerList()
                                                                                    .getPlayers()
                                                                                    .forEach(
                                                                                            Housy
                                                                                                    ::sync);
                                                                            ctx.getSource()
                                                                                    .sendSuccess(
                                                                                            () ->
                                                                                                    Component
                                                                                                            .literal(
                                                                                                                    "Loaded"
                                                                                                                        + " "
                                                                                                                            + Catalogue
                                                                                                                                    .houses
                                                                                                                                    .size()
                                                                                                                            + " houses"),
                                                                                            true);
                                                                            return 1;
                                                                        }))));
    }

    static void packets(RegisterPayloadHandlersEvent event) {
        var reg = event.registrar("5");
        reg.playToServer(
                Request.ID,
                StreamCodec.composite(ByteBufCodecs.COMPOUND_TAG, Request::tag, Request::new),
                (msg, ctx) -> handle((ServerPlayer) ctx.player(), msg.tag()));
        reg.playToClient(
                Reply.ID,
                StreamCodec.composite(ByteBufCodecs.COMPOUND_TAG, Reply::tag, Reply::new),
                (msg, ctx) -> Client.receive(msg.tag()));
    }

    static CompoundTag message(String action) {
        var t = new CompoundTag();
        t.putString("action", action);
        t.putInt("rev", Catalogue.revision);
        return t;
    }

    static void send(ServerPlayer p, CompoundTag t) {
        PacketDistributor.sendToPlayer(p, new Reply(t));
    }

    static final Map<ServerPlayer, Set<String>> sent = new WeakHashMap<>();

    static void sync(ServerPlayer p) {
        sent.remove(p);
        var tag = message("list");
        var list = new ListTag();
        Catalogue.houses.values().stream()
                .map(Catalogue.House::meta)
                .sorted(Comparator.comparingInt(m -> m.getInt("price")))
                .forEach(
                        m -> {
                            var copy = m.copy();
                            copy.putInt("automatic", FixedPrices.automatic(m));
                            list.add(copy);
                        });
        tag.put("houses", list);
        tag.putInt("percent", PERCENT.get());
        send(p, tag);
        funds(p, "funds");
    }

    static void funds(ServerPlayer p, String action) {
        var tag = message(action);
        tag.putBoolean("admin", Imports.allowed(p));
        tag.putLong("bank", p.getData(BANK.get()));
        tag.putLong("cash", new Wallet(p).cash());
        send(p, tag);
    }

    static final Map<ServerPlayer, Long> last = new WeakHashMap<>();

    static void handle(ServerPlayer p, CompoundTag tag) {
        if (!p.isAlive()
                || p.isSpectator()
                || !p.isHolding(BOOK.get())
                || p.containerMenu != p.inventoryMenu) return;
        if (tag.getInt("rev") != Catalogue.revision) return;
        String action = tag.getString("action");
        String id = tag.getString("id");
        var house = Catalogue.houses.get(id);
        if (action.equals("import")) {
            Imports.receive(p, tag);
            return;
        }
        if (action.equals("preview")) {
            if (house == null || !sent.computeIfAbsent(p, k -> new HashSet<>()).add(id)) return;
            for (var data :
                    house.png() == null
                            ? new byte[][] {house.preview()}
                            : new byte[][] {house.preview(), house.png()}) {
                for (int start = 0; start < data.length; start += 500000) {
                    var part = message("preview");
                    part.putString("id", id);
                    part.putBoolean("png", data == house.png());
                    part.putBoolean("first", start == 0);
                    part.putBoolean("last", start + 500000 >= data.length);
                    part.putByteArray(
                            "data",
                            Arrays.copyOfRange(data, start, Math.min(start + 500000, data.length)));
                    send(p, part);
                }
            }
            return;
        }
        long tick = p.serverLevel().getGameTime();
        if (last.getOrDefault(p, -1L) == tick) return;
        last.put(p, tick);
        switch (action) {
            case "fixed", "automatic", "rename", "resetName" -> {
                FixedPrices.handle(p, tag);
                return;
            }
            case "prices" -> {
                int value = tag.getInt("percent");
                if (!Imports.allowed(p) || value < 25 || value > 200 || value == PERCENT.get())
                    return;
                PERCENT.set(value);
                PERCENT.save();
                for (var entry : Catalogue.houses.values()) {
                    var m = entry.meta();
                    if (m.getBoolean("fixed")) continue;
                    int cost =
                            Catalogue.price(
                                    m.getInt("w"), m.getInt("h"), m.getInt("l"), m.getInt("count"));
                    m.putInt("price", cost);
                    m.putString("tier", Catalogue.tier(cost));
                }
                Catalogue.revision++;
                p.serverLevel().getServer().getPlayerList().getPlayers().forEach(Housy::sync);
                p.sendSystemMessage(Component.literal("Housy prices set to " + value + "%"));
                return;
            }
            case "deposit" -> new Wallet(p).deposit();
            case "blocks", "emeralds" -> new Wallet(p).withdraw(action.equals("blocks"));
            case "build" -> {
                if (house == null || !tag.contains("pos", 4)) return;
                String result =
                        build(
                                p,
                                house,
                                BlockPos.of(tag.getLong("pos")),
                                tag.getInt("rotation"),
                                tag.getBoolean("mirror"));
                p.displayClientMessage(Component.literal(result), true);
            }
            default -> {
                return;
            }
        }
        funds(p, "funds");
    }

    static net.minecraft.core.Direction movement(net.minecraft.core.Direction forward, int i) {
        return switch (i) {
            case 0 -> forward.getCounterClockWise();
            case 1 -> forward.getClockWise();
            case 2 -> forward;
            default -> forward.getOpposite();
        };
    }

    static StructurePlaceSettings settings(int rotation, boolean mirror) {
        return new StructurePlaceSettings()
                .setRotation(Rotation.values()[rotation])
                .setMirror(mirror ? Mirror.FRONT_BACK : Mirror.NONE)
                .setIgnoreEntities(true);
    }

    static String build(
            ServerPlayer p, Catalogue.House house, BlockPos origin, int rotation, boolean mirror) {
        var level = p.serverLevel();
        if (!p.mayBuild()
                || rotation < 0
                || rotation > 3
                || !p.blockPosition().closerThan(origin, RANGE.get())) return "Outside build range";
        var settings = settings(rotation, mirror);
        var bounds = house.template().getBoundingBox(settings, origin);
        if (bounds.minY() < level.getMinBuildHeight()
                || bounds.maxY() >= level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(AABB.of(bounds))
                || !level.hasChunksAt(bounds.minX(), bounds.minZ(), bounds.maxX(), bounds.maxZ()))
            return "Outside loaded build area";
        if (!level.getEntitiesOfClass(
                        net.minecraft.world.entity.LivingEntity.class,
                        AABB.of(bounds),
                        e -> !e.isSpectator())
                .isEmpty()) return "Move players and mobs out of the build area";
        for (var pos :
                BlockPos.betweenClosed(
                        bounds.minX(),
                        bounds.minY(),
                        bounds.minZ(),
                        bounds.maxX(),
                        bounds.maxY(),
                        bounds.maxZ())) {
            var state = level.getBlockState(pos);
            if (!level.mayInteract(p, pos)
                    || !state.canBeReplaced()
                    || !state.getFluidState().isEmpty()
                    || state.hasBlockEntity())
                return "Blocked or protected at " + pos.toShortString();
        }
        int price = house.meta().getInt("price");
        boolean free = p.isCreative();
        if (!free && !new Wallet(p).pay(price)) return "Insufficient emeralds";
        if (house.template().placeInWorld(level, origin, origin, settings, level.random, 2))
            return "Built " + house.meta().getString("name");
        if (free) return "Placement failed";
        p.setData(BANK.get(), p.getData(BANK.get()) + price);
        return "Placement failed. Refunded to bank.";
    }
}
