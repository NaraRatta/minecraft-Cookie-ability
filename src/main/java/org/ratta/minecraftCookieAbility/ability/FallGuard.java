package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 정해진 시간 동안 낙하 피해를 받지 않음 (애드온 공용, 2026-12-29) */
public final class FallGuard implements Listener {

    private static final Map<UUID, Long> until = new HashMap<>();
    private static boolean ready;

    private FallGuard() {
    }

    public static void give(Player p, double seconds) {
        if (!ready) {
            ready = true;
            JavaPlugin plugin = JavaPlugin.getProvidingPlugin(FallGuard.class);
            plugin.getServer().getPluginManager().registerEvents(new FallGuard(), plugin);
        }
        until.merge(p.getUniqueId(), System.currentTimeMillis() + Math.round(seconds * 1000), Math::max);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        Long t = until.get(event.getEntity().getUniqueId());
        if (t == null) return;
        if (System.currentTimeMillis() < t) event.setCancelled(true);
        else until.remove(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        until.remove(event.getPlayer().getUniqueId());
    }
}
