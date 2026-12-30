package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.GlideStab;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 104번 - 모모클래식 (2026-12-12, 사용자 기획)   [유틸: 앉기 + F] [공격: 우클릭 + F]
 *   [패시브] 흡수 : 평타 게이지가 다 찬 상태로 때리면 최대 체력 3% (최소 1), 기술을 쓰면 (맞든 안 맞든) 10% (최소 1) 흡수.
 *       유지 시간 = 8초 + 마법 4당 1초. 남은 시간이 그보다 길면 양만 늘고, 짧으면 그 시간으로 갱신. 양은 쌓임.
 *   [앉기 + F] 잠복 (쿨타임 11초, 끝난 뒤, cool_ab) : 땅속으로 (피해 X, 몹이 노리지 않음, 투명). 1인칭 그대로 걸어서 이동 (이동 속도 160%, 점프 X),
 *       F5 카메라 거리 +0.8. (2026-12-13 : 카메라 탑승 3인칭 → 직접 걷기로)
 *       지속 7초 + 마법 10당 1초. 2칸까지는 오르내림, 3칸 이상 = 벽. 땅이 없는 곳 (아래로 3칸 이상) 으로 가면 그 자리에서 나옴.
 *       내 주변 땅 블록이 들려 올라옴 — 가까울수록 높이, 나를 중심으로 바깥쪽으로 기울어짐 (모두에게 보임, 부드럽게 따라옴).
 *       땅이 아닌 블록 (유리 · 유리판 · 철창 · 울타리 · 담장 · 제작대 · 화로 · 상자 등 기능 블록) = 없는 블록으로 봄.
 *       [좌클릭] 그 자리에서 차지 (1.1초에 100%, 그 뒤 0.6초 더 버틸 수 있음 → 지나면 100% 로 자동으로 나옴), 한 번 더 좌클릭 = 나옴.
 *           20% 이하 = 1칸 뜨고 피해 X / 21% 이상 = 차지에 비례해 높이 뜨고, 8m 안 바닥에서 2m 안의 모두에게 공격력 110% × 차지율.
 *       [Q] 공격 없이 나옴. 시간이 끝나도 공격 없이 나옴.
 *       [우클릭] 1초 동안 잠복 속도의 150% 로 바라보는 쪽 (방향키를 누르고 있으면 그 쪽) 으로 빠르게 이동. 드릴 돌진과 쿨타임 공유 (cool_ac).
 *       잠복 중에는 아래 세 기술의 쿨타임이 90% 빨리 돎.
 *   [우클릭 + F] 고르기 (3초) :
 *       [좌클릭] 드릴 돌진 (쿨타임 16초, cool_ac) : 9m + 마법 7당 1m. 0.1초마다 닿은 대상에게 공격력 10% + 계속 밀고 감.
 *           이렇게 맞은 대상에게서 받는 피해 −80% (돌진이 끝나고 0.5초까지).
 *       [우클릭] 취소.
 *       [F] 지면 강타 (쿨타임 13초, cool_ps, 고르기 0.2초 뒤부터 — 실수 방지) : 땅에 있을 때만. 바닥을 따라 부채꼴 (한쪽 25도, 시작 폭 0.5m),
 *           초속 25m 로 10m + 마법 10당 1m, 높낮이 4칸까지 따라감. 공격력 75% + 1칸 띄움. 블록이 잠깐 들리는 연출.
 *       [Q] 무기 강화 (쿨타임 35초, cool_ut — 이 능력이 직접 줄임) : 10초 동안 좌클릭 모션 = 창 찌르기, 사거리 +50% (공통 GlideStab — 근접 무기 · 철퇴. 그 밖의 손 = 사거리만).
 *           무기를 바꾸면 · 앉기 + F 를 누르면 바로 끝. 강화 중에는 우클릭 + F X.
 */
public class Ability104_MomoClassic implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val HIT_ABSORB = Patch.of(104, "passive", "hit_absorb", 0.03, "평타 (게이지 다 참) 적중 = 최대 체력 3%");
    private static final Patch.Val SKILL_ABSORB = Patch.of(104, "passive", "skill_absorb", 0.10, "기술 사용 = 최대 체력 10%");
    private static final Patch.Val ABSORB_MIN = Patch.of(104, "passive", "absorb_min", 1, "최소 1");
    private static final Patch.Val ABSORB_SEC = Patch.of(104, "passive", "absorb_sec", 8, "흡수 유지 8초");
    private static final Patch.Val ABSORB_AP = Patch.of(104, "passive", "absorb_ap", 4, "+ 마법 4당 1초");
    private static final Patch.Val ATTACK_READY = Patch.of(104, "passive", "attack_ready", 0.9, "평타 게이지 90% 이상 = 다 찬 것 (46 과 같게) — 임의로 정한 값");
    private static final Patch.Val BURROW_COOLDOWN = Patch.of(104, "sit F", "burrow_cooldown", 11, "잠복 쿨타임 (끝난 뒤, cool_ab)");
    private static final Patch.Val BURROW_SEC = Patch.of(104, "sit F", "burrow_sec", 7, "잠복 7초");
    private static final Patch.Val BURROW_AP = Patch.of(104, "sit F", "burrow_ap", 10, "+ 마법 10당 1초");
    private static final Patch.Val BURROW_SPEED = Patch.of(104, "sit F", "burrow_speed", 1.6, "잠복 이동 속도 160%");
    private static final Patch.Val BURROW_STEP = Patch.ofInt(104, "sit F", "burrow_step", 2, "2칸까지 오르내림 (3칸 이상 = 벽)");
    private static final Patch.Val COOL_BOOST = Patch.of(104, "sit F", "cool_boost", 0.9, "잠복 중 드릴 · 강타 · 강화 쿨타임 90% 빨리");
    private static final Patch.Val CHARGE_MS = Patch.ofInt(104, "sit F charge", "charge_ms", 1100, "차지 100% 까지 1.1초");
    private static final Patch.Val CHARGE_GRACE_MS = Patch.ofInt(104, "sit F charge", "charge_grace_ms", 600, "100% 뒤 0.6초 더 버팀");
    private static final Patch.Val POP_MIN = Patch.of(104, "sit F charge", "pop_min", 0.2, "이 차지율 이하 = 피해 X, 1칸만 뜸");
    private static final Patch.Val POP_HEIGHT_MIN = Patch.of(104, "sit F charge", "pop_height_min", 1.0, "약하게 나올 때 1칸");
    private static final Patch.Val POP_HEIGHT_MAX = Patch.of(104, "sit F charge", "pop_height_max", 5.0, "100% 일 때 뜨는 높이 — 임의로 정한 값");
    private static final Patch.Val POP_RATIO = Patch.of(104, "sit F charge", "pop_ratio", 1.10, "공격력 110% × 차지율");
    private static final Patch.Val POP_RADIUS = Patch.of(104, "sit F charge", "pop_radius", 8, "8m 안");
    private static final Patch.Val POP_HEIGHT = Patch.of(104, "sit F charge", "pop_height", 2, "바닥에서 2m 안");
    private static final Patch.Val DASH_MULT = Patch.of(104, "sit F dash", "dash_mult", 1.5, "잠복 중 우클릭 = 잠복 속도 × 1.5");
    private static final Patch.Val DASH_TICKS = Patch.ofInt(104, "sit F dash", "dash_ticks", 20, "1초");
    private static final Patch.Val MENU_MS = Patch.ofInt(104, "right F", "menu_ms", 3000, "고르기 3초 — 임의로 정한 값");
    private static final Patch.Val SLAM_GUARD_MS = Patch.ofInt(104, "right F", "slam_guard_ms", 200, "F (지면 강타) 는 0.2초 뒤부터");
    private static final Patch.Val DRILL_COOLDOWN = Patch.of(104, "right F drill", "drill_cooldown", 16, "드릴 돌진 쿨타임 (cool_ac, 잠복 우클릭과 공유)");
    private static final Patch.Val DRILL_BASE = Patch.of(104, "right F drill", "drill_base", 9, "9m");
    private static final Patch.Val DRILL_AP = Patch.of(104, "right F drill", "drill_ap", 7, "+ 마법 7당 1m");
    private static final Patch.Val DRILL_SPEED = Patch.of(104, "right F drill", "drill_speed", 0.9, "블록/틱 (초속 18m) — 임의로 정한 값");
    private static final Patch.Val DRILL_RATIO = Patch.of(104, "right F drill", "drill_ratio", 0.10, "0.1초마다 공격력 10%");
    private static final Patch.Val DRILL_GAP_TICKS = Patch.ofInt(104, "right F drill", "drill_gap_ticks", 2, "0.1초마다");
    private static final Patch.Val DRILL_REACH = Patch.of(104, "right F drill", "drill_reach", 1.6, "앞쪽 닿는 거리 — 임의로 정한 값");
    private static final Patch.Val DRILL_GUARD = Patch.of(104, "right F drill", "drill_guard", 0.8, "맞은 대상에게서 받는 피해 −80%");
    private static final Patch.Val DRILL_GUARD_MS = Patch.ofInt(104, "right F drill", "drill_guard_ms", 500, "돌진 끝난 뒤 0.5초까지 — 임의로 정한 값");
    private static final Patch.Val SLAM_COOLDOWN = Patch.of(104, "right F slam", "slam_cooldown", 13, "지면 강타 쿨타임 (cool_ps)");
    private static final Patch.Val SLAM_BASE = Patch.of(104, "right F slam", "slam_base", 10, "10m");
    private static final Patch.Val SLAM_AP = Patch.of(104, "right F slam", "slam_ap", 10, "+ 마법 10당 1m");
    private static final Patch.Val SLAM_SPEED = Patch.of(104, "right F slam", "slam_speed", 1.25, "블록/틱 = 초속 25m");
    private static final Patch.Val SLAM_HALF_DEG = Patch.of(104, "right F slam", "slam_half_deg", 25, "한쪽 25도 (모두 50도)");
    private static final Patch.Val SLAM_START_W = Patch.of(104, "right F slam", "slam_start_w", 0.5, "시작 폭 0.5m");
    private static final Patch.Val SLAM_Y = Patch.ofInt(104, "right F slam", "slam_y", 4, "높낮이 4칸까지 따라감");
    private static final Patch.Val SLAM_RATIO = Patch.of(104, "right F slam", "slam_ratio", 0.75, "공격력 75%");
    private static final Patch.Val SLAM_LIFT = Patch.of(104, "right F slam", "slam_lift", 0.42, "1칸 띄움 (점프 속도)");
    private static final Patch.Val BUFF_COOLDOWN = Patch.of(104, "right F buff", "buff_cooldown", 35, "무기 강화 쿨타임 (cool_ut)");
    private static final Patch.Val BUFF_MS = Patch.ofInt(104, "right F buff", "buff_ms", 10_000, "무기 강화 10초 — 임의로 정한 값");
    private static final Patch.Val BUFF_REACH = Patch.of(104, "right F buff", "buff_reach", 0.5, "사거리 +50%");
    // ===== 여기까지 =====
    private static final long GUI_DROP_WINDOW_MS = 100;
    private static final int DRILL_STUCK_TICKS = 5;           // 드릴 : 이만큼 이어서 멈추면 벽 (+ 핑 50ms 당 1틱, 최대 6) — 임의로 정한 값
    private static final double CAMERA_PLUS = 0.8;            // 잠복 중 F5 카메라 거리 + (사용자)
    private static final double WALK_PER_ATTR = 2.158;        // 이동 속도 속성 0.1 = 틱당 0.2158 블록
    private static final double LIFT_R = 2.2;                 // 잠복 : 이 거리 안의 땅 블록이 들림 — 임의로 정한 값
    private static final float LIFT_UP = 0.42f;               // 가장 가까운 블록이 들리는 높이 — 임의로 정한 값
    private static final float LIFT_TILT = (float) Math.toRadians(20);   // 가장 많이 기우는 각도 — 임의로 정한 값
    private static final int LIFT_LERP = 3;                   // 모양이 바뀌는 데 걸리는 틱 (부드럽게)
    private static final int SLAM_BUMP_TICKS = 12;            // 강타 · 튀어나오기 때 들린 블록이 남는 시간 — 임의로 정한 값
    private static final float SLAM_BUMP_UP = 0.45f;
    private static final float BLOCK_SCALE = 0.96f;           // 원래 블록과 면이 겹쳐 깜빡이지 않게

    private static final class Burrow {
        World world;
        long endsAt;
        long chargeStart;           // 0 = 차지 안 함
        int dashLeft;
        Vector dashDir;
        Location lastOut;           // 마지막으로 땅 위에 있던 자리
        PotionEffect prevInvis;
        boolean wasCollidable;
        int ticks;
        final Map<Long, Lift> lifts = new HashMap<>();   // 지금 들려 있는 내 주변 블록
    }

    /** 잠복 중 내 주변에서 들린 블록 하나 (매 틱 높이 · 기울기를 다시 정함) */
    private static final class Lift {
        BlockDisplay display;
        float up, tilt, ax, az;
        boolean seen;
    }

    private static final class Drill {
        Vector dir;
        double left;
        int ticks;
        Vector lastPos;
        int still;                  // 거의 안 움직인 틱이 이어진 수
    }

    private static final class State {
        Burrow burrow;
        Drill drill;
        long menuAt;                // 0 = 고르기 X
        long buffUntil;
        int buffSlot = -1;
        double lastCharge;          // 직전 틱의 평타 게이지
        long lastHitGain;
        double absorbOurs;          // 이 능력이 준 흡수량 (남은 것)
        long absorbUntil;
        double boostAcc, utAcc;     // 쿨타임 0.1초 단위 나머지
        final Map<UUID, Long> guarded = new HashMap<>();   // 드릴에 맞은 대상 → 피해 감소 끝 시각
    }

    /** 잠깐 들렸다 내려가는 블록 (강타 · 튀어나오기 · 잠복이 끝난 뒤 내려가는 것) */
    private static final class Bump {
        BlockDisplay display;
        int age, life;
        float up;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final List<Bump> bumps = new ArrayList<>();
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();
    private final NamespacedKey absorbKey, reachKey, stepKey, camKey, burrowKey;

    public Ability104_MomoClassic(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.absorbKey = new NamespacedKey(plugin, "momo_absorb");
        this.reachKey = new NamespacedKey(plugin, "momo_reach");
        this.stepKey = new NamespacedKey(plugin, "momo_step");
        this.camKey = new NamespacedKey(plugin, "momo_cam");
        this.burrowKey = new NamespacedKey(plugin, "momo_burrow");
        PlayerSpeed.init(plugin);
        GlideStab.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 104;
    }

    @Override
    public String name() {
        return "모모클래식";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private AbilityManager m() {
        return plugin.getAbilityManager();
    }

    // =========================================================================
    // 패시브 : 흡수
    // =========================================================================

    private static double maxHp(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? 20 : a.getValue();
    }

    private void gainAbsorb(Player p, State s, double ratio) {
        double gain = Math.max(ABSORB_MIN.d(), maxHp(p) * ratio);
        long now = System.currentTimeMillis();
        long dur = Math.round((ABSORB_SEC.d() + Math.floor(StatBridge.getMagic(p) / ABSORB_AP.d())) * 1000);
        if (s.absorbOurs <= 0 || s.absorbUntil - now < dur) s.absorbUntil = now + dur;   // 남은 시간이 짧으면 갱신, 길면 양만
        s.absorbOurs += gain;
        setAbsorbCap(p, s.absorbOurs);
        p.setAbsorptionAmount(p.getAbsorptionAmount() + gain);
    }

    private void setAbsorbCap(Player p, double ours) {
        AttributeInstance cap = p.getAttribute(Attribute.MAX_ABSORPTION);
        if (cap == null) return;
        cap.removeModifier(absorbKey);
        if (ours > 0) cap.addTransientModifier(new AttributeModifier(absorbKey, ours, AttributeModifier.Operation.ADD_NUMBER));
    }

    private void endAbsorb(Player p, State s) {
        if (s.absorbOurs <= 0 && s.absorbUntil == 0) return;
        double ours = s.absorbOurs;
        s.absorbOurs = 0;
        s.absorbUntil = 0;
        setAbsorbCap(p, 0);
        AttributeInstance cap = p.getAttribute(Attribute.MAX_ABSORPTION);
        double left = Math.max(0, p.getAbsorptionAmount() - ours);
        if (cap != null) left = Math.min(left, cap.getValue());
        p.setAbsorptionAmount(left);
    }

    /** 평타 게이지가 다 찬 상태로 때리면 3% */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMelee(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (AbilityUtil.isDealingAbilityDamage() || !owns(p)) return;
        State s = state(p);
        if (s.lastCharge < ATTACK_READY.d()) return;
        long tick = p.getWorld().getGameTime();
        if (s.lastHitGain == tick) return;                   // 한 번 휘두름에 한 번
        s.lastHitGain = tick;
        gainAbsorb(p, s, HIT_ABSORB.d());
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        long now = System.currentTimeMillis();
        if (s.burrow != null || s.drill != null) return true;
        if (s.menuAt != 0) {                                 // 고르기 중 F = 지면 강타 (0.2초 뒤부터)
            if (now - s.menuAt < SLAM_GUARD_MS.l()) return true;
            if (!manager.isReady(player, Cool.PS)) {
                manager.coolSound(player);
                return true;
            }
            if (!player.isOnGround()) {
                manager.flashError(player, "땅에 있을 때만 쓸 수 있습니다");
                return true;
            }
            s.menuAt = 0;
            slam(player, s);
            return true;
        }
        if (AbilityUtil.isAttackCombo(manager, player)) {     // 우클릭 + F = 고르기
            if (s.buffUntil > now) {
                manager.flashError(player, "무기 강화 중에는 쓸 수 없습니다");
                return true;
            }
            s.menuAt = now;
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.4f);
            manager.showActionBar(player);
            return true;
        }
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (s.buffUntil > now) endBuff(player, s);           // 앉기 + F = 무기 강화 바로 끝
        if (!manager.isReady(player, Cool.AB)) {
            manager.coolSound(player);
            return true;
        }
        startBurrow(player, s);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return false;
        Burrow b = s.burrow;
        if (b != null) {
            if (b.chargeStart == 0) {
                b.chargeStart = System.currentTimeMillis();
                b.dashLeft = 0;
                PlayerSpeed.lock(player, "momo_charge");   // 차지 중에는 그 자리
                player.setVelocity(new Vector(0, Math.min(0, player.getVelocity().getY()), 0));
                player.playSound(player.getLocation(), Sound.BLOCK_ROOTED_DIRT_BREAK, 1f, 0.6f);
            } else {
                emerge(player, s, chargeOf(b));
            }
            return true;
        }
        if (s.menuAt != 0) {                                 // 고르기 중 좌클릭 = 드릴 돌진
            if (!manager.isReady(player, Cool.AC)) {
                manager.coolSound(player);
                return true;
            }
            s.menuAt = 0;
            startDrill(player, s);
            return true;
        }
        return false;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return false;
        Burrow b = s.burrow;
        if (b != null) {                                     // 잠복 중 우클릭 = 1초 빠른 이동 (드릴과 쿨타임 공유)
            if (!manager.isFreshRightClick(player) || b.dashLeft > 0 || b.chargeStart != 0) return true;
            if (!manager.isReady(player, Cool.AC)) {
                manager.coolSound(player);
                return true;
            }
            Vector dir = inputDir(player);
            if (dir == null) dir = AbilityUtil.horizontalForward(player);
            b.dashDir = dir;
            b.dashLeft = DASH_TICKS.i();
            manager.setCooldown(player, Cool.AC, DRILL_COOLDOWN.d());
            gainAbsorb(player, s, SKILL_ABSORB.d());
            player.getWorld().playSound(player.getLocation(), Sound.BLOCK_GRAVEL_BREAK, 1f, 0.7f);
            return true;
        }
        if (s.menuAt != 0 && manager.isFreshRightClick(player)) {   // 고르기 중 새로 누른 우클릭 = 취소
            s.menuAt = 0;
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.5f, 0.8f);
            manager.showActionBar(player);
            return true;
        }
        return false;
    }

    /** Q : 잠복 중 = 그냥 나옴 / 고르기 중 = 무기 강화 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || (s.burrow == null && s.menuAt == 0)) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        event.setCancelled(true);
        if (s.burrow != null) {
            emerge(p, s, -1);
            return;
        }
        if (!m().isReady(p, Cool.UT)) {
            m().coolSound(p);
            return;
        }
        s.menuAt = 0;
        startBuff(p, s);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvClick(InventoryClickEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvDrag(InventoryDragEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCreative(InventoryCreativeEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    /** 방향키 방향 (수평, 시선 기준). 안 누르면 null */
    private static Vector inputDir(Player p) {
        Input in = p.getCurrentInput();
        double f = (in.isForward() ? 1 : 0) - (in.isBackward() ? 1 : 0);
        double r = (in.isRight() ? 1 : 0) - (in.isLeft() ? 1 : 0);
        if (f == 0 && r == 0) return null;
        Vector fw = AbilityUtil.horizontalForward(p);
        Vector rt = new Vector(-fw.getZ(), 0, fw.getX());
        Vector d = fw.multiply(f).add(rt.multiply(r));
        return d.lengthSquared() < 1e-6 ? null : d.normalize();
    }

    // =========================================================================
    // 땅 규칙
    // =========================================================================

    private static final Set<Material> NOT_GROUND = Set.of(Material.IRON_BARS, Material.CRAFTING_TABLE, Material.CARTOGRAPHY_TABLE,
            Material.FLETCHING_TABLE, Material.SMITHING_TABLE, Material.STONECUTTER, Material.LOOM, Material.GRINDSTONE,
            Material.ANVIL, Material.CHIPPED_ANVIL, Material.DAMAGED_ANVIL, Material.SCAFFOLDING);

    /** 땅으로 보는 블록 (단단하고, 유리 · 철창 · 울타리 · 담장 · 기능 블록이 아닌 것) */
    private static boolean isGround(Block b) {
        Material m = b.getType();
        if (!m.isSolid()) return false;
        if (NOT_GROUND.contains(m) || m.name().contains("GLASS") || m.name().contains("COPPER_BARS")) return false;
        if (Tag.FENCES.isTagged(m) || Tag.FENCE_GATES.isTagged(m) || Tag.WALLS.isTagged(m)) return false;
        return !(b.getState(false) instanceof org.bukkit.block.TileState);   // 상자 · 화로 · 표지판 등
    }

    /**
     * x, z 에서 지금 높이 y 근처의 땅 겉 (발 높이).
     * 위로 BURROW_STEP 칸 넘게 막혀 있으면 WALL, 아래로 BURROW_STEP 칸 안에 땅이 없으면 NaN
     */
    private static final double WALL = Double.POSITIVE_INFINITY;

    private static double surfaceAt(World w, double x, double z, int y) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int step = BURROW_STEP.i();
        if (!w.isChunkLoaded(bx >> 4, bz >> 4)) return WALL;
        if (isGround(w.getBlockAt(bx, y + step, bz))) return WALL;   // 3칸 이상 = 벽
        for (int dy = step; dy >= -step; dy--) {
            int fy = y + dy;
            if (isGround(w.getBlockAt(bx, fy - 1, bz)) && !isGround(w.getBlockAt(bx, fy, bz))) return fy;
        }
        return Double.NaN;
    }

    // =========================================================================
    // 앉기 + F : 잠복
    // =========================================================================

    private void startBurrow(Player p, State s) {
        Location me = p.getLocation();
        World w = me.getWorld();
        if (!p.isOnGround() || !onGround(p)) {
            m().flashError(p, "땅 위에서만 잠복할 수 있습니다");
            return;
        }
        s.menuAt = 0;
        Burrow b = new Burrow();
        b.world = w;
        b.lastOut = me.clone();
        b.endsAt = System.currentTimeMillis()
                + Math.round((BURROW_SEC.d() + Math.floor(StatBridge.getMagic(p) / BURROW_AP.d())) * 1000);
        b.prevInvis = p.getPotionEffect(PotionEffectType.INVISIBILITY);
        b.wasCollidable = p.isCollidable();
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        p.getPersistentDataContainer().set(burrowKey, PersistentDataType.BYTE, (byte) 1);   // 서버가 튕겨도 접속 때 투명을 풀기 위한 표시
        p.setCollidable(false);
        hideGear(p);
        PlayerSpeed.set(p, "momo_burrow", BURROW_SPEED.d(), 1, true);   // 160%, 점프 X (시야는 그대로)
        setMod(p, Attribute.STEP_HEIGHT, stepKey, BURROW_STEP.i() - 0.4);   // 기본 0.6 → 2칸까지 걸어 오름
        setMod(p, Attribute.CAMERA_DISTANCE, camKey, CAMERA_PLUS);
        s.burrow = b;
        for (Entity e : w.getNearbyEntities(me, 48, 48, 48)) {   // 땅속 = 몹이 놓침
            if (e instanceof Mob mob && mob.getTarget() == p) mob.setTarget(null);
        }
        gainAbsorb(p, s, SKILL_ABSORB.d());
        w.playSound(me, Sound.BLOCK_ROOTED_DIRT_BREAK, 1f, 0.8f);
        w.spawnParticle(Particle.BLOCK, me.clone().add(0, 0.2, 0), 30, 0.4, 0.1, 0.4, 0, groundData(p));
        m().showActionBar(p);
    }

    private static void setMod(Player p, Attribute attr, NamespacedKey key, double amount) {
        AttributeInstance a = p.getAttribute(attr);
        if (a == null) return;
        a.removeModifier(key);
        if (amount != 0) a.addTransientModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.ADD_NUMBER));
    }

    /** 발밑 (몸 네 귀퉁이) 중 하나라도 땅 블록 위에 서 있는지 */
    private static boolean onGround(Player p) {
        BoundingBox box = p.getBoundingBox();
        World w = p.getWorld();
        int y = (int) Math.floor(box.getMinY() - 0.05);
        double[] xs = {box.getMinX() + 0.01, box.getMaxX() - 0.01}, zs = {box.getMinZ() + 0.01, box.getMaxZ() - 0.01};
        for (double x : xs) {
            for (double z : zs) {
                if (isGround(w.getBlockAt((int) Math.floor(x), y, (int) Math.floor(z)))) return true;
            }
        }
        return false;
    }

    private static double chargeOf(Burrow b) {
        if (b.chargeStart == 0) return 0;
        return Math.min(1, (System.currentTimeMillis() - b.chargeStart) / (double) CHARGE_MS.l());
    }

    private void tickBurrow(Player p, State s, Burrow b) {
        long now = System.currentTimeMillis();
        b.ticks++;
        if (b.chargeStart != 0 && now - b.chargeStart >= CHARGE_MS.l() + CHARGE_GRACE_MS.l()) {
            emerge(p, s, 1.0);                               // 0.6초 더 버티다 자동으로 나옴
            return;
        }
        if (now >= b.endsAt) {
            emerge(p, s, b.chargeStart != 0 ? chargeOf(b) : -1);
            return;
        }
        Location loc = p.getLocation();
        if (p.getWorld() != b.world) {
            emerge(p, s, -1);
            return;
        }
        // 땅이 없는 곳 (아래로 BURROW_STEP 칸 안에 땅 X) = 그 자리에서 나옴
        boolean standing = onGround(p);
        if (!standing && Double.isNaN(surfaceAt(b.world, loc.getX(), loc.getZ(), (int) Math.floor(loc.getY() + 0.01)))) {
            emerge(p, s, -1);
            return;
        }
        if (standing && p.isOnGround()) b.lastOut = loc.clone();
        // 우클릭 돌진 : 1초 동안 그 방향으로 밀어 줌
        if (b.dashLeft > 0 && b.chargeStart == 0) {
            b.dashLeft--;
            AttributeInstance ms = p.getAttribute(Attribute.MOVEMENT_SPEED);
            double speed = (ms == null ? 0.1 * BURROW_SPEED.d() : ms.getValue()) * WALK_PER_ATTR * DASH_MULT.d();
            Vector v = b.dashDir.clone().multiply(speed);
            v.setY(Math.min(0, p.getVelocity().getY()));
            p.setVelocity(v);
        }
        p.setFallDistance(0);
        updateLifts(p, b);
        Vector vel = p.getVelocity().setY(0);
        if (vel.lengthSquared() > 0.003 && b.ticks % 3 == 0) {
            b.world.spawnParticle(Particle.BLOCK, loc.getX(), loc.getY() + 0.2, loc.getZ(), 5, 0.4, 0.1, 0.4, 0, groundData(p));
            if (b.ticks % 6 == 0) b.world.playSound(loc, Sound.BLOCK_ROOTED_DIRT_STEP, 0.7f, 0.7f);
        }
        if (b.chargeStart != 0 && b.ticks % 3 == 0) {
            double c = chargeOf(b);
            b.world.spawnParticle(Particle.BLOCK, loc.getX(), loc.getY() + 0.1, loc.getZ(), 6, 0.3 + c * 0.5, 0.05, 0.3 + c * 0.5, 0,
                    groundData(p));
            p.playSound(loc, Sound.BLOCK_GRAVEL_STEP, 0.6f, 0.6f + (float) c);
        }
        if (b.ticks % 5 == 0) hideGear(p);
    }

    private static BlockData groundData(Player p) {
        Location l = p.getLocation();
        Block g = p.getWorld().getBlockAt(l.getBlockX(), (int) Math.floor(l.getY() - 0.05), l.getBlockZ());
        return g.getType().isAir() ? Material.DIRT.createBlockData() : g.getBlockData();
    }

    private static long cellKey(int bx, int by, int bz) {
        return ((long) bx << 38) ^ ((long) (by & 0xFFF) << 26) ^ (bz & 0x3FFFFFFL);
    }

    /**
     * 내 주변 땅 블록이 들림 : 가까울수록 높이, 나를 중심으로 바깥쪽으로 기울어짐 (내 쪽 모서리가 위로).
     * 블록마다 디스플레이 하나를 계속 쓰고 보간으로 부드럽게 바꿈. 범위를 벗어나면 내려가며 사라짐
     */
    private void updateLifts(Player p, Burrow b) {
        Location loc = p.getLocation();
        double px = loc.getX(), pz = loc.getZ();
        int py = (int) Math.floor(loc.getY() + 0.01);
        int r = (int) Math.ceil(LIFT_R);
        for (Lift l : b.lifts.values()) l.seen = false;
        for (int bx = (int) Math.floor(px) - r; bx <= (int) Math.floor(px) + r; bx++) {
            for (int bz = (int) Math.floor(pz) - r; bz <= (int) Math.floor(pz) + r; bz++) {
                double dx = bx + 0.5 - px, dz = bz + 0.5 - pz;
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist >= LIFT_R) continue;
                double surf = surfaceAt(b.world, bx + 0.5, bz + 0.5, py);
                if (Double.isNaN(surf) || surf == WALL) continue;
                int by = (int) surf - 1;
                long key = cellKey(bx, by, bz);
                Lift l = b.lifts.get(key);
                if (l == null) {
                    BlockDisplay d = spawnBlock(b.world, bx, by, bz, LIFT_LERP);
                    if (d == null) continue;
                    l = new Lift();
                    l.display = d;
                    b.lifts.put(key, l);
                }
                l.seen = true;
                double k = 1 - dist / LIFT_R;                 // 1 (바로 밑) → 0 (끝)
                float up = (float) (LIFT_UP * k * k * (3 - 2 * k)) + 0.03f;
                float tilt = dist < 0.35 ? 0 : (float) (LIFT_TILT * Math.sin(Math.PI * Math.min(1, dist / LIFT_R)));
                float ax = dist < 0.35 ? 0 : (float) (dz / dist), az = dist < 0.35 ? 0 : (float) (-dx / dist);
                if (Math.abs(up - l.up) < 0.01 && Math.abs(tilt - l.tilt) < 0.01 && Math.abs(ax - l.ax) + Math.abs(az - l.az) < 0.03) continue;
                l.up = up;
                l.tilt = tilt;
                l.ax = ax;
                l.az = az;
                shape(l.display, up, tilt, ax, az, LIFT_LERP);
            }
        }
        Iterator<Lift> it = b.lifts.values().iterator();
        while (it.hasNext()) {
            Lift l = it.next();
            if (l.seen) continue;
            it.remove();
            lower(l.display);
        }
    }

    /** 들렸던 블록을 내리면서 없앰 */
    private void lower(BlockDisplay d) {
        shape(d, 0, 0, 0, 0, 4);
        Bump bp = new Bump();
        bp.display = d;
        bp.age = 2;                                          // 다시 올리지 않음
        bp.life = 6;
        bumps.add(bp);
    }

    private void endLifts(Burrow b) {
        for (Lift l : b.lifts.values()) lower(l.display);
        b.lifts.clear();
    }

    /** 블록 모양 디스플레이 (원래 블록 자리, 평평하게). 밝기 = 그 블록 위 칸의 빛 (블록 안이라 어두워지는 것 방지) */
    private static BlockDisplay spawnBlock(World w, int bx, int by, int bz, int lerp) {
        Block g = w.getBlockAt(bx, by, bz);
        if (g.getType().isAir()) return null;
        BlockData data = g.getBlockData();
        Block above = g.getRelative(BlockFace.UP);
        Display.Brightness light = new Display.Brightness(above.getLightFromBlocks(), above.getLightFromSky());
        return w.spawn(new Location(w, bx, by, bz), BlockDisplay.class, e -> {
            e.setBlock(data);
            e.setPersistent(false);
            e.setBrightness(light);
            e.setInterpolationDuration(lerp);
            e.setTransformation(transform(0, 0, 0, 0));
        });
    }

    /** 높이 up, 축 (ax, 0, az) 둘레로 tilt 만큼 기울임 (바닥 가운데 기준) */
    private static Transformation transform(float up, float tilt, float ax, float az) {
        Quaternionf q = tilt == 0 ? new Quaternionf() : new Quaternionf().rotateAxis(tilt, ax, 0, az);
        Vector3f c = q.transform(new Vector3f(0.5f * BLOCK_SCALE, 0, 0.5f * BLOCK_SCALE));
        return new Transformation(new Vector3f(0.5f - c.x, up - c.y, 0.5f - c.z), q,
                new Vector3f(BLOCK_SCALE, 1f, BLOCK_SCALE), new Quaternionf());
    }

    private static void shape(BlockDisplay d, float up, float tilt, float ax, float az, int lerp) {
        d.setInterpolationDuration(lerp);
        d.setInterpolationDelay(0);
        d.setTransformation(transform(up, tilt, ax, az));
    }

    /** 잠깐 솟았다 내려가는 블록 (강타 · 튀어나오기). 나온 다음 틱에 올라감 (보간이 먹게) */
    private void spawnBump(World w, int bx, int by, int bz, float up, int ticks) {
        BlockDisplay d = spawnBlock(w, bx, by, bz, 2);
        if (d == null) return;
        Bump bp = new Bump();
        bp.display = d;
        bp.life = ticks;
        bp.up = up;
        bumps.add(bp);
    }

    /** 나옴. charge &lt; 0 = 공격 없이 (Q · 시간 끝 · 땅 끝) */
    private void emerge(Player p, State s, double charge) {
        Burrow b = s.burrow;
        if (b == null) return;
        BlockData ground = groundData(p);
        endBurrowState(p, s, b);
        Location out = p.getLocation();
        if (!onGround(p) && b.lastOut != null && b.lastOut.getWorld() == out.getWorld()) {   // 땅 끝 = 마지막 땅 위 자리
            out = b.lastOut.clone();
            out.setYaw(p.getLocation().getYaw());
            out.setPitch(p.getLocation().getPitch());
            p.teleport(out);
        }
        p.setFallDistance(0);
        World w = out.getWorld();
        double height;
        if (charge < 0) height = 0.5;                        // 그냥 나옴 — 임의로 정한 높이
        else if (charge <= POP_MIN.d()) height = POP_HEIGHT_MIN.d();
        else height = POP_HEIGHT_MIN.d() + (POP_HEIGHT_MAX.d() - POP_HEIGHT_MIN.d()) * charge;
        double vy = Math.sqrt(2 * 0.08 * height) + 0.05;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && !p.isDead()) p.setVelocity(new Vector(0, vy, 0));
        });
        w.playSound(out, Sound.BLOCK_ROOTED_DIRT_BREAK, 1.2f, 0.7f);
        w.spawnParticle(Particle.BLOCK, out.clone().add(0, 0.3, 0), 40, 0.5, 0.3, 0.5, 0.1, ground);
        if (charge > POP_MIN.d()) popAttack(p, out, charge);
        m().setCooldown(p, Cool.AB, BURROW_COOLDOWN.d());   // 끝난 뒤부터
        m().showActionBar(p);
    }

    /** 잠복 상태만 되돌림 (투명 · 장비 · 속도 · 오르기 · 카메라 · 들린 블록) */
    private void endBurrowState(Player p, State s, Burrow b) {
        s.burrow = null;
        endLifts(b);
        if (p == null) return;
        PlayerSpeed.clear(p, "momo_burrow");
        PlayerSpeed.clear(p, "momo_charge");
        setMod(p, Attribute.STEP_HEIGHT, stepKey, 0);
        setMod(p, Attribute.CAMERA_DISTANCE, camKey, 0);
        p.setCollidable(b.wasCollidable);
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
        if (b.prevInvis != null) p.addPotionEffect(b.prevInvis);
        p.getPersistentDataContainer().remove(burrowKey);
        showGear(p);
    }

    /** 8m 안 바닥 이펙트 + 바닥에서 2m 안 모두에게 공격력 110% × 차지율 */
    private void popAttack(Player p, Location c, double charge) {
        World w = c.getWorld();
        double r = POP_RADIUS.d();
        double dmg = StatBridge.getAttackDamage(p) * POP_RATIO.d() * charge;
        w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.4f);
        w.playSound(c, Sound.BLOCK_ANVIL_LAND, 0.6f, 0.6f);
        int cy = (int) Math.floor(c.getY() + 0.01), ri = (int) Math.ceil(r);
        for (int bx = c.getBlockX() - ri; bx <= c.getBlockX() + ri; bx++) {   // 원 안 바닥 블록 모두, 가운데부터 바깥으로
            for (int bz = c.getBlockZ() - ri; bz <= c.getBlockZ() + ri; bz++) {
                double dx = bx + 0.5 - c.getX(), dz = bz + 0.5 - c.getZ();
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > r + 0.4) continue;
                double surf = surfaceAt(w, bx + 0.5, bz + 0.5, cy);
                if (Double.isNaN(surf) || surf == WALL) continue;
                int fx = bx, fz = bz, fy = (int) surf - 1;
                long delay = 1 + Math.round(dist / r * 8);
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> spawnBump(w, fx, fy, fz, SLAM_BUMP_UP, SLAM_BUMP_TICKS), delay);
            }
        }
        for (LivingEntity e : w.getNearbyLivingEntities(c, r, r, r)) {
            if (e == p || !AbilityUtil.canHit(p, e)) continue;
            double dx = e.getLocation().getX() - c.getX(), dz = e.getLocation().getZ() - c.getZ();
            if (dx * dx + dz * dz > r * r) continue;
            double surf = surfaceAt(w, e.getLocation().getX(), e.getLocation().getZ(), (int) Math.round(c.getY()));
            double ground = Double.isNaN(surf) || surf == WALL ? c.getY() : surf;
            double above = e.getLocation().getY() - ground;
            if (above < -1 || above > POP_HEIGHT.d()) continue;
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, dmg, p);
        }
    }

    // =========================================================================
    // 우클릭 + F → 좌클릭 : 드릴 돌진
    // =========================================================================

    private void startDrill(Player p, State s) {
        Drill d = new Drill();
        d.dir = AbilityUtil.horizontalForward(p);
        d.left = DRILL_BASE.d() + Math.floor(StatBridge.getMagic(p) / DRILL_AP.d());
        s.drill = d;
        m().setCooldown(p, Cool.AC, DRILL_COOLDOWN.d());
        gainAbsorb(p, s, SKILL_ABSORB.d());
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_2, 1f, 1.4f);
        spin(p, d);
        m().showActionBar(p);
    }

    /** 삼지창 회전 (급류) 모습만 (피해 0) — 남은 거리만큼 (2026-12-20) */
    private static void spin(Player p, Drill d) {
        p.startRiptideAttack((int) Math.ceil(d.left / DRILL_SPEED.d()) + 1, 0f, new ItemStack(Material.TRIDENT));
    }

    private static void endSpin(Player p) {
        if (p.isRiptiding()) p.startRiptideAttack(1, 0f, new ItemStack(Material.TRIDENT));   // 회전을 바로 끝냄
    }

    private void tickDrill(Player p, State s, Drill d) {
        d.ticks++;
        double speed = DRILL_SPEED.d();
        if (!p.isRiptiding() && d.left > speed) spin(p, d);      // 엔티티에 닿으면 회전이 풀림 → 다시
        Vector v = d.dir.clone().multiply(speed);
        v.setY(Math.min(0, p.getVelocity().getY()));
        p.setVelocity(v);
        p.setFallDistance(0);
        d.left -= speed;
        World w = p.getWorld();
        Location front = p.getLocation().add(0, 1, 0).add(d.dir.clone().multiply(0.8));
        w.spawnParticle(Particle.CRIT, front, 6, 0.25, 0.25, 0.25, 0.2);
        if (d.ticks % 4 == 0) w.playSound(front, Sound.BLOCK_GRINDSTONE_USE, 0.6f, 1.6f);
        if (d.ticks % DRILL_GAP_TICKS.i() == 0) {
            long guardUntil = System.currentTimeMillis() + Math.round(d.left / speed * 50) + DRILL_GUARD_MS.l();
            double dmg = StatBridge.getAttackDamage(p) * DRILL_RATIO.d();
            for (LivingEntity e : w.getNearbyLivingEntities(front, DRILL_REACH.d() + 1)) {
                if (e == p || !AbilityUtil.canHit(p, e)) continue;
                if (AbilityUtil.distanceToBody(front.toVector(), e) > DRILL_REACH.d()) continue;
                e.setNoDamageTicks(0);
                try (var look = DamageLook.special(p)) {
                    AbilityUtil.abilityDamage(e, dmg, p);
                }
                Cc.push(e, Cc.Type.KNOCKBACK, d.dir.clone().multiply(speed * 1.1).setY(0.1));   // 계속 밀고 감
                s.guarded.put(e.getUniqueId(), guardUntil);
            }
        }
        Vector now = p.getLocation().toVector();
        // 서버가 아는 위치는 패킷이 와야 바뀜 → 한두 틱 멈춘 것은 렉일 수 있으니, 이어서 멈춰 있을 때만 막힌 것으로 봄
        boolean still = d.lastPos != null && now.clone().subtract(d.lastPos).setY(0).length() < speed * 0.2;
        d.still = still ? d.still + 1 : 0;
        boolean stuck = d.still >= DRILL_STUCK_TICKS + Math.min(6, p.getPing() / 50);
        d.lastPos = now;
        if (d.left <= 0 || stuck) {                          // 다 갔거나 벽에 막힘
            s.drill = null;
            endSpin(p);
            p.setVelocity(d.dir.clone().multiply(0.2));
        }
    }

    /** 드릴에 맞은 대상에게서 받는 피해 −80% */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        if (s.burrow != null) {                              // 잠복 중 = 피해 X (공허 · /kill 은 그대로)
            EntityDamageEvent.DamageCause c = event.getCause();
            if (c != EntityDamageEvent.DamageCause.VOID && c != EntityDamageEvent.DamageCause.KILL) event.setCancelled(true);
            return;
        }
        if (!(event instanceof EntityDamageByEntityEvent by) || s.guarded.isEmpty()) return;
        Entity from = by.getDamager();
        if (from instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) from = shooter;
        Long until = s.guarded.get(from.getUniqueId());
        if (until != null && until >= System.currentTimeMillis()) event.setDamage(event.getDamage() * (1 - DRILL_GUARD.d()));
    }

    // =========================================================================
    // 우클릭 + F → F : 지면 강타
    // =========================================================================

    private void slam(Player p, State s) {
        m().setCooldown(p, Cool.PS, SLAM_COOLDOWN.d());
        gainAbsorb(p, s, SKILL_ABSORB.d());
        World w = p.getWorld();
        Location o = p.getLocation();
        Vector fw = AbilityUtil.horizontalForward(p);
        Vector side = new Vector(-fw.getZ(), 0, fw.getX());
        double range = SLAM_BASE.d() + Math.floor(StatBridge.getMagic(p) / SLAM_AP.d());
        double tan = Math.tan(Math.toRadians(SLAM_HALF_DEG.d()));
        double halfStart = SLAM_START_W.d() / 2;
        int oy = (int) Math.round(o.getY());
        double dmg = StatBridge.getAttackDamage(p) * SLAM_RATIO.d();
        Set<UUID> hit = new HashSet<>();
        Set<Long> lifted = new HashSet<>();
        w.playSound(o, Sound.ENTITY_IRON_GOLEM_ATTACK, 1f, 0.6f);
        w.playSound(o, Sound.BLOCK_ROOTED_DIRT_BREAK, 1f, 0.6f);
        p.swingMainHand();
        new BukkitRunnable() {
            double d = 0;

            @Override
            public void run() {
                if (!p.isOnline()) {
                    cancel();
                    return;
                }
                double from = d;
                d = Math.min(range, d + SLAM_SPEED.d());
                // 들리는 블록 : 이번 틱에 지나간 띠에 걸치는 칸 모두 (칸 가운데 기준 + 반 칸 여유 = 빠짐없이)
                double hwFar = halfStart + d * tan + 0.5;
                double minX = Math.min(o.getX() + fw.getX() * from, o.getX() + fw.getX() * d) - hwFar - 1;
                double maxX = Math.max(o.getX() + fw.getX() * from, o.getX() + fw.getX() * d) + hwFar + 1;
                double minZ = Math.min(o.getZ() + fw.getZ() * from, o.getZ() + fw.getZ() * d) - hwFar - 1;
                double maxZ = Math.max(o.getZ() + fw.getZ() * from, o.getZ() + fw.getZ() * d) + hwFar + 1;
                for (int bx = (int) Math.floor(minX); bx <= (int) Math.floor(maxX); bx++) {
                    for (int bz = (int) Math.floor(minZ); bz <= (int) Math.floor(maxZ); bz++) {
                        double rx = bx + 0.5 - o.getX(), rz = bz + 0.5 - o.getZ();
                        double along = rx * fw.getX() + rz * fw.getZ();
                        if (along > d + 0.3 || along < -0.5 || (from > 0 && along <= from + 0.3)) continue;
                        double lat = Math.abs(rx * side.getX() + rz * side.getZ());
                        if (lat > halfStart + Math.max(0, along) * tan + 0.5) continue;
                        if (!lifted.add(((long) bx << 32) ^ (bz & 0xFFFFFFFFL))) continue;
                        double gy = slamGround(w, bx + 0.5, bz + 0.5, oy);
                        if (Double.isNaN(gy)) continue;
                        int by = (int) gy - 1;
                        spawnBump(w, bx, by, bz, SLAM_BUMP_UP, SLAM_BUMP_TICKS);
                        if (((bx ^ bz) & 1) == 0)
                            w.spawnParticle(Particle.BLOCK, bx + 0.5, gy + 0.1, bz + 0.5, 2, 0.3, 0.05, 0.3, 0, w.getBlockAt(bx, by, bz).getBlockData());
                    }
                }
                // 맞기 : 부채꼴 안, 이번 띠, 바닥 근처
                for (LivingEntity e : w.getNearbyLivingEntities(o, range + 2, SLAM_Y.d() + 3, range + 2)) {
                    if (e == p || hit.contains(e.getUniqueId()) || !AbilityUtil.canHit(p, e)) continue;
                    Vector rel = e.getLocation().toVector().subtract(o.toVector());
                    double along = rel.getX() * fw.getX() + rel.getZ() * fw.getZ();
                    if (along < from - 0.6 || along > d + 0.6) continue;
                    double lat = Math.abs(rel.getX() * side.getX() + rel.getZ() * side.getZ());
                    if (lat > halfStart + Math.max(0, along) * tan + e.getWidth() / 2) continue;
                    double gy = slamGround(w, e.getLocation().getX(), e.getLocation().getZ(), oy);
                    double ground = Double.isNaN(gy) ? o.getY() : gy;
                    double above = e.getLocation().getY() - ground;
                    if (above < -1 || above > 2) continue;
                    hit.add(e.getUniqueId());
                    e.setNoDamageTicks(0);
                    AbilityUtil.abilityDamage(e, dmg, p);
                    Cc.push(e, Cc.Type.LAUNCH, new Vector(0, SLAM_LIFT.d(), 0));
                }
                if (d >= range) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
        m().showActionBar(p);
    }

    /** 지면 강타가 따라가는 바닥 (시작 높이에서 위아래 4칸 안, 단단한 블록 위) */
    private static double slamGround(World w, double x, double z, int oy) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        if (!w.isChunkLoaded(bx >> 4, bz >> 4)) return Double.NaN;
        int range = SLAM_Y.i();
        for (int dy = range; dy >= -range; dy--) {
            int fy = oy + dy;
            Block below = w.getBlockAt(bx, fy - 1, bz), at = w.getBlockAt(bx, fy, bz);
            if (below.getType().isSolid() && !at.getType().isSolid()) return fy;
        }
        return Double.NaN;
    }

    // =========================================================================
    // 우클릭 + F → Q : 무기 강화
    // =========================================================================

    private void startBuff(Player p, State s) {
        m().setCooldown(p, Cool.UT, BUFF_COOLDOWN.d());
        gainAbsorb(p, s, SKILL_ABSORB.d());
        s.buffUntil = System.currentTimeMillis() + BUFF_MS.l();
        s.buffSlot = p.getInventory().getHeldItemSlot();
        tickBuff(p, s);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1f, 1.2f);
        p.getWorld().spawnParticle(Particle.ENCHANTED_HIT, p.getLocation().add(0, 1, 0), 20, 0.4, 0.5, 0.4, 0.1);
        m().showActionBar(p);
    }

    private void endBuff(Player p, State s) {
        if (s.buffUntil == 0) return;
        s.buffUntil = 0;
        s.buffSlot = -1;
        setReach(p, false);                                  // 창 찌르기 부품은 GlideStab 이 다음 틱에 떼어 냄
        m().showActionBar(p);
    }

    /**
     * 강화 중 매 틱 : 근접 무기 · 철퇴 = 공통 GlideStab (같은 재질 창의 찌르기 모션 + 사거리 ×1.5) 을 부름.
     * 그 밖의 손 = 상호작용 사거리 +50% 만.
     * (2026-12-13 : 예전에는 ATTACK_ANIMATION 이 "없을 때만" 붙였는데, 26.x 는 모든 아이템이 기본값으로 이 부품을
     *  갖고 있어서 hasData 가 늘 참 → 한 번도 안 붙었음. GlideStab 은 isDataOverridden 으로 봄)
     */
    private void tickBuff(Player p, State s) {
        ItemStack held = p.getInventory().getItemInMainHand();
        boolean stab = GlideStab.stabbable(held);
        setReach(p, !stab);
        if (stab) GlideStab.want(p);
    }

    private void setReach(Player p, boolean on) {
        AttributeInstance reach = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        if (reach == null) return;
        boolean has = reach.getModifiers().stream().anyMatch(m -> m.getKey().equals(reachKey));
        if (has == on) return;
        reach.removeModifier(reachKey);
        if (on) reach.addTransientModifier(new AttributeModifier(reachKey, BUFF_REACH.d(), AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    /** 무기를 바꾸면 무기 강화 바로 끝 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null && s.buffUntil != 0) endBuff(event.getPlayer(), s);
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    private void tick() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, State>> it = states.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, State> en = it.next();
            State s = en.getValue();
            Player p = plugin.getServer().getPlayer(en.getKey());
            if (p == null || !owns(p) || p.isDead()) continue;
            s.lastCharge = p.getAttackCooldown();
            AbilityManager m = m();
            // 흡수 : 깎인 만큼 줄이고, 시간이 다 되면 남은 것 제거
            if (s.absorbOurs > 0) {
                if (p.getAbsorptionAmount() < s.absorbOurs) {
                    s.absorbOurs = p.getAbsorptionAmount();
                    setAbsorbCap(p, s.absorbOurs);
                }
                if (now >= s.absorbUntil || s.absorbOurs <= 0) endAbsorb(p, s);
            }
            // 쿨타임 : 무기 강화 (UT 는 자동으로 안 줆) + 잠복 중 드릴 · 강타 · 강화 90% 빨리
            s.utAcc += 0.5;                                  // 1틱 = 0.05초 = 0.1초 칸의 절반
            if (s.burrow != null) s.boostAcc += 0.5 * COOL_BOOST.d();
            int ut = (int) s.utAcc, boost = (int) s.boostAcc;
            s.utAcc -= ut;
            s.boostAcc -= boost;
            if (ut + boost > 0 && m.get(p, Cool.UT) > 0) m.set(p, Cool.UT, Math.max(0, m.get(p, Cool.UT) - (ut + boost) / 10.0));
            if (boost > 0) {
                for (Cool c : new Cool[]{Cool.AC, Cool.PS}) {
                    if (m.get(p, c) > 0) m.set(p, c, Math.max(0, m.get(p, c) - boost / 10.0));
                }
            }
            if (s.menuAt != 0 && now - s.menuAt > MENU_MS.l()) s.menuAt = 0;
            if (s.buffUntil != 0 && (now >= s.buffUntil || p.getInventory().getHeldItemSlot() != s.buffSlot)) endBuff(p, s);
            if (s.buffUntil != 0) tickBuff(p, s);
            if (s.burrow != null) tickBurrow(p, s, s.burrow);
            if (s.drill != null) tickDrill(p, s, s.drill);
            s.guarded.values().removeIf(t -> t < now);
            if (s.burrow != null || s.drill != null || s.menuAt != 0 || s.buffUntil != 0) m.showActionBar(p);
        }
        Iterator<Bump> bi = bumps.iterator();
        while (bi.hasNext()) {
            Bump b = bi.next();
            b.age++;
            if (b.age == 1) shape(b.display, b.up, 0, 0, 0, 2);              // 솟음
            else if (b.age == b.life - 4) shape(b.display, 0, 0, 0, 0, 4);  // 내려감
            if (b.age < b.life) continue;
            b.display.remove();
            bi.remove();
        }
    }

    // =========================================================================
    // 잠복 : 몹이 노리지 않음 · 장비 숨김
    // =========================================================================

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (!(event.getTarget() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.burrow != null) event.setCancelled(true);
    }

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};

    private static void hideGear(Player p) {
        Map<EquipmentSlot, ItemStack> air = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : SLOTS) air.put(slot, new ItemStack(Material.AIR));
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, air);
        }
    }

    private static void showGear(Player p) {
        Map<EquipmentSlot, ItemStack> real = new EnumMap<>(EquipmentSlot.class);
        EntityEquipment eq = p.getEquipment();
        for (EquipmentSlot slot : SLOTS) {
            ItemStack it = eq.getItem(slot);
            real.put(slot, it == null ? new ItemStack(Material.AIR) : it);
        }
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, real);
        }
    }

    // =========================================================================
    // 끝내기
    // =========================================================================

    /** 진행 중인 것 모두 끝 (쿨타임은 그대로) */
    private void stopAll(Player p, State s) {
        s.menuAt = 0;
        if (s.drill != null) endSpin(p);
        s.drill = null;
        Burrow b = s.burrow;
        if (b != null) {
            endBurrowState(p, s, b);
            if (p != null) m().setCooldown(p, Cool.AB, BURROW_COOLDOWN.d());   // 퇴장 · 경직 · 사망으로 끊겨도 쿨타임 (능력을 바꿀 때는 reset 이 바로 0 으로)
        }
        if (p != null) {
            endBuff(p, s);
            endAbsorb(p, s);
        }
    }

    /** 잠복 · 강화 중에 서버가 튕겨서 저장된 채 남은 효과 정리 */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        if (p.getPersistentDataContainer().has(burrowKey)) {
            p.getPersistentDataContainer().remove(burrowKey);
            p.removePotionEffect(PotionEffectType.INVISIBILITY);
            p.setCollidable(true);
        }
        setMod(p, Attribute.STEP_HEIGHT, stepKey, 0);
        setMod(p, Attribute.CAMERA_DISTANCE, camKey, 0);
        setMod(p, Attribute.ENTITY_INTERACTION_RANGE, reachKey, 0);
        setMod(p, Attribute.MAX_ABSORPTION, absorbKey, 0);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        State s = states.get(p.getUniqueId());
        if (s != null) stopAll(p, s);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) stopAll(plugin.getServer().getPlayer(en.getKey()), en.getValue());
        for (Bump b : bumps) if (b.display != null) b.display.remove();
        bumps.clear();
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = state(player);                             // 평타 게이지 기록용으로 상태를 만들어 둠
        if (manager.get(player, Cool.AB) > 0 || manager.get(player, Cool.AC) > 0 || manager.get(player, Cool.PS) > 0
                || manager.get(player, Cool.UT) > 0 || s.burrow != null || s.menuAt != 0 || s.buffUntil != 0) {
            manager.showActionBar(player);
        }
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        long now = System.currentTimeMillis();
        List<Component> parts = new ArrayList<>();
        if (s != null && s.burrow != null) {
            Burrow b = s.burrow;
            String head = "잠복 " + String.format("%.1f", Math.max(0, b.endsAt - now) / 1000.0) + "s";
            if (b.chargeStart != 0) head += " · 차지 " + Math.round(chargeOf(b) * 100) + "% (좌클릭 나오기)";
            else head += " · 좌클릭 차지 · 우클릭 돌진 · Q 나오기";
            parts.add(Component.text(head, NamedTextColor.GOLD));
        } else if (s != null && s.menuAt != 0) {
            parts.add(Component.text("좌클릭 드릴 · F 강타 · Q 강화 · 우클릭 취소", NamedTextColor.WHITE));
        }
        if (s != null && s.buffUntil > now) parts.add(Component.text("강화 " + String.format("%.1f", (s.buffUntil - now) / 1000.0) + "s", NamedTextColor.GOLD));
        addCool(parts, manager, player, Cool.AB, "잠복");
        addCool(parts, manager, player, Cool.AC, "드릴");
        addCool(parts, manager, player, Cool.PS, "강타");
        addCool(parts, manager, player, Cool.UT, "강화");
        if (parts.isEmpty()) return null;
        Component out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) out = out.append(Component.text("  |  ", NamedTextColor.DARK_GRAY));
            out = out.append(parts.get(i));
        }
        return out;
    }

    private static void addCool(List<Component> parts, AbilityManager m, Player p, Cool c, String name) {
        double cd = m.get(p, c);
        if (cd > 0) parts.add(Component.text(name + " " + Cool.format(cd) + "s", NamedTextColor.GRAY));
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s != null) stopAll(plugin.getServer().getPlayer(uuid), s);
    }
}
