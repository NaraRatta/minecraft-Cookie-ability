package org.ratta.minecraftCookieAbility.ability.abilities;

import io.papermc.paper.event.player.PlayerArmSwingEvent;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Wings;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 89번 - 날개 시험 2 (입체) [앉기 + F] 날개 달기 · 떼기 (Claude, 2026-12-02, 시험용 · 기술 없음)
 *   등에 입체 날개 한 쌍 (공용 Wings) : 서기 · 걷기 · 달리기 · 앉기 · 점프 · 낙하 · 비행 · 활공 · 수영마다 다른 움직임
 */
public class Ability89_WingModel implements Ability, Listener {

    private final Map<UUID, Wings> wings = new HashMap<>();

    public Ability89_WingModel(MinecraftCookieAbility plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Map.Entry<UUID, Wings> en : wings.entrySet()) {
                Player p = Bukkit.getPlayer(en.getKey());
                if (p != null) en.getValue().tick(p);
            }
        }, 1L, 1L);
    }

    @Override
    public int id() {
        return 89;
    }

    @Override
    public String name() {
        return "날개 시험 2 (입체)";
    }

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (wings.containsKey(player.getUniqueId())) clear(player.getUniqueId());
        else wings.put(player.getUniqueId(), new Wings());
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_ELYTRA, 1f, 1.4f);
        return true;
    }

    @Override
    public void clear(UUID uuid) {
        Wings w = wings.remove(uuid);
        if (w != null) w.remove();
    }

    @EventHandler
    public void onSwing(PlayerArmSwingEvent event) {
        Wings w = wings.get(event.getPlayer().getUniqueId());
        if (w != null) w.swing();
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        for (Wings w : wings.values()) w.remove();
        wings.clear();
    }
}
