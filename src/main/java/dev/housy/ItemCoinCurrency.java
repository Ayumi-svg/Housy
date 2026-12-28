package dev.housy;

import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.ShulkerBoxBlock;

import java.util.*;

class ItemCoinCurrency implements Currency {
    record Denomination(Item item, long value, boolean primary, String label) {
        Denomination(Item item, long value, boolean primary) {
            this(item, value, primary, "");
        }
    }

    private final String id, name, plural, iconItem;
    private final double defaultRate;
    private final List<Denomination> denominations;
    private final List<Denomination> primaryDescending;
    private final Map<Item, Long> values = new IdentityHashMap<>();
    private final Denomination lowTier, highTier;

    ItemCoinCurrency(
            String id,
            String name,
            String plural,
            String iconItem,
            double defaultRate,
            List<Denomination> denominations,
            Denomination lowTier,
            Denomination highTier) {
        this.id = id;
        this.name = name;
        this.plural = plural;
        this.iconItem = iconItem;
        this.defaultRate = defaultRate;
        this.denominations =
                denominations.stream()
                        .filter(d -> d != null && d.item() != null && d.item() != Items.AIR && d.value() > 0)
                        .sorted(Comparator.comparingLong(Denomination::value))
                        .toList();
        for (var d : this.denominations) values.put(d.item(), d.value());
        this.primaryDescending =
                this.denominations.stream()
                        .filter(Denomination::primary)
                        .sorted(Comparator.comparingLong(Denomination::value).reversed())
                        .toList();
        this.lowTier =
                lowTier != null
                        ? lowTier
                        : (this.primaryDescending.isEmpty()
                                ? null
                                : this.primaryDescending.get(this.primaryDescending.size() - 1));
        this.highTier =
                highTier != null && this.lowTier != null && highTier.value() > this.lowTier.value()
                        ? highTier
                        : null;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public String plural() {
        return plural;
    }

    @Override
    public String iconItem() {
        return iconItem;
    }

    @Override
    public double defaultRate() {
        return defaultRate;
    }

    @Override
    public boolean usesHousyBank() {
        return true;
    }

    @Override
    public long bankBalance(Player p) {
        return CurrencyManager.bankBalance(p, id);
    }

    @Override
    public long carriedBalance(Player p) {
        return new Session(p, false).cash();
    }

    @Override
    public boolean pay(Player p, long amount) {
        return new Session(p, true).pay(amount);
    }

    @Override
    public boolean refund(Player p, long amount) {
        if (amount <= 0) return true;
        long bank = CurrencyManager.bankBalance(p, id);
        if (bank > Long.MAX_VALUE - amount) return false;
        CurrencyManager.setBankBalance(p, id, bank + amount);
        return true;
    }

    @Override
    public void depositAll(Player p) {
        new Session(p, true).deposit();
    }

    @Override
    public void withdraw(Player p, boolean high) {
        Denomination tier = high ? highTier : lowTier;
        if (tier == null) return;
        new Session(p, true).withdraw(tier);
    }

    @Override
    public String lowTierItem() {
        return lowTier == null ? "" : BuiltInRegistries.ITEM.getKey(lowTier.item()).toString();
    }

    @Override
    public String lowTierLabel() {
        return lowTier == null ? "" : tierLabel(lowTier);
    }

    @Override
    public String highTierItem() {
        return highTier == null ? "" : BuiltInRegistries.ITEM.getKey(highTier.item()).toString();
    }

    @Override
    public String highTierLabel() {
        return highTier == null ? "" : tierLabel(highTier);
    }

    @Override
    public long highTierRatio() {
        if (lowTier == null || highTier == null || lowTier.value() <= 0) return 0L;
        return highTier.value() / lowTier.value();
    }

    private static String tierLabel(Denomination d) {
        if (d.label() != null && !d.label().isEmpty()) return d.label();
        return new ItemStack(d.item()).getHoverName().getString();
    }

    List<Denomination> denominations() {
        return denominations;
    }

    List<Denomination> primaryDescending() {
        return primaryDescending;
    }

    long valueOf(ItemStack s) {
        if (s.isEmpty()) return 0L;
        return values.getOrDefault(s.getItem(), 0L);
    }

    /** Takes coins only from inventory/shulkers (ignoring Housy bank). Used by hybrid providers. */
    long takeInventoryOnly(Player p, long need) {
        var session = new Session(p, false);
        long remaining = session.take(session.slots, need, true);
        if (remaining > 0) return -1L;
        long change = -remaining;
        long overflow = session.giveChange(change);
        session.commitInventoryOnly();
        return overflow;
    }

    final class Session {
        final Player player;
        final boolean useBank;
        final List<ItemStack> slots = new ArrayList<>();
        long balance;

        Session(Player p, boolean useBank) {
            this.player = p;
            this.useBank = useBank;
            this.balance = useBank ? CurrencyManager.bankBalance(p, id) : 0L;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++)
                slots.add(p.getInventory().getItem(i).copy());
        }

        long take(List<ItemStack> stacks, long need, boolean boxes) {
            for (ItemStack s : stacks) {
                if (need <= 0) break;
                long v = valueOf(s);
                if (v > 0) {
                    long neededCount = (need + v - 1) / v;
                    int count = (int) Math.min(s.getCount(), neededCount);
                    long taken = count * v;
                    need -= taken;
                    s.shrink(count);
                } else if (boxes
                        && s.getItem() instanceof BlockItem b
                        && b.getBlock() instanceof ShulkerBoxBlock) {
                    var contents = BlockItem.getBlockEntityData(s);
                    if (contents == null) continue;
                    var inside = NonNullList.withSize(27, ItemStack.EMPTY);
                    ContainerHelper.loadAllItems(contents, inside);
                    long before = need;
                    need = take(inside, need, false);
                    if (before != need) ContainerHelper.saveAllItems(contents, inside, true);
                }
            }
            return need;
        }

        long cash() {
            return scanTotal(slots, true);
        }

        private long scanTotal(List<ItemStack> stacks, boolean boxes) {
            long total = 0L;
            for (ItemStack s : stacks) {
                long v = valueOf(s);
                if (v > 0) {
                    long add = s.getCount() * v;
                    total = total > Long.MAX_VALUE - add ? Long.MAX_VALUE : total + add;
                } else if (boxes
                        && s.getItem() instanceof BlockItem b
                        && b.getBlock() instanceof ShulkerBoxBlock) {
                    var contents = BlockItem.getBlockEntityData(s);
                    if (contents == null) continue;
                    var inside = NonNullList.withSize(27, ItemStack.EMPTY);
                    ContainerHelper.loadAllItems(contents, inside);
                    long add = scanTotal(inside, false);
                    total = total > Long.MAX_VALUE - add ? Long.MAX_VALUE : total + add;
                }
            }
            return total;
        }

        long giveChange(long change) {
            long remaining = change;
            for (var d : primaryDescending) {
                if (remaining < d.value()) continue;
                long count = remaining / d.value();
                remaining -= count * d.value();
                int maxStack = Math.max(1, d.item().getMaxStackSize());
                while (count > 0) {
                    int batch = (int) Math.min(maxStack, count);
                    int leftover = insert(new ItemStack(d.item(), batch));
                    if (leftover > 0) {
                        remaining += (long) leftover * d.value();
                        remaining += (count - batch) * d.value();
                        return remaining;
                    }
                    count -= batch;
                }
            }
            return remaining;
        }

        boolean pay(long price) {
            if (price <= 0) return false;
            long used = Math.min(balance, price);
            long remaining = take(slots, price - used, true);
            if (remaining > 0) return false;
            balance -= used;
            if (remaining < 0) {
                long overflow = giveChange(-remaining);
                if (overflow > 0) {
                    if (balance > Long.MAX_VALUE - overflow) return false;
                    balance += overflow;
                }
            }
            commit();
            return true;
        }

        void deposit() {
            long sum = takeAll(slots, true);
            if (sum <= 0 || balance > Long.MAX_VALUE - sum) return;
            balance += sum;
            commit();
        }

        private long takeAll(List<ItemStack> stacks, boolean boxes) {
            long total = 0L;
            for (ItemStack s : stacks) {
                long v = valueOf(s);
                if (v > 0) {
                    long add = s.getCount() * v;
                    if (total > Long.MAX_VALUE - add) break;
                    total += add;
                    s.setCount(0);
                } else if (boxes
                        && s.getItem() instanceof BlockItem b
                        && b.getBlock() instanceof ShulkerBoxBlock) {
                    var contents = BlockItem.getBlockEntityData(s);
                    if (contents == null) continue;
                    var inside = NonNullList.withSize(27, ItemStack.EMPTY);
                    ContainerHelper.loadAllItems(contents, inside);
                    long add = takeAll(inside, false);
                    if (add > 0) {
                        total = total > Long.MAX_VALUE - add ? Long.MAX_VALUE : total + add;
                        ContainerHelper.saveAllItems(contents, inside, true);
                    }
                }
            }
            return total;
        }

        void withdraw(Denomination tier) {
            long unit = tier.value();
            int maxStack = Math.max(1, tier.item().getMaxStackSize());
            int amount = (int) Math.min(Math.min(64, maxStack), balance / unit);
            if (amount <= 0) return;
            ItemStack stack = new ItemStack(tier.item(), amount);
            int leftover = insert(stack);
            balance -= (long) (amount - leftover) * unit;
            commit();
        }

        int insert(ItemStack stack) {
            for (int i = 0; i < 36 && !stack.isEmpty(); i++) {
                ItemStack dest = slots.get(i);
                if (dest.isEmpty()) slots.set(i, stack.split(stack.getCount()));
                else if (ItemStack.isSameItemSameTags(dest, stack)) {
                    int moved =
                            Math.min(
                                    stack.getCount(),
                                    Math.max(0, dest.getMaxStackSize() - dest.getCount()));
                    dest.grow(moved);
                    stack.shrink(moved);
                }
            }
            return stack.getCount();
        }

        void commitInventoryOnly() {
            var inv = player.getInventory();
            for (int i = 0; i < slots.size(); i++)
                if (!ItemStack.matches(inv.getItem(i), slots.get(i))) inv.setItem(i, slots.get(i));
            inv.setChanged();
            player.inventoryMenu.broadcastChanges();
        }

        void commit() {
            if (useBank) CurrencyManager.setBankBalance(player, id, balance);
            commitInventoryOnly();
        }
    }
}
