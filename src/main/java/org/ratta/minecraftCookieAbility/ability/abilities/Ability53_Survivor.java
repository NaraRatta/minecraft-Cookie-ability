package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInputEvent;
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
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 53번 - 생존가
 *   패시브 : 내가 준 피해의 10% 만큼 체력 회복. 산탄으로 준 피해는 50% 로 쳐서 5%.
 *   [달리기 + F] 스텝 : 누른 방향키 쪽으로 5m 밀려남 (방향키 없으면 발동 X, 대각선 가능)
 *       W 만 누르면 바라보는 방향 그대로 (위아래 포함), 나머지(W 가 섞인 대각선 포함)는 수평.
 *       쿨타임 16초 (쓴 순간부터, cool_ab). 피해를 주면 2초 감소 (1초에 한 번까지, 평타 포함 모든 피해)
 *   스텝 뒤 사격상태 8초 (실명 상태면 X) : 좌클릭 = 산탄 (평타 대신). 기본 2회 + 마법 30당 1회. 다 쓰면 바로 끝.
 *       7발, 3m 에서 반지름 1m 로 퍼짐. 한 발당 공격력 30%, 4m 부터 1m 당 5% 감소 → 10m 에서 사라짐. 벽에 막힘.
 *       한 대상에 여러 발 맞으면 전부 들어감.
 */
public class Ability53_Survivor implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val STEP_COOLDOWN = Patch.of(53, "sprint F step", "step_cooldown", 16.0, "STEP_COOLDOWN");
    private static final Patch.Val STEP_DISTANCE = Patch.of(53, "sprint F step", "step_distance", 5.0, "STEP_DISTANCE");
    private static final Patch.Val REDUCE_ON_HIT = Patch.of(53, "sprint F step", "reduce_on_hit", 2.0, "REDUCE_ON_HIT");
    private static final Patch.Val REDUCE_INTERVAL_MS = Patch.ofInt(53, "sprint F step", "reduce_interval_ms", 1000, "REDUCE_INTERVAL_MS");
    private static final Patch.Val SHOOT_TICKS = Patch.ofInt(53, "left shotgun", "shoot_ticks", 160, "8초");
    private static final Patch.Val BASE_SHOTS = Patch.ofInt(53, "left shotgun", "base_shots", 2, "BASE_SHOTS");
    private static final Patch.Val SHOTS_PER_MAGIC = Patch.of(53, "left shotgun", "shots_per_magic", 30.0, "SHOTS_PER_MAGIC");
    private static final Patch.Val PELLETS = Patch.ofInt(53, "left shotgun", "pellets", 7, "PELLETS");
    private static final Patch.Val PELLET_RATIO = Patch.of(53, "left shotgun", "pellet_ratio", 0.30, "PELLET_RATIO");
    private static final Patch.Val FALLOFF_START = Patch.of(53, "left shotgun", "falloff_start", 4.0, "FALLOFF_START");
    private static final Patch.Val FALLOFF_PER_M = Patch.of(53, "left shotgun", "falloff_per_m", 0.05, "FALLOFF_PER_M");
    private static final Patch.Val SPREAD_TAN = Patch.of(53, "left shotgun", "spread_tan", 1.0 / 3.0, "3m 에서 반지름 1m");
    private static final Patch.Val LIFESTEAL = Patch.of(53, "passive", "lifesteal", 0.10, "LIFESTEAL");
    private static final Patch.Val SHOTGUN_LIFESTEAL_SCALE = Patch.of(53, "passive", "shotgun_lifesteal_scale", 0.5, "SHOTGUN_LIFESTEAL_SCALE");
    // ===== 여기까지 =====
    private static final int STEP_TICKS = 5;                // 0.25초 동안 밀기 (틱당 1m)
    private static final long SHOT_GAP_MS = 250;            // 한 번 클릭이 두 번 들어오는 것 방지 (임의)
    /** 산탄 사거리 = 감소 시작 + 남은 비율이 0 이 되는 거리 (10m) — /rk-patch 값으로 매번 계산 */
    private static double pelletRange() {
        return FALLOFF_START.d() + PELLET_RATIO.d() / FALLOFF_PER_M.d();
    }

    private static final class State {
        boolean fw, bw, left, right, sprintKey;
        long shootUntil;            // 사격상태 끝나는 시각 (0 = 아님)
        int shots;
        long lastShot;
        long lastReduce;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private boolean firingPellet = false;

    public Ability53_Survivor(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 53;
    }

    @Override
    public String name() {
        return "생존가";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private static boolean shooting(State s) {
        return s != null && s.shots > 0 && System.currentTimeMillis() < s.shootUntil;
    }

    // =========================================================================
    // 키 입력 (방향키 · 달리기 키)
    // =========================================================================

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        State s = state(p);
        var in = event.getInput();
        s.fw = in.isForward();
        s.bw = in.isBackward();
        s.left = in.isLeft();
        s.right = in.isRight();
        s.sprintKey = in.isSprint();
    }

    // =========================================================================
    // 달리기 + F : 스텝
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (!s.sprintKey && !player.isSprinting()) return false;
        Vector dir = stepDirection(player, s);
        if (dir == null) return true;                       // 방향키 없음 → 발동 X
        if (!manager.isReady(player, Cool.AB)) return true;
        step(player, s, dir, manager);
        return true;
    }

    /** W 만 → 바라보는 방향(위아래 포함). 그 외 → 누른 키 조합의 수평 방향. 없으면 null */
    private static Vector stepDirection(Player p, State s) {
        int f = (s.fw ? 1 : 0) - (s.bw ? 1 : 0);
        int r = (s.right ? 1 : 0) - (s.left ? 1 : 0);
        if (f == 0 && r == 0) return null;
        if (f == 1 && r == 0) return p.getEyeLocation().getDirection().normalize();
        Vector dir = AbilityUtil.horizontalForward(p).multiply(f).add(AbilityUtil.horizontalRight(p).multiply(r));
        return dir.lengthSquared() < 1e-6 ? null : dir.normalize();
    }

    private void step(Player p, State s, Vector dir, AbilityManager manager) {
        World w = p.getWorld();
        // 💡 한 번만 밀면 땅 마찰 때문에 1~2m 밖에 안 감 → 짧은 시간 동안 매 틱 같은 속도로 밀어서 정확히 5m
        Vector vel = dir.clone().multiply(STEP_DISTANCE.d() / STEP_TICKS);
        boolean flat = Math.abs(dir.getY()) < 1e-6;
        UUID id = p.getUniqueId();
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(id);
                if (q == null || q.isDead() || t++ >= STEP_TICKS) {
                    if (q != null && !q.isDead()) {
                        Vector v = q.getVelocity();
                        q.setVelocity(new Vector(v.getX() * 0.3, Math.min(v.getY(), flat ? v.getY() : 0.1), v.getZ() * 0.3));
                        q.setFallDistance(0);
                    }
                    cancel();
                    return;
                }
                Vector v = vel.clone();
                if (flat) v.setY(t == 1 && q.isOnGround() ? 0.1 : Math.max(q.getVelocity().getY(), -0.1));
                q.setVelocity(v);
                q.setFallDistance(0);
            }
        }.runTaskTimer(plugin, 0L, 1L);
        w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 0.9f, 1.3f);
        w.spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.2, 0), 8, 0.3, 0.1, 0.3, 0.02);
        manager.setCooldown(p, Cool.AB, STEP_COOLDOWN.d());

        if (p.hasPotionEffect(PotionEffectType.BLINDNESS)) {   // 실명이면 사격상태 X (스텝만)
            s.shootUntil = 0;
            s.shots = 0;
        } else {
            s.shots = BASE_SHOTS.i() + (int) Math.floor(StatBridge.getMagic(p) / SHOTS_PER_MAGIC.d());
            s.shootUntil = System.currentTimeMillis() + SHOOT_TICKS.i() * 50L;
            p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 1.0f, 0.8f);
        }
        manager.showActionBar(p);
    }

    // =========================================================================
    // 사격상태 좌클릭 : 산탄
    // =========================================================================

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (!shooting(s)) return false;
        long now = System.currentTimeMillis();
        if (now - s.lastShot < SHOT_GAP_MS) return true;
        s.lastShot = now;
        s.shots--;                                          // 먼저 줄임 (이펙트에서 문제가 나도 횟수는 정확히)
        if (s.shots <= 0) s.shootUntil = 0;
        fire(player);
        manager.showActionBar(player);
        return true;                                        // 평타 대신 산탄
    }

    private void fire(Player p) {
        AbilityUtil.useWear(p, null);
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector fwd = eye.getDirection().normalize();
        Vector side = fwd.clone().crossProduct(new Vector(0, 1, 0));
        if (side.lengthSquared() < 1e-6) side = new Vector(1, 0, 0);
        side.normalize();
        Vector up = side.clone().crossProduct(fwd).normalize();
        double attack = StatBridge.getAttackDamage(p);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        w.playSound(eye, Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 1.8f);
        w.playSound(eye, Sound.ITEM_CROSSBOW_SHOOT, 1.0f, 0.6f);
        Vector muzzle = eye.toVector().add(fwd.clone().multiply(0.8));
        w.spawnParticle(Particle.SMOKE, muzzle.getX(), muzzle.getY() - 0.2, muzzle.getZ(), 6, 0.08, 0.08, 0.08, 0.02);

        int pellets = PELLETS.i() + (AbilityUtil.multishot(p) ? 2 : 0);   // 다중 발사 : 산탄 +2
        for (int i = 0; i < pellets; i++) {
            // 원 안에 고르게 (3m 에서 반지름 1m)
            double rr = Math.sqrt(rnd.nextDouble()) * SPREAD_TAN.d();
            double a = rnd.nextDouble() * Math.PI * 2;
            Vector dir = fwd.clone().add(side.clone().multiply(Math.cos(a) * rr)).add(up.clone().multiply(Math.sin(a) * rr)).normalize();

            double range = WaterShot.clip(w, eye.toVector(), dir, pelletRange());
            RayTraceResult hit = w.rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, 0.1,
                    e -> AbilityUtil.canHit(p, e));
            double dist = hit == null ? range : hit.getHitPosition().distance(eye.toVector());
            trail(w, eye.toVector(), dir, dist);
            if (hit == null) continue;
            if (hit.getHitEntity() instanceof LivingEntity target) {
                double ratio = PELLET_RATIO.d() - FALLOFF_PER_M.d() * Math.max(0, dist - FALLOFF_START.d());
                if (ratio <= 0) continue;
                target.setNoDamageTicks(0);                  // 여러 발 전부 들어가게
                firingPellet = true;
                try {
                    AbilityUtil.abilityDamage(target, attack * ratio, p, AbilityUtil.Kind.HITSCAN);
                } finally {
                    firingPellet = false;
                }
                Vector hp = hit.getHitPosition();
                w.spawnParticle(Particle.DAMAGE_INDICATOR, hp.getX(), hp.getY(), hp.getZ(), 1, 0.05, 0.05, 0.05, 0);
            } else {
                Vector hp = hit.getHitPosition();
                if (hit.getHitBlock() != null) {
                    w.spawnParticle(Particle.BLOCK, hp.getX(), hp.getY(), hp.getZ(), 3, 0.05, 0.05, 0.05, 0,
                            hit.getHitBlock().getBlockData());
                }
            }
        }
    }

    /** 화살이 날아갈 때와 같은 이펙트(CRIT)로 선을 그음 */
    private static void trail(World w, Vector from, Vector dir, double dist) {
        for (double d = 0.8; d < dist; d += 0.25) {
            Vector pt = from.clone().add(dir.clone().multiply(d));
            w.spawnParticle(Particle.CRIT, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0);
        }
    }

    // =========================================================================
    // 피해를 주면 : 쿨타임 감소 (1초에 한 번) + 체력 회복
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDealDamage(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) damager = shooter;
        if (!(damager instanceof Player p) || !owns(p)) return;
        Entity victim = event.getEntity();
        if (victim == p || victim instanceof Mannequin || !(victim instanceof LivingEntity)) return;
        double dealt = event.getFinalDamage();
        if (dealt <= 0) return;

        // 체력 회복 : 10% (산탄은 50% 로 쳐서 5%)
        double heal = dealt * LIFESTEAL.d() * (firingPellet ? SHOTGUN_LIFESTEAL_SCALE.d() : 1.0);
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max != null && !p.isDead()) p.setHealth(Math.min(max.getValue(), p.getHealth() + heal));

        // 스텝 쿨타임 2초 감소 (1초에 한 번)
        State s = state(p);
        long now = System.currentTimeMillis();
        AbilityManager m = plugin.getAbilityManager();
        double cd = m.get(p, Cool.AB);
        if (cd > 0 && now - s.lastReduce >= REDUCE_INTERVAL_MS.l()) {
            s.lastReduce = now;
            m.set(p, Cool.AB, Math.max(0, cd - REDUCE_ON_HIT.d()));
            m.showActionBar(p);
        }
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        StringBuilder sb = new StringBuilder();
        if (shooting(s)) {
            double left = Math.max(0, (s.shootUntil - System.currentTimeMillis()) / 1000.0);
            sb.append("사격 ").append(s.shots).append("발  |  ").append(String.format("%.1f", left)).append("s");
        }
        double ab = manager.get(player, Cool.AB);
        if (ab > 0) {
            if (sb.length() > 0) sb.append("  |  ");
            sb.append("스텝 ").append(Cool.format(ab)).append("s");
        }
        if (sb.length() == 0) return null;
        return Component.text(sb.toString(), shooting(s) ? NamedTextColor.WHITE : NamedTextColor.GRAY);
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return;
        if (s.shootUntil != 0 && System.currentTimeMillis() >= s.shootUntil) {
            s.shootUntil = 0;
            s.shots = 0;
        }
        if (shooting(s)) manager.showActionBar(player);
    }

    @Override
    public void clear(UUID uuid) {
        states.remove(uuid);
    }
}
