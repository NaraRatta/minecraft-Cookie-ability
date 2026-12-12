package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 60번 - 위더   [유틸: 앉기 + F]
 *   이동속도가 20% 줄어든 강제 비행 상태로 들어감 (10초 + 마법 1당 0.1초).
 *   플레이어 양옆에 위더 머리 2개가 붙어 따라다님.
 *   이 동안 좌클릭 = 새 머리를 만들어 바라보는 방향으로 직선으로 던짐 (느린 투사체, 1.5초마다 1번).
 *   맞으면 반지름 1.5m 폭발, 공격력 50% 피해.
 *   비행 최대 높이 : 지면에서 7m + 마법 1당 0.1m (넘으면 아래로 눌림)
 *   끝나면 쿨타임 cool_ab
 */
public class Ability60_Wither implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(60, "sit F", "cooldown", 30.0, "끝난 뒤 쿨타임 (cool_ab) — 임의로 정한 값");
    private static final Patch.Val DURATION_BASE = Patch.of(60, "sit F", "duration_base", 10.0, "지속시간 (초)");
    private static final Patch.Val DURATION_PER_AP = Patch.of(60, "sit F", "duration_per_ap", 0.1, "마법 1당 +0.1초");
    private static final Patch.Val HEIGHT_BASE = Patch.of(60, "sit F", "height_base", 7.0, "지면에서 최대 높이 (m)");
    private static final Patch.Val HEIGHT_PER_AP = Patch.of(60, "sit F", "height_per_ap", 0.1, "마법 1당 +0.1m");
    private static final Patch.Val SPEED_MULT = Patch.of(60, "sit F", "speed_mult", 0.8, "비행 속도 80% (-20%)");
    private static final Patch.Val DAMAGE_RATIO = Patch.of(60, "left skull", "damage_ratio", 0.5, "공격력 50%");
    private static final Patch.Val EXPLOSION_RADIUS = Patch.of(60, "left skull", "explosion_radius", 1.5, "폭발 반지름");
    private static final Patch.Val SHOT_INTERVAL_MS = Patch.ofInt(60, "left skull", "shot_interval_ms", 1500, "발사 간격 1.5초");
    private static final Patch.Val SKULL_SPEED = Patch.of(60, "left skull", "skull_speed", 0.5, "투사체 속도 (블록/틱 = 초당 10m) — 임의로 정한 값");
    private static final Patch.Val SKULL_RANGE = Patch.of(60, "left skull", "skull_range", 40.0, "최대 비행 거리 — 임의로 정한 값");
    private static final Patch.Val SKULL_HIT_RADIUS = Patch.of(60, "left skull", "skull_hit_radius", 0.6, "엔티티 맞음 판정 — 임의로 정한 값");
    // ===== 여기까지 =====
    private static final double HEAD_SIDE = 0.5;             // 옆 머리 좌우 간격 (머리 폭 0.5 → 내 머리와 딱 붙음)
    private static final double HEAD_UP = 1.57;              // 옆 머리 높이 (발 기준, 내 머리 가운데 높이)
    private static final float HEAD_SCALE = 1.0f;            // 옆 머리 크기 (내 머리와 같은 크기)

    private static final class State {
        long until;
        double maxHeight;
        long lastShot;
        float oldFlySpeed;
        boolean grantedFlight;
        /** 최대 높이를 넘어 비행을 잠깐 뺏긴 상태 (떨어지는 중) */
        boolean falling;
        ItemDisplay left, right;
        BukkitRunnable task;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();

    public Ability60_Wither(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 60;
    }

    @Override
    public String name() {
        return "위더";
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (states.containsKey(player.getUniqueId())) return true; // 이미 사용 중
        if (!manager.isReady(player, Cool.AB)) {
            manager.coolSound(player);      // 쿨타임 = 소리만 (규칙 14)
            return true;
        }
        start(player, manager);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return false;
        long now = System.currentTimeMillis();
        if (now - s.lastShot >= org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(player, SHOT_INTERVAL_MS.l())) {   // 공격속도 (2026-12-01)
            s.lastShot = now;
            shoot(player);
        }
        return true; // 비행 중 좌클릭은 평타·블록 부수기 대신 머리 던지기만
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s != null) {
            long now = System.currentTimeMillis();
            double left = Math.max(0, (s.until - now) / 1000.0);
            double shot = Math.max(0, (s.lastShot + org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(player, SHOT_INTERVAL_MS.l()) - now) / 1000.0);
            Component bar = Component.text("위더 " + Cool.format(left) + "s", NamedTextColor.DARK_GRAY);
            bar = bar.append(Component.text("  |  ", NamedTextColor.GRAY));
            bar = shot > 0
                    ? bar.append(Component.text("머리 " + Cool.format(shot) + "s", NamedTextColor.GRAY))
                    : bar.append(Component.text("머리 : 준비", NamedTextColor.WHITE));
            return bar;
        }
        double ab = manager.get(player, Cool.AB);
        if (ab > 0) return Component.text("쿨타임 " + Cool.format(ab) + "s", NamedTextColor.GRAY);
        return null;
    }

    // =========================================================================
    // 시작 · 끝
    // =========================================================================

    private void start(Player player, AbilityManager manager) {
        UUID uuid = player.getUniqueId();
        double ap = StatBridge.getMagic(player);
        State s = new State();
        s.until = System.currentTimeMillis() + (long) ((DURATION_BASE.d() + ap * DURATION_PER_AP.d()) * 1000);
        s.maxHeight = HEIGHT_BASE.d() + ap * HEIGHT_PER_AP.d();
        s.lastShot = 0;
        s.oldFlySpeed = player.getFlySpeed();
        if (!player.getAllowFlight()) {
            player.setAllowFlight(true);
            s.grantedFlight = true;
        }
        player.setFlySpeed(Math.max(0f, Math.min(1f, (float) (s.oldFlySpeed * SPEED_MULT.d()))));
        player.setVelocity(player.getVelocity().setY(0.4)); // 땅에서 살짝 떠오르며 시작
        player.setFlying(true);

        s.left = spawnHead(player, -1);
        s.right = spawnHead(player, 1);
        states.put(uuid, s);

        World world = player.getWorld();
        world.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.6f, 1.4f);
        world.spawnParticle(Particle.SMOKE, player.getLocation().add(0, 1, 0), 40, 0.5, 0.8, 0.5, 0.02);
        manager.showActionBar(player);

        s.task = new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || states.get(uuid) != s) {
                    cancel();
                    return;
                }
                if (System.currentTimeMillis() >= s.until) {
                    end(player, manager);
                    return;
                }
                limitHeight(player, s);
                if (!s.falling && !player.isFlying()) player.setFlying(true);
                moveHeads(player, s);
                manager.showActionBar(player);
            }
        };
        s.task.runTaskTimer(plugin, 1L, 1L);
    }

    private void end(Player player, AbilityManager manager) {
        State s = states.remove(player.getUniqueId());
        if (s == null) return;
        cleanup(player, s);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 0.5f, 1.6f);
        manager.setCooldown(player, Cool.AB, COOLDOWN.d());
    }

    /** 비행·속도 원래대로, 머리 제거 (player 가 null 이면 엔티티만 제거) */
    private void cleanup(Player player, State s) {
        if (s.task != null) s.task.cancel();
        if (s.left != null) s.left.remove();
        if (s.right != null) s.right.remove();
        if (player == null) return;
        player.setFlySpeed(s.oldFlySpeed);
        if (s.grantedFlight) {
            player.setFlying(false);
            player.setAllowFlight(false);
        } else if (s.falling) {
            player.setAllowFlight(true); // 원래 날 수 있던 사람 (크리에이티브 등) 은 권한만 되돌림
        }
        player.setFallDistance(0); // 끝나는 순간 떨어져도 그때부터 계산 — 임의로 정한 처리
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s != null) cleanup(plugin.getServer().getPlayer(uuid), s);
    }

    /** 위더 중에는 비행을 끌 수 없음 */
    @EventHandler(ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        if (!event.isFlying() && states.containsKey(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        clear(event.getPlayer().getUniqueId());
    }

    // =========================================================================
    // 비행 높이 제한
    // =========================================================================

    /**
     * 최대 높이를 넘으면 (위로 날아올랐거나 바닥이 꺼진 곳으로 이동) 순간이동·밀어내기 대신 비행 권한을 뺏어 자연스럽게 떨어뜨리고,
     * 다시 최대 높이 안으로 들어오면 비행을 돌려줌.
     */
    private void limitHeight(Player player, State s) {
        Location loc = player.getLocation();
        Location ground = AbilityUtil.groundBelow(loc, s.maxHeight + 64);
        // 아래에 땅이 아예 없으면 (공허 등) 끝없이 떨어지지 않게 높이 제한 X
        boolean over = ground != null && loc.getY() - ground.getY() > s.maxHeight;
        if (over && !s.falling) {
            s.falling = true;
            player.setFlying(false);
            player.setAllowFlight(false);
        } else if (!over && s.falling) {
            s.falling = false;
            player.setAllowFlight(true);
            player.setFlying(true);
            player.setFallDistance(0); // 떨어진 거리만큼 낙하 피해가 쌓이지 않게
        }
    }

    // =========================================================================
    // 옆 머리 2개
    // =========================================================================

    /** 이 플레이어의 머리 아이템 */
    private static ItemStack playerHead(Player player) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (head.getItemMeta() instanceof org.bukkit.inventory.meta.SkullMeta meta) {
            meta.setPlayerProfile(player.getPlayerProfile());
            head.setItemMeta(meta);
        }
        return head;
    }

    /** 머리 아이템 모델은 엔티티 앞(+Z)의 반대쪽을 봄 → yaw 180 돌리고 pitch 부호 반대 */
    private static void faceForward(Location loc, float yaw, float pitch) {
        loc.setYaw(yaw + 180f);
        loc.setPitch(-pitch);
    }

    private ItemDisplay spawnHead(Player player, int side) {
        Location at = headLocation(player, side);
        ItemStack head = playerHead(player);
        return player.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(head);
            d.setPersistent(false);
            d.setTeleportDuration(2);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                    new Vector3f(HEAD_SCALE, HEAD_SCALE, HEAD_SCALE), new Quaternionf()));
        });
    }

    private Location headLocation(Player player, int side) {
        Location base = player.getLocation();
        Vector right = AbilityUtil.horizontalRight(player).multiply(HEAD_SIDE * side);
        Location at = base.clone().add(right).add(0, HEAD_UP, 0);
        faceForward(at, base.getYaw(), base.getPitch());
        return at;
    }

    private void moveHeads(Player player, State s) {
        if (s.left != null && s.left.isValid()) s.left.teleport(headLocation(player, -1));
        if (s.right != null && s.right.isValid()) s.right.teleport(headLocation(player, 1));
    }

    // =========================================================================
    // 머리 던지기
    // =========================================================================

    private void shoot(Player owner) {
        Location eye = owner.getEyeLocation();
        World world = eye.getWorld();
        Vector dir = eye.getDirection().normalize();
        double damage = StatBridge.getAttackDamage(owner) * DAMAGE_RATIO.d();

        Location startLoc = eye.clone().add(dir.clone().multiply(0.8));
        faceForward(startLoc, eye.getYaw(), eye.getPitch());
        ItemStack head = playerHead(owner);
        ItemDisplay skull = world.spawn(startLoc, ItemDisplay.class, d -> {
            d.setItemStack(head);
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
        world.playSound(eye, Sound.ENTITY_WITHER_SHOOT, 0.8f, 1.0f);

        new BukkitRunnable() {
            private final Vector pos = startLoc.toVector();
            private final WaterShot water = new WaterShot(SKULL_RANGE.d());
            private double travelled = 0;

            @Override
            public void run() {
                if (!skull.isValid()) {
                    cancel();
                    return;
                }
                // 이번 틱 이동 구간에 블록이 있으면 그 자리에서 폭발
                double step = SKULL_SPEED.d() * water.speed();
                RayTraceResult blockHit = world.rayTraceBlocks(pos.toLocation(world), dir, step,
                        org.bukkit.FluidCollisionMode.NEVER, true);
                Vector next = pos.clone().add(dir.clone().multiply(step));
                Vector end = blockHit != null ? blockHit.getHitPosition() : next;

                if (!water.advance(world, pos, end) && (water.range() < SKULL_RANGE.d() || water.speed() < WaterShot.MIN_SPEED)) {
                    if (water.speed() >= WaterShot.MIN_SPEED) explode(owner, end, damage * water.damage());
                    skull.remove();
                    cancel();
                    return;
                }

                // 이동 구간에 엔티티가 닿으면 폭발
                for (Entity e : world.getNearbyEntities(pos.toLocation(world).add(dir.clone().multiply(step / 2)),
                        step + 1.5, step + 1.5, step + 1.5)) {
                    if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(owner, e)) continue;
                    if (le.isDead()) continue;
                    if (AbilityUtil.distanceToSegment(pos, end, le) <= SKULL_HIT_RADIUS.d()) {
                        explode(owner, pos.clone(), damage * water.damage());
                        skull.remove();
                        cancel();
                        return;
                    }
                }
                if (blockHit != null) {
                    explode(owner, end, damage * water.damage());
                    skull.remove();
                    cancel();
                    return;
                }

                pos.copy(next);
                travelled += step;
                Location loc = pos.toLocation(world);
                faceForward(loc, startLoc.getYaw() - 180f, -startLoc.getPitch());
                skull.teleport(loc);
                world.spawnParticle(Particle.SMOKE, loc, 2, 0.05, 0.05, 0.05, 0.0);
                if (travelled >= SKULL_RANGE.d()) {
                    explode(owner, pos.clone(), damage * water.damage());
                    skull.remove();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void explode(Player owner, Vector at, double damage) {
        World world = owner.getWorld();
        Location loc = at.toLocation(world);
        world.spawnParticle(Particle.EXPLOSION, loc, 1);
        world.spawnParticle(Particle.SMOKE, loc, 25, 0.6, 0.6, 0.6, 0.03);
        world.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.3f);
        for (LivingEntity le : world.getNearbyLivingEntities(loc, EXPLOSION_RADIUS.d() + 2)) {
            if (!AbilityUtil.canHit(owner, le)) continue;
            if (AbilityUtil.distanceToBody(at, le) <= EXPLOSION_RADIUS.d()) {
                AbilityUtil.abilityDamage(le, damage, owner);
            }
        }
    }
}
