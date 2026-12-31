package com.bedwatch;

import com.bedwatch.config.BedWatchConfig;
import com.bedwatch.detect.Detector;
import com.bedwatch.gui.MenuScreen;
import com.bedwatch.hud.HudRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

public class BedWatchClient implements ClientModInitializer {
    public static final String MOD_ID = "bedwatch";

    private static KeyMapping setBed, clearBed, toggle, menu, teammate, snooze;

    @Override
    public void onInitializeClient() {
        BedWatchConfig.load();

        KeyMapping.Category category = KeyMapping.Category.register(id("main"));
        setBed = key("set_bed", GLFW.GLFW_KEY_B, category);
        toggle = key("toggle", GLFW.GLFW_KEY_K, category);
        teammate = key("teammate", GLFW.GLFW_KEY_J, category);
        menu = key("menu", GLFW.GLFW_KEY_UNKNOWN, category);
        clearBed = key("clear_bed", GLFW.GLFW_KEY_UNKNOWN, category);

        snooze = key("snooze", GLFW.GLFW_KEY_N, category);

        ClientTickEvents.END_CLIENT_TICK.register(BedWatchClient::tick);
        HudElementRegistry.addLast(id("hud"), (graphics, delta) -> HudRenderer.render(graphics, delta.getGameTimeDeltaPartialTick(false)));
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    private static KeyMapping key(String name, int code, KeyMapping.Category category) {
        return KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.bedwatch." + name, InputConstants.Type.KEYSYM, code, category));
    }

    private static void tick(Minecraft mc) {
        BedWatchConfig cfg = BedWatchConfig.get();

        while (menu.consumeClick()) mc.setScreen(new MenuScreen(null));

        while (toggle.consumeClick()) {
            cfg.enabled = !cfg.enabled;
            BedWatchConfig.save();
            Detector.reset();
            say(mc, "BedWatch " + (cfg.enabled ? "ON" : "OFF"));
        }
        while (setBed.consumeClick()) {
            if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                boolean found = Detector.setBed(mc.level, hit.getBlockPos());
                say(mc, found ? "Bed set" : "Spot set, but no bed block found there");
            } else {
                say(mc, "Look at your bed block (close enough to click it), then press the key");
            }
        }
        while (clearBed.consumeClick()) {
            Detector.clearBed();
            say(mc, "Bed cleared");
        }
        while (teammate.consumeClick()) {
            if (mc.crosshairPickEntity instanceof Player p) {
                String name = p.getScoreboardName();
                boolean removed = cfg.teammates.removeIf(n -> n.equalsIgnoreCase(name));
                if (!removed) cfg.teammates.add(name);
                BedWatchConfig.save();
                say(mc, name + (removed ? " is no longer a teammate" : " marked as teammate"));
            } else {
                say(mc, "Look at a player within reach first");
            }
        }

        while (snooze.consumeClick()) {
            boolean on = Detector.toggleSnooze(cfg.snoozeSeconds);
            say(mc, on ? "Warnings muted for " + cfg.snoozeSeconds + "s" : "Warnings back on");
        }

        Detector.tick(mc);
    }

    private static void say(Minecraft mc, String text) {
        if (mc.player != null) mc.player.displayClientMessage(Component.literal(text), true);
    }
}
