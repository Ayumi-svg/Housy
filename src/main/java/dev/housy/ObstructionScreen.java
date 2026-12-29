package dev.housy;

import static dev.housy.Cozy.*;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.*;

final class ObstructionScreen extends Screen {
    final UiSounds sounds = new UiSounds();
    final UUID ticket;
    final int missing;
    final String skipped, entities, charge;
    final boolean hasBlocks, hasEntities;
    final long opened = net.minecraft.Util.getMillis();

    ObstructionScreen(CompoundTag reply) {
        super(Component.literal(reply.getString("message")));
        ticket = reply.getUUID("ticket");
        missing = reply.getInt("missing");
        hasBlocks = missing > 0;
        entities = reply.getString("entities");
        hasEntities = !entities.isEmpty();
        long price = reply.getLong("cost");
        skipped =
                hasBlocks
                        ? String.format(
                                Locale.US,
                                "%,d house block%s will be skipped.",
                                missing,
                                missing == 1 ? "" : "s")
                        : "";
        charge =
                price == 0
                        ? "Creative • Free"
                        : "Full price • "
                                + (reply.contains("formattedCost")
                                        ? reply.getString("formattedCost")
                                        : String.format(
                                                Locale.US,
                                                "%,d emerald%s",
                                                price,
                                                price == 1 ? "" : "s"));
    }

    private int extraHeight() {
        return hasBlocks && hasEntities ? 18 : 0;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        int extra = extraHeight();
        int x = width / 2, y = height / 2 - (74 + extra / 2);
        g.fill(0, 0, width, height, 0x700d1216);
        g.pose().pushPose();
        popIn(g, opened, x, height / 2);
        wood(g, x - 144, y, 288, 148 + extra);
        round(g, x - 137, y + 6, 274, 19, RED_LO);
        center(g, font, title.getString(), x, y + 12, CREAM_HI);
        card(g, x - 137, y + 29, 274, 86 + extra);
        if (hasBlocks && hasEntities) {
            center(g, font, skipped, x, y + 36, RED_LO);
            center(
                    g,
                    font,
                    font.plainSubstrByWidth("Entities: " + entities, 258),
                    x,
                    y + 48,
                    RED_LO);
            center(g, font, "Building anyway may suffocate or kill them.", x, y + 60, RED_LO);
            center(g, font, charge, x, y + 74, TEAL);
            g.fill(x - 112, y + 88, x + 112, y + 89, CREAM_LO);
            center(g, font, "Tip • Reposition or move highlighted entities", x, y + 95, TEXT_SOFT);
            center(g, font, "out of the build area.", x, y + 107, TEXT_SOFT);
        } else if (hasEntities) {
            center(g, font, font.plainSubstrByWidth(entities, 258), x, y + 37, RED_LO);
            center(g, font, "Building anyway may suffocate or kill them.", x, y + 50, RED_LO);
            center(g, font, charge, x, y + 65, TEAL);
            g.fill(x - 112, y + 79, x + 112, y + 80, CREAM_LO);
            center(g, font, "Tip • Move or lure highlighted entities", x, y + 86, TEXT_SOFT);
            center(g, font, "outside the preview before building.", x, y + 98, TEXT_SOFT);
        } else {
            center(g, font, skipped, x, y + 37, RED_LO);
            center(g, font, "Your existing blocks will stay in place.", x, y + 50, TEXT);
            center(g, font, charge, x, y + 65, TEAL);
            g.fill(x - 112, y + 79, x + 112, y + 80, CREAM_LO);
            center(g, font, "Tip • Move or raise the preview until", x, y + 86, TEXT_SOFT);
            center(g, font, "the red areas disappear.", x, y + 98, TEXT_SOFT);
        }
        sounds.begin();
        int btnY = y + 120 + extra;
        for (int i = 0; i < 2; i++) {
            int left = i == 0 ? x - 136 : x + 4;
            sounds.control(left, btnY, 132, 20, false);
            boolean hot = mx >= left && mx < left + 132 && my >= btnY && my < btnY + 20;
            boolean back = i == 0;
            panel(
                    g,
                    left,
                    btnY - (hot ? 1 : 0),
                    132,
                    20,
                    back ? (hot ? TEAL_HI : TEAL) : (hot ? GOLD_HI : GOLD),
                    back ? TEAL_HI : GOLD_HI,
                    back ? TEAL_LO : GOLD_LO);
            center(
                    g,
                    font,
                    back ? "Reposition" : "Build anyway",
                    left + 66,
                    btnY + 6 - (hot ? 1 : 0),
                    back ? CREAM_HI : TEXT);
        }
        sounds.hover(mx, my);
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0 || net.minecraft.Util.getMillis() - opened < 220) return false;
        int extra = extraHeight();
        x -= width / 2;
        y -= height / 2 - (74 + extra / 2);
        if (y < 120 + extra || y >= 140 + extra) return false;
        if (x >= -136 && x < -4) {
            sounds.click();
            onClose();
            return true;
        }
        if (x >= 4 && x < 136) {
            sounds.click();
            onClose();
            Client.submit(ticket, hasEntities);
            return true;
        }
        return false;
    }
}
