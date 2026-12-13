package dev.prism;

import static com.mojang.blaze3d.platform.InputConstants.*;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class Panel extends Screen {

    private static final String[] TABS = { "Sword", "Mace", "Traps", "Defence", "Mind", "Math" };
    private static final int MINT = 0xff66f1d3,
        WHITE = 0xfff1f3ff,
        MUTED = 0xffa3aec9,
        LILAC = 0xffbbabff;
    private final Profile p;
    private final Runner runner;
    private final Bindings bindings;
    private final List<Area> areas = new ArrayList<>();
    private int tab, mx, my;
    private boolean saved = true;

    private record Area(int x, int y, int w, int h, Runnable action) {
        boolean contains(double a, double b) {
            return a >= x && a < x + w && b >= y && b < y + h;
        }
    }

    Panel(Profile profile, Bindings bindings, Runner runner) {
        super(Component.literal("Prism"));
        p = profile;
        this.runner = runner;
        this.bindings = bindings;
    }

    public boolean isPauseScreen() {
        return false;
    }

    public boolean keyPressed(KeyEvent e) {
        if (e.key() == KEY_LBRACKET || e.key() == KEY_RBRACKET) {
            onClose();
            return true;
        }
        return super.keyPressed(e);
    }

    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (e.button() != MOUSE_BUTTON_LEFT) return false;
        for (Area a : areas)
            if (a.contains(e.x(), e.y())) {
                a.action.run();
                saved = p.save();
                return true;
            }
        return false;
    }

    private boolean area(int x, int y, int w, int h, Runnable action) {
        Area a = new Area(x, y, w, h, action);
        areas.add(a);
        return a.contains(mx, my);
    }

    private void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int c) {
        g.fill(x + 2, y, x + w - 2, y + h, c);
        g.fill(x, y + 2, x + 2, y + h - 2, c);
        g.fill(x + w - 2, y + 2, x + w, y + h - 2, c);
    }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int c) {
        g.text(font, s, x, y, c);
    }

    private void button(GuiGraphicsExtractor g, String s, int x, int y, int w, boolean active, Runnable action) {
        boolean hot = area(x, y, w, 16, action);
        box(g, x, y, w, 16, hot ? 0xff51467c : active ? 0xff413565 : 0xff202638);
        text(g, s, x + (w - font.width(s)) / 2, y + 4, active ? WHITE : hot ? MINT : MUTED);
    }

    private void timing(GuiGraphicsExtractor g, int x, int y, int w, boolean jitter) {
        text(
            g,
            (jitter ? "Jitter  +" : "Delay  ") + (jitter ? p.variation : p.delay) * 50 + " ms",
            x + 3,
            y + 4,
            MUTED
        );
        button(g, "-", x + w - 38, y, 17, false, () -> adjust(jitter, -1));
        button(g, "+", x + w - 18, y, 17, false, () -> adjust(jitter, 1));
    }

    private void adjust(boolean jitter, int delta) {
        if (jitter) p.variation = Math.clamp(p.variation + delta, 0, 5);
        else p.delay = Math.clamp(p.delay + delta, 1, 10);
    }

    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        areas.clear();
        mx = mouseX;
        my = mouseY;
        int w = Math.min(402, width - 12),
            h = Math.min(254, height - 10),
            x = (width - w) / 2,
            y = (height - h) / 2;
        g.fill(0, 0, width, height, 0x8a080918);
        box(g, x - 1, y - 1, w + 2, h + 2, 0xff4b4767);
        box(g, x, y, w, h, 0xff111425);
        for (int i = -7; i <= 7; i++) {
            int r = 5 - (Math.abs(i) * 5) / 7;
            g.fill(x + 16 - r, y + 16 + i, x + 17 + r, y + 17 + i, i < 0 ? MINT : LILAC);
        }
        text(g, "P R I S M", x + 29, y + 12, WHITE);
        button(g, p.auto ? "Auto: ON" : "Auto: OFF", x + 84, y + 8, 56, p.auto, () -> p.auto = !p.auto);
        button(g, p.walk ? "Walk: ON" : "Walk: OFF", x + 143, y + 8, 50, p.walk, () -> p.walk = !p.walk);
        button(g, p.assist ? "Assist ON" : "Assist OFF", x + 196, y + 8, 58, p.assist, () ->
            p.assist = !p.assist
        );
        button(g, p.handsFree ? "Hands ON" : "Hands OFF", x + 257, y + 8, 56, p.handsFree, () ->
            p.handsFree = !p.handsFree
        );
        text(g, p.enabled.size() + " on", x + w - 64, y + 12, MINT);
        button(g, "x", x + w - 25, y + 8, 17, false, this::onClose);
        int tw = (w - 16) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            int id = i;
            button(g, TABS[i], x + 9 + i * tw, y + 31, tw - 3, tab == i, () -> tab = id);
            if (tab == i) g.fill(x + 15 + i * tw, y + 46, x + tw + i * tw - 1, y + 47, LILAC);
        }
        int cw = (w - 16) / 3,
            rh = (h - 122) / 5,
            n = 0;
        String hint = !p.auto
            ? "Auto paused    /    @ Stop all"
            : p.handsFree
                ? "Hands-free: aim at a player once to start"
                : "Hold Attack while your crosshair is on a player";
        for (Move m : Move.values())
            if (m.section == tab && !m.internal()) {
                int a = x + 9 + (n % 3) * cw,
                    b = y + 54 + (n / 3) * rh;
                n++;
                boolean hot = area(a, b, cw - 4, rh - 3, () -> p.toggle(m)),
                    on = p.enabled.contains(m);
                if (hot) hint = m.hint;
                box(g, a, b, cw - 4, rh - 3, hot ? 0xff343856 : on ? 0xff1a363d : 0xff1c2133);
                int mid = b + (rh - 3) / 2;
                if (!p.combo && p.selected == m) g.fill(a, b + 3, a + 2, b + rh - 6, MINT);
                text(g, m.label, a + 6, mid - 4, on ? MINT : WHITE);
                int s = a + cw - 27;
                box(g, s, mid - 5, 19, 10, on ? MINT : 0xff46516b);
                box(g, s + (on ? 11 : 2), mid - 3, 6, 6, on ? 0xff102b31 : WHITE);
            }
        int row = y + 54 + 4 * rh;
        int qw = (w - 16) / 5;
        button(
            g,
            "Combo: " + (p.combo && p.auto ? "ON" : "OFF"),
            x + 9,
            row,
            qw - 4,
            p.combo && p.auto,
            () -> {
                p.combo = !p.auto || !p.combo;
                p.auto = true;
            }
        );
        button(g, p.fast ? "Fast: ON" : "Fast: OFF", x + 9 + qw, row, qw - 4, p.fast, () ->
            p.fast = !p.fast
        );
        button(g, "Match kit", x + 9 + 2 * qw, row, qw - 4, false, () -> {
            p.matchKit(new Loadout(Minecraft.getInstance())::ready);
        });
        button(g, p.allReady() ? "All ready" : "All moves", x + 9 + 3 * qw, row, qw - 4, false, p::all);
        button(g, "Eat <" + p.eatBelow + "%", x + 9 + 4 * qw, row, qw - 4, p.eatBelow >= 70, () ->
            p.eatBelow = p.eatBelow >= 80 ? 50 : p.eatBelow + 10
        );
        if (tab == 4) {
            int by = y + 54 + rh;
            int hw = (cw - 8) / 2;
            button(g, p.hud ? "HUD: ON" : "HUD: OFF", x + 9, by, hw, p.hud, () -> p.hud = !p.hud);
            button(g, p.learning ? "Learn: ON" : "Learn: OFF", x + 13 + hw, by, hw, p.learning, () ->
                p.learning = !p.learning
            );
            text(g, "Brain: " + runner.phase(), x + 17 + 2 * hw, by + 4, MINT);
            text(g, "K " + runner.kills() + "  /  D " + runner.deaths() + "  /  Swaps " + runner.toolSwaps(), x + 12, by + 21, MUTED);
            text(g, "Foe: " + (runner.foeLine().isEmpty() ? "unseen" : runner.foeLine()), x + 12, by + 31, WHITE);
            String why = runner.why() == null ? "thinking" : runner.why();
            while (font.width(why) > w - 30) why = why.substring(0, why.length() - 1);
            text(g, "Why: " + why, x + 12, by + 41, LILAC);
            text(g, "Learned arms " + runner.learnedArms(), x + 12, by + 51, MUTED);
            hint = "Prediction + opponent model + UCB bandit pick the move";
        }
        if (tab == 5) {
            int ly = y + 56;
            for (String line : runner.mathLines()) {
                text(g, line, x + 12, ly, WHITE);
                ly += 11;
            }
            text(g, "Beta priors, UCB1-Tuned and kill odds - live", x + 12, ly + 3, MUTED);
            hint = "Every number above is computed this tick from geometry and history";
        }
        if (my >= row && my < row + 16 && mx >= x + 9 && mx < x + w - 9) {
            hint = switch ((mx - x - 9) / qw) {
                case 0 -> "ON: pick by situation. OFF: fixed order.";
                case 1 -> "Swing as soon as the cooldown allows";
                case 2 -> "Enable every move your inventory can run";
                case 3 -> "Adds shield, potions, apple and offhand totem";
                default -> "Eat, drink and shield below this much health";
            };
        }
        boolean keys = my >= y + h - 24 && my < y + h && mx >= x + 9 && mx < x + w - 64;
        if (keys) hint =
            "Use " + bindings.use() + "  /  Attack " + bindings.attack() + "  /  Jump " + bindings.jump() +
            "  /  Sneak " + bindings.sneak();
        while (hint.length() > 1 && font.width(hint) > w - 24) hint = hint.substring(0, hint.length() - 1);
        text(g, saved ? hint : "Could not save config", x + 12, y + h - 63, saved ? LILAC : 0xffff8877);
        g.fill(x + 10, y + h - 49, x + w - 10, y + h - 48, 0xff31354a);
        timing(g, x + 9, y + h - 43, cw - 4, false);
        timing(g, x + 9 + cw, y + h - 43, cw - 4, true);
        String status = !p.auto
            ? "Auto paused"
            : p.enabled.isEmpty()
                ? "Enable a move to start"
                : runner.automatic()
                    ? "Running a sequence"
                    : runner.engaged()
                        ? "Fighting / @ to stop"
                        : p.handsFree
                            ? "Aim at a player to start"
                            : "Hold Attack + aim at a player";
        if (keys) status = "Slots: " + bindings.hotbar();
        while (status.length() > 1 && font.width(status) > w - 80) status = status.substring(
            0,
            status.length() - 1
        );
        text(g, status, x + 12, y + h - 17, MINT);
        button(g, "All off", x + w - 63, y + h - 21, 52, false, () -> {
            runner.shutdown(Minecraft.getInstance());
            p.allOff();
        });
    }
}
