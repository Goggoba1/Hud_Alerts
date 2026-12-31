package com.bedwatch.gui;

import com.bedwatch.config.BedWatchConfig;
import com.bedwatch.detect.Detector;
import com.bedwatch.hud.HudRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Drag to move, scroll to resize. */
public class HudEditScreen extends Screen {
    private record Element(BedWatchConfig.HudSpot spot, int w, int h, String name) {}

    private final Screen parent;
    private Element dragging;
    private double grabX, grabY;

    public HudEditScreen(Screen parent) {
        super(Component.literal("Move HUD"));
        this.parent = parent;
    }

    private Element[] elements() {
        BedWatchConfig c = BedWatchConfig.get();
        return new Element[]{
                new Element(c.radarSpot, HudRenderer.RADAR_W, HudRenderer.RADAR_H, "Radar"),
                new Element(c.meterSpot, HudRenderer.METER_W, HudRenderer.METER_H, "Proximity"),
                new Element(c.bannerSpot, HudRenderer.BANNER_W, HudRenderer.BANNER_H, "Warnings"),
                new Element(c.cameraSpot, HudRenderer.CAM_W, HudRenderer.CAM_H, "360 view"),
                new Element(c.listSpot, HudRenderer.LIST_W, HudRenderer.LIST_H, "Enemy list"),
                new Element(c.pointerSpot, HudRenderer.POINTER_W, HudRenderer.POINTER_H, "Pointer"),
                new Element(c.arrowFeedSpot, HudRenderer.FEED_W, HudRenderer.FEED_H, "Arrows"),
                new Element(c.arrowCamSpot, HudRenderer.CHASE_W, HudRenderer.CHASE_H, "Arrow cam")};
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Reset positions"), b -> {
            BedWatchConfig c = BedWatchConfig.get();
            BedWatchConfig d = new BedWatchConfig();
            copy(d.radarSpot, c.radarSpot);
            copy(d.meterSpot, c.meterSpot);
            copy(d.bannerSpot, c.bannerSpot);
            copy(d.cameraSpot, c.cameraSpot);
            copy(d.listSpot, c.listSpot);
            copy(d.pointerSpot, c.pointerSpot);
            copy(d.arrowFeedSpot, c.arrowFeedSpot);
            copy(d.arrowCamSpot, c.arrowCamSpot);
        }).bounds(width / 2 - 105, height - 28, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds(width / 2 + 5, height - 28, 100, 20).build());
    }

    private static void copy(BedWatchConfig.HudSpot from, BedWatchConfig.HudSpot to) {
        to.x = from.x;
        to.y = from.y;
        to.scale = from.scale;
    }

    /** {left, top, width, height} on screen. */
    private int[] box(Element e) {
        float s = e.spot.scale / 100f;
        int w = Math.round(e.w * s), h = Math.round(e.h * s);
        return new int[]{Math.round(e.spot.x * Math.max(0, width - e.w * s)),
                Math.round(e.spot.y * Math.max(0, height - e.h * s)), w, h};
    }

    private Element at(double mx, double my) {
        for (Element e : elements()) {
            int[] b = box(e);
            if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) return e;
        }
        return null;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        BedWatchConfig c = BedWatchConfig.get();
        HudRenderer.radar(g, c, true, 1);
        HudRenderer.meter(g, c, new Detector.Proximity(8, 20, 1, "BEHIND", true));
        HudRenderer.bannerPreview(g, c);
        HudRenderer.camera(g, c, true, 1);
        HudRenderer.enemyList(g, c, true);
        HudRenderer.pointer(g, c, true, 1);
        HudRenderer.arrowFeed(g, c, true);
        HudRenderer.chaseCam(g, c, true, 1);
        for (Element e : elements()) {
            int[] b = box(e);
            g.fill(b[0], b[1], b[0] + b[2], b[1] + 1, 0x80FFFFFF);
            g.fill(b[0], b[1] + b[3] - 1, b[0] + b[2], b[1] + b[3], 0x80FFFFFF);
            g.drawString(font, e.name + " " + e.spot.scale + "%", b[0] + 1, b[1] + b[3] + 1, 0xFFAAAAAA, true);
        }
        g.drawCenteredString(font, "Drag to move, scroll over an item to resize", width / 2, height - 42, 0xFFFFFFFF);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        dragging = at(event.x(), event.y());
        if (dragging == null) return false;
        int[] b = box(dragging);
        grabX = event.x() - b[0];
        grabY = event.y() - b[1];
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging == null) return super.mouseDragged(event, dx, dy);
        float s = dragging.spot.scale / 100f;
        float freeW = Math.max(1, width - dragging.w * s), freeH = Math.max(1, height - dragging.h * s);
        dragging.spot.x = Mth.clamp((float) (event.x() - grabX) / freeW, 0, 1);
        dragging.spot.y = Mth.clamp((float) (event.y() - grabY) / freeH, 0, 1);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = null;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        Element e = at(mouseX, mouseY);
        if (e == null) return false;
        e.spot.scale = Mth.clamp(e.spot.scale + (scrollY > 0 ? 10 : -10), 50, 250);
        return true;
    }

    @Override
    public void onClose() {
        BedWatchConfig.save();
        minecraft.setScreen(parent);
    }
}
