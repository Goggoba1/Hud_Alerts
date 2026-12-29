package com.bedwatch.detect;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class Sounds {
    private Sounds() {}

    /** Plays only on your computer. Accepts any sound id, e.g. "minecraft:block.note_block.bell". */
    public static void play(String soundId, int volumePercent, float pitch) {
        Identifier id = Identifier.tryParse(soundId);
        if (id == null || volumePercent <= 0) return;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                SoundEvent.createVariableRangeEvent(id), pitch, volumePercent / 100f));
    }
}
