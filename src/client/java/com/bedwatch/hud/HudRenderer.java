package com.bedwatch.hud;

import com.bedwatch.config.BedWatchConfig;
import com.bedwatch.detect.AlertType;
import com.bedwatch.detect.Detector;
import com.bedwatch.detect.TeamCheck;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

public final class HudRenderer {
    private HudRenderer() {}

    public static final int RADAR_W = 130, RADAR_H = 142;
    public static final int METER_W = 130, METER_H = 30;
    public static final int BANNER_W = 220, BANNER_H = 44;
    public static final int CAM_W = 100, CAM_H = 136;
    public static final int LIST_W = 170, LIST_H = 64;
    public static final int POINTER_W = 110, POINTER_H = 56;
    public static final int FEED_W = 150, FEED_H = 48;
    public static final int CHASE_W = 160, CHASE_H = 100;

    private static final int PANEL = 0xC0101420, EDGE = 0xFF3A4766, TEXT = 0xFFE8ECF5, DIM = 0xFF8D97AD;
    private static final int[] BAYER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};

    public static void render(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        BedWatchConfig cfg = BedWatchConfig.get();
        if (!cfg.enabled || mc.player == null || mc.level == null || mc.options.hideGui
                || mc.screen instanceof HudEditScreen) return;

        List<Detector.Banner> banners = Detector.banners();
        if (cfg.edgeFlash) flash(g, cfg, banners);
        if (cfg.arrowMarkers) arrowMarkers(g, partial);
        if (cfg.radar) radar(g, cfg, false, partial);
        boolean chasing = cfg.arrowCam && Detector.chase() != null;
        if (chasing) chaseCam(g, cfg, false, partial);
        // Only one 3D model can be drawn per frame, so the chase camera takes priority
        if (cfg.camera && !chasing && Detector.focus() != null) camera(g, cfg, false, partial);
        if (cfg.enemyList && !Detector.threats().isEmpty()) enemyList(g, cfg, false);
        if (cfg.pointer && Detector.focus() != null) pointer(g, cfg, false, partial);
        if (cfg.arrowFeed && !Detector.shots().isEmpty()) arrowFeed(g, cfg, false);
        if (cfg.proximityHud && Detector.proximity() != null) meter(g, cfg, Detector.proximity());
        if (Detector.highlighting()) bedPointer(g, cfg);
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

    private static void panel(GuiGraphics g, int w, int h) {
        g.fill(1, 0, w - 1, h, PANEL);
        g.fill(0, 1, 1, h - 1, PANEL);
        g.fill(w - 1, 1, w, h - 1, PANEL);
        g.fill(2, 0, w - 2, 1, EDGE);
    }

    private static void centered(GuiGraphics g, String text, int x, int y, int color) {
        Font font = Minecraft.getInstance().font;
        g.drawString(font, text, x - font.width(text) / 2, y, color, true);
    }

    // ---- shapes, drawn at 4x resolution for smooth edges

    private static void triangle(GuiGraphics g, double x1, double y1, double x2, double y2, double x3, double y3, int color) {
        g.pose().pushMatrix();
        g.pose().scale(0.25f, 0.25f);
        double[] x = {x1 * 4, x2 * 4, x3 * 4}, y = {y1 * 4, y2 * 4, y3 * 4};
        int top = (int) Math.floor(Math.min(y[0], Math.min(y[1], y[2])));
        int bottom = (int) Math.ceil(Math.max(y[0], Math.max(y[1], y[2])));
        for (int row = top; row < bottom; row++) {
            double mid = row + 0.5, min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
            for (int i = 0; i < 3; i++) {
                int j = (i + 1) % 3;
                if ((y[i] <= mid) == (y[j] <= mid)) continue;
                double cross = x[i] + (mid - y[i]) / (y[j] - y[i]) * (x[j] - x[i]);
                min = Math.min(min, cross);
                max = Math.max(max, cross);
            }
            if (max > min) g.fill((int) Math.round(min), row, (int) Math.round(max), row + 1, color);
        }
        g.pose().popMatrix();
    }

    /** An arrowhead at (x, y). angle 0 points up, clockwise in radians. */
    private static void chevron(GuiGraphics g, double x, double y, double angle, double size, int color) {
        double fx = Math.sin(angle), fy = -Math.cos(angle), rx = -fy, ry = fx;
        double tipX = x + fx * size, tipY = y + fy * size;
        double backX = x - fx * size * 0.35, backY = y - fy * size * 0.35;
        for (int side = -1; side <= 1; side += 2) {
            triangle(g, tipX, tipY, x - fx * size * 0.8 + rx * size * 0.75 * side,
                    y - fy * size * 0.8 + ry * size * 0.75 * side, backX, backY, color);
        }
    }

    private static void disc(GuiGraphics g, double cx, double cy, double rx, double ry, int color) {
        g.pose().pushMatrix();
        g.pose().scale(0.5f, 0.5f);
        int rows = (int) Math.round(ry * 2);
        for (int row = -rows; row < rows; row++) {
            double f = (row + 0.5) / rows;
            int half = (int) Math.round(rx * 2 * Math.sqrt(Math.max(0, 1 - f * f)));
            int y = (int) Math.round(cy * 2) + row;
            g.fill((int) Math.round(cx * 2) - half, y, (int) Math.round(cx * 2) + half, y + 1, color);
        }
        g.pose().popMatrix();
    }

    private static void ring(GuiGraphics g, double cx, double cy, double rx, double ry, int color) {
        g.pose().pushMatrix();
        g.pose().scale(0.5f, 0.5f);
        int steps = Math.max(48, (int) (rx * 14));
        for (int i = 0; i < steps; i++) {
            double a = Math.PI * 2 * i / steps;
            int x = (int) Math.round((cx + Math.cos(a) * rx) * 2), y = (int) Math.round((cy + Math.sin(a) * ry) * 2);
            g.fill(x, y, x + 1, y + 1, color);
        }
        g.pose().popMatrix();
    }

    /** Radians clockwise from "straight ahead" on your screen to a world position. */
    private static double bearing(Vec3 from, Vec3 to) {
        double yaw = Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
        return Math.toRadians(Mth.wrapDegrees(yaw - Detector.viewYaw()));
    }

    // ---- radar

    /** Flat or tilted map. Centered on the bed, or on you if no bed is set. */
    public static void radar(GuiGraphics g, BedWatchConfig cfg, boolean demo, float partial) {
        Minecraft mc = Minecraft.getInstance();
        begin(g, cfg.radarSpot, RADAR_W, RADAR_H);
        panel(g, RADAR_W, RADAR_H);
        BlockPos bed = Detector.bed();
        centered(g, bed == null ? "AROUND YOU" : "AROUND BED", RADAR_W / 2, 3, DIM);

        double cx = RADAR_W / 2.0, cy = 75, r = 60;
        double tilt = cfg.radarView == BedWatchConfig.RadarView.TILTED_3D ? cfg.radarTilt / 100.0 : 1;
        double scale = r / Math.max(1, cfg.radarRange);
        disc(g, cx, cy, r, r * tilt, cfg.radarBackground);
        for (int blocks = 10; blocks < cfg.radarRange; blocks += 10) {
            ring(g, cx, cy, blocks * scale, blocks * scale * tilt, 0x40FFFFFF);
        }
        ring(g, cx, cy, r, r * tilt, cfg.radarRing);
        if (bed != null && cfg.bedRadius * scale < r) {
            ring(g, cx, cy, cfg.bedRadius * scale, cfg.bedRadius * scale * tilt, cfg.radarWarnRing);
        }

        float yaw = cfg.radarMode == BedWatchConfig.RadarMode.NORTH_UP ? 180 : Detector.viewYaw();
        String[] points = {"S", "W", "N", "E"}; // world yaw 0, 90, 180, 270
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(i * 90 - yaw);
            centered(g, points[i], (int) (cx + Math.sin(a) * (r - 6)), (int) (cy - Math.cos(a) * (r - 6) * tilt) - 4, DIM);
        }

        if (bed != null) { // little bed icon
            int x = (int) cx, y = (int) cy;
            g.fill(x - 5, y - 2, x + 5, y + 2, cfg.bedColor);
            g.fill(x - 5, y - 3, x - 2, y - 2, cfg.bedColor);
            g.fill(x - 5, y + 2, x - 4, y + 4, cfg.bedColor);
            g.fill(x + 4, y + 2, x + 5, y + 4, cfg.bedColor);
        }

        if (demo || mc.player == null) {
            marker(g, cfg, cx + 24, cy - 24, cy - 16, cfg.enemyColor, 2.3, new boolean[]{false, false, true, false, false});
            marker(g, cfg, cx - 26, cy + 14, cy + 14, cfg.teamColor, 0.5, null);
        } else {
            Vec3 me = mc.player.getPosition(partial);
            Vec3 center = bed == null ? me : Vec3.atCenterOf(bed);
            for (Detector.Blip b : Detector.blips()) {
                if (b.teammate() && !cfg.radarShowTeammates) continue;
                mapPlayer(g, cfg, center, b.player(), partial, yaw, scale, tilt, cx, cy, r,
                        b.teammate() ? cfg.teamColor : cfg.enemyColor, b.under());
                if (b.motion() == Detector.Motion.BRIDGING) {
                    double[] at = project(center, b.player().getPosition(partial), yaw, scale, tilt, cx, cy, r);
                    centered(g, "B", (int) at[0] + 8, (int) at[1] - 10, 0xFFFFD050);
                }
            }
            for (Detector.Shot shot : Detector.shots()) {
                double[] at = project(center, shot.arrow().getPosition(partial), yaw, scale, tilt, cx, cy, r);
                chevron(g, at[0], at[1], Math.atan2(shot.velocity().x, -shot.velocity().z) - Math.toRadians(yaw - 180),
                        3, 0xFFFFE060);
            }
            mapPlayer(g, cfg, center, mc.player, partial, yaw, scale, tilt, cx, cy, r, cfg.meColor, null);
        }
        g.pose().popMatrix();
    }

    private static void mapPlayer(GuiGraphics g, BedWatchConfig cfg, Vec3 center, Player p, float partial, float yaw,
                                  double scale, double tilt, double cx, double cy, double r, int color, boolean[] under) {
        double[] at = project(center, p.getPosition(partial), yaw, scale, tilt, cx, cy, r);
        marker(g, cfg, at[0], at[1], at[2], color, Math.toRadians(p.getViewYRot(partial) - yaw), under);
    }

    /** {x, y of the marker, y of the ground point below it}. */
    private static double[] project(Vec3 center, Vec3 pos, float yaw, double scale, double tilt,
                                    double cx, double cy, double r) {
        double dx = pos.x - center.x, dz = pos.z - center.z;
        double sin = Math.sin(Math.toRadians(yaw)), cos = Math.cos(Math.toRadians(yaw));
        double x = (-dx * cos - dz * sin) * scale;
        double y = -(-dx * sin + dz * cos) * scale;
        double length = Math.hypot(x, y);
        if (length > r - 4) { // pin far away markers to the rim
            x *= (r - 4) / length;
            y *= (r - 4) / length;
        }
        double ground = cy + y * tilt;
        double height = tilt < 1 ? Mth.clamp((pos.y - center.y) * scale, -16, 16) : 0;
        return new double[]{cx + x, ground - height, ground};
    }

    /** A pointed marker showing facing, a height stem, and a half circle of the blocks under the player. */
    private static void marker(GuiGraphics g, BedWatchConfig cfg, double x, double y, double ground, int color,
                               double facing, boolean[] under) {
        if (Math.abs(y - ground) >= 1) {
            g.fill((int) x, (int) Math.min(y, ground), (int) x + 1, (int) Math.max(y, ground), scaleAlpha(color, 0.6f));
            disc(g, x, ground, 2, 1, 0x80000000);
        }
        if (under != null && cfg.radarBlockArcs) {
            for (int i = 0; i < 5; i++) { // left, back-left, back, back-right, right
                double a = Math.PI - i * Math.PI / 4;
                disc(g, x + Math.cos(a) * 8, y + Math.sin(a) * 8, 1.4, 1.4, under[i] ? 0xFFFFFFFF : 0x60000000);
            }
        }
        chevron(g, x, y, facing, 6.5, 0xC0000000);
        chevron(g, x, y, facing, 5, color);
    }

    // ---- pointers

    public static void pointer(GuiGraphics g, BedWatchConfig cfg, boolean demo, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Detector.Focus focus = Detector.focus();
        double angle = 2.6, height = 0;
        String text = "Player1  14m";
        if (!demo) {
            if (focus == null || mc.player == null) return;
            Vec3 me = mc.player.getPosition(partial), them = focus.player().getPosition(partial);
            angle = bearing(me, them);
            height = them.y - me.y;
            text = focus.player().getScoreboardName() + "  " + (int) me.distanceTo(them) + "m";
        }
        begin(g, cfg.pointerSpot, POINTER_W, POINTER_H);
        chevron(g, POINTER_W / 2.0, 20, angle, 19, 0xD0000000);
        chevron(g, POINTER_W / 2.0, 20, angle, 16, cfg.pointerColor);
        String where = Math.abs(angle) > Math.PI * 0.62 ? "BEHIND YOU" : height > 3 ? "ABOVE" : height < -3 ? "BELOW" : "";
        centered(g, text, POINTER_W / 2, 36, TEXT);
        if (!where.isEmpty()) centered(g, where, POINTER_W / 2, 46, cfg.pointerColor);
        g.pose().popMatrix();
    }

    /** A small marker on a circle around the crosshair for every arrow in flight. */
    private static void arrowMarkers(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 me = mc.player.getPosition(partial);
        for (Detector.Shot shot : Detector.shots()) {
            if (shot.danger() == 1) continue; // your own shots
            double a = bearing(me, shot.arrow().getPosition(partial));
            double x = g.guiWidth() / 2.0 + Math.sin(a) * 48, y = g.guiHeight() / 2.0 - Math.cos(a) * 48;
            chevron(g, x, y, a, shot.danger() >= 2 ? 9 : 6, shot.danger() >= 2 ? 0xFFFF3040 : 0xFFFFE060);
        }
    }

    private static void bedPointer(GuiGraphics g, BedWatchConfig cfg) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 bed = Vec3.atCenterOf(Detector.bed());
        double a = bearing(mc.player.position(), bed);
        double x = g.guiWidth() / 2.0 + Math.sin(a) * 70, y = g.guiHeight() / 2.0 - Math.cos(a) * 70;
        chevron(g, x, y, a, 10, cfg.bedColor);
        centered(g, "YOUR BED " + (int) mc.player.position().distanceTo(bed) + "m", (int) x, (int) y + 11, cfg.bedColor);
    }

    public static void arrowFeed(GuiGraphics g, BedWatchConfig cfg, boolean demo) {
        begin(g, cfg.arrowFeedSpot, FEED_W, FEED_H);
        int y = 0;
        int count = demo ? 2 : Math.min(3, Detector.shots().size());
        for (int i = 0; i < count; i++) {
            String top, bottom;
            int color;
            if (demo) {
                top = i == 0 ? "ARROW 18m BEHIND" : "ARROW 25m LEFT";
                bottom = i == 0 ? "heading to YOU" : "heading to Friend";
                color = i == 0 ? 0xFFFF3040 : 0xFFFFA030;
            } else {
                Detector.Shot s = Detector.shots().get(i);
                top = (s.danger() == 1 ? "YOUR ARROW " : "ARROW ") + s.distance() + "m " + s.direction();
                bottom = "heading to " + s.heading();
                color = s.danger() == 3 ? 0xFFFF3040 : s.danger() == 2 ? 0xFFFFA030 : 0xFFFFE060;
            }
            g.fill(0, y, FEED_W, y + 22, PANEL);
            g.fill(0, y, 2, y + 22, color);
            g.drawString(Minecraft.getInstance().font, top, 7, y + 2, TEXT, true);
            g.drawString(Minecraft.getInstance().font, bottom, 7, y + 12, color, true);
            y += 24;
        }
        g.pose().popMatrix();
    }

    // ---- 3D views

    /** The closest enemy as you would see them: their pose, held item and facing, on a dithered floor. */
    public static void camera(GuiGraphics g, BedWatchConfig cfg, boolean demo, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Detector.Focus focus = Detector.focus();
        Player target = demo || focus == null ? mc.player : focus.player();
        float yaw = Detector.viewYaw();
        if (target != null && mc.player != null && target != mc.player) {
            Vec3 me = mc.player.getPosition(partial), them = target.getPosition(partial);
            yaw = (float) Math.toDegrees(Math.atan2(-(them.x - me.x), them.z - me.z));
        }
        if (cfg.cameraMode == BedWatchConfig.CameraMode.SPIN) {
            long period = Math.max(1, cfg.cameraSecondsPerTurn) * 1000L;
            yaw = (System.currentTimeMillis() % period) * 360f / period;
        }

        begin(g, cfg.cameraSpot, CAM_W, CAM_H);
        panel(g, CAM_W, CAM_H);
        floor(g, cfg, demo || focus == null ? null : focus.floor(), target, yaw, partial);
        centered(g, target == null ? "Closest enemy" : target.getScoreboardName(), CAM_W / 2, 4, TEXT);
        if (demo || focus == null) {
            centered(g, "14m  moving", CAM_W / 2, CAM_H - 12, DIM);
        } else {
            centered(g, doing(focus), CAM_W / 2, CAM_H - 22, 0xFFFFD050);
            centered(g, focus.distance() + "m", CAM_W / 2, CAM_H - 12, DIM);
        }
        g.pose().popMatrix();

        if (target == null) return;
        int[] o = origin(g, cfg.cameraSpot, CAM_W, CAM_H);
        float s = cfg.cameraSpot.scale / 100f;
        // Feet sit on the middle of the floor, at panel y = 98
        model(g, target, partial, yaw, o[0], o[1] + Math.round(14 * s), o[0] + Math.round(CAM_W * s),
                o[1] + Math.round(108 * s), 36 * s, o[0] + CAM_W * s / 2, o[1] + 98 * s);
    }

    private static String doing(Detector.Focus f) {
        Player p = f.player();
        if (p.isUsingItem()) {
            boolean bow = p.getUseItem().is(Items.BOW) || p.getUseItem().is(Items.CROSSBOW);
            return bow ? "DRAWING BOW" : "USING ITEM";
        }
        if (f.motion() == Detector.Motion.BRIDGING) return "BRIDGING";
        if (p.swinging) return "SWINGING";
        if (p.isCrouching()) return "SNEAKING";
        return f.motion() == Detector.Motion.MOVING ? "MOVING" : "STANDING";
    }

    /** Blocks under the player, dithered (ordered 4x4) so they fade into the background. */
    private static void floor(GuiGraphics g, BedWatchConfig cfg, boolean[][] blocks, Player target,
                              float yaw, float partial) {
        double cx = CAM_W / 2.0, cy = 98, perBlock = 18, squash = 0.42;
        double sin = Math.sin(Math.toRadians(yaw)), cos = Math.cos(Math.toRadians(yaw));
        Vec3 at = target == null ? Vec3.ZERO : target.getPosition(partial);
        int half = Detector.FLOOR / 2;
        for (int py = 76; py < 122; py++) {
            for (int px = 2; px < CAM_W - 2; px++) {
                double sx = (px + 0.5 - cx) / perBlock, sy = (py + 0.5 - cy) / (perBlock * squash);
                double fade = 1 - Math.hypot(sx, sy) / 2.8;
                if (fade <= 0 || fade * 1.35 <= (BAYER[(px & 3) + (py & 3) * 4] + 0.5) / 16.0) continue;
                // screen back to world: right = (-cos, -sin), away from viewer = (-sin, cos)
                double wx = at.x - cos * sx + sin * sy;
                double wz = at.z - sin * sx - cos * sy;
                int bx = Mth.floor(wx) - Mth.floor(at.x) + half, bz = Mth.floor(wz) - Mth.floor(at.z) + half;
                if (bx < 0 || bz < 0 || bx >= Detector.FLOOR || bz >= Detector.FLOOR) continue;
                if (blocks != null && !blocks[bx][bz]) continue;
                boolean light = ((Mth.floor(wx) + Mth.floor(wz)) & 1) == 0;
                g.fill(px, py, px + 1, py + 1, light ? cfg.ditherColor : scaleRgb(cfg.ditherColor, 0.6f));
            }
        }
    }

    /**
     * Draws a player's real model inside the box, feet at (feetX, feetY), seen by a viewer facing viewYaw.
     * All coordinates are screen pixels. Only one model per frame can be drawn this way.
     */
    @SuppressWarnings("unchecked")
    private static void model(GuiGraphics g, Player target, float partial, float viewYaw, int x1, int y1, int x2,
                              int y2, float perBlock, float feetX, float feetY) {
        EntityRenderer<? super Entity, ?> renderer = (EntityRenderer<? super Entity, ?>)
                Minecraft.getInstance().getEntityRenderDispatcher().getRenderer((Entity) target);
        EntityRenderState state = renderer.createRenderState((Entity) target, partial);
        state.lightCoords = 15728880;
        state.shadowPieces.clear();
        state.outlineColor = 0;
        state.nameTag = null;
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = Mth.wrapDegrees(living.bodyRot - viewYaw);
        }
        Quaternionf tilt = new Quaternionf().rotateX(-0.25f);
        Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI).mul(tilt);
        Vector3f offset = new Vector3f((feetX - (x1 + x2) / 2f) / perBlock, (feetY - (y1 + y2) / 2f) / perBlock, 0);
        g.submitEntityRenderState(state, perBlock, offset, pose, tilt, x1, y1, x2, y2);
    }

    /** A camera riding behind an arrow. No blocks: the likely victim's model plus simple figures for others. */
    public static void chaseCam(GuiGraphics g, BedWatchConfig cfg, boolean demo, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Detector.Shot shot = Detector.chase();
        begin(g, cfg.arrowCamSpot, CHASE_W, CHASE_H);
        panel(g, CHASE_W, CHASE_H);
        if (demo || shot == null) {
            centered(g, "ARROW CAM", CHASE_W / 2, 4, TEXT);
            arrowShaft(g);
            g.pose().popMatrix();
            return;
        }
        boolean landed = shot.arrow().isRemoved() || Detector.now() - shot.seen() > 2;
        Vec3 forward = shot.velocity().normalize();
        Vec3 flat = new Vec3(-forward.z, 0, forward.x);
        Vec3 right = flat.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : flat.normalize();
        Vec3 up = right.cross(forward);
        Vec3 eye = shot.arrow().getPosition(partial).subtract(forward.scale(4)).add(0, 0.8, 0);
        double focal = 110, cx = CHASE_W / 2.0, cy = CHASE_H / 2.0;

        Player victim = shot.victim();
        for (Player p : mc.level.players()) {
            if (p == victim || p.isSpectator() || (p != mc.player && p.isInvisible())) continue;
            Vec3 rel = p.getPosition(partial).add(0, 0.9, 0).subtract(eye);
            double depth = rel.dot(forward);
            if (depth < 2 || depth > 48) continue;
            double x = cx + rel.dot(right) / depth * focal, y = cy - rel.dot(up) / depth * focal;
            double h = 1.8 / depth * focal;
            if (x < 6 || x > CHASE_W - 6 || y < 12 || y > CHASE_H - 14 || h > 60) continue;
            int color = p == mc.player ? cfg.meColor
                    : TeamCheck.isTeammate(mc.player, p) ? cfg.teamColor : cfg.enemyColor;
            disc(g, x, y - h * 0.36, h * 0.13, h * 0.13, color);
            g.fill((int) (x - h * 0.14), (int) (y - h * 0.22), (int) Math.ceil(x + h * 0.14), (int) (y + h * 0.5), color);
            centered(g, p.getScoreboardName(), (int) x, (int) (y - h * 0.5) - 10, color);
        }
        String title = (landed ? "IMPACT: " : "TO: ") + shot.heading();
        centered(g, title, CHASE_W / 2, 3, shot.danger() >= 2 ? 0xFFFF5060 : TEXT);
        g.pose().popMatrix();

        if (victim != null && victim.isAlive()) {
            Vec3 rel = victim.getPosition(partial).subtract(eye);
            double depth = Math.max(2, rel.dot(forward));
            double x = Mth.clamp(cx + rel.dot(right) / depth * focal, 20, CHASE_W - 20);
            double feet = Mth.clamp(cy - rel.dot(up) / depth * focal, 40, CHASE_H - 4);
            double perBlock = Mth.clamp(focal / depth, 9, 42);
            float yaw = (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
            int[] o = origin(g, cfg.arrowCamSpot, CHASE_W, CHASE_H);
            float s = cfg.arrowCamSpot.scale / 100f;
            model(g, victim, partial, yaw, o[0], o[1] + Math.round(13 * s), o[0] + Math.round(CHASE_W * s),
                    o[1] + Math.round(CHASE_H * s), (float) perBlock * s, (float) (o[0] + x * s), (float) (o[1] + feet * s));
        }
        begin(g, cfg.arrowCamSpot, CHASE_W, CHASE_H);
        if (!landed) arrowShaft(g);
        g.pose().popMatrix();
    }

    private static void arrowShaft(GuiGraphics g) {
        double x = CHASE_W / 2.0, tail = CHASE_H - 4, tip = CHASE_H * 0.64;
        triangle(g, x - 3, tail, x + 3, tail, x, tip + 6, 0xFF9A7040);
        chevron(g, x, tip + 4, 0, 7, 0xFFD8DEE8);
        triangle(g, x - 2, tail - 10, x - 14, tail + 2, x - 1, tail - 1, 0xFFF0F0F0);
        triangle(g, x + 2, tail - 10, x + 14, tail + 2, x + 1, tail - 1, 0xFFF0F0F0);
    }

    // ---- lists, meter, warnings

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
            g.fill(0, y, font.width(text) + 12, y + 11, PANEL);
            g.fill(0, y, 3, y + 11, t.color());
            g.drawString(font, text, 7, y + 2, TEXT, true);
            y += 12;
        }
        g.pose().popMatrix();
    }

    /** Parking-sensor meter: more bars = closer. */
    public static void meter(GuiGraphics g, BedWatchConfig cfg, Detector.Proximity p) {
        begin(g, cfg.meterSpot, METER_W, METER_H);
        double closeness = 1 - Mth.clamp(p.distance() / p.range(), 0, 1);
        int lit = Math.max(1, (int) Math.ceil(closeness * 10));
        for (int i = 0; i < 10; i++) {
            int color = i < 4 ? 0xFF40E060 : i < 7 ? 0xFFFFC020 : 0xFFFF3030;
            g.fill(i * 13, 11 - i, i * 13 + 11, 16, i < lit ? color : 0x60303030);
        }
        String trend = p.trend() > 0 ? "▲ CLOSER" : p.trend() < 0 ? "▼ leaving" : "■ holding";
        centered(g, trend + "  " + (int) p.distance() + "m " + (p.toBed() ? "to bed, " : "") + p.direction(),
                METER_W / 2, 19, TEXT);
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
            int width = font.width(text) + 14;
            int x = (BANNER_W - width) / 2 + dx;
            g.fill(x, y, x + width, y + 13, PANEL);
            g.fill(x, y, x + 3, y + 13, color);
            g.fill(x + width - 3, y, x + width, y + 13, color);
            g.drawString(font, text, x + 7, y + 3, color, true);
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

    private static int scaleRgb(int argb, float f) {
        return (argb & 0xFF000000) | ((int) ((argb >> 16 & 255) * f) << 16)
                | ((int) ((argb >> 8 & 255) * f) << 8) | (int) ((argb & 255) * f);
    }
}
