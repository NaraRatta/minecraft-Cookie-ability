package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Material;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.auric.AuricGear;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 14번 - 고유능력 : 염화   [앉기 + F]  (요이미야 참고, 2026-12-03 새로 조정)
 *   9초 동안 공격력 +35%, 화살 소모 없음. 활 · 석궁 좌클릭을 누를 때마다 순서대로 (5번이 한 바퀴)
 *     1 = 35% 화살, 0.15초 뒤 한 발 더 / 2 = 68% / 3 = 92% / 4 = 125% / 5 = 히트스캔 160%, 쏘고 0.6초 딜레이
 *     간격 0.3초 (활의 기본 공격속도 기준, 성급함 등으로 달라짐). 10번 누르면 (= 12발) 바로 끝
 *   맞은 대상은 5초 동안 1초마다 공격력 25% (불 대신 자체 효과, 무기 효과 X). 화살 · 히트스캔 = 내가 활로 때린 피해, 무적시간 무시
 *   끝난 뒤 쿨타임 cool_ab 12초. 좌클릭 화살 : 마법 3당 속도 +1m/s, 떨어지는 속도(중력) -0.1m/s²
 *
 * 추적 폭죽   [활 우클릭 꾹]  (염화와 상관없이 언제나)
 *   끝까지 당긴 뒤 0.4초마다 1 → 2 → 3단. 조준점에서 가장 가까운 대상 위에 이름 표시 (나만) →
 *   놓으면 화살 대신 단수만큼 폭죽이 대상을 추적, 하나당 공격력 25%. 대상이 없으면 그냥 화살
 *
 * 보조능력 : 폭죽   [활을 들고 Q]
 *   위로 뛰어오른 뒤 꼭대기에서 1초 동안 느린 낙하, 그 자리에서 폭죽이 터지며 주변에 공격력 50% 피해.
 *   - 쿨타임 cool_ac 30초
 */
public class Ability14_Yoimiya implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(14, "sit F", "cooldown", 12.0, "염화 쿨타임 (끝난 뒤, cool_ab)");
    private static final Patch.Val DURATION_MS = Patch.ofInt(14, "sit F", "duration_ms", 9000, "염화 지속시간");
    private static final Patch.Val ATTACK_BONUS = Patch.of(14, "sit F", "attack_bonus", 0.35, "공격력 +35%");
    private static final Patch.Val MAX_CLICKS = Patch.ofInt(14, "sit F", "max_clicks", 10, "이만큼 쏘면 바로 끝");
    private static final Patch.Val SHOTS = Patch.ofList(14, "sit F", "shots", new double[]{0.35, 0.68, 0.92, 1.25, 1.60}, "사격 순서별 공격력 비율 (마지막 = 히트스캔)");
    private static final Patch.Val SHOT_GAP = Patch.of(14, "sit F", "shot_gap", 0.3, "초");
    private static final Patch.Val LAST_GAP = Patch.of(14, "sit F", "last_gap", 0.6, "초");
    private static final Patch.Val DOUBLE_GAP = Patch.of(14, "sit F", "double_gap", 0.15, "초");
    private static final Patch.Val SCAN_RANGE = Patch.of(14, "sit F", "scan_range", 60, "히트스캔 사거리 — 임의로 정한 값");
    private static final Patch.Val BURN_RATIO = Patch.of(14, "sit F", "burn_ratio", 0.25, "1초마다");
    private static final Patch.Val BURN_SECONDS = Patch.ofInt(14, "sit F", "burn_seconds", 5, "예전 불화살과 같은 시간 — 임의로 정한 값");
    private static final Patch.Val ARROW_SPEED = Patch.of(14, "sit F", "arrow_speed", 3.0, "좌클릭 화살 속도 (풀차징 활과 같음)");
    private static final Patch.Val MAGIC_PER_STEP = Patch.of(14, "sit F", "magic_per_step", 3.0, "마법 3당 1단계");
    private static final Patch.Val SPEED_PER_STEP = Patch.of(14, "sit F", "speed_per_step", 1.0 / 20.0, "화살 속도 +1m/s (블록/틱)");
    private static final Patch.Val GRAVITY_CUT_PER_STEP = Patch.of(14, "sit F", "gravity_cut_per_step", 0.1 / 400.0, "중력 -0.1m/s² (블록/틱²)");
    private static final Patch.Val ROCKET_RATIO = Patch.of(14, "right bow", "rocket_ratio", 0.25, "ROCKET_RATIO");
    private static final Patch.Val STAGE_TICKS = Patch.ofInt(14, "right bow", "stage_ticks", 8, "0.4초마다 1단");
    private static final Patch.Val MAX_STAGE = Patch.ofInt(14, "right bow", "max_stage", 3, "0.4초마다 1단");
    private static final Patch.Val MULTI_STAGES = Patch.ofInt(14, "right bow", "multi_stages", 2, "다중 발사 : 최대 단수 + (3 → 5) — 임의로 정한 값");
    private static final Patch.Val MULTI_EXTRA = Patch.of(14, "sit F", "multi_extra", 0.25, "다중 발사 : 추가 화살 = 그 사격의 25% (75% 감소)");
    private static final Patch.Val MULTI_DELAY_TICKS = Patch.ofInt(14, "sit F", "multi_delay_ticks", 2, "다중 발사 : 0.1초 뒤");
    private static final Patch.Val LOCK_RANGE = Patch.of(14, "right bow", "lock_range", 40, "조준점에서 30도 안 — 임의로 정한 값");
    private static final Patch.Val ROCKET_SPEED = Patch.of(14, "right bow", "rocket_speed", 1.1, "블록/틱 — 임의로 정한 값");
    private static final Patch.Val ROCKET_LIFE = Patch.ofInt(14, "right bow", "rocket_life", 100, "5초 — 임의로 정한 값");
    private static final Patch.Val FIREWORK_COOLDOWN = Patch.of(14, "Q", "firework_cooldown", 30.0, "폭죽 쿨타임 (cool_ac)");
    private static final Patch.Val BURST_RATIO = Patch.of(14, "Q", "burst_ratio", 0.5, "폭죽 피해 = 공격력 50%");
    private static final Patch.Val BURST_RADIUS = Patch.of(14, "Q", "burst_radius", 3.5, "폭죽 범위");
    private static final Patch.Val BURN_SECONDS_BURST = Patch.ofInt(14, "Q", "burn_seconds_burst", 2, "폭죽 (Q) — 예전과 같은 시간");
    private static final Patch.Val JUMP_HEIGHT = Patch.of(14, "Q", "jump_height", 3.5, "폭죽 점프 높이");
    // ===== 여기까지 =====
    private static final double BOW_SPEED = 4.0;            // 간격 기준 공격속도 (활 = 맨손과 같은 4)
    private static final int FULL_DRAW = 20;   // 0.4초마다 1단
    private static final double LOCK_ANGLE = 30;   // 조준점에서 30도 안 — 임의로 정한 값
    private static final int APEX_TICKS = 8;                // 꼭대기까지 걸리는 틱
    private static final int SLOW_FALL_TICKS = 20;          // 느린 낙하 1초
    private static final double ARROW_GRAVITY = 0.05;       // 바닐라 화살 중력 (블록/틱²)
    private static final long GUI_DROP_WINDOW_MS = 100;     // 인벤토리에서 버리는 건 Q 로 안 봄

    private static final Particle.DustOptions BURN_DUST = new Particle.DustOptions(Color.fromRGB(0xFF7A20), 1.2f);

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey modKey;
    private final NamespacedKey arrowKey;
    /** 염화 끝나는 시각 */
    private final Map<UUID, Long> activeUntil = new HashMap<>();
    /** 다음에 좌클릭으로 쏠 수 있는 시각 · 이번 염화에서 쏜 횟수 */
    private final Map<UUID, Long> nextShot = new HashMap<>();
    private final Map<UUID, Integer> clicks = new HashMap<>();
    /** 능력 화살 → 쏠 때의 기록 */
    private final Map<UUID, Shot> shots = new HashMap<>();
    private final Map<UUID, AbilityUtil.Pierce> pierces = new HashMap<>();   // 관통 (화살마다)
    private final Map<UUID, Burn> burns = new HashMap<>();
    private final Map<UUID, Charge> charges = new HashMap<>();
    private final java.util.Set<Rocket> rockets = new java.util.HashSet<>();
    private boolean burning;                                // 지속 피해를 주는 중 (넉백 X)

    private record Shot(AbstractArrow arrow, UUID owner, double damage, double atk, ItemStack weapon) {}

    private static final class Burn {
        LivingEntity target;
        UUID owner;
        double damage;
        int left, tick;
    }

    private static final class Charge {
        int stage;
        LivingEntity target;
        TextDisplay label;
    }

    private static final class Rocket {
        final WaterShot water = new WaterShot(ROCKET_SPEED.d() * ROCKET_LIFE.i());
        UUID owner;
        LivingEntity target;
        Location pos;
        Vector dir;
        double damage;
        ItemStack weapon;
        ItemDisplay display;
        int age;
    }

    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();

    public Ability14_Yoimiya(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.modKey = new NamespacedKey(plugin, "ability14_attack");
        this.arrowKey = new NamespacedKey(plugin, "ability14_arrow");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 14;
    }

    @Override
    public String name() {
        return "염화";
    }

    private boolean isActive(Player player) {
        Long until = activeUntil.get(player.getUniqueId());
        return until != null && until > System.currentTimeMillis();
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (AbilityUtil.isUtilCombo(player)) {             // 앉기 + F : 염화
            if (activeUntil.containsKey(player.getUniqueId()) || !manager.isReady(player, Cool.AB)) return true;
            clicks.remove(player.getUniqueId());
            nextShot.remove(player.getUniqueId());
            activeUntil.put(player.getUniqueId(), System.currentTimeMillis() + DURATION_MS.l());
            AttributeInstance attack = player.getAttribute(Attribute.ATTACK_DAMAGE);
            if (attack != null) {
                attack.removeModifier(modKey);
                attack.addModifier(new AttributeModifier(modKey, ATTACK_BONUS.d(), AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            }
            player.getWorld().playSound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1.0f, 1.3f);
            manager.showActionBar(player);
            return true;
        }
        return false;
    }

    private static boolean bow(ItemStack it) {
        return it.getType() == Material.BOW || it.getType() == Material.CROSSBOW;
    }

    /** 간격 배율 : 활의 기본 공격속도 (4) = 1. 성급함 등으로 빨라지면 최대 2배까지 */
    private static double gapMult(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.ATTACK_SPEED);
        return a == null ? 1 : Math.max(0.5, BOW_SPEED / Math.max(0.05, a.getValue()));
    }

    /** 염화 중 활을 들고 좌클릭 : 누를 때마다 다음 사격 */
    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        if (!isActive(player) || !bow(AbilityUtil.mainHand(player))) return false;
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        if (now < nextShot.getOrDefault(id, 0L)) return true;
        int n = clicks.merge(id, 1, Integer::sum);
        int step = (n - 1) % SHOTS.len();
        double mult = gapMult(player);
        boolean last = step == SHOTS.len() - 1;
        nextShot.put(id, now + (long) ((last ? LAST_GAP.d() : SHOT_GAP.d()) * mult * 1000));
        if (last) scan(player, SHOTS.d(step));
        else shoot(player, SHOTS.d(step));
        if (AbilityUtil.multishot(player)) {               // 다중 발사 : 사격마다 0.1초 뒤 25% 화살 한 발 더
            double extra = SHOTS.d(step) * MULTI_EXTRA.d();
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline() && !player.isDead() && isActive(player) && bow(AbilityUtil.mainHand(player))) shoot(player, extra);
            }, MULTI_DELAY_TICKS.i());
        }
        if (step == 0) {                                    // 첫 사격 : 0.15초 뒤 한 발 더
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline() && !player.isDead() && isActive(player) && bow(AbilityUtil.mainHand(player))) shoot(player, SHOTS.d(0));
            }, Math.max(1, Math.round(DOUBLE_GAP.d() * 20 * mult)));
        }
        if (n >= MAX_CLICKS.i()) {
            end(player);
            manager.setCooldown(player, Cool.AB, COOLDOWN.d());
        }
        return true;
    }

    private void shoot(Player player, double ratio) {
        AbilityUtil.useWear(player, null);
        double steps = Math.floor(StatBridge.getMagic(player) / MAGIC_PER_STEP.d());
        double speed = ARROW_SPEED.d() + steps * SPEED_PER_STEP.d();
        Arrow arrow = player.launchProjectile(Arrow.class, player.getEyeLocation().getDirection().multiply(speed));
        double lift = Math.min(ARROW_GRAVITY, steps * GRAVITY_CUT_PER_STEP.d());   // 매 틱 위로 보정 = 중력이 그만큼 약함
        if (lift > 0) {
            new org.bukkit.scheduler.BukkitRunnable() {
                @Override
                public void run() {
                    if (!arrow.isValid() || arrow.isOnGround() || arrow.isInBlock()) {
                        cancel();
                        return;
                    }
                    arrow.setVelocity(arrow.getVelocity().add(new Vector(0, lift, 0)));
                }
            }.runTaskTimer(plugin, 1L, 1L);
        }
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setPersistent(false);
        arrow.setCritical(true);
        double atk = StatBridge.getBowAttack(player);
        shots.put(arrow.getUniqueId(), new Shot(arrow, player.getUniqueId(), atk * ratio, atk, AbilityUtil.mainHand(player).clone()));
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1.0f, 1.2f);
    }

    /** 다섯 번째 사격 : 히트스캔 */
    private void scan(Player p, double ratio) {
        AbilityUtil.useWear(p, null);
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        double atk = StatBridge.getBowAttack(p);
        double range = WaterShot.clip(w, eye.toVector(), dir, SCAN_RANGE.d());
        RayTraceResult hit = w.rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, 0.2, e -> target(p, e));
        double len = hit == null ? range : hit.getHitPosition().distance(eye.toVector());
        Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(0xFFB000), 1.3f);
        for (double d = 1; d < len; d += 0.4) {
            Location at = eye.clone().add(dir.clone().multiply(d));
            w.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, gold);
            if ((int) (d * 5) % 4 == 0) w.spawnParticle(Particle.SMALL_FLAME, at, 1, 0.03, 0.03, 0.03, 0.005);
        }
        w.playSound(eye, Sound.ITEM_CROSSBOW_SHOOT, 1.2f, 0.8f);
        w.playSound(eye, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.0f, 1.2f);
        if (hit != null && hit.getHitEntity() instanceof LivingEntity le) {
            w.spawnParticle(Particle.FIREWORK, hit.getHitPosition().toLocation(w), 20, 0.1, 0.1, 0.1, 0.12);
            try (var look = DamageLook.special(p)) {
                AbilityUtil.bowDamage(le, atk * ratio, p, AbilityUtil.mainHand(p).clone(), AbilityUtil.Kind.HITSCAN);
            }
            burn(le, p, atk, BURN_SECONDS.i());
            AbilityUtil.hitscanPierce(p, eye, dir, range, 0.2, le, (t, d2, pm) -> {   // 관통 인챈트
                try (var look = DamageLook.special(p)) {
                    AbilityUtil.bowDamage(t, atk * ratio * pm, p, AbilityUtil.mainHand(p).clone(), AbilityUtil.Kind.HITSCAN);
                }
                burn(t, p, atk, BURN_SECONDS.i());
            });
        }
    }

    private static boolean target(Player p, Entity e) {
        return AbilityUtil.canHit(p, e);
    }

    /** 활을 당겨 쏠 때 : 추적 폭죽이 준비됐으면 화살 대신 폭죽, 염화 중이면 소모 없음 + 지속 피해 화살 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player) || plugin.getAbilityManager().getAbility(player) != this) return;
        Charge c = charges.remove(player.getUniqueId());
        if (c != null) removeLabel(c);
        if (c != null && c.stage > 0 && c.target != null && c.target.isValid() && !c.target.isDead()
                && event.getBow() != null && event.getBow().getType() == Material.BOW) {
            event.setCancelled(true);
            rockets(player, c.target, c.stage, event.getBow().clone());
            plugin.getServer().getScheduler().runTask(plugin, player::updateInventory);
            return;
        }
        if (!isActive(player)) return;
        event.setConsumeItem(false);
        if (event.getProjectile() instanceof AbstractArrow arrow) {
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            arrow.getPersistentDataContainer().set(arrowKey, PersistentDataType.DOUBLE,
                    StatBridge.getBowAttack(player, event.getBow()) * Math.min(1, arrow.getVelocity().length() / 3));      // 당긴 정도만큼
        }
        player.updateInventory();
    }

    /** 능력 화살 = 바닐라 화살 피해 대신 내가 활로 때린 피해 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArrowHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow)) return;
        Shot shot = shots.get(arrow.getUniqueId());
        if (shot == null) {
            if (event.getHitEntity() instanceof LivingEntity le && arrow.getPersistentDataContainer().has(arrowKey, PersistentDataType.DOUBLE))
                le.setNoDamageTicks(0);                     // 당겨 쏜 화살도 무적시간 무시
            return;
        }
        if (event.getHitEntity() == null) {
            shots.remove(arrow.getUniqueId());
            pierces.remove(arrow.getUniqueId());
            return;
        }
        event.setCancelled(true);
        Player owner = plugin.getServer().getPlayer(shot.owner());
        if (owner == null || !target(owner, event.getHitEntity())) return;      // 나 · 크리에이티브 = 통과
        LivingEntity le = (LivingEntity) event.getHitEntity();
        AbilityUtil.Pierce pc = pierces.computeIfAbsent(arrow.getUniqueId(), k -> new AbilityUtil.Pierce(owner));
        if (!pc.fresh(le)) return;                                              // 관통 : 이미 뚫은 대상 = 통과
        double pm = pc.mult();
        if (!pc.after(le)) {
            shots.remove(arrow.getUniqueId());
            pierces.remove(arrow.getUniqueId());
            arrow.remove();
        }
        le.getWorld().playSound(le.getLocation(), Sound.ENTITY_ARROW_HIT, 1.0f, 1.2f);
        owner.playSound(owner.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.4f, 1.2f);
        AbilityUtil.bowDamage(le, shot.damage() * pm, owner, shot.weapon(), AbilityUtil.Kind.PROJECTILE, arrow.getLocation().toVector().subtract(arrow.getVelocity()));
        burn(le, owner, shot.atk(), BURN_SECONDS.i());
    }

    /** 염화 중 당겨 쏜 화살 (피해는 바닐라 그대로) → 지속 피해 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrawnArrow(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof AbstractArrow arrow) || !(arrow.getShooter() instanceof Player p)
                || !(event.getEntity() instanceof LivingEntity le) || le == p) return;
        Double atk = arrow.getPersistentDataContainer().get(arrowKey, PersistentDataType.DOUBLE);
        if (atk == null) return;
        burn(le, p, atk, BURN_SECONDS.i());
        plugin.getServer().getScheduler().runTask(plugin, () -> le.setNoDamageTicks(0));
    }

    // =========================================================================
    // 지속 피해 (불 대신)
    // =========================================================================

    private void burn(LivingEntity le, Player owner, double atk, int seconds) {
        if (le.isDead()) return;
        Burn b = burns.computeIfAbsent(le.getUniqueId(), k -> new Burn());
        b.target = le;
        b.owner = owner.getUniqueId();
        b.damage = atk * BURN_RATIO.d();
        b.left = Math.max(b.left, seconds);                 // 다시 맞으면 시간만 다시 (1초 시계는 그대로)
    }

    private void tickBurns() {
        for (Map.Entry<UUID, Burn> en : new ArrayList<>(burns.entrySet())) {
            Burn b = en.getValue();
            if (!b.target.isValid() || b.target.isDead() || b.left <= 0) {
                burns.remove(en.getKey());
                continue;
            }
            b.tick++;
            Location at = b.target.getLocation().add(0, b.target.getHeight() / 2, 0);
            double r = b.target.getWidth() / 2 + 0.25;
            double a = b.tick * 0.35;
            for (int i = 0; i < 2; i++) {                   // 몸 둘레를 도는 불꽃
                double x = at.getX() + Math.cos(a + i * Math.PI) * r, z = at.getZ() + Math.sin(a + i * Math.PI) * r;
                double y = at.getY() + Math.sin(a * 0.6 + i) * b.target.getHeight() * 0.4;
                at.getWorld().spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, BURN_DUST);
            }
            if (b.tick % 20 != 0) continue;
            b.left--;
            Player owner = plugin.getServer().getPlayer(b.owner);
            if (owner == null) continue;
            at.getWorld().spawnParticle(Particle.FLAME, at, 8, r * 0.5, 0.4, r * 0.5, 0.02);
            at.getWorld().playSound(at, Sound.ENTITY_PLAYER_HURT_ON_FIRE, 0.4f, 1.4f);
            burning = true;
            try {
                b.target.setNoDamageTicks(0);
                try (var look = DamageLook.minor(owner)) {
                    AuricGear.plainDamage(b.target, b.damage, owner);
                }
                b.target.setNoDamageTicks(0);
            } finally {
                burning = false;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onKnock(io.papermc.paper.event.entity.EntityKnockbackEvent event) {
        if (burning) event.setCancelled(true);
    }

    // =========================================================================
    // 추적 폭죽 (활을 끝까지 당긴 뒤)
    // =========================================================================

    private void tickAll() {
        tickBurns();
        for (Rocket r : new ArrayList<>(rockets)) tickRocket(r);
        if (!shots.isEmpty()) shots.values().removeIf(x -> !x.arrow().isValid());
        if (!pierces.isEmpty()) pierces.keySet().removeIf(k -> !shots.containsKey(k));
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            if (plugin.getAbilityManager().getAbility(p) == this) tickCharge(p);
        }
    }

    private void tickCharge(Player p) {
        UUID id = p.getUniqueId();
        if (p.isDead() || !p.hasActiveItem() || p.getActiveItem().getType() != Material.BOW) {
            Charge c = charges.remove(id);
            if (c != null) removeLabel(c);
            return;
        }
        double gap = STAGE_TICKS.i() * gapMult(p);
        int over = p.getActiveItemUsedTime() - FULL_DRAW;
        if (over < 0) return;
        Charge c = charges.computeIfAbsent(id, k -> new Charge());
        int stage = Math.min(MAX_STAGE.i() + (AbilityUtil.multishot(p) ? MULTI_STAGES.i() : 0), (int) (over / gap));   // 다중 발사 = 최대 단수 +2
        if (stage > c.stage) {
            c.stage = stage;
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 0.9f + 0.3f * stage);
        }
        LivingEntity t = lock(p);
        if (t != c.target) {
            removeLabel(c);
            c.target = t;
        }
        if (t == null) return;
        Location at = t.getLocation().add(0, t.getHeight() + 0.6, 0);
        at.setYaw(0);
        at.setPitch(0);
        if (c.label == null || !c.label.isValid()) {
            c.label = t.getWorld().spawn(at, TextDisplay.class, d -> {
                d.setVisibleByDefault(false);
                d.setPersistent(false);
                d.setBillboard(Display.Billboard.CENTER);
                d.setSeeThrough(true);
                d.setTeleportDuration(1);
                d.setBrightness(new Display.Brightness(15, 15));
            });
            p.showEntity(plugin, c.label);
        }
        c.label.teleport(at);
        c.label.text(Component.text("◎ ", NamedTextColor.GOLD).append(t.name().colorIfAbsent(NamedTextColor.WHITE))
                .append(Component.text("  " + c.stage + "단", NamedTextColor.YELLOW)));
    }

    private static void removeLabel(Charge c) {
        if (c.label != null) c.label.remove();
        c.label = null;
    }

    /** 조준점에서 가장 가까운 (각도) 보이는 대상 */
    private static LivingEntity lock(Player p) {
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection();
        LivingEntity best = null;
        double bestAngle = Math.toRadians(LOCK_ANGLE);
        for (LivingEntity e : eye.getWorld().getNearbyLivingEntities(eye, LOCK_RANGE.d())) {
            if (!target(p, e) || e instanceof Player o && !p.canSee(o)) continue;
            Vector to = e.getBoundingBox().getCenter().subtract(eye.toVector());
            if (to.lengthSquared() < 1e-4 || to.lengthSquared() > LOCK_RANGE.d() * LOCK_RANGE.d()) continue;
            double a = look.angle(to);
            if (a < bestAngle && p.hasLineOfSight(e)) {
                bestAngle = a;
                best = e;
            }
        }
        return best;
    }

    private void rockets(Player p, LivingEntity target, int count, ItemStack weapon) {
        AbilityUtil.useWear(p, weapon);
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector right = AbilityUtil.horizontalRight(p);
        double damage = StatBridge.getBowAttack(p) * ROCKET_RATIO.d();
        for (int i = 0; i < count; i++) {
            Rocket r = new Rocket();
            r.owner = p.getUniqueId();
            r.target = target;
            r.damage = damage;
            r.weapon = weapon;
            r.dir = eye.getDirection().add(right.clone().multiply((i - (count - 1) / 2.0) * 0.7)).add(new Vector(0, 0.35, 0)).normalize();
            r.pos = eye.clone().add(0, -0.2, 0);
            r.pos.setYaw(0);
            r.pos.setPitch(0);
            r.display = w.spawn(r.pos, ItemDisplay.class, d -> {
                d.setPersistent(false);
                d.setItemStack(new ItemStack(Material.FIREWORK_ROCKET));
                d.setBillboard(Display.Billboard.CENTER);
                d.setTeleportDuration(1);
                d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.6f), new Quaternionf()));
            });
            rockets.add(r);
        }
        w.playSound(eye, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.2f, 1.1f);
        p.swingMainHand();
    }

    private void tickRocket(Rocket r) {
        Player owner = plugin.getServer().getPlayer(r.owner);
        boolean alive = r.target.isValid() && !r.target.isDead() && r.target.getWorld() == r.pos.getWorld();
        if (owner == null || !alive || ++r.age > ROCKET_LIFE.i()) {
            pop(r);
            return;
        }
        Vector to = r.target.getBoundingBox().getCenter().subtract(r.pos.toVector());
        double turn = Math.min(1, 0.12 + r.age * 0.03);     // 처음엔 크게 휘고 점점 정확히
        if (to.lengthSquared() > 1e-6) r.dir = r.dir.multiply(1 - turn).add(to.normalize().multiply(turn));
        if (r.dir.lengthSquared() < 1e-6) r.dir = new Vector(0, 1, 0);
        r.dir.normalize();
        World w = r.pos.getWorld();
        double step = ROCKET_SPEED.d() * r.water.speed();
        RayTraceResult hit = w.rayTrace(r.pos, r.dir, step, FluidCollisionMode.NEVER, true, 0.3, e -> e == r.target);
        Vector from = r.pos.toVector();
        Vector next = hit != null ? hit.getHitPosition() : from.clone().add(r.dir.clone().multiply(step));
        if (!r.water.advance(w, from, next) && (r.water.range() < ROCKET_SPEED.d() * ROCKET_LIFE.i() || r.water.speed() < WaterShot.MIN_SPEED)) {
            r.pos = next.toLocation(w);
            pop(r);
            return;
        }
        if (hit != null) {
            r.pos = next.toLocation(w);
            if (hit.getHitEntity() != null) AbilityUtil.bowDamage(r.target, r.damage * r.water.damage(), owner, r.weapon, AbilityUtil.Kind.PROJECTILE, from);
            pop(r);
            return;
        }
        r.pos.add(r.dir.clone().multiply(step));
        r.display.teleport(r.pos);
        w.spawnParticle(Particle.FIREWORK, r.pos, 1, 0.02, 0.02, 0.02, 0.01);
        w.spawnParticle(Particle.DUST, r.pos, 2, 0.05, 0.05, 0.05, 0, BURN_DUST);
    }

    private void pop(Rocket r) {
        rockets.remove(r);
        r.display.remove();
        World w = r.pos.getWorld();
        w.spawnParticle(Particle.FIREWORK, r.pos, 18, 0.05, 0.05, 0.05, 0.12);
        w.spawnParticle(Particle.DUST, r.pos, 10, 0.4, 0.4, 0.4, 0, new Particle.DustOptions(Color.fromRGB(0xFF7AC8), 1.3f));
        w.playSound(r.pos, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.9f, 1.3f);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Rocket r : rockets) r.display.remove();
        for (Charge c : charges.values()) removeLabel(c);
        for (Shot x : shots.values()) x.arrow().remove();
    }

    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        Long until = activeUntil.get(player.getUniqueId());
        if (until == null) return;
        if (until <= System.currentTimeMillis()) {
            end(player);
            manager.setCooldown(player, Cool.AB, COOLDOWN.d());
            return;
        }
        if (Math.random() < 0.5) {
            player.getWorld().spawnParticle(Particle.FLAME, player.getLocation().add(0, 1, 0), 2, 0.3, 0.5, 0.3, 0.01);
        }
        manager.showActionBar(player);
    }

    private void end(Player player) {
        activeUntil.remove(player.getUniqueId());
        AttributeInstance attack = player.getAttribute(Attribute.ATTACK_DAMAGE);
        if (attack != null) {
            for (AttributeModifier mod : new ArrayList<>(attack.getModifiers())) {
                if (mod.getKey().equals(modKey)) attack.removeModifier(mod);
            }
        }
    }

    // =========================================================================
    // 보조: 폭죽 (활을 들고 Q)
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvClick(org.bukkit.event.inventory.InventoryClickEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(org.bukkit.event.player.PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        if (plugin.getAbilityManager().getAbility(player) != this) return;
        if (event.getItemDrop().getItemStack().getType() != Material.BOW) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(player.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        event.setCancelled(true);                           // 활은 버리지 않고 폭죽
        firework(player, plugin.getAbilityManager());
    }

    private void firework(Player player, AbilityManager manager) {
        if (!manager.isReady(player, Cool.AC)) return;
        manager.setCooldown(player, Cool.AC, FIREWORK_COOLDOWN.d());

        Vector v = player.getVelocity();
        v.setY(AbilityUtil.upwardSpeedForHeight(JUMP_HEIGHT.d()));
        player.setVelocity(v);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.0f, 1.0f);

        UUID uuid = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Player p = plugin.getServer().getPlayer(uuid);
            if (p == null || p.isDead()) return;
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, SLOW_FALL_TICKS, 0, false, false));
            burst(p);
        }, APEX_TICKS);
    }

    private void burst(Player player) {
        Location at = player.getLocation().add(0, 1, 0);
        World world = at.getWorld();
        double damage = StatBridge.getBowAttack(player) * BURST_RATIO.d();
        for (LivingEntity e : world.getNearbyLivingEntities(at, BURST_RADIUS.d())) {
            if (!AbilityUtil.canHit(player, e) || AbilityUtil.distanceToBody(at.toVector(), e) > BURST_RADIUS.d()) continue;
            AbilityUtil.abilityDamage(e, damage, player);
            burn(e, player, damage / BURST_RATIO.d(), BURN_SECONDS_BURST.i());
        }
        int[] colors = {0xFF5050, 0xFFB000, 0xFFE14D, 0xFF7AC8};
        for (int c : colors) {
            world.spawnParticle(Particle.DUST, at, 25, 1.4, 1.0, 1.4, 0, new Particle.DustOptions(Color.fromRGB(c), 1.5f));
        }
        world.spawnParticle(Particle.FIREWORK, at, 60, 0.3, 0.3, 0.3, 0.25);
        world.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.2f, 1.0f);
        world.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 1.0f, 1.0f);
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Long until = activeUntil.get(player.getUniqueId());
        if (until != null) {
            double left = Math.max(0, (until - System.currentTimeMillis()) / 1000.0);
            return Component.text("염화 : " + Cool.format(left) + "s  |  " + clicks.getOrDefault(player.getUniqueId(), 0) + "/" + MAX_CLICKS.i(), NamedTextColor.GOLD);
        }
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC);
        if (ab <= 0 && ac <= 0) return null;
        StringBuilder text = new StringBuilder();
        if (ab > 0) text.append("염화 ").append(Cool.format(ab)).append("s");
        if (ac > 0) text.append(ab > 0 ? "  |  " : "").append("폭죽 ").append(Cool.format(ac)).append("s");
        return Component.text(text.toString(), NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        Player player = plugin.getServer().getPlayer(uuid);
        if (player != null && activeUntil.containsKey(uuid)) end(player);
        activeUntil.remove(uuid);
        nextShot.remove(uuid);
        clicks.remove(uuid);
        Charge c = charges.remove(uuid);
        if (c != null) removeLabel(c);
        lastInventoryClick.remove(uuid);
    }
}
