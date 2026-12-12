package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.HotbarWheel;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 64번 - 로노바!!!!!   [유틸: 앉기 + F]   토큰 2개 (1개당 10초, 기술가속 적용)
 *   시전 중 (시작 ~ 창이 날아가기 전 / 순간이동 전) 에는 제자리에서 움직일 수 없음. 내 발밑에도 작은 마법진
 *   1) 첫 지점 (마법진 자리) : 바라보는 방향, 공중도 가능. 거리 = 16m + 마법 1당 0.1m
 *      (우클릭·휠 앞 = 멀리 | 앉기·휠 뒤 = 가까이 | 좌클릭 = 결정 | F = 취소)
 *   2) 그 자리에 마법진. 두 번째 지점 = 바라보는 곳 (거리 제한 없음). 좌클릭 = 발사 (토큰 1) / F = 취소
 *      - Q : 강화 (마법진 둘 다 빨간색 + 바깥에 더 큰 원). 선딜 +1.5초, 피해 반지름 +4m, 창 속도 +30m/s,
 *            총 피해 ×1.4, 지나간 길에 빨간 불규칙 직선 4개. 쓴 뒤 15초 동안 사용 불가 (cool_ab)
 *      - 달리기 : 마법진이 파란색으로 바뀌며 눕고 2초 뒤 그 자리로 순간이동 (토큰 2개, 1개만 있어도 가능 → 모두 사용)
 *   3) 창이 만들어져 (0.5초) 매우 빠르게 (초당 100m) 날아가 꽂힘
 *   - 피해 = 공격력 × (50% + 날아간 거리 1m 당 0.5% + 마법 2당 1%), 반지름 3m, 살짝 띄움. 창은 3초 뒤 부서짐
 */
public class Ability64_JudgmentNail implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MAX_TOKENS = Patch.ofInt(64, "sit F", "max_tokens", 2, "MAX_TOKENS");
    private static final Patch.Val TOKEN_MS = Patch.ofInt(64, "sit F", "token_ms", 10_000, "TOKEN_MS");
    private static final Patch.Val FIRST_BASE = Patch.of(64, "sit F", "first_base", 16.0, "FIRST_BASE");
    private static final Patch.Val FIRST_PER_AP = Patch.of(64, "sit F", "first_per_ap", 0.1, "FIRST_PER_AP");
    private static final Patch.Val FIRST_MIN = Patch.of(64, "sit F", "first_min", 3.0, "— 임의로 정한 값");
    private static final Patch.Val SECOND_RANGE = Patch.of(64, "sit F", "second_range", 512.0, "\"무제한\" — 임의로 정한 값");
    private static final Patch.Val SECOND_TIMEOUT = Patch.ofInt(64, "sit F", "second_timeout", 20 * 10, "— 임의로 정한 값");
    private static final Patch.Val BASE_RATIO = Patch.of(64, "left fire", "base_ratio", 0.5, "공격력 50%");
    private static final Patch.Val PER_METER = Patch.of(64, "left fire", "per_meter", 0.005, "날아간 1m 당 +0.5%");
    private static final Patch.Val PER_AP = Patch.of(64, "left fire", "per_ap", 0.005, "마법 1당 +0.5% (= 2당 1%)");
    private static final Patch.Val RADIUS = Patch.of(64, "left fire", "radius", 3.0, "— 임의로 정한 값");
    private static final Patch.Val LIFT = Patch.of(64, "left fire", "lift", 0.45, "— 임의로 정한 값");
    private static final Patch.Val FORM_TICKS = Patch.ofInt(64, "left fire", "form_ticks", 10, "창 만들어지는 시간 (0.5초) — 임의로 정한 값");
    private static final Patch.Val FLY_SPEED = Patch.of(64, "left fire", "fly_speed", 100.0 / 20.0, "초당 100m — 임의로 정한 값");
    private static final Patch.Val STUCK_TICKS = Patch.ofInt(64, "left fire", "stuck_ticks", 60, "— 임의로 정한 값");
    private static final Patch.Val HIT_RADIUS = Patch.of(64, "left fire", "hit_radius", 0.8, "— 임의로 정한 값");
    private static final Patch.Val RED_LOCK = Patch.of(64, "Q red", "red_lock", 15.0, "RED_LOCK");
    private static final Patch.Val RED_DAMAGE_MULT = Patch.of(64, "Q red", "red_damage_mult", 1.4, "RED_DAMAGE_MULT");
    private static final Patch.Val RED_EXTRA_FORM = Patch.ofInt(64, "Q red", "red_extra_form", 30, "선딜 +1.5초");
    private static final Patch.Val RED_EXTRA_RADIUS = Patch.of(64, "Q red", "red_extra_radius", 4.0, "RED_EXTRA_RADIUS");
    private static final Patch.Val RED_EXTRA_SPEED = Patch.of(64, "Q red", "red_extra_speed", 30.0 / 20.0, "RED_EXTRA_SPEED");
    private static final Patch.Val BLINK_TICKS = Patch.ofInt(64, "sprint blink", "blink_ticks", 40, "2초");
    private static final Patch.Val BLINK_TOKENS = Patch.ofInt(64, "sprint blink", "blink_tokens", 2, "BLINK_TOKENS");
    private static final Patch.Val BLINK_NOFALL_MS = Patch.ofInt(64, "sprint blink", "blink_nofall_ms", 5000, "순간이동 뒤 낙하 피해 X — 임의로 정한 값");
    // ===== 여기까지 =====
    // 강화 (Q)
    private static final int RED_BOLTS = 4;
    // 순간이동 (달리기)
    private static final double NAIL_SCALE = 1.0;
    private static final double CIRCLE_SCALE = 1.0;
    private static final double SELF_CIRCLE_SCALE = 0.45;    // 내 발밑 마법진 크기 — 임의로 정한 값

    private static final String RUNES = "ᚠᚢᚦᚨᚱᚲᚷᚹᚺᚾᛁᛃᛇᛈᛉᛊᛏᛒᛖᛗᛚᛜᛞᛟ";
    private static final int RUNE_COUNT = 20;
    private static final double RUNE_RADIUS = 4.1;

    /** 마법진 색 : 기본 보라 / 강화 빨강 / 순간이동 파랑 */
    private enum Mode {
        NORMAL(0xA455FF, 0xE07BFF, 0xF2DCFF, 0xD9A6FF),
        RED(0xB0182A, 0xFF3B3B, 0xFFC9C9, 0xFF6B6B),
        BLUE(0x3B6BFF, 0x6FD3FF, 0xD6F4FF, 0x9FDcFF);

        final Color dark, mid, light;
        final int rune;

        Mode(int dark, int mid, int light, int rune) {
            this.dark = Color.fromRGB(dark);
            this.mid = Color.fromRGB(mid);
            this.light = Color.fromRGB(light);
            this.rune = rune;
        }
    }

    private enum Phase { NONE, FIRST, SECOND, BLINK }

    private static final class State {
        int tokens = MAX_TOKENS.i();
        long chargeMs;
        Phase phase = Phase.NONE;
        Mode mode = Mode.NORMAL;
        double dist;
        Circle circle;              // 열린 마법진
        Circle self;                // 내 발밑 마법진
        int blinkTicks;
        boolean rooted;
        long noFallUntil;
        BukkitRunnable task;
    }

    /** 마법진 하나 */
    private static final class Circle {
        World world;
        Vector center;
        Vector normal = new Vector(0, -1, 0);
        Mode mode = Mode.NORMAL;
        Mode runeMode;
        int t;
        double scale;
        double size = CIRCLE_SCALE;
        final List<TextDisplay> runes = new ArrayList<>();
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final Random random = new Random();

    public Ability64_JudgmentNail(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        PlayerSpeed.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 64;
    }

    @Override
    public String name() {
        return "로노바!!!!!";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private static double firstMax(Player p) {
        return FIRST_BASE.d() + StatBridge.getMagic(p) * FIRST_PER_AP.d();
    }

    private static long tokenMs(Player p) {
        double haste = Math.max(0, Math.min(90, StatBridge.getSkillHaste(p)));
        return (long) (TOKEN_MS.l() * (1 - haste / 100.0));
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.phase == Phase.BLINK) return true;
        if (s.phase != Phase.NONE) {               // F = 취소
            cancelAim(player, s);
            return true;
        }
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (s.rooted) return true;                 // 창이 만들어지는 중
        if (!manager.isReady(player, Cool.AB)) {
            manager.coolSound(player);      // 쿨타임 = 소리만 (규칙 14)
            return true;
        }
        if (s.tokens <= 0) {
            manager.flashError(player, "토큰이 없습니다");
            return true;
        }
        startCast(player, s);
        return true;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.phase == Phase.NONE) return false;
        if (s.phase == Phase.FIRST && manager.isFreshRightClick(player)) changeDist(player, s, HotbarWheel.METERS_PER_STEP);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.phase == Phase.NONE) return false;
        if (s.phase == Phase.BLINK) return true;
        if (s.phase == Phase.FIRST) {
            Vector first = firstPoint(player, s.dist);
            s.phase = Phase.SECOND;
            HotbarWheel.restore(player);
            s.circle = openCircle(player.getWorld(), first, s.mode);
            player.getWorld().playSound(first.toLocation(player.getWorld()), Sound.BLOCK_BEACON_ACTIVATE, 2.0f, 1.4f);
            return true;
        }
        // 두 번째 지점 → 발사
        Vector target = secondPoint(player);
        if (target == null) {
            manager.flashError(player, "맞힌 곳이 없습니다");
            return true;
        }
        s.tokens--;
        Circle circle = s.circle;
        Circle self = s.self;
        Mode mode = s.mode;
        s.circle = null;
        s.self = null;
        endAim(player, s, false);                   // 창이 날아갈 때까지는 계속 묶여 있음
        circle.normal = target.clone().subtract(circle.center).normalize();
        if (mode == Mode.RED) manager.setCooldown(player, Cool.AB, RED_LOCK.d());
        launch(player, s, circle, self, target, mode);
        manager.showActionBar(player);
        return true;
    }

    /** Q = 강화 (마법진이 열린 뒤) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || s.phase == Phase.NONE) return;
        event.setCancelled(true);
        if (s.phase != Phase.SECOND || s.mode == Mode.RED) return;
        s.mode = Mode.RED;
        if (s.circle != null) s.circle.mode = Mode.RED;
        if (s.self != null) s.self.mode = Mode.RED;
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_WITHER_SHOOT, 0.8f, 0.6f);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1.0f, 0.8f);
        plugin.getAbilityManager().showActionBar(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null && s.phase == Phase.FIRST) changeDist(event.getPlayer(), s, HotbarWheel.steps(event) * HotbarWheel.METERS_PER_STEP);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null && s.phase == Phase.FIRST) changeDist(event.getPlayer(), s, -HotbarWheel.METERS_PER_STEP);
    }

    private void changeDist(Player p, State s, double delta) {
        double before = s.dist;
        s.dist = Math.max(FIRST_MIN.d(), Math.min(firstMax(p), s.dist + delta));
        if (s.dist != before) p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.6f);
    }

    // =========================================================================
    // 시전 (첫 지점 → 두 번째 지점 / 순간이동)
    // =========================================================================

    private void startCast(Player p, State s) {
        s.phase = Phase.FIRST;
        s.mode = Mode.NORMAL;
        s.dist = firstMax(p);
        root(p, s);
        s.self = selfCircle(p, s.mode);
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 0.7f);
        plugin.getAbilityManager().showActionBar(p);
        UUID uuid = p.getUniqueId();
        s.task = new BukkitRunnable() {
            int t;
            int secondTicks;

            @Override
            public void run() {
                Player q = Bukkit.getPlayer(uuid);
                if (q == null || q.isDead() || s.phase == Phase.NONE || states.get(uuid) != s) {
                    cancel();
                    return;
                }
                t++;
                plugin.getAbilityManager().showActionBar(q);
                if (s.self != null) {
                    s.self.center = q.getLocation().toVector().add(new Vector(0, 0.05, 0));
                    tickCircle(s.self, 1.0);
                }
                if (s.phase == Phase.FIRST) {
                    HotbarWheel.restoreIfIdle(q);
                    if (s.dist > firstMax(q)) s.dist = firstMax(q);
                    if (t % 2 == 0) previewFirst(q, firstPoint(q, s.dist), t);
                } else if (s.phase == Phase.SECOND && s.circle != null) {
                    if (++secondTicks > SECOND_TIMEOUT.i()) {
                        cancelAim(q, s);
                        return;
                    }
                    if (q.getCurrentInput().isSprint()) {
                        startBlink(q, s);
                        return;
                    }
                    Vector target = secondPoint(q);
                    Vector aimAt = target != null ? target
                            : q.getEyeLocation().toVector().add(q.getEyeLocation().getDirection().multiply(SECOND_RANGE.d()));
                    turnToward(s.circle, aimAt.clone().subtract(s.circle.center), 0.3);
                    tickCircle(s.circle, 1.0);
                    if (target != null && t % 2 == 0) previewSecond(q, s.circle.center, target, t, radius(s.mode), s.mode);
                } else if (s.phase == Phase.BLINK && s.circle != null) {
                    turnToward(s.circle, new Vector(0, -1, 0), 0.15);   // 서서히 누움
                    tickCircle(s.circle, 1.0);
                    if (++s.blinkTicks >= BLINK_TICKS.i()) finishBlink(q, s);
                }
            }
        };
        s.task.runTaskTimer(plugin, 1L, 1L);
    }

    private static void turnToward(Circle c, Vector want, double k) {
        if (want.lengthSquared() < 1e-6) return;
        Vector n = c.normal.clone().multiply(1 - k).add(want.clone().normalize().multiply(k));
        if (n.lengthSquared() > 1e-6) c.normal = n.normalize();
    }

    /** 달리기 = 순간이동 준비 (마법진 파랑 + 눕기) */
    private void startBlink(Player p, State s) {
        s.phase = Phase.BLINK;
        s.blinkTicks = 0;
        s.mode = Mode.BLUE;
        s.circle.mode = Mode.BLUE;
        if (s.self != null) s.self.mode = Mode.BLUE;
        s.tokens = Math.max(0, s.tokens - BLINK_TOKENS.i());
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1.2f, 1.6f);
        p.getWorld().playSound(s.circle.center.toLocation(p.getWorld()), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.5f, 1.5f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void finishBlink(Player p, State s) {
        Circle c = s.circle;
        Location dest = c.center.toLocation(p.getWorld());
        dest.setYaw(p.getLocation().getYaw());
        dest.setPitch(p.getLocation().getPitch());
        // 몸이 끼면 조금씩 위로
        Vector off = dest.toVector().subtract(p.getLocation().toVector());
        for (double up = 0; up <= 2.0; up += 0.25) {
            if (AbilityUtil.canFit(p.getWorld(), p.getBoundingBox(), off.clone().add(new Vector(0, up, 0)))) {
                dest.add(0, up, 0);
                break;
            }
        }
        World w = p.getWorld();
        w.spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.08);
        s.circle = null;
        closeCircle(c);
        endAim(p, s, true);
        p.teleport(dest);
        p.setFallDistance(0);
        s.noFallUntil = System.currentTimeMillis() + BLINK_NOFALL_MS.l();
        w.spawnParticle(Particle.END_ROD, dest.clone().add(0, 1, 0), 60, 0.5, 0.9, 0.5, 0.1);
        w.spawnParticle(Particle.DUST, dest.clone().add(0, 1, 0), 40, 0.6, 1.0, 0.6, 0, new Particle.DustOptions(Mode.BLUE.mid, 1.5f));
        w.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.3f);
        w.playSound(dest, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, 1.8f);
    }

    /**
     * 조준 끝. unroot = true 면 바로 움직일 수 있게 (취소·순간이동), false 면 창이 날아갈 때 launch 가 풂.
     * 내 발밑 마법진은 호출한 쪽이 처리 (발사 시 launch 가 가져감)
     */
    private void endAim(Player p, State s, boolean unroot) {
        s.phase = Phase.NONE;
        if (s.task != null) s.task.cancel();
        s.task = null;
        if (unroot) {
            if (s.self != null) {
                closeCircle(s.self);
                s.self = null;
            }
            s.mode = Mode.NORMAL;
            unroot(p, s);
        }
        if (p != null) {
            HotbarWheel.restore(p);
            plugin.getAbilityManager().showActionBar(p);
        }
    }

    /** 취소 : 열린 마법진도 닫음 (토큰 소모 X) */
    private void cancelAim(Player p, State s) {
        if (s.circle != null) {
            closeCircle(s.circle);
            s.circle = null;
        }
        endAim(p, s, true);
        if (p != null) p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_BREAK, 0.7f, 1.2f);
    }

    private static Vector firstPoint(Player p, double dist) {
        Location eye = p.getEyeLocation();
        Vector d = eye.getDirection().normalize();
        RayTraceResult r = p.getWorld().rayTraceBlocks(eye, d, dist, FluidCollisionMode.NEVER, true);
        if (r != null) return r.getHitPosition().subtract(d.clone().multiply(0.6));
        return eye.toVector().add(d.multiply(dist));
    }

    private static Vector secondPoint(Player p) {
        Location eye = p.getEyeLocation();
        RayTraceResult r = p.getWorld().rayTrace(eye, eye.getDirection(), SECOND_RANGE.d(), FluidCollisionMode.NEVER, true, 0.2,
                e -> AbilityUtil.canHit(p, e));
        return r == null ? null : r.getHitPosition();
    }

    private static double radius(Mode mode) {
        return RADIUS.d() + (mode == Mode.RED ? RED_EXTRA_RADIUS.d() : 0);
    }

    private static void previewFirst(Player p, Vector at, int t) {
        Vector[] b = basis(p.getEyeLocation().getDirection().normalize());
        Particle.DustOptions dust = new Particle.DustOptions(Mode.NORMAL.dark, 0.9f);
        for (int i = 0; i < 28; i++) {
            double a = t * 0.08 + Math.PI * 2 * i / 28;
            Vector pt = at.clone().add(b[0].clone().multiply(Math.cos(a) * 1.2)).add(b[1].clone().multiply(Math.sin(a) * 1.2));
            p.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, dust);
        }
        p.spawnParticle(Particle.END_ROD, at.getX(), at.getY(), at.getZ(), 1, 0, 0, 0, 0);
    }

    private static void previewSecond(Player p, Vector from, Vector to, int t, double radius, Mode mode) {
        Particle.DustOptions line = new Particle.DustOptions(mode.mid, 0.7f);
        Vector d = to.clone().subtract(from);
        int n = (int) Math.min(80, d.length() / 1.5);
        for (int i = 1; i <= n; i++) {
            Vector pt = from.clone().add(d.clone().multiply((double) i / n));
            p.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, line);
        }
        Particle.DustOptions ring = new Particle.DustOptions(mode.dark, 1.0f);
        int pts = (int) (radius * 13);
        for (int i = 0; i < pts; i++) {
            double a = t * 0.05 + Math.PI * 2 * i / pts;
            p.spawnParticle(Particle.DUST, to.getX() + Math.cos(a) * radius, to.getY() + 0.1, to.getZ() + Math.sin(a) * radius, 1, 0, 0, 0, 0, ring);
        }
    }

    // =========================================================================
    // 이동 불가 (시야 효과 없이 : 걷기 속도 0 + 점프 0, 나갔다 오면 PDC 표시로 복구)
    // =========================================================================

    private void root(Player p, State s) {
        if (s.rooted) return;
        s.rooted = true;
        p.setSprinting(false);
        Root.hold(p, "ronova_root");          // 공용 (나갔다 오면 자동으로 풀림)
    }

    private void unroot(Player p, State s) {
        s.rooted = false;
        if (p != null) Root.release(p, "ronova_root");
    }

    /** 순간이동 뒤 잠깐 낙하 피해 X */
    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && System.currentTimeMillis() < s.noFallUntil) event.setCancelled(true);
    }

    // =========================================================================
    // 토큰 · 액션바
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.tokens >= MAX_TOKENS.i()) return;
        s.chargeMs += 100;
        if (s.chargeMs >= tokenMs(player)) {
            s.chargeMs = 0;
            s.tokens++;
            if (s.tokens >= MAX_TOKENS.i()) player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.4f);
        }
        manager.showActionBar(player);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return null;
        Component sep = Component.text(" | ", NamedTextColor.DARK_GRAY);
        if (s.phase == Phase.FIRST) {
            return Component.text("우클릭 - 거리증가", NamedTextColor.WHITE).append(sep)
                    .append(Component.text("좌클릭 - 마법진", NamedTextColor.WHITE).decorate(TextDecoration.BOLD)).append(sep)
                    .append(Component.text("F - 취소", NamedTextColor.GRAY)).append(sep)
                    .append(Component.text("앉기 - 줄이기", NamedTextColor.WHITE));
        }
        if (s.phase == Phase.SECOND) {
            Component bar = Component.text("좌클릭 - 발사", NamedTextColor.WHITE).decorate(TextDecoration.BOLD).append(sep);
            bar = s.mode == Mode.RED
                    ? bar.append(Component.text("강화됨", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                    : bar.append(Component.text("Q - 강화", NamedTextColor.GRAY));
            return bar.append(sep).append(Component.text("달리기 - 순간이동", NamedTextColor.WHITE)).append(sep)
                    .append(Component.text("F - 취소", NamedTextColor.GRAY));
        }
        if (s.phase == Phase.BLINK) {
            double left = Math.max(0, (BLINK_TICKS.i() - s.blinkTicks) / 20.0);
            return Component.text("순간이동 " + Cool.format(left) + "s", NamedTextColor.AQUA);
        }
        Component bar = null;
        if (s.tokens < MAX_TOKENS.i()) {
            bar = Component.text("로노바!!!!! " + s.tokens + "/" + MAX_TOKENS.i() + " (" + Cool.format(Math.max(0, tokenMs(player) - s.chargeMs) / 1000.0) + "s)",
                    s.tokens > 0 ? NamedTextColor.LIGHT_PURPLE : NamedTextColor.GRAY);
        }
        double lock = manager.get(player, Cool.AB);
        if (lock > 0) {
            Component l = Component.text("사용 불가 " + Cool.format(lock) + "s", NamedTextColor.RED);
            bar = bar == null ? l : bar.append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(l);
        }
        return bar;
    }

    @Override
    public void clear(UUID uuid) {
        onQuit(uuid);
        states.remove(uuid);   // 능력을 새로 받으면 토큰 2개
    }

    /** 나갈 때 : 조준·마법진만 정리하고 토큰은 남김 (충전은 onTick 이라 나가 있는 동안 멈춤) */
    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s == null) return;
        Player p = Bukkit.getPlayer(uuid);
        if (s.phase != Phase.NONE) cancelAim(p, s);
        if (s.rooted) unroot(p, s);
        if (s.self != null) {
            closeCircle(s.self);
            s.self = null;
        }
    }

    // =========================================================================
    // 발사 : 창 만들기 → 날아감 → 꽂힘 → 부서짐
    // =========================================================================

    private void launch(Player owner, State s, Circle circle, Circle self, Vector target, Mode mode) {
        World w = circle.world;
        UUID ownerId = owner.getUniqueId();
        double atk = StatBridge.getAttackDamage(owner);
        double ap = StatBridge.getMagic(owner);
        int formTicks = FORM_TICKS.i() + (mode == Mode.RED ? RED_EXTRA_FORM.i() : 0);
        double speed = FLY_SPEED.d() + (mode == Mode.RED ? RED_EXTRA_SPEED.d() : 0);
        double radius = radius(mode);
        Vector dir = circle.normal.clone();
        Quaternionf orient = new Quaternionf().rotationTo(new Vector3f(0, 1, 0),
                new Vector3f((float) -dir.getX(), (float) -dir.getY(), (float) -dir.getZ()));   // 끝이 날아가는 쪽
        Vector tipStart = circle.center.clone().add(dir.clone().multiply(0.6));
        List<Display> parts = new ArrayList<>();
        ItemDisplay root = spawnNail(w, tipStart.toLocation(w), parts, orient, mode);
        w.playSound(tipStart.toLocation(w), Sound.BLOCK_AMETHYST_CLUSTER_PLACE, 2.0f, 0.5f);
        w.spawnParticle(Particle.END_ROD, tipStart.toLocation(w), 30, 0.6, 0.6, 0.6, 0.12);

        new BukkitRunnable() {
            int t = 0;
            int stuck = -1;
            final Vector tip = tipStart.clone();
            final double total = target.distance(tipStart);
            final WaterShot water = new WaterShot(total);
            double travelled = 0;
            int closeTicks = -1;
            boolean released = false;

            @Override
            public void run() {
                t++;
                Player o = Bukkit.getPlayer(ownerId);
                // 내 발밑 마법진 : 창이 날아갈 때까지
                if (self != null && !released && o != null) {
                    self.center = o.getLocation().toVector().add(new Vector(0, 0.05, 0));
                    tickCircle(self, 1.0);
                }
                // 큰 마법진 : 창이 떠난 뒤 0.4초 동안 닫힘
                if (!circle.runes.isEmpty() || closeTicks < 0) {
                    if (t > formTicks && closeTicks < 0) closeTicks = 0;
                    if (closeTicks >= 0) closeTicks++;
                    double fade = closeTicks < 0 ? 1 : 1 - closeTicks / 8.0;
                    if (fade > 0.05) tickCircle(circle, fade);
                    else closeCircle(circle);
                }
                if (!root.isValid()) {
                    finish();
                    return;
                }
                if (t <= formTicks) {
                    w.spawnParticle(Particle.END_ROD, tip.toLocation(w).subtract(dir.clone().multiply(3)), 3, 0.5, 0.5, 0.5, 0.02);
                    if (mode == Mode.RED && t % 4 == 0) {
                        w.spawnParticle(Particle.DUST, tip.toLocation(w).subtract(dir.clone().multiply(3)), 8, 0.8, 0.8, 0.8, 0,
                                new Particle.DustOptions(Mode.RED.mid, 1.4f));
                    }
                    return;
                }
                if (!released) {
                    released = true;
                    if (self != null) closeCircle(self);
                    if (o != null && states.get(ownerId) == s) {
                        unroot(o, s);
                        s.mode = Mode.NORMAL;
                    }
                    w.playSound(tip.toLocation(w), Sound.ITEM_TRIDENT_RIPTIDE_3, 2.0f, mode == Mode.RED ? 0.9f : 1.3f);
                }
                if (stuck < 0) {
                    double step = Math.min(speed * water.speed(), total - travelled);
                    Vector from = tip.clone();
                    RayTraceResult block = step > 0 ? w.rayTraceBlocks(from.toLocation(w), dir, step, FluidCollisionMode.NEVER, true) : null;
                    double move = block != null ? block.getHitPosition().distance(from) : step;
                    Vector to = from.clone().add(dir.clone().multiply(move));
                    LivingEntity hit = entityOnPath(w, ownerId, from, to);
                    if (hit != null) to = closestOnSegment(from, to, hit.getBoundingBox().getCenter());
                    boolean active = water.advance(w, from, to);
                    if (water.speed() < WaterShot.MIN_SPEED) {
                        finish();
                        return;
                    }
                    boolean shortened = !active && water.range() < total;
                    trail(w, from, to, mode);
                    tip.copy(to);
                    travelled += from.distance(to);
                    root.teleport(tip.clone().add(dir.clone().multiply(0.7)).toLocation(w));
                    if (shortened || hit != null || block != null || travelled >= total - 1e-3) {
                        stuck = 0;
                        double ratio = BASE_RATIO.d() + travelled * PER_METER.d() + ap * PER_AP.d();
                        double damage = atk * ratio * (mode == Mode.RED ? RED_DAMAGE_MULT.d() : 1) * water.damage();
                        impact(ownerId, w, tip, damage, radius, mode);
                        if (mode == Mode.RED) redBolts(w, tipStart, tip.clone());
                    }
                    return;
                }
                if (++stuck % 5 == 0) {
                    w.spawnParticle(Particle.END_ROD, tip.toLocation(w).subtract(dir.clone().multiply(2 + Math.random() * 5)), 2, 0.3, 0.3, 0.3, 0.01);
                }
                if (stuck >= STUCK_TICKS.i()) {
                    shatter(w, tip.clone().subtract(dir.clone().multiply(4)), mode);
                    finish();
                }
            }

            private void finish() {
                for (Display d : parts) d.remove();
                root.remove();
                closeCircle(circle);
                if (self != null) closeCircle(self);
                if (!released) {
                    Player o = Bukkit.getPlayer(ownerId);
                    if (o != null && states.get(ownerId) == s) unroot(o, s);
                }
                cancel();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** 강화 : 창이 지나간 길에 빨간 불규칙 직선 4개 (1.5초 동안) */
    private void redBolts(World w, Vector from, Vector to) {
        Vector d = to.clone().subtract(from);
        double len = d.length();
        if (len < 1) return;
        Vector[] b = basis(d.clone().normalize());
        List<List<Vector>> bolts = new ArrayList<>();
        for (int k = 0; k < RED_BOLTS; k++) {
            List<Vector> pts = new ArrayList<>();
            int segs = Math.max(3, (int) (len / 2.5));
            for (int i = 0; i <= segs; i++) {
                double f = (double) i / segs;
                double amp = (i == 0 || i == segs) ? 0.2 : 0.9;
                Vector off = b[0].clone().multiply((random.nextDouble() * 2 - 1) * amp)
                        .add(b[1].clone().multiply((random.nextDouble() * 2 - 1) * amp));
                pts.add(from.clone().add(d.clone().multiply(f)).add(off));
            }
            bolts.add(pts);
        }
        Particle.DustOptions red = new Particle.DustOptions(Mode.RED.mid, 1.2f);
        Particle.DustOptions dark = new Particle.DustOptions(Mode.RED.dark, 0.9f);
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (++t > 30) {
                    cancel();
                    return;
                }
                if (t % 2 != 0) return;
                for (List<Vector> pts : bolts) {
                    for (int i = 0; i + 1 < pts.size(); i++) {
                        Vector a = pts.get(i), c = pts.get(i + 1);
                        double l = a.distance(c);
                        for (double k = 0; k < l; k += 0.35) {
                            Vector p = a.clone().add(c.clone().subtract(a).multiply(k / l));
                            w.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0, t < 20 ? red : dark);
                        }
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private static LivingEntity entityOnPath(World w, UUID ownerId, Vector from, Vector to) {
        Location mid = from.clone().add(to).multiply(0.5).toLocation(w);
        double r = from.distance(to) / 2 + 2;
        LivingEntity best = null;
        double bestAlong = Double.MAX_VALUE;
        Vector d = to.clone().subtract(from);
        for (Entity e : w.getNearbyEntities(mid, r, r, r)) {
            if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(ownerId, le)) continue;
            if (AbilityUtil.distanceToSegment(from, to, le) > HIT_RADIUS.d()) continue;
            double along = le.getBoundingBox().getCenter().subtract(from).dot(d);
            if (along < bestAlong) {
                best = le;
                bestAlong = along;
            }
        }
        return best;
    }

    private static Vector closestOnSegment(Vector a, Vector b, Vector p) {
        Vector ab = b.clone().subtract(a);
        double len = ab.lengthSquared();
        double k = len < 1e-9 ? 0 : Math.max(0, Math.min(1, p.clone().subtract(a).dot(ab) / len));
        return a.clone().add(ab.multiply(k));
    }

    private static void trail(World w, Vector from, Vector to, Mode mode) {
        Particle.DustOptions light = new Particle.DustOptions(mode.light, 1.3f);
        Particle.DustOptions mid = new Particle.DustOptions(mode.mid, 1.0f);
        double len = from.distance(to);
        for (double k = 0; k < len; k += 0.5) {
            Vector p = from.clone().add(to.clone().subtract(from).multiply(k / len));
            w.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0.05, 0.05, 0.05, 0, light);
            w.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0.25, 0.25, 0.25, 0, mid);
        }
    }

    private void impact(UUID ownerId, World w, Vector at, double damage, double radius, Mode mode) {
        Player owner = Bukkit.getPlayer(ownerId);
        Location loc = at.toLocation(w);
        w.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, mode == Mode.RED ? 2.0f : 1.2f, mode == Mode.RED ? 0.9f : 1.4f);
        w.playSound(loc, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 2.0f, 0.5f);
        w.playSound(loc, Sound.BLOCK_NOTE_BLOCK_BELL, 1.5f, 0.6f);
        w.spawnParticle(Particle.DUST, loc, 40, 0.2, 0.2, 0.2, 0, new Particle.DustOptions(mode.light, 4.0f));   // 번쩍 (FLASH 는 쓰지 않음)
        w.spawnParticle(Particle.END_ROD, loc, 80, 0.3, 0.3, 0.3, 0.45);
        w.spawnParticle(Particle.DUST, loc, (int) (radius * 40), radius * 0.6, radius * 0.4, radius * 0.6, 0, new Particle.DustOptions(mode.mid, 1.6f));
        Location ground = AbilityUtil.groundBelow(loc.clone().add(0, 0.5, 0), 4);
        if (ground != null) {
            for (double r = 0.5; r <= radius + 0.6; r += 0.7) {
                AbilityUtil.ring(ground.clone(), r, new Particle.DustOptions(r > radius ? mode.dark : mode.mid, 1.3f), (int) (r * 14));
            }
        }
        if (owner == null) return;
        for (LivingEntity le : w.getNearbyLivingEntities(loc, radius + 2)) {
            if (!AbilityUtil.canHit(owner, le)) continue;
            if (AbilityUtil.distanceToBody(at, le) > radius) continue;
            AbilityUtil.abilityDamage(le, damage, owner);
            Cc.push(le, Cc.Type.LAUNCH, le.getVelocity().setY(Math.max(le.getVelocity().getY(), LIFT.d())));
        }
    }

    private static void shatter(World w, Vector mid, Mode mode) {
        Location loc = mid.toLocation(w);
        w.playSound(loc, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1.5f, 0.8f);
        w.playSound(loc, Sound.BLOCK_GLASS_BREAK, 1.0f, 0.7f);
        w.spawnParticle(Particle.BLOCK, loc, 60, 1.2, 1.2, 1.2, 0, glassFor(mode).createBlockData());
        w.spawnParticle(Particle.END_ROD, loc, 30, 1.2, 1.2, 1.2, 0.05);
    }

    // =========================================================================
    // 마법진 (임의 방향 : normal 쪽을 바라봄)
    // =========================================================================

    private static Vector[] basis(Vector n) {
        Vector ref = Math.abs(n.getY()) < 0.9 ? new Vector(0, 1, 0) : new Vector(1, 0, 0);
        Vector e1 = n.clone().crossProduct(ref).normalize();
        Vector e2 = n.clone().crossProduct(e1).normalize();
        return new Vector[]{e1, e2};
    }

    /** 큰 마법진 (룬 글자 포함) */
    private Circle openCircle(World w, Vector center, Mode mode) {
        Circle c = new Circle();
        c.world = w;
        c.center = center.clone();
        c.mode = mode;
        for (int i = 0; i < RUNE_COUNT * 2; i++) {
            TextDisplay d = w.spawn(center.toLocation(w), TextDisplay.class, e -> {
                e.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                e.setShadowed(false);
                e.setPersistent(false);
                e.setBillboard(Display.Billboard.FIXED);
                e.setBrightness(new Display.Brightness(15, 15));
                e.setTeleportDuration(2);
                e.setInterpolationDuration(2);
                e.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0, 0, 0), new Quaternionf()));
            });
            c.runes.add(d);
        }
        return c;
    }

    /** 내 발밑 마법진 (작게, 누움, 룬 글자 없음) */
    private static Circle selfCircle(Player p, Mode mode) {
        Circle c = new Circle();
        c.world = p.getWorld();
        c.center = p.getLocation().toVector().add(new Vector(0, 0.05, 0));
        c.normal = new Vector(0, 1, 0);
        c.mode = mode;
        c.size = SELF_CIRCLE_SCALE;
        return c;
    }

    private static void closeCircle(Circle c) {
        for (TextDisplay d : c.runes) d.remove();
        c.runes.clear();
        c.scale = 0;
    }

    private static void tickCircle(Circle c, double fade) {
        c.t++;
        c.scale = Math.min(1.0, c.t / 10.0) * fade * c.size;
        if (c.t % 2 == 0) drawCircle(c);
        moveRunes(c);
    }

    private static void drawCircle(Circle c) {
        World w = c.world;
        Vector[] b = basis(c.normal);
        double s = c.scale;
        Mode m = c.mode;
        double spinOut = Math.toRadians(c.t * 0.9);
        double spinIn = -Math.toRadians(c.t * 1.8);
        float dot = (float) Math.max(0.6, Math.min(1.2, 1.2 * s / CIRCLE_SCALE + 0.3));
        Particle.DustOptions dark = new Particle.DustOptions(m.dark, dot);
        Particle.DustOptions mid = new Particle.DustOptions(m.mid, dot * 0.85f);
        Particle.DustOptions light = new Particle.DustOptions(m.light, dot * 0.75f);
        int detail = s < 0.6 ? 2 : 1;   // 작은 마법진은 점을 덜 찍음

        circle(w, c.center, b, 5.0 * s, 90 / detail, dark, spinOut);
        circle(w, c.center, b, 4.75 * s, 84 / detail, mid, spinOut);
        circle(w, c.center, b, 3.45 * s, 64 / detail, dark, spinIn);
        circle(w, c.center, b, 2.3 * s, 46 / detail, light, spinIn);
        for (int i = 0; i < 8; i++) {
            double a = spinOut + Math.PI * 2 * i / 8;
            line(w, c.center, b, 5.0 * s, a, 5.45 * s, a, 4, light);
        }
        for (int tri = 0; tri < 2; tri++) {
            for (int i = 0; i < 3; i++) {
                double a1 = spinIn + Math.PI * 2 * i / 3 + tri * Math.PI / 3;
                double a2 = spinIn + Math.PI * 2 * (i + 1) / 3 + tri * Math.PI / 3;
                line(w, c.center, b, 2.3 * s, a1, 2.3 * s, a2, 14 / detail, mid);
            }
        }
        for (int i = 0; i < 8; i++) {
            double a = spinOut * 2 + Math.PI * 2 * i / 8;
            line(w, c.center, b, 0, a, (i % 2 == 0 ? 1.1 : 0.55) * s, a, 5, light);
        }
        // 강화 : 바깥에 더 큰 원 (두 줄 + 가시 16개 + 작은 원 4개)
        if (m == Mode.RED) {
            double spinBig = -Math.toRadians(c.t * 0.6);
            circle(w, c.center, b, 6.6 * s, 110 / detail, dark, spinBig);
            circle(w, c.center, b, 7.0 * s, 116 / detail, mid, spinBig);
            for (int i = 0; i < 16; i++) {
                double a = spinBig + Math.PI * 2 * i / 16;
                line(w, c.center, b, 7.0 * s, a, (i % 2 == 0 ? 7.9 : 7.45) * s, a, 4, light);
            }
            for (int i = 0; i < 4; i++) {
                double a = spinBig + Math.PI / 4 + Math.PI / 2 * i;
                Vector cc = onCircle(c.center, b, 6.8 * s, a);
                circle(w, cc, b, 0.7 * s, 16 / detail, light, spinBig);
            }
        }
        w.spawnParticle(Particle.END_ROD, c.center.getX(), c.center.getY(), c.center.getZ(), 1, 0.1, 0.1, 0.1, 0.01);
        if (c.t % 6 == 0 && s > 0.6) {
            w.spawnParticle(Particle.DUST, c.center.getX(), c.center.getY(), c.center.getZ(), 6, 0.15, 0.15, 0.15, 0,
                    new Particle.DustOptions(m.light, 3.0f));
        }
    }

    private static Vector onCircle(Vector center, Vector[] b, double r, double a) {
        return center.clone().add(b[0].clone().multiply(Math.cos(a) * r)).add(b[1].clone().multiply(Math.sin(a) * r));
    }

    private static void circle(World w, Vector center, Vector[] b, double r, int points, Particle.DustOptions dust, double offset) {
        for (int i = 0; i < points; i++) {
            Vector p = onCircle(center, b, r, offset + Math.PI * 2 * i / points);
            w.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0, dust);
        }
    }

    private static void line(World w, Vector center, Vector[] b, double r1, double a1, double r2, double a2, int points, Particle.DustOptions dust) {
        Vector p1 = onCircle(center, b, r1, a1), p2 = onCircle(center, b, r2, a2);
        for (int i = 0; i <= points; i++) {
            Vector p = p1.clone().add(p2.clone().subtract(p1).multiply((double) i / points));
            w.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0, dust);
        }
    }

    /** 룬 글자 : 원 둘레에 마법진 면을 따라 누움 (앞·뒤 두 장씩), 글자 아래가 가운데를 향함. 색은 마법진 색 */
    private static void moveRunes(Circle c) {
        if (c.runes.isEmpty() || c.t % 2 != 0) return;
        if (c.runeMode != c.mode) {
            c.runeMode = c.mode;
            for (int i = 0; i < c.runes.size(); i++) {
                String ch = String.valueOf(RUNES.charAt((i / 2) % RUNES.length()));
                c.runes.get(i).text(Component.text(ch, TextColor.color(c.mode.rune)).decorate(TextDecoration.BOLD));
            }
        }
        Vector[] b = basis(c.normal);
        double spin = Math.toRadians(c.t * 0.9);
        float size = (float) (2.4 * c.scale);
        for (int i = 0; i < c.runes.size(); i++) {
            TextDisplay d = c.runes.get(i);
            if (!d.isValid()) continue;
            int idx = i / 2;
            boolean front = i % 2 == 0;
            double a = spin + Math.PI * 2 * idx / RUNE_COUNT;
            Vector radial = b[0].clone().multiply(Math.cos(a)).add(b[1].clone().multiply(Math.sin(a)));
            Vector z = front ? c.normal.clone() : c.normal.clone().multiply(-1);
            Vector x = radial.clone().crossProduct(z).normalize();
            Matrix3f m = new Matrix3f();
            m.setColumn(0, (float) x.getX(), (float) x.getY(), (float) x.getZ());
            m.setColumn(1, (float) radial.getX(), (float) radial.getY(), (float) radial.getZ());
            m.setColumn(2, (float) z.getX(), (float) z.getY(), (float) z.getZ());
            Quaternionf q = m.getNormalizedRotation(new Quaternionf());
            Vector3f off = q.transform(new Vector3f(0, 0, 0.02f));
            d.setInterpolationDelay(0);
            d.setTransformation(new Transformation(off, q, new Vector3f(size, size, size), new Quaternionf()));
            Vector p = onCircle(c.center, b, RUNE_RADIUS * c.scale, a);
            d.teleport(new Location(c.world, p.getX(), p.getY(), p.getZ()));
        }
    }

    // =========================================================================
    // 창 (블록 디스플레이 막대 조합, 끝 = 뿌리 위치, orient 로 방향)
    // =========================================================================

    private static Material glassFor(Mode mode) {
        return mode == Mode.RED ? Material.RED_STAINED_GLASS : Material.PURPLE_STAINED_GLASS;
    }

    private ItemDisplay spawnNail(World w, Location tip, List<Display> parts, Quaternionf orient, Mode mode) {
        ItemDisplay root = w.spawn(tip, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
        float s = (float) NAIL_SCALE;
        Material glass = glassFor(mode);
        Material core = Material.WHITE_CONCRETE;
        Material edge = mode == Mode.RED ? Material.ORANGE_STAINED_GLASS : Material.MAGENTA_STAINED_GLASS;
        Color glow = mode.dark;

        float tipW = 0.32f * s, tipH = 1.3f * s;
        bar(root, parts, orient, glow, edge, new Vector3f(0, 0, 0), new Vector3f(tipW, tipH, 0), 0.11f * s);
        bar(root, parts, orient, glow, edge, new Vector3f(0, 0, 0), new Vector3f(-tipW, tipH, 0), 0.11f * s);
        bar(root, parts, orient, glow, edge, new Vector3f(0, 0, 0), new Vector3f(0, tipH, tipW), 0.11f * s);
        bar(root, parts, orient, glow, edge, new Vector3f(0, 0, 0), new Vector3f(0, tipH, -tipW), 0.11f * s);
        bar(root, parts, orient, glow, core, new Vector3f(0, 0.25f * s, 0), new Vector3f(0, 8.2f * s, 0), 0.15f * s);
        float seg = 1.15f * s, half = 0.42f * s;
        for (int k = 0; k < 6; k++) {
            float y0 = 1.2f * s + k * seg;
            float ym = y0 + seg / 2, y1 = y0 + seg;
            float th = 0.09f * s;
            for (int plane = 0; plane < 2; plane++) {
                Vector3f left = plane == 0 ? new Vector3f(-half, ym, 0) : new Vector3f(0, ym, -half);
                Vector3f right = plane == 0 ? new Vector3f(half, ym, 0) : new Vector3f(0, ym, half);
                Vector3f bottom = new Vector3f(0, y0, 0), top = new Vector3f(0, y1, 0);
                bar(root, parts, orient, glow, glass, bottom, left, th);
                bar(root, parts, orient, glow, glass, left, top, th);
                bar(root, parts, orient, glow, glass, bottom, right, th);
                bar(root, parts, orient, glow, glass, right, top, th);
            }
        }
        float gy = 8.1f * s;
        bar(root, parts, orient, glow, edge, new Vector3f(-0.95f * s, gy, 0), new Vector3f(0.95f * s, gy, 0), 0.13f * s);
        bar(root, parts, orient, glow, edge, new Vector3f(0, gy, -0.95f * s), new Vector3f(0, gy, 0.95f * s), 0.13f * s);
        bar(root, parts, orient, glow, glass, new Vector3f(-0.5f * s, gy + 0.45f * s, 0), new Vector3f(0.5f * s, gy + 0.45f * s, 0), 0.1f * s);
        bar(root, parts, orient, glow, glass, new Vector3f(0, gy + 0.45f * s, -0.5f * s), new Vector3f(0, gy + 0.45f * s, 0.5f * s), 0.1f * s);
        float py = gy + 0.75f * s, ps = 0.32f * s;
        Quaternionf diamond = new Quaternionf().rotateY((float) Math.PI / 4).rotateX((float) Math.atan(Math.sqrt(0.5)));
        Vector3f offset = diamond.transform(new Vector3f(-ps / 2, -ps / 2, -ps / 2));
        parts.add(part(root, core, orient, glow, new Vector3f(0, py, 0).add(offset), diamond, new Vector3f(ps, ps, ps)));
        return root;
    }

    private void bar(ItemDisplay root, List<Display> parts, Quaternionf orient, Color glow, Material mat, Vector3f a, Vector3f b, float th) {
        Vector3f dir = new Vector3f(b).sub(a);
        float len = dir.length();
        if (len < 1e-4) return;
        Quaternionf q = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), new Vector3f(dir).normalize());
        Vector3f trans = new Vector3f(a).add(q.transform(new Vector3f(-th / 2, 0, -th / 2)));
        parts.add(part(root, mat, orient, glow, trans, q, new Vector3f(th, len, th)));
    }

    private BlockDisplay part(ItemDisplay root, Material mat, Quaternionf orient, Color glow, Vector3f trans, Quaternionf rot, Vector3f scale) {
        Vector3f t = new Quaternionf(orient).transform(new Vector3f(trans));
        Quaternionf r = new Quaternionf(orient).mul(rot);
        BlockDisplay d = root.getWorld().spawn(root.getLocation(), BlockDisplay.class, e -> {
            e.setBlock(mat.createBlockData());
            e.setPersistent(false);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setGlowing(true);
            e.setGlowColorOverride(glow);
            e.setTransformation(new Transformation(t, r, scale, new Quaternionf()));
        });
        root.addPassenger(d);
        return d;
    }
}
