package dev.housy;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

// Per-screen hit areas keep audio aligned with enabled controls, including nested favorite stars.
final class UiSounds {
    private record Target(int x, int y, int width, int height, boolean favorite) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + width && my >= y && my < y + height;
        }
    }

    private final List<Target> targets = new ArrayList<>();
    private Target hovered;
    private long nextHover;

    void begin() {
        targets.clear();
    }

    void control(int x, int y, int width, int height, boolean favorite) {
        targets.add(new Target(x, y, width, height, favorite));
    }

    private Target at(double x, double y) {
        for (int i = targets.size() - 1; i >= 0; i--) {
            Target t = targets.get(i);
            if (t.contains(x, y)) return t;
        }
        return null;
    }

    void hover(int x, int y) {
        Target target = at(x, y);
        if (Objects.equals(target, hovered)) return;
        hovered = target;
        long now = Util.getMillis();
        if (target != null && now >= nextHover) {
            play(Housy.HOVER.get(), 0.60F);
            nextHover = now + 85;
        }
    }

    void click(double x, double y) {
        Target t = at(x, y);
        if (t == null) return;
        if (t.favorite) {
            play(Housy.FAVORITE.get(), 0.85F);
            nextHover = Util.getMillis() + 150;
        } else click();
    }

    void click() {
        play(Housy.CLICK.get(), 1.0F, 1.0F);
        nextHover = Util.getMillis() + 150;
    }

    void type() {
        play(Housy.HOVER.get(), 0.45F, 1.15F);
    }

    private static void play(SoundEvent sound, float volume) {
        play(sound, volume, 1.0F);
    }

    private static void play(SoundEvent sound, float volume, float pitch) {
        Minecraft.getInstance()
                .getSoundManager()
                .play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }
}
