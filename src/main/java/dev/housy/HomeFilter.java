package dev.housy;

import net.minecraft.nbt.CompoundTag;

enum HomeFilter {
    ALL("All Homes"),
    IMPORTS("My Imports"),
    FAVORITES("Favorites");
    final String label;

    HomeFilter(String label) {
        this.label = label;
    }

    boolean matches(CompoundTag m) {
        return !m.getBoolean("review")
                && switch (this) {
                    case ALL -> true;
                    case IMPORTS -> m.getBoolean("mine");
                    case FAVORITES -> m.getBoolean("favorite");
                };
    }
}
