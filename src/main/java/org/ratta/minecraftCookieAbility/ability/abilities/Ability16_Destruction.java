package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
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

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 16번 - 고유능력 : 파괴   [공격: 우클릭 + F]
 *   조준점의 바닥(벽·천장 무시, 12번과 같은 방식)에 0.75초 동안 원이 서서히 그려지다가, 불기둥(높이 7m)이 솟아오르며 피해.
 *   - 지정 거리 = 13m + 마법 3당 1m
 *   - 피해 = 공격력 50%
 *   - 강화: 한 번 맞추면 10초 동안 "강화 시도" 시간이 열리고, 그 안에 한 번 더 맞추면 30초 동안 강화 (피해 +100%)
 *     액션바에 "강화 시도까지 : 남은 시간" / "강화 지속시간 : 남은 시간" 으로 표시
 *   - 쿨타임 2초 (기술가속 영향 없음)
 *
 * 보조능력 : 언더게이트   [유틸: 앉기 + F]
 *   1초 선딜 뒤 분신이 땅속으로 가라앉아 사라지고, 본체는 투명·무적 상태로 지면 4m 위를 느리게 날아다님 (바닥에 불 이펙트).
 *   좌클릭 / 우클릭 / F 중 아무거나 → 매우 느려지며 불 영역이 반지름 5m 까지 커지고,
 *   다 커지면 원 전체에서 불이 솟구치며 파괴와 같은 피해를 주고 땅 위로 나옴.
 *   나온 뒤 3초 동안 피해를 받지 않음. 최대 30초 (지나면 자동으로 나옴).
 *   - 실명 중에는 파괴·언더게이트 모두 사용 불가
 *   - 게임을 나가면 즉시 해제
 *   - 쿨타임 cool_ac 80초 (나온 뒤부터, 기술가속 영향 받음)
 */
public class Ability16_Destruction implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MULTI_RATIO = Patch.of(16, "right F", "multi_ratio", 0.25, "다중 발사 : 0.3초 뒤 한 번 더 = 25% (75% 감소)");
    private static final Patch.Val MULTI_DELAY_TICKS = Patch.ofInt(16, "right F", "multi_delay_ticks", 6, "다중 발사 : 0.3초 뒤");
    private static final Patch.Val COOLDOWN = Patch.of(16, "right F", "cooldown", 2.0, "파괴 쿨타임 (기술가속 무시)");
    private static final Patch.Val BASE_RANGE = Patch.of(16, "right F", "base_range", 13.0, "지정 거리");
    private static final Patch.Val RANGE_PER_3AP = Patch.of(16, "right F", "range_per_3ap", 1.0, "마법 3당 +1m");
    private static final Patch.Val BASE_RATIO = Patch.of(16, "right F", "base_ratio", 0.5, "피해 = 공격력 50%");
    private static final Patch.Val EMPOWER_RATIO = Patch.of(16, "right F", "empower_ratio", 1.0, "강화 중 피해 +100%");
    private static final Patch.Val TRY_WINDOW_MS = Patch.ofInt(16, "right F", "try_window_ms", 10_000, "첫 적중 후 이 시간 안에 한 번 더 맞추면 강화");
    private static final Patch.Val EMPOWER_MS = Patch.ofInt(16, "right F", "empower_ms", 30_000, "강화 지속시간 (고정)");
    private static final Patch.Val PILLAR_HEIGHT = Patch.of(16, "right F", "pillar_height", 7.0, "불기둥 높이");
    private static final Patch.Val PILLAR_RADIUS = Patch.of(16, "right F", "pillar_radius", 0.9, "불기둥 반지름");
    private static final Patch.Val TELEGRAPH_TICKS = Patch.ofInt(16, "right F", "telegraph_ticks", 15, "바닥에 원이 그려지는 시간 (0.75초)");
    private static final Patch.Val UNDERGATE_COOLDOWN = Patch.of(16, "sit F", "undergate_cooldown", 80.0, "언더게이트 쿨타임 (cool_ac)");
    private static final Patch.Val WINDUP_TICKS = Patch.ofInt(16, "sit F", "windup_ticks", 20, "언더게이트 선딜 1초");
    private static final Patch.Val MAX_TICKS = Patch.ofInt(16, "sit F", "max_ticks", 30 * 20, "최대 30초");
    private static final Patch.Val MAX_RADIUS = Patch.of(16, "sit F", "max_radius", 5.0, "영역 최대 반지름");
    private static final Patch.Val GROW_TICKS = Patch.ofInt(16, "sit F", "grow_ticks", 30, "영역이 다 커지는 시간 (1.5초)");
    private static final Patch.Val AFTER_IMMUNE_TICKS = Patch.ofInt(16, "sit F", "after_immune_ticks", 60, "나온 뒤 3초 피해 무시");
    private static final Patch.Val HOVER_FLY_SPEED = Patch.of(16, "sit F", "hover_fly_speed", 0.1, "비행 속도 = 기본(0.1)의 100% (2026-11-28 : 너무 빨라 절반으로)");
    // ===== 여기까지 =====
    private static final double HOVER_HEIGHT = 4.0;          // 지면 위 높이
    private static final float CHANNEL_FLY_SPEED = 0.01f;    // 영역 넓히는 중 비행 속도
    private static final Particle.DustOptions EMBER = new Particle.DustOptions(Color.fromRGB(0xFF4500), 1.3f);

    private enum Phase { WINDUP, HOVER, CHANNEL }

    private static final class Gate {
        Phase phase = Phase.WINDUP;
        int ticks = 0;
        int channelTicks = 0;
        boolean flightGranted;
        float oldFlySpeed;
        Location last;          // 지난 틱 위치 (높이를 맞출 때 가로 속도를 유지하려고)
        BukkitRunnable task;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Gate> gates = new HashMap<>();
    /** 나온 뒤 피해 무시 중 */
    private final Set<UUID> immune = new HashSet<>();
    /** 연속 적중 수 · 마지막 적중 시각 */
    /** 강화 시도 시간이 끝나는 시각 (첫 적중 + 10초) */
    private final Map<UUID, Long> tryUntil = new HashMap<>();
    /** 강화가 끝나는 시각 */
    private final Map<UUID, Long> empoweredUntil = new HashMap<>();

    public Ability16_Destruction(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 16;
    }

    @Override
    public String name() {
        return "파괴";
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        Gate gate = gates.get(player.getUniqueId());
        if (gate != null) { // 언더게이트 중: F 만 눌러도 분출
            if (gate.phase == Phase.HOVER) startChannel(gate, player);
            return true;
        }
        boolean util = AbilityUtil.isUtilCombo(player);
        boolean attack = AbilityUtil.isAttackCombo(manager, player);
        if (!util && !attack) return false;

        if (player.hasPotionEffect(PotionEffectType.BLINDNESS)) {
            manager.flashError(player, "실명 중에는 사용할 수 없습니다");
            return true;
        }
        if (util) {
            if (manager.isReady(player, Cool.AC)) startGate(player, manager);
            return true;
        }
        destruction(player, manager);
        return true;
    }

    /** 언더게이트 중 우클릭 → 분출 */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        Gate gate = gates.get(player.getUniqueId());
        if (gate == null) return false;
        if (gate.phase == Phase.HOVER) startChannel(gate, player);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        Gate gate = gates.get(player.getUniqueId());
        if (gate == null) return false;
        if (gate.phase == Phase.HOVER) startChannel(gate, player);
        return true; // 언더게이트 중에는 공격 불가
    }

    // =========================================================================
    // 고유: 파괴
    // =========================================================================

    private void destruction(Player player, AbilityManager manager) {
        if (!manager.isReady(player, Cool.AB)) return;
        double range = BASE_RANGE.d() + Math.floor(StatBridge.getMagic(player) / 3) * RANGE_PER_3AP.d();
        Location target = AbilityUtil.findFloor(player, range);
        if (target == null) {
            manager.flashError(player, "바닥 지정 불가");
            return;
        }
        manager.set(player, Cool.AB, COOLDOWN.d()); // 기술가속 무시

        // 0.75초 동안 바닥에 원이 서서히 그려진 뒤 불기둥
        World world = target.getWorld();
        UUID uuid = player.getUniqueId();
        boolean multi = AbilityUtil.multishot(player);   // 다중 발사 : 0.3초 뒤 25% 로 한 번 더 (강화 조건 X)
        world.playSound(target, Sound.BLOCK_FIRE_AMBIENT, 1.0f, 0.6f);
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                t++;
                double progress = Math.min(1.0, t / (double) TELEGRAPH_TICKS.i());
                int points = 24;
                for (int i = 0; i <= (int) (points * progress); i++) {
                    double a = Math.PI * 2 * i / points;
                    world.spawnParticle(Particle.FLAME, target.getX() + Math.cos(a) * PILLAR_RADIUS.d(), target.getY() + 0.1,
                            target.getZ() + Math.sin(a) * PILLAR_RADIUS.d(), 1, 0, 0, 0, 0);
                }
                if (t % 3 == 0) world.spawnParticle(Particle.SMALL_FLAME, target.clone().add(0, 0.1, 0), 3,
                        PILLAR_RADIUS.d() * 0.4, 0, PILLAR_RADIUS.d() * 0.4, 0.01);
                if (t < TELEGRAPH_TICKS.i()) return;
                cancel();
                Player p = plugin.getServer().getPlayer(uuid);
                if (p == null) return;
                erupt(p, target);
                if (multi) plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                    Player q = plugin.getServer().getPlayer(uuid);
                    if (q != null && !q.isDead()) erupt(q, target, MULTI_RATIO.d(), false);
                }, MULTI_DELAY_TICKS.i());
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** 불기둥이 솟아오르며 피해 */
    private void erupt(Player player, Location target) {
        erupt(player, target, 1, true);
    }

    private void erupt(Player player, Location target, double mult, boolean countHit) {
        int level = empowerLevel(player);
        double damage = damageFor(player, level) * mult;
        World world = target.getWorld();
        boolean hitAny = false;
        for (LivingEntity e : world.getNearbyLivingEntities(target.clone().add(0, PILLAR_HEIGHT.d() / 2, 0),
                PILLAR_RADIUS.d() + 1, PILLAR_HEIGHT.d() / 2 + 0.5, PILLAR_RADIUS.d() + 1)) {
            if (!AbilityUtil.canHit(player, e)) continue;
            double dx = e.getLocation().getX() - target.getX(), dz = e.getLocation().getZ() - target.getZ();
            if (Math.sqrt(dx * dx + dz * dz) > PILLAR_RADIUS.d() + e.getWidth() / 2) continue;
            double y = e.getLocation().getY();
            if (y + e.getHeight() < target.getY() || y > target.getY() + PILLAR_HEIGHT.d()) continue;
            try (var look = DamageLook.special(player, level > 0)) {
                AbilityUtil.abilityDamage(e, damage, player);
            }
            e.setFireTicks(Math.max(e.getFireTicks(), 60));
            hitAny = true;
        }
        if (countHit) registerHit(player, hitAny);
        pillar(target, level);
    }

    /** 지금 강화 중이면 1, 아니면 0 */
    private int empowerLevel(Player player) {
        Long until = empoweredUntil.get(player.getUniqueId());
        return until != null && until > System.currentTimeMillis() ? 1 : 0;
    }

    /** 적중 기록: 첫 적중 → 10초 강화 시도 시간, 그 안에 또 적중 → 30초 강화 */
    private void registerHit(Player player, boolean hit) {
        if (!hit || empowerLevel(player) > 0) return;
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        Long window = tryUntil.get(uuid);
        if (window != null && window > now) {
            tryUntil.remove(uuid);
            empoweredUntil.put(uuid, now + EMPOWER_MS.l());
            player.playSound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1.0f, 1.6f);
            player.playSound(player.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.8f, 1.4f);
        } else {
            tryUntil.put(uuid, now + TRY_WINDOW_MS.l());
        }
        plugin.getAbilityManager().showActionBar(player);
    }

    private double damageFor(Player player, int level) {
        return StatBridge.getAttackDamage(player) * (BASE_RATIO.d() + EMPOWER_RATIO.d() * level);
    }

    private static final Particle.DustTransition EMBER_FADE =
            new Particle.DustTransition(Color.fromRGB(0xFFB000), Color.fromRGB(0xB01000), 1.2f);

    private void pillar(Location base, int level) {
        World world = base.getWorld();
        world.playSound(base, Sound.ITEM_FIRECHARGE_USE, 1.0f, 0.6f + level * 0.2f);
        world.playSound(base, Sound.ENTITY_BLAZE_SHOOT, 1.0f, 0.8f);
        world.playSound(base, Sound.BLOCK_FIRE_AMBIENT, 1.0f, 1.0f);
        // 바닥에서 한 번 확 퍼지는 불꽃
        world.spawnParticle(Particle.FLAME, base.clone().add(0, 0.1, 0), 25, PILLAR_RADIUS.d() * 0.6, 0.05, PILLAR_RADIUS.d() * 0.6, 0.08);
        world.spawnParticle(Particle.LAVA, base, 6, 0.4, 0.1, 0.4, 0);
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                if (t++ >= 10) {
                    cancel();
                    return;
                }
                double top = Math.min(PILLAR_HEIGHT.d(), PILLAR_HEIGHT.d() * t / 3.0); // 처음 3틱 동안 위로 푹 솟아오름
                for (double y = 0; y <= top; y += 0.35) {
                    double r = PILLAR_RADIUS.d() * (1 - y / (PILLAR_HEIGHT.d() * 1.6));
                    double a = t * 0.8 + y * 1.3;
                    for (int k = 0; k < 3; k++) {                       // 바깥 나선: 큰 불꽃
                        double ang = a + k * Math.PI * 2 / 3;
                        world.spawnParticle(Particle.FLAME, base.getX() + Math.cos(ang) * r, base.getY() + y,
                                base.getZ() + Math.sin(ang) * r, 1, 0, 0.05, 0, 0.01);
                    }
                    double ang2 = -a * 1.4;                              // 안쪽 반대 나선: 작은 불꽃 + 불씨 색
                    world.spawnParticle(Particle.SMALL_FLAME, base.getX() + Math.cos(ang2) * r * 0.5, base.getY() + y,
                            base.getZ() + Math.sin(ang2) * r * 0.5, 1, 0, 0.03, 0, 0.01);
                    if (((int) (y / 0.35) + t) % 3 == 0) {
                        world.spawnParticle(Particle.DUST_COLOR_TRANSITION, base.getX(), base.getY() + y, base.getZ(),
                                2, r * 0.4, 0.1, r * 0.4, 0, EMBER_FADE);
                    }
                }
                world.spawnParticle(Particle.LARGE_SMOKE, base.clone().add(0, PILLAR_HEIGHT.d(), 0), 2, 0.3, 0.2, 0.3, 0.02);
                world.spawnParticle(Particle.LAVA, base, 1, 0.3, 0.1, 0.3, 0);
                if (level > 0) {
                    world.spawnParticle(Particle.SOUL_FIRE_FLAME, base.clone().add(0, 0.2, 0), 8 * level, 0.5, 0.1, 0.5, 0.05);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** 반지름 radius 원 전체에서 불이 솟구침 (언더게이트 분출) */
    private void eruption(Location center, double radius, int level) {
        World world = center.getWorld();
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.7f);
        world.playSound(center, Sound.ITEM_FIRECHARGE_USE, 1.2f, 0.5f);
        world.playSound(center, Sound.BLOCK_LAVA_EXTINGUISH, 1.0f, 0.6f);
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                if (t++ >= 12) {
                    cancel();
                    return;
                }
                double h = Math.min(3.5, t * 0.45); // 불길이 점점 높게
                for (double x = -radius; x <= radius; x += 0.9) {
                    for (double z = -radius; z <= radius; z += 0.9) {
                        if (x * x + z * z > radius * radius) continue;
                        double px = center.getX() + x + (Math.random() - 0.5) * 0.4;
                        double pz = center.getZ() + z + (Math.random() - 0.5) * 0.4;
                        double py = center.getY() + Math.random() * h;
                        world.spawnParticle(Particle.FLAME, px, py, pz, 1, 0, 0.08, 0, 0.03);
                        if (Math.random() < 0.35) world.spawnParticle(Particle.SMALL_FLAME, px, py + 0.3, pz, 1, 0.1, 0.1, 0.1, 0.02);
                        if (Math.random() < 0.15) world.spawnParticle(Particle.DUST_COLOR_TRANSITION, px, py, pz, 1, 0.1, 0.1, 0.1, 0, EMBER_FADE);
                        if (level > 0 && Math.random() < 0.2) world.spawnParticle(Particle.SOUL_FIRE_FLAME, px, py, pz, 1, 0, 0.05, 0, 0.02);
                    }
                }
                world.spawnParticle(Particle.LAVA, center, 6, radius * 0.6, 0.1, radius * 0.6, 0);
                world.spawnParticle(Particle.LARGE_SMOKE, center.clone().add(0, h, 0), 6, radius * 0.5, 0.3, radius * 0.5, 0.02);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }


    // =========================================================================
    // 보조: 언더게이트
    // =========================================================================

    private void startGate(Player player, AbilityManager manager) {
        UUID uuid = player.getUniqueId();
        Gate gate = new Gate();
        gates.put(uuid, gate);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1.0f, 0.6f);

        gate.task = new BukkitRunnable() {
            private Mannequin clone;

            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(uuid);
                if (p == null || !p.isOnline() || p.isDead()) {
                    if (clone != null) clone.remove();
                    finish(uuid, false);
                    return;
                }
                gate.ticks++;

                if (gate.phase == Phase.WINDUP) {
                    p.getWorld().spawnParticle(Particle.FLAME, p.getLocation(), 6, 0.5, 0.1, 0.5, 0.02);
                    if (gate.ticks >= WINDUP_TICKS.i()) {
                        clone = AbilityUtil.spawnClone(p);
                        sinkClone(clone);
                        clone = null;
                        enterHover(p, gate);
                    }
                    return;
                }

                // 지면 4m 위로 고정
                Location loc = p.getLocation();
                Location ground = AbilityUtil.groundBelow(loc.clone().add(0, 1, 0), 40);
                if (ground != null) {
                    double wantY = ground.getY() + HOVER_HEIGHT;
                    // 💡 서버의 p.getVelocity() 는 실제 가로 이동을 모름 → 그대로 다시 보내면 매 틱 가로 속도가 0 으로 덮여서 느려졌음
                    //    지난 틱과의 위치 차이로 가로 속도를 유지하고, 높이만 맞춤
                    double vx = 0, vz = 0;
                    if (gate.last != null && gate.last.getWorld().equals(loc.getWorld())) {
                        vx = loc.getX() - gate.last.getX();
                        vz = loc.getZ() - gate.last.getZ();
                    }
                    p.setVelocity(new Vector(vx, (wantY - loc.getY()) * 0.3, vz));
                    if (gate.phase == Phase.HOVER && gate.ticks % 2 == 0) {
                        p.getWorld().spawnParticle(Particle.FLAME, ground.clone().add(0, 0.1, 0), 4, 0.6, 0, 0.6, 0.01);
                        AbilityUtil.ring(ground, 1.0, EMBER, 12);
                    }
                }
                gate.last = loc;
                if (!p.isFlying()) p.setFlying(true);

                if (gate.phase == Phase.HOVER && gate.ticks >= WINDUP_TICKS.i() + MAX_TICKS.i()) startChannel(gate, p);

                if (gate.phase == Phase.CHANNEL) {
                    gate.channelTicks++;
                    double radius = MAX_RADIUS.d() * Math.min(1.0, gate.channelTicks / (double) GROW_TICKS.i());
                    Location center = ground != null ? ground : loc;
                    AbilityUtil.ring(center, radius, EMBER, (int) (12 + radius * 8));
                    p.getWorld().spawnParticle(Particle.FLAME, center.clone().add(0, 0.1, 0), (int) (radius * 6),
                            radius * 0.6, 0, radius * 0.6, 0.01);
                    if (gate.channelTicks >= GROW_TICKS.i()) emerge(p, center);
                }
                manager.showActionBar(p);
            }
        };
        gate.task.runTaskTimer(plugin, 1L, 1L);
    }

    private void sinkClone(Mannequin clone) {
        clone.setGravity(false);
        clone.getWorld().playSound(clone.getLocation(), Sound.BLOCK_LAVA_POP, 1.0f, 0.6f);
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                if (!clone.isValid() || t++ >= 20) {
                    clone.remove();
                    cancel();
                    return;
                }
                Location l = clone.getLocation().subtract(0, 0.1, 0);
                clone.teleport(l);
                clone.getWorld().spawnParticle(Particle.FLAME, l.clone().add(0, 0.1, 0), 4, 0.4, 0, 0.4, 0.01);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void enterHover(Player p, Gate gate) {
        gate.phase = Phase.HOVER;
        gate.oldFlySpeed = p.getFlySpeed();
        if (!p.getAllowFlight()) {
            p.setAllowFlight(true);
            gate.flightGranted = true;
        }
        p.setFlying(true);
        p.setFlySpeed((float) HOVER_FLY_SPEED.d());
        p.setInvulnerable(true);
        for (Player other : plugin.getServer().getOnlinePlayers()) {
            if (other != p) other.hidePlayer(plugin, p);
        }
        p.addPotionEffect(new org.bukkit.potion.PotionEffect(PotionEffectType.INVISIBILITY, MAX_TICKS.i() + 100, 0, false, false));
    }

    private void startChannel(Gate gate, Player p) {
        if (gate.phase != Phase.HOVER) return;
        gate.phase = Phase.CHANNEL;
        gate.channelTicks = 0;
        p.setFlySpeed(CHANNEL_FLY_SPEED);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BLAZE_AMBIENT, 1.0f, 0.5f);
    }

    /** 다 커진 영역에 파괴와 같은 피해를 주고 땅 위로 나옴 */
    private void emerge(Player p, Location center) {
        int level = empowerLevel(p);
        double damage = damageFor(p, level);
        boolean hitAny = false;
        for (LivingEntity e : center.getWorld().getNearbyLivingEntities(center, MAX_RADIUS.d(), 3, MAX_RADIUS.d())) {
            if (!AbilityUtil.canHit(p, e)) continue;
            double dx = e.getLocation().getX() - center.getX(), dz = e.getLocation().getZ() - center.getZ();
            if (Math.sqrt(dx * dx + dz * dz) > MAX_RADIUS.d()) continue;
            try (var look = DamageLook.special(p, level > 0)) {
                AbilityUtil.abilityDamage(e, damage, p);
            }
            e.setFireTicks(Math.max(e.getFireTicks(), 60));
            hitAny = true;
        }
        registerHit(p, hitAny);
        eruption(center, MAX_RADIUS.d(), level);
        center.getWorld().spawnParticle(Particle.EXPLOSION, center.clone().add(0, 0.5, 0), 3, 1, 0.2, 1, 0);

        Location out = center.clone();
        out.setYaw(p.getLocation().getYaw());
        out.setPitch(p.getLocation().getPitch());
        finish(p.getUniqueId(), true);
        p.teleport(out);
        p.setFallDistance(0);
    }

    /** 언더게이트 끝 (나오기 / 접속 종료) */
    private void finish(UUID uuid, boolean afterImmunity) {
        Gate gate = gates.remove(uuid);
        if (gate == null) return;
        if (gate.task != null) gate.task.cancel();
        Player p = plugin.getServer().getPlayer(uuid);
        if (p != null) {
            if (gate.phase != Phase.WINDUP) {
                p.setFlySpeed(gate.oldFlySpeed > 0 ? gate.oldFlySpeed : 0.1f);
                if (gate.flightGranted) {
                    p.setFlying(false);
                    p.setAllowFlight(false);
                }
                p.removePotionEffect(PotionEffectType.INVISIBILITY);
                p.setInvulnerable(false);
                for (Player other : plugin.getServer().getOnlinePlayers()) other.showPlayer(plugin, p);
            }
            plugin.getAbilityManager().setCooldown(p, Cool.AC, UNDERGATE_COOLDOWN.d());
        }
        if (afterImmunity) {
            immune.add(uuid);
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> immune.remove(uuid), AFTER_IMMUNE_TICKS.i());
        }
    }

    /** 나온 뒤 3초 피해 무시 + 언더게이트 중 피해 무시 */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamaged(EntityDamageEvent event) {
        UUID uuid = event.getEntity().getUniqueId();
        Gate gate = gates.get(uuid);
        if (immune.contains(uuid) || (gate != null && gate.phase != Phase.WINDUP)) event.setCancelled(true);
    }

    /** 언더게이트 중에는 상호작용 불가 */
    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        Gate gate = gates.get(event.getPlayer().getUniqueId());
        if (gate != null && gate.phase != Phase.WINDUP) event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player p && gates.containsKey(p.getUniqueId())
                && !AbilityUtil.isDealingAbilityDamage()) {
            event.setCancelled(true);
        }
    }

    /** 비행 강제: 더블 점프로 비행을 끄지 못하게 */
    @EventHandler(ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        Gate gate = gates.get(event.getPlayer().getUniqueId());
        if (gate != null && gate.phase != Phase.WINDUP && !event.isFlying()) event.setCancelled(true);
    }

    /** 나중에 들어온 사람에게도 안 보이게 */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        for (Map.Entry<UUID, Gate> e : gates.entrySet()) {
            if (e.getValue().phase == Phase.WINDUP) continue;
            Player hidden = plugin.getServer().getPlayer(e.getKey());
            if (hidden != null) event.getPlayer().hidePlayer(plugin, hidden);
        }
    }

    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    /** 강화 시도·강화 시간이 남아 있으면 액션바 계속 갱신 */
    @Override
    public void onTick(Player player, AbilityManager manager) {
        long now = System.currentTimeMillis();
        UUID uuid = player.getUniqueId();
        Long emp = empoweredUntil.get(uuid), window = tryUntil.get(uuid);
        if ((emp != null && emp > now) || (window != null && window > now)) manager.showActionBar(player);
        if (emp != null && emp <= now) empoweredUntil.remove(uuid);
        if (window != null && window <= now) tryUntil.remove(uuid);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Gate gate = gates.get(player.getUniqueId());
        if (gate != null) {
            if (gate.phase == Phase.WINDUP) return Component.text("언더게이트 준비 중...", NamedTextColor.RED);
            if (gate.phase == Phase.CHANNEL) return Component.text("분출 중...", NamedTextColor.GOLD);
            double left = Math.max(0, (WINDUP_TICKS.i() + MAX_TICKS.i() - gate.ticks) / 20.0);
            return Component.text("언더게이트 " + Cool.format(left) + "s  좌클릭 / 우클릭 / F 로 분출", NamedTextColor.RED);
        }
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC);
        long now = System.currentTimeMillis();
        StringBuilder text = new StringBuilder();
        Long emp = empoweredUntil.get(player.getUniqueId());
        Long window = tryUntil.get(player.getUniqueId());
        if (emp != null && emp > now) {
            text.append("강화 지속시간 : ").append(Cool.format((emp - now) / 1000.0)).append("s");
        } else if (window != null && window > now) {
            text.append("강화 시도까지 : ").append(Cool.format((window - now) / 1000.0)).append("s");
        }
        if (ab <= 0 && ac <= 0 && text.isEmpty()) return null;
        if (ab > 0) text.append(text.isEmpty() ? "" : "  |  ").append("파괴 ").append(Cool.format(ab)).append("s");
        if (ac > 0) text.append(text.isEmpty() ? "" : "  |  ").append("언더게이트 ").append(Cool.format(ac)).append("s");
        return Component.text(text.toString(), NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        finish(uuid, false);
        immune.remove(uuid);
        tryUntil.remove(uuid);
        empoweredUntil.remove(uuid);
    }
}
