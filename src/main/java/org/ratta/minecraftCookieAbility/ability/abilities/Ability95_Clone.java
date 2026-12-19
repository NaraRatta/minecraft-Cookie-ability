package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.EntityEffect;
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
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LargeFireball;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.SmallFireball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 95번 - 복제 (2026-12-04)   [유틸: 앉기 + F]
 *   조준점 가장 가까운 대상 (60m, 조준점 10도 안, 벽 너머 X) 을 2초 스캔 (선딜, 공격속도 영향 X, 사거리를 벗어나도 계속).
 *   스캔이 끝나고 8초 안에 F = 그 대상으로 변신 확정 (대상이 살아 있어야 함). 앉기 + F = 취소. 취소 · 빗나감 = 쿨타임 2초 (가속 X)
 *
 *   변신 : 45초 + 마법 3당 1초. 채팅에 "." 만 보내면 풀림, 복제한 대상이 죽어도 바로 풀림
 *     - 최대 체력 = 나와 대상의 중간값 (내 최대 체력의 300% 까지), 현재 체력 비율 유지
 *     - 크기 = 대상 키에 맞춤 (그 크기로 변신할 수 있는 자리에서만)
 *     - 대상의 갑옷을 그대로 입음 (진짜 방어력, 내구도 X, 갑옷 칸 잠김) → 풀리면 원래 갑옷
 *     - 아이템 줍기 · 버리기 X
 *     - 몹 : 공격력 = 맨손 1 대신 몹 공격력 (+ 무기 · 아티팩트), 공격력이 없는 몹 = 공격 X. 이동속도 · 점프 · 방어력 · 넉백 저항
 *            날 수 있는 몹 = 비행, 물 몹 = 수중 호흡 (물고기 · 오징어는 땅에서 숨 막힘), 화염 면역 (블레이즈 · 가스트 · 스트라이더 · 위더 스켈레톤)
 *            약점 : 언데드 = 햇빛에 탐, 엔더맨 · 블레이즈 · 눈골렘 = 물 · 비에 피해. 같은 종류의 몹은 나를 공격하지 않음
 *            F 전용 기술 : 워든 음파 (1번) · 크리퍼 자폭 · 블레이즈 작은 화염구 · 가스트 화염구 · 엔더맨 순간이동 (+ 앉기 = 블록 들기 · 놓기)
 *            스켈레톤류 : 활이 있고 화살이 1개라도 있으면 화살 안 줄어듦
 *     - 플레이어 : 스킨 · 이름, 모든 스탯 = 나와 그 사람의 중간값, 그 사람의 능력 + 지금 쿨타임 (빌더 X)
 *   변신 중 죽으면 불사의 토템처럼 체력 1 로 살아나고 (진짜 토템은 안 씀) 원래 모습으로.
 *   풀린 뒤 3초 뒤 최대 체력 20% 회복 (그 사이 죽으면 X). 쿨타임 = 풀린 뒤 30초 (죽어서 풀리면 60초)
 *
 *   구현 : 나는 다른 플레이어에게 숨기고 (hidePlayer), 대상을 똑같이 만든 "몸" (AI X, 겉모습뿐) 이 매 틱 나를 따라다님.
 *         몸을 때린 근접 · 투사체는 나에게 넘김. 몸은 나에게 안 보임 (내 클릭을 막지 않게)
 */
public class Ability95_Clone implements Ability, Listener {
    /** 26.4 : ITEM_SNOWBALL 파티클이 없어져서 ITEM 파티클 + 눈덩이로 */
    private static final org.bukkit.inventory.ItemStack SNOWBALL_ITEM = new org.bukkit.inventory.ItemStack(org.bukkit.Material.SNOWBALL);


    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(95, "sit F", "cooldown", 60.0, "풀린 뒤 (2026-12-04 30 → 60)");
    private static final Patch.Val DEATH_COOLDOWN = Patch.of(95, "sit F", "death_cooldown", 60.0, "죽어서 풀린 뒤");
    private static final Patch.Val MISS_COOLDOWN = Patch.of(95, "sit F", "miss_cooldown", 2.0, "취소 · 빗나감 (가속 X)");
    private static final Patch.Val RANGE = Patch.of(95, "sit F", "range", 60.0, "스캔 사거리");
    private static final Patch.Val AIM_DEG = Patch.of(95, "sit F", "aim_deg", 10.0, "조준점에서 이 각도 안");
    private static final Patch.Val SCAN_TICKS = Patch.ofInt(95, "sit F", "scan_ticks", 40, "스캔 2초");
    private static final Patch.Val CONFIRM_MS = Patch.ofInt(95, "sit F", "confirm_ms", 8000, "확정 대기 8초");
    private static final Patch.Val BASE_SEC = Patch.of(95, "sit F", "base_sec", 45.0, "변신 45초 (2026-12-04 30 → 45)");
    private static final Patch.Val AP_PER_SEC = Patch.of(95, "sit F", "ap_per_sec", 3.0, "마법 3당 +1초");
    private static final Patch.Val HP_CAP = Patch.of(95, "sit F", "hp_cap", 3.0, "최대 체력 300% 까지");
    private static final Patch.Val END_HEAL = Patch.of(95, "sit F", "end_heal", 0.2, "풀린 뒤 3초 뒤 20% 회복");
    private static final Patch.Val END_HEAL_DELAY = Patch.ofInt(95, "sit F", "end_heal_delay", 60, "END_HEAL_DELAY");
    private static final Patch.Val MOB_WALK_MAX = Patch.of(95, "sit F", "mob_walk_max", 1.5, "몹 이속 최대 1.5배");
    private static final Patch.Val BOOM_RANGE = Patch.of(95, "mob F skills", "boom_range", 20.0, "워든 음파 (방어 무시)");
    private static final Patch.Val BOOM_RATIO = Patch.of(95, "mob F skills", "boom_ratio", 3.0, "워든 음파 (방어 무시)");
    private static final Patch.Val CREEPER_FUSE = Patch.ofInt(95, "mob F skills", "creeper_fuse", 30, "크리퍼 1.5초 뒤 폭발");
    private static final Patch.Val CREEPER_RADIUS = Patch.of(95, "mob F skills", "creeper_radius", 4.0, "반경 4m 400% (가장자리 50%)");
    private static final Patch.Val CREEPER_RATIO = Patch.of(95, "mob F skills", "creeper_ratio", 4.0, "반경 4m 400% (가장자리 50%)");
    private static final Patch.Val BLAZE_MS = Patch.ofInt(95, "mob F skills", "blaze_ms", 700, "블레이즈 화염구 간격 (검 기준, 공격속도 비례)");
    private static final Patch.Val BLAZE_RATIO = Patch.of(95, "mob F skills", "blaze_ratio", 1.0, "100% + 불 3초");
    private static final Patch.Val GHAST_MS = Patch.ofInt(95, "mob F skills", "ghast_ms", 3000, "가스트 화염구 간격 (검 기준)");
    private static final Patch.Val GHAST_RATIO = Patch.of(95, "mob F skills", "ghast_ratio", 2.0, "GHAST_RATIO");
    private static final Patch.Val GHAST_RADIUS = Patch.of(95, "mob F skills", "ghast_radius", 2.5, "GHAST_RADIUS");
    private static final Patch.Val FANG_MS = Patch.ofInt(95, "mob F skills", "fang_ms", 3000, "소환사 이빨 간격 (검 기준, 공격속도 비례)");
    private static final Patch.Val FANG_RATIO = Patch.of(95, "mob F skills", "fang_ratio", 0.8, "이빨 하나에 공격력 80%");
    private static final Patch.Val FANG_COUNT = Patch.ofInt(95, "mob F skills", "fang_count", 16, "일직선 16개 (1.25m 간격, 바닐라와 같음)");
    private static final Patch.Val TONGUE_MS = Patch.ofInt(95, "mob F skills", "tongue_ms", 1000, "개구리 혀 간격 (검 기준, 공격속도 비례)");
    private static final Patch.Val TONGUE_RANGE = Patch.of(95, "mob F skills", "tongue_range", 5.0, "TONGUE_RANGE");
    private static final Patch.Val TONGUE_RATIO = Patch.of(95, "mob F skills", "tongue_ratio", 1.0, "TONGUE_RATIO");
    private static final Patch.Val ROAR_MS = Patch.ofInt(95, "mob F skills", "roar_ms", 5000, "파괴수 포효 쿨타임 (고정)");
    private static final Patch.Val ROAR_RADIUS = Patch.of(95, "mob F skills", "roar_radius", 4.0, "ROAR_RADIUS");
    private static final Patch.Val ROAR_RATIO = Patch.of(95, "mob F skills", "roar_ratio", 0.5, "ROAR_RATIO");
    private static final Patch.Val LLAMA_MS = Patch.ofInt(95, "mob F skills", "llama_ms", 1000, "라마 침 (검 기준, 공격속도 비례)");
    private static final Patch.Val LLAMA_RATIO = Patch.of(95, "mob F skills", "llama_ratio", 0.5, "LLAMA_RATIO");
    private static final Patch.Val SHULKER_MS = Patch.ofInt(95, "mob F skills", "shulker_ms", 3000, "셜커 좌클릭 유도탄 (고정 3초)");
    private static final Patch.Val SHULKER_RANGE = Patch.of(95, "mob F skills", "shulker_range", 20.0, "SHULKER_RANGE");
    private static final Patch.Val SHULKER_RATIO = Patch.of(95, "mob F skills", "shulker_ratio", 1.0, "SHULKER_RATIO");
    private static final Patch.Val WITCH_MS = Patch.ofInt(95, "mob F skills", "witch_ms", 1500, "마녀 좌클릭 포션 (검 기준, 공격속도 비례)");
    private static final Patch.Val WITCH_DAMAGE_RATIO = Patch.of(95, "mob F skills", "witch_damage_ratio", 1.0, "피해 포션 = 공격력 100%");
    private static final Patch.Val WITCH_HEAL = Patch.of(95, "mob F skills", "witch_heal", 4.0, "치유 포션 = 체력 4 (바닐라 치유 I)                // 눈골렘 눈덩이 간격 (검 기준, 공격속도 비례)");
    private static final Patch.Val TELEPORT_RANGE = Patch.of(95, "mob F skills", "teleport_range", 32.0, "엔더맨 순간이동");
    private static final Patch.Val TELEPORT_MS = Patch.ofInt(95, "mob F skills", "teleport_ms", 3000, "TELEPORT_MS");
    // ===== 여기까지 =====
    // ↓ 임의로 정한 값
    private static final double WALK_INPUT = 0.98;          // 플레이어 걷기 입력 (몹은 이동속도² 만큼, 플레이어는 0.98 × 이동속도 만큼 움직임)
    private static final int BOOM_CHARGE = 34;              // 워든 음파 충전 1.7초 (바닐라와 같음)
    private static final double BOOM_WIDTH = 1.2;   // 워든 음파 (방어 무시)
    /** AI 가 이동속도보다 훨씬 느리게 걷게 하는 몹 → 실제 걷는 속도로 따로 */
    private static final Map<String, Double> MOB_WALK = Map.of("villager", 0.64, "wandering_trader", 0.64, "frog", 0.5, "axolotl", 0.3);
    private static final long SNOW_MS = 500;
    // ----- 2026-12-04 추가 몹 (임의로 정한 값) -----
    private static final long VILLAGER_MS = 1000;           // 주민 "흐응" 간격
    private static final long SHEEP_MS = 2000;              // 양 풀 뜯기 (그동안 속박)
    private static final long BREEZE_MS = 1500;             // 브리즈 돌풍구 (검 기준, 공격속도 비례)
    private static final int SHULKER_LEVITATE = 40;         // 공중 부양 2초
    private static final long TRADER_DRINK = 32;            // 떠돌이 상인 마시는 1.6초 (틱)
    private static final long TRADER_INVIS_MS = 15000;      // 투명 15초
    private static final double SNOW_BLAZE_DAMAGE = 3.0;    // 바닐라처럼 블레이즈에게만 피해 3, 나머지는 넉백만
    private static final int LAND_AIR = 300;                // 물고기 · 오징어 땅에서 15초 숨
    private static final long NO_FALL_MS = 6000;            // 비행 몹에서 풀린 뒤 낙하 피해 X

    private static final Set<String> EXCLUDED = Set.of("slime", "magma_cube", "sulfur_cube", "wither", "ender_dragon", "elder_guardian", "vex");
    private static final Set<String> FLYERS = Set.of("ghast", "happy_ghast", "phantom", "bat", "bee", "allay", "parrot", "vex", "blaze");
    private static final Set<String> FIRE_IMMUNE = Set.of("blaze", "ghast", "strider", "wither_skeleton");
    private static final Set<String> UNDEAD_BURN = Set.of("zombie", "skeleton", "stray", "drowned", "zombie_villager", "phantom", "bogged");
    private static final Set<String> WET_HURT = Set.of("enderman", "blaze", "snow_golem");
    private static final Set<String> WATER_BREATH = Set.of("cod", "salmon", "pufferfish", "tropical_fish", "squid", "glow_squid", "tadpole",
            "guardian", "axolotl", "turtle", "frog", "drowned", "dolphin");
    private static final Set<String> LAND_DRY = Set.of("cod", "salmon", "pufferfish", "tropical_fish", "squid", "glow_squid", "tadpole");
    /** 앉기 토글 (한 번 누르면 앉아서 못 움직임, 다시 누르면 일어남) */
    private static final Set<String> SITTERS = Set.of("wolf", "ocelot", "cat", "fox");
    private static final Set<String> SKELETONS = Set.of("skeleton", "stray", "bogged");
    private static final Set<Material> NO_PICK = Set.of(Material.OBSIDIAN, Material.CRYING_OBSIDIAN, Material.BEDROCK, Material.BARRIER,
            Material.END_PORTAL_FRAME, Material.END_PORTAL, Material.NETHER_PORTAL, Material.END_GATEWAY, Material.REINFORCED_DEEPSLATE,
            Material.SPAWNER, Material.TRIAL_SPAWNER, Material.VAULT, Material.LIGHT, Material.STRUCTURE_VOID, Material.RESPAWN_ANCHOR,
            Material.COMMAND_BLOCK, Material.CHAIN_COMMAND_BLOCK, Material.REPEATING_COMMAND_BLOCK, Material.STRUCTURE_BLOCK, Material.JIGSAW);

    private enum Phase { SCAN, WAIT }

    /** 마녀 포션 (F 로 바꿈, 좌클릭으로 던짐) */
    private enum WitchPotion {
        DAMAGE("피해", org.bukkit.potion.PotionType.HARMING), POISON("독", org.bukkit.potion.PotionType.POISON),
        SLOW("구속", org.bukkit.potion.PotionType.SLOWNESS), WEAK("나약함", org.bukkit.potion.PotionType.WEAKNESS),
        HEAL("치유", org.bukkit.potion.PotionType.HEALING);
        final String label;
        final org.bukkit.potion.PotionType type;

        WitchPotion(String label, org.bukkit.potion.PotionType type) {
            this.label = label;
            this.type = type;
        }
    }

    private static final class Scan {
        LivingEntity target;
        Phase phase = Phase.SCAN;
        int ticks;
        long waitUntil;
        BukkitTask task;
    }

    private static final class Form {
        UUID targetId;
        String key;
        String name;
        boolean isPlayer, passive;
        LivingEntity body;
        long endAt;
        BukkitTask task;
        BossBar bar;
        ItemStack[] armorBackup;
        int[] cdBackup;
        Ability copied;
        boolean flight, landDry, undead, wetHurt, skeleton;
        final List<PotionEffectType> addedEffects = new ArrayList<>();
        boolean boomUsed;
        int boomIn = -1;                 // 워든 음파 남은 충전 틱 (-1 = 안 함)
        double mobWalk = 1;              // 몹 이속 배율 (달리기 중에는 1)
        boolean sprintApplied;
        long nextAction;
        BlockData carried;
        int fuse = -1;                   // 크리퍼 자폭 남은 틱 (-1 = 안 함)
        int landAir = LAND_AIR;
        int tick;
        int aiPulse;
        int tongueTicks, spellTicks, aggroTicks, lastHop, peekTicks, drinkTicks = -1;
        boolean immobile, traderUsed, sitting, angry;
        long invisUntil, nextLeft;
        int potion;
        boolean wasOnGround = true;
        Location lastLoc;
        boolean ending;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Scan> scans = new HashMap<>();
    private final Map<UUID, Form> forms = new HashMap<>();
    private final Map<UUID, UUID> bodies = new HashMap<>();          // 몸 → 주인
    private final Map<UUID, BukkitTask> heals = new HashMap<>();
    private final Map<UUID, Long> noFallUntil = new HashMap<>();
    private final Map<Projectile, Double> fireballs = new HashMap<>(); // 화염구 → 배율
    private final Map<UUID, Double> fangs = new HashMap<>();           // 소환사 이빨 → 피해
    private final Map<UUID, WitchPotion> potions = new HashMap<>();    // 마녀가 던진 포션

    private final NamespacedKey kHp, kAtk, kArmor, kTough, kJump, kKnock, kScale, kSpeed, kBackup, kCopy;

    public Ability95_Clone(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        kHp = new NamespacedKey(plugin, "clone_hp");
        kAtk = new NamespacedKey(plugin, "clone_atk");
        kArmor = new NamespacedKey(plugin, "clone_armor");
        kTough = new NamespacedKey(plugin, "clone_tough");
        kJump = new NamespacedKey(plugin, "clone_jump");
        kKnock = new NamespacedKey(plugin, "clone_knock");
        kScale = new NamespacedKey(plugin, "clone_scale");
        kSpeed = new NamespacedKey(plugin, "clone_atkspeed");
        kBackup = new NamespacedKey(plugin, "clone_backup");
        kCopy = new NamespacedKey(plugin, "clone_copy");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 95;
    }

    @Override
    public String name() {
        return "복제";
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        UUID id = p.getUniqueId();
        Form f = forms.get(id);
        if (f != null) {                         // 몹 변신 중 F = 그 몹 전용 기술 (플레이어 변신은 그 사람 능력이 F 를 받음)
            mobAction(p, f, m);
            return true;
        }
        Scan s = scans.get(id);
        if (s != null) {
            if (p.isSneaking()) fail(p, "복제 취소");
            else if (s.phase == Phase.WAIT) confirm(p, s);
            return true;
        }
        if (!AbilityUtil.isUtilCombo(p)) return false;
        if (!m.isReady(p, Cool.AB)) {
            m.coolSound(p);
            return true;
        }
        LivingEntity t = findTarget(p);
        if (t == null) {
            m.flashError(p, lastMissReason != null ? lastMissReason : "복제할 대상이 없습니다");   // 조준한 대상이 안 되는 이유
            m.set(p, Cool.AB, MISS_COOLDOWN.d());
            return true;
        }
        startScan(p, t);
        return true;
    }

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        Scan s = scans.get(p.getUniqueId());
        if (s != null) {
            if (s.phase == Phase.SCAN) {
                int filled = Math.min(10, s.ticks * 10 / SCAN_TICKS.i());
                return Component.text("복제 스캔 " + "▮".repeat(filled) + "▯".repeat(10 - filled), NamedTextColor.AQUA);
            }
            long left = Math.max(0, s.waitUntil - System.currentTimeMillis());
            return Component.text(String.format("F = 변신 (%.1f초) · 앉기 + F = 취소", left / 1000.0), NamedTextColor.AQUA);
        }
        Form f = forms.get(p.getUniqueId());
        if (f == null) {
            double cd = m.get(p, Cool.AB);
            return cd > 0 ? Component.text(String.format("복제 쿨타임 %.1f초", cd), NamedTextColor.GRAY) : null;
        }
        if (f.isPlayer) return null;
        String act = actionLabel(p, f);
        return act == null ? null : Component.text(act, NamedTextColor.GOLD);
    }

    private String actionLabel(Player p, Form f) {
        long cd = Math.max(0, f.nextAction - System.currentTimeMillis());
        String ready = cd > 0 ? String.format(" %.1f초", cd / 1000.0) : " 준비";
        return switch (f.key) {
            case "warden" -> f.boomIn >= 0 ? "음파 충전 중" : f.boomUsed ? null : "F 음파 (1번)";
            case "creeper" -> f.fuse >= 0 ? String.format("펑! %.1f초 (F = 취소)", f.fuse / 20.0) : "F 자폭";
            case "blaze" -> "F 화염구" + ready;
            case "ghast" -> "F 큰 화염구" + ready;
            case "snow_golem" -> "F 눈덩이" + ready;
            case "evoker" -> "F 이빨 (앉기 = 둘레)" + ready;
            case "frog" -> "F 혀" + ready;
            case "ravager" -> "F 포효" + ready;
            case "villager" -> "F 흐응";
            case "wolf" -> (f.sitting ? "앉음 (앉기 = 일어나기)" : "앉기 = 앉기") + " · F 눈 " + (f.angry ? "끄기" : "빨갛게");
            case "ocelot", "cat", "fox" -> f.sitting ? "앉음 (앉기 = 일어나기)" : "앉기 = 앉기";
            case "sheep" -> "F 풀 뜯기" + ready;
            case "llama", "trader_llama" -> "F 퉤" + ready;
            case "breeze" -> "F 돌풍구" + ready;
            case "shulker" -> "좌클릭 유도탄 " + leftReady(f) + " · F 순간이동" + ready;
            case "wandering_trader" -> f.invisUntil > 0 ? String.format("투명 %.1f초", (f.invisUntil - System.currentTimeMillis()) / 1000.0)
                    : f.drinkTicks > 0 ? "마시는 중" : f.traderUsed ? null : "F 투명 포션 (1번)";
            case "witch" -> "포션 : " + WitchPotion.values()[f.potion].label + " (F 바꾸기) · 좌클릭 던지기 " + leftReady(f);
            case "enderman" -> "F 순간이동" + ready + (f.carried != null ? " · 앉기 = 블록 놓기" : " · 앉기 = 블록 들기");
            default -> null;
        };
    }

    // =========================================================================
    // 스캔 · 확정
    // =========================================================================

    /** findTarget 이 못 찾았을 때 : 조준점에 있던 (안 되는) 대상의 이유 */
    private String lastMissReason;

    private LivingEntity findTarget(Player p) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        LivingEntity best = null;
        double bestAng = AIM_DEG.d(), missAng = AIM_DEG.d();
        lastMissReason = null;
        for (Entity e : p.getNearbyEntities(RANGE.d(), RANGE.d(), RANGE.d())) {
            if (!(e instanceof LivingEntity le) || le == p) continue;
            Vector to = le.getBoundingBox().getCenter().subtract(eye.toVector());
            double dist = to.length();
            if (dist > RANGE.d() || dist < 0.01) continue;
            double ang = Math.toDegrees(dir.angle(to));
            if (ang > AIM_DEG.d() || !p.hasLineOfSight(le)) continue;
            String why = whyNot(p, le);
            if (why == null) {
                if (ang < bestAng) {
                    best = le;
                    bestAng = ang;
                }
            } else if (ang < missAng && !why.isEmpty()) {
                lastMissReason = why;
                missAng = ang;
            }
        }
        return best;
    }

    private boolean eligible(Player p, LivingEntity le) {
        return whyNot(p, le) == null;
    }

    /** 복제할 수 없는 이유 (null = 가능, "" = 조용히 무시) : AI 가 있는 몹 (분열하는 몹 · 보스 · 엘더 가디언 · 벡스 X) 또는 플레이어 (복제 능력 · 변신 중 X) */
    private String whyNot(Player p, LivingEntity le) {
        if (le == p || le.isDead() || !le.isValid()) return "";
        for (String tag : le.getScoreboardTags()) {
            if (tag.startsWith("cookie_own_") || tag.equals(AbilityUtil.DECOY_TAG)) return "능력으로 만든 대상은 복제할 수 없습니다";   // 다른 능력의 분신 · 소환물 · 변신한 몸
        }
        if (bodies.containsKey(le.getUniqueId())) return "변신 중인 대상은 복제할 수 없습니다";
        if (le instanceof Player t) {
            if (t.getGameMode() == GameMode.SPECTATOR) return "";
            if (t.getGameMode() == GameMode.CREATIVE) return "크리에이티브 모드인 플레이어는 복제할 수 없습니다";
            Ability own = plugin.getAbilityManager().getOwnAbility(t);
            if (own != null && own.id() == id()) return "같은 복제 능력을 가진 플레이어는 복제할 수 없습니다";
            if (forms.containsKey(t.getUniqueId())) return "변신 중인 대상은 복제할 수 없습니다";
            return null;
        }
        if (!(le instanceof Mob mob)) return "";
        if (!mob.hasAI()) return "AI 가 없는 몹은 복제할 수 없습니다";
        if (EXCLUDED.contains(le.getType().getKey().getKey())) return "이 몹은 복제할 수 없습니다";
        return null;
    }

    private void startScan(Player p, LivingEntity t) {
        Scan s = new Scan();
        s.target = t;
        scans.put(p.getUniqueId(), s);
        AbilityManager m = plugin.getAbilityManager();
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.8f);
        s.task = new BukkitRunnable() {
            @Override
            public void run() {
                if (scans.get(p.getUniqueId()) != s) {
                    cancel();
                    return;
                }
                if (!p.isOnline() || p.isDead()) {
                    scans.remove(p.getUniqueId());
                    cancel();
                    return;
                }
                LivingEntity t = s.target;
                if (t.isDead() || !t.isValid()) {
                    fail(p, "대상이 사라졌습니다");
                    return;
                }
                s.ticks++;
                if (s.phase == Phase.SCAN) {
                    if (s.ticks % 2 == 0) scanLine(p, t);
                    if (s.ticks >= SCAN_TICKS.i()) {
                        s.phase = Phase.WAIT;
                        s.waitUntil = System.currentTimeMillis() + CONFIRM_MS.l();
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.5f);
                    }
                } else {
                    if (System.currentTimeMillis() > s.waitUntil) {
                        fail(p, "변신 시간이 지났습니다");
                        return;
                    }
                    if (s.ticks % 10 == 0) p.spawnParticle(Particle.END_ROD, t.getLocation().add(0, t.getHeight() + 0.3, 0), 3, 0.2, 0.1, 0.2, 0);
                }
                m.showActionBar(p);
            }
        }.runTaskTimer(plugin, 1, 1);
        m.showActionBar(p);
    }

    /** 나에게만 보이는 스캔 선 */
    private void scanLine(Player p, LivingEntity t) {
        Vector a = p.getEyeLocation().toVector(), b = t.getBoundingBox().getCenter();
        Vector step = b.clone().subtract(a);
        double len = step.length();
        if (len < 0.1) return;
        step.normalize().multiply(0.8);
        Vector at = a.clone().add(step);
        for (double d = 0.8; d < Math.min(len, 30); d += 0.8, at.add(step)) {
            p.spawnParticle(Particle.ELECTRIC_SPARK, at.getX(), at.getY(), at.getZ(), 1, 0, 0, 0, 0);
        }
        p.spawnParticle(Particle.WAX_OFF, b.getX(), b.getY(), b.getZ(), 4, t.getWidth() / 2, t.getHeight() / 3, t.getWidth() / 2, 0);
    }

    private void fail(Player p, String msg) {
        Scan s = scans.remove(p.getUniqueId());
        if (s != null && s.task != null) s.task.cancel();
        AbilityManager m = plugin.getAbilityManager();
        m.set(p, Cool.AB, MISS_COOLDOWN.d());
        m.flashError(p, msg);
    }

    private void confirm(Player p, Scan s) {
        LivingEntity t = s.target;
        if (t.isDead() || !t.isValid() || !eligible(p, t)) {
            fail(p, "대상이 사라졌습니다");
            return;
        }
        double scale = Math.max(0.1, Math.min(8.0, t.getHeight() / 1.8));
        Location at = p.getLocation();
        double hw = 0.3 * scale;
        BoundingBox box = new BoundingBox(at.getX() - hw, at.getY(), at.getZ() - hw, at.getX() + hw, at.getY() + 1.8 * scale, at.getZ() + hw);
        if (!AbilityUtil.canFit(p.getWorld(), box, new Vector())) {
            fail(p, "여기서는 그 크기로 변신할 수 없습니다");
            return;
        }
        scans.remove(p.getUniqueId());
        if (s.task != null) s.task.cancel();
        transform(p, t, scale);
    }

    // =========================================================================
    // 변신
    // =========================================================================

    private void transform(Player p, LivingEntity t, double scale) {
        AbilityManager m = plugin.getAbilityManager();
        Form f = new Form();
        f.targetId = t.getUniqueId();
        f.key = t.getType().getKey().getKey();
        f.isPlayer = t instanceof Player;
        f.name = t instanceof Player tp ? tp.getName()
                : t.customName() != null ? PlainTextComponentSerializer.plainText().serialize(t.customName()) : null;
        double seconds = BASE_SEC.d() + StatBridge.getMagic(p) / AP_PER_SEC.d();    // 변신 전 내 마법 기준

        // 최대 체력 : 중간값 (300% 까지), 현재 체력 비율 유지
        double myMax = value(p, Attribute.MAX_HEALTH, 20);
        double ratio = Math.max(0.01, Math.min(1, p.getHealth() / myMax));
        double tMax = value(t, Attribute.MAX_HEALTH, 20);
        double newMax = Math.min(myMax * HP_CAP.d(), (myMax + tMax) / 2);
        addMod(p, Attribute.MAX_HEALTH, kHp, newMax - myMax);

        // 갑옷 : 원래 것은 보관 (서버가 꺼져도 되돌리게 PDC 에도), 대상 갑옷 복사본을 입음
        double myArmor = value(p, Attribute.ARMOR, 0), myTough = value(p, Attribute.ARMOR_TOUGHNESS, 0);
        f.armorBackup = cloneAll(p.getInventory().getArmorContents());
        p.getPersistentDataContainer().set(kBackup, PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(f.armorBackup));
        EntityEquipment te = t.getEquipment();
        ItemStack[] copy = new ItemStack[4];
        if (te != null) {
            ItemStack[] src = te.getArmorContents();
            for (int i = 0; i < 4 && i < src.length; i++) copy[i] = markCopy(src[i]);
        }
        p.getInventory().setArmorContents(copy);

        double myJump = value(p, Attribute.JUMP_STRENGTH, 0.42), myKnock = value(p, Attribute.KNOCKBACK_RESISTANCE, 0);
        if (f.isPlayer) {
            Player tp = (Player) t;
            // 모든 스탯 = 중간값
            addMod(p, Attribute.ATTACK_DAMAGE, kAtk, (value(t, Attribute.ATTACK_DAMAGE, 1) - value(p, Attribute.ATTACK_DAMAGE, 1)) / 2);
            addMod(p, Attribute.ARMOR, kArmor, (myArmor - value(t, Attribute.ARMOR, 0)) / 2);          // 갑옷은 그 사람 것을 입었으니 반만 되돌림
            addMod(p, Attribute.ARMOR_TOUGHNESS, kTough, (myTough - value(t, Attribute.ARMOR_TOUGHNESS, 0)) / 2);
            addMod(p, Attribute.ATTACK_SPEED, kSpeed, (value(t, Attribute.ATTACK_SPEED, 4) - value(p, Attribute.ATTACK_SPEED, 4)) / 2);
            addMod(p, Attribute.JUMP_STRENGTH, kJump, (value(t, Attribute.JUMP_STRENGTH, 0.42) - myJump) / 2);
            addMod(p, Attribute.KNOCKBACK_RESISTANCE, kKnock, (value(t, Attribute.KNOCKBACK_RESISTANCE, 0) - myKnock) / 2);
            double mySpeed = value(p, Attribute.MOVEMENT_SPEED, 0.1);
            double walk = mySpeed <= 0 ? 1 : (1 + value(t, Attribute.MOVEMENT_SPEED, 0.1) / mySpeed) / 2;
            PlayerSpeed.set(p, "clone", walk, 1, false);
            StatBridge.setPartner(p, tp);
            // 그 사람의 능력 + 지금 쿨타임 (빌더는 X)
            Ability theirs = m.getAbility(tp);
            f.cdBackup = m.copyCooldowns(p);
            if (theirs != null && theirs.id() == 57) {
                p.sendMessage(Component.text("스케일이 너무커 능력을 사용할 수 없습니다.", NamedTextColor.RED));
                m.setOverride(p, 0);
            } else if (theirs != null) {
                theirs.clear(p.getUniqueId());
                f.copied = theirs;
                m.putCooldowns(p, m.copyCooldowns(tp));
                m.setOverride(p, theirs.id());
            } else {
                m.setOverride(p, 0);
            }
        } else {
            AttributeInstance atk = t.getAttribute(Attribute.ATTACK_DAMAGE);
            if (atk == null || f.key.equals("shulker") || f.key.equals("witch")) f.passive = true;   // 공격력이 없는 몹 · 셜커 · 마녀 = 근접 공격 X (무기 특성 X)
            else addMod(p, Attribute.ATTACK_DAMAGE, kAtk, atk.getBaseValue() - 1);           // 맨손 1 대신 몹 공격력 (몹이 든 무기는 X)
            addMod(p, Attribute.ARMOR, kArmor, base(t, Attribute.ARMOR));
            addMod(p, Attribute.ARMOR_TOUGHNESS, kTough, base(t, Attribute.ARMOR_TOUGHNESS));
            addMod(p, Attribute.JUMP_STRENGTH, kJump, value(t, Attribute.JUMP_STRENGTH, 0.42) - myJump);
            addMod(p, Attribute.KNOCKBACK_RESISTANCE, kKnock, value(t, Attribute.KNOCKBACK_RESISTANCE, 0) - myKnock);
            // 그 몹이 실제로 걷는 속도 그대로 : 몹 = 이동속도² / 틱, 플레이어 = 0.98 × 이동속도 / 틱 (달리기 중에는 평소 속도)
            double ms = value(t, Attribute.MOVEMENT_SPEED, 0.1);
            f.mobWalk = Math.max(0.05, Math.min(MOB_WALK_MAX.d(), ms * ms / (WALK_INPUT * Math.max(0.01, value(p, Attribute.MOVEMENT_SPEED, 0.1)))));
            Double fixed = MOB_WALK.get(f.key);
            if (fixed != null) f.mobWalk = fixed;
            f.sprintApplied = p.isSprinting();
            f.immobile = f.key.equals("shulker");
            if (f.immobile) PlayerSpeed.lock(p, "clone");                                    // 셜커 = 이동 X (F 순간이동만)
            else PlayerSpeed.set(p, "clone", f.sprintApplied ? 1 : f.mobWalk, 1, false);
            f.flight = FLYERS.contains(f.key);
            f.landDry = LAND_DRY.contains(f.key);
            f.undead = UNDEAD_BURN.contains(f.key);
            f.wetHurt = WET_HURT.contains(f.key);
            f.skeleton = SKELETONS.contains(f.key);
            if (f.flight) {
                p.setAllowFlight(true);
                p.setFlying(true);
            }
            if (WATER_BREATH.contains(f.key)) addEffect(p, f, PotionEffectType.WATER_BREATHING);
            if (FIRE_IMMUNE.contains(f.key)) addEffect(p, f, PotionEffectType.FIRE_RESISTANCE);
            if (f.key.equals("chicken")) addEffect(p, f, PotionEffectType.SLOW_FALLING);   // 닭 = 공중에서 천천히 떨어짐 (낙하 피해 X)
            for (Entity e : p.getNearbyEntities(32, 32, 32)) {                               // 같은 종류는 나를 놓아줌
                if (e instanceof Mob mob && mob.getType() == t.getType() && p.equals(mob.getTarget())) mob.setTarget(null);
            }
        }
        double curScale = value(p, Attribute.SCALE, 1);
        addMod(p, Attribute.SCALE, kScale, scale - curScale);
        double after = value(p, Attribute.MAX_HEALTH, newMax);
        p.setHealth(Math.max(0.5, Math.min(after, after * ratio)));

        // 몸 + 숨기기
        f.body = spawnBody(p, t);
        if (f.body != null) {
            bodies.put(f.body.getUniqueId(), p.getUniqueId());
            p.hideEntity(plugin, f.body);
        }
        for (Player o : plugin.getServer().getOnlinePlayers()) if (o != p) o.hidePlayer(plugin, p);

        f.endAt = System.currentTimeMillis() + (long) (seconds * 1000);
        f.bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
        p.showBossBar(f.bar);
        forms.put(p.getUniqueId(), f);

        World w = p.getWorld();
        w.spawnParticle(Particle.POOF, p.getLocation().add(0, scale * 0.9, 0), 30, 0.4 * scale, 0.6 * scale, 0.4 * scale, 0.02);
        w.playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.0f, 1.0f);
        p.sendMessage(Component.text("채팅에 . 만 보내면 변신이 풀립니다", NamedTextColor.LIGHT_PURPLE));

        final long total = (long) (seconds * 1000);
        f.task = new BukkitRunnable() {
            @Override
            public void run() {
                if (forms.get(p.getUniqueId()) != f) {
                    cancel();
                    return;
                }
                tickForm(p, f, total);
            }
        }.runTaskTimer(plugin, 1, 1);
        m.showActionBar(p);
    }

    /** 대상과 똑같이 생긴 몸 (AI X, 겉모습뿐) */
    private LivingEntity spawnBody(Player p, LivingEntity t) {
        Location loc = p.getLocation();
        LivingEntity body;
        if (t instanceof Player tp) {
            body = p.getWorld().spawn(loc, Mannequin.class, mq -> {
                mq.setProfile(io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile(tp.getPlayerProfile()));
                mq.setDescription(null);
                mq.setImmovable(true);
                mq.customName(Component.text(tp.getName()));
                mq.setCustomNameVisible(true);
                EntityEquipment from = tp.getEquipment(), to = mq.getEquipment();
                if (to != null) to.setArmorContents(cloneAll(from.getArmorContents()));
            });
        } else {
            Entity made = t.createSnapshot() == null ? null : t.createSnapshot().createEntity(loc);
            if (!(made instanceof LivingEntity le)) {
                if (made != null) made.remove();
                return null;
            }
            body = le;
            if (body instanceof Mob mob) {
                mob.setAI(false);
                mob.setTarget(null);
            }
            if (body instanceof Enderman en) en.setCarriedBlock(null);
        }
        body.addScoreboardTag(AbilityUtil.DECOY_TAG);
        AbilityUtil.own(body, p);
        body.setPersistent(false);
        body.setRemoveWhenFarAway(false);
        body.setGravity(false);
        body.setSilent(true);
        body.setCollidable(false);
        body.setInvulnerable(false);
        body.setFireTicks(0);
        EntityEquipment eq = body.getEquipment();
        if (eq != null) {
            eq.setItemInMainHand(null);
            eq.setItemInOffHand(null);
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                try {
                    eq.setDropChance(slot, 0f);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return body;
    }

    private void tickForm(Player p, Form f, long total) {
        if (!p.isOnline()) {
            endForm(p, false, false);
            return;
        }
        AbilityManager m = plugin.getAbilityManager();
        Ability own = m.getOwnAbility(p);
        if (own != this) {                       // 능력이 바뀜
            endForm(p, false, false);
            return;
        }
        long now = System.currentTimeMillis();
        if (now >= f.endAt) {
            endForm(p, false, true);
            return;
        }
        f.tick++;
        LivingEntity body = f.body;
        Location loc = p.getLocation();
        if (body != null) {
            if (!body.isValid()) {
                bodies.remove(body.getUniqueId());
                f.body = body = null;
            } else {
                if (!body.getWorld().equals(loc.getWorld()) || body.getLocation().distanceSquared(loc) > 1e-4) body.teleport(loc);
                body.setRotation(loc.getYaw(), loc.getPitch());
                body.setBodyYaw(loc.getYaw());
                body.setFireTicks(p.getFireTicks());
                if (f.key.equals("allay") && f.tick % 5 == 0 && body.getEquipment() != null) {   // 알레이 = 내가 든 아이템을 들고 있음
                    body.getEquipment().setItemInMainHand(cloneOrNull(p.getInventory().getItemInMainHand()));
                }
                if (body instanceof Mannequin mq) {
                    mq.setPose(p.isSneaking() ? Pose.SNEAKING : p.isSwimming() ? Pose.SWIMMING : Pose.STANDING, true);
                    syncHands(p, f, mq);
                }
            }
        }
        if (f.bar != null && f.tick % 5 == 0) {
            long left = f.endAt - now;
            f.bar.name(Component.text("복제 : " + (f.name != null ? f.name : prettyName(f.key)) + " · 남은 " + (left / 1000 + 1) + "초 (채팅 . = 해제)", NamedTextColor.LIGHT_PURPLE));
            f.bar.progress(Math.max(0f, Math.min(1f, left / (float) total)));
        }
        if (!f.isPlayer) {
            if (!f.immobile && p.isSprinting() != f.sprintApplied) {
                f.sprintApplied = p.isSprinting();
                PlayerSpeed.set(p, "clone", f.sprintApplied ? 1 : f.mobWalk, 1, false);
            }
            tickMobTraits(p, f);
            if (f.fuse >= 0) tickFuse(p, f);
            if (f.boomIn >= 0 && --f.boomIn <= 0) {
                f.boomIn = -1;
                sonicBoom(p);
            }
            tickMotion(p, f);
            if (f.tick % 2 == 0) m.showActionBar(p);
        }
    }

    /** 몹 특성 · 약점 */
    private void tickMobTraits(Player p, Form f) {
        if (f.undead && f.tick % 20 == 0 && burnsInSun(p)) p.setFireTicks(Math.max(p.getFireTicks(), 160));
        if (f.wetHurt && f.tick % 10 == 0 && p.isInWaterOrRainOrBubbleColumn()) {
            p.damage(1.0, org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.DROWN).build());
        }
        if (f.landDry) {
            if (p.isInWater()) f.landAir = LAND_AIR;
            else if (f.landAir > 0) f.landAir--;
            p.setRemainingAir(f.landAir);
            if (f.landAir <= 0 && f.tick % 20 == 0) p.damage(2.0, org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.DRY_OUT).build());
        }
        if (f.flight) {                          // 나는 몹 = 계속 비행 (내려앉을 수 없음)
            if (!p.getAllowFlight()) p.setAllowFlight(true);
            if (!p.isFlying()) p.setFlying(true);
        }
    }

    private boolean burnsInSun(Player p) {
        World w = p.getWorld();
        if (w.getEnvironment() != World.Environment.NORMAL || !w.isDayTime() || w.hasStorm()) return false;
        if (p.isInWaterOrRainOrBubbleColumn() || p.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE)) return false;
        ItemStack helmet = p.getInventory().getHelmet();
        if (helmet != null && !helmet.getType().isAir()) return false;
        Block eye = p.getEyeLocation().getBlock();
        return eye.getLightFromSky() >= 15;
    }

    // =========================================================================
    // 몹 전용 F 기술
    // =========================================================================

    private void mobAction(Player p, Form f, AbilityManager m) {
        long now = System.currentTimeMillis();
        switch (f.key) {
            case "warden" -> {
                if (f.boomUsed) {
                    m.coolSound(p);
                    return;
                }
                f.boomUsed = true;
                f.boomIn = BOOM_CHARGE;                  // 바닐라처럼 충전 모션 1.7초 뒤 발사
                if (f.body != null) f.body.playEffect(EntityEffect.WARDEN_SONIC_ATTACK);
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_WARDEN_SONIC_CHARGE, 3.0f, 1.0f);
            }
            case "creeper" -> {
                if (f.fuse >= 0) {                           // 점화 중 F 다시 = 자폭 취소 (바닐라 크리퍼처럼 다시 줄어듦)
                    f.fuse = -1;
                    if (f.body instanceof Creeper c) {
                        c.setIgnited(false);
                        c.setTarget(null);
                        c.setAI(true);                       // 줄어드는 방향은 크리퍼 AI 만 바꿀 수 있어서 잠깐 켬 (몸 대상 지정은 막혀 있음)
                        f.aiPulse = 4;
                    }
                    p.getWorld().playSound(p.getLocation(), Sound.ENTITY_CREEPER_HURT, 0.6f, 1.4f);
                    break;
                }
                f.fuse = CREEPER_FUSE.i();
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_CREEPER_PRIMED, 1.0f, 0.5f);
                if (f.body instanceof Creeper c) {           // 점화 모습 (하얗게 깜빡이며 부풂) — 몸의 퓨즈는 더 길게 → 몸은 안 터지고 내가 터짐
                    c.setMaxFuseTicks(CREEPER_FUSE.i() + 6);
                    c.setIgnited(true);
                }
            }
            case "blaze", "ghast" -> {
                if (now < f.nextAction) {
                    m.coolSound(p);
                    return;
                }
                boolean big = f.key.equals("ghast");
                f.nextAction = now + AbilityUtil.attackInterval(p, big ? GHAST_MS.l() : BLAZE_MS.l());
                shootFireball(p, big);
            }
            case "wolf" -> {                                  // 눈 빨갛게 (화난 늑대) 토글
                f.angry = !f.angry;
                if (f.body instanceof org.bukkit.entity.Wolf wf) wf.setAngry(f.angry);
                if (f.angry) p.getWorld().playSound(p.getLocation(), Sound.ENTITY_WOLF_GROWL, 1.0f, 1.0f);
            }
            case "villager" -> {
                if (now < f.nextAction) return;
                f.nextAction = now + VILLAGER_MS;
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_VILLAGER_AMBIENT, 1.0f, 1.0f);   // 흐응~
            }
            case "sheep" -> {
                if (now < f.nextAction) {
                    m.coolSound(p);
                    return;
                }
                f.nextAction = now + SHEEP_MS;
                sheepEat(p, f);
            }
            case "llama", "trader_llama" -> {
                if (now < f.nextAction) {
                    m.coolSound(p);
                    return;
                }
                f.nextAction = now + AbilityUtil.attackInterval(p, LLAMA_MS.l());
                AbilityUtil.useWear(p, null);
                org.bukkit.entity.LlamaSpit spit = p.launchProjectile(org.bukkit.entity.LlamaSpit.class, p.getEyeLocation().getDirection().normalize().multiply(1.5));
                plugin.getAbilityManager().tagProjectile(spit, this);
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_LLAMA_SPIT, 1.0f, 1.0f);
            }
            case "breeze" -> {
                if (now < f.nextAction) {
                    m.coolSound(p);
                    return;
                }
                f.nextAction = now + AbilityUtil.attackInterval(p, BREEZE_MS);
                p.launchProjectile(org.bukkit.entity.WindCharge.class, p.getEyeLocation().getDirection().normalize().multiply(1.5));
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_SHOOT, 1.0f, 1.0f);
                if (f.body != null) {
                    f.body.setPose(Pose.SHOOTING, true);
                    f.tongueTicks = 10;
                }
            }
            case "shulker" -> {
                if (now < f.nextAction) {
                    m.coolSound(p);
                    return;
                }
                if (teleport(p, Sound.ENTITY_SHULKER_TELEPORT)) f.nextAction = now + TELEPORT_MS.l();
                else m.flashError(p, "순간이동할 곳이 없습니다");
            }
            case "wandering_trader" -> {
                if (f.traderUsed) {
                    m.coolSound(p);
                    return;
                }
                f.traderUsed = true;
                f.drinkTicks = (int) TRADER_DRINK;
                if (f.body != null && f.body.getEquipment() != null) {             // 투명 포션을 마시는 모습
                    ItemStack potion = new ItemStack(Material.POTION);
                    org.bukkit.inventory.meta.PotionMeta pm = (org.bukkit.inventory.meta.PotionMeta) potion.getItemMeta();
                    pm.setBasePotionType(org.bukkit.potion.PotionType.INVISIBILITY);
                    potion.setItemMeta(pm);
                    f.body.getEquipment().setItemInMainHand(potion);
                    f.body.startUsingItem(EquipmentSlot.HAND);
                }
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_WANDERING_TRADER_DRINK_POTION, 1.0f, 1.0f);
            }
            case "witch" -> {
                f.potion = (f.potion + 1) % WitchPotion.values().length;
                p.playSound(p.getLocation(), Sound.ITEM_BOTTLE_FILL, 0.8f, 1.2f);
            }
            case "evoker" -> {
                if (now < f.nextAction) {
                    m.coolSound(p);
                    return;
                }
                f.nextAction = now + AbilityUtil.attackInterval(p, FANG_MS.l());
                evokerFangs(p, f);
            }
            case "frog" -> {
                if (now < f.nextAction) {
                    m.coolSound(p);
                    return;
                }
                f.nextAction = now + AbilityUtil.attackInterval(p, TONGUE_MS.l());
                frogTongue(p, f);
            }
            case "ravager" -> {
                if (now < f.nextAction) {
                    m.coolSound(p);
                    return;
                }
                f.nextAction = now + ROAR_MS.l();
                ravagerRoar(p, f);
            }
            case "snow_golem" -> {
                if (now < f.nextAction) {
                    m.coolSound(p);
                    return;
                }
                f.nextAction = now + AbilityUtil.attackInterval(p, SNOW_MS);
                AbilityUtil.useWear(p, null);
                org.bukkit.entity.Snowball ball = p.launchProjectile(org.bukkit.entity.Snowball.class, p.getEyeLocation().getDirection().normalize().multiply(1.6));
                plugin.getAbilityManager().tagProjectile(ball, this);
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_SNOW_GOLEM_SHOOT, 1.0f, 0.8f);
                if (f.body != null) f.body.swingMainHand();
            }
            case "enderman" -> {
                if (now < f.nextAction) {
                    m.coolSound(p);
                    return;
                }
                if (teleport(p, Sound.ENTITY_ENDERMAN_TELEPORT)) f.nextAction = now + TELEPORT_MS.l();
                else m.flashError(p, "순간이동할 곳이 없습니다");
            }
            default -> {
            }
        }
        m.showActionBar(p);
    }

    /** 워든 음파 : 바라보는 방향 20m 위 모두 (벽 통과, 방어 무시) 공격력 300% */
    private void sonicBoom(Player p) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        World w = p.getWorld();
        Vector a = eye.toVector();
        double range = WaterShot.clip(w, a, dir, BOOM_RANGE.d());
        Vector b = a.clone().add(dir.clone().multiply(range));
        w.playSound(eye, Sound.ENTITY_WARDEN_SONIC_BOOM, 3.0f, 1.0f);
        for (double d = 1; d <= range; d += 1) {
            Vector at = a.clone().add(dir.clone().multiply(d));
            w.spawnParticle(Particle.SONIC_BOOM, at.getX(), at.getY(), at.getZ(), 1, 0, 0, 0, 0);
        }
        double dmg = StatBridge.getAttackDamage(p) * BOOM_RATIO.d();
        for (Entity e : w.getNearbyEntities(BoundingBox.of(a, b).expand(BOOM_WIDTH))) {
            if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(p, le)) continue;
            if (AbilityUtil.distanceToSegment(a, b, le) > BOOM_WIDTH) continue;
            AbilityUtil.pierceDamage(le, dmg, p);
        }
    }

    private void tickFuse(Player p, Form f) {
        f.fuse--;
        if (f.fuse > 0) return;
        f.fuse = -1;
        Location at = p.getLocation().add(0, 0.5, 0);
        World w = p.getWorld();
        w.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1);
        w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 2.0f, 1.0f);
        double atk = StatBridge.getAttackDamage(p);
        for (Entity e : w.getNearbyEntities(at, CREEPER_RADIUS.d(), CREEPER_RADIUS.d(), CREEPER_RADIUS.d())) {
            if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(p, le)) continue;
            double d = AbilityUtil.distanceToBody(at.toVector(), le);
            if (d > CREEPER_RADIUS.d()) continue;
            AbilityUtil.abilityDamage(le, atk * CREEPER_RATIO.d() * (1 - 0.5 * d / CREEPER_RADIUS.d()), p);
        }
        endForm(p, false, true);                 // 자폭하면 바로 풀림
    }

    private void shootFireball(Player p, boolean big) {
        AbilityUtil.useWear(p, null);
        Vector dir = p.getEyeLocation().getDirection().normalize();
        Projectile proj;
        if (big) {
            LargeFireball fb = p.launchProjectile(LargeFireball.class, dir.clone().multiply(0.8));
            fb.setYield(0);
            fb.setIsIncendiary(false);
            proj = fb;
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GHAST_SHOOT, 1.0f, 1.0f);
        } else {
            SmallFireball fb = p.launchProjectile(SmallFireball.class, dir.clone().multiply(1.2));
            fb.setIsIncendiary(false);
            proj = fb;
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1.0f, 1.0f);
        }
        plugin.getAbilityManager().tagProjectile(proj, this);
        fireballs.put(proj, big ? GHAST_RATIO.d() : BLAZE_RATIO.d());
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            fireballs.remove(proj);
            if (proj.isValid()) proj.remove();
        }, 100);
    }

    @Override
    public void onProjectileHit(Player shooter, ProjectileHitEvent event, AbilityManager manager) {
        Projectile proj = event.getEntity();
        Double ratio = fireballs.remove(proj);
        event.setCancelled(true);                // 바닐라 폭발 · 불 X
        proj.remove();
        if (ratio == null) ratio = 0.0;
        double atk = StatBridge.getAttackDamage(shooter) * ratio;
        Location at = proj.getLocation();
        World w = at.getWorld();
        if (proj instanceof org.bukkit.entity.LlamaSpit) {
            w.spawnParticle(Particle.SPIT, at, 6, 0.1, 0.1, 0.1, 0.02);
            if (event.getHitEntity() instanceof LivingEntity le && AbilityUtil.canHit(shooter, le)) {
                AbilityUtil.abilityDamage(le, StatBridge.getAttackDamage(shooter) * LLAMA_RATIO.d(), shooter, AbilityUtil.Kind.PROJECTILE, at.toVector().subtract(proj.getVelocity()));
            }
            return;
        }
        if (proj instanceof org.bukkit.entity.ShulkerBullet) {
            w.spawnParticle(Particle.EXPLOSION, at, 1);
            w.playSound(at, Sound.ENTITY_SHULKER_BULLET_HIT, 1.0f, 1.0f);
            if (event.getHitEntity() instanceof LivingEntity le && AbilityUtil.canHit(shooter, le)) {
                AbilityUtil.abilityDamage(le, StatBridge.getAttackDamage(shooter) * SHULKER_RATIO.d(), shooter, AbilityUtil.Kind.PROJECTILE, at.toVector().subtract(proj.getVelocity()));
                if (!AbilityUtil.isCcImmune(le)) le.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, SHULKER_LEVITATE, 0));
            }
            return;
        }
        if (proj instanceof org.bukkit.entity.Snowball) {
            w.spawnParticle(Particle.ITEM, at, 8, 0.1, 0.1, 0.1, 0.05, SNOWBALL_ITEM);
            if (event.getHitEntity() instanceof LivingEntity le && AbilityUtil.canHit(shooter, le)) {
                if (le instanceof org.bukkit.entity.Blaze) AbilityUtil.abilityDamage(le, SNOW_BLAZE_DAMAGE, shooter, AbilityUtil.Kind.PROJECTILE_EXTRA);
                else le.playHurtAnimation(0);
                Vector push = proj.getVelocity().setY(0);
                if (push.lengthSquared() > 1e-6) Cc.push(le, Cc.Type.KNOCKBACK, le.getVelocity().add(push.normalize().multiply(0.4).setY(0.15)));
            }
            return;
        }
        if (proj instanceof LargeFireball) {
            w.spawnParticle(Particle.EXPLOSION, at, 3, 0.5, 0.5, 0.5, 0);
            w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 1.1f);
            for (Entity e : w.getNearbyEntities(at, GHAST_RADIUS.d(), GHAST_RADIUS.d(), GHAST_RADIUS.d())) {
                if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(shooter, le)) continue;
                if (AbilityUtil.distanceToBody(at.toVector(), le) > GHAST_RADIUS.d()) continue;
                AbilityUtil.abilityDamage(le, atk, shooter, AbilityUtil.Kind.PROJECTILE, at.toVector());   // 폭발 중심
            }
        } else {
            w.spawnParticle(Particle.FLAME, at, 8, 0.2, 0.2, 0.2, 0.02);
            if (event.getHitEntity() instanceof LivingEntity le && AbilityUtil.canHit(shooter, le)) {
                AbilityUtil.abilityDamage(le, atk, shooter, AbilityUtil.Kind.PROJECTILE, at.toVector().subtract(proj.getVelocity()));
                le.setFireTicks(Math.max(le.getFireTicks(), 60));
            }
        }
    }

    /** 엔더맨 순간이동 : 바라보는 곳 (32m) 의 블록 위, 내 크기가 들어가는 자리 */
    private boolean teleport(Player p, Sound sound) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        RayTraceResult hit = p.getWorld().rayTraceBlocks(eye, dir, TELEPORT_RANGE.d(), FluidCollisionMode.NEVER, true);
        Vector end = hit != null ? hit.getHitPosition().subtract(dir.clone().multiply(0.4)) : eye.toVector().add(dir.clone().multiply(TELEPORT_RANGE.d()));
        BoundingBox box = p.getBoundingBox();
        double h = box.getHeight(), hw = box.getWidthX() / 2;
        for (int back = 0; back < 16; back++) {
            Vector at = end.clone().subtract(dir.clone().multiply(back * 0.8));
            Location floor = null;
            for (int down = 0; down <= 6; down++) {          // 아래로 바닥 찾기
                Location c = new Location(p.getWorld(), at.getX(), Math.floor(at.getY()) - down, at.getZ());
                if (c.getBlock().getRelative(0, -1, 0).isSolid()) {
                    floor = c;
                    break;
                }
            }
            if (floor == null) continue;
            BoundingBox nb = new BoundingBox(floor.getX() - hw, floor.getY(), floor.getZ() - hw, floor.getX() + hw, floor.getY() + h, floor.getZ() + hw);
            if (!AbilityUtil.canFit(p.getWorld(), nb, new Vector())) continue;
            Location from = p.getLocation();
            floor.setYaw(from.getYaw());
            floor.setPitch(from.getPitch());
            from.getWorld().spawnParticle(Particle.PORTAL, from.clone().add(0, h / 2, 0), 40, hw, h / 2, hw, 0.3);
            from.getWorld().playSound(from, sound, 1.0f, 1.0f);
            p.teleport(floor);
            p.setFallDistance(0);
            floor.getWorld().spawnParticle(Particle.PORTAL, floor.clone().add(0, h / 2, 0), 40, hw, h / 2, hw, 0.3);
            floor.getWorld().playSound(floor, sound, 1.0f, 1.0f);
            return true;
        }
        return false;
    }

    // ----- 소환사 · 개구리 · 파괴수 (2026-12-04) -----

    /** 소환사 : 바라보는 방향 일직선 이빨 16개 (앉기 = 내 둘레 2겹) — 이빨 하나에 공격력 80% */
    private void evokerFangs(Player p, Form f) {
        Location base = p.getLocation();
        double dmg = StatBridge.getAttackDamage(p) * FANG_RATIO.d();
        float yaw = base.getYaw();
        if (p.isSneaking()) {
            double a0 = Math.toRadians(yaw + 90);
            for (int i = 0; i < 5; i++) {
                double a = a0 + i * Math.PI * 2 / 5;
                spawnFang(p, base.getX() + Math.cos(a) * 1.5, base.getZ() + Math.sin(a) * 1.5, base.getY(), 0, dmg, yaw);
            }
            for (int i = 0; i < 8; i++) {
                double a = a0 + i * Math.PI * 2 / 8 + Math.PI / 8;
                spawnFang(p, base.getX() + Math.cos(a) * 2.5, base.getZ() + Math.sin(a) * 2.5, base.getY(), 3, dmg, yaw);
            }
        } else {
            Vector dir = AbilityUtil.horizontalForward(p);
            double y = base.getY();
            for (int i = 0; i < FANG_COUNT.i(); i++) {
                double d = 1.25 * (i + 1);
                Double ny = spawnFang(p, base.getX() + dir.getX() * d, base.getZ() + dir.getZ() * d, y, i, dmg, yaw);
                if (ny != null) y = ny;
            }
        }
        if (f.body instanceof org.bukkit.entity.Spellcaster sc) {
            sc.setSpell(org.bukkit.entity.Spellcaster.Spell.FANGS);       // 팔 들고 주문 거는 모습
            f.spellTicks = 20;
        }
        p.getWorld().playSound(base, Sound.ENTITY_EVOKER_CAST_SPELL, 1.0f, 1.0f);
    }

    /** 바닥을 찾아 이빨 하나 (위로 2칸 ~ 아래로 3칸). 바닥 높이를 돌려줌 (없으면 null) */
    private Double spawnFang(Player p, double x, double z, double y, int delay, double dmg, float yaw) {
        World w = p.getWorld();
        for (int dy = 2; dy >= -3; dy--) {
            Block at = w.getBlockAt((int) Math.floor(x), (int) Math.floor(y) + dy, (int) Math.floor(z));
            if (!at.isPassable() || !at.getRelative(0, -1, 0).isSolid()) continue;
            Location loc = new Location(w, x, at.getY(), z, yaw, 0);
            org.bukkit.entity.EvokerFangs fang = w.spawn(loc, org.bukkit.entity.EvokerFangs.class, e -> {
                e.setOwner(p);
                e.setAttackDelay(delay);
                e.setPersistent(false);
            });
            fangs.put(fang.getUniqueId(), dmg);
            UUID fid = fang.getUniqueId();
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> fangs.remove(fid), delay + 40L);
            return (double) at.getY();
        }
        return null;
    }

    /** 이빨 피해 = 내 공격력 기준으로 바꿈 */
    @EventHandler(priority = EventPriority.LOW)
    public void onFang(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof org.bukkit.entity.EvokerFangs fang)) return;
        Double dmg = fangs.get(fang.getUniqueId());
        if (dmg == null) return;
        event.setCancelled(true);
        if (bodies.containsKey(event.getEntity().getUniqueId())) return;
        if (!(fang.getOwner() instanceof Player p) || !p.isOnline()) return;
        if (event.getEntity() instanceof LivingEntity le && AbilityUtil.canHit(p, le)) AbilityUtil.abilityDamage(le, dmg, p);
    }

    /** 개구리 : 혀로 앞 5m 안 대상 하나를 때리고 끌어옴 (공격력 100%) */
    private void frogTongue(Player p, Form f) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        LivingEntity best = null;
        double bestAng = 30;
        for (Entity e : p.getNearbyEntities(TONGUE_RANGE.d(), TONGUE_RANGE.d(), TONGUE_RANGE.d())) {
            if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(p, le)) continue;
            Vector to = le.getBoundingBox().getCenter().subtract(eye.toVector());
            if (to.length() > TONGUE_RANGE.d() + le.getWidth() / 2) continue;
            double ang = Math.toDegrees(dir.angle(to));
            if (ang > bestAng || !p.hasLineOfSight(le)) continue;
            best = le;
            bestAng = ang;
        }
        if (f.body != null) {
            f.body.setPose(Pose.USING_TONGUE, true);
            f.tongueTicks = 10;
        }
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_FROG_TONGUE, 1.0f, 1.0f);
        if (best == null) return;
        AbilityUtil.abilityDamage(best, StatBridge.getAttackDamage(p) * TONGUE_RATIO.d(), p);
        Vector pull = p.getLocation().toVector().subtract(best.getLocation().toVector());
        if (pull.lengthSquared() > 1e-6 && !AbilityUtil.isCcImmune(best)) Cc.push(best, Cc.Type.PULL, pull.normalize().multiply(0.6).setY(0.25));
        p.getWorld().playSound(best.getLocation(), Sound.ENTITY_FROG_EAT, 1.0f, 1.0f);
    }

    /** 파괴수 : 포효 — 반경 4m 공격력 50% + 크게 밀쳐냄 */
    private void ravagerRoar(Player p, Form f) {
        Location at = p.getLocation();
        World w = p.getWorld();
        if (f.body != null) playMotion(f.body, EntityEffect.RAVAGER_ROARED);
        w.playSound(at, Sound.ENTITY_RAVAGER_ROAR, 1.5f, 1.0f);
        w.spawnParticle(Particle.POOF, at.clone().add(0, 1, 0), 40, ROAR_RADIUS.d() / 2, 0.5, ROAR_RADIUS.d() / 2, 0.1);
        double dmg = StatBridge.getAttackDamage(p) * ROAR_RATIO.d();
        for (Entity e : w.getNearbyEntities(at, ROAR_RADIUS.d(), ROAR_RADIUS.d(), ROAR_RADIUS.d())) {
            if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(p, le)) continue;
            if (AbilityUtil.distanceToBody(at.toVector(), le) > ROAR_RADIUS.d()) continue;
            AbilityUtil.abilityDamage(le, dmg, p);
            Vector push = le.getLocation().toVector().subtract(at.toVector()).setY(0);
            if (push.lengthSquared() < 1e-6) push = AbilityUtil.horizontalForward(p);
            if (!AbilityUtil.isCcImmune(le)) Cc.push(le, Cc.Type.KNOCKBACK, push.normalize().multiply(1.2).setY(0.45));
        }
    }

    /** 공격 모션 : 철골렘 · 파괴수 · 워든 · 호글린 · 조글린 = 그 몹 공격 동작, 나머지 = 팔 휘두르기 + 1초 동안 공격 자세 (좀비 팔 들기 등) */
    private void attackMotion(Form f) {
        LivingEntity b = f.body;
        EntityEffect fx = switch (f.key) {
            case "iron_golem" -> EntityEffect.IRON_GOLEN_ATTACK;
            case "ravager" -> EntityEffect.RAVAGER_ATTACK;
            case "warden" -> EntityEffect.WARDEN_ATTACK;
            case "hoglin" -> EntityEffect.HOGLIN_ATTACK;
            case "zoglin" -> EntityEffect.ZOGLIN_ATTACK;
            default -> null;
        };
        if (fx != null && playMotion(b, fx)) return;
        b.swingMainHand();
        if (b instanceof Mob mob) {
            mob.setAggressive(true);
            f.aggroTicks = 20;
        }
    }

    private static boolean playMotion(LivingEntity b, EntityEffect fx) {
        try {
            b.playEffect(fx);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    /** 매 틱 몸 모션 : 개구리 혀 · 주문 · 공격 자세 풀기, 토끼는 움직이면 깡충 */
    private void tickMotion(Player p, Form f) {
        LivingEntity b = f.body;
        Location now = p.getLocation();
        boolean ground = p.isOnGround();
        if (b != null) {
            if (f.tongueTicks > 0 && --f.tongueTicks == 0) b.setPose(Pose.STANDING, false);
            if (f.aiPulse > 0 && --f.aiPulse == 0 && b instanceof Mob mob) mob.setAI(false);
            if (f.angry && f.tick % 100 == 0 && b instanceof org.bukkit.entity.Wolf wf) wf.setAngry(true);   // 화남 시간이 끝나지 않게
            if (f.peekTicks > 0 && --f.peekTicks == 0 && b instanceof org.bukkit.entity.Shulker sh) sh.setPeek(0f);
            if (f.drinkTicks > 0 && --f.drinkTicks == 0) traderVanish(p, f);
            if (f.invisUntil > 0 && System.currentTimeMillis() >= f.invisUntil) {
                f.invisUntil = 0;
                for (Player o : plugin.getServer().getOnlinePlayers()) if (o != p) o.showEntity(plugin, b);
            }
            if (f.spellTicks > 0 && --f.spellTicks == 0 && b instanceof org.bukkit.entity.Spellcaster sc) sc.setSpell(org.bukkit.entity.Spellcaster.Spell.NONE);
            if (f.aggroTicks > 0 && --f.aggroTicks == 0 && b instanceof Mob mob) mob.setAggressive(false);
            if (b instanceof org.bukkit.entity.Rabbit && f.lastLoc != null && f.lastLoc.getWorld() == now.getWorld()) {
                double dx = now.getX() - f.lastLoc.getX(), dz = now.getZ() - f.lastLoc.getZ();
                boolean moving = dx * dx + dz * dz > 0.0025;
                boolean jumped = f.wasOnGround && !ground && now.getY() > f.lastLoc.getY();
                if (jumped || moving && ground && f.tick - f.lastHop >= 8) {
                    playMotion(b, EntityEffect.RABBIT_JUMP);
                    f.lastHop = f.tick;
                }
            }
        }
        f.wasOnGround = ground;
        f.lastLoc = now;
    }

    /** 엔더맨 : 앉기 = 바라보는 블록 들기 / 들고 있으면 놓기 */
    @EventHandler(ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        Player p = event.getPlayer();
        Form f = forms.get(p.getUniqueId());
        if (f != null && SITTERS.contains(f.key)) {          // 늑대 · 오실롯 · 고양이 · 여우 : 앉기 토글
            f.sitting = !f.sitting;
            if (f.sitting) PlayerSpeed.lock(p, "clone_sit");
            else PlayerSpeed.clear(p, "clone_sit");
            if (f.body instanceof org.bukkit.entity.Sittable s) s.setSitting(f.sitting);
            plugin.getAbilityManager().showActionBar(p);
            return;
        }
        if (f == null || !f.key.equals("enderman")) return;
        AbilityManager m = plugin.getAbilityManager();
        if (p.getGameMode() == GameMode.ADVENTURE) {
            m.flashError(p, "모험 모드에서는 블록을 들 수 없습니다");
            return;
        }
        double range = value(p, Attribute.BLOCK_INTERACTION_RANGE, 4.5);
        RayTraceResult hit = p.rayTraceBlocks(range, FluidCollisionMode.NEVER);
        if (hit == null || hit.getHitBlock() == null) return;
        Block b = hit.getHitBlock();
        if (f.carried == null) {
            Material type = b.getType();
            if (type.isAir() || !type.isSolid() && !type.isBlock() || NO_PICK.contains(type) || type.getHardness() < 0
                    || b.isLiquid() || b.getState() instanceof TileState) {
                m.flashError(p, "들 수 없는 블록입니다");
                return;
            }
            BlockBreakEvent check = new BlockBreakEvent(b, p);
            check.setDropItems(false);
            plugin.getServer().getPluginManager().callEvent(check);
            if (check.isCancelled()) return;
            f.carried = b.getBlockData();
            b.setType(Material.AIR);
            p.getWorld().playSound(b.getLocation(), f.carried.getSoundGroup().getBreakSound(), 1.0f, 1.0f);
            if (f.body instanceof Enderman en) en.setCarriedBlock(f.carried);
        } else {
            Block place = hit.getHitBlockFace() == null ? null : b.getRelative(hit.getHitBlockFace());
            if (place == null || !(place.getType().isAir() || place.isReplaceable())) {
                m.flashError(p, "여기에는 놓을 수 없습니다");
                return;
            }
            BoundingBox cell = BoundingBox.of(place);
            for (Entity e : place.getWorld().getNearbyEntities(cell)) {
                if (e instanceof LivingEntity && !bodies.containsKey(e.getUniqueId())) {
                    m.flashError(p, "여기에는 놓을 수 없습니다");
                    return;
                }
            }
            place.setBlockData(f.carried, true);
            p.getWorld().playSound(place.getLocation(), f.carried.getSoundGroup().getPlaceSound(), 1.0f, 1.0f);
            f.carried = null;
            if (f.body instanceof Enderman en) en.setCarriedBlock(null);
        }
        m.showActionBar(p);
    }

    // =========================================================================
    // 해제
    // =========================================================================

    /** died = 죽어서 풀림 (쿨타임 60초), heal = 3초 뒤 20% 회복 */
    private void endForm(Player p, boolean died, boolean heal) {
        Form f = forms.remove(p.getUniqueId());
        if (f == null || f.ending) return;
        f.ending = true;
        if (f.task != null) f.task.cancel();
        AbilityManager m = plugin.getAbilityManager();
        double ratio = Math.max(0.01, Math.min(1, p.getHealth() / Math.max(1, value(p, Attribute.MAX_HEALTH, 20))));

        // 몸
        if (f.body != null) {
            bodies.remove(f.body.getUniqueId());
            p.getWorld().spawnParticle(Particle.POOF, f.body.getLocation().add(0, f.body.getHeight() / 2, 0), 20, 0.3, 0.5, 0.3, 0.02);
            f.body.remove();
        }
        if (f.bar != null) p.hideBossBar(f.bar);
        for (Player o : plugin.getServer().getOnlinePlayers()) if (o != p) o.showPlayer(plugin, p);

        // 능력 (플레이어 변신)
        if (f.isPlayer) {
            if (f.copied != null) f.copied.clear(p.getUniqueId());     // 무장 아이템 회수 · 핫바 되돌림 · 넣어 둔 아이템 돌려줌
            m.setOverride(p, null);
            if (f.cdBackup != null) m.putCooldowns(p, f.cdBackup);
            StatBridge.setPartner(p, null);
        }

        // 엔더맨이 들고 있던 블록 → 아이템으로
        if (f.carried != null) giveOrDrop(p, new ItemStack(f.carried.getPlacementMaterial()));

        // 스탯 · 크기 · 특성
        for (NamespacedKey k : List.of(kHp, kAtk, kArmor, kTough, kJump, kKnock, kScale, kSpeed)) removeMod(p, k);
        PlayerSpeed.clear(p, "clone");
        PlayerSpeed.clear(p, "clone_sit");
        for (PotionEffectType t : f.addedEffects) {
            PotionEffect e = p.getPotionEffect(t);
            if (e != null && e.isInfinite()) p.removePotionEffect(t);
        }
        if (f.landDry) p.setRemainingAir(p.getMaximumAir());
        if (f.flight && p.getGameMode() != GameMode.CREATIVE && p.getGameMode() != GameMode.SPECTATOR) {
            if (p.isFlying()) noFallUntil.put(p.getUniqueId(), System.currentTimeMillis() + NO_FALL_MS);
            p.setFlying(false);
            p.setAllowFlight(false);
        }

        // 갑옷 되돌리기
        if (f.armorBackup != null && !died) p.getInventory().setArmorContents(cloneAll(f.armorBackup));
        else if (f.armorBackup != null) restoreArmorAfterDeathPop(p, f.armorBackup);
        p.getPersistentDataContainer().remove(kBackup);

        double max = value(p, Attribute.MAX_HEALTH, 20);
        if (!p.isDead()) p.setHealth(Math.max(0.5, Math.min(max, max * ratio)));
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.0f, 1.4f);

        m.setCooldown(p, Cool.AB, died ? DEATH_COOLDOWN.d() : COOLDOWN.d());
        if (heal || died) {
            BukkitTask old = heals.remove(p.getUniqueId());
            if (old != null) old.cancel();
            heals.put(p.getUniqueId(), plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                heals.remove(p.getUniqueId());
                if (!p.isOnline() || p.isDead()) return;
                double mh = value(p, Attribute.MAX_HEALTH, 20);
                p.setHealth(Math.min(mh, p.getHealth() + mh * END_HEAL.d()));
                p.getWorld().spawnParticle(Particle.HEART, p.getLocation().add(0, p.getHeight() + 0.3, 0), 4, 0.3, 0.2, 0.3, 0);
            }, END_HEAL_DELAY.i()));
        }
        m.showActionBar(p);
    }

    private void restoreArmorAfterDeathPop(Player p, ItemStack[] backup) {
        p.getInventory().setArmorContents(cloneAll(backup));
    }

    // =========================================================================
    // 이벤트
    // =========================================================================

    /** 채팅 "." = 해제 (메시지는 안 보냄) */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player p = event.getPlayer();
        if (!forms.containsKey(p.getUniqueId())) return;
        if (!PlainTextComponentSerializer.plainText().serialize(event.message()).trim().equals(".")) return;
        event.setCancelled(true);
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (forms.containsKey(p.getUniqueId())) endForm(p, false, true);
        });
    }

    /** 변신 중 죽음 = 불사의 토템처럼 (진짜 토템은 안 씀) → 원래 모습 */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLethal(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || !forms.containsKey(p.getUniqueId())) return;
        var cause = event.getCause();
        if (cause == EntityDamageEvent.DamageCause.VOID || cause == EntityDamageEvent.DamageCause.KILL) return;
        if (event.getFinalDamage() < p.getHealth()) return;
        event.setCancelled(true);
        endForm(p, true, false);
        p.setHealth(1.0);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 900, 1));
        p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 100, 1));
        p.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 800, 0));
        p.setFireTicks(0);
        p.playEffect(EntityEffect.PROTECTED_FROM_DEATH);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, 1.0f, 1.0f);
    }

    /** 진짜로 죽음 (공허 등) — 복사한 갑옷은 떨어뜨리지 않고 원래 갑옷으로 */
    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        BukkitTask heal = heals.remove(p.getUniqueId());
        if (heal != null) heal.cancel();                 // 회복 대기 중 죽으면 회복 X
        Form f = forms.get(p.getUniqueId());
        if (f == null) return;
        event.getDrops().removeIf(this::isCopy);
        ItemStack[] backup = f.armorBackup;
        f.armorBackup = null;
        endForm(p, true, false);
        if (backup == null) return;
        if (event.getKeepInventory()) p.getInventory().setArmorContents(cloneAll(backup));
        else {
            p.getInventory().setArmorContents(new ItemStack[4]);
            for (ItemStack it : backup) if (it != null && !it.getType().isAir()) event.getDrops().add(it.clone());
        }
    }

    /** 복제한 대상이 죽으면 바로 풀림 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onTargetDeath(EntityDeathEvent event) {
        UUID dead = event.getEntity().getUniqueId();
        for (Map.Entry<UUID, Form> e : new ArrayList<>(forms.entrySet())) {
            if (!dead.equals(e.getValue().targetId)) continue;
            Player p = plugin.getServer().getPlayer(e.getKey());
            if (p != null) {
                p.sendMessage(Component.text("복제한 대상이 죽어 변신이 풀렸습니다", NamedTextColor.GRAY));
                endForm(p, false, true);
            }
        }
    }

    /** 몸을 때린 근접 · 투사체 → 주인에게. 그 밖의 피해 (폭발 · 환경) 는 몸이 무시 */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onBodyDamage(EntityDamageEvent event) {
        UUID owner = bodies.get(event.getEntity().getUniqueId());
        if (owner == null) return;
        event.setCancelled(true);
        if (!(event instanceof EntityDamageByEntityEvent ev)) return;
        var cause = ev.getCause();
        if (cause != EntityDamageEvent.DamageCause.ENTITY_ATTACK && cause != EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK
                && cause != EntityDamageEvent.DamageCause.PROJECTILE) return;
        Player p = plugin.getServer().getPlayer(owner);
        if (p == null || p.isDead()) return;
        Entity attacker = ev.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Entity s ? s : ev.getDamager();
        if (attacker == p) return;
        if (ev.getDamager() instanceof Projectile pr) pr.remove();
        p.damage(ev.getDamage(), ev.getDamageSource());
    }

    /** 맞으면 그 몹의 아픈 소리 + 몸이 빨개짐 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        Form f = forms.get(p.getUniqueId());
        if (f == null || f.body == null || event.getFinalDamage() <= 0 || f.invisUntil > 0) return;
        f.body.playHurtAnimation(p.getLocation().getYaw());
        if (!f.isPlayer) {
            Sound s = f.body.getHurtSound();
            if (s != null) p.getWorld().playSound(p.getLocation(), s, 1.0f, 1.0f);
        }
    }

    /** 공격력이 없는 몹 = 공격 X (능력 피해는 그대로) */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPassiveAttack(EntityDamageByEntityEvent event) {
        if (AbilityUtil.isDealingAbilityDamage()) return;
        Entity d = event.getDamager();
        Entity attacker = d instanceof Projectile pr && pr.getShooter() instanceof Entity s ? s : d;
        if (!(attacker instanceof Player p)) return;
        Form f = forms.get(p.getUniqueId());
        if (f == null || !f.passive) return;
        event.setCancelled(true);
        if (d == p && event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK) leftAction(p, f);   // 엔티티를 친 좌클릭도 좌클릭 기술로
    }

    /** 허공 · 블록 좌클릭 (셜커 · 마녀) — 블록 부수기는 막지 않음 */
    @Override
    public boolean onLeftClick(Player p, AbilityManager m) {
        Form f = forms.get(p.getUniqueId());
        if (f != null && !f.isPlayer) leftAction(p, f);
        return false;
    }

    private String leftReady(Form f) {
        long cd = Math.max(0, f.nextLeft - System.currentTimeMillis());
        return cd > 0 ? String.format("%.1f초", cd / 1000.0) : "준비";
    }

    private void leftAction(Player p, Form f) {
        if (!f.key.equals("shulker") && !f.key.equals("witch")) return;
        long now = System.currentTimeMillis();
        if (now < f.nextLeft) return;
        if (f.key.equals("shulker")) {
            LivingEntity t = aimTarget(p, SHULKER_RANGE.d(), 25);
            if (t == null) {
                plugin.getAbilityManager().flashError(p, "유도할 대상이 없습니다");
                return;
            }
            f.nextLeft = now + SHULKER_MS.l();
            Location eye = p.getEyeLocation();
            AbilityUtil.useWear(p, null);
            org.bukkit.entity.ShulkerBullet b = p.getWorld().spawn(eye.clone().add(eye.getDirection().multiply(0.6)), org.bukkit.entity.ShulkerBullet.class, e -> {
                e.setShooter(p);
                e.setTarget(t);
            });
            plugin.getAbilityManager().tagProjectile(b, this);
            p.getWorld().playSound(eye, Sound.ENTITY_SHULKER_SHOOT, 1.0f, 1.0f);
            if (f.body instanceof org.bukkit.entity.Shulker sh) {
                sh.setPeek(1f);
                f.peekTicks = 20;
            }
        } else {
            f.nextLeft = now + AbilityUtil.attackInterval(p, WITCH_MS.l());
            WitchPotion wp = WitchPotion.values()[f.potion];
            ItemStack item = new ItemStack(Material.SPLASH_POTION);
            org.bukkit.inventory.meta.PotionMeta pm = (org.bukkit.inventory.meta.PotionMeta) item.getItemMeta();
            pm.setBasePotionType(wp.type);
            item.setItemMeta(pm);
            AbilityUtil.useWear(p, null);
            org.bukkit.entity.ThrownPotion tp = p.launchProjectile(org.bukkit.entity.SplashPotion.class, p.getEyeLocation().getDirection().normalize().multiply(0.75).add(new Vector(0, 0.15, 0)));
            tp.setItem(item);
            potions.put(tp.getUniqueId(), wp);
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_WITCH_THROW, 1.0f, 1.0f);
            if (f.body != null) f.body.swingMainHand();
        }
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 마녀 포션 효과 = 직접 (바닐라 효과는 0) */
    @EventHandler(ignoreCancelled = true)
    public void onSplash(org.bukkit.event.entity.PotionSplashEvent event) {
        WitchPotion wp = potions.remove(event.getPotion().getUniqueId());
        if (wp == null || !(event.getPotion().getShooter() instanceof Player p)) return;
        double atk = StatBridge.getAttackDamage(p);
        for (LivingEntity le : new ArrayList<>(event.getAffectedEntities())) {
            double k = event.getIntensity(le);
            event.setIntensity(le, 0);
            if (bodies.containsKey(le.getUniqueId()) || k <= 0) continue;
            if (wp == WitchPotion.HEAL) {
                AttributeInstance mh = le.getAttribute(Attribute.MAX_HEALTH);
                if (mh != null && !le.isDead()) le.setHealth(Math.min(mh.getValue(), le.getHealth() + WITCH_HEAL.d() * k));
                continue;
            }
            if (!AbilityUtil.canHit(p, le)) continue;
            switch (wp) {
                case DAMAGE -> AbilityUtil.abilityDamage(le, atk * WITCH_DAMAGE_RATIO.d() * k, p, AbilityUtil.Kind.PROJECTILE, event.getPotion().getLocation().toVector());   // 물약이 깨진 곳
                case POISON -> le.addPotionEffect(new PotionEffect(PotionEffectType.POISON, (int) (100 * k), 0));
                case SLOW -> le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, (int) (80 * k), 1));
                case WEAK -> le.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, (int) (100 * k), 0));
                default -> {
                }
            }
        }
    }

    /** 조준점에서 deg 도 안, range 안의 가장 가까운 (각도) 대상 */
    private LivingEntity aimTarget(Player p, double range, double deg) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        LivingEntity best = null;
        double bestAng = deg;
        for (Entity e : p.getNearbyEntities(range, range, range)) {
            if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(p, le)) continue;
            Vector to = le.getBoundingBox().getCenter().subtract(eye.toVector());
            if (to.length() > range) continue;
            double ang = Math.toDegrees(dir.angle(to));
            if (ang > bestAng || !p.hasLineOfSight(le)) continue;
            best = le;
            bestAng = ang;
        }
        return best;
    }

    /** 양 : 풀 뜯기 (그동안 속박 2초) → 발밑 잔디 블록은 흙으로, 털이 다시 자람 */
    private void sheepEat(Player p, Form f) {
        if (f.body != null) playMotion(f.body, EntityEffect.SHEEP_EAT_GRASS);
        org.ratta.minecraftCookieAbility.ability.Root.apply(p, SHEEP_MS);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (forms.get(p.getUniqueId()) != f) return;
            Block feet = p.getLocation().getBlock(), below = feet.getRelative(0, -1, 0);
            boolean ate = false;
            if (feet.getType() == Material.SHORT_GRASS || feet.getType() == Material.TALL_GRASS) {
                feet.setType(Material.AIR);
                ate = true;
            } else if (below.getType() == Material.GRASS_BLOCK && p.getGameMode() != GameMode.ADVENTURE) {
                below.setType(Material.DIRT);
                ate = true;
            }
            if (ate) {
                p.getWorld().playSound(p.getLocation(), Sound.BLOCK_GRASS_BREAK, 1.0f, 1.0f);
                p.getWorld().spawnParticle(Particle.BLOCK, p.getLocation(), 12, 0.3, 0.05, 0.3, Material.GRASS_BLOCK.createBlockData());
                if (f.body instanceof org.bukkit.entity.Sheep sh) sh.setSheared(false);
            }
        }, SHEEP_MS / 50);
    }

    /** 떠돌이 상인 : 다 마시면 몸이 모두에게서 사라짐 (흔적 X) */
    private void traderVanish(Player p, Form f) {
        LivingEntity b = f.body;
        if (b == null) return;
        if (b.getEquipment() != null) b.getEquipment().setItemInMainHand(null);
        b.clearActiveItem();
        f.invisUntil = System.currentTimeMillis() + TRADER_INVIS_MS;
        for (Player o : plugin.getServer().getOnlinePlayers()) if (o != p) o.hideEntity(plugin, b);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
        Long until = noFallUntil.remove(p.getUniqueId());
        if (until != null && until > System.currentTimeMillis()) event.setCancelled(true);
    }

    /** 같은 종류의 몹은 나를 노리지 않음 */
    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (!(event.getTarget() instanceof Player p)) return;
        Form f = forms.get(p.getUniqueId());
        if (f != null && !f.isPlayer && event.getEntity().getType().getKey().getKey().equals(f.key)) event.setCancelled(true);
    }

    /** 스켈레톤류 : 화살이 1개라도 있으면 안 줄어듦 */
    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        Form f = forms.get(p.getUniqueId());
        if (f == null || !f.skeleton) return;
        event.setConsumeItem(false);
        if (event.getProjectile() instanceof AbstractArrow arrow) arrow.setPickupStatus(AbstractArrow.PickupStatus.CREATIVE_ONLY);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p && forms.containsKey(p.getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (forms.containsKey(event.getPlayer().getUniqueId()) || isCopy(event.getItemDrop().getItemStack())) event.setCancelled(true);
    }

    /** 갑옷 칸 잠금 */
    @EventHandler(ignoreCancelled = true)
    public void onArmorClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p) || !forms.containsKey(p.getUniqueId())) {
            if (isCopy(event.getCurrentItem()) || isCopy(event.getCursor())) event.setCancelled(true);   // 혹시 남은 복사본
            return;
        }
        if (event.getSlotType() == InventoryType.SlotType.ARMOR) {
            event.setCancelled(true);
            return;
        }
        if (event.isShiftClick() && isArmor(event.getCurrentItem())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onArmorDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player p) || !forms.containsKey(p.getUniqueId())) return;
        if (event.getView().getType() != InventoryType.CRAFTING) return;
        for (int raw : event.getRawSlots()) {
            if (raw >= 5 && raw <= 8) {
                event.setCancelled(true);
                return;
            }
        }
    }

    /** 손에 든 갑옷 우클릭으로 바꿔 입기 X */
    @EventHandler(priority = EventPriority.LOW)
    public void onEquipClick(PlayerInteractEvent event) {
        if (!forms.containsKey(event.getPlayer().getUniqueId())) return;
        if (event.getAction().isRightClick() && isArmor(event.getItem())) event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
    }

    @EventHandler(ignoreCancelled = true)
    public void onWear(PlayerItemDamageEvent event) {
        if (isCopy(event.getItem())) event.setCancelled(true);       // 복사한 갑옷은 내구도 X
    }

    /** 플레이어 복제 : 몸 (마네킹) 이 내 양손 아이템 (방패 등 왼손 포함) + 방패 들기 · 활 당기기 같은 사용 자세를 그대로 (바뀔 때만 보냄, 2026-12-04) */
    private void syncHands(Player p, Form f, Mannequin mq) {
        EntityEquipment eq = mq.getEquipment();
        if (eq == null) return;
        ItemStack main = p.getInventory().getItemInMainHand(), off = p.getInventory().getItemInOffHand();
        if (!same(eq.getItemInMainHand(), main)) eq.setItemInMainHand(cloneOrNull(main));
        if (!same(eq.getItemInOffHand(), off)) eq.setItemInOffHand(cloneOrNull(off));
        EquipmentSlot raised = p.isHandRaised() ? p.getHandRaised() : null;
        EquipmentSlot bodyRaised = mq.hasActiveItem() ? mq.getActiveItemHand() : null;
        if (raised != bodyRaised) {
            if (bodyRaised != null) mq.clearActiveItem();
            if (raised != null) mq.startUsingItem(raised);
        }
    }

    private static boolean same(ItemStack a, ItemStack b) {
        boolean ea = a == null || a.getType().isAir(), eb = b == null || b.getType().isAir();
        if (ea || eb) return ea == eb;
        return a.getAmount() == b.getAmount() && a.isSimilar(b);
    }

    /** 몸 (주민 등) 과 상호작용 X */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onBodyInteract(PlayerInteractEntityEvent event) {
        UUID owner = bodies.get(event.getRightClicked().getUniqueId());
        if (owner == null) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        Form f = forms.get(owner);
        Player p = plugin.getServer().getPlayer(owner);
        if (f == null || p == null || !f.key.equals("allay")) return;
        // 알레이 : 우클릭한 사람의 손 아이템 1개를 받음 → 내 인벤토리로 (돌려받기 X)
        Player giver = event.getPlayer();
        ItemStack hand = giver.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) return;
        ItemStack one = hand.clone();
        one.setAmount(1);
        hand.setAmount(hand.getAmount() - 1);
        giveOrDrop(p, one);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ALLAY_ITEM_GIVEN, 1.0f, 1.0f);
        p.sendMessage(Component.text(giver.getName() + " 님이 " + one.getType().getKey().getKey() + " 을(를) 주었습니다", NamedTextColor.AQUA));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBodyInteractAt(PlayerInteractAtEntityEvent event) {
        if (bodies.containsKey(event.getRightClicked().getUniqueId())) event.setCancelled(true);
    }

    /** 몸은 아무도 노리지 않음 (크리퍼 취소로 AI 를 잠깐 켤 때) */
    @EventHandler(ignoreCancelled = true)
    public void onBodyTarget(org.bukkit.event.entity.EntityTargetEvent event) {
        if (bodies.containsKey(event.getEntity().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBodyPrime(org.bukkit.event.entity.ExplosionPrimeEvent event) {
        if (bodies.containsKey(event.getEntity().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBodyExplode(EntityExplodeEvent event) {
        if (bodies.containsKey(event.getEntity().getUniqueId())) event.setCancelled(true);
    }

    /** 휘두르면 몸도 휘두름 */
    @EventHandler(ignoreCancelled = true)
    public void onSwing(PlayerAnimationEvent event) {
        Form f = forms.get(event.getPlayer().getUniqueId());
        if (f != null && f.body != null) attackMotion(f);
    }

    /** 새로 들어온 사람에게도 숨김 + 서버가 꺼지는 중 변신했던 사람 되돌림 */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player j = event.getPlayer();
        for (UUID id : forms.keySet()) {
            Player p = plugin.getServer().getPlayer(id);
            if (p != null && p != j) {
                j.hidePlayer(plugin, p);
                Form fo = forms.get(id);
                if (fo.invisUntil > 0 && fo.body != null) j.hideEntity(plugin, fo.body);
            }
        }
        byte[] data = j.getPersistentDataContainer().get(kBackup, PersistentDataType.BYTE_ARRAY);
        if (data == null || forms.containsKey(j.getUniqueId())) return;
        try {
            j.getInventory().setArmorContents(ItemStack.deserializeItemsFromBytes(data));
        } catch (Exception ex) {
            plugin.getLogger().warning("복제 갑옷 되돌리기 실패: " + j.getName() + " " + ex.getMessage());
        }
        for (ItemStack it : j.getInventory().getContents()) if (isCopy(it)) it.setAmount(0);
        j.getPersistentDataContainer().remove(kBackup);
        for (NamespacedKey k : List.of(kHp, kAtk, kArmor, kTough, kJump, kKnock, kScale, kSpeed)) removeMod(j, k);
        PlayerSpeed.clear(j, "clone");
        PlayerSpeed.clear(j, "clone_sit");
        for (PotionEffectType t : List.of(PotionEffectType.WATER_BREATHING, PotionEffectType.FIRE_RESISTANCE, PotionEffectType.SLOW_FALLING)) {
            PotionEffect e = j.getPotionEffect(t);
            if (e != null && e.isInfinite()) j.removePotionEffect(t);
        }
        if (j.getGameMode() == GameMode.SURVIVAL || j.getGameMode() == GameMode.ADVENTURE) j.setAllowFlight(false);
        double max = value(j, Attribute.MAX_HEALTH, 20);
        if (j.getHealth() > max) j.setHealth(max);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (UUID id : new ArrayList<>(forms.keySet())) {
            Player p = plugin.getServer().getPlayer(id);
            if (p != null) endForm(p, false, false);
        }
    }

    // =========================================================================
    // 정리
    // =========================================================================

    @Override
    public void clear(UUID uuid) {
        Scan s = scans.remove(uuid);
        if (s != null && s.task != null) s.task.cancel();
        Player p = plugin.getServer().getPlayer(uuid);
        if (p != null && forms.containsKey(uuid)) endForm(p, false, false);
    }

    @Override
    public void interrupt(Player player) {
        Scan s = scans.remove(player.getUniqueId());      // 경직 = 스캔만 끊김 (변신은 유지)
        if (s != null && s.task != null) s.task.cancel();
    }

    // =========================================================================
    // 도우미
    // =========================================================================

    private static double value(LivingEntity e, Attribute a, double def) {
        AttributeInstance i = e.getAttribute(a);
        return i == null ? def : i.getValue();
    }

    private static double base(LivingEntity e, Attribute a) {
        AttributeInstance i = e.getAttribute(a);
        return i == null ? 0 : i.getBaseValue();
    }

    private static void addMod(Player p, Attribute a, NamespacedKey key, double amount) {
        AttributeInstance i = p.getAttribute(a);
        if (i == null) return;
        i.removeModifier(key);
        if (Math.abs(amount) > 1e-6) i.addModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.ADD_NUMBER));
    }

    private static void removeMod(Player p, NamespacedKey key) {
        for (Attribute a : List.of(Attribute.MAX_HEALTH, Attribute.ATTACK_DAMAGE, Attribute.ARMOR, Attribute.ARMOR_TOUGHNESS,
                Attribute.JUMP_STRENGTH, Attribute.KNOCKBACK_RESISTANCE, Attribute.SCALE, Attribute.ATTACK_SPEED)) {
            AttributeInstance i = p.getAttribute(a);
            if (i != null) i.removeModifier(key);
        }
    }

    private void addEffect(Player p, Form f, PotionEffectType t) {
        if (p.hasPotionEffect(t)) return;
        p.addPotionEffect(new PotionEffect(t, PotionEffect.INFINITE_DURATION, 0, false, false, true));
        f.addedEffects.add(t);
    }

    private ItemStack markCopy(ItemStack it) {
        if (it == null || it.getType().isAir()) return null;
        ItemStack c = it.clone();
        ItemMeta meta = c.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(kCopy, PersistentDataType.BYTE, (byte) 1);
            c.setItemMeta(meta);
        }
        return c;
    }

    private boolean isCopy(ItemStack it) {
        return it != null && !it.getType().isAir() && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(kCopy, PersistentDataType.BYTE);
    }

    private static boolean isArmor(ItemStack it) {
        if (it == null || it.getType().isAir()) return false;
        EquipmentSlot slot = it.getType().getEquipmentSlot();
        return slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST || slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET;
    }

    private static ItemStack[] cloneAll(ItemStack[] items) {
        ItemStack[] out = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) out[i] = cloneOrNull(items[i]);
        return out;
    }

    private static ItemStack cloneOrNull(ItemStack it) {
        return it == null ? null : it.clone();
    }

    private static void giveOrDrop(Player p, ItemStack it) {
        for (ItemStack left : p.getInventory().addItem(it).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
    }

    private static String prettyName(String key) {
        return key.replace('_', ' ');
    }
}
