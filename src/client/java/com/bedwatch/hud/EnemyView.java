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

    static final int W = 100, H = 110;          // size on the HUD
    static final double FEET_X = 50, FEET_Y = 80, PER_BLOCK = 24, ELEVATION = 0.42;
    private static final int RES = 2;           // texture pixels per HUD pixel
    private static final int[] BAYER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};

    private static final Identifier ID = BedWatchClient.id("generated/enemy_view");
    private static final int[] pixels = new int[W * RES * H * RES];
    private static DynamicTexture texture;
    private static long lastKey, lastPaint;

    private record Cube(int x, int y, int z, double depth) {}

    static void draw(GuiGraphics g, int[][][] blocks, BlockOrigin origin, Vec3 feet, float yaw) {
        if (texture == null) texture = Gfx.texture(ID, W * RES, H * RES);
        long key = Arrays.deepHashCode(blocks) * 31L + Math.round(yaw / 3f) * 1009L
                + Math.round(feet.x * 8) * 7919L + Math.round(feet.y * 8) * 104729L + Math.round(feet.z * 8) * 1299709L;
        long now = System.currentTimeMillis();
        if (key != lastKey && now - lastPaint >= 33) {
            lastKey = key;
            lastPaint = now;
            paint(blocks, origin, feet, yaw);
        }
        Gfx.draw(g, ID, 0, 0, W, H, W * RES, H * RES, -1);
    }

    /** World position of blocks[0][0][0]. */
    record BlockOrigin(int x, int y, int z) {}

    private static void paint(int[][][] blocks, BlockOrigin o, Vec3 feet, float yaw) {
        Arrays.fill(pixels, 0);
        double sin = Math.sin(Math.toRadians(yaw)), cos = Math.cos(Math.toRadians(yaw));
        double up = Math.cos(ELEVATION), lean = Math.sin(ELEVATION);
        List<Cube> cubes = new ArrayList<>();
        for (int x = 0; x < blocks.length; x++) {
            for (int y = 0; y < blocks[0].length; y++) {
                for (int z = 0; z < blocks[0][0].length; z++) {
                    if (blocks[x][y][z] == 0) continue;
                    double rx = o.x + x + 0.5 - feet.x, ry = o.y + y + 0.5 - feet.y, rz = o.z + z + 0.5 - feet.z;
                    double forward = -rx * sin + rz * cos;
                    if (ry > 0 && forward < 0.3) continue; // never hide the player behind a wall
                    cubes.add(new Cube(x, y, z, forward * up - ry * lean));
                }
            }
        }
        cubes.sort(Comparator.comparingDouble((Cube c) -> -c.depth()));

        for (Cube c : cubes) {
            double x = o.x + c.x - feet.x, y = o.y + c.y - feet.y, z = o.z + c.z - feet.z;
            int color = blocks[c.x][c.y][c.z];
            double distance = Math.hypot(x + 0.5, z + 0.5);
            double fade = Mth.clamp(1 - (distance - 1.2) / 2.0, 0, 1) * Mth.clamp(1 + (y + 1.2) / 2.5, 0, 1);
            if (fade <= 0) continue;
            Projector p = new Projector(sin, cos, up, lean);
            if (!solid(blocks, c.x, c.y + 1, c.z)) {
                face(p, new double[][]{{x, y + 1, z}, {x + 1, y + 1, z}, {x + 1, y + 1, z + 1}, {x, y + 1, z + 1}},
                        color, 1.0, fade);
            }
            // a side is visible when its normal points back towards the viewer
            if (sin > 0 && !solid(blocks, c.x + 1, c.y, c.z)) {
                face(p, new double[][]{{x + 1, y, z}, {x + 1, y, z + 1}, {x + 1, y + 1, z + 1}, {x + 1, y + 1, z}},
                        color, 0.7, fade);
            }
            if (sin < 0 && !solid(blocks, c.x - 1, c.y, c.z)) {
                face(p, new double[][]{{x, y, z}, {x, y, z + 1}, {x, y + 1, z + 1}, {x, y + 1, z}}, color, 0.7, fade);
            }
            if (cos < 0 && !solid(blocks, c.x, c.y, c.z + 1)) {
                face(p, new double[][]{{x, y, z + 1}, {x + 1, y, z + 1}, {x + 1, y + 1, z + 1}, {x, y + 1, z + 1}},
                        color, 0.55, fade);
            }
            if (cos > 0 && !solid(blocks, c.x, c.y, c.z - 1)) {
                face(p, new double[][]{{x, y, z}, {x + 1, y, z}, {x + 1, y + 1, z}, {x, y + 1, z}}, color, 0.55, fade);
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
            return new double[]{(FEET_X + right * PER_BLOCK) * RES,
                    (FEET_Y - (v[1] * up + forward * lean) * PER_BLOCK) * RES};
        }
    }

    /** Fills one convex face, with a darker rim so blocks stay readable. */
    private static void face(Projector projector, double[][] corners, int rgb, double shade, double fade) {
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
                double s = Math.min(Math.abs(low), Math.abs(high)) < 1.2 ? shade * 0.72 : shade;
                pixels[y * width + x] = 0xFF000000 | (int) ((rgb >> 16 & 255) * s) << 16
                        | (int) ((rgb >> 8 & 255) * s) << 8 | (int) ((rgb & 255) * s);
            }
        }
    }
}
