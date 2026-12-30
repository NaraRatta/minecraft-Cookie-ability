package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.scheduler.BukkitRunnable;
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
 * 21번 - 고유능력 : 파도의 분수   [공격: 우클릭 + F]   쓸 때마다 1 → 2 → 3 → 4 → 1 ... 순서로 바뀜
 *   1·2번째 : 물방울이 뒤로 살짝 빠졌다가 앞으로 쭉 날아감. 사거리 5m + 마법 1당 1m,
 *             피해 = 공격력 20% + 마법 2당 1, 넉백
 *   3번째   : 폭 3m(반지름 1m 짜리 3개)의 파도가 바닥을 따라 앞으로 쭉 이동.
 *             위로는 5m 까지 타고 오르고, 아래로는 얼마든지 내려감. 사거리 10m + 마법 10당 1m,
 *             피해 = 마법 1당 1 + 공격력 10%, 넉백
 *   4번째   : 5초 + 마법 5당 0.5초 동안 바닥부터 다리까지 물기둥을 타고 비행.
 *             이때 좌클릭하면 1·2번째의 물방울을 날림
 *   - 쿨타임 cool_ab 7초 (매번)
 *
 * 보조능력 : 순환   [유틸: 앉기 + F]
 *   고유능력 순서를 하나 넘김 (1 → 2 ...)
 *   - 쿨타임 cool_ac 15초
 */
public class Ability21_WaveFountain implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(21, "right F", "cooldown", 7.0, "고유 쿨타임 (cool_ab)");
    private static final Patch.Val DROP_BASE_RANGE = Patch.of(21, "1·2 drop", "drop_base_range", 5.0, "물방울 사거리");
    private static final Patch.Val DROP_RANGE_PER_AP = Patch.of(21, "1·2 drop", "drop_range_per_ap", 1.0, "마법 1당 +1m");
    private static final Patch.Val DROP_ATTACK_RATIO = Patch.of(21, "1·2 drop", "drop_attack_ratio", 0.2, "공격력 20%");
    private static final Patch.Val DROP_PER_2AP = Patch.of(21, "1·2 drop", "drop_per_2ap", 1.0, "마법 2당 +1");
    private static final Patch.Val DROP_SPEED = Patch.of(21, "1·2 drop", "drop_speed", 1.0, "물방울 속도 (블록/틱)");
    private static final Patch.Val DROP_HIT_RADIUS = Patch.of(21, "1·2 drop", "drop_hit_radius", 0.9, "DROP_HIT_RADIUS");
    private static final Patch.Val DROP_KNOCKBACK = Patch.of(21, "1·2 drop", "drop_knockback", 3.0, "넉백 거리 (대략 m)");
    private static final Patch.Val WAVE_BASE_RANGE = Patch.of(21, "3 wave", "wave_base_range", 10.0, "파도 사거리");
    private static final Patch.Val WAVE_RANGE_PER_AP = Patch.ofInt(21, "3 wave", "wave_range_per_ap", 10, "마법 10당 +1m");
    private static final Patch.Val WAVE_ATTACK_RATIO = Patch.of(21, "3 wave", "wave_attack_ratio", 0.1, "공격력 10%");
    private static final Patch.Val WAVE_PER_AP = Patch.of(21, "3 wave", "wave_per_ap", 1.0, "마법 1당 +1");
    private static final Patch.Val WAVE_RADIUS = Patch.of(21, "3 wave", "wave_radius", 1.0, "파도 조각 반지름 (3개 = 폭 3m)");
    private static final Patch.Val WAVE_CLIMB = Patch.of(21, "3 wave", "wave_climb", 5.0, "위로 타고 오르는 최대 높이");
    private static final Patch.Val WAVE_SPEED = Patch.of(21, "3 wave", "wave_speed", 0.6, "파도 속도");
    private static final Patch.Val WAVE_KNOCKBACK = Patch.of(21, "3 wave", "wave_knockback", 4.0, "WAVE_KNOCKBACK");
    private static final Patch.Val FLY_BASE = Patch.of(21, "4 fly", "fly_base", 5.0, "물기둥 비행 시간");
    private static final Patch.Val FLY_PER_5AP = Patch.of(21, "4 fly", "fly_per_5ap", 0.5, "마법 5당 +0.5초");
    private static final Patch.Val FLY_SHOT_INTERVAL_MS = Patch.ofInt(21, "4 fly", "fly_shot_interval_ms", 400, "비행 중 좌클릭 물방울 간격");
    private static final Patch.Val MULTI_COOLDOWN = Patch.of(21, "right F", "multi_cooldown", 2.0, "다중 발사 : 쿨타임 +2초");
    private static final Patch.Val MULTI_DROP = Patch.of(21, "1·2 drop", "multi_drop", 0.5, "다중 발사 : 추가 물방울 = 50%");
    private static final Patch.Val MULTI_DROP_DELAY = Patch.ofInt(21, "1·2 drop", "multi_drop_delay", 3, "다중 발사 : 추가 물방울 0.15초 뒤 — 임의로 정한 값");
    private static final Patch.Val CYCLE_COOLDOWN = Patch.of(21, "sit F", "cycle_cooldown", 15.0, "순환 쿨타임 (cool_ac)");
    // ===== 여기까지 =====
    private static final int DROP_BACK_TICKS = 4;           // 뒤로 빠지는 틱
    private static final Particle.DustOptions WATER = new Particle.DustOptions(Color.fromRGB(0x3FA9F5), 1.3f);
    private static final Particle.DustOptions FOAM = new Particle.DustOptions(Color.fromRGB(0xD8F3FF), 1.0f);

    private final MinecraftCookieAbility plugin;
    /** 다음에 쓸 순서 (1~4) */
    private final Map<UUID, Integer> stage = new HashMap<>();
    /** 물기둥 비행 끝나는 시각 */
    private final Map<UUID, Long> flyUntil = new HashMap<>();
    private final Set<UUID> flightGranted = new HashSet<>();
    private final Map<UUID, Long> lastFlyShot = new HashMap<>();

    public Ability21_WaveFountain(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 21;
    }

    @Override
    public String name() {
        return "파도의 분수";
    }

    private int stageOf(Player p) {
        return stage.getOrDefault(p.getUniqueId(), 1);
    }

    private void advance(Player p) {
        stage.put(p.getUniqueId(), stageOf(p) % 4 + 1);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (AbilityUtil.isUtilCombo(player)) {
            if (!manager.isReady(player, Cool.AC)) return true;
            advance(player);
            manager.setCooldown(player, Cool.AC, CYCLE_COOLDOWN.d());
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_SPLASH, 0.6f, 1.6f);
            manager.showActionBar(player);
            return true;
        }
        if (!AbilityUtil.isAttackCombo(manager, player)) return false;
        if (flyUntil.containsKey(player.getUniqueId()) || !manager.isReady(player, Cool.AB)) return true;

        int s = stageOf(player);
        switch (s) {
            case 1, 2 -> drops(player);
            case 3 -> wave(player);
            default -> startFlying(player);
        }
        advance(player);
        if (s != 4) manager.setCooldown(player, Cool.AB, cooldown(player)); // 4번째는 비행이 끝난 뒤 쿨타임
        manager.showActionBar(player);
        return true;
    }

    /** 물기둥 비행 중 좌클릭 → 물방울 */
    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        if (!flyUntil.containsKey(player.getUniqueId())) return false;
        long now = System.currentTimeMillis();
        if (now - lastFlyShot.getOrDefault(player.getUniqueId(), 0L) >= org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(player, FLY_SHOT_INTERVAL_MS.l())) {   // 공격속도 (2026-12-01)
            lastFlyShot.put(player.getUniqueId(), now);
            drops(player);
        }
        return true;
    }

    // =========================================================================
    // 1·2 : 물방울
    // =========================================================================

    /** 다중 발사 = 쿨타임 +2초 */
    private static double cooldown(Player p) {
        return COOLDOWN.d() + (AbilityUtil.multishot(p) ? MULTI_COOLDOWN.d() : 0);
    }

    /** 물방울 (다중 발사 = 0.15초 뒤 50% 한 발 더) */
    private void drops(Player owner) {
        droplet(owner, 1);
        if (AbilityUtil.multishot(owner)) plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (owner.isOnline() && !owner.isDead()) droplet(owner, MULTI_DROP.d());
        }, MULTI_DROP_DELAY.i());
    }

    private void droplet(Player owner, double mult) {
        double ap = StatBridge.getMagic(owner);
        double range = DROP_BASE_RANGE.d() + ap * DROP_RANGE_PER_AP.d();
        double damage = (StatBridge.getAttackDamage(owner) * DROP_ATTACK_RATIO.d() + Math.floor(ap / 2) * DROP_PER_2AP.d()) * mult;
        Vector dir = owner.getEyeLocation().getDirection();
        World world = owner.getWorld();
        Vector start = owner.getEyeLocation().toVector().subtract(new Vector(0, 0.3, 0));
        world.playSound(owner.getLocation(), Sound.ENTITY_DOLPHIN_SPLASH, 1.0f, 1.3f);

        new BukkitRunnable() {
            private final Vector pos = start.clone();
            private final Set<UUID> hit = new HashSet<>();
            private int t = 0;
            private double travelled = 0;

            @Override
            public void run() {
                if (!owner.isOnline() || travelled > range) {
                    splash(world, pos);
                    cancel();
                    return;
                }
                Vector step;
                if (t++ < DROP_BACK_TICKS) {
                    step = dir.clone().multiply(-0.25); // 뒤로 살짝
                } else {
                    step = dir.clone().multiply(DROP_SPEED.d());
                    var wall = world.rayTraceBlocks(pos.toLocation(world), dir, DROP_SPEED.d(), FluidCollisionMode.NEVER, true);
                    if (wall != null) {
                        splash(world, wall.getHitPosition());
                        cancel();
                        return;
                    }
                    travelled += DROP_SPEED.d();
                }
                Vector from = pos.clone();
                pos.add(step);
                world.spawnParticle(Particle.BUBBLE_POP, pos.getX(), pos.getY(), pos.getZ(), 8, 0.15, 0.15, 0.15, 0.01);
                if (t <= DROP_BACK_TICKS) return;
                for (LivingEntity e : world.getNearbyLivingEntities(pos.toLocation(world), DROP_HIT_RADIUS.d() + 1.5)) {
                    if (!AbilityUtil.canHit(owner, e)) continue;
                    if (AbilityUtil.distanceToSegment(from, pos, e) > DROP_HIT_RADIUS.d() || !hit.add(e.getUniqueId())) continue;
                    try (var look = DamageLook.special(owner)) {
                        AbilityUtil.abilityDamage(e, damage * AbilityUtil.pierceStack(owner, hit.size() - 1), owner);   // 관통 인챈트 = 뚫을 때마다 +10%
                    }
                    Cc.push(e, Cc.Type.KNOCKBACK, AbilityUtil.knockback(dir, DROP_KNOCKBACK.d(), 0.3));
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private static void splash(World world, Vector at) {
        world.spawnParticle(Particle.SPLASH, at.getX(), at.getY(), at.getZ(), 25, 0.3, 0.3, 0.3, 0.1);
        world.playSound(at.toLocation(world), Sound.ENTITY_GENERIC_SPLASH, 0.7f, 1.4f);
    }

    // =========================================================================
    // 3 : 파도
    // =========================================================================

    private void wave(Player owner) {
        double ap = StatBridge.getMagic(owner);
        double range = WAVE_BASE_RANGE.d() + Math.floor(ap / WAVE_RANGE_PER_AP.i());
        double damage = ap * WAVE_PER_AP.d() + StatBridge.getAttackDamage(owner) * WAVE_ATTACK_RATIO.d();
        Vector forward = AbilityUtil.horizontalForward(owner);
        Vector right = AbilityUtil.horizontalRight(owner);
        World world = owner.getWorld();
        Location origin = owner.getLocation();
        boolean comeBack = AbilityUtil.multishot(owner);   // 다중 발사 : 끝까지 간 뒤 다시 돌아옴
        world.playSound(origin, Sound.ITEM_BUCKET_EMPTY, 1.2f, 0.6f);
        world.playSound(origin, Sound.WEATHER_RAIN_ABOVE, 1.0f, 0.8f);

        new BukkitRunnable() {
            private final double[] y = {origin.getY(), origin.getY(), origin.getY()};
            private final boolean[] alive = {true, true, true};
            private final Set<UUID> hit = new HashSet<>();
            private double travelled = 0;
            private boolean back = false;

            @Override
            public void run() {
                if (!owner.isOnline() || travelled < 0) {
                    cancel();
                    return;
                }
                if (!back && travelled > range) {
                    if (!comeBack) {
                        cancel();
                        return;
                    }
                    back = true;
                    hit.clear();
                    java.util.Arrays.fill(alive, true);
                }
                travelled += back ? -WAVE_SPEED.d() : WAVE_SPEED.d();
                boolean any = false;
                for (int i = 0; i < 3; i++) {
                    if (!alive[i]) continue;
                    double lateral = (i - 1) * WAVE_RADIUS.d() * 2;
                    double x = origin.getX() + forward.getX() * travelled + right.getX() * lateral;
                    double z = origin.getZ() + forward.getZ() * travelled + right.getZ() * lateral;
                    Double surface = surface(world, x, z, y[i]);
                    if (surface == null) {
                        alive[i] = false;
                        continue;
                    }
                    any = true;
                    y[i] = surface;
                    Location at = new Location(world, x, surface, z);
                    for (double h = 0.1; h <= 1.6; h += 0.5) {
                        world.spawnParticle(Particle.BUBBLE_POP, x, surface + h, z, 5, 0.5, 0.15, 0.5, 0.01);
                    }
                    world.spawnParticle(Particle.SPLASH, at.clone().add(0, 0.3, 0), 6, 0.5, 0.2, 0.5, 0.05);
                    for (LivingEntity e : world.getNearbyLivingEntities(at.clone().add(0, 1, 0), WAVE_RADIUS.d() + 0.5, 1.5, WAVE_RADIUS.d() + 0.5)) {
                        if (!AbilityUtil.canHit(owner, e) || !hit.add(e.getUniqueId())) continue;
                        try (var look = DamageLook.special(owner)) {
                            AbilityUtil.abilityDamage(e, damage, owner);
                        }
                        Cc.push(e, Cc.Type.KNOCKBACK, AbilityUtil.knockback(back ? forward.clone().multiply(-1) : forward, WAVE_KNOCKBACK.d(), 0.45));
                    }
                }
                if (!any) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** (x, z) 의 바닥 높이: 이전 높이에서 위로 최대 5m 까지 찾고, 없으면 아래로 끝까지 내려감. 너무 높은 벽이면 null */
    private static Double surface(World world, double x, double z, double fromY) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int top = (int) Math.floor(fromY + WAVE_CLIMB.d());
        Block start = world.getBlockAt(bx, (int) Math.floor(fromY), bz);
        // 지금 높이가 막혀 있으면 위로 올라갈 수 있는지 확인
        if (!start.isPassable()) {
            for (int by = start.getY() + 1; by <= top; by++) {
                Block b = world.getBlockAt(bx, by, bz);
                if (b.isPassable() && b.getRelative(0, 1, 0).isPassable()) {
                    return world.getBlockAt(bx, by - 1, bz).getBoundingBox().getMaxY();
                }
            }
            return null;
        }
        // 비어 있으면 아래로 바닥 찾기 (깊이 제한 없음 → 월드 바닥까지)
        for (int by = start.getY() - 1; by >= world.getMinHeight(); by--) {
            Block b = world.getBlockAt(bx, by, bz);
            if (!b.isPassable() || b.isLiquid()) {
                return b.isLiquid() ? by + 0.9 : b.getBoundingBox().getMaxY();
            }
        }
        return null;
    }

    // =========================================================================
    // 4 : 물기둥 비행
    // =========================================================================

    private void startFlying(Player player) {
        UUID uuid = player.getUniqueId();
        double seconds = FLY_BASE.d() + Math.floor(StatBridge.getMagic(player) / 5) * FLY_PER_5AP.d();
        flyUntil.put(uuid, System.currentTimeMillis() + (long) (seconds * 1000));
        if (!player.getAllowFlight()) {
            player.setAllowFlight(true);
            flightGranted.add(uuid);
        }
        player.setVelocity(player.getVelocity().setY(0.5));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Player p = plugin.getServer().getPlayer(uuid);
            if (p != null && flyUntil.containsKey(uuid)) p.setFlying(true);
        }, 3L);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_INSIDE, 1.0f, 1.0f);
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        Long until = flyUntil.get(player.getUniqueId());
        if (until == null) return;
        if (System.currentTimeMillis() >= until) {
            stopFlying(player);
            manager.setCooldown(player, Cool.AB, cooldown(player));
            return;
        }
        // 바닥부터 다리까지 물기둥
        Location feet = player.getLocation();
        Location ground = AbilityUtil.groundBelow(feet, 64);
        double bottom = ground != null ? ground.getY() : feet.getY() - 3;
        for (double y = bottom; y <= feet.getY() + 0.6; y += 0.35) {
            player.getWorld().spawnParticle(Particle.DUST, feet.getX(), y, feet.getZ(), 3, 0.18, 0.05, 0.18, 0, WATER);
        }
        player.getWorld().spawnParticle(Particle.BUBBLE_POP, feet.clone().add(0, 0.3, 0), 3, 0.2, 0.1, 0.2, 0.02);
        manager.showActionBar(player);
    }

    private void stopFlying(Player player) {
        UUID uuid = player.getUniqueId();
        flyUntil.remove(uuid);
        lastFlyShot.remove(uuid);
        if (flightGranted.remove(uuid)) {
            player.setFlying(false);
            player.setAllowFlight(false);
        }
        player.getWorld().spawnParticle(Particle.SPLASH, player.getLocation(), 30, 0.4, 0.2, 0.4, 0.1);
    }

    /** 비행 중에는 스스로 비행을 끌 수 없음 */
    @EventHandler(ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        if (flyUntil.containsKey(event.getPlayer().getUniqueId()) && !event.isFlying()) event.setCancelled(true);
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        int s = stageOf(player);
        Long until = flyUntil.get(player.getUniqueId());
        StringBuilder text = new StringBuilder();
        if (until != null) {
            text.append("물기둥 ").append(Cool.format(Math.max(0, (until - System.currentTimeMillis()) / 1000.0)))
                    .append("s  좌클릭: 물방울");
        } else {
            text.append("다음: ").append(s).append("번째");
        }
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC);
        if (ab > 0) text.append("  |  분수 ").append(Cool.format(ab)).append("s");
        if (ac > 0) text.append("  |  순환 ").append(Cool.format(ac)).append("s");
        if (until == null && ab <= 0 && ac <= 0) return null;
        return Component.text(text.toString(), NamedTextColor.AQUA);
    }

    @Override
    public void clear(UUID uuid) {
        Player player = plugin.getServer().getPlayer(uuid);
        if (player != null && flyUntil.containsKey(uuid)) stopFlying(player);
        flyUntil.remove(uuid);
        flightGranted.remove(uuid);
        lastFlyShot.remove(uuid);
        stage.remove(uuid);
    }
}
