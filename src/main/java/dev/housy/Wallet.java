package dev.housy;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

import java.util.*;

final class Wallet {
    // Stage every change on copies until the full quote can be paid.
    final Player player;
    final List<ItemStack> slots = new ArrayList<>();
    long balance;

    Wallet(Player p) {
        player = p;
        balance = p.getData(Housy.BANK.get());
        for (int i = 0; i < p.getInventory().getContainerSize(); i++)
            slots.add(p.getInventory().getItem(i).copy());
    }

    static int value(ItemStack s) {
        return s.is(Items.EMERALD) ? 1 : s.is(Items.EMERALD_BLOCK) ? 9 : 0;
    }

    long take(List<ItemStack> stacks, long need, boolean boxes) {
        for (ItemStack s : stacks) {
            if (need <= 0) break;
            int v = value(s);
            if (v > 0) {
                int count = (int) Math.min(s.getCount(), (need + v - 1) / v);
                need -= count * v;
                s.shrink(count);
            } else if (boxes
                    && s.getItem() instanceof BlockItem b
                    && b.getBlock() instanceof ShulkerBoxBlock) {
                var contents = s.get(DataComponents.CONTAINER);
                if (contents == null) continue;
                var inside = net.minecraft.core.NonNullList.withSize(27, ItemStack.EMPTY);
                contents.copyInto(inside);
                long before = need;
                need = take(inside, need, false);
                if (before != need)
                    s.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(inside));
            }
        }
        return need;
    }

    long cash() {
        return 1000000000L - take(slots, 1000000000L, true);
    }

    boolean pay(int price) {
        if (price <= 0) return false;
        long used = Math.min(balance, price);
        long remaining = take(slots, price - used, true);
        if (remaining > 0) return false;
        balance -= used;
        // If all slots are full, keep the change safe in the personal bank.
        if (remaining < 0) balance += insert(new ItemStack(Items.EMERALD, (int) -remaining));
        commit();
        return true;
    }

    void deposit() {
        long sum = cash();
        if (balance > Long.MAX_VALUE - sum) return;
        balance += sum;
        commit();
    }

    void withdraw(boolean blocks) {
        int unit = blocks ? 9 : 1;
        int amount = (int) Math.min(64, balance / unit);
        if (amount == 0) return;
        ItemStack stack = new ItemStack(blocks ? Items.EMERALD_BLOCK : Items.EMERALD, amount);
        balance -= (amount - insert(stack)) * unit;
        commit();
    }

    int insert(ItemStack stack) {
        // Inventory.add discards overflow in creative mode, so simulate slots explicitly.
        for (int i = 0; i < 36 && !stack.isEmpty(); i++) {
            ItemStack dest = slots.get(i);
            if (dest.isEmpty()) slots.set(i, stack.split(stack.getCount()));
            else if (ItemStack.isSameItemSameComponents(dest, stack)) {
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

    void commit() {
        player.setData(Housy.BANK.get(), balance);
        var inv = player.getInventory();
        for (int i = 0; i < slots.size(); i++)
            if (!ItemStack.matches(inv.getItem(i), slots.get(i))) inv.setItem(i, slots.get(i));
        inv.setChanged();
        player.inventoryMenu.broadcastChanges();
    }
}
