package com.bedwatch.hud;

import com.bedwatch.BedWatchClient;
import com.bedwatch.detect.Detector;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Paints the blocks around the enemy into a texture, fading out with ordered dithering.
 * It only repaints when something visibly changed, at most 30 times a second.
 */
final class EnemyView {
    private EnemyView() {}

    static final int W = 100, H = 110; // size on the HUD
    static final double CENTER_X = 50, CENTER_Y = 56, PER_BLOCK = 28, CHEST = 0.9;
    private static final int RES = 2;           // texture pixels per HUD pixel
    private static final int[] BAYER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};

    private static final Identifier ID = BedWatchClient.id("generated/enemy_view");
    private static final int[] pixels = new int[W * RES * H * RES];
    private static DynamicTexture texture;
    private static long lastKey, lastPaint;

    private record Cube(int x, int y, int z, double depth) {}

    static void draw(GuiGraphics g, int[][][] blocks, BlockOrigin origin, Vec3 feet, float yaw, double elevation) {
        if (texture == null) texture = Gfx.texture(ID, W * RES, H * RES);
        long key = Arrays.deepHashCode(blocks) * 31L + Math.round(yaw) * 1009L
                + Math.round(Math.toDegrees(elevation)) * 15485863L + Math.round(feet.x * 32) * 7919L
                + Math.round(feet.y * 32) * 104729L + Math.round(feet.z * 32) * 1299709L;
        long now = System.currentTimeMillis();
        if (key != lastKey && now - lastPaint >= 20) { // up to 50 repaints a second, none when still
            lastKey = key;
            lastPaint = now;
            paint(blocks, origin, feet, yaw, elevation);
        }
        Gfx.draw(g, ID, 0, 0, W, H, W * RES, H * RES, -1);
    }

    /** World position of blocks[0][0][0]. */
    record BlockOrigin(int x, int y, int z) {}

    private static void paint(int[][][] blocks, BlockOrigin o, Vec3 feet, float yaw, double elevation) {
        Arrays.fill(pixels, 0);
        double sin = Math.sin(Math.toRadians(yaw)), cos = Math.cos(Math.toRadians(yaw));
        double up = Math.cos(elevation), lean = Math.sin(elevation);
        List<Cube> cubes = new ArrayList<>();
        for (int x = 0; x < blocks.length; x++) {
            for (int y = 0; y < blocks[0].length; y++) {
                for (int z = 0; z < blocks[0][0].length; z++) {
                    if (blocks[x][y][z] == 0) continue;
                    double rx = o.x + x + 0.5 - feet.x, ry = o.y + y + 0.5 - feet.y - CHEST,
                            rz = o.z + z + 0.5 - feet.z;
                    double forward = -rx * sin + rz * cos;
                    cubes.add(new Cube(x, y, z, forward * up - ry * lean)); // distance into the screen
                }
            }
        }
        cubes.sort(Comparator.comparingDouble((Cube c) -> -c.depth()));
        Projector p = new Projector(sin, cos, up, lean);
        // the player's outline on screen: a thick line from feet to head
        double[] low = p.at(new double[]{0, 0.15, 0}), high = p.at(new double[]{0, 1.75, 0});

        for (Cube c : cubes) {
            double x = o.x + c.x - feet.x, y = o.y + c.y - feet.y, z = o.z + c.z - feet.z;
            int color = blocks[c.x][c.y][c.z];
            double dx = x + 0.5, dy = y + 0.5 - CHEST, dz = z + 0.5;
            double fade = Mth.clamp(1 - (Math.sqrt(dx * dx + dy * dy + dz * dz) - 1.8) / 1.8, 0, 1);
            if (fade <= 0) continue;
            // blocks between the camera and the player turn into an outline where they would cover them
            double[][] hole = c.depth() < -0.35 ? new double[][]{low, high} : null;
            if (!solid(blocks, c.x, c.y + 1, c.z) && lean > 0) {
                face(p, new double[][]{{x, y + 1, z}, {x + 1, y + 1, z}, {x + 1, y + 1, z + 1}, {x, y + 1, z + 1}},
                        color, 1.0, fade, hole);
            }
            if (!solid(blocks, c.x, c.y - 1, c.z) && lean < 0) { // seen from below
                face(p, new double[][]{{x, y, z}, {x + 1, y, z}, {x + 1, y, z + 1}, {x, y, z + 1}},
                        color, 0.45, fade, hole);
            }
            // a side is visible when its normal points back towards the viewer
            if (sin > 0 && !solid(blocks, c.x + 1, c.y, c.z)) {
                face(p, new double[][]{{x + 1, y, z}, {x + 1, y, z + 1}, {x + 1, y + 1, z + 1}, {x + 1, y + 1, z}},
                        color, 0.7, fade, hole);
            }
            if (sin < 0 && !solid(blocks, c.x - 1, c.y, c.z)) {
                face(p, new double[][]{{x, y, z}, {x, y, z + 1}, {x, y + 1, z + 1}, {x, y + 1, z}},
                        color, 0.7, fade, hole);
            }
            if (cos < 0 && !solid(blocks, c.x, c.y, c.z + 1)) {
                face(p, new double[][]{{x, y, z + 1}, {x + 1, y, z + 1}, {x + 1, y + 1, z + 1}, {x, y + 1, z + 1}},
                        color, 0.55, fade, hole);
            }
            if (cos > 0 && !solid(blocks, c.x, c.y, c.z - 1)) {
                face(p, new double[][]{{x, y, z}, {x + 1, y, z}, {x + 1, y + 1, z}, {x, y + 1, z}},
                        color, 0.55, fade, hole);
            }
        }

        NativeImage image = texture.getPixels();
        for (int py = 0; py < H * RES; py++) {
            for (int px = 0; px < W * RES; px++) image.setPixel(px, py, pixels[py * W * RES + px]);
        }
        texture.upload();
    }

    private static boolean solid(int[][][] b, int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < b.length && y < b[0].length && z < b[0][0].length && b[x][y][z] != 0;
    }

    private record Projector(double sin, double cos, double up, double lean) {
        double[] at(double[] v) {
            double right = -v[0] * cos - v[2] * sin;
            double forward = -v[0] * sin + v[2] * cos;
            return new double[]{(CENTER_X + right * PER_BLOCK) * RES,
                    (CENTER_Y - ((v[1] - CHEST) * up + forward * lean) * PER_BLOCK) * RES};
        }
    }

    private static double nearLine(double x, double y, double[] a, double[] b) {
        double dx = b[0] - a[0], dy = b[1] - a[1];
        double t = Mth.clamp(((x - a[0]) * dx + (y - a[1]) * dy) / Math.max(1e-6, dx * dx + dy * dy), 0, 1);
        return Math.hypot(x - a[0] - dx * t, y - a[1] - dy * t);
    }

    /** Fills one convex face, with a darker rim so blocks stay readable. */
    private static void face(Projector projector, double[][] corners, int rgb, double shade, double fade,
                             double[][] hole) {
        double[][] p = new double[4][];
        double minX = 1e9, maxX = -1e9, minY = 1e9, maxY = -1e9;
        for (int i = 0; i < 4; i++) {
            p[i] = projector.at(corners[i]);
            minX = Math.min(minX, p[i][0]);
            maxX = Math.max(maxX, p[i][0]);
            minY = Math.min(minY, p[i][1]);
            maxY = Math.max(maxY, p[i][1]);
        }
        double[] ex = new double[4], ey = new double[4], length = new double[4];
        for (int i = 0; i < 4; i++) {
            ex[i] = p[(i + 1) % 4][0] - p[i][0];
            ey[i] = p[(i + 1) % 4][1] - p[i][1];
            length[i] = Math.max(1e-6, Math.hypot(ex[i], ey[i]));
        }
        int width = W * RES;
        for (int y = Math.max(0, (int) minY); y < Math.min(H * RES, (int) Math.ceil(maxY)); y++) {
            for (int x = Math.max(0, (int) minX); x < Math.min(width, (int) Math.ceil(maxX)); x++) {
                double low = 1e9, high = -1e9;
                for (int i = 0; i < 4; i++) {
                    double d = (ex[i] * (y + 0.5 - p[i][1]) - ey[i] * (x + 0.5 - p[i][0])) / length[i];
                    low = Math.min(low, d);
                    high = Math.max(high, d);
                }
                if (low < 0 && high > 0) continue; // outside
                // dithered in 2x2 cells so the pattern is visible on screen
                if (fade * 16 <= BAYER[((x >> 1) & 3) + ((y >> 1) & 3) * 4] + 0.5) continue;
                boolean rim = Math.min(Math.abs(low), Math.abs(high)) < 1.2;
                if (hole != null && nearLine(x, y, hole[0], hole[1]) < 0.55 * PER_BLOCK * RES
                        && !(rim && ((x + y) & 2) == 0)) continue; // dotted outline only
                double s = rim ? shade * 0.72 : shade;
                pixels[y * width + x] = 0xFF000000 | (int) ((rgb >> 16 & 255) * s) << 16
                        | (int) ((rgb >> 8 & 255) * s) << 8 | (int) ((rgb & 255) * s);
            }
        }
    }
}
