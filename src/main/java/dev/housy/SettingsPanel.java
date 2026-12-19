package dev.housy;

import static dev.housy.Client.*;
import static dev.housy.Cozy.*;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.network.PacketDistributor;

final class SettingsPanel {
    final BookScreen b;
    int page, menu = -1;
    int[] draft = rules.clone();
    static final int[][] GROUP = {{0, 1, 2, 3}, {4, 5, 6}, {7, 8, 9}};
    static final String[] PAGE = {"Access", "Imports", "Building"};
    static final String[] LABEL = {
        "Import structures",
        "Rename houses",
        "Change prices",
        "Reload catalogue",
        "Player imports",
        "Builds per player",
        "Maximum volume",
        "Free in Creative",
        "Partial builds",
        "Placement range"
    };
    static final String[] TIP = {
        "Who can upload new files",
        "Who can edit catalogue names",
        "Includes automatic and fixed prices",
        "Permission for /housy reload",
        "Applies to new player uploads only",
        "Counts private, shared and pending builds",
        "Block spaces • Width × height × length, including air",
        "Turn off to charge Creative players",
        "Let buyers accept missing blocks",
        "Distance to nearest preview edge"
    };
    static final String[] LEVEL = {
        "Everyone", "Level 1+", "Level 2+", "Level 3+", "Level 4", "Owner only", "Disabled"
    };
    // Vanilla examples explain the required rank. Housy only changes access to this action.
    static final String[] LEVEL_HINT = {
        "No operator status required",
        "Bypass spawn protection",
        "Teleport or change game mode",
        "Kick or ban players",
        "Full control • Stop the server",
        "Only the world host",
        "Book imports turned off"
    };
    static final int[] STEP = {0, 0, 0, 0, 0, 1, 10000, 0, 0, 4};
    final ItemStack[] icons = {
        new ItemStack(Items.TRIPWIRE_HOOK), new ItemStack(Items.CHEST), new ItemStack(Items.BRICKS)
    };

    SettingsPanel(BookScreen screen) {
        b = screen;
    }

    int[] options(int i) {
        return java.util.stream.IntStream.rangeClosed(Policy.MIN[i], Policy.MAX[i])
                .filter(v -> v != 5 || !dedicated)
                .toArray();
    }

    String value(int i, int v) {
        return i == 4 ? Policy.MODES[v] : LEVEL[v];
    }

    boolean hit(int x, int y, int width, int mx, int my) {
        return mx >= x && mx < x + width && my >= y && my < y + 20;
    }

    boolean control(
            GuiGraphics g, int x, int y, int width, String label, int mx, int my, int color) {
        boolean hot = hit(x, y, width, mx, my);
        if (g != null) {
            b.animate(g, x, y, width, 20, hot);
            panel(
                    g,
                    x,
                    y,
                    width,
                    20,
                    color,
                    color == RED
                            ? RED_HI
                            : color == GREEN ? GREEN_HI : color == GOLD ? GOLD_HI : CREAM_HI,
                    color == RED
                            ? RED_LO
                            : color == GREEN ? GREEN_LO : color == GOLD ? GOLD_LO : CREAM_LO);
            b.center(g, label, x + width / 2, y + 6, TEXT);
            g.pose().popPose();
        }
        return g == null && hot;
    }

    // Shared layout for interaction and drawing at every GUI scale.
    void layout(GuiGraphics g, int mx, int my) {
        int x = b.w / 2, y = 38 + Math.max(0, (b.h - 228) / 2);
        if (menu >= 0) {
            int[] opts = options(menu);
            boolean access = menu < 4;
            int pitch = b.h < 246 ? 22 : 23;
            int sy = (b.h - opts.length * pitch) / 2 + (access ? 15 : 20);
            int left = access ? x - 134 : x - 74;
            int width = access ? 79 : 148;
            if (g != null) {
                b.center(g, LABEL[menu], x, sy - 15, TEAL);
                if (access)
                    b.center(
                            g,
                            "+ includes higher levels • Ranks stay the same",
                            x,
                            sy + opts.length * pitch + 2,
                            TEAL);
            }
            for (int j = 0; j < opts.length; j++) {
                int v = opts[j], row = sy + j * pitch;
                if (access && g != null) {
                    round(g, x - 50, row, 184, 20, v == draft[menu] ? TEAL : CREAM_LO);
                    Cozy.text(
                            g,
                            mc.font,
                            LEVEL_HINT[v],
                            x - 45,
                            row + 6,
                            v == draft[menu] ? CREAM_HI : TEXT);
                }
                if (control(
                        g,
                        left,
                        row,
                        width,
                        value(menu, v),
                        mx,
                        my,
                        draft[menu] == v ? GOLD : CREAM)) {
                    draft[menu] = v;
                    menu = -1;
                    return;
                }
            }
            if (g == null) menu = -1;
            return;
        }
        for (int k = 0; k < 3; k++) {
            int left = x - 132 + k * 89;
            if (control(g, left, y, 86, "    " + PAGE[k], mx, my, k == page ? GOLD : CREAM)) {
                page = k;
                return;
            }
            if (g != null) g.renderItem(icons[k], left + 4, y + 2);
        }
        String hint =
                page == 1
                        ? "Admins share directly • Limits apply to players"
                        : page == 0
                                ? "Select a permission to see operator levels"
                                : "Hover over a setting for help";
        int row = y + 27;
        for (int i : GROUP[page]) {
            if (my >= row && my < row + 22) hint = TIP[i];
            if (g != null) {
                round(g, x - 133, row, 266, 20, CREAM_LO);
                Cozy.text(g, mc.font, LABEL[i], x - 126, row + 6, TEXT);
            }
            if (i <= 4) {
                if (control(g, x + 17, row, 115, value(i, draft[i]) + "  ▾", mx, my, CREAM)) {
                    menu = i;
                    return;
                }
            } else if (i == 7 || i == 8) {
                if (control(
                        g,
                        x + 57,
                        row,
                        75,
                        draft[i] == 1 ? "On" : "Off",
                        mx,
                        my,
                        draft[i] == 1 ? GREEN : RED)) draft[i] = 1 - draft[i];
            } else {
                int step = stepSize(i);
                if (control(g, x + 17, row, 22, "−", mx, my, CREAM))
                    draft[i] = Math.max(Policy.MIN[i], draft[i] - step);
                if (g != null) b.center(g, b.amount(draft[i]), x + 75, row + 6, TEAL);
                if (control(g, x + 110, row, 22, "+", mx, my, CREAM))
                    draft[i] = Math.min(Policy.MAX[i], draft[i] + step);
            }
            row += 24;
        }
        if (g != null) b.center(g, hint, x, y + 124, TEAL);
        if (control(g, x - 130, y + 140, 125, "Reset defaults", mx, my, CREAM))
            draft = Policy.DEFAULT.clone();
        if (control(g, x + 5, y + 140, 125, "Save changes", mx, my, GREEN)) {
            var t = new CompoundTag();
            t.putString("action", "settings");
            t.putInt("rev", revision);
            t.putIntArray("rules", draft);
            PacketDistributor.sendToServer(new Housy.Request(t));
        }
    }

    int stepSize(int i) {
        return net.minecraft.client.gui.screens.Screen.hasShiftDown() ? 1 : STEP[i];
    }
}
