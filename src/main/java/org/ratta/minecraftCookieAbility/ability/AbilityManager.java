package org.ratta.minecraftCookieAbility.ability;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability01_Brave;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability02_Meditation;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability03_SpeedPotion;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability04_StoneCarving;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability05_Blink;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability06_Bomb;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability07_Rope;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability08_GoAway;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability09_HandAxe;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability10_UselessFlesh;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability11_Fissure;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability12_WhereAmI;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability13_PickACard;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability14_Yoimiya;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability15_Necromancer;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability16_Destruction;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability17_Blight;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability18_SpiritWorld;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability19_Sniper;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability20_FlyingSwords;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability21_WaveFountain;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability22_SpiritBlink;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability23_Anvil;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability24_Chicken;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability25_SonicBoom;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability26_Phantasm;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability27_GiantSword;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability28_SkyArcher;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability29_Berserker;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability30_Wriothesley;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability31_Orisa;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability32_Swordsman;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability33_Seongsin;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability34_Cavalry;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability35_Perfumer;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability36_Trickster;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability37_Railgun;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability38_Lich;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability39_Rampage;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability40_DivineFlame;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability41_Jiangshi;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability42_Fox;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability43_SlideKick;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability44_Bennett;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability45_ParrotDance;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability46_StrikePoint;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability47_Mirror;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability48_Doctor;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability49_BrassSet;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability50_Freya;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability51_Jason;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability52_Monk;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability53_Survivor;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability54_Gambler;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability55_Judge;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability56_Hillbilly;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability57_Builder;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability58_Seolha;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability59_Blacksmith;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability60_Wither;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability61_Bomber;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability62_Fungus;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability63_Bike;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability64_JudgmentNail;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability65_Jester;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability66_RockPillar;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability67_EmeraldChain;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability68_MirrorFlower;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability69_HeavyGunner;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability70_Rocketeer;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability71_Lunari;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability72_Auric;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability73_Detective;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability74_Cook;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability75_Anran;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability76_Chaturanga;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability77_Fish;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability78_Shooter;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability79_Gunner;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability80_Cowboy;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability81_SlotMachine;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability82_Duck;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability83_Shield;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability84_Terrifier;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability85_GrapeBongbong;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability86_Barbarian;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability87_Tamer;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability88_PalmWine;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability89_LightWings;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability90_LightBulb;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability91_Newton;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability92_Pepero;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability93_Mundo;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability94_Crusader;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability95_Clone;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability96_Bald;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability97_Walker;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability98_Bamboo;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability99_Bakery;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability100_FormerSailor;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability101_SkySwing;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability102_Clockmaker;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability103_HiddenBlock;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability104_MomoClassic;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability105_GlassBreaker;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability106_Mastermind;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability107_Suspicious;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability108_Rival;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability109_No49;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability110_Swarm;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 능력 목록 + 쿨타임 + 액션바 + 패시브 감시를 한 곳에서 관리합니다.
 *
 * ⚡ 최적화 포인트
 *  - 서버 전체에 타이머가 딱 1개 (0.1초 = 2틱마다)
 *  - 쿨타임 처리는 "쿨타임이 돌고 있는 플레이어"만, 다 돌면 목록에서 빠짐
 *  - 패시브 처리는 "상시 감시가 필요한 능력을 가진 플레이어"만
 *  - 쿨타임은 0.1초 단위 정수로 저장 → 소수 계산 없음
 */
public class AbilityManager {

    private static final long TICK_INTERVAL = 2L; // 2틱 = 0.1초

    private final MinecraftCookieAbility plugin;
    private final Map<Integer, Ability> abilities = new HashMap<>();
    private final Map<UUID, PlayerCooldowns> cooldowns = new HashMap<>();
    /** 쿨타임이 돌고 있거나 액션바가 떠 있는 플레이어만 */
    private final Set<UUID> active = new HashSet<>();
    /** 패시브 감시가 필요한 능력을 가진 플레이어 → 그 능력 */
    private final Map<UUID, Ability> passiveHolders = new HashMap<>();
    /** 마지막 우클릭 시각 (우클릭 + F 같은 조합 판정용) */
    private final Map<UUID, Long> lastRightClick = new HashMap<>();
    /** 능력이 던진 투사체에 붙이는 표식 (값 = 능력 번호) */
    private final NamespacedKey projectileKey;
    private BukkitTask task;

    public AbilityManager(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.projectileKey = new NamespacedKey(plugin, "ability_projectile");
        Cc.init(plugin);                                     // CC 중앙 관리 (포션 CC 배율)
        WaterShot.init(plugin);                              // 물을 지나는 투사체 규칙
        MannequinDefaults.init(plugin);                      // 모든 마네킹 : 화염 저항 · 수중 호흡
        Unstoppable.init(plugin);                            // 저지불가 (CC · 디버프 무시)
        AddOns.init(plugin);                                 // 애드온 (능력마다 최대 12개, 2개까지 켜기)
        SprintDash.init(plugin);                             // 공용 대시 (달리기 두 번)
        RelicSpeed.init(plugin);                             // 성유물 이동속도 (stat_move_speed)
        CrystalProxy.init(plugin);                           // 엔드 수정도 능력에 맞으면 터짐
        registerAll();
    }

    // =========================================================================
    // 능력 등록 — 새 능력은 여기에 한 줄씩 추가
    // =========================================================================

    private void registerAll() {
        register(new Ability01_Brave(plugin));      // 1번 - 난 용감하다!
        register(new Ability02_Meditation(plugin)); // 2번 - 명상
        register(new Ability03_SpeedPotion(plugin));      // 3번 - 속도의 포션
        register(new Ability04_StoneCarving(plugin)); // 4번 - 돌맹이 깍기
        register(new Ability05_Blink(plugin));            // 5번 - 점멸
        register(new Ability06_Bomb(plugin));       // 6번 - 폭탄이다!
        register(new Ability07_Rope(plugin));       // 7번 - 줄연결
        register(new Ability08_GoAway(plugin));     // 8번 - 저리가!
        register(new Ability09_HandAxe(plugin));    // 9번 - 손도끼
        register(new Ability10_UselessFlesh(plugin));  // 10번 - 쓸모 없는 피와 살
        register(new Ability11_Fissure(plugin));  // 11번 - 절개
        register(new Ability12_WhereAmI(plugin));  // 12번 - 나 어디있게?
        register(new Ability13_PickACard(plugin));  // 13번 - 덱섞기
        register(new Ability14_Yoimiya(plugin));  // 14번 - 염화
        register(new Ability15_Necromancer(plugin));  // 15번 - 사령술
        register(new Ability16_Destruction(plugin));  // 16번 - 파괴
        register(new Ability17_Blight(plugin));  // 17번 - 치명적인 질주
        register(new Ability18_SpiritWorld(plugin));  // 18번 - 영적세계
        register(new Ability19_Sniper(plugin));  // 19번 - 저격
        register(new Ability20_FlyingSwords(plugin));  // 20번 - 투기검
        register(new Ability21_WaveFountain(plugin));  // 21번 - 파도의 분수
        register(new Ability22_SpiritBlink(plugin));  // 22번 - 영적세계 점멸
        register(new Ability23_Anvil(plugin));  // 23번 - 대장장이의 모루
        register(new Ability24_Chicken(plugin));  // 24번 - 취킨
        register(new Ability25_SonicBoom(plugin));  // 25번 - 음파공격
        register(new Ability26_Phantasm(plugin));  // 26번 - 환등사 (예전 대시는 공용 대시로)
        register(new Ability27_GiantSword(plugin));  // 27번 - 대검 낙하
        register(new Ability28_SkyArcher(plugin));  // 28번 - 공중 포격
        register(new Ability29_Berserker(plugin));  // 29번 - 광전사
        register(new Ability30_Wriothesley(plugin));  // 30번 - 라이오슬리
        register(new Ability31_Orisa(plugin));  // 31번 - 오리사
        register(new Ability32_Swordsman(plugin));  // 32번 - 검사
        register(new Ability33_Seongsin(plugin));  // 33번 - 성신
        register(new Ability34_Cavalry(plugin));  // 34번 - 마
        register(new Ability35_Perfumer(plugin));  // 35번 - 조향사
        register(new Ability36_Trickster(plugin));  // 36번 - 사기꾼
        register(new Ability37_Railgun(plugin));  // 37번 - 마법레일건
        register(new Ability38_Lich(plugin));  // 38번 - 리치
        register(new Ability39_Rampage(plugin));  // 39번 - 살육
        register(new Ability40_DivineFlame(plugin));  // 40번 - 신염
        register(new Ability41_Jiangshi(plugin));  // 41번 - 강시
        register(new Ability42_Fox(plugin));  // 42번 - 여우 (2026-12-04 새날리기 리메이크)
        register(new Ability43_SlideKick(plugin));  // 43번 - 슬라이드 싸커킥
        register(new Ability44_Bennett(plugin));  // 44번 - 벹벹표베넷
        register(new Ability45_ParrotDance(plugin));  // 45번 - 생멸
        register(new Ability46_StrikePoint(plugin));  // 46번 - 타격지점
        register(new Ability47_Mirror(plugin));  // 47번 - 거울
        register(new Ability48_Doctor(plugin));  // 48번 - 박사
        register(new Ability49_BrassSet(plugin));  // 49번 - 바상표 세트
        register(new Ability50_Freya(plugin));  // 50번 - 프레야
        register(new Ability51_Jason(plugin));  // 51번 - 제이슨
        register(new Ability52_Monk(plugin));  // 52번 - 수도사
        register(new Ability53_Survivor(plugin));  // 53번 - 생존가
        register(new Ability54_Gambler(plugin));  // 54번 - 나사빠진 도박꾼
        register(new Ability55_Judge(plugin));  // 55번 - 심판
        register(new Ability56_Hillbilly(plugin));  // 56번 - 힐빌리
        register(new Ability57_Builder(plugin));  // 57번 - 빌더
        register(new Ability58_Seolha(plugin));  // 58번 - 설하
        register(new Ability59_Blacksmith(plugin));  // 59번 - 전설의 대장장이
        register(new Ability60_Wither(plugin));  // 60번 - 위더
        register(new Ability61_Bomber(plugin));  // 61번 - 폭탄광
        register(new Ability62_Fungus(plugin));  // 62번 - 균류
        register(new Ability63_Bike(plugin));  // 63번 - 바이크
        register(new Ability64_JudgmentNail(plugin));  // 64번 - 단죄의 못
        register(new Ability65_Jester(plugin));  // 65번 - 광대
        register(new Ability66_RockPillar(plugin));  // 66번 - 불씨 기둥
        register(new Ability67_EmeraldChain(plugin));  // 67번 - 에메랄드 사슬
        register(new Ability68_MirrorFlower(plugin));  // 68번 - 거울꽃
        register(new Ability69_HeavyGunner(plugin));  // 69번 - 중화기병
        register(new Ability70_Rocketeer(plugin));  // 70번 - 로켓병
        register(new Ability71_Lunari(plugin));  // 71번 - 루나리
        register(new Ability72_Auric(plugin));  // 72번 - 아우릭
        register(new Ability73_Detective(plugin));  // 73번 - 탐정
        register(new Ability74_Cook(plugin));  // 74번 - 요리사
        register(new Ability75_Anran(plugin));  // 75번 - 안란
        register(new Ability76_Chaturanga(plugin));  // 76번 - 차투랑가
        register(new Ability77_Fish(plugin));  // 77번 - 물고기
        register(new Ability78_Shooter(plugin));  // 78번 - 사격수
        register(new Ability79_Gunner(plugin));   // 79번 - 보급관
        register(new Ability80_Cowboy(plugin));   // 80번 - 김바상 클래식 (전 납치범 카우보이)
        register(new Ability81_SlotMachine(plugin));   // 81번 - 베타딘 클래식
        register(new Ability82_Duck(plugin));   // 82번 - 까까 클래식
        register(new Ability83_Shield(plugin));   // 83번 - 방패 수호자
        register(new Ability84_Terrifier(plugin));   // 84번 - 테리파이어
        register(new Ability85_GrapeBongbong(plugin));   // 85번 - 포도봉봉
        register(new Ability86_Barbarian(plugin));   // 86번 - 야만인
        register(new Ability87_Tamer(plugin));   // 87번 - 조련사
        register(new Ability88_PalmWine(plugin));   // 88번 - Palm wine
        register(new Ability89_LightWings(plugin));   // 89번 - 빛의 날개
        register(new Ability90_LightBulb(plugin));    // 90번 - 전구
        register(new Ability91_Newton(plugin));       // 91번 - 아이작 뉴턴
        register(new Ability92_Pepero(plugin));       // 92번 - 빼빼로
        register(new Ability93_Mundo(plugin));        // 93번 - 문도
        register(new Ability94_Crusader(plugin));     // 94번 - 성전사
        register(new Ability95_Clone(plugin));        // 95번 - 복제
        register(new Ability96_Bald(plugin));         // 96번 - 대머리
        register(new Ability97_Walker(plugin));       // 97번 - 워커
        register(new Ability98_Bamboo(plugin));       // 98번 - 대나무
        register(new Ability99_Bakery(plugin));       // 99번 - 열심히 먹엉 ㅎㅎ
        register(new Ability100_FormerSailor(plugin)); // 100번 - 전직 범선가
        register(new Ability101_SkySwing(plugin));    // 101번 - 하늘을 나는 그네
        register(new Ability102_Clockmaker(plugin));  // 102번 - 시계공 (AI 추천 능력)
        register(new Ability103_HiddenBlock(plugin)); // 103번 - 히든 블록
        register(new Ability104_MomoClassic(plugin)); // 104번 - 모모클래식
        register(new Ability105_GlassBreaker(plugin)); // 105번 - 유리브레이커
        register(new Ability106_Mastermind(plugin)); // 106번 - 마스터마인드
        register(new Ability107_Suspicious(plugin)); // 107번 - 의심돼
        register(new Ability108_Rival(plugin)); // 108번 - 유리구두를 신지 못했지만 입술을 가져간 경쟁자
        register(new Ability109_No49(plugin)); // 109번 - 49호
        register(new Ability110_Swarm(plugin)); // 110번 - 곤충 무리
    }

    private void register(Ability ability) {
        Ability old = abilities.put(ability.id(), ability);
        if (old != null) {
            plugin.getLogger().warning("능력 번호 " + ability.id() + " 이 중복 등록되었습니다: " + old.name() + " → " + ability.name());
        }
    }

    /** 플레이어가 가진 능력 (없거나 등록되지 않은 번호면 null) */
    public Ability getAbility(Player player) {
        Integer o = overrides.get(player.getUniqueId());
        return abilities.get(o != null ? o : plugin.getAbilityStorage().getAbility(player.getUniqueId()));
    }

    // ===== 능력 대신 쓰기 (95 복제 : 다른 플레이어로 변신한 동안 그 사람 능력을 씀, 2026-12-04) =====
    private final Map<UUID, Integer> overrides = new HashMap<>();

    /** 변신과 상관없이 진짜로 받은 능력 */
    public Ability getOwnAbility(Player player) {
        return abilities.get(plugin.getAbilityStorage().getAbility(player.getUniqueId()));
    }

    /** 등록된 능력 번호 전부 (뽑기용) */
    public java.util.List<Integer> ids() {
        return new java.util.ArrayList<>(abilities.keySet());
    }

    public Ability getAbilityById(int id) {
        return abilities.get(id);
    }

    /** id = 대신 쓸 능력 번호, null = 원래대로 */
    public void setOverride(Player player, Integer id) {
        if (id == null) overrides.remove(player.getUniqueId());
        else overrides.put(player.getUniqueId(), id);
        refresh(player);
    }

    /** 쿨타임 4칸 그대로 (0.1초 단위) */
    public int[] copyCooldowns(Player player) {
        PlayerCooldowns data = cooldowns.get(player.getUniqueId());
        return data == null ? new int[Cool.values().length] : data.tenths.clone();
    }

    public void putCooldowns(Player player, int[] tenths) {
        PlayerCooldowns data = cooldowns.computeIfAbsent(player.getUniqueId(), id -> new PlayerCooldowns());
        System.arraycopy(tenths, 0, data.tenths, 0, Math.min(tenths.length, data.tenths.length));
        if (data.anyRunning()) active.add(player.getUniqueId());
    }

    public MinecraftCookieAbility getPlugin() {
        return plugin;
    }

    // =========================================================================
    // 입력 조합 도우미
    // =========================================================================

    /** 우클릭 시각 기록 (AbilityListener 가 호출) */
    public void markRightClick(Player player) {
        lastRightClick.put(player.getUniqueId(), System.currentTimeMillis());
    }

    /**
     * 최근 ms 밀리초 안에 우클릭했는지. 우클릭을 꾹 누르고 있으면 0.2초마다 다시 기록되므로
     * "우클릭을 누른 채로 F" 를 판정할 수 있습니다.
     */
    public boolean rightClickedWithin(Player player, long ms) {
        Long last = lastRightClick.get(player.getUniqueId());
        return last != null && System.currentTimeMillis() - last <= ms;
    }

    /** 우클릭을 꾹 누르고 있을 때 자동 반복되는 간격(0.2초)보다 조금 여유 있게 */
    private static final long HOLD_REPEAT_MS = 300;

    /**
     * onRightClick 안에서 사용: 이번 우클릭이 "새로 누른 것"인지 (꾹 누르고 있어서 반복된 것이 아닌지).
     * 💡 AbilityListener 는 능력의 onRightClick 을 먼저 부르고 그 다음에 시각을 기록하므로, 여기서 보는 시각은 "직전" 우클릭입니다.
     */
    public boolean isFreshRightClick(Player player) {
        return !rightClickedWithin(player, HOLD_REPEAT_MS);
    }

    /** 우클릭을 지금도 꾹 누르고 있는지 (onTick 등에서 사용) */
    public boolean isHoldingRightClick(Player player) {
        return rightClickedWithin(player, HOLD_REPEAT_MS + 50);
    }

    /** 쿨타임과 상관없이 액션바 갱신 대상으로 등록 (차징 표시 등). 능력의 actionBar 가 null 을 주면 자동으로 빠짐 */
    public void showActionBar(Player player) {
        cooldowns.computeIfAbsent(player.getUniqueId(), id -> new PlayerCooldowns());
        active.add(player.getUniqueId());
    }

    // =========================================================================
    // 투사체 표식
    // =========================================================================

    /** 능력이 던진 투사체임을 표시 → 맞았을 때 그 능력의 onProjectileHit 가 호출됨 */
    public void tagProjectile(Projectile projectile, Ability ability) {
        projectile.getPersistentDataContainer().set(projectileKey, PersistentDataType.INTEGER, ability.id());
        WaterShot.track(projectile);                         // 물속 감속 · 피해 비율
        if (projectile.getShooter() instanceof Player owner && !NO_PIERCE.contains(ability.id()) && AbilityUtil.piercing(owner) > 0) {
            if (pierces.size() > 64) pierces.keySet().removeIf(pr -> !pr.isValid());
            pierces.put(projectile, new AbilityUtil.Pierce(owner));
        }
    }

    /** 관통 인챈트 (2026-12-19) : 엔티티 투사체마다. 폭발형 (14 · 50 · 69 · 70 · 95) 은 제외 */
    private static final java.util.Set<Integer> NO_PIERCE = java.util.Set.of(14, 50, 69, 70, 95);
    private final Map<Projectile, AbilityUtil.Pierce> pierces = new HashMap<>();

    public AbilityUtil.Pierce pierceOf(Projectile projectile) {
        return pierces.get(projectile);
    }

    public void dropPierce(Projectile projectile) {
        pierces.remove(projectile);
    }

    /** 표시된 투사체면 그 능력, 아니면 null */
    public Ability getProjectileAbility(Projectile projectile) {
        Integer id = projectile.getPersistentDataContainer().get(projectileKey, PersistentDataType.INTEGER);
        return id == null ? null : abilities.get(id);
    }

    // ===== 캐릭터 전환 (2026-12-22, CharacterLink) =====

    /** 캐릭터가 두고 간 능력 상태 : 어느 캐릭터 것인지 · 언제 떠났는지 */
    private record Left(int slot, long at) {
    }

    /** 플레이어 → 능력 번호 → 두고 간 상태 */
    private final Map<UUID, Map<Integer, Left>> left = new HashMap<>();

    /** 지금 캐릭터의 기술을 모두 끝냄. 탄약 · 토큰은 능력이 들고 있음 (나갈 때와 같은 규칙 : 떠나 있는 동안 충전 X) */
    public void leaveCharacter(Player player, int slot) {
        UUID uuid = player.getUniqueId();
        for (Ability ability : abilities.values()) ability.onCharacterLeave(player);
        overrides.remove(uuid);
        lastRightClick.remove(uuid);
        flashes.remove(uuid);
        int own = plugin.getAbilityStorage().getAbility(uuid);
        if (own != 0) left.computeIfAbsent(uuid, k -> new HashMap<>()).put(own, new Left(slot, System.currentTimeMillis()));
        refresh(player);
    }

    /** 새로 쓸 능력에 다른 캐릭터가 남긴 상태가 있으면 비움 */
    public void dropForeign(Player player, int slot, int id) {
        Ability ability = abilities.get(id);
        if (ability == null) return;
        Left l = left.getOrDefault(player.getUniqueId(), Map.of()).get(id);
        if (l == null || l.slot != slot) ability.clear(player.getUniqueId());
    }

    public void enterCharacter(Player player, int slot, int id, int[] tenths) {
        UUID uuid = player.getUniqueId();
        Left l = left.getOrDefault(uuid, new HashMap<>()).remove(id);
        Ability ability = abilities.get(id);
        if (ability != null && l != null && l.slot == slot) ability.onRejoin(player, Math.max(0, System.currentTimeMillis() - l.at));
        PlayerCooldowns data = cooldowns.computeIfAbsent(uuid, k -> new PlayerCooldowns());
        java.util.Arrays.fill(data.tenths, 0);
        putCooldowns(player, tenths);
        data.barShown = true;                                // 앞 캐릭터의 액션바를 다음 틱에 지움
        active.add(uuid);
        refresh(player);
    }

    /** 다시 접속했을 때 호출 (AbilityListener) — 능력들에게 나가 있던 시간을 알려 줌 */
    public void rejoin(Player player) {
        Long at = quitAt.remove(player.getUniqueId());
        if (at == null) return;
        long offline = Math.max(0, System.currentTimeMillis() - at);
        for (Ability ability : abilities.values()) ability.onRejoin(player, offline);
        Map<Integer, Left> kept = left.get(player.getUniqueId());   // 두고 간 캐릭터 것도 위에서 미뤘으므로 떠난 시각도 같이 미룸
        if (kept != null) kept.replaceAll((id, l) -> new Left(l.slot, l.at + offline));
    }

    /** 접속·능력 변경 시 호출 — 패시브 감시 대상인지 다시 확인 */
    public void refresh(Player player) {
        PlayerCooldowns data = cooldowns.get(player.getUniqueId());
        if (data != null && data.anyRunning()) active.add(player.getUniqueId()); // 나갔다 들어온 경우 남은 쿨타임 다시 진행
        Ability ability = getAbility(player);
        if (ability != null && ability.ticksPassively()) {
            passiveHolders.put(player.getUniqueId(), ability);
        } else {
            passiveHolders.remove(player.getUniqueId());
        }
    }

    // =========================================================================
    // 쿨타임 (초 단위로 주고받음)
    // =========================================================================

    /** 남은 쿨타임(초). 0 이면 사용 가능 */
    public double get(Player player, Cool cool) {
        PlayerCooldowns data = cooldowns.get(player.getUniqueId());
        return data == null ? 0 : data.tenths[cool.ordinal()] / 10.0;
    }

    public boolean isReady(Player player, Cool cool) {
        return get(player, cool) <= 0;
    }

    /** 쿨타임을 지정한 초로 설정 (0 이면 초기화) */
    public void set(Player player, Cool cool, double seconds) {
        PlayerCooldowns data = cooldowns.computeIfAbsent(player.getUniqueId(), id -> new PlayerCooldowns());
        data.tenths[cool.ordinal()] = Math.max(0, (int) Math.round(seconds * 10));
        if (data.tenths[cool.ordinal()] > 0) active.add(player.getUniqueId());
    }

    /** 기술가속으로 줄일 수 있는 최대치 (%) */
    private static final double MAX_SKILL_HASTE = 90.0;

    /**
     * "쿨타임"을 설정할 때 사용 — 기술가속(아티팩트 첨탑 세트, 스코어보드 stat_skill_haste)만큼 줄어듭니다.
     * 예: 기술가속 20% → 10초 쿨타임이 8초.
     * 💡 쿨타임이 아닌 "지속시간·재시전 가능 시간" 등은 줄어들면 안 되므로 그런 곳에는 set() 을 쓰세요.
     */
    public void setCooldown(Player player, Cool cool, double seconds) {
        // 2026-12-18 성유물 쿨타임 가속은 -10% 도 있음 → 음수면 쿨타임이 길어짐 (-50% 까지)
        double haste = Math.max(-50, Math.min(MAX_SKILL_HASTE, StatBridge.getSkillHaste(player)));
        set(player, cool, seconds * (1 - haste / 100.0));
    }

    /** 4칸 모두 초기화 + 능력별 상태 초기화 (능력이 바뀔 때 등) */
    public void reset(Player player) {
        for (Ability ability : abilities.values()) ability.clear(player.getUniqueId());
        PlayerCooldowns data = cooldowns.get(player.getUniqueId());
        if (data == null) return;
        for (Cool cool : Cool.values()) data.tenths[cool.ordinal()] = 0;
        if (data.barShown) {
            player.sendActionBar(Component.empty());
            data.barShown = false;
        }
    }

    /** 나간 시각 (다시 들어왔을 때 나가 있던 시간 계산용) */
    private final Map<UUID, Long> quitAt = new HashMap<>();

    /**
     * 퇴장 시 정리.
     * 💡 쿨타임과 능력별 충전 값 (토큰·탄약·연료 등, 각 능력의 onQuit) 은 지우지 않음
     *    → 나갔다 들어와도 나가기 직전 상태 그대로 (나가 있는 동안은 충전 멈춤)
     */
    public void remove(UUID uuid) {
        for (Ability ability : abilities.values()) ability.onQuit(uuid);
        quitAt.put(uuid, System.currentTimeMillis());
        active.remove(uuid);
        passiveHolders.remove(uuid);
        lastRightClick.remove(uuid);
        HotbarWheel.forget(uuid);
        flashes.remove(uuid);
    }

    // =========================================================================
    // 0.1초 타이머
    // =========================================================================

    public void start() {
        for (Player player : Bukkit.getOnlinePlayers()) refresh(player); // /reload 대비
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, TICK_INTERVAL, TICK_INTERVAL);
    }

    public void stop() {
        if (task != null) task.cancel();
    }

    private void tick() {
        tickPassives();
        tickCooldowns();
    }

    /** 패시브 능력 감시 (명상 등) */
    private void tickPassives() {
        Iterator<Map.Entry<UUID, Ability>> it = passiveHolders.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Ability> entry = it.next();
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) {
                it.remove();
                continue;
            }
            entry.getValue().onTick(player, this);
        }
    }

    /** 쿨타임 감소 + 액션바 */
    private void tickCooldowns() {
        Iterator<UUID> it = active.iterator();
        while (it.hasNext()) {
            UUID uuid = it.next();
            Player player = Bukkit.getPlayer(uuid);
            PlayerCooldowns data = cooldowns.get(uuid);
            if (player == null || data == null) {
                it.remove();
                continue;
            }

            // 1) 자동 감소 칸만 0.1초씩 줄이기 (행동속도가 느리면 그만큼 건너뜀)
            double rate = ActionSpeed.of(uuid);
            data.carry = rate >= 1 ? 1 : data.carry + rate;
            boolean step = data.carry >= 1 - 1e-9;
            if (step) data.carry -= 1;
            for (Cool cool : Cool.values()) {
                int i = cool.ordinal();
                if (step && cool.autoTick && data.tenths[i] > 0) data.tenths[i]--;
            }

            // 2) 액션바: 안내 메시지(flash)가 있으면 우선, 아니면 능력이 주는 내용. null 이면 (떠 있던 경우에만) 지우기
            Component bar = null;
            Flash flash = flashes.get(uuid);
            if (flash != null && flash.until > System.currentTimeMillis()) {
                bar = flash.text;
            } else {
                if (flash != null) flashes.remove(uuid);
                Ability ability = getAbility(player);
                bar = ability == null ? null : ability.actionBar(player, this);
            }
            if (bar != null) {
                player.sendActionBar(bar);
                data.barShown = true;
            } else if (data.barShown) {
                player.sendActionBar(Component.empty());
                data.barShown = false;
            }

            // 3) 할 일이 없으면 목록에서 빼서 다음부터 건너뜀
            if (!data.anyRunning() && !data.barShown) it.remove();
        }
    }

    // =========================================================================
    // 액션바 안내 메시지 (예: "바닥 지정 불가")
    // =========================================================================

    private record Flash(Component text, long until) {}

    private final Map<UUID, Flash> flashes = new HashMap<>();

    /** 액션바에 잠깐 안내 문구를 띄움 (능력 액션바보다 우선) */
    public void flash(Player player, Component text, double seconds) {
        flashes.put(player.getUniqueId(), new Flash(text, System.currentTimeMillis() + (long) (seconds * 1000)));
        showActionBar(player);
    }

    /** 떠 있는 안내 문구를 바로 없앰 (능력 액션바를 가리지 않게) */
    public void clearFlash(Player player) {
        flashes.remove(player.getUniqueId());
    }

    /** 쿨타임 중 누름 알림 = 소리만, 본인에게만 (작업 규칙 14, 2026-11-26) */
    public void coolSound(Player player) {
        player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.6f);
    }

    /** 빨간 안내 문구 1.5초 */
    public void flashError(Player player, String message) {
        flash(player, Component.text(message, net.kyori.adventure.text.format.NamedTextColor.RED), 1.5);
        player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.7f);
    }

    /** 플레이어 1명의 쿨타임 4칸 (0.1초 단위 정수) */
    private static final class PlayerCooldowns {
        double carry;                                        // 느려진 쿨타임의 남은 조각 (ActionSpeed)
        final int[] tenths = new int[Cool.values().length];
        boolean barShown;

        boolean anyRunning() {
            for (int t : tenths) if (t > 0) return true;
            return false;
        }
    }
}
