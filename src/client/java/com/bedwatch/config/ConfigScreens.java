package com.bedwatch.config;

import com.bedwatch.detect.AlertType;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.function.Consumer;

public final class ConfigScreens {
    private ConfigScreens() {}

    private static ConfigEntryBuilder eb;
    private static ConfigCategory page;

    public static Screen create(Screen parent) {
        BedWatchConfig c = BedWatchConfig.get();
        BedWatchConfig d = new BedWatchConfig(); // defaults for the reset buttons

        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.literal("BedWatch settings"))
                .setSavingRunnable(BedWatchConfig::save);
        eb = builder.entryBuilder();

        page = builder.getOrCreateCategory(Component.literal("Detection"));
        toggle("Mod enabled", c.enabled, d.enabled, v -> c.enabled = v);
        toggle("Only players wearing dyed leather armor", c.onlyLeatherArmor, d.onlyLeatherArmor, v -> c.onlyLeatherArmor = v);
        slider("Holding fireball/TNT radius", c.holdingRadius, d.holdingRadius, 5, 48, v -> c.holdingRadius = v);
        slider("Snooze key length (seconds)", c.snoozeSeconds, d.snoozeSeconds, 5, 120, v -> c.snoozeSeconds = v);
        toggle("Auto-set bed when you spawn in full dyed armor", c.autoBed, d.autoBed, v -> c.autoBed = v);
        toggle("Highlight your bed", c.bedHighlight, d.bedHighlight, v -> c.bedHighlight = v);
        slider("Highlight length (seconds)", c.bedHighlightSeconds, d.bedHighlightSeconds, 3, 30, v -> c.bedHighlightSeconds = v);
        toggle("Forget bed when the world changes", c.clearBedOnWorldChange, d.clearBedOnWorldChange, v -> c.clearBedOnWorldChange = v);
        slider("Bed warning radius (blocks)", c.bedRadius, d.bedRadius, 5, 60, v -> c.bedRadius = v);
        slider("Near-me radius", c.playerRadius, d.playerRadius, 3, 40, v -> c.playerRadius = v);
        slider("Sneaking radius", c.sneakRadius, d.sneakRadius, 3, 40, v -> c.sneakRadius = v);
        slider("Bow warning radius", c.bowRadius, d.bowRadius, 5, 64, v -> c.bowRadius = v);
        slider("Arrow / fireball radius", c.projectileRadius, d.projectileRadius, 10, 64, v -> c.projectileRadius = v);
        slider("Ignore players this far above/below", c.maxHeightDifference, d.maxHeightDifference, 3, 64, v -> c.maxHeightDifference = v);
        toggle("Only things I can directly see", c.requireLineOfSight, d.requireLineOfSight, v -> c.requireLineOfSight = v);
        toggle("Ignore invisible players", c.ignoreInvisible, d.ignoreInvisible, v -> c.ignoreInvisible = v);
        toggle("Ignore NPCs", c.ignoreNpcs, d.ignoreNpcs, v -> c.ignoreNpcs = v);
        toggle("Bow warning only when aimed at me/bed", c.bowOnlyWhenAimed, d.bowOnlyWhenAimed, v -> c.bowOnlyWhenAimed = v);

        page = builder.getOrCreateCategory(Component.literal("Team"));
        toggle("Match the flag color next to names", c.useFlagColor, d.useFlagColor, v -> c.useFlagColor = v);
        toggle("Lobby mode (holding a bed and white wool)", c.lobbyMode, d.lobbyMode, v -> c.lobbyMode = v);
        toggle("Team panel while holding Tab", c.tabPanel, d.tabPanel, v -> c.tabPanel = v);
        toggle("Match dyed armor color", c.useArmorColor, d.useArmorColor, v -> c.useArmorColor = v);
        toggle("Use scoreboard team", c.useScoreboardTeam, d.useScoreboardTeam, v -> c.useScoreboardTeam = v);
        toggle("Match name color", c.useNameColor, d.useNameColor, v -> c.useNameColor = v);
        page.addEntry(eb.startStrList(text("Always treat as teammates"), c.teammates)
                .setDefaultValue(new ArrayList<>())
                .setSaveConsumer(v -> c.teammates = new ArrayList<>(v))
                .build());

        page = builder.getOrCreateCategory(Component.literal("Proximity"));
        toggle("Show proximity meter", c.proximityHud, d.proximityHud, v -> c.proximityHud = v);
        toggle("Parking-sensor beep", c.proximityBeep, d.proximityBeep, v -> c.proximityBeep = v);
        page.addEntry(eb.startEnumSelector(text("Measure distance to"), BedWatchConfig.BeepTarget.class, c.beepTarget)
                .setDefaultValue(d.beepTarget).setSaveConsumer(v -> c.beepTarget = v).build());
        slider("Beep volume %", c.beepVolume, d.beepVolume, 0, 100, v -> c.beepVolume = v);
        slider("Ticks between beeps when far", c.beepSlowTicks, d.beepSlowTicks, 8, 60, v -> c.beepSlowTicks = v);
        slider("Ticks between beeps when close", c.beepFastTicks, d.beepFastTicks, 2, 20, v -> c.beepFastTicks = v);

        page = builder.getOrCreateCategory(Component.literal("Radar"));
        toggle("Show radar", c.radar, d.radar, v -> c.radar = v);
        page.addEntry(eb.startEnumSelector(text("Rotation"), BedWatchConfig.RadarMode.class, c.radarMode)
                .setDefaultValue(d.radarMode).setSaveConsumer(v -> c.radarMode = v).build());
        slider("Radar range (blocks)", c.radarRange, d.radarRange, 10, 64, v -> c.radarRange = v);
        toggle("Half circle showing blocks under players", c.radarBlockArcs, d.radarBlockArcs, v -> c.radarBlockArcs = v);
        toggle("Show teammates", c.radarShowTeammates, d.radarShowTeammates, v -> c.radarShowTeammates = v);
        color("Background", c.radarBackground, d.radarBackground, v -> c.radarBackground = v);
        color("Outer ring", c.radarRing, d.radarRing, v -> c.radarRing = v);
        color("Warning ring", c.radarWarnRing, d.radarWarnRing, v -> c.radarWarnRing = v);
        color("Bed", c.bedColor, d.bedColor, v -> c.bedColor = v);
        color("Me", c.meColor, d.meColor, v -> c.meColor = v);
        color("Teammates", c.teamColor, d.teamColor, v -> c.teamColor = v);
        color("Enemies", c.enemyColor, d.enemyColor, v -> c.enemyColor = v);

        page = builder.getOrCreateCategory(Component.literal("Camera and list"));
        toggle("360 view of closest enemy", c.camera, d.camera, v -> c.camera = v);
        slider("Camera range (blocks)", c.cameraRange, d.cameraRange, 5, 64, v -> c.cameraRange = v);
        slider("Seconds per full turn", c.cameraSecondsPerTurn, d.cameraSecondsPerTurn, 3, 30, v -> c.cameraSecondsPerTurn = v);
        page.addEntry(eb.startEnumSelector(text("Enemy view rotation"), BedWatchConfig.CameraMode.class, c.cameraMode)
                .setDefaultValue(d.cameraMode).setSaveConsumer(v -> c.cameraMode = v).build());
        toggle("Pointer to closest enemy", c.pointer, d.pointer, v -> c.pointer = v);
        color("Pointer color", c.pointerColor, d.pointerColor, v -> c.pointerColor = v);
        toggle("Arrow notifications", c.arrowFeed, d.arrowFeed, v -> c.arrowFeed = v);
        toggle("Markers pointing at arrows", c.arrowMarkers, d.arrowMarkers, v -> c.arrowMarkers = v);
        toggle("Arrow chase camera", c.arrowCam, d.arrowCam, v -> c.arrowCam = v);
        toggle("Chase camera for my own shots", c.arrowCamMyShots, d.arrowCamMyShots, v -> c.arrowCamMyShots = v);
        toggle("Resource and block counter", c.resourcePanel, d.resourcePanel, v -> c.resourcePanel = v);
        toggle("Low block warning", c.lowBlockWarning, d.lowBlockWarning, v -> c.lowBlockWarning = v);
        slider("Warn below this many blocks", c.lowBlockCount, d.lowBlockCount, 4, 64, v -> c.lowBlockCount = v);
        toggle("Bed defense checker", c.bedChecker, d.bedChecker, v -> c.bedChecker = v);
        toggle("Outline visible enemies near your bed", c.nearBedOutline, d.nearBedOutline, v -> c.nearBedOutline = v);
        color("Near-bed outline color", c.nearBedColor, d.nearBedColor, v -> c.nearBedColor = v);
        slider("Low block warning delay (seconds)", c.lowBlockDelaySeconds, d.lowBlockDelaySeconds, 0, 15, v -> c.lowBlockDelaySeconds = v);
        toggle("Shop reminder", c.shopReminder, d.shopReminder, v -> c.shopReminder = v);
        page.addEntry(eb.startEnumSelector(text("Remind me about"), BedWatchConfig.ShopItem.class, c.shopItem)
                .setDefaultValue(d.shopItem).setSaveConsumer(v -> c.shopItem = v).build());
        slider("Amount", c.shopAmount, d.shopAmount, 1, 128, v -> c.shopAmount = v);
        toggle("Enemy list", c.enemyList, d.enemyList, v -> c.enemyList = v);
        slider("Enemies listed", c.enemyListSize, d.enemyListSize, 1, 6, v -> c.enemyListSize = v);

        page = builder.getOrCreateCategory(Component.literal("Effects"));
        toggle("Screen edge flash", c.edgeFlash, d.edgeFlash, v -> c.edgeFlash = v);
        slider("Flash strength %", c.flashStrength, d.flashStrength, 5, 100, v -> c.flashStrength = v);
        slider("Flash thickness", c.flashThickness, d.flashThickness, 3, 40, v -> c.flashThickness = v);
        toggle("Pulsing warning text", c.pulseBanner, d.pulseBanner, v -> c.pulseBanner = v);
        toggle("Shake new warnings", c.shakeBanner, d.shakeBanner, v -> c.shakeBanner = v);
        slider("Warning stays (seconds)", c.bannerSeconds, d.bannerSeconds, 1, 10, v -> c.bannerSeconds = v);

        for (AlertType type : AlertType.values()) {
            BedWatchConfig.AlertSettings a = c.alert(type);
            BedWatchConfig.AlertSettings def = BedWatchConfig.AlertSettings.defaults(type);
            page = builder.getOrCreateCategory(Component.literal(type.label));
            toggle("Enabled", a.enabled, def.enabled, v -> a.enabled = v);
            toggle("Warning text", a.banner, def.banner, v -> a.banner = v);
            toggle("Edge flash", a.flash, def.flash, v -> a.flash = v);
            toggle("Sound", a.sound, def.sound, v -> a.sound = v);
            slider("Volume %", a.volume, def.volume, 0, 100, v -> a.volume = v);
            page.addEntry(eb.startStrField(text("Sound id"), a.soundId)
                    .setDefaultValue(def.soundId).setSaveConsumer(v -> a.soundId = v).build());
            color("Color", a.color, def.color, v -> a.color = v);
        }
        return builder.build();
    }

    private static Component text(String s) {
        return Component.literal(s);
    }

    private static void toggle(String name, boolean value, boolean def, Consumer<Boolean> save) {
        page.addEntry(eb.startBooleanToggle(text(name), value).setDefaultValue(def).setSaveConsumer(save).build());
    }

    private static void slider(String name, int value, int def, int min, int max, Consumer<Integer> save) {
        page.addEntry(eb.startIntSlider(text(name), value, min, max).setDefaultValue(def).setSaveConsumer(save).build());
    }

    private static void color(String name, int value, int def, Consumer<Integer> save) {
        page.addEntry(eb.startAlphaColorField(text(name), value).setDefaultValue(def).setSaveConsumer(save).build());
    }
}
