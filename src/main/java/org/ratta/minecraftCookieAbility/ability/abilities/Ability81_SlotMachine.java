package org.ratta.minecraftCookieAbility.ability.abilities;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerItemMendEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.CombatStance;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 81번 - 베타딘 클래식 (예전 이름 슬롯머신)
 *   [앉기 + F] 핫바 = 1 슬롯기기 · 2 ATM 기기 · 3 상점 · 4 러시안 룰렛 (CombatStance 공통, 무장 중 F 또는 9번 칸 = 끝). 보유코인 UI 는 핫바 상태일 때만
 *   1 슬롯기기 : 좌클릭 = 눈앞에 기계 설치 → 5초 안에 채팅으로 숫자 = 그만큼 걸기 (최소 100, 입력 없으면 100). 100 미만이면 공짜 (100 건 셈)
 *        5초 동안 돌고 → 결과 글씨 3초 (색이 계속 바뀜) → 지급 · 기계 바로 파괴 → 액션바 "+N코인 지급! = 현재 N 코인" 2초. 도중에 나가면 건 돈은 날아감
 *        판 3 × 5 전체 패턴 : 가로 3칸 ×1 · 가로 L ×2 · 가로 XL ×3 · 세로 ×1 · 대각 ×1 · 지그 · 재그 ×4 · 지상 · 천상 ×7 · 눈 ×8 · 잭팟 ×10 (다른 패턴에 더해서)
 *        지급 = Σ 무늬 가치 × 패턴 배수 × 건 코인 × PAY_RATE.d(). 같은 무늬의 큰 패턴 안 작은 패턴은 X
 *        666 (1.5%) : 가진 코인 전부 잃음 → ATM 에 있던 코인을 수수료 10% 떼고 꺼내 줌. 100코인 미만이면 5초마다 1코인
 *   2 ATM : 좌클릭 → 채팅으로 넣을 코인. 넣은 코인은 도박에 못 씀. 100코인은 남겨야 함, 한 번에 가진 코인의 50% 까지, 한 번 넣으면 도박을 한 번 해야 다시 넣을 수 있음
 *   4 러시안 룰렛 : 80번 리볼버 모델. Q = 재장전 (10코인, 1.5초 — 임의로 정한 값) → 6칸 중 1칸만 실탄 (어디인지 모름)
 *        좌클릭 = 방아쇠 (0.5초마다 — 임의로 정한 값) : 실탄 = 즉시 명중 공격력 250% (40m, 거리 감소 X — 임의로 정한 값) / 공포탄 = 안 나가고 틱 소리만. 6번 다 당기면 빈 총
 *   3 상점 (큰 상자 창, 아래 줄 52 = 다음 · 51 = 이전, 닫기 버튼 없음 = ESC) : 모자라면 ATM 에서 수수료 5% 붙여 뺌
 *        1탭 부적 45종 : 소모형 40 (도박마다 1개씩, 살 때마다 기본값 +100%, 도박마다 5% 씩 원래 값으로) /
 *                       보호형 5 (666 때만 쓰임, 아주 비쌈, 살 때마다 값 ×10, 보호 없이 파산하면 값 초기화)
 *        2탭 장비 (가죽 ~ 네더라이트 · 화살, 무작위 인챈트, 내구도 조금 닳음, 수리 불가) · 3탭 음식 (1개씩, 날것 포함) : 5분마다 맨 위 줄에 9개 입고, 한 줄씩 밀림
 *        4탭 물약 · 강화 : I · II · III 단계, 사면 바로 나에게 적용
 *   코인 · ATM = 스코어보드 coin · coin_bank (2026-12-18, 서버 공용 화폐 — 예전 PDC 값은 처음 읽을 때 옮김), 부적 = 플레이어 PDC
 */
public class Ability81_SlotMachine extends CombatStance {

    // =========================================================================
    // 무늬 · 패턴
    // =========================================================================

    private enum Icon {
        CHERRY("체리", 19.4, 2, Material.SWEET_BERRIES, null),
        LEMON("레몬", 19.4, 2, Material.GLOW_BERRIES, null),
        CLOVER("클로버", 14.9, 3, Material.FERN, null),
        BELL("종", 14.9, 3, Material.BELL, null),
        DIAMOND("다이아몬드", 11.9, 5, Material.DIAMOND, null),
        TREASURE("보물", 11.9, 5, Material.CHEST, null),
        SEVEN("7", 7.5, 7, null, TextColor.color(0xFF3030)),
        SIX("6", 0, 0, null, TextColor.color(0x7A0000)),
        NINE("9", 0, 0, null, TextColor.color(0xFFD700));

        final String label;
        final double weight;
        final int value;
        final Material item;
        final TextColor color;

        Icon(String label, double weight, int value, Material item, TextColor color) {
            this.label = label;
            this.weight = weight;
            this.value = value;
            this.item = item;
            this.color = color;
        }
    }

    private static final Icon[] NORMAL = {Icon.CHERRY, Icon.LEMON, Icon.CLOVER, Icon.BELL, Icon.DIAMOND, Icon.TREASURE, Icon.SEVEN};

    /** group : 0 가로 계열 · 1 세로 · 2 대각 · 3 지그재그 · 4 지상천상 · 5 눈 */
    private record Pattern(String name, int mult, int group, Set<Integer> cells) {}

    private static final List<Pattern> PATTERNS = new ArrayList<>();

    private static void pat(String name, int mult, int group, int[][] rc) {
        Set<Integer> set = new HashSet<>();
        for (int[] x : rc) set.add(x[0] * 10 + x[1]);
        PATTERNS.add(new Pattern(name, mult, group, set));
    }

    static {
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) pat("가로", 1, 0, new int[][]{{r, c}, {r, c + 1}, {r, c + 2}});
            for (int c = 0; c < 2; c++) pat("가로 L", 2, 0, new int[][]{{r, c}, {r, c + 1}, {r, c + 2}, {r, c + 3}});
            pat("가로 XL", 3, 0, new int[][]{{r, 0}, {r, 1}, {r, 2}, {r, 3}, {r, 4}});
        }
        for (int c = 0; c < 5; c++) pat("세로", 1, 1, new int[][]{{0, c}, {1, c}, {2, c}});
        for (int c = 0; c < 3; c++) {
            pat("대각", 1, 2, new int[][]{{0, c}, {1, c + 1}, {2, c + 2}});
            pat("대각", 1, 2, new int[][]{{2, c}, {1, c + 1}, {0, c + 2}});
        }
        pat("지그", 4, 3, new int[][]{{2, 0}, {1, 1}, {0, 2}, {1, 3}, {2, 4}});
        pat("재그", 4, 3, new int[][]{{0, 0}, {1, 1}, {2, 2}, {1, 3}, {0, 4}});
        pat("지상", 7, 4, new int[][]{{2, 0}, {1, 1}, {0, 2}, {1, 3}, {2, 4}, {2, 1}, {2, 2}, {2, 3}});
        pat("천상", 7, 4, new int[][]{{0, 0}, {1, 1}, {2, 2}, {1, 3}, {0, 4}, {0, 1}, {0, 2}, {0, 3}});
        pat("눈", 8, 5, new int[][]{{0, 1}, {0, 2}, {0, 3}, {1, 0}, {1, 1}, {1, 3}, {1, 4}, {2, 1}, {2, 2}, {2, 3}});
    }

    // =========================================================================
    // 수치
    // =========================================================================

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MIN_BET = Patch.ofInt(81, "1 slot", "min_bet", 100, "MIN_BET");
    private static final Patch.Val PAY_RATE = Patch.of(81, "1 slot", "pay_rate", 0.5, "무늬 가치 × 배수 1 = 건 코인의 50% — 임의로 정한 값 (부적 없이 환수율 약 68%)");
    private static final Patch.Val SIX_CHANCE = Patch.of(81, "1 slot", "six_chance", 0.015, "SIX_CHANCE");
    private static final Patch.Val BET_WAIT_TICKS = Patch.ofInt(81, "1 slot", "bet_wait_ticks", 100, "BET_WAIT_TICKS");
    private static final Patch.Val SPIN_TICKS = Patch.ofInt(81, "1 slot", "spin_ticks", 100, "SPIN_TICKS");
    private static final Patch.Val ATM_REFUND = Patch.of(81, "2 ATM", "atm_refund", 0.9, "ATM_REFUND");
    private static final Patch.Val ATM_SHOP_FEE = Patch.of(81, "2 ATM", "atm_shop_fee", 1.05, "ATM_SHOP_FEE");
    private static final Patch.Val ATM_MAX_RATIO = Patch.of(81, "2 ATM", "atm_max_ratio", 0.5, "ATM_MAX_RATIO");
    private static final Patch.Val ATM_WAIT_TICKS = Patch.ofInt(81, "2 ATM", "atm_wait_ticks", 200, "ATM_WAIT_TICKS");
    private static final Patch.Val CHARM_PRICE_STEP = Patch.of(81, "3 shop", "charm_price_step", 1.0, "CHARM_PRICE_STEP");
    private static final Patch.Val CHARM_PRICE_DECAY = Patch.of(81, "3 shop", "charm_price_decay", 0.05, "CHARM_PRICE_DECAY");
    private static final Patch.Val GUARD_PRICE_MULT = Patch.of(81, "3 shop", "guard_price_mult", 10, "GUARD_PRICE_MULT");
    private static final Patch.Val RESTOCK_TICKS = Patch.ofInt(81, "3 shop", "restock_ticks", 5 * 60 * 20L, "RESTOCK_TICKS");
    private static final Patch.Val ROUL_COST = Patch.ofInt(81, "4 roulette", "roul_cost", 10, "ROUL_COST");
    private static final Patch.Val INF_LIVE_CHANCE = Patch.of(81, "4 roulette", "inf_live_chance", 0.25, "무한 인챈트 : 돌려받은 발마다 실탄 확률 (실탄은 최대 1발)");
    private static final Patch.Val ROUL_DMG = Patch.of(81, "4 roulette", "roul_dmg", 2.5, "ROUL_DMG");
    private static final Patch.Val ROUL_RANGE = Patch.of(81, "4 roulette", "roul_range", 40, "— 임의로 정한 값");
    private static final Patch.Val ROUL_GAP_MS = Patch.ofInt(81, "4 roulette", "roul_gap_ms", 500, "— 임의로 정한 값");
    private static final Patch.Val ROUL_RELOAD_MS = Patch.ofInt(81, "4 roulette", "roul_reload_ms", 1500, "— 임의로 정한 값");
    private static final Patch.Val PASSIVE_GAP_MS = Patch.ofInt(81, "passive", "passive_gap_ms", 5000, "PASSIVE_GAP_MS");
    // ===== 여기까지 =====
    private static final int RESULT_TICKS = 60, AFTER_TICKS = 40;
    private static final int[] STOP_AT = {40, 55, 70, 85, 100};
    private static final char COIN = '©';
    // 4 러시안 룰렛
    private static final double ROUL_KICK = 7;                              // 카메라 반동 (80번 리볼버와 같음)
    private static final Particle.DustOptions ROUL_DUST = new Particle.DustOptions(org.bukkit.Color.fromRGB(255, 120, 90), 0.8f);

    // =========================================================================
    // 부적 45종 (참고 : 나무위키 CloverPit/부적 — 효과 종류를 이 능력에 맞게 새로 만듦)
    // =========================================================================

    private enum Charm {
        // 무늬 확률
        SEED_CHERRY("체리 씨앗", Material.SWEET_BERRIES, 375, false, "체리 확률 +40%"),
        SEED_LEMON("레몬 즙", Material.GLOW_BERRIES, 375, false, "레몬 확률 +40%"),
        SEED_CLOVER("네잎클로버", Material.FERN, 500, false, "클로버 확률 +40%"),
        SEED_BELL("작은 종", Material.BELL, 500, false, "종 확률 +40%"),
        SEED_DIAMOND("다이아 원석", Material.DIAMOND_ORE, 750, false, "다이아몬드 확률 +40%"),
        SEED_TREASURE("보물 지도", Material.MAP, 750, false, "보물 확률 +40%"),
        SEED_SEVEN("행운의 7", Material.REDSTONE, 1000, false, "7 확률 +40%"),
        FRUIT("과일 바구니", Material.MELON_SLICE, 375, false, "체리 · 레몬 · 클로버 · 종 확률 +20%"),
        JEWEL("보석 주머니", Material.EMERALD, 500, false, "다이아몬드 · 보물 확률 +25%"),
        // 무늬 가치
        GOLD_CHERRY("황금 체리", Material.GOLDEN_APPLE, 500, false, "체리 가치 2배"),
        GOLD_LEMON("황금 레몬", Material.GOLD_NUGGET, 500, false, "레몬 가치 2배"),
        GOLD_CLOVER("황금 클로버", Material.LIME_DYE, 625, false, "클로버 가치 2배"),
        GOLD_BELL("황금 종", Material.GOLD_INGOT, 625, false, "종 가치 2배"),
        GOLD_DIAMOND("빛나는 다이아", Material.DIAMOND, 875, false, "다이아몬드 가치 2배"),
        GOLD_TREASURE("황금 보물상자", Material.GOLD_BLOCK, 875, false, "보물 가치 2배"),
        GOLD_SEVEN("황금 7", Material.BLAZE_ROD, 1250, false, "7 가치 2배"),
        // 패턴 배수
        RULER("가로 자", Material.STICK, 625, false, "가로 · 가로 L · 가로 XL 배수 +1"),
        PLUMB("세로 추", Material.LEAD, 500, false, "세로 배수 +2"),
        SQUARE("사선 자", Material.ARROW, 500, false, "대각 배수 +2"),
        BOLT("번개", Material.LIGHTNING_ROD, 750, false, "지그 · 재그 배수 +3"),
        CLOUD("구름", Material.WHITE_WOOL, 875, false, "지상 · 천상 배수 +4"),
        THIRD_EYE("제3의 눈", Material.ENDER_EYE, 875, false, "눈 배수 +5"),
        CROWN("황금 왕관", Material.GOLDEN_HELMET, 1250, false, "잭팟 배수 2배"),
        STAR("오각별", Material.NETHER_STAR, 750, false, "모든 패턴 배수 +1"),
        DEAD("사자의 서", Material.WRITABLE_BOOK, 875, false, "모든 패턴 배수 +2, 666 확률 +1.5%"),
        PACT("악마의 계약", Material.FIRE_CHARGE, 1250, false, "지급 2배, 666 확률 +3%"),
        // 행운 (같은 무늬 확정)
        PEPPER("빨간 고추", Material.NETHER_WART, 450, false, "무작위 칸 3개가 같은 무늬"),
        GREEN_PEPPER("풋고추", Material.SLIME_BALL, 900, false, "50% 확률로 무작위 칸 5개가 같은 무늬"),
        POT("클로버 화분", Material.FLOWER_POT, 700, false, "무작위 칸 4개가 클로버"),
        DICE("D4 주사위", Material.BONE_MEAL, 1050, false, "꽝이면 판을 한 번 다시 굴림"),
        // 지급
        CALC("망가진 계산기", Material.REPEATER, 900, false, "35% 확률로 가장 큰 패턴을 한 번 더 지급"),
        CAT("행운의 고양이", Material.STRING, 750, false, "패턴 3개 이상이면 건 코인만큼 더"),
        FAT_CAT("뚱뚱한 고양이", Material.COD, 1050, false, "패턴 5개 이상이면 건 코인 3배만큼 더"),
        DOUBLE("이중 베팅", Material.COMPARATOR, 1200, false, "지급 1.5배"),
        CONSOLE("아차상", Material.PAPER, 350, false, "꽝이면 건 코인 50% 돌려받음"),
        INSURANCE("보험 증서", Material.FILLED_MAP, 1050, false, "꽝이면 건 코인 전부 돌려받음"),
        GRANNY("할머니 지갑", Material.BUNDLE, 400, false, "결과와 상관없이 건 코인 10% 돌려받음"),
        PIGGY("저금통", Material.PINK_TERRACOTTA, 550, false, "지급의 20% 는 ATM 으로 바로 들어감"),
        INTEREST("이자 카드", Material.NAME_TAG, 700, false, "당첨이면 ATM 잔액의 2% 를 더 받음"),
        SKULL("크리스탈 해골", Material.SKELETON_SKULL, 900, false, "666 이 나오면 ATM 을 수수료 없이 돌려받음"),
        // 보호형 (666 때만 쓰임, 살 때마다 ×10, 보호 없이 파산하면 값 초기화)
        ANGEL("수호 천사", Material.TOTEM_OF_UNDYING, 14000, true, "666 을 막고 그 판 지급 3배"),
        BIBLE("두꺼운 성경", Material.BOOK, 7000, true, "666 을 한 번 확실히 막음"),
        ROSARY("묵주", Material.IRON_CHAIN, 4200, true, "666 이 나오면 35% 확률로 막음"),
        INVERT("뒤집힌 6", Material.CLOCK, 21000, true, "666 이 999 가 되어 건 코인 9배를 받음"),
        VAULT("금고 열쇠", Material.TRIAL_KEY, 10500, true, "666 때 보유 코인 절반을 지키고 ATM 은 수수료 없이");

        final String label;
        final Material icon;
        final long base;
        final boolean guard;
        final String desc;

        Charm(String label, Material icon, long base, boolean guard, String desc) {
            this.label = label;
            this.icon = icon;
            this.base = base;
            this.guard = guard;
            this.desc = desc;
        }
    }

    // =========================================================================
    // 상태
    // =========================================================================

    private enum Wait { NONE, BET, ATM }

    private static final class Machine {
        Location origin;
        Quaternionf face;
        final List<Entity> parts = new ArrayList<>();
        final ItemDisplay[][] items = new ItemDisplay[3][5];
        final TextDisplay[][] texts = new TextDisplay[3][5];
        TextDisplay title;
    }

    private static final class Spin {
        Machine m;
        long bet, payBase;
        final Icon[][] grid = new Icon[3][5];
        boolean six, nine, vault, skull, angel;
        final Set<Charm> charms = new HashSet<>();
        int tick;
        String resultText = "";
        long win, toAtm;
        BukkitRunnable task;
    }

    private static final class Extra {
        Wait wait = Wait.NONE;
        int waitLeft;
        Machine pending;
        Spin spin;
        long nextCoin;
        Component flash;
        long flashUntil;
        boolean[] chambers;          // null = 빈 총
        int chamber;
        int pulled;
        boolean infDone;             // 무한 : 이번 장전에서 이미 돌려받음 (Q 재장전 = 다시)
        long nextPull;
        long reloadUntil;
    }

    private final Map<UUID, Extra> extras = new HashMap<>();
    private final Map<String, Long> buffUntil = new HashMap<>();
    private final List<Weapon> weapons;
    private final NamespacedKey coinKey, atmKey, atmReadyKey, charmKey, priceKey, shopTagKey;
    private final NamespacedKey buffAtk, buffHp, buffArmor;

    private final ItemStack[] equipStock = new ItemStack[45];
    private final long[] equipPrice = new long[45];
    private final ItemStack[] foodStock = new ItemStack[45];
    private final long[] foodPrice = new long[45];

    public Ability81_SlotMachine(MinecraftCookieAbility plugin) {
        super(plugin, "slot");
        PlayerSpeed.init(plugin);
        coinKey = new NamespacedKey(plugin, "slot_coins");
        atmKey = new NamespacedKey(plugin, "slot_atm");
        atmReadyKey = new NamespacedKey(plugin, "slot_atm_ready");
        charmKey = new NamespacedKey(plugin, "slot_charms");
        priceKey = new NamespacedKey(plugin, "slot_charm_price");
        shopTagKey = new NamespacedKey(plugin, "slot_shop_item");
        buffAtk = new NamespacedKey(plugin, "slot_buff_atk");
        buffHp = new NamespacedKey(plugin, "slot_buff_hp");
        buffArmor = new NamespacedKey(plugin, "slot_buff_armor");
        weapons = List.of(
                new Weapon(0, "슬롯기기", NamedTextColor.GOLD, Material.GOLD_BLOCK, false, null, new Vector3f(), 1f, new Quaternionf(), 0.4, 0.3, 0.4, true, 0, 0),
                new Weapon(1, "ATM 기기", NamedTextColor.AQUA, Material.IRON_BLOCK, false, null, new Vector3f(), 1f, new Quaternionf(), 0.4, 0.3, 0.4, true, 0, 0),
                new Weapon(2, "상점", NamedTextColor.GREEN, Material.EMERALD, false, null, new Vector3f(), 1f, new Quaternionf(), 0.4, 0.3, 0.4, true, 0, 0),
                new Weapon(3, "러시안 룰렛", NamedTextColor.RED, Material.CROSSBOW, true, CubeModel.load(plugin, "models/cowboy_revolver.txt"),
                        new Vector3f(8f, -10f, 0f), 0.26f, CubeModel.X_TO_Z, 0.35, 0.24, 0.3, false, 0, 0));
        for (int i = 0; i < 5; i++) restock();
        new BukkitRunnable() {
            @Override
            public void run() {
                restock();
                refreshOpenShops();
            }
        }.runTaskTimer(plugin, RESTOCK_TICKS.l(), RESTOCK_TICKS.l());
        new BukkitRunnable() {
            @Override
            public void run() {
                tickWaits();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 81;
    }

    @Override
    public String name() {
        return "베타딘 클래식";
    }

    @Override
    protected List<Weapon> weapons() {
        return weapons;
    }

    @Override
    protected int maxAmmo(Player p) {
        return 0;
    }

    @Override
    protected boolean zoomable(int slot) {
        return false;
    }

    @Override
    protected boolean busy(Player p, Data d) {
        return true;
    }

    private Extra extra(Player p) {
        return extras.computeIfAbsent(p.getUniqueId(), k -> new Extra());
    }

    // =========================================================================
    // 저장 (PDC)
    // =========================================================================

    private long getLong(Player p, NamespacedKey k) {
        Long v = p.getPersistentDataContainer().get(k, PersistentDataType.LONG);
        return v == null ? 0 : v;
    }

    private void setLong(Player p, NamespacedKey k, long v) {
        p.getPersistentDataContainer().set(k, PersistentDataType.LONG, Math.max(0, v));
    }

    // ===== 코인 · ATM = 스코어보드 (2026-12-18 사용자 : 서버 공용 화폐, 메뉴 플러그인과 같이 씀) =====
    // 목표 coin (보유) · coin_bank (ATM). 예전 PDC 값은 처음 읽을 때 옮기고 지움
    public static final String COIN_OBJECTIVE = "coin", BANK_OBJECTIVE = "coin_bank";

    private static org.bukkit.scoreboard.Objective objective(String name, String shown) {
        org.bukkit.scoreboard.Scoreboard board = org.bukkit.Bukkit.getScoreboardManager().getMainScoreboard();
        org.bukkit.scoreboard.Objective o = board.getObjective(name);
        if (o == null) o = board.registerNewObjective(name, org.bukkit.scoreboard.Criteria.DUMMY, Component.text(shown));
        return o;
    }

    private long score(Player p, String name, String shown, NamespacedKey oldKey) {
        org.bukkit.scoreboard.Score sc = objective(name, shown).getScore(p);
        Long old = p.getPersistentDataContainer().get(oldKey, PersistentDataType.LONG);
        if (old != null) {                                   // 예전 PDC → 스코어보드
            long sum = Math.min(Integer.MAX_VALUE, (sc.isScoreSet() ? sc.getScore() : 0) + Math.max(0, old));
            sc.setScore((int) sum);
            p.getPersistentDataContainer().remove(oldKey);
        }
        return sc.isScoreSet() ? Math.max(0, sc.getScore()) : 0;
    }

    private void setScore(Player p, String name, String shown, NamespacedKey oldKey, long v) {
        score(p, name, shown, oldKey);
        objective(name, shown).getScore(p).setScore((int) Math.max(0, Math.min(Integer.MAX_VALUE, v)));
    }

    private long coins(Player p) {
        return score(p, COIN_OBJECTIVE, "코인", coinKey);
    }

    private void setCoins(Player p, long v) {
        setScore(p, COIN_OBJECTIVE, "코인", coinKey, v);
    }

    private long atm(Player p) {
        return score(p, BANK_OBJECTIVE, "ATM 코인", atmKey);
    }

    private void setAtm(Player p, long v) {
        setScore(p, BANK_OBJECTIVE, "ATM 코인", atmKey, v);
    }

    private boolean atmReady(Player p) {
        Byte b = p.getPersistentDataContainer().get(atmReadyKey, PersistentDataType.BYTE);
        return b == null || b != 0;
    }

    private void setAtmReady(Player p, boolean v) {
        p.getPersistentDataContainer().set(atmReadyKey, PersistentDataType.BYTE, (byte) (v ? 1 : 0));
    }

    private Map<Charm, Double> readMap(Player p, NamespacedKey k) {
        Map<Charm, Double> out = new EnumMap<>(Charm.class);
        String s = p.getPersistentDataContainer().get(k, PersistentDataType.STRING);
        if (s == null || s.isEmpty()) return out;
        for (String part : s.split(",")) {
            String[] kv = part.split(":");
            if (kv.length != 2) continue;
            try {
                out.put(Charm.valueOf(kv[0]), Double.parseDouble(kv[1]));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return out;
    }

    private void writeMap(Player p, NamespacedKey k, Map<Charm, Double> m) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Charm, Double> en : m.entrySet()) {
            if (sb.length() > 0) sb.append(',');
            sb.append(en.getKey().name()).append(':').append(en.getValue());
        }
        p.getPersistentDataContainer().set(k, PersistentDataType.STRING, sb.toString());
    }

    private int charmCount(Player p, Charm c) {
        return (int) Math.round(readMap(p, charmKey).getOrDefault(c, 0.0));
    }

    private void addCharm(Player p, Charm c, int delta) {
        Map<Charm, Double> have = readMap(p, charmKey);
        double n = have.getOrDefault(c, 0.0) + delta;
        if (n <= 0) have.remove(c);
        else have.put(c, n);
        writeMap(p, charmKey, have);
    }

    private long charmPrice(Player p, Charm c) {
        return Math.round(c.base * readMap(p, priceKey).getOrDefault(c, 1.0));
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!inStance(player)) return super.onSwapHand(player, manager);
        Data d = data.get(player.getUniqueId());
        if (d != null) exit(player, d);
        return true;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        return inStance(player);
    }

    @Override
    protected void fire(Player p, Data d, int slot) {
        markAction(d);
        switch (slot) {
            case 0 -> placeMachine(p);
            case 1 -> askAtm(p);
            case 2 -> openShop(p, 0);
            case 3 -> pullTrigger(p);
            default -> { }
        }
    }

    // =========================================================================
    // 4 러시안 룰렛
    // =========================================================================

    /** Q (CombatStance 재장전 키) : 4번 칸일 때만. 10코인 → 6칸 중 1칸 실탄 */
    @Override
    protected void startReload(Player p, Data d) {
        if (p.getInventory().getHeldItemSlot() != 3) return;
        Extra x = extra(p);
        if (x.reloadUntil != 0) return;
        if (coins(p) < ROUL_COST.l()) {
            plugin.getAbilityManager().flashError(p, "코인이 모자랍니다 (재장전 " + ROUL_COST.l() + COIN + ")");
            return;
        }
        setCoins(p, coins(p) - ROUL_COST.l());
        x.chambers = null;
        x.reloadUntil = System.currentTimeMillis() + ROUL_RELOAD_MS.l();
        markAction(d);
        p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, 1.0f, 0.9f);
    }

    @Override
    protected void tickStance(Player p, Data d) {
        Extra x = extras.get(p.getUniqueId());
        if (x == null || x.reloadUntil == 0 || System.currentTimeMillis() < x.reloadUntil) return;
        x.reloadUntil = 0;
        x.chambers = new boolean[6];
        x.chambers[ThreadLocalRandom.current().nextInt(6)] = true;
        x.chamber = 0;
        x.pulled = 0;
        x.infDone = false;
        p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 1.0f, 1.2f);
        p.playSound(p.getLocation(), Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.6f, 1.6f);
    }

    private void pullTrigger(Player p) {
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        if (x.reloadUntil != 0 || now < x.nextPull) return;
        if (x.chambers == null) {
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 2.0f);
            plugin.getAbilityManager().flashError(p, "빈 총 - Q 재장전 (" + ROUL_COST.l() + COIN + ")");
            return;
        }
        x.nextPull = now + org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(p, ROUL_GAP_MS.l());   // 공격속도 (2026-12-01)
        boolean live = x.chambers[x.chamber];
        x.chambers[x.chamber] = false;
        x.chamber = (x.chamber + 1) % 6;
        if (live) AbilityUtil.useWear(p, null);
        if (++x.pulled >= 6) {
            x.chambers = null;
            infRefill(p, x);
        }
        if (!live) {                                            // 공포탄 : 안 나감, 틱
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_TRIPWIRE_CLICK_ON, 1.0f, 1.8f);
            p.getWorld().playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 2.0f);
            return;
        }
        // 실탄 : 즉시 명중
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        org.bukkit.util.Vector dir = eye.getDirection().normalize();
        double range = WaterShot.clip(w, eye.toVector(), dir, ROUL_RANGE.d());
        org.bukkit.util.RayTraceResult hit = w.rayTrace(eye, dir, range, org.bukkit.FluidCollisionMode.NEVER, true, 0.1,
                e -> AbilityUtil.canHit(p, e));
        Location from = muzzle(p, weaponAt(3), 0.9);
        org.bukkit.util.Vector end = hit != null ? hit.getHitPosition() : eye.toVector().add(dir.clone().multiply(range));
        org.bukkit.util.Vector seg = end.clone().subtract(from.toVector());
        double len = seg.length();
        for (double t = 0.3; t < len; t += 0.5) {
            org.bukkit.util.Vector pt = from.toVector().add(seg.clone().multiply(t / len));
            w.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, ROUL_DUST);
        }
        if (hit != null && hit.getHitEntity() instanceof org.bukkit.entity.LivingEntity le) {
            le.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(le, atk(p) * ROUL_DMG.d(), p, AbilityUtil.Kind.HITSCAN);
            w.spawnParticle(Particle.CRIT, end.getX(), end.getY(), end.getZ(), 10, 0.15, 0.15, 0.15, 0.2);
        } else if (hit != null && hit.getHitBlock() != null) {
            w.spawnParticle(Particle.BLOCK, end.getX(), end.getY(), end.getZ(), 5, 0.05, 0.05, 0.05, 0, hit.getHitBlock().getBlockData());
        }
        w.spawnParticle(Particle.SMOKE, from, 6, 0.04, 0.04, 0.04, 0.02);
        w.playSound(from, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.0f, 1.0f);
        w.playSound(from, Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.8f);
        if (p.getVehicle() == null) {
            Location l = p.getLocation();
            l.setPitch((float) Math.max(-90, l.getPitch() - ROUL_KICK));
            p.teleport(l, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN,
                    io.papermc.paper.entity.TeleportFlag.Relative.VELOCITY_X, io.papermc.paper.entity.TeleportFlag.Relative.VELOCITY_Y,
                    io.papermc.paper.entity.TeleportFlag.Relative.VELOCITY_Z, io.papermc.paper.entity.TeleportFlag.Relative.X,
                    io.papermc.paper.entity.TeleportFlag.Relative.Y, io.papermc.paper.entity.TeleportFlag.Relative.Z,
                    io.papermc.paper.entity.TeleportFlag.Relative.YAW);
        }
    }

    /**
     * 무한 : 6발을 다 당기면 단계 비율만큼 (I · II · III = 1 · 3 · 4발) 돌려줌 (장전 한 번에 한 번). 각 발 실탄 25%, 실탄은 최대 1발 (모두 공포탄일 수도)
     */
    private static void infRefill(Player p, Extra x) {
        if (x.infDone || !AbilityUtil.infinity(p)) return;
        x.infDone = true;
        int n = AbilityUtil.infinityShare(p, 6);                // 무한 I · II · III = 6발의 25 · 50 · 75% (1 · 3 · 4발, 내림)
        if (n <= 0) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        List<Integer> lives = new ArrayList<>();
        for (int i = 0; i < n; i++) if (r.nextDouble() < INF_LIVE_CHANCE.d()) lives.add(i);
        x.chambers = new boolean[6];
        if (!lives.isEmpty()) x.chambers[lives.get(r.nextInt(lives.size()))] = true;   // 여러 발이 걸려도 실탄은 1발
        x.chamber = 0;
        x.pulled = 6 - n;
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 1f, 1.8f);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Player p = event.getPlayer();
        Extra x = extras.get(p.getUniqueId());
        if (x == null || x.wait == Wait.NONE) return;
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        event.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> handleInput(p, x, text));
    }

    private void handleInput(Player p, Extra x, String text) {
        long n;
        try {
            n = Long.parseLong(text.replace(",", "").replace(String.valueOf(COIN), "").trim());
        } catch (NumberFormatException e) {
            p.sendMessage(Component.text("숫자만 입력해 주세요", NamedTextColor.RED));
            return;
        }
        if (x.wait == Wait.BET) {
            long have = coins(p);
            if (n < MIN_BET.l()) {
                p.sendMessage(Component.text("최소 " + MIN_BET.l() + COIN + " 부터 걸 수 있습니다", NamedTextColor.RED));
                return;
            }
            if (n > have) {
                p.sendMessage(Component.text("코인이 모자랍니다 · 보유 " + have + COIN, NamedTextColor.RED));
                return;
            }
            x.wait = Wait.NONE;
            startSpin(p, x, n);
        } else if (x.wait == Wait.ATM) {
            long can = atmAllowed(p);
            if (n <= 0 || n > can) {
                p.sendMessage(Component.text("지금 넣을 수 있는 코인은 " + can + COIN + " 입니다", NamedTextColor.RED));
                return;
            }
            x.wait = Wait.NONE;
            setCoins(p, coins(p) - n);
            setAtm(p, atm(p) + n);
            setAtmReady(p, false);
            p.playSound(p.getLocation(), Sound.BLOCK_CHAIN_PLACE, 1.0f, 1.4f);
            p.sendMessage(Component.text("[ATM] " + n + COIN + " 입금 · ATM " + atm(p) + COIN, NamedTextColor.AQUA));
        }
    }

    private void tickWaits() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Extra> en : new ArrayList<>(extras.entrySet())) {
            Extra x = en.getValue();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) continue;
            if (coins(p) < MIN_BET.l() && owns(p)) {
                if (x.nextCoin == 0) x.nextCoin = now + PASSIVE_GAP_MS.l();
                else if (now >= x.nextCoin) {
                    setCoins(p, coins(p) + 1);
                    x.nextCoin += PASSIVE_GAP_MS.l();
                }
            } else {
                x.nextCoin = 0;
            }
            if (x.wait == Wait.NONE) continue;
            if (--x.waitLeft > 0) continue;
            if (x.wait == Wait.BET) {
                x.wait = Wait.NONE;
                startSpin(p, x, Math.min(MIN_BET.l(), coins(p)));
            } else {
                x.wait = Wait.NONE;
                p.sendMessage(Component.text("[ATM] 입력 시간이 지났습니다", NamedTextColor.GRAY));
            }
        }
    }

    // =========================================================================
    // 1 슬롯기기
    // =========================================================================

    private void placeMachine(Player p) {
        Extra x = extra(p);
        AbilityManager m = plugin.getAbilityManager();
        if (x.spin != null || x.pending != null) return;
        if (x.wait == Wait.ATM) x.wait = Wait.NONE;
        Location feet = p.getLocation();
        Vector fwd = AbilityUtil.horizontalForward(p);
        Location at = feet.clone().add(fwd.multiply(2.6));
        Location ground = AbilityUtil.groundBelow(at.clone().add(0, 1.5, 0), 4);
        if (ground != null) at = ground;
        at.setYaw(0);
        at.setPitch(0);
        if (at.getWorld().hasCollisionsIn(new org.bukkit.util.BoundingBox(at.getX() - 0.6, at.getY() + 0.1, at.getZ() - 0.6,
                at.getX() + 0.6, at.getY() + 2.4, at.getZ() + 0.6))) {
            m.flashError(p, "기계를 놓을 자리가 없습니다");
            return;
        }
        Machine mc = buildMachine(at, feet.getYaw());
        x.pending = mc;
        if (coins(p) < MIN_BET.l()) {
            startSpin(p, x, 0);
            return;
        }
        x.wait = Wait.BET;
        x.waitLeft = BET_WAIT_TICKS.i();
        mc.title.text(Component.text("걸 코인을 채팅에 입력", NamedTextColor.GOLD));
        p.sendMessage(Component.text("[슬롯] 걸 코인을 채팅에 숫자로 입력하세요 · 최소 " + MIN_BET.l() + COIN + ", 5초 뒤 자동으로 " + MIN_BET.l() + COIN, NamedTextColor.GOLD));
    }

    private Machine buildMachine(Location at, float playerYaw) {
        Machine mc = new Machine();
        mc.origin = at;
        mc.face = CubeModel.look(playerYaw + 180, 0);
        World w = at.getWorld();
        box(mc, -0.8f, 0f, -0.45f, 1.6f, 2.4f, 0.9f, Material.RED_CONCRETE);
        box(mc, -0.85f, 2.4f, -0.5f, 1.7f, 0.22f, 1.0f, Material.GOLD_BLOCK);
        box(mc, -0.85f, 0f, -0.5f, 1.7f, 0.12f, 1.0f, Material.GOLD_BLOCK);
        box(mc, -0.74f, 1.05f, 0.45f, 1.48f, 1.0f, 0.03f, Material.BLACK_CONCRETE);
        box(mc, -0.78f, 1.0f, 0.44f, 1.56f, 0.05f, 0.05f, Material.GOLD_BLOCK);
        box(mc, -0.78f, 2.05f, 0.44f, 1.56f, 0.05f, 0.05f, Material.GOLD_BLOCK);
        box(mc, -0.6f, 0.45f, 0.45f, 1.2f, 0.1f, 0.22f, Material.GOLD_BLOCK);
        box(mc, -0.55f, 0.3f, 0.45f, 1.1f, 0.15f, 0.05f, Material.BLACK_CONCRETE);
        box(mc, 0.8f, 1.2f, -0.05f, 0.1f, 0.12f, 0.1f, Material.IRON_BLOCK);
        box(mc, 0.84f, 1.25f, -0.03f, 0.06f, 0.75f, 0.06f, Material.LIGHT_GRAY_CONCRETE);
        box(mc, 0.79f, 1.98f, -0.08f, 0.16f, 0.16f, 0.16f, Material.REDSTONE_BLOCK);
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 5; c++) {
                Location cell = local(mc, new Vector3f((c - 2) * 0.27f, 1.55f + (1 - r) * 0.3f, 0.52f));
                mc.items[r][c] = w.spawn(cell, ItemDisplay.class, e -> {
                    e.setPersistent(false);
                    e.setBillboard(Display.Billboard.CENTER);
                    e.setBrightness(new Display.Brightness(15, 15));
                    e.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.22f, 0.22f, 0.22f), new Quaternionf()));
                });
                mc.texts[r][c] = w.spawn(cell.clone().add(0, -0.1, 0), TextDisplay.class, e -> {
                    e.setPersistent(false);
                    e.setBillboard(Display.Billboard.CENTER);
                    e.setBrightness(new Display.Brightness(15, 15));
                    e.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
                    e.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.9f, 0.9f, 0.9f), new Quaternionf()));
                });
                mc.parts.add(mc.items[r][c]);
                mc.parts.add(mc.texts[r][c]);
                show(mc, r, c, roll(null));
            }
        }
        mc.title = w.spawn(local(mc, new Vector3f(0, 2.95f, 0.3f)), TextDisplay.class, e -> {
            e.setPersistent(false);
            e.setBillboard(Display.Billboard.CENTER);
            e.setBrightness(new Display.Brightness(15, 15));
        });
        mc.parts.add(mc.title);
        w.playSound(at, Sound.BLOCK_ANVIL_PLACE, 0.6f, 1.4f);
        w.spawnParticle(Particle.CLOUD, at.clone().add(0, 1, 0), 15, 0.5, 0.8, 0.5, 0.02);
        return mc;
    }

    private static Location local(Machine mc, Vector3f v) {
        Vector3f o = mc.face.transform(new Vector3f(v));
        return mc.origin.clone().add(o.x, o.y, o.z);
    }

    private static void box(Machine mc, float x, float y, float z, float sx, float sy, float sz, Material mat) {
        mc.parts.add(mc.origin.getWorld().spawn(mc.origin, BlockDisplay.class, e -> {
            e.setPersistent(false);
            e.setBlock(mat.createBlockData());
            e.setBrightness(new Display.Brightness(15, 15));
            e.setTransformation(new Transformation(mc.face.transform(new Vector3f(x, y, z)), new Quaternionf(mc.face),
                    new Vector3f(sx, sy, sz), new Quaternionf()));
        }));
    }

    private static void show(Machine mc, int r, int c, Icon icon) {
        if (!mc.items[r][c].isValid()) return;
        if (icon.item != null) {
            mc.items[r][c].setItemStack(new ItemStack(icon.item));
            mc.texts[r][c].text(Component.empty());
        } else {
            mc.items[r][c].setItemStack(new ItemStack(Material.AIR));
            mc.texts[r][c].text(Component.text(icon.label, icon.color).decorate(TextDecoration.BOLD));
        }
    }

    private static void destroy(Machine mc) {
        if (mc == null) return;
        for (Entity e : mc.parts) e.remove();
        mc.parts.clear();
    }

    /** 확률 부적이 들어간 무늬 하나 (s == null = 연출용) */
    private static Icon roll(Spin s) {
        double[] w = new double[NORMAL.length];
        double tot = 0;
        for (int i = 0; i < NORMAL.length; i++) {
            Icon ic = NORMAL[i];
            double k = 1;
            if (s != null) {
                Set<Charm> ch = s.charms;
                if (ch.contains(Charm.FRUIT) && (ic == Icon.CHERRY || ic == Icon.LEMON || ic == Icon.CLOVER || ic == Icon.BELL)) k += 0.20;
                if (ch.contains(Charm.JEWEL) && (ic == Icon.DIAMOND || ic == Icon.TREASURE)) k += 0.25;
                if (ch.contains(Charm.SEED_CHERRY) && ic == Icon.CHERRY) k += 0.4;
                if (ch.contains(Charm.SEED_LEMON) && ic == Icon.LEMON) k += 0.4;
                if (ch.contains(Charm.SEED_CLOVER) && ic == Icon.CLOVER) k += 0.4;
                if (ch.contains(Charm.SEED_BELL) && ic == Icon.BELL) k += 0.4;
                if (ch.contains(Charm.SEED_DIAMOND) && ic == Icon.DIAMOND) k += 0.4;
                if (ch.contains(Charm.SEED_TREASURE) && ic == Icon.TREASURE) k += 0.4;
                if (ch.contains(Charm.SEED_SEVEN) && ic == Icon.SEVEN) k += 0.4;
            }
            w[i] = ic.weight * k;
            tot += w[i];
        }
        double r = ThreadLocalRandom.current().nextDouble() * tot;
        for (int i = 0; i < NORMAL.length; i++) {
            r -= w[i];
            if (r < 0) return NORMAL[i];
        }
        return Icon.CHERRY;
    }

    /** 판 채우기 (확률 · 행운 부적) */
    private void fillGrid(Spin s) {
        for (int r = 0; r < 3; r++) for (int c = 0; c < 5; c++) s.grid[r][c] = roll(s);
        if (s.charms.contains(Charm.PEPPER)) sameCells(s, 3, roll(s));
        if (s.charms.contains(Charm.GREEN_PEPPER) && ThreadLocalRandom.current().nextDouble() < 0.5) sameCells(s, 5, roll(s));
        if (s.charms.contains(Charm.POT)) sameCells(s, 4, Icon.CLOVER);
    }

    private static void sameCells(Spin s, int n, Icon icon) {
        List<Integer> cells = new ArrayList<>();
        for (int i = 0; i < 15; i++) cells.add(i);
        Collections.shuffle(cells);
        for (int i = 0; i < n; i++) s.grid[cells.get(i) / 5][cells.get(i) % 5] = icon;
    }

    private void startSpin(Player p, Extra x, long bet) {
        Machine mc = x.pending;
        x.pending = null;
        if (mc == null) return;
        Spin s = new Spin();
        s.m = mc;
        s.bet = bet;
        s.payBase = Math.max(MIN_BET.l(), bet);
        setCoins(p, coins(p) - bet);
        // 소모형 부적 : 가진 종류마다 1개씩 씀 / 소모형 값은 도박마다 5% 씩 원래대로
        Map<Charm, Double> have = readMap(p, charmKey);
        for (Charm c : Charm.values()) {
            if (c.guard) continue;
            double n = have.getOrDefault(c, 0.0);
            if (n >= 1) {
                s.charms.add(c);
                have.put(c, n - 1);
            }
        }
        have.values().removeIf(v -> v <= 0);
        writeMap(p, charmKey, have);
        Map<Charm, Double> price = readMap(p, priceKey);
        price.replaceAll((c, v) -> c.guard ? v : Math.max(1.0, v - CHARM_PRICE_DECAY.d()));
        price.values().removeIf(v -> v <= 1.0);
        writeMap(p, priceKey, price);
        if (!s.charms.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (Charm c : s.charms) names.add(c.label);
            p.sendMessage(Component.text("[슬롯] 부적 사용 : " + String.join(", ", names), NamedTextColor.LIGHT_PURPLE));
        }
        fillGrid(s);
        if (s.charms.contains(Charm.DICE) && score(s).points <= 0) fillGrid(s);       // 꽝이면 한 번 다시
        double sixChance = SIX_CHANCE.d() + (s.charms.contains(Charm.DEAD) ? 0.015 : 0) + (s.charms.contains(Charm.PACT) ? 0.03 : 0);
        if (ThreadLocalRandom.current().nextDouble() < sixChance) sixHappens(p, s);
        x.spin = s;
        setAtmReady(p, true);
        mc.title.text(Component.text(bet > 0 ? bet + " " + COIN : "무료 회전", NamedTextColor.GOLD));
        World w = mc.origin.getWorld();
        w.playSound(mc.origin, Sound.BLOCK_LEVER_CLICK, 1.0f, 0.7f);
        w.playSound(mc.origin, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.6f);
        UUID id = p.getUniqueId();
        s.task = new BukkitRunnable() {
            @Override
            public void run() {
                s.tick++;
                Player q = Bukkit.getPlayer(id);
                if (q == null) {
                    cancel();
                    destroy(s.m);
                    Extra ox = extras.get(id);
                    if (ox != null && ox.spin == s) ox.spin = null;
                    return;
                }
                tickSpin(q, s);
            }
        };
        s.task.runTaskTimer(plugin, 1L, 1L);
    }

    /** 666 판정 : 보호형 부적 순서 = 수호 천사 → 두꺼운 성경 → 묵주 (35%) → 뒤집힌 6 → 금고 열쇠 (각각 발동하면 1개 소모) */
    private void sixHappens(Player p, Spin s) {
        if (charmCount(p, Charm.ANGEL) > 0) {
            addCharm(p, Charm.ANGEL, -1);
            s.angel = true;
            p.sendMessage(Component.text("[슬롯] 수호 천사가 666 을 막았습니다 · 이번 판 지급 3배", NamedTextColor.LIGHT_PURPLE));
            return;
        }
        if (charmCount(p, Charm.BIBLE) > 0) {
            addCharm(p, Charm.BIBLE, -1);
            p.sendMessage(Component.text("[슬롯] 두꺼운 성경이 666 을 막았습니다", NamedTextColor.LIGHT_PURPLE));
            return;
        }
        if (charmCount(p, Charm.ROSARY) > 0 && ThreadLocalRandom.current().nextDouble() < 0.35) {
            addCharm(p, Charm.ROSARY, -1);
            p.sendMessage(Component.text("[슬롯] 묵주가 666 을 막았습니다", NamedTextColor.LIGHT_PURPLE));
            return;
        }
        int from = ThreadLocalRandom.current().nextInt(3);
        if (charmCount(p, Charm.INVERT) > 0) {
            addCharm(p, Charm.INVERT, -1);
            s.nine = true;
            for (int c = from; c < from + 3; c++) s.grid[1][c] = Icon.NINE;
            return;
        }
        s.six = true;
        for (int c = from; c < from + 3; c++) s.grid[1][c] = Icon.SIX;
        if (charmCount(p, Charm.VAULT) > 0) {
            addCharm(p, Charm.VAULT, -1);
            s.vault = true;
        }
        s.skull = s.charms.contains(Charm.SKULL);
    }

    private static final TextColor[] RAINBOW = {TextColor.color(0xFF4040), TextColor.color(0xFFA030), TextColor.color(0xFFF040),
            TextColor.color(0x50FF60), TextColor.color(0x40D0FF), TextColor.color(0x7070FF), TextColor.color(0xE060FF)};

    private void tickSpin(Player p, Spin s) {
        Machine mc = s.m;
        World w = mc.origin.getWorld();
        int t = s.tick;
        if (t <= SPIN_TICKS.i()) {
            for (int c = 0; c < 5; c++) {
                if (t < STOP_AT[c]) {
                    if (t % 2 == 0) for (int r = 0; r < 3; r++) show(mc, r, c, ThreadLocalRandom.current().nextDouble() < 0.04 ? Icon.SIX : roll(null));
                } else if (t == STOP_AT[c]) {
                    for (int r = 0; r < 3; r++) show(mc, r, c, s.grid[r][c]);
                    w.playSound(mc.origin, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.9f, 1.2f);
                    w.playSound(mc.origin, Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.4f);
                }
            }
            if (t % 2 == 0 && t < SPIN_TICKS.i()) w.playSound(mc.origin, Sound.UI_BUTTON_CLICK, 0.2f, 1.8f);
            if (t == SPIN_TICKS.i()) evaluate(p, s);
            return;
        }
        int after = t - SPIN_TICKS.i();
        if (after < RESULT_TICKS) {
            if (after % 3 == 0 && mc.title.isValid()) {
                TextColor col = s.six ? (after % 6 == 0 ? TextColor.color(0x8B0000) : TextColor.color(0xFF2020)) : RAINBOW[(after / 3) % RAINBOW.length];
                mc.title.text(Component.text(s.resultText, col).decorate(TextDecoration.BOLD));
            }
            return;
        }
        if (after == RESULT_TICKS) {
            pay(p, s);
            destroy(mc);
            return;
        }
        if (after >= RESULT_TICKS + AFTER_TICKS) {
            s.task.cancel();
            Extra x = extras.get(p.getUniqueId());
            if (x != null && x.spin == s) x.spin = null;
        }
    }

    /** 점수 : 패턴마다 무늬 가치 × (배수 + 부적) 의 합 */
    private record Score(double points, double best, int count, List<String> parts, Set<Integer> lit, boolean jackpot) {}

    private Score score(Spin s) {
        Set<Charm> ch = s.charms;
        List<Pattern> hit = new ArrayList<>();
        List<Icon> hitIcon = new ArrayList<>();
        for (Pattern pt : PATTERNS) {
            Icon first = null;
            boolean ok = true;
            for (int k : pt.cells()) {
                Icon ic = s.grid[k / 10][k % 10];
                if (first == null) first = ic;
                if (ic != first || ic.value <= 0) {
                    ok = false;
                    break;
                }
            }
            if (ok) {
                hit.add(pt);
                hitIcon.add(first);
            }
        }
        int all = (ch.contains(Charm.STAR) ? 1 : 0) + (ch.contains(Charm.DEAD) ? 2 : 0);
        double points = 0, best = 0;
        int count = 0;
        List<String> parts = new ArrayList<>();
        Set<Integer> lit = new HashSet<>();
        for (int a = 0; a < hit.size(); a++) {
            boolean covered = false;
            for (int b = 0; b < hit.size() && !covered; b++) {
                if (a != b && hitIcon.get(a) == hitIcon.get(b) && hit.get(b).cells().size() > hit.get(a).cells().size()
                        && hit.get(b).cells().containsAll(hit.get(a).cells())) covered = true;
            }
            if (covered) continue;
            Pattern pt = hit.get(a);
            int mult = pt.mult() + all + switch (pt.group()) {
                case 0 -> ch.contains(Charm.RULER) ? 1 : 0;
                case 1 -> ch.contains(Charm.PLUMB) ? 2 : 0;
                case 2 -> ch.contains(Charm.SQUARE) ? 2 : 0;
                case 3 -> ch.contains(Charm.BOLT) ? 3 : 0;
                case 4 -> ch.contains(Charm.CLOUD) ? 4 : 0;
                default -> ch.contains(Charm.THIRD_EYE) ? 5 : 0;
            };
            double one = value(s, hitIcon.get(a)) * mult;
            points += one;
            best = Math.max(best, one);
            count++;
            parts.add(hitIcon.get(a).label + " " + pt.cells().size() + "개!");
            lit.addAll(pt.cells());
        }
        boolean jackpot = true;
        for (int r = 0; r < 3 && jackpot; r++) for (int c = 0; c < 5; c++) if (s.grid[r][c] != s.grid[0][0]) jackpot = false;
        jackpot &= s.grid[0][0].value > 0;
        if (jackpot) {
            points += value(s, s.grid[0][0]) * (10 * (ch.contains(Charm.CROWN) ? 2 : 1) + all);
            parts.add(0, "잭팟!");
        }
        return new Score(points, best, count, parts, lit, jackpot);
    }

    private static double value(Spin s, Icon ic) {
        Set<Charm> ch = s.charms;
        boolean gold = switch (ic) {
            case CHERRY -> ch.contains(Charm.GOLD_CHERRY);
            case LEMON -> ch.contains(Charm.GOLD_LEMON);
            case CLOVER -> ch.contains(Charm.GOLD_CLOVER);
            case BELL -> ch.contains(Charm.GOLD_BELL);
            case DIAMOND -> ch.contains(Charm.GOLD_DIAMOND);
            case TREASURE -> ch.contains(Charm.GOLD_TREASURE);
            case SEVEN -> ch.contains(Charm.GOLD_SEVEN);
            default -> false;
        };
        return ic.value * (gold ? 2 : 1);
    }

    private void evaluate(Player p, Spin s) {
        World w = s.m.origin.getWorld();
        Set<Charm> ch = s.charms;
        if (s.six) {
            s.resultText = "6 6 6";
            for (int c = 0; c < 5; c++) if (s.grid[1][c] == Icon.SIX && s.m.texts[1][c].isValid()) s.m.texts[1][c].setGlowing(true);
            w.playSound(s.m.origin, Sound.ENTITY_WITHER_SPAWN, 0.7f, 0.6f);
            w.playSound(s.m.origin, Sound.BLOCK_BELL_RESONATE, 1.0f, 0.5f);
            w.spawnParticle(Particle.SOUL_FIRE_FLAME, s.m.origin.clone().add(0, 1.5, 0), 60, 0.8, 0.8, 0.5, 0.03);
            return;
        }
        if (s.nine) {
            s.win = s.payBase * 9;
            s.resultText = "9 9 9 !";
            for (int c = 0; c < 5; c++) if (s.grid[1][c] == Icon.NINE && s.m.texts[1][c].isValid()) s.m.texts[1][c].setGlowing(true);
            w.playSound(s.m.origin, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 0.8f);
            w.spawnParticle(Particle.TOTEM_OF_UNDYING, s.m.origin.clone().add(0, 2, 0), 80, 0.8, 0.6, 0.5, 0.4);
            return;
        }
        Score sc = score(s);
        double points = sc.points();
        List<String> parts = new ArrayList<>(sc.parts());
        if (ch.contains(Charm.CALC) && sc.best() > 0 && ThreadLocalRandom.current().nextDouble() < 0.35) {
            points += sc.best();
            parts.add("계산기 한 번 더!");
        }
        double win = points * s.payBase * PAY_RATE.d();
        if (ch.contains(Charm.PACT)) win *= 2;
        if (ch.contains(Charm.DOUBLE)) win *= 1.5;
        if (s.angel) win *= 3;
        if (ch.contains(Charm.CAT) && sc.count() >= 3) {
            win += s.payBase;
            parts.add("고양이!");
        }
        if (ch.contains(Charm.FAT_CAT) && sc.count() >= 5) {
            win += s.payBase * 3;
            parts.add("뚱뚱한 고양이!");
        }
        if (win > 0 && ch.contains(Charm.INTEREST)) win += atm(p) * 0.02;
        if (win <= 0 && s.bet > 0) {
            if (ch.contains(Charm.INSURANCE)) {
                win = s.bet;
                parts.add("보험!");
            } else if (ch.contains(Charm.CONSOLE)) {
                win = s.bet / 2.0;
                parts.add("아차상!");
            }
        }
        if (ch.contains(Charm.GRANNY)) win += s.bet * 0.1;
        s.win = Math.round(win);
        if (ch.contains(Charm.PIGGY)) {
            s.toAtm = Math.round(s.win * 0.2);
            s.win -= s.toAtm;
        }
        for (int k : sc.lit()) {
            if (s.m.items[k / 10][k % 10].isValid()) s.m.items[k / 10][k % 10].setGlowing(true);
            if (s.m.texts[k / 10][k % 10].isValid()) s.m.texts[k / 10][k % 10].setGlowing(true);
        }
        if (parts.isEmpty()) {
            s.resultText = "꽝...";
            w.playSound(s.m.origin, Sound.BLOCK_NOTE_BLOCK_BASS, 1.0f, 0.6f);
        } else {
            s.resultText = String.join(" & ", parts);
            w.playSound(s.m.origin, sc.jackpot() ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.2f);
            w.spawnParticle(sc.jackpot() ? Particle.TOTEM_OF_UNDYING : Particle.HAPPY_VILLAGER, s.m.origin.clone().add(0, 2, 0),
                    sc.jackpot() ? 80 : 20, 0.8, 0.6, 0.5, sc.jackpot() ? 0.4 : 0);
        }
    }

    /** 지급 (결과 3초 뒤) */
    private void pay(Player p, Spin s) {
        Extra x = extra(p);
        if (s.six) {
            long lost = coins(p);
            long keep = s.vault ? lost / 2 : 0;
            double rate = s.vault || s.skull ? 1.0 : ATM_REFUND.d();
            long back = (long) Math.floor(atm(p) * rate);
            setAtm(p, 0);
            setCoins(p, keep + back);
            p.sendMessage(Component.text("[슬롯] 666 · 가진 코인 " + (lost - keep) + COIN + " 을 잃었습니다", NamedTextColor.DARK_RED));
            if (keep > 0) p.sendMessage(Component.text("[슬롯] 금고 열쇠로 " + keep + COIN + " 을 지켰습니다", NamedTextColor.LIGHT_PURPLE));
            if (back > 0) p.sendMessage(Component.text("[ATM] " + (rate < 1 ? "수수료 10% 를 떼고 " : "수수료 없이 ") + back + COIN + " 을 꺼냈습니다", NamedTextColor.AQUA));
            if (!s.vault) {
                // 보호 없이 파산 = 보호형 부적 값 초기화
                Map<Charm, Double> price = readMap(p, priceKey);
                price.keySet().removeIf(c -> c.guard);
                writeMap(p, priceKey, price);
            }
            x.flash = Component.text("666 전재산 몰수", NamedTextColor.DARK_RED).append(Component.text("   = 현재 " + coins(p) + " 코인", NamedTextColor.GRAY));
        } else {
            setCoins(p, coins(p) + s.win);
            if (s.toAtm > 0) setAtm(p, atm(p) + s.toAtm);
            x.flash = Component.text("+" + s.win + "코인 지급!", s.win > 0 ? NamedTextColor.YELLOW : NamedTextColor.GRAY)
                    .append(Component.text("   = 현재 " + coins(p) + " 코인", NamedTextColor.GOLD))
                    .append(s.toAtm > 0 ? Component.text("   ATM +" + s.toAtm, NamedTextColor.AQUA) : Component.empty());
            if (s.win > 0) p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
        }
        x.flashUntil = System.currentTimeMillis() + AFTER_TICKS * 50L;
        Location at = s.m.origin.clone().add(0, 1, 0);
        at.getWorld().spawnParticle(Particle.CLOUD, at, 20, 0.5, 0.8, 0.5, 0.03);
        at.getWorld().playSound(at, Sound.ENTITY_ITEM_BREAK, 0.8f, 0.8f);
    }

    // =========================================================================
    // 2 ATM
    // =========================================================================

    private long atmAllowed(Player p) {
        if (!atmReady(p)) return 0;
        long have = coins(p);
        return Math.max(0, Math.min((long) Math.floor(have * ATM_MAX_RATIO.d()), have - MIN_BET.l()));
    }

    private void askAtm(Player p) {
        Extra x = extra(p);
        if (x.wait == Wait.BET || x.pending != null) return;
        if (!atmReady(p)) {
            plugin.getAbilityManager().flashError(p, "도박을 한 번 한 뒤에 다시 넣을 수 있습니다");
            return;
        }
        long can = atmAllowed(p);
        if (can <= 0) {
            plugin.getAbilityManager().flashError(p, "넣을 수 있는 코인이 없습니다 · 100" + COIN + " 은 남겨야 함");
            return;
        }
        x.wait = Wait.ATM;
        x.waitLeft = ATM_WAIT_TICKS.i();
        p.sendMessage(Component.text("[ATM] 넣을 코인을 채팅에 숫자로 입력하세요 · 최대 " + can + COIN + ", 10초", NamedTextColor.AQUA));
    }

    // =========================================================================
    // 3 상점
    // =========================================================================

    private static final String[] TAB_NAMES = {"부적", "장비", "음식", "물약 · 강화"};

    private static final class ShopHolder implements InventoryHolder {
        int tab;
        Inventory inv;

        ShopHolder(int tab) {
            this.tab = tab;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private void openShop(Player p, int tab) {
        ShopHolder h = new ShopHolder(tab);
        h.inv = Bukkit.createInventory(h, 54, Component.text("상점 - " + TAB_NAMES[tab]));
        render(p, h);
        p.openInventory(h.inv);
        p.playSound(p.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.6f, 1.2f);
    }

    private static ItemStack button(Material m, String name, NamedTextColor col, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.customName(Component.text(name, col).decoration(TextDecoration.ITALIC, false));
        List<Component> l = new ArrayList<>();
        for (String s : lore) l.add(Component.text(s, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        meta.lore(l);
        it.setItemMeta(meta);
        return it;
    }

    private static ItemStack withPrice(ItemStack src, long price) {
        ItemStack it = src.clone();
        ItemMeta meta = it.getItemMeta();
        List<Component> old = meta.lore();
        List<Component> l = old != null ? new ArrayList<>(old) : new ArrayList<>();
        l.add(Component.text("가격 : " + price + COIN, NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
        meta.lore(l);
        it.setItemMeta(meta);
        return it;
    }

    private void render(Player p, ShopHolder h) {
        Inventory inv = h.inv;
        inv.clear();
        switch (h.tab) {
            case 0 -> {
                Charm[] all = Charm.values();
                for (int i = 0; i < all.length && i < 45; i++) {
                    Charm c = all[i];
                    ItemStack it = button(c.icon, c.label, c.guard ? NamedTextColor.GOLD : NamedTextColor.LIGHT_PURPLE,
                            c.desc, c.guard ? "666 때만 쓰임" : "다음 도박에 적용", "가격 : " + charmPrice(p, c) + COIN, "보유 : " + charmCount(p, c) + "개");
                    if (charmCount(p, c) > 0) it.setAmount(Math.min(64, charmCount(p, c)));
                    inv.setItem(i, it);
                }
            }
            case 1 -> {
                for (int i = 0; i < 45; i++) if (equipStock[i] != null) inv.setItem(i, withPrice(equipStock[i], equipPrice[i]));
            }
            case 2 -> {
                for (int i = 0; i < 45; i++) if (foodStock[i] != null) inv.setItem(i, withPrice(foodStock[i], foodPrice[i]));
            }
            default -> {
                for (int i = 0; i < BUFFS.length && i < 45; i++) {
                    Buff b = BUFFS[i];
                    inv.setItem(i, button(b.icon(), b.label(), NamedTextColor.AQUA, b.desc(), "가격 : " + b.price() + COIN, "사면 바로 적용"));
                }
            }
        }
        inv.setItem(45, button(Material.GOLD_NUGGET, "보유 " + coins(p) + COIN + "  |  ATM " + atm(p) + COIN, NamedTextColor.GOLD,
                "모자라면 ATM 에서 수수료 5% 를 붙여 뺌"));
        if (h.tab == 1 || h.tab == 2) inv.setItem(46, button(Material.CLOCK, "5분마다 9개 입고", NamedTextColor.WHITE,
                "새 물건은 맨 위 줄, 한 줄씩 밀려 내려가고", "맨 아래 줄을 지나면 사라집니다"));
        inv.setItem(51, button(Material.ARROW, "이전 : " + TAB_NAMES[(h.tab + 3) % 4], NamedTextColor.WHITE));
        inv.setItem(52, button(Material.ARROW, "다음 : " + TAB_NAMES[(h.tab + 1) % 4], NamedTextColor.WHITE));
    }

    private void refreshOpenShops() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof ShopHolder h) render(p, h);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onShopClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof ShopHolder h)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player p)) return;
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= 54) return;
        if (slot == 51 || slot == 52) {
            int tab = (h.tab + (slot == 52 ? 1 : 3)) % 4;
            Bukkit.getScheduler().runTask(plugin, () -> openShop(p, tab));
            return;
        }
        if (slot >= 45) return;
        switch (h.tab) {
            case 0 -> buyCharm(p, slot);
            case 1 -> buyStock(p, equipStock, equipPrice, slot);
            case 2 -> buyStock(p, foodStock, foodPrice, slot);
            default -> buyBuff(p, slot);
        }
        render(p, h);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onShopDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof ShopHolder) event.setCancelled(true);
    }

    private boolean payCoins(Player p, long price) {
        long have = coins(p);
        if (have >= price) {
            setCoins(p, have - price);
            return true;
        }
        long need = (long) Math.ceil((price - have) * ATM_SHOP_FEE.d());
        if (atm(p) < need) {
            p.sendMessage(Component.text("[상점] 코인이 모자랍니다 · 필요 " + price + COIN + ", 보유 " + have + COIN + ", ATM " + atm(p) + COIN, NamedTextColor.RED));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }
        setCoins(p, 0);
        setAtm(p, atm(p) - need);
        p.sendMessage(Component.text("[상점] 모자란 코인을 ATM 에서 " + need + COIN + " 뺐습니다 · 수수료 5%", NamedTextColor.AQUA));
        return true;
    }

    private void buyCharm(Player p, int slot) {
        Charm[] all = Charm.values();
        if (slot >= all.length) return;
        Charm c = all[slot];
        if (!payCoins(p, charmPrice(p, c))) return;
        addCharm(p, c, 1);
        Map<Charm, Double> price = readMap(p, priceKey);
        double cur = price.getOrDefault(c, 1.0);
        price.put(c, c.guard ? cur * GUARD_PRICE_MULT.d() : cur + CHARM_PRICE_STEP.d());
        writeMap(p, priceKey, price);
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.3f);
        p.sendMessage(Component.text("[상점] " + c.label + " 구매 · 보유 " + charmCount(p, c) + "개", NamedTextColor.LIGHT_PURPLE));
    }

    private void buyStock(Player p, ItemStack[] stock, long[] prices, int slot) {
        ItemStack it = stock[slot];
        if (it == null) return;
        if (!payCoins(p, prices[slot])) return;
        stock[slot] = null;                     // 산 칸은 비어 있게
        for (ItemStack left : p.getInventory().addItem(it.clone()).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_YES, 0.8f, 1.2f);
        refreshOpenShops();
    }

    // ----- 입고 -----

    private void restock() {
        System.arraycopy(equipStock, 0, equipStock, 9, 36);
        System.arraycopy(equipPrice, 0, equipPrice, 9, 36);
        System.arraycopy(foodStock, 0, foodStock, 9, 36);
        System.arraycopy(foodPrice, 0, foodPrice, 9, 36);
        for (int i = 0; i < 9; i++) {
            long[] pr = new long[1];
            equipStock[i] = randomEquip(pr);
            equipPrice[i] = pr[0];
            foodStock[i] = randomFood(pr);
            foodPrice[i] = pr[0];
        }
    }

    private record Gear(Material mat, long price) {}

    private static final Gear[] GEARS = {
            new Gear(Material.LEATHER_HELMET, 150), new Gear(Material.LEATHER_CHESTPLATE, 250), new Gear(Material.LEATHER_LEGGINGS, 220), new Gear(Material.LEATHER_BOOTS, 150),
            new Gear(Material.GOLDEN_HELMET, 350), new Gear(Material.GOLDEN_CHESTPLATE, 550), new Gear(Material.GOLDEN_LEGGINGS, 500), new Gear(Material.GOLDEN_BOOTS, 350),
            new Gear(Material.GOLDEN_SWORD, 400), new Gear(Material.GOLDEN_AXE, 400), new Gear(Material.GOLDEN_PICKAXE, 350),
            new Gear(Material.IRON_HELMET, 600), new Gear(Material.IRON_CHESTPLATE, 1000), new Gear(Material.IRON_LEGGINGS, 900), new Gear(Material.IRON_BOOTS, 550),
            new Gear(Material.IRON_SWORD, 750), new Gear(Material.IRON_AXE, 750), new Gear(Material.IRON_PICKAXE, 650),
            new Gear(Material.DIAMOND_HELMET, 1800), new Gear(Material.DIAMOND_CHESTPLATE, 2800), new Gear(Material.DIAMOND_LEGGINGS, 2500), new Gear(Material.DIAMOND_BOOTS, 1600),
            new Gear(Material.DIAMOND_SWORD, 2000), new Gear(Material.DIAMOND_AXE, 2000), new Gear(Material.DIAMOND_PICKAXE, 1800),
            new Gear(Material.NETHERITE_HELMET, 4000), new Gear(Material.NETHERITE_CHESTPLATE, 6000), new Gear(Material.NETHERITE_LEGGINGS, 5500), new Gear(Material.NETHERITE_BOOTS, 3800),
            new Gear(Material.NETHERITE_SWORD, 4500), new Gear(Material.NETHERITE_AXE, 4500), new Gear(Material.NETHERITE_PICKAXE, 4000),
            new Gear(Material.BOW, 700), new Gear(Material.CROSSBOW, 900), new Gear(Material.TRIDENT, 3500), new Gear(Material.MACE, 5000),
            new Gear(Material.SHIELD, 450)};

    /**
     * 무작위 장비 : 인챈트 1~3개 (저주 X), 내구도 10 ~ 55% 닳음, 수리 불가. 15% 는 화살 묶음.
     * 값 = (기본 + 인챈트마다 레벨/최대레벨 × 900 (보물 인챈트 2배)) × 0.85 ~ 1.25 × 남은 내구도 반영 — 임의로 정한 값
     */
    private ItemStack randomEquip(long[] priceOut) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        if (r.nextDouble() < 0.15) {
            boolean spectral = r.nextDouble() < 0.3;
            int n = spectral ? 8 + r.nextInt(25) : 16 + r.nextInt(49);
            priceOut[0] = Math.round(n * (spectral ? 24 : 12) * (0.85 + r.nextDouble() * 0.4));
            return new ItemStack(spectral ? Material.SPECTRAL_ARROW : Material.ARROW, n);
        }
        Gear g = GEARS[r.nextInt(GEARS.length)];
        ItemStack it = new ItemStack(g.mat());
        List<Enchantment> pool = new ArrayList<>();
        for (Enchantment e : Registry.ENCHANTMENT) {
            if (e.isCursed() || !e.canEnchantItem(it)) continue;
            pool.add(e);
        }
        Collections.shuffle(pool);
        int want = 1 + r.nextInt(3);
        double price = g.price();
        ItemMeta meta = it.getItemMeta();
        List<Enchantment> chosen = new ArrayList<>();
        for (Enchantment e : pool) {
            if (chosen.size() >= want) break;
            boolean clash = false;
            for (Enchantment o : chosen) if (o.conflictsWith(e) || e.conflictsWith(o)) clash = true;
            if (clash) continue;
            int max = Math.max(1, e.getMaxLevel());
            int lvl = 1 + r.nextInt(max);
            meta.addEnchant(e, lvl, true);
            chosen.add(e);
            price += (double) lvl / max * 900 * (e.isTreasure() ? 2 : 1);
        }
        double left = 1;
        int maxDur = g.mat().getMaxDurability();
        if (meta instanceof Damageable dm && maxDur > 0) {
            double worn = 0.10 + r.nextDouble() * 0.45;
            dm.setDamage((int) Math.round(maxDur * worn));
            left = 1 - worn;
        }
        meta.lore(List.of(Component.text("상점 물건 : 수리할 수 없음", NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(shopTagKey, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        priceOut[0] = Math.round(price * (0.85 + r.nextDouble() * 0.4) * (0.5 + 0.5 * left) / 10.0) * 10;
        return it;
    }

    private record Food(Material mat, long price, int weight) {}

    /** 음식 1개씩, 값 = 예전 1개 값의 2배 — 날것 포함 */
    private static final Food[] FOODS = {
            new Food(Material.BEEF, 14, 6), new Food(Material.PORKCHOP, 14, 6), new Food(Material.CHICKEN, 10, 6), new Food(Material.MUTTON, 12, 5),
            new Food(Material.RABBIT, 12, 4), new Food(Material.COD, 10, 5), new Food(Material.SALMON, 12, 5), new Food(Material.TROPICAL_FISH, 8, 3),
            new Food(Material.POTATO, 6, 6), new Food(Material.CARROT, 6, 6), new Food(Material.BEETROOT, 6, 5), new Food(Material.APPLE, 12, 6),
            new Food(Material.MELON_SLICE, 6, 5), new Food(Material.SWEET_BERRIES, 6, 5), new Food(Material.GLOW_BERRIES, 8, 4), new Food(Material.DRIED_KELP, 4, 4),
            new Food(Material.COOKED_BEEF, 30, 6), new Food(Material.COOKED_PORKCHOP, 30, 6), new Food(Material.COOKED_CHICKEN, 20, 6), new Food(Material.COOKED_MUTTON, 24, 5),
            new Food(Material.COOKED_RABBIT, 24, 4), new Food(Material.COOKED_COD, 20, 5), new Food(Material.COOKED_SALMON, 24, 5), new Food(Material.BAKED_POTATO, 12, 6),
            new Food(Material.BREAD, 16, 6), new Food(Material.PUMPKIN_PIE, 24, 4), new Food(Material.COOKIE, 6, 4), new Food(Material.HONEY_BOTTLE, 40, 3),
            new Food(Material.MUSHROOM_STEW, 40, 3), new Food(Material.BEETROOT_SOUP, 40, 3), new Food(Material.RABBIT_STEW, 80, 2), new Food(Material.CAKE, 120, 2),
            new Food(Material.GOLDEN_CARROT, 60, 4), new Food(Material.GOLDEN_APPLE, 300, 2), new Food(Material.ENCHANTED_GOLDEN_APPLE, 3000, 1)};

    private static ItemStack randomFood(long[] priceOut) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int tot = 0;
        for (Food f : FOODS) tot += f.weight();
        int pick = r.nextInt(tot);
        Food f = FOODS[0];
        for (Food x : FOODS) {
            pick -= x.weight();
            if (pick < 0) {
                f = x;
                break;
            }
        }
        priceOut[0] = f.price();
        return new ItemStack(f.mat(), 1);
    }

    private boolean shopItem(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(shopTagKey, PersistentDataType.BYTE);
    }

    @EventHandler
    public void onAnvil(PrepareAnvilEvent event) {
        Inventory inv = event.getInventory();
        if (shopItem(inv.getItem(0)) || shopItem(inv.getItem(1))) event.setResult(null);
    }

    @EventHandler
    public void onGrind(PrepareGrindstoneEvent event) {
        Inventory inv = event.getInventory();
        if (shopItem(inv.getItem(0)) || shopItem(inv.getItem(1))) event.setResult(null);
    }

    @EventHandler
    public void onCraftRepair(PrepareItemCraftEvent event) {
        if (!event.isRepair()) return;
        for (ItemStack it : event.getInventory().getMatrix()) {
            if (shopItem(it)) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMend(PlayerItemMendEvent event) {
        if (shopItem(event.getItem())) event.setCancelled(true);
    }

    // ----- 4탭 물약 · 강화 : I · II · III 단계, 지속 시간은 예전의 2배 -----

    private enum BuffKind { POTION, SPEED, ATK, HP, ARMOR }

    private record Buff(String label, Material icon, long price, String desc, BuffKind kind, PotionEffectType type, int amp, int seconds, double amount) {}

    private static final Buff[] BUFFS;

    static {
        List<Buff> b = new ArrayList<>();
        String[] roman = {"I", "II", "III"};
        for (int t = 0; t < 3; t++) {
            long k = 1L << t;                    // 단계마다 값 2배
            String n = roman[t];
            b.add(new Buff("힘 " + n, Material.BLAZE_POWDER, 200 * k, "120초 동안 힘 " + n, BuffKind.POTION, PotionEffectType.STRENGTH, t, 120, 0));
            b.add(new Buff("재생 " + n, Material.GHAST_TEAR, 180 * k, "60초 동안 재생 " + n, BuffKind.POTION, PotionEffectType.REGENERATION, t, 60, 0));
            b.add(new Buff("저항 " + n, Material.IRON_INGOT, 220 * k, "180초 동안 저항 " + n, BuffKind.POTION, PotionEffectType.RESISTANCE, t, 180, 0));
            b.add(new Buff("흡수 " + n, Material.GOLDEN_APPLE, 150 * k, "240초 동안 흡수 " + n, BuffKind.POTION, PotionEffectType.ABSORPTION, t, 240, 0));
            b.add(new Buff("성급함 " + n, Material.GOLDEN_PICKAXE, 100 * k, "300초 동안 성급함 " + n, BuffKind.POTION, PotionEffectType.HASTE, t, 300, 0));
            b.add(new Buff("신속 " + n, Material.SUGAR, 120 * k, "180초 동안 이동 속도 +" + (15 * (t + 1)) + "%", BuffKind.SPEED, null, t, 180, 1 + 0.15 * (t + 1)));
            b.add(new Buff("공격력 강화 " + n, Material.NETHERITE_SCRAP, 300 * k, "120초 동안 공격력 +" + (10 * (t + 1)) + "%", BuffKind.ATK, null, t, 120, 0.10 * (t + 1)));
            b.add(new Buff("최대 체력 강화 " + n, Material.APPLE, 250 * k, "180초 동안 최대 체력 +" + (4 * (t + 1)), BuffKind.HP, null, t, 180, 4.0 * (t + 1)));
            b.add(new Buff("방어력 강화 " + n, Material.SHIELD, 220 * k, "180초 동안 방어력 +" + (3 * (t + 1)), BuffKind.ARMOR, null, t, 180, 3.0 * (t + 1)));
        }
        b.add(new Buff("즉시 치유 I", Material.GLISTERING_MELON_SLICE, 100, "바로 체력 회복", BuffKind.POTION, PotionEffectType.INSTANT_HEALTH, 0, 1, 0));
        b.add(new Buff("즉시 치유 II", Material.GLISTERING_MELON_SLICE, 200, "바로 체력 크게 회복", BuffKind.POTION, PotionEffectType.INSTANT_HEALTH, 1, 1, 0));
        b.add(new Buff("화염 저항", Material.MAGMA_CREAM, 150, "360초 동안 화염 저항", BuffKind.POTION, PotionEffectType.FIRE_RESISTANCE, 0, 360, 0));
        b.add(new Buff("투명화", Material.FERMENTED_SPIDER_EYE, 150, "240초 동안 투명화", BuffKind.POTION, PotionEffectType.INVISIBILITY, 0, 240, 0));
        b.add(new Buff("야간 투시", Material.GOLDEN_CARROT, 80, "600초 동안 야간 투시", BuffKind.POTION, PotionEffectType.NIGHT_VISION, 0, 600, 0));
        b.add(new Buff("물속 호흡", Material.PUFFERFISH, 80, "360초 동안 물속 호흡", BuffKind.POTION, PotionEffectType.WATER_BREATHING, 0, 360, 0));
        b.add(new Buff("느린 낙하", Material.PHANTOM_MEMBRANE, 100, "240초 동안 느린 낙하", BuffKind.POTION, PotionEffectType.SLOW_FALLING, 0, 240, 0));
        b.add(new Buff("행운", Material.RABBIT_FOOT, 300, "300초 동안 행운", BuffKind.POTION, PotionEffectType.LUCK, 0, 300, 0));
        BUFFS = b.toArray(new Buff[0]);
    }

    private void buyBuff(Player p, int slot) {
        if (slot >= BUFFS.length) return;
        Buff b = BUFFS[slot];
        if (!payCoins(p, b.price())) return;
        switch (b.kind()) {
            case POTION -> p.addPotionEffect(new PotionEffect(b.type(), b.seconds() * 20, b.amp(), false, true, true));
            case SPEED -> {
                PlayerSpeed.set(p, "slot_speed", b.amount(), 1.0, false);
                long until = System.currentTimeMillis() + b.seconds() * 1000L;
                buffUntil.put(p.getUniqueId() + ":speed", until);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (p.isOnline() && System.currentTimeMillis() >= buffUntil.getOrDefault(p.getUniqueId() + ":speed", 0L) - 100) PlayerSpeed.clear(p, "slot_speed");
                }, b.seconds() * 20L);
            }
            case ATK -> timedAttr(p, Attribute.ATTACK_DAMAGE, buffAtk, b.amount(), AttributeModifier.Operation.MULTIPLY_SCALAR_1, b.seconds());
            case HP -> timedAttr(p, Attribute.MAX_HEALTH, buffHp, b.amount(), AttributeModifier.Operation.ADD_NUMBER, b.seconds());
            case ARMOR -> timedAttr(p, Attribute.ARMOR, buffArmor, b.amount(), AttributeModifier.Operation.ADD_NUMBER, b.seconds());
        }
        p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_DRINK, 1.0f, 1.0f);
        p.sendMessage(Component.text("[상점] " + b.label() + " 적용", NamedTextColor.AQUA));
    }

    /** 일정 시간 속성 보정 (다시 사면 새 값 · 새 시간으로, 앞에 산 것의 끝 시각에 지우지 않음) */
    private void timedAttr(Player p, Attribute a, NamespacedKey key, double amount, AttributeModifier.Operation op, int seconds) {
        AttributeInstance inst = p.getAttribute(a);
        if (inst == null) return;
        inst.removeModifier(key);
        inst.addModifier(new AttributeModifier(key, amount, op));
        String id = p.getUniqueId() + ":" + key.getKey();
        long until = System.currentTimeMillis() + seconds * 1000L;
        buffUntil.put(id, until);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (System.currentTimeMillis() < buffUntil.getOrDefault(id, 0L) - 100) return;
            AttributeInstance i2 = p.getAttribute(a);
            if (i2 == null) return;
            i2.removeModifier(key);
            if (a == Attribute.MAX_HEALTH && p.getHealth() > i2.getValue()) p.setHealth(i2.getValue());
        }, seconds * 20L);
    }

    @EventHandler
    public void onJoinSlot(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        for (Attribute a : new Attribute[]{Attribute.ATTACK_DAMAGE, Attribute.MAX_HEALTH, Attribute.ARMOR}) {
            AttributeInstance inst = p.getAttribute(a);
            if (inst == null) continue;
            inst.removeModifier(buffAtk);
            inst.removeModifier(buffHp);
            inst.removeModifier(buffArmor);
        }
        PlayerSpeed.clear(p, "slot_speed");
    }

    @EventHandler
    public void onDisableSlot(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Extra x : extras.values()) {
            destroy(x.pending);
            if (x.spin != null) destroy(x.spin.m);
        }
    }

    // =========================================================================
    // 무장 끝 · 액션바
    // =========================================================================

    @Override
    protected void onStanceEnd(Player p, Data d) {
        Extra x = extras.get(p.getUniqueId());
        if (x != null && x.wait == Wait.ATM) x.wait = Wait.NONE;
    }

    @Override
    public Component actionBar(Player p, AbilityManager manager) {
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        Component sep = Component.text("   |   ", NamedTextColor.DARK_GRAY);
        if (x.spin != null) {
            Spin s = x.spin;
            if (s.tick < SPIN_TICKS.i()) return Component.text("결과가 나올때까지... " + String.format("%.1f", (SPIN_TICKS.i() - s.tick) / 20.0) + "s", NamedTextColor.YELLOW);
            if (s.tick < SPIN_TICKS.i() + RESULT_TICKS) return Component.text("지급까지... " + String.format("%.1f", (SPIN_TICKS.i() + RESULT_TICKS - s.tick) / 20.0) + "s", NamedTextColor.GOLD);
        }
        if (x.flash != null && now < x.flashUntil) return x.flash;
        if (x.wait == Wait.BET) {
            return Component.text("걸 코인을 채팅에 입력 · 최소 " + MIN_BET.l() + COIN + " · " + String.format("%.1f", x.waitLeft / 20.0) + "s 뒤 " + MIN_BET.l() + COIN, NamedTextColor.GOLD);
        }
        if (x.wait == Wait.ATM) {
            return Component.text("ATM : 넣을 코인을 채팅에 입력 · 최대 " + atmAllowed(p) + COIN + " · " + String.format("%.1f", x.waitLeft / 20.0) + "s", NamedTextColor.AQUA);
        }
        if (!inStance(p)) return null;                  // 핫바 상태가 아니면 보유코인 안 보임
        Component base = Component.text("보유코인 : " + coins(p) + COIN, NamedTextColor.GOLD);
        int slot = p.getInventory().getHeldItemSlot();
        if (slot == 1) {
            return Component.text("현재 보유 코인 : " + coins(p) + COIN, NamedTextColor.GOLD).append(sep)
                    .append(Component.text("ATM : " + atm(p) + COIN, NamedTextColor.AQUA)).append(sep)
                    .append(Component.text("현재 넣을 수 있는 코인 : " + atmAllowed(p) + COIN, NamedTextColor.WHITE));
        }
        if (slot == 3) {
            Component r;
            if (x.reloadUntil != 0) r = Component.text("장전 중 " + String.format("%.1f", Math.max(0, x.reloadUntil - now) / 1000.0) + "s", NamedTextColor.GRAY);
            else if (x.chambers == null) r = Component.text("빈 총 · Q 재장전 " + ROUL_COST.l() + COIN, NamedTextColor.RED);
            else r = Component.text("남은 약실 " + (6 - x.pulled) + "/6 · 실탄 " + (x.infDone ? "0~1발 (무한)" : "1발"), NamedTextColor.RED);
            return base.append(sep).append(r);
        }
        if (slot == 0 && coins(p) < MIN_BET.l()) return base.append(sep).append(Component.text("무료 회전 · 5초마다 +1", NamedTextColor.GRAY));
        return base;
    }

    @Override
    protected Component idleBar(Player p) {
        return null;
    }

    @Override
    public void clear(UUID uuid) {
        Extra x = extras.remove(uuid);
        if (x != null) {
            destroy(x.pending);
            if (x.spin != null) {
                if (x.spin.task != null) x.spin.task.cancel();
                destroy(x.spin.m);
            }
        }
        super.clear(uuid);
    }

    @Override
    public void onQuit(UUID uuid) {
        clear(uuid);
    }
}
