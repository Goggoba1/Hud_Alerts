package com.bedwatch.hud;

import com.bedwatch.BedWatchClient;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** Smooth shapes are painted into textures once, then drawn with a single call each frame. */
public final class Gfx {
    private Gfx() {}

    private interface Coverage { int argb(double x, double y); } // x, y in -1..1

    private static Identifier disc, ring, arrow;

    public static DynamicTexture texture(Identifier id, int w, int h) {
        DynamicTexture texture = new DynamicTexture(id::toString, w, h, true);
        Minecraft.getInstance().getTextureManager().register(id, texture);
        return texture;
    }

    public static void draw(GuiGraphics g, Identifier id, int x, int y, int w, int h, int texW, int texH, int color) {
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, w, h, texW, texH, texW, texH, color);
    }

    private static Identifier paint(String name, int size, Coverage shape) {
        Identifier id = BedWatchClient.id("generated/" + name);
        DynamicTexture texture = texture(id, size, size);
        NativeImage image = texture.getPixels();
        for (int px = 0; px < size; px++) {
            for (int py = 0; py < size; py++) {
                int alpha = 0, grey = 0, hits = 0;
                for (int i = 0; i < 9; i++) { // 3x3 supersampling
                    int c = shape.argb((px + (i % 3 + 0.5) / 3) / size * 2 - 1, (py + (i / 3 + 0.5) / 3) / size * 2 - 1);
                    if ((c >>> 24) == 0) continue;
                    alpha += c >>> 24;
                    grey += c & 255;
                    hits++;
                }
                int v = hits == 0 ? 0 : grey / hits;
                image.setPixel(px, py, (alpha / 9) << 24 | v << 16 | v << 8 | v);
            }
        }
        texture.upload();
        return id;
    }

    public static void disc(GuiGraphics g, double cx, double cy, double r, int color) {
        if (disc == null) disc = paint("disc", 256, (x, y) -> x * x + y * y <= 1 ? 0xFFFFFFFF : 0);
        round(g, disc, cx, cy, r, color);
    }

    public static void ring(GuiGraphics g, double cx, double cy, double r, int color) {
        if (ring == null) {
            ring = paint("ring", 256, (x, y) -> {
                double d = Math.hypot(x, y);
                return d <= 1 && d >= 0.972 ? 0xFFFFFFFF : 0;
            });
        }
        round(g, ring, cx, cy, r, color);
    }

    private static void round(GuiGraphics g, Identifier id, double cx, double cy, double r, int color) {
        g.pose().pushMatrix();
        g.pose().translate((float) (cx - r), (float) (cy - r));
        g.pose().scale((float) (r * 2 / 256), (float) (r * 2 / 256));
        draw(g, id, 0, 0, 256, 256, 256, 256, color);
        g.pose().popMatrix();
    }

    /** An arrowhead centered on (x, y). angle 0 points up, clockwise in radians. */
    public static void arrow(GuiGraphics g, double x, double y, double angle, double size, int color) {
        if (arrow == null) {
            arrow = paint("arrow", 96, (px, py) -> {
                boolean outer = inArrow(px, py, 1);
                return !outer ? 0 : inArrow(px, py + 0.02, 0.76) ? 0xFFFFFFFF : 0xE0101010;
            });
        }
        g.pose().pushMatrix();
        g.pose().translate((float) x, (float) y);
        g.pose().rotate((float) angle);
        g.pose().scale((float) (size / 96), (float) (size / 96));
        draw(g, arrow, -48, -48, 96, 96, 96, 96, color);
        g.pose().popMatrix();
    }

    /** Tip at the top, two swept wings and a notch at the bottom. size in arrow() is its full width. */
    private static boolean inArrow(double x, double y, double scale) {
        double px = Math.abs(x) / scale, py = y / scale;
        return py >= -0.95 + px * 2 && py <= 0.35 + px * 0.6;
    }
}
