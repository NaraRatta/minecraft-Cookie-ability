package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 그랩 공용 (Claude, 2026-11-30 80번 샷건 우클릭에서 꺼냄) — 80번 김바상 클래식 채찍 · 70번 로켓병 샷건 우클릭
 *   우클릭 3단계 : 20m + 마법 11당 1m 안의 벽 · 천장에 걸기 → 그 쪽으로 끌려감 (최대 10초) → 바라보는 쪽으로 13m + 마법 5당 0.5m 날아감
 *   그 뒤 10초 안 낙하 피해 1회 무시. 쿨타임 25초 (거는 순간부터, cool_ac)
 */
public final class Grapple implements Listener {

    private static final double GRAB_BASE = 20, GRAB_AP_PER_M = 11;
    private static final long GRAB_PULL_MS = 10000, GRAB_HOOK_MS = 10000;
    private static final double GRAB_PULL_SPEED = 1.0;
    private static final double LAUNCH_BASE = 13, LAUNCH_PER_5AP = 0.5, LAUNCH_SPEED = 1.6;
    public static final double COOLDOWN = 25;
    private static final long FALL_SAFE_MS = 10000;

    private static final class St {
        int grab;                   // 0 없음, 1 걸림, 2 당기는 중
        Location anchor;
        long grabUntil, fallSafeUntil;
        int launchTicks;
        Vector launchVel;
        RopeLine rope;
    }

    private static Grapple inst;
    private final JavaPlugin plugin;
    private final Map<UUID, St> states = new HashMap<>();

    private Grapple(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public static void init(JavaPlugin plugin) {
        if (inst != null) return;
        inst = new Grapple(plugin);
        plugin.getServer().getPluginManager().registerEvents(inst, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                inst.tick();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** 우클릭 한 번 (단계 진행) */
    public static void use(Player p, AbilityManager m) {
        St s = inst.states.computeIfAbsent(p.getUniqueId(), k -> new St());
        long now = System.currentTimeMillis();
        if (s.grab == 0) {
            if (!m.isReady(p, Cool.AC)) {
                m.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
                return;
            }
            double range = GRAB_BASE + Math.floor(StatBridge.getMagic(p) / GRAB_AP_PER_M);
            Location eye = p.getEyeLocation();
            RayTraceResult hit = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true);
            if (hit == null || hit.getHitBlock() == null) {
                m.flashError(p, "닿는 벽이 없습니다");
                return;
            }
            if (hit.getHitBlockFace() == BlockFace.UP) {
                m.flashError(p, "벽이나 천장에만 걸 수 있습니다");
                return;
            }
            s.grab = 1;
            s.anchor = hit.getHitPosition().toLocation(p.getWorld());
            s.grabUntil = now + GRAB_HOOK_MS;
            m.setCooldown(p, Cool.AC, COOLDOWN);
            s.rope = new RopeLine(p.getLocation().add(0, 1.1, 0), Material.LIGHT_GRAY_CONCRETE, 0.05f);
            p.getWorld().playSound(s.anchor, Sound.BLOCK_CHAIN_PLACE, 1.0f, 1.2f);
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_FISHING_BOBBER_THROW, 1.0f, 0.6f);
        } else if (s.grab == 1) {
            s.grab = 2;
            s.grabUntil = now + GRAB_PULL_MS;
            s.fallSafeUntil = now + GRAB_PULL_MS + FALL_SAFE_MS;
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_FISHING_BOBBER_RETRIEVE, 1.0f, 0.8f);
        } else {
            end(s);
            double dist = LAUNCH_BASE + Math.floor(StatBridge.getMagic(p) / 5) * LAUNCH_PER_5AP;
            s.launchVel = p.getEyeLocation().getDirection().normalize().multiply(LAUNCH_SPEED);
            s.launchTicks = (int) Math.max(1, Math.round(dist / LAUNCH_SPEED));
            s.fallSafeUntil = now + s.launchTicks * 50L + FALL_SAFE_MS;
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1.0f, 1.0f);
            p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 12, 0.3, 0.1, 0.3, 0.05);
        }
    }

    /** 0 없음, 1 걸림 (다음 = 당기기), 2 당기는 중 (다음 = 날기) */
    public static int stage(Player p) {
        St s = inst == null ? null : inst.states.get(p.getUniqueId());
        return s == null ? 0 : s.grab;
    }

    /** 걸린 줄 끊기 (무장 끝 · 운전 등). 날아가는 중 · 낙하 보호는 그대로 */
    public static void cancel(UUID id) {
        if (inst == null) return;
        St s = inst.states.get(id);
        if (s != null) end(s);
    }

    private static void end(St s) {
        s.grab = 0;
        s.anchor = null;
        if (s.rope != null) s.rope.remove();
        s.rope = null;
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, St> en : states.entrySet()) {
            St s = en.getValue();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) {
                end(s);
                s.launchTicks = 0;
                continue;
            }
            if (s.launchTicks > 0) {
                s.launchTicks--;
                p.setVelocity(s.launchVel);
                p.setFallDistance(0);
            }
            if (s.grab == 0) continue;
            if (s.anchor == null || s.anchor.getWorld() != p.getWorld() || now >= s.grabUntil || p.isDead() || p.getVehicle() != null) {
                if (s.grab == 2) s.fallSafeUntil = now + FALL_SAFE_MS;
                end(s);
                continue;
            }
            Location hand = p.getLocation().add(0, 1.1, 0);
            Vector to = s.anchor.toVector().subtract(hand.toVector());
            double dist = to.length();
            if (s.grab == 1 && dist > GRAB_BASE + 40) {          // 너무 멀어지면 끊어짐
                end(s);
                continue;
            }
            if (s.rope != null) s.rope.draw(hand, s.anchor);
            if (s.grab == 2) {
                Vector v = dist > 1.2 ? to.normalize().multiply(Math.min(GRAB_PULL_SPEED, dist * 0.5)) : new Vector();
                p.setVelocity(v);
                p.setFallDistance(0);
            }
        }
    }

    /** 그랩으로 날아간 뒤 10초 안 낙하 피해 1회 X */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
        St s = states.get(p.getUniqueId());
        if (s != null && s.fallSafeUntil != 0 && System.currentTimeMillis() <= s.fallSafeUntil) {
            s.fallSafeUntil = 0;
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (St s : states.values()) end(s);
    }
}
