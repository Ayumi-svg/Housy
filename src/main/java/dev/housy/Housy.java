package dev.housy;

import com.mojang.serialization.Codec;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;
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
    static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, "housy");
    static final Supplier<SoundEvent> HOVER =
            SOUNDS.register("ui.hover", SoundEvent::createVariableRangeEvent);
    static final Supplier<SoundEvent> CLICK =
            SOUNDS.register("ui.click", SoundEvent::createVariableRangeEvent);
    static final Supplier<SoundEvent> FAVORITE =
            SOUNDS.register("ui.favorite", SoundEvent::createVariableRangeEvent);
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("housy");
    static final Supplier<Item> BOOK =
            ITEMS.register(
                    "house_catalogue",
                    () ->
                            new Item(new Item.Properties().stacksTo(1)) {
                                @Override
                                public InteractionResultHolder<ItemStack> use(
                                        Level level, Player player, InteractionHand hand) {
                                    if (player instanceof ServerPlayer p) {
                                        if (roles.getOrDefault(p, false) != Imports.allowed(p))
                                            sync(p);
                                        funds(p, "open");
                                    }
                                    return InteractionResultHolder.sidedSuccess(
                                            player.getItemInHand(hand), level.isClientSide);
                                }
                            });
    static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, "housy");
    static final Supplier<AttachmentType<CompoundTag>> REVIEW =
            TYPES.register(
                    "review",
                    () ->
                            AttachmentType.builder(() -> new CompoundTag())
                                    .serialize(CompoundTag.CODEC)
                                    .copyOnDeath()
                                    .build());
    static final Supplier<AttachmentType<Long>> BANK =
            TYPES.register(
                    "bank",
                    () ->
                            AttachmentType.builder(() -> 0L)
                                    .serialize(Codec.LONG)
                                    .copyOnDeath()
                                    .build());
    static final Supplier<AttachmentType<CompoundTag>> BANKS =
            TYPES.register(
                    "banks",
                    () ->
                            AttachmentType.builder(() -> new CompoundTag())
                                    .serialize(CompoundTag.CODEC)
                                    .copyOnDeath()
                                    .build());
    static final Supplier<AttachmentType<Set<String>>> FAVORITES =
            TYPES.register(
                    "favorites",
                    () ->
                            AttachmentType.builder(() -> Set.<String>of())
                                    .serialize(
                                            Codec.STRING.listOf().xmap(Set::copyOf, List::copyOf))
                                    .copyOnDeath()
                                    .build());

    static boolean favorite(ServerPlayer p, String id, boolean save) {
        if (!Catalogue.houses.containsKey(id) || !Imports.visible(p, id, false)) return false;
        var current = p.getData(FAVORITES.get());
        if (current.contains(id) != save) {
            var next = new HashSet<>(current);
            if (save) next.add(id);
            else next.remove(id);
            p.setData(FAVORITES.get(), Set.copyOf(next));
        }
        return true;
    }

    static final ModConfigSpec.Builder CLIENT_CONFIG = new ModConfigSpec.Builder();
    static final ModConfigSpec.BooleanValue DETAILED =
            CLIENT_CONFIG.define("detailedPreview", false);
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
        SOUNDS.register(bus);
        bus.addListener(
                (net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent e) -> {
                    if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) e.accept(BOOK.get());
                });
        TYPES.register(bus);
        Policy.init();
        CurrencyManager.init();
        container.registerConfig(ModConfig.Type.CLIENT, CLIENT_CONFIG.build());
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
                                                                .requires(
                                                                        s ->
                                                                                s.getEntity()
                                                                                                instanceof
                                                                                                ServerPlayer
                                                                                                                p
                                                                                        ? Policy
                                                                                                .permits(
                                                                                                        p,
                                                                                                        3)
                                                                                        : s
                                                                                                .hasPermission(
                                                                                                        2))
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
        var reg = event.registrar("10");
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

    static final Map<ServerPlayer, Boolean> roles = new WeakHashMap<>();

    static void sync(ServerPlayer p) {
        roles.put(p, Imports.allowed(p));
        sent.remove(p);
        var tag = message("list");
        var list = new ListTag();
        Currency activeCurrency = CurrencyManager.active();
        Catalogue.houses.values().stream()
                .map(Catalogue.House::meta)
                .filter(m -> Imports.visible(p, m.getString("id"), true))
                .sorted(Comparator.comparingLong(m -> m.getLong("price")))
                .forEach(
                        m -> {
                            var copy = m.copy();
                            long autoPrice = FixedPrices.automatic(m);
                            copy.putLong("automatic", autoPrice);
                            copy.putString("formattedPrice", activeCurrency.format(m.getLong("price")));
                            copy.putString("formattedAuto", activeCurrency.format(autoPrice));
                            Imports.describe(p, copy);
                            list.add(copy);
                        });
        Policy.describe(p, tag);
        if (list.size() <= 128) tag.put("houses", list);
        else {
            for (int first = 0; first < list.size(); first += 128) {
                var part = message("listPart");
                var items = new ListTag();
                items.addAll(list.subList(first, Math.min(first + 128, list.size())));
                part.put("houses", items);
                part.putBoolean("first", first == 0);
                send(p, part);
            }
            tag.putBoolean("paged", true);
        }
        tag.putInt("percent", PERCENT.get());
        send(p, tag);
        funds(p, "funds");
    }

    static void funds(ServerPlayer p, String action) {
        var tag = message(action);
        if (action.equals("open")) {
            Policy.describe(p, tag);
            tag.put("review", BuildReview.summary(p));
        } else {
            CurrencyManager.describe(p, tag);
        }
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
        if (action.equals("favorite") || action.equals("unfavorite")) {
            boolean save = action.equals("favorite");
            if (favorite(p, id, save)) {
                var reply = message("favorite");
                reply.putString("id", id);
                reply.putBoolean("favorite", save);
                send(p, reply);
            }
            return;
        }
        if (action.equals("seen")) {
            Imports.seen(p, id);
            return;
        }
        if (action.equals("preview")) {
            if (!Imports.visible(p, id, true)) return;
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
            case "settings" -> {
                String cur = tag.contains("currencyId") ? tag.getString("currencyId") : null;
                double rate = tag.contains("currencyRate") ? tag.getDouble("currencyRate") : -1;
                Boolean auto = tag.contains("autoRate") ? tag.getBoolean("autoRate") : null;
                if (Policy.save(p, tag.getIntArray("rules"), cur, rate, auto)) {
                    Imports.refresh(p.serverLevel().getServer());
                    p.serverLevel()
                            .getServer()
                            .getPlayerList()
                            .getPlayers()
                            .forEach(
                                    q -> p.serverLevel().getServer().getCommands().sendCommands(q));
                    p.sendSystemMessage(Component.literal("Housy • Settings saved"));
                }
                return;
            }
            case "approve", "remove" -> {
                Imports.moderate(p, id, action.equals("approve"));
                return;
            }
            case "fixed", "automatic", "rename", "resetName" -> {
                FixedPrices.handle(p, tag);
                return;
            }
            case "prices" -> {
                int value = tag.getInt("percent");
                if (!Policy.permits(p, 2) || value < 25 || value > 200 || value == PERCENT.get())
                    return;
                PERCENT.set(value);
                PERCENT.save();
                Catalogue.repriceAll();
                Catalogue.revision++;
                p.serverLevel().getServer().getPlayerList().getPlayers().forEach(Housy::sync);
                p.sendSystemMessage(Component.literal("Housy prices set to " + value + "%"));
                return;
            }
            case "deposit" -> {
                Currency c = CurrencyManager.active();
                if (c.usesHousyBank()) c.depositAll(p);
            }
            case "blocks", "emeralds" -> {
                Currency c = CurrencyManager.active();
                boolean high = action.equals("blocks");
                if (c.usesHousyBank()) c.withdraw(p, high);
                else if (p.getData(BANK.get()) > 0) CurrencyManager.emeralds().withdraw(p, high);
            }
            case "undo", "keep" -> {
                if (!tag.hasUUID("build")) return;
                var before = BuildReview.summary(p);
                var error = BuildReview.resolve(p, tag.getUUID("build"), action.equals("undo"));
                var response = message("reviewResult");
                response.put("review", before);
                response.putBoolean("undo", action.equals("undo"));
                if (error != null) response.putString("error", error);
                send(p, response);
            }
            case "build" -> {
                if (house == null || !tag.contains("pos", 4)) return;
                var result =
                        Placement.attempt(
                                p,
                                house,
                                BlockPos.of(tag.getLong("pos")),
                                tag.getInt("rotation"),
                                tag.getBoolean("mirror"),
                                tag.hasUUID("ticket") ? tag.getUUID("ticket") : null,
                                tag.getBoolean("forceEntities"));
                var reply = message("placement");
                reply.putString("message", result.message());
                reply.putBoolean("built", result.built());
                reply.put("review", BuildReview.summary(p));
                reply.putLong("request", tag.getLong("request"));
                if (result.token() != null) {
                    reply.putUUID("ticket", result.token());
                    reply.putInt("missing", result.missing());
                    if (!result.entities().isEmpty()) {
                        reply.putString("entities", result.entities());
                        reply.putIntArray("entityIds", result.entityIds());
                    }
                    long cost = Policy.free(p) ? 0L : house.meta().getLong("price");
                    reply.putLong("cost", cost);
                    reply.putString(
                            "formattedCost",
                            cost == 0 ? "Free" : CurrencyManager.active().format(cost));
                }
                send(p, reply);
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
        return Placement.attempt(p, house, origin, rotation, mirror, null).message();
    }
}
