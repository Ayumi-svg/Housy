package dev.housy;

import static dev.housy.Client.*;

import com.mojang.math.Axis;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

final class BookScreen extends Screen {
    int left, top, w, h, split, scroll, index, rows;
    boolean deposit, drag;
    float angle = 32;
    long time;
    static final int MINT = 0xff77edbd, WHITE = 0xffedf5f2, DIM = 0xffa9baba;

    BookScreen() {
        super(Component.literal("Housy"));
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
        rows = Math.max(1, (h - 37) / 42);
        select(index);
    }

    CompoundTag house() {
        return houses.getCompound(index);
    }

    void select(int i) {
        if (houses.isEmpty()) return;
        index = i;
        String id = house().getString("id");
        if (!models.containsKey(id) && pending.add(id)) request("preview", id);
    }

    String amount(long n) {
        return String.format(java.util.Locale.US, "%,d", n);
    }

    boolean canBuy() {
        return !houses.isEmpty() && bank >= house().getInt("price") - cash;
    }

    void center(GuiGraphics g, String text, int x, int y, int color) {
        g.drawCenteredString(font, text, x, y, color);
    }

    void button(
            GuiGraphics g, int x, int y, int size, String label, boolean enabled, int mx, int my) {
        boolean hover = mx >= x && mx < x + size && my >= y && my < y + 20;
        g.fill(x, y, x + size, y + 20, !enabled ? 0xff313f44 : hover ? 0xff97ffd4 : MINT);
        center(g, label, x + size / 2, y + 6, enabled ? 0xff102522 : DIM);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        mx -= left;
        my -= top;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(left, top, 0);
        g.fill(0, 0, w, h, 0xff111e24);
        g.fill(0, 0, w, 28, 0xff20353a);
        g.drawString(font, "HOUSY", 10, 10, MINT);
        g.drawString(font, "Homes", 63, 10, deposit ? DIM : WHITE);
        g.drawString(font, "Deposit", 113, 10, deposit ? WHITE : DIM);
        g.fill(deposit ? 110 : 60, 26, deposit ? 154 : 100, 28, MINT);
        String balance = "Bank  " + amount(bank);
        g.drawString(font, balance, w - 10 - font.width(balance), 10, MINT);
        if (deposit) {
            int x = w / 2;
            center(g, "Catalogue Bank", x, 41, WHITE);
            center(g, amount(bank) + " saved   /   " + amount(cash) + " carried", x, 57, MINT);
            button(g, x - 100, 79, 200, "Deposit all • including shulkers", cash > 0, mx, my);
            button(g, x - 100, 105, 200, "Withdraw up to 64 emeralds", bank > 0, mx, my);
            button(g, x - 100, 131, 200, "Withdraw up to 64 blocks", bank >= 9, mx, my);
            center(g, "1 block = 9 emeralds", x, 161, DIM);
        } else if (houses.isEmpty()) center(g, "No houses loaded", w / 2, h / 2, DIM);
        else {
            for (int i = 0; i < rows && i + scroll < houses.size(); i++) {
                var m = houses.getCompound(i + scroll);
                int y = 33 + i * 42;
                boolean active = index == i + scroll;
                g.fill(
                        5,
                        y,
                        split - 3,
                        y + 40,
                        active
                                ? 0xff274743
                                : mx < split && my >= y && my < y + 40 ? 0xff25373e : 0xff1a2b31);
                if (active) g.fill(5, y, 7, y + 40, MINT);
                g.drawString(
                        font,
                        font.plainSubstrByWidth(m.getString("name"), split - 19),
                        11,
                        y + 4,
                        WHITE);
                String dim =
                        m.getInt("w")
                                + "×"
                                + m.getInt("h")
                                + "×"
                                + m.getInt("l")
                                + "  "
                                + amount(m.getInt("count"))
                                + " blocks";
                g.drawString(font, dim, 11, y + 15, DIM);
                g.drawString(
                        font,
                        m.getString("tier") + "   " + amount(m.getInt("price")) + " emeralds",
                        11,
                        y + 27,
                        MINT);
            }
            if (houses.size() > rows)
                g.fill(
                        split - 2,
                        33 + scroll * rows * 42 / houses.size(),
                        split,
                        33 + (scroll + rows) * rows * 42 / houses.size(),
                        MINT);
            int mid = (w + split) / 2;
            g.fill(split + 5, 33, w - 5, h - 55, 0xff1b3037);
            var model = models.get(house().getString("id"));
            if (model == null) center(g, "Loading…", mid, h / 2, DIM);
            else {
                g.enableScissor(left + split + 5, top + 33, left + w - 5, top + h - 55);
                drawModel(g, model, mid, (h - 22) / 2);
                g.disableScissor();
            }
            center(g, "Available  " + amount(bank + cash), mid, h - 45, DIM);
            button(
                    g,
                    split + 6,
                    h - 30,
                    w - split - 12,
                    canBuy() ? "Position house" : "More emeralds needed",
                    canBuy(),
                    mx,
                    my);
        }
        pose.popPose();
    }

    void drawModel(GuiGraphics g, Model model, int cx, int cy) {
        int available = w - split - 18, vertical = h - 98;
        if (model.image() != null) {
            float scale =
                    Math.min((float) available / model.width(), (float) vertical / model.height());
            int a = (int) (model.width() * scale), b = (int) (model.height() * scale);
            g.blit(model.image(), cx - a / 2, cy - b / 2, 0, 0, a, b, a, b);
            return;
        }
        long now = System.nanoTime();
        if (!drag && time != 0) angle += (now - time) * 1.3e-8f;
        time = now;
        double x = house().getInt("w"), y = house().getInt("h"), z = house().getInt("l");
        double diagonal = Math.hypot(x, z);
        float scale = (float) Math.min(available / diagonal, vertical / (y + diagonal * 0.55));
        g.flush();
        var p = g.pose();
        p.pushPose();
        p.translate(cx, cy, 180);
        p.scale(scale, -scale, scale);
        p.mulPose(Axis.XP.rotationDegrees(28));
        p.mulPose(Axis.YP.rotationDegrees(angle));
        p.translate(-x / 2, -y / 2, -z / 2);
        var renderer = mc.getBlockRenderer();
        for (var v : model.blocks()) {
            p.pushPose();
            p.translate(v.x(), v.y(), v.z());
            renderer.renderSingleBlock(
                    v.state(),
                    p,
                    g.bufferSource(),
                    LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY);
            p.popPose();
        }
        p.popPose();
        g.flush();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        scroll = Math.clamp(scroll - (int) Math.signum(dy), 0, Math.max(0, houses.size() - rows));
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        x -= left;
        y -= top;
        if (button != 0 || x < 0 || x >= w || y < 0 || y >= h) return false;
        if (y < 28) {
            if (x >= 56 && x < 159) deposit = x >= 105;
        } else if (deposit) {
            if (Math.abs(x - w / 2) <= 100 && y >= 79 && y < 151 && (y - 79) % 26 < 20)
                request(new String[] {"deposit", "emeralds", "blocks"}[(int) (y - 79) / 26], "");
        } else if (x < split && y >= 33) {
            int row = (int) (y - 33) / 42;
            if (row < rows && scroll + row < houses.size()) select(scroll + row);
        } else if (x >= split + 6 && x < w - 6 && y >= h - 30 && y < h - 10 && canBuy())
            start(house());
        else if (x >= split && y < h - 55) drag = true;
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int b, double dx, double dy) {
        if (drag) angle += (float) dx;
        return drag;
    }

    @Override
    public boolean mouseReleased(double x, double y, int b) {
        drag = false;
        return true;
    }
}
