package dev.housy;

import com.mojang.serialization.Codec;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.common.*;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.registries.*;

import java.util.*;
import java.util.function.Supplier;

@Mod("housy")
public class Housy {
    static net.minecraft.world.phys.AABB bounds(BlockPos a,BlockPos b) {
        return new net.minecraft.world.phys.AABB(a).minmax(new net.minecraft.world.phys.AABB(b));
    }
    static CompoundTag readPreview(java.io.InputStream in,net.minecraft.nbt.NbtAccounter budget) throws java.io.IOException {
        try(var input=new java.io.DataInputStream(new java.util.zip.GZIPInputStream(in))){
            return net.minecraft.nbt.NbtIo.read(input,budget);
        }
    }
    static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, "housy");
    static final Supplier<SoundEvent> HOVER =
            SOUNDS.register("ui.hover", ()->SoundEvent.createVariableRangeEvent(new ResourceLocation("housy","ui.hover")));
    static final Supplier<SoundEvent> CLICK =
            SOUNDS.register("ui.click", ()->SoundEvent.createVariableRangeEvent(new ResourceLocation("housy","ui.click")));
    static final Supplier<SoundEvent> FAVORITE =
            SOUNDS.register("ui.favorite", ()->SoundEvent.createVariableRangeEvent(new ResourceLocation("housy","ui.favorite")));
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "housy");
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
    // Forge copies PlayerPersisted on respawn. Keep our data under one mod key.
    static CompoundTag store(Player player) {
        CompoundTag root = player.getPersistentData();
        String key = Player.PERSISTED_NBT_TAG;
        if (!root.contains(key, 10)) root.put(key, new CompoundTag());
        CompoundTag persisted = root.getCompound(key);
        if (!persisted.contains("housy", 10)) persisted.put("housy",new CompoundTag());
        return persisted.getCompound("housy");
    }
    static long bank(Player p) { return store(p).getLong("bank"); }
    static void bank(Player p,long amount) { store(p).putLong("bank", amount); }
    static long banks(Player p, String currencyId) {
        return store(p).getCompound("banks").getLong(currencyId);
    }
    static void banks(Player p, String currencyId, long amount) {
        var s = store(p);
        var map = s.contains("banks", 10) ? s.getCompound("banks") : new CompoundTag();
        if (amount <= 0L) map.remove(currencyId);
        else map.putLong(currencyId, amount);
        s.put("banks", map);
    }
    static CompoundTag review(ServerPlayer p) { return store(p).getCompound("review"); }
    static void review(ServerPlayer p,CompoundTag tag) { store(p).put("review",tag); }
    static Set<String> favorites(ServerPlayer p) {
        Set<String> result = new HashSet<>();
        store(p).getList("favorites",8).forEach(t -> result.add(t.getAsString()));
        return Set.copyOf(result);
    }
    static void favorites(ServerPlayer p,Set<String> values) {
        var list=new net.minecraft.nbt.ListTag();
        values.forEach(id -> list.add(net.minecraft.nbt.StringTag.valueOf(id)));
        store(p).put("favorites",list);
    }

    static boolean favorite(ServerPlayer p, String id, boolean save) {
        if (!Catalogue.houses.containsKey(id) || !Imports.visible(p, id, false)) return false;
        var current = Housy.favorites(p);
        if (current.contains(id) != save) {
            var next = new HashSet<>(current);
            if (save) next.add(id);
            else next.remove(id);
            Housy.favorites(p, Set.copyOf(next));
        }
        return true;
    }

    static final ForgeConfigSpec.Builder CLIENT_CONFIG = new ForgeConfigSpec.Builder();
    static final ForgeConfigSpec.BooleanValue DETAILED =
            CLIENT_CONFIG.define("detailedPreview", false);
    static final ForgeConfigSpec.Builder CONFIG = new ForgeConfigSpec.Builder();
    static final ForgeConfigSpec.DoubleValue BASE =
            CONFIG.defineInRange("basePrice", 500d, 1, 1000000);
    static final ForgeConfigSpec.DoubleValue FOOT =
            CONFIG.defineInRange("footprintWeight", 1d, 0, 100);
    static final ForgeConfigSpec.DoubleValue VOL =
            CONFIG.defineInRange("volumeWeight", 0.02d, 0, 100);
    static final ForgeConfigSpec.DoubleValue POWER = CONFIG.defineInRange("exponent", 1.4d, 0.1, 4);
    static final ForgeConfigSpec.IntValue PERCENT =
            CONFIG.defineInRange("pricePercent", 100, 25, 200);
    static final ForgeConfigSpec.IntValue RANGE = CONFIG.defineInRange("placementRange", 48, 4, 128);

    record Request(CompoundTag tag) {}
    record Reply(CompoundTag tag) {}
    public Housy(net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext container) {
        IEventBus bus=container.getModEventBus();
        ITEMS.register(bus);
        SOUNDS.register(bus);
        bus.addListener(
                (net.minecraftforge.event.BuildCreativeModeTabContentsEvent e) -> {
                    if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) e.accept(BOOK.get());
                });

        bus.addListener((net.minecraftforge.fml.event.config.ModConfigEvent.Loading e) -> {
            if (e.getConfig().getType() == ModConfig.Type.SERVER)
                Policy.serverConfig = e.getConfig();
        });
        bus.addListener((net.minecraftforge.fml.event.config.ModConfigEvent.Reloading e) -> {
            if (e.getConfig().getType() == ModConfig.Type.SERVER)
                Policy.serverConfig = e.getConfig();
        });
        Policy.init();
        CurrencyManager.init();
        container.registerConfig(ModConfig.Type.CLIENT, CLIENT_CONFIG.build());
        container.registerConfig(ModConfig.Type.SERVER, CONFIG.build());
        packets();
        var events = MinecraftForge.EVENT_BUS;
        events.addListener((net.minecraftforge.event.TickEvent.ServerTickEvent e) -> {
            if (e.phase == net.minecraftforge.event.TickEvent.Phase.END) Policy.tick();
        });
        events.addListener((net.minecraftforge.event.server.ServerStoppingEvent e) -> Policy.flush());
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

    static final net.minecraftforge.network.simple.SimpleChannel CHANNEL =
        net.minecraftforge.network.NetworkRegistry.newSimpleChannel(new ResourceLocation("housy","main"),()->"10","10"::equals,"10"::equals);
    static void packets(){
        CHANNEL.messageBuilder(Request.class,0,net.minecraftforge.network.NetworkDirection.PLAY_TO_SERVER)
            .encoder((m,b)->b.writeNbt(m.tag))
            .decoder(b->new Request(Objects.requireNonNull(b.readNbt())))
            .consumerMainThread((m,c)->{var p=c.get().getSender(); if(p!=null)handle(p,m.tag);}).add();
        CHANNEL.messageBuilder(Reply.class,1,net.minecraftforge.network.NetworkDirection.PLAY_TO_CLIENT)
            .encoder((m,b)->b.writeNbt(m.tag))
            .decoder(b->new Reply(Objects.requireNonNull(b.readNbt())))
            .consumerMainThread((m,c)->Client.receive(m.tag)).add();
    }

    static CompoundTag message(String action) {
        var t = new CompoundTag();
        t.putString("action", action);
        t.putInt("rev", Catalogue.revision);
        return t;
    }

    static void send(ServerPlayer p, CompoundTag t) {
        CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(()->p), new Reply(t));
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
                else if (Housy.bank(p) > 0) CurrencyManager.emeralds().withdraw(p, high);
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
