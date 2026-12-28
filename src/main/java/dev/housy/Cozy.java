package dev.housy;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Hand-drawn cozy UI kit: chunky wood panels with soft bevels, cream cards, recessed slots, pixel
 * stars and emerald glyphs. Everything is drawn with plain fills so it stays crisp at every GUI
 * scale.
 */
public final class Cozy {
    public static final int OUT = 0xFF4A2A1F;
    public static final int WOOD = 0xFFA4633F,
            WOOD_HI = 0xFFC27D52,
            WOOD_LO = 0xFF7C452E,
            WOOD_DEEP = 0xFF6A3926;
    public static final int CREAM = 0xFFF4E8D2, CREAM_HI = 0xFFFFF8EA, CREAM_LO = 0xFFE0CDAE;
    public static final int STEEL = 0xFF7F97AD, STEEL_HI = 0xFFA3B8CA, STEEL_LO = 0xFF5D7387;
    public static final int TEAL = 0xFF2F5D57, TEAL_HI = 0xFF467A72, TEAL_LO = 0xFF22443F;
    public static final int GOLD = 0xFFF2B33D, GOLD_HI = 0xFFFFD06A, GOLD_LO = 0xFFC9852A;
    public static final int GREEN = 0xFF6DBE57, GREEN_HI = 0xFF93D67C, GREEN_LO = 0xFF4E9440;
    public static final int RED = 0xFFE0605A, RED_HI = 0xFFF08A84, RED_LO = 0xFFB04440;
    public static final int GREY = 0xFFB9AA9A, GREY_HI = 0xFFCFC2B4, GREY_LO = 0xFF95877A;
    public static final int TEXT = 0xFF4A2A1F, TEXT_SOFT = 0xFF8E6B55, TEXT_LIGHT = 0xFFFFF3DE;
    public static final int EMERALD = 0xFF3FBF6A, EMERALD_HI = 0xFF8EF0A8, EMERALD_LO = 0xFF23864A;

    /** Rect with 2px pixel-rounded corners. */
    public static void round(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x + 2, y, x + w - 2, y + h, c);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, c);
        g.fill(x, y + 2, x + w, y + h - 2, c);
    }

    /** Chunky bevelled panel: soft drop shadow, dark rim, light top edge, deep bottom lip. */
    public static void panel(GuiGraphics g, int x, int y, int w, int h, int fill, int hi, int lo) {
        round(g, x + 1, y + 3, w, h, 0x38000000);
        round(g, x, y, w, h, OUT);
        round(g, x + 1, y + 1, w - 2, h - 2, lo);
        round(g, x + 1, y + 1, w - 2, h - 4, fill);
        g.fill(x + 3, y + 2, x + w - 3, y + 3, hi);
        g.fill(x + 2, y + 3, x + 3, y + h - 5, blend(fill, hi, 0.5f));
    }

    public static void wood(GuiGraphics g, int x, int y, int w, int h) {
        panel(g, x, y, w, h, WOOD, WOOD_HI, WOOD_LO);
        // gentle grain: a few long soft streaks, never speckles
        for (int i = 0; i < 3; i++) {
            int yy = y + 8 + (h - 16) * (i + 1) / 4;
            g.fill(x + 6, yy, x + w - 6, yy + 1, 0x14FFFFFF);
            g.fill(x + 10, yy + 1, x + w - 14, yy + 2, 0x10000000);
        }
    }

    /** Cream card for content, slightly inset. */
    public static void card(GuiGraphics g, int x, int y, int w, int h) {
        round(g, x, y, w, h, WOOD_DEEP);
        round(g, x + 1, y + 1, w - 2, h - 2, CREAM);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, CREAM_LO);
        g.fill(x + 3, y + h - 3, x + w - 3, y + h - 2, CREAM_HI);
    }

    /** Recessed well (slots, bars). */
    public static void well(GuiGraphics g, int x, int y, int w, int h, int base) {
        round(g, x, y, w, h, darken(base, 0.35f));
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, base);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, darken(base, 0.2f));
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, blend(base, 0xFFFFFFFF, 0.2f));
    }

    public static void slot(GuiGraphics g, int x, int y) {
        well(g, x - 1, y - 1, 18, 18, 0xFF8B5137);
    }

    public static void star(GuiGraphics g, int x, int y, boolean full) {
        String[] m = {"...#...", "..###..", "#######", ".#####.", "..###..", ".##.##.", ".#...#."};
        int c = full ? GOLD : CREAM_LO, hi = full ? GOLD_HI : CREAM_HI;
        for (int r = 0; r < m.length; r++)
            for (int k = 0; k < 7; k++)
                if (m[r].charAt(k) == '#')
                    g.fill(x + k, y + r, x + k + 1, y + r + 1, r < 3 ? hi : c);
    }

    public static void stars(GuiGraphics g, int x, int y, int n) {
        for (int i = 0; i < 5; i++) star(g, x + i * 9, y, i < n);
    }

    /** Tiny emerald gem glyph, 5x6. */
    public static void gem(GuiGraphics g, int x, int y) {
        g.fill(x + 1, y, x + 4, y + 1, EMERALD_HI);
        g.fill(x, y + 1, x + 5, y + 4, EMERALD);
        g.fill(x + 1, y + 1, x + 2, y + 3, EMERALD_HI);
        g.fill(x + 1, y + 4, x + 4, y + 5, EMERALD_LO);
        g.fill(x + 2, y + 5, x + 3, y + 6, EMERALD_LO);
    }

    /** Active currency icon scaled to gem()'s footprint, falling back to gem() for emeralds. */
    public static void currencyIcon(GuiGraphics g, String itemId, int x, int y) {
        if (itemId == null || itemId.isEmpty() || itemId.equals("minecraft:emerald")) {
            gem(g, x, y);
            return;
        }
        var stack = Client.itemIcon(itemId, net.minecraft.world.item.Items.AIR);
        if (stack.isEmpty()) {
            gem(g, x, y);
            return;
        }
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x - 1, y - 1, 0);
        pose.scale(0.5f, 0.5f, 1f);
        g.renderItem(stack, 0, 0);
        pose.popPose();
    }

    public static void text(GuiGraphics g, Font f, String s, int x, int y, int c) {
        g.drawString(f, s, x, y, c, false);
    }

    public static void text(GuiGraphics g, Font f, Component s, int x, int y, int c) {
        g.drawString(f, s, x, y, c, false);
    }

    public static void center(GuiGraphics g, Font f, String s, int cx, int y, int c) {
        g.drawString(f, s, cx - f.width(s) / 2, y, c, false);
    }

    /** Light text with a soft dark drop, for titles on wood. */
    public static void title(GuiGraphics g, Font f, String s, int x, int y) {
        g.drawString(f, s, x + 1, y + 1, WOOD_DEEP, false);
        g.drawString(f, s, x, y, TEXT_LIGHT, false);
    }

    /** Opening pop: quick overshoot scale around the screen centre. Call pushPose before. */
    public static void popIn(GuiGraphics g, long openedAt, int cx, int cy) {
        float t = Math.min(1f, (Util.getMillis() - openedAt) / 220f);
        float s = easeOutBack(t) * 0.12f + 0.88f;
        g.pose().translate(cx, cy, 0);
        g.pose().scale(s, s, 1);
        g.pose().translate(-cx, -cy, 0);
    }

    public static float easeOutBack(float t) {
        float c1 = 1.70158f, c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(t - 1, 3) + c1 * (float) Math.pow(t - 1, 2);
    }

    public static int darken(int c, float f) {
        return blend(c, 0xFF000000, f);
    }

    public static int blend(int a, int b, float t) {
        int aa = a >>> 24, ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
        int ba = b >>> 24, br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return (int) (aa + (ba - aa) * t) << 24
                | (int) (ar + (br - ar) * t) << 16
                | (int) (ag + (bg - ag) * t) << 8
                | (int) (ab + (bb - ab) * t);
    }

    private Cozy() {}
}
