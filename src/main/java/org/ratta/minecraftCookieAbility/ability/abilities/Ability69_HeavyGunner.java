package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.CombatStance;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 69번 - 중화기병 (이름은 임의로 정함)
 *   [앉기 + F] 전투태세 (CombatStance 공통 : 9번 칸 = 취소, 재장전은 칸을 바꿔도 계속, 피해는 태세 직전 들고 있던 무기 공격력 기준)
 *   1번 점사총 (석궁 자세) : 탄약 24 + 마법 1당 1. 좌클릭 = 3발 점사 (0.1초 간격, 다음 점사까지 0.4초), 히트스캔, 발당 공격력 20%.
 *       20m 넘으면 2m 당 4% 감소 / 줌 (우클릭, 총이 화면 가운데) 중에는 45m 넘으면 2m 당 1% 감소. 달리는 중엔 총을 내리고 못 쏨. Q = 재장전 4초
 *   2번 수류탄 : 좌클릭 = 안전핀을 뽑고 (핀이 튕겨 나감) 1초 뒤 던짐 (곡사, 튕김) → 던진 뒤 4초에 폭발 반지름 3.5m 공격력 200%. 쿨타임 16초 (cool_ac)
 *       손에 든 수류탄은 내 화면에선 조금 위, 다른 사람에게는 조금 아래
 *   3번 바주카 (석궁 자세) : 좌클릭 = 한 발 (초당 30m, 곡사, 최대 150m) → 반지름 8m 공격력 50% + 대상 최대 체력 20%, 쏘면 나는 뒤로 크게 밀림. 쿨타임 20초 (cool_ab)
 *   4번 오버드라이브 프로토콜 (빨간 이름) : 평소엔 들어도 아무것도 없음. 좌클릭 = 시전 → 10초 동안 팔에 V4 장착, 강제 비행 (땅에서 0.4블록 띄움), 이동 속도 -20% (시야 변화 X), 달리기 불가.
 *       지속 중 좌클릭 (어느 칸이든) = 1초 모았다가 빛 구체 발사 (초당 35m, 2초에 한 번) → 바닥에 황금 눈 문양이 지형을 따라 그려지고
 *       반지름 8m 가운데 공격력 300% ~ 끝 80%. 끝나면 쿨타임 40초 (cool_ps)
 */
public class Ability69_HeavyGunner extends CombatStance {

    // ===== 1번 점사총 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val AMMO_BASE = Patch.ofInt(69, "1 burst gun", "ammo_base", 24, "AMMO_BASE");
    private static final Patch.Val SHOT_DAMAGE = Patch.of(69, "1 burst gun", "shot_damage", 0.20, "SHOT_DAMAGE");
    private static final Patch.Val BURST = Patch.ofInt(69, "1 burst gun", "burst", 3, "BURST");
    private static final Patch.Val BURST_GAP_TICKS = Patch.ofInt(69, "1 burst gun", "burst_gap_ticks", 2, "0.1초");
    private static final Patch.Val BURST_GAP_MS = Patch.ofInt(69, "1 burst gun", "burst_gap_ms", 400, "BURST_GAP_MS");
    private static final Patch.Val FALLOFF_START = Patch.of(69, "1 burst gun", "falloff_start", 20, "20m 넘으면 2m 당 4%");
    private static final Patch.Val FALLOFF_PER_2M = Patch.of(69, "1 burst gun", "falloff_per_2m", 0.04, "20m 넘으면 2m 당 4%");
    private static final Patch.Val ZOOM_FALLOFF_START = Patch.of(69, "1 burst gun", "zoom_falloff_start", 45, "줌 : 45m 넘으면 2m 당 1%");
    private static final Patch.Val ZOOM_FALLOFF_PER_2M = Patch.of(69, "1 burst gun", "zoom_falloff_per_2m", 0.01, "줌 : 45m 넘으면 2m 당 1%");
    private static final Patch.Val GUN_RANGE = Patch.of(69, "1 burst gun", "gun_range", 70, "피해가 0 이 되는 거리 (줌은 최대 사거리로 자름)");
    private static final Patch.Val ZOOM_GUN_RANGE = Patch.of(69, "1 burst gun", "zoom_gun_range", 160, "피해가 0 이 되는 거리 (줌은 최대 사거리로 자름)");
    private static final Patch.Val GRENADE_COOLDOWN = Patch.of(69, "2 grenade", "grenade_cooldown", 16.0, "GRENADE_COOLDOWN");
    private static final Patch.Val GRENADE_DAMAGE = Patch.of(69, "2 grenade", "grenade_damage", 2.0, "GRENADE_DAMAGE");
    private static final Patch.Val GRENADE_RADIUS = Patch.of(69, "2 grenade", "grenade_radius", 3.5, "GRENADE_RADIUS");
    private static final Patch.Val GRENADE_PIN_TICKS = Patch.ofInt(69, "2 grenade", "grenade_pin_ticks", 20, "GRENADE_PIN_TICKS");
    private static final Patch.Val GRENADE_FUSE_TICKS = Patch.ofInt(69, "2 grenade", "grenade_fuse_ticks", 80, "GRENADE_FUSE_TICKS");
    private static final Patch.Val GRENADE_SPEED = Patch.of(69, "2 grenade", "grenade_speed", 1.35, "블록/틱 (초당 27m) — 임의로 정한 값");
    private static final Patch.Val BAZOOKA_COOLDOWN = Patch.of(69, "3 bazooka", "bazooka_cooldown", 20.0, "임의로 정한 값 (기획에 없음)");
    private static final Patch.Val BAZOOKA_DAMAGE = Patch.of(69, "3 bazooka", "bazooka_damage", 0.5, "BAZOOKA_DAMAGE");
    private static final Patch.Val BAZOOKA_MAXHP = Patch.of(69, "3 bazooka", "bazooka_maxhp", 0.2, "BAZOOKA_MAXHP");
    private static final Patch.Val BAZOOKA_RADIUS = Patch.of(69, "3 bazooka", "bazooka_radius", 8, "BAZOOKA_RADIUS");
    private static final Patch.Val BAZOOKA_SPEED = Patch.of(69, "3 bazooka", "bazooka_speed", 30.0 / 20.0, "BAZOOKA_SPEED");
    private static final Patch.Val BAZOOKA_RANGE = Patch.of(69, "3 bazooka", "bazooka_range", 150, "BAZOOKA_RANGE");
    private static final Patch.Val RECOIL_SPEED = Patch.of(69, "3 bazooka", "recoil_speed", 1.25, "뒤로 밀리는 수평 속도 (블록/틱, 약 9m) — 임의로 정한 값");
    private static final Patch.Val V4_COOLDOWN = Patch.of(69, "4 overdrive", "v4_cooldown", 40.0, "임의로 정한 값 (기획에 없음), 끝난 뒤부터");
    private static final Patch.Val V4_TICKS = Patch.ofInt(69, "4 overdrive", "v4_ticks", 200, "V4_TICKS");
    private static final Patch.Val V4_SHOT_GAP_MS = Patch.ofInt(69, "4 overdrive", "v4_shot_gap_ms", 2000, "2초에 한 번");
    private static final Patch.Val V4_WINDUP = Patch.ofInt(69, "4 overdrive", "v4_windup", 20, "선딜 1초");
    private static final Patch.Val V4_SLOW = Patch.of(69, "4 overdrive", "v4_slow", 0.20, "V4_SLOW");
    private static final Patch.Val V4_SPEED = Patch.of(69, "4 overdrive", "v4_speed", 35.0 / 20.0, "V4_SPEED");
    private static final Patch.Val V4_RANGE = Patch.of(69, "4 overdrive", "v4_range", 80, "구체 최대 거리 — 임의로 정한 값");
    private static final Patch.Val V4_RADIUS = Patch.of(69, "4 overdrive", "v4_radius", 8, "V4_RADIUS");
    private static final Patch.Val V4_DAMAGE_CENTER = Patch.of(69, "4 overdrive", "v4_damage_center", 3.0, "V4_DAMAGE_CENTER");
    private static final Patch.Val V4_DAMAGE_EDGE = Patch.of(69, "4 overdrive", "v4_damage_edge", 0.8, "V4_DAMAGE_EDGE");
    // ===== 여기까지 =====

    // ===== 2번 수류탄 =====
    private static final double GRENADE_GRAVITY = 0.06;       // — 임의로 정한 값
    private static final double GRENADE_OWNER_UP = 0.12;      // 내 화면에선 이만큼 위 — 임의로 정한 값
    private static final double GRENADE_OTHERS_DOWN = 0.15;   // 다른 사람에게는 이만큼 아래 — 임의로 정한 값

    // ===== 3번 바주카 =====
    private static final double BAZOOKA_GRAVITY = 0.012;      // 곡사 (더 멀리) — 임의로 정한 값
    private static final double RECOIL_LIFT = 0.4;            // 살짝 띄워서 땅 마찰 없이 — 임의로 정한 값

    // ===== 4번 오버드라이브 프로토콜 (V4) =====
    private static final float EYE_SCALE = 2.6f;              // 바닥 눈 문양 크기 (원본 폭 2.5블록 → 6.5블록) — 임의로 정한 값
    private static final int EYE_TICKS = 50;                  // 눈 문양이 남아 있는 시간 — 임의로 정한 값
    private static final int EYE_DRAW_TICKS = 8;              // 가운데부터 그려지는 시간 — 임의로 정한 값
    private static final long FALL_SAFE_MS = 5000;            // 비행 끝난 뒤 낙하 피해 X — 임의로 정한 값
    private static final double V4_HOVER = 0.4;               // 비행 중 땅에서 최소 높이

    private static final class Extra {
        long nextBurst;
        boolean grenadePending;
        int v4Ticks = -1;            // -1 = 꺼짐
        boolean prevAllowFlight;
        long nextV4Shot;
        int windup = -1;             // -1 = 모으는 중 아님
        long fallSafeUntil;
    }

    private final Map<UUID, Extra> extras = new HashMap<>();
    private final List<Weapon> weapons;
    private final Weapon v4Idle, v4Arm, grenadeNoPin;
    private final CubeModel ammoModel, trailModel, pinModel;
    private final List<float[]> eyePoints = new ArrayList<>();
    private final NamespacedKey v4Key;

    public Ability69_HeavyGunner(MinecraftCookieAbility plugin) {
        super(plugin, "gunner");
        this.v4Key = new NamespacedKey(plugin, "gunner_v4_fly");
        PlayerSpeed.init(plugin);
        CubeModel rifle = CubeModel.load(plugin, "models/weapon_rifle.txt");
        CubeModel grenade = CubeModel.load(plugin, "models/weapon_grenade.txt");
        CubeModel grenadeBody = CubeModel.load(plugin, "models/weapon_grenade_body.txt");
        CubeModel bazooka = CubeModel.load(plugin, "models/weapon_bazooka.txt");
        CubeModel v4 = CubeModel.load(plugin, "models/solar_v4.txt");
        pinModel = CubeModel.load(plugin, "models/weapon_grenade_pin.txt");
        ammoModel = CubeModel.load(plugin, "models/weapon_bazooka_ammo.txt");
        trailModel = CubeModel.load(plugin, "models/solar_trail.txt");
        loadEyePoints();
        Quaternionf none = new Quaternionf();
        Weapon gun = new Weapon(0, "점사총", NamedTextColor.GOLD, Material.CROSSBOW, true, rifle, new Vector3f(0, -2.8f, 0), 2.3f,
                CubeModel.X_TO_Z, 0.7, 0.26, 0.34, false, 0, 0);
        Weapon gren = new Weapon(1, "수류탄", NamedTextColor.GOLD, Material.FIREWORK_STAR, false, grenade, new Vector3f(0, -2.4f, 0), 1.0f,
                none, 0.45, 0.38, 0.55, true, GRENADE_OWNER_UP, GRENADE_OTHERS_DOWN);
        grenadeNoPin = new Weapon(1, "수류탄", NamedTextColor.GOLD, Material.FIREWORK_STAR, false, grenadeBody, new Vector3f(0, -2.4f, 0), 1.0f,
                none, 0.45, 0.38, 0.55, true, GRENADE_OWNER_UP, GRENADE_OTHERS_DOWN);
        Weapon baz = new Weapon(2, "바주카", NamedTextColor.GOLD, Material.CROSSBOW, true, bazooka, new Vector3f(0, -3.2f, 0), 1.0f,
                CubeModel.X_TO_Z, 0.15, 0.3, 0.1, false, 0, 0);
        // 평소 : 이름만 (모델 X, 석궁 자세 X) / 시전 중 : 오른팔에 끼운 V4 (석궁 자세로 팔을 앞으로)
        v4Idle = new Weapon(3, "오버드라이브 프로토콜", NamedTextColor.RED, Material.BLAZE_ROD, false, null, new Vector3f(), 1f,
                none, 0, 0, 0, false, 0, 0);
        v4Arm = new Weapon(3, "오버드라이브 프로토콜", NamedTextColor.RED, Material.CROSSBOW, true, v4, new Vector3f(0, -8.6f, 0), 0.55f,
                CubeModel.NEG_X_TO_Z, 0.8, 0.33, 0.32, false, 0, 0);
        weapons = List.of(gun, gren, baz, v4Idle);
    }

    private void loadEyePoints() {
        try (InputStream in = plugin.getResource("models/solar_eye_points.txt")) {
            if (in == null) {
                plugin.getLogger().warning("69번 눈 문양 파일이 없습니다 (models/solar_eye_points.txt)");
                return;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] t = line.split("\\s+");
                eyePoints.add(new float[]{Float.parseFloat(t[0]), Float.parseFloat(t[1])});
            }
        } catch (Exception e) {
            plugin.getLogger().warning("69번 눈 문양을 읽지 못했습니다: " + e.getMessage());
        }
    }

    @Override
    public int id() {
        return 69;
    }

    @Override
    public String name() {
        return "중화기병";
    }

    @Override
    protected List<Weapon> weapons() {
        return weapons;
    }

    @Override
    protected int maxAmmo(Player p) {
        return AMMO_BASE.i() + (int) Math.floor(StatBridge.getMagic(p));
    }

    private Extra extra(Player p) {
        return extras.computeIfAbsent(p.getUniqueId(), k -> new Extra());
    }

    @Override
    protected void fire(Player p, Data d, int slot) {
        switch (slot) {
            case 0 -> burst(p, d);
            case 1 -> grenade(p, d);
            case 2 -> bazooka(p, d);
            case 3 -> startV4(p, d);
            default -> { }
        }
    }

    // =========================================================================
    // 1번 점사총
    // =========================================================================

    private void burst(Player p, Data d) {
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        if (now < x.nextBurst) return;
        if (reloading(d)) return;
        refillInfinity(p, d);                               // 무한 인챈트
        if (d.ammo <= 0) {
            plugin.getAbilityManager().flashError(p, "탄약이 없습니다 (Q = 재장전)");
            p.playSound(p.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 0.8f, 1.6f);
            return;
        }
        markAction(d);
        int burst = BURST.i() + (AbilityUtil.multishot(p) ? 2 : 0);   // 다중 발사 : 점사 3 → 5 (탄도 5발)
        x.nextBurst = now + (burst - 1) * BURST_GAP_TICKS.i() * 50L + org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(p, BURST_GAP_MS.l());   // 공격속도 (2026-12-01)
        UUID uuid = p.getUniqueId();
        BukkitRunnable r = new BukkitRunnable() {
            int n;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || n >= burst || !inStance(q) || q.isSprinting() || !useAmmo(q, d)) {
                    cancel();
                    untrackTask(this);
                    return;
                }
                shoot(q, d);
                n++;
            }
        };
        trackTask(r);
        r.runTaskTimer(plugin, 0L, BURST_GAP_TICKS.i());
    }

    /** 히트스캔 한 발 */
    private void shoot(Player p, Data d) {
        AbilityUtil.useWear(p, null);
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        boolean zoom = zoomed(d);
        double range = zoom ? ZOOM_GUN_RANGE.d() : GUN_RANGE.d();
        World w = p.getWorld();
        range = WaterShot.clip(w, eye.toVector(), dir, range);
        RayTraceResult hit = w.rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, 0.1,
                e -> AbilityUtil.canHit(p, e));
        Vector end = hit != null ? hit.getHitPosition() : eye.toVector().add(dir.clone().multiply(range));
        // 총알 궤적 (총구 → 맞은 곳)
        Location from = muzzle(p, weaponAt(0), 0.9);
        Vector seg = end.clone().subtract(from.toVector());
        double len = seg.length();
        Particle.DustOptions tracer = new Particle.DustOptions(Color.fromRGB(255, 220, 140), 0.6f);
        for (double t = 0.3; t < len; t += 0.7) {
            Vector pt = from.toVector().add(seg.clone().multiply(t / len));
            w.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, tracer);
        }
        w.spawnParticle(Particle.SMOKE, from, 2, 0.02, 0.02, 0.02, 0.01);
        // 탁 탁 탁 (둔탁한 총소리)
        w.playSound(from, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 1.0f, 0.8f);
        w.playSound(from, Sound.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, 0.35f, 1.9f);
        if (hit == null) return;
        if (hit.getHitEntity() instanceof LivingEntity le) {
            double dist = eye.toVector().distance(hit.getHitPosition());
            double mult = zoom ? 1 - Math.max(0, dist - ZOOM_FALLOFF_START.d()) / 2 * ZOOM_FALLOFF_PER_2M.d()
                    : 1 - Math.max(0, dist - FALLOFF_START.d()) / 2 * FALLOFF_PER_2M.d();
            double dmg = atk(p) * SHOT_DAMAGE.d() * Math.max(0, mult);
            if (dmg > 0) {
                le.setNoDamageTicks(0);                    // 점사 3발이 무적 시간에 막히지 않게
                AbilityUtil.abilityDamage(le, dmg, p, AbilityUtil.Kind.HITSCAN);
            }
            final double rng = range;
            AbilityUtil.hitscanPierce(p, eye, dir, rng, 0.1, le, (t, d2, pm) -> {   // 관통 인챈트
                double m2 = zoom ? 1 - Math.max(0, d2 - ZOOM_FALLOFF_START.d()) / 2 * ZOOM_FALLOFF_PER_2M.d()
                        : 1 - Math.max(0, d2 - FALLOFF_START.d()) / 2 * FALLOFF_PER_2M.d();
                double dm = atk(p) * SHOT_DAMAGE.d() * Math.max(0, m2) * pm;
                if (dm <= 0) return;
                t.setNoDamageTicks(0);
                AbilityUtil.abilityDamage(t, dm, p, AbilityUtil.Kind.HITSCAN);
            });
            w.spawnParticle(Particle.CRIT, hit.getHitPosition().toLocation(w), 4, 0.1, 0.1, 0.1, 0.1);
        } else if (hit.getHitBlock() != null) {
            w.spawnParticle(Particle.BLOCK, hit.getHitPosition().toLocation(w), 4, 0.05, 0.05, 0.05, 0, hit.getHitBlock().getBlockData());
        }
    }

    // =========================================================================
    // 2번 수류탄
    // =========================================================================

    private void grenade(Player p, Data d) {
        Extra x = extra(p);
        AbilityManager m = plugin.getAbilityManager();
        if (x.grenadePending) return;
        if (!m.isReady(p, Cool.AC)) {
            m.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        markAction(d);
        x.grenadePending = true;                           // 이 동안 손에는 핀 없는 수류탄 (forcedWeapon)
        pullPin(p, d);
        UUID uuid = p.getUniqueId();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            x.grenadePending = false;
            Player q = plugin.getServer().getPlayer(uuid);
            if (q == null || !inStance(q)) return;
            markAction(d);
            plugin.getAbilityManager().setCooldown(q, Cool.AC, GRENADE_COOLDOWN.d());
            Vector aim = q.getEyeLocation().getDirection().normalize();
            throwGrenade(q, d, aim);
            if (AbilityUtil.multishot(q)) for (Vector dv : AbilityUtil.multiDirs(aim)) throwGrenade(q, d, dv);   // 다중 발사 : 양옆으로 2개 더
        }, Math.max(1, Math.round(GRENADE_PIN_TICKS.i() * org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackIntervalMult(p))));   // 핀 선딜 = 공격속도 비례 (2026-12-01)
    }

    /** 안전핀이 손에서 튕겨 나감 */
    private void pullPin(Player p, Data d) {
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_TRIPWIRE_CLICK_OFF, 1.0f, 1.6f);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_CHAIN_BREAK, 0.7f, 1.8f);
        if (pinModel.isEmpty()) return;
        Weapon gw = weaponAt(1);
        Location start = heldLocation(p, gw, d, true).add(0, 0.25, 0);
        CubeModel.Instance pin = pinModel.spawn(start, CubeModel.look(p.getLocation().getYaw(), 0), 1.0f, new Vector3f(0, -2.4f, 0), 1.5f);
        trackModel(pin);
        Vector v = AbilityUtil.horizontalRight(p).multiply(0.12).add(new Vector(0, 0.18, 0));
        BukkitRunnable r = new BukkitRunnable() {
            int t;
            final Location pos = start.clone();

            @Override
            public void run() {
                t++;
                pos.add(v);
                v.setY(v.getY() - 0.04);
                pin.moveTo(pos);
                pin.pose(new Quaternionf().rotateZ(t * 0.6f), 1.0f, 1);
                if (t >= 14) {
                    cancel();
                    untrackTask(this);
                    untrackModel(pin);
                }
            }
        };
        trackTask(r);
        r.runTaskTimer(plugin, 1L, 1L);
    }

    private void throwGrenade(Player p, Data d, Vector aim) {
        Location start = heldLocation(p, grenadeNoPin, d, true);
        final double af = AbilityUtil.arcSlow(p);   // 곡사 = 공격속도 (2026-12-01)
        Vector vel = aim.clone().multiply(GRENADE_SPEED.d()).add(new Vector(0, 0.2, 0)).multiply(1 / af);
        CubeModel.Instance inst = grenadeNoPin.model().spawn(start, new Quaternionf(), 1.0f, grenadeNoPin.pivotPx(), 2.0f);
        trackModel(inst);
        p.getWorld().playSound(start, Sound.ENTITY_SNOWBALL_THROW, 1.0f, 0.6f);
        UUID owner = p.getUniqueId();
        BukkitRunnable r = new BukkitRunnable() {
            int t;
            Location pos = start.clone();
            final Vector v = vel.clone();
            final WaterShot water = new WaterShot(GRENADE_FUSE_TICKS.i() * (vel.length() + GRENADE_GRAVITY * af * GRENADE_FUSE_TICKS.i() / 2));

            @Override
            public void run() {
                t++;
                World w = pos.getWorld();
                double len = v.length();
                if (len > 1e-4) {
                    Vector dir = v.clone().multiply(1 / len);
                    Vector move = v.clone().multiply(water.speed());
                    RayTraceResult hit = w.rayTraceBlocks(pos, dir, move.length(), FluidCollisionMode.NEVER, true);
                    Vector next = hit != null ? hit.getHitPosition() : pos.toVector().add(move);
                    if (!water.advance(w, pos.toVector(), next)) {
                        cancel();
                        untrackTask(this);
                        untrackModel(inst);
                        if (water.speed() >= WaterShot.MIN_SPEED) explodeGrenade(owner, next.toLocation(w), water.damage());
                        return;
                    }
                    if (hit != null && hit.getHitBlockFace() != null) {
                        pos = hit.getHitPosition().toLocation(w).add(hit.getHitBlockFace().getDirection().multiply(0.12));
                        Vector n = hit.getHitBlockFace().getDirection();
                        double into = v.dot(n);
                        v.subtract(n.clone().multiply(into * 1.35));     // 반사 (튕김 35%)
                        v.multiply(0.6);
                        if (v.lengthSquared() > 0.01) w.playSound(pos, Sound.BLOCK_METAL_HIT, 0.6f, 1.6f);
                    } else {
                        pos.add(move);
                    }
                }
                v.setY(v.getY() - GRENADE_GRAVITY * af);
                v.multiply(0.98);
                inst.moveTo(pos);
                inst.pose(new Quaternionf().rotateY(t * 0.4f).rotateX(t * 0.25f), 1.0f, 1);
                if (t % 4 == 0) w.spawnParticle(Particle.SMOKE, pos, 1, 0, 0, 0, 0);
                if (t >= GRENADE_FUSE_TICKS.i()) {
                    cancel();
                    untrackTask(this);
                    untrackModel(inst);
                    explodeGrenade(owner, pos, water.damage());
                }
            }
        };
        trackTask(r);
        r.runTaskTimer(plugin, 1L, 1L);
    }

    private void explodeGrenade(UUID owner, Location pos, double damageMult) {
        Player o = plugin.getServer().getPlayer(owner);
        boom(pos, GRENADE_RADIUS.d());
        if (o != null) {
            double dmg = atk(o) * GRENADE_DAMAGE.d() * damageMult;
            damageArea(o, pos, GRENADE_RADIUS.d(), (e, dist) -> dmg);
        }
    }

    // =========================================================================
    // 3번 바주카
    // =========================================================================

    private void bazooka(Player p, Data d) {
        AbilityManager m = plugin.getAbilityManager();
        if (!m.isReady(p, Cool.AB)) {
            m.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        markAction(d);
        m.setCooldown(p, Cool.AB, BAZOOKA_COOLDOWN.d());
        Vector look = p.getEyeLocation().getDirection().normalize();
        Shot s = new Shot();
        s.owner = p;
        s.model = ammoModel;
        s.pos = muzzle(p, weaponAt(2), 0.8);
        double baf = AbilityUtil.arcSlow(p);   // 곡사 = 공격속도 (2026-12-01)
        s.vel = look.clone().multiply(BAZOOKA_SPEED.d() / baf);
        s.gravity = BAZOOKA_GRAVITY * baf;
        s.maxDist = BAZOOKA_RANGE.d();
        s.hitRadius = 0.5;
        s.trail = at -> {
            at.getWorld().spawnParticle(Particle.LARGE_SMOKE, at, 2, 0.1, 0.1, 0.1, 0.01);
            at.getWorld().spawnParticle(Particle.FLAME, at, 2, 0.05, 0.05, 0.05, 0.01);
        };
        UUID owner = p.getUniqueId();
        s.onEnd = at -> {
            boom(at, BAZOOKA_RADIUS.d());
            Player o = plugin.getServer().getPlayer(owner);
            if (o == null) return;
            double atk = atk(o) * BAZOOKA_DAMAGE.d();
            damageArea(o, at, BAZOOKA_RADIUS.d(), (e, dist) -> {
                AttributeInstance max = e.getAttribute(Attribute.MAX_HEALTH);
                return (atk + (max != null ? max.getValue() : 20) * BAZOOKA_MAXHP.d()) * s.damageMult();
            });
        };
        launch(s);
        // 반동 : 바라보는 반대쪽으로 크게 (살짝 띄워서 땅 마찰 없이)
        Vector back = look.clone().setY(0);
        if (back.lengthSquared() < 1e-4) back = AbilityUtil.horizontalForward(p);
        back.normalize().multiply(-RECOIL_SPEED.d());
        p.setVelocity(back.setY(RECOIL_LIFT));
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.6f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.5f, 0.6f);
        p.getWorld().spawnParticle(Particle.CLOUD, s.pos, 15, 0.3, 0.3, 0.3, 0.05);
    }

    // =========================================================================
    // 4번 오버드라이브 프로토콜
    // =========================================================================

    private void startV4(Player p, Data d) {
        Extra x = extra(p);
        AbilityManager m = plugin.getAbilityManager();
        if (x.v4Ticks >= 0) return;
        if (!m.isReady(p, Cool.PS)) {
            m.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        markAction(d);
        x.v4Ticks = 0;
        x.windup = -1;
        x.nextV4Shot = 0;
        x.prevAllowFlight = p.getAllowFlight();
        PlayerSpeed.set(p, "gunner_v4", 1 - V4_SLOW.d(), 1 - V4_SLOW.d(), false);   // 걷기·비행 -20% (시야 변화 X)
        p.getPersistentDataContainer().set(v4Key, PersistentDataType.BYTE, (byte) 1);   // 비행 정리용
        p.setAllowFlight(true);
        p.setFlying(true);
        p.setSprinting(false);
        hover(p);
        setWeaponItem(p, v4Arm);                           // 팔을 앞으로 드는 자세
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1.0f, 1.4f);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1.0f, 0.8f);
    }

    private void endV4(Player p, Extra x, boolean cooldown) {
        if (x.v4Ticks < 0) return;
        x.v4Ticks = -1;
        x.windup = -1;
        PlayerSpeed.clear(p, "gunner_v4");
        p.getPersistentDataContainer().remove(v4Key);
        GameMode gm = p.getGameMode();
        if (gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE) {
            p.setFlying(false);
            p.setAllowFlight(x.prevAllowFlight);
        }
        p.setFallDistance(0);
        x.fallSafeUntil = System.currentTimeMillis() + FALL_SAFE_MS;
        if (inStance(p)) setWeaponItem(p, v4Idle);
        if (cooldown) plugin.getAbilityManager().setCooldown(p, Cool.PS, V4_COOLDOWN.d());
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1.0f, 1.2f);
    }

    /** 오버드라이브 중 좌클릭 = 구체 (어느 칸이든) */
    @Override
    protected boolean leftClickOverride(Player p, Data d) {
        Extra x = extras.get(p.getUniqueId());
        if (x == null || x.v4Ticks < 0) return false;
        long now = System.currentTimeMillis();
        if (x.windup >= 0 || now < x.nextV4Shot) return true;
        markAction(d);
        x.windup = 0;
        x.nextV4Shot = now + V4_SHOT_GAP_MS.l();
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1.0f, 1.8f);
        return true;
    }

    @Override
    protected boolean busy(Player p, Data d) {
        Extra x = extras.get(p.getUniqueId());
        return x != null && (x.v4Ticks >= 0 || x.grenadePending);
    }

    @Override
    protected Weapon forcedWeapon(Player p, Data d) {
        Extra x = extras.get(p.getUniqueId());
        if (x == null) return null;
        if (x.v4Ticks >= 0) return v4Arm;
        if (x.grenadePending) return grenadeNoPin;
        return null;
    }

    @Override
    protected void tickStance(Player p, Data d) {
        Extra x = extras.get(p.getUniqueId());
        if (x == null || x.v4Ticks < 0) return;
        int t = x.v4Ticks++;
        if (t >= V4_TICKS.i() && x.windup < 0) {
            endV4(p, x, true);
            return;
        }
        if (!p.isFlying()) {
            p.setAllowFlight(true);
            p.setFlying(true);
        }
        p.setSprinting(false);
        hover(p);
        if (x.windup >= 0) {
            int phase = x.windup++;
            // 선딜 : 총구로 빛이 모임
            Location mz = muzzle(p, v4Arm, 0.9);
            double k = 1 - phase / (double) V4_WINDUP.i();
            for (int i = 0; i < 4; i++) {
                Vector off = Vector.getRandom().subtract(new Vector(0.5, 0.5, 0.5)).normalize().multiply(1.2 * k + 0.1);
                p.getWorld().spawnParticle(Particle.DUST, mz.clone().add(off), 1, 0, 0, 0, 0,
                        new Particle.DustOptions(Color.fromRGB(255, 200, 60), 1.0f));
            }
            if (phase >= V4_WINDUP.i()) {
                x.windup = -1;
                fireV4(p);
            }
        }
    }

    private void fireV4(Player p) {
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection().normalize();
        // 조준점 (화면 가운데가 가리키는 곳) 을 향해 총구에서
        RayTraceResult aim = p.getWorld().rayTrace(eye, look, V4_RANGE.d(), FluidCollisionMode.NEVER, true, 0.2, e -> AbilityUtil.canHit(p, e));
        Vector target = aim != null ? aim.getHitPosition() : eye.toVector().add(look.clone().multiply(V4_RANGE.d()));
        Location mz = muzzle(p, v4Arm, 0.9);
        Vector dir = target.clone().subtract(mz.toVector());
        if (dir.lengthSquared() < 1e-4) dir = look.clone();
        dir.normalize();
        Shot s = new Shot();
        s.owner = p;
        s.model = trailModel;                       // 날아가는 빛 궤적 (FLIGHT TRAIL 모델)
        s.scale = 1.2f;
        s.pivotPx = new Vector3f(-30f, 0, 0);       // 궤적 머리 (모델 +X 끝) 가 구체 자리에 오게
        s.pos = mz;
        s.vel = dir.multiply(V4_SPEED.d());
        s.gravity = 0;
        s.maxDist = V4_RANGE.d();
        s.hitRadius = 0.5;
        Particle.DustOptions core = new Particle.DustOptions(Color.fromRGB(255, 240, 150), 1.6f);
        s.trail = at -> {
            // 동그란 빛 구체
            for (int i = 0; i < 10; i++) {
                Vector off = Vector.getRandom().subtract(new Vector(0.5, 0.5, 0.5)).normalize().multiply(0.35);
                at.getWorld().spawnParticle(Particle.DUST, at.clone().add(off), 1, 0, 0, 0, 0, core);
            }
            at.getWorld().spawnParticle(Particle.END_ROD, at, 2, 0.1, 0.1, 0.1, 0.01);
        };
        UUID owner = p.getUniqueId();
        s.onEnd = at -> solarImpact(owner, at, s.damageMult());
        launch(s);
        p.getWorld().playSound(mz, Sound.ENTITY_BLAZE_SHOOT, 1.2f, 0.7f);
        p.getWorld().playSound(mz, Sound.BLOCK_BEACON_POWER_SELECT, 1.0f, 0.6f);
    }

    /** 맞은 곳 : 바닥에 황금 눈 문양이 지형을 따라 그려짐 (폭발 모델 X) + 피해 (가운데 300% → 끝 80%) */
    private void solarImpact(UUID ownerId, Location at, double damageMult) {
        Player owner = plugin.getServer().getPlayer(ownerId);
        World w = at.getWorld();
        double groundY = groundY(w, at.getX(), at.getY() + 1.5, at.getZ(), 12);
        if (Double.isNaN(groundY)) groundY = at.getY();
        // 문양 방향 : 가로축 = 나를 보는 방향에 수직, 세로축 = 나에게서 멀어지는 쪽
        Vector away = owner != null && owner.getWorld() == w ? at.toVector().subtract(owner.getLocation().toVector()).setY(0) : new Vector(0, 0, 1);
        if (away.lengthSquared() < 1e-4) away = new Vector(0, 0, 1);
        away.normalize();
        Vector side = new Vector(away.getZ(), 0, -away.getX());
        float s = EYE_SCALE / 16f;
        List<double[]> pts = new ArrayList<>();           // x, y, z, 가운데에서 거리
        for (float[] e : eyePoints) {
            double px = at.getX() + side.getX() * e[0] * s + away.getX() * e[1] * s;
            double pz = at.getZ() + side.getZ() * e[0] * s + away.getZ() * e[1] * s;
            double gy = groundY(w, px, groundY + 2.5, pz, 6);
            if (Double.isNaN(gy)) gy = groundY;
            pts.add(new double[]{px, gy + 0.08, pz, Math.hypot(e[0], e[1]) * s});
        }
        double maxR = 0;
        for (double[] q : pts) maxR = Math.max(maxR, q[3]);
        final double reach = Math.max(0.1, maxR);
        Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(255, 200, 40), 1.0f);
        Particle.DustOptions pale = new Particle.DustOptions(Color.fromRGB(255, 240, 160), 0.8f);
        BukkitRunnable r = new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                t++;
                // 처음 EYE_DRAW_TICKS 동안 가운데부터 그려지고, 그 뒤엔 2틱마다 다시 그림 (마지막 10틱은 드문드문)
                boolean drawing = t <= EYE_DRAW_TICKS;
                if (drawing || t % 2 == 0) {
                    double lim = drawing ? reach * t / EYE_DRAW_TICKS : Double.MAX_VALUE;
                    boolean fading = t > EYE_TICKS - 10;
                    int i = 0;
                    for (double[] q : pts) {
                        i++;
                        if (q[3] > lim) continue;
                        if (fading && (i + t) % 3 != 0) continue;
                        w.spawnParticle(Particle.DUST, q[0], q[1], q[2], 1, 0, 0, 0, 0, (i % 4 == 0) ? pale : gold);
                    }
                }
                if (t >= EYE_TICKS) {
                    cancel();
                    untrackTask(this);
                }
            }
        };
        trackTask(r);
        r.runTaskTimer(plugin, 0L, 1L);

        Location c = new Location(w, at.getX(), groundY + 0.3, at.getZ());
        w.spawnParticle(Particle.END_ROD, c, 50, 2.5, 0.3, 2.5, 0.08);
        w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 2.0f, 1.4f);
        w.playSound(c, Sound.BLOCK_BEACON_DEACTIVATE, 2.0f, 1.8f);
        w.playSound(c, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 2.0f, 0.6f);
        if (owner == null) return;
        double atk = atk(owner);
        try (var look = DamageLook.special(owner)) {
            damageArea(owner, at, V4_RADIUS.d(), (e, dist) -> {
                double k = Math.min(1, dist / V4_RADIUS.d());
                return atk * (V4_DAMAGE_CENTER.d() + (V4_DAMAGE_EDGE.d() - V4_DAMAGE_CENTER.d()) * k) * damageMult;
            });
        }
    }

    /** 비행 중 발밑 바닥과 0.4블록보다 가까우면 위로 띄움 (땅에 붙으면 화면이 이상해짐) */
    private static void hover(Player p) {
        Location feet = p.getLocation();
        double g = groundY(p.getWorld(), feet.getX(), feet.getY() + 0.05, feet.getZ(), 2);
        if (Double.isNaN(g)) return;
        double gap = feet.getY() - g;
        if (gap >= V4_HOVER) return;
        Vector v = p.getVelocity();
        v.setY(Math.max(v.getY(), Math.min(0.3, (V4_HOVER - gap) * 0.6 + 0.05)));
        p.setVelocity(v);
    }

    /** (x, z) 에서 fromY 부터 아래로 depth 칸 안의 첫 바닥 윗면 높이. 없으면 NaN */
    private static double groundY(World w, double x, double fromY, double z, int depth) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int top = (int) Math.floor(fromY);
        for (int y = top; y >= top - depth && y >= w.getMinHeight(); y--) {
            Block b = w.getBlockAt(bx, y, bz);
            if (b.isPassable()) continue;
            double h = b.getBoundingBox().getHeight() > 0 ? b.getBoundingBox().getMaxY() : y + 1;
            return h;
        }
        return Double.NaN;
    }

    @EventHandler(ignoreCancelled = true)
    public void onSprint(PlayerToggleSprintEvent event) {
        Extra x = extras.get(event.getPlayer().getUniqueId());
        if (event.isSprinting() && x != null && x.v4Ticks >= 0) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
        Extra x = extras.get(p.getUniqueId());
        if (x != null && (x.v4Ticks >= 0 || System.currentTimeMillis() < x.fallSafeUntil)) event.setCancelled(true);
    }

    /** 오버드라이브 중에 나갔다 들어오면 비행 정리 (속도는 PlayerSpeed 가 정리) */
    @EventHandler
    public void onJoinV4(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        if (!p.getPersistentDataContainer().has(v4Key, PersistentDataType.BYTE)) return;
        p.getPersistentDataContainer().remove(v4Key);
        GameMode gm = p.getGameMode();
        if (gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE) {
            p.setFlying(false);
            p.setAllowFlight(false);
        }
    }

    @Override
    protected void onStanceEnd(Player p, Data d) {
        Extra x = extras.get(p.getUniqueId());
        if (x == null) return;
        x.grenadePending = false;
        endV4(p, x, true);
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    protected Component slotBar(Player p, Data d, int slot) {
        AbilityManager m = plugin.getAbilityManager();
        Extra x = extras.get(p.getUniqueId());
        if (x != null && x.v4Ticks >= 0) {
            String state = x.windup >= 0 ? "충전 중" : (System.currentTimeMillis() < x.nextV4Shot ? "대기" : "좌클릭 발사");
            return Component.text("오버드라이브 " + Cool.format(Math.max(0, V4_TICKS.i() - x.v4Ticks) / 20.0) + "s · " + state, NamedTextColor.RED);
        }
        return switch (slot) {
            case 1 -> cdText("수류탄", m.get(p, Cool.AC));
            case 2 -> cdText("바주카", m.get(p, Cool.AB));
            case 3 -> m.get(p, Cool.PS) > 0
                    ? Component.text("오버드라이브 프로토콜 " + Cool.format(m.get(p, Cool.PS)) + "s", NamedTextColor.GRAY)
                    : Component.text("오버드라이브 프로토콜 시전 : 좌클릭", NamedTextColor.RED);
            default -> null;
        };
    }

    private static Component cdText(String name, double cd) {
        return cd > 0 ? Component.text(name + " " + Cool.format(cd) + "s", NamedTextColor.GRAY)
                : Component.text(name + " 준비", NamedTextColor.WHITE);
    }

    @Override
    protected Component idleBar(Player p) {
        AbilityManager m = plugin.getAbilityManager();
        double ac = m.get(p, Cool.AC), ab = m.get(p, Cool.AB), ps = m.get(p, Cool.PS);
        if (ac <= 0 && ab <= 0 && ps <= 0) return null;
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        Component bar = Component.empty();
        boolean first = true;
        if (ac > 0) {
            bar = bar.append(Component.text("수류탄 " + Cool.format(ac) + "s", NamedTextColor.GRAY));
            first = false;
        }
        if (ab > 0) {
            if (!first) bar = bar.append(sep);
            bar = bar.append(Component.text("바주카 " + Cool.format(ab) + "s", NamedTextColor.GRAY));
            first = false;
        }
        if (ps > 0) {
            if (!first) bar = bar.append(sep);
            bar = bar.append(Component.text("오버드라이브 " + Cool.format(ps) + "s", NamedTextColor.GRAY));
        }
        return bar;
    }

    @Override
    public void clear(UUID uuid) {
        super.clear(uuid);
        Extra x = extras.remove(uuid);
        Player p = plugin.getServer().getPlayer(uuid);
        if (x != null && p != null) endV4(p, x, false);
    }

    @Override
    public void onQuit(UUID uuid) {
        super.onQuit(uuid);
        Extra x = extras.get(uuid);
        Player p = plugin.getServer().getPlayer(uuid);
        if (x != null && p != null) endV4(p, x, true);
    }
}
