package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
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
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 25번 - 고유능력 : 음파공격   [공격: 우클릭 + F]  (워든의 음파 공격 이펙트)
 *   바라보는 방향으로 음파를 쏴서 경로 위의 엔티티 모두에게 공격력 250% + 상대 방어력 50% 만큼 피해.
 *   소리가 감지된 대상에게만 피해를 줄 수 있음. 사거리 15m, 벽에 막힘.
 *   - 쿨타임 cool_ab 15초
 *
 * 보조능력 : 나. 등장.   [유틸: 앉기 + F]
 *   조준점의 바닥(12번 토끼굴처럼 바닥만, 사거리 6m + 마법 4당 1m)을 정하고,
 *   주변 6m 안의 감지된 대상에게 실명 3초 → 1초 뒤 그 바닥으로 순간이동.
 *   - 쿨타임 cool_ac 20초
 *
 * 패시브 : 소리감지
 *   15m 안에서 소리를 낸 대상만 3초 동안 "감지됨" (머리 위에 표시, 나에게만 보임).
 *   소리 = 공격, 웅크리지 않고 땅 위를 걷기(양털·카펫 위 제외), 문·버튼 등 상호작용, 블록 부수기·설치,
 *          아이템 사용(먹기·활 등), 플레이어는 우클릭·F 도 포함.
 *   감지되지 않은 대상에게는 이 능력의 효과가 들어가지 않음. 근접 평타도 들어가지 않음 (활 등 원거리는 그대로).
 *   주변 15m 안에서 엔티티가 죽으면 체력 2(1칸) 회복.
 */
public class Ability25_SonicBoom implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(25, "right F", "cooldown", 15.0, "음파 쿨타임 (cool_ab)");
    private static final Patch.Val ATTACK_RATIO = Patch.of(25, "right F", "attack_ratio", 2.5, "공격력 250%");
    private static final Patch.Val ARMOR_RATIO = Patch.of(25, "right F", "armor_ratio", 0.5, "상대 방어력 50%");
    private static final Patch.Val BEAM_RANGE = Patch.of(25, "right F", "beam_range", 15.0, "음파 사거리");
    private static final Patch.Val BEAM_WIDTH = Patch.of(25, "right F", "beam_width", 0.8, "음파 굵기 (반지름)");
    private static final Patch.Val APPEAR_COOLDOWN = Patch.of(25, "sit F", "appear_cooldown", 20.0, "나.등장 쿨타임 (cool_ac)");
    private static final Patch.Val APPEAR_BASE = Patch.of(25, "sit F", "appear_base", 6.0, "나.등장 사거리");
    private static final Patch.Val APPEAR_PER_4AP = Patch.of(25, "sit F", "appear_per_4ap", 1.0, "마법 4당 +1m");
    private static final Patch.Val BLIND_RADIUS = Patch.of(25, "sit F", "blind_radius", 6.0, "실명 범위");
    private static final Patch.Val BLIND_TICKS = Patch.ofInt(25, "sit F", "blind_ticks", 60, "실명 3초");
    private static final Patch.Val APPEAR_DELAY = Patch.ofInt(25, "sit F", "appear_delay", 20, "1초 뒤 순간이동");
    private static final Patch.Val HEAR_RANGE = Patch.of(25, "passive", "hear_range", 15.0, "소리 감지 범위");
    private static final Patch.Val HEARD_MS = Patch.ofInt(25, "passive", "heard_ms", 3000, "감지 유지 시간");
    private static final Patch.Val DEATH_HEAL = Patch.of(25, "passive", "death_heal", 2.0, "주변 사망 시 회복량");
    // ===== 여기까지 =====
    private static final double MOVE_THRESHOLD = 0.08;      // 0.1초에 이만큼 이상 움직이면 걷는 소리

    private record Noise(Location at, long time) {}

    private final MinecraftCookieAbility plugin;
    /** 엔티티별 마지막으로 소리 낸 곳·시각 */
    private final Map<UUID, Noise> noises = new HashMap<>();
    /** 걷는 소리 판정용 이전 위치 */
    private final Map<UUID, Vector> lastPos = new HashMap<>();

    public Ability25_SonicBoom(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 25;
    }

    @Override
    public String name() {
        return "음파공격";
    }

    // =========================================================================
    // 소리 감지
    // =========================================================================

    private void noise(Entity entity) {
        if (entity == null) return;
        noises.put(entity.getUniqueId(), new Noise(entity.getLocation(), System.currentTimeMillis()));
    }

    /** owner 기준으로 감지된 대상인지 (최근 3초 안에, owner 15m 안에서 소리를 냄) */
    private boolean isHeard(Player owner, Entity target) {
        Noise n = noises.get(target.getUniqueId());
        if (n == null || System.currentTimeMillis() - n.time > HEARD_MS.l()) return false;
        return n.at.getWorld().equals(owner.getWorld()) && n.at.distance(owner.getLocation()) <= HEAR_RANGE.d();
    }

    /** 감지되지 않은 대상에게는 근접 평타가 들어가지 않음 (활·석궁 등 투사체는 공격자가 화살이라 해당 없음) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMeleeUnheard(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p)) return;
        if (AbilityUtil.isDealingAbilityDamage()) return;
        var cause = event.getCause();
        if (cause != org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK
                && cause != org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) return;
        if (plugin.getAbilityManager().getAbility(p) != this) return;
        if (isHeard(p, event.getEntity())) return;
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onAttackNoise(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        if (damager instanceof Projectile p && p.getShooter() instanceof Entity shooter) damager = shooter;
        noise(damager);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteractNoise(PlayerInteractEvent event) {
        noise(event.getPlayer()); // 우클릭·좌클릭·문·버튼·압력판 등
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteractEntityNoise(PlayerInteractEntityEvent event) {
        noise(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwapNoise(PlayerSwapHandItemsEvent event) {
        noise(event.getPlayer()); // F
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreakNoise(BlockBreakEvent event) {
        noise(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlaceNoise(BlockPlaceEvent event) {
        noise(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsumeNoise(PlayerItemConsumeEvent event) {
        noise(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLaunchNoise(ProjectileLaunchEvent event) {
        if (event.getEntity().getShooter() instanceof Entity shooter) noise(shooter);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        noises.remove(event.getPlayer().getUniqueId());
        lastPos.remove(event.getPlayer().getUniqueId());
    }

    /** 주변에서 엔티티가 죽으면 회복 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        Location at = event.getEntity().getLocation();
        noises.remove(event.getEntity().getUniqueId());
        lastPos.remove(event.getEntity().getUniqueId());
        for (Player p : at.getWorld().getPlayers()) {
            if (p == event.getEntity() || p.isDead() || plugin.getAbilityManager().getAbility(p) != this) continue;
            if (p.getLocation().distance(at) > HEAR_RANGE.d()) continue;
            p.heal(DEATH_HEAL.d());
            p.spawnParticle(Particle.SCULK_SOUL, p.getLocation().add(0, 1, 0), 5, 0.3, 0.5, 0.3, 0.02);
        }
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    /** 0.1초마다: 주변 엔티티의 걷는 소리 감지 + 감지된 대상 표시 */
    @Override
    public void onTick(Player owner, AbilityManager manager) {
        for (LivingEntity e : owner.getWorld().getNearbyLivingEntities(owner.getLocation(), HEAR_RANGE.d())) {
            if (e == owner || e instanceof Mannequin) continue;
            Vector now = e.getLocation().toVector();
            Vector before = lastPos.put(e.getUniqueId(), now);
            if (before != null && isWalkingNoise(e, before, now)) noise(e);
            if (isHeard(owner, e)) {
                owner.spawnParticle(Particle.SCULK_CHARGE_POP, e.getLocation().add(0, e.getHeight() + 0.4, 0),
                        2, 0.15, 0.05, 0.15, 0);
            }
        }
        // 오래된 기록 정리
        if (noises.size() > 500 || lastPos.size() > 2000) {
            long cutoff = System.currentTimeMillis() - HEARD_MS.l();
            noises.values().removeIf(n -> n.time < cutoff);
            Iterator<UUID> it = lastPos.keySet().iterator();
            while (it.hasNext()) if (plugin.getServer().getEntity(it.next()) == null) it.remove();
        }
    }

    private static boolean isWalkingNoise(LivingEntity e, Vector before, Vector now) {
        double dx = now.getX() - before.getX(), dz = now.getZ() - before.getZ();
        if (dx * dx + dz * dz < MOVE_THRESHOLD * MOVE_THRESHOLD) return false;
        if (!e.isOnGround()) return false;
        if (e instanceof Player p && p.isSneaking()) return false;
        Block feet = e.getLocation().getBlock();
        Block below = e.getLocation().subtract(0, 0.05, 0).getBlock();
        return !isQuiet(feet.getType()) && !isQuiet(below.getType());
    }

    private static boolean isQuiet(Material m) {
        String n = m.name();
        return n.endsWith("_WOOL") || n.endsWith("_CARPET");
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (AbilityUtil.isUtilCombo(player)) {
            appear(player, manager);
            return true;
        }
        if (!AbilityUtil.isAttackCombo(manager, player)) return false;
        if (!manager.isReady(player, Cool.AB)) return true;
        manager.setCooldown(player, Cool.AB, COOLDOWN.d());
        sonicBoom(player);
        return true;
    }

    // =========================================================================
    // 고유: 음파
    // =========================================================================

    private void sonicBoom(Player owner) {
        Location eye = owner.getEyeLocation();
        beam(owner, eye, eye.getDirection(), AbilityUtil.multishot(owner) ? 1 : 0, new java.util.HashSet<>());   // 다중 발사 : 벽에 1번 튕김 (사거리 다시)
        owner.getWorld().playSound(eye, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.5f, 1.0f);
    }

    private void beam(Player owner, Location eye, Vector dir, int bounces, java.util.Set<UUID> hit) {
        World world = owner.getWorld();
        double range = WaterShot.clip(world, eye.toVector(), dir, BEAM_RANGE.d());
        RayTraceResult wall = world.rayTraceBlocks(eye, dir, range, FluidCollisionMode.NEVER, true);
        double length = wall != null ? wall.getHitPosition().distance(eye.toVector()) : range;
        Vector from = eye.toVector();
        Vector to = from.clone().add(dir.clone().multiply(length));

        for (double d = 1.0; d <= length; d += 1.0) {
            Vector p = from.clone().add(dir.clone().multiply(d));
            world.spawnParticle(Particle.SONIC_BOOM, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0);
        }

        double attack = StatBridge.getAttackDamage(owner) * ATTACK_RATIO.d();
        Vector mid = from.clone().add(to).multiply(0.5);
        for (LivingEntity e : world.getNearbyLivingEntities(mid.toLocation(world), length / 2 + 2)) {
            if (!AbilityUtil.canHit(owner, e)) continue;
            if (AbilityUtil.distanceToSegment(from, to, e) > BEAM_WIDTH.d()) continue;
            if (!isHeard(owner, e)) continue; // 감지되지 않은 대상은 피해 없음
            if (!hit.add(e.getUniqueId())) continue;   // 튕겨도 대상마다 한 번
            AttributeInstance armor = e.getAttribute(Attribute.ARMOR);
            double bonus = armor == null ? 0 : armor.getValue() * ARMOR_RATIO.d();
            AbilityUtil.abilityDamage(e, attack + bonus, owner);
        }
        if (bounces > 0 && wall != null && wall.getHitBlockFace() != null) {   // 벽에 튕김
            Vector n = wall.getHitBlockFace().getDirection();
            Vector r = dir.clone().subtract(n.clone().multiply(2 * dir.dot(n))).normalize();
            Location at = to.toLocation(world).add(n.clone().multiply(0.1));
            world.playSound(at, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.0f, 1.3f);
            beam(owner, at, r, bounces - 1, hit);
        }
    }

    // =========================================================================
    // 보조: 나. 등장.
    // =========================================================================

    private void appear(Player player, AbilityManager manager) {
        if (!manager.isReady(player, Cool.AC)) return;
        double range = APPEAR_BASE.d() + Math.floor(StatBridge.getMagic(player) / 4) * APPEAR_PER_4AP.d();
        Location target = AbilityUtil.findFloor(player, range);
        if (target == null) {
            manager.flashError(player, "바닥 지정 불가");
            return;
        }
        manager.setCooldown(player, Cool.AC, APPEAR_COOLDOWN.d());

        World world = player.getWorld();
        for (LivingEntity e : world.getNearbyLivingEntities(player.getLocation(), BLIND_RADIUS.d())) {
            if (!AbilityUtil.canHit(player, e) || !isHeard(player, e)) continue;
            e.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, BLIND_TICKS.i(), 0));
            e.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, BLIND_TICKS.i(), 0));
        }
        world.playSound(player.getLocation(), Sound.ENTITY_WARDEN_EMERGE, 0.8f, 1.4f);
        world.spawnParticle(Particle.SCULK_SOUL, player.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0.02);
        AbilityUtil.ring(target, 0.8, new Particle.DustOptions(org.bukkit.Color.fromRGB(0x0F5E6B), 1.2f), 16);

        UUID uuid = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Player p = plugin.getServer().getPlayer(uuid);
            if (p == null || p.isDead() || !p.getWorld().equals(target.getWorld())) return;
            Location to = target.clone();
            to.setYaw(p.getLocation().getYaw());
            to.setPitch(p.getLocation().getPitch());
            p.teleport(to);
            p.setFallDistance(0);
            p.getWorld().playSound(to, Sound.ENTITY_WARDEN_DIG, 1.0f, 1.2f);
            p.getWorld().spawnParticle(Particle.SCULK_SOUL, to.clone().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0.02);
        }, APPEAR_DELAY.i());
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC);
        if (ab <= 0 && ac <= 0) return null;
        StringBuilder text = new StringBuilder();
        if (ab > 0) text.append("음파 ").append(Cool.format(ab)).append("s");
        if (ac > 0) text.append(ab > 0 ? "  |  " : "").append("나. 등장. ").append(Cool.format(ac)).append("s");
        return Component.text(text.toString(), NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        noises.remove(uuid);
        lastPos.remove(uuid);
    }
}
