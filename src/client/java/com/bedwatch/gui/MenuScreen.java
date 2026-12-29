package com.bedwatch.gui;

import com.bedwatch.config.BedWatchConfig;
import com.bedwatch.config.ConfigScreens;
import com.bedwatch.detect.Detector;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class MenuScreen extends Screen {
    private final Screen parent;

    public MenuScreen(Screen parent) {
        super(Component.literal("BedWatch"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = width / 2 - 100, y = height / 2 - 60;
        addRenderableWidget(Button.builder(label(), b -> {
            BedWatchConfig cfg = BedWatchConfig.get();
            cfg.enabled = !cfg.enabled;
            BedWatchConfig.save();
            Detector.reset();
            b.setMessage(label());
        }).bounds(x, y, 200, 20).build());
        button(x, y + 24, "Settings, colors, sounds", () -> minecraft.setScreen(ConfigScreens.create(this)));
        button(x, y + 48, "Move and resize HUD", () -> minecraft.setScreen(new HudEditScreen(this)));
        button(x, y + 72, "Test alerts (join a world first)", () -> {
            Detector.test();
            minecraft.setScreen(null);
        });
        button(x, y + 96, "Done", this::onClose);
    }

    private static Component label() {
        return Component.literal("BedWatch: " + (BedWatchConfig.get().enabled ? "ON" : "OFF"));
    }

    private void button(int x, int y, String text, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, 200, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(font, title, width / 2, height / 2 - 80, 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
