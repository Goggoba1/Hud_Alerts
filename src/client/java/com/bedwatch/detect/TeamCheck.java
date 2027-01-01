package com.bedwatch.detect;

import com.bedwatch.config.BedWatchConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.DyedItemColor;

import java.util.Optional;

public final class TeamCheck {
    private TeamCheck() {}

    public static boolean isTeammate(Player me, Player other) {
        BedWatchConfig cfg = BedWatchConfig.get();
        String name = other.getScoreboardName();
        if (cfg.teammates.stream().anyMatch(n -> n.equalsIgnoreCase(name))) return true;

        // The flag icon next to each name shows the chosen team, so it wins over everything else
        if (cfg.useFlagColor && flagsDiffer()) {
            Integer mine = flagColor(me);
            Integer theirs = flagColor(other);
            if (mine != null && theirs != null) return mine.equals(theirs);
        }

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

    private static long checkedAt;
    private static boolean differ;

    /**
     * If every flag reads as the same color (say the icon is a pre-colored picture), the color tells us
     * nothing, and trusting it would mark every enemy as a teammate. Checked once a second.
     */
    private static boolean flagsDiffer() {
        long time = System.currentTimeMillis();
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null || time - checkedAt < 1000) return differ;
        checkedAt = time;
        differ = connection.getListedOnlinePlayers().stream()
                .map(info -> flagColor(tabName(info)))
                .filter(color -> color != null)
                .distinct().limit(2).count() == 2;
        return differ;
    }

    /** Color of the flag next to a name (tab list first, then name tag), or null. */
    public static Integer flagColor(Player p) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(p.getUUID());
        Integer color = info == null ? null : flagColor(tabName(info));
        return color != null ? color : flagColor(p.getDisplayName());
    }

    /** The name as the tab list shows it, team prefix included. */
    public static Component tabName(PlayerInfo info) {
        if (info.getTabListDisplayName() != null) return info.getTabListDisplayName();
        return PlayerTeam.formatNameForTeam(info.getTeam(), Component.literal(info.getProfile().name()));
    }

    /** Finds the first symbol character (the flag, possibly a resource pack glyph) and returns its color. */
    public static Integer flagColor(Component name) {
        Integer[] found = {null};
        name.visit((style, text) -> {
            Integer current = style.getColor() == null ? null : style.getColor().getValue();
            for (int i = 0; i < text.length(); ) {
                int c = text.codePointAt(i);
                i += Character.charCount(c);
                if (c == '\u00a7' && i < text.length()) { // old style color code inside the text
                    ChatFormatting code = ChatFormatting.getByCode(text.charAt(i++));
                    if (code != null) current = code.getColor();
                } else if (c >= 0x2000) {
                    found[0] = current == null ? 0xFFFFFF : current;
                    return Optional.of(true);
                }
            }
            return Optional.empty();
        }, Style.EMPTY);
        return found[0];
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
