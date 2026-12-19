package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 24번 - 고유능력 : 취킨   [공격: 우클릭 + F]
 *   몸이 잠시 작아지고 닭을 타고 날아다님. 지속시간 5초 + 마법 1당 0.1초.
 *   - 앞뒤좌우 이동키로 조종, 점프 = 위로, 앉기 = 아래로
 *   - 달리기 키 : 누르고 있는 이동키 방향으로 7m 대시 (아무 키도 안 누르면 앞으로)
 *   - 닭의 체력 = 마법의 50% (닭이 죽으면 바로 내려옴)
 *   - 좌클릭 : 달걀 산탄 발사. 기본 3개 + 마법 15당 1개 (최대 10개), 3m 거리에서 약 0.7블록 퍼짐.
 *              달걀 1발 피해 = 공격력 20%. 발사 간격 = 공격 속도 간격의 3배
 *              10개를 넘는 만큼(마법 15당) 달걀에서 병아리가 부화할 확률 +10%.
 *              병아리는 달걀에 맞았던 적을 쫓아가 자폭 (피해 = 공격력 20%), 병아리 체력 = 마법의 5%
 *   - 끝나면 쿨타임 cool_ab 25초
 */
public class Ability24_Chicken implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(24, "right F", "cooldown", 20.0, "쿨타임 (cool_ab) — 2026-12-04 메모 : 25 → 20초");
    private static final Patch.Val BASE_DURATION = Patch.of(24, "right F", "base_duration", 5.0, "타고 있는 시간");
    private static final Patch.Val DURATION_PER_AP = Patch.of(24, "right F", "duration_per_ap", 0.1, "마법 1당 +0.1초");
    private static final Patch.Val MOUNT_HEALTH_RATIO = Patch.of(24, "right F", "mount_health_ratio", 0.5, "닭 체력 = 마법 × 50%");
    private static final Patch.Val FLY_SPEED = Patch.of(24, "riding move", "fly_speed", 0.55, "비행 속도 (블록/틱)");
    private static final Patch.Val DASH_DISTANCE = Patch.of(24, "riding move", "dash_distance", 7.0, "대시 거리");
    private static final Patch.Val DASH_INTERVAL_MS = Patch.ofInt(24, "riding move", "dash_interval_ms", 1000, "대시 최소 간격");
    private static final Patch.Val EGG_DAMAGE_RATIO = Patch.of(24, "riding left", "egg_damage_ratio", 0.2, "달걀 1발 = 공격력 20%");
    private static final Patch.Val FIRE_DELAY_MULTIPLIER = Patch.of(24, "riding left", "fire_delay_multiplier", 3.0, "발사 간격 = 공격 속도 간격 × 3");
    private static final Patch.Val BASE_EGGS = Patch.ofInt(24, "riding left", "base_eggs", 3, "기본 달걀 수");
    private static final Patch.Val EGGS_PER_AP = Patch.ofInt(24, "riding left", "eggs_per_ap", 15, "마법 15당 +1개");
    private static final Patch.Val MAX_EGGS = Patch.ofInt(24, "riding left", "max_eggs", 10, "최대 달걀 수");
    private static final Patch.Val HATCH_PER_EXTRA = Patch.of(24, "riding left", "hatch_per_extra", 0.10, "10개를 넘는 1개분마다 부화 확률 +10%");
    private static final Patch.Val CHICK_DAMAGE_RATIO = Patch.of(24, "chick", "chick_damage_ratio", 0.2, "병아리 자폭 = 공격력 20%");
    private static final Patch.Val CHICK_HEALTH_RATIO = Patch.of(24, "chick", "chick_health_ratio", 0.05, "병아리 체력 = 마법 × 5%");
    private static final Patch.Val CHICK_BLAST_RADIUS = Patch.of(24, "chick", "chick_blast_radius", 1.5, "병아리 자폭 반지름 (블록)");
    private static final Patch.Val CHICK_LIFETIME_TICKS = Patch.ofInt(24, "chick", "chick_lifetime_ticks", 8 * 20, "병아리 최대 8초");
    // ===== 여기까지 =====
    private static final double SCALE = -0.5;               // 몸 크기 50% 로
    private static final double RISE_SPEED = 0.35;          // 올라가는 속도
    private static final double SINK_SPEED = -0.35;         // 내려가는 속도
    private static final double IDLE_FALL = -0.04;          // 아무것도 안 누를 때 천천히 내려감
    private static final int DASH_TICKS = 5;                // 대시에 걸리는 틱
    private static final double SPREAD = 0.7 / 3.0;         // 3m 에서 0.7블록 퍼짐 (방향 벡터 기준)
    private static final double EGG_SPEED = 1.6;

    private static final class Ride {
        Chicken chicken;
        long until;
        long lastShot;
        long lastDash;
        boolean sprintWasDown;
        int dashTicks;
        Vector dashDir;
        BukkitRunnable task;
        /** 달걀에 맞은 적 (병아리가 쫓아갈 대상) */
        final Set<UUID> eggHits = new LinkedHashSet<>();
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey scaleKey;
    private final NamespacedKey chickKey;   // 병아리 표시 (값 = 주인 UUID)
    private final Map<UUID, Ride> rides = new HashMap<>();

    public Ability24_Chicken(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.scaleKey = new NamespacedKey(plugin, "ability24_scale");
        this.chickKey = new NamespacedKey(plugin, "ability24_chick");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 24;
    }

    @Override
    public String name() {
        return "취킨";
    }

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isAttackCombo(manager, player)) return false;
        if (rides.containsKey(player.getUniqueId()) || !manager.isReady(player, Cool.AB)) return true;
        if (player.isInsideVehicle()) {
            manager.flashError(player, "이미 무언가를 타고 있습니다");
            return true;
        }
        start(player);
        return true;
    }

    // =========================================================================
    // 시작 · 조종
    // =========================================================================

    private void start(Player player) {
        UUID uuid = player.getUniqueId();
        double ap = StatBridge.getMagic(player);
        Ride ride = new Ride();
        ride.until = System.currentTimeMillis() + (long) ((BASE_DURATION.d() + ap * DURATION_PER_AP.d()) * 1000);
        double health = Math.max(1.0, ap * MOUNT_HEALTH_RATIO.d());
        ride.chicken = player.getWorld().spawn(player.getLocation(), Chicken.class, c -> {
            AbilityUtil.own(c, player);
            c.setPersistent(false);
            c.setAware(false);          // 스스로 돌아다니지 않음 (움직임은 직접 조종)
            c.setEggLayTime(Integer.MAX_VALUE);
            c.setAdult();
            setMaxHealth(c, health);
            c.getPersistentDataContainer().set(chickKey, PersistentDataType.STRING, uuid.toString());
        });
        AttributeInstance scale = player.getAttribute(Attribute.SCALE);
        if (scale != null) {
            removeScale(scale);
            scale.addModifier(new AttributeModifier(scaleKey, SCALE, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
        ride.chicken.addPassenger(player);
        rides.put(uuid, ride);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_CHICKEN_AMBIENT, 1.2f, 0.8f);
        player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 15, 0.4, 0.3, 0.4, 0.02);

        ride.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(uuid);
                if (p == null || !ride.chicken.isValid() || ride.chicken.isDead()
                        || System.currentTimeMillis() >= ride.until) {
                    end(uuid, true);
                    return;
                }
                steer(p, ride);
                plugin.getAbilityManager().showActionBar(p);
            }
        };
        ride.task.runTaskTimer(plugin, 1L, 1L);
    }

    private static void setMaxHealth(LivingEntity e, double health) {
        AttributeInstance max = e.getAttribute(Attribute.MAX_HEALTH);
        if (max != null) max.setBaseValue(health);
        e.setHealth(health);
    }

    private void steer(Player p, Ride ride) {
        Input input = p.getCurrentInput();
        Vector forward = AbilityUtil.horizontalForward(p);
        Vector right = AbilityUtil.horizontalRight(p);
        Vector move = new Vector();
        if (input.isForward()) move.add(forward);
        if (input.isBackward()) move.subtract(forward);
        if (input.isRight()) move.add(right);
        if (input.isLeft()) move.subtract(right);

        // 달리기 키를 새로 누르면 → 누르고 있는 방향으로 7m 대시
        long now = System.currentTimeMillis();
        boolean sprint = input.isSprint();
        if (sprint && !ride.sprintWasDown && ride.dashTicks <= 0 && now - ride.lastDash >= DASH_INTERVAL_MS.l()) {
            ride.lastDash = now;
            ride.dashTicks = DASH_TICKS;
            ride.dashDir = move.lengthSquared() > 0 ? move.clone().normalize() : forward.clone();
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PHANTOM_FLAP, 1.0f, 1.6f);
            p.getWorld().spawnParticle(Particle.CLOUD, ride.chicken.getLocation(), 10, 0.3, 0.2, 0.3, 0.05);
        }
        ride.sprintWasDown = sprint;

        Vector velocity;
        if (ride.dashTicks > 0) {
            ride.dashTicks--;
            velocity = ride.dashDir.clone().multiply(DASH_DISTANCE.d() / DASH_TICKS);
        } else {
            if (move.lengthSquared() > 0) move.normalize().multiply(FLY_SPEED.d());
            move.setY(input.isJump() ? RISE_SPEED : input.isSneak() ? SINK_SPEED : IDLE_FALL);
            velocity = move;
        }
        ride.chicken.setVelocity(velocity);
        ride.chicken.setRotation(p.getLocation().getYaw(), 0);
        ride.chicken.setFallDistance(0);
        if (Math.random() < 0.3) {
            p.getWorld().spawnParticle(Particle.CLOUD, ride.chicken.getLocation(), 1, 0.2, 0.1, 0.2, 0);
        }
    }

    // =========================================================================
    // 좌클릭: 달걀 산탄
    // =========================================================================

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        Ride ride = rides.get(player.getUniqueId());
        if (ride == null) return false;
        long now = System.currentTimeMillis();
        double attackSpeed = AbilityUtil.weaponAttackSpeed(player);      // 공통 기준 (2026-12-01)
        long interval = (long) (1000 / attackSpeed * FIRE_DELAY_MULTIPLIER.d());
        if (now - ride.lastShot < interval) return true;
        ride.lastShot = now;

        int total = BASE_EGGS.i() + (int) Math.floor(StatBridge.getMagic(player) / EGGS_PER_AP.i());
        int eggs = Math.min(MAX_EGGS.i(), total) + (AbilityUtil.multishot(player) ? 2 : 0);   // 다중 발사 : 산탄 +2
        double hatchChance = Math.min(1.0, Math.max(0, total - MAX_EGGS.i()) * HATCH_PER_EXTRA.d());

        Vector look = player.getEyeLocation().getDirection();
        Vector right = AbilityUtil.horizontalRight(player);
        Vector up = right.clone().crossProduct(look).normalize();
        AbilityUtil.useWear(player, null);
        for (int i = 0; i < eggs; i++) {
            // 원 안에서 고르게 흩어지도록
            double r = Math.sqrt(Math.random()) * SPREAD;
            double a = Math.random() * Math.PI * 2;
            Vector dir = look.clone().add(right.clone().multiply(Math.cos(a) * r)).add(up.clone().multiply(Math.sin(a) * r))
                    .normalize();
            Snowball egg = player.launchProjectile(Snowball.class, dir.multiply(EGG_SPEED));
            egg.setItem(new ItemStack(Material.EGG));
            if (Math.random() < hatchChance) {
                egg.getPersistentDataContainer().set(chickKey, PersistentDataType.STRING, "hatch");
            }
            plugin.getAbilityManager().tagProjectile(egg, this);
        }
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_EGG_THROW, 1.0f, 0.8f);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_CHICKEN_HURT, 0.6f, 1.6f);
        return true;
    }

    @Override
    public void onProjectileHit(Player shooter, ProjectileHitEvent event, AbilityManager manager) {
        Ride ride = rides.get(shooter.getUniqueId());
        Location at = event.getEntity().getLocation();
        if (event.getHitEntity() instanceof LivingEntity target && target != shooter && !isOwnChicken(target, shooter)) {
            target.setNoDamageTicks(0); // 산탄이 한꺼번에 맞아도 전부 들어가게
            AbilityUtil.abilityDamage(target, StatBridge.getAttackDamage(shooter) * EGG_DAMAGE_RATIO.d(), shooter, AbilityUtil.Kind.PROJECTILE, at.toVector().subtract(event.getEntity().getVelocity()));
            target.getWorld().spawnParticle(Particle.ITEM, target.getLocation().add(0, 1, 0), 6, 0.2, 0.2, 0.2, 0.05,
                    new ItemStack(Material.EGG));
            if (ride != null) ride.eggHits.add(target.getUniqueId());
        }
        if ("hatch".equals(event.getEntity().getPersistentDataContainer().get(chickKey, PersistentDataType.STRING))) {
            hatch(shooter, at);
        }
    }

    private boolean isOwnChicken(Entity e, Player owner) {
        return owner.getUniqueId().toString().equals(e.getPersistentDataContainer().get(chickKey, PersistentDataType.STRING));
    }

    // =========================================================================
    // 병아리
    // =========================================================================

    private void hatch(Player owner, Location at) {
        UUID ownerId = owner.getUniqueId();
        double health = Math.max(1.0, StatBridge.getMagic(owner) * CHICK_HEALTH_RATIO.d());
        Chicken chick = at.getWorld().spawn(at, Chicken.class, c -> {
            AbilityUtil.own(c, owner);
            c.setBaby();
            c.setAgeLock(true);
            c.setPersistent(false);
            c.setEggLayTime(Integer.MAX_VALUE);
            setMaxHealth(c, health);
            c.getPersistentDataContainer().set(chickKey, PersistentDataType.STRING, ownerId.toString());
        });
        at.getWorld().playSound(at, Sound.ENTITY_TURTLE_EGG_HATCH, 1.0f, 1.4f);
        at.getWorld().spawnParticle(Particle.ITEM, at, 8, 0.2, 0.2, 0.2, 0.05, new ItemStack(Material.EGG));

        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                if (!chick.isValid() || chick.isDead() || t++ > CHICK_LIFETIME_TICKS.i()) {
                    if (chick.isValid()) poof(chick);
                    cancel();
                    return;
                }
                LivingEntity target = chickTarget(ownerId, chick);
                if (target == null) return;
                if (chick.getLocation().distance(target.getLocation()) <= 1.3) {
                    explode(ownerId, chick);
                    cancel();
                    return;
                }
                if (t % 5 == 0) chick.getPathfinder().moveTo(target.getLocation(), 1.6);
            }
        }.runTaskTimer(plugin, 5L, 1L);
    }

    /** 달걀에 맞았던 적 중 가장 가까운 대상 */
    private LivingEntity chickTarget(UUID ownerId, Chicken chick) {
        Ride ride = rides.get(ownerId);
        if (ride == null) return null;
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (UUID id : new ArrayList<>(ride.eggHits)) {
            Entity e = plugin.getServer().getEntity(id);
            if (!(e instanceof LivingEntity living) || living.isDead() || !living.getWorld().equals(chick.getWorld())) {
                ride.eggHits.remove(id);
                continue;
            }
            double d = living.getLocation().distanceSquared(chick.getLocation());
            if (d < bestDist) {
                bestDist = d;
                best = living;
            }
        }
        return best;
    }

    private void explode(UUID ownerId, Chicken chick) {
        Player owner = plugin.getServer().getPlayer(ownerId);
        Location at = chick.getLocation().add(0, 0.3, 0);
        World world = at.getWorld();
        world.spawnParticle(Particle.EXPLOSION, at, 1);
        world.spawnParticle(Particle.CLOUD, at, 10, 0.3, 0.3, 0.3, 0.05);
        world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 1.8f);
        chick.remove();
        if (owner == null) return;
        double damage = StatBridge.getAttackDamage(owner) * CHICK_DAMAGE_RATIO.d();
        for (LivingEntity e : world.getNearbyLivingEntities(at, CHICK_BLAST_RADIUS.d())) {
            if (!AbilityUtil.canHit(owner, e) || isOwnChicken(e, owner)) continue;
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, damage, owner);
        }
    }

    private static void poof(Chicken chick) {
        chick.getWorld().spawnParticle(Particle.CLOUD, chick.getLocation(), 6, 0.2, 0.2, 0.2, 0.02);
        chick.remove();
    }

    /** 이 능력의 닭·병아리는 아무것도 떨구지 않음 */
    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        if (event.getEntity().getPersistentDataContainer().has(chickKey, PersistentDataType.STRING)) {
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    /** 타고 있는 동안은 내릴 수 없음 */
    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        Ride ride = rides.get(p.getUniqueId());
        if (ride != null && event.getDismounted() == ride.chicken && ride.chicken.isValid() && !ride.chicken.isDead()
                && System.currentTimeMillis() < ride.until) {
            event.setCancelled(true);
        }
    }

    // =========================================================================
    // 종료
    // =========================================================================

    private void end(UUID uuid, boolean cooldown) {
        Ride ride = rides.remove(uuid);
        if (ride == null) return;
        if (ride.task != null) ride.task.cancel();
        Player p = plugin.getServer().getPlayer(uuid);
        if (ride.chicken != null && ride.chicken.isValid()) {
            ride.chicken.eject();
            ride.chicken.getWorld().spawnParticle(Particle.CLOUD, ride.chicken.getLocation(), 15, 0.3, 0.3, 0.3, 0.02);
            ride.chicken.remove();
        }
        if (p == null) return;
        AttributeInstance scale = p.getAttribute(Attribute.SCALE);
        if (scale != null) removeScale(scale);
        p.setFallDistance(0);
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 40, 0, false, false));
        if (cooldown) plugin.getAbilityManager().setCooldown(p, Cool.AB, COOLDOWN.d());
    }

    private void removeScale(AttributeInstance scale) {
        for (AttributeModifier mod : new ArrayList<>(scale.getModifiers())) {
            if (mod.getKey().equals(scaleKey)) scale.removeModifier(mod);
        }
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Ride ride = rides.get(player.getUniqueId());
        if (ride != null) {
            double left = Math.max(0, (ride.until - System.currentTimeMillis()) / 1000.0);
            return Component.text("취킨 " + Cool.format(left) + "s  좌클릭: 달걀  달리기: 대시", NamedTextColor.YELLOW);
        }
        double ab = manager.get(player, Cool.AB);
        if (ab <= 0) return null;
        return Component.text("취킨 " + Cool.format(ab) + "s", NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        end(uuid, true);
    }
}
