package org.ratta.minecraftCookieAbility.ability;

import io.papermc.paper.event.player.PlayerArmSwingEvent;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 날개 능력의 공통 부분 (88 악마 · 89 빛, 2026-12-02) : 앉기 + F = 날개 달기 · 떼기, 매 틱 Wings 움직임
 */
public abstract class WingAbility implements Ability, Listener {

    private final MinecraftCookieAbility plugin;
    private final Wings.Style style;
    private final Sound sound;
    private final Map<UUID, Wings> wings = new HashMap<>();

    protected WingAbility(MinecraftCookieAbility plugin, Wings.Style style, Sound sound) {
        this.plugin = plugin;
        this.style = style;
        this.sound = sound;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Map.Entry<UUID, Wings> en : wings.entrySet()) {
                Player p = Bukkit.getPlayer(en.getKey());
                if (p != null) en.getValue().tick(p);
            }
        }, 1L, 1L);
    }

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (worn(player.getUniqueId())) unwear(player.getUniqueId());
        else wear(player);
        return true;
    }

    protected boolean worn(UUID id) {
        return wings.containsKey(id);
    }

    protected void wear(Player p) {
        if (wings.putIfAbsent(p.getUniqueId(), new Wings(style)) == null) p.getWorld().playSound(p.getLocation(), sound, 1f, 1.2f);
    }

    protected void unwear(UUID id) {
        Wings w = wings.remove(id);
        if (w == null) return;
        w.remove();
        Player p = Bukkit.getPlayer(id);
        if (p != null) p.getWorld().playSound(p.getLocation(), sound, 0.7f, 0.9f);
    }

    @Override
    public void clear(UUID uuid) {
        unwear(uuid);
    }

    @EventHandler
    public void onSwing(PlayerArmSwingEvent event) {
        Wings w = wings.get(event.getPlayer().getUniqueId());
        if (w != null) w.swing();
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (UUID id : new ArrayList<>(wings.keySet())) onQuit(id);
    }
}
