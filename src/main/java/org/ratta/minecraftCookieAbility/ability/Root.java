package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 속박 (이동 불가) 공용 관리 — 모든 능력의 속박은 여기서만 처리 (2026-11-19 통합 : 48 · 52 · 58 · 65 · 66 · 71 · 73)
 *
 *   Root.apply(대상, 밀리초)                          // 속박 (이미 걸려 있으면 더 늦게 끝나는 쪽)
 *   Root.apply(대상, 밀리초, 파티클, allowRise)       // 파티클 = 0.5초마다 발밑 표시 (null = 없음), allowRise = 위로 뜨는 건 막지 않음 (48번 띄우기)
 *   Root.isRooted(대상) / Root.remaining(대상) / Root.clear(대상)
 *   Root.hold(나, "출처") / Root.release(나, "출처")   // 지속 기술 중 나를 묶기 (끝날 때 직접 풂, 64 · 68 · 71 · 48 자기 경직)
 *
 * 플레이어 = 공용 PlayerSpeed 이동 불가 (걷기 0 + 점프 X, 시야 변화 X — 작업 규칙 13) + 수평 속도 0
 * 몹 = 이동 속도 · 점프 속성 0 + 처음 자리로 매 틱 되돌림 (수평만) + 수평 속도 0
 * 공통 = 위로 뜨는 속도 막음 (allowRise 면 X). 죽음 · 퇴장 · 플러그인 종료 때 모두 풂.
 */
public final class Root implements Listener {

    private static final String SPEED_SOURCE = "root";

    private static final class Entry {
        long until;
        Location anchor;
        boolean allowRise;
        Particle particle;
    }

    private static Root instance;
    private static JavaPlugin plugin;
    private static NamespacedKey modKey;
    private static final Map<UUID, Entry> roots = new HashMap<>();
    private static long tick;

    private Root() {
    }

    /** 능력 생성자에서 불러도 됨 (한 번만 등록) */
    public static void init(JavaPlugin p) {
        if (instance != null) return;
        plugin = p;
        modKey = new NamespacedKey(p, "root");
        PlayerSpeed.init(p);
        instance = new Root();
        p.getServer().getPluginManager().registerEvents(instance, p);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickAll();
            }
        }.runTaskTimer(p, 1L, 1L);
    }

    // =========================================================================
    // 대상 속박
    // =========================================================================

    public static void apply(LivingEntity e, long ms) {
        apply(e, ms, Particle.WITCH, false);
    }

    public static void apply(LivingEntity e, long ms, Particle particle, boolean allowRise) {
        if (e == null || e.isDead() || ms <= 0) return;
        long until = System.currentTimeMillis() + ms;
        Entry r = roots.get(e.getUniqueId());
        if (r == null) {
            r = new Entry();
            r.anchor = e.getLocation();
            r.allowRise = allowRise;
            roots.put(e.getUniqueId(), r);
            if (e instanceof Player pl) PlayerSpeed.lock(pl, SPEED_SOURCE);
            else {
                addMod(e, Attribute.MOVEMENT_SPEED);
                addMod(e, Attribute.JUMP_STRENGTH);
            }
        } else {
            r.allowRise &= allowRise;              // 둘 중 하나라도 뜨는 걸 막으면 막음
        }
        r.until = Math.max(r.until, until);
        r.particle = particle;
        stopVelocity(e, r);
    }

    public static boolean isRooted(Entity e) {
        Entry r = e == null ? null : roots.get(e.getUniqueId());
        return r != null && System.currentTimeMillis() < r.until;
    }

    /** 남은 밀리초 (안 걸려 있으면 0) */
    public static long remaining(Entity e) {
        Entry r = e == null ? null : roots.get(e.getUniqueId());
        return r == null ? 0 : Math.max(0, r.until - System.currentTimeMillis());
    }

    public static void clear(Entity e) {
        if (e == null || roots.remove(e.getUniqueId()) == null) return;
        release(e);
    }

    // =========================================================================
    // 나를 묶기 (지속 기술 중, 출처별)
    // =========================================================================

    public static void hold(Player p, String source) {
        PlayerSpeed.lock(p, source);
    }

    public static void release(Player p, String source) {
        PlayerSpeed.clear(p, source);
    }

    public static boolean isHeld(Player p, String source) {
        return PlayerSpeed.has(p, source);
    }

    // =========================================================================

    private static void release(Entity e) {
        if (e instanceof Player pl) PlayerSpeed.clear(pl, SPEED_SOURCE);
        else if (e instanceof LivingEntity le) {
            removeMod(le, Attribute.MOVEMENT_SPEED);
            removeMod(le, Attribute.JUMP_STRENGTH);
        }
    }

    private static void stopVelocity(Entity e, Entry r) {
        Vector v = e.getVelocity();
        double vy = r.allowRise ? v.getY() : Math.min(0, v.getY());
        if (v.getX() != 0 || v.getZ() != 0 || vy != v.getY()) e.setVelocity(new Vector(0, vy, 0));
    }

    private static void tickAll() {
        tick++;
        if (roots.isEmpty()) return;
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Entry>> it = roots.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Entry> en = it.next();
            Entry r = en.getValue();
            Entity e = plugin.getServer().getEntity(en.getKey());
            if (e == null || e.isDead() || !e.isValid() || now >= r.until) {
                it.remove();
                if (e != null) release(e);
                continue;
            }
            if (!(e instanceof Player)) {
                Location cur = e.getLocation();
                if (cur.getWorld() == r.anchor.getWorld()
                        && (Math.abs(cur.getX() - r.anchor.getX()) > 0.02 || Math.abs(cur.getZ() - r.anchor.getZ()) > 0.02)) {
                    Location to = r.anchor.clone();
                    to.setY(r.allowRise ? cur.getY() : Math.min(cur.getY(), r.anchor.getY()));
                    to.setYaw(cur.getYaw());
                    to.setPitch(cur.getPitch());
                    e.teleport(to);
                }
            }
            stopVelocity(e, r);
            if (r.particle != null && tick % 10 == 0) {
                e.getWorld().spawnParticle(r.particle, e.getLocation().add(0, 0.2, 0), 4, 0.3, 0.1, 0.3, 0);
            }
        }
    }

    private static void addMod(LivingEntity e, Attribute attr) {
        AttributeInstance inst = e.getAttribute(attr);
        if (inst == null) return;
        inst.removeModifier(modKey);
        inst.addModifier(new AttributeModifier(modKey, -1.0, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    private static void removeMod(LivingEntity e, Attribute attr) {
        AttributeInstance inst = e.getAttribute(attr);
        if (inst != null) inst.removeModifier(modKey);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        clear(event.getEntity());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onQuit(PlayerQuitEvent event) {
        clear(event.getPlayer());
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (UUID id : roots.keySet()) {
            Entity e = plugin.getServer().getEntity(id);
            if (e != null) release(e);
        }
        roots.clear();
    }
}
