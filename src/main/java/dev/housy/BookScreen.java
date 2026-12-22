package dev.housy;

import static dev.housy.Client.*;
import static dev.housy.Cozy.*;

import com.mojang.math.Axis;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class BookScreen extends Screen {
    int left, top, w, h, split, scroll, index, rows;
    private final ItemStack blockIcon = new ItemStack(Items.EMERALD_BLOCK);
    private final ItemStack emeraldIcon = new ItemStack(Items.EMERALD);
    private int fixedCount;
    boolean drag, manual;
    float angle = 32;
    long time;

    private net.minecraft.client.gui.components.EditBox editorField;
    private boolean naming;
    private String feedback = "";

    int editorY() {
        return (h - 176) / 2 + 40;
    }

    int middle() {
        return (w + split) / 2;
    }

    void editSelected() {
        if (houses.isEmpty()) return;
        feedback = "";
        editorField.setValue("");
        editorField.setMaxLength(naming ? 48 : 10);
        editorField.setValue(
                naming ? house().getString("name") : Integer.toString(house().getInt("price")));
        editorField.setFocused(false);
    }

    int entered() {
        try {
            return Integer.parseInt(editorField.getValue());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    boolean validPrice() {
        return entered() > 0 && entered() <= FixedPrices.MAX;
    }

    boolean canReset() {
        return house().getBoolean(naming ? "renamed" : "fixed");
    }

    boolean changedEntry() {
        if (naming)
            return FixedPrices.validName(editorField.getValue())
                    && !editorField.getValue().strip().equals(house().getString("name"));
        return validPrice()
                && (!house().getBoolean("fixed") || entered() != house().getInt("price"));
    }

    void saveEdit(boolean reset) {
        if (!(naming ? canRename : canPrice) || tab != 4 || houses.isEmpty()) return;
        if (reset ? !canReset() : !changedEntry()) return;
        var t = new CompoundTag();
        t.putString(
                "action",
                naming ? (reset ? "resetName" : "rename") : (reset ? "automatic" : "fixed"));
        t.putString("id", house().getString("id"));
        t.putInt("rev", revision);
        if (!reset && naming) t.putString("name", editorField.getValue().strip());
        else if (!reset) t.putInt("price", entered());
        Housy.CHANNEL.sendToServer(new Housy.Request(t));
    }

    void priceResult(CompoundTag tag) {
        if (tag.contains("error")) {
            feedback = tag.getString("error");
            return;
        }
        for (int i = 0; i < houses.size(); i++) {
            if (houses.getCompound(i).getString("id").equals(tag.getString("selected"))) {
                tab = 4;
                naming = tag.getBoolean("naming");
                scroll = Math.min(i, Math.max(0, houses.size() - rows));
                select(i);
                feedback =
                        naming
                                ? (canReset() ? "House renamed" : "Name restored")
                                : house().getBoolean("fixed")
                                        ? "Fixed price saved"
                                        : "Automatic price restored";
                break;
            }
        }
    }

    void editor(GuiGraphics g, int mx, int my) {
        int x = middle(), y = editorY(), space = w - split - 22;
        var m = house();
        round(g, x - 64, y, 128, 13, TEAL);
        star(g, x - 59, y + 3, true);
        center(
                g,
                (naming ? "Rename" : "Prices") + " • " + SettingsPanel.LEVEL[rules[naming ? 1 : 2]],
                x + 5,
                y + 3,
                CREAM_HI);
        for (int i = 0; i < 2; i++) {
            if (i == 0 && !canPrice || i == 1 && !canRename) continue;
            int bx = x + (i == 0 ? -64 : 2);
            boolean active = naming == (i == 1);
            animate(g, bx, y + 16, 62, 18, mx >= bx && mx < bx + 62 && my >= y + 16 && my < y + 34);
            panel(
                    g,
                    bx,
                    y + 16,
                    62,
                    18,
                    active ? GOLD : CREAM,
                    active ? GOLD_HI : CREAM_HI,
                    active ? GOLD_LO : CREAM_LO);
            center(g, i == 0 ? "Fixed price" : "Rename", bx + 31, y + 21, TEXT);
            g.pose().popPose();
        }
        center(g, font.plainSubstrByWidth(m.getString("name"), space), x, y + 39, TEXT);
        center(
                g,
                font.plainSubstrByWidth(
                        naming ? "Catalogue name" : "Auto  •  " + amount(m.getInt("automatic")),
                        space),
                x,
                y + 51,
                TEAL);
        well(g, x - 63, y + 63, 126, 18, TEAL);
        if (naming) star(g, x - 57, y + 68, true);
        else gem(g, x - 56, y + 69);
        editorField.render(g, mx, my, 0);
        button(g, x - 64, y + 85, 61, "Save", changedEntry(), mx, my);
        button(g, x + 2, y + 85, 62, naming ? "Reset" : "Use auto", canReset(), mx, my);
        boolean valid = naming ? FixedPrices.validName(editorField.getValue()) : validPrice();
        String hint =
                !valid
                        ? (naming ? "Enter a valid name" : "Enter 1 to 2,000,000,000")
                        : feedback.isEmpty()
                                ? (naming ? "Visible to all players" : "Ignores server percentage")
                                : feedback;
        center(g, font.plainSubstrByWidth(hint, space), x, y + 110, valid ? TEXT_SOFT : RED_LO);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (tab == 4 && admin && editorField.isFocused()) return editorField.charTyped(c, mods);
        return super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (tab == 4 && admin && editorField.isFocused()) {
            if (key == 256) {
                editorField.setFocused(false);
                return true;
            }
            if (key == 257 || key == 335) {
                if (changedEntry()) sounds.click();
                saveEdit(false);
                return true;
            }
            if (editorField.keyPressed(key, scan, mods)) return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    final SettingsPanel settings = new SettingsPanel(this);
    final net.minecraft.nbt.ListTag houses = new net.minecraft.nbt.ListTag();
    boolean confirm;
    HomeFilter filter = HomeFilter.ALL;
    HomeFilter[] filters = HomeFilter.values();

    int filterEdge(int i) {
        return 8 + i * (split - 9) / filters.length;
    }

    void drawFilters(GuiGraphics g, int mx, int my) {
        for (int i = 0; i < filters.length; i++) {
            var choice = filters[i];
            int leftEdge = filterEdge(i), width = filterEdge(i + 1) - leftEdge - 2;
            boolean hot = mx >= leftEdge && mx < leftEdge + width && my >= 31 && my < 51;
            boolean active = filter == choice;
            animate(g, leftEdge, 31, width, 20, hot);
            panel(
                    g,
                    leftEdge,
                    31,
                    width,
                    20,
                    active ? GOLD : hot ? CREAM_HI : CREAM,
                    active ? GOLD_HI : CREAM_HI,
                    active ? GOLD_LO : CREAM_LO);
            var pose = g.pose();
            pose.translate(leftEdge + width / 2, 41, 0);
            float scale = Math.min(1f, (width - 5f) / font.width(choice.label));
            pose.scale(scale, scale, 1);
            center(g, choice.label, 0, -4, TEXT);
            pose.popPose();
        }
    }

    String restore = "";
    int listY;

    boolean managing() {
        return tab == 7 || tab == 8;
    }

    boolean browsing() {
        return tab == 0 || tab == 4 || managing();
    }

    int[] tabs() {
        return Policy.tabs(canImport, admin, moderate);
    }

    int[] tools() {
        return java.util.stream.IntStream.of(4, 3, 7, 8)
                .filter(
                        i ->
                                i == 4 && (canRename || canPrice)
                                        || i == 3 && canPrice
                                        || i >= 7 && moderate)
                .toArray();
    }

    void page(int next) {
        tab = next;
        confirm = false;
        drag = false;
        editorField.setFocused(false);
        index = scroll = 0;
        fillList();
        select(index);
    }

    void addition() {
        if (!browsing()) return;
        String previous = houses.isEmpty() ? "" : house().getString("id");
        restore = previous;
        int first = scroll;
        fillList();
        if (houses.isEmpty()) return;
        if (!house().getString("id").equals(previous)) select(index);
        else scroll = net.minecraft.util.Mth.clamp(first, Math.max(0, index - rows + 1), index);
    }

    void fillList() {
        houses.clear();
        boolean showImports =
                canImport
                        || Client.houses.stream()
                                .anyMatch(v -> ((CompoundTag) v).getBoolean("mine"));
        filters =
                showImports
                        ? HomeFilter.values()
                        : new HomeFilter[] {HomeFilter.ALL, HomeFilter.FAVORITES};
        if (!showImports && filter == HomeFilter.IMPORTS) filter = HomeFilter.ALL;
        for (var item : Client.houses) {
            var m = (CompoundTag) item;

            if (tab == 7
                    ? m.getBoolean("review")
                    : !m.getBoolean("review")
                            && (tab != 8 || m.getBoolean("removable"))
                            && (tab != 0 || filter.matches(m))) houses.add(m);
        }
        listY = tab == 0 ? 57 : 33;
        rows = Math.max(1, (h - listY - 9) / 42);
        if (houses.size() > rows) rows = Math.max(1, (h - listY - 27) / 42);
        index = net.minecraft.util.Mth.clamp(index, 0, Math.max(0, houses.size() - 1));
        for (int i = 0; i < houses.size(); i++)
            if (houses.getCompound(i).getString("id").equals(restore)) {
                index = i;
                scroll = i;
                break;
            }
        restore = "";
        scroll = net.minecraft.util.Mth.clamp(scroll, 0, Math.max(0, houses.size() - rows));
    }

    BookScreen(BookScreen old) {
        this();
        if (java.util.Arrays.stream(tabs()).anyMatch(i -> i == old.tab)
                || java.util.Arrays.stream(tools()).anyMatch(i -> i == old.tab)) tab = old.tab;
        filter = old.filter;
        if (!old.houses.isEmpty()) restore = old.house().getString("id");
        settings.page = old.settings.page;
        if (old.tab == 2 && canImport) file = old.file;
        if (canPrice && canRename) naming = old.naming;
    }

    BookScreen() {
        super(Component.literal("Housy"));
        naming = !canPrice;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        w = Math.min(width - 10, 506);
        h = Math.min(height - 10, 322);
        left = (width - w) / 2;
        top = (height - h) / 2;
        split = w * 46 / 100;
        fillList();

        scroll = net.minecraft.util.Mth.clamp(scroll, 0, Math.max(0, houses.size() - rows));
        fixedCount = 0;
        for (int i = 0; i < houses.size(); i++)
            if (houses.getCompound(i).getBoolean("fixed")) fixedCount++;
        editorField =
                new net.minecraft.client.gui.components.EditBox(
                        font,
                        middle() - 43,
                        editorY() + 68,
                        101,
                        12,
                        Component.literal("House setting"));
        editorField.setBordered(false);
        editorField.setTextColor(CREAM_HI);
        editorField.setMaxLength(10);
        editorField.setFilter(v -> naming || v.matches("[0-9]*"));
        editorField.setResponder(v -> feedback = "");
        select(index);
    }

    CompoundTag house() {
        return houses.getCompound(index);
    }

    void select(int i) {
        if (houses.isEmpty()) return;
        index = i;
        confirm = false;
        if (!browsing()) return;
        if (tab == 4) {
            editSelected();
            return;
        }
        zoom = 1;
        pitch = 28;
        manual = false;
        String id = house().getString("id");
        if (!models.containsKey(id) && pending.add(id)) request("preview", id);
    }

    String amount(long n) {
        return String.format(java.util.Locale.US, "%,d", n);
    }

    int tab;
    java.nio.file.Path file;
    String status = "";
    boolean sending;
    final long opened = net.minecraft.Util.getMillis();

    void result(CompoundTag tag) {
        sending = false;
        if (tag.contains("notice")) {
            page(2);
            file = null;
            status = tag.getString("notice");
            return;
        }
        if (tag.contains("error")) {
            page(2);
            status = tag.getString("error");
            return;
        }
        filter = HomeFilter.ALL;
        page(0);
        for (int i = 0; i < houses.size(); i++)
            if (houses.getCompound(i).getString("id").equals(tag.getString("selected"))) {
                tab = 0;
                scroll = Math.min(i, Math.max(0, houses.size() - rows));
                select(i);
                break;
            }
    }

    private static final int IMPORT_BUTTON_Y = 131;
    private static final String FILE_LIMIT = (Imports.LIMIT >> 20) + " MiB";

    private void importLimit(GuiGraphics g, int x, int y, String label, String value) {
        String prefix = label + " • ";
        int width = font.width(prefix) + font.width(value);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        float scale = Math.min(1f, 252f / width);
        pose.scale(scale, scale, 1);
        text(g, font, prefix, -width / 2, 0, CREAM_HI);
        text(g, font, value, font.width(prefix) - width / 2, 0, GOLD_HI);
        pose.popPose();
    }

    void choose() {
        try (var stack = org.lwjgl.system.MemoryStack.stackPush()) {
            var filter =
                    stack.pointers(
                            stack.UTF8("*.nbt"),
                            stack.UTF8("*.schem"),
                            stack.UTF8("*.schematic"),
                            stack.UTF8("*.litematic"));
            String path =
                    org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog(
                            "Choose a trusted Java structure",
                            "",
                            filter,
                            "Minecraft structure",
                            false);
            if (path != null) {
                file = java.nio.file.Path.of(path);
                status = "";
            }
        } catch (RuntimeException | LinkageError e) {
            status = "File picker unavailable. Drop a file here.";
        }
    }

    @Override
    public void onFilesDrop(java.util.List<java.nio.file.Path> paths) {
        if (canImport && !sending && paths.size() == 1) {
            page(2);
            file = paths.get(0);
            status = "";
        }
    }

    void upload() {
        if (file == null || sending || !canImport || (!moderate && used >= rules[5])) return;
        String name = file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        if (!Schematics.accepts(name)) {
            status = "Choose a supported schematic.";
            return;
        }
        String key =
                name.substring(0, name.lastIndexOf('.'))
                        .replaceAll("[^a-z0-9_-]+", "_")
                        .replaceFirst("^[-_]+", "");
        if (key.isEmpty() || key.length() > 80) {
            status = "Rename with 1–80 letters or digits.";
            return;
        }
        try (var in = java.nio.file.Files.newInputStream(file)) {
            byte[] bytes = in.readNBytes(Imports.LIMIT + 1);
            if (bytes.length == 0 || bytes.length > Imports.LIMIT) {
                status = "Select a nonempty file up to " + FILE_LIMIT + ".";
                return;
            }
            sending = true;
            status = "Importing…";
            for (int i = 0; i < bytes.length; i += Imports.CHUNK) {
                int end = Math.min(bytes.length, i + Imports.CHUNK);
                var t = new CompoundTag();
                t.putString("action", "import");
                t.putString("ext", name.substring(name.lastIndexOf(46)));
                t.putInt("rev", revision);
                t.putString("id", key);
                t.putInt("at", i);
                t.putBoolean("last", end == bytes.length);
                t.putByteArray("data", java.util.Arrays.copyOfRange(bytes, i, end));
                Housy.CHANNEL.sendToServer(new Housy.Request(t));
            }
        } catch (Exception e) {
            sending = false;
            status = "Could not read or send file.";
        }
    }

    boolean canBuy() {
        return !houses.isEmpty()
                && models.containsKey(house().getString("id"))
                && ((rules[7] == 1 && mc.player.isCreative())
                        || bank >= house().getInt("price") - cash);
    }

    void center(GuiGraphics g, String text, int x, int y, int color) {
        Cozy.center(g, font, text, x, y, color);
    }

    int draft = percent;
    float zoom = 1, pitch = 28;
    long pressed = -1000;
    double px, py;
    final UiSounds sounds = new UiSounds();
    final java.util.Map<Integer, Long> hoverStart = new java.util.HashMap<>();

    void animate(GuiGraphics g, int x, int y, int width, int height, boolean hot) {
        sounds.control(x, y, width, height, false);
        animatePose(g, x, y, width, height, hot);
    }

    private void animatePose(GuiGraphics g, int x, int y, int width, int height, boolean hot) {
        int id = x + y * 1024;
        long now = net.minecraft.Util.getMillis();
        float lift = 0;
        if (hot)
            lift =
                    Cozy.easeOutBack(
                            Math.min(1f, (now - hoverStart.computeIfAbsent(id, i -> now)) / 150f));
        else hoverStart.remove(id);
        float squash =
                px >= x && px < x + width && py >= y && py < y + height
                        ? (float) Math.sin(Math.PI * Math.min(1, (now - pressed) / 160f))
                        : 0;
        var p = g.pose();
        p.pushPose();
        float cx = x + width / 2f, cy = y + height / 2f;
        p.translate(cx, cy - 2 * lift + 2 * squash, 0);
        p.scale(1 + 0.025f * lift + 0.06f * squash, 1 + 0.045f * lift - 0.12f * squash, 1);
        p.translate(-cx, -cy, 0);
    }

    void button(
            GuiGraphics g, int x, int y, int size, String label, boolean enabled, int mx, int my) {
        boolean hot = mx >= x && mx < x + size && my >= y && my < y + 20;
        if (enabled) sounds.control(x, y, size, 20, false);
        animatePose(g, x, y, size, 20, hot && enabled);
        Cozy.panel(
                g,
                x,
                y,
                size,
                20,
                !enabled ? GREY : hot ? GREEN_HI : GREEN,
                enabled ? GREEN_HI : GREY_HI,
                enabled ? GREEN_LO : GREY_LO);
        center(g, label, x + size / 2, y + 6, TEXT);
        g.pose().popPose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        sounds.begin();
        renderCatalogue(g, mx, my, partial);
        sounds.hover(mx - left, my - top);
    }

    private void renderCatalogue(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        String favoriteTip = null;
        mx -= left;
        my -= top;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(left, top, 0);
        popIn(g, opened, w / 2, h / 2);
        wood(g, 0, 0, w, h);
        title(g, font, "Housy", 10, 12);
        String[] labels = {"Homes", "Bank", "Import", "Prices", "Edit", "Admin", "Settings"};
        int slot = 0;
        for (int i : tabs()) {
            int x = 49 + slot++ * 51;
            boolean current = tab == i || i == 5 && (tab == 3 || tab == 4 || managing());
            boolean hot = mx >= x && mx < x + 49 && my >= 6 && my < 26;
            animate(g, x, 6, 49, 20, hot);
            panel(
                    g,
                    x,
                    6,
                    49,
                    20,
                    current ? GOLD : hot ? CREAM_HI : CREAM,
                    current ? GOLD_HI : CREAM_HI,
                    current ? GOLD_LO : CREAM_LO);
            center(g, labels[i], x + 24, 12, TEXT);
            pose.popPose();
        }
        String balance = amount(bank);
        if (font.width(balance) > w - 273 && admin)
            balance =
                    bank >= 1000000
                            ? (bank / 1000000) + "M"
                            : bank >= 1000 ? (bank / 1000) + "k" : balance;
        int bx = w - font.width(balance) - 12;
        if (bx >= 60 + slot * 51) {
            gem(g, bx - 10, 13);
            title(g, font, balance, bx, 12);
        }
        if (tab == 0) drawFilters(g, mx, my);
        if (!browsing() || houses.isEmpty()) {
            card(g, 7, listY - 2, w - 14, h - listY - 7);
            int x = w / 2, y = (h - 176) / 2;
            if (tab == 6) settings.layout(g, mx, my);
            else if (tab == 5) {
                center(g, "Catalogue administration", x, y + 38, TEAL);
                int k = 0;
                for (int tool : tools()) {
                    String name =
                            switch (tool) {
                                case 4 -> "Edit houses";
                                case 3 -> "Server prices";
                                case 7 ->
                                        "Review submissions • "
                                                + Client.houses.stream()
                                                        .filter(
                                                                v ->
                                                                        ((CompoundTag) v)
                                                                                .getBoolean(
                                                                                        "review"))
                                                        .count();
                                default -> "Remove structure";
                            };
                    button(g, x - 92, y + 56 + 26 * k++, 184, name, true, mx, my);
                }
            } else if (tab == 1) {
                center(g, "Emerald Bank", x, y + 40, TEXT);
                center(
                        g,
                        amount(bank) + " saved  •  " + amount(cash) + " carried",
                        x,
                        y + 54,
                        TEAL);

                button(g, x - 100, y + 69, 200, "Deposit all", cash > 0, mx, my);
                center(g, "Includes emeralds in shulker boxes", x, y + 92, TEXT_SOFT);

                center(g, "Withdraw up to 64", x, y + 107, TEXT);
                button(g, x - 100, y + 119, 97, "Emeralds", bank > 0, mx, my);
                button(g, x + 3, y + 119, 97, "Blocks", bank >= 9, mx, my);

                round(g, x - 79, y + 144, 158, 17, CREAM_LO);
                g.renderItem(blockIcon, x - 73, y + 144);
                text(g, font, "1 block", x - 54, y + 149, TEXT);
                center(g, "=", x - 8, y + 149, TEXT_SOFT);
                g.renderItem(emeraldIcon, x - 1, y + 144);
                text(g, font, "9 emeralds", x + 17, y + 149, TEAL);
            } else if (tab == 2) {
                center(g, "Import a house", x, y + 21, TEXT);
                center(g, "NBT • SCHEM • SCHEMATIC • LITEMATIC", x, y + 35, TEXT_SOFT);
                round(g, x - 130, y + 50, 260, 35, TEAL);
                importLimit(g, x, y + 56, "Maximum file size", FILE_LIMIT);
                importLimit(
                        g,
                        x,
                        y + 70,
                        "Maximum structure volume",
                        amount(rules[6]) + " block spaces");
                center(g, "Width × height × length • Includes air", x, y + 91, TEAL);
                well(g, x - 130, y + 106, 260, 19, CREAM_LO);
                center(
                        g,
                        file == null
                                ? "Drop a file here or click Choose file"
                                : font.plainSubstrByWidth(file.getFileName().toString(), 250),
                        x,
                        y + 112,
                        TEXT);
                button(g, x - 130, y + IMPORT_BUTTON_Y, 126, "Choose file", !sending, mx, my);
                button(
                        g,
                        x + 4,
                        y + IMPORT_BUTTON_Y,
                        126,
                        !moderate && rules[4] == 2 ? "Submit for review" : "Import structure",
                        file != null && !sending && (moderate || used < rules[5]),
                        mx,
                        my);
                center(
                        g,
                        moderate
                                ? "Shared with everyone"
                                : Policy.MODES[rules[4]]
                                        + " • Your imports • "
                                        + used
                                        + " of "
                                        + rules[5],
                        x,
                        y + 158,
                        TEXT_SOFT);
                center(
                        g,
                        font.plainSubstrByWidth(status, w - 28),
                        x,
                        y + 172,
                        status.startsWith("Submitted") ? TEAL : RED_LO);
            } else if (tab == 3) {
                center(g, "Server prices", x, y + 43, TEXT);
                center(g, "Automatic prices • currently " + percent + "%", x, y + 59, TEAL);
                button(g, x - 99, y + 77, 56, "- 5%", draft > 25, mx, my);
                button(g, x + 43, y + 77, 56, "+ 5%", draft < 200, mx, my);
                center(g, draft + "%", x, y + 83, TEXT);
                if (fixedCount > 0)
                    center(
                            g,
                            fixedCount == 1
                                    ? "1 home keeps its fixed price"
                                    : fixedCount + " homes keep their fixed prices",
                            x,
                            y + 105,
                            TEXT_SOFT);
                button(g, x - 100, y + 125, 86, "Reset", draft != 100, mx, my);
                button(g, x - 8, y + 125, 108, "Apply changes", draft != percent, mx, my);
            } else if (tab == 0 && filter != HomeFilter.ALL) {
                boolean favorites = filter == HomeFilter.FAVORITES;
                star(g, x - 3, h / 2 - 12, true);
                center(g, favorites ? "No favorites yet" : "No imports yet", x, h / 2 + 2, TEAL);
                center(
                        g,
                        favorites
                                ? "Click a star in All Homes to save a build."
                                : "Your available imports will appear here.",
                        x,
                        h / 2 + 18,
                        TEXT_SOFT);
            } else
                center(
                        g,
                        tab == 7
                                ? "No submissions waiting"
                                : tab == 8 ? "No imports to remove" : "No homes loaded",
                        x,
                        h / 2,
                        TEXT);
        } else {
            well(g, 6, listY - 3, split - 5, h - listY - 6, WOOD_DEEP);
            for (int i = 0; i < rows && i + scroll < houses.size(); i++) {
                var m = houses.getCompound(i + scroll);
                int y = listY + i * 42;
                boolean active = index == i + scroll;
                boolean hot = mx >= 8 && mx < split && my >= y && my < y + 40;
                animate(g, 8, y, split - 11, 40, hot);
                panel(
                        g,
                        8,
                        y,
                        split - 11,
                        40,
                        active ? TEAL : hot ? CREAM_HI : CREAM,
                        active ? TEAL_HI : CREAM_HI,
                        active ? TEAL_LO : CREAM_LO);
                text(
                        g,
                        font,
                        font.plainSubstrByWidth(
                                m.getString("name"), split - (m.getBoolean("fresh") ? 69 : 40)),
                        14,
                        y + 5,
                        active ? TEXT_LIGHT : TEXT);
                if (m.getBoolean("fresh")) {
                    round(g, split - 52, y + 3, 26, 12, GOLD);
                    center(g, "NEW", split - 39, y + 5, TEXT);
                }
                if (tab == 0) {
                    boolean saved = m.getBoolean("favorite");
                    boolean over = mx >= split - 24 && mx < split - 4 && my >= y && my < y + 18;
                    if (over) favoriteTip = saved ? "Remove from Favorites" : "Add to Favorites";
                    sounds.control(split - 24, y, 20, 18, true);
                    animatePose(g, split - 23, y + 2, 17, 14, over);
                    round(g, split - 23, y + 2, 17, 14, over ? WOOD : saved ? TEAL_LO : TEXT_SOFT);
                    star(g, split - 18, y + 5, saved);
                    pose.popPose();
                }
                String dim =
                        m.getInt("w")
                                + "×"
                                + m.getInt("h")
                                + "×"
                                + m.getInt("l")
                                + "  "
                                + amount(m.getInt("count"))
                                + " blocks";
                if (font.width(dim) > split - 22) dim = dim.replace(" blocks", "");
                text(g, font, dim, 14, y + 16, active ? CREAM : TEXT_SOFT);
                gem(g, 14, y + 28);
                text(
                        g,
                        font,
                        amount(m.getInt("price"))
                                + "  •  "
                                + (tab == 4
                                        ? (m.getBoolean("fixed") ? "Fixed" : "Auto")
                                        : m.getString("tier")),
                        23,
                        y + 27,
                        active ? GOLD_HI : TEAL);
                pose.popPose();
            }
            if (houses.size() > rows) {
                int footer = listY + rows * 42;
                sounds.control(6, footer, split - 6, h - 9 - footer, false);
                boolean more = scroll + rows < houses.size();
                int cy = (listY + rows * 42 + h - 9) / 2;
                String hint = more ? "Scroll down for more" : "Back to top";
                int cx = split / 2;
                int arrow = cx - font.width(hint) / 2 - 6;
                for (int i = 0; i < 4; i++) {
                    int line = cy + (more ? i - 2 : 1 - i);
                    g.fill(arrow - 3 + i, line, arrow + 4 - i, line + 1, GOLD_HI);
                }
                center(g, hint, cx + 6, cy - 4, CREAM_HI);
                g.fill(
                        split - 2,
                        listY + scroll * rows * 42 / houses.size(),
                        split,
                        listY + (scroll + rows) * rows * 42 / houses.size(),
                        GOLD);
            }
            int mid = (w + split) / 2;
            card(g, split + 4, 30, w - split - 11, h - 39);
            if (tab == 4) {
                editor(g, mx, my);
                pose.popPose();
                return;
            }
            well(g, split + 9, 36, w - split - 21, h - 94, 0xffc6dcd0);
            String author = house().getString("author");
            int inset = author.isEmpty() ? 0 : 18;
            if (inset > 0) {
                String label = author.startsWith("Generated by ") ? author : "By " + author;
                int limit = w - split - 41;
                if (font.width(label) > limit)
                    label = font.plainSubstrByWidth(label, limit - font.width("…")) + "…";
                int span = font.width(label) / 2 + 6;
                round(g, mid - span, 40, span * 2, 13, TEAL);
                center(g, label, mid, 43, CREAM_HI);
            }
            var model = models.get(house().getString("id"));
            if (model == null) center(g, "Loading…", mid, h / 2, TEAL);
            else {
                g.enableScissor(left + split + 10, top + 38 + inset, left + w - 13, top + h - 59);
                drawModel(g, model, mid, (h - 22 + inset) / 2, inset);
                g.disableScissor();
                if (!drag
                        && model.image() == null
                        && mx > split + 9
                        && mx < w - 12
                        && my >= 36
                        && my < h - 58) {
                    String hint =
                            w - split > 195 ? "Drag to turn • Scroll to zoom" : "Drag • Scroll";
                    int span = font.width(hint) / 2 + 5;
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 450);
                    round(g, mid - span, h - 74, 2 * span, 13, TEAL);
                    center(g, hint, mid, h - 71, CREAM_HI);
                    g.pose().popPose();
                }
            }
            if (model != null && house().getBoolean("fresh")) {
                house().remove("fresh");
                request("seen", house().getString("id"));
            }
            if (managing()) {
                String prompt =
                        confirm
                                ? (tab == 7 ? "Decline submission?" : "Archive this import?")
                                : "From " + house().getString("uploader");
                if (!confirm && house().getInt("replaced") > 0)
                    prompt += " • " + house().getInt("replaced") + " skipped";
                center(
                        g,
                        font.plainSubstrByWidth(prompt, w - split - 24),
                        mid,
                        h - 51,
                        confirm ? RED_LO : TEAL);
                int bw = (w - split - 28) / 2;
                button(
                        g,
                        split + 10,
                        h - 36,
                        bw,
                        confirm ? "Cancel" : tab == 7 ? "Approve" : "Back",
                        true,
                        mx,
                        my);
                button(
                        g,
                        split + 15 + bw,
                        h - 36,
                        bw,
                        confirm ? "Confirm" : tab == 7 ? "Decline" : "Remove",
                        true,
                        mx,
                        my);
                pose.popPose();
                return;
            }
            int n = house().getInt("replaced");
            center(
                    g,
                    n > 0
                            ? n + " blocks skipped"
                            : (rules[7] == 1 && mc.player.isCreative())
                                    ? "Creative • free"
                                    : "Available  " + amount(bank + cash),
                    mid,
                    h - 51,
                    n > 0 ? RED_LO : TEAL);
            button(
                    g,
                    split + 10,
                    h - 36,
                    w - split - 23,
                    model == null ? "Loading…" : canBuy() ? "Position house" : "Need more emeralds",
                    canBuy(),
                    mx,
                    my);
        }
        pose.popPose();
        if (favoriteTip != null)
            g.renderTooltip(font, Component.literal(favoriteTip), mx + left, my + top);
    }

    final Miniature miniature = new Miniature();

    @Override
    public void removed() {
        miniature.close();
        super.removed();
    }

    void drawModel(GuiGraphics g, Model model, int cx, int cy, int inset) {
        int available = w - split - 26, vertical = h - 102 - inset;
        if (model.image() != null) {
            float scale =
                    Math.min((float) available / model.width(), (float) vertical / model.height());
            int a = (int) (model.width() * scale), b = (int) (model.height() * scale);
            g.blit(model.image(), cx - a / 2, cy - b / 2, 0, 0, a, b, a, b);
            return;
        }
        long now = System.nanoTime();
        if (!drag && time != 0 && !manual) angle += (now - time) * 1.3e-8f;
        time = now;
        double x = house().getInt("w"), y = house().getInt("h"), z = house().getInt("l");
        double diagonal = Math.hypot(x, z);
        float scale =
                zoom * (float) Math.min(available / diagonal, vertical / (y + diagonal * 0.55));
        g.flush();
        var p = g.pose();
        p.pushPose();
        p.translate(cx, cy, 180);
        p.scale(scale, -scale, scale);
        p.mulPose(Axis.XP.rotationDegrees(pitch));
        p.mulPose(Axis.YP.rotationDegrees(angle));
        p.translate(-x / 2, -y / 2, -z / 2);
        miniature.prepare(model);
        miniature.render(p, (int) x, (int) y, (int) z);
        p.popPose();
        g.flush();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dy) {
        if ((tab == 0 || managing()) && x > left + split && x < left + w) {
            zoom = net.minecraft.util.Mth.clamp(zoom + (float) dy * .12f, .5f, 3f);
            return true;
        }
        scroll = net.minecraft.util.Mth.clamp(scroll - (int) Math.signum(dy), 0, Math.max(0, houses.size() - rows));
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        x -= left;
        y -= top;
        if (button == 1
                && (tab == 0 || managing())
                && x > split
                && x < w
                && y >= 30
                && y < h - 55) {
            sounds.click();
            manual = false;
            zoom = 1;
            pitch = 28;
            angle = 32;
            return true;
        }
        if (button != 0 || x < 0 || x >= w || y < 0 || y >= h) return false;
        sounds.click(x, y);
        px = x;
        py = y;
        pressed = net.minecraft.Util.getMillis();
        if (y < 30) {
            int slot = (int) (x - 49) / 51;
            if (x >= 49 && slot < tabs().length && y >= 6 && y < 26) page(tabs()[slot]);
        } else if (tab == 6) {
            settings.layout(null, (int) x, (int) y);
        } else if (tab == 5) {
            double row = y - (h - 176) / 2 - 56;
            if (Math.abs(x - w / 2) < 92 && row >= 0 && row % 26 < 20 && row / 26 < tools().length)
                page(tools()[(int) row / 26]);
        } else if (tab == 0 && x < split && y >= 31 && y < 51) {
            for (int i = 0; i < filters.length; i++) {
                if (x >= filterEdge(i) && x < filterEdge(i + 1) - 2 && filter != filters[i]) {
                    if (!houses.isEmpty()) restore = house().getString("id");
                    filter = filters[i];
                    page(0);
                    break;
                }
            }
        } else if (managing() && x >= split) {
            if (houses.isEmpty()) return true;
            if (y >= h - 36 && y < h - 16) {
                int bw = (w - split - 28) / 2;
                if (x >= split + 10 && x < split + 10 + bw) {
                    if (confirm) confirm = false;
                    else if (tab == 7) request("approve", house().getString("id"));
                    else page(5);
                } else if (x >= split + 15 + bw && x < split + 15 + 2 * bw) {
                    if (confirm) request("remove", house().getString("id"));
                    else confirm = true;
                }
            } else if (y < h - 55) drag = true;
        } else if (tab == 4 && x >= split) {
            if (!admin || houses.isEmpty()) return true;
            double dx = x - middle(), dy = y - editorY();
            if (dy >= 16 && dy < 34 && Math.abs(dx) <= 64 && Math.abs(dx) >= 2) {
                if ((dx > 0 ? canRename : canPrice) && naming != (dx > 0)) {
                    naming = dx > 0;
                    editSelected();
                }
                return true;
            }
            boolean field = Math.abs(dx) < 63 && dy >= 63 && dy < 81;
            editorField.setFocused(field);
            if (field) {
                editorField.moveCursorToEnd();
                editorField.setHighlightPos(0);
            }
            if (dy >= 85 && dy < 105) {
                if (dx >= -64 && dx < -3) saveEdit(false);
                if (dx >= 2 && dx < 64) saveEdit(true);
            }
        } else if (!browsing()) {
            y -= (h - 176) / 2;
            if (tab == 3 && canPrice) {
                double dx = x - w / 2;
                if (y >= 77 && y < 97 && Math.abs(dx) >= 43 && Math.abs(dx) < 99)
                    draft = net.minecraft.util.Mth.clamp(draft + (dx > 0 ? 5 : -5), 25, 200);
                if (y >= 125 && y < 145) {
                    if (dx >= -100 && dx < -14) draft = 100;
                    if (dx >= -8 && dx < 100 && draft != percent) {
                        var t = new CompoundTag();
                        t.putString("action", "prices");
                        t.putInt("percent", draft);
                        t.putInt("rev", revision);
                        Housy.CHANNEL.sendToServer(
                                new Housy.Request(t));
                    }
                }
            }
            if (tab == 1) {
                double dx = x - w / 2;
                if (dx >= -100 && dx < 100 && y >= 69 && y < 89 && cash > 0) request("deposit", "");
                if (y >= 119 && y < 139) {
                    if (dx >= -100 && dx < -3 && bank > 0) request("emeralds", "");
                    if (dx >= 3 && dx < 100 && bank >= 9) request("blocks", "");
                }
            }
            if (tab == 2
                    && !sending
                    && y >= IMPORT_BUTTON_Y
                    && y < IMPORT_BUTTON_Y + 20
                    && Math.abs(x - w / 2) <= 130) {
                if (x < w / 2 - 4) choose();
                else if (x >= w / 2 + 4) upload();
            }
        } else if (x < split && y >= listY) {
            int row = (int) (y - listY) / 42;
            if (row < rows && scroll + row < houses.size()) {
                if (tab == 0 && x >= split - 24 && x < split - 4 && y - listY - row * 42 < 18) {
                    var m = houses.getCompound(scroll + row);
                    request(
                            m.getBoolean("favorite") ? "unfavorite" : "favorite",
                            m.getString("id"));
                } else select(scroll + row);
            } else if (houses.size() > rows && y < h - 9)
                scroll =
                        scroll + rows < houses.size()
                                ? Math.min(scroll + rows, houses.size() - rows)
                                : 0;
        } else if (tab == 4) return true;
        else if (x >= split + 10 && x < w - 13 && y >= h - 36 && y < h - 16 && canBuy())
            start(house());
        else if (x >= split && y < h - 55) drag = true;
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int b, double dx, double dy) {
        if (drag) {
            manual = true;
            angle += (float) dx;
            pitch = net.minecraft.util.Mth.clamp(pitch + (float) dy, -75, 85);
        }
        return drag;
    }

    @Override
    public boolean mouseReleased(double x, double y, int b) {
        drag = false;
        return true;
    }
}
