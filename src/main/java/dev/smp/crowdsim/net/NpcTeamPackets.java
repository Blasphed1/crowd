package dev.smp.crowdsim.net;

import java.util.Collection;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;
import net.minecraft.world.scores.TeamColor;

public final class NpcTeamPackets {

    public static final int DEAD_TEAM = 2;
    public static final int NEUTRAL_TEAM = 3;
    private final PlayerTeam[] teams = new PlayerTeam[4];

    public NpcTeamPackets() {
        Scoreboard scoreboard = new Scoreboard();
        teams[0] = new PlayerTeam(scoreboard, "crowd_a");
        teams[1] = new PlayerTeam(scoreboard, "crowd_b");
        teams[0].setDisplayName(Component.literal("Team A"));
        teams[1].setDisplayName(Component.literal("Team B"));
        teams[2] = new PlayerTeam(scoreboard, "crowd_dead");
        teams[2].setNameTagVisibility(Team.Visibility.NEVER);
        teams[3] = new PlayerTeam(scoreboard, "crowd_neutral");
        teams[3].setDisplayName(Component.literal("Neutral"));
        teams[3].setColor(Optional.of(TeamColor.YELLOW));
        teams[3].setNameTagVisibility(Team.Visibility.ALWAYS);
        teams[0].setColor(Optional.of(TeamColor.AQUA));
        teams[1].setColor(Optional.of(TeamColor.RED));
        teams[0].setNameTagVisibility(Team.Visibility.ALWAYS);
        teams[1].setNameTagVisibility(Team.Visibility.ALWAYS);
    }

    public ClientboundSetPlayerTeamPacket teamDefinitionPacket(int team) {
        return ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(teams[team], false);
    }

    public ClientboundSetPlayerTeamPacket visibilityPacket(int team, boolean visible) {
        PlayerTeam playerTeam = teams[team];
        playerTeam.setNameTagVisibility(visible ? Team.Visibility.ALWAYS : Team.Visibility.NEVER);
        return ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(playerTeam, false);
    }

    public ClientboundSetPlayerTeamPacket membershipPacket(int team, Collection<String> names) {
        return ClientboundSetPlayerTeamPacket.createMultiplePlayerPacket(teams[team], names,
                ClientboundSetPlayerTeamPacket.Action.ADD);
    }

    public static int teamIndex(short team) { return team == 0 ? 0 : 1; }
}
