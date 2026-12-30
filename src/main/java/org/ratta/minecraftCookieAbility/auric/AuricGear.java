package org.ratta.minecraftCookieAbility.auric;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityAirChangeEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.PlayerItemMendEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.stat.Disarm;
import org.ratta.minecraftCookieAbility.stat.StatEffects;
import org.bukkit.block.BlockFace;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.EquipmentSlot;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.util.concurrent.ThreadLocalRandom;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Auric 시리즈 효과 v8 (2026-11-17). 데이터팩 (auric_datapack_v8) 은 아이템 · 조합법 · 화살 피해만, 효과는 전부 여기.
 * 밸런스표 : https://claude.ai/artifact/39AUXpwxouyAisXmkpNPCy
 *
 * 아이템 구분 : custom_data 의 auric_series / auric_item (아이템 컴포넌트 문자열에서 읽음). 종류 = auric_item 의 '_' 뒤.
 *   쏜 투사체에는 PDC 로 시리즈 · 아이템 표시 → 활 · 석궁 피해도 무기 효과를 받음.
 *
 * 무기 · 도구 : 같은 시리즈면 스택 공유 (자수정만 무기 · 도구 따로). 별이 아닌 시리즈 무기 · 도구는 인벤토리에 한 시리즈만.
 * 갑옷 : 시리즈마다 착용 수 (1~4) 와 토큰을 따로. 착용 수가 줄면 토큰 삭제.
 *
 * 수지 / 눈물바랜 : 초당 1스택 (최대 17). 대상 시야 ±37.5도 밖 / 안에서 때리면 피해 +10%×스택, 3스택 소모 (0.2초 재소모 불가).
 *                  채굴 = 파괴 속도 +20%×스택, 블록마다 5스택. 갑옷 = 내 시야 안 / 밖에서 맞으면 −0.25×착용×스택/17, 4스택 소모.
 *                  갑옷 스택은 2초간 안 맞으면 초당 1.
 * 프로스트 : 초당 1스택 (최대 6). 3스택 이상이면 1.5초 속박 (3스택), 속박된 대상 피해 +20%×스택.
 *           채굴 = 캐기 시작할 때 1스택 → 그 블록 +200%. 갑옷 = 3초마다 1토큰 (최대 6), 피해 · 속박 무효 (5 − 착용 토큰).
 * 프리즈머린 : 때릴 때마다 1토큰 (간격 없음, 2026-12-01), 3토큰이면 0.5초 뒤 3번 피해 합만큼 추가 피해 → 추가 피해 뒤 1초까지 안 쌓임, 5초간 안 때리면 초기화.
 *             채굴 = 물속 +200%. 갑옷 = 산소 소모 −25%×착용, (7 − 착용)번째 피해 무효, 10초간 안 맞으면 초기화.
 * 비취 / 마그마 : 2.7초마다 1중첩 (최대 20, 피해를 준 뒤 1초 동안은 안 참). 피해 × (1 + 0.75 + 대상 잃은 / 남은 체력 비율 × 중첩/10), 맞힐 때마다 10중첩 소모.
 *                채굴 = +0.75 + 중첩/5 × ((60−경도)/60 | 경도/60), 경도는 60까지, 블록마다 1중첩 (1.5초 간격).
 *                갑옷 = −0.15×착용 × 내 잃은 / 남은 체력 비율.
 * 체리 블라썸 : 직접 때린 대상에 7초 간섭 (0.8초마다 벚꽃잎). 체리로 피해를 주면 다른 간섭 대상 모두에게 25%, 간섭 대상 직접 타격 +10%, 내가 건 간섭 대상 1마리당 +10% (2026-12-01).
 *              갑옷 = 받은 피해의 12%×착용 반사.
 * 열매 : 들고 있으면 초당 1토큰 (최대 20), 때리거나 캘 때 모두 써서 토큰당 체력 0.5.
 *        갑옷 = (7 − 착용)초마다 1토큰 (최대 30), 체력이 덜 찼으면 2초마다 1토큰 → 체력 0.5.
 * 자수정 : 무기 = 쿨타임 다 찬 타격마다 +1 (스택당 피해 +11%, 5초간 못 쌓으면 초당 −2),
 *         도구 = 캘 때마다 +1 (스택당 파괴 속도 +10%, 5초간 못 쌓으면 초당 −1). 각각 최대 20.
 * 시리즈 무기 · 도구를 하나도 안 가지고 있으면 (별 제외) 무기 · 도구 스택은 전부 삭제.
 *         갑옷 = 맞을 때마다 +1 (0.5초 간격, 최대 20), −0.75×착용/4×토큰/20, 4초간 안 맞으면 0.25초마다 −1.
 * 메아리 : 8초간 때리거나 캐지 않으면 바로 20. 피해 · 파괴 속도 +10%×스택, 활동 중 초당 −5.
 *         갑옷 = 6초간 안 맞으면 20, −5%×토큰×착용/4, 맞는 동안 초당 −4.
 * ── 2026-11-17 새 시리즈 (스탯 효과는 stat/StatEffects, 피해 0 은 stat/Disarm) ──
 * 슬라임 (−2, 근접 공속 −0.4) : 들면 2초마다 +1 (최대 9), 안 들면 초당 −2. 쿨타임 다 찬 타격 = 스택 m 넉백. 채굴 = 3x3 같은 블록 (1스택).
 *        갑옷 = 2초마다 +1 (최대 9), 때린 대상 넉백 스택×0.25×착용 m (대상마다 2초), 낙하 피해 무효 + 높이 50% 튕김 (10초).
 * 꿀 (−2, 근접 공속 −0.4) : 충전은 슬라임과 같음. 플레이어 = 공속 −0.1×스택 1.5초, 몹 = 스택×0.25초 피해 0 (스택 전부).
 *        채굴 = 드롭이 바로 인벤토리. 갑옷 = 때린 대상에게 같은 효과 (대상마다 3초), 벽에 붙어 떨어지면 미끄러짐 + 낙하 거리 초기화.
 * 밀 (−2) : 들면 4초마다 +1 (최대 9), 안 들면 초당 −1. 때리거나 캘 때 1스택 → 배고픔 1 (꽉 차면 포만감, 최대 10) + 내구도 1 더.
 *        갑옷 = 4×(5−착용)초마다 +1, 맞으면 같은 효과.
 * 당근 (−2) : 배고픔 1 을 써서 피해 × (1 + 1.25 × 쓰기 전 배고픔/20). 갑옷 = 받는 피해 −13%×착용, 내구도 3배 소모.
 * 석영 (+1) : 들면 초당 +1 (최대 20). 20이면 타격에 대상 최대 체력 10% 추가 → 0. 갑옷 = 20일 때 최대 체력 10% 이상 피해를 25%×착용 확률로 막음 → 0.
 * 청금석 (+1) : 충전은 석영과 같음. 20이면 타격에 인챈트 한 번 더 (날카로움 · 강타 · 살충 · 발화 · 밀치기 · 약탈 / 활 = 힘 · 밀어내기 · 화염),
 *        채굴 = 행운 2배 → 0. 갑옷 = 20일 때 맞으면 보호 인챈트 × (1.5 + (착용−1)/6) → 0.
 * 달 (+7) : 무기 · 도구 = 20초에 1스택 (최대 8, 피해를 주면 10초 동안 5초에 1스택). 특수직접피해 (ability/DamageLook) 로 맞히면 1스택 → 그 피해 +125%, 0.35초 피해 X.
 *        갑옷 = 공중에 2초 이상 + 5초간 안 맞으면 초당 +1 (최대 25), 스택당 −착용 수 %.
 * 창 : 레시피로 공격력을 못 바꿔 (바닐라 네더라이트 창) 근접 피해에 시리즈 보너스를 여기서 더함.
 * 모든 시리즈 : 수선 불가, 대장장이 작업대 불가, 주괴 설치 불가, 업그레이드 조합은 가운데가 진짜 별 아이템이어야 함.
 */
public final class AuricGear implements Listener {

    private static final Pattern SERIES = Pattern.compile(
            "auric_series:\\s*[\"']?(star|amethyst|echo|resin|tear|frost|prismarine|jade|magma|cherry|berry|moon|slime|honey|wheat|carrot|quartz|lapis)");
    private static final Pattern ITEM = Pattern.compile("auric_item:\\s*[\"']?([a-z_]+)");

    private static final Set<String> MINE = Set.of("pickaxe", "axe", "shovel", "hoe");
    /** 어두운 검 · 빛의 검이 있는 시리즈 = 모든 시리즈 (2026-11-20, 데이터팩 auric_dp_v10.py 의 DL 과 같아야 함) */
    private static final Set<String> DARK_LIGHT = Set.of("star", "resin", "tear", "frost", "prismarine", "jade", "magma",
            "cherry", "berry", "amethyst", "echo", "slime", "honey", "wheat", "carrot", "quartz", "lapis", "moon");
    private static final Set<String> ARMOR = Set.of("helmet", "chestplate", "leggings", "boots");
    private static final double VIEW_HALF = 37.5;

    private final JavaPlugin plugin;
    private final NamespacedKey projKey, projItemKey, projShotKey, projFullKey, mineKey, rootKey, projEnchKey;
    private final Map<UUID, long[]> lootMarks = new HashMap<>();   // 청금석 : 대상 → {약탈 레벨, 끝나는 시각}
    private boolean breaking;       // 슬라임 3x3 채굴 중 (다시 효과를 일으키지 않음)
    private final TextbarScore textbar = new TextbarScore();   // 스코어보드 textbarcolor (hptextbar 피해 숫자 색)
    private final Map<UUID, State> states = new HashMap<>();
    private final Map<UUID, Root> roots = new HashMap<>();
    private BukkitTask task;
    private boolean internal;       // 효과가 직접 주는 피해 (다시 효과를 일으키지 않음)
    private int tickNo;
    private final Set<EntityDamageByEntityEvent> moonHits = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());   // 달 +125% 를 받은 피해

    /** 무기 · 도구 시리즈 상태 */
    private static final class Tool {
        int stacks;
        long next, lock, digLock;
        int amT;                    // 자수정 도구 스택 (stacks = 자수정 무기 스택)
        long amWLast, amTLast, amWNext, amTNext;
        long echoLast = -100000;
        int prismTok;
        double prismSum;
        long prismLastTok, prismLastHit, prismBlockUntil;
        long noChargeUntil;         // 비취 · 마그마 : 피해를 준 뒤 1초 동안 중첩 X (2026-12-01)
        double moonProg;            // 달 : 다음 스택까지 찬 비율 (0~1)
        long moonLast, moonFastUntil;   // 달 : 마지막으로 충전을 센 시각 · 빨리 차는 시간의 끝
        int moonTick = -1;          // 달 : 마지막으로 스택을 쓴 틱
        Boolean held;               // 슬라임 · 꿀 · 밀 : 들고 있는지 (바뀌면 충전 · 감소 시계 초기화)
    }

    /** 갑옷 시리즈 상태 */
    private static final class Armor {
        int n;
        int tokens;
        long lastHurt, next, lock, healNext;
        int count;                  // 프리즈머린 : 맞은 횟수
    }

    private static final class State {
        final Map<String, Tool> tools = new HashMap<>();
        final Map<String, Armor> armor = new HashMap<>();
        final Map<UUID, Long> marks = new HashMap<>();             // 체리 간섭 대상 → 끝나는 시각
        final Map<UUID, LivingEntity> markEnt = new HashMap<>();
        String invSeries;
        long airSince;              // 공중에 뜬 시각 (0 = 땅 · 물 · 용암 등에 닿아 있음)
        Block digBlock;
        boolean digBoost;
        double digHard = -1;
        double appliedMine = -1;
        Map<String, Integer> lastCnt = Map.of();                   // 마지막 갑옷 착용 수 (0.25초마다)
        final Map<UUID, Long> slimeKb = new HashMap<>();           // 슬라임 갑옷 넉백 : 대상 → 다음 가능 시각
        final Map<UUID, Long> honeyHit = new HashMap<>();          // 꿀 갑옷 : 대상 → 다음 가능 시각
        long slimeFallNext;
        long moonSafeUntil;         // 달 : 이때까지 피해 X
        long swingMs;
        boolean fullSwing;          // 마지막 근접 공격 때 공격 쿨타임이 다 찼는지
        double lastY = Double.NaN;
        int numKey = Integer.MIN_VALUE;   // 마지막으로 아이템에 적은 스택 숫자 (바뀔 때만 다시 적음)
        int slideTicks;

        Tool tool(String s) {
            return tools.computeIfAbsent(s, k -> new Tool());
        }

        Armor armor(String s) {
            return armor.computeIfAbsent(s, k -> new Armor());
        }
    }

    private record Root(LivingEntity e, long until) {}

    private static AuricGear instance;

    public AuricGear(JavaPlugin plugin) {
        instance = this;
        this.plugin = plugin;
        this.projKey = new NamespacedKey(plugin, "auric_series");
        this.projItemKey = new NamespacedKey(plugin, "auric_item");
        this.projShotKey = new NamespacedKey(plugin, "auric_shot");
        this.projFullKey = new NamespacedKey(plugin, "auric_full");
        this.mineKey = new NamespacedKey(plugin, "auric_mine");
        this.rootKey = new NamespacedKey(plugin, "auric_root");
        this.projEnchKey = new NamespacedKey(plugin, "auric_ench");
        PlayerSpeed.init(plugin);
        StatEffects.init(plugin);
        Disarm.init(plugin);
    }

    public void start() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        org.ratta.minecraftCookieAbility.ability.Unstoppable.onChange(v -> {   // 저지불가 = 속박을 멈춰 둠
            if (!rooted(v)) return;
            if (org.ratta.minecraftCookieAbility.ability.Unstoppable.is(v)) unroot(v);
            else lockRoot(v);
        });
        AuricRecipes.load(plugin);
        textbar.start();
        for (Player p : Bukkit.getOnlinePlayers()) cleanLegacy(p);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    public void stop() {
        if (task != null) task.cancel();
        AuricRecipes.unload();
        for (Player p : Bukkit.getOnlinePlayers()) removeMods(p);
        for (Root r : roots.values()) unroot(r.e());
        roots.clear();
        states.clear();
        StatEffects.shutdown();
        Disarm.shutdown();
    }

    // ===== 아이템 읽기 =====

    private static String components(ItemStack it) {
        if (it == null || it.getType() == Material.AIR || !it.hasItemMeta()) return null;
        ItemMeta m = it.getItemMeta();
        return m == null ? null : m.getAsComponentString();
    }

    static String series(ItemStack it) {
        String s = components(it);
        if (s == null) return null;
        Matcher mt = SERIES.matcher(s);
        return mt.find() ? mt.group(1) : null;
    }

    static String auricItem(ItemStack it) {
        String s = components(it);
        if (s == null) return null;
        Matcher mt = ITEM.matcher(s);
        return mt.find() ? mt.group(1) : null;
    }

    static String kind(String item) {
        if (item == null) return null;
        int i = item.indexOf('_');
        return i < 0 ? item : item.substring(i + 1);
    }

    /** 네더라이트 대비 공격력 (창 근접 보너스에 씀, 데이터팩 dp_v9.py 의 SER 와 같아야 함) */
    private static int plus(String s) {
        if (s == null) return 0;
        return switch (s) {
            case "resin", "tear", "quartz", "lapis" -> 1;
            case "frost", "prismarine", "jade", "magma" -> 2;
            case "cherry", "berry" -> 3;
            case "amethyst", "echo" -> 4;
            case "moon" -> 7;
            case "slime", "honey", "wheat", "carrot" -> -2;
            default -> 0;
        };
    }

    private State st(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    /** 착용한 갑옷의 시리즈별 개수 */
    private static Map<String, Integer> armorCount(Player p) {
        Map<String, Integer> m = new HashMap<>();
        for (ItemStack it : p.getInventory().getArmorContents()) {
            String s = series(it);
            if (s != null && ARMOR.contains(kind(auricItem(it)))) m.merge(s, 1, Integer::sum);
        }
        return m;
    }

    private static double hpRatio(LivingEntity v) {
        AttributeInstance mh = v.getAttribute(Attribute.MAX_HEALTH);
        double max = mh != null ? mh.getValue() : v.getHealth();
        return max > 0 ? Math.max(0, Math.min(1, v.getHealth() / max)) : 1;
    }

    /** viewer 의 시야 (정면 ±37.5도) 안에 at 이 있는지 */
    private static boolean sees(LivingEntity viewer, Location at) {
        Location eye = viewer.getEyeLocation();
        Vector to = at.toVector().subtract(eye.toVector());
        if (to.lengthSquared() < 1e-6) return true;
        return Math.toDegrees(eye.getDirection().angle(to)) <= VIEW_HALF;
    }

    private static void heal(Player p, double amount) {
        if (p.isDead() || amount <= 0) return;
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        double max = mh != null ? mh.getValue() : 20;
        p.setHealth(Math.min(max, p.getHealth() + amount));
    }

    private void hurt(LivingEntity v, double amount, Player by) {
        if (amount <= 0 || !v.isValid() || v.isDead()) return;
        internal = true;
        try (var look = DamageLook.minor(by)) {                  // 딸린 피해 = 간섭
            v.setNoDamageTicks(0);
            if (by != null) org.ratta.minecraftCookieAbility.ability.AbilityUtil.asAbilityDamage(() -> v.damage(amount, by));   // 평타로 치지 않게
            else v.damage(amount);
        } finally {
            internal = false;
        }
    }

    // ===== 공격 =====

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player shooter)) return;
        refreshNumbers(shooter);
        var pdc = e.getProjectile().getPersistentDataContainer();
        pdc.set(projShotKey, PersistentDataType.BYTE, (byte) 1);
        // 끝까지 당겼는지는 쏠 때 기록 : 데이터팩 (bow/roll) 이 다음 틱에 화살의 치명타 표시를 지움 (2026-12-03)
        if (e.getProjectile() instanceof AbstractArrow aa && (aa.isCritical() || e.getBow() != null && e.getBow().getType() == Material.CROSSBOW))
            pdc.set(projFullKey, PersistentDataType.BYTE, (byte) 1);
        String s = series(e.getBow());
        long now = System.currentTimeMillis();
        if (shotRecs.size() > 256) shotRecs.values().removeIf(r -> now - r.at() > 60_000);
        shotRecs.put(e.getProjectile().getUniqueId(), new ShotRec(e.getEntity().getUniqueId(), s, auricItem(e.getBow()),
                pdc.has(projFullKey, PersistentDataType.BYTE), now));
        if (s == null) return;
        e.getProjectile().getPersistentDataContainer().set(projKey, PersistentDataType.STRING, s);
        String it = auricItem(e.getBow());
        if (it != null) e.getProjectile().getPersistentDataContainer().set(projItemKey, PersistentDataType.STRING, it);
        if ("lapis".equals(s) && e.getBow() != null) {   // 청금석 : 맞을 때 인챈트 2배 계산용 (힘 · 밀어내기 · 화염)
            ItemStack b = e.getBow();
            e.getProjectile().getPersistentDataContainer().set(projEnchKey, PersistentDataType.INTEGER_ARRAY, new int[]{
                    b.getEnchantmentLevel(Enchantment.POWER), b.getEnchantmentLevel(Enchantment.PUNCH), b.getEnchantmentLevel(Enchantment.FLAME)});
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwing(PrePlayerAttackEntityEvent e) {
        State s = st(e.getPlayer());
        s.fullSwing = e.getPlayer().getAttackCooldown() >= 0.95f;
        s.swingMs = System.currentTimeMillis();
    }

    /** 활 · 석궁으로 쏜 투사체 기록 (투사체 UUID) : 데이터팩이 화살 NBT 를 고쳐 표시 · 쏜 사람이 지워져도 남게 (2026-12-03) */
    private record ShotRec(UUID shooter, String series, String item, boolean full, long at) {}

    private final Map<UUID, ShotRec> shotRecs = new HashMap<>();

    private record Hit(Player p, String series, String item, boolean melee, Location from, Projectile proj, ItemStack weapon) {}

    /** 무기 효과를 낼 손 아이템 : 무장형 능력 중이면 무장 직전 무기 (주 손은 능력 아이템이라서), 아니면 주 손 */
    private static ItemStack effectHand(Player p) {
        ItemStack w = org.ratta.minecraftCookieAbility.ability.AbilityUtil.stanceWeapon(p);
        return w != null ? w : p.getInventory().getItemInMainHand();
    }

    private Hit resolve(EntityDamageByEntityEvent e) {
        Entity d = e.getDamager();
        if (d instanceof Player pl) {
            ItemStack hand = effectHand(pl);
            return new Hit(pl, series(hand), auricItem(hand), true, pl.getEyeLocation(), null, hand);
        }
        if (d instanceof Projectile pr) {
            ShotRec r = shotRecs.get(pr.getUniqueId());
            Player pl = r == null ? null : Bukkit.getPlayer(r.shooter());
            if (pl != null) return new Hit(pl, r.series(), r.item(), false, pl.getEyeLocation(), pr, null);
        }
        if (d instanceof Projectile pr && pr.getShooter() instanceof Player pl) {
            // 능력이 쏜 투사체 (활 · 석궁 기록이 없음) = 능력 무기 기준 (무장 중이면 무장 무기, 아니면 주 손)
            if (!pr.getPersistentDataContainer().has(projKey, PersistentDataType.STRING)
                    && plugin instanceof org.ratta.minecraftCookieAbility.MinecraftCookieAbility mca
                    && mca.getAbilityManager().getProjectileAbility(pr) != null) {
                ItemStack hand = effectHand(pl);
                return new Hit(pl, series(hand), auricItem(hand), true, pl.getEyeLocation(), null, hand);
            }
            // 활로 쏜 기록이 없는 화살 (능력이 만든 화살 : 19 · 28번 등) = 능력 무기 기준 (2026-12-03)
            if (pr instanceof AbstractArrow && !(pr instanceof org.bukkit.entity.Trident)
                    && !pr.getPersistentDataContainer().has(projShotKey, PersistentDataType.BYTE)) {
                ItemStack hand = effectHand(pl);
                return new Hit(pl, series(hand), auricItem(hand), true, pl.getEyeLocation(), pr, hand);
            }
            return new Hit(pl, pr.getPersistentDataContainer().get(projKey, PersistentDataType.STRING),
                    pr.getPersistentDataContainer().get(projItemKey, PersistentDataType.STRING), false, pl.getEyeLocation(), pr, null);
        }
        return null;
    }

    // ===== 새 시리즈 공용 도우미 (2026-11-17) =====

    /** 대상을 from 반대쪽으로 약 meters 블록 넉백 (다음 틱에, 바닐라 넉백 뒤). 수평 속도 = 거리 / 7 (임의 근사), 위로 0.35 */
    private void knock(LivingEntity target, Location from, double meters) {
        if (meters <= 0 || !target.isValid()) return;
        Vector dir = target.getLocation().toVector().subtract(from.toVector()).setY(0);
        if (dir.lengthSquared() < 1e-6) dir = from.getDirection().setY(0);
        if (dir.lengthSquared() < 1e-6) return;
        Vector v = dir.normalize().multiply(meters / 7.0).setY(0.35);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (target.isValid()) target.setVelocity(v);
        });
    }

    /** 배고픔 1 (반 칸) 회복. 이미 꽉 찼으면 포만감 +1 (포만감은 10 = 최대 20의 50% 까지) */
    private static void feed(Player p) {
        if (p.getFoodLevel() < 20) p.setFoodLevel(p.getFoodLevel() + 1);
        else if (p.getSaturation() < 10) p.setSaturation(Math.min(10f, p.getSaturation() + 1f));
    }

    /** 꿀 : 플레이어면 공격속도 −0.1 × 스택 (1.5초, 스택 안 씀), 몹이면 스택 × 0.25초 피해 0 (스택 전부 씀). 남은 스택을 돌려줌 */
    private static int honeyHit(LivingEntity v, int stacks) {
        if (stacks <= 0) return stacks;
        if (v instanceof Player) {
            StatEffects.apply(v, Attribute.ATTACK_SPEED, "auric_honey", -0.1 * stacks,
                    AttributeModifier.Operation.ADD_NUMBER, 1500);
            v.getWorld().spawnParticle(Particle.FALLING_HONEY, v.getLocation().add(0, 1.2, 0), 6, 0.3, 0.3, 0.3, 0);
            return stacks;
        }
        Disarm.apply(v, stacks * 250L);
        v.getWorld().spawnParticle(Particle.FALLING_HONEY, v.getLocation().add(0, 1.2, 0), 6, 0.3, 0.3, 0.3, 0);
        return 0;
    }

    /** 청금석 갑옷 : 보호 인챈트 (EPF) 효과를 mul 배로 했을 때의 피해 배율 */
    private static double lapisArmorFactor(Player p, EntityDamageEvent.DamageCause c, boolean projectile, double mul) {
        int epf = 0;
        boolean fire = c == EntityDamageEvent.DamageCause.FIRE || c == EntityDamageEvent.DamageCause.FIRE_TICK
                || c == EntityDamageEvent.DamageCause.LAVA || c == EntityDamageEvent.DamageCause.HOT_FLOOR;
        boolean blast = c == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION || c == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION;
        boolean proj = projectile || c == EntityDamageEvent.DamageCause.PROJECTILE;
        boolean fall = c == EntityDamageEvent.DamageCause.FALL;
        boolean none = c == EntityDamageEvent.DamageCause.VOID || c == EntityDamageEvent.DamageCause.STARVATION
                || c == EntityDamageEvent.DamageCause.KILL || c == EntityDamageEvent.DamageCause.SUICIDE;
        if (none) return 1;
        for (ItemStack it : p.getInventory().getArmorContents()) {
            if (it == null) continue;
            epf += it.getEnchantmentLevel(Enchantment.PROTECTION);
            if (fire) epf += 2 * it.getEnchantmentLevel(Enchantment.FIRE_PROTECTION);
            if (blast) epf += 2 * it.getEnchantmentLevel(Enchantment.BLAST_PROTECTION);
            if (proj) epf += 2 * it.getEnchantmentLevel(Enchantment.PROJECTILE_PROTECTION);
            if (fall) epf += 3 * it.getEnchantmentLevel(Enchantment.FEATHER_FALLING);
        }
        if (epf <= 0) return 1;
        double base = Math.min(20, epf), boosted = Math.min(20, epf * mul);
        if (base >= 20) return 1;
        return (1 - 0.04 * boosted) / (1 - 0.04 * base);
    }

    /** 청금석 무기 : 인챈트 효과를 한 번 더 (= 2배). {더할 피해, 곱할 배율} 을 돌려주고, 발화 · 밀치기 · 약탈은 따로 처리 */
    private double[] lapisWeapon(Hit h, LivingEntity v) {
        double add = 0, mul = 1;
        int fire = 0, kb = 0;
        if (h.melee()) {
            ItemStack w = h.weapon() != null ? h.weapon() : h.p().getInventory().getItemInMainHand();
            int sh = w.getEnchantmentLevel(Enchantment.SHARPNESS);
            if (sh > 0) add += 0.5 * sh + 0.5;
            int sm = w.getEnchantmentLevel(Enchantment.SMITE);
            if (sm > 0 && org.bukkit.Tag.ENTITY_TYPES_SENSITIVE_TO_SMITE.isTagged(v.getType())) add += 2.5 * sm;
            int ba = w.getEnchantmentLevel(Enchantment.BANE_OF_ARTHROPODS);
            if (ba > 0 && org.bukkit.Tag.ENTITY_TYPES_SENSITIVE_TO_BANE_OF_ARTHROPODS.isTagged(v.getType())) add += 2.5 * ba;
            fire = w.getEnchantmentLevel(Enchantment.FIRE_ASPECT) * 160;      // 바닐라 4초 × 레벨 → 8초 × 레벨
            kb = w.getEnchantmentLevel(Enchantment.KNOCKBACK);
            int loot = w.getEnchantmentLevel(Enchantment.LOOTING);
            if (loot > 0) lootMarks.put(v.getUniqueId(), new long[]{loot, System.currentTimeMillis() + 1000});
        } else if (h.proj() != null) {
            int[] e = h.proj().getPersistentDataContainer().get(projEnchKey, PersistentDataType.INTEGER_ARRAY);
            if (e != null && e.length >= 3) {
                if (e[0] > 0) mul = 1 + 0.25 * (e[0] + 1);   // 힘 : 바닐라 +25% × (레벨 + 1) 을 한 번 더
                kb = e[1];
                fire = e[2] > 0 ? 200 : 0;               // 화염 5초 → 10초
            }
        }
        int fireT = fire, kbL = kb;
        Location from = h.from();
        if (fireT > 0 || kbL > 0) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!v.isValid()) return;
                if (fireT > 0) v.setFireTicks(Math.max(v.getFireTicks(), fireT));
                if (kbL > 0) {
                    Vector d = v.getLocation().toVector().subtract(from.toVector()).setY(0);
                    if (d.lengthSquared() > 1e-6) v.setVelocity(v.getVelocity().add(d.normalize().multiply(0.5 * kbL)));
                }
            });
        }
        v.getWorld().spawnParticle(Particle.ENCHANT, v.getLocation().add(0, 1, 0), 30, 0.4, 0.6, 0.4, 0.5);
        return new double[]{add, mul};
    }

    /** 높이 h 까지 뛰어오르는 데 필요한 위쪽 속도 (중력 0.08, 감속 0.98) */
    private static double launchVelocity(double h) {
        double lo = 0, hi = 6;
        for (int i = 0; i < 40; i++) {
            double mid = (lo + hi) / 2, v = mid, y = 0;
            while (v > 0) {
                y += v;
                v = (v - 0.08) * 0.98;
            }
            if (y < h) lo = mid;
            else hi = mid;
        }
        return hi;
    }

    /** 공격 쿨타임이 다 찬 타격 · 끝까지 당긴 화살 · 활 기술 */
    private boolean fullHit(Hit h, State s, long ms) {
        if (org.ratta.minecraftCookieAbility.ability.AbilityUtil.isFullHit()) return true;
        ShotRec r = h.proj() == null ? null : shotRecs.get(h.proj().getUniqueId());
        if (r != null && r.full()) return true;
        if (h.proj() instanceof AbstractArrow aa)
            return aa.isCritical() || aa.getPersistentDataContainer().has(projFullKey, PersistentDataType.BYTE);
        return h.melee() && s.fullSwing && ms - s.swingMs < 200;
    }

    /** 활 · 석궁의 화살당 피해 중 낮은 값 (데이터팩 bow/pick 의 min 과 같아야 함). 바닐라 활 · 석궁 = 6. 활이 아니면 0 */
    public static int arrowDamage(ItemStack it) {
        if (it == null || it.getType() != Material.BOW && it.getType() != Material.CROSSBOW) return 0;
        String s = series(it);
        if (s != null) return 9 + plus(s);
        String item = auricItem(it);
        return switch (item == null ? "" : item) {
            case "copper_bow", "diamond_bow", "diamond_crossbow" -> 8;
            case "iron_bow", "netherite_bow", "netherite_crossbow" -> 9;
            case "gold_bow", "iron_crossbow" -> 7;
            default -> 6;
        };
    }

    /** 시리즈 무기 · 도구인지 (능력이 어느 무기로 때린 것으로 할지 고를 때) */
    public static boolean isSeriesWeapon(ItemStack it) {
        return isToolItem(it);
    }

    /** 무기 효과 없는 피해 (능력의 지속 피해) — 때린 사람은 by 로 남음 */
    public static void plainDamage(LivingEntity v, double amount, Player by) {
        if (instance == null) {
            org.ratta.minecraftCookieAbility.ability.AbilityUtil.abilityDamage(v, amount, by, org.ratta.minecraftCookieAbility.ability.AbilityUtil.Kind.EXTRA);
            return;
        }
        boolean before = instance.internal;
        instance.internal = true;
        try {
            org.ratta.minecraftCookieAbility.ability.AbilityUtil.abilityDamage(v, amount, by, org.ratta.minecraftCookieAbility.ability.AbilityUtil.Kind.EXTRA);
        } finally {
            instance.internal = before;
        }
    }

    /** 무기 효과 없이 피해 주기 */
    public static void withoutEffects(Runnable damage) {
        boolean before = instance != null && instance.internal;
        if (instance != null) instance.internal = true;
        try {
            damage.run();
        } finally {
            if (instance != null) instance.internal = before;
        }
    }

    /** 무기 효과 : 피해 배율 (방어 계산 전) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent e) {
        if (internal || !(e.getEntity() instanceof LivingEntity v)) return;
        Hit h = resolve(e);
        if (h == null || h.series() == null || v == h.p()) return;
        String ser = h.series(), k = kind(h.item());
        if (ARMOR.contains(k)) return;
        long ms = System.currentTimeMillis();
        State s = st(h.p());
        Tool t = s.tool(ser);
        double dmg = e.getDamage();
        if (h.melee() && "spear".equals(k)) dmg += plus(ser);
        switch (ser) {
            case "resin", "tear" -> {
                boolean inView = sees(v, h.from());
                boolean ok = "resin".equals(ser) ? !inView : inView;
                if (ok && t.stacks > 0 && ms >= t.lock) {
                    dmg *= 1 + 0.1 * t.stacks;
                    t.stacks = Math.max(0, t.stacks - 3);
                    t.lock = ms + 200;
                }
            }
            case "frost" -> {
                if (rooted(v)) dmg *= 1 + 0.2 * t.stacks;
                else if (t.stacks >= 3) {
                    t.stacks -= 3;
                    root(v, 1500);
                }
            }
            case "jade", "magma" -> {
                double r = hpRatio(v);
                dmg *= 1 + 0.75 + ("jade".equals(ser) ? 1 - r : r) * t.stacks / 10.0;
                t.stacks = Math.max(0, t.stacks - 10);      // 맞힐 때마다 10중첩 소모 (간격 없음, 2026-11-17)
                t.noChargeUntil = ms + 1000;                // 피해를 준 뒤 1초 동안 중첩 X (2026-12-01)
            }
            case "cherry" -> {
                Long until = s.marks.get(v.getUniqueId());
                if (until != null && until > ms) dmg *= 1.1;
                // 내가 간섭을 건 대상 (살아 있는 것) 1마리당 피해 +10% (2026-12-01, 맞는 대상 포함)
                int marked = 0;
                for (Map.Entry<UUID, LivingEntity> en : s.markEnt.entrySet()) {
                    Long u = s.marks.get(en.getKey());
                    LivingEntity m = en.getValue();
                    if (u != null && u > ms && m.isValid() && !m.isDead()) marked++;
                }
                dmg *= 1 + 0.1 * marked;
            }
            case "amethyst" -> {
                // 스택당 +11%. 공격 쿨타임이 다 찬 타격 (활 · 석궁은 끝까지 당긴 화살) 만 +1 (2026-11-17)
                dmg *= 1 + 0.11 * t.stacks;
                boolean full = fullHit(h, s, ms);
                if (full) {
                    t.stacks = Math.min(20, t.stacks + 1);
                    t.amWLast = ms;
                    t.amWNext = ms + 5000;
                }
            }
            case "echo" -> {
                dmg *= 1 + 0.1 * t.stacks;
                echoActive(t, ms);
            }
            case "moon" -> {
                // 특수직접피해면 +125%. 스택은 실제로 맞은 뒤 onMoonHit 에서 씀
                if (moonReady(t) && DamageLook.of(e) == DamageLook.SPECIAL) {
                    dmg *= 1 + MOON_BONUS;
                    moonHits.add(e);
                }
            }
            case "slime" -> {
                // 공격 쿨타임이 다 찼을 때 (활 · 석궁은 끝까지 당긴 화살) 스택 m 넉백, 스택은 안 씀
                boolean full = fullHit(h, s, ms);
                if (full && t.stacks > 0) knock(v, h.from(), t.stacks);
            }
            case "honey" -> t.stacks = honeyHit(v, t.stacks);
            case "wheat" -> {
                if (t.stacks > 0) {
                    t.stacks--;
                    feed(h.p());
                    damageHeld(h.p(), "wheat");
                }
            }
            case "carrot" -> {
                // 배고픔 반 칸을 써야 피해 × (1 + 1.25 × 쓰기 전 배고픔 비율)
                int food = h.p().getFoodLevel();
                if (food > 0) {
                    h.p().setFoodLevel(food - 1);
                    dmg *= 1 + 1.25 * food / 20.0;
                }
            }
            case "quartz" -> {
                if (t.stacks >= 20) {
                    AttributeInstance mh = v.getAttribute(Attribute.MAX_HEALTH);
                    dmg += 0.1 * (mh != null ? mh.getValue() : v.getHealth());
                    t.stacks = 0;
                    v.getWorld().spawnParticle(Particle.END_ROD, v.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.05);
                }
            }
            case "lapis" -> {
                if (t.stacks >= 20) {
                    double[] r = lapisWeapon(h, v);
                    dmg = (dmg + r[0]) * r[1];
                    t.stacks = 0;
                }
            }
            default -> {
            }
        }
        e.setDamage(dmg);
    }

    /**
     * 피해 없이 '맞힌 것' 처럼 스택만 줄이기 (2026-12-01, 80번 강사 산탄 : 합계 피해 한 번 뒤 남은 알 수만큼) — 피해 숫자가 안 뜸.
     * onAttack 의 시리즈별 처리에서 피해 배율 부분만 빼고 스택 소모 · 같이 붙는 효과는 그대로 n 번
     */
    public static void consumeHits(Player p, LivingEntity v, int n) {
        if (instance == null || p == null || v == null || n <= 0 || v == p) return;
        instance.consume(p, v, n);
    }

    private void consume(Player p, LivingEntity v, int n) {
        ItemStack hand = effectHand(p);
        String ser = series(hand);
        if (ser == null || ARMOR.contains(kind(auricItem(hand)))) return;
        State s = st(p);
        Tool t = s.tool(ser);
        for (int i = 0; i < n; i++) {
            long ms = System.currentTimeMillis();
            switch (ser) {
                case "resin", "tear" -> {
                    boolean inView = sees(v, p.getEyeLocation());
                    boolean ok = "resin".equals(ser) ? !inView : inView;
                    if (ok && t.stacks > 0 && ms >= t.lock) {
                        t.stacks = Math.max(0, t.stacks - 3);
                        t.lock = ms + 200;
                    }
                }
                case "frost" -> {
                    if (!rooted(v) && t.stacks >= 3) {
                        t.stacks -= 3;
                        root(v, 1500);
                    }
                }
                case "jade", "magma" -> {
                    t.stacks = Math.max(0, t.stacks - 10);
                    t.noChargeUntil = ms + 1000;
                }
                case "echo" -> echoActive(t, ms);
                case "honey" -> t.stacks = honeyHit(v, t.stacks);
                case "wheat" -> {
                    if (t.stacks > 0) {
                        t.stacks--;
                        feed(p);
                        damageHeld(p, "wheat");
                    }
                }
                case "carrot" -> {
                    int food = p.getFoodLevel();
                    if (food > 0) p.setFoodLevel(food - 1);
                }
                default -> {
                }
            }
        }
    }

    /** 손에 든 그 시리즈 아이템 내구도 1 추가 소모 (주 손 먼저) */
    private static void damageHeld(Player p, String ser) {
        if (ser.equals(series(p.getInventory().getItemInMainHand()))) p.damageItemStack(EquipmentSlot.HAND, 1);
        else if (ser.equals(series(p.getInventory().getItemInOffHand()))) p.damageItemStack(EquipmentSlot.OFF_HAND, 1);
    }

    private static void echoActive(Tool t, long ms) {
        if (ms - t.echoLast >= 8000) t.next = ms + 200;      // 쉬다가 다시 시작 → 지금부터 감소
        t.echoLast = ms;
    }

    /** 피해가 들어간 뒤 : 체리 간섭 · 프리즈머린 합산 · 열매 회복 · 체리 갑옷 반사 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamaged(EntityDamageEvent e) {
        if (internal || !(e.getEntity() instanceof LivingEntity v)) return;
        long ms = System.currentTimeMillis();
        // 체리 갑옷 반사
        if (v instanceof Player vp && e instanceof EntityDamageByEntityEvent be) {
            Integer n = armorCount(vp).get("cherry");
            Entity src = be.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Entity sh ? sh : be.getDamager();
            if (n != null && src instanceof LivingEntity att && att != vp) hurt(att, e.getFinalDamage() * 0.12 * n, vp);
            if (src instanceof LivingEntity att && att != vp) {
                Map<String, Integer> cnt = armorCount(vp);
                State vs = st(vp);
                // 슬라임 갑옷 : 나를 때린 대상을 스택 × 0.25 × 착용 수 m 넉백 (대상마다 2초에 한 번)
                Integer ns = cnt.get("slime");
                Armor sa = ns == null ? null : vs.armor("slime");
                if (sa != null && sa.tokens > 0 && vs.slimeKb.getOrDefault(att.getUniqueId(), 0L) <= ms) {
                    vs.slimeKb.put(att.getUniqueId(), ms + 2000);
                    knock(att, vp.getLocation(), sa.tokens * 0.25 * ns);
                }
                // 꿀 갑옷 : 나를 때린 대상에게 꿀 무기와 같은 효과 (갑옷 스택, 대상마다 3초에 한 번)
                Integer nh = cnt.get("honey");
                Armor ha = nh == null ? null : vs.armor("honey");
                if (ha != null && ha.tokens > 0 && vs.honeyHit.getOrDefault(att.getUniqueId(), 0L) <= ms) {
                    vs.honeyHit.put(att.getUniqueId(), ms + 3000);
                    ha.tokens = honeyHit(att, ha.tokens);
                }
                if (vs.slimeKb.size() > 64) vs.slimeKb.values().removeIf(x -> x <= ms);
                if (vs.honeyHit.size() > 64) vs.honeyHit.values().removeIf(x -> x <= ms);
            }
        }
        if (!(e instanceof EntityDamageByEntityEvent be)) return;
        Hit h = resolve(be);
        if (h == null || h.series() == null || v == h.p() || ARMOR.contains(kind(h.item()))) return;
        Player p = h.p();
        State s = st(p);
        Tool t = s.tool(h.series());
        switch (h.series()) {
            case "cherry" -> {
                s.marks.entrySet().removeIf(en -> en.getValue() <= ms);
                s.markEnt.keySet().retainAll(s.marks.keySet());
                double spread = e.getDamage() * 0.25;
                for (LivingEntity o : s.markEnt.values().toArray(new LivingEntity[0])) {
                    if (o != v && o.getWorld() == v.getWorld()) hurt(o, spread, p);
                }
                s.marks.put(v.getUniqueId(), ms + 7000);
                s.markEnt.put(v.getUniqueId(), v);
            }
            case "prismarine" -> {
                t.prismLastHit = ms;
                if (ms >= t.prismBlockUntil) {                      // 0.1초 간격 없앰 (2026-12-01)
                    t.prismTok++;
                    t.prismSum += e.getDamage();
                    t.prismLastTok = ms;
                    if (t.prismTok >= 3) {
                        double sum = t.prismSum;
                        t.prismTok = 0;
                        t.prismSum = 0;
                        t.prismBlockUntil = ms + 500 + 1000;        // 추가 피해 (0.5초 뒤) 가 들어간 뒤 1초까지 안 쌓임 (2026-12-01, 예전 5초)
                        // 추가 피해는 0.5초 (10틱) 뒤에 (2026-11-17)
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (!v.isValid() || v.isDead() || !p.isOnline()) return;
                            hurt(v, sum, p);
                            v.getWorld().spawnParticle(Particle.BUBBLE_POP, v.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0.1);
                        }, 10L);
                    }
                }
            }
            case "berry" -> berryUse(p, t);
            default -> {
            }
        }
    }

    private static void berryUse(Player p, Tool t) {
        if (t.stacks <= 0) return;
        heal(p, t.stacks * 0.5);
        t.stacks = 0;
    }

    // ===== 방어 =====

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDefend(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Map<String, Integer> cnt = armorCount(p);
        if (cnt.isEmpty()) return;
        long ms = System.currentTimeMillis();
        State s = st(p);
        Location from = null;
        if (e instanceof EntityDamageByEntityEvent be) from = be.getDamager().getLocation().add(0, be.getDamager().getHeight() / 2, 0);

        // 무효 (프로스트 · 프리즈머린) 먼저
        Integer nf = cnt.get("frost");
        if (nf != null) {
            Armor a = s.armor("frost");
            int cost = 5 - nf;
            if (a.tokens >= cost) {
                a.tokens -= cost;
                markHurt(s, cnt, ms);
                e.setCancelled(true);
                return;
            }
        }
        Integer np = cnt.get("prismarine");
        if (np != null) {
            Armor a = s.armor("prismarine");
            a.count++;
            if (a.count >= 7 - np) {
                a.count = 0;
                markHurt(s, cnt, ms);
                e.setCancelled(true);
                return;
            }
        }
        // 석영 : 20스택일 때 최대 체력 10% 이상의 피해를 착용 수 × 25% 확률로 막고 스택 0
        Integer nq = cnt.get("quartz");
        if (nq != null) {
            Armor a = s.armor("quartz");
            AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
            double max = mh != null ? mh.getValue() : 20;
            if (a.tokens >= 20 && e.getDamage() >= 0.1 * max && ThreadLocalRandom.current().nextDouble() < 0.25 * nq) {
                a.tokens = 0;
                markHurt(s, cnt, ms);
                e.setCancelled(true);
                p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0.05);
                p.playSound(p.getLocation(), org.bukkit.Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.6f);
                return;
            }
        }

        double mult = 1;
        for (Map.Entry<String, Integer> en : cnt.entrySet()) {
            String ser = en.getKey();
            int n = en.getValue();
            Armor a = s.armor(ser);
            switch (ser) {
                case "resin", "tear" -> {
                    if (from == null) break;
                    boolean inView = sees(p, from);
                    boolean ok = "resin".equals(ser) ? inView : !inView;
                    if (ok && a.tokens > 0 && ms >= a.lock) {
                        mult *= 1 - Math.min(1, 0.25 * n * a.tokens / 17.0);
                        a.tokens = Math.max(0, a.tokens - 4);
                        a.lock = ms + 200;
                    }
                }
                case "moon" -> {
                    // 스택당 받는 피해 −착용 수 %, 맞으면 3스택 감소
                    mult *= 1 - Math.min(1, a.tokens * n / 100.0);
                    a.tokens = Math.max(0, a.tokens - 3);
                }
                case "carrot" -> mult *= 1 - 0.13 * n;
                case "wheat" -> {
                    // 맞으면 1스택 → 배고픔 반 칸, 밀 갑옷 하나 내구도 1 추가
                    if (a.tokens > 0) {
                        a.tokens--;
                        feed(p);
                        damageArmorPiece(p, "wheat");
                    }
                }
                case "lapis" -> {
                    // 20스택이면 보호 인챈트 효과 × (1.5 ~ 착용 4개면 2), 스택 0
                    if (a.tokens >= 20) {
                        mult *= lapisArmorFactor(p, e.getCause(), e.getDamageSource().getDamageType() == org.bukkit.damage.DamageType.ARROW, 1.5 + (n - 1) / 6.0);
                        a.tokens = 0;
                        p.getWorld().spawnParticle(Particle.ENCHANT, p.getLocation().add(0, 1, 0), 30, 0.4, 0.6, 0.4, 0.5);
                    }
                }
                case "jade" -> mult *= 1 - 0.15 * n * (1 - hpRatio(p));
                case "magma" -> mult *= 1 - 0.15 * n * hpRatio(p);
                case "amethyst" -> {
                    mult *= 1 - 0.75 * (n / 4.0) * a.tokens / 20.0;
                    if (ms >= a.lock) {
                        a.tokens = Math.min(20, a.tokens + 1);
                        a.lock = ms + 500;
                    }
                }
                case "echo" -> {
                    mult *= 1 - Math.min(1, 0.05 * a.tokens * n / 4.0);
                    if (ms - a.lastHurt >= 6000) a.next = ms + 250;
                }
                default -> {
                }
            }
        }
        markHurt(s, cnt, ms);
        if (mult < 1) e.setDamage(e.getDamage() * Math.max(0, mult));
    }

    private static void markHurt(State s, Map<String, Integer> cnt, long ms) {
        for (String ser : cnt.keySet()) s.armor(ser).lastHurt = ms;
    }

    private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /** 그 시리즈 갑옷 중 하나 (랜덤) 내구도 1 추가 소모 */
    private static void damageArmorPiece(Player p, String ser) {
        java.util.List<EquipmentSlot> slots = new java.util.ArrayList<>();
        for (EquipmentSlot sl : ARMOR_SLOTS) if (ser.equals(series(p.getInventory().getItem(sl)))) slots.add(sl);
        if (!slots.isEmpty()) p.damageItemStack(slots.get(ThreadLocalRandom.current().nextInt(slots.size())), 1);
    }

    /** 슬라임 갑옷 : 낙하 피해를 무효로 하고 떨어진 높이의 50% 로 튕겨 오름 (10초에 한 번) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSlimeFall(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL || !(e.getEntity() instanceof Player p)) return;
        State s = st(p);
        long ms = System.currentTimeMillis();
        if (!armorCount(p).containsKey("slime") || ms < s.slimeFallNext) return;
        s.slimeFallNext = ms + 10000;
        double h = Math.max(p.getFallDistance(), e.getDamage() + 3) * 0.5;
        e.setCancelled(true);
        double vy = launchVelocity(h);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isValid()) return;
            Vector v = p.getVelocity();
            p.setVelocity(new Vector(v.getX(), vy, v.getZ()));
            p.setFallDistance(0);
        });
        p.getWorld().spawnParticle(Particle.ITEM_SLIME, p.getLocation(), 20, 0.4, 0.1, 0.4, 0.1);
        p.playSound(p.getLocation(), org.bukkit.Sound.BLOCK_SLIME_BLOCK_FALL, 1f, 1f);
    }

    /** 활 · 석궁 : 내구도가 절반 속도로 닳음 (2026-12-04, 바닐라로 쏠 때도) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBowWear(PlayerItemDamageEvent e) {
        Material m = e.getItem().getType();
        if (m != Material.BOW && m != Material.CROSSBOW) return;
        int d = e.getDamage(), half = d / 2 + (d % 2 == 1 && ThreadLocalRandom.current().nextBoolean() ? 1 : 0);
        if (half <= 0) e.setCancelled(true);
        else e.setDamage(half);
    }

    /** 당근 갑옷 : 내구도 3배로 닳음 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemDamage(PlayerItemDamageEvent e) {
        if ("carrot".equals(series(e.getItem())) && ARMOR.contains(kind(auricItem(e.getItem())))) e.setDamage(e.getDamage() * 3);
    }

    @EventHandler(ignoreCancelled = true)
    public void onAir(EntityAirChangeEvent e) {
        if (!(e.getEntity() instanceof Player p) || e.getAmount() >= p.getRemainingAir()) return;
        Integer n = armorCount(p).get("prismarine");
        if (n != null && Math.random() < 0.25 * n) e.setCancelled(true);
    }

    // ===== 속박 (프로스트) =====

    private boolean rooted(LivingEntity v) {
        Root r = roots.get(v.getUniqueId());
        return r != null && r.until() > System.currentTimeMillis();
    }

    private void lockRoot(LivingEntity v) {
        if (v instanceof Player p) {
            PlayerSpeed.lock(p, "auric_root");
            return;
        }
        for (Attribute at : new Attribute[]{Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH}) {
            AttributeInstance inst = v.getAttribute(at);
            if (inst != null && inst.getModifier(rootKey) == null)
                inst.addModifier(new AttributeModifier(rootKey, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    private void root(LivingEntity v, long dur) {
        if (rooted(v) || org.ratta.minecraftCookieAbility.ability.Unstoppable.is(v)) return;
        if (v instanceof Player p) {
            Integer n = armorCount(p).get("frost");
            if (n != null) {
                Armor a = st(p).armor("frost");
                if (a.tokens >= 5 - n) {        // 프로스트 갑옷이 속박 무효
                    a.tokens -= 5 - n;
                    return;
                }
            }
        }
        lockRoot(v);
        roots.put(v.getUniqueId(), new Root(v, System.currentTimeMillis() + dur));
        v.getWorld().spawnParticle(Particle.SNOWFLAKE, v.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0.02);
    }

    private void unroot(LivingEntity v) {
        if (v instanceof Player p) {
            PlayerSpeed.clear(p, "auric_root");
            return;
        }
        for (Attribute at : new Attribute[]{Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH}) {
            AttributeInstance inst = v.getAttribute(at);
            if (inst != null) inst.removeModifier(rootKey);
        }
    }

    // ===== 채굴 =====

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDigStart(BlockDamageEvent e) {
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        String ser = series(hand);
        State s = st(p);
        s.digBlock = e.getBlock();
        s.digHard = Math.min(60, Math.max(0, e.getBlock().getType().getHardness()));
        s.digBoost = false;
        if ("frost".equals(ser) && MINE.contains(kind(auricItem(hand)))) {
            Tool t = s.tool("frost");
            if (t.stacks > 0) {
                t.stacks--;
                s.digBoost = true;
            }
        }
    }

    @EventHandler
    public void onDigAbort(BlockDamageAbortEvent e) {
        State s = states.get(e.getPlayer().getUniqueId());
        if (s != null) s.digBoost = false;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (breaking) return;
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        String ser = series(hand);
        State s = st(p);
        s.digBoost = false;
        if (ser == null || !MINE.contains(kind(auricItem(hand)))) return;
        long ms = System.currentTimeMillis();
        Tool t = s.tool(ser);
        switch (ser) {
            case "resin", "tear" -> t.stacks = Math.max(0, t.stacks - 5);
            case "jade", "magma" -> {
                if (t.stacks > 0 && ms >= t.digLock) {
                    t.stacks--;
                    t.digLock = ms + 1500;
                }
            }
            case "amethyst" -> {
                t.amT = Math.min(20, t.amT + 1);
                t.amTLast = ms;
                t.amTNext = ms + 5000;
            }
            case "echo" -> echoActive(t, ms);
            case "berry" -> berryUse(p, t);
            case "wheat" -> {
                if (t.stacks > 0) {
                    t.stacks--;
                    feed(p);
                    damageHeld(p, "wheat");
                }
            }
            case "slime" -> {
                if (t.stacks > 0) {
                    t.stacks--;
                    slimeArea(p, e.getBlock());
                }
            }
            case "lapis" -> {
                // 20스택 + 행운이 있으면 행운 2배로 다시 계산한 드롭, 스택 0
                int f = hand.getEnchantmentLevel(Enchantment.FORTUNE);
                if (t.stacks >= 20 && f > 0 && e.isDropItems()) {
                    ItemStack boosted = hand.clone();
                    boosted.addUnsafeEnchantment(Enchantment.FORTUNE, f * 2);
                    Block b = e.getBlock();
                    java.util.Collection<ItemStack> drops = b.getDrops(boosted, p);
                    e.setDropItems(false);
                    Location at = b.getLocation().add(0.5, 0.5, 0.5);
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        for (ItemStack d : drops) at.getWorld().dropItemNaturally(at, d);
                    });
                    t.stacks = 0;
                    at.getWorld().spawnParticle(Particle.ENCHANT, at, 30, 0.4, 0.4, 0.4, 0.5);
                }
            }
            default -> {
            }
        }
    }

    /** 슬라임 : 부순 블록을 가운데로, 바라본 면에 맞춘 3x3 의 같은 블록을 함께 캠 (다음 틱) */
    private void slimeArea(Player p, Block center) {
        Material type = center.getType();
        org.bukkit.util.RayTraceResult r = p.rayTraceBlocks(7);
        BlockFace face = r != null && r.getHitBlockFace() != null ? r.getHitBlockFace() : BlockFace.UP;
        java.util.List<Block> list = new java.util.ArrayList<>();
        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                if (a == 0 && b == 0) continue;
                Block o = switch (face) {
                    case UP, DOWN -> center.getRelative(a, 0, b);
                    case NORTH, SOUTH -> center.getRelative(a, b, 0);
                    default -> center.getRelative(0, a, b);
                };
                list.add(o);
            }
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            breaking = true;
            try {
                for (Block o : list) {
                    if (o.getType() != type || o.getType().getHardness() < 0) continue;
                    if (!"slime".equals(series(p.getInventory().getItemInMainHand()))) break;   // 도구가 부서지면 멈춤
                    p.breakBlock(o);
                }
            } finally {
                breaking = false;
            }
        });
    }

    /** 꿀 도구 : 캔 블록 드롭이 바로 인벤토리로 (꽉 차면 남는 것만 바닥) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(BlockDropItemEvent e) {
        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!"honey".equals(series(hand)) || !MINE.contains(kind(auricItem(hand)))) return;
        Iterator<Item> it = e.getItems().iterator();
        while (it.hasNext()) {
            Item item = it.next();
            Map<Integer, ItemStack> left = p.getInventory().addItem(item.getItemStack());
            if (left.isEmpty()) it.remove();
            else item.setItemStack(left.values().iterator().next());
        }
    }

    /** 지금 손에 든 도구의 파괴 속도 보너스 (add_multiplied_total) */
    private double mineBonus(Player p, State s, String ser, String k) {
        if (ser == null || !MINE.contains(k)) return 0;
        Tool t = s.tool(ser);
        return switch (ser) {
            case "resin", "tear" -> 0.2 * t.stacks;
            case "frost" -> s.digBoost ? 2.0 : 0;
            case "prismarine" -> p.isInWater() ? 2.0 : 0;
            case "jade" -> s.digHard < 0 ? 0 : 0.75 + t.stacks / 5.0 * (60 - s.digHard) / 60.0;
            case "magma" -> s.digHard < 0 ? 0 : 0.75 + t.stacks / 5.0 * s.digHard / 60.0;
            case "amethyst" -> 0.1 * t.amT;
            case "echo" -> 0.1 * t.stacks;
            default -> 0;
        };
    }

    // ===== 매 틱 =====

    private void tick() {
        tickNo++;
        long ms = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            State s = st(p);
            if (tickNo % 20 == 0) enforceOneSeries(p, s);
            ItemStack hand = effectHand(p);
            String held = series(hand);
            String heldKind = held == null ? null : kind(auricItem(hand));
            textbar.update(p, heldKind == null || ARMOR.contains(heldKind) || "ingot".equals(heldKind) ? null : held);

            // 공중 판정 (달 갑옷 · 꿀 갑옷) : 땅 · 물 · 용암에 닿지 않고, 매달리거나 타고 있지 않음
            boolean air = !p.isOnGround() && !p.isInWater() && !p.isInLava() && !p.isClimbing() && p.getVehicle() == null;
            if (air) {
                if (s.airSince == 0) s.airSince = ms;
            } else {
                s.airSince = 0;
            }

            // 무기 · 도구 스택 충전 · 감소
            if ("moon".equals(s.invSeries)) moonTick(s.tool("moon"), ms);
            else if (s.invSeries != null) toolTick(s.tool(s.invSeries), s.invSeries, ms, s.invSeries.equals(held));
            else if (!s.tools.isEmpty()) s.tools.clear();      // 시리즈 무기 · 도구가 하나도 없으면 (별 제외) 스택 전부 삭제
            updateNumbers(p, s);
            s.appliedMine = applyMod(p, Attribute.BLOCK_BREAK_SPEED, mineKey, s.appliedMine, mineBonus(p, s, held, heldKind));

            // 갑옷
            if (tickNo % 5 == 0) armorTick(p, s, ms);

            // 꿀 갑옷 : 벽에 붙어 떨어지면 천천히 미끄러지고 낙하 거리를 다시 시작
            double y = p.getLocation().getY();
            double vy = Double.isNaN(s.lastY) ? 0 : y - s.lastY;
            s.lastY = y;
            if (air && vy < -0.1 && s.lastCnt.containsKey("honey") && touchingWall(p)) {
                Vector v = p.getVelocity();
                p.setVelocity(new Vector(v.getX() * 0.5, -0.1, v.getZ() * 0.5));
                p.setFallDistance(0);
                if (s.slideTicks++ % 4 == 0)
                    p.getWorld().spawnParticle(Particle.FALLING_HONEY, p.getLocation().add(0, 0.8, 0), 2, 0.3, 0.4, 0.3, 0);
            } else if (!air) {
                s.slideTicks = 0;
            }

            // 체리 간섭 파티클 (0.8초마다)
            if (tickNo % 16 == 0 && !s.markEnt.isEmpty()) {
                s.marks.entrySet().removeIf(en -> en.getValue() <= ms);
                s.markEnt.keySet().retainAll(s.marks.keySet());
                for (LivingEntity m : s.markEnt.values()) {
                    if (m.isValid() && !m.isDead())
                        m.getWorld().spawnParticle(Particle.CHERRY_LEAVES, m.getLocation().add(0, 1, 0), 3, 0.5, 0.5, 0.5, 0.1);
                }
            }
        }
        // 속박 풀기
        Iterator<Root> it = roots.values().iterator();
        while (it.hasNext()) {
            Root r = it.next();
            if (r.until() <= ms || !r.e().isValid() || r.e().isDead()) {
                unroot(r.e());
                it.remove();
            }
        }
    }

    private static void toolTick(Tool t, String ser, long ms, boolean holding) {
        switch (ser) {
            case "resin", "tear" -> charge(t, ms, 1000, 17);
            case "frost" -> charge(t, ms, 1000, 6);
            case "jade", "magma" -> {
                if (ms < t.noChargeUntil) t.next = Math.max(t.next, t.noChargeUntil);   // 피해를 준 뒤 1초 동안 안 참
                else charge(t, ms, 2700, 20);
            }
            case "berry" -> {
                if (holding) charge(t, ms, 1000, 20);
                else t.next = 0;
            }
            case "prismarine" -> {
                if (t.prismTok > 0 && ms - t.prismLastHit > 5000) {
                    t.prismTok = 0;
                    t.prismSum = 0;
                }
            }
            case "amethyst" -> {
                if (t.stacks > 0 && ms - t.amWLast > 5000 && ms >= t.amWNext) {
                    t.stacks--;
                    t.amWNext = ms + 500;           // 무기 : 초당 −2 (도구는 초당 −1 그대로)
                }
                if (t.amT > 0 && ms - t.amTLast > 5000 && ms >= t.amTNext) {
                    t.amT--;
                    t.amTNext = ms + 1000;
                }
            }
            case "echo" -> {
                if (ms - t.echoLast >= 8000) t.stacks = 20;
                else if (t.stacks > 0 && ms >= t.next) {
                    t.stacks--;
                    t.next = ms + 200;
                }
            }
            case "slime", "honey" -> heldCharge(t, ms, holding, 2000, 9, 500);     // 2초마다 +1, 안 들면 초당 −2
            case "wheat" -> heldCharge(t, ms, holding, 4000, 9, 1000);             // 4초마다 +1, 안 들면 초당 −1
            case "quartz", "lapis" -> {                                            // 들고 있으면 초당 +1, 안 들면 그대로
                if (holding) charge(t, ms, 1000, 20);
                else t.next = 0;
            }
            default -> {
            }
        }
    }

    /** 들고 있으면 gapMs 마다 +1 (최대 max), 안 들고 있으면 decayMs 마다 −1 */
    private static void heldCharge(Tool t, long ms, boolean holding, long gapMs, int max, long decayMs) {
        if (t.held == null || t.held != holding) {
            t.held = holding;
            t.next = 0;
        }
        if (holding) {
            charge(t, ms, gapMs, max);
        } else if (t.stacks > 0) {
            if (t.next == 0) t.next = ms + decayMs;
            else if (ms >= t.next) {
                t.stacks--;
                t.next = ms + decayMs;
            }
        }
    }

    /** 몸 옆 (0.4블록 안) 에 단단한 블록이 있는지 (발 · 머리 높이) */
    private static boolean touchingWall(Player p) {
        Location l = p.getLocation();
        double[][] off = {{0.4, 0}, {-0.4, 0}, {0, 0.4}, {0, -0.4}};
        for (double[] o : off) {
            for (double dy : new double[]{0.2, 1.2}) {
                if (l.getWorld().getBlockAt((int) Math.floor(l.getX() + o[0]), (int) Math.floor(l.getY() + dy),
                        (int) Math.floor(l.getZ() + o[1])).getType().isSolid()) return true;
            }
        }
        return false;
    }

    /** 청금석 약탈 2배 : 청금석 효과로 맞고 1초 안에 죽으면 드롭마다 0 ~ 약탈 레벨 개 더 */
    @EventHandler(priority = EventPriority.HIGH)
    public void onLootDeath(EntityDeathEvent e) {
        long[] m = lootMarks.remove(e.getEntity().getUniqueId());
        if (lootMarks.size() > 64) lootMarks.values().removeIf(x -> x[1] <= System.currentTimeMillis());
        if (m == null || m[1] < System.currentTimeMillis()) return;
        for (ItemStack d : e.getDrops()) {
            if (d == null || d.getType() == Material.AIR) continue;
            int extra = ThreadLocalRandom.current().nextInt((int) m[0] + 1);
            d.setAmount(Math.min(d.getMaxStackSize(), d.getAmount() + extra));
        }
    }

    // ===== 달 무기 · 도구 (2026-12-30, 사용자) =====
    // 20초에 1스택 (최대 8), 피해를 주면 10초 동안 (갱신) 5초에 1스택. 특수직접피해로 맞히면 1스택을 써서 그 피해 +125% · 0.35초 동안 피해 X.
    // 같은 순간 (틱) 에 맞힌 것은 한 공격 → 여럿을 맞혀도 1스택 · 모두 +125% · 무적 한 번.

    private static final int MOON_MAX = 8;
    private static final double MOON_BONUS = 1.25;
    private static final long MOON_SLOW_MS = 20_000, MOON_FAST_MS = 5_000, MOON_FAST_FOR_MS = 10_000, MOON_SAFE_MS = 350;

    private static void moonTick(Tool t, long ms) {
        long gone = t.moonLast == 0 ? 0 : Math.max(0, Math.min(1000, ms - t.moonLast));
        t.moonLast = ms;
        if (t.stacks >= MOON_MAX) {
            t.moonProg = 0;
            return;
        }
        t.moonProg += gone / (double) (ms < t.moonFastUntil ? MOON_FAST_MS : MOON_SLOW_MS);
        if (t.moonProg < 1) return;
        t.moonProg -= 1;
        t.stacks++;
    }

    private static boolean moonReady(Tool t) {
        return t.stacks > 0 || t.moonTick == Bukkit.getCurrentTick();
    }

    /** 지금 특수직접피해에 더해질 비율 (0 = 없음, 1.25 = +125%). 원래 피해가 0 인 기술 (73 앉기 + F) 에 합연산으로 쓸 것 */
    public static double specialBonus(Player p) {
        if (instance == null) return 0;
        ItemStack hand = effectHand(p);
        if (!"moon".equals(series(hand)) || !isToolItem(hand)) return 0;
        return moonReady(instance.st(p).tool("moon")) ? MOON_BONUS : 0;
    }

    /** 달 무기로 실제로 맞혔을 때 : 충전 빨라짐, 특수직접피해면 1스택 → 0.35초 피해 X */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMoonHit(EntityDamageByEntityEvent e) {
        boolean boosted = moonHits.remove(e);
        if (internal || !(e.getEntity() instanceof LivingEntity v)) return;
        Hit h = resolve(e);
        if (h == null || !"moon".equals(h.series()) || v == h.p() || ARMOR.contains(kind(h.item()))) return;
        long ms = System.currentTimeMillis();
        State s = st(h.p());
        Tool t = s.tool("moon");
        t.moonFastUntil = ms + MOON_FAST_FOR_MS;
        int tick = Bukkit.getCurrentTick();
        if (!boosted || t.moonTick == tick || t.stacks <= 0) return;
        t.moonTick = tick;
        t.stacks--;
        s.moonSafeUntil = ms + MOON_SAFE_MS;
        h.p().getWorld().spawnParticle(Particle.END_ROD, h.p().getLocation().add(0, 1, 0), 8, 0.35, 0.5, 0.35, 0.02);
    }

    /** 스택을 쓴 뒤 0.35초 : 피해 X (명령 · 공허 제외) */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onMoonSafe(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || System.currentTimeMillis() >= s.moonSafeUntil) return;
        if (e.getCause() != EntityDamageEvent.DamageCause.KILL && e.getCause() != EntityDamageEvent.DamageCause.VOID) e.setCancelled(true);
    }

    /** gapMs 마다 1씩, 최대 max */
    private static void charge(Tool t, long ms, long gapMs, int max) {
        if (t.stacks >= max) {
            t.next = ms + gapMs;
            return;
        }
        if (t.next == 0) t.next = ms + gapMs;
        else if (ms >= t.next) {
            t.stacks++;
            t.next = ms + gapMs;
        }
    }

    private void armorTick(Player p, State s, long ms) {
        Map<String, Integer> cnt = armorCount(p);
        s.lastCnt = cnt;
        for (Map.Entry<String, Armor> en : s.armor.entrySet()) {
            Armor a = en.getValue();
            int n = cnt.getOrDefault(en.getKey(), 0);
            if (n < a.n) {                       // 벗으면 토큰 삭제
                a.tokens = 0;
                a.count = 0;
                a.next = 0;
            }
            a.n = n;
        }
        for (Map.Entry<String, Integer> en : cnt.entrySet()) {
            String ser = en.getKey();
            int n = en.getValue();
            Armor a = s.armor(ser);
            if (a.n == 0) a.n = n;
            switch (ser) {
                case "resin", "tear" -> {
                    if (ms - a.lastHurt >= 2000) chargeArmor(a, ms, 1000, 17);
                    else a.next = 0;
                }
                case "frost" -> chargeArmor(a, ms, 3000, 6);
                case "moon" -> {
                    // 공중 2초 이상 + 5초간 안 맞았을 때만 충전, 땅에서는 0.5초마다 −1
                    if (s.airSince != 0) {
                        if (ms - s.airSince >= 2000 && ms - a.lastHurt >= 5000) chargeArmor(a, ms, 1000, 25);
                        else a.next = 0;
                    } else if (a.tokens > 0) {
                        if (a.next == 0 || a.next > ms + 500) a.next = ms + 500;
                        if (ms >= a.next) {
                            a.tokens--;
                            a.next = ms + 500;
                        }
                    } else {
                        a.next = 0;
                    }
                }
                case "prismarine" -> {
                    if (ms - a.lastHurt >= 10000) a.count = 0;
                }
                case "slime", "honey" -> chargeArmor(a, ms, 2000, 9);
                case "wheat" -> chargeArmor(a, ms, 4000L * (5 - n), 9);
                case "quartz", "lapis" -> chargeArmor(a, ms, 1000, 20);
                case "berry" -> {
                    chargeArmor(a, ms, (7 - n) * 1000L, 30);
                    AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
                    if (mh != null && p.getHealth() < mh.getValue() && a.tokens > 0 && ms >= a.healNext) {
                        a.tokens--;
                        heal(p, 0.5);
                        a.healNext = ms + 2000;
                    }
                }
                case "amethyst" -> {
                    if (a.tokens > 0 && ms - a.lastHurt >= 4000 && ms >= a.next) {
                        a.tokens--;
                        a.next = ms + 250;
                    }
                }
                case "echo" -> {
                    if (ms - a.lastHurt >= 6000) a.tokens = 20;
                    else if (a.tokens > 0 && ms >= a.next) {
                        a.tokens--;
                        a.next = ms + 250;
                    }
                }
                default -> {
                }
            }
        }
    }

    private static void chargeArmor(Armor a, long ms, long gapMs, int max) {
        if (a.tokens >= max) {
            a.next = ms + gapMs;
            return;
        }
        if (a.next == 0) a.next = ms + gapMs;
        else if (ms >= a.next) {
            a.tokens++;
            a.next = ms + gapMs;
        }
    }

    // ===== 한 시리즈만 =====

    // ===== 스택 숫자 (슬롯 아이콘 왼쪽 위, 2026-12-04 — 내구도 막대에 가려서 오른쪽 아래에서 옮김) =====
    // 리소스팩 (tools/stack_number_rp.py) 이 GUI 에서 custom_model_data floats[0] 를 숫자 그림으로 겹쳐 그림. 0 = 안 보임.
    // 스택 값이 바뀌었을 때와 1초마다 인벤토리 (0~35 + 왼손) 의 시리즈 무기 · 도구에 적음 (값이 같으면 건드리지 않음).

    private static int shownStacks(State s, String ser, String k) {
        Tool t = s.tools.get(ser);
        if (t == null) return 0;
        int n = switch (ser) {
            case "cherry", "carrot", "star" -> 0;
            case "prismarine" -> t.prismTok;
            case "amethyst" -> ("pickaxe".equals(k) || "shovel".equals(k)) ? t.amT : t.stacks;
            default -> t.stacks;
        };
        return Math.max(0, Math.min(25, n));
    }

    /** 활을 당기는 동안 바뀐 스택이 칸에 안 보여서, 쏘거나 놓은 다음 틱에 다시 적고 인벤토리를 새로 보냄 (2026-12-04) */
    private void refreshNumbers(Player p) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            State s = st(p);
            s.numKey = Integer.MIN_VALUE;
            updateNumbers(p, s);
            p.updateInventory();
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onStopDraw(io.papermc.paper.event.player.PlayerStopUsingItemEvent e) {
        if (e.getItem().getType() == Material.BOW && isToolItem(e.getItem())) refreshNumbers(e.getPlayer());
    }

    private void updateNumbers(Player p, State s) {
        String ser = s.invSeries;
        int key = ser == null ? -1 : shownStacks(s, ser, "sword") * 100 + shownStacks(s, ser, "pickaxe");
        if (key == s.numKey && tickNo % 20 != 0) return;
        s.numKey = key;
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i <= 40; i++) {
            if (i > 35 && i < 40) continue;                 // 갑옷 칸
            ItemStack it = inv.getItem(i);
            if (!isToolItem(it)) continue;
            int n = shownStacks(s, series(it), kind(auricItem(it)));
            if (setNumber(it, n)) inv.setItem(i, it);
        }
    }

    /** custom_model_data floats[0] = n (바뀌었으면 true) */
    private static boolean setNumber(ItemStack it, int n) {
        io.papermc.paper.datacomponent.item.CustomModelData cur =
                it.getData(io.papermc.paper.datacomponent.DataComponentTypes.CUSTOM_MODEL_DATA);
        float have = cur != null && !cur.floats().isEmpty() ? cur.floats().get(0) : 0;
        if (have == n) return false;
        if (n == 0) it.unsetData(io.papermc.paper.datacomponent.DataComponentTypes.CUSTOM_MODEL_DATA);
        else it.setData(io.papermc.paper.datacomponent.DataComponentTypes.CUSTOM_MODEL_DATA,
                io.papermc.paper.datacomponent.item.CustomModelData.customModelData().addFloat(n).build());
        return true;
    }

    /** 버린 시리즈 무기 · 도구는 숫자를 지움 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDropNumber(org.bukkit.event.player.PlayerDropItemEvent e) {
        ItemStack it = e.getItemDrop().getItemStack();
        if (isToolItem(it) && setNumber(it, 0)) e.getItemDrop().setItemStack(it);
    }

    private static boolean isToolItem(ItemStack it) {
        String s = series(it);
        if (s == null || "star".equals(s)) return false;
        String k = kind(auricItem(it));
        return k != null && !ARMOR.contains(k) && !k.equals("ingot");
    }

    /** 인벤토리에 별이 아닌 시리즈 무기 · 도구가 두 시리즈 이상이면 손에 든 것 (없으면 처음 찾은 것) 만 남기고 버림 */
    private void enforceOneSeries(Player p, State s) {
        ItemStack stance = org.ratta.minecraftCookieAbility.ability.AbilityUtil.stanceWeapon(p);
        if (stance != null && isToolItem(stance)) {          // 무장 중 : 보관된 무기의 시리즈 유지 (스택이 지워지지 않게)
            s.invSeries = series(stance);
            return;
        }
        PlayerInventory inv = p.getInventory();
        String keep = isToolItem(inv.getItemInMainHand()) ? series(inv.getItemInMainHand()) : null;
        Set<String> found = new LinkedHashSet<>();
        ItemStack[] contents = inv.getStorageContents();
        for (ItemStack it : contents) if (isToolItem(it)) found.add(series(it));
        if (isToolItem(inv.getItemInOffHand())) found.add(series(inv.getItemInOffHand()));
        if (keep == null && !found.isEmpty()) keep = found.iterator().next();
        s.invSeries = keep;
        if (found.size() <= 1) return;
        for (int i = 0; i < contents.length; i++) {
            ItemStack it = contents[i];
            if (isToolItem(it) && !series(it).equals(keep)) {
                inv.setItem(i, null);
                p.getWorld().dropItemNaturally(p.getLocation(), it);
            }
        }
        ItemStack off = inv.getItemInOffHand();
        if (isToolItem(off) && !series(off).equals(keep)) {
            inv.setItemInOffHand(null);
            p.getWorld().dropItemNaturally(p.getLocation(), off);
        }
        p.sendActionBar(net.kyori.adventure.text.Component.text("다른 시리즈의 무기 · 도구는 함께 가질 수 없습니다"));
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Item item = e.getItem();
        if (!isToolItem(item.getItemStack())) return;
        String s = series(item.getItemStack());
        PlayerInventory inv = p.getInventory();
        for (ItemStack it : inv.getStorageContents()) {
            if (isToolItem(it) && !series(it).equals(s)) {
                e.setCancelled(true);
                return;
            }
        }
        if (isToolItem(inv.getItemInOffHand()) && !series(inv.getItemInOffHand()).equals(s)) e.setCancelled(true);
    }

    // ===== 조합 · 수선 · 설치 =====

    // ===== 세계밖에서 떨어진 찢어진 편지 (구조물 공허 바탕의 auric 아이템, 그림 = 달빛 종이) =====

    /** 편지 = auric_item "torn_letter" (구조물 공허 바탕, 1개씩). /wepon-give 달 편지 로 받음. 디버그 막대는 원래대로 */
    static boolean isLetter(ItemStack it) {
        return it != null && "torn_letter".equals(auricItem(it));
    }

    /** auric 레시피를 결과물별로 묶음 (주괴의 두 배치 xxx · xxx_b 는 하나로) */
    private static Map<String, java.util.List<org.bukkit.inventory.Recipe>> auricRecipes() {
        Map<String, java.util.List<org.bukkit.inventory.Recipe>> groups = new java.util.TreeMap<>();
        Iterator<org.bukkit.inventory.Recipe> it = Bukkit.recipeIterator();
        while (it.hasNext()) {
            org.bukkit.inventory.Recipe r = it.next();
            // 조합대 레시피만 (화로 레시피 = 달의 주괴는 해금 없이 됨)
            if (!(r instanceof org.bukkit.inventory.CraftingRecipe k) || !"auric".equals(k.getKey().getNamespace())) continue;
            String g = k.getKey().getKey().replaceAll("_b$", "");
            groups.computeIfAbsent(g, x -> new java.util.ArrayList<>()).add(r);
        }
        return groups;
    }

    /** 편지를 들고 우클릭 → 하나 소모하고 아직 모르는 auric 레시피 하나를 랜덤으로 해금 */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onLetter(org.bukkit.event.player.PlayerInteractEvent e) {
        if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND || !isLetter(e.getItem())) return;
        e.setCancelled(true);                         // 바탕 블록 (구조물 공허) 설치 등 원래 동작 막기
        org.bukkit.event.block.Action a = e.getAction();
        if (a != org.bukkit.event.block.Action.RIGHT_CLICK_AIR && a != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        java.util.List<java.util.List<org.bukkit.inventory.Recipe>> unknown = new java.util.ArrayList<>();
        for (java.util.List<org.bukkit.inventory.Recipe> g : auricRecipes().values()) {
            for (org.bukkit.inventory.Recipe r : g) {
                if (!p.hasDiscoveredRecipe(((org.bukkit.Keyed) r).getKey())) {
                    unknown.add(g);
                    break;
                }
            }
        }
        if (unknown.isEmpty()) {
            p.sendActionBar(net.kyori.adventure.text.Component.text("더 해금할 제작법이 없습니다"));
            return;
        }
        java.util.List<org.bukkit.inventory.Recipe> pick = unknown.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(unknown.size()));
        java.util.List<NamespacedKey> keys = new java.util.ArrayList<>();
        for (org.bukkit.inventory.Recipe r : pick) keys.add(((org.bukkit.Keyed) r).getKey());
        p.discoverRecipes(keys);
        ItemStack hand = p.getInventory().getItemInMainHand();
        hand.setAmount(hand.getAmount() - 1);
        ItemStack res = pick.get(0).getResult();
        ItemMeta rm = res.getItemMeta();
        net.kyori.adventure.text.Component name = rm != null && rm.hasItemName() ? rm.itemName()
                : net.kyori.adventure.text.Component.translatable(res.translationKey());
        p.sendMessage(net.kyori.adventure.text.Component.text("찢어진 편지에서 제작법을 찾았습니다: ", net.kyori.adventure.text.format.NamedTextColor.LIGHT_PURPLE)
                .append(name.colorIfAbsent(net.kyori.adventure.text.format.NamedTextColor.WHITE)));
        p.playSound(p.getLocation(), org.bukkit.Sound.ITEM_BOOK_PAGE_TURN, 1f, 1.2f);
        p.getWorld().spawnParticle(Particle.END_ROD, p.getEyeLocation().add(p.getLocation().getDirection().multiply(0.6)), 12, 0.2, 0.2, 0.2, 0.02);
    }

    /**
     * 조합 검사 : (1) auric 레시피는 편지로 해금한 사람만 만들 수 있음
     * (2) 업그레이드 조합 (가운데 + 2·4·6·8 주괴) 은 가운데가 같은 종류의 별 아이템이어야 함
     */
    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        if (e.getRecipe() instanceof org.bukkit.Keyed k && "auric".equals(k.getKey().getNamespace())
                && e.getView().getPlayer() instanceof Player p && !p.hasDiscoveredRecipe(k.getKey())) {
            e.getInventory().setResult(null);
            return;
        }
        // 운석 : 둘레 8칸 주괴가 서로 다른 시리즈여야 함
        if (e.getRecipe() instanceof org.bukkit.Keyed mk && "auric:meteor".equals(mk.getKey().toString())) {
            Set<String> seen = new java.util.HashSet<>();
            for (ItemStack it : e.getInventory().getMatrix()) {
                String id = auricItem(it);
                if (id != null && !seen.add(id)) {
                    e.getInventory().setResult(null);
                    return;
                }
            }
            return;
        }
        ItemStack result = e.getInventory().getResult();
        String rs = series(result);
        if (rs == null) return;
        String rk = kind(auricItem(result));
        if (rk == null || rk.equals("ingot")) return;
        ItemStack[] m = e.getInventory().getMatrix();
        boolean darkLight = "darksword".equals(rk) || "lightsword".equals(rk);
        if ("star".equals(rs)) {
            // 별의 어두운 검 (주괴 2 · 8칸) · 빛의 검 (4 · 6칸) : 가운데가 진짜 별의 검이어야 함
            if (darkLight && (m.length < 9 || !"star_sword".equals(auricItem(m[4])))) e.getInventory().setResult(null);
            return;
        }
        if (m.length < 9) {
            e.getInventory().setResult(null);
            return;
        }
        String center = auricItem(m[4]);
        // 시리즈 검과 모양 · 재료가 같은 시리즈 어두운 검 · 빛의 검 : 가운데가 별의 어두운 검 · 빛의 검이면 결과를 바꿈
        if ("sword".equals(rk) && ("star_darksword".equals(center) || "star_lightsword".equals(center))) {
            ItemStack alt = DARK_LIGHT.contains(rs) ? AuricRecipes.item(rs + "_" + kind(center)) : null;
            e.getInventory().setResult(alt);
            return;
        }
        if (!("star_" + rk).equals(center)) e.getInventory().setResult(null);
    }

    @EventHandler
    public void onSmith(PrepareSmithingEvent e) {
        for (ItemStack it : e.getInventory().getContents()) {
            if (auricItem(it) != null) {
                e.setResult(null);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMend(PlayerItemMendEvent e) {
        if (series(e.getItem()) != null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        // 주괴 · 운석 (구조물 공허 바탕) 등 auric 아이템은 설치 불가
        if (auricItem(e.getItemInHand()) != null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent e) {
        Root r = roots.remove(e.getEntity().getUniqueId());
        if (r != null) unroot(r.e());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        cleanLegacy(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        removeMods(p);
        Root r = roots.remove(p.getUniqueId());
        if (r != null) unroot(p);
        states.remove(p.getUniqueId());
        textbar.forget(p);
    }

    // ===== 속성 =====

    private static double applyMod(Player p, Attribute a, NamespacedKey key, double applied, double amount) {
        if (amount == applied) return applied;
        AttributeInstance inst = p.getAttribute(a);
        if (inst == null) return applied;
        inst.removeModifier(key);
        if (amount > 0) inst.addModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        return amount;
    }

    private void removeMods(Player p) {
        AttributeInstance inst = p.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (inst != null) inst.removeModifier(mineKey);
    }

    /** 예전 버전 (데이터팩 v2 의 스택 속성, 플러그인 v3~v7 의 속성) 정리 */
    private void cleanLegacy(Player p) {
        Object[][] list = {
                {Attribute.ATTACK_DAMAGE, NamespacedKey.fromString("auric:series_dmg")},
                {Attribute.BLOCK_BREAK_SPEED, NamespacedKey.fromString("auric:series_mine")},
                {Attribute.ATTACK_SPEED, new NamespacedKey(plugin, "auric_attack_speed")},
                {Attribute.BLOCK_BREAK_SPEED, new NamespacedKey(plugin, "auric_resin_mine")},
                {Attribute.ENTITY_INTERACTION_RANGE, new NamespacedKey(plugin, "auric_prism_reach")},
                {Attribute.BLOCK_INTERACTION_RANGE, new NamespacedKey(plugin, "auric_prism_block_reach")},
        };
        for (Object[] o : list) {
            AttributeInstance inst = p.getAttribute((Attribute) o[0]);
            if (inst != null && o[1] != null) inst.removeModifier((NamespacedKey) o[1]);
        }
        removeMods(p);
        PlayerSpeed.clear(p, "auric_root");
    }
}
