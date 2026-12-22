package org.ratta.minecraftCookieAbility.ability.abilities;

import io.papermc.paper.entity.TeleportFlag;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerTeleportEvent;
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
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 72번 - 아우릭 (이름은 임의로 정함)
 *   사용자 모델 AURIC_collection_v3 (큐브 모델 : shorty_shotgun · auric_pistol · auric_rifle · auric_tri_core · auric_hologram_ads)
 *   [앉기 + F] 무장 (CombatStance 공통 : 9번 칸 = 끝, 피해는 무장 직전 들고 있던 무기 공격력 기준)
 *   기본 규칙 : 움직이면서 (W·A·S·D) 쏘면 조준이 35도 안에서 흔들림. 충전·재장전 시간은 기술가속 적용
 *
 *   1 쇼티 (석궁 자세) : 2발 + 마법 20당 1발, 한 번에 6알 (산탄 30%), 알당 공격력 30%, 4m 넘으면 1m 당 2% 감소, 0.3초.
 *        15초 동안 안 쓰면 다시 꽉 참.  UI "쇼티 : n/n | 0.0s" (오른쪽 = 재장전까지)
 *   2 헤드헌터 (권총, 석궁 자세) : 110%, 8발 + 마법 15당 1발, 0.4초, 30m 넘으면 1m 당 2% 감소, 15초마다 1발 충전.
 *        반동 : 총이 위로 50도 (줌 10도) 기울었다가 0.3초 안에 돌아옴. 줌 아닐 때는 카메라도 5도 위로 (내리는 건 플레이어가)
 *   3 역작 (장총, 석궁 자세) : 활성화 필요 — 3번 칸에서 좌클릭·우클릭 = 뒤에서부터 서서히 나타남 (5발 + 마법 30당 1발).
 *        220%, 2초, 사거리 200m (궤적은 경로 전체에 바로, 멀리서도 보임). 쏘면 줌이 강제로 꺼지고 총이 위로 35도 (0.3초) → 아래로 10도 (0.6초) → 원래대로.
 *        다 쓰거나 Q = 총을 내리며 사라짐 (비활성화). 칸을 바꿔도 활성 유지, 무장을 풀면 비활성화. 비활성화 뒤 쿨타임 120초 (cool_ac)
 *        줌 (우클릭, 활성 중) 이면 총 위에 주황 홀로그램 3장.  UI "역작 : n/n | Q. 비활성화"
 *   소리 (리소스팩 auric:auric72.*, 2026-11-22) : 헤드헌터 · 역작 장착 (나만, 쏘면 끊김) / 사격 = 쏜 자리 6m 안 · 탄 경로 2m 안 (쏜 쪽 방향) ·
 *     역작은 20~60m 에서 먼 총성 / 텔레포트기 순간이동 = 출발 · 도착 8m 안
 *   4 텔레포트기 : 좌클릭 = 앞 바닥에 설치 (쿨타임 30초). 무장 중 F = 바로 그 자리로 순간이동 → 무장 강제 종료, 쿨타임 90초 (설치와 공유, cool_ab).
 *        기기는 무장을 풀어도 남음, 다시 설치하면 이전 것은 사라짐, 다른 사람이 3번 때리면 부서짐, 내가 나가면 사라짐
 */
public class Ability72_Auric extends CombatStance {

    // ===== 공통 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MOVE_SPREAD_DEG = Patch.of(72, "sit F", "move_spread_deg", 35, "움직이며 쏠 때 흔들림 (전체 각도)");
    private static final Patch.Val SHOT_BASE = Patch.ofInt(72, "1 shorty", "shot_base", 2, "SHOT_BASE");
    private static final Patch.Val SHOT_PER_AP = Patch.ofInt(72, "1 shorty", "shot_per_ap", 20, "SHOT_PER_AP");
    private static final Patch.Val PELLETS = Patch.ofInt(72, "1 shorty", "pellets", 6, "PELLETS");
    private static final Patch.Val PELLET_DMG = Patch.of(72, "1 shorty", "pellet_dmg", 0.30, "PELLET_DMG");
    private static final Patch.Val PELLET_SPREAD = Patch.of(72, "1 shorty", "pellet_spread", 0.30, "산탄율 30% = 앞으로 1 갈 때 옆으로 최대 0.3 (약 17도) — 해석");
    private static final Patch.Val SHOT_FALL_START = Patch.of(72, "1 shorty", "shot_fall_start", 4, "SHOT_FALL_START");
    private static final Patch.Val SHOT_FALL_PER_M = Patch.of(72, "1 shorty", "shot_fall_per_m", 0.02, "SHOT_FALL_PER_M");
    private static final Patch.Val SHOT_RANGE = Patch.of(72, "1 shorty", "shot_range", 40, "SHOT_RANGE");
    private static final Patch.Val SHOT_GAP_MS = Patch.ofInt(72, "1 shorty", "shot_gap_ms", 300, "SHOT_GAP_MS");
    private static final Patch.Val SHOT_RELOAD_MS = Patch.ofInt(72, "1 shorty", "shot_reload_ms", 15000, "SHOT_RELOAD_MS");
    private static final Patch.Val PISTOL_BASE = Patch.ofInt(72, "2 headhunter", "pistol_base", 8, "PISTOL_BASE");
    private static final Patch.Val PISTOL_PER_AP = Patch.ofInt(72, "2 headhunter", "pistol_per_ap", 15, "PISTOL_PER_AP");
    private static final Patch.Val PISTOL_DMG = Patch.of(72, "2 headhunter", "pistol_dmg", 1.1, "PISTOL_DMG");
    private static final Patch.Val PISTOL_FALL_START = Patch.of(72, "2 headhunter", "pistol_fall_start", 30, "PISTOL_FALL_START");
    private static final Patch.Val PISTOL_FALL_PER_M = Patch.of(72, "2 headhunter", "pistol_fall_per_m", 0.02, "PISTOL_FALL_PER_M");
    private static final Patch.Val PISTOL_RANGE = Patch.of(72, "2 headhunter", "pistol_range", 80, "PISTOL_RANGE");
    private static final Patch.Val PISTOL_GAP_MS = Patch.ofInt(72, "2 headhunter", "pistol_gap_ms", 400, "PISTOL_GAP_MS");
    private static final Patch.Val PISTOL_CHARGE_MS = Patch.ofInt(72, "2 headhunter", "pistol_charge_ms", 15000, "PISTOL_CHARGE_MS");
    private static final Patch.Val RIFLE_BASE = Patch.ofInt(72, "3 masterpiece", "rifle_base", 5, "RIFLE_BASE");
    private static final Patch.Val RIFLE_PER_AP = Patch.ofInt(72, "3 masterpiece", "rifle_per_ap", 30, "RIFLE_PER_AP");
    private static final Patch.Val RIFLE_DMG = Patch.of(72, "3 masterpiece", "rifle_dmg", 2.2, "RIFLE_DMG");
    private static final Patch.Val RIFLE_RANGE = Patch.of(72, "3 masterpiece", "rifle_range", 200, "RIFLE_RANGE");
    private static final Patch.Val RIFLE_GAP_MS = Patch.ofInt(72, "3 masterpiece", "rifle_gap_ms", 2000, "RIFLE_GAP_MS");
    private static final Patch.Val RIFLE_COOLDOWN = Patch.of(72, "3 masterpiece", "rifle_cooldown", 120, "RIFLE_COOLDOWN");
    private static final Patch.Val DEVICE_PLACE_CD = Patch.of(72, "4 teleporter", "device_place_cd", 30, "DEVICE_PLACE_CD");
    private static final Patch.Val DEVICE_TP_CD = Patch.of(72, "4 teleporter", "device_tp_cd", 90, "DEVICE_TP_CD");
    private static final Patch.Val DEVICE_HITS = Patch.ofInt(72, "4 teleporter", "device_hits", 3, "부서지는 타격 수 — 임의로 정한 값");
    private static final Patch.Val DEVICE_RANGE = Patch.of(72, "4 teleporter", "device_range", 50, "텔레포트기와 50m 안에서만 순간이동 (2026-12-04 메모)");
    // ===== 여기까지 =====

    // ===== 쇼티 =====
    private static final double SHOT_KICK = 4;                  // 쇼티 반동 (도) — 사용자 요청으로 크게 줄임 (25 → 4)

    // ===== 헤드헌터 =====
    private static final double PISTOL_KICK = 50, PISTOL_KICK_ZOOM = 10, CAMERA_KICK = 5;
    private static final long PISTOL_RECOIL_MS = 300;

    // ===== 역작 =====
    private static final long RIFLE_UP_MS = 300, RIFLE_DOWN_MS = 600, RIFLE_BACK_MS = 300;   // 마지막 0.3초 (원래대로) — 임의로 정한 값
    private static final double RIFLE_UP_DEG = 35, RIFLE_DOWN_DEG = 10;
    private static final long REVEAL_MS = 1000, HIDE_MS = 600;  // 나타나는 · 사라지는 시간 — 임의로 정한 값
    private static final double HIDE_LOWER_DEG = 60;            // 사라질 때 총을 내리는 각도 — 임의로 정한 값
    private static final double RIFLE_MIN_X = -7.5, RIFLE_MAX_X = 21.1;   // 모델 x 범위 (총구 -X, 뒤 = +X)

    // ===== 텔레포트기 =====

    private static final class Extra {
        int shotAmmo = -1;
        long shotLast;
        int pistolAmmo = -1;
        long pistolNext;            // 다음 1발 충전 완료 시각 (0 = 꽉 참)
        boolean rifleActive;
        int rifleAmmo;
        long revealStart, hideStart;    // 0 = 없음
        final long[] nextFire = new long[4];
        int recoilSlot = -1;
        long recoilStart;
        double recoilDeg;
        // 텔레포트기
        CubeModel.Instance device;
        Interaction deviceHit;
        Location deviceAt;
        int deviceHits;
        // 홀로그램
        CubeModel.Instance holo;
        int lastSlot = -1;          // 장착 소리 (칸이 바뀔 때)
        // 무한 인챈트 (0 쇼티 · 1 헤드헌터 · 2 역작) : 무기를 든 뒤 맞힌 횟수 (산탄 = 회), 발동하면 꽉 찰 때까지 다시 안 셈
        final int[] infHits = new int[3];
        final boolean[] infUsed = new boolean[3];
    }

    // ===== 소리 (리소스팩) =====
    private static final String SND_HH_EQUIP = "auric:auric72.hh_equip", SND_HH_FIRE = "auric:auric72.hh_fire";
    private static final String SND_RF_EQUIP = "auric:auric72.rf_equip", SND_RF_FIRE = "auric:auric72.rf_fire";
    private static final String SND_RF_FAR = "auric:auric72.rf_far", SND_TP = "auric:auric72.tp";
    private static final double FIRE_NEAR = 6, FIRE_PATH = 2, FAR_MIN = 20, FAR_MAX = 60, TP_RANGE = 8;
    private static final double DIR_DIST = 3;       // 쏜 쪽 방향 소리 : 듣는 사람에게서 이만큼 쏜 쪽으로 — 임의로 정한 값
    /** 마지막 hitscan 의 끝점 (사격 소리 경로 판정용) */
    private Vector lastShotEnd;

    private final Map<UUID, Extra> extras = new HashMap<>();
    private final List<Weapon> weapons;
    private final Weapon rifleWeapon;
    private final CubeModel deviceModel, holoModel;

    public Ability72_Auric(MinecraftCookieAbility plugin) {
        super(plugin, "auric");
        CubeModel shorty = CubeModel.load(plugin, "models/auric_shorty.txt");
        CubeModel pistol = CubeModel.load(plugin, "models/auric_pistol.txt");
        CubeModel rifle = CubeModel.load(plugin, "models/auric_rifle.txt");
        deviceModel = CubeModel.load(plugin, "models/auric_tri_core.txt");
        holoModel = CubeModel.load(plugin, "models/auric_hologram.txt");
        // 모두 총구 -X, 위 +Y, 블록 모델 기준 가운데 z = 8. 손잡이를 원점으로 (쇼티 12.8, 6.7 · 권총 11, 6.5 · 장총 13.5, 6)
        rifleWeapon = new Weapon(2, "역작", NamedTextColor.GOLD, Material.CROSSBOW, true, rifle, new Vector3f(-13.5f, -6f, -8f), 1.0f,
                CubeModel.NEG_X_TO_Z, 0.3, 0.22, 0.3, false, 0, 0);
        weapons = List.of(
                new Weapon(0, "쇼티", NamedTextColor.RED, Material.CROSSBOW, true, shorty, new Vector3f(-12.8f, -6.7f, -8f), 1.0f,
                        CubeModel.NEG_X_TO_Z, 0.35, 0.24, 0.3, false, 0, 0),
                new Weapon(1, "헤드헌터", NamedTextColor.GOLD, Material.CROSSBOW, true, pistol, new Vector3f(-11f, -6.5f, -8f), 1.0f,
                        CubeModel.NEG_X_TO_Z, 0.35, 0.24, 0.3, false, 0, 0),
                rifleWeapon,
                new Weapon(3, "텔레포트기", NamedTextColor.GOLD, Material.AMETHYST_SHARD, false, deviceModel, new Vector3f(-8f, -6.4f, -8f), 0.4f,
                        new Quaternionf(), 0.45, 0.38, 0.55, true, 0, 0));
    }

    @Override
    public int id() {
        return 72;
    }

    @Override
    public String name() {
        return "아우릭";
    }

    @Override
    protected List<Weapon> weapons() {
        return weapons;
    }

    @Override
    protected int maxAmmo(Player p) {
        return 0;                                   // 공통 탄약은 안 씀 (무기마다 따로)
    }

    @Override
    protected boolean zoomable(int slot) {
        return slot == 1 || slot == 2;
    }

    private Extra extra(Player p) {
        Extra x = extras.computeIfAbsent(p.getUniqueId(), k -> new Extra());
        refill(p, x);
        return x;
    }

    private static double haste(Player p) {
        return Math.max(0, Math.min(90, StatBridge.getSkillHaste(p))) / 100.0;
    }

    private static int shotMax(Player p) {
        return SHOT_BASE.i() + (int) Math.floor(StatBridge.getMagic(p) / SHOT_PER_AP.i());
    }

    private static int pistolMax(Player p) {
        return PISTOL_BASE.i() + (int) Math.floor(StatBridge.getMagic(p) / PISTOL_PER_AP.i());
    }

    private static int rifleMax(Player p) {
        return RIFLE_BASE.i() + (int) Math.floor(StatBridge.getMagic(p) / RIFLE_PER_AP.i());
    }

    /** 시간에 따른 충전 (쇼티 15초 미사용 → 꽉 참, 헤드헌터 15초마다 1발) */
    private void refill(Player p, Extra x) {
        long now = System.currentTimeMillis();
        double h = haste(p), q = AbilityUtil.quickCharge(p);   // 빠른 장전
        int sm = shotMax(p);
        if (x.shotAmmo < 0) x.shotAmmo = sm;
        if (x.shotAmmo < sm && now - x.shotLast >= SHOT_RELOAD_MS.l() * (1 - h) * q) {
            x.shotAmmo = sm;
            p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 0.6f, 1.4f);
            infRearm(x, 0);                                    // 자동 충전으로 꽉 참 → 무한 다시 셈
        }
        x.shotAmmo = Math.min(x.shotAmmo, sm);
        int pm = pistolMax(p);
        if (x.pistolAmmo < 0) x.pistolAmmo = pm;
        long charge = (long) (PISTOL_CHARGE_MS.l() * (1 - h) * q);
        while (x.pistolAmmo < pm && x.pistolNext != 0 && now >= x.pistolNext) {
            x.pistolAmmo++;
            x.pistolNext = x.pistolAmmo < pm ? x.pistolNext + charge : 0;
            if (x.pistolAmmo >= pm) infRearm(x, 1);
        }
        if (x.pistolAmmo >= pm) {
            x.pistolAmmo = pm;
            x.pistolNext = 0;
        } else if (x.pistolNext == 0) {
            x.pistolNext = now + charge;
        }
    }

    private static void infRearm(Extra x, int i) {
        x.infUsed[i] = false;
        x.infHits[i] = 0;
    }

    private static void infHit(Extra x, int i, boolean hit) {
        if (hit && !x.infUsed[i]) x.infHits[i]++;
    }

    /** 무한 : 0발이 되면 맞힌 횟수만큼 (쇼티 = 맞은 알 수 ÷ 한 발의 알 수) 돌려줌 (꽉 찰 때까지 / 역작은 한 턴에 한 번) */
    private static int infRefund(Player p, Extra x, int i, int max) {
        return infRefund(p, x, i, max, 1);
    }

    /** per = 1 발로 칠 맞힌 수 (쇼티 = 한 발의 알 수) */
    private static int infRefund(Player p, Extra x, int i, int max, int per) {
        if (x.infUsed[i] || !AbilityUtil.infinity(p)) return 0;
        int n = Math.min(max, AbilityUtil.infinityShare(p, x.infHits[i] / Math.max(1, per)));   // 단계 비율 (25 · 50 · 75%)
        x.infUsed[i] = true;
        x.infHits[i] = 0;
        if (n > 0) p.getWorld().playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 1f, 1.8f);
        return n;
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    protected void fire(Player p, Data d, int slot) {
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        if (slot == 2 && !x.rifleActive) {
            activateRifle(p, x);
            return;
        }
        if (slot == 3) {
            placeDevice(p, x);
            return;
        }
        if (now < x.nextFire[slot]) return;
        switch (slot) {
            case 0 -> shotgun(p, d, x, now);
            case 1 -> pistol(p, d, x, now);
            case 2 -> rifle(p, d, x, now);
            default -> { }
        }
    }

    /** 3번 칸 우클릭 = (비활성이면) 활성화, 아니면 줌 / 4번 칸 우클릭 = 텔레포트기 회수 */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        if (inStance(player) && player.getInventory().getHeldItemSlot() == 3) {
            Extra x = extra(player);
            if (x.device != null && manager.isFreshRightClick(player)) {
                Location at = x.deviceAt;
                removeDevice(x);
                if (at != null) {
                    at.getWorld().playSound(at, Sound.BLOCK_BEACON_DEACTIVATE, 0.7f, 1.8f);
                    at.getWorld().spawnParticle(Particle.END_ROD, at.clone().add(0, 0.5, 0), 12, 0.3, 0.4, 0.3, 0.02);
                }
            }
            return true;
        }
        if (inStance(player) && player.getInventory().getHeldItemSlot() == 2) {
            Extra x = extra(player);
            if (!x.rifleActive && x.hideStart == 0) {
                if (manager.isFreshRightClick(player)) activateRifle(player, x);
                return true;
            }
        }
        return super.onRightClick(player, manager);
    }

    /** Q = 역작 비활성화 (공통 재장전 대신) */
    @Override
    protected void startReload(Player p, Data d) {
        Extra x = extra(p);
        if (x.rifleActive && x.hideStart == 0) beginHide(p, x);
    }

    /** 무장 중 F = 텔레포트기로 순간이동 */
    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!inStance(player)) return super.onSwapHand(player, manager);
        Extra x = extra(player);
        if (x.device == null || x.deviceAt == null || !x.device.isValid()) {
            manager.flashError(player, "설치된 텔레포트기가 없습니다");
            return true;
        }
        if (!x.deviceAt.getWorld().equals(player.getWorld()) || x.deviceAt.distance(player.getLocation()) > DEVICE_RANGE.d()) {
            manager.flashError(player, "텔레포트기가 50m 보다 멀리 있습니다");
            return true;
        }
        if (!manager.isReady(player, Cool.AB)) {
            manager.coolSound(player);      // 쿨타임 = 소리만 (규칙 14)
            return true;
        }
        Location from = player.getLocation();
        Location to = x.deviceAt.clone().add(0, 0.05, 0);
        to.setYaw(from.getYaw());
        to.setPitch(from.getPitch());
        World w = from.getWorld();
        w.spawnParticle(Particle.REVERSE_PORTAL, from.clone().add(0, 1, 0), 40, 0.3, 0.6, 0.3, 0.05);
        player.setFallDistance(0);
        player.teleport(to);
        to.getWorld().spawnParticle(Particle.END_ROD, to.clone().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.05);
        tpSound(player, from, to);
        manager.setCooldown(player, Cool.AB, DEVICE_TP_CD.d());
        Data d = data.get(player.getUniqueId());
        if (d != null) exit(player, d);                // 순간이동 뒤 무장 강제 종료
        return true;
    }

    // =========================================================================
    // 사격 공통
    // =========================================================================

    /** 움직이는 중 (W·A·S·D) 이면 조준이 35도 안에서 흔들림 */
    private static Vector aim(Player p) {
        Vector look = p.getEyeLocation().getDirection().normalize();
        Input in = p.getCurrentInput();
        boolean moving = in.isForward() || in.isBackward() || in.isLeft() || in.isRight();
        return moving ? jitter(look, Math.toRadians(MOVE_SPREAD_DEG.d() / 2)) : look;
    }

    /** dir 을 반각 half 안에서 무작위로 */
    private static Vector jitter(Vector dir, double half) {
        Vector d = dir.clone().normalize();
        Vector a = Math.abs(d.getY()) < 0.95 ? new Vector(0, 1, 0) : new Vector(1, 0, 0);
        Vector u = d.getCrossProduct(a).normalize();
        Vector v = d.getCrossProduct(u).normalize();
        double r = Math.tan(half) * Math.sqrt(Math.random());
        double t = Math.random() * Math.PI * 2;
        return d.add(u.multiply(Math.cos(t) * r)).add(v.multiply(Math.sin(t) * r)).normalize();
    }

    /**
     * 히트스캔 한 발 : 맞으면 피해 (거리 감소) + 궤적. 맞은 대상 반환.
     * pending 이 있으면 피해를 바로 주지 않고 대상별로 더해 둠 (쇼티 : 여러 알을 한 번에 → 무적 시간에 막히지 않음)
     * sniper = 역작 궤적 (경로 전체에 바로, force 파티클 = 멀리서도 · 파티클 설정과 상관없이 보임)
     */
    private LivingEntity hitscan(Player p, Location from, Vector dir, double range, double ratio, double fallStart, double fallPerM,
                                 Color color, Map<LivingEntity, Double> pending, boolean sniper) {
        Location eye = p.getEyeLocation();
        World w = p.getWorld();
        range = WaterShot.clip(w, eye.toVector(), dir, range);
        RayTraceResult hit = w.rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, 0.1,
                e -> AbilityUtil.canHit(p, e));
        Vector end = hit != null ? hit.getHitPosition() : eye.toVector().add(dir.clone().multiply(range));
        lastShotEnd = end.clone();
        Vector seg = end.clone().subtract(from.toVector());
        double len = seg.length();
        if (sniper) {
            sniperTrail(w, from.toVector(), end);
        } else {
            Particle.DustOptions dust = new Particle.DustOptions(color, 0.6f);
            for (double t = 0.3; t < len; t += 0.8) {
                Vector pt = from.toVector().add(seg.clone().multiply(t / len));
                w.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, dust);
            }
        }
        if (hit == null) return null;
        if (hit.getHitEntity() instanceof LivingEntity le) {
            double dist = eye.toVector().distance(hit.getHitPosition());
            double mult = Math.max(0, 1 - Math.max(0, dist - fallStart) * fallPerM);
            double dmg = atk(p) * ratio * mult;
            if (dmg > 0) {
                if (pending != null) {
                    pending.merge(le, dmg, Double::sum);
                } else {
                    le.setNoDamageTicks(0);
                    AbilityUtil.abilityDamage(le, dmg, p, AbilityUtil.Kind.HITSCAN);
                }
            }
            w.spawnParticle(Particle.CRIT, hit.getHitPosition().toLocation(w), 3, 0.1, 0.1, 0.1, 0.1, null, sniper);
            AbilityUtil.hitscanPierce(p, eye, dir, range, 0.1, le, (t, d2, pm) -> {   // 관통 인챈트
                double dm = atk(p) * ratio * Math.max(0, 1 - Math.max(0, d2 - fallStart) * fallPerM) * pm;
                if (dm <= 0) return;
                if (pending != null) pending.merge(t, dm, Double::sum);
                else {
                    t.setNoDamageTicks(0);
                    AbilityUtil.abilityDamage(t, dm, p, AbilityUtil.Kind.HITSCAN);
                }
            });
            return le;
        }
        if (hit.getHitBlock() != null) {
            w.spawnParticle(Particle.BLOCK, hit.getHitPosition().toLocation(w), sniper ? 12 : 3, 0.05, 0.05, 0.05, 0,
                    hit.getHitBlock().getBlockData(), sniper);
        }
        return null;
    }

    /** 역작 궤적 : 총구 → 맞은 곳 전체에 주황 빛줄기 + 흰 심 (force = 멀리서도 보임) */
    private static void sniperTrail(World w, Vector a, Vector b) {
        Vector seg = b.clone().subtract(a);
        double len = seg.length();
        if (len < 1e-4) return;
        Particle.DustOptions outer = new Particle.DustOptions(Color.fromRGB(255, 140, 30), 1.4f);
        Particle.DustOptions core = new Particle.DustOptions(Color.fromRGB(255, 245, 210), 0.7f);
        for (double t = 0.4; t < len; t += 0.3) {
            Vector pt = a.clone().add(seg.clone().multiply(t / len));
            w.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, outer, true);
            if (((int) (t / 0.3)) % 2 == 0) w.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, core, true);
        }
        // 맞은 곳 섬광
        w.spawnParticle(Particle.END_ROD, b.getX(), b.getY(), b.getZ(), 8, 0.05, 0.05, 0.05, 0.08, null, true);
    }

    /**
     * 사격 소리 (모노 ogg : 위치에서 방향 · 거리 감쇠가 들림. 들을 사람만 골라서 보냄) :
     *   쏜 자리 6m 안 = 그 자리에서 / 탄 경로 (총구 → 끝) 2m 안 = 쏜 쪽 방향에서 / far 가 있으면 20~60m = 먼 총성 (쏜 쪽 방향)
     */
    private static void fireSound(Player shooter, Location from, Vector end, String key, String far) {
        World w = from.getWorld();
        Vector a = from.toVector(), b = end == null ? a : end;
        for (Player o : w.getPlayers()) {
            Vector ear = o.getEyeLocation().toVector();
            double d = ear.distance(a);
            if (o == shooter || d <= FIRE_NEAR) {
                o.playSound(from, key, SoundCategory.PLAYERS, 1.0f, 1.0f);
            } else if (segDist(a, b, ear) <= FIRE_PATH) {
                o.playSound(toward(o, a), key, SoundCategory.PLAYERS, 1.0f, 1.0f);
            } else if (far != null && d > FAR_MIN && d <= FAR_MAX) {
                o.playSound(toward(o, a), far, SoundCategory.PLAYERS, 1.0f, 1.0f);
            }
        }
    }

    /** 텔레포트 소리 : 나 + 출발 · 도착 8m 안 */
    private static void tpSound(Player p, Location from, Location to) {
        for (Player o : to.getWorld().getPlayers()) {
            boolean nearTo = o.getLocation().distance(to) <= TP_RANGE;
            boolean nearFrom = from.getWorld() == o.getWorld() && o.getLocation().distance(from) <= TP_RANGE;
            if (o == p) o.playSound(o, SND_TP, SoundCategory.PLAYERS, 1.0f, 1.0f);
            else if (nearTo) o.playSound(to, SND_TP, SoundCategory.PLAYERS, 1.0f, 1.0f);
            else if (nearFrom) o.playSound(from, SND_TP, SoundCategory.PLAYERS, 1.0f, 1.0f);
        }
    }

    /** 듣는 사람에게서 소리 난 쪽으로 DIR_DIST 만큼 (모노 소리면 방향이 들림) */
    private static Location toward(Player o, Vector src) {
        Location eye = o.getEyeLocation();
        Vector dir = src.clone().subtract(eye.toVector());
        if (dir.lengthSquared() < 1e-6) return eye;
        return eye.add(dir.normalize().multiply(DIR_DIST));
    }

    private static double segDist(Vector a, Vector b, Vector p) {
        Vector ab = b.clone().subtract(a);
        double len = ab.lengthSquared();
        double t = len < 1e-9 ? 0 : Math.max(0, Math.min(1, p.clone().subtract(a).dot(ab) / len));
        return a.clone().add(ab.multiply(t)).distance(p);
    }

    /** 모아 둔 피해를 대상마다 한 번에 */
    private static void applyPending(Player p, Map<LivingEntity, Double> pending) {
        for (Map.Entry<LivingEntity, Double> en : pending.entrySet()) {
            LivingEntity le = en.getKey();
            if (le.isDead()) continue;
            le.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(le, en.getValue(), p, AbilityUtil.Kind.HITSCAN);
        }
    }

    // ===== 1 쇼티 =====

    private void shotgun(Player p, Data d, Extra x, long now) {
        if (x.shotAmmo <= 0) {
            plugin.getAbilityManager().coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        markAction(d);
        x.shotAmmo--;
        AbilityUtil.useWear(p, null);
        x.shotLast = now;
        x.nextFire[0] = now + org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(p, SHOT_GAP_MS.l());
        Vector center = aim(p);
        Location from = muzzle(p, weaponAt(0), 0.85);
        double half = Math.atan(PELLET_SPREAD.d());
        Map<LivingEntity, Double> pending = new HashMap<>();
        int pellets = PELLETS.i() + (AbilityUtil.multishot(p) ? 2 : 0);   // 다중 발사 : 산탄 +2
        int landed = 0;
        for (int i = 0; i < pellets; i++) {
            if (hitscan(p, from, jitter(center, half), SHOT_RANGE.d(), PELLET_DMG.d(), SHOT_FALL_START.d(), SHOT_FALL_PER_M.d(), Color.fromRGB(255, 120, 90), pending, false) != null) landed++;
        }
        applyPending(p, pending);                       // 같은 대상에 맞은 알은 합쳐서 한 번 (무적 시간에 막히던 버그)
        if (!x.infUsed[0]) x.infHits[0] += landed;     // 무한 : 맞은 알 수
        if (x.shotAmmo == 0) x.shotAmmo += infRefund(p, x, 0, shotMax(p), pellets);   // 한 발의 알 수만큼 맞힐 때마다 1
        World w = p.getWorld();
        w.spawnParticle(Particle.SMOKE, from, 6, 0.05, 0.05, 0.05, 0.03);
        w.spawnParticle(Particle.FLAME, from, 4, 0.05, 0.05, 0.05, 0.02);
        w.playSound(from, Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.8f);
        w.playSound(from, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 1.0f, 0.5f);
        startRecoil(x, 0, SHOT_KICK);
    }

    private double shotReloadLeft(Player p, Extra x) {
        if (x.shotAmmo >= shotMax(p)) return 0;
        return Math.max(0, (x.shotLast + SHOT_RELOAD_MS.l() * (1 - haste(p)) * AbilityUtil.quickCharge(p) - System.currentTimeMillis()) / 1000.0);
    }

    // ===== 2 헤드헌터 =====

    private void pistol(Player p, Data d, Extra x, long now) {
        if (x.pistolAmmo <= 0) {
            plugin.getAbilityManager().coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        markAction(d);
        boolean full = x.pistolAmmo >= pistolMax(p);
        x.pistolAmmo--;
        AbilityUtil.useWear(p, null);
        if (full) x.pistolNext = now + (long) (PISTOL_CHARGE_MS.l() * (1 - haste(p)) * AbilityUtil.quickCharge(p));   // 빠른 장전 (첫 충전도, (188))
        x.nextFire[1] = now + org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(p, PISTOL_GAP_MS.l());
        Location from = muzzle(p, weaponAt(1), 0.75);
        LivingEntity got = hitscan(p, from, aim(p), PISTOL_RANGE.d(), PISTOL_DMG.d(), PISTOL_FALL_START.d(), PISTOL_FALL_PER_M.d(), Color.fromRGB(255, 210, 90), null, false);
        infHit(x, 1, got != null);
        if (x.pistolAmmo == 0) x.pistolAmmo += infRefund(p, x, 1, pistolMax(p));
        World w = p.getWorld();
        w.spawnParticle(Particle.SMOKE, from, 3, 0.03, 0.03, 0.03, 0.02);
        p.stopSound(SND_HH_EQUIP, SoundCategory.PLAYERS);          // 쏘면 장착 소리 끊김
        fireSound(p, from, lastShotEnd, SND_HH_FIRE, null);
        boolean zoom = zoomed(d);
        startRecoil(x, 1, zoom ? PISTOL_KICK_ZOOM : PISTOL_KICK);
        if (!zoom) kickCamera(p, CAMERA_KICK);
    }

    private static double pistolChargeLeft(Extra x) {
        return x.pistolNext == 0 ? 0 : Math.max(0, (x.pistolNext - System.currentTimeMillis()) / 1000.0);
    }

    /** 카메라를 deg 만큼 위로 (위치는 그대로 = 상대 텔레포트). 내리는 건 플레이어가 */
    private static void kickCamera(Player p, double deg) {
        Location l = p.getLocation();
        l.setPitch((float) Math.max(-90, l.getPitch() - deg));
        p.teleport(l, PlayerTeleportEvent.TeleportCause.PLUGIN,
                TeleportFlag.Relative.VELOCITY_X, TeleportFlag.Relative.VELOCITY_Y, TeleportFlag.Relative.VELOCITY_Z,
                TeleportFlag.Relative.X, TeleportFlag.Relative.Y, TeleportFlag.Relative.Z, TeleportFlag.Relative.YAW);
    }

    // ===== 3 역작 =====

    private void activateRifle(Player p, Extra x) {
        AbilityManager m = plugin.getAbilityManager();
        if (x.hideStart != 0) return;
        if (!m.isReady(p, Cool.AC)) {
            m.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        Data d = data.get(p.getUniqueId());
        if (d != null) markAction(d);
        x.rifleActive = true;
        x.rifleAmmo = rifleMax(p);
        infRearm(x, 2);                                   // 무한 : 한 턴에 한 번
        x.revealStart = System.currentTimeMillis();
        x.nextFire[2] = x.revealStart + REVEAL_MS;
        p.playSound(p, SND_RF_EQUIP, SoundCategory.PLAYERS, 1.0f, 1.0f);
    }

    private void rifle(Player p, Data d, Extra x, long now) {
        if (x.hideStart != 0 || x.rifleAmmo <= 0) return;
        markAction(d);
        x.rifleAmmo--;
        AbilityUtil.useWear(p, null);
        x.nextFire[2] = now + org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(p, RIFLE_GAP_MS.l());   // 공격속도 (2026-12-01)
        Location from = muzzle(p, rifleWeapon, 1.4);
        LivingEntity got = hitscan(p, from, aim(p), RIFLE_RANGE.d(), RIFLE_DMG.d(), Double.MAX_VALUE, 0, Color.fromRGB(255, 150, 40), null, true);
        infHit(x, 2, got != null);
        if (x.rifleAmmo == 0) x.rifleAmmo += infRefund(p, x, 2, rifleMax(p));
        World w = p.getWorld();
        p.stopSound(SND_RF_EQUIP, SoundCategory.PLAYERS);          // 쏘면 장착 소리 끊김
        fireSound(p, from, lastShotEnd, SND_RF_FIRE, SND_RF_FAR);
        zoomOff(p, d);                                    // 사격 뒤 줌 강제 해제
        x.recoilSlot = 2;
        x.recoilStart = now;
        if (x.rifleAmmo <= 0) {
            // 마지막 발 : 반동이 끝난 뒤 내리며 사라짐
            x.hideStart = now + RIFLE_UP_MS + RIFLE_DOWN_MS;
        }
    }

    private void beginHide(Player p, Extra x) {
        x.hideStart = System.currentTimeMillis();
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.7f, 1.6f);
    }

    /** 비활성화 끝 (사라짐) → 쿨타임 120초 */
    private void deactivate(Player p, Extra x) {
        boolean was = x.rifleActive;
        x.rifleActive = false;
        x.hideStart = 0;
        x.revealStart = 0;
        x.rifleAmmo = 0;
        removeHolo(x);
        if (was) plugin.getAbilityManager().setCooldown(p, Cool.AC, RIFLE_COOLDOWN.d());
    }

    // ===== 반동 · 모델 회전 =====

    private static void startRecoil(Extra x, int slot, double deg) {
        x.recoilSlot = slot;
        x.recoilStart = System.currentTimeMillis();
        x.recoilDeg = deg;
    }

    /** 지금 무기 (slot) 가 위로 기울어진 각도 (도, - = 아래로) */
    private double recoil(Extra x, int slot) {
        long now = System.currentTimeMillis();
        double extra = 0;
        if (slot == 2) {
            // 사라지는 중 : 아래로 내림
            if (x.hideStart != 0 && now >= x.hideStart) {
                double k = Math.min(1, (now - x.hideStart) / (double) HIDE_MS);
                return -HIDE_LOWER_DEG * k;
            }
            if (x.recoilSlot == 2) {
                long t = now - x.recoilStart;
                if (t < RIFLE_UP_MS) extra = RIFLE_UP_DEG * t / RIFLE_UP_MS;
                else if (t < RIFLE_UP_MS + RIFLE_DOWN_MS) {
                    double k = (t - RIFLE_UP_MS) / (double) RIFLE_DOWN_MS;
                    extra = RIFLE_UP_DEG + (-RIFLE_DOWN_DEG - RIFLE_UP_DEG) * k;
                } else if (t < RIFLE_UP_MS + RIFLE_DOWN_MS + RIFLE_BACK_MS) {
                    double k = (t - RIFLE_UP_MS - RIFLE_DOWN_MS) / (double) RIFLE_BACK_MS;
                    extra = -RIFLE_DOWN_DEG * (1 - k);
                }
            }
            return extra;
        }
        if (x.recoilSlot == slot) {
            long t = now - x.recoilStart;
            if (t < 60) extra = x.recoilDeg * t / 60.0;                         // 확 올라가고
            else if (t < 60 + PISTOL_RECOIL_MS) extra = x.recoilDeg * (1 - (t - 60) / (double) PISTOL_RECOIL_MS);   // 0.3초 안에 돌아옴
        }
        return extra;
    }

    @Override
    protected Quaternionf heldRotation(Player p, Weapon w, Data d) {
        Quaternionf q = super.heldRotation(p, w, d);
        Extra x = extras.get(p.getUniqueId());
        if (x == null) return q;
        double deg = recoil(x, w.slot());
        if (Math.abs(deg) < 0.01) return q;
        // 손잡이 (원점) 를 축으로 총구를 위로 : 시선 기준 X 축 회전
        Quaternionf fix = w.modelFix();
        return new Quaternionf(q).mul(new Quaternionf(fix).invert()).rotateX((float) Math.toRadians(-deg)).mul(fix);
    }

    @Override
    protected boolean hideHeld(Player p, Data d, Weapon w) {
        if (w.slot() != 2) return false;
        Extra x = extras.get(p.getUniqueId());
        return x == null || !x.rifleActive;
    }

    // ===== 매 틱 : 나타나기·사라지기 · 홀로그램 =====

    @Override
    protected void tickStance(Player p, Data d) {
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        // 칸을 바꾸면 장착 소리 (헤드헌터 · 활성 중인 역작, 나만)
        int held = p.getInventory().getHeldItemSlot();
        if (held != x.lastSlot) {
            if (x.lastSlot >= 0 && x.lastSlot <= 2) x.infHits[x.lastSlot] = 0;   // 무한 : 내리면 횟수 초기화
            if (x.lastSlot >= 0) {
                if (held == 1) p.playSound(p, SND_HH_EQUIP, SoundCategory.PLAYERS, 1.0f, 1.0f);
                else if (held == 2 && x.rifleActive && x.hideStart == 0) p.playSound(p, SND_RF_EQUIP, SoundCategory.PLAYERS, 1.0f, 1.0f);
            }
            x.lastSlot = held;
        }
        if (x.rifleActive) {
            markAction(d);
            double reveal = Double.NaN;
            if (x.hideStart != 0 && now >= x.hideStart) {
                double k = (now - x.hideStart) / (double) HIDE_MS;
                if (k >= 1) {
                    deactivate(p, x);
                } else {
                    reveal = RIFLE_MIN_X + (RIFLE_MAX_X - RIFLE_MIN_X + 1) * k;      // 앞 (총구) 부터 사라짐
                }
            } else if (x.revealStart != 0) {
                double k = (now - x.revealStart) / (double) REVEAL_MS;
                if (k >= 1) x.revealStart = 0;
                else reveal = RIFLE_MAX_X - (RIFLE_MAX_X - RIFLE_MIN_X + 1) * k;     // 뒤 (개머리) 부터 나타남
            }
            if (d.held != null && d.heldWeapon == rifleWeapon) d.held.revealX = reveal;
        }
        // 줌 홀로그램 (역작 활성 + 3번 칸 + 줌)
        boolean wantHolo = x.rifleActive && x.hideStart == 0 && d.zoom && p.getInventory().getHeldItemSlot() == 2 && !holoModel.isEmpty();
        if (!wantHolo) {
            removeHolo(x);
        } else {
            Location at = heldLocation(p, rifleWeapon, d, true);
            Quaternionf rot = heldRotation(p, rifleWeapon, d);
            if (x.holo == null || !x.holo.isValid() || x.holo.location().getWorld() != p.getWorld()) {
                removeHolo(x);
                x.holo = holoModel.spawn(at, rot, 1.0f, rifleWeapon.pivotPx(), 1.5f);
                trackModel(x.holo);
            }
            x.holo.moveTo(at);
            x.holo.pose(rot, 1.0f, 1);
        }
    }

    private void removeHolo(Extra x) {
        if (x.holo != null) untrackModel(x.holo);
        x.holo = null;
    }

    @Override
    protected boolean busy(Player p, Data d) {
        return true;                                       // 자동 종료 없음 (9번 칸 · 텔레포트로만)
    }

    @Override
    protected void onStanceEnd(Player p, Data d) {
        Extra x = extras.get(p.getUniqueId());
        if (x == null) return;
        x.lastSlot = -1;
        java.util.Arrays.fill(x.infHits, 0);
        if (x.rifleActive) deactivate(p, x);              // 무장을 풀면 비활성화 (쿨타임 시작)
        removeHolo(x);
        x.recoilSlot = -1;
    }

    // =========================================================================
    // 4 텔레포트기
    // =========================================================================

    private void placeDevice(Player p, Extra x) {
        AbilityManager m = plugin.getAbilityManager();
        if (!m.isReady(p, Cool.AB)) {
            m.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        Location at = AbilityUtil.floorAhead(p, 2.5, 3, 4, 2);
        if (at == null) {
            m.flashError(p, "설치할 바닥이 없습니다");
            return;
        }
        removeDevice(x);
        Data d = data.get(p.getUniqueId());
        if (d != null) markAction(d);
        Quaternionf rot = CubeModel.look(p.getLocation().getYaw() + 180f, 0);
        x.device = deviceModel.spawn(at, rot, 1.0f, new Vector3f(-8f, 0, -8f), 3.0f);
        trackModel(x.device);
        x.deviceAt = at.clone();
        x.deviceHits = 0;
        x.deviceHit = at.getWorld().spawn(at, Interaction.class, e -> {
            e.setInteractionWidth(0.7f);
            e.setInteractionHeight(0.85f);
            e.setPersistent(false);
            e.setResponsive(true);
        });
        m.setCooldown(p, Cool.AB, DEVICE_PLACE_CD.d());
        at.getWorld().playSound(at, Sound.BLOCK_ANVIL_PLACE, 0.6f, 1.6f);
        at.getWorld().spawnParticle(Particle.END_ROD, at.clone().add(0, 0.5, 0), 15, 0.3, 0.4, 0.3, 0.02);
    }

    private void removeDevice(Extra x) {
        if (x.device != null) untrackModel(x.device);
        if (x.deviceHit != null) x.deviceHit.remove();
        x.device = null;
        x.deviceHit = null;
        x.deviceAt = null;
    }

    /** 누구든 텔레포트기를 때리면 (3번) 부서짐 */
    @EventHandler(ignoreCancelled = true)
    public void onHitDevice(PrePlayerAttackEntityEvent event) {
        if (!(event.getAttacked() instanceof Interaction it)) return;
        for (Map.Entry<UUID, Extra> en : extras.entrySet()) {
            Extra x = en.getValue();
            if (x.deviceHit != it) continue;
            event.setCancelled(true);
            x.deviceHits++;
            Location at = it.getLocation();
            at.getWorld().spawnParticle(Particle.BLOCK, at.clone().add(0, 0.4, 0), 10, 0.2, 0.2, 0.2, 0, Material.GOLD_BLOCK.createBlockData());
            at.getWorld().playSound(at, Sound.BLOCK_METAL_HIT, 1.0f, 1.2f);
            if (x.deviceHits >= DEVICE_HITS.i()) {
                at.getWorld().playSound(at, Sound.BLOCK_ANVIL_BREAK, 1.0f, 1.4f);
                at.getWorld().spawnParticle(Particle.EXPLOSION, at.clone().add(0, 0.4, 0), 1, 0, 0, 0, 0);
                removeDevice(x);
                Player owner = plugin.getServer().getPlayer(en.getKey());
                if (owner != null) owner.sendActionBar(Component.text("텔레포트기가 부서졌습니다", NamedTextColor.RED));
            }
            return;
        }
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
        return switch (slot) {
            case 0 -> Component.text("쇼티 : " + x.shotAmmo + "/" + shotMax(player), x.shotAmmo > 0 ? NamedTextColor.WHITE : NamedTextColor.RED)
                    .append(sep).append(Component.text(Cool.format(shotReloadLeft(player, x)) + "s", NamedTextColor.GRAY));
            case 1 -> Component.text("헤드헌터 : " + x.pistolAmmo + "/" + pistolMax(player), x.pistolAmmo > 0 ? NamedTextColor.WHITE : NamedTextColor.RED)
                    .append(sep).append(Component.text(Cool.format(pistolChargeLeft(x)) + "s", NamedTextColor.GRAY));
            case 2 -> {
                if (x.rifleActive) {
                    yield Component.text("역작 : " + x.rifleAmmo + "/" + rifleMax(player), NamedTextColor.GOLD)
                            .append(sep).append(Component.text("Q. 비활성화", NamedTextColor.GRAY));
                }
                double cd = manager.get(player, Cool.AC);
                yield cd > 0 ? Component.text("역작 : " + Cool.format(cd) + "s", NamedTextColor.GRAY)
                        : Component.text("역작 : 좌클릭·우클릭 = 활성화", NamedTextColor.WHITE);
            }
            case 3 -> {
                double cd = manager.get(player, Cool.AB);
                String state = x.device == null ? "좌클릭 = 설치"
                        : x.deviceAt != null && x.deviceAt.getWorld().equals(player.getWorld()) && x.deviceAt.distance(player.getLocation()) <= DEVICE_RANGE.d()
                        ? "설치됨 · F = 순간이동 · 우클릭 = 회수" : "50m 밖 · 우클릭 = 회수";
                yield Component.text("텔레포트기 : " + state, NamedTextColor.WHITE)
                        .append(sep).append(Component.text(Cool.format(Math.max(0, cd)) + "s", NamedTextColor.GRAY));
            }
            default -> null;
        };
    }

    @Override
    protected Component idleBar(Player p) {
        AbilityManager m = plugin.getAbilityManager();
        double ab = m.get(p, Cool.AB), ac = m.get(p, Cool.AC);
        if (ab <= 0 && ac <= 0) return null;
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        Component bar = Component.empty();
        if (ab > 0) bar = bar.append(Component.text("텔레포트기 " + Cool.format(ab) + "s", NamedTextColor.GRAY));
        if (ac > 0) bar = (ab > 0 ? bar.append(sep) : bar).append(Component.text("역작 " + Cool.format(ac) + "s", NamedTextColor.GRAY));
        return bar;
    }

    // =========================================================================

    @Override
    public void clear(UUID uuid) {
        super.clear(uuid);
        Extra x = extras.remove(uuid);
        if (x != null) {
            removeDevice(x);
            removeHolo(x);
        }
    }

    /** 나가면 : 무장 끝 + 텔레포트기 사라짐 (탄·충전 값은 남김) */
    @Override
    public void onQuit(UUID uuid) {
        super.onQuit(uuid);
        Extra x = extras.get(uuid);
        if (x != null) {
            removeDevice(x);
            removeHolo(x);
        }
    }

    @Override
    public void onRejoin(Player player, long offlineMs) {
        Extra x = extras.get(player.getUniqueId());
        if (x == null) return;
        // 나가 있는 동안 충전 X (작업 규칙 12)
        x.shotLast += offlineMs;
        if (x.pistolNext != 0) x.pistolNext += offlineMs;
    }
}
