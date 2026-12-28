package dev.housy;

import static dev.housy.Cozy.*;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.Locale;

final class SiteScreen extends Screen {
    final UiSounds sounds = new UiSounds();
    final CompoundTag info;
    final long[] entered = new long[3];
    long opened = Util.getMillis();
    boolean confirm;
    String error = "";
    final boolean heavy;

    SiteScreen(CompoundTag info) {
        super(Component.literal(info == null ? "Preview style" : "Review your build"));
        this.info = info;
        heavy =
                info == null
                        && Client.selected != null
                        && Client.selected.getInt("count") > Miniature.LIMIT;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void option(
            GuiGraphics g,
            int mx,
            int my,
            int i,
            int x,
            int y,
            int w,
            String label,
            int color,
            boolean enabled) {
        if (enabled) sounds.control(x, y, w, 20, false);
        boolean hot = enabled && mx >= x && mx < x + w && my >= y && my < y + 20;
        long now = Util.getMillis();
        if (!hot) entered[i] = 0;
        else if (entered[i] == 0) entered[i] = now;
        float lift = hot ? easeOutBack(Math.min(1f, (now - entered[i]) / 145f)) : 0;
        if (!enabled) color = GREY;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x + w / 2f, y + 10 - 2 * lift, 0);
        pose.scale(1 + .025f * lift, 1 + .05f * lift, 1);
        int hi =
                color == GREEN
                        ? GREEN_HI
                        : color == GOLD
                                ? GOLD_HI
                                : color == TEAL ? TEAL_HI : color == GREY ? GREY_HI : CREAM_HI;
        panel(g, -w / 2, -10, w, 20, hot ? hi : color, hi, darken(color, .24f));
        center(g, font, label, 0, -4, color == TEAL ? CREAM_HI : TEXT);
        pose.popPose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        int x = width / 2, y = height / 2 - 80;
        g.fill(0, 0, width, height, 0x560c1820);
        g.pose().pushPose();
        popIn(g, opened, x, height / 2);
        wood(g, x - 144, y, 288, 160);
        round(g, x - 137, y + 6, 274, 19, confirm ? RED_LO : TEAL);
        center(
                g,
                font,
                confirm ? "Keep this build forever?" : title.getString(),
                x,
                y + 12,
                CREAM_HI);
        card(g, x - 137, y + 29, 274, 70);
        sounds.begin();
        if (info == null) {
            center(g, font, "Blueprint", x - 66, y + 38, TEAL);
            center(g, font, "Detailed", x + 66, y + 38, TEAL);
            g.fill(x, y + 36, x + 1, y + 70, CREAM_LO);
            center(g, font, "Simple shapes", x - 66, y + 51, TEXT);
            center(g, font, "Block textures", x + 66, y + 51, TEXT);
            center(g, font, "Lower GPU use", x - 66, y + 63, TEXT_SOFT);
            center(g, font, "More GPU use", x + 66, y + 63, TEXT_SOFT);
            center(
                    g,
                    font,
                    heavy ? "Large build • Blueprint only" : "Red areas show blocked positions",
                    x,
                    y + 82,
                    heavy ? RED_LO : TEAL);
            boolean detailed = Client.detailed && !heavy;
            option(
                    g,
                    mx,
                    my,
                    0,
                    x - 136,
                    y + 105,
                    132,
                    "Blueprint",
                    !detailed ? GOLD : CREAM,
                    true);
            option(g, mx, my, 1, x + 4, y + 105, 132, "Detailed", detailed ? GOLD : CREAM, !heavy);
            option(g, mx, my, 2, x - 136, y + 132, 272, "Resume positioning", TEAL, true);
        } else {
            var pos = net.minecraft.core.BlockPos.of(info.getLong("pos"));
            center(g, font, font.plainSubstrByWidth(info.getString("name"), 250), x, y + 36, TEXT);
            long reviewCost = info.getLong("cost");
            String costLabel =
                    reviewCost == 0
                            ? "Free"
                            : info.contains("formattedCost")
                                    ? info.getString("formattedCost")
                                    : String.format(Locale.US, "%,d emeralds", reviewCost);
            center(
                    g,
                    font,
                    pos.toShortString() + "  •  " + costLabel,
                    x,
                    y + 49,
                    TEAL);
            center(
                    g,
                    font,
                    confirm
                            ? "This ends undo for this house."
                            : (Client.usesBank
                                    ? "Undo refunds the full cost to your bank."
                                    : "Undo refunds the full cost."),
                    x,
                    y + 65,
                    confirm ? RED_LO : TEXT);
            center(
                    g,
                    font,
                    error.isEmpty()
                            ? (confirm
                                    ? "You can still edit blocks by hand."
                                    : "Review before changing blocks or contents.")
                            : font.plainSubstrByWidth(error, 260),
                    x,
                    y + 81,
                    error.isEmpty() ? TEXT_SOFT : RED_LO);
            option(
                    g,
                    mx,
                    my,
                    0,
                    x - 136,
                    y + 105,
                    132,
                    confirm ? "Go back" : "Undo & move",
                    TEAL,
                    true);
            option(
                    g,
                    mx,
                    my,
                    1,
                    x + 4,
                    y + 105,
                    132,
                    confirm ? "Confirm keep" : "Keep build",
                    confirm ? GOLD : GREEN,
                    true);
            option(
                    g,
                    mx,
                    my,
                    2,
                    x - 136,
                    y + 132,
                    272,
                    "Inspect • Use catalogue to return",
                    CREAM,
                    true);
        }
        sounds.hover(mx, my);
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0 || Util.getMillis() - opened < 220) return false;
        double dx = mx - width / 2, dy = my - height / 2 + 80;
        if (dx < -136 || dx >= 136) return false;
        if (dy >= 132 && dy < 152) {
            sounds.click();
            onClose();
            return true;
        }
        if (dy < 105 || dy >= 125 || dx >= -4 && dx < 4) return false;
        boolean right = dx >= 4;
        if (info == null && right && heavy) return true;
        sounds.click();
        if (info == null) {
            Client.detailed = right;
            Housy.DETAILED.set(right);
            Housy.DETAILED.save();
            return true;
        }
        if (right != confirm) {
            confirm = right;
            opened = Util.getMillis();
            error = "";
        } else {
            Client.request(right ? "keep" : "undo", info.getString("id"), info.getUUID("build"));
            onClose();
        }
        return true;
    }
}
