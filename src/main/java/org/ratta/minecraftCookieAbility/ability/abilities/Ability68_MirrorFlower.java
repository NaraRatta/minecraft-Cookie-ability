package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 68번 - 거울꽃 (예능 능력, 물 속성 검 공격)
 *   [무기 + 우클릭 1초 꾹] 제자리에 멈춰서 바라보는 방향으로 물 검격을 0.25초마다 휘두름 (최대 4초)
 *     검격 기울기 순서 : 왼쪽 45도 → 오른쪽 45도 → 170도 (거의 수평, 반대 방향으로 쓸기) → 반복
 *     검격마다 앞쪽 부채꼴 안의 대상에 공격력 80%, 불 끄기, 맞히면 내 체력 1 회복
 *   우클릭을 떼거나 4초가 지나면 끝 → 쿨타임 3초 (cool_ab)
 *   멈춘 동안 화면은 돌릴 수 있음 (검격도 따라감). 이동 불가는 walkSpeed 0 + 점프 불가 (작업 규칙 13 : 시야 변화 X)
 */
public class Ability68_MirrorFlower implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(68, "right hold", "cooldown", 3.0, "COOLDOWN");
    private static final Patch.Val CHARGE_MS = Patch.ofInt(68, "right hold", "charge_ms", 1000, "CHARGE_MS");
    private static final Patch.Val MAX_TICKS = Patch.ofInt(68, "right hold", "max_ticks", 20 * 4, "MAX_TICKS");
    private static final Patch.Val HIT_INTERVAL = Patch.ofInt(68, "right hold", "hit_interval", 5, "0.25초");
    private static final Patch.Val DAMAGE_RATIO = Patch.of(68, "right hold", "damage_ratio", 0.80, "DAMAGE_RATIO");
    private static final Patch.Val HEAL = Patch.of(68, "right hold", "heal", 1.0, "체력 1 (하트 반 칸)");
    private static final Patch.Val RANGE = Patch.of(68, "right hold", "range", 5.0, "검격 반지름 — 임의로 정한 값");
    private static final Patch.Val HIT_DOWN = Patch.of(68, "right hold", "hit_down", 2.0, "눈높이 기준 맞는 높이 — 임의로 정한 값");
    private static final Patch.Val HIT_UP = Patch.of(68, "right hold", "hit_up", 1.5, "눈높이 기준 맞는 높이 — 임의로 정한 값");
    // ===== 여기까지 =====
    private static final double[] SLASH_ROLL = {45, -45, 170};   // 검격 기울기 (도, + = 왼쪽 위 → 오른쪽 아래)
    private static final double INNER = 1.2;                 // 검격 안쪽 반지름 — 임의로 정한 값
    private static final double SWEEP = Math.toRadians(75);  // 검격이 쓸고 가는 각도 (정면에서 좌우 75도) — 임의로 정한 값
    private static final double HIT_HALF_ANGLE = Math.toRadians(75);   // 맞는 부채꼴 (정면 좌우 75도) — 임의로 정한 값
    private static final int DRAW_TICKS = 3;                 // 검격 하나를 그리는 시간 (틱)

    private static final class State {
        long chargeStart;            // 0 = 충전 중 아님
        BukkitRunnable task;
        int ticks;
        int slash;                   // 지금까지 휘두른 횟수
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();

    public Ability68_MirrorFlower(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        PlayerSpeed.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 68;
    }

    @Override
    public String name() {
        return "거울꽃";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    // =========================================================================
    // 충전 (우클릭 꾹)
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.task != null) return;
        boolean holding = manager.isHoldingRightClick(player) && AbilityUtil.isMeleeWeapon(AbilityUtil.mainHand(player));
        if (!holding || !manager.isReady(player, Cool.AB)) {
            if (s.chargeStart != 0) {
                s.chargeStart = 0;
                manager.showActionBar(player);
            }
            if (manager.get(player, Cool.AB) > 0) manager.showActionBar(player);
            return;
        }
        long now = System.currentTimeMillis();
        if (s.chargeStart == 0) s.chargeStart = now;
        if (now - s.chargeStart >= CHARGE_MS.l()) {
            s.chargeStart = 0;
            start(player, s);
        }
        manager.showActionBar(player);
    }

    // =========================================================================
    // 검격
    // =========================================================================

    private void start(Player p, State s) {
        s.ticks = 0;
        s.slash = 0;
        root(p, true);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_BUCKET_EMPTY, 1.0f, 1.2f);
        UUID uuid = p.getUniqueId();
        s.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead()) {
                    stop(q, s, false);
                    return;
                }
                AbilityManager m = plugin.getAbilityManager();
                boolean holding = m.isHoldingRightClick(q) && AbilityUtil.isMeleeWeapon(AbilityUtil.mainHand(q));
                if (!holding || s.ticks >= MAX_TICKS.i() || m.getAbility(q) != Ability68_MirrorFlower.this) {
                    stop(q, s, true);
                    return;
                }
                // 제자리 (떨어지는 것만 허용)
                Vector v = q.getVelocity();
                q.setVelocity(new Vector(0, Math.min(0, v.getY()), 0));

                int phase = s.ticks % HIT_INTERVAL.i();
                double roll = SLASH_ROLL[s.slash % SLASH_ROLL.length];
                if (phase < DRAW_TICKS) drawSlash(q, roll, phase);
                if (phase == 0) {
                    hit(q);
                    q.getWorld().playSound(q.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.8f, 1.3f + (float) (Math.random() * 0.2));
                    q.getWorld().playSound(q.getLocation(), Sound.ENTITY_GENERIC_SPLASH, 0.5f, 1.5f);
                }
                if (phase == HIT_INTERVAL.i() - 1) s.slash++;
                s.ticks++;
                m.showActionBar(q);
            }
        };
        s.task.runTaskTimer(plugin, 0L, 1L);
    }

    private void stop(Player p, State s, boolean cooldown) {
        if (s.task != null) s.task.cancel();
        s.task = null;
        s.chargeStart = 0;
        if (p != null) {
            root(p, false);
            if (cooldown) plugin.getAbilityManager().setCooldown(p, Cool.AB, COOLDOWN.d());
            plugin.getAbilityManager().showActionBar(p);
        }
    }

    /**
     * 물 검격 그리기 : 바라보는 방향 f 와 "쓸기 축" s (오른쪽을 f 축으로 roll 만큼 돌린 것) 가 만드는 면 위의 초승달.
     * part = 0..DRAW_TICKS-1 : 검격을 몇 번째 조각까지 그렸는지 (쓸고 지나가는 느낌)
     */
    private void drawSlash(Player p, double rollDeg, int part) {
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector f = AbilityUtil.horizontalForward(p);
        Vector right = AbilityUtil.horizontalRight(p);
        Vector up = new Vector(0, 1, 0);
        double roll = Math.toRadians(rollDeg);
        Vector sAxis = right.clone().multiply(Math.cos(roll)).add(up.clone().multiply(Math.sin(roll)));
        Vector center = eye.toVector().add(new Vector(0, -0.35, 0));

        Particle.DustOptions deep = new Particle.DustOptions(Color.fromRGB(40, 120, 255), 1.3f);
        Particle.DustOptions light = new Particle.DustOptions(Color.fromRGB(170, 225, 255), 1.0f);
        Particle.DustOptions white = new Particle.DustOptions(Color.fromRGB(235, 250, 255), 0.8f);
        // 이번 조각이 맡는 각도 범위 (왼쪽 끝 → 오른쪽 끝으로 쓸기)
        double a0 = -SWEEP + 2 * SWEEP * part / DRAW_TICKS;
        double a1 = -SWEEP + 2 * SWEEP * (part + 1) / DRAW_TICKS;
        for (double a = a0; a <= a1 + 1e-6; a += Math.toRadians(4)) {
            double ca = Math.cos(a), sa = Math.sin(a);
            // 가운데가 두껍고 끝이 가는 초승달
            double thick = (RANGE.d() - INNER) * (0.35 + 0.65 * Math.cos(a / SWEEP * Math.PI / 2));
            double rIn = RANGE.d() - thick;
            for (double r = rIn; r <= RANGE.d() + 1e-6; r += 0.45) {
                Vector pt = center.clone().add(f.clone().multiply(ca * r)).add(sAxis.clone().multiply(sa * r));
                Particle.DustOptions d = r > RANGE.d() - 0.5 ? white : (r > RANGE.d() - 1.3 ? light : deep);
                w.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0.02, 0.02, 0.02, 0, d);
            }
            if (Math.random() < 0.3) {
                Vector pt = center.clone().add(f.clone().multiply(ca * RANGE.d())).add(sAxis.clone().multiply(sa * RANGE.d()));
                w.spawnParticle(Particle.SPLASH, pt.getX(), pt.getY(), pt.getZ(), 2, 0.1, 0.1, 0.1, 0.05);
            }
        }
        if (part == 1) {
            Vector mid = center.clone().add(f.clone().multiply(RANGE.d() * 0.6));
            w.spawnParticle(Particle.SWEEP_ATTACK, mid.getX(), mid.getY(), mid.getZ(), 1, 0, 0, 0, 0);
            w.spawnParticle(Particle.FALLING_WATER, mid.getX(), mid.getY(), mid.getZ(), 8, 1.2, 0.4, 1.2, 0);
        }
    }

    /** 검격 판정 : 앞쪽 부채꼴 (좌우 75도, 반지름 5m) · 눈 기준 아래 2 · 위 1.5m. 공격력 80%, 불 끄기, 맞히면 체력 1 회복 */
    private void hit(Player p) {
        Location eye = p.getEyeLocation();
        Vector f = AbilityUtil.horizontalForward(p);
        double damage = StatBridge.getAttackDamage(p) * DAMAGE_RATIO.d();
        double cosLimit = Math.cos(HIT_HALF_ANGLE);
        boolean any = false;
        for (Entity e : p.getWorld().getNearbyEntities(eye, RANGE.d() + 1, RANGE.d() + 1, RANGE.d() + 1)) {
            if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(p, e)) continue;
            BoundingBox box = le.getBoundingBox();
            if (box.getMaxY() < eye.getY() - HIT_DOWN.d() || box.getMinY() > eye.getY() + HIT_UP.d()) continue;
            Vector to = box.getCenter().subtract(eye.toVector()).setY(0);
            double dist = to.length() - box.getWidthX() / 2;
            if (dist > RANGE.d()) continue;
            if (to.lengthSquared() > 0.36 && to.clone().normalize().dot(f) < cosLimit) continue;   // 바로 붙어 있으면 각도 무시
            AbilityUtil.abilityDamage(le, damage, p);
            if (le.getFireTicks() > 0) {
                le.setFireTicks(0);
                le.getWorld().spawnParticle(Particle.CLOUD, le.getLocation().add(0, le.getHeight() / 2, 0), 6, 0.2, 0.3, 0.2, 0.02);
                le.getWorld().playSound(le.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.6f, 1.4f);
            }
            le.getWorld().spawnParticle(Particle.SPLASH, le.getLocation().add(0, le.getHeight() / 2, 0), 8, 0.3, 0.3, 0.3, 0.1);
            any = true;
        }
        if (any) {
            AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
            double cap = max != null ? max.getValue() : 20.0;
            p.setHealth(Math.min(cap, p.getHealth() + HEAL.d()));
        }
    }

    // ===== 이동 불가 (시야 변화 없음) =====

    private void root(Player p, boolean on) {
        if (on) Root.hold(p, "mirror_root");
        else Root.release(p, "mirror_root");
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null && s.task != null) stop(event.getPlayer(), s, true);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            if (en.getValue().task != null) stop(plugin.getServer().getPlayer(en.getKey()), en.getValue(), false);
        }
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.task != null) {
            double left = Math.max(0, (MAX_TICKS.i() - s.ticks) / 20.0);
            return Component.text("거울꽃 " + Cool.format(left) + "s", NamedTextColor.AQUA);
        }
        if (s != null && s.chargeStart != 0) {
            double c = Math.min(CHARGE_MS.l(), System.currentTimeMillis() - s.chargeStart) / 1000.0;
            return Component.text("충전 " + Cool.format(c) + " / 1.0s", NamedTextColor.WHITE);
        }
        double ab = manager.get(player, Cool.AB);
        if (ab > 0) return Component.text("쿨타임 " + Cool.format(ab) + "s", NamedTextColor.GRAY);
        return null;
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s != null && s.task != null) stop(plugin.getServer().getPlayer(uuid), s, false);
    }
}
