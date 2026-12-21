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
 *
 * 상태이상 (2026-12-01 추가) — 여기서 같이 관리
 *   Root.disarm(대상, 밀리초)   무장해제 = 공격 불가 (그 대상이 원인인 피해를 모두 막음 — 공용 stat.Disarm, 더 긴 쪽)
 *   Root.hack(플레이어, 밀리초) 해킹 = 기술 사용 불가 (AbilityListener 의 능력 입력을 막는 AbilityUtil.silence)
 *   Root.stagger(대상, 밀리초) 경직 = 하던 기술 강제 중단 (능력 interrupt) + 속박 + 무장해제 + 해킹 + 화면 고정 (보는 방향 매 틱 되돌림)
 *   Root.isStaggered(대상)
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
    private static final Map<UUID, Long> staggerUntil = new HashMap<>();
    private static final Map<UUID, float[]> staggerLook = new HashMap<>();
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
        if (AbilityUtil.isCcImmune(e)) return;              // 86번 돼지 탑승 등 면역
        ms = Cc.ms(e, Cc.Type.ROOT, ms);                    // CC 중앙 관리
        if (ms <= 0) return;
        long until = System.currentTimeMillis() + ms;
        Entry r = roots.get(e.getUniqueId());
        if (r == null) {
            r = new Entry();
            r.anchor = e.getLocation();
            r.allowRise = allowRise;
            roots.put(e.getUniqueId(), r);
            lock(e);
        } else {
            r.allowRise &= allowRise;              // 둘 중 하나라도 뜨는 걸 막으면 막음
        }
        r.until = Math.max(r.until, until);
        r.particle = particle;
        stopVelocity(e, r);
    }

    public static boolean isRooted(Entity e) {
        Entry r = e == null ? null : roots.get(e.getUniqueId());
        return r != null && System.currentTimeMillis() < r.until && !Unstoppable.is(e);
    }

    /** 남은 밀리초 (안 걸려 있으면 0) */
    public static long remaining(Entity e) {
        Entry r = e == null ? null : roots.get(e.getUniqueId());
        return r == null || Unstoppable.is(e) ? 0 : Math.max(0, r.until - System.currentTimeMillis());
    }

    public static void clear(Entity e) {
        if (e != null) {
            staggerUntil.remove(e.getUniqueId());
            staggerLook.remove(e.getUniqueId());
        }
        if (e == null || roots.remove(e.getUniqueId()) == null) return;
        release(e);
    }

    // =========================================================================
    // 상태이상 : 무장해제 · 해킹 · 경직
    // =========================================================================

    /** 무장해제 = 공격 불가 (그 대상이 원인인 피해를 막음) */
    public static void disarm(LivingEntity e, long ms) {
        if (e == null || e.isDead() || ms <= 0) return;
        if (AbilityUtil.isCcImmune(e)) return;
        ms = Cc.ms(e, Cc.Type.DISARM, ms);
        if (ms <= 0) return;
        org.ratta.minecraftCookieAbility.stat.Disarm.init(plugin);
        org.ratta.minecraftCookieAbility.stat.Disarm.apply(e, ms);
    }

    public static boolean isDisarmed(Entity e) {
        return org.ratta.minecraftCookieAbility.stat.Disarm.isDisarmed(e);
    }

    /** 해킹 = 기술 사용 불가 */
    public static void hack(Player p, long ms) {
        if (p == null || ms <= 0) return;
        if (AbilityUtil.isCcImmune(p)) return;
        ms = Cc.ms(p, Cc.Type.HACK, ms);
        if (ms <= 0) return;
        AbilityUtil.silence(p.getUniqueId(), System.currentTimeMillis() + ms);
    }

    /** 경직 = 기술 강제 중단 + 속박 + 무장해제 + 해킹 + 화면 고정 */
    public static void stagger(LivingEntity e, long ms) {
        if (e == null || e.isDead() || ms <= 0) return;
        if (AbilityUtil.isCcImmune(e)) return;
        ms = Cc.ms(e, Cc.Type.STAGGER, ms);
        if (ms <= 0) return;
        final long sm = ms;
        Cc.unscaled(() -> {                                 // 경직 배율만 (속박 · 무장해제로 또 줄지 않게)
            apply(e, sm);
            disarm(e, sm);
        });
        long until = System.currentTimeMillis() + ms;
        staggerUntil.merge(e.getUniqueId(), until, Math::max);
        if (e instanceof Player p) {
            Cc.unscaled(() -> hack(p, sm));
            staggerLook.putIfAbsent(p.getUniqueId(), new float[]{p.getLocation().getYaw(), p.getLocation().getPitch()});
            if (plugin instanceof org.ratta.minecraftCookieAbility.MinecraftCookieAbility mca) {
                Ability ab = mca.getAbilityManager().getAbility(p);
                if (ab != null) ab.interrupt(p);
            }
        }
    }

    public static boolean isStaggered(Entity e) {
        Long u = e == null ? null : staggerUntil.get(e.getUniqueId());
        return u != null && System.currentTimeMillis() < u && !Unstoppable.is(e);
    }

    private static void tickStagger(long now) {
        Iterator<Map.Entry<UUID, Long>> it = staggerUntil.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> en = it.next();
            Entity e = plugin.getServer().getEntity(en.getKey());
            if (e == null || e.isDead() || now >= en.getValue()) {
                it.remove();
                staggerLook.remove(en.getKey());
                continue;
            }
            if (Unstoppable.is(e)) continue;                // 저지불가 = 멈춰 둠 (시간은 흐름)
            float[] look = staggerLook.get(en.getKey());
            if (e instanceof Player p && look != null) {
                Location l = p.getLocation();
                if (Math.abs(l.getYaw() - look[0]) > 0.5 || Math.abs(l.getPitch() - look[1]) > 0.5) {
                    l.setYaw(look[0]);
                    l.setPitch(look[1]);
                    p.teleport(l, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN,
                            io.papermc.paper.entity.TeleportFlag.Relative.X, io.papermc.paper.entity.TeleportFlag.Relative.Y,
                            io.papermc.paper.entity.TeleportFlag.Relative.Z, io.papermc.paper.entity.TeleportFlag.Relative.VELOCITY_X,
                            io.papermc.paper.entity.TeleportFlag.Relative.VELOCITY_Y, io.papermc.paper.entity.TeleportFlag.Relative.VELOCITY_Z);
                }
            }
            if (tick % 10 == 0) e.getWorld().spawnParticle(Particle.CRIT, e.getLocation().add(0, e.getHeight() + 0.3, 0), 3, 0.2, 0.05, 0.2, 0);
        }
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

    /** 저지불가 (Unstoppable) 시작 = 잠깐 풀기, 끝 = 남은 시간만큼 그 자리에서 다시 */
    static void refresh(LivingEntity e) {
        Entry r = roots.get(e.getUniqueId());
        if (r != null) {
            if (Unstoppable.is(e)) release(e);
            else if (System.currentTimeMillis() < r.until && !e.isDead()) {
                r.anchor = e.getLocation();
                lock(e);
                stopVelocity(e, r);
            }
        }
        if (staggerLook.containsKey(e.getUniqueId())) {
            staggerLook.put(e.getUniqueId(), new float[]{e.getLocation().getYaw(), e.getLocation().getPitch()});
        }
    }

    private static void lock(LivingEntity e) {
        if (e instanceof Player pl) PlayerSpeed.lock(pl, SPEED_SOURCE);
        else {
            addMod(e, Attribute.MOVEMENT_SPEED);
            addMod(e, Attribute.JUMP_STRENGTH);
        }
    }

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
        long now = System.currentTimeMillis();
        if (!staggerUntil.isEmpty()) tickStagger(now);
        if (roots.isEmpty()) return;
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
            if (Unstoppable.is(e)) continue;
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
