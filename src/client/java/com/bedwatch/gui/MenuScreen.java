package com.bedwatch.gui;

import com.bedwatch.config.BedWatchConfig;
import com.bedwatch.config.ConfigScreens;
import com.bedwatch.detect.Detector;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Dashboard: click a card to switch a feature on or off. Add new cards in init(). */
public class MenuScreen extends Screen {
    private static final int W = 422, H = 246;

    private record Card(int x, int y, int w, int h, String name, BooleanSupplier state, Runnable action) {}

    private final Screen parent;
    private final List<Card> cards = new ArrayList<>();

    public MenuScreen(Screen parent) {
        super(Component.literal("BedWatch"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        cards.clear();
        BedWatchConfig c = BedWatchConfig.get();
        int left = width / 2 - W / 2 + 10, top = height / 2 - H / 2;

        cards.add(new Card(left + W - 84, top + 8, 64, 18, "POWER", () -> c.enabled, () -> {
            c.enabled = !c.enabled;
            Detector.reset();
        }));
        String[] names = {"Radar", "Pointer", "Enemy view", "Enemy list", "Arrow alerts",
                "Arrow markers", "Arrow cam", "Proximity", "Beeper", "Auto bed", "Edge flash", "Leather only",
                "Resources", "Bed outline", "Block warning",
                "Bed checker", "Tab panel", "Near-bed glow", "Shop reminder", "Lobby mode"};
        BooleanSupplier[] states = {() -> c.radar, () -> c.pointer, () -> c.camera, () -> c.enemyList,
                () -> c.arrowFeed, () -> c.arrowMarkers, () -> c.arrowCam, () -> c.proximityHud,
                () -> c.proximityBeep, () -> c.autoBed, () -> c.edgeFlash, () -> c.onlyLeatherArmor,
                () -> c.resourcePanel, () -> c.bedHighlight, () -> c.lowBlockWarning,
                () -> c.bedChecker, () -> c.tabPanel, () -> c.nearBedOutline, () -> c.shopReminder, () -> c.lobbyMode};
        Runnable[] actions = {() -> c.radar = !c.radar, () -> c.pointer = !c.pointer, () -> c.camera = !c.camera,
                () -> c.enemyList = !c.enemyList, () -> c.arrowFeed = !c.arrowFeed,
                () -> c.arrowMarkers = !c.arrowMarkers, () -> c.arrowCam = !c.arrowCam,
                () -> c.proximityHud = !c.proximityHud, () -> c.proximityBeep = !c.proximityBeep,
                () -> c.autoBed = !c.autoBed, () -> c.edgeFlash = !c.edgeFlash,
                () -> c.onlyLeatherArmor = !c.onlyLeatherArmor,
                () -> c.resourcePanel = !c.resourcePanel, () -> c.bedHighlight = !c.bedHighlight,
                () -> c.lowBlockWarning = !c.lowBlockWarning,
                () -> c.bedChecker = !c.bedChecker, () -> c.tabPanel = !c.tabPanel,
                () -> c.nearBedOutline = !c.nearBedOutline, () -> c.shopReminder = !c.shopReminder,
                () -> c.lobbyMode = !c.lobbyMode};
        for (int i = 0; i < names.length; i++) {
            cards.add(new Card(left + (i % 4) * 102, top + 36 + (i / 4) * 30, 96, 26, names[i], states[i], actions[i]));
        }

        int y = top + 190;
        int half = 198;
        cards.add(new Card(left, y, half, 22, "All settings and colors", null,
                () -> minecraft.setScreen(ConfigScreens.create(this))));
        cards.add(new Card(left + 204, y, half, 22, "Move and resize HUD", null,
                () -> minecraft.setScreen(new HudEditScreen(this))));
        cards.add(new Card(left, y + 27, half, 22, "Test alerts", null, () -> {
            Detector.test();
            minecraft.setScreen(null);
        }));
        cards.add(new Card(left + 204, y + 27, half, 22, "Done", null, this::onClose));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        float fit = fit();
        mouseX = (int) unscale(mouseX, width, fit);
        mouseY = (int) unscale(mouseY, height, fit);
        g.pose().pushMatrix();
        g.pose().translate(width / 2f, height / 2f);
        g.pose().scale(fit, fit);
        g.pose().translate(-width / 2f, -height / 2f);
        int x = width / 2 - W / 2, y = height / 2 - H / 2;
        g.fill(x, y, x + W, y + H, 0xF00D1020);
        g.fill(x, y, x + W, y + 2, 0xFFFF4560);
        g.drawString(font, "BEDWATCH", x + 10, y + 9, 0xFFFFFFFF, true);
        g.drawString(font, Detector.bed() == null ? "No bed set" : "Bed: " + Detector.bed().toShortString(),
                x + 10, y + 21, 0xFF8D97AD, false);

        for (Card card : cards) {
            boolean hover = inside(card, mouseX, mouseY);
            g.fill(card.x, card.y, card.x + card.w, card.y + card.h, hover ? 0xFF2A3352 : 0xFF1A2036);
            if (card.state == null) {
                g.drawCenteredString(font, card.name, card.x + card.w / 2, card.y + (card.h - 8) / 2, 0xFFE8ECF5);
                continue;
            }
            boolean on = card.state.getAsBoolean();
            int accent = on ? 0xFF35E080 : 0xFF5A6075;
            g.fill(card.x, card.y, card.x + 3, card.y + card.h, accent);
            boolean small = card.h < 24;
            g.drawString(font, card.name, card.x + 8, card.y + (small ? 5 : 4), 0xFFE8ECF5, false);
            if (small) g.drawString(font, on ? "ON" : "OFF", card.x + card.w - 20, card.y + 5, accent, false);
            else g.drawString(font, on ? "ON" : "OFF", card.x + 8, card.y + 15, accent, false);
        }
        g.pose().popMatrix();
    }

    private float fit() {
        return Math.min(1f, Math.min(width / (W + 8f), height / (H + 8f)));
    }

    private static double unscale(double v, int size, float fit) {
        return (v - size / 2.0) / fit + size / 2.0;
    }

    private static boolean inside(Card c, double mx, double my) {
        return mx >= c.x && mx < c.x + c.w && my >= c.y && my < c.y + c.h;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (Card card : cards) {
            if (!inside(card, unscale(event.x(), width, fit()), unscale(event.y(), height, fit()))) continue;
            card.action.run();
            if (card.state != null) BedWatchConfig.save();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
