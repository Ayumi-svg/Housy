package dev.housy;

import net.minecraft.world.item.Items;

import java.util.List;

final class EmeraldCurrency extends ItemCoinCurrency {
    static final Denomination EMERALD = new Denomination(Items.EMERALD, 1L, true, "Emeralds");
    static final Denomination BLOCK = new Denomination(Items.EMERALD_BLOCK, 9L, true, "Blocks");

    EmeraldCurrency() {
        super(
                "emeralds",
                "Emerald",
                "emeralds",
                "minecraft:emerald",
                1.0,
                List.of(EMERALD, BLOCK),
                EMERALD,
                BLOCK);
    }
}
