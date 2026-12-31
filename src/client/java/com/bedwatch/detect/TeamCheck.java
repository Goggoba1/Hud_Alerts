package com.bedwatch.detect;

import com.bedwatch.config.BedWatchConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.DyedItemColor;

public final class TeamCheck {
    private TeamCheck() {}

    public static boolean isTeammate(Player me, Player other) {
        BedWatchConfig cfg = BedWatchConfig.get();
        String name = other.getScoreboardName();
        if (cfg.teammates.stream().anyMatch(n -> n.equalsIgnoreCase(name))) return true;

        // BedWars dyes leather armor in the team colour, so this is checked first
        if (cfg.useArmorColor) {
            Integer mine = armorColor(me);
            Integer theirs = armorColor(other);
            if (mine != null && theirs != null) return mine.equals(theirs);
        }
        if (cfg.useScoreboardTeam && me.isAlliedTo(other)) return true;
        if (cfg.useNameColor && me.getTeam() != null && other.getTeam() != null) {
            ChatFormatting a = me.getTeam().getColor();
            ChatFormatting b = other.getTeam().getColor();
            return a == b && a != ChatFormatting.WHITE && a != ChatFormatting.RESET;
        }
        return false;
    }

    public static boolean wearsDyedLeather(Player p) {
        return armorColor(p) != null;
    }

    /** The dye color if all four armor pieces are dyed (a fresh BedWars spawn), otherwise null. */
    public static Integer fullDyedColor(Player p) {
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (p.getItemBySlot(slot).get(DataComponents.DYED_COLOR) == null) return null;
        }
        return armorColor(p);
    }

    /** Armor color as ARGB, for the enemy list. White if there is none. */
    public static int color(Player p) {
        Integer rgb = armorColor(p);
        return rgb == null ? 0xFFFFFFFF : 0xFF000000 | rgb;
    }

    private static Integer armorColor(Player p) {
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                EquipmentSlot.FEET, EquipmentSlot.HEAD}) {
            DyedItemColor color = p.getItemBySlot(slot).get(DataComponents.DYED_COLOR);
            if (color != null) return color.rgb();
        }
        return null;
    }
}
