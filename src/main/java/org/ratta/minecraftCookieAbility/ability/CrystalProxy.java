package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Slime;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 엔드 수정도 능력에 맞으면 터짐 (2026-12-17 사용자, 근접 · 범위 · 즉시 명중 등 모든 능력 공통)
 *   능력은 살아 있는 대상만 맞추므로 (canHit), 엔드 수정마다 보이지 않는 판정용 슬라임을 겹쳐 둠.
 *   이 몸이 엔티티 · 폭발에 맞으면 → 엔드 수정 위에서 화살을 떨어뜨려 바닐라대로 터뜨림 (드래곤 전투 처리 · 폭발 그대로).
 *   몸은 누구에게도 안 보이고 클릭되지 않음 (바닐라 근접 · 투사체는 원래대로 엔드 수정에 맞음).
 *   투사체는 몸을 지나가서 엔드 수정에 맞음. 불 · 용암 등 환경 피해로는 안 터짐.
 *   갑옷 거치대 · 아이템 액자 · 그림은 지금처럼 능력에 안 맞음.
 */
public final class CrystalProxy implements Listener {

    public static final String TAG = "cookie_crystal_proxy";
    private static final int SLIME_SIZE = 4;             // 2.08칸 ≈ 엔드 수정 2칸
    private static CrystalProxy instance;
    private final JavaPlugin plugin;
    private final Map<UUID, Slime> proxies = new HashMap<>();   // 엔드 수정 → 몸

    private CrystalProxy(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public static void init(JavaPlugin plugin) {
        if (instance != null) return;
        instance = new CrystalProxy(plugin);
        plugin.getServer().getPluginManager().registerEvents(instance, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, instance::tick, 20L, 5L);
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (World w : Bukkit.getWorlds()) {
                for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains(TAG)) e.remove();   // 지난번에 남은 몸
                for (EnderCrystal c : w.getEntitiesByClass(EnderCrystal.class)) instance.attach(c);
            }
        });
    }

    private void attach(EnderCrystal c) {
        if (!c.isValid() || proxies.containsKey(c.getUniqueId())) return;
        Slime s = c.getWorld().spawn(c.getLocation(), Slime.class, m -> {
            m.addScoreboardTag(TAG);
            m.setSize(SLIME_SIZE);
            m.setAI(false);
            m.setSilent(true);
            m.setGravity(false);
            m.setCollidable(false);
            m.setPersistent(false);
            m.setRemoveWhenFarAway(false);
            m.setVisibleByDefault(false);                // 아무에게도 안 보임 · 클릭 X
            m.setInvisible(true);
            m.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        });
        proxies.put(c.getUniqueId(), s);
    }

    /** 0.25초마다 : 엔드 수정이 사라지면 몸도, 움직였으면 따라감 */
    private void tick() {
        for (Iterator<Map.Entry<UUID, Slime>> it = proxies.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Slime> en = it.next();
            Entity c = Bukkit.getEntity(en.getKey());
            Slime s = en.getValue();
            if (c == null || !c.isValid() || !s.isValid()) {
                if (s.isValid()) s.remove();
                it.remove();
                continue;
            }
            Location at = c.getLocation();
            if (s.getWorld() != at.getWorld() || s.getLocation().distanceSquared(at) > 0.01) s.teleport(at);
            s.setVelocity(new Vector());
        }
    }

    private EnderCrystal crystalOf(Entity proxy) {
        for (Map.Entry<UUID, Slime> en : proxies.entrySet()) {
            if (en.getValue() == proxy && Bukkit.getEntity(en.getKey()) instanceof EnderCrystal c && c.isValid()) return c;
        }
        return null;
    }

    /** 엔드 수정 바로 위에서 화살을 떨어뜨려 바닐라대로 터뜨림 */
    private void detonate(EnderCrystal c, Entity cause) {
        Location from = c.getLocation().add(0, 2.4, 0);
        c.getWorld().spawn(from, Arrow.class, a -> {
            a.addScoreboardTag(TAG);
            if (cause instanceof ProjectileSource src) a.setShooter(src);
            a.setVelocity(new Vector(0, -1.5, 0));
            a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            a.setSilent(true);
            a.setVisibleByDefault(false);
        });
        Bukkit.getScheduler().runTaskLater(plugin, () -> {   // 못 맞았으면 화살 정리
            for (Entity e : c.getWorld().getNearbyEntities(from, 3, 4, 3)) if (e instanceof Arrow a && a.getScoreboardTags().contains(TAG)) a.remove();
        }, 4L);
    }

    // =========================================================================

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent event) {
        Entity e = event.getEntity();
        if (!e.getScoreboardTags().contains(TAG) || !(e instanceof Slime)) return;
        event.setCancelled(true);
        Entity cause = event.getDamageSource().getCausingEntity();
        EntityDamageEvent.DamageCause dc = event.getCause();
        boolean blast = dc == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION || dc == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION;
        if (cause == null && !blast) return;              // 불 · 용암 · 낙하 등은 X
        EnderCrystal c = crystalOf(e);
        if (c != null) detonate(c, cause);
    }

    /** 몸은 아무도 때리지 않음 (슬라임 접촉 피해 X) */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onProxyAttack(org.bukkit.event.entity.EntityDamageByEntityEvent event) {
        if (event.getDamager().getScoreboardTags().contains(TAG) && event.getDamager() instanceof Slime) event.setCancelled(true);
    }

    /** 투사체는 몸을 지나 엔드 수정에 */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onProjectile(ProjectileHitEvent event) {
        Entity hit = event.getHitEntity();
        if (hit != null && hit.getScoreboardTags().contains(TAG)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (event.getTarget() != null && event.getTarget().getScoreboardTags().contains(TAG)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(EntitySpawnEvent event) {
        if (event.getEntity() instanceof EnderCrystal c) Bukkit.getScheduler().runTask(plugin, () -> attach(c));
    }

    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        for (Entity e : event.getEntities()) {
            if (e instanceof EnderCrystal c) Bukkit.getScheduler().runTask(plugin, () -> attach(c));
            else if (e.getScoreboardTags().contains(TAG)) e.remove();
        }
    }

    @EventHandler
    public void onPluginOff(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Slime s : proxies.values()) if (s.isValid()) s.remove();
        proxies.clear();
    }
}
