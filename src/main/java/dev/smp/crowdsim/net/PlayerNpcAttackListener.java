package dev.smp.crowdsim.net;

import dev.smp.crowdsim.NpcRuntime;
import com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public final class PlayerNpcAttackListener implements Listener {
    private final NpcRuntime runtime;

    public PlayerNpcAttackListener(NpcRuntime runtime) { this.runtime = runtime; }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onUnknownEntityUse(PlayerUseUnknownEntityEvent event) {
        if (event.isAttack()) runtime.handleNativePlayerAttack(event.getPlayer(), event.getEntityId());
    }
}
