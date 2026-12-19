package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 19번 - 고유능력 : 저격   [활을 들고 좌클릭]
 *   즉시 맞는(히트스캔) 화살 한 발. 조준선 위 첫 엔티티에게 공격력 70% 피해.
 *   - 쿨타임 cool_ab 5초
 *
 * 보조능력 : 뒤뜰대기   [유틸: 앉기 + F]
 *   바라보는 방향의 반대쪽으로 물러나면서 지나간 길에 화살비를 내림 (길 양옆 2m).
 *   - 화살비 피해: 공격력 50% + 구속 II, 엔티티마다 딱 한 번만 맞음
 *   - 화살은 주울 수 없고 4초 뒤 사라짐
 *   - 쿨타임 cool_ac 12초
 */
public class Ability19_Sniper implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(19, "left bow", "cooldown", 5.0, "저격 쿨타임 (cool_ab)");
    private static final Patch.Val SHOT_RATIO = Patch.of(19, "left bow", "shot_ratio", 0.7, "공격력 70%");
    private static final Patch.Val SHOT_RANGE = Patch.of(19, "left bow", "shot_range", 60.0, "저격 사거리");
    private static final Patch.Val RETREAT_COOLDOWN = Patch.of(19, "sit F", "retreat_cooldown", 12.0, "뒤뜰대기 쿨타임 (cool_ac)");
    private static final Patch.Val RETREAT_DISTANCE = Patch.of(19, "sit F", "retreat_distance", 8.0, "뒤로 물러나는 거리 (대략)");
    private static final Patch.Val RAIN_RATIO = Patch.of(19, "sit F", "rain_ratio", 0.5, "공격력 50%");
    private static final Patch.Val RAIN_TICKS = Patch.ofInt(19, "sit F", "rain_ticks", 14, "화살비를 내리는 시간 (물러나는 동안)");
    private static final Patch.Val ARROWS_PER_TICK = Patch.ofInt(19, "sit F", "arrows_per_tick", 3, "틱당 화살 수");
    private static final Patch.Val RAIN_HALF_WIDTH = Patch.of(19, "sit F", "rain_half_width", 2.0, "길 양옆 2m");
    private static final Patch.Val SLOW_TICKS = Patch.ofInt(19, "sit F", "slow_ticks", 3 * 20, "구속 II 3초");
    private static final Patch.Val ARROW_LIFETIME = Patch.ofInt(19, "sit F", "arrow_lifetime", 4 * 20, "화살 4초 뒤 제거");
    private static final Patch.Val MULTI_RATIO = Patch.of(19, "left bow", "multi_ratio", 0.5, "다중 발사 : 0.2초 뒤 추가타 = 50%");
    private static final Patch.Val MULTI_DELAY_TICKS = Patch.ofInt(19, "left bow", "multi_delay_ticks", 4, "다중 발사 : 0.2초 뒤");
    private static final Patch.Val MULTI_RAIN = Patch.of(19, "sit F", "multi_rain", 1.5, "다중 발사 : 화살비 화살 수 ×1.5");
    // ===== 여기까지 =====
    private static final double RETREAT_LIFT = 0.35;        // 물러날 때 살짝 뜨는 정도
    private static final double RAIN_HEIGHT = 7.0;          // 화살이 떨어지기 시작하는 높이

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey rainKey;   // 값 = 화살비 번호
    private int nextVolley = 0;
    /** 화살비 번호 → 이미 맞은 엔티티 */
    private final Map<Integer, Set<UUID>> volleyHits = new HashMap<>();

    public Ability19_Sniper(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.rainKey = new NamespacedKey(plugin, "ability19_rain");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 19;
    }

    @Override
    public String name() {
        return "저격";
    }

    // =========================================================================
    // 고유: 저격
    // =========================================================================

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        Material hand = AbilityUtil.mainHand(player).getType();
        if (hand != Material.BOW && hand != Material.CROSSBOW) return false;
        if (!manager.isReady(player, Cool.AB)) return true;
        manager.setCooldown(player, Cool.AB, COOLDOWN.d());
        AbilityUtil.useWear(player, null);
        snipe(player, SHOT_RATIO.d());
        if (AbilityUtil.multishot(player)) {               // 다중 발사 : 0.2초 뒤 그때 보는 쪽으로 50% 한 발 더
            UUID uuid = player.getUniqueId();
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                Player p = plugin.getServer().getPlayer(uuid);
                if (p != null && !p.isDead()) snipe(p, SHOT_RATIO.d() * MULTI_RATIO.d());
            }, MULTI_DELAY_TICKS.i());
        }
        return true;
    }

    /** 즉시 맞는 화살 한 발 (관통 = 뒤 대상까지) */
    private void snipe(Player player, double ratio) {
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection();
        World world = player.getWorld();
        double range = WaterShot.clip(world, eye.toVector(), dir, SHOT_RANGE.d());
        AbilityUtil.Pierce pc = new AbilityUtil.Pierce(player);
        Vector end;
        while (true) {
            RayTraceResult hit = world.rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, 0.2,
                    e -> AbilityUtil.canHit(player, e) && pc.fresh(e));
            end = hit != null ? hit.getHitPosition() : eye.toVector().add(dir.clone().multiply(range));
            if (hit == null || !(hit.getHitEntity() instanceof LivingEntity target)) break;
            AbilityUtil.abilityDamage(target, StatBridge.getBowAttack(player) * ratio * pc.mult(), player, AbilityUtil.Kind.HITSCAN);
            player.playSound(player.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.8f, 1.0f);
            if (!pc.after(target)) break;
        }

        // 탄도 이펙트
        double length = end.distance(eye.toVector());
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(0xFFF2B0), 0.7f);
        for (double d = 1.0; d < length; d += 0.4) {
            Vector p = eye.toVector().add(dir.clone().multiply(d));
            world.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0, dust);
        }
        world.spawnParticle(Particle.CRIT, end.toLocation(world), 12, 0.15, 0.15, 0.15, 0.2);
        world.playSound(eye, Sound.ENTITY_ARROW_SHOOT, 1.0f, 0.6f);
        world.playSound(eye, Sound.ITEM_CROSSBOW_SHOOT, 1.0f, 1.4f);
    }

    // =========================================================================
    // 보조: 뒤뜰대기
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (!manager.isReady(player, Cool.AC)) return true;
        manager.setCooldown(player, Cool.AC, RETREAT_COOLDOWN.d());

        Vector back = AbilityUtil.horizontalForward(player).multiply(-1);
        player.setVelocity(AbilityUtil.knockback(back, RETREAT_DISTANCE.d(), RETREAT_LIFT));
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1.0f, 0.5f);

        AbilityUtil.useWear(player, null);                  // 화살비 = 쓸 때 내구도 1 (2026-12-19)
        int volley = nextVolley++;
        volleyHits.put(volley, new HashSet<>());
        Vector side = AbilityUtil.horizontalRight(player);
        UUID uuid = player.getUniqueId();
        double perTick = ARROWS_PER_TICK.i() * (AbilityUtil.multishot(player) ? MULTI_RAIN.d() : 1);   // 다중 발사 : 화살 수 +50%

        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(uuid);
                if (p == null || t++ >= RAIN_TICKS.i()) {
                    cancel();
                    plugin.getServer().getScheduler().runTaskLater(plugin, () -> volleyHits.remove(volley), ARROW_LIFETIME.i() + 20L);
                    return;
                }
                Location at = p.getLocation();
                int n = (int) perTick + (Math.random() < perTick % 1 ? 1 : 0);
                for (int i = 0; i < n; i++) {
                    double offset = (Math.random() * 2 - 1) * RAIN_HALF_WIDTH.d();
                    Location from = at.clone().add(side.clone().multiply(offset)).add(
                            (Math.random() - 0.5) * 0.8, RAIN_HEIGHT, (Math.random() - 0.5) * 0.8);
                    Arrow arrow = p.getWorld().spawnArrow(from, new Vector(0, -1, 0), 1.6f, 4f);
                    arrow.setShooter(p);
                    arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                    arrow.getPersistentDataContainer().set(rainKey, PersistentDataType.INTEGER, volley);
                    arrow.setPersistent(false);
                    plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                        arrow.remove();
                    }, ARROW_LIFETIME.i());
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    /** 화살비: 엔티티마다 한 번만, 공격력 50% + 구속 II */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onRainHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Arrow arrow)) return;
        Integer volley = arrow.getPersistentDataContainer().get(rainKey, PersistentDataType.INTEGER);
        if (volley == null) return;
        Entity victim = event.getEntity();
        Set<UUID> hits = volleyHits.get(volley);
        if (!(arrow.getShooter() instanceof Player owner) || victim == owner || hits == null
                || !(victim instanceof LivingEntity living) || !hits.add(victim.getUniqueId())) {
            event.setCancelled(true);
            arrow.remove();
            return;
        }
        event.setDamage(StatBridge.getBowAttack(owner) * RAIN_RATIO.d());
        living.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, SLOW_TICKS.i(), 1));
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC);
        if (ab <= 0 && ac <= 0) return null;
        StringBuilder text = new StringBuilder();
        if (ab > 0) text.append("저격 ").append(Cool.format(ab)).append("s");
        if (ac > 0) text.append(ab > 0 ? "  |  " : "").append("뒤뜰대기 ").append(Cool.format(ac)).append("s");
        return Component.text(text.toString(), NamedTextColor.GRAY);
    }
}
