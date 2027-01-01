package com.bedwatch.config;

import com.bedwatch.detect.AlertType;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Saved to config/bedwatch.json. Add a field here, then add its entry in ConfigScreens. */
public class BedWatchConfig {
    public enum BeepTarget { BED, ME, WHICHEVER_IS_CLOSER }
    public enum RadarMode { FOLLOW_MY_VIEW, NORTH_UP }
    public enum CameraMode { AS_I_SEE_THEM, SPIN }
    public enum ShopItem { IRON, GOLD, DIAMOND, EMERALD }

    // General
    public boolean enabled = true;
    public boolean clearBedOnWorldChange = true;

    // Detection (blocks)
    public int bedRadius = 20;
    public int playerRadius = 10;
    public int sneakRadius = 14;
    public int bowRadius = 40;
    public int projectileRadius = 48;
    public int maxHeightDifference = 20;
    public boolean requireLineOfSight = false;
    public boolean ignoreInvisible = true;
    public boolean ignoreNpcs = true;
    public boolean bowOnlyWhenAimed = false;

    public boolean onlyLeatherArmor = true;
    public int holdingRadius = 24;

    // Teams
    public boolean useFlagColor = true;
    public boolean useArmorColor = true;
    public boolean useScoreboardTeam = true;
    public boolean useNameColor = true;
    public List<String> teammates = new ArrayList<>();

    // Proximity beeper (reverse-parking sensor)
    public boolean proximityHud = true;
    public boolean proximityBeep = true;
    public BeepTarget beepTarget = BeepTarget.BED;
    public int beepVolume = 25;
    public int beepSlowTicks = 20;
    public int beepFastTicks = 4;

    // Radar
    public boolean radar = true;
    public RadarMode radarMode = RadarMode.FOLLOW_MY_VIEW;
    public int radarRange = 30;
    public boolean radarShowTeammates = true;
    public int radarBackground = 0x90101018;
    public int radarRing = 0xFFAAAAAA;
    public int radarWarnRing = 0xFFFF5050;
    public int bedColor = 0xFFFFFFFF;
    public int meColor = 0xFF40FF70;
    public int teamColor = 0xFF4080FF;
    public int enemyColor = 0xFFFF3030;

    public boolean radarBlockArcs = true;


    // Resource counter and block warning
    public boolean resourcePanel = true;
    public boolean lowBlockWarning = true;
    public int lowBlockCount = 10;
    public int lowBlockDelaySeconds = 5;
    public boolean lobbyMode = true;
    public boolean bedChecker = true;
    public boolean tabPanel = true;
    public boolean nearBedOutline = true;
    public int nearBedColor = 0xFFFF3030;
    public boolean shopReminder = false;
    public ShopItem shopItem = ShopItem.IRON;
    public int shopAmount = 40;
    public HudSpot defenseSpot = new HudSpot(0.30f, 0.995f, 100);
    public HudSpot resourceSpot = new HudSpot(0.5f, 0.82f, 100);
    public int layoutVersion = 0;

    // Bed finding
    public boolean autoBed = true;
    public boolean bedHighlight = true;
    public int bedHighlightSeconds = 8;

    // Pointer to the closest enemy, arrow tracking and arrow camera
    public boolean pointer = true;
    public int pointerColor = 0xFFFF4545;
    public boolean arrowFeed = true;
    public boolean arrowMarkers = true;
    public boolean arrowCam = true;
    public boolean arrowCamMyShots = true;
    public CameraMode cameraMode = CameraMode.AS_I_SEE_THEM;

    // 360 camera on the closest enemy
    public boolean camera = true;
    public int cameraRange = 40;
    public int cameraSecondsPerTurn = 8;

    // Enemy list
    public boolean enemyList = true;
    public int enemyListSize = 3;
    public int snoozeSeconds = 30;

    // Effects
    public boolean edgeFlash = true;
    public int flashStrength = 45;
    public int flashThickness = 14;
    public boolean pulseBanner = true;
    public boolean shakeBanner = false;
    public int bannerSeconds = 2;

    // HUD placement: position as a fraction of the free screen space (0..1), scale in percent
    public HudSpot radarSpot = new HudSpot(0.995f, 0.0f, 100);
    public HudSpot meterSpot = new HudSpot(0.5f, 0.72f, 100);
    public HudSpot bannerSpot = new HudSpot(0.5f, 0.18f, 100);

    public HudSpot cameraSpot = new HudSpot(0.01f, 0.30f, 100);
    public HudSpot listSpot = new HudSpot(0.01f, 0.02f, 100);

    public HudSpot pointerSpot = new HudSpot(0.5f, 0.32f, 100);
    public HudSpot arrowFeedSpot = new HudSpot(0.99f, 0.62f, 100);
    public HudSpot arrowCamSpot = new HudSpot(0.99f, 0.98f, 100);

    public Map<AlertType, AlertSettings> alerts = new EnumMap<>(AlertType.class);

    public static class HudSpot {
        public float x, y;
        public int scale;
        public HudSpot() { this(0, 0, 100); }
        public HudSpot(float x, float y, int scale) { this.x = x; this.y = y; this.scale = scale; }
    }

    public static class AlertSettings {
        public boolean enabled = true;
        public boolean banner = true;
        public boolean flash = true;
        public boolean sound = true;
        public String soundId = "bedwatch:near";
        public int volume = 35;
        public int color = 0xFFFFFFFF;

        public static AlertSettings defaults(AlertType type) {
            AlertSettings s = new AlertSettings();
            s.soundId = type.defaultSound;
            s.color = type.defaultColor;
            return s;
        }
    }

    /** Default positions, kept clear of a top-left minimap and the right-hand scoreboard. */
    public void resetLayout() {
        radarSpot = new HudSpot(0.995f, 0.0f, 100);
        listSpot = new HudSpot(0.005f, 0.34f, 100);
        cameraSpot = new HudSpot(0.005f, 0.62f, 100);
        pointerSpot = new HudSpot(0.5f, 0.24f, 100);
        meterSpot = new HudSpot(0.5f, 0.70f, 100);
        bannerSpot = new HudSpot(0.5f, 0.10f, 100);
        arrowFeedSpot = new HudSpot(0.995f, 0.73f, 100);
        arrowCamSpot = new HudSpot(0.995f, 1.0f, 100);
        resourceSpot = new HudSpot(0.5f, 0.82f, 100);
        defenseSpot = new HudSpot(0.30f, 0.995f, 100);
    }

    public AlertSettings alert(AlertType type) {
        return alerts.computeIfAbsent(type, AlertSettings::defaults);
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static BedWatchConfig instance = new BedWatchConfig();

    public static BedWatchConfig get() { return instance; }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("bedwatch.json");
    }

    public static void load() {
        try {
            if (Files.exists(path())) {
                BedWatchConfig loaded = GSON.fromJson(Files.readString(path()), BedWatchConfig.class);
                if (loaded != null) instance = loaded;
            }
        } catch (Exception e) {
            System.err.println("[BedWatch] Could not read config, using defaults: " + e);
        }
        if (instance.layoutVersion < 3) {
            instance.resetLayout();
            instance.layoutVersion = 3;
        }
        if (instance.layoutVersion < 4) {
            if (instance.lowBlockCount == 16) instance.lowBlockCount = 10; // old default
            instance.layoutVersion = 4;
        }
        for (AlertType t : AlertType.values()) instance.alert(t);
        save();
    }

    public static void save() {
        try {
            Files.writeString(path(), GSON.toJson(instance));
        } catch (IOException e) {
            System.err.println("[BedWatch] Could not save config: " + e);
        }
    }
}
