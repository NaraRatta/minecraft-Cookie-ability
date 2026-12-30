package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 30번 - 라이오슬리
 *   패시브 : 기본공격(직접 타격)이 맞으면 내 체력이 1 줄어듦 (최대 체력의 50% 아래로는 안 줄어듦).
 *            체력이 줄어든 타격은 피해 +20%. 무기를 들고 때려도 무기 공격력·인챈트는 적용되지 않음 (맨손 공격력 기준)
 *   액티브 : [Q] 인벤토리를 열지 않은 상태에서는 Q 로 아이템을 버릴 수 없음 (인벤토리 창에서 버리는 건 가능)
 *            대신 Q → 어퍼컷: 내 앞 2m, 좌우 0.5m 안의 적과 나를 9m 위로 띄움. 피해 = 공격력 300%.
 *                  피해를 주면 최대 체력의 30% 회복
 *            3초 안에 Q 한 번 더 → 바라보는 방향의 바닥(최대 200m)으로 일직선으로 날아가 내리찍음.
 *                  아래로 5도 이상 내려다봐야 바닥을 찾음. 벽을 조준하면 그 아래 1m 안에 바닥이 있으면 그곳으로.
 *                  바닥을 못 찾으면(벽·천장·허공) 안내만 뜨고 능력은 유지됨 → 3초 안에 바닥을 조준해서 다시 Q
 *                  마지막으로 바라본 방향으로 부채꼴(35도, 6m) 안의 적에게 공격력 80% + 구속 II 2초
 *            쿨타임 13초 (기술가속 영향 없음)
 *   💡 손에 아무것도 없으면 Q 를 눌러도 서버에 신호가 오지 않아서 발동하지 않습니다.
 */
public class Ability30_Wriothesley implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val DRAIN_PER_HIT = Patch.of(30, "passive", "drain_per_hit", 1.0, "타격 시 내 체력 감소");
    private static final Patch.Val DRAIN_FLOOR = Patch.of(30, "passive", "drain_floor", 0.5, "최대 체력의 50% 아래로는 안 줄어듦");
    private static final Patch.Val DRAIN_BONUS = Patch.of(30, "passive", "drain_bonus", 0.2, "체력이 줄어든 타격 피해 +20%");
    private static final Patch.Val COOLDOWN = Patch.of(30, "Q uppercut", "cooldown", 13.0, "쿨타임 (기술가속 무시)");
    private static final Patch.Val UPPER_RATIO = Patch.of(30, "Q uppercut", "upper_ratio", 3.0, "어퍼컷 피해 = 공격력 300%");
    private static final Patch.Val UPPER_HEAL = Patch.of(30, "Q uppercut", "upper_heal", 0.3, "피해를 주면 최대 체력 30% 회복");
    private static final Patch.Val UPPER_RANGE = Patch.of(30, "Q uppercut", "upper_range", 2.0, "어퍼컷 앞쪽 거리");
    private static final Patch.Val UPPER_HALF_WIDTH = Patch.of(30, "Q uppercut", "upper_half_width", 0.5, "어퍼컷 좌우 폭");
    private static final Patch.Val UPPER_HEIGHT = Patch.of(30, "Q uppercut", "upper_height", 9.0, "띄우는 높이");
    private static final Patch.Val FOLLOW_WINDOW_MS = Patch.ofInt(30, "Q slam", "follow_window_ms", 3000, "내리찍기 입력 가능 시간");
    private static final Patch.Val SLAM_RATIO = Patch.of(30, "Q slam", "slam_ratio", 0.8, "내리찍기 피해 = 공격력 80%");
    private static final Patch.Val SLAM_RANGE = Patch.of(30, "Q slam", "slam_range", 200.0, "바닥 찾는 최대 거리");
    private static final Patch.Val SLAM_SPEED = Patch.of(30, "Q slam", "slam_speed", 1.6, "내리찍으러 날아가는 속도 (블록/틱)");
    private static final Patch.Val CONE_DEGREES = Patch.of(30, "Q slam", "cone_degrees", 35.0, "부채꼴 각도");
    private static final Patch.Val CONE_RADIUS = Patch.of(30, "Q slam", "cone_radius", 6.0, "부채꼴 반지름");
    private static final Patch.Val SLAM_SLOW_TICKS = Patch.ofInt(30, "Q slam", "slam_slow_ticks", 40, "구속 II 2초");
    // ===== 여기까지 =====
    private static final double MIN_DOWN_PITCH = 5.0;       // 아래로 이 각도 이상 내려다봐야 바닥을 찾음
    private static final double WALL_FLOOR_DEPTH = 1.0;     // 벽을 조준했을 때 그 아래 바닥을 찾는 깊이
    private static final long GUI_DROP_WINDOW_MS = 100;     // 인벤토리 클릭 직후의 버리기는 창에서 버린 것으로 봄

    private final MinecraftCookieAbility plugin;
    /** 인벤토리 창을 마지막으로 조작한 시각 */
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();
    /** 어퍼컷 후 내리찍기 가능 시간 */
    private final Map<UUID, Long> followUntil = new HashMap<>();
    /** 내리찍으러 날아가는 중 */
    private final Set<UUID> slamming = new HashSet<>();
    private final Set<UUID> noFall = new HashSet<>();

    public Ability30_Wriothesley(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 30;
    }

    @Override
    public String name() {
        return "라이오슬리";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // 패시브: 체력을 깎아 더 세게
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMelee(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p) || event.getEntity() == p) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK || AbilityUtil.isDealingAbilityDamage()) return;
        if (!owns(p)) return;

        // 무기 효과 없이 맨손 공격력 기준 (공격 쿨타임 충전 정도·치명타 비율은 유지)
        double full = Math.max(0.01, StatBridge.getAttackDamage(p));
        double scale = Math.max(0.2, Math.min(1.5, event.getDamage() / full));
        double damage = StatBridge.getPureAttack(p) * scale;

        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        double maxHp = max == null ? 20 : max.getValue();
        if (p.getHealth() - DRAIN_PER_HIT.d() >= maxHp * DRAIN_FLOOR.d()) {
            p.setHealth(p.getHealth() - DRAIN_PER_HIT.d());
            damage *= 1 + DRAIN_BONUS.d();
            p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1, 0), 4, 0.2, 0.3, 0.2, 0,
                    new Particle.DustOptions(org.bukkit.Color.fromRGB(0x7FD3FF), 0.9f));
        }
        event.setDamage(damage);
    }

    // =========================================================================
    // Q 감지 (인벤토리 창에서 버린 것은 제외)
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvClick(InventoryClickEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvDrag(InventoryDragEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCreative(InventoryCreativeEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        long now = System.currentTimeMillis();
        if (now - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return; // 창에서 버림 → 허용
        event.setCancelled(true); // Q 로는 버릴 수 없음
        onQ(p, plugin.getAbilityManager());
    }

    private void onQ(Player p, AbilityManager manager) {
        UUID uuid = p.getUniqueId();
        if (slamming.contains(uuid)) return;
        Long window = followUntil.get(uuid);
        if (window != null && window > System.currentTimeMillis()) {
            Vector target = findSlamFloor(p);
            if (target == null) {
                // 실패해도 능력은 유지 (남은 시간 안에 바닥을 다시 조준해서 Q)
                manager.flashError(p, "바닥이 감지되지 않습니다");
                return;
            }
            followUntil.remove(uuid);
            slam(p, target);
            return;
        }
        if (!manager.isReady(p, Cool.AB)) return;
        uppercut(p, manager);
    }

    // =========================================================================
    // 어퍼컷
    // =========================================================================

    private void uppercut(Player p, AbilityManager manager) {
        World world = p.getWorld();
        Vector forward = AbilityUtil.horizontalForward(p);
        Vector right = AbilityUtil.horizontalRight(p);
        Vector origin = p.getLocation().toVector();
        double damage = StatBridge.getAttackDamage(p) * UPPER_RATIO.d();
        double launch = AbilityUtil.upwardSpeedForHeight(UPPER_HEIGHT.d());
        boolean hitAny = false;

        for (LivingEntity e : world.getNearbyLivingEntities(p.getLocation(), UPPER_RANGE.d() + 1.5)) {
            if (!AbilityUtil.canHit(p, e)) continue;
            Vector rel = e.getLocation().toVector().subtract(origin);
            double ahead = rel.dot(forward), side = Math.abs(rel.dot(right));
            if (ahead < 0 || ahead > UPPER_RANGE.d() + e.getWidth() / 2) continue;
            if (side > UPPER_HALF_WIDTH.d() + e.getWidth() / 2) continue;
            if (Math.abs(rel.getY()) > 2.5) continue;
            e.setNoDamageTicks(0);
            try (var look = DamageLook.special(p)) {
                AbilityUtil.abilityDamage(e, damage, p);
            }
            Vector v = e.getVelocity();
            v.setY(launch);
            Cc.push(e, Cc.Type.LAUNCH, v);
            hitAny = true;
        }
        Vector mine = p.getVelocity();
        mine.setY(launch);
        p.setVelocity(mine);
        noFall.add(p.getUniqueId());

        if (hitAny) {
            AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
            p.heal((max == null ? 20 : max.getValue()) * UPPER_HEAL.d());
            world.spawnParticle(Particle.HEART, p.getLocation().add(0, 2, 0), 3, 0.3, 0.2, 0.3, 0);
        }
        world.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.2f, 0.8f);
        world.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.6f, 1.6f);
        world.spawnParticle(Particle.SNOWFLAKE, p.getLocation().add(forward).add(0, 1, 0), 25, 0.4, 0.8, 0.4, 0.05);

        UUID uuid = p.getUniqueId();
        followUntil.put(uuid, System.currentTimeMillis() + FOLLOW_WINDOW_MS.l());
        // 3초 동안 내리찍지 않으면 쿨타임
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Long w = followUntil.get(uuid);
            if (w != null && w <= System.currentTimeMillis()) {
                followUntil.remove(uuid);
                Player q = plugin.getServer().getPlayer(uuid);
                if (q != null) plugin.getAbilityManager().set(q, Cool.AB, COOLDOWN.d()); // 기술가속 무시
            }
        }, FOLLOW_WINDOW_MS.l() / 50 + 1);
        manager.showActionBar(p);
    }

    // =========================================================================
    // 내리찍기
    // =========================================================================

    /** 바라보는 방향의 바닥 지점. 벽을 맞히면 그 앞쪽 1m 아래까지 바닥을 찾음. 없으면 null */
    private static Vector findSlamFloor(Player p) {
        if (p.getLocation().getPitch() < MIN_DOWN_PITCH) return null; // 충분히 아래를 보지 않음
        World world = p.getWorld();
        RayTraceResult r = world.rayTraceBlocks(p.getEyeLocation(), p.getEyeLocation().getDirection(), SLAM_RANGE.d(),
                FluidCollisionMode.NEVER, true);
        if (r == null || r.getHitBlockFace() == null) return null;
        if (r.getHitBlockFace() == BlockFace.UP) return r.getHitPosition();
        if (r.getHitBlockFace() == BlockFace.DOWN) return null; // 천장
        // 벽: 벽 바로 앞에서 1m 아래까지 바닥 찾기
        Vector front = r.getHitPosition().add(r.getHitBlockFace().getDirection().multiply(0.35));
        RayTraceResult down = world.rayTraceBlocks(front.toLocation(world), new Vector(0, -1, 0), WALL_FLOOR_DEPTH + 0.05,
                FluidCollisionMode.NEVER, true);
        if (down == null || down.getHitBlockFace() != BlockFace.UP) return null;
        return down.getHitPosition();
    }

    private void slam(Player p, Vector target) {
        World world = p.getWorld();
        UUID uuid = p.getUniqueId();
        slamming.add(uuid);
        noFall.add(uuid);
        world.playSound(p.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 1.0f, 0.7f);

        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || !q.getWorld().equals(world)) {
                    slamming.remove(uuid);
                    cancel();
                    return;
                }
                Vector to = target.clone().subtract(q.getLocation().toVector());
                double dist = to.length();
                if (dist <= SLAM_SPEED.d() * 1.2 || ++t > 60) {
                    Location land = target.toLocation(world);
                    land.setYaw(q.getLocation().getYaw());
                    land.setPitch(q.getLocation().getPitch());
                    q.teleport(land);
                    q.setVelocity(new Vector());
                    q.setFallDistance(0);
                    cancel();
                    impact(q);
                    return;
                }
                // 매 틱 속도를 주어 부드럽게 날아감 (순간이동처럼 끊기지 않게)
                q.setVelocity(to.normalize().multiply(SLAM_SPEED.d()));
                q.setFallDistance(0);
                world.spawnParticle(Particle.SNOWFLAKE, q.getLocation().add(0, 1, 0), 3, 0.2, 0.3, 0.2, 0.01);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void impact(Player p) {
        UUID uuid = p.getUniqueId();
        slamming.remove(uuid);
        World world = p.getWorld();
        Location at = p.getLocation();
        Vector facing = AbilityUtil.horizontalForward(p); // 마지막으로 바라본 방향
        double half = Math.toRadians(CONE_DEGREES.d() / 2);
        double damage = StatBridge.getAttackDamage(p) * SLAM_RATIO.d();

        for (LivingEntity e : world.getNearbyLivingEntities(at, CONE_RADIUS.d() + 1, 3, CONE_RADIUS.d() + 1)) {
            if (!AbilityUtil.canHit(p, e)) continue;
            Vector rel = e.getLocation().toVector().subtract(at.toVector()).setY(0);
            double dist = rel.length();
            if (dist > CONE_RADIUS.d() + e.getWidth() / 2) continue;
            if (dist > 0.5 && facing.angle(rel) > half) continue;
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, damage, p);
            e.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, SLAM_SLOW_TICKS.i(), 1));
        }

        // 부채꼴 이펙트
        for (double r = 1; r <= CONE_RADIUS.d(); r += 1) {
            for (double a = -half; a <= half + 1e-6; a += half / 3) {
                double cos = Math.cos(a), sin = Math.sin(a);
                double dx = facing.getX() * cos - facing.getZ() * sin;
                double dz = facing.getX() * sin + facing.getZ() * cos;
                world.spawnParticle(Particle.SNOWFLAKE, at.getX() + dx * r, at.getY() + 0.2, at.getZ() + dz * r, 2, 0.1, 0.05, 0.1, 0.02);
            }
        }
        world.spawnParticle(Particle.EXPLOSION, at.clone().add(facing.clone().multiply(2)), 1);
        world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.4f);
        world.playSound(at, Sound.BLOCK_GLASS_BREAK, 1.0f, 0.8f);
        plugin.getAbilityManager().set(p, Cool.AB, COOLDOWN.d()); // 기술가속 무시
    }

    /** 어퍼컷·내리찍기로 생긴 낙하 피해 무시 (한 번) */
    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        if (noFall.remove(event.getEntity().getUniqueId())) event.setCancelled(true);
    }

    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        Long w = followUntil.get(player.getUniqueId());
        if (w != null && w > System.currentTimeMillis()) manager.showActionBar(player);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Long w = followUntil.get(player.getUniqueId());
        long now = System.currentTimeMillis();
        if (w != null && w > now) {
            return Component.text("Q: 내리찍기 " + Cool.format((w - now) / 1000.0) + "s", NamedTextColor.AQUA);
        }
        double ab = manager.get(player, Cool.AB);
        if (ab <= 0) return null;
        return Component.text("어퍼컷 " + Cool.format(ab) + "s", NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        followUntil.remove(uuid);
        slamming.remove(uuid);
        noFall.remove(uuid);
        lastInventoryClick.remove(uuid);
    }
}
