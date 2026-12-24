package org.ratta.minecraftCookieAbility.stat;

import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * "가하는 피해 0" (2026-11-17) — 정해진 시간 동안 그 엔티티가 주는 피해를 막음 (직접 · 투사체 · 폭발 등 그 엔티티가 원인인 피해).
 *
 * apply(대상, 시간) 규칙 : 지금 남은 시간 ≥ 새 시간이면 아무것도 바뀌지 않고 false (부르는 쪽은 스택만 소모),
 *                         새 시간이 더 길면 새 시간으로 바꿈 (더하지 않음) → true.
 * 걸려 있는 동안 머리 위에 연기 (0.5초마다).
 *
 * 쓰는 곳 : 꿀 시리즈 — 몹 (공격속도 개념이 없는 대상) 에게 스택 × 0.25초.
 */
public final class Disarm implements Listener {

    private static JavaPlugin plugin;
    private static BukkitTask task;
    private static final Map<UUID, Long> UNTIL = new HashMap<>();
    private static final Map<UUID, LivingEntity> ENT = new HashMap<>();

    private Disarm() {}

    public static void init(JavaPlugin p) {
        if (plugin != null) return;
        plugin = p;
        Bukkit.getPluginManager().registerEvents(new Disarm(), p);
        task = Bukkit.getScheduler().runTaskTimer(p, Disarm::tick, 10, 10);
    }

    public static void shutdown() {
        if (task != null) task.cancel();
        task = null;
        UNTIL.clear();
        ENT.clear();
        plugin = null;
    }

    public static boolean apply(LivingEntity e, long durationMs) {
        if (e == null || durationMs <= 0) return false;
        long end = System.currentTimeMillis() + durationMs;
        Long cur = UNTIL.get(e.getUniqueId());
        if (cur != null && cur >= end) return false;
        UNTIL.put(e.getUniqueId(), end);
        ENT.put(e.getUniqueId(), e);
        e.getWorld().spawnParticle(Particle.SMOKE, e.getEyeLocation().add(0, 0.4, 0), 8, 0.2, 0.1, 0.2, 0.01);
        return true;
    }

    public static void clear(Entity e) {
        UNTIL.remove(e.getUniqueId());
        ENT.remove(e.getUniqueId());
    }

    public static boolean isDisarmed(Entity e) {
        Long cur = e == null ? null : UNTIL.get(e.getUniqueId());
        return cur != null && cur > System.currentTimeMillis() && !org.ratta.minecraftCookieAbility.ability.Unstoppable.is(e);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        Entity src = e.getDamager();
        if (src instanceof Projectile pr && pr.getShooter() instanceof Entity sh) src = sh;
        if (isDisarmed(src)) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        UNTIL.remove(e.getEntity().getUniqueId());
        ENT.remove(e.getEntity().getUniqueId());
    }

    private static void tick() {
        long ms = System.currentTimeMillis();
        UNTIL.entrySet().removeIf(en -> en.getValue() <= ms);
        ENT.keySet().retainAll(UNTIL.keySet());
        for (LivingEntity e : ENT.values()) {
            if (e.isValid()) e.getWorld().spawnParticle(Particle.SMOKE, e.getEyeLocation().add(0, 0.4, 0), 3, 0.15, 0.05, 0.15, 0.005);
        }
    }
}
