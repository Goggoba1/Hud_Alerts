package com.bedwatch.detect;

import com.bedwatch.config.BedWatchConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Runs every game tick (20 per second). Put new detection rules here. */
public final class Detector {
    private Detector() {}

    public enum Motion { STILL, MOVING, BRIDGING }
    /** under: blocks below the player at left, back-left, back, back-right, right of their heading. */
    public record Blip(Player player, Vec3 pos, boolean teammate, boolean[] under, Motion motion) {}
    public record Threat(String name, int distance, String direction, int color, String holding, Motion motion) {}
    /** Closest enemy, for the 360 view. ring: blocks under them at 16 world angles. */
    /** blocks: map colors (0 = empty) of the cube of blocks around them, starting at (x, y, z). */
    public record Focus(Player player, int distance, int[][][] blocks, int x, int y, int z, Motion motion) {}
    public record Stock(int iron, int gold, int diamond, int emerald, int blocks, int seconds) {}
    /** An arrow in flight. victim is null if it is not predicted to hit a player. */
    public record Shot(Entity arrow, Vec3 velocity, Player victim, String heading, String direction,
                       int distance, int danger, long seen) {}
    private static Stock stock;
    private static Defense defense;
    private static boolean lobby;
    private static long blockGraceUntil;
    private static boolean blockWarned, shopReminded;
    private static long matchStart;
    private static int lastBlocks;
    public record Banner(AlertType type, String text, long start, long until) {}
    /** Nearest enemy for the proximity meter. trend: 1 closing in, -1 leaving, 0 holding. */
    public record Proximity(double distance, int range, int trend, String direction, boolean toBed) {}

    private static final int REARM_TICKS = 40;

    private static BlockPos bed;
    private static Set<String> openFaces; // null until the bed has been looked at once
    private static long snoozedUntil;
    private static final List<Threat> threats = new ArrayList<>();
    private static Map<Integer, Vec3> playerPositions = new HashMap<>();
    private static Focus focus;
    private static final List<Shot> shots = new ArrayList<>();
    private static Shot chase;
    private static long chaseSeen;
    private static long highlightUntil;
    private static Integer spawnColor;
    private static boolean manualBed;
    private static int noArmorTicks, bedSearchTicks;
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
    public static List<Threat> threats() { return threats; }
    public static Focus focus() { return focus; }
    public static List<Shot> shots() { return shots; }
    public static Stock stock() { return stock; }
    public static Defense defense() { return defense; }
    public static boolean inLobby() { return lobby; }

    /** open: left/right of the foot half, left/right of the head half, foot end, head end, top of foot, top of head. */
    public record Defense(Direction head, boolean[] open) {}
    /** The shot the chase camera follows. Held for 1.5s after it lands so you can see it. */
    public static Shot chase() { return chase != null && now - chaseSeen <= 30 ? chase : null; }
    public static boolean highlighting() { return bed != null && highlightUntil > now; }

    /** Yaw of what you are looking through, so F5 and free look mods are handled. */
    public static float viewYaw() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().yRot();
    }

    public static void clearBed() {
        bed = null;
        openFaces = null;
        manualBed = false;
        highlightUntil = 0;
    }

    /** Snaps to the nearest bed block, so it also works when you aim at the blocks covering it. */
    public static boolean setBed(Level level, BlockPos target) {
        BlockPos best = null;
        for (BlockPos p : BlockPos.betweenClosed(target.offset(-2, -2, -2), target.offset(2, 2, 2))) {
            if (level.getBlockState(p).getBlock() instanceof BedBlock
                    && (best == null || p.distSqr(target) < best.distSqr(target))) best = p.immutable();
        }
        bed = best != null ? best : target.immutable();
        openFaces = null;
        manualBed = true;
        highlight();
        return best != null;
    }

    public static boolean toggleSnooze(int seconds) {
        if (snoozedUntil > now) {
            snoozedUntil = 0;
            return false;
        }
        snoozedUntil = now + seconds * 20L;
        banners.clear();
        return true;
    }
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
        threats.clear();
        playerPositions.clear();
        focus = null;
        shots.clear();
        chase = null;
    }

    public static void tick(Minecraft mc) {
        now++;
        BedWatchConfig cfg = BedWatchConfig.get();
        if (mc.level != lastLevel) {
            if (cfg.clearBedOnWorldChange) bed = null;
            openFaces = null;
            matchStart = now;
            spawnColor = null;
            manualBed = false;
            highlightUntil = 0;
            lastLevel = mc.level;
            reset();
        }
        blips.clear();
        threats.clear();
        focus = null;
        shots.clear();
        defense = null;
        proximity = null;
        Player me = mc.player;
        if (!cfg.enabled || me == null || mc.level == null || me.isSpectator() || !me.isAlive()) return;

        lobby = cfg.lobbyMode && holdsLobbyItems(me);
        if (lobby) { // choosing a team: forget the last match and stay quiet
            bed = null;
            openFaces = null;
            spawnColor = null;
            manualBed = false;
            highlightUntil = 0;
            stock = null;
            defense = null;
            banners.clear();
            matchStart = now;
            return;
        }

        autoBed(mc, me, cfg);
        if (highlighting()) outline(mc);
        countStock(me, cfg);

        Vec3 bedPos = bed == null ? null : Vec3.atCenterOf(bed);
        Player nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        boolean nearestToBed = false;
        Player closest = null; // closest to me, for the 360 view
        double closestDistance = cfg.cameraRange;
        Motion closestMotion = Motion.STILL;
        Map<Integer, Vec3> positions = new HashMap<>();
        checkBed(mc, cfg);

        for (Player p : mc.level.players()) {
            if (p == me || !p.isAlive() || p.isSpectator()) continue;
            if (cfg.ignoreInvisible && p.isInvisible()) continue;
            if (cfg.ignoreNpcs && mc.getConnection() != null
                    && mc.getConnection().getPlayerInfo(p.getUUID()) == null) continue;
            if (cfg.requireLineOfSight && !me.hasLineOfSight(p)) continue;

            if (cfg.onlyLeatherArmor && !TeamCheck.wearsDyedLeather(p)) continue;

            positions.put(p.getId(), p.position());
            Vec3 previous = playerPositions.get(p.getId());
            double mx = previous == null ? 0 : p.getX() - previous.x;
            double mz = previous == null ? 0 : p.getZ() - previous.z;
            boolean moving = Math.hypot(mx, mz) > 0.03;
            float heading = moving ? (float) Math.toDegrees(Math.atan2(-mx, mz)) : p.getYRot();
            boolean[] under = new boolean[5];
            float[] offsets = {-90, -135, 180, 135, 90};
            for (int i = 0; i < 5; i++) under[i] = blockBelow(mc.level, p, heading + offsets[i]);
            boolean holdsBlock = p.getMainHandItem().getItem() instanceof BlockItem
                    || p.getOffhandItem().getItem() instanceof BlockItem;
            // Bridging: a block in hand, moving or sneaking, and nothing to either side
            Motion motion = holdsBlock && (moving || p.isCrouching()) && !under[0] && !under[4]
                    ? Motion.BRIDGING : moving ? Motion.MOVING : Motion.STILL;

            boolean mate = TeamCheck.isTeammate(me, p);
            blips.add(new Blip(p, p.position(), mate, under, motion));
            if (mate) continue;

            if (p.distanceTo(me) <= closestDistance) {
                closest = p;
                closestDistance = p.distanceTo(me);
                closestMotion = motion;
            }
            threats.add(new Threat(p.getScoreboardName(), (int) p.distanceTo(me), direction(me, p.position()),
                    TeamCheck.color(p), p.getMainHandItem().isEmpty() ? "" : p.getMainHandItem().getHoverName().getString(),
                    motion));

            String name = p.getScoreboardName();
            double toMe = flatDistance(p.position(), me.position(), cfg);
            double toBed = bedPos == null ? Double.MAX_VALUE : flatDistance(p.position(), bedPos, cfg);

            if (toBed <= cfg.bedRadius && cfg.nearBedOutline) {
                // depth tested, so walls hide it
                try (var ignored = mc.collectPerTickGizmos()) {
                    Gizmos.cuboid(p.getBoundingBox().inflate(0.08), GizmoStyle.stroke(cfg.nearBedColor, 3f));
                }
            }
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
            boolean fireCharge = p.getMainHandItem().is(Items.FIRE_CHARGE);
            if ((fireCharge || p.getMainHandItem().is(Items.TNT)) && Math.min(toMe, toBed) <= cfg.holdingRadius) {
                raise(AlertType.HOLDING, name,
                        name + " holds " + (fireCharge ? "a FIREBALL " : "TNT ") + direction(me, p.position()));
            }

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

        playerPositions = positions;
        threats.sort(Comparator.comparingInt(Threat::distance));
        if (closest != null) {
            int bx = Mth.floor(closest.getX()) - 3, by = Mth.floor(closest.getY() + 0.01) - 3,
                    bz = Mth.floor(closest.getZ()) - 3;
            int[][][] around = new int[7][7][7];
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            for (int x = 0; x < 7; x++) {
                for (int y = 0; y < 7; y++) {
                    for (int z = 0; z < 7; z++) {
                        BlockState block = mc.level.getBlockState(at.set(bx + x, by + y, bz + z));
                        if (block.isAir() || block.canBeReplaced()) continue;
                        int color = block.getMapColor(mc.level, at).col;
                        around[x][y][z] = color == 0 ? 0xB0B8C0 : color; // glass has no map color
                    }
                }
            }
            focus = new Focus(closest, (int) closestDistance, around, bx, by, bz, closestMotion);
        }
        updateProximity(me, nearest, nearestDistance, nearestToBed, cfg);
        checkProjectiles(mc, me, bedPos, cfg);
    }

    private static boolean blockBelow(Level level, Player p, float yaw) {
        double x = p.getX() - Math.sin(Math.toRadians(yaw));
        double z = p.getZ() + Math.cos(Math.toRadians(yaw));
        for (double depth = 0.5; depth <= 1.5; depth += 1) { // two layers, so jumping still counts
            if (!level.getBlockState(BlockPos.containing(x, p.getY() - depth, z)).canBeReplaced()) return true;
        }
        return false;
    }

    /** Warns when a side or top of your bed that was covered opens up, or the bed disappears. */
    private static void checkBed(Minecraft mc, BedWatchConfig cfg) {
        if (bed == null || !mc.level.hasChunkAt(bed)) {
            openFaces = null;
            return;
        }
        BlockState state = mc.level.getBlockState(bed);
        if (!(state.getBlock() instanceof BedBlock)) {
            if (openFaces != null) raise(AlertType.BED_GONE, "bed", "Your BED is GONE");
            openFaces = null;
            return;
        }
        BlockPos other = bed.relative(BedBlock.getConnectedDirection(state));
        defense = defense(mc.level, state);
        Set<String> open = new HashSet<>();
        for (BlockPos half : new BlockPos[]{bed, other}) {
            for (Direction side : new Direction[]{Direction.UP, Direction.NORTH, Direction.SOUTH,
                    Direction.EAST, Direction.WEST}) {
                BlockPos next = half.relative(side);
                if (!next.equals(bed) && !next.equals(other) && mc.level.getBlockState(next).canBeReplaced()) {
                    open.add(next.toShortString());
                }
            }
        }
        if (openFaces != null && !openFaces.containsAll(open)) {
            raise(AlertType.BED_EXPOSED, "bed" + now, "Your BED is EXPOSED (" + open.size() + " open sides)");
        }
        openFaces = open;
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
            if (e.getType() == EntityType.TNT) {
                boolean nearMe = e.distanceTo(me) <= 7;
                if (nearMe || (bedPos != null && e.position().distanceTo(bedPos) <= 8)) {
                    raise(AlertType.TNT, "e" + e.getId(),
                            "LIT TNT " + (nearMe ? "next to YOU " + direction(me, e.position()) : "at your BED"));
                }
                continue;
            }
            boolean pearl = e.getType() == EntityType.ENDER_PEARL;
            boolean fireball = e.getType() == EntityType.FIREBALL;
            boolean arrow = e.getType() == EntityType.ARROW || e.getType() == EntityType.SPECTRAL_ARROW;
            if (arrow) {
                trackArrow(mc, me, e, bedPos, cfg, current);
                continue;
            }
            if (!fireball && !pearl) continue;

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

            if (cfg.onlyLeatherArmor && e instanceof Projectile shot && shot.getOwner() instanceof Player shooter
                    && !TeamCheck.wearsDyedLeather(shooter)) continue;

            boolean atMe = willHit(pos, velocity, me.position().add(0, 1, 0), fireball);
            boolean atBed = bedPos != null && willHit(pos, velocity, bedPos, fireball);
            if (!atMe && !atBed) continue;

            AlertType type = fireball ? AlertType.FIREBALL : AlertType.PEARL;
            String what = fireball ? "FIREBALL" : "ENDER PEARL";
            raise(type, "e" + e.getId(), what + (atMe ? " at YOU " + direction(me, pos) : " at your BED"));
        }
        projectilePositions = current;
        shots.sort(Comparator.comparingInt((Shot x) -> -x.danger()).thenComparingInt(Shot::distance));
        for (Shot shot : shots) {
            boolean mine = shot.danger() == 1;
            if (shot.victim() == null || (mine && !cfg.arrowCamMyShots)) continue;
            chase = shot;
            chaseSeen = now;
            break;
        }
    }

    /** danger: 3 = you, 2 = teammate or bed, 1 = your own shot, 0 = anything else. */
    private static void trackArrow(Minecraft mc, Player me, Entity e, Vec3 bedPos, BedWatchConfig cfg,
                                   Map<Integer, Vec3> current) {
        Vec3 pos = e.position();
        current.put(e.getId(), pos);
        Vec3 before = projectilePositions.get(e.getId());
        Vec3 velocity = before == null ? e.getDeltaMovement() : pos.subtract(before);
        if (velocity.lengthSqr() < 0.25) return; // stuck or falling slowly
        if (pos.distanceTo(me.position()) > cfg.projectileRadius) return;
        if (cfg.requireLineOfSight && !me.hasLineOfSight(e)) return;
        Entity owner = e instanceof Projectile proj ? proj.getOwner() : null;

        // Fly the arrow forward with gravity and drag until it meets a player, the bed or a block
        Player victim = null;
        boolean hitsBed = false;
        Vec3 point = pos, v = velocity;
        for (int i = 0; i < 60 && victim == null && !hitsBed; i++) {
            Vec3 next = point.add(v);
            for (Player p : mc.level.players()) {
                if (p == owner || !p.isAlive() || p.isSpectator()) continue;
                if (cfg.ignoreInvisible && p != me && p.isInvisible()) continue;
                Vec3 body = p.position().add(0, 0.9, 0);
                if (body.subtract(pos).dot(velocity) > 0 && segmentDistance(point, next, body) < 1.3) {
                    victim = p;
                    break;
                }
            }
            hitsBed = victim == null && bedPos != null && segmentDistance(point, next, bedPos) < 1.5;
            if (!mc.level.getBlockState(BlockPos.containing(next)).canBeReplaced()) break;
            point = next;
            v = v.scale(0.99).add(0, -0.05, 0);
        }

        boolean mine = owner == me;
        boolean friendlyShot = owner instanceof Player op && !mine && TeamCheck.isTeammate(me, op);
        boolean atMe = victim == me;
        boolean atFriend = victim != null && victim != me && TeamCheck.isTeammate(me, victim);
        boolean enemyShot = !mine && !friendlyShot;
        int danger = mine ? 1 : !enemyShot ? 0 : atMe ? 3 : atFriend || hitsBed ? 2 : 0;
        String heading = atMe ? "YOU" : victim != null ? victim.getScoreboardName() : hitsBed ? "your BED" : "no one";
        shots.add(new Shot(e, velocity, victim, heading, direction(me, pos), (int) pos.distanceTo(me.position()),
                danger, now));
        if (danger >= 2) {
            raise(AlertType.ARROW, "e" + e.getId(),
                    "ARROW " + direction(me, pos) + " heading to " + heading);
        }
    }

    private static double segmentDistance(Vec3 a, Vec3 b, Vec3 point) {
        Vec3 ab = b.subtract(a);
        double t = Mth.clamp(point.subtract(a).dot(ab) / Math.max(1e-6, ab.lengthSqr()), 0, 1);
        return a.add(ab.scale(t)).distanceTo(point);
    }

    /** Picks the closest bed when you appear in a full set of dyed armor. */
    private static void autoBed(Minecraft mc, Player me, BedWatchConfig cfg) {
        Integer color = TeamCheck.fullDyedColor(me);
        if (!TeamCheck.wearsDyedLeather(me)) {
            // No armor for 5 seconds means lobby or a new game, so look again next time
            // 15s, so a respawn countdown does not throw the bed away
            if (++noArmorTicks == 300) {
                spawnColor = null;
                if (cfg.autoBed && !manualBed) {
                    bed = null;
                    openFaces = null;
                }
            }
            return;
        }
        noArmorTicks = 0;
        if (!cfg.autoBed || color == null || manualBed) return;
        if (!color.equals(spawnColor)) {
            matchStart = now;
            spawnColor = color;
            bed = null;
            openFaces = null;
            bedSearchTicks = 200; // chunks may still be loading
        }
        if (bed != null || bedSearchTicks <= 0 || --bedSearchTicks % 20 != 0) return;

        BlockPos from = me.blockPosition();
        BlockPos best = null;
        for (BlockPos p : BlockPos.betweenClosed(from.offset(-32, -12, -32), from.offset(32, 12, 32))) {
            if (mc.level.getBlockState(p).getBlock() instanceof BedBlock
                    && (best == null || p.distSqr(from) < best.distSqr(from))) best = p.immutable();
        }
        if (best != null) {
            bed = best;
            openFaces = null;
            highlight();
        }
    }

    private static void highlight() {
        BedWatchConfig cfg = BedWatchConfig.get();
        if (cfg.bedHighlight) highlightUntil = now + cfg.bedHighlightSeconds * 20L;
    }

    /** A box drawn around both halves of your bed, visible only to you. */
    private static void outline(Minecraft mc) {
        BlockState state = mc.level.getBlockState(bed);
        AABB box = new AABB(bed);
        if (state.getBlock() instanceof BedBlock) {
            box = box.minmax(new AABB(bed.relative(BedBlock.getConnectedDirection(state))));
        }
        box = new AABB(box.minX, box.minY, box.minZ, box.maxX, box.minY + 0.6, box.maxZ).inflate(0.03);
        int color = BedWatchConfig.get().bedColor;
        try (var ignored = mc.collectPerTickGizmos()) {
            Gizmos.cuboid(box, GizmoStyle.strokeAndFill(color, 3f, (color & 0xFFFFFF) | 0x38000000)).setAlwaysOnTop();
        }
    }

    private static boolean holdsLobbyItems(Player me) {
        boolean bedItem = false, wool = false;
        for (int i = 0; i < me.getInventory().getContainerSize(); i++) {
            ItemStack item = me.getInventory().getItem(i);
            if (item.getItem() instanceof BlockItem block && block.getBlock() instanceof BedBlock) bedItem = true;
            if (item.is(Items.WHITE_WOOL)) wool = true;
        }
        return bedItem && wool;
    }

    private static Defense defense(Level level, BlockState state) {
        Direction head = state.getValue(BedBlock.FACING);
        BlockPos foot = state.getValue(BedBlock.PART) == BedPart.FOOT ? bed : bed.relative(head.getOpposite());
        BlockPos top = foot.relative(head);
        BlockPos[] around = {
                foot.relative(head.getCounterClockWise()), foot.relative(head.getClockWise()),
                top.relative(head.getCounterClockWise()), top.relative(head.getClockWise()),
                foot.relative(head.getOpposite()), top.relative(head), foot.above(), top.above()};
        boolean[] open = new boolean[around.length];
        for (int i = 0; i < around.length; i++) open[i] = level.getBlockState(around[i]).canBeReplaced();
        return new Defense(head, open);
    }

    private static void countStock(Player me, BedWatchConfig cfg) {
        int iron = 0, gold = 0, diamond = 0, emerald = 0, blocks = 0;
        for (int i = 0; i < me.getInventory().getContainerSize(); i++) {
            ItemStack item = me.getInventory().getItem(i);
            if (item.is(Items.IRON_INGOT)) iron += item.getCount();
            else if (item.is(Items.GOLD_INGOT)) gold += item.getCount();
            else if (item.is(Items.DIAMOND)) diamond += item.getCount();
            else if (item.is(Items.EMERALD)) emerald += item.getCount();
            else if (item.getItem() instanceof BlockItem) blocks += item.getCount();
        }
        stock = new Stock(iron, gold, diamond, emerald, blocks, (int) ((now - matchStart) / 20));
        // Buying gives blocks in steps, so wait a moment after the count goes up
        if (blocks > lastBlocks) blockGraceUntil = now + cfg.lowBlockDelaySeconds * 20L;
        if (blocks == 0 || blocks >= cfg.lowBlockCount) {
            blockWarned = false;
        } else if (cfg.lowBlockWarning && !blockWarned && now >= blockGraceUntil) {
            raise(AlertType.LOW_BLOCKS, "blocks" + now, "Only " + blocks + " blocks left");
            blockWarned = true;
        }
        int money = switch (cfg.shopItem) {
            case IRON -> iron;
            case GOLD -> gold;
            case DIAMOND -> diamond;
            case EMERALD -> emerald;
        };
        if (money < cfg.shopAmount) {
            shopReminded = false;
        } else if (cfg.shopReminder && !shopReminded) {
            raise(AlertType.SHOP, "shop" + now, "You have " + money + " " + cfg.shopItem.name().toLowerCase());
            shopReminded = true;
        }
        lastBlocks = blocks;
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
        if (!s.enabled || snoozedUntil > now) return;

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
        snoozedUntil = 0;
        for (AlertType t : AlertType.values()) raise(t, "test", "Test: " + t.label);
    }

    private static double flatDistance(Vec3 a, Vec3 b, BedWatchConfig cfg) {
        if (Math.abs(a.y - b.y) > cfg.maxHeightDifference) return Double.MAX_VALUE;
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    private static String direction(Player me, Vec3 target) {
        double yaw = Math.toDegrees(Math.atan2(-(target.x - me.getX()), target.z - me.getZ()));
        float relative = Mth.wrapDegrees((float) yaw - viewYaw());
        String[] names = {"AHEAD", "FRONT-RIGHT", "RIGHT", "BACK-RIGHT", "BEHIND", "BACK-LEFT", "LEFT", "FRONT-LEFT"};
        return names[Math.floorMod(Math.round(relative / 45f), 8)];
    }
}
