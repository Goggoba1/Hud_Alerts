package com.bedwatch.hud;

import com.bedwatch.detect.TeamCheck;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Shown while Tab is held: your team on the left, everyone else on the right. */
final class TeamPanel {
    private TeamPanel() {}

    private record Row(String text, int color) {}

    static void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return;
        Player me = mc.player;
        Integer myFlag = TeamCheck.flagColor(me);
        List<Row> team = new ArrayList<>(), others = new ArrayList<>();

        for (PlayerInfo info : mc.getConnection().getListedOnlinePlayers()) {
            if (info.getProfile().id().equals(me.getUUID())) continue;
            Player p = mc.level.getPlayerByUUID(info.getProfile().id());
            Integer flag = TeamCheck.flagColor(TeamCheck.tabName(info));
            boolean mate = p != null ? TeamCheck.isTeammate(me, p) : flag != null && flag.equals(myFlag);
            int color = 0xFF000000 | (flag != null ? flag : p != null ? TeamCheck.color(p) : 0x808080);
            String text = info.getProfile().name();
            // health and distance are only known for players the server is showing you
            if (p != null && !p.isInvisible()) {
                if (mate) text += "  " + (int) Math.ceil(p.getHealth()) + "\u2764";
                text += "  " + (int) p.distanceTo(me) + "m";
            }
            (mate ? team : others).add(new Row(text, color));
        }
        others.sort(Comparator.comparingInt(Row::color));

        column(g, "YOUR TEAM", team, 4, false);
        column(g, "PLAYERS", others, g.guiWidth() - 4, true);
    }

    private static void column(GuiGraphics g, String title, List<Row> rows, int edge, boolean right) {
        Font font = Minecraft.getInstance().font;
        int shown = Math.min(rows.size(), Math.max(1, (g.guiHeight() - 60) / 11));
        int width = font.width(title) + 12;
        for (Row row : rows) width = Math.max(width, font.width(row.text) + 12);
        int x = right ? edge - width : edge, y = Math.max(4, g.guiHeight() / 2 - (shown + 1) * 11 / 2);
        g.fill(x, y, x + width, y + 12, 0xE0101420);
        g.drawString(font, title, x + 7, y + 2, 0xFFFFD050, true);
        for (int i = 0; i < shown; i++) {
            y += i == 0 ? 12 : 11;
            g.fill(x, y, x + width, y + 11, 0xC0101420);
            g.fill(x, y, x + 3, y + 11, rows.get(i).color);
            g.drawString(font, rows.get(i).text, x + 7, y + 2, 0xFFE8ECF5, true);
        }
    }
}
