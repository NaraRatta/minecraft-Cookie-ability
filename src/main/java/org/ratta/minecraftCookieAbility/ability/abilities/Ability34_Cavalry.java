package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 34번 - 마
 *   [Ctrl(앉기) + F 후 앉기를 풀면] 말을 소환해 탐 (3초 안에 앉기를 풀어야 함). 말 체력 = 5 + 마법 10당 4, 지속시간 = 8초 + 마법 5당 1초.
 *       말 이동속도 = 내 이동속도의 1.95배, 점프력 = 내 점프의 약 2배 (고정)
 *   [말 위에서 검·창을 들고 좌클릭] 왼쪽에서 오른쪽으로 150도 베기 (사거리 5m, 공격력 120%).
 *       2초에 한 번 (공격 속도가 빠를수록 빨라짐). 베는 범위의 날아오는 투사체를 부수고,
 *       점화된 TNT 와 터지려는 크리퍼는 바로 없앰.
 *   [말 위에서 F] (한 번 탈 때마다 1번) 뒤에 말 3마리와 갑옷 입은 좀비 기병이 나타나
 *       창을 들고 내가 바라보는 방향으로 빠르게(내 이동속도의 187%) 8초 동안 돌격. 말이 사라져도 기병은 따로 끝까지 돌격.
 *       기병에 부딪힌 적은 공격력 80% 피해 + 넉백 (적마다 1번)
 *   말에서 내리거나 말이 죽거나 시간이 끝나면 종료 → 쿨타임 cool_ab 23초
 */
public class Ability34_Cavalry implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(34, "sit F", "cooldown", 23.0, "COOLDOWN");
    private static final Patch.Val HORSE_HP_BASE = Patch.of(34, "sit F", "horse_hp_base", 5.0, "HORSE_HP_BASE");
    private static final Patch.Val HORSE_HP_PER_10AP = Patch.of(34, "sit F", "horse_hp_per_10ap", 4.0, "HORSE_HP_PER_10AP");
    private static final Patch.Val DURATION_BASE = Patch.of(34, "sit F", "duration_base", 8.0, "DURATION_BASE");
    private static final Patch.Val DURATION_PER_AP = Patch.ofInt(34, "sit F", "duration_per_ap", 5, "마법 5당 +1초");
    private static final Patch.Val SPEED_MULT = Patch.of(34, "sit F", "speed_mult", 1.95, "내 이동속도의 1.95배 (1.5배에서 30% 증가)");
    private static final Patch.Val HORSE_JUMP = Patch.of(34, "sit F", "horse_jump", 0.7, "말 점프력 (약 2.5칸 ≈ 내 점프의 2배)");
    private static final Patch.Val PENDING_MS = Patch.ofInt(34, "sit F", "pending_ms", 3000, "PENDING_MS");
    private static final Patch.Val SWEEP_RATIO = Patch.of(34, "riding left", "sweep_ratio", 1.2, "공격력 120%");
    private static final Patch.Val SWEEP_ANGLE = Patch.of(34, "riding left", "sweep_angle", 150.0, "SWEEP_ANGLE");
    private static final Patch.Val SWEEP_RANGE = Patch.of(34, "riding left", "sweep_range", 5.0, "SWEEP_RANGE");
    private static final Patch.Val SWEEP_BASE_MS = Patch.ofInt(34, "riding left", "sweep_base_ms", 2000, "2초에 한 번 (공격속도 1.6 기준)");
    private static final Patch.Val CHARGE_RATIO = Patch.of(34, "riding F", "charge_ratio", 0.8, "기병 충돌 피해 = 공격력 80%");
    private static final Patch.Val CHARGE_TICKS = Patch.ofInt(34, "riding F", "charge_ticks", 160, "기병 돌격 8초");
    private static final Patch.Val CHARGE_SPEED_MULT = Patch.of(34, "riding F", "charge_speed_mult", 1.87, "내 이동속도의 187% (170%에서 10% 증가)");
    // ===== 여기까지 =====
    private static final double SWEEP_BASE_SPEED = 1.6;

    private static final class Ride {
        Horse horse;
        long until;
        long lastSweep;
        boolean chargeUsed;
        final List<Entity> cavalry = new ArrayList<>();
        BukkitRunnable task;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Ride> rides = new HashMap<>();
    private final Set<UUID> summoned = new HashSet<>();   // 이 능력이 만든 엔티티 (드롭 없음)

    public Ability34_Cavalry(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 34;
    }

    @Override
    public String name() {
        return "마";
    }

    private static boolean isSpear(ItemStack item) {
        return item != null && item.getType().name().endsWith("_SPEAR");
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        Ride ride = rides.get(player.getUniqueId());
        if (ride != null) {
            if (!ride.chargeUsed) {
                ride.chargeUsed = true;
                cavalryCharge(player, ride);
            }
            return true;
        }
        if (!AbilityUtil.isCtrl(player)) return false;
        if (!manager.isReady(player, Cool.AB)) return true;
        if (player.isInsideVehicle()) {
            manager.flashError(player, "이미 무언가를 타고 있습니다");
            return true;
        }
        // 앉기를 풀 때 탐 (앉은 채로 타면 바로 내리게 되므로)
        pendingMount.put(player.getUniqueId(), System.currentTimeMillis() + PENDING_MS.l());
        player.playSound(player.getLocation(), Sound.ENTITY_HORSE_BREATHE, 1.0f, 1.0f);
        return true;
    }

    /** 앉기+F 를 누르고 앉기를 풀기를 기다리는 중 */
    private final Map<UUID, Long> pendingMount = new HashMap<>();

    @EventHandler
    public void onSneakToggle(org.bukkit.event.player.PlayerToggleSneakEvent event) {
        if (event.isSneaking()) return;
        Player p = event.getPlayer();
        Long until = pendingMount.remove(p.getUniqueId());
        if (until == null || until < System.currentTimeMillis()) return;
        if (rides.containsKey(p.getUniqueId()) || p.isInsideVehicle() || !plugin.getAbilityManager().isReady(p, Cool.AB)) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && !rides.containsKey(p.getUniqueId())) mount(p);
        });
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        Ride ride = rides.get(player.getUniqueId());
        if (ride == null) return false;
        ItemStack hand = AbilityUtil.mainHand(player);
        if (!AbilityUtil.isSword(hand) && !isSpear(hand)) return false;
        long interval = AbilityUtil.attackInterval(player, SWEEP_BASE_MS.l());   // 공통 기준 (2026-12-01) : 검 2초, 빨라지는 쪽 2배까지
        long now = System.currentTimeMillis();
        if (now - ride.lastSweep >= interval) {
            ride.lastSweep = now;
            sweep(player);
        }
        return true;
    }

    // =========================================================================
    // 말
    // =========================================================================

    private void mount(Player player) {
        UUID uuid = player.getUniqueId();
        double ap = StatBridge.getMagic(player);
        AttributeInstance mySpeed = player.getAttribute(Attribute.MOVEMENT_SPEED);
        double speed = (mySpeed == null ? 0.1 : mySpeed.getValue()) * SPEED_MULT.d();
        double hp = HORSE_HP_BASE.d() + Math.floor(ap / 10) * HORSE_HP_PER_10AP.d();

        Ride ride = new Ride();
        ride.until = System.currentTimeMillis() + (long) ((DURATION_BASE.d() + Math.floor(ap / DURATION_PER_AP.i())) * 1000);
        ride.horse = player.getWorld().spawn(player.getLocation(), Horse.class, h -> {
            AbilityUtil.own(h, player);
            h.setPersistent(false);
            h.setAdult();
            h.setTamed(true);
            h.setOwner(player);
            h.getInventory().setSaddle(new ItemStack(Material.SADDLE));
            setBase(h, Attribute.MAX_HEALTH, hp);
            h.setHealth(hp);
            setBase(h, Attribute.MOVEMENT_SPEED, speed);
            setBase(h, Attribute.JUMP_STRENGTH, HORSE_JUMP.d());
        });
        summoned.add(ride.horse.getUniqueId());
        ride.horse.addPassenger(player);
        rides.put(uuid, ride);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_HORSE_ANGRY, 1.0f, 1.0f);
        player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 15, 0.5, 0.3, 0.5, 0.03);

        ride.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(uuid);
                if (p == null || !ride.horse.isValid() || ride.horse.isDead() || System.currentTimeMillis() >= ride.until) {
                    end(uuid, true);
                    return;
                }
                plugin.getAbilityManager().showActionBar(p);
            }
        };
        ride.task.runTaskTimer(plugin, 2L, 2L);
    }

    private static void setBase(LivingEntity e, Attribute attribute, double value) {
        AttributeInstance a = e.getAttribute(attribute);
        if (a != null) a.setBaseValue(value);
    }

    /** 말에서 내리면 종료 */
    @EventHandler
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        Ride ride = rides.get(p.getUniqueId());
        if (ride != null && event.getDismounted() == ride.horse) {
            plugin.getServer().getScheduler().runTask(plugin, () -> end(p.getUniqueId(), true));
        }
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        if (summoned.remove(event.getEntity().getUniqueId())) {
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    private void end(UUID uuid, boolean cooldown) {
        Ride ride = rides.remove(uuid);
        if (ride == null) return;
        if (ride.task != null) ride.task.cancel();
        // 기병은 지속시간이 따로라 여기서 지우지 않음 (돌격 타이머가 끝나면 사라짐)
        if (ride.horse != null && ride.horse.isValid()) {
            ride.horse.eject();
            ride.horse.getWorld().spawnParticle(Particle.CLOUD, ride.horse.getLocation(), 15, 0.5, 0.5, 0.5, 0.03);
            summoned.remove(ride.horse.getUniqueId());
            ride.horse.remove();
        }
        Player p = plugin.getServer().getPlayer(uuid);
        if (p != null) {
            p.setFallDistance(0);
            if (cooldown) plugin.getAbilityManager().setCooldown(p, Cool.AB, COOLDOWN.d());
        }
    }

    // =========================================================================
    // 베기
    // =========================================================================

    private void sweep(Player p) {
        World world = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector forward = AbilityUtil.horizontalForward(p);
        double half = Math.toRadians(SWEEP_ANGLE.d() / 2);
        double damage = StatBridge.getAttackDamage(p) * SWEEP_RATIO.d();

        for (Entity e : world.getNearbyEntities(eye, SWEEP_RANGE.d() + 1, 3, SWEEP_RANGE.d() + 1)) {
            if (e == p || e == p.getVehicle() || summoned.contains(e.getUniqueId())) continue;
            Vector rel = e.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
            double dist = rel.length();
            if (dist > SWEEP_RANGE.d() + 0.5 || (dist > 0.5 && forward.angle(rel) > half)) continue;

            if (e instanceof Projectile proj && proj.getShooter() != p) {       // 날아오는 투사체 파괴
                world.spawnParticle(Particle.CRIT, proj.getLocation(), 6, 0.1, 0.1, 0.1, 0.1);
                proj.remove();
            } else if (e instanceof TNTPrimed tnt) {                            // 점화된 TNT 제거
                world.spawnParticle(Particle.SMOKE, tnt.getLocation(), 10, 0.2, 0.2, 0.2, 0.02);
                tnt.remove();
            } else if (e instanceof Creeper c && (c.isIgnited() || c.getFuseTicks() > 0)) { // 터지려는 크리퍼 즉사
                c.setHealth(0);
            } else if (e instanceof LivingEntity le && AbilityUtil.canHit(p, e)) {
                le.setNoDamageTicks(0);
                AbilityUtil.abilityDamage(le, damage, p);
            }
        }

        // 왼쪽 → 오른쪽 베기 이펙트
        UUID uuid = p.getUniqueId();
        world.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.2f, 0.8f);
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || t > 4) {
                    cancel();
                    return;
                }
                double from = -half + 2 * half * t / 5.0, to = -half + 2 * half * (t + 1) / 5.0;
                Vector f = AbilityUtil.horizontalForward(q);
                Location c = q.getEyeLocation().subtract(0, 0.4, 0);
                for (double a = from; a <= to; a += 0.12) {
                    // a < 0 = 왼쪽
                    double cos = Math.cos(-a), sin = Math.sin(-a);
                    double dx = f.getX() * cos - f.getZ() * sin, dz = f.getX() * sin + f.getZ() * cos;
                    for (double r = 1.5; r <= SWEEP_RANGE.d(); r += 1.2) {
                        q.getWorld().spawnParticle(Particle.SWEEP_ATTACK, c.getX() + dx * r, c.getY(), c.getZ() + dz * r, 1, 0, 0, 0, 0);
                    }
                }
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // =========================================================================
    // 기병 돌격
    // =========================================================================

    private void cavalryCharge(Player p, Ride ride) {
        World world = p.getWorld();
        Vector forward = AbilityUtil.horizontalForward(p), right = AbilityUtil.horizontalRight(p);
        double[][] offsets = {{-2.5, -2.5}, {0, -3.5}, {2.5, -2.5}}; // (오른쪽, 앞) 기준 — 내 뒤쪽
        List<Horse> horses = new ArrayList<>();
        Material spearType = Material.matchMaterial("IRON_SPEAR");
        ItemStack spear = new ItemStack(spearType != null ? spearType : Material.IRON_SWORD);

        for (double[] off : offsets) {
            Location at = p.getLocation().add(right.clone().multiply(off[0])).add(forward.clone().multiply(off[1]));
            at.setYaw(p.getLocation().getYaw());
            at.setPitch(0);
            Horse h = world.spawn(at, Horse.class, x -> {
                x.setPersistent(false);
                x.setAdult();
                x.setInvulnerable(true);
                x.setAware(false);
                x.setSilent(true);
                x.getInventory().setSaddle(new ItemStack(Material.SADDLE));
                x.getInventory().setArmor(new ItemStack(Material.IRON_HORSE_ARMOR));
            });
            Zombie z = world.spawn(at, Zombie.class, x -> {
                x.setPersistent(false);
                x.setAdult();
                x.setInvulnerable(true);
                x.setAware(false);
                x.setSilent(true);
                x.setShouldBurnInDay(false);
                x.setCanPickupItems(false);
                EntityEquipment eq = x.getEquipment();
                eq.setHelmet(new ItemStack(Material.IRON_HELMET));
                eq.setChestplate(new ItemStack(Material.IRON_CHESTPLATE));
                eq.setLeggings(new ItemStack(Material.IRON_LEGGINGS));
                eq.setBoots(new ItemStack(Material.IRON_BOOTS));
                eq.setItemInMainHand(spear.clone());
                for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                        EquipmentSlot.FEET, EquipmentSlot.HAND}) {
                    eq.setDropChance(slot, 0f);
                }
            });
            h.addPassenger(z);
            summoned.add(h.getUniqueId());
            summoned.add(z.getUniqueId());
            ride.cavalry.add(h);
            ride.cavalry.add(z);
            horses.add(h);
        }
        world.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 1.0f, 1.2f);
        world.playSound(p.getLocation(), Sound.ENTITY_HORSE_GALLOP, 1.2f, 1.0f);

        UUID uuid = p.getUniqueId();
        Set<UUID> hit = new HashSet<>();
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || t++ >= CHARGE_TICKS.i()) { // 내 말과 상관없이 따로 유지
                    removeCavalry(ride);
                    cancel();
                    return;
                }
                AttributeInstance ms = q.getAttribute(Attribute.MOVEMENT_SPEED);
                double perTick = (ms == null ? 0.1 : ms.getValue()) * 43.17 / 20 * CHARGE_SPEED_MULT.d(); // 블록/틱
                Vector dir = AbilityUtil.horizontalForward(q);
                float yaw = q.getLocation().getYaw();
                double damage = StatBridge.getAttackDamage(q) * CHARGE_RATIO.d();
                for (Horse h : horses) {
                    if (!h.isValid()) continue;
                    Vector v = dir.clone().multiply(perTick);
                    v.setY(h.getVelocity().getY());
                    if (h.isOnGround() && !AbilityUtil.canFit(h.getWorld(), h.getBoundingBox(), dir.clone().multiply(perTick))) {
                        v.setY(0.45); // 턱 넘기
                    }
                    h.setVelocity(v);
                    h.setRotation(yaw, 0);
                    for (Entity pass : h.getPassengers()) pass.setRotation(yaw, 0);
                    for (LivingEntity e : h.getWorld().getNearbyLivingEntities(h.getLocation(), 1.6, 2, 1.6)) {
                        if (!AbilityUtil.canHit(q, e) || e == q.getVehicle() || summoned.contains(e.getUniqueId())) continue;
                        if (!hit.add(e.getUniqueId())) continue;
                        e.setNoDamageTicks(0);
                        AbilityUtil.abilityDamage(e, damage, q);
                        Cc.push(e, Cc.Type.KNOCKBACK, AbilityUtil.knockback(dir, 4.0, 0.4));
                    }
                    if (t % 3 == 0) h.getWorld().spawnParticle(Particle.CLOUD, h.getLocation(), 2, 0.4, 0.1, 0.4, 0.01);
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void removeCavalry(Ride ride) {
        for (Entity e : ride.cavalry) {
            summoned.remove(e.getUniqueId());
            if (e.isValid()) {
                e.getWorld().spawnParticle(Particle.CLOUD, e.getLocation(), 8, 0.4, 0.4, 0.4, 0.02);
                e.remove();
            }
        }
        ride.cavalry.clear();
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Ride ride = rides.get(player.getUniqueId());
        if (ride != null) {
            double left = Math.max(0, (ride.until - System.currentTimeMillis()) / 1000.0);
            return Component.text("기마 " + Cool.format(left) + "s  좌클릭: 베기" + (ride.chargeUsed ? "" : "  F: 기병 돌격"),
                    NamedTextColor.GOLD);
        }
        double ab = manager.get(player, Cool.AB);
        if (ab <= 0) return null;
        return Component.text("기마 " + Cool.format(ab) + "s", NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        pendingMount.remove(uuid);
        end(uuid, true);
    }
}
