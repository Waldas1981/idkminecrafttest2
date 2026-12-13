package dev.prism;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;

/** Small always-on status readout in the top-left corner. */
final class Hud implements HudElement {

    private static final int MINT = 0xff66f1d3,
        WHITE = 0xfff1f3ff,
        MUTED = 0xffa3aec9,
        LILAC = 0xffbbabff,
        DANGER = 0xffff8877;

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        Prism client = Prism.active();
        if (client == null || mc.player == null || mc.level == null || mc.gui.screen() != null) return;
        if (mc.gui.hud.isHidden()) return;
        Profile profile = client.profile();
        if (!profile.hud) return;
        Runner runner = client.runner();
        var font = mc.font;
        int x = 6, y = 6, w = 172, h = 67;
        g.fill(x, y, x + w, y + h, 0xa00b0f1c);
        g.fill(x, y, x + 2, y + h, MINT);
        g.text(font, "P R I S M   " + runner.phase(), x + 7, y + 5, MINT);
        Player target = runner.target();
        String who;
        if (target == null) who = profile.handsFree ? "Scanning for players" : "No target";
        else {
            float hearts = target.getHealth();
            double distance = mc.player.distanceTo(target);
            who = target.getName().getString() + "   " + String.format("%.1f", hearts) + " hp   " +
            String.format("%.1f", distance) + " m";
        }
        g.text(font, who, x + 7, y + 18, target == null ? MUTED : WHITE);
        String line;
        Move move = runner.move();
        if (move != null) line = move.label + "  " + (runner.line() == null ? "" : runner.line());
        else line = runner.line() == null ? "Idle" : runner.line();
        if (line.length() > 24) line = line.substring(0, 24);
        g.text(font, line, x + 7, y + 30, MUTED);
        g.text(font, "You " + String.format("%.1f", mc.player.getHealth()) + " hp", x + 7, y + 38,
            mc.player.getHealth() <= mc.player.getMaxHealth() * .35f ? DANGER : WHITE);
        int near = 0;
        for (Player other : mc.level.players()) {
            if (other != mc.player && other.isAlive() && mc.player.distanceToSqr(other) <= 10_000) near++;
        }
        String tool = mc.player.getMainHandItem().isEmpty()
            ? "hand"
            : mc.player.getMainHandItem().getHoverName().getString();
        if (tool.length() > 12) tool = tool.substring(0, 12);
        g.text(font, "K " + runner.kills() + "  D " + runner.deaths() + "  Near " + near + "  " + tool,
            x + 7, y + 47, MUTED);
        String why = runner.why() == null ? "thinking" : runner.why();
        if (why.length() > 27) why = why.substring(0, 27);
        g.text(font, why, x + 7, y + 57, LILAC);
    }
}
