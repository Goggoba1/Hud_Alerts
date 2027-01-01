package com.bedwatch.detect;

/** Add a value here to create a new warning. It gets its own config page automatically. Order = priority. */
public enum AlertType {
    BED_GONE("Bed destroyed", "bedwatch:exposed", 0xFFFF0000),
    BED_EXPOSED("Bed exposed", "bedwatch:exposed", 0xFFFF8C00),
    TNT("Lit TNT close", "bedwatch:fireball", 0xFFFF4040),
    FIREBALL("Fireball incoming", "bedwatch:fireball", 0xFFFF6A00),
    ARROW("Arrow incoming", "bedwatch:arrow", 0xFFFF3355),
    BED_INTRUDER("Enemy near bed", "bedwatch:intruder", 0xFFFF2020),
    PEARL("Ender pearl incoming", "bedwatch:arrow", 0xFF20E0B0),
    HOLDING("Enemy holding fireball/TNT", "bedwatch:sneak", 0xFFFF9040),
    BOW_DRAW("Enemy drawing bow", "bedwatch:bow", 0xFFFFD000),
    SNEAKING("Sneaking enemy", "bedwatch:sneak", 0xFFB060FF),
    LOW_BLOCKS("Running low on blocks", "bedwatch:sneak", 0xFFFFE060),
    SHOP("Shop reminder", "bedwatch:near", 0xFF60E090),
    PLAYER_NEAR("Enemy near you", "bedwatch:near", 0xFF30C8FF);

    public final String label;
    public final String defaultSound;
    public final int defaultColor;

    AlertType(String label, String defaultSound, int defaultColor) {
        this.label = label;
        this.defaultSound = defaultSound;
        this.defaultColor = defaultColor;
    }
}
