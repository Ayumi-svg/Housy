package dev.housy;

import static dev.housy.Client.*;
import static dev.housy.Cozy.*;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.*;

final class SettingsPanel {
    final BookScreen b;
    int page, menu = -1;
    int[] draft = rules.clone();
    String draftCurrency = currencySetting;
    double draftRate = configuredRate;
    boolean draftAutoRate = autoRate;
    private net.minecraft.client.gui.components.EditBox numField;
    int editingId = -1;
    private int intBeforeEdit;
    private double rateBeforeEdit;
    private boolean autoBeforeEdit;
    static final int ECONOMY_ID = 100;
    static final int[][] GROUP = {{0, 1, 2, 3}, {4, 5, 6}, {7, 8, 9, 10}};
    static final String[] PAGE = {"Access", "Imports", "Building", "Economy"};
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
        "Placement range",
        "Entities in area"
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
        "Distance to nearest preview edge",
        "How Housy handles players and mobs inside the build area"
    };
    static final String[] ENTITY_MODE_HINT = {
        "Moves mobs and players just outside the build area before placing",
        "Blocks placement and highlights mobs inside, with a Build anyway option",
        "Places immediately without moving mobs (entities inside may suffocate)"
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
    static final int[] STEP = {0, 0, 0, 0, 0, 1, 10000, 0, 0, 4, 0};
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
        return i == 4 ? Policy.MODES[v] : i == 10 ? Policy.ENTITY_MODES[v] : LEVEL[v];
    }

    boolean hit(int x, int y, int width, int mx, int my) {
        return mx >= x && mx < x + width && my >= y && my < y + 20;
    }

    boolean control(
            GuiGraphics g, int x, int y, int width, String label, int mx, int my, int color) {
        return control(g, x, y, width, null, label, mx, my, color);
    }

    boolean control(
            GuiGraphics g,
            int x,
            int y,
            int width,
            ItemStack icon,
            String label,
            int mx,
            int my,
            int color) {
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
            if (icon != null && !icon.isEmpty()) {
                var pose = g.pose();
                pose.pushPose();
                pose.translate(x + 4, y + 4, 0);
                pose.scale(0.75f, 0.75f, 1f);
                g.renderItem(icon, 0, 0);
                pose.popPose();
                int textArea = width - 22;
                pose.pushPose();
                pose.translate(x + 18 + textArea / 2f, y + 10, 0);
                float sc = Math.min(1f, (float) textArea / Math.max(1, mc.font.width(label)));
                pose.scale(sc, sc, 1f);
                Cozy.center(g, mc.font, label, 0, -4, TEXT);
                pose.popPose();
            } else {
                b.center(g, label, x + width / 2, y + 6, TEXT);
            }
            g.pose().popPose();
        }
        return g == null && hot;
    }

    String currencyShortLabel(String id) {
        for (int j = 0; j < currencyOptions.size(); j++) {
            var opt = currencyOptions.getCompound(j);
            if (opt.getString("id").equals(id)) {
                String s = opt.getString("shortLabel");
                return s.isEmpty() ? opt.getString("label") : s;
            }
        }
        return "auto".equals(id) ? "Auto (" + currencyName + ")" : currencyName;
    }

    private String rawRate(double r) {
        if (Math.abs(r - Math.rint(r)) < 1e-6) return String.format(java.util.Locale.US, "%.0f", r);
        if (Math.abs(r * 10 - Math.rint(r * 10)) < 1e-6)
            return String.format(java.util.Locale.US, "%.1f", r);
        return String.format(java.util.Locale.US, "%.2f", r);
    }

    private void ensureNumField(boolean decimal) {
        if (numField == null) {
            numField =
                    new net.minecraft.client.gui.components.EditBox(
                            mc.font,
                            0,
                            0,
                            65,
                            18,
                            net.minecraft.network.chat.Component.literal("Value"));
            numField.setBordered(false);
        }
        numField.setMaxLength(decimal ? 9 : 6);
        numField.setFilter(decimal ? v -> v.matches("\\d*(\\.\\d*)?") : v -> v.matches("\\d*"));
    }

    void startEdit(int id) {
        if (editingId >= 0) commitEdit();
        boolean decimal = id == ECONOMY_ID;
        ensureNumField(decimal);
        if (decimal) {
            rateBeforeEdit = draftRate;
            autoBeforeEdit = draftAutoRate;
            double shownRate = draftAutoRate ? currencyDefaultRate(draftCurrency) : draftRate;
            numField.setValue(rawRate(shownRate));
        } else {
            intBeforeEdit = draft[id];
            numField.setValue(Integer.toString(draft[id]));
        }
        numField.setFocused(true);
        numField.moveCursorToEnd();
        numField.setHighlightPos(0);
        editingId = id;
    }

    void commitEdit() {
        if (editingId < 0) return;
        int id = editingId;
        editingId = -1;
        if (numField != null) {
            numField.setFocused(false);
            String raw = numField.getValue().trim();
            if (!raw.isEmpty() && !raw.equals(".")) {
                if (id == ECONOMY_ID) {
                    try {
                        double parsed = Double.parseDouble(raw);
                        if (Double.isFinite(parsed) && parsed > 0) {
                            draftRate =
                                    Mth.clamp(Math.round(parsed * 100.0) / 100.0, 0.01, 100000.0);
                            draftAutoRate = false;
                        }
                    } catch (NumberFormatException ignored) {
                    }
                } else {
                    try {
                        long parsed = Long.parseLong(raw);
                        draft[id] =
                                (int) Math.max(Policy.MIN[id], Math.min(Policy.MAX[id], parsed));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
    }

    void cancelEdit() {
        if (editingId < 0) return;
        if (editingId == ECONOMY_ID) {
            draftRate = rateBeforeEdit;
            draftAutoRate = autoBeforeEdit;
        } else {
            draft[editingId] = intBeforeEdit;
        }
        editingId = -1;
        if (numField != null) numField.setFocused(false);
    }

    boolean charTyped(char c, int mods) {
        if (editingId < 0 || numField == null) return false;
        String before = numField.getValue();
        boolean handled = numField.charTyped(c, mods);
        if (!numField.getValue().equals(before)) b.sounds.type();
        return handled;
    }

    boolean keyPressed(int key, int scan, int mods) {
        if (editingId < 0 || numField == null) return false;
        if (key == 256) {
            cancelEdit();
            b.sounds.click();
            return true;
        }
        if (key == 257 || key == 335) {
            commitEdit();
            b.sounds.click();
            return true;
        }
        String before = numField.getValue();
        boolean handled = numField.keyPressed(key, scan, mods);
        if (!numField.getValue().equals(before)) b.sounds.type();
        return handled;
    }

    static void drawInlineEditor(
            GuiGraphics g,
            int boxX,
            int row,
            int boxW,
            int centerX,
            net.minecraft.client.gui.components.EditBox field) {
        round(g, boxX, row, boxW, 20, OUT);
        round(g, boxX + 1, row + 1, boxW - 2, 18, CREAM);
        String val = field == null ? "" : field.getValue();
        int cursor = field == null ? 0 : Mth.clamp(field.getCursorPosition(), 0, val.length());
        int textW = mc.font.width(val);
        int textX = centerX - textW / 2;
        String sel = field == null ? "" : field.getHighlighted();
        if (!sel.isEmpty()) {
            int len = sel.length();
            int s0 =
                    cursor >= len && val.substring(cursor - len, cursor).equals(sel)
                            ? cursor - len
                            : cursor;
            int s1 = Math.min(val.length(), s0 + len);
            int hx0 = textX + mc.font.width(val.substring(0, s0));
            int hx1 = textX + mc.font.width(val.substring(0, s1));
            g.fill(hx0, row + 5, hx1, row + 15, GOLD_HI);
        }
        Cozy.text(g, mc.font, val, textX, row + 6, TEAL);
        if ((net.minecraft.Util.getMillis() / 400L) % 2 == 0) {
            int cx = textX + mc.font.width(val.substring(0, cursor));
            g.fill(cx, row + 5, cx + 1, row + 15, TEXT);
        }
    }

    static void positionCaret(
            net.minecraft.client.gui.components.EditBox field, int centerX, int mx) {
        if (field == null) return;
        field.setFocused(true);
        String val = field.getValue();
        int textX = centerX - mc.font.width(val) / 2;
        int rel = Math.max(0, mx - textX);
        int pos = mc.font.plainSubstrByWidth(val, rel).length();
        field.setCursorPosition(pos);
        field.setHighlightPos(pos);
    }

    private int activeRowY(int y) {
        return switch (editingId) {
            case 5 -> page == 1 ? y + 51 : -1;
            case 6 -> page == 1 ? y + 75 : -1;
            case 9 -> page == 2 ? y + 75 : -1;
            case ECONOMY_ID -> page == 3 ? y + 51 : -1;
            default -> -1;
        };
    }

    double currencyDefaultRate(String id) {
        for (int j = 0; j < currencyOptions.size(); j++) {
            var opt = currencyOptions.getCompound(j);
            if (opt.getString("id").equals(id)) return opt.getDouble("defaultRate");
        }
        return 1.0;
    }

    String formatRate(double r) {
        if (Math.abs(r - Math.rint(r)) < 1e-6) return String.format(java.util.Locale.US, "%.0f×", r);
        if (Math.abs(r * 10 - Math.rint(r * 10)) < 1e-6)
            return String.format(java.util.Locale.US, "%.1f×", r);
        return String.format(java.util.Locale.US, "%.2f×", r);
    }

    // Shared layout for interaction and drawing at every GUI scale.
    void layout(GuiGraphics g, int mx, int my) {
        int x = b.w / 2, y = 38 + Math.max(0, (b.h - 228) / 2);
        if (menu == ECONOMY_ID) {
            int individual = Math.max(0, currencyOptions.size() - 1);
            int gridRows = (individual + 1) / 2;
            int totalH = 26 + gridRows * 24;
            int sy = Math.max(48, (b.h - totalH) / 2 + 10);
            if (g != null) b.center(g, "Active currency", x, sy - 15, TEAL);
            if (!currencyOptions.isEmpty()) {
                var autoOpt = currencyOptions.getCompound(0);
                String optId = autoOpt.getString("id");
                String label = autoOpt.getString("label");
                var icon = Client.itemIcon(autoOpt.getString("icon"), Items.EMERALD);
                if (control(
                        g,
                        x - 132,
                        sy,
                        264,
                        icon,
                        label,
                        mx,
                        my,
                        optId.equals(draftCurrency) ? GOLD : CREAM)) {
                    draftCurrency = optId;
                    if (draftAutoRate) draftRate = autoOpt.getDouble("defaultRate");
                    menu = -1;
                    return;
                }
            }
            for (int j = 1; j < currencyOptions.size(); j++) {
                var opt = currencyOptions.getCompound(j);
                String optId = opt.getString("id");
                String label = opt.getString("label");
                var icon = Client.itemIcon(opt.getString("icon"), Items.EMERALD);
                int idx = j - 1;
                int left = (idx % 2 == 0) ? x - 132 : x + 3;
                int row = sy + 26 + (idx / 2) * 24;
                if (control(
                        g,
                        left,
                        row,
                        129,
                        icon,
                        label,
                        mx,
                        my,
                        optId.equals(draftCurrency) ? GOLD : CREAM)) {
                    draftCurrency = optId;
                    if (draftAutoRate) draftRate = opt.getDouble("defaultRate");
                    menu = -1;
                    return;
                }
            }
            if (g == null) menu = -1;
            return;
        }
        if (menu >= 0) {
            int[] opts = options(menu);
            boolean access = menu < 4;
            boolean entityMenu = menu == 10;
            int pitch = b.h < 246 ? 22 : 23;
            int listH = (opts.length - 1) * pitch + 20;
            int sy;
            if (entityMenu) {
                int cardTop = 32, cardBottom = b.h - 9;
                int totalH = 16 + listH + 26;
                sy = (cardTop + cardBottom - totalH) / 2 + 16;
            } else {
                sy = (b.h - opts.length * pitch) / 2 + (access ? 15 : 20);
            }
            int width = access ? 79 : 148;
            int left = access ? x - 134 : x - width / 2;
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
            int hovered = -1;
            for (int j = 0; j < opts.length; j++) {
                int v = opts[j], row = sy + j * pitch;
                if (hit(left, row, width, mx, my)) hovered = v;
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
            if (entityMenu && g != null) {
                String desc =
                        hovered >= 0 && hovered < ENTITY_MODE_HINT.length
                                ? ENTITY_MODE_HINT[hovered]
                                : "Hover over an option for details";
                var lines =
                        mc.font.split(
                                net.minecraft.network.chat.Component.literal(desc),
                                Math.max(160, b.w - 36));
                int hintY = sy + listH + 8;
                for (int li = 0; li < lines.size(); li++) {
                    var line = lines.get(li);
                    g.drawString(
                            mc.font,
                            line,
                            x - mc.font.width(line) / 2,
                            hintY + li * 10,
                            TEAL,
                            false);
                }
            }
            if (g == null) menu = -1;
            return;
        }
        if (g == null && editingId >= 0) {
            int activeY = activeRowY(y);
            if (activeY >= 0 && mx >= x + 41 && mx < x + 108 && my >= activeY && my < activeY + 20) {
                positionCaret(numField, x + 75, mx);
                return;
            }
            commitEdit();
        }
        for (int k = 0; k < 4; k++) {
            int left = x - 132 + k * 67;
            ItemStack icon = k < 3 ? icons[k] : Client.itemIcon(currencyIcon, Items.EMERALD);
            if (control(g, left, y, 64, icon, PAGE[k], mx, my, k == page ? GOLD : CREAM)) {
                commitEdit();
                page = k;
                return;
            }
        }
        String hint =
                page == 3
                        ? "Configure active currency and price scaling"
                        : page == 1
                                ? "Admins share directly • Limits apply to players"
                                : page == 0
                                        ? "Select a permission to see operator levels"
                                        : "Hover over a setting for help";
        int row = y + 27;
        if (page == 3) {
            if (my >= row && my < row + 22) hint = "Server-wide currency used for all house purchases";
            if (g != null) {
                round(g, x - 133, row, 266, 20, CREAM_LO);
                Cozy.text(g, mc.font, "Currency", x - 126, row + 6, TEXT);
            }
            String curText =
                    mc.font.plainSubstrByWidth(currencyShortLabel(draftCurrency), 94) + "  ▾";
            if (control(g, x + 17, row, 115, curText, mx, my, CREAM)) {
                menu = ECONOMY_ID;
                return;
            }
            row += 24;

            boolean overRateVal = mx >= x + 41 && mx < x + 108 && my >= row && my < row + 20;
            if (my >= row && my < row + 22)
                hint =
                        editingId == ECONOMY_ID
                                ? "Type a price multiplier • Enter to apply, Esc to cancel"
                                : overRateVal
                                        ? "Click rate to type a value directly"
                                        : "Multiplier on base emerald prices • Click rate to edit";
            if (g != null) {
                round(g, x - 133, row, 266, 20, CREAM_LO);
                Cozy.text(g, mc.font, "Price rate", x - 126, row + 6, TEXT);
            }
            double shownRate = draftAutoRate ? currencyDefaultRate(draftCurrency) : draftRate;
            double step =
                    net.minecraft.client.gui.screens.Screen.hasShiftDown()
                            ? 0.1
                            : shownRate >= 50 ? 5.0 : 1.0;
            if (control(g, x + 17, row, 22, "−", mx, my, CREAM)) {
                draftAutoRate = false;
                draftRate = Math.max(0.01, Math.round((shownRate - step) * 100.0) / 100.0);
            }
            if (g != null) b.sounds.control(x + 41, row, 67, 20, false);
            if (editingId == ECONOMY_ID) {
                if (g != null) drawInlineEditor(g, x + 41, row, 67, x + 75, numField);
            } else {
                if (g != null) {
                    if (overRateVal) round(g, x + 42, row + 2, 65, 16, CREAM);
                    b.center(g, formatRate(shownRate), x + 75, row + 6, TEAL);
                } else if (overRateVal) {
                    startEdit(ECONOMY_ID);
                    return;
                }
            }
            if (control(g, x + 110, row, 22, "+", mx, my, CREAM)) {
                draftAutoRate = false;
                draftRate = Math.min(100000.0, Math.round((shownRate + step) * 100.0) / 100.0);
            }
            row += 24;

            if (my >= row && my < row + 22)
                hint = "Snap price rate to each currency's default when switching";
            if (g != null) {
                round(g, x - 133, row, 266, 20, CREAM_LO);
                Cozy.text(g, mc.font, "Auto-rate defaults", x - 126, row + 6, TEXT);
            }
            if (control(
                    g,
                    x + 57,
                    row,
                    75,
                    draftAutoRate ? "On" : "Off",
                    mx,
                    my,
                    draftAutoRate ? GREEN : RED)) {
                draftAutoRate = !draftAutoRate;
                if (draftAutoRate) draftRate = currencyDefaultRate(draftCurrency);
            }
        } else {
            for (int i : GROUP[page]) {
                if (my >= row && my < row + 22) hint = TIP[i];
                if (g != null) {
                    round(g, x - 133, row, 266, 20, CREAM_LO);
                    Cozy.text(g, mc.font, LABEL[i], x - 126, row + 6, TEXT);
                }
                if (i <= 4 || i == 10) {
                    if (control(g, x + 17, row, 115, value(i, draft[i]) + " ▾", mx, my, CREAM)) {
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
                    boolean overVal = mx >= x + 41 && mx < x + 108 && my >= row && my < row + 20;
                    if (my >= row && my < row + 22) {
                        if (editingId == i) hint = "Type a number • Enter to apply, Esc to cancel";
                        else if (overVal) hint = "Click value to type a number directly";
                    }
                    int step = stepSize(i);
                    if (control(g, x + 17, row, 22, "−", mx, my, CREAM))
                        draft[i] = Math.max(Policy.MIN[i], draft[i] - step);
                    if (g != null) b.sounds.control(x + 41, row, 67, 20, false);
                    if (editingId == i) {
                        if (g != null) drawInlineEditor(g, x + 41, row, 67, x + 75, numField);
                    } else {
                        if (g != null) {
                            if (overVal) round(g, x + 42, row + 2, 65, 16, CREAM);
                            b.center(g, b.amount(draft[i]), x + 75, row + 6, TEAL);
                        } else if (overVal) {
                            startEdit(i);
                            return;
                        }
                    }
                    if (control(g, x + 110, row, 22, "+", mx, my, CREAM))
                        draft[i] = Math.min(Policy.MAX[i], draft[i] + step);
                }
                row += 24;
            }
        }
        if (g != null) b.center(g, hint, x, y + 124, TEAL);
        if (control(g, x - 130, y + 140, 125, "Reset defaults", mx, my, CREAM)) {
            cancelEdit();
            draft = Policy.DEFAULT.clone();
            draftCurrency = "auto";
            draftAutoRate = true;
            draftRate = currencyDefaultRate("auto");
        }
        if (control(g, x + 5, y + 140, 125, "Save changes", mx, my, GREEN)) {
            commitEdit();
            var t = new CompoundTag();
            t.putString("action", "settings");
            t.putInt("rev", revision);
            t.putIntArray("rules", draft);
            t.putString("currencyId", draftCurrency);
            t.putDouble("currencyRate", draftAutoRate ? currencyDefaultRate(draftCurrency) : draftRate);
            t.putBoolean("autoRate", draftAutoRate);
            Housy.CHANNEL.sendToServer(new Housy.Request(t));
        }
    }

    int stepSize(int i) {
        return net.minecraft.client.gui.screens.Screen.hasShiftDown() ? 1 : STEP[i];
    }
}
