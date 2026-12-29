package com.bedwatch.hud;

import com.bedwatch.config.BedWatchConfig;
import com.bedwatch.detect.AlertType;
import com.bedwatch.detect.Detector;
import com.bedwatch.gui.HudEditScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class HudRenderer {
    private HudRenderer() {}

    public static final int RADAR_W = 90, RADAR_H = 90;
    public static final int METER_W = 130, METER_H = 30;
    public static final int BANNER_W = 220, BANNER_H = 44;

    public static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        BedWatchConfig cfg = BedWatchConfig.get();
        if (!cfg.enabled || mc.player == null || mc.options.hideGui || mc.screen instanceof HudEditScreen) return;

        List<Detector.Banner> banners = Detector.banners();
        if (cfg.edgeFlash) flash(g, cfg, banners);
        if (cfg.radar && Detector.bed() != null) radar(g, cfg, false);
        if (cfg.proximityHud && Detector.proximity() != null) meter(g, cfg, Detector.proximity());
        if (!banners.isEmpty()) banners(g, cfg, banners);
    }

    /** Top-left pixel of an element on the current screen. */
    public static int[] origin(GuiGraphics g, BedWatchConfig.HudSpot spot, int w, int h) {
        float s = spot.scale / 100f;
        return new int[]{
                Math.round(spot.x * Math.max(0, g.guiWidth() - w * s)),
                Math.round(spot.y * Math.max(0, g.guiHeight() - h * s))};
    }

    private static void begin(GuiGraphics g, BedWatchConfig.HudSpot spot, int w, int h) {
        int[] o = origin(g, spot, w, h);
        g.pose().pushMatrix();
        g.pose().translate(o[0], o[1]);
        g.pose().scale(spot.scale / 100f, spot.scale / 100f);
    }

    public static void radar(GuiGraphics g, BedWatchConfig cfg, boolean demo) {
        Minecraft mc = Minecraft.getInstance();
        begin(g, cfg.radarSpot, RADAR_W, RADAR_H);
        int c = RADAR_W / 2;
        int r = c - 1;
        double scale = (double) r / Math.max(1, cfg.radarRange);

        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.sqrt(r * r - dy * dy);
            g.fill(c - half, c + dy, c + half + 1, c + dy + 1, cfg.radarBackground);
        }
        ring(g, c, r, cfg.radarRing);
        int warn = (int) Math.round(cfg.bedRadius * scale);
        if (warn < r) ring(g, c, warn, cfg.radarWarnRing);
        square(g, c, c, 3, cfg.bedColor);

        float yaw = 180; // yaw 180 = north at the top
        if (cfg.radarMode == BedWatchConfig.RadarMode.FOLLOW_MY_VIEW && mc.player != null) yaw = mc.player.getYRot();

        BlockPos bed = Detector.bed();
        if (demo || bed == null) {
            square(g, c + 14, c - 20, 2, cfg.enemyColor);
            square(g, c - 8, c + 12, 2, cfg.meColor);
            square(g, c - 18, c + 4, 2, cfg.teamColor);
        } else if (mc.player != null) {
            Vec3 center = Vec3.atCenterOf(bed);
            for (Detector.Blip b : Detector.blips()) {
                if (b.teammate() && !cfg.radarShowTeammates) continue;
                double far = Math.hypot(b.pos().x - center.x, b.pos().z - center.z);
                if (far > cfg.radarRange * 1.5) continue;
                dot(g, center, b.pos(), yaw, scale, c, r, b.teammate() ? cfg.teamColor : cfg.enemyColor);
            }
            dot(g, center, mc.player.position(), yaw, scale, c, r, cfg.meColor);
        }
        if (cfg.radarMode == BedWatchConfig.RadarMode.NORTH_UP) {
            g.drawString(mc.font, "N", c - 2, 3, 0xFFFFFFFF, true);
        }
        g.pose().popMatrix();
    }

    private static void dot(GuiGraphics g, Vec3 center, Vec3 pos, float yaw, double scale, int c, int r, int color) {
        double dx = pos.x - center.x, dz = pos.z - center.z;
        double sin = Math.sin(Math.toRadians(yaw)), cos = Math.cos(Math.toRadians(yaw));
        double x = (-dx * cos - dz * sin) * scale;
        double y = -(-dx * sin + dz * cos) * scale;
        double length = Math.hypot(x, y);
        if (length > r - 2) { // pin far away dots to the rim
            x *= (r - 2) / length;
            y *= (r - 2) / length;
        }
        square(g, c + (int) Math.round(x), c + (int) Math.round(y), 2, color);
    }

    private static void square(GuiGraphics g, int x, int y, int half, int color) {
        g.fill(x - half, y - half, x + half, y + half, color);
    }

    private static void ring(GuiGraphics g, int c, int radius, int color) {
        int steps = Math.max(24, radius * 7);
        for (int i = 0; i < steps; i++) {
            double a = Math.PI * 2 * i / steps;
            int x = c + (int) Math.round(Math.cos(a) * radius);
            int y = c + (int) Math.round(Math.sin(a) * radius);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    /** Parking-sensor meter: more bars = closer. */
    public static void meter(GuiGraphics g, BedWatchConfig cfg, Detector.Proximity p) {
        Font font = Minecraft.getInstance().font;
        begin(g, cfg.meterSpot, METER_W, METER_H);
        double closeness = 1 - Mth.clamp(p.distance() / p.range(), 0, 1);
        int lit = Math.max(1, (int) Math.ceil(closeness * 10));
        for (int i = 0; i < 10; i++) {
            int color = i < 4 ? 0xFF40E060 : i < 7 ? 0xFFFFC020 : 0xFFFF3030;
            int height = 5 + i;
            g.fill(i * 13, 16 - height, i * 13 + 11, 16, i < lit ? color : 0x60303030);
        }
        String trend = p.trend() > 0 ? "▲ CLOSER" : p.trend() < 0 ? "▼ leaving" : "■ holding";
        String text = trend + "  " + (int) p.distance() + "m " + (p.toBed() ? "to bed, " : "") + p.direction();
        g.drawString(font, text, (METER_W - font.width(text)) / 2, 19, 0xFFFFFFFF, true);
        g.pose().popMatrix();
    }

    private static void banners(GuiGraphics g, BedWatchConfig cfg, List<Detector.Banner> banners) {
        Font font = Minecraft.getInstance().font;
        begin(g, cfg.bannerSpot, BANNER_W, BANNER_H);
        int y = 0, shown = 0;
        for (Detector.Banner b : banners) {
            BedWatchConfig.AlertSettings s = cfg.alert(b.type());
            if (!s.banner) continue;
            long age = Detector.now() - b.start();
            int color = s.color;
            if (cfg.pulseBanner && (age / 5) % 2 == 1) color = scaleAlpha(color, 0.65f);
            int dx = cfg.shakeBanner && age < 10 ? (age % 2 == 0 ? 2 : -2) : 0;
            String text = "⚠ " + b.text();
            int width = font.width(text) + 10;
            int x = (BANNER_W - width) / 2 + dx;
            g.fill(x, y, x + width, y + 13, 0xB0000000);
            g.fill(x, y + 12, x + width, y + 13, color);
            g.drawString(font, text, x + 5, y + 2, color, true);
            y += 15;
            if (++shown == 3) break;
        }
        g.pose().popMatrix();
    }

    public static void bannerPreview(GuiGraphics g, BedWatchConfig cfg) {
        banners(g, cfg, List.of(new Detector.Banner(AlertType.BED_INTRUDER, "Enemy 14m from your BED",
                Detector.now(), Detector.now() + 1)));
    }

    private static void flash(GuiGraphics g, BedWatchConfig cfg, List<Detector.Banner> banners) {
        for (Detector.Banner b : banners) { // list is in priority order
            BedWatchConfig.AlertSettings s = cfg.alert(b.type());
            if (!s.flash) continue;
            long age = Detector.now() - b.start();
            if (age > 24) continue; // short flash, never a constant strobe
            float fade = 1 - age / 24f;
            int w = g.guiWidth(), h = g.guiHeight(), t = cfg.flashThickness;
            for (int i = 0; i < t; i++) {
                float strength = cfg.flashStrength / 100f * fade * (1 - (float) i / t);
                int color = scaleAlpha(s.color, strength);
                g.fill(i, i, w - i, i + 1, color);
                g.fill(i, h - i - 1, w - i, h - i, color);
                g.fill(i, i + 1, i + 1, h - i - 1, color);
                g.fill(w - i - 1, i + 1, w - i, h - i - 1, color);
            }
            return;
        }
    }

    private static int scaleAlpha(int argb, float factor) {
        int a = Mth.clamp((int) ((argb >>> 24) * factor), 0, 255);
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
