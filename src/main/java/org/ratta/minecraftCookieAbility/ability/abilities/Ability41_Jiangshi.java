package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Bogged;
import org.bukkit.entity.Drowned;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Stray;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 41번 - 강시
 *   [앉기 + F 후 앉기를 풀면] AI 없는 언데드(좀비·허스크·드라운드·좀비 주민·스켈레톤·스트레이·보그드·위더 스켈레톤 중 무작위)를 소환해서 올라탐. 쿨타임 cool_ab 15초 (탈 때부터)
 *       좀비는 내가 바라보는 방향으로 느리게 계속 콩콩 점프하며 이동.
 *       착지할 때마다 반경 2m 안의 적에게 공격력 50% 피해.
 *       낮에 햇빛을 받으면 불에 탐 (허스크·위더 스켈레톤은 안 탐, 타 죽으면 끝). 앉아서 내리면 좀비는 사라짐.
 */
public class Ability41_Jiangshi implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(41, "sit F", "cooldown", 15.0, "cool_ab");
    private static final Patch.Val PENDING_MS = Patch.ofInt(41, "sit F", "pending_ms", 3000, "앉기+F 후 앉기를 풀 때까지 기다리는 시간");
    private static final Patch.Val HOP_FORWARD = Patch.of(41, "sit F", "hop_forward", 0.22, "한 번 뛸 때 앞으로 속도 (블록/틱)");
    private static final Patch.Val HOP_UP = Patch.of(41, "sit F", "hop_up", 0.42, "점프 높이 (보통 점프)");
    private static final Patch.Val HOP_REST_TICKS = Patch.ofInt(41, "sit F", "hop_rest_ticks", 3, "착지 후 다음 점프까지 쉬는 시간");
    private static final Patch.Val LAND_RADIUS = Patch.of(41, "sit F", "land_radius", 2.0, "LAND_RADIUS");
    private static final Patch.Val LAND_RATIO = Patch.of(41, "sit F", "land_ratio", 0.5, "공격력 50%");
    // ===== 여기까지 =====

    /** 소환할 수 있는 언데드 */
    private static final List<Class<? extends Mob>> TYPES = List.of(
            Zombie.class, Husk.class, Drowned.class, ZombieVillager.class,
            Skeleton.class, Stray.class, Bogged.class, WitherSkeleton.class);

    private static final class Ride {
        Mob zombie;
        BukkitRunnable task;
        boolean airborne;
        int rest;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Ride> rides = new HashMap<>();
    private final Map<UUID, Long> pendingMount = new HashMap<>();

    public Ability41_Jiangshi(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 41;
    }

    @Override
    public String name() {
        return "강시";
    }

    // =========================================================================
    // 앉기 + F → 앉기 풀면 탑승
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (rides.containsKey(player.getUniqueId()) || !manager.isReady(player, Cool.AB)) return true;
        pendingMount.put(player.getUniqueId(), System.currentTimeMillis() + PENDING_MS.l());
        return true;
    }

    @EventHandler
    public void onSneakToggle(PlayerToggleSneakEvent event) {
        if (event.isSneaking()) return;
        Player p = event.getPlayer();
        Long until = pendingMount.remove(p.getUniqueId());
        if (until == null || until < System.currentTimeMillis()) return;
        if (plugin.getAbilityManager().getAbility(p) != this) return;
        if (rides.containsKey(p.getUniqueId()) || p.isInsideVehicle() || !plugin.getAbilityManager().isReady(p, Cool.AB)) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && !rides.containsKey(p.getUniqueId())) mount(p);
        });
    }

    private void mount(Player p) {
        AbilityManager manager = plugin.getAbilityManager();
        manager.setCooldown(p, Cool.AB, COOLDOWN.d());
        Location loc = p.getLocation();
        loc.setPitch(0);
        World world = p.getWorld();
        Ride r = new Ride();
        Class<? extends Mob> type = TYPES.get(ThreadLocalRandom.current().nextInt(TYPES.size()));
        r.zombie = world.spawn(loc, type, z -> {
            AbilityUtil.own(z, p);
            z.setAware(false);              // 생각(길찾기·공격)은 안 하고 물리(점프·중력)는 그대로 → 직접 움직일 수 있음
            if (z instanceof Ageable a) a.setAdult();
            z.setPersistent(false);
            z.setRemoveWhenFarAway(false);
            z.setCanPickupItems(false);
            z.getEquipment().clear();
        });
        r.zombie.addPassenger(p);
        UUID uuid = p.getUniqueId();
        rides.put(uuid, r);
        world.spawnParticle(Particle.SOUL, loc.clone().add(0, 1, 0), 15, 0.4, 0.6, 0.4, 0.02);

        r.task = new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                Mob z = r.zombie;
                if (q == null || q.isDead() || z == null || !z.isValid() || z.isDead() || q.getVehicle() != z) {
                    end(uuid);
                    return;
                }
                t++;
                // 바라보는 방향으로 몸을 돌림
                float yaw = q.getLocation().getYaw();
                z.setRotation(yaw, 0);
                z.setBodyYaw(yaw);

                boolean onGround = z.isOnGround();
                if (r.airborne && onGround) {           // 착지
                    r.airborne = false;
                    r.rest = HOP_REST_TICKS.i();
                    land(q, z);
                }
                if (onGround && !r.airborne) {
                    if (r.rest > 0) {
                        r.rest--;
                    } else {                            // 다음 점프
                        double rad = Math.toRadians(yaw);
                        Vector v = new Vector(-Math.sin(rad), 0, Math.cos(rad)).multiply(HOP_FORWARD.d()).setY(HOP_UP.d());
                        z.setVelocity(v);
                        r.airborne = true;
                    }
                } else if (!onGround) {
                    r.airborne = true;
                    // 공중에서도 앞으로 계속 나아가게 (마찰로 멈추지 않도록)
                    double rad = Math.toRadians(yaw);
                    Vector v = z.getVelocity();
                    Vector fwd = new Vector(-Math.sin(rad), 0, Math.cos(rad)).multiply(HOP_FORWARD.d());
                    z.setVelocity(new Vector(fwd.getX(), v.getY(), fwd.getZ()));
                }

                if (t % 20 == 0) sunBurn(z);
            }
        };
        r.task.runTaskTimer(plugin, 1L, 1L);
    }

    /** 착지 : 반경 2m 안의 적에게 공격력 50% */
    private void land(Player owner, Mob z) {
        Location at = z.getLocation();
        double damage = StatBridge.getAttackDamage(owner) * LAND_RATIO.d();
        for (LivingEntity e : at.getWorld().getNearbyLivingEntities(at, LAND_RADIUS.d() + 1, 2, LAND_RADIUS.d() + 1)) {
            if (!AbilityUtil.canHit(owner, e) || e == z) continue;
            if (AbilityUtil.distanceToBody(at.toVector().add(new Vector(0, 0.5, 0)), e) > LAND_RADIUS.d()) continue;
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, damage, owner);
        }
        Block below = at.clone().subtract(0, 0.2, 0).getBlock();
        if (!below.getType().isAir()) {
            at.getWorld().spawnParticle(Particle.BLOCK, at.clone().add(0, 0.1, 0), 12, 0.6, 0.05, 0.6, 0.1, below.getBlockData());
        }
    }

    /** 낮 + 하늘이 보임 + 비·물 아님 → 불붙음 (AI 가 없어도 확실히 타도록) */
    private static void sunBurn(Mob z) {
        if (z instanceof Husk || z instanceof WitherSkeleton) return;   // 원래 햇빛에 안 타는 종류
        World w = z.getWorld();
        if (!w.isDayTime() || w.hasStorm() || z.isInWaterOrRainOrBubbleColumn()) return;
        Location eye = z.getEyeLocation();
        if (eye.getBlock().getLightFromSky() < 15) return;
        if (!z.getEquipment().getHelmet().getType().isAir()) return;
        z.setFireTicks(Math.max(z.getFireTicks(), 160));
    }

    /** 앉아서 내리면 좀비 사라짐 */
    @EventHandler
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        Ride r = rides.get(p.getUniqueId());
        if (r != null && event.getDismounted() == r.zombie) {
            plugin.getServer().getScheduler().runTask(plugin, () -> end(p.getUniqueId()));
        }
    }

    private void end(UUID uuid) {
        Ride r = rides.remove(uuid);
        if (r == null) return;
        if (r.task != null) r.task.cancel();
        if (r.zombie != null && r.zombie.isValid()) {
            r.zombie.eject();
            r.zombie.getWorld().spawnParticle(Particle.SOUL, r.zombie.getLocation().add(0, 1, 0), 15, 0.4, 0.6, 0.4, 0.02);
            r.zombie.remove();
        }
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        double ab = manager.get(player, Cool.AB);
        if (ab <= 0) return null;
        return Component.text("강시 " + Cool.format(ab) + "s", NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        pendingMount.remove(uuid);
        end(uuid);
    }
}
