package com.bedwatch.hud;

import com.bedwatch.config.BedWatchConfig;
import com.bedwatch.detect.AlertType;
import com.bedwatch.detect.Detector;
import com.bedwatch.gui.HudEditScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

public final class HudRenderer {
    private HudRenderer() {}

    public static final int RADAR_W = 90, RADAR_H = 90;
    public static final int METER_W = 130, METER_H = 30;
    public static final int BANNER_W = 220, BANNER_H = 44;

    public static final int CAM_W = 90, CAM_H = 116;
    public static final int LIST_W = 170, LIST_H = 64;

    public static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        BedWatchConfig cfg = BedWatchConfig.get();
        if (!cfg.enabled || mc.player == null || mc.options.hideGui || mc.screen instanceof HudEditScreen) return;

        List<Detector.Banner> banners = Detector.banners();
        if (cfg.edgeFlash) flash(g, cfg, banners);
        if (cfg.radar) radar(g, cfg, false);
        if (cfg.camera && Detector.focus() != null) camera(g, cfg, false);
        if (cfg.enemyList && !Detector.threats().isEmpty()) enemyList(g, cfg, false);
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

    /** Top-down map (2D) or tilted map with height (3D). Centered on the bed, or on you if no bed is set. */
    public static void radar(GuiGraphics g, BedWatchConfig cfg, boolean demo) {
        Minecraft mc = Minecraft.getInstance();
        begin(g, cfg.radarSpot, RADAR_W, RADAR_H);
        int c = RADAR_W / 2;
        int r = c - 1;
        double tilt = cfg.radarView == BedWatchConfig.RadarView.TILTED_3D ? 0.55 : 1;
        double scale = (double) r / Math.max(1, cfg.radarRange);

        int ry = (int) Math.round(r * tilt);
        for (int dy = -ry; dy <= ry; dy++) {
            double f = (double) dy / ry;
            int half = (int) Math.round(r * Math.sqrt(Math.max(0, 1 - f * f)));
            g.fill(c - half, c + dy, c + half + 1, c + dy + 1, cfg.radarBackground);
        }
        ring(g, c, r, tilt, cfg.radarRing);
        int warn = (int) Math.round(cfg.bedRadius * scale);
        if (warn < r) ring(g, c, warn, tilt, cfg.radarWarnRing);

        BlockPos bed = Detector.bed();
        square(g, c, c, 3, bed == null && !demo ? cfg.meColor : cfg.bedColor);

        float yaw = 180; // yaw 180 = north at the top
        if (cfg.radarMode == BedWatchConfig.RadarMode.FOLLOW_MY_VIEW && mc.player != null) yaw = mc.player.getYRot();

        if (demo || mc.player == null) {
            marker(g, cfg, c + 14, c - 14, c - 20, cfg.enemyColor, new boolean[]{false, false, true, false, false});
            marker(g, cfg, c - 14, c + 12, c + 12, cfg.teamColor, new boolean[]{true, true, true, true, true});
        } else {
            Vec3 center = bed == null ? mc.player.position() : Vec3.atCenterOf(bed);
            for (Detector.Blip b : Detector.blips()) {
                if (b.teammate() && !cfg.radarShowTeammates) continue;
                double far = Math.hypot(b.pos().x - center.x, b.pos().z - center.z);
                if (far > cfg.radarRange * 1.5) continue;
                int color = b.teammate() ? cfg.teamColor : cfg.enemyColor;
                int[] at = project(center, b.pos(), yaw, scale, tilt, c, r);
                marker(g, cfg, at[0], at[1], at[2], color, b.under());
                if (b.motion() == Detector.Motion.BRIDGING) {
                    g.drawString(mc.font, "B", at[0] + 4, at[1] - 9, 0xFFFFFFFF, true);
                }
            }
            if (bed != null) {
                int[] at = project(center, mc.player.position(), yaw, scale, tilt, c, r);
                marker(g, cfg, at[0], at[1], at[2], cfg.meColor, null);
            }
        }
        if (cfg.radarMode == BedWatchConfig.RadarMode.NORTH_UP) {
            g.drawString(mc.font, "N", c - 2, c - ry + 2, 0xFFFFFFFF, true);
        }
        g.pose().popMatrix();
    }

    /** {x, y of the dot, y of the ground point below it}. */
    private static int[] project(Vec3 center, Vec3 pos, float yaw, double scale, double tilt, int c, int r) {
        double dx = pos.x - center.x, dz = pos.z - center.z;
        double sin = Math.sin(Math.toRadians(yaw)), cos = Math.cos(Math.toRadians(yaw));
        double x = (-dx * cos - dz * sin) * scale;
        double y = -(-dx * sin + dz * cos) * scale;
        double length = Math.hypot(x, y);
        if (length > r - 2) { // pin far away dots to the rim
            x *= (r - 2) / length;
            y *= (r - 2) / length;
        }
        int ground = c + (int) Math.round(y * tilt);
        double height = tilt < 1 ? Mth.clamp((pos.y - center.y) * scale, -18, 18) : 0;
        return new int[]{c + (int) Math.round(x), ground - (int) Math.round(height), ground};
    }

    /** A player dot, its height stem, and a half circle showing which blocks are under them. */
    private static void marker(GuiGraphics g, BedWatchConfig cfg, int x, int y, int ground, int color, boolean[] under) {
        if (y != ground) {
            g.fill(x, Math.min(y, ground), x + 1, Math.max(y, ground), scaleAlpha(color, 0.6f));
        }
        square(g, x, y, 2, color);
        if (under == null || !cfg.radarBlockArcs) return;
        for (int i = 0; i < 5; i++) { // left, back-left, back, back-right, right
            double a = Math.PI - i * Math.PI / 4;
            int px = x + (int) Math.round(Math.cos(a) * 7);
            int py = y + (int) Math.round(Math.sin(a) * 7);
            g.fill(px - 1, py - 1, px + 1, py + 1, under[i] ? 0xFFFFFFFF : 0x50000000);
        }
    }

    /** The closest enemy's model slowly turning, with the blocks around their feet. Not a world camera. */
    public static void camera(GuiGraphics g, BedWatchConfig cfg, boolean demo) {
        Minecraft mc = Minecraft.getInstance();
        Detector.Focus focus = Detector.focus();
        Player target = demo || focus == null ? mc.player : focus.player();
        long period = Math.max(1, cfg.cameraSecondsPerTurn) * 1000L;
        float angle = (System.currentTimeMillis() % period) * 360f / period;

        begin(g, cfg.cameraSpot, CAM_W, CAM_H);
        g.fill(0, 0, CAM_W, CAM_H, cfg.radarBackground);
        for (int i = 0; i < 16; i++) {
            boolean solid = demo || focus == null || focus.ring()[i];
            double a = Math.toRadians(i * 22.5 - angle);
            int x = CAM_W / 2 + (int) Math.round(Math.cos(a) * 34);
            int y = CAM_H - 34 + (int) Math.round(Math.sin(a) * 11);
            square(g, x, y, 2, solid ? 0xFFDDDDDD : 0x60000000);
        }
        String name = target == null ? "Closest enemy" : target.getScoreboardName();
        g.drawString(mc.font, name, (CAM_W - mc.font.width(name)) / 2, 3, 0xFFFFFFFF, true);
        String info = demo || focus == null ? "14m  moving" : focus.distance() + "m  " + focus.motion().name().toLowerCase();
        g.drawString(mc.font, info, (CAM_W - mc.font.width(info)) / 2, CAM_H - 11, 0xFFFFFFFF, true);
        g.pose().popMatrix();

        if (target != null) model(g, cfg.cameraSpot, target, angle);
    }

    @SuppressWarnings("unchecked")
    private static void model(GuiGraphics g, BedWatchConfig.HudSpot spot, Player target, float angle) {
        EntityRenderer<? super Entity, ?> renderer = (EntityRenderer<? super Entity, ?>)
                Minecraft.getInstance().getEntityRenderDispatcher().getRenderer((Entity) target);
        EntityRenderState state = renderer.createRenderState((Entity) target, 1f);
        state.lightCoords = 15728880;
        state.shadowPieces.clear();
        state.outlineColor = 0;
        state.nameTag = null;
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = 180 + angle;
            living.yRot = 0;
            living.xRot = 0;
        }
        int[] o = origin(g, spot, CAM_W, CAM_H);
        float s = spot.scale / 100f;
        Quaternionf tilt = new Quaternionf().rotateX(-0.25f);
        Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI).mul(tilt);
        g.submitEntityRenderState(state, 36 * s, new Vector3f(0, state.boundingBoxHeight / 2 + 0.06f, 0), pose, tilt,
                o[0], o[1] + Math.round(13 * s), o[0] + Math.round(CAM_W * s), o[1] + Math.round((CAM_H - 22) * s));
    }

    /** Closest enemies with their team color, distance, direction and held item. */
    public static void enemyList(GuiGraphics g, BedWatchConfig cfg, boolean demo) {
        Font font = Minecraft.getInstance().font;
        List<Detector.Threat> list = demo
                ? List.of(new Detector.Threat("Player1", 12, "BEHIND", 0xFFFF4040, "Bow", Detector.Motion.MOVING),
                        new Detector.Threat("Player2", 25, "LEFT", 0xFF40FF40, "Wool", Detector.Motion.BRIDGING))
                : Detector.threats();
        begin(g, cfg.listSpot, LIST_W, LIST_H);
        int y = 0;
        for (Detector.Threat t : list.subList(0, Math.min(cfg.enemyListSize, list.size()))) {
            String text = t.name() + " " + t.distance() + "m " + t.direction()
                    + (t.motion() == Detector.Motion.BRIDGING ? " BRIDGING" : "")
                    + (t.holding().isEmpty() ? "" : " [" + t.holding() + "]");
            g.fill(0, y, font.width(text) + 10, y + 10, 0x80000000);
            g.fill(1, y + 2, 5, y + 8, t.color());
            g.drawString(font, text, 8, y + 1, 0xFFFFFFFF, true);
            y += 11;
        }
        g.pose().popMatrix();
    }

    private static void square(GuiGraphics g, int x, int y, int half, int color) {
        g.fill(x - half, y - half, x + half, y + half, color);
    }

    private static void ring(GuiGraphics g, int c, int radius, double tilt, int color) {
        int steps = Math.max(24, radius * 7);
        for (int i = 0; i < steps; i++) {
            double a = Math.PI * 2 * i / steps;
            int x = c + (int) Math.round(Math.cos(a) * radius);
            int y = c + (int) Math.round(Math.sin(a) * radius * tilt);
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
