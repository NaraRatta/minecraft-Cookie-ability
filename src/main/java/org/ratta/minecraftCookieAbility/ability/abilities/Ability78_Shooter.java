package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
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
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/**
 * 78번 - 사격수 (이름은 임의로 정함)
 *   사용자 모델 : Vanilla_26_3_BlockDisplay_Models 데이터팩 (권총 · 금색 소총 · 저격총) 을 절반으로 줄인 것 (tools/display_reduce.py)
 *   [앉기 + F] 무장 (CombatStance 공통, 피해는 무장 직전 들고 있던 무기 공격력 기준) / 무장 중 F = 끝 (9번 칸 취소도 됨)
 *   Q = 들고 있는 총 재장전. 재장전 · 자동 재장전 시간은 기술가속 적용 (공통 규칙)
 *   반동 없음. 총을 쏘면 다른 총들의 재장전은 중단됨
 *
 *   1 권총 : 12발 + 마법 3당 1발, 발당 공격력 35%, 0.45초. 초속 60m 투사체 — 25m 넘으면 1m 당 1% 감소, 0% 가 되는 125m 가 최대 사거리.
 *        재장전 5초. 25초 동안 재장전 안 하면 (마지막 사격부터) 자동으로 꽉 참 (UI X). 쏜 뒤 모델만 18도 튐
 *   2 아웃로 : 2발 고정, 115%, 0.3초, 히트스캔 최대 80m. 재장전 16초, 자동 40초
 *   3 벤달 : 45발 + 마법 2당 1발, 발당 20%, 0.15초 연사. 좌클릭 = 연사 시작, 우클릭 또는 좌클릭 한 번 더 = 멈춤 (우클릭으로 시작은 X).
 *        재장전 14초, 자동 60초. 초속 180m 투사체 (사거리 100m — 임의로 정한 값). 달리면 연사 중단.
 *   4 팬텀 : 60발 + 마법 3당 1발, 발당 15%, 0.1초. 벤달처럼 좌클릭 연사 토글. 재장전 12초 · 자동 60초 · 초속 180m · 100m (임의로 정한 값)
 *        모델 = 벤달 모델 색 바꿈 + 분홍 꽃잎 (tools/phantom_gen.py)
 *   이동 중 (한 틱 0.03블록 넘게 움직임) 쏘면 탄퍼짐 최대 20% (약 11도) — 네 총 공통. 웅크리고 땅에서 움직이면 안 퍼짐
 *   5 무시 : 좌클릭. 최대 체력 10% 회복, 1초 동안 아무에게도 안 보이고 (hideEntity) 나도 주변 생물이 안 보임,
 *        이동 속도 300% (PlayerSpeed), 1.5칸 턱 오름, 사격 · 공격 X (맞을 수는 있음). 쿨타임 45초 (쓸 때부터, cool_ab)
 *        쿨타임 중 플레이어 처치 = 바로 초기화, 그 밖의 엔티티 처치 = 10초 감소
 */
public class Ability78_Shooter extends CombatStance {

    // ===== 권총 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MOVE_SPREAD = Patch.of(78, "common", "move_spread", 0.20, "최대 탄퍼짐 = 거리의 20% (약 11도) — 임의로 정한 값");
    private static final Patch.Val MOVE_EPS = Patch.of(78, "common", "move_eps", 0.03, "한 틱에 이만큼 넘게 움직이면 '이동 중' (블록)");
    private static final Patch.Val PISTOL_BASE = Patch.ofInt(78, "1 pistol", "pistol_base", 12, "PISTOL_BASE");
    private static final Patch.Val PISTOL_PER_AP = Patch.ofInt(78, "1 pistol", "pistol_per_ap", 3, "PISTOL_PER_AP");
    private static final Patch.Val PISTOL_DMG = Patch.of(78, "1 pistol", "pistol_dmg", 0.35, "블록/틱 = 초속 60m");
    private static final Patch.Val PISTOL_SPEED = Patch.of(78, "1 pistol", "pistol_speed", 3.0, "블록/틱 = 초속 60m");
    private static final Patch.Val PISTOL_FALL_START = Patch.of(78, "1 pistol", "pistol_fall_start", 25, "PISTOL_FALL_START");
    private static final Patch.Val PISTOL_FALL_PER_M = Patch.of(78, "1 pistol", "pistol_fall_per_m", 0.01, "PISTOL_FALL_PER_M");
    private static final Patch.Val PISTOL_GAP_MS = Patch.ofInt(78, "1 pistol", "pistol_gap_ms", 450, "PISTOL_GAP_MS");
    private static final Patch.Val PISTOL_RELOAD_MS = Patch.ofInt(78, "1 pistol", "pistol_reload_ms", 5000, "PISTOL_RELOAD_MS");
    private static final Patch.Val PISTOL_AUTO_MS = Patch.ofInt(78, "1 pistol", "pistol_auto_ms", 25000, "PISTOL_AUTO_MS");
    private static final Patch.Val OUTLAW_AMMO = Patch.ofInt(78, "2 outlaw", "outlaw_ammo", 2, "OUTLAW_AMMO");
    private static final Patch.Val OUTLAW_DMG = Patch.of(78, "2 outlaw", "outlaw_dmg", 1.15, "OUTLAW_DMG");
    private static final Patch.Val OUTLAW_RANGE = Patch.of(78, "2 outlaw", "outlaw_range", 80, "OUTLAW_RANGE");
    private static final Patch.Val OUTLAW_GAP_MS = Patch.ofInt(78, "2 outlaw", "outlaw_gap_ms", 300, "OUTLAW_GAP_MS");
    private static final Patch.Val OUTLAW_RELOAD_MS = Patch.ofInt(78, "2 outlaw", "outlaw_reload_ms", 16000, "OUTLAW_RELOAD_MS");
    private static final Patch.Val OUTLAW_AUTO_MS = Patch.ofInt(78, "2 outlaw", "outlaw_auto_ms", 40000, "OUTLAW_AUTO_MS");
    private static final Patch.Val VANDAL_BASE = Patch.ofInt(78, "3 vandal", "vandal_base", 45, "VANDAL_BASE");
    private static final Patch.Val VANDAL_PER_AP = Patch.ofInt(78, "3 vandal", "vandal_per_ap", 2, "VANDAL_PER_AP");
    private static final Patch.Val VANDAL_DMG = Patch.of(78, "3 vandal", "vandal_dmg", 0.20, "— 사거리는 임의로 정한 값");
    private static final Patch.Val VANDAL_RANGE = Patch.of(78, "3 vandal", "vandal_range", 100, "— 사거리는 임의로 정한 값");
    private static final Patch.Val VANDAL_SPEED = Patch.of(78, "3 vandal", "vandal_speed", 9.0, "블록/틱 = 초속 180m");
    private static final Patch.Val VANDAL_GAP_MS = Patch.ofInt(78, "3 vandal", "vandal_gap_ms", 150, "VANDAL_GAP_MS");
    private static final Patch.Val VANDAL_RELOAD_MS = Patch.ofInt(78, "3 vandal", "vandal_reload_ms", 14000, "VANDAL_RELOAD_MS");
    private static final Patch.Val VANDAL_AUTO_MS = Patch.ofInt(78, "3 vandal", "vandal_auto_ms", 60000, "VANDAL_AUTO_MS");
    private static final Patch.Val PHANTOM_BASE = Patch.ofInt(78, "4 phantom", "phantom_base", 60, "PHANTOM_BASE");
    private static final Patch.Val PHANTOM_PER_AP = Patch.ofInt(78, "4 phantom", "phantom_per_ap", 3, "PHANTOM_PER_AP");
    private static final Patch.Val PHANTOM_DMG = Patch.of(78, "4 phantom", "phantom_dmg", 0.15, "PHANTOM_DMG");
    private static final Patch.Val PHANTOM_RANGE = Patch.of(78, "4 phantom", "phantom_range", 100, "PHANTOM_RANGE");
    private static final Patch.Val PHANTOM_SPEED = Patch.of(78, "4 phantom", "phantom_speed", 9.0, "블록/틱 = 초속 180m");
    private static final Patch.Val PHANTOM_GAP_MS = Patch.ofInt(78, "4 phantom", "phantom_gap_ms", 100, "PHANTOM_GAP_MS");
    private static final Patch.Val PHANTOM_RELOAD_MS = Patch.ofInt(78, "4 phantom", "phantom_reload_ms", 12000, "PHANTOM_RELOAD_MS");
    private static final Patch.Val PHANTOM_AUTO_MS = Patch.ofInt(78, "4 phantom", "phantom_auto_ms", 60000, "PHANTOM_AUTO_MS");
    private static final Patch.Val IGNORE_COOLDOWN = Patch.of(78, "5 ignore", "ignore_cooldown", 45, "IGNORE_COOLDOWN");
    private static final Patch.Val IGNORE_MS = Patch.ofInt(78, "5 ignore", "ignore_ms", 1000, "IGNORE_MS");
    private static final Patch.Val IGNORE_HEAL = Patch.of(78, "5 ignore", "ignore_heal", 0.10, "최대 체력의 10%");
    private static final Patch.Val IGNORE_SPEED = Patch.of(78, "5 ignore", "ignore_speed", 3.0, "이동 속도 300%");
    private static final Patch.Val IGNORE_STEP = Patch.of(78, "5 ignore", "ignore_step", 1.5, "오를 수 있는 턱 높이");
    private static final Patch.Val IGNORE_KILL_CUT = Patch.of(78, "5 ignore", "ignore_kill_cut", 10, "엔티티 (플레이어 X) 처치 → 쿨타임 10초 감소");
    private static final Patch.Val IGNORE_HIDE_RANGE = Patch.of(78, "5 ignore", "ignore_hide_range", 96, "이 거리 안의 생물을 나에게서 숨김 — 임의로 정한 값");
    // ===== 여기까지 =====
    /** 125m (피해 0%) — /rk-patch 값으로 매번 계산 */
    private static double pistolRange() {
        return PISTOL_FALL_START.d() + 1 / PISTOL_FALL_PER_M.d();
    }

    // ===== 아웃로 =====

    // ===== 벤달 =====

    // ===== 팬텀 (연사 · 투사체) — 공격력 · 탄약 외에는 임의로 정한 값 =====

    // ===== 이동 중 탄퍼짐 =====

    // ===== 무시 =====
    private static final String SPEED_SOURCE = "shooter_ignore";

    // ===== 모델 · 연출 =====
    private static final float PISTOL_SCALE = 0.7f, VANDAL_SCALE = 0.6f, OUTLAW_SCALE = 0.55f, PHANTOM_SCALE = 0.6f;   // 아우릭 총과 비슷한 길이로 — 임의로 정한 값

    private static final class Gun {
        int ammo = -1;
        long reloadUntil;       // 0 = 재장전 중 아님
        long lastShot;          // 자동 재장전 기준
        long nextFire;
        final AbilityUtil.Infinity infinity = new AbilityUtil.Infinity();   // 무한 인챈트
    }

    private static final class Extra {
        final Gun[] guns = {new Gun(), new Gun(), new Gun(), new Gun()};
        int autoSlot = -1;          // 연사 중인 총 (2 벤달 · 3 팬텀), -1 = 없음
        Location movePos;
        boolean moving;
        // 무시
        boolean ignoring;
        long ignoreEnd;
        final List<UUID> hiddenFromMe = new ArrayList<>();
    }

    private final Map<UUID, Extra> extras = new HashMap<>();
    private final List<Weapon> weapons;
    private final NamespacedKey scaleKey, stepKey;  // scaleKey = 예전 구르기 (접속 때 정리만)

    public Ability78_Shooter(MinecraftCookieAbility plugin) {
        super(plugin, "shooter");
        scaleKey = new NamespacedKey(plugin, "shooter_roll_scale");
        stepKey = new NamespacedKey(plugin, "shooter_roll_step");
        CubeModel pistol = CubeModel.load(plugin, "models/shooter_pistol.txt");
        CubeModel outlaw = CubeModel.load(plugin, "models/shooter_outlaw.txt");
        CubeModel vandal = CubeModel.load(plugin, "models/shooter_vandal.txt");
        CubeModel phantom = CubeModel.load(plugin, "models/shooter_phantom.txt");     // 벤달 모델 색 바꿈 + 꽃잎 (tools/phantom_gen.py)
        PlayerSpeed.init(plugin);
        // 손잡이를 원점으로 (px, 모델 가운데 z = 0). 권총 총구 +X, 소총 · 저격총 총구 -X — 손잡이 위치는 옆 모습 그림에서 고름
        weapons = List.of(
                new Weapon(0, "권총", NamedTextColor.WHITE, Material.CROSSBOW, true, pistol, new Vector3f(6.5f, -10f, 0f), PISTOL_SCALE,
                        CubeModel.X_TO_Z, 0.35, 0.24, 0.3, false, 0, 0),
                new Weapon(1, "아웃로", NamedTextColor.GRAY, Material.CROSSBOW, true, outlaw, new Vector3f(-17.5f, -9.5f, 0f), OUTLAW_SCALE,
                        CubeModel.NEG_X_TO_Z, 0.3, 0.22, 0.3, false, 0, 0),
                new Weapon(2, "벤달", NamedTextColor.GOLD, Material.CROSSBOW, true, vandal, new Vector3f(-10.5f, -12f, 0f), VANDAL_SCALE,
                        CubeModel.NEG_X_TO_Z, 0.3, 0.22, 0.3, false, 0, 0),
                new Weapon(3, "팬텀", NamedTextColor.LIGHT_PURPLE, Material.CROSSBOW, true, phantom, new Vector3f(-10.5f, -12f, 0f), PHANTOM_SCALE,
                        CubeModel.NEG_X_TO_Z, 0.3, 0.22, 0.3, false, 0, 0),
                new Weapon(4, "무시", NamedTextColor.DARK_PURPLE, Material.ENDER_EYE, false, null, new Vector3f(), 1f,
                        new Quaternionf(), 0.4, 0.3, 0.4, true, 0, 0));
    }

    @Override
    public int id() {
        return 78;
    }

    @Override
    public String name() {
        return "사격수";
    }

    @Override
    protected List<Weapon> weapons() {
        return weapons;
    }

    @Override
    protected int maxAmmo(Player p) {
        return 0;                                   // 공통 탄약은 안 씀 (총마다 따로)
    }

    @Override
    protected boolean zoomable(int slot) {
        return false;
    }

    // =========================================================================
    // 탄약
    // =========================================================================

    private static double haste(Player p) {
        return Math.max(0, Math.min(90, StatBridge.getSkillHaste(p))) / 100.0;
    }

    private static int maxOf(Player p, int slot) {
        return switch (slot) {
            case 0 -> PISTOL_BASE.i() + (int) Math.floor(StatBridge.getMagic(p) / PISTOL_PER_AP.i());
            case 1 -> OUTLAW_AMMO.i();
            case 2 -> VANDAL_BASE.i() + (int) Math.floor(StatBridge.getMagic(p) / VANDAL_PER_AP.i());
            default -> PHANTOM_BASE.i() + (int) Math.floor(StatBridge.getMagic(p) / PHANTOM_PER_AP.i());
        };
    }

    private static long reloadMsOf(Player p, int slot) {
        long base = switch (slot) {
            case 0 -> PISTOL_RELOAD_MS.l();
            case 1 -> OUTLAW_RELOAD_MS.l();
            case 2 -> VANDAL_RELOAD_MS.l();
            default -> PHANTOM_RELOAD_MS.l();
        };
        return (long) (base * (1 - haste(p)) * AbilityUtil.quickCharge(p));   // 빠른 장전
    }

    private static long autoMsOf(Player p, int slot) {
        long base = switch (slot) {
            case 0 -> PISTOL_AUTO_MS.l();
            case 1 -> OUTLAW_AUTO_MS.l();
            case 2 -> VANDAL_AUTO_MS.l();
            default -> PHANTOM_AUTO_MS.l();
        };
        return (long) (base * (1 - haste(p)) * AbilityUtil.quickCharge(p));   // 빠른 장전
    }

    private Extra extra(Player p) {
        Extra x = extras.computeIfAbsent(p.getUniqueId(), k -> new Extra());
        refill(p, x);
        return x;
    }

    /** 재장전 끝 · 자동 재장전 (UI X) · 마법이 바뀌어 최대치가 줄면 맞춤 */
    private void refill(Player p, Extra x) {
        long now = System.currentTimeMillis();
        for (int i = 0; i < x.guns.length; i++) {
            Gun g = x.guns[i];
            int max = maxOf(p, i);
            if (g.ammo < 0) {
                g.ammo = max;
                g.infinity.start(p);
            }
            if (g.reloadUntil != 0 && now >= g.reloadUntil) {
                g.reloadUntil = 0;
                g.ammo = max;
                g.infinity.start(p);
                p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 1.0f, 1.2f);
            }
            if (g.reloadUntil == 0 && g.ammo < max && now - g.lastShot >= autoMsOf(p, i)) g.ammo = max;
            g.ammo = Math.min(g.ammo, max);
        }
    }

    /** Q = 들고 있는 총 재장전 */
    @Override
    protected void startReload(Player p, Data d) {
        int slot = p.getInventory().getHeldItemSlot();
        if (slot > 3) return;
        Extra x = extra(p);
        if (x.ignoring) return;
        Gun g = x.guns[slot];
        if (g.reloadUntil != 0 || g.ammo >= maxOf(p, slot)) return;
        if (x.autoSlot == slot) x.autoSlot = -1;
        g.infinity.rearm(p);                                   // 무한 : 직접 재장전하면 다시 켜짐
        g.reloadUntil = System.currentTimeMillis() + reloadMsOf(p, slot);
        markAction(d);
        p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, 1.0f, 0.9f);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    /** 무장 중 F = 끝 */
    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!inStance(player)) return super.onSwapHand(player, manager);
        Data d = data.get(player.getUniqueId());
        if (d != null) exit(player, d);
        return true;
    }

    /** 무시 중엔 좌클릭 아무것도 안 함 (사격 · 공격 X) */
    @Override
    protected boolean leftClickOverride(Player p, Data d) {
        return extra(p).ignoring;
    }

    @Override
    protected void fire(Player p, Data d, int slot) {
        Extra x = extra(p);
        if (x.ignoring) return;
        long now = System.currentTimeMillis();
        switch (slot) {
            case 0 -> {
                if (now >= x.guns[0].nextFire && takeAmmo(p, x, 0, now)) firePistol(p, d, x, now);
            }
            case 1 -> {
                if (now >= x.guns[1].nextFire && takeAmmo(p, x, 1, now)) fireOutlaw(p, d, x, now);
            }
            case 2, 3 -> {
                if (x.autoSlot == slot) {
                    x.autoSlot = -1;                                // 좌클릭 한 번 더 = 멈춤
                } else if (canShoot(p, x, slot)) {
                    x.autoSlot = slot;
                    markAction(d);
                }
            }
            case 4 -> startIgnore(p, d, x);
            default -> { }
        }
    }

    /** 연사 중 우클릭 = 멈춤 (우클릭으로 시작은 X) */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        if (!inStance(player)) return super.onRightClick(player, manager);
        Extra x = extra(player);
        x.autoSlot = -1;
        return true;
    }

    /** 쏠 수 있는지 (탄 없음 · 재장전 중이면 안내) */
    private boolean canShoot(Player p, Extra x, int slot) {
        Gun g = x.guns[slot];
        AbilityManager m = plugin.getAbilityManager();
        if (g.reloadUntil != 0) return false;
        if (g.ammo == 0) g.ammo = g.infinity.refund(p, maxOf(p, slot));   // 무한 : 다 쓴 탄창으로 맞힌 만큼
        if (g.ammo <= 0) {
            m.flashError(p, "탄약 없음 - Q 재장전");
            return false;
        }
        return true;
    }

    private boolean takeAmmo(Player p, Extra x, int slot, long now) {
        if (!canShoot(p, x, slot)) return false;
        Gun g = x.guns[slot];
        g.ammo--;
        g.lastShot = now;
        for (int i = 0; i < x.guns.length; i++) {
            if (i != slot) x.guns[i].reloadUntil = 0;              // 다른 총을 쏘면 그 총 재장전 중단
        }
        g.nextFire = now + org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(p, switch (slot) {             // 공격속도 (2026-12-01)
            case 0 -> PISTOL_GAP_MS.l();
            case 1 -> OUTLAW_GAP_MS.l();
            case 2 -> VANDAL_GAP_MS.l();
            default -> PHANTOM_GAP_MS.l();
        });
        return true;
    }

    // =========================================================================
    // 사격
    // =========================================================================

    private static final double[] MUZZLE = {0.69, 1.58, 1.3, 1.3};      // 손잡이 → 총구 거리 (블록)

    private Predicate<Entity> targets(Player p) {
        return e -> AbilityUtil.canHit(p, e);
    }

    private void hurt(Player p, LivingEntity le, double dmg, AbilityUtil.Kind kind) {
        if (dmg <= 0) return;
        le.setNoDamageTicks(0);
        AbilityUtil.abilityDamage(le, dmg, p, kind);
    }

    /** 바라보는 방향 (이동 중이면 원뿔 안에서 무작위로 퍼짐) */
    private Vector aim(Player p) {
        Vector dir = p.getEyeLocation().getDirection().normalize();
        Extra x = extras.get(p.getUniqueId());
        // 웅크리고 땅에서 움직이면 안 퍼짐 (공중이면 퍼짐)
        if (x == null || !x.moving || (p.isSneaking() && p.isOnGround())) return dir;
        Vector a = Math.abs(dir.getY()) > 0.95 ? new Vector(1, 0, 0) : new Vector(0, 1, 0);
        Vector u = dir.getCrossProduct(a).normalize();
        Vector v = dir.getCrossProduct(u).normalize();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double rad = MOVE_SPREAD.d() * Math.sqrt(r.nextDouble()), th = r.nextDouble() * Math.PI * 2;
        return dir.add(u.multiply(rad * Math.cos(th))).add(v.multiply(rad * Math.sin(th))).normalize();
    }

    /** 권총 : 초속 60m 투사체 (눈에서 판정, 총구에서 궤적) */
    private void firePistol(Player p, Data d, Extra x, long now) {
        markAction(d);
        Location from = muzzle(p, weaponAt(0), MUZZLE[0]);
        World w = p.getWorld();
        w.spawnParticle(Particle.SMOKE, from, 3, 0.03, 0.03, 0.03, 0.02);
        w.playSound(from, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.0f, 1.8f);
        w.playSound(from, Sound.ITEM_CROSSBOW_SHOOT, 0.7f, 1.6f);
        projectile(p, from, PISTOL_SPEED.d(), pistolRange(), PISTOL_FALL_START.d(), PISTOL_FALL_PER_M.d(), PISTOL_DMG.d(),
                new Particle.DustOptions(Color.fromRGB(255, 235, 170), 0.6f));
    }

    /** 투사체 : 눈에서 판정, 총구에서 궤적. fallPerM = 0 이면 거리 감소 없음 */
    private void projectile(Player p, Location from, double speed, double range, double fallStart, double fallPerM,
                            double ratio, Particle.DustOptions dust) {
        AbilityUtil.useWear(p, null);                          // 쏠 때 내구도 ((181) 에서 빠졌던 것)
        Location eye = p.getEyeLocation();
        Vector dir = aim(p);
        World w = p.getWorld();
        double atk = atk(p);
        AbilityUtil.Pierce pc = new AbilityUtil.Pierce(p);   // 관통 인챈트
        Predicate<Entity> filter = targets(p).and(pc::fresh);
        BukkitRunnable r = new BukkitRunnable() {
            private final Location pos = eye.clone();
            private final WaterShot water = new WaterShot(range);
            private Vector vis = from.toVector();       // 궤적은 총구에서 시작해 점점 실제 탄 위치로
            private double traveled;

            @Override
            public void run() {
                double step = Math.min(speed * water.speed(), range - traveled);
                RayTraceResult hit = step > 1e-6 ? w.rayTrace(pos, dir, step, FluidCollisionMode.NEVER, true, 0.1, filter) : null;
                Vector end = hit != null ? hit.getHitPosition() : pos.toVector().add(dir.clone().multiply(step));
                if (!water.advance(w, pos.toVector(), end) && (water.range() < range || water.speed() < WaterShot.MIN_SPEED)) {
                    stop();
                    return;
                }
                double moved = end.distance(pos.toVector());
                traveled += moved;
                Vector visEnd = traveled < 6 ? vis.clone().add(end.clone().subtract(vis).multiply(0.6)) : end;
                Vector seg = visEnd.clone().subtract(vis);
                double len = seg.length();
                for (double t = 0; t < len; t += 0.5 * Math.max(1, speed / 3)) {
                    Vector pt = vis.clone().add(seg.clone().multiply(t / Math.max(len, 1e-6)));
                    w.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, dust);
                }
                vis = visEnd;
                pos.set(end.getX(), end.getY(), end.getZ());
                if (hit != null) {
                    if (hit.getHitEntity() instanceof LivingEntity le) {
                        double mult = Math.max(0, 1 - Math.max(0, traveled - fallStart) * fallPerM);
                        hurt(p, le, atk * ratio * mult * water.damage() * pc.mult(), AbilityUtil.Kind.PROJECTILE);
                        w.spawnParticle(Particle.CRIT, end.getX(), end.getY(), end.getZ(), 4, 0.1, 0.1, 0.1, 0.1);
                        if (pc.after(le) && traveled < range - 1e-6) return;   // 관통 : 계속 날아감
                    } else if (hit.getHitBlock() != null) {
                        w.spawnParticle(Particle.BLOCK, end.getX(), end.getY(), end.getZ(), 4, 0.05, 0.05, 0.05, 0, hit.getHitBlock().getBlockData());
                    }
                    stop();
                    return;
                }
                if (traveled >= range - 1e-6 || !pos.isChunkLoaded()) stop();
            }

            private void stop() {
                cancel();
                untrackTask(this);
            }
        };
        trackTask(r);
        r.runTaskTimer(plugin, 0L, 1L);
    }

    private void fireOutlaw(Player p, Data d, Extra x, long now) {
        markAction(d);
        Location from = muzzle(p, weaponAt(1), MUZZLE[1]);
        hitscan(p, from, OUTLAW_RANGE.d(), OUTLAW_DMG.d(), Color.fromRGB(210, 230, 255), 1.0f);
        World w = p.getWorld();
        w.spawnParticle(Particle.SMOKE, from, 6, 0.05, 0.05, 0.05, 0.03);
        w.playSound(from, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.2f, 0.7f);
        w.playSound(from, Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.7f);
    }

    private void firePhantom(Player p, Data d, Extra x, long now) {
        markAction(d);
        Location from = muzzle(p, weaponAt(3), MUZZLE[3]);
        projectile(p, from, PHANTOM_SPEED.d(), PHANTOM_RANGE.d(), 0, 0, PHANTOM_DMG.d(),
                new Particle.DustOptions(Color.fromRGB(255, 140, 200), 0.55f));
        World w = p.getWorld();
        w.spawnParticle(Particle.SMOKE, from, 1, 0.03, 0.03, 0.03, 0.02);
        w.playSound(from, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.6f, 1.5f);
        w.playSound(from, Sound.BLOCK_AMETHYST_BLOCK_HIT, 0.5f, 1.6f);
    }

    private void fireVandal(Player p, Data d, Extra x, long now) {
        markAction(d);
        Location from = muzzle(p, weaponAt(2), MUZZLE[2]);
        projectile(p, from, VANDAL_SPEED.d(), VANDAL_RANGE.d(), 0, 0, VANDAL_DMG.d(),
                new Particle.DustOptions(Color.fromRGB(255, 200, 80), 0.6f));
        World w = p.getWorld();
        w.spawnParticle(Particle.SMOKE, from, 2, 0.03, 0.03, 0.03, 0.02);
        w.playSound(from, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.8f, 1.2f);
        w.playSound(from, Sound.BLOCK_NOTE_BLOCK_SNARE, 0.6f, 0.7f);
    }

    /** 히트스캔 : 눈에서 판정, 총구 → 맞은 곳 궤적 */
    private void hitscan(Player p, Location from, double range, double ratio, Color color, float size) {
        AbilityUtil.useWear(p, null);
        Location eye = p.getEyeLocation();
        Vector dir = aim(p);
        World w = p.getWorld();
        range = WaterShot.clip(w, eye.toVector(), dir, range);
        RayTraceResult hit = w.rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, 0.1, targets(p));
        Vector end = hit != null ? hit.getHitPosition() : eye.toVector().add(dir.clone().multiply(range));
        Vector seg = end.clone().subtract(from.toVector());
        double len = seg.length();
        Particle.DustOptions dust = new Particle.DustOptions(color, size);
        for (double t = 0.3; t < len; t += 0.6) {
            Vector pt = from.toVector().add(seg.clone().multiply(t / len));
            w.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, dust);
        }
        if (hit == null) return;
        if (hit.getHitEntity() instanceof LivingEntity le) {
            hurt(p, le, atk(p) * ratio, AbilityUtil.Kind.HITSCAN);
            w.spawnParticle(Particle.CRIT, end.getX(), end.getY(), end.getZ(), 4, 0.1, 0.1, 0.1, 0.1);
            AbilityUtil.hitscanPierce(p, eye, dir, range, 0.1, le, (t, d2, pm) -> hurt(p, t, atk(p) * ratio * pm, AbilityUtil.Kind.HITSCAN));   // 관통 인챈트
        } else if (hit.getHitBlock() != null) {
            w.spawnParticle(Particle.BLOCK, end.getX(), end.getY(), end.getZ(), 4, 0.05, 0.05, 0.05, 0, hit.getHitBlock().getBlockData());
        }
    }

    // ===== 권총 후딜 동안 모델만 위로 튐 (화면은 그대로) =====
    private static final double PISTOL_MODEL_KICK = 18;    // 도 — 임의로 정한 값
    private static final long KICK_UP_MS = 60;

    private static double pistolKick(Extra x) {
        long t = System.currentTimeMillis() - x.guns[0].lastShot;
        if (t < 0 || t >= PISTOL_GAP_MS.l()) return 0;
        if (t < KICK_UP_MS) return PISTOL_MODEL_KICK * t / KICK_UP_MS;
        return PISTOL_MODEL_KICK * (1 - (t - KICK_UP_MS) / (double) (PISTOL_GAP_MS.l() - KICK_UP_MS));
    }

    @Override
    protected Quaternionf heldRotation(Player p, Weapon w, Data d) {
        Quaternionf q = super.heldRotation(p, w, d);
        Extra x = extras.get(p.getUniqueId());
        if (x == null || w.slot() != 0) return q;
        double deg = pistolKick(x);
        if (deg < 0.01) return q;
        Quaternionf fix = w.modelFix();       // 손잡이 (원점) 를 축으로 총구를 위로
        return new Quaternionf(q).mul(new Quaternionf(fix).invert()).rotateX((float) Math.toRadians(-deg)).mul(fix);
    }

    @Override
    protected boolean hideHeld(Player p, Data d, Weapon w) {
        Extra x = extras.get(p.getUniqueId());
        return x != null && x.ignoring;
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    @Override
    protected void tickStance(Player p, Data d) {
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        Location here = p.getLocation();
        x.moving = x.movePos != null && x.movePos.getWorld() == here.getWorld() && x.movePos.distanceSquared(here) > MOVE_EPS.d() * MOVE_EPS.d();
        x.movePos = here;
        // 연사 (벤달 · 팬텀) : 그 칸을 들고 있을 때만, 달리면 중단
        int a = x.autoSlot;
        if (a >= 0) {
            Gun g = x.guns[a];
            if (p.getInventory().getHeldItemSlot() != a || x.ignoring || g.reloadUntil != 0 || p.isSprinting()) {
                x.autoSlot = -1;
            } else if (g.ammo <= 0) {
                x.autoSlot = -1;
                plugin.getAbilityManager().flashError(p, "탄약 없음 - Q 재장전");
            } else if (now + 25 >= g.nextFire && takeAmmo(p, x, a, now)) {   // 틱 오차로 한 틱 밀리지 않게
                if (a == 2) fireVandal(p, d, x, now);
                else firePhantom(p, d, x, now);
            }
        }
        if (x.ignoring && (now >= x.ignoreEnd || p.isDead())) endIgnore(p, x);
    }

    @Override
    protected boolean busy(Player p, Data d) {
        return true;
    }

    @Override
    protected void onStanceEnd(Player p, Data d) {
        Extra x = extras.get(p.getUniqueId());
        if (x == null) return;
        x.autoSlot = -1;
        endIgnore(p, x);
    }

    // =========================================================================
    // 5 무시 : 1초 동안 아무에게도 안 보임 · 나도 아무도 안 보임, 300% 속도, 1.5칸 턱, 사격 · 공격 X
    // =========================================================================

    private void startIgnore(Player p, Data d, Extra x) {
        AbilityManager m = plugin.getAbilityManager();
        if (x.ignoring) return;
        if (!m.isReady(p, Cool.AB)) {
            m.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        markAction(d);
        x.ignoring = true;
        x.autoSlot = -1;
        x.ignoreEnd = System.currentTimeMillis() + IGNORE_MS.l();
        m.setCooldown(p, Cool.AB, IGNORE_COOLDOWN.d());
        // 회복
        AttributeInstance maxHp = p.getAttribute(Attribute.MAX_HEALTH);
        double max = maxHp == null ? 20 : maxHp.getValue();
        p.setHealth(Math.min(max, p.getHealth() + max * IGNORE_HEAL.d()));
        // 사라지는 연출 (사라지기 전 자리)
        World w = p.getWorld();
        w.spawnParticle(Particle.PORTAL, p.getLocation().add(0, 1, 0), 40, 0.3, 0.6, 0.3, 0.4);
        w.playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.0f, 1.3f);
        // 남에게서 나를 숨김 (장비 포함) / 나에게서 다른 생물을 숨김
        for (Player o : plugin.getServer().getOnlinePlayers()) if (o != p) o.hideEntity(plugin, p);
        for (Entity e : w.getNearbyEntities(p.getLocation(), IGNORE_HIDE_RANGE.d(), IGNORE_HIDE_RANGE.d(), IGNORE_HIDE_RANGE.d())) {
            if (e == p || !(e instanceof LivingEntity)) continue;
            p.hideEntity(plugin, e);
            x.hiddenFromMe.add(e.getUniqueId());
        }
        PlayerSpeed.set(p, SPEED_SOURCE, IGNORE_SPEED.d(), 1.0, false);
        AttributeInstance step = p.getAttribute(Attribute.STEP_HEIGHT);
        double addStep = step == null ? 0 : Math.max(0, IGNORE_STEP.d() - step.getBaseValue());
        setAttr(p, Attribute.STEP_HEIGHT, stepKey, addStep, AttributeModifier.Operation.ADD_NUMBER);
    }

    private void endIgnore(Player p, Extra x) {
        if (!x.ignoring) return;
        x.ignoring = false;
        for (UUID id : x.hiddenFromMe) {
            Entity e = plugin.getServer().getEntity(id);
            if (e != null && p != null) p.showEntity(plugin, e);
        }
        x.hiddenFromMe.clear();
        if (p == null || !p.isOnline()) return;
        for (Player o : plugin.getServer().getOnlinePlayers()) if (o != p) o.showEntity(plugin, p);
        PlayerSpeed.clear(p, SPEED_SOURCE);
        removeAttr(p, Attribute.STEP_HEIGHT, stepKey);
        p.getWorld().spawnParticle(Particle.PORTAL, p.getLocation().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.3);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 0.8f, 0.9f);
    }

    private boolean ignoring(Player p) {
        Extra x = extras.get(p.getUniqueId());
        return x != null && x.ignoring;
    }

    /** 무시 중엔 누구도 때릴 수 없음 (근접 · 내 화살 등 모두) */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onIgnoreHit(EntityDamageByEntityEvent event) {
        Entity src = event.getDamager();
        if (src instanceof Projectile proj && proj.getShooter() instanceof Player shooter) src = shooter;
        if (src instanceof Player p && ignoring(p)) event.setCancelled(true);
    }

    /** 무시 중에 들어온 사람에게도 안 보이게 */
    @EventHandler
    public void onIgnoreJoin(PlayerJoinEvent event) {
        Player joined = event.getPlayer();
        for (Map.Entry<UUID, Extra> en : extras.entrySet()) {
            if (!en.getValue().ignoring) continue;
            Player p = plugin.getServer().getPlayer(en.getKey());
            if (p != null && p != joined) joined.hideEntity(plugin, p);
        }
    }

    /** 플레이어 처치 = 무시 쿨타임 바로 초기화, 그 밖의 엔티티 처치 = 10초 감소 */
    @EventHandler
    public void onKill(EntityDeathEvent event) {
        LivingEntity dead = event.getEntity();
        Player killer = dead.getKiller();
        if (killer == null || killer == dead) return;
        AbilityManager m = plugin.getAbilityManager();
        if (m.getAbility(killer) != this) return;
        if (m.isReady(killer, Cool.AB)) return;
        double left = dead instanceof Player ? 0 : Math.max(0, m.get(killer, Cool.AB) - IGNORE_KILL_CUT.d());
        m.setCooldown(killer, Cool.AB, left);
        killer.playSound(killer.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, left <= 0 ? 1.4f : 1.0f);
    }

    private static void setAttr(Player p, Attribute a, NamespacedKey key, double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = p.getAttribute(a);
        if (inst == null) return;
        inst.removeModifier(key);
        inst.addModifier(new AttributeModifier(key, amount, op));
    }

    private static void removeAttr(Player p, Attribute a, NamespacedKey key) {
        AttributeInstance inst = p.getAttribute(a);
        if (inst != null) inst.removeModifier(key);
    }

    /** 서버가 꺼졌을 때 등 : 접속하면 턱 높이 (· 예전 구르기 몸 크기) 원래대로 */
    @EventHandler
    public void onJoinRoll(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        removeAttr(p, Attribute.SCALE, scaleKey);
        removeAttr(p, Attribute.STEP_HEIGHT, stepKey);
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        if (!inStance(player)) return idleBar(player);
        Extra x = extra(player);
        int slot = player.getInventory().getHeldItemSlot();
        Component sep = Component.text(" | ", NamedTextColor.DARK_GRAY);
        long now = System.currentTimeMillis();
        if (x.ignoring) {
            return Component.text("무시 " + Cool.format(Math.max(0, (x.ignoreEnd - now) / 1000.0)) + "s", NamedTextColor.LIGHT_PURPLE);
        }
        if (slot <= 3) {
            Gun g = x.guns[slot];
            String name = weaponAt(slot).name();
            if (g.reloadUntil != 0) {
                return Component.text(name + " : 재장전 중 " + Cool.format(Math.max(0, (g.reloadUntil - now) / 1000.0)) + "s", NamedTextColor.YELLOW);
            }
            Component bar = Component.text(name + " : " + g.ammo + "/" + maxOf(player, slot), g.ammo > 0 ? NamedTextColor.WHITE : NamedTextColor.RED)
                    .append(sep).append(Component.text("재장전 Q", NamedTextColor.GRAY));
            if (x.autoSlot == slot) bar = bar.append(sep).append(Component.text("연사 중", NamedTextColor.GOLD));
            return bar;
        }
        if (slot == 4) {
            double cd = manager.get(player, Cool.AB);
            return cd > 0 ? Component.text("무시 : " + Cool.format(cd) + "s", NamedTextColor.GRAY)
                    : Component.text("무시 : 좌클릭", NamedTextColor.WHITE);
        }
        return null;
    }

    @Override
    protected Component idleBar(Player p) {
        double cd = plugin.getAbilityManager().get(p, Cool.AB);
        return cd > 0 ? Component.text("무시 " + Cool.format(cd) + "s", NamedTextColor.GRAY) : null;
    }

    // =========================================================================

    @Override
    public void clear(UUID uuid) {
        Extra x = extras.get(uuid);
        if (x != null) endIgnore(plugin.getServer().getPlayer(uuid), x);
        super.clear(uuid);
        extras.remove(uuid);
    }

    /** 나가면 : 무장 · 무시 끝, 재장전 취소 (탄은 남김) */
    @Override
    public void onQuit(UUID uuid) {
        Extra x = extras.get(uuid);
        if (x != null) endIgnore(plugin.getServer().getPlayer(uuid), x);
        super.onQuit(uuid);
        if (x != null) {
            x.autoSlot = -1;
            for (Gun g : x.guns) g.reloadUntil = 0;
        }
    }

    @Override
    public void onRejoin(Player player, long offlineMs) {
        Extra x = extras.get(player.getUniqueId());
        if (x == null) return;
        for (Gun g : x.guns) g.lastShot += offlineMs;        // 나가 있는 동안 자동 재장전 X (작업 규칙 12)
    }
}
