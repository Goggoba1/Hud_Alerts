package com.bedwatch.detect;

import com.bedwatch.config.BedWatchConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Runs every game tick (20 per second). Put new detection rules here. */
public final class Detector {
    private Detector() {}

    public record Blip(Vec3 pos, boolean teammate) {}
    public record Banner(AlertType type, String text, long start, long until) {}
    /** Nearest enemy for the proximity meter. trend: 1 closing in, -1 leaving, 0 holding. */
    public record Proximity(double distance, int range, int trend, String direction, boolean toBed) {}

    private static final int REARM_TICKS = 40;

    private static BlockPos bed;
    private static ClientLevel lastLevel;
    private static long now;
    private static long nextBeep;

    private static final List<Blip> blips = new ArrayList<>();
    private static final Map<AlertType, Banner> banners = new EnumMap<>(AlertType.class);
    private static final Map<String, Long> lastSeen = new HashMap<>();
    private static final Map<AlertType, Long> lastSound = new EnumMap<>(AlertType.class);
    private static Map<Integer, Vec3> projectilePositions = new HashMap<>();
    private static final ArrayDeque<double[]> distanceHistory = new ArrayDeque<>();
    private static int trackedId = -1;
    private static Proximity proximity;

    public static BlockPos bed() { return bed; }
    public static void setBed(BlockPos pos) { bed = pos == null ? null : pos.immutable(); }
    public static List<Blip> blips() { return blips; }
    public static Proximity proximity() { return proximity; }
    public static long now() { return now; }

    public static List<Banner> banners() {
        return banners.values().stream().filter(b -> b.until() > now).toList();
    }

    public static void reset() {
        blips.clear();
        banners.clear();
        lastSeen.clear();
        lastSound.clear();
        projectilePositions.clear();
        distanceHistory.clear();
        proximity = null;
        trackedId = -1;
    }

    public static void tick(Minecraft mc) {
        now++;
        BedWatchConfig cfg = BedWatchConfig.get();
        if (mc.level != lastLevel) {
            if (cfg.clearBedOnWorldChange) bed = null;
            lastLevel = mc.level;
            reset();
        }
        blips.clear();
        proximity = null;
        Player me = mc.player;
        if (!cfg.enabled || me == null || mc.level == null || me.isSpectator() || !me.isAlive()) return;

        Vec3 bedPos = bed == null ? null : Vec3.atCenterOf(bed);
        Player nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        boolean nearestToBed = false;

        for (Player p : mc.level.players()) {
            if (p == me || !p.isAlive() || p.isSpectator()) continue;
            if (cfg.ignoreInvisible && p.isInvisible()) continue;
            if (cfg.ignoreNpcs && mc.getConnection() != null
                    && mc.getConnection().getPlayerInfo(p.getUUID()) == null) continue;
            if (cfg.requireLineOfSight && !me.hasLineOfSight(p)) continue;

            boolean mate = TeamCheck.isTeammate(me, p);
            blips.add(new Blip(p.position(), mate));
            if (mate) continue;

            String name = p.getScoreboardName();
            double toMe = flatDistance(p.position(), me.position(), cfg);
            double toBed = bedPos == null ? Double.MAX_VALUE : flatDistance(p.position(), bedPos, cfg);

            if (toBed <= cfg.bedRadius) {
                raise(AlertType.BED_INTRUDER, name, name + " is " + (int) toBed + "m from your BED");
            }
            if (toMe <= cfg.playerRadius) {
                raise(AlertType.PLAYER_NEAR, name,
                        name + " " + (int) toMe + "m " + direction(me, p.position()));
            }
            if (p.isCrouching() && (toMe <= cfg.sneakRadius || toBed <= cfg.sneakRadius)) {
                raise(AlertType.SNEAKING, name, name + " is sneaking " + direction(me, p.position()));
            }
            checkBow(me, p, bedPos, cfg);

            boolean useBed = bedPos != null && switch (cfg.beepTarget) {
                case BED -> true;
                case ME -> false;
                case WHICHEVER_IS_CLOSER -> toBed < toMe;
            };
            double d = useBed ? toBed : toMe;
            if (d < nearestDistance) {
                nearestDistance = d;
                nearest = p;
                nearestToBed = useBed;
            }
        }

        updateProximity(me, nearest, nearestDistance, nearestToBed, cfg);
        checkProjectiles(mc, me, bedPos, cfg);
    }

    private static void checkBow(Player me, Player p, Vec3 bedPos, BedWatchConfig cfg) {
        if (!p.isUsingItem() || p.distanceTo(me) > cfg.bowRadius) return;
        ItemStack item = p.getUseItem();
        if (!item.is(Items.BOW) && !item.is(Items.CROSSBOW)) return;
        boolean atMe = aimsAt(p, me.getEyePosition());
        boolean atBed = bedPos != null && aimsAt(p, bedPos);
        if (cfg.bowOnlyWhenAimed && !atMe && !atBed) return;
        int charge = Math.min(100, p.getTicksUsingItem() * 5);
        String target = atMe ? " at YOU" : atBed ? " at your BED" : " " + direction(me, p.position());
        raise(AlertType.BOW_DRAW, p.getScoreboardName(),
                p.getScoreboardName() + " drawing " + charge + "%" + target);
    }

    private static boolean aimsAt(Player p, Vec3 target) {
        Vec3 to = target.subtract(p.getEyePosition()).normalize();
        return p.getViewVector(1f).dot(to) > 0.95; // about an 18 degree cone
    }

    private static void checkProjectiles(Minecraft mc, Player me, Vec3 bedPos, BedWatchConfig cfg) {
        Map<Integer, Vec3> current = new HashMap<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            boolean fireball = e.getType() == EntityType.FIREBALL;
            boolean arrow = e.getType() == EntityType.ARROW || e.getType() == EntityType.SPECTRAL_ARROW;
            if (!fireball && !arrow) continue;

            Vec3 pos = e.position();
            current.put(e.getId(), pos);
            Vec3 before = projectilePositions.get(e.getId());
            Vec3 velocity = before == null ? e.getDeltaMovement() : pos.subtract(before);
            if (velocity.lengthSqr() < 0.03) continue; // stuck in a block
            if (pos.distanceTo(me.position()) > cfg.projectileRadius) continue;
            if (cfg.requireLineOfSight && !me.hasLineOfSight(e)) continue;
            if (e instanceof Projectile proj && proj.getOwner() != null) {
                Entity owner = proj.getOwner();
                if (owner == me || (owner instanceof Player op && TeamCheck.isTeammate(me, op))) continue;
            }

            boolean atMe = willHit(pos, velocity, me.position().add(0, 1, 0), fireball);
            boolean atBed = bedPos != null && willHit(pos, velocity, bedPos, fireball);
            if (!atMe && !atBed) continue;

            AlertType type = fireball ? AlertType.FIREBALL : AlertType.ARROW;
            String what = fireball ? "FIREBALL" : "ARROW";
            raise(type, "e" + e.getId(), what + (atMe ? " at YOU " + direction(me, pos) : " at your BED"));
        }
        projectilePositions = current;
    }

    /** Closest point of the flight path to the target. Arrows get extra height slack because they drop. */
    private static boolean willHit(Vec3 pos, Vec3 velocity, Vec3 target, boolean fireball) {
        Vec3 to = target.subtract(pos);
        double t = to.dot(velocity) / velocity.lengthSqr();
        if (t <= 0 || t > 80) return false; // moving away, or over 4 seconds out
        Vec3 miss = velocity.scale(t).subtract(to);
        if (fireball) return miss.length() <= 5;
        return Math.hypot(miss.x, miss.z) <= 3 && Math.abs(miss.y) <= 8;
    }

    private static void updateProximity(Player me, Player nearest, double distance, boolean toBed,
                                        BedWatchConfig cfg) {
        int range = toBed ? cfg.bedRadius : cfg.playerRadius;
        if (nearest == null || distance > range) {
            distanceHistory.clear();
            trackedId = -1;
            return;
        }
        if (nearest.getId() != trackedId) {
            distanceHistory.clear();
            trackedId = nearest.getId();
        }
        distanceHistory.addLast(new double[]{distance});
        if (distanceHistory.size() > 10) distanceHistory.removeFirst();
        double change = distance - distanceHistory.getFirst()[0];
        int trend = change < -0.6 ? 1 : change > 0.6 ? -1 : 0;
        proximity = new Proximity(distance, range, trend, direction(me, nearest.position()), toBed);

        // Quiet when they are walking away
        if (cfg.proximityBeep && trend >= 0 && now >= nextBeep) {
            double f = Mth.clamp(distance / range, 0, 1);
            nextBeep = now + Math.round(Mth.lerp(f, cfg.beepFastTicks, cfg.beepSlowTicks));
            Sounds.play("bedwatch:beep", cfg.beepVolume, (float) (1.25 - 0.3 * f));
        }
    }

    private static void raise(AlertType type, String subject, String text) {
        BedWatchConfig cfg = BedWatchConfig.get();
        BedWatchConfig.AlertSettings s = cfg.alert(type);
        if (!s.enabled) return;

        String key = type.name() + ':' + subject;
        Long seen = lastSeen.put(key, now);
        boolean fresh = seen == null || now - seen > REARM_TICKS;

        Banner old = banners.get(type);
        long start = old != null && old.until() > now ? old.start() : now;
        banners.put(type, new Banner(type, text, start, now + cfg.bannerSeconds * 20L));

        if (fresh && s.sound && now - lastSound.getOrDefault(type, -100L) >= 15) {
            lastSound.put(type, now);
            Sounds.play(s.soundId, s.volume, 1f);
        }
    }

    /** Fires every alert once so you can check looks and sounds. */
    public static void test() {
        lastSeen.clear();
        lastSound.clear();
        for (AlertType t : AlertType.values()) raise(t, "test", "Test: " + t.label);
    }

    private static double flatDistance(Vec3 a, Vec3 b, BedWatchConfig cfg) {
        if (Math.abs(a.y - b.y) > cfg.maxHeightDifference) return Double.MAX_VALUE;
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    private static String direction(Player me, Vec3 target) {
        double yaw = Math.toDegrees(Math.atan2(-(target.x - me.getX()), target.z - me.getZ()));
        float relative = Mth.wrapDegrees((float) yaw - me.getYRot());
        String[] names = {"AHEAD", "FRONT-RIGHT", "RIGHT", "BACK-RIGHT", "BEHIND", "BACK-LEFT", "LEFT", "FRONT-LEFT"};
        return names[Math.floorMod(Math.round(relative / 45f), 8)];
    }
}
