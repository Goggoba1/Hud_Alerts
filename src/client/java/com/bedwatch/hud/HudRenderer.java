package com.bedwatch.hud;

import com.bedwatch.config.BedWatchConfig;
import com.bedwatch.detect.AlertType;
import com.bedwatch.detect.Detector;
import com.bedwatch.detect.TeamCheck;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

public final class HudRenderer {
    private HudRenderer() {}

    public static final int RADAR_W = 86, RADAR_H = 86;
    public static final int METER_W = 130, METER_H = 30;
    public static final int BANNER_W = 220, BANNER_H = 44;
    public static final int CAM_W = EnemyView.W, CAM_H = EnemyView.H;
    public static final int LIST_W = 170, LIST_H = 64;
    public static final int POINTER_W = 110, POINTER_H = 56;
    public static final int FEED_W = 150, FEED_H = 48;
    public static final int CHASE_W = 130, CHASE_H = 84;
    public static final int STOCK_W = 176, STOCK_H = 18;
    public static final int DEFENSE_W = 58, DEFENSE_H = 66;

    private static final int PANEL = 0xC0101420, EDGE = 0xFF3A4766, TEXT = 0xFFE8ECF5, DIM = 0xFF8D97AD;

    public static void render(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        BedWatchConfig cfg = BedWatchConfig.get();
        if (!cfg.enabled || mc.player == null || mc.level == null || mc.options.hideGui
                || (mc.screen != null && !(mc.screen instanceof ChatScreen))) return; // never cover a menu

        // Holding Tab swaps the HUD for the team panel; in the lobby it is the only thing shown
        if (cfg.tabPanel && mc.options.keyPlayerList.isDown()) {
            TeamPanel.draw(g);
            return;
        }
        if (Detector.inLobby()) return;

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
        if (cfg.resourcePanel && Detector.stock() != null) resources(g, cfg, false);
        if (cfg.bedChecker && Detector.defense() != null) defense(g, cfg, false);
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

    /** Radians clockwise from "straight ahead" on your screen to a world position. */
    private static double bearing(Vec3 from, Vec3 to) {
        double yaw = Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
        return Math.toRadians(Mth.wrapDegrees(yaw - Detector.viewYaw()));
    }

    // ---- radar

    /** A round top-down map with player heads. Centered on the bed, or on you if no bed is set. */
    public static void radar(GuiGraphics g, BedWatchConfig cfg, boolean demo, float partial) {
        Minecraft mc = Minecraft.getInstance();
        begin(g, cfg.radarSpot, RADAR_W, RADAR_H);
        double c = RADAR_W / 2.0, r = c - 1;
        double scale = (r - 6) / Math.max(1, cfg.radarRange);
        BlockPos bed = Detector.bed();
        Gfx.disc(g, c, c, r, cfg.radarBackground);
        Gfx.ring(g, c, c, r, cfg.radarRing);
        if (bed != null && cfg.bedRadius * scale < r) Gfx.ring(g, c, c, cfg.bedRadius * scale, cfg.radarWarnRing);

        float yaw = cfg.radarMode == BedWatchConfig.RadarMode.NORTH_UP ? 180 : Detector.viewYaw();
        double north = Math.toRadians(180 - yaw);
        centered(g, "N", (int) Math.round(c + Math.sin(north) * (r - 6)),
                (int) Math.round(c - Math.cos(north) * (r - 6)) - 4, DIM);

        if (bed != null) { // bed icon
            int x = (int) c, y = (int) c;
            g.fill(x - 5, y - 1, x + 5, y + 2, cfg.bedColor);
            g.fill(x - 5, y - 3, x - 2, y - 1, cfg.bedColor);
            g.fill(x - 5, y + 2, x - 4, y + 4, cfg.bedColor);
            g.fill(x + 4, y + 2, x + 5, y + 4, cfg.bedColor);
        }

        if (demo || mc.player == null) {
            Gfx.arrow(g, c + 18, c - 16, 2.3, 12, cfg.enemyColor);
            Gfx.arrow(g, c - 20, c + 12, 0.5, 12, cfg.teamColor);
        } else {
            Vec3 me = mc.player.getPosition(partial);
            Vec3 center = bed == null ? me : Vec3.atCenterOf(bed);
            for (Detector.Blip b : Detector.blips()) {
                if (b.teammate() && !cfg.radarShowTeammates) continue;
                Vec3 pos = b.player().getPosition(partial);
                double[] at = project(center, pos, yaw, scale, c, r - 6);
                int color = b.teammate() ? cfg.teamColor : cfg.enemyColor;
                if (cfg.radarBlockArcs && !b.teammate()) {
                    for (int i = 0; i < 5; i++) { // left, back-left, back, back-right, right
                        if (!b.under()[i]) continue;
                        double a = Math.PI - i * Math.PI / 4;
                        int x = (int) Math.round(at[0] + Math.cos(a) * 7), y = (int) Math.round(at[1] + Math.sin(a) * 7);
                        g.fill(x, y, x + 1, y + 1, 0xFFFFFFFF);
                    }
                }
                head(g, b.player(), at[0], at[1], color);
                if (b.motion() == Detector.Motion.BRIDGING) centered(g, "B", (int) at[0] + 8, (int) at[1] - 8, 0xFFFFD050);
                if (Math.abs(pos.y - center.y) > 4) {
                    centered(g, pos.y > center.y ? "▲" : "▼", (int) at[0] - 8, (int) at[1] - 4, color);
                }
            }
            for (Detector.Shot shot : Detector.shots()) {
                double[] at = project(center, shot.arrow().getPosition(partial), yaw, scale, c, r - 4);
                Gfx.arrow(g, at[0], at[1], Math.atan2(shot.velocity().x, -shot.velocity().z) - Math.toRadians(yaw - 180),
                        8, 0xFFFFE060);
            }
            double[] at = project(center, me, yaw, scale, c, r - 6);
            Gfx.arrow(g, at[0], at[1], Math.toRadians(mc.player.getViewYRot(partial) - yaw), 12, cfg.meColor);
        }
        g.pose().popMatrix();
    }

    /** The player's face with a team colored frame. */
    private static void head(GuiGraphics g, Player p, double x, double y, int color) {
        g.pose().pushMatrix();
        g.pose().translate((float) x - 4, (float) y - 4);
        g.fill(-1, -1, 9, 9, color);
        if (p instanceof AbstractClientPlayer client) PlayerFaceRenderer.draw(g, client.getSkin(), 0, 0, 8);
        g.pose().popMatrix();
    }

    /** Position on the map, kept inside the circle. */
    private static double[] project(Vec3 center, Vec3 pos, float yaw, double scale, double c, double limit) {
        double dx = pos.x - center.x, dz = pos.z - center.z;
        double sin = Math.sin(Math.toRadians(yaw)), cos = Math.cos(Math.toRadians(yaw));
        double x = (-dx * cos - dz * sin) * scale;
        double y = -(-dx * sin + dz * cos) * scale;
        double length = Math.hypot(x, y);
        if (length > limit) {
            x *= limit / length;
            y *= limit / length;
        }
        return new double[]{c + x, c + y};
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
                Gfx.arrow(g, POINTER_W / 2.0, 19, angle, 30, cfg.pointerColor);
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
            Gfx.arrow(g, x, y, a, shot.danger() >= 2 ? 18 : 12, shot.danger() >= 2 ? 0xFFFF3040 : 0xFFFFE060);
        }
    }

    /** Your bed from above, turned to match your view. Green = covered, red = open. */
    public static void defense(GuiGraphics g, BedWatchConfig cfg, boolean demo) {
        Detector.Defense d = demo || Detector.defense() == null
                ? new Detector.Defense(Direction.NORTH,
                        new boolean[]{false, true, false, false, false, false, false, true})
                : Detector.defense();
        begin(g, cfg.defenseSpot, DEFENSE_W, DEFENSE_H);
        g.fill(0, 0, DEFENSE_W, DEFENSE_H, 0x90101420);
        int open = 0;
        for (boolean side : d.open()) if (side) open++;
        centered(g, open == 0 ? "COVERED" : open + " OPEN", DEFENSE_W / 2, 3, open == 0 ? 0xFF40E060 : 0xFFFF5060);

        g.pose().pushMatrix();
        g.pose().translate(DEFENSE_W / 2f, 39);
        g.pose().rotate((float) Math.toRadians(d.head().toYRot() - Detector.viewYaw())); // bed head points up at 0
        // cells are 11px: the foot half is below the middle, the head half above it
        int[][] sides = {{-18, 1}, {7, 1}, {-18, -12}, {7, -12}, {-5, 13}, {-5, -24}};
        for (int i = 0; i < 6; i++) {
            g.fill(sides[i][0], sides[i][1], sides[i][0] + 11, sides[i][1] + 11, d.open()[i] ? 0xFFE04050 : 0xFF30A860);
        }
        g.fill(-5, 1, 6, 12, d.open()[6] ? 0xFFE04050 : 0xFF30A860);  // on top of the foot
        g.fill(-5, -12, 6, -1, d.open()[7] ? 0xFFE04050 : 0xFF30A860); // on top of the head
        g.fill(-2, 4, 3, 9, cfg.bedColor);
        g.fill(-4, -11, 5, -5, cfg.bedColor);
        g.pose().popMatrix();
        g.pose().popMatrix();
    }

    /** Iron, gold, diamonds, emeralds, blocks and time since the match started. */
    public static void resources(GuiGraphics g, BedWatchConfig cfg, boolean demo) {
        Detector.Stock stock = demo ? new Detector.Stock(32, 8, 2, 1, 64, 125) : Detector.stock();
        if (stock == null) return;
        Font font = Minecraft.getInstance().font;
        begin(g, cfg.resourceSpot, STOCK_W, STOCK_H);
        g.fill(0, 0, STOCK_W, STOCK_H, 0x90101420);
        ItemStack[] icons = {new ItemStack(Items.IRON_INGOT), new ItemStack(Items.GOLD_INGOT),
                new ItemStack(Items.DIAMOND), new ItemStack(Items.EMERALD), new ItemStack(Items.WHITE_WOOL)};
        int[] counts = {stock.iron(), stock.gold(), stock.diamond(), stock.emerald(), stock.blocks()};
        for (int i = 0; i < 5; i++) {
            g.renderItem(icons[i], i * 29, 1);
            int color = i == 4 && counts[i] < cfg.lowBlockCount ? 0xFFFF5060 : TEXT;
            g.drawString(font, String.valueOf(counts[i]), i * 29 + 16, 5, color, true);
        }
        g.drawString(font, String.format("%d:%02d", stock.seconds() / 60, stock.seconds() % 60), 148, 5, DIM, true);
        g.pose().popMatrix();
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

    // smoothed angles, so server updates do not make the model jitter
    private static float camYaw, camPitch, bodyYaw, headYaw, headPitch;
    private static int camTarget = -1;
    private static long camTime;

    /**
     * The closest enemy seen from where you stand: a camera locked on them, on the line from your eyes,
     * so it is behind them when you are and looks down when you are above.
     */
    public static void camera(GuiGraphics g, BedWatchConfig cfg, boolean demo, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Detector.Focus focus = demo ? null : Detector.focus();
        Player target = focus == null ? mc.player : focus.player();

        float yaw = mc.player == null ? 0 : mc.player.getViewYRot(partial), pitch = 14;
        if (target != null && mc.player != null && target != mc.player) {
            Vec3 eye = mc.player.getEyePosition(partial), chest = target.getPosition(partial).add(0, 0.9, 0);
            Vec3 line = chest.subtract(eye);
            yaw = (float) Math.toDegrees(Math.atan2(-line.x, line.z));
            pitch = (float) Math.toDegrees(Math.atan2(-line.y, Math.hypot(line.x, line.z)));
        }
        if (cfg.cameraMode == BedWatchConfig.CameraMode.SPIN) {
            long period = Math.max(1, cfg.cameraSecondsPerTurn) * 1000L;
            yaw = (System.currentTimeMillis() % period) * 360f / period;
            pitch = 20;
        }

        if (target != null) {
            long now = System.nanoTime();
            float body = Mth.rotLerp(partial, target.yBodyRotO, target.yBodyRot);
            float head = Mth.rotLerp(partial, target.yHeadRotO, target.yHeadRot);
            float look = target.getViewXRot(partial);
            if (target.getId() != camTarget) { // new target: jump straight there
                camTarget = target.getId();
                camYaw = yaw;
                camPitch = pitch;
                bodyYaw = body;
                headYaw = head;
                headPitch = look;
            } else {
                float blend = 1 - (float) Math.exp(-(now - camTime) / 1e9 * 14);
                camYaw = Mth.rotLerp(blend, camYaw, yaw);
                camPitch = Mth.lerp(blend, camPitch, pitch);
                bodyYaw = Mth.rotLerp(blend, bodyYaw, body);
                headYaw = Mth.rotLerp(blend, headYaw, head);
                headPitch = Mth.lerp(blend, headPitch, look);
            }
            camTime = now;
        }
        double elevation = Math.toRadians(camPitch);

        begin(g, cfg.cameraSpot, CAM_W, CAM_H);
        g.fill(0, 0, CAM_W, CAM_H, 0x70101420);
        if (focus != null) {
            EnemyView.draw(g, focus.blocks(), new EnemyView.BlockOrigin(focus.x(), focus.y(), focus.z()),
                    target.getPosition(partial), camYaw, elevation);
        }
        centered(g, target == null ? "Closest enemy" : target.getScoreboardName(), CAM_W / 2, 3, TEXT);
        String info = focus == null ? "14m  MOVING" : focus.distance() + "m  " + doing(focus);
        centered(g, info, CAM_W / 2, CAM_H - 10, 0xFFFFD050);
        g.pose().popMatrix();

        if (target == null) return;
        int[] o = origin(g, cfg.cameraSpot, CAM_W, CAM_H);
        float s = cfg.cameraSpot.scale / 100f;
        // keep the chest in the middle at any angle
        double feetY = EnemyView.CENTER_Y + EnemyView.CHEST * Math.cos(elevation) * EnemyView.PER_BLOCK;
        float relativeHead = Mth.wrapDegrees(headYaw - bodyYaw);
        model(g, target, partial, (float) elevation, new float[]{Mth.wrapDegrees(bodyYaw - camYaw), relativeHead, headPitch},
                o[0], o[1] + Math.round(12 * s), o[0] + Math.round(CAM_W * s), o[1] + Math.round((CAM_H - 11) * s),
                (float) EnemyView.PER_BLOCK * s, o[0] + (float) EnemyView.CENTER_X * s, o[1] + (float) feetY * s);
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

    /**
     * Draws a player's real model inside the box, feet at (feetX, feetY), seen by a viewer facing viewYaw.
     * All coordinates are screen pixels. Only one model per frame can be drawn this way.
     */
    @SuppressWarnings("unchecked")
    private static void model(GuiGraphics g, Player target, float partial, float elevation, float[] angles, int x1,
                              int y1, int x2, int y2, float perBlock, float feetX, float feetY) {
        EntityRenderer<? super Entity, ?> renderer = (EntityRenderer<? super Entity, ?>)
                Minecraft.getInstance().getEntityRenderDispatcher().getRenderer((Entity) target);
        EntityRenderState state = renderer.createRenderState((Entity) target, partial);
        state.lightCoords = 15728880;
        state.shadowPieces.clear();
        state.outlineColor = 0;
        state.nameTag = null;
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = angles[0];
            living.yRot = angles[1];
            living.xRot = angles[2];
        }
        Quaternionf tilt = new Quaternionf().rotateX(-elevation);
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
            Gfx.disc(g, x, y - h * 0.36, Math.max(1, h * 0.13), color);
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
            float[] angles = {Mth.wrapDegrees(Mth.rotLerp(partial, victim.yBodyRotO, victim.yBodyRot) - yaw),
                    Mth.wrapDegrees(victim.yHeadRot - victim.yBodyRot), victim.getViewXRot(partial)};
            model(g, victim, partial, 0.25f, angles, o[0], o[1] + Math.round(13 * s), o[0] + Math.round(CHASE_W * s),
                    o[1] + Math.round(CHASE_H * s), (float) perBlock * s, (float) (o[0] + x * s), (float) (o[1] + feet * s));
        }
        begin(g, cfg.arrowCamSpot, CHASE_W, CHASE_H);
        if (!landed) arrowShaft(g);
        g.pose().popMatrix();
    }

    private static void arrowShaft(GuiGraphics g) {
        int x = CHASE_W / 2;
        g.fill(x - 1, CHASE_H - 24, x + 1, CHASE_H - 2, 0xFF9A7040);
        Gfx.arrow(g, x, CHASE_H - 27, 0, 12, 0xFFD8DEE8);
        Gfx.arrow(g, x, CHASE_H - 7, 0, 10, 0xFFF0F0F0);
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
}
