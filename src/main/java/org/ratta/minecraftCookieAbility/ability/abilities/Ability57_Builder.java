package org.ratta.minecraftCookieAbility.ability.abilities;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.Container;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.HotbarStash;
import org.ratta.minecraftCookieAbility.ability.HotbarWheel;
import org.ratta.minecraftCookieAbility.ability.KoreanNames;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 57번 - 빌더
 *
 * [앉기 + F] 선택모드 : 핫바 아이템을 기억해 두고 핫바를 버튼으로 바꿈 (끝나면 원래대로). 선택모드 중에는 떨어진 아이템을 못 주움.
 *   0~4 : 마네킹 1~5 (각자 따로 일함. 누가 죽이면 그 칸은 20분 사용 불가)
 *         작업 안 하는 중 → 좌클릭 = 선택 / 작업 중 → 좌클릭 = 작업 취소
 *   5   : 마네킹 인벤토리 (9칸, 도구·무기만) — 마네킹들이 같이 씀. 플레이어 데이터에 저장되어 서버가 꺼져도 남음
 *   6·7 : 재료 창고 1·2 (각 10페이지, 페이지당 보관 45칸 + 조작 줄). 모든 아이템 보관, 건축 재료는 한 칸에 99개.
 *         맨 아래 줄에서 페이지 이동·창고 전체 정렬. 건축 재료는 가방 → 창고 1 → 창고 2 순으로 소모.
 *   8   : 현재 선택 취소 (선택모드 끝)
 *   마네킹 선택 후 : 0 = 공격모드, 1 = 파괴모드, 2 = 건축모드, 8 = 취소
 *
 * 공격모드 : 좌클릭으로 엔티티 지정 (대상 이름 표시) → 좌클릭 한 번 더 = 출발. F = 지정 취소, 지정이 없을 때 F = 모드 완전 취소.
 *   사슬갑옷 마네킹이 걸어가서(순간이동 X) 때림 (피해 = 내 공격력, 5번 인벤토리의 검·창 + 내구도 소비).
 *   적대 몹은 맞으면 마네킹을 노려 반격. 대상이 죽거나 1분이 지나면 끝.
 *
 * 지점선택 (파괴·건축 공통) : 핫바는 원래대로. 내 자리에 나와 똑같은 마네킹, 나는 완전 투명 (다른 플레이어에게 안 보임, 몹도 못 노림),
 *   다른 플레이어도 나에게 안 보임. 항상 나는 상태, 기준점(내 자리)에서 50m + 마법 1당 4m 밖으로 못 나감. 때리기·설치·부수기 불가. 최대 60초.
 *   그동안 마네킹이 받은 피해의 25% 를 기록 → 끝나서 원래 자리로 돌아올 때 받음.
 *
 * 파괴모드 : 좌클릭 = 1번 지점, 우클릭 = 2번 지점 (레이캐스트로 맞춘 블록), F = 지점 삭제.
 *   두 지점이 정해지면 영역을 흰 유리(한 칸씩, 나에게만, 충돌 X)로 표시 + 액션바에 "진짜로 파괴를 시작할까요?" → Q = 시작, F = 취소.
 *   (내구도가 모자란 블록이 있으면 "도구 내구도가 부족합니다. 이러한 블록을 제외하고 작업할까요?")
 *   지점선택 중 핫바 9칸 = 파괴 방식 (들고 있는 칸으로 Q) :
 *     나무 = 잡티 제거 (충돌 없는 블록만, 도구 X) / 돌 = 광물 제외 / 구리 = 아래서부터 / 철 = 위에서부터 /
 *     금 = 내구도 50% 빨리 닳고 채굴속도 2배 / 다이아 = 목록에서 고른 블록만 (처음엔 미선택) / 네더라이트 = 목록에서 뺀 블록 빼고 (처음엔 전부 선택) /
 *     물 양동이 = 영역 안 불 끄기 / 빈 양동이 = 영역 안 액체 즉시 제거 (마네킹 안 감, 1칸당 그 마네킹 30초 사용 불가)
 *   사슬갑옷 마네킹이 가장 가까운 블록부터 캠 (순간이동 X). 도구는 5번 인벤토리 왼쪽 칸부터 보며
 *   ① 아이템이 나오는 것 중 ② 가장 빨리 캐는 것 (같으면 왼쪽). 어떤 것으로도 안 나오면 미뤘다가 마지막에 다시 보고 그래도 안 되면 건너뜀.
 *   유리·색유리·유리판은 섬세한 손길이 없어도 그대로 회수.
 *   물·용암은 하나씩 제거. 실제 캐는 속도 + 금 가는 모션. 얻은 아이템은 나에게 (가방이 꽉 차면 발밑). 도구 내구도 소모.
 *   최대 영역 = 지금 내구도로 버틸 수 있는 만큼 (넘으면 빨간 유리 + 시작 불가). 상자 같은 보관 블록은 건너뜀. 다 끝나면 1초 뒤 마네킹 사라짐.
 *
 * 건축모드 : 모양 선택 창 (돌 = 꽉 찬 사각형, 셜커상자 = 속 빈 사각형, 비계 = 테두리만, 화염구 = 꽉 찬 구, 눈덩이 = 속 빈 구,
 *   레드스톤·발광가루 = 피라미드, 보강된 심층암·심층암 타일 담장 = 원기둥).
 *   삼각형·오각 기둥·육각 기둥은 꽉 찬 모양과 속 빈 모양을 고를 수 있음. 시작 확인에서 우클릭으로 각각 90°·36°·30° 회전.
 *   → 지점선택. 좌클릭 = 첫 지점. 첫 지점을 꼭짓점으로 내 쪽 사분면을 감싸는 판 3개 (바닥 + 벽 2) 중 바라보는 판으로 둘째 지점.
 *   (원기둥·구·피라미드도 이 판이 밑면) 판은 첫 지점에서 내가 있는 쪽 사분면으로만 늘어남.
 *   우클릭 = 둘째 지점, 그대로 꾹 누른 채 마우스를 움직이면 남은 한 축 (판에서 내 쪽 방향) 길이 조절, 떼면 확정.
 *   미리보기 = 실제로 작업할 칸을 유리로 표시. 재료 = 손에 든 아이템, 가방 → 재료 창고 1 → 2 순으로 소모.
 *   삽은 흙을 잔디 블록·경작지·흙길로 바꿈 (한 칸당 실제 삽 내구도 1). 눈덩이는 받침 위에 눈 한 겹 (한 칸당 1개).
 *   꽃·묘목·씨앗 등은 받침이 맞는 곳에만 심고, 키 큰 식물은 위아래 두 칸에 한 개를 사용.
 *   원기둥은 마우스 휠로 각진 정도를 고르고 Q로 확정. 속 빈 모양은 채팅에 벽 두께를 입력한 뒤 Q로 시작.
 *   마네킹이 아래에서부터 한 칸씩 쌓음 (초당 5칸). 이미 블록이 있는 칸은 건너뜀.
 *   받침이 필요한 블록(꽃·씨앗 등)은 놓을 수 있는 칸에만, 뼛가루는 다 자라지 않은 농작물에만, 물·용암 X.
 *   모양 선택 창 아래 줄 : 흙 길 = 블록 윗면에만, 뾰족한 점적석 = 천장에만 (둘 같이 가능) / 잔디 블록 = 교체 (위 둘과 같이 못 씀)
 *     교체 : 구역을 정하면 구역 안 블록 목록 (많은 순) → 고른 블록만 손에 든 블록으로 바꾸고 원래 블록은 돌려줌. 모드는 선택모드가 끝나면 꺼짐.
 *   피스톤 = 방향지정모드 (다른 모드와 같이 가능) : 확인 단계에서 우클릭 = 놓는 방향 바꾸기, 나에게 가장 가까운 칸에 예시 블록 1개.
 *     회전할 수 있는 모양은 앉기 + 우클릭으로 블록 방향 변경.
 *     계단·다락문 = 아래 기준 동서남북 → 위 기준 동서남북, 반블록 = 아래·위, 통나무 = 축, 그 밖 = 동서남북(+위·아래)
 *   아래 줄 : 줄무늬 = 한 줄 간격, 부수고 놓기 = 파괴모드 도구로 먼저 채굴, 재료 부족 무시 = 보충까지 최대 10분 대기,
 *     그래비티 = 작업 중 블록 물리 끔, 바닥 = 속 빈 사각형·피라미드·삼각형·다각 기둥의 바닥 면 (기본 켜짐).
 */
public class Ability57_Builder implements Ability, Listener {

    // ===== 수치 설정 =====
    private static final int WORKERS = 5;
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val WORKER_DEATH_LOCK_MS = Patch.ofInt(57, "worker", "worker_death_lock_ms", 20 * 60 * 1000, "WORKER_DEATH_LOCK_MS");
    private static final Patch.Val WORK_REST = Patch.of(57, "worker", "work_rest", 0.5, "근무시간 : 일한 시간의 50% 쉼 / 쓰러지면 25% + 20분 (2026-12-08)");
    private static final Patch.Val DEATH_REST = Patch.of(57, "worker", "death_rest", 0.25, "근무시간 : 일한 시간의 50% 쉼 / 쓰러지면 25% + 20분 (2026-12-08)");
    private static final Patch.Val STAT_SHARE = Patch.of(57, "worker", "stat_share", 0.75, "체력 · 방어력 = 시전 당시 본체 × 75% (2026-12-08)");
    private static final Patch.Val MOVE_SPEED = Patch.of(57, "worker", "move_speed", 0.35, "블록/틱 (초당 7m)");
    private static final Patch.Val TELEPORT_DIST = Patch.of(57, "worker", "teleport_dist", 24, "TELEPORT_DIST");
    private static final Patch.Val WORK_REACH = Patch.of(57, "worker", "work_reach", 4.5, "WORK_REACH");
    private static final Patch.Val LIQUID_LOCK_MS_PER_BLOCK = Patch.ofInt(57, "worker", "liquid_lock_ms_per_block", 30_000, "액체 1칸당 그 마네킹 30초 사용 불가");
    private static final Patch.Val ATTACK_MAX_TICKS = Patch.ofInt(57, "attack", "attack_max_ticks", 20 * 60, "1분");
    private static final Patch.Val REACH_MUL = Patch.of(57, "attack", "reach_mul", 1.1, "사거리 = 본체 × 1.1 (2026-12-10, 전 1.3)");
    private static final Patch.Val TARGET_RANGE = Patch.of(57, "attack", "target_range", 64, "TARGET_RANGE");
    private static final Patch.Val RETARGET_LOCK_MS = Patch.ofInt(57, "attack", "retarget_lock_ms", 10_000, "마네킹이 공격을 끝낸 대상은 10초 동안 다시 못 고름 (2026-12-04 메모)");
    private static final Patch.Val AVENGE_MS = Patch.ofInt(57, "attack", "avenge_ms", 8000, "8초 동안 안 맞으면 반격 끝");
    private static final Patch.Val SEL_MAX_TICKS = Patch.ofInt(57, "select", "sel_max_ticks", 20 * 60, "지점선택 60초");
    private static final Patch.Val SEL_RANGE_BASE = Patch.of(57, "select", "sel_range_base", 50, "본체에서 멀어질 수 있는 거리 50m + 마법 1당 4m");
    private static final Patch.Val SEL_RANGE_PER_MAGIC = Patch.of(57, "select", "sel_range_per_magic", 4, "SEL_RANGE_PER_MAGIC");
    private static final Patch.Val DECOY_SHARE = Patch.of(57, "select", "decoy_share", 0.25, "DECOY_SHARE");
    private static final Patch.Val PICK_RANGE = Patch.of(57, "select", "pick_range", 120, "PICK_RANGE");
    private static final Patch.Val DESTROY_MAX_VOLUME = Patch.ofInt(57, "destroy", "destroy_max_volume", 32768, "DESTROY_MAX_VOLUME");
    private static final Patch.Val BUILD_MAX_VOLUME = Patch.ofInt(57, "build", "build_max_volume", 128 * 128 * 16, "BUILD_MAX_VOLUME");
    private static final Patch.Val BUILD_INTERVAL = Patch.ofInt(57, "build", "build_interval", 4, "4틱마다 한 칸 (초당 5칸)");
    private static final Patch.Val BUILD_SHORTAGE_MS = Patch.ofInt(57, "build", "build_shortage_ms", 10 * 60 * 1000L, "BUILD_SHORTAGE_MS");
    private static final Patch.Val TERRAIN_BASE = Patch.ofInt(57, "build", "terrain_base", 1000, "지형 기록 최대 블록 (+ 마법 1당 1)");
    private static final Patch.Val PATROL_REC_TICKS = Patch.ofInt(57, "patrol", "patrol_rec_ticks", 5 * 20, "순찰 경로 기록 5초");
    private static final Patch.Val PATROL_MAX_TICKS = Patch.ofInt(57, "patrol", "patrol_max_ticks", 20 * 20, "순찰 최대 20초");
    private static final Patch.Val PATROL_SIGHT = Patch.of(57, "patrol", "patrol_sight", 16, "발광을 거는 거리");
    private static final Patch.Val PATROL_GLOW_TICKS = Patch.ofInt(57, "patrol", "patrol_glow_ticks", 3 * 20, "발광 3초");
    private static final Patch.Val CARRY_REC_TICKS = Patch.ofInt(57, "carry", "carry_rec_ticks", 10 * 20, "어부바 경로 기록 최대 10초");
    private static final Patch.Val CARRY_SPEED = Patch.of(57, "carry", "carry_speed", 0.25, "업고 가는 속도 블록/틱 (= 5m/s) — 임의로 정한 값");
    private static final Patch.Val CARRY_WAIT_TICKS = Patch.ofInt(57, "carry", "carry_wait_ticks", 5 * 60 * 20, "아무도 안 업히면 5분 뒤 끝 — 임의로 정한 값");
    private static final Patch.Val CRAFT_TICKS = Patch.ofInt(57, "craft", "craft_ticks", 10, "한 번 만드는 데 0.5초 (그동안 철퇴로 두드림) — 임의로 정한 값");
    private static final Patch.Val MAX_CRAFTS = Patch.ofInt(57, "craft", "max_crafts", 64, "한 레시피 최대 64번 — 임의로 정한 값");
    private static final Patch.Val UI_WORK_TICKS = Patch.ofInt(57, "craft", "ui_work_ticks", 30, "모루 등 한 번 1.5초 — 임의로 정한 값");
    private static final Patch.Val DELIVER_RANGE = Patch.of(57, "craft", "deliver_range", 2.5, "주인과 이만큼 가까우면 건네줌");
    private static final Patch.Val STATION_REACH = Patch.of(57, "craft", "station_reach", 3.5, "작업 블록과 이만큼 가까우면 일함");
    // 애드온 (2026-12-29, 사용자)
    private static final Patch.Val SAFETY_HEALTH = Patch.of(57, "addon", "safety_health", 1.15, "안전교육 : 마네킹 체력 배율");
    private static final Patch.Val PLAN_AREA = Patch.of(57, "addon", "plan_area", 1.2, "설계도 : 고를 수 있는 거리 · 최대 칸 수 배율");
    private static final Patch.Val CONTRACT_SPEED = Patch.of(57, "addon", "contract_speed", 1.1, "노동계약서 : 파괴 속도 배율");
    private static final Patch.Val HANDKERCHIEF = Patch.of(57, "addon", "handkerchief", 0.2, "베테랑의 손수건 : 내구도가 안 닳을 확률");
    private static final Patch.Val RUSH_SPEED = Patch.of(57, "addon", "rush_speed", 1.15, "마감 주문서 : 파괴 · 건축 속도 배율");
    private static final Patch.Val RUSH_REST = Patch.of(57, "addon", "rush_rest", 2.0, "마감 주문서 : 휴식시간 배율 (쓰러졌을 때의 20분은 그대로)");
    private static final Patch.Val COFFEE_TICKS = Patch.ofInt(57, "addon", "coffee_ticks", 600, "커피 : 30초마다 체력 1 회복");
    private static final Patch.Val COFFEE_HIT = Patch.of(57, "addon", "coffee_hit", 1.25, "커피 : 마네킹의 첫 타격 배율 (부를 때마다 한 번)");
    // 애드온 순서 (ADD_ONS 와 같게)
    private static final int SAFETY = 0, PLAN = 1, CONTRACT = 2, KERCHIEF = 3, RUSH = 4, COFFEE = 5;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("안전교육", Material.IRON_HELMET, "마네킹의 체력이 15% 증가한다."),
            AddOn.of("설계도", Material.MAP, "영역을 고를 때 작업할 수 있는 영역이", "20% 증가한다. (거리 · 최대 칸 수)"),
            AddOn.of("노동계약서", Material.PAPER, "마네킹의 파괴 속도가 10% 빨라진다."),
            AddOn.of("베테랑의 손수건", Material.WHITE_WOOL, "마네킹이 도구를 쓸 때", "20% 확률로 내구도가 닳지 않는다."),
            AddOn.of("마감 주문서", Material.CLOCK, "마네킹의 파괴 · 건축 속도가 15% 빨라진다.", "휴식시간이 100% 증가한다."),
            AddOn.of("커피", Material.COCOA_BEANS, "마네킹이 30초마다 체력을 1 회복한다.", "마네킹의 첫 공격은 피해가 25% 증가한다."));
    // ===== 여기까지 =====
    private static final int BUILD_LOOKAHEAD = 3;           // 걸어가는 목표 = 3칸 앞 칸 — 임의로 정한 값 (2026-12-06)
    private static final double BUILD_WALK_KEEP = 2.5;      // 놓을 칸이 이보다 멀면 놓으면서도 계속 걸음 — 임의로 정한 값
    private static final int MAX_EXTENT = 64;
    private static final int[] SIDES = {3, 4, 5, 6, 8, 10, 12, 16, 20, 24, 32, 48, 64};
    private static final int PREVIEW_CAP = 1500;            // 미리보기 유리 최대 개수 (겉면만)
    private static final int WORKER_UNLOADED_GIVEUP_TICKS = 5 * 60 * 20;   // 몸이 5분 넘게 안 불러와지면 작업 끝 — 임의로 정한 값
    private static final int STUCK_TELEPORT_TICKS = 100;    // 파괴·건축 : 5초 동안 1칸도 못 움직이면 목적지로 순간이동
    private static final double LAYER_WEIGHT = 6.0;         // 다음 칸 고를 때 층 하나 차이 = 거리² 6 만큼 (가까운 칸 우선)
    private static final int STUCK_PHASE_TICKS = 60;        // 3초 동안 못 움직이면 블록을 통과해서라도 감
    // 파괴 방식 = 지점선택 중 핫바 칸
    private static final int DM_CLEAN = 0, DM_NO_ORE = 1, DM_BOTTOM = 2, DM_TOP = 3, DM_GOLD = 4,
            DM_PICK = 5, DM_EXCLUDE = 6, DM_FIRE = 7, DM_LIQUID = 8;
    private static final Material[] DM_ICON = {Material.WOODEN_PICKAXE, Material.STONE_PICKAXE, Material.COPPER_PICKAXE,
            Material.IRON_PICKAXE, Material.GOLDEN_PICKAXE, Material.DIAMOND_PICKAXE, Material.NETHERITE_PICKAXE,
            Material.WATER_BUCKET, Material.BUCKET};
    private static final String[] DM_NAME = {"잡티 제거하기 (충돌 없는 블록 제거)", "광물을 제외하고 채굴하기", "표준: 아래서부터 채굴하기",
            "표준: 위에서부터 채굴하기", "내구도를 50% 빨리 소모하지만, 채굴속도 100% 증가", "특정 블록만 부수기 (선택방식)",
            "특정 블록만 부수기 (제외방식)", "영역 내 불 끄기", "영역 내 모든 액체를 제거하기"};
    private static final int DIG_LIST_MAX = 45;                      // 목록 창 위 5줄 (아래 줄은 버튼)
    private static final int DIG_START_SLOT = 52, DIG_CANCEL_SLOT = 53;
    private static final int DEFAULT_SIDES_INDEX = 10;      // 32각형

    private enum Menu { NONE, MAIN, SUB, ATTACK, POINT_DESTROY, SHAPE_PICK, POINT_BUILD, POINT_WORK, POINT_ROUTE }

    private enum Shape {
        BOX_FULL(Material.STONE, "꽉 찬 사각형", false),
        BOX_HOLLOW(Material.SHULKER_BOX, "속이 빈 사각형", true),
        BOX_FRAME(Material.SCAFFOLDING, "테두리만 있는 사각형", true),
        SPHERE_FULL(Material.FIRE_CHARGE, "꽉 찬 구", false),
        SPHERE_HOLLOW(Material.SNOWBALL, "속이 빈 구", true),
        PYRAMID_FULL(Material.REDSTONE, "꽉 찬 삼각형 (피라미드)", false),
        PYRAMID_HOLLOW(Material.GLOWSTONE_DUST, "속이 빈 삼각형 (피라미드)", true),
        CYLINDER_FULL(Material.REINFORCED_DEEPSLATE, "꽉 찬 원기둥", false),
        CYLINDER_HOLLOW(Material.DEEPSLATE_TILE_WALL, "속이 빈 원기둥", true),
        TRIANGLE_FULL(Material.COPPER_INGOT, "꽉 찬 삼각형", false, 3, 90),
        TRIANGLE_HOLLOW(Material.COPPER_TRAPDOOR, "속이 빈 삼각형", true, 3, 90),
        PENTAGON_FULL(Material.AMETHYST_BLOCK, "꽉 찬 오각 기둥", false, 5, 36),
        PENTAGON_HOLLOW(Material.AMETHYST_SHARD, "속이 빈 오각 기둥", true, 5, 36),
        HEXAGON_FULL(Material.HONEYCOMB_BLOCK, "꽉 찬 육각 기둥", false, 6, 30),
        HEXAGON_HOLLOW(Material.HONEYCOMB, "속이 빈 육각 기둥", true, 6, 30);

        final Material icon;
        final String label;
        final boolean needsThickness;
        final int polygonSides, rotationStep;

        Shape(Material icon, String label, boolean needsThickness) {
            this(icon, label, needsThickness, 0, 0);
        }

        Shape(Material icon, String label, boolean needsThickness, int polygonSides, int rotationStep) {
            this.icon = icon;
            this.label = label;
            this.needsThickness = needsThickness;
            this.polygonSides = polygonSides;
            this.rotationStep = rotationStep;
        }

        boolean cylinder() {
            return this == CYLINDER_FULL || this == CYLINDER_HOLLOW;
        }
    }

    private enum Kind { ATTACK, DESTROY, BUILD, WORK, PATROL, CARRY }

    private enum Station { CRAFT, FURNACE, CHEST, ANVIL, SMITHING, ENCHANT, CARTOGRAPHY, STONECUTTER, LOOM, GRINDSTONE }

    /** 작업모드의 일 하나 (블록 하나) */
    private static final class WorkTask {
        final Station station;
        final Block block;
        boolean done;
        // 작업대
        org.bukkit.inventory.Recipe recipe;
        List<List<Material>> ing;
        int crafts;
        Map<Material, Integer> alloc;
        boolean taken;              // 재료를 이미 뺐음
        // 화로류
        final List<ItemStack> smelt = new ArrayList<>(), fuel = new ArrayList<>();
        boolean fetchOnly;
        int noFuel;
        // 상자류
        ItemStack[] layout, before;
        final List<ItemStack> reserved = new ArrayList<>();   // 가방에서 이미 뺀 것 (상자에 넣을 것)
        int removeCount;
        // 모루 등 (원격 창)
        ItemStack result;
        final List<ItemStack> consumed = new ArrayList<>();
        int levels;

        WorkTask(Station station, Block block) {
            this.station = station;
            this.block = block;
        }
    }

    private enum BuildPhase { FIRST, SECOND, HOLD, SIDES, THICKNESS, PICK_TARGET, CONFIRM, RECORD_NAME, INSTALL }

    private enum Placement { PLACED, SKIPPED, SHORTAGE }

    private enum ShovelMode {
        OFF("끔", null), GRASS("잔디로", Material.GRASS_BLOCK),
        FARMLAND("경작지로", Material.FARMLAND), PATH("흙길로", Material.DIRT_PATH);

        final String label;
        final Material result;

        ShovelMode(String label, Material result) {
            this.label = label;
            this.result = result;
        }

        ShovelMode next() {
            return switch (this) {
                case OFF -> GRASS;
                case GRASS -> FARMLAND;
                case FARMLAND -> PATH;
                case PATH -> OFF;
            };
        }
    }

    private enum Stripe {
        OFF("끔"), VERTICAL("세로 줄무늬"), HORIZONTAL("가로 줄무늬");

        final String label;

        Stripe(String label) {
            this.label = label;
        }

        Stripe next() {
            return switch (this) {
                case OFF -> VERTICAL;
                case VERTICAL -> HORIZONTAL;
                case HORIZONTAL -> OFF;
            };
        }
    }

    /** 미리보기·시작 확인·실제 작업에서 함께 쓰는 설치 조건 */
    private record BuildRules(Material item, BlockData data, ShovelMode shovel, boolean onTop, boolean onCeiling,
                              boolean replace, Material replaceTarget, boolean breakAndPlace, boolean gravity) {
        boolean snow() {
            return item == Material.SNOWBALL;
        }

        boolean tallPlant() {
            return data instanceof Bisected && isPlant(data.getMaterial());
        }

        /** 두 칸짜리의 다른 칸 방향 (문·키 큰 식물 = 위, 침대 = 머리 쪽). 한 칸이면 null */
        BlockFace partnerFace() {
            if (data instanceof org.bukkit.block.data.type.Bed bed) return bed.getFacing();
            if (data instanceof Bisected && (data instanceof org.bukkit.block.data.type.Door || isPlant(data.getMaterial()))) return BlockFace.UP;
            return null;
        }

        /** 기준 칸 (아래쪽 · 침대 발쪽) */
        BlockData mainData() {
            BlockData d = data.clone();
            if (d instanceof org.bukkit.block.data.type.Bed bed) bed.setPart(org.bukkit.block.data.type.Bed.Part.FOOT);
            else if (d instanceof Bisected b) b.setHalf(Bisected.Half.BOTTOM);
            return d;
        }

        BlockData partnerData() {
            BlockData d = data.clone();
            if (d instanceof org.bukkit.block.data.type.Bed bed) bed.setPart(org.bukkit.block.data.type.Bed.Part.HEAD);
            else if (d instanceof Bisected b) b.setHalf(Bisected.Half.TOP);
            return d;
        }
    }

    /** inventory 가 null 이면 선택모드로 잠시 보관한 원래 핫바 */
    private record ShovelSlot(Inventory inventory, int slot) {
        ItemStack item(State s) {
            return inventory == null ? s.saved[slot] : inventory.getItem(slot);
        }
    }

    /** 파괴 계획 한 칸 */
    private record DigStep(int x, int y, int z, int tool, boolean liquid) {}

    private static final class Worker {
        Kind kind;
        Mannequin body;
        BukkitRunnable task;
        LivingEntity target;
        int ticks;
        int cooldown;
        // 파괴
        List<DigStep> dig;
        List<DigStep> deferred;
        DigStep cur;
        int curTool;
        int stuck;
        double snapHealth = -1, snapArmor = -1;
        LivingEntity avenger;       // 나를 때린 대상 (반격)
        long avengeUntil;           // 마지막으로 맞은 뒤 8초까지
        boolean avengeRanged;       // 멀리서 맞음 → 순간이동해서 때림
        boolean died;               // 쓰러짐 (근무시간 쉬는 시간 = 25% + 20분)   // 시전 당시 본체 체력 · 방어력 × 75% (처음 맞출 때 정함)
        double speedMul = 1.0;      // 주인 이동속도 / 기본 이동속도 (본체 스펙 따라감)
        Vector moveAnchor;          // 이동 확인 기준점 (여기서 1칸 못 벗어나면 카운트)
        int noMoveTicks;            // 기준점에서 1칸 못 벗어난 채 이동하려고 한 틱 수
        int digMode;
        boolean goldExtra;          // 금 곡괭이 : 두 블록에 한 번 내구도 1 더 (= 50% 빨리 닳음)
        // 건축
        List<int[]> build;
        BuildRules rules;
        boolean ignoreShortage;
        long shortageSince;
        int shovelStartSlot;
        BlockData miningData;
        ItemStack miningTool;
        int index;
        int progress;
        int needed;
        double spare;               // 빨라진 작업 시간의 소수 부분 (다음 블록으로 넘김)
        int placeNeed;              // 이번 칸을 놓는 데 걸리는 틱 (0 = 아직 안 정함)
        boolean rush, coffeeUsed;   // 마감 주문서로 시작함 · 커피 첫 공격을 씀
        boolean finishing;
        // 2026-12-08 : 주인이 멀리 가도 계속 일하게 지금 있는 청크를 붙잡아 둠
        World ticketWorld;
        int ticketX, ticketZ;
        int unloadedTicks;          // 몸이 잠시 안 불러와진 틱 수
        // 지형 설치 : 칸마다 다른 블록 (pack 좌표 → 설치 조건)
        Map<Long, BuildRules> terrain;
        // 작업모드
        List<WorkTask> tasks;
        int taskIndex;
        int stage;                  // 0 가는 중 · 1 작업 중 · 2 돌아오는 중
        int workTicks;
        int focus;                  // 화로를 돌아본 틱 수
        int refundLevels;
        int[] spot;                 // 작업 블록 앞 설 칸
        int[] evade;                // 불 · 용암을 피해 가는 칸
        LivingEntity threat;        // 위협하는 몹
        final List<ItemStack> carry = new ArrayList<>();          // 마네킹이 들고 있는 것 (취소하면 돌려줌)
        final Map<ItemStack, Location> carryFrom = new java.util.IdentityHashMap<>();   // 그 아이템이 원래 있던 곳 (넣을 곳이 없으면 거기에 둠)
        List<int[]> path;
        int pathIndex;
        int[] pathGoal;
        int noPathTicks;            // 경로를 못 찾은 뒤 다시 찾기까지 (그동안 직선 이동)
        final List<int[]> openedDoors = new ArrayList<>();
        // 순찰 · 어부바
        List<Vector> route;
        Vector routePos;
        int routeIndex;
        org.bukkit.entity.ItemDisplay seat;
        int idleTicks;
    }

    /** 지점선택 상태 */
    private static final class Sel {
        int worker;
        boolean build;
        double area = 1;            // 설계도 : 영역 배율
        Mannequin decoy;
        Location anchor;
        int ticks;
        double recorded;
        boolean prevAllowFlight, prevFlying;
        PotionEffect prevInvis;
        final List<BlockDisplay> cells = new ArrayList<>();
        String previewKey;
        BlockDisplay cursor;        // 파괴 : 지금 바라보는 블록 표시
        // 파괴
        int[] a, b;
        List<DigStep> plan;
        String planError;
        int excluded;               // 내구도가 모자라 빼는 블록 수
        boolean confirm;
        int digMode = -1;           // 확인한 파괴 방식 (핫바 칸 번호)
        java.util.Set<Material> digSelect = new java.util.HashSet<>();
        int liquidCount;
        // 건축
        Shape shape;
        BuildPhase phase = BuildPhase.FIRST;
        int[] c;                    // 둘째 지점 (판 끝)
        int fixedAxis = 1;          // 판에서 고정된 축 = 홀드로 늘리는 축 (0=x 1=y 2=z)
        int normalSign = 1;         // 첫 지점을 누른 면 방향 (홀드는 이쪽으로만)
        boolean onTop, onCeiling, replaceMode;   // 흙 길(블록 윗면만) · 점적석(천장만) · 잔디(교체) 모드
        Material replaceTarget;
        org.bukkit.block.data.BlockData placeData;
        boolean dirMode;            // 피스톤 방향지정모드 : 확인 단계에서 우클릭 = 놓는 방향 바꾸기
        List<org.bukkit.block.data.BlockData> dirVariants;   // 놓을 수 있는 방향들 (순서대로 돎)
        int dirIndex;
        BlockDisplay dirDisplay;    // 가장 가까운 칸에 예시 블록 (나에게만)
        String buildError;
        ShovelMode shovel;
        Stripe stripe;
        boolean breakAndPlace, ignoreShortage, gravity, floor;
        int rotation;
        int shovelStartSlot;
        int extent;                 // 홀드로 늘린 칸 수 (+/-)
        float pitch0, yaw0;
        Vector right0;
        int holdMisses;
        int sidesIndex = DEFAULT_SIDES_INDEX;
        int thickness = 1;
        Material material;
        int needed;
        String cellsKey;
        // 작업모드
        boolean work;
        final List<WorkTask> tasks = new ArrayList<>();
        Station uiStation;          // 원격으로 연 창 (모루 등)
        Block uiBlock;
        boolean fillers;            // 핫바 빈 칸에 Q 버튼을 채움 (작업 · 순찰 · 어부바)
        ItemStack fillerItem;       // 그 투명 버튼
        int phaseCooldown;
        // 순찰 (5) · 어부바 (6)
        int route;
        final List<Vector> routePath = new ArrayList<>();
        boolean recording, routeDone;
        int recTicks;
        // 지형 기록 / 설치
        boolean record;
        int recordSlot = -1;
        String installName;
        String recordKey;
        int recordCount;            // 기록할 블록 수 (한도 + 1 에서 셈을 멈춤)
        List<int[]> install;        // 지형 설치 : 저장된 상대 좌표 (null = 설치 모드 아님)
        List<BlockData> instBase;   // 저장된 블록 (회전 전)
        int instX, instZ;           // 저장된 가로 크기
        int instRot;                // 0~3 (시계 방향 90°)
        List<int[]> instCells = new ArrayList<>();      // 지금 기준점·사분면·회전으로 놓일 칸
        List<BlockData> instData = new ArrayList<>();

        BuildRules rules() {
            boolean standard = shovel == ShovelMode.OFF && material != Material.SNOWBALL;
            return new BuildRules(material, placeData, shovel, onTop && standard, onCeiling && standard,
                    replaceMode && standard, replaceTarget, breakAndPlace && standard, gravity);
        }
    }

    private static final class State {
        Menu menu = Menu.NONE;
        int picked = -1;
        ItemStack[] saved;
        int savedHeld;
        boolean buttonsOn;
        Inventory tools;
        LivingEntity designated;
        final Map<UUID, Long> attackLock = new HashMap<>();   // 대상 → 다시 고를 수 있는 시각
        boolean optTop, optCeiling, optReplace;    // 모양 선택 창의 모드 (선택모드가 끝나면 꺼짐)
        boolean optDirection;                      // 피스톤 = 방향지정모드
        ShovelMode optShovel = ShovelMode.OFF;
        Stripe optStripe = Stripe.OFF;
        boolean optBreak, optIgnoreShortage, optGravity, optFloor = true;
        boolean optRecord;                         // 지형 기록 : 켜고 모양을 고르면 그 모양으로 구역 지정
        final Worker[] workers = new Worker[WORKERS];
        final long[] lockUntil = new long[WORKERS];
        Sel sel;
        boolean restoreOnRespawn;
    }

    /** 마네킹 인벤토리 / 모양 선택 창 구분용 */
    private static final class Holder implements InventoryHolder {
        final UUID owner;
        final boolean shapes;
        final int store;            // -1 = 마네킹 인벤토리, -2 = 교체할 블록 목록, -3 = 부술 블록 목록
        Inventory inv;
        final List<Material> targets = new ArrayList<>();
        final List<Integer> counts = new ArrayList<>();
        BuilderTerrainStorage.Header[] headers;     // -4 = 지형 기록 칸, -5 = 지형 설치 칸
        // 작업모드 창 (-6 화로 넣기 · -7 레시피 목록 · -8 제작 개수 · -9 상자 정리)
        Block block;
        List<org.bukkit.inventory.Recipe> recipes;
        Map<Material, Integer> pool;
        int page;
        org.bukkit.inventory.Recipe recipe;
        List<List<Material>> ing;
        int crafts = 1, maxCrafts;
        ItemStack[] bagBefore, chestBefore;

        Holder(UUID owner, boolean shapes, int store) {
            this.owner = owner;
            this.shapes = shapes;
            this.store = store;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private boolean workerAction = false;                   // 마네킹이 주인 이름으로 보내는 설치·부수기 이벤트 중
    private final NamespacedKey buttonKey, workerKey;
    private HotbarStash hotbar;                             // 핫바 보관 (공용)
    private final NamespacedKey[] toolKeys = new NamespacedKey[9];
    private final BuilderStorage storage;
    private final BuilderTerrainStorage terrains;

    public Ability57_Builder(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.buttonKey = new NamespacedKey(plugin, "builder_button");
        this.hotbar = new HotbarStash(plugin, "builder_saved_", "builder_saved_held", this::isButton);
        this.workerKey = new NamespacedKey(plugin, "builder_worker");
        for (int i = 0; i < 9; i++) {
            toolKeys[i] = new NamespacedKey(plugin, "builder_tool_" + i);
        }
        this.storage = new BuilderStorage(plugin, this::isButton);
        this.terrains = new BuilderTerrainStorage(plugin.getDataFolder().toPath());
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickAll();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 57;
    }

    @Override
    public String name() {
        return "빌더";
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private boolean on(Player p, int addOn) {
        return p != null && owns(p) && AddOns.on(p, 57, addOn);
    }

    @Override
    public boolean inUse(Player player) {
        State s = states.get(player.getUniqueId());
        if (s == null) return false;
        for (Worker w : s.workers) if (w != null) return true;
        return s.menu != Menu.NONE;
    }

    private static int destroyMax(Sel sel) {
        return (int) (DESTROY_MAX_VOLUME.i() * sel.area);
    }

    private static int buildMax(Sel sel) {
        return (int) (BUILD_MAX_VOLUME.i() * sel.area);
    }

    /** 노동계약서 (파괴만) · 마감 주문서 : 걸리는 틱. 반올림으로 사라지지 않게 소수는 다음 블록으로 넘김 */
    private int workTicks(Player owner, Worker w, int ticks, boolean breaking) {
        double speed = (breaking && on(owner, CONTRACT) ? CONTRACT_SPEED.d() : 1) * (on(owner, RUSH) ? RUSH_SPEED.d() : 1);
        if (speed == 1 || ticks <= 1) return ticks;
        double want = ticks / speed + w.spare;
        int n = Math.max(1, (int) Math.floor(want + 1e-9));
        w.spare = Math.max(0, want - n);
        return n;
    }

    /** 커피 : 부른 마네킹의 첫 타격만 */
    private double firstHit(Player owner, Worker w) {
        if (w.coffeeUsed || !on(owner, COFFEE)) return 1;
        w.coffeeUsed = true;
        return COFFEE_HIT.d();
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager manager) {
        State s = state(p);
        switch (s.menu) {
            case NONE -> {
                if (!AbilityUtil.isUtilCombo(p)) return false;
                enterMenu(p, s);
                return true;
            }
            case ATTACK -> {
                if (s.designated != null) {                         // 대상 지정 취소
                    s.designated = null;
                    manager.flash(p, Component.text("대상 지정 취소", NamedTextColor.GRAY), 1.0);
                } else {
                    exitMenu(p, s);                                 // 지정이 없으면 모드 완전 취소
                }
                return true;
            }
            case POINT_DESTROY -> {
                Sel sel = s.sel;
                if (sel.a == null && sel.b == null) {               // 지점이 없을 때 F = 능력 취소
                    exitMenu(p, s);
                    manager.flash(p, Component.text("취소", NamedTextColor.GRAY), 1.0);
                    return true;
                }
                sel.a = null;
                sel.b = null;
                sel.plan = null;
                sel.planError = null;
                sel.confirm = false;
                p.clearTitle();
                updatePreview(p, sel);
                manager.flash(p, Component.text("지점 삭제", NamedTextColor.GRAY), 1.0);
                return true;
            }
            case POINT_ROUTE -> {
                Sel sel = s.sel;
                if (!sel.routePath.isEmpty()) {                     // 기록한 길 지우고 다시
                    resetRoute(sel);
                    manager.flash(p, Component.text("길 삭제", NamedTextColor.GRAY), 1.0);
                } else {
                    exitMenu(p, s);
                    manager.flash(p, Component.text("취소", NamedTextColor.GRAY), 1.0);
                }
                return true;
            }
            case POINT_WORK -> {
                Sel sel = s.sel;
                if (!sel.tasks.isEmpty()) {                         // 고른 일 모두 취소 (넣어 둔 것 · 경험치는 돌려줌)
                    refundTasks(p, sel.tasks);
                    manager.flash(p, Component.text("작업 취소", NamedTextColor.GRAY), 1.0);
                } else {
                    exitMenu(p, s);
                    manager.flash(p, Component.text("취소", NamedTextColor.GRAY), 1.0);
                }
                return true;
            }
            case POINT_BUILD -> {
                Sel sel = s.sel;
                if (sel.install != null) {                          // 지형 설치 : F = 취소
                    endSelection(p, s, true);
                    exitMenu(p, s);
                    manager.flash(p, Component.text("취소", NamedTextColor.GRAY), 1.0);
                    return true;
                }
                if (sel.phase != BuildPhase.FIRST) {
                    sel.recordSlot = -1;
                    p.clearTitle();
                    sel.buildError = null;
                    sel.replaceTarget = null;
                    sel.phase = BuildPhase.FIRST;
                    sel.a = null;
                    sel.c = null;
                    sel.extent = 0;
                    sel.rotation = 0;
                    sel.material = null;
                    sel.placeData = null;
                    updatePreview(p, sel);
                    manager.flash(p, Component.text("지점 삭제", NamedTextColor.GRAY), 1.0);
                } else {
                    endSelection(p, s, true);                      // 지점이 없을 때 F = 취소
                    exitMenu(p, s);
                }
                return true;
            }
            default -> {
                return true;                                        // 메뉴 중 F 는 손 바꾸기 막음
            }
        }
    }

    @Override
    public boolean onLeftClick(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s == null || s.menu == Menu.NONE) return false;
        int slot = p.getInventory().getHeldItemSlot();
        switch (s.menu) {
            case MAIN -> clickMain(p, s, slot);
            case SUB -> clickSub(p, s, slot);
            case ATTACK -> {
                if (s.designated == null) designateTarget(p, s);
                else goAttack(p, s);                                // 좌클릭 한 번 더 = 출발
            }
            case POINT_DESTROY -> {
                int[] hit = pickBlock(p, false);                    // (확인은 Q)
                if (hit != null) {
                    s.sel.a = hit;
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.4f);
                    destroyPointsChanged(p, s);
                }
            }
            case POINT_BUILD -> clickBuild(p, s);
            case POINT_WORK -> clickWork(p, s);
            case POINT_ROUTE -> clickRoute(p, s);
            default -> {
            }
        }
        return true;
    }

    @Override
    public boolean onRightClick(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s == null || s.menu == Menu.NONE) return false;
        if (s.menu == Menu.POINT_DESTROY) {
            if (!manager.isFreshRightClick(p)) return true;
            int[] hit = pickBlock(p, false);
            if (hit != null) {
                s.sel.b = hit;
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.1f);
                destroyPointsChanged(p, s);
            }
        } else if (s.menu == Menu.POINT_BUILD) {
            Sel sel = s.sel;
            if (sel.install != null) {                              // 지형 설치 : 우클릭 = 90° 회전
                if (manager.isFreshRightClick(p)) {
                    sel.instRot = (sel.instRot + 1) & 3;
                    sel.cellsKey = null;
                    p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.4f);
                }
                return true;
            }
            boolean canRotate = sel.shape.rotationStep > 0
                    && (sel.phase == BuildPhase.CONFIRM || sel.phase == BuildPhase.THICKNESS);
            if (canRotate || (sel.phase == BuildPhase.CONFIRM && sel.dirMode)) {
                if (manager.isFreshRightClick(p)) {
                    if (canRotate && !(sel.phase == BuildPhase.CONFIRM && sel.dirMode && AbilityUtil.isCtrl(p))) {
                        sel.rotation = (sel.rotation + sel.shape.rotationStep) % 360;
                        sel.cellsKey = null;
                        sel.previewKey = null;
                        removeDirDisplay(sel);
                        updatePreview(p, sel);
                        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.4f);
                    } else {
                        cycleDirection(p, sel);
                    }
                }
                return true;
            }
            if (sel.phase == BuildPhase.SECOND && manager.isFreshRightClick(p)) {   // 둘째 지점 + 홀드 시작
                sel.c = currentSecond(p, sel);
                sel.phase = BuildPhase.HOLD;
                sel.extent = 0;
                sel.pitch0 = p.getLocation().getPitch();
                sel.yaw0 = p.getLocation().getYaw();
                sel.right0 = AbilityUtil.horizontalRight(p);
                sel.holdMisses = 0;
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.1f);
            }
        }
        return true;
    }

    // =========================================================================
    // 선택모드 (핫바 버튼)
    // =========================================================================

    private void enterMenu(Player p, State s) {
        if (s.buttonsOn) return;
        saveHotbar(p, s);
        for (int i = 0; i < 9; i++) p.getInventory().setItem(i, null);   // (보관했으니 비움 — 버튼 칸 정리가 원래 핫바를 가방으로 옮기지 않게)
        s.menu = Menu.MAIN;
        s.picked = -1;
        setMainButtons(p, s);
        p.getInventory().setHeldItemSlot(8);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 선택모드 완전히 끝 (핫바 원래대로) */
    private void exitMenu(Player p, State s) {
        if (s.sel != null) endSelection(p, s, true);
        restoreHotbar(p, s);
        resetBuildOptions(s);
        s.menu = Menu.NONE;
        s.picked = -1;
        plugin.getAbilityManager().showActionBar(p);
    }

    private static void resetBuildOptions(State s) {
        s.optTop = s.optCeiling = s.optReplace = false;         // 다음에 다시 고르면 모드는 꺼진 상태
        s.optDirection = false;
        s.optShovel = ShovelMode.OFF;
        s.optStripe = Stripe.OFF;
        s.optBreak = s.optIgnoreShortage = s.optGravity = false;
        s.optFloor = true;
        s.optRecord = false;
    }

    private void clickMain(Player p, State s, int slot) {
        long now = System.currentTimeMillis();
        if (slot >= 0 && slot < WORKERS) {
            if (s.lockUntil[slot] > now) {
                plugin.getAbilityManager().flashError(p, (slot + 1) + "번 " + restText(s.lockUntil[slot] - now));
                return;
            }
            if (s.workers[slot] != null) {                          // 작업 취소
                finishWorker(p, s, slot, false);
                setMainButtons(p, s);
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 0.8f);
                return;
            }
            s.picked = slot;
            s.menu = Menu.SUB;
            setSubButtons(p);
            p.getInventory().setHeldItemSlot(7);
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.4f);
        } else if (slot == 5) {
            openTools(p, s);
        } else if (slot == 6 || slot == 7) {
            storage.open(p, slot - 6);
            p.playSound(p.getLocation(), Sound.BLOCK_BARREL_OPEN, 0.6f, 1.1f);
        } else if (slot == 8) {
            exitMenu(p, s);
        }
    }

    private void clickSub(Player p, State s, int slot) {
        switch (slot) {
            case 0 -> {
                s.menu = Menu.ATTACK;
                p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 0.8f, 1.2f);
            }
            case 1 -> startSelection(p, s, false, null);
            case 2 -> openShapes(p, s);
            case 3 -> startWork(p, s);
            case 4 -> startRoute(p, s, 5);
            case 5 -> startRoute(p, s, 6);
            case 8 -> {
                s.menu = Menu.MAIN;
                s.picked = -1;
                setMainButtons(p, s);
                p.getInventory().setHeldItemSlot(8);
            }
            default -> {
            }
        }
    }

    private ItemStack button(Material m, String name, NamedTextColor color, String id) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.customName(Component.text(name, color).decoration(TextDecoration.ITALIC, false));
        meta.getPersistentDataContainer().set(buttonKey, PersistentDataType.STRING, id);
        it.setItemMeta(meta);
        return it;
    }

    private boolean isButton(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(buttonKey, PersistentDataType.STRING);
    }

    /** 작업 · 순찰 · 어부바 선택 중 빈 칸을 메우는 투명 버튼 (Q 를 누를 수 있게) */
    private boolean isFiller(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return false;
        String id = it.getItemMeta().getPersistentDataContainer().get(buttonKey, PersistentDataType.STRING);
        return id != null && id.startsWith("fill");
    }

    private ItemStack filler(String label, NamedTextColor color) {
        ItemStack it = button(Material.PAPER, label + " (Q - 시작 · F - 취소)", color, "fill");
        it.editMeta(meta -> meta.setItemModel(org.bukkit.NamespacedKey.minecraft("air")));   // 손 · 핫바에 안 보임
        return it;
    }

    /** 버튼으로 덮기 전에 핫바에 들어온 진짜 아이템 (마네킹이 가져온 것 · 주운 것) 을 가방으로 */
    private void evictHotbar(Player p) {
        PlayerInventory inv = p.getInventory();
        List<ItemStack> moved = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack cur = inv.getItem(i);
            if (cur == null || cur.getType().isAir() || isButton(cur)) continue;
            moved.add(cur);
            inv.setItem(i, null);
        }
        if (!moved.isEmpty()) deliver(p, moved);
    }

    /** 가방 (핫바 제외) 에 넣고 남은 것을 돌려줌 */
    private static ItemStack addToBag(PlayerInventory inv, ItemStack it) {
        int left = it.getAmount();
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (int i = 9; i < 36 && left > 0; i++) {
                ItemStack cur = inv.getItem(i);
                if (pass == 0) {
                    if (cur == null || !cur.isSimilar(it)) continue;
                    int room = cur.getMaxStackSize() - cur.getAmount();
                    if (room <= 0) continue;
                    int n = Math.min(room, left);
                    cur.setAmount(cur.getAmount() + n);
                    left -= n;
                } else if (cur == null || cur.getType().isAir()) {
                    int n = Math.min(it.getMaxStackSize(), left);
                    inv.setItem(i, it.asQuantity(n));
                    left -= n;
                }
            }
        }
        return left > 0 ? it.asQuantity(left) : null;
    }

    private void setMainButtons(Player p, State s) {
        evictHotbar(p);
        PlayerInventory inv = p.getInventory();
        long now = System.currentTimeMillis();
        for (int i = 0; i < WORKERS; i++) {
            Worker w = s.workers[i];
            ItemStack b;
            if (s.lockUntil[i] > now) b = button(Material.RED_BED, "마네킹 " + (i + 1) + " (쉬는 중)", NamedTextColor.AQUA, "w" + i);
            else if (w != null) b = button(Material.LIME_DYE, "마네킹 " + (i + 1) + " - " + kindName(w.kind) + " 작업중", NamedTextColor.GREEN, "w" + i);
            else b = button(Material.ARMOR_STAND, "마네킹 " + (i + 1), NamedTextColor.WHITE, "w" + i);
            inv.setItem(i, b);
        }
        inv.setItem(5, button(Material.CHEST, "마네킹 인벤토리", NamedTextColor.GOLD, "tools"));
        inv.setItem(6, storageButton(1));
        inv.setItem(7, storageButton(2));
        inv.setItem(8, button(Material.BARRIER, "선택 취소", NamedTextColor.GRAY, "cancel"));
        s.buttonsOn = true;
    }

    private ItemStack storageButton(int number) {
        ItemStack item = button(Material.BARREL, "재료 창고 " + number, NamedTextColor.YELLOW, "store" + number);
        item.editMeta(meta -> meta.lore(List.of(
                Component.text("10페이지 · 총 450칸", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                Component.text("건축 재료는 한 칸에 99개", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false))));
        return item;
    }

    private void setSubButtons(Player p) {
        evictHotbar(p);
        PlayerInventory inv = p.getInventory();
        inv.setItem(0, button(Material.IRON_SWORD, "공격모드", NamedTextColor.RED, "attack"));
        inv.setItem(1, button(Material.IRON_PICKAXE, "파괴모드", NamedTextColor.GOLD, "destroy"));
        inv.setItem(2, button(Material.MACE, "건축모드", NamedTextColor.AQUA, "build"));
        inv.setItem(3, button(Material.CRAFTING_TABLE, "작업모드", NamedTextColor.GREEN, "work"));
        inv.setItem(4, button(Material.SPYGLASS, "순찰모드", NamedTextColor.LIGHT_PURPLE, "patrol"));
        inv.setItem(5, button(Material.SADDLE, "어부바모드", NamedTextColor.YELLOW, "horse"));
        for (int i = 6; i < 8; i++) inv.setItem(i, null);
        inv.setItem(8, button(Material.BARRIER, "취소", NamedTextColor.GRAY, "cancel"));
    }

    // ----- 핫바 저장·복구 (플레이어 데이터에도 저장 → 서버가 꺼져도 다음 접속 때 복구) -----

    private void saveHotbar(Player p, State s) {
        s.saved = hotbar.save(p);                          // 공용 HotbarStash (PDC 에도 저장)
        s.savedHeld = p.getInventory().getHeldItemSlot();
    }

    private void restoreHotbar(Player p, State s) {
        if (!s.buttonsOn && s.saved == null) return;
        hotbar.restore(p, s.saved, s.savedHeld);          // 공용 HotbarStash
        s.saved = null;
        s.buttonsOn = false;
    }

    private void clearSavedPdc(Player p) {
        hotbar.clearPdc(p);
    }

    /** 접속 시 : 버튼이 남아 있으면 (서버가 꺼졌던 경우) 저장해 둔 핫바로 복구 */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (!hotbar.restoreOnJoin(p)) {                  // 공용 HotbarStash
            for (int i = 0; i < 9; i++) if (isButton(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);   // 작업 · 어부바 빈 칸 버튼
            return;
        }
        // 숨겨 둔 상태가 남지 않게
        for (Player o : Bukkit.getOnlinePlayers()) {
            o.showPlayer(plugin, p);
            p.showPlayer(plugin, o);
        }
        // 지점선택 중인 다른 사람은 새로 들어온 사람에게도 안 보이게
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            if (en.getValue().sel == null) continue;
            Player hidden = Bukkit.getPlayer(en.getKey());
            if (hidden != null && hidden != p) {
                p.hidePlayer(plugin, hidden);
                hidden.hidePlayer(plugin, p);
            }
        }
    }

    // ----- 버튼 보호 -----

    private boolean inButtonMenu(Player p) {
        State s = states.get(p.getUniqueId());
        return s != null && s.buttonsOn;
    }

    private boolean inAnyMode(Player p) {
        State s = states.get(p.getUniqueId());
        return s != null && s.menu != Menu.NONE;
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s != null && s.sel != null && (s.menu == Menu.POINT_DESTROY || s.menu == Menu.POINT_BUILD || s.menu == Menu.POINT_WORK || s.menu == Menu.POINT_ROUTE)) {
            event.setCancelled(true);                           // 지점선택 중 Q = 확인 (아이템은 안 버림)
            Inventory top = p.getOpenInventory().getTopInventory();
            if ((top.getHolder() instanceof Holder h && h.store <= -6) || remoteUiType(top.getType())) return;   // 작업 창 안에서는 무시
            Bukkit.getScheduler().runTask(plugin, () -> pressQ(p, s));
            return;
        }
        if (isButton(event.getItemDrop().getItemStack())) event.setCancelled(true);
    }

    /** Q : 파괴 시작 / 각진 정도 확정 / 건축 시작 */
    private void pressQ(Player p, State s) {
        Sel sel = s.sel;
        if (sel == null) return;
        AbilityManager m = plugin.getAbilityManager();
        if (s.menu == Menu.POINT_WORK) {
            tryStartWork(p, s);
            return;
        }
        if (s.menu == Menu.POINT_ROUTE) {
            pressRouteQ(p, s);
            return;
        }
        if (s.menu == Menu.POINT_DESTROY) {
            if (sel.a == null || sel.b == null) {
                m.flashError(p, "좌클릭·우클릭으로 두 지점을 먼저 정해주세요");
                return;
            }
            int mode = p.getInventory().getHeldItemSlot();          // 들고 있는 칸 = 파괴 방식
            if (sel.confirm && sel.digMode == mode) {               // 두 번째 Q = 시작
                if (mode == DM_LIQUID) doLiquidClear(p, s);
                else startDestroy(p, s);
                return;
            }
            if (mode == DM_PICK || mode == DM_EXCLUDE) {
                openDigList(p, s, mode);
                return;
            }
            if (mode == DM_LIQUID) {
                int[] lo = min(sel.a, sel.b), hi = max(sel.a, sel.b);
                sel.liquidCount = countLiquids(p.getWorld(), lo, hi, false);
                if (sel.liquidCount == 0) {
                    m.flashError(p, "영역 안에 액체가 없습니다");
                    return;
                }
                sel.digMode = mode;
                sel.confirm = true;
                return;
            }
            sel.plan = planDig(p, s, sel.a, sel.b, mode, null);
            if (sel.planError != null) {
                m.flashError(p, sel.planError);
                updatePreview(p, sel);
                return;
            }
            sel.digMode = mode;
            sel.confirm = true;
            updatePreview(p, sel);
            return;
        }
        switch (sel.phase) {
            case SIDES -> {
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
                HotbarWheel.restore(p);
                afterShapeConfirmed(p, s);
            }
            case INSTALL -> tryStartInstall(p, s);
            case RECORD_NAME -> m.flashError(p, "채팅에 지형 이름을 입력해주세요");
            case CONFIRM -> {
                if (sel.record) {
                    String problem = recordProblem(p, sel);
                    if (problem != null) m.flashError(p, problem);
                    else openTerrainSlots(p, s, true);
                } else if (needsReplaceTarget(sel)) openTargets(p, s);
                else tryStartBuild(p, s);
            }
            case PICK_TARGET -> openTargets(p, s);
            default -> m.flashError(p, "아직 확인할 단계가 아닙니다");
        }
    }

    /** 파괴 지점선택 중 핫바 : Q 를 누를 수 있게 모든 칸에 같은 표시 아이템 */
    private void setDestroyButtons(Player p, State s) {
        evictHotbar(p);
        NamedTextColor[] colors = {NamedTextColor.YELLOW, NamedTextColor.GRAY, NamedTextColor.GOLD, NamedTextColor.WHITE,
                NamedTextColor.YELLOW, NamedTextColor.AQUA, NamedTextColor.DARK_PURPLE, NamedTextColor.BLUE, NamedTextColor.WHITE};
        for (int i = 0; i < 9; i++) {
            p.getInventory().setItem(i, button(DM_ICON[i], DM_NAME[i] + " (Q - 확정)", colors[i], "dm" + i));
        }
        s.buttonsOn = true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p && inAnyMode(p)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHeldButton(PlayerItemHeldEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        if (s.menu == Menu.POINT_DESTROY && s.sel != null && s.sel.confirm) {     // 방식을 바꾸면 확인 다시
            s.sel.confirm = false;
            s.sel.planError = null;
        }
        if (s.buttonsOn || s.menu == Menu.POINT_DESTROY || s.menu == Menu.POINT_BUILD || s.menu == Menu.POINT_WORK || s.menu == Menu.POINT_ROUTE) plugin.getAbilityManager().showActionBar(p);
        // 원기둥 각진 정도 : 휠
        if (s.menu == Menu.POINT_BUILD && s.sel != null && s.sel.phase == BuildPhase.SIDES) {
            int steps = HotbarWheel.steps(event);
            s.sel.sidesIndex = Math.max(0, Math.min(SIDES.length - 1, s.sel.sidesIndex + steps));
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.6f);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInvClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        Inventory top = event.getView().getTopInventory();
        if (BuilderStorage.isStorage(top)) return;
        // 부술 블록 목록 (다이아·네더라이트)
        if (top.getHolder() instanceof Holder hd && hd.store == -3) {
            event.setCancelled(true);
            if (event.getClickedInventory() != top) return;
            int slot = event.getRawSlot();
            State s = state(p);
            Sel sel = s.sel;
            if (sel == null || sel.build) return;
            if (slot >= 0 && slot < hd.targets.size()) {             // 채굴 선택 ↔ 미선택
                Material t = hd.targets.get(slot);
                if (!sel.digSelect.remove(t)) sel.digSelect.add(t);
                renderDigList(top, hd, sel);
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, sel.digSelect.contains(t) ? 1.6f : 1.0f);
            } else if (slot == DIG_CANCEL_SLOT) {
                Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
            } else if (slot == DIG_START_SLOT) {
                if (sel.digSelect.isEmpty()) {
                    plugin.getAbilityManager().flashError(p, "부술 블록을 하나 이상 선택해주세요");
                    return;
                }
                sel.plan = planDig(p, s, sel.a, sel.b, sel.digMode, sel.digSelect);
                if (sel.planError != null) {
                    plugin.getAbilityManager().flashError(p, sel.planError);
                    return;
                }
                if (sel.excluded > 0) p.sendMessage(Component.text("도구 내구도가 부족한 블록 " + sel.excluded + "개는 제외하고 작업해요.", NamedTextColor.GOLD));
                Bukkit.getScheduler().runTask(plugin, () -> {
                    p.closeInventory();
                    startDestroy(p, s);
                });
            }
            return;
        }
        // 작업모드 창
        if (top.getHolder() instanceof Holder hw && hw.store <= -6) {
            clickWorkInv(event, p, top, hw);
            return;
        }
        // 지형 저장 칸 (기록 = -4 / 설치 = -5)
        if (top.getHolder() instanceof Holder hs && (hs.store == -4 || hs.store == -5)) {
            event.setCancelled(true);
            if (event.getClickedInventory() != top) return;
            int slot = event.getRawSlot();
            if (slot < 0 || slot >= BuilderTerrainStorage.SLOTS || hs.headers == null) return;
            clickTerrainSlot(p, state(p), hs, slot);
            return;
        }
        // 교체할 블록 목록
        if (top.getHolder() instanceof Holder ht && ht.store == -2) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            State s = state(p);
            if (slot >= 0 && slot < ht.targets.size() && s.sel != null && s.sel.phase == BuildPhase.PICK_TARGET) {
                s.sel.replaceTarget = ht.targets.get(slot);
                s.sel.cellsKey = null;
                Bukkit.getScheduler().runTask(plugin, () -> {
                    p.closeInventory();
                    askConfirm(p, s);
                });
            }
            return;
        }
        // 모양 선택 창
        if (top.getHolder() instanceof Holder h && h.shapes) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            if (slot < 0 || slot >= top.getSize()) return;
            if (slot == TERRAIN_RECORD) {
                State s = state(p);
                s.optRecord = !s.optRecord;
                renderOptions(top, s);
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.4f);
                return;
            }
            if (slot == TERRAIN_INSTALL) {
                State s = state(p);
                s.menu = Menu.SUB;                                  // 닫힐 때 SUB 로 돌아가지 않게 먼저 표시
                Bukkit.getScheduler().runTask(plugin, () -> {
                    p.closeInventory();
                    openTerrainSlots(p, s, false);
                });
                return;
            }
            if (slot == OPT_SHOVEL || slot >= OPT_TOP) {
                State s = state(p);
                toggleBuildOption(s, slot);
                renderOptions(top, s);
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.4f);
                return;
            }
            Shape[] shapes = Shape.values();
            if (slot >= 0 && slot < shapes.length) {
                State s = state(p);
                Shape picked = shapes[slot];
                s.menu = Menu.SUB;                                  // 닫힐 때 SUB 로 돌아가지 않게 먼저 표시
                Bukkit.getScheduler().runTask(plugin, () -> {
                    p.closeInventory();
                    if (s.optRecord) startRecord(p, s, picked);
                    else startSelection(p, s, true, picked);
                });
            }
            return;
        }
        // 버튼은 못 움직임
        if (isButton(event.getCurrentItem()) || isButton(event.getCursor())) {
            event.setCancelled(true);
            return;
        }
        if (event.getHotbarButton() >= 0 && isButton(p.getInventory().getItem(event.getHotbarButton()))) {
            event.setCancelled(true);
            return;
        }
        // 마네킹 인벤토리 : 도구·무기만
        if (top.getHolder() instanceof Holder h && !h.shapes && h.store < 0) {
            ItemStack incoming = null;
            if (event.getClickedInventory() == top) {
                InventoryAction a = event.getAction();
                if (a == InventoryAction.HOTBAR_SWAP) {
                    incoming = event.getHotbarButton() >= 0 ? p.getInventory().getItem(event.getHotbarButton()) : p.getInventory().getItemInOffHand();
                } else if (a.name().startsWith("PLACE") || a == InventoryAction.SWAP_WITH_CURSOR) {
                    incoming = event.getCursor();
                }
            } else if (event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
                incoming = event.getCurrentItem();
            }
            if (incoming != null && !incoming.getType().isAir() && !isTool(incoming)) {
                event.setCancelled(true);
                plugin.getAbilityManager().flashError(p, "도구·무기만 넣을 수 있습니다");
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInvDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof Holder h)) return;
        if (h.shapes || h.store <= -2) {
            boolean intoTop = event.getRawSlots().stream().anyMatch(i -> i < top.getSize());
            // 화로 넣기 · 상자 정리 창은 끌어서 나누기 허용 (화로는 구울 것·연료만)
            boolean free = h.store == -9 || (h.store == -6 && (!intoTop || furnaceItemOk(h, event.getOldCursor())));
            if (!free || isButton(event.getOldCursor())) event.setCancelled(true);
            return;
        }
        boolean intoTop = event.getRawSlots().stream().anyMatch(i -> i < top.getSize());
        if (intoTop && !isTool(event.getOldCursor())) event.setCancelled(true);
    }

    @EventHandler
    public void onInvClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player p)) return;
        if (remoteUiType(event.getInventory().getType())) {
            State rs = states.get(p.getUniqueId());
            if (rs != null && rs.sel != null) rs.sel.uiStation = null;
            return;
        }
        if (!(event.getInventory().getHolder() instanceof Holder h)) return;
        State s = states.get(p.getUniqueId());
        if (h.store == -6) {
            closeFurnaceInv(p, s, h, event.getInventory());
            return;
        }
        if (h.store == -9) {
            closeChestInv(p, s, h, event.getInventory());
            return;
        }
        if (h.shapes) {
            // 모양을 고르지 않고 닫으면 마네킹 선택 화면 그대로
            return;
        }
        if (s == null || h.store <= -2) return;
        saveTools(p, s);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        State s = states.get(p.getUniqueId());
        if (s == null || s.menu == Menu.NONE) return;
        if (s.sel != null) endSelection(p, s, false);
        resetBuildOptions(s);
        if (s.buttonsOn) {
            event.getDrops().removeIf(this::isButton);
            if (event.getKeepInventory()) {
                s.restoreOnRespawn = true;                          // 부활하면 핫바 복구
            } else {
                if (s.saved != null) for (ItemStack it : s.saved) if (it != null && !it.getType().isAir()) event.getDrops().add(it);
                for (int i = 0; i < 9; i++) if (isButton(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);
                s.saved = null;
                s.buttonsOn = false;
                clearSavedPdc(p);
            }
        }
        if (!s.restoreOnRespawn) s.menu = Menu.NONE;
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || !s.restoreOnRespawn) return;
        s.restoreOnRespawn = false;
        Bukkit.getScheduler().runTask(plugin, () -> {
            restoreHotbar(p, s);
            s.menu = Menu.NONE;
        });
    }

    // =========================================================================
    // 마네킹 인벤토리 (도구) — 플레이어 데이터에 저장
    // =========================================================================

    private static boolean isTool(ItemStack it) {
        if (it == null) return false;
        String n = it.getType().name();
        return n.endsWith("_PICKAXE") || n.endsWith("_AXE") || n.endsWith("_SHOVEL") || n.endsWith("_HOE")
                || n.endsWith("_SWORD") || n.endsWith("_SPEAR") || it.getType() == Material.SHEARS
                || it.getType() == Material.MACE || it.getType() == Material.TRIDENT;
    }

    private Inventory tools(Player p, State s) {
        if (s.tools != null) return s.tools;
        Holder h = new Holder(p.getUniqueId(), false, -1);
        Inventory inv = Bukkit.createInventory(h, 9, Component.text("마네킹 인벤토리 (도구·무기만)"));
        h.inv = inv;
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        for (int i = 0; i < 9; i++) {
            byte[] bytes = pdc.get(toolKeys[i], PersistentDataType.BYTE_ARRAY);
            if (bytes != null) inv.setItem(i, ItemStack.deserializeBytes(bytes));
        }
        s.tools = inv;
        return inv;
    }

    private void saveTools(Player p, State s) {
        if (s.tools == null) return;
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        for (int i = 0; i < 9; i++) {
            ItemStack it = s.tools.getItem(i);
            if (it != null && !it.getType().isAir()) pdc.set(toolKeys[i], PersistentDataType.BYTE_ARRAY, it.serializeAsBytes());
            else pdc.remove(toolKeys[i]);
        }
    }

    private void openTools(Player p, State s) {
        p.openInventory(tools(p, s));
        p.playSound(p.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.6f, 1.2f);
    }

    private void openShapes(Player p, State s) {
        Holder h = new Holder(p.getUniqueId(), true, -1);
        Inventory inv = Bukkit.createInventory(h, 54, Component.text("건축 모양 선택"));
        h.inv = inv;
        Shape[] shapes = Shape.values();
        for (int i = 0; i < shapes.length; i++) {
            ItemStack it = new ItemStack(shapes[i].icon);
            ItemMeta meta = it.getItemMeta();
            meta.customName(Component.text(shapes[i].label, NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            lore.add(loreLine(shapes[i].needsThickness ? "확정 후 채팅에 벽 두께 입력" : "속까지 꽉 채움", NamedTextColor.GRAY));
            if (shapes[i].rotationStep > 0) {
                lore.add(loreLine("확인 중 우클릭 - " + shapes[i].rotationStep + "° 회전", NamedTextColor.AQUA));
            }
            meta.lore(lore);
            it.setItemMeta(meta);
            inv.setItem(i, it);
        }
        renderOptions(inv, s);
        s.menu = Menu.SHAPE_PICK;
        p.openInventory(inv);
        // 고르지 않고 닫으면 다시 마네킹 선택 화면으로
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (!p.isOnline() || s.menu != Menu.SHAPE_PICK) {
                task.cancel();
                return;
            }
            if (!(p.getOpenInventory().getTopInventory().getHolder() instanceof Holder hh && hh.shapes)) {
                s.menu = Menu.SUB;
                task.cancel();
            }
        }, 2L, 2L);
    }

    private static final int OPT_SHOVEL = 27;  // — 임의로 정한 값 (28 · 29 눈 쌓기 · 식물 심기 설명은 2026-12-08 뺌)
    private static final int TERRAIN_RECORD = 36, TERRAIN_INSTALL = 37;           // — 임의로 정한 값
    private static final int OPT_TOP = 45, OPT_CEIL = 46, OPT_REPLACE = 47, OPT_DIR = 48;
    private static final int OPT_STRIPE = 49, OPT_BREAK = 50, OPT_SHORTAGE = 51, OPT_GRAVITY = 52, OPT_FLOOR = 53;  // — 임의로 정한 값

    private static void toggleBuildOption(State s, int slot) {
        switch (slot) {
            case OPT_TOP, OPT_CEIL -> {
                if (slot == OPT_TOP) s.optTop = !s.optTop;
                else s.optCeiling = !s.optCeiling;
                if (s.optTop || s.optCeiling) {
                    s.optReplace = false;
                    s.optShovel = ShovelMode.OFF;
                }
            }
            case OPT_REPLACE -> {
                s.optReplace = !s.optReplace;
                if (s.optReplace) {
                    s.optTop = s.optCeiling = s.optBreak = false;
                    s.optShovel = ShovelMode.OFF;
                }
            }
            case OPT_BREAK -> {
                s.optBreak = !s.optBreak;
                if (s.optBreak) {
                    s.optReplace = false;
                    s.optShovel = ShovelMode.OFF;
                }
            }
            case OPT_SHOVEL -> {
                s.optShovel = s.optShovel.next();
                if (s.optShovel != ShovelMode.OFF) s.optTop = s.optCeiling = s.optReplace = s.optBreak = false;
            }
            case OPT_DIR -> s.optDirection = !s.optDirection;
            case OPT_STRIPE -> s.optStripe = s.optStripe.next();
            case OPT_SHORTAGE -> s.optIgnoreShortage = !s.optIgnoreShortage;
            case OPT_GRAVITY -> s.optGravity = !s.optGravity;
            case OPT_FLOOR -> s.optFloor = !s.optFloor;
        }
    }

    /** 5번째 줄 = 지형 기록·설치 */
    private void renderOptions(Inventory inv, State s) {
        inv.setItem(TERRAIN_RECORD, option(Material.GLOBE_BANNER_PATTERN, "지형 기록", s.optRecord,
                "켜고 위의 모양을 고르면 그 모양 안의 블록 배치를 저장", "빈 칸 빼고 최대 " + TERRAIN_BASE.i() + "개 + 마법 1당 1개",
                "Q - 저장할 칸 고르기 → 채팅에 이름"));
        inv.setItem(TERRAIN_INSTALL, option(Material.BOOKSHELF, "지형 설치", null,
                "저장한 지형을 마네킹이 그대로 지음", "좌클릭 - 기준 블록 (내가 있는 쪽으로 놓임)",
                "우클릭 - 90° 회전 · Q - 시작 · F - 취소", "부수고 놓기 · 재료 부족 무시 · 그래비티 설정을 따름"));
        inv.setItem(OPT_TOP, option(Material.DIRT_PATH, "블록 윗면에만", s.optTop, "구역 안 블록 윗면에만 설치"));
        inv.setItem(OPT_CEIL, option(Material.POINTED_DRIPSTONE, "천장에만", s.optCeiling, "구역 안 블록 천장에만 설치"));
        inv.setItem(OPT_REPLACE, option(Material.GRASS_BLOCK, "블록 교체", s.optReplace, "구역 안에서 고른 한 종류만 바꾸고 돌려받음"));
        inv.setItem(OPT_DIR, option(Material.PISTON, "방향지정", s.optDirection,
                "확인 중 우클릭 - 놓는 방향 변경", "회전할 수 있는 모양은 앉기 + 우클릭"));
        inv.setItem(OPT_SHOVEL, option(Material.IRON_SHOVEL, "삽 - " + s.optShovel.label, s.optShovel != ShovelMode.OFF,
                "삽을 들고 흙을 바꿈 (한 칸당 내구도 1)", "잔디로 - 흙 → 잔디 블록",
                "경작지로 - 위가 빈 흙·잔디·흙길", "흙길로 - 위가 공기인 흙·잔디 계열", "잔디로 → 경작지로 → 흙길로 → 끔"));
        inv.setItem(OPT_STRIPE, option(Material.WHITE_BANNER, "줄무늬 - " + s.optStripe.label, s.optStripe != Stripe.OFF,
                "세로 → 가로 → 끔 (한 줄 간격)", "세로는 긴 가로축, 가로는 높이 기준", "바닥만 고르면 가로는 반대 가로축 기준"));
        inv.setItem(OPT_BREAK, option(Material.IRON_PICKAXE, "부수고 놓기", s.optBreak,
                "막힌 칸은 마네킹 도구로 캐고 그 자리에 설치", "캔 블록은 주인에게, 캘 수 없는 칸은 건너뜀"));
        inv.setItem(OPT_SHORTAGE, option(Material.CHEST, "재료 부족 무시", s.optIgnoreShortage,
                "있는 만큼 작업, 재료가 없으면 최대 10분 대기", "가방이나 재료 창고에 보충하면 재개"));
        inv.setItem(OPT_GRAVITY, option(Material.SAND, "그래비티", s.optGravity,
                "작업 중 설치 물리를 꺼 모래·모루 등을 띄움"));
        inv.setItem(OPT_FLOOR, option(Material.OAK_SLAB, "바닥", s.optFloor,
                "속 빈 사각형·피라미드·삼각형·다각 기둥의 바닥 면", "끄면 아래쪽 면을 빼고 테두리는 유지"));
    }

    private static Component loreLine(String line, NamedTextColor color) {
        return Component.text(line, color).decoration(TextDecoration.ITALIC, false);
    }

    private static ItemStack option(Material m, String name, Boolean on, String... lines) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        NamedTextColor color = on == null ? NamedTextColor.AQUA : on ? NamedTextColor.GREEN : NamedTextColor.GRAY;
        meta.customName(loreLine(name, color));
        List<Component> lore = new ArrayList<>();
        if (on != null) {
            lore.add(loreLine(on ? "(활성화)" : "(비활성화)", on ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY));
            meta.setEnchantmentGlintOverride(on);
        }
        for (String line : lines) lore.add(loreLine(line, NamedTextColor.GRAY));
        meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }

    /** 교체 모드 : 구역 안에서 찾은 블록 목록 (많은 순, 같으면 찾은 순, 54칸 넘으면 생략) */
    private void openTargets(Player p, State s) {
        Sel sel = s.sel;
        java.util.LinkedHashMap<Material, Integer> found = new java.util.LinkedHashMap<>();
        for (int[] c : shapeCells(sel)) {
            Material t = sel.anchor.getWorld().getBlockAt(c[0], c[1], c[2]).getType();
            if (!t.isAir()) found.merge(t, 1, Integer::sum);
        }
        if (found.isEmpty()) {
            plugin.getAbilityManager().flashError(p, "구역 안에 바꿀 블록이 없습니다");
            p.sendMessage(Component.text("구역 안에 바꿀 블록이 없습니다. F키를 눌러 다시 지정해주세요.", NamedTextColor.RED));
            sel.phase = BuildPhase.CONFIRM;
            sel.buildError = "구역 안에 바꿀 블록이 없습니다";
            return;
        }
        List<Map.Entry<Material, Integer>> list = new ArrayList<>(found.entrySet());
        list.sort((x, y) -> Integer.compare(y.getValue(), x.getValue()));   // 안정 정렬 → 같은 수면 찾은 순서
        Holder h = new Holder(p.getUniqueId(), false, -2);
        Inventory inv = Bukkit.createInventory(h, 54, Component.text("바꿀 블록 선택"));
        h.inv = inv;
        for (int i = 0; i < list.size() && i < 54; i++) {
            Material t = list.get(i).getKey();
            ItemStack it = new ItemStack(t.isItem() ? t : Material.BARRIER);
            ItemMeta meta = it.getItemMeta();
            meta.customName(loreLine(KoreanNames.of(t), NamedTextColor.WHITE));
            meta.lore(List.of(Component.text(list.get(i).getValue() + "개", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false),
                    Component.text("누르면 이 블록을 손에 든 블록으로 바꿉니다", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
            it.setItemMeta(meta);
            inv.setItem(i, it);
            h.targets.add(t);
        }
        sel.phase = BuildPhase.PICK_TARGET;
        p.openInventory(inv);
    }

    /** 도구 내구도 1 소모. 부서지면 칸을 비움. @return 아직 남아 있으면 true */
    private boolean wearTool(Player owner, State s, int slot) {
        if (s.tools == null) return false;
        ItemStack it = s.tools.getItem(slot);
        if (it == null || it.getType().isAir()) return false;
        if (sparesTool(owner)) return true;
        ItemStack worn = wornTool(owner, it);
        s.tools.setItem(slot, worn);
        saveToolsIfOnline(owner, s);
        return worn != null;
    }

    /** 베테랑의 손수건 : 이번에는 내구도가 안 닳음 */
    private boolean sparesTool(Player owner) {
        return on(owner, KERCHIEF) && java.util.concurrent.ThreadLocalRandom.current().nextDouble() < HANDKERCHIEF.d();
    }

    private static ItemStack wornTool(Player owner, ItemStack it) {
        if (!(it.getItemMeta() instanceof Damageable dmg) || it.getType().getMaxDurability() <= 0 || dmg.isUnbreakable()) return it;
        int max = dmg.hasMaxDamage() ? dmg.getMaxDamage() : it.getType().getMaxDurability();
        dmg.setDamage(dmg.getDamage() + 1);
        if (dmg.getDamage() >= max) {
            if (owner != null) owner.playSound(owner.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 1f);
            return null;
        }
        it.setItemMeta(dmg);
        return it;
    }

    private void saveToolsIfOnline(Player owner, State s) {
        if (owner != null && owner.isOnline()) saveTools(owner, s);
    }

    private static int remainingDurability(ItemStack it) {
        if (it == null || it.getType().isAir()) return 0;
        int max = it.getType().getMaxDurability();
        if (max <= 0) return Integer.MAX_VALUE;
        if (it.getItemMeta() instanceof Damageable d) {
            if (d.isUnbreakable()) return Integer.MAX_VALUE;
            if (d.hasMaxDamage()) max = d.getMaxDamage();
            return Math.max(0, max - d.getDamage());
        }
        return max;
    }

    // =========================================================================
    // 공격모드
    // =========================================================================

    private void designateTarget(Player p, State s) {
        Location eye = p.getEyeLocation();
        long now = System.currentTimeMillis();
        s.attackLock.values().removeIf(t -> t <= now);
        // 다른 마네킹이 공격 중인 대상 · 공격이 끝난 지 10초 안 된 대상은 못 고름 (2026-12-04 메모)
        RayTraceResult r = p.getWorld().rayTrace(eye, eye.getDirection(), TARGET_RANGE.d(), FluidCollisionMode.NEVER, true, 0.3,
                e -> AbilityUtil.canHit(p, e) && !isWorker(e) && !attackedByOther(s, e) && !s.attackLock.containsKey(e.getUniqueId()));
        if (r == null || !(r.getHitEntity() instanceof LivingEntity target)) {
            plugin.getAbilityManager().flashError(p, "대상이 없습니다");
            return;
        }
        s.designated = target;
        p.playSound(p.getLocation(), Sound.ENTITY_EVOKER_PREPARE_ATTACK, 0.7f, 1.4f);
    }

    /** 내 다른 마네킹 (지금 고른 칸 제외) 이 이 대상을 공격 중인지 */
    private static boolean attackedByOther(State s, Entity e) {
        for (int i = 0; i < s.workers.length; i++) {
            Worker w = s.workers[i];
            if (i != s.picked && w != null && w.kind == Kind.ATTACK && w.target == e) return true;
        }
        return false;
    }

    /** 지정한 대상에게 출발 */
    private void goAttack(Player p, State s) {
        LivingEntity target = s.designated;
        if (target == null || !target.isValid() || target.isDead()) {
            s.designated = null;
            plugin.getAbilityManager().flashError(p, "대상이 사라졌습니다");
            return;
        }
        int slot = s.picked;
        if (s.workers[slot] != null) finishWorker(p, s, slot, false);
        Worker w = new Worker();
        w.kind = Kind.ATTACK;
        w.target = target;
        w.body = spawnWorker(p, slot, p.getLocation().add(AbilityUtil.horizontalRight(p).multiply(1.2)));
        s.workers[slot] = w;
        startWorkerTask(p, s, slot, w);
        s.designated = null;
        p.sendMessage(Component.text("마네킹 " + (slot + 1) + " → " + displayName(target) + " 공격 시작", NamedTextColor.RED));
        exitMenu(p, s);
    }

    private static String displayName(Entity e) {
        return e instanceof Player pl ? pl.getName() : e.getName();
    }

    /** 공격 : 무기 = 5번 인벤토리의 검·창 (없으면 맨손). @return 칸 번호 또는 -1 */
    private int attackWeapon(Player owner, State s) {
        Inventory inv = tools(owner, s);
        for (int i = 0; i < 9; i++) if (AbilityUtil.isSword(inv.getItem(i))) return i;
        for (int i = 0; i < 9; i++) {
            ItemStack it = inv.getItem(i);
            if (it != null && it.getType().name().endsWith("_SPEAR")) return i;
        }
        return -1;
    }

    // ----- 공격 수치 : 주인 스펙(손에 든 무기 제외) + 마네킹이 든 무기 -----

    private static final org.bukkit.NamespacedKey OWNER_WEAPON_DMG = org.bukkit.NamespacedKey.minecraft("base_attack_damage");
    private static final org.bukkit.NamespacedKey OWNER_WEAPON_SPD = org.bukkit.NamespacedKey.minecraft("base_attack_speed");

    /** 주인 속성값에서 주인이 손에 든 무기 보정만 뺀 값 */
    private static double ownerPure(Player owner, Attribute attr, org.bukkit.NamespacedKey weaponKey, double fallback) {
        org.bukkit.attribute.AttributeInstance ai = owner.getAttribute(attr);
        if (ai == null) return fallback;
        double base = ai.getBaseValue(), add = 0, multBase = 0, multTotal = 1;
        for (org.bukkit.attribute.AttributeModifier mod : ai.getModifiers()) {
            if (mod.getKey().equals(weaponKey)) continue;
            switch (mod.getOperation()) {
                case ADD_NUMBER -> add += mod.getAmount();
                case ADD_SCALAR -> multBase += mod.getAmount();
                case MULTIPLY_SCALAR_1 -> multTotal *= 1 + mod.getAmount();
            }
        }
        return (base + add) * (1 + multBase) * multTotal;
    }

    /** 마네킹 무기가 주손에서 더해 주는 값 (더하기 보정만, 무기 없으면 0) */
    private static double weaponBonus(ItemStack weapon, Attribute attr) {
        if (weapon == null || weapon.getType().isAir()) return 0;
        io.papermc.paper.datacomponent.item.ItemAttributeModifiers mods =
                weapon.getData(io.papermc.paper.datacomponent.DataComponentTypes.ATTRIBUTE_MODIFIERS);
        if (mods == null) return 0;
        double sum = 0;
        for (var e : mods.modifiers()) {
            if (!e.attribute().equals(attr)) continue;
            org.bukkit.attribute.AttributeModifier mod = e.modifier();
            if (mod.getOperation() != org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER) continue;
            if (!mod.getSlotGroup().test(EquipmentSlot.HAND)) continue;
            sum += mod.getAmount();
        }
        return sum;
    }

    /**
     * 피해 = 내 순수 공격력 (맨손 + 아티팩트 등) + 마네킹 무기 공격력 + 무기 인챈트
     * (날카로움 0.5 × 레벨 + 0.5 / 강타 · 살충 · 찌르기는 맞는 대상에게 2.5 × 레벨 — 바닐라와 같음)
     */
    private static double workerDamage(Player owner, ItemStack weapon, Entity target) {
        double dmg = ownerPure(owner, Attribute.ATTACK_DAMAGE, OWNER_WEAPON_DMG, 1.0) + weaponBonus(weapon, Attribute.ATTACK_DAMAGE);
        if (weapon != null && !weapon.getType().isAir()) {
            int sharp = weapon.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.SHARPNESS);
            if (sharp > 0) dmg += 0.5 * sharp + 0.5;
            org.bukkit.entity.EntityType type = target.getType();
            int smite = weapon.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.SMITE);
            if (smite > 0 && Tag.ENTITY_TYPES_SENSITIVE_TO_SMITE.isTagged(type)) dmg += 2.5 * smite;
            int bane = weapon.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.BANE_OF_ARTHROPODS);
            if (bane > 0 && Tag.ENTITY_TYPES_SENSITIVE_TO_BANE_OF_ARTHROPODS.isTagged(type)) dmg += 2.5 * bane;
            int impaling = weapon.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.IMPALING);
            if (impaling > 0 && Tag.ENTITY_TYPES_SENSITIVE_TO_IMPALING.isTagged(type)) dmg += 2.5 * impaling;
        }
        return Math.max(0.5, dmg);
    }

    /** 때린 뒤 무기 인챈트 효과 : 발화 (4초 × 레벨) · 밀치기 · 살충 (구속 IV 1 ~ 1.5초 × 레벨) */
    private static void hitEnchants(Mannequin m, LivingEntity target, ItemStack weapon) {
        if (weapon == null || weapon.getType().isAir() || target.isDead()) return;
        int fire = weapon.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.FIRE_ASPECT);
        if (fire > 0) target.setFireTicks(Math.max(target.getFireTicks(), 80 * fire));
        int kb = weapon.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.KNOCKBACK);
        if (kb > 0) {
            Vector push = target.getLocation().toVector().subtract(m.getLocation().toVector()).setY(0);
            if (push.lengthSquared() > 1e-6) {
                var kr = target.getAttribute(Attribute.KNOCKBACK_RESISTANCE);
                double resist = kr == null ? 0 : Math.max(0, Math.min(1, kr.getValue()));
                push.normalize().multiply(0.5 * kb * (1 - resist)).setY(0.1 * (1 - resist));
                target.setVelocity(target.getVelocity().add(push));
            }
        }
        int bane = weapon.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.BANE_OF_ARTHROPODS);
        if (bane > 0 && Tag.ENTITY_TYPES_SENSITIVE_TO_BANE_OF_ARTHROPODS.isTagged(target.getType())) {
            int ticks = 20 + java.util.concurrent.ThreadLocalRandom.current().nextInt(10 * bane + 1);
            target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, 3));
        }
    }

    /** 사거리 = 내 엔티티 상호작용 거리 × 1.1 (기본 3 → 3.3) */
    private static double workerReach(Player owner) {
        var ai = owner.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        return (ai == null ? 3.0 : ai.getValue()) * REACH_MUL.d();
    }

    /** 공격 간격 (틱) = 20 / (내 순수 공격속도 + 마네킹 무기 공격속도) */
    private static int attackInterval(Player owner, ItemStack weapon) {
        double speed = ownerPure(owner, Attribute.ATTACK_SPEED, OWNER_WEAPON_SPD, 4.0) + weaponBonus(weapon, Attribute.ATTACK_SPEED);
        return (int) Math.max(1, Math.round(20.0 / Math.max(0.25, speed)));
    }

    /**
     * 마네킹 스펙 : 최대 체력 · 방어 = 시전 당시 주인 (갑옷 포함) × 75%, 방어 강도 · 밀치기 저항 · 이동속도 = 주인 그대로. 1초마다 다시 맞춤.
     * 마네킹 사슬 갑옷이 주는 값은 기본값에서 빼서, 최종값이 주인과 똑같아지게 함.
     */
    private static final Attribute[] MIRROR = {Attribute.MAX_HEALTH, Attribute.ARMOR, Attribute.ARMOR_TOUGHNESS, Attribute.KNOCKBACK_RESISTANCE};

    private void mirrorOwner(Player owner, Mannequin m, Worker w) {
        for (Attribute a : MIRROR) {
            org.bukkit.attribute.AttributeInstance from = owner.getAttribute(a);
            if (from == null) continue;
            org.bukkit.attribute.AttributeInstance to = m.getAttribute(a);
            if (to == null) {
                m.registerAttribute(a);
                to = m.getAttribute(a);
                if (to == null) continue;
            }
            double want = from.getValue();
            if (a == Attribute.MAX_HEALTH) {                         // 체력 · 방어력 = 시전 당시 본체 (갑옷 포함) × 75%
                if (w.snapHealth < 0) w.snapHealth = want * STAT_SHARE.d() * (on(owner, SAFETY) ? SAFETY_HEALTH.d() : 1);
                want = w.snapHealth;
            } else if (a == Attribute.ARMOR) {
                if (w.snapArmor < 0) w.snapArmor = want * STAT_SHARE.d();
                want = w.snapArmor;
            }
            double extra = to.getValue() - to.getBaseValue();        // 사슬 갑옷 등 마네킹 자체 보정
            double newBase = want - extra;
            if (Math.abs(to.getBaseValue() - newBase) < 1e-6) continue;
            if (a == Attribute.MAX_HEALTH) {
                double ratio = to.getValue() > 0 ? m.getHealth() / to.getValue() : 1;
                to.setBaseValue(Math.max(1, newBase));
                m.setHealth(Math.max(0.5, Math.min(to.getValue(), to.getValue() * ratio)));
            } else {
                to.setBaseValue(newBase);
            }
        }
        double ownerSpeed = ownerPure(owner, Attribute.MOVEMENT_SPEED, org.bukkit.NamespacedKey.minecraft("sprinting"), 0.1);
        w.speedMul = Math.max(0.2, Math.min(5.0, ownerSpeed / 0.1));   // 달리기 보정은 빼고
    }

    private void tickAttack(Player owner, State s, int slot, Worker w) {
        if (w.ticks > ATTACK_MAX_TICKS.i() || w.target == null || !w.target.isValid() || w.target.isDead()) {
            finishWorker(owner, s, slot, true);
            return;
        }
        Mannequin m = w.body;
        int weapon = attackWeapon(owner, s);
        ItemStack hand = weapon >= 0 ? s.tools.getItem(weapon) : null;
        holdItem(m, hand);
        Vector eye = m.getLocation().toVector().add(new Vector(0, 1.5, 0));
        double dist = AbilityUtil.distanceToBody(eye, w.target);
        Vector targetPos = w.target.getLocation().toVector();
        face(m, w.target.getEyeLocation().toVector());
        if (dist > workerReach(owner)) {
            moveSmart(m, w, targetPos);                         // 걸어감 (대상이 순간이동해도 따라 순간이동 X)
            return;
        }
        if (w.cooldown > 0) {
            w.cooldown--;
            return;
        }
        w.cooldown = attackInterval(owner, hand);                // 공격속도 = 내 순수 공격속도 + 마네킹 무기
        m.swingMainHand();
        w.target.setNoDamageTicks(0);
        // 피해 = 내 순수 공격력 + 마네킹 무기 공격력 + 인챈트. 무기 효과(시리즈 등) = 마네킹이 든 무기 기준 (2026-12-10, 전에는 내 손 무기)
        workerHit(w.target, workerDamage(owner, hand, w.target) * firstHit(owner, w), owner, hand);
        hitEnchants(m, w.target, hand);
        m.getWorld().playSound(m.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.8f, 1f);
        if (w.target instanceof org.bukkit.entity.Mob mob && w.target instanceof org.bukkit.entity.Enemy) mob.setTarget(m);   // 적대 몹은 마네킹에게 반격
        if (weapon >= 0) wearTool(owner, s, weapon);
    }

    // =========================================================================
    // 지점선택 (파괴·건축 공통)
    // =========================================================================

    private void startSelection(Player p, State s, boolean build, Shape shape) {
        if (build) restoreHotbar(p, s);                          // 건축 : 핫바는 원래대로 (재료를 손에 듦)
        else setDestroyButtons(p, s);                            // 파괴 : Q 를 누를 아이템이 필요해서 표시 아이템
        Sel sel = new Sel();
        sel.worker = s.picked;
        sel.build = build;
        sel.area = on(p, PLAN) ? PLAN_AREA.d() : 1;
        sel.shape = shape;
        sel.onTop = s.optTop;
        sel.onCeiling = s.optCeiling;
        sel.replaceMode = s.optReplace;
        sel.dirMode = s.optDirection;
        sel.shovel = s.optShovel;
        sel.stripe = s.optStripe;
        sel.breakAndPlace = s.optBreak;
        sel.ignoreShortage = s.optIgnoreShortage;
        sel.gravity = s.optGravity;
        sel.floor = s.optFloor;
        sel.anchor = p.getLocation();
        sel.decoy = AbilityUtil.spawnClone(p);
        sel.decoy.setInvulnerable(false);                        // 맞아야 피해를 기록 (실제 피해는 취소)
        sel.prevAllowFlight = p.getAllowFlight();
        sel.prevFlying = p.isFlying();
        sel.prevInvis = p.getPotionEffect(PotionEffectType.INVISIBILITY);
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o == p) continue;
            o.hidePlayer(plugin, p);                             // 다른 사람에게 안 보임
            p.hidePlayer(plugin, o);                             // 다른 사람 위치도 안 보임
        }
        p.setAllowFlight(true);
        p.setFlying(true);
        s.sel = sel;
        s.menu = build ? Menu.POINT_BUILD : Menu.POINT_DESTROY;
        p.playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 0.8f, 1.2f);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 지점선택 끝 → 원래 자리로 (cancelled 여부와 상관없이 기록된 피해 25% 적용) */
    // ----- 피스톤 방향지정모드 -----

    private static final org.bukkit.block.BlockFace[] DIR_ORDER = {
            org.bukkit.block.BlockFace.EAST, org.bukkit.block.BlockFace.WEST, org.bukkit.block.BlockFace.SOUTH,
            org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.UP, org.bukkit.block.BlockFace.DOWN};

    /**
     * 놓을 수 있는 방향 목록 (돌아가는 순서).
     * 계단·다락문처럼 위아래가 뒤집히는 블록 = 아래 기준 동서남북 → 위 기준 동서남북 → (다시 아래)
     * 반블록 = 아래 → 위 / 통나무 등 = x · y · z 축 / 그 밖의 방향 블록 = 동서남북 (+ 위·아래가 되면 위·아래)
     */
    private static List<org.bukkit.block.data.BlockData> directionVariants(org.bukkit.block.data.BlockData base) {
        List<org.bukkit.block.data.BlockData> out = new ArrayList<>();
        if (base == null) return out;
        if (base instanceof org.bukkit.block.data.type.Slab slab) {
            if (slab.getType() == org.bukkit.block.data.type.Slab.Type.DOUBLE) return out;
            for (org.bukkit.block.data.type.Slab.Type t : new org.bukkit.block.data.type.Slab.Type[]{
                    org.bukkit.block.data.type.Slab.Type.BOTTOM, org.bukkit.block.data.type.Slab.Type.TOP}) {
                org.bukkit.block.data.type.Slab v = (org.bukkit.block.data.type.Slab) base.clone();
                v.setType(t);
                out.add(v);
            }
            return out;
        }
        if (base instanceof org.bukkit.block.data.Orientable ori) {
            for (org.bukkit.Axis axis : new org.bukkit.Axis[]{org.bukkit.Axis.X, org.bukkit.Axis.Y, org.bukkit.Axis.Z}) {
                if (!ori.getAxes().contains(axis)) continue;
                org.bukkit.block.data.Orientable v = (org.bukkit.block.data.Orientable) base.clone();
                v.setAxis(axis);
                out.add(v);
            }
            return out;
        }
        boolean flips = base instanceof org.bukkit.block.data.type.Stairs || base instanceof org.bukkit.block.data.type.TrapDoor;
        org.bukkit.block.data.Bisected.Half[] halves = flips
                ? new org.bukkit.block.data.Bisected.Half[]{org.bukkit.block.data.Bisected.Half.BOTTOM, org.bukkit.block.data.Bisected.Half.TOP}
                : new org.bukkit.block.data.Bisected.Half[]{null};
        for (org.bukkit.block.data.Bisected.Half half : halves) {
            if (base instanceof org.bukkit.block.data.Directional dir) {
                for (org.bukkit.block.BlockFace face : DIR_ORDER) {
                    if (!dir.getFaces().contains(face)) continue;
                    if (flips && (face == org.bukkit.block.BlockFace.UP || face == org.bukkit.block.BlockFace.DOWN)) continue;
                    org.bukkit.block.data.BlockData v = base.clone();
                    ((org.bukkit.block.data.Directional) v).setFacing(face);
                    if (half != null) ((org.bukkit.block.data.Bisected) v).setHalf(half);
                    out.add(v);
                }
            } else if (base instanceof org.bukkit.block.data.Rotatable) {
                for (int i = 0; i < 4; i++) {
                    org.bukkit.block.data.BlockData v = base.clone();
                    ((org.bukkit.block.data.Rotatable) v).setRotation(DIR_ORDER[i]);
                    out.add(v);
                }
            }
        }
        return out;
    }

    private static String directionName(org.bukkit.block.data.BlockData d) {
        String name = "";
        if (d instanceof org.bukkit.block.data.type.Slab slab) return slab.getType() == org.bukkit.block.data.type.Slab.Type.TOP ? "위쪽" : "아래쪽";
        if (d instanceof org.bukkit.block.data.Orientable ori) return ori.getAxis().name() + "축";
        org.bukkit.block.BlockFace face = d instanceof org.bukkit.block.data.Directional dir ? dir.getFacing()
                : d instanceof org.bukkit.block.data.Rotatable rot ? rot.getRotation() : null;
        if (face != null) {
            name = switch (face) {
                case EAST -> "동";
                case WEST -> "서";
                case SOUTH -> "남";
                case NORTH -> "북";
                case UP -> "위";
                case DOWN -> "아래";
                default -> face.name();
            };
        }
        if ((d instanceof org.bukkit.block.data.type.Stairs || d instanceof org.bukkit.block.data.type.TrapDoor)
                && ((org.bukkit.block.data.Bisected) d).getHalf() == org.bukkit.block.data.Bisected.Half.TOP) name += " (위 기준)";
        return name;
    }

    private void cycleDirection(Player p, Sel sel) {
        if (sel.dirVariants == null) sel.dirVariants = directionVariants(sel.placeData);
        if (sel.dirVariants.size() <= 1) {
            plugin.getAbilityManager().flashError(p, "이 블록은 방향을 바꿀 수 없습니다");
            return;
        }
        sel.dirIndex = (sel.dirIndex + 1) % sel.dirVariants.size();
        sel.placeData = sel.dirVariants.get(sel.dirIndex).clone();
        sel.cellsKey = null;
        if (sel.dirDisplay != null && sel.dirDisplay.isValid()) sel.dirDisplay.setBlock(sel.placeData);
        plugin.getAbilityManager().flash(p, Component.text("방향 : " + directionName(sel.placeData), NamedTextColor.AQUA), 1.2);
        p.playSound(p.getLocation(), Sound.BLOCK_PISTON_EXTEND, 0.5f, 1.6f);
    }

    /** 확인 단계 + 방향지정모드 : 나에게 가장 가까운 칸에 예시 블록 하나 */
    private void tickDirDisplay(Player p, Sel sel) {
        boolean show = sel.dirMode && sel.phase == BuildPhase.CONFIRM && sel.placeData != null;
        if (!show) {
            removeDirDisplay(sel);
            return;
        }
        if (sel.dirVariants == null) {
            sel.dirVariants = directionVariants(sel.placeData);
            for (int i = 0; i < sel.dirVariants.size(); i++) {
                if (sel.dirVariants.get(i).matches(sel.placeData)) sel.dirIndex = i;
            }
        }
        if (sel.dirVariants.size() <= 1) return;
        if (sel.dirDisplay != null && sel.dirDisplay.isValid() && sel.ticks % 10 != 0) return;
        List<int[]> cells = buildCells(sel);
        if (cells.isEmpty()) return;
        Vector eye = p.getEyeLocation().toVector();
        int[] best = null;
        double bd = Double.MAX_VALUE;
        for (int[] c : cells) {
            double d = eye.distanceSquared(new Vector(c[0] + 0.5, c[1] + 0.5, c[2] + 0.5));
            if (d < bd) {
                bd = d;
                best = c;
            }
        }
        Location at = new Location(p.getWorld(), best[0], best[1], best[2]);
        if (sel.dirDisplay != null && sel.dirDisplay.isValid()) {
            if (sel.dirDisplay.getLocation().getBlockX() != best[0] || sel.dirDisplay.getLocation().getBlockY() != best[1]
                    || sel.dirDisplay.getLocation().getBlockZ() != best[2]) sel.dirDisplay.teleport(at);
            sel.dirDisplay.setBlock(sel.placeData);
            return;
        }
        org.bukkit.block.data.BlockData data = sel.placeData.clone();
        sel.dirDisplay = p.getWorld().spawn(at, BlockDisplay.class, e -> {
            e.setBlock(data);
            e.setPersistent(false);
            e.setVisibleByDefault(false);
            e.setGlowing(true);
            e.setGlowColorOverride(org.bukkit.Color.AQUA);
            e.setBrightness(new Display.Brightness(15, 15));
        });
        p.showEntity(plugin, sel.dirDisplay);
    }

    private static void removeDirDisplay(Sel sel) {
        if (sel.dirDisplay != null) sel.dirDisplay.remove();
        sel.dirDisplay = null;
    }

    private void endSelection(Player p, State s, boolean teleportBack) {
        Sel sel = s.sel;
        if (sel == null) return;
        s.sel = null;
        if (sel.uiStation != null && remoteUiType(p.getOpenInventory().getTopInventory().getType())) p.closeInventory();
        refundTasks(p, sel.tasks);                                // 시작하지 않은 작업 : 넣어 둔 것 · 경험치 돌려줌
        if (sel.fillers) clearFillers(p);
        hideCells(sel);
        removeDirDisplay(sel);
        p.clearTitle();
        Location back = sel.decoy != null && sel.decoy.isValid() ? sel.decoy.getLocation() : sel.anchor;
        if (sel.decoy != null) sel.decoy.remove();
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
        if (sel.prevInvis != null) p.addPotionEffect(sel.prevInvis);
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o == p) continue;
            o.showPlayer(plugin, p);
            p.showPlayer(plugin, o);
        }
        p.setFlying(sel.prevFlying && sel.prevAllowFlight);
        p.setAllowFlight(sel.prevAllowFlight || p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR);
        HotbarWheel.restore(p);
        if (teleportBack && !p.isDead()) {
            back.setYaw(p.getLocation().getYaw());
            back.setPitch(p.getLocation().getPitch());
            p.teleport(back);
            p.setFallDistance(0);
        }
        if (sel.recorded > 0 && !p.isDead()) {
            double dmg = sel.recorded;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline() && !p.isDead()) {
                    p.setNoDamageTicks(0);
                    p.damage(dmg);
                }
            });
        }
    }

    private void tickSelection(Player p, State s) {
        Sel sel = s.sel;
        sel.ticks++;
        if (sel.ticks >= SEL_MAX_TICKS.i() || !p.getWorld().equals(sel.anchor.getWorld())) {
            plugin.getAbilityManager().flashError(p, "지점선택 시간이 끝났습니다");
            exitMenu(p, s);
            return;
        }
        // 기준점(본체)에서 50m + 마법 1당 4m 밖으로 못 나감
        double range = (SEL_RANGE_BASE.d() + Math.floor(StatBridge.getMagic(p)) * SEL_RANGE_PER_MAGIC.d()) * sel.area;
        Location loc = p.getLocation();
        if (loc.distance(sel.anchor) > range) {
            Vector back = loc.toVector().subtract(sel.anchor.toVector()).normalize().multiply(range - 0.5);
            Location to = sel.anchor.clone().add(back);
            to.setYaw(loc.getYaw());
            to.setPitch(loc.getPitch());
            p.teleport(to);
            p.setVelocity(new Vector());
        }
        if (!p.getAllowFlight()) p.setAllowFlight(true);
        if (!p.isFlying()) p.setFlying(true);                    // 지점선택 중에는 항상 나는 상태
        phaseDoors(p, sel);                                      // 문 · 다락문 · 울타리 문은 통과
        if (sel.fillers) refillHotbar(p, sel);                   // 빈 칸이 생기면 투명 버튼 다시 채움
        if (sel.route > 0) {
            tickRoute(p, s, sel);
            if (s.sel == sel) tickCursor(p, sel, sel.route == 6 && !sel.recording && !sel.routeDone, true);
        } else if (sel.build) {
            tickBuildSelection(p, s, sel);
            if (s.sel == sel) tickCursor(p, sel, sel.phase == BuildPhase.FIRST || sel.phase == BuildPhase.INSTALL,
                    sel.install != null || !picksExistingBlock(p, sel));
            if (s.sel == sel) tickDirDisplay(p, sel);
        } else {
            tickCursor(p, sel, !sel.confirm, false);                // 파괴 : 조준한 블록
        }
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 레이캐스트로 맞춘 블록 (place = true 면 그 면 바깥 칸) */
    private static int[] pickBlock(Player p, boolean place) {
        Location eye = p.getEyeLocation();
        RayTraceResult r = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), PICK_RANGE.d(), FluidCollisionMode.NEVER, true);
        if (r == null || r.getHitBlock() == null) return null;
        Block b = r.getHitBlock();
        if (place && r.getHitBlockFace() != null) b = b.getRelative(r.getHitBlockFace());
        return new int[]{b.getX(), b.getY(), b.getZ()};
    }

    // ----- 미리보기 : 한 칸씩 유리 (나에게만, 충돌 X). 많으면 겉면만 -----

    private void showCells(Player p, Sel sel, List<int[]> cells, boolean red, String key) {
        String full = key + (red ? "|R" : "|W");
        if (full.equals(sel.previewKey)) return;
        sel.previewKey = full;
        List<int[]> show = surface(cells);
        if (show.size() > PREVIEW_CAP) show = sel.build ? samplePreview(show) : edges(cells);
        World w = p.getWorld();
        org.bukkit.block.data.BlockData data = (red ? Material.RED_STAINED_GLASS : Material.WHITE_STAINED_GLASS).createBlockData();
        int n = Math.min(show.size(), PREVIEW_CAP);
        for (int i = 0; i < n; i++) {
            int[] c = show.get(i);
            Location at = new Location(w, c[0], c[1], c[2]);
            if (i < sel.cells.size() && sel.cells.get(i).isValid()) {
                BlockDisplay d = sel.cells.get(i);
                d.teleport(at);
                d.setBlock(data);
            } else {
                BlockDisplay d = w.spawn(at, BlockDisplay.class, e -> {
                    e.setBlock(data);
                    e.setPersistent(false);
                    e.setVisibleByDefault(false);
                    e.setBrightness(new Display.Brightness(15, 15));
                    e.setTransformation(new Transformation(new Vector3f(0.02f, 0.02f, 0.02f), new Quaternionf(),
                            new Vector3f(0.96f, 0.96f, 0.96f), new Quaternionf()));
                });
                p.showEntity(plugin, d);
                if (i < sel.cells.size()) sel.cells.set(i, d);
                else sel.cells.add(d);
            }
        }
        while (sel.cells.size() > n) {
            BlockDisplay d = sel.cells.remove(sel.cells.size() - 1);
            d.remove();
        }
    }

    private static List<int[]> samplePreview(List<int[]> cells) {
        List<int[]> sampled = new ArrayList<>(PREVIEW_CAP);
        for (int i = 0; i < PREVIEW_CAP; i++) sampled.add(cells.get((int) (i * (long) cells.size() / PREVIEW_CAP)));
        return sampled;
    }

    /** 이웃 6칸이 모두 들어 있는 칸(안쪽)은 빼고 겉면만 */
    private static List<int[]> surface(List<int[]> cells) {
        if (cells.size() <= PREVIEW_CAP) return cells;
        java.util.Set<Long> set = new java.util.HashSet<>();
        for (int[] c : cells) set.add(pack(c[0], c[1], c[2]));
        List<int[]> out = new ArrayList<>();
        for (int[] c : cells) {
            if (!set.contains(pack(c[0] + 1, c[1], c[2])) || !set.contains(pack(c[0] - 1, c[1], c[2]))
                    || !set.contains(pack(c[0], c[1] + 1, c[2])) || !set.contains(pack(c[0], c[1] - 1, c[2]))
                    || !set.contains(pack(c[0], c[1], c[2] + 1)) || !set.contains(pack(c[0], c[1], c[2] - 1))) out.add(c);
        }
        return out;
    }

    /** 칸들을 감싸는 상자의 테두리 (모서리 12개). 그래도 많으면 띄엄띄엄 */
    private static List<int[]> edges(List<int[]> cells) {
        if (cells.isEmpty()) return cells;
        int[] lo = cells.get(0).clone(), hi = cells.get(0).clone();
        for (int[] c : cells) {
            for (int i = 0; i < 3; i++) {
                lo[i] = Math.min(lo[i], c[i]);
                hi[i] = Math.max(hi[i], c[i]);
            }
        }
        return boxEdges(lo, hi);
    }

    private static List<int[]> boxEdges(int[] lo, int[] hi) {
        long total = 4L * ((hi[0] - lo[0] + 1) + (hi[1] - lo[1] + 1) + (hi[2] - lo[2] + 1));
        int stride = (int) Math.max(1, (total + PREVIEW_CAP - 1) / PREVIEW_CAP);
        java.util.LinkedHashMap<Long, int[]> out = new java.util.LinkedHashMap<>();
        int[][] ends = {{lo[0], hi[0]}, {lo[1], hi[1]}, {lo[2], hi[2]}};
        for (int axis = 0; axis < 3; axis++) {
            int o1 = (axis + 1) % 3, o2 = (axis + 2) % 3;
            for (int e1 : ends[o1]) {
                for (int e2 : ends[o2]) {
                    for (int v = lo[axis]; v <= hi[axis]; v++) {
                        boolean corner = v == lo[axis] || v == hi[axis];
                        if (!corner && (v - lo[axis]) % stride != 0) continue;
                        int[] c = new int[3];
                        c[axis] = v;
                        c[o1] = e1;
                        c[o2] = e2;
                        out.putIfAbsent(pack(c[0], c[1], c[2]), c);
                    }
                }
            }
        }
        return new ArrayList<>(out.values());
    }

    private static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    /** 지금 조준한 칸에 하늘색 유리 한 칸 (나에게만). 파괴 = 조준한 블록, 건축 첫 지점 = 그 면 바깥 놓일 칸 */
    private void tickCursor(Player p, Sel sel, boolean show, boolean place) {
        int[] hit = show ? pickBlock(p, place) : null;
        if (hit == null) {
            if (sel.cursor != null) sel.cursor.remove();
            sel.cursor = null;
            return;
        }
        Location at = new Location(p.getWorld(), hit[0], hit[1], hit[2]);
        if (sel.cursor == null || !sel.cursor.isValid()) {
            sel.cursor = p.getWorld().spawn(at, BlockDisplay.class, e -> {
                e.setBlock(Material.LIGHT_BLUE_STAINED_GLASS.createBlockData());
                e.setPersistent(false);
                e.setVisibleByDefault(false);
                e.setBrightness(new Display.Brightness(15, 15));
                e.setGlowing(true);
                e.setGlowColorOverride(org.bukkit.Color.AQUA);
                e.setTransformation(new Transformation(new Vector3f(-0.03f, -0.03f, -0.03f), new Quaternionf(),
                        new Vector3f(1.06f, 1.06f, 1.06f), new Quaternionf()));
            });
            p.showEntity(plugin, sel.cursor);
        } else if (sel.cursor.getLocation().getBlockX() != hit[0] || sel.cursor.getLocation().getBlockY() != hit[1]
                || sel.cursor.getLocation().getBlockZ() != hit[2]) {
            sel.cursor.teleport(at);
        }
    }

    private static void hideCells(Sel sel) {
        if (sel.cursor != null) sel.cursor.remove();
        sel.cursor = null;
        for (BlockDisplay d : sel.cells) d.remove();
        sel.cells.clear();
        sel.previewKey = null;
    }

    private void updatePreview(Player p, Sel sel) {
        if (!sel.build) {
            if (sel.a == null && sel.b == null) {
                hideCells(sel);
                return;
            }
            int[] a = sel.a != null ? sel.a : sel.b, b = sel.b != null ? sel.b : sel.a;
            int[] lo = min(a, b), hi = max(a, b);
            String key = java.util.Arrays.toString(lo) + java.util.Arrays.toString(hi);
            if (sel.previewKey != null && sel.previewKey.startsWith(key + "|")
                    && sel.previewKey.endsWith(sel.planError != null ? "|R" : "|W")) return;
            long vol = (long) (hi[0] - lo[0] + 1) * (hi[1] - lo[1] + 1) * (hi[2] - lo[2] + 1);
            showCells(p, sel, vol > PREVIEW_CAP ? boxEdges(lo, hi) : boxShell(lo, hi), sel.planError != null, key);
            return;
        }
        if (sel.a == null || sel.c == null) {
            hideCells(sel);
            return;
        }
        if (sel.record) {
            if (sel.phase == BuildPhase.CONFIRM) sel.buildError = recordProblem(p, sel);
            int[][] box = buildBox(sel);
            long vol = (long) (box[1][0] - box[0][0] + 1) * (box[1][1] - box[0][1] + 1) * (box[1][2] - box[0][2] + 1);
            boolean red = sel.buildError != null;
            String key = (sel.cellsKey == null ? "" : sel.cellsKey) + "|rec";
            if (vol > buildMax(sel)) showCells(p, sel, boxEdges(box[0], box[1]), true, key);
            else showCells(p, sel, recordCells(sel), red, key);
            return;
        }
        List<int[]> real = sel.material == null ? List.of() : buildCells(sel);
        sel.needed = real.size();
        if (sel.phase == BuildPhase.CONFIRM) sel.buildError = buildProblem(p, state(p), real);
        List<int[]> cells = sel.material == null ? shapeCells(sel) : real;
        BlockFace partner = sel.placeData == null ? null : sel.rules().partnerFace();
        if (partner != null) {
            cells = new ArrayList<>(real.size() * 2);
            for (int[] c : real) {
                cells.add(c);
                cells.add(new int[]{c[0] + partner.getModX(), c[1] + partner.getModY(), c[2] + partner.getModZ()});
            }
        }
        int[][] box = buildBox(sel);
        long vol = box == null ? 0 : (long) (box[1][0] - box[0][0] + 1) * (box[1][1] - box[0][1] + 1) * (box[1][2] - box[0][2] + 1);
        if (box != null && vol > buildMax(sel)) {               // 너무 커서 계산 안 함 → 빨간 테두리만 (사라지지 않게)
            showCells(p, sel, boxEdges(box[0], box[1]), true, (sel.cellsKey == null ? "" : sel.cellsKey) + "|big");
            return;
        }
        boolean red = sel.material != null && sel.shovel == ShovelMode.OFF && !sel.ignoreShortage
                && sel.needed > count(p, state(p), sel.material);
        showCells(p, sel, cells, red, sel.cellsKey == null ? "" : sel.cellsKey);
    }

    /** 상자의 겉면 칸들 (파괴 미리보기용) */
    private static List<int[]> boxShell(int[] lo, int[] hi) {
        List<int[]> out = new ArrayList<>();
        for (int x = lo[0]; x <= hi[0]; x++) {
            for (int y = lo[1]; y <= hi[1]; y++) {
                for (int z = lo[2]; z <= hi[2]; z++) {
                    if (x == lo[0] || x == hi[0] || y == lo[1] || y == hi[1] || z == lo[2] || z == hi[2]) out.add(new int[]{x, y, z});
                    else z = hi[2] - 1;                         // 안쪽은 건너뜀
                    if (out.size() > PREVIEW_CAP * 4) return out;
                }
            }
        }
        return out;
    }

    private static int[] min(int[] a, int[] b) {
        return new int[]{Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.min(a[2], b[2])};
    }

    private static int[] max(int[] a, int[] b) {
        return new int[]{Math.max(a[0], b[0]), Math.max(a[1], b[1]), Math.max(a[2], b[2])};
    }

    // =========================================================================
    // 파괴모드
    // =========================================================================

    private void destroyPointsChanged(Player p, State s) {
        Sel sel = s.sel;
        sel.plan = null;
        sel.planError = null;
        sel.confirm = false;
        sel.digMode = -1;
        p.clearTitle();
        updatePreview(p, sel);
    }

    /** 위에서부터 캐는 순서 + 블록마다 쓸 도구. 내구도가 모자라면 planError */
    private List<DigStep> planDig(Player p, State s, int[] a, int[] b, int mode, java.util.Set<Material> filter) {
        Sel sel = s.sel;
        int[] lo = min(a, b), hi = max(a, b);
        long volume = (long) (hi[0] - lo[0] + 1) * (hi[1] - lo[1] + 1) * (hi[2] - lo[2] + 1);
        if (volume > destroyMax(sel)) {
            sel.planError = "영역이 너무 큽니다 (최대 " + destroyMax(sel) + "칸)";
            return null;
        }
        Inventory inv = tools(p, s);
        int[] budget = new int[9];                                  // 반 단위 (금 곡괭이 = 1.5)
        for (int i = 0; i < 9; i++) {
            int r = remainingDurability(inv.getItem(i));
            budget[i] = r == Integer.MAX_VALUE ? Integer.MAX_VALUE : r * 2;
        }
        int cost = mode == DM_GOLD ? 3 : 2;
        sel.excluded = 0;
        sel.planError = null;
        World w = p.getWorld();
        List<DigStep> plan = new ArrayList<>();
        Map<Material, Integer> cache = new HashMap<>();             // 같은 종류 블록은 한 번만 계산
        int[] full = new int[9];   // 내구도 무시하고 고른 결과를 먼저 씀
        for (int i = 0; i < 9; i++) full[i] = Integer.MAX_VALUE;
        for (int y = hi[1]; y >= lo[1]; y--) {
            boolean flip = ((hi[1] - y) & 1) == 1;
            for (int xi = 0; xi <= hi[0] - lo[0]; xi++) {
                int x = flip ? hi[0] - xi : lo[0] + xi;
                for (int zi = 0; zi <= hi[2] - lo[2]; zi++) {
                    int z = ((xi & 1) == 1) ? hi[2] - zi : lo[2] + zi;
                    Block blk = w.getBlockAt(x, y, z);
                    Material type = blk.getType();
                    if (type.isAir()) continue;
                    boolean liquid = type == Material.WATER || type == Material.LAVA || type == Material.BUBBLE_COLUMN;
                    if (mode == DM_FIRE) {                            // 불 끄기 : 불만
                        if (type == Material.FIRE || type == Material.SOUL_FIRE) plan.add(new DigStep(x, y, z, -5, true));
                        continue;
                    }
                    if ((mode == DM_PICK || mode == DM_EXCLUDE) && (filter == null || !filter.contains(type))) continue;
                    if (liquid) {
                        if (mode != DM_CLEAN) plan.add(new DigStep(x, y, z, -1, true));
                        continue;
                    }
                    if (type.getHardness() < 0) continue;            // 기반암 등
                    if (mode == DM_CLEAN) {                           // 잡티 : 충돌 없는 블록만, 도구 없이 걷어냄
                        if (blk.isPassable() && type != Material.FIRE && type != Material.SOUL_FIRE) plan.add(new DigStep(x, y, z, -4, false));
                        continue;
                    }
                    if (mode == DM_NO_ORE && isOre(type)) continue;   // 광물 제외
                    if (blk.getState(false) instanceof Container) continue;    // 상자 같은 보관 블록은 건너뜀
                    Integer cached = cache.get(type);
                    if (cached == null) {
                        cached = chooseTool(blk, inv, full);
                        cache.put(type, cached);
                    }
                    int tool = cached;
                    if (tool >= 0 && budget[tool] < cost) tool = chooseTool(blk, inv, budgetFor(budget, cost));   // 그 도구 내구도를 다 쓰면 다른 도구
                    if (tool == -2) {                                // 어떤 도구로도 아이템이 안 나옴 → 미룸 (마지막에 다시 봄)
                        plan.add(new DigStep(x, y, z, -2, false));
                        continue;
                    }
                    if (tool == -3) {                                // 내구도 부족 → 빼고 셈 (확인할 때 물어봄)
                        sel.excluded++;
                        continue;
                    }
                    if (tool >= 0 && budget[tool] != Integer.MAX_VALUE) budget[tool] -= cost;
                    plan.add(new DigStep(x, y, z, tool, false));
                }
            }
        }
        if (plan.stream().noneMatch(d -> d.tool() != -2)) sel.planError = mode == DM_FIRE ? "영역 안에 불이 없습니다" : "캘 수 있는 블록이 없습니다";
        return plan;
    }

    /** chooseTool 은 "남은 값 > 0" 으로 보므로, 한 번 쓸 만큼 안 남은 칸은 0 으로 */
    private static int[] budgetFor(int[] budget, int cost) {
        int[] b = budget.clone();
        for (int i = 0; i < b.length; i++) if (b[i] != Integer.MAX_VALUE && b[i] < cost) b[i] = 0;
        return b;
    }

    private static boolean isOre(Material m) {
        String n = m.name();
        return n.endsWith("_ORE") || m == Material.ANCIENT_DEBRIS;
    }

    // ----- 다이아·네더라이트 : 구역 안 블록 목록 (선택방식 / 제외방식) -----

    private void openDigList(Player p, State s, int mode) {
        Sel sel = s.sel;
        int[] lo = min(sel.a, sel.b), hi = max(sel.a, sel.b);
        long volume = (long) (hi[0] - lo[0] + 1) * (hi[1] - lo[1] + 1) * (hi[2] - lo[2] + 1);
        if (volume > destroyMax(sel)) {
            plugin.getAbilityManager().flashError(p, "영역이 너무 큽니다 (최대 " + destroyMax(sel) + "칸)");
            return;
        }
        World w = p.getWorld();
        java.util.LinkedHashMap<Material, Integer> found = new java.util.LinkedHashMap<>();
        for (int y = hi[1]; y >= lo[1]; y--)
            for (int x = lo[0]; x <= hi[0]; x++)
                for (int z = lo[2]; z <= hi[2]; z++) {
                    Block blk = w.getBlockAt(x, y, z);
                    Material t = blk.getType();
                    if (t.isAir() || t.getHardness() < 0) continue;
                    found.merge(t, 1, Integer::sum);
                }
        if (found.isEmpty()) {
            plugin.getAbilityManager().flashError(p, "영역 안에 블록이 없습니다");
            return;
        }
        List<Map.Entry<Material, Integer>> list = new ArrayList<>(found.entrySet());
        list.sort((x, y) -> Integer.compare(y.getValue(), x.getValue()));   // 많은 순 (같으면 찾은 순)
        Holder h = new Holder(p.getUniqueId(), false, -3);
        Inventory inv = Bukkit.createInventory(h, 54, Component.text(mode == DM_PICK ? "부술 블록 선택 (선택방식)" : "부술 블록 선택 (제외방식)"));
        h.inv = inv;
        sel.digSelect = new java.util.HashSet<>();
        sel.digMode = mode;
        for (int i = 0; i < list.size() && i < DIG_LIST_MAX; i++) {
            h.targets.add(list.get(i).getKey());
            h.counts.add(list.get(i).getValue());
            if (mode == DM_EXCLUDE) sel.digSelect.add(list.get(i).getKey());   // 제외방식 = 처음엔 전부 선택
        }
        renderDigList(inv, h, sel);
        sel.confirm = false;
        p.openInventory(inv);
    }

    private void renderDigList(Inventory inv, Holder h, Sel sel) {
        for (int i = 0; i < h.targets.size(); i++) {
            Material t = h.targets.get(i);
            boolean on = sel.digSelect.contains(t);
            ItemStack it = new ItemStack(t.isItem() ? t : Material.BARRIER);
            ItemMeta meta = it.getItemMeta();
            meta.customName(Component.text(t.name().toLowerCase(), on ? NamedTextColor.GREEN : NamedTextColor.RED).decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text(h.counts.get(i) + "개", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false),
                    Component.text(on ? "채굴 선택" : "채굴 미선택", on ? NamedTextColor.GREEN : NamedTextColor.RED).decoration(TextDecoration.ITALIC, false)));
            meta.setEnchantmentGlintOverride(on);
            it.setItemMeta(meta);
            inv.setItem(i, it);
        }
        ItemStack start = new ItemStack(Material.IRON_PICKAXE);
        ItemMeta sm = start.getItemMeta();
        sm.customName(Component.text("채굴 시작", NamedTextColor.GREEN).decoration(TextDecoration.ITALIC, false));
        sm.lore(List.of(Component.text("선택된 블록 " + sel.digSelect.size() + "종류", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        start.setItemMeta(sm);
        inv.setItem(DIG_START_SLOT, start);
        ItemStack cancel = new ItemStack(Material.BARRIER);
        ItemMeta cm = cancel.getItemMeta();
        cm.customName(Component.text("취소", NamedTextColor.RED).decoration(TextDecoration.ITALIC, false));
        cancel.setItemMeta(cm);
        inv.setItem(DIG_CANCEL_SLOT, cancel);
    }

    // ----- 빈 양동이 : 영역 안 모든 액체 즉시 제거 (1칸당 그 마네킹 30초 사용 불가) -----

    private int countLiquids(World w, int[] lo, int[] hi, boolean remove) {
        int n = 0;
        for (int x = lo[0]; x <= hi[0]; x++)
            for (int y = lo[1]; y <= hi[1]; y++)
                for (int z = lo[2]; z <= hi[2]; z++) {
                    Block blk = w.getBlockAt(x, y, z);
                    Material t = blk.getType();
                    if (t == Material.WATER || t == Material.LAVA || t == Material.BUBBLE_COLUMN) {
                        n++;
                        if (remove) blk.setType(Material.AIR, false);
                    } else if (blk.getBlockData() instanceof org.bukkit.block.data.Waterlogged wl && wl.isWaterlogged()) {
                        n++;
                        if (remove) {
                            wl.setWaterlogged(false);
                            blk.setBlockData(wl, false);
                        }
                    }
                }
        return n;
    }

    private void doLiquidClear(Player p, State s) {
        Sel sel = s.sel;
        int[] lo = min(sel.a, sel.b), hi = max(sel.a, sel.b);
        int slot = sel.worker;
        int n = countLiquids(p.getWorld(), lo, hi, true);
        exitMenu(p, s);
        long lock = n * LIQUID_LOCK_MS_PER_BLOCK.l();
        s.lockUntil[slot] = Math.max(s.lockUntil[slot], System.currentTimeMillis() + lock);
        p.playSound(p.getLocation(), Sound.ITEM_BUCKET_FILL, 1f, 1f);
        p.sendMessage(Component.text("액체 " + n + "칸을 제거했어요. " + (slot + 1) + "번 마네킹은 " + mmss(lock) + " 동안 쉬어요.", NamedTextColor.AQUA));
    }

    /**
     * 블록에 쓸 도구 칸 (5번 인벤토리 왼쪽부터) : ① 아이템이 나오는 것 중 ② 가장 빨리 캐는 것, 같으면 왼쪽.
     * -2 = 어떤 것으로도 아이템이 안 나옴 (미룸), -3 = 나오는 도구는 있는데 내구도 부족.
     */
    private static int chooseTool(Block blk, Inventory inv, int[] budget) {
        int best = -1;
        float bestSpeed = -1;
        boolean dropButNoBudget = false;
        for (int i = 0; i < 9; i++) {
            ItemStack it = inv.getItem(i);
            if (it == null || it.getType().isAir()) continue;
            if (!isGlass(blk.getType()) && blk.getDrops(it).isEmpty()) continue;   // ① 아이템이 나오는가 (유리는 항상 회수)
            if (budget[i] <= 0) {
                dropButNoBudget = true;
                continue;
            }
            float speed = blk.getDestroySpeed(it, true);          // ② 가장 빠른가 (같으면 왼쪽 그대로)
            if (speed > bestSpeed) {
                bestSpeed = speed;
                best = i;
            }
        }
        if (best >= 0) return best;
        return dropButNoBudget ? -3 : -2;
    }

    private void startDestroy(Player p, State s) {
        Sel sel = s.sel;
        if (sel == null || sel.build || sel.plan == null || sel.planError != null || !p.isOnline()) return;
        int slot = sel.worker;
        int digMode = sel.digMode;
        List<DigStep> plan = new ArrayList<>(), deferred = new ArrayList<>();
        for (DigStep d : sel.plan) (d.tool() == -2 ? deferred : plan).add(d);
        p.clearTitle();
        Location spawnAt = sel.decoy != null && sel.decoy.isValid() ? sel.decoy.getLocation() : sel.anchor;
        exitMenu(p, s);                                          // 나는 원래 자리로
        Worker w = new Worker();
        w.kind = Kind.DESTROY;
        w.dig = plan;
        w.deferred = deferred;
        w.digMode = sel.digMode;
        w.body = spawnWorker(p, slot, spawnAt);
        s.workers[slot] = w;
        startWorkerTask(p, s, slot, w);
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 0.6f, 1.5f);
    }

    private void tickDestroy(Player owner, State s, int slot, Worker w) {
        Mannequin m = w.body;
        World world = m.getWorld();
        Inventory inv = tools(owner, s);
        for (int guard = 0; guard < 64; guard++) {
            if (w.cur == null) {
                w.cur = takeNext(m, w.dig.isEmpty() ? w.deferred : w.dig, w.digMode);   // 방식에 맞는 순서 (미룬 건 마지막)
                if (w.cur == null) {
                    owner.sendMessage(Component.text((slot + 1) + "번 마네킹이 파괴를 완료했어요.", NamedTextColor.GREEN));
                    finishWorker(owner, s, slot, true);
                    return;
                }
                w.progress = 0;
                w.curTool = Integer.MIN_VALUE;
            }
            DigStep st = w.cur;
            Block blk = world.getBlockAt(st.x(), st.y(), st.z());
            Material type = blk.getType();
            if (type.isAir()) {                                  // 이미 비어 있음
                w.cur = null;
                continue;
            }
            boolean liquid = type == Material.WATER || type == Material.LAVA || type == Material.BUBBLE_COLUMN
                    || type == Material.FIRE || type == Material.SOUL_FIRE;
            boolean clean = st.tool() == -4;                     // 잡티 : 도구 없이 걷어냄
            if (st.tool() == -5 && !(type == Material.FIRE || type == Material.SOUL_FIRE)) {   // 불이 이미 꺼짐
                w.cur = null;
                continue;
            }
            if (!liquid && !clean && w.curTool == Integer.MIN_VALUE) {     // 이 블록에 쓸 도구 (지금 인벤토리 기준)
                w.curTool = type.getHardness() < 0 ? -2 : chooseTool(blk, inv);
                if (w.curTool < 0) {                             // 아이템이 안 나오거나 내구도 부족 → 건너뜀
                    w.cur = null;
                    continue;
                }
            }
            Vector center = new Vector(st.x() + 0.5, st.y() + 0.5, st.z() + 0.5);
            Vector eye = m.getLocation().toVector().add(new Vector(0, 1.5, 0));
            if (eye.distance(center) > WORK_REACH.d()) {
                travel(m, w, standSpot(world, st));            // 멀면 길찾기
                return;
            }
            w.stuck = 0;
            face(m, center);
            if (liquid) {
                holdItem(m, null);
                if (++w.progress < 2) return;
                boolean fire = type == Material.FIRE || type == Material.SOUL_FIRE;
                blk.setType(Material.AIR);
                world.playSound(blk.getLocation(), fire ? Sound.BLOCK_FIRE_EXTINGUISH : Sound.ITEM_BUCKET_FILL, 0.4f, 1.2f);
                w.cur = null;
                return;
            }
            if (clean) {                                         // 잡티 : 짧게 걷어내고 맨손 드롭만
                holdItem(m, null);
                if (++w.progress < 3) return;
                if (w.progress == 3) m.swingMainHand();
                BlockBreakEvent cev = new BlockBreakEvent(blk, owner);
                cev.setDropItems(false);
                cev.setExpToDrop(0);
                workerAction = true;
                try {
                    Bukkit.getPluginManager().callEvent(cev);
                } finally {
                    workerAction = false;
                }
                if (!cev.isCancelled()) {
                    List<ItemStack> drops = new ArrayList<>(blk.getDrops(new ItemStack(Material.AIR), owner));
                    world.spawnParticle(Particle.BLOCK, blk.getLocation().add(0.5, 0.5, 0.5), 10, 0.25, 0.25, 0.25, 0, blk.getBlockData());
                    world.playSound(blk.getLocation(), blk.getBlockData().getSoundGroup().getBreakSound(), 0.8f, 1f);
                    blk.setType(Material.AIR);
                    for (ItemStack d : drops) giveOrDrop(owner, d);
                }
                w.cur = null;
                return;
            }
            ItemStack toolItem = inv.getItem(w.curTool);
            if (toolItem == null || toolItem.getType().isAir()) {    // 도구가 부서졌음 → 다시 고름
                w.curTool = Integer.MIN_VALUE;
                continue;
            }
            holdItem(m, toolItem);
            if (w.progress == 0) {
                w.needed = breakTicks(blk, toolItem);
                if (w.digMode == DM_GOLD) w.needed = Math.max(1, w.needed / 2);   // 금 곡괭이 : 채굴속도 100% 증가
                w.needed = workTicks(owner, w, w.needed, true);
            }
            if (!animateMining(blk, w)) return;
            if (allowWorkerBreak(blk, owner)) {
                List<ItemStack> drops = miningDrops(blk, toolItem, owner);
                playMiningBreak(blk, blk.getBlockData());
                blk.setType(Material.AIR);
                for (ItemStack d : drops) giveOrDrop(owner, d);
                boolean left = wearTool(owner, s, w.curTool);
                if (w.digMode == DM_GOLD) {                      // 금 곡괭이 : 내구도 50% 빨리 소모
                    if (w.goldExtra && left) wearTool(owner, s, w.curTool);
                    w.goldExtra = !w.goldExtra;
                }
            }
            showMiningDamage(blk, m, 0);
            w.cur = null;
            return;
        }
    }

    private static int chooseTool(Block blk, Inventory inv) {
        int[] budget = new int[inv.getSize()];
        for (int i = 0; i < budget.length; i++) budget[i] = remainingDurability(inv.getItem(i));
        return chooseTool(blk, inv, budget);
    }

    private static boolean animateMining(Block blk, Worker w) {
        w.progress++;
        if (w.progress % 5 == 1) w.body.swingMainHand();
        showMiningDamage(blk, w.body, Math.min(0.99f, w.progress / (float) w.needed));
        if (w.progress % 4 == 0) {
            blk.getWorld().playSound(blk.getLocation(), blk.getBlockData().getSoundGroup().getHitSound(), 0.4f, 0.6f);
        }
        return w.progress >= w.needed;
    }

    private static void showMiningDamage(Block blk, Mannequin m, float stage) {
        Location at = blk.getLocation();
        for (Player viewer : blk.getWorld().getPlayers()) {
            if (viewer.getLocation().distanceSquared(at) < 48 * 48) viewer.sendBlockDamage(at, stage, m);
        }
    }

    private boolean allowWorkerBreak(Block blk, Player owner) {
        BlockBreakEvent ev = new BlockBreakEvent(blk, owner);
        ev.setDropItems(false);
        ev.setExpToDrop(0);
        callWorkerEvent(ev);
        return !ev.isCancelled();
    }

    private void callWorkerEvent(Event event) {
        boolean previous = workerAction;
        workerAction = true;
        try {
            Bukkit.getPluginManager().callEvent(event);
        } finally {
            workerAction = previous;
        }
    }

    private static List<ItemStack> miningDrops(Block blk, ItemStack tool, Player owner) {
        List<ItemStack> drops = new ArrayList<>(blk.getDrops(tool, owner));
        if (drops.isEmpty() && isGlass(blk.getType())) drops.add(new ItemStack(blk.getType()));
        return drops;
    }

    private static void playMiningBreak(Block blk, BlockData data) {
        World world = blk.getWorld();
        world.spawnParticle(Particle.BLOCK, blk.getLocation().add(0.5, 0.5, 0.5), 24, 0.25, 0.25, 0.25, 0, data);
        world.playSound(blk.getLocation(), data.getSoundGroup().getBreakSound(), 1f, 0.8f);
    }

    /**
     * 방식에 맞는 다음 칸 : 잡티·불 = 그냥 가장 가까운 것.
     * 구리(아래부터)·나머지(위부터) = 거리² + 층 차이 × LAYER_WEIGHT 가 가장 작은 것
     * → 기본은 층 순서지만, 바로 옆 칸이 있으면 멀리 있는 같은 층보다 먼저 캠 (자꾸 막히는 것 방지)
     */
    private static DigStep takeNext(Mannequin m, List<DigStep> list, int mode) {
        if (list.isEmpty()) return null;
        if (mode == DM_CLEAN || mode == DM_FIRE) return takeNearest(m, list);
        boolean bottom = mode == DM_BOTTOM;
        int y = bottom ? Integer.MAX_VALUE : Integer.MIN_VALUE;
        for (DigStep d : list) y = bottom ? Math.min(y, d.y()) : Math.max(y, d.y());
        Vector at = m.getLocation().toVector().add(new Vector(0, 1, 0));
        int best = 0;
        double bestScore = Double.MAX_VALUE;
        for (int i = 0; i < list.size(); i++) {
            DigStep d = list.get(i);
            double dx = d.x() + 0.5 - at.getX(), dy = d.y() + 0.5 - at.getY(), dz = d.z() + 0.5 - at.getZ();
            double score = dx * dx + dy * dy + dz * dz + Math.abs(d.y() - y) * LAYER_WEIGHT;
            if (score < bestScore) {
                bestScore = score;
                best = i;
            }
        }
        DigStep pick = list.get(best);
        list.set(best, list.get(list.size() - 1));
        list.remove(list.size() - 1);
        return pick;
    }

    /** 남은 목록에서 마네킹과 가장 가까운 칸을 꺼냄 */
    private static DigStep takeNearest(Mannequin m, List<DigStep> list) {
        if (list.isEmpty()) return null;
        Vector at = m.getLocation().toVector().add(new Vector(0, 1, 0));
        int best = 0;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < list.size(); i++) {
            DigStep d = list.get(i);
            double dx = d.x() + 0.5 - at.getX(), dy = d.y() + 0.5 - at.getY(), dz = d.z() + 0.5 - at.getZ();
            double dist = dx * dx + dy * dy + dz * dz;
            if (dist < bestD) {
                bestD = dist;
                best = i;
            }
        }
        DigStep pick = list.get(best);
        list.set(best, list.get(list.size() - 1));
        list.remove(list.size() - 1);
        return pick;
    }

    /** 블록 옆 빈칸 중 서 있을 곳 (위 → 옆 순서). 없으면 블록 위 */
    private static Vector standSpot(World w, DigStep d) {
        int[][] offs = {{0, 1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -2, 0}};
        for (int[] o : offs) {
            Block b = w.getBlockAt(d.x() + o[0], d.y() + o[1], d.z() + o[2]);
            Block head = b.getRelative(0, 1, 0);
            if (b.isPassable() && head.isPassable()) return new Vector(b.getX() + 0.5, b.getY(), b.getZ() + 0.5);
        }
        return new Vector(d.x() + 0.5, d.y() + 1, d.z() + 0.5);
    }

    /** 유리·색유리·유리판 (원래는 섬세한 손길 없이는 안 나오지만 빌더는 그대로 회수) */
    private static boolean isGlass(Material m) {
        return m.name().contains("GLASS") && m.isItem();
    }

    /** 실제 캐는 시간 (틱) */
    private static int breakTicks(Block blk, ItemStack tool) {
        float hardness = blk.getType().getHardness();
        if (hardness <= 0) return 1;
        ItemStack t = tool == null ? new ItemStack(Material.AIR) : tool;
        float speed = Math.max(0.1f, blk.getDestroySpeed(t, true));
        boolean harvest = isGlass(blk.getType()) || !blk.getDrops(t).isEmpty();
        double perTick = speed / hardness / (harvest ? 30.0 : 100.0);
        return (int) Math.max(1, Math.min(600, Math.ceil(1.0 / perTick)));
    }

    // =========================================================================
    // 건축모드
    // =========================================================================

    private void clickBuild(Player p, State s) {
        Sel sel = s.sel;
        switch (sel.phase) {
            case INSTALL -> {                                       // 기준 블록 (누른 면 바깥 칸부터 놓임)
                int[] hit = pickBlock(p, true);
                if (hit == null) return;
                sel.a = hit;
                sel.cellsKey = null;
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.4f);
            }
            case FIRST, SECOND -> {
                Location eye = p.getEyeLocation();
                RayTraceResult r = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), PICK_RANGE.d(), FluidCollisionMode.NEVER, true);
                if (r == null || r.getHitBlock() == null || r.getHitBlockFace() == null) return;
                org.bukkit.block.BlockFace face = r.getHitBlockFace();
                Block b = picksExistingBlock(p, sel) ? r.getHitBlock() : r.getHitBlock().getRelative(face);
                sel.a = new int[]{b.getX(), b.getY(), b.getZ()};    // (다시 누르면 첫 지점 다시 지정)
                // 윗면·아랫면 = 바닥 판 (y 고정), 옆면 = 벽 판 (그 면 방향 축 고정)
                if (face.getModY() != 0) {
                    sel.fixedAxis = 1;
                    sel.normalSign = face.getModY();
                } else if (face.getModX() != 0) {
                    sel.fixedAxis = 0;
                    sel.normalSign = face.getModX();
                } else {
                    sel.fixedAxis = 2;
                    sel.normalSign = face.getModZ();
                }
                sel.c = sel.a.clone();
                sel.extent = 0;
                sel.phase = BuildPhase.SECOND;
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.4f);
            }
            default -> {                                            // 각진 정도 확정·시작 확인은 Q
            }
        }
    }

    private static boolean picksExistingBlock(Player p, Sel sel) {
        return sel.record || sel.replaceMode || sel.breakAndPlace || sel.shovel != ShovelMode.OFF
                || p.getInventory().getItemInMainHand().getType() == Material.SNOWBALL;
    }

    /**
     * 둘째 지점 : 첫 지점을 꼭짓점으로, 내가 있는 쪽 사분면을 감싸는 판 3개 (바닥 1 + 벽 2) 중
     * 시선이 먼저 닿는 판 위의 점. → 바닥·벽 어느 쪽이든 바라보는 판으로 지정 가능.
     * 판은 첫 지점에서 내가 있는 쪽 사분면으로만 늘어남 (다른 사분면 침범 X). 홀드 길이는 나머지 축의 내 쪽으로.
     */ 
    private int[] currentSecond(Player p, Sel sel) {
        Location eye = p.getEyeLocation();
        Vector o = eye.toVector(), d = eye.getDirection();
        double[] ov = {o.getX(), o.getY(), o.getZ()}, dv = {d.getX(), d.getY(), d.getZ()};
        double[] center = {sel.a[0] + 0.5, sel.a[1] + 0.5, sel.a[2] + 0.5};
        int[] side = new int[3];
        for (int i = 0; i < 3; i++) side[i] = ov[i] - center[i] >= 0 ? 1 : -1;     // 내가 있는 쪽

        int bestAxis = -1;
        double bestT = Double.MAX_VALUE;
        double[] bestQ = null;
        for (int ax = 0; ax < 3; ax++) {
            if (Math.abs(dv[ax]) < 1e-4) continue;
            double t = (center[ax] - ov[ax]) / dv[ax];
            if (t <= 0 || t > PICK_RANGE.d()) continue;
            double[] q = {ov[0] + dv[0] * t, ov[1] + dv[1] * t, ov[2] + dv[2] * t};
            boolean inside = true;                                   // 나머지 두 축이 내 쪽 사분면 안인지
            for (int i = 0; i < 3; i++) {
                if (i != ax && (q[i] - center[i]) * side[i] < -0.5) inside = false;
            }
            if (inside && t < bestT) {
                bestT = t;
                bestAxis = ax;
                bestQ = q;
            }
        }
        if (bestAxis < 0) return sel.c != null ? sel.c.clone() : sel.a.clone();   // 어느 판도 안 보이면 그대로
        sel.fixedAxis = bestAxis;
        sel.normalSign = side[bestAxis];
        int[] c = new int[3];
        for (int i = 0; i < 3; i++) c[i] = (int) Math.floor(bestQ[i]);
        c[bestAxis] = sel.a[bestAxis];
        for (int i = 0; i < 3; i++) {
            if (i != bestAxis && (c[i] - sel.a[i]) * side[i] < 0) c[i] = sel.a[i];
        }
        return c;
    }

    /** 지금 미리보기 상자 [min, max] */
    private int[][] buildBox(Sel sel) {
        if (sel.a == null) return null;
        int[] c = sel.c;
        if (c == null) return null;
        int[] far = c.clone();
        far[sel.fixedAxis] = sel.a[sel.fixedAxis] + sel.extent;
        return new int[][]{min(sel.a, far), max(sel.a, far)};
    }

    private void tickBuildSelection(Player p, State s, Sel sel) {
        AbilityManager m = plugin.getAbilityManager();
        if (sel.install != null) {
            tickInstall(p, s, sel);
            return;
        }
        if (sel.phase == BuildPhase.SECOND) {
            sel.c = currentSecond(p, sel);
        } else if (sel.phase == BuildPhase.HOLD) {
            if (m.isHoldingRightClick(p)) {
                sel.holdMisses = 0;
                Integer e = aimedExtent(p, sel);
                if (e != null) sel.extent = clampExtent(e);
                if (sel.extent * sel.normalSign < 0) sel.extent = 0;   // 누른 면 쪽(내 쪽)으로만
            } else if (++sel.holdMisses >= 2) {                      // 뗌 → 확정
                if (sel.record) {                                   // 지형 기록 : 재료 없이 (원기둥 각 · 두께는 그대로 물음)
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
                    if (sel.shape.cylinder()) sel.phase = BuildPhase.SIDES;
                    else afterShapeConfirmed(p, s);
                    return;                                         // (다음 틱에 미리보기 갱신)
                }
                sel.material = heldBlock(p, sel.shovel);
                sel.shovelStartSlot = p.getInventory().getHeldItemSlot();
                sel.placeData = placeDataOf(sel.material, sel.shovel);
                sel.dirVariants = null;
                sel.dirIndex = 0;
                if (sel.material == null) {
                    m.flashError(p, sel.shovel == ShovelMode.OFF
                            ? "재료로 쓸 아이템을 손에 들어주세요 (물·용암 X)" : "흙을 바꿀 삽을 손에 들어주세요");
                    sel.phase = BuildPhase.SECOND;
                    return;
                }
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
                if (sel.shape.cylinder()) {
                    sel.phase = BuildPhase.SIDES;
                } else {
                    afterShapeConfirmed(p, s);                      // (단계가 바뀌므로 다시 불리지 않음)
                    return;
                }
            }
        }
        if (!sel.record && (sel.phase == BuildPhase.SECOND || sel.phase == BuildPhase.HOLD)) {
            Material mat = heldBlock(p, sel.shovel);
            if (mat != sel.material) {
                sel.material = mat;
                sel.placeData = placeDataOf(mat, sel.shovel);
                sel.dirVariants = null;
                sel.dirIndex = 0;
            }
        }
        if (sel.phase == BuildPhase.SIDES) HotbarWheel.restoreIfIdle(p);
        if (sel.c != null) {
            String key = sel.shape + "|" + java.util.Arrays.toString(sel.a) + java.util.Arrays.toString(sel.c) + "|" + sel.fixedAxis
                    + "|" + sel.extent + "|" + sel.thickness + "|" + sel.sidesIndex + "|" + sel.material
                    + "|" + sel.replaceTarget + "|" + sel.rotation + "|" + (sel.ticks / 20);
            if (!key.equals(sel.cellsKey)) {
                sel.cellsKey = key;
                updatePreview(p, sel);                              // 실제로 놓을 칸만 한 칸씩
            }
        }
    }

    /**
     * 홀드 중 길이 : 둘째 지점에서 고정 축 방향으로 뻗은 선 위에서, 내 시선과 가장 가까운 곳.
     * (마우스를 움직인 각도로 세면 멀리 있을 때 조금만 움직여도 확 길어졌음)
     */
    private static Integer aimedExtent(Player p, Sel sel) {
        int ax = sel.fixedAxis;
        Vector u = new Vector(ax == 0 ? 1 : 0, ax == 1 ? 1 : 0, ax == 2 ? 1 : 0);
        Vector p0 = new Vector(sel.c[0] + 0.5, sel.c[1] + 0.5, sel.c[2] + 0.5);
        Location eye = p.getEyeLocation();
        Vector o = eye.toVector(), d = eye.getDirection().normalize();
        Vector w0 = p0.clone().subtract(o);
        double b = u.dot(d), dd = u.dot(w0), e = d.dot(w0);
        double denom = 1 - b * b;
        if (denom < 1e-3) return null;                          // 축을 정면으로 보고 있음 → 그대로
        double sParam = (b * e - dd) / denom;
        return (int) Math.round(sParam);
    }

    private static int clampExtent(int e) {
        return Math.max(-MAX_EXTENT, Math.min(MAX_EXTENT, e));
    }

    /** 원기둥 각 확정 / 사각형·구 확정 뒤 : 두께가 필요하면 채팅으로, 아니면 바로 시작 */
    private void afterShapeConfirmed(Player p, State s) {
        Sel sel = s.sel;
        if (sel.shape.needsThickness) {
            sel.phase = BuildPhase.THICKNESS;
            p.sendMessage(Component.text("벽 두께를 숫자로 채팅에 입력하세요. (F = 지점 다시 지정)", NamedTextColor.AQUA));
            return;
        }
        proceed(p, s);
    }

    /** 모양·두께가 정해진 뒤 : 교체 모드면 바꿀 블록 목록, 아니면 시작 확인 */
    private void proceed(Player p, State s) {
        Sel sel = s.sel;
        if (sel.record) {                                       // 지형 기록 : Q 로 저장할 칸 고르기
            sel.phase = BuildPhase.CONFIRM;
            sel.recordKey = null;
            sel.buildError = recordProblem(p, sel);
            if (sel.buildError != null) plugin.getAbilityManager().flashError(p, sel.buildError);
            return;
        }
        if (needsReplaceTarget(sel)) {
            openTargets(p, s);
            return;
        }
        askConfirm(p, s);
    }

    private static boolean needsReplaceTarget(Sel sel) {
        return sel.rules().replace() && sel.placeData != null && sel.replaceTarget == null;
    }

    /** 재료·크기 확인 → Q 로 시작, F 로 다시 지정 */
    private void askConfirm(Player p, State s) {
        Sel sel = s.sel;
        sel.buildError = buildProblem(p, s, buildCells(sel));
        if (sel.buildError != null) {
            plugin.getAbilityManager().flashError(p, sel.buildError);
            boolean retryThickness = sel.phase == BuildPhase.THICKNESS;
            p.sendMessage(Component.text("" + sel.buildError
                    + (retryThickness ? " 숫자를 다시 입력하거나 F키로 다시 지정해주세요." : ""), NamedTextColor.RED));
            if (retryThickness) return;
        }
        sel.phase = BuildPhase.CONFIRM;
    }

    /** 지을 수 없는 이유 (없으면 null) */
    private String buildProblem(Player p, State s, List<int[]> cells) {
        Sel sel = s.sel;
        int[][] box = buildBox(sel);
        if (box == null) return "지점이 없습니다.";
        long volume = (long) (box[1][0] - box[0][0] + 1) * (box[1][1] - box[0][1] + 1) * (box[1][2] - box[0][2] + 1);
        if (volume > buildMax(sel)) return "영역이 너무 큽니다.";
        sel.needed = cells.size();
        if (needsReplaceTarget(sel)) return "바꿀 블록을 먼저 골라주세요.";
        if (cells.isEmpty()) return "작업할 칸이 없습니다.";
        if (sel.shovel != ShovelMode.OFF) {
            return findShovel(p, s, sel.material, sel.shovelStartSlot) == null ? shovelShortage(sel.material) : null;
        }
        if (sel.ignoreShortage) return null;
        int have = count(p, s, sel.material);
        if (cells.size() > have) return KoreanNames.of(sel.material) + " 재료가 부족합니다 (" + cells.size() + " 필요 / " + have + " 보유).";
        return null;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || s.sel == null || !s.sel.build) return;
        if (s.sel.phase == BuildPhase.RECORD_NAME) {
            event.setCancelled(true);
            String name = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (s.sel == null || s.sel.phase != BuildPhase.RECORD_NAME) return;
                saveTerrain(p, s, name);
            });
            return;
        }
        if (s.sel.phase != BuildPhase.THICKNESS) return;
        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (s.sel == null || s.sel.phase != BuildPhase.THICKNESS) return;
            int t;
            try {
                t = Integer.parseInt(text);
            } catch (NumberFormatException e) {
                p.sendMessage(Component.text("숫자만 입력해주세요.", NamedTextColor.RED));
                return;
            }
            if (t < 1 || t > 32) {
                p.sendMessage(Component.text("두께는 1 ~ 32 로 입력해주세요.", NamedTextColor.RED));
                return;
            }
            s.sel.thickness = t;
            s.sel.cellsKey = null;
            proceed(p, s);
        });
    }

    // =========================================================================
    // 순찰 · 어부바 (2026-12-08) — 나는 제자리, 유체 이탈한 내가 움직인 길을 기록
    // =========================================================================

    private static final double LOOK_RANGE = 4;                // 이 안에 들어온 플레이어를 바라봄
    private static final float TURN_IDLE = 6f, TURN_MOVE = 18f; // 한 틱에 도는 최대 각도 (천천히 돌아봄 / 걸으며 방향 전환)

    /** 작업 · 순찰 · 어부바 선택 : 핫바는 그대로 두고 빈 칸에만 Q 용 버튼 */
    private Sel startPlainSelection(Player p, State s, Menu menu, Material icon, String label, NamedTextColor color) {
        if (s.picked < 0) return null;
        startSelection(p, s, true, null);                          // (핫바 원래대로)
        Sel sel = s.sel;
        if (sel == null) return null;
        sel.build = false;
        sel.fillers = true;
        sel.fillerItem = filler(label, color);
        s.menu = menu;
        refillHotbar(p, sel);
        plugin.getAbilityManager().showActionBar(p);
        return sel;
    }

    /** 빈 핫바 칸을 투명 버튼으로 (매 틱 · 작업 창을 연 동안은 X) */
    private void refillHotbar(Player p, Sel sel) {
        if (sel.fillerItem == null) return;
        Inventory top = p.getOpenInventory().getTopInventory();
        if ((top.getHolder() instanceof Holder h && h.store <= -6) || remoteUiType(top.getType())) return;
        PlayerInventory pi = p.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack cur = pi.getItem(i);
            if (cur == null || cur.getType().isAir()) pi.setItem(i, sel.fillerItem.clone());
        }
    }

    /**
     * 투명 버튼 칸 = 빈 칸 : 아이템을 놓으면 버튼은 사라지고 아이템이 들어감 (클릭 · 숫자키 · 내 인벤토리에서 Shift + 클릭).
     * 버튼 자체는 못 옮김 (아래 다른 보호 핸들러).
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onFillerClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || s.sel == null || !s.sel.fillers) return;
        PlayerInventory pi = p.getInventory();
        Inventory clicked = event.getClickedInventory();
        ItemStack cursor = event.getCursor();
        ItemStack current = event.getCurrentItem();
        // ① 커서의 아이템을 투명 버튼 칸에 놓음
        if (clicked == pi && isFiller(current) && !isEmpty(cursor) && !isButton(cursor)
                && (event.getClick() == org.bukkit.event.inventory.ClickType.LEFT || event.getClick() == org.bukkit.event.inventory.ClickType.RIGHT)) {
            event.setCancelled(true);
            int n = event.getClick() == org.bukkit.event.inventory.ClickType.RIGHT ? 1 : cursor.getAmount();
            pi.setItem(event.getSlot(), cursor.asQuantity(n));
            p.setItemOnCursor(n >= cursor.getAmount() ? null : cursor.asQuantity(cursor.getAmount() - n));
            return;
        }
        // ② 아이템 위에서 숫자키 → 그 핫바 칸이 투명 버튼이면 아이템만 옮김
        if (event.getClick() == org.bukkit.event.inventory.ClickType.NUMBER_KEY && event.getHotbarButton() >= 0) {
            int hb = event.getHotbarButton();
            if (isFiller(pi.getItem(hb)) && !isEmpty(current) && !isButton(current) && clicked != null) {
                event.setCancelled(true);
                pi.setItem(hb, current.clone());
                clicked.setItem(event.getSlot(), null);
                return;
            }
        }
        // ③ 내 인벤토리 창에서 가방 → 핫바 Shift + 클릭 (바닐라는 진짜 빈 칸에만 옮김)
        if (event.isShiftClick() && clicked == pi && event.getSlot() >= 9 && event.getSlot() < 36 && !isEmpty(current) && !isButton(current)
                && event.getView().getTopInventory().getType() == org.bukkit.event.inventory.InventoryType.CRAFTING) {
            event.setCancelled(true);
            ItemStack left = current.clone();
            for (int pass = 0; pass < 2 && left.getAmount() > 0; pass++) {
                for (int i = 0; i < 9 && left.getAmount() > 0; i++) {
                    ItemStack h = pi.getItem(i);
                    if (pass == 0) {
                        if (h == null || !h.isSimilar(left)) continue;
                        int n = Math.min(h.getMaxStackSize() - h.getAmount(), left.getAmount());
                        if (n <= 0) continue;
                        h.setAmount(h.getAmount() + n);
                        left.setAmount(left.getAmount() - n);
                    } else if (h == null || h.getType().isAir() || isFiller(h)) {
                        int n = Math.min(left.getMaxStackSize(), left.getAmount());
                        pi.setItem(i, left.asQuantity(n));
                        left.setAmount(left.getAmount() - n);
                    }
                }
            }
            pi.setItem(event.getSlot(), left.getAmount() > 0 ? left : null);
        }
    }

    private void clearFillers(Player p) {
        for (int i = 0; i < 9; i++) if (isButton(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);
    }

    private void startRoute(Player p, State s, int route) {
        Sel sel = startPlainSelection(p, s, Menu.POINT_ROUTE, route == 5 ? Material.SPYGLASS : Material.SADDLE,
                route == 5 ? "순찰" : "어부바", NamedTextColor.AQUA);
        if (sel == null) return;
        sel.route = route;
        plugin.getAbilityManager().flash(p, Component.text(route == 5
                ? "움직이기 시작하면 5초 동안 길을 기록해요"
                : "좌클릭 - 출발 지점, 움직이면 길 기록 (최대 10초)", NamedTextColor.AQUA), 2.0);
    }

    private static void resetRoute(Sel sel) {
        sel.routePath.clear();
        sel.recording = false;
        sel.routeDone = false;
        sel.recTicks = 0;
    }

    private void tickRoute(Player p, State s, Sel sel) {
        Vector at = p.getLocation().toVector();
        if (sel.route == 5) {
            if (!sel.recording) {
                if (at.distanceSquared(sel.anchor.toVector()) < 0.25) return;   // 움직이기 시작하면 기록
                sel.recording = true;
                sel.recTicks = 0;
                sel.routePath.add(sel.anchor.toVector());
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.4f);
            }
            sel.recTicks++;
            if (at.distanceSquared(sel.routePath.get(sel.routePath.size() - 1)) >= 0.04) sel.routePath.add(at);
            if (sel.recTicks >= PATROL_REC_TICKS.i()) startPatrol(p, s);
            return;
        }
        if (!sel.recording) return;
        sel.recTicks++;
        if (at.distanceSquared(sel.routePath.get(sel.routePath.size() - 1)) >= 0.04) sel.routePath.add(at);   // 날던 길 그대로
        if (sel.recTicks >= CARRY_REC_TICKS.i()) {
            sel.recording = false;
            sel.routeDone = true;
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
        }
    }

    private void clickRoute(Player p, State s) {
        Sel sel = s.sel;
        if (sel.route != 6 || sel.routeDone) return;
        int[] hit = pickBlock(p, true);
        if (!sel.recording) {                                       // 1지점
            if (hit == null) return;
            sel.routePath.clear();
            sel.routePath.add(new Vector(hit[0] + 0.5, hit[1], hit[2] + 0.5));
            sel.recording = true;
            sel.recTicks = 0;
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.4f);
            return;
        }
        if (hit != null) sel.routePath.add(new Vector(hit[0] + 0.5, hit[1], hit[2] + 0.5));   // 2지점 = 조기 종료
        sel.recording = false;
        sel.routeDone = true;
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
    }

    private void pressRouteQ(Player p, State s) {
        Sel sel = s.sel;
        AbilityManager m = plugin.getAbilityManager();
        if (sel.routePath.size() < 2) {
            m.flashError(p, sel.route == 5 ? "먼저 움직여서 길을 기록해주세요" : "좌클릭으로 출발 지점을 정하고 움직여서 길을 기록해주세요");
            return;
        }
        if (sel.route == 5) startPatrol(p, s);
        else startCarry(p, s);
    }

    private Worker routeWorker(Player p, State s, Kind kind) {
        Sel sel = s.sel;
        Worker w = new Worker();
        w.kind = kind;
        w.route = new ArrayList<>(sel.routePath);
        w.routePos = w.route.get(0).clone();
        w.routeIndex = 1;
        int slot = sel.worker;
        exitMenu(p, s);
        Location at = w.routePos.toLocation(p.getWorld());
        at.setYaw(yawToward(w.routePos, w.route.get(1)));
        at.setPitch(0);
        w.body = spawnWorker(p, slot, at);
        s.workers[slot] = w;
        return w;
    }

    private void startPatrol(Player p, State s) {
        int slot = s.sel.worker;
        Worker w = routeWorker(p, s, Kind.PATROL);
        startWorkerTask(p, s, slot, w);
        p.sendMessage(Component.text("" + (slot + 1) + "번 마네킹이 순찰을 시작해요.", NamedTextColor.GREEN));
    }

    /** 경로를 따라 speed 만큼 나아감. 끝에 닿으면 true */
    private static boolean advanceRoute(Worker w, double speed) {
        double left = speed;
        while (left > 1e-9 && w.routeIndex < w.route.size()) {
            Vector target = w.route.get(w.routeIndex);
            double d = w.routePos.distance(target);
            if (d <= left) {
                w.routePos = target.clone();
                left -= d;
                w.routeIndex++;
            } else {
                w.routePos.add(target.clone().subtract(w.routePos).multiply(left / d));
                left = 0;
            }
        }
        return w.routeIndex >= w.route.size();
    }

    private static float yawToward(Vector from, Vector to) {
        Vector d = to.clone().subtract(from);
        return (float) Math.toDegrees(Math.atan2(-d.getX(), d.getZ()));
    }

    /** cur 에서 target 쪽으로 최대 step 도 만큼 (짧은 쪽으로) */
    private static float turn(float cur, float target, float step) {
        float diff = ((target - cur) % 360 + 540) % 360 - 180;
        if (Math.abs(diff) <= step) return target;
        return cur + Math.signum(diff) * step;
    }

    /** 몸을 천천히 돌려 target (눈높이 기준) 을 봄 */
    private static void lookSlowly(Mannequin m, Vector target, float step) {
        Location l = m.getLocation();
        Vector d = target.clone().subtract(l.toVector().add(new Vector(0, 1.5, 0)));
        if (d.lengthSquared() < 1e-6) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-d.getX(), d.getZ()));
        float pitch = (float) Math.toDegrees(-Math.atan2(d.getY(), Math.sqrt(d.getX() * d.getX() + d.getZ() * d.getZ())));
        m.setRotation(turn(l.getYaw(), yaw, step), turn(l.getPitch(), pitch, step));
    }

    /** 4m 안 가장 가까운 플레이어 (관전자 X) */
    private static Player nearbyPlayer(Mannequin m) {
        Player best = null;
        double bd = LOOK_RANGE * LOOK_RANGE;
        for (Player o : m.getWorld().getPlayers()) {
            if (o.getGameMode() == GameMode.SPECTATOR || o.isInvisible()) continue;
            double d = o.getLocation().distanceSquared(m.getLocation());
            if (d <= bd) {
                bd = d;
                best = o;
            }
        }
        return best;
    }

    /** 기다리는 동안 : 근처 사람이 있으면 그쪽을 천천히 돌아봄 (없으면 rest 쪽) */
    private static void idleLook(Mannequin m, Vector rest) {
        Player o = nearbyPlayer(m);
        if (o != null) lookSlowly(m, o.getEyeLocation().toVector(), TURN_IDLE);
        else if (rest != null) lookSlowly(m, rest, TURN_IDLE);
    }

    /** 걸으며 이동 : 방향은 부드럽게 꺾음 */
    private static void glideTo(Mannequin m, Vector pos) {
        Location cur = m.getLocation();
        Location to = pos.toLocation(cur.getWorld());
        float yaw = cur.getYaw();
        if (pos.clone().subtract(cur.toVector()).setY(0).lengthSquared() > 1e-4) yaw = turn(yaw, yawToward(cur.toVector(), pos), TURN_MOVE);
        to.setYaw(yaw);
        to.setPitch(turn(cur.getPitch(), 0, TURN_MOVE));
        m.teleport(to);
    }

    /** 반격하느라 길에서 벗어났으면 먼저 길로 돌아감 (돌아가는 중이면 true) */
    private static boolean backOnRoute(Mannequin m, Worker w) {
        if (m.getLocation().toVector().distanceSquared(w.routePos) <= 1.0) return false;
        if (m.getLocation().toVector().distanceSquared(w.routePos) > 48 * 48) {
            m.teleport(w.routePos.toLocation(m.getWorld()));
            return false;
        }
        holdItem(m, null);
        moveSmart(m, w, w.routePos);
        return true;
    }

    private void tickPatrol(Player owner, State s, int slot, Worker w) {
        Mannequin m = w.body;
        if (backOnRoute(m, w)) return;
        boolean end = advanceRoute(w, MOVE_SPEED.d() * w.speedMul);
        glideTo(m, w.routePos);
        if (w.ticks % 10 == 0) {                                    // 보이는 다른 플레이어 · 몹 발광
            Location eye = m.getEyeLocation();
            for (Entity e : m.getWorld().getNearbyEntities(eye, PATROL_SIGHT.d(), PATROL_SIGHT.d(), PATROL_SIGHT.d())) {
                if (!(e instanceof LivingEntity le) || e == m || isWorker(e) || !AbilityUtil.canHit(owner, e)) continue;
                if (le.getEyeLocation().distanceSquared(eye) > PATROL_SIGHT.d() * PATROL_SIGHT.d() || !m.hasLineOfSight(le)) continue;
                le.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, PATROL_GLOW_TICKS.i(), 0, false, false, false));
            }
        }
        if (end || w.ticks >= PATROL_MAX_TICKS.i()) {
            owner.sendMessage(Component.text((slot + 1) + "번 마네킹이 순찰을 마쳤어요.", NamedTextColor.GREEN));
            finishWorker(owner, s, slot, true);
        }
    }

    // ----- 어부바 -----

    private void startCarry(Player p, State s) {
        int slot = s.sel.worker;
        Worker w = routeWorker(p, s, Kind.CARRY);
        startWorkerTask(p, s, slot, w);
        p.sendMessage(Component.text("" + (slot + 1) + "번 마네킹이 출발 지점에서 기다려요. 마네킹을 우클릭하면 업어서 데려다줘요.", NamedTextColor.GREEN));
    }

    /** 등 위치 (업힌 사람이 앉는 곳) */
    private static Location backSeat(Mannequin m) {
        Location l = m.getLocation();
        Vector back = l.getDirection().setY(0);
        if (back.lengthSquared() < 1e-6) back = new Vector(0, 0, 1);
        back.normalize().multiply(-0.35);
        Location at = l.clone().add(back).add(0, CARRY_SEAT_Y, 0);
        at.setPitch(0);
        return at;
    }

    private static final double CARRY_SEAT_Y = 0.75;           // — 임의로 정한 값 (게임에서 보고 맞출 것)

    @EventHandler(ignoreCancelled = true)
    public void onWorkerRightClick(org.bukkit.event.player.PlayerInteractEntityEvent event) {
        if (!isWorker(event.getRightClicked())) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player rider = event.getPlayer();
        for (State st : states.values()) {
            for (Worker w : st.workers) {
                if (w == null || w.body != event.getRightClicked() || w.kind != Kind.CARRY) continue;
                if (w.seat != null && w.seat.isValid() && !w.seat.getPassengers().isEmpty()) return;   // 이미 누가 업혀 있음
                if (rider.isInsideVehicle()) return;
                if (w.seat == null || !w.seat.isValid()) {
                    w.seat = w.body.getWorld().spawn(backSeat(w.body), org.bukkit.entity.ItemDisplay.class, d -> {
                        d.setPersistent(false);
                        d.setTeleportDuration(2);
                    });
                }
                w.seat.addPassenger(rider);
                w.body.swingMainHand();
                rider.getWorld().playSound(rider.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.4f, 1.6f);
                return;
            }
        }
    }

    private void tickCarry(Player owner, State s, int slot, Worker w) {
        Mannequin m = w.body;
        boolean ridden = w.seat != null && w.seat.isValid() && !w.seat.getPassengers().isEmpty();
        if (!ridden) {
            if (guard(owner, s, w)) return;
            if (backOnRoute(m, w)) return;
            idleLook(m, null);
            if (w.seat != null && w.seat.isValid()) w.seat.teleport(backSeat(m));
            if (++w.idleTicks >= CARRY_WAIT_TICKS.i()) {
                owner.sendMessage(Component.text((slot + 1) + "번 마네킹 : 아무도 업히지 않아서 돌아가요.", NamedTextColor.GRAY));
                finishWorker(owner, s, slot, true);
            }
            return;
        }
        w.idleTicks = 0;
        boolean end = advanceRoute(w, CARRY_SPEED.d() * Math.max(1, w.speedMul));
        glideTo(m, w.routePos);
        w.seat.teleport(backSeat(m));
        if (end) {
            for (Entity rider : w.seat.getPassengers()) {
                w.seat.removePassenger(rider);
                rider.teleport(m.getLocation().add(m.getLocation().getDirection().setY(0).normalize().multiply(-1.0)));
            }
            owner.sendMessage(Component.text((slot + 1) + "번 마네킹이 업고 가서 내려줬어요.", NamedTextColor.GREEN));
            finishWorker(owner, s, slot, true);
        }
    }

    private static void removeSeat(Worker w) {
        if (w.seat == null) return;
        if (w.seat.isValid()) {
            w.seat.eject();
            w.seat.remove();
        }
        w.seat = null;
    }

    // =========================================================================
    // 일하는 마네킹 공통 : 위험 피하기 · 위협하는 몹 반격
    // =========================================================================

    private static final double THREAT_NEAR = 4, THREAT_FAR = 12;   // — 임의로 정한 값

    private static boolean hazard(Block b) {
        Material t = b.getType();
        return t == Material.FIRE || t == Material.SOUL_FIRE || t == Material.LAVA || t == Material.MAGMA_BLOCK
                || ((t == Material.CAMPFIRE || t == Material.SOUL_CAMPFIRE) && b.getBlockData() instanceof org.bukkit.block.data.Lightable l && l.isLit());
    }

    private static boolean dangerousAt(World w, int x, int y, int z) {
        return hazard(w.getBlockAt(x, y, z)) || hazard(w.getBlockAt(x, y + 1, z)) || hazard(w.getBlockAt(x, y - 1, z));
    }

    /**
     * 위험하면 피하고, 위협하는 몹이 있으면 마네킹 인벤토리 무기로 반격. 이번 틱을 써 버렸으면 true.
     * (불 · 용암이 발밑 · 몸에 닿으면 3칸 안의 안전한 칸으로 / 적대 몹이 4m 안 또는 나를 노리면 싸움)
     */
    private boolean guard(Player owner, State s, Worker w) {
        Mannequin m = w.body;
        World world = m.getWorld();
        int[] c = cell(m.getLocation());
        if (w.evade != null) {
            if (flyTo(m, w, w.evade)) w.evade = null;
            return true;
        }
        if (dangerousAt(world, c[0], c[1], c[2])) {
            int[] best = null;
            double bd = Double.MAX_VALUE;
            for (int dx = -3; dx <= 3; dx++)
                for (int dy = -1; dy <= 2; dy++)
                    for (int dz = -3; dz <= 3; dz++) {
                        int x = c[0] + dx, y = c[1] + dy, z = c[2] + dz;
                        if (!BuilderWork.standable(world, x, y, z) || dangerousAt(world, x, y, z)) continue;
                        double d = dx * dx + dy * dy * 2 + dz * dz;
                        if (d < bd) {
                            bd = d;
                            best = new int[]{x, y, z};
                        }
                    }
            if (best != null) {
                w.evade = best;
                w.path = null;
                world.playSound(m.getLocation(), Sound.ENTITY_PLAYER_HURT_ON_FIRE, 0.4f, 1.4f);
                return true;
            }
        }
        if (w.threat != null && (!w.threat.isValid() || w.threat.isDead()
                || w.threat.getLocation().distanceSquared(m.getLocation()) > THREAT_FAR * THREAT_FAR)) {
            w.threat = null;
            holdItem(m, null);
        }
        if (w.threat == null && w.ticks % 10 == 0) {
            for (Entity e : world.getNearbyEntities(m.getLocation(), THREAT_FAR, THREAT_FAR / 2, THREAT_FAR)) {
                if (!(e instanceof org.bukkit.entity.Mob mob) || !(e instanceof org.bukkit.entity.Enemy) || mob.isDead()) continue;
                if (!AbilityUtil.canHit(owner, e)) continue;
                boolean near = e.getLocation().distanceSquared(m.getLocation()) <= THREAT_NEAR * THREAT_NEAR;
                if ((near || mob.getTarget() == m) && m.hasLineOfSight(mob)) {
                    w.threat = mob;
                    break;
                }
            }
        }
        if (w.threat == null) return false;
        fight(owner, s, w, w.threat, false);
        return true;
    }

    /** 마네킹 인벤토리 무기로 target 을 때림 (멀면 걸어감, warp = 멀면 순간이동) */
    private void fight(Player owner, State s, Worker w, LivingEntity target, boolean warp) {
        Mannequin m = w.body;
        World world = m.getWorld();
        int weapon = attackWeapon(owner, s);
        ItemStack hand = weapon >= 0 ? s.tools.getItem(weapon) : null;
        holdItem(m, hand);
        double reach = workerReach(owner);
        double dist = target.getWorld().equals(world)
                ? AbilityUtil.distanceToBody(m.getLocation().toVector().add(new Vector(0, 1.5, 0)), target) : Double.MAX_VALUE;
        if (dist > reach && warp) {                              // 멀리서 때림 → 대상 바로 앞으로 순간이동
            Location t = target.getLocation();
            Vector dir = m.getLocation().toVector().subtract(t.toVector()).setY(0);
            if (!t.getWorld().equals(world) || dir.lengthSquared() < 1e-6) dir = t.getDirection().setY(0);
            if (dir.lengthSquared() < 1e-6) dir = new Vector(1, 0, 0);
            Location to = t.clone().add(dir.normalize().multiply(Math.min(1.5, reach * 0.6)));
            if (!BuilderWork.standable(t.getWorld(), to.getBlockX(), to.getBlockY(), to.getBlockZ())) to = t.clone();
            Vector look = t.toVector().subtract(to.toVector());
            to.setYaw((float) Math.toDegrees(Math.atan2(-look.getX(), look.getZ())));
            to.setPitch(0);
            world.spawnParticle(Particle.PORTAL, m.getLocation().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.2);
            m.teleport(to);
            to.getWorld().playSound(to, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.2f);
            w.path = null;
            w.avengeRanged = false;
            return;
        }
        face(m, target.getEyeLocation().toVector());
        if (dist > reach) {
            moveSmart(m, w, target.getLocation().toVector());
            w.path = null;
            return;
        }
        if (w.cooldown > 0) {
            w.cooldown--;
            return;
        }
        w.cooldown = attackInterval(owner, hand);
        m.swingMainHand();
        target.setNoDamageTicks(0);
        workerHit(target, workerDamage(owner, hand, target) * firstHit(owner, w), owner, hand);
        hitEnchants(m, target, hand);
        world.playSound(m.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.8f, 1f);
        if (target instanceof org.bukkit.entity.Mob mob) mob.setTarget(m);
        if (weapon >= 0) wearTool(owner, s, weapon);
    }


    /** 맞으면 반격 (모든 모드 공통, 어부바로 업고 가는 중은 X). 이번 틱을 써 버렸으면 true */
    private boolean retaliate(Player owner, State s, Worker w) {
        LivingEntity a = w.avenger;
        if (a == null) return false;
        if (!a.isValid() || a.isDead() || System.currentTimeMillis() > w.avengeUntil || !AbilityUtil.canHit(owner, a)
                || (a instanceof Player ap && !ap.isOnline())) {
            w.avenger = null;
            w.cooldown = 0;
            return false;
        }
        if (w.kind == Kind.CARRY && w.seat != null && w.seat.isValid() && !w.seat.getPassengers().isEmpty()) return false;
        fight(owner, s, w, a, w.avengeRanged);
        return true;
    }

    /** 마네킹이 맞음 → 때린 대상 기억 (화살 등은 쏜 대상, 멀리서 맞으면 순간이동해서 반격) */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWorkerHurt(EntityDamageByEntityEvent event) {
        if (!isWorker(event.getEntity())) return;
        Entity d = event.getDamager();
        boolean ranged = false;
        if (d instanceof Projectile proj) {
            ranged = true;
            d = proj.getShooter() instanceof Entity shooter ? shooter : null;
        } else if (d instanceof org.bukkit.entity.TNTPrimed tnt) {
            ranged = true;
            d = tnt.getSource();
        } else if (d instanceof org.bukkit.entity.AreaEffectCloud cloud) {
            ranged = true;
            d = cloud.getSource() instanceof Entity src ? src : null;
        }
        if (!(d instanceof LivingEntity attacker) || isWorker(attacker)) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            for (Worker w : en.getValue().workers) {
                if (w == null || w.body != event.getEntity()) continue;
                Player owner = Bukkit.getPlayer(en.getKey());
                if (owner == null || attacker == owner || !AbilityUtil.canHit(owner, attacker)) return;
                if (w.avenger != attacker) w.cooldown = 0;
                w.avenger = attacker;
                w.avengeUntil = System.currentTimeMillis() + AVENGE_MS.l();
                double far = attacker.getLocation().distance(w.body.getLocation());
                w.avengeRanged = ranged || far > workerReach(owner) + 1.5;
                return;
            }
        }
    }

    // =========================================================================
    // 작업모드 (2026-12-08) — 나는 제자리, 마네킹이 작업대 · 화로류 · 상자 · 모루 등에서 일하고 돌아옴.
    // 한 마네킹이 같은 종류 블록 여러 개를 한 번에 (상자류만 · 화로류만 …)
    // =========================================================================

    private static final int RECIPE_PAGE = 45;

    private static Station stationOf(Material t) {
        if (t == Material.CRAFTING_TABLE) return Station.CRAFT;
        if (BuilderWork.isFurnace(t)) return Station.FURNACE;
        if (BuilderWork.isChest(t)) return Station.CHEST;
        return switch (t) {
            case ANVIL, CHIPPED_ANVIL, DAMAGED_ANVIL -> Station.ANVIL;
            case SMITHING_TABLE -> Station.SMITHING;
            case ENCHANTING_TABLE -> Station.ENCHANT;
            case CARTOGRAPHY_TABLE -> Station.CARTOGRAPHY;
            case STONECUTTER -> Station.STONECUTTER;
            case LOOM -> Station.LOOM;
            case GRINDSTONE -> Station.GRINDSTONE;
            default -> null;
        };
    }

    private static String stationName(Station st) {
        return switch (st) {
            case CRAFT -> "작업대";
            case FURNACE -> "화로류";
            case CHEST -> "상자류";
            case ANVIL -> "모루";
            case SMITHING -> "대장장이 작업대";
            case ENCHANT -> "마법 부여대";
            case CARTOGRAPHY -> "지도 제작대";
            case STONECUTTER -> "석재 절단기";
            case LOOM -> "베틀";
            case GRINDSTONE -> "숫돌";
        };
    }

    /** 진짜 창을 원격으로 여는 작업 블록 (결과를 누르면 예약) */
    private static boolean remoteUi(Station st) {
        return st != Station.CRAFT && st != Station.FURNACE && st != Station.CHEST;
    }

    private static String taskText(WorkTask t) {
        return switch (t.station) {
            case CRAFT -> KoreanNames.of(t.recipe.getResult()) + " × " + t.recipe.getResult().getAmount() * t.crafts;
            case FURNACE -> t.fetchOnly ? "결과만 가져오기" : "구울 것 " + total(t.smelt) + "개 · 연료 " + total(t.fuel) + "개";
            case CHEST -> "넣을 것 " + total(t.reserved) + "개 · 뺄 것 " + t.removeCount + "개";
            default -> KoreanNames.of(t.result) + (t.levels > 0 ? " (레벨 " + t.levels + ")" : "");
        };
    }

    private static String tasksText(List<WorkTask> tasks) {
        if (tasks.isEmpty()) return "";
        WorkTask first = tasks.get(0);
        return stationName(first.station) + " " + tasks.size() + "곳 : " + taskText(tasks.get(tasks.size() - 1))
                + (tasks.size() > 1 ? " 외" : "");
    }

    private static int total(List<ItemStack> items) {
        int n = 0;
        for (ItemStack it : items) if (it != null) n += it.getAmount();
        return n;
    }

    /** 아직 끝나지 않은 일에 묶여 있는 것 (취소하면 돌려줌) */
    private static List<ItemStack> pending(WorkTask t) {
        List<ItemStack> out = new ArrayList<>();
        if (t.done) return out;
        out.addAll(t.smelt);
        out.addAll(t.fuel);
        out.addAll(t.reserved);
        out.addAll(t.consumed);
        if (t.alloc != null && t.taken) for (Map.Entry<Material, Integer> en : t.alloc.entrySet())
            out.addAll(BuilderWork.stacks(Map.of(new ItemStack(en.getKey()), en.getValue())));
        return out;
    }

    private void refundTask(Player p, WorkTask t) {
        deliver(p, pending(t));
        if (!t.done && t.levels > 0) p.giveExpLevels(t.levels);
        t.smelt.clear();
        t.fuel.clear();
        t.reserved.clear();
        t.consumed.clear();
        t.levels = 0;
        t.done = true;
    }

    private void refundTasks(Player p, List<WorkTask> tasks) {
        for (WorkTask t : tasks) refundTask(p, t);
        tasks.clear();
    }

    /** 마네킹이 들고 갈 것 (원래 있던 곳 = 그 작업 블록 위) */
    private static void pick(Worker w, WorkTask t, java.util.Collection<ItemStack> items) {
        Location from = t.block.getLocation().add(0.5, 1.0, 0.5);
        for (ItemStack it : new ArrayList<>(items)) {
            if (it == null || it.isEmpty()) continue;
            w.carry.add(it);
            w.carryFrom.put(it, from);
        }
    }

    private void deliver(Player p, List<ItemStack> items) {
        deliver(p, items, null);
    }

    /**
     * 가방 → (버튼이 없을 때만) 핫바 → 재료 창고 → 그래도 넣을 곳이 없으면 원래 있던 곳 (from, 없으면 내 발밑) 에 둠.
     * 능력 핫바가 켜져 있으면 핫바엔 안 넣음 (끄면 덮어써져 사라졌음)
     */
    private void deliver(Player p, List<ItemStack> items, Map<ItemStack, Location> from) {
        boolean buttons = false;
        for (int i = 0; i < 9; i++) buttons |= isButton(p.getInventory().getItem(i));
        State st = states.get(p.getUniqueId());
        if (st != null && (st.buttonsOn || st.menu != Menu.NONE)) buttons = true;
        for (ItemStack it : items) {
            if (it == null || it.isEmpty()) continue;
            ItemStack rest = addToBag(p.getInventory(), it.clone());
            if (rest == null) continue;
            java.util.Collection<ItemStack> lefts = buttons ? List.of(rest) : p.getInventory().addItem(rest).values();
            for (ItemStack left : lefts) {
                int over = storage.put(p, left);
                if (over <= 0) continue;
                Location at = from == null ? null : from.get(it);
                if (at == null || at.getWorld() == null) at = p.getLocation();
                at.getWorld().dropItemNaturally(at, left.asQuantity(over));
            }
        }
    }

    /** 재료 수 (가방 + 창고, 이름 없는 아이템) */
    private Map<Material, Integer> workPool(Player p) {
        Map<Material, Integer> pool = storage.counts(p);
        for (ItemStack it : p.getInventory().getStorageContents()) {
            if (it == null || it.isEmpty() || it.hasItemMeta()) continue;
            pool.merge(it.getType(), it.getAmount(), Integer::sum);
        }
        return pool;
    }

    /** 다른 플러그인 보호 확인 : 주인이 이 블록을 우클릭한 것처럼 물어봄 */
    private boolean mayUse(Player p, Block b) {
        PlayerInteractEvent ev = new PlayerInteractEvent(p, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK, null, b, BlockFace.UP);
        callWorkerEvent(ev);
        return ev.useInteractedBlock() != Event.Result.DENY;
    }

    private void startWork(Player p, State s) {
        Sel sel = startPlainSelection(p, s, Menu.POINT_WORK, Material.CRAFTING_TABLE, "작업", NamedTextColor.GREEN);
        if (sel != null) sel.work = true;
    }

    private void clickWork(Player p, State s) {
        Sel sel = s.sel;
        AbilityManager m = plugin.getAbilityManager();
        int[] hit = pickBlock(p, false);
        if (hit == null) return;
        Block b = p.getWorld().getBlockAt(hit[0], hit[1], hit[2]);
        Station st = stationOf(b.getType());
        if (st == null) {
            m.flashError(p, "작업할 수 있는 블록이 아닙니다 (작업대 · 화로류 · 상자류 · 모루 · 대장장이 작업대 · 마법 부여대 등)");
            return;
        }
        if (!sel.tasks.isEmpty() && sel.tasks.get(0).station != st) {
            m.flashError(p, "이 마네킹은 이미 " + stationName(sel.tasks.get(0).station) + " 작업을 맡았습니다 (F - 작업 취소)");
            return;
        }
        if (!mayUse(p, b)) {
            m.flashError(p, "이 블록을 쓸 권한이 없습니다");
            return;
        }
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.4f);
        switch (st) {
            case CRAFT -> openRecipes(p, s, b, 0);
            case CHEST -> openChestInv(p, s, b);
            case FURNACE -> clickFurnace(p, s, b);
            default -> openRemoteUi(p, s, b, st);
        }
    }

    /** 같은 블록의 일 하나를 목록에서 꺼냄 (없으면 null) */
    private static WorkTask takeTask(Sel sel, Block b) {
        for (int i = 0; i < sel.tasks.size(); i++) {
            if (sel.tasks.get(i).block.equals(b)) return sel.tasks.remove(i);
        }
        return null;
    }

    private void addTask(Player p, Sel sel, WorkTask t) {
        sel.tasks.add(t);
        plugin.getAbilityManager().flash(p, Component.text(stationName(t.station) + " 작업 추가 : " + taskText(t)
                + "  (Q - 시작)", NamedTextColor.GREEN), 2.0);
    }

    private static boolean isEmpty(ItemStack it) {
        return it == null || it.isEmpty();
    }

    // ----- 작업대 : 레시피 목록 → 개수 -----

    private void openRecipes(Player p, State s, Block b, int page) {
        Map<Material, Integer> pool = workPool(p);
        if (s.sel != null) {                                    // 이미 예약한 레시피 재료는 빼고 셈
            for (WorkTask t : s.sel.tasks) {
                if (t.station != Station.CRAFT) continue;
                Map<Material, Integer> a = BuilderWork.allocate(t.ing, t.crafts, pool);
                if (a != null) a.forEach((k, v) -> pool.merge(k, -v, Integer::sum));
            }
        }
        List<org.bukkit.inventory.Recipe> list = BuilderWork.craftable(pool);
        if (list.isEmpty()) {
            plugin.getAbilityManager().flashError(p, "지금 재료로 만들 수 있는 것이 없습니다");
            return;
        }
        java.text.Collator ko = java.text.Collator.getInstance(java.util.Locale.KOREAN);
        list.sort((x, y) -> ko.compare(KoreanNames.of(x.getResult()), KoreanNames.of(y.getResult())));
        Holder h = new Holder(p.getUniqueId(), false, -7);
        h.block = b;
        h.recipes = list;
        h.pool = pool;
        h.page = Math.max(0, Math.min(page, (list.size() - 1) / RECIPE_PAGE));
        Inventory inv = Bukkit.createInventory(h, 54, Component.text("작업대 - 만들 것 선택"));
        h.inv = inv;
        int from = h.page * RECIPE_PAGE;
        for (int i = 0; i < RECIPE_PAGE && from + i < list.size(); i++) {
            org.bukkit.inventory.Recipe r = list.get(from + i);
            List<List<Material>> ing = BuilderWork.ingredients(r);
            Map<Material, Integer> one = BuilderWork.allocate(ing, 1, pool);
            ItemStack icon = r.getResult().clone();
            List<Component> lore = new ArrayList<>();
            StringBuilder sb = new StringBuilder("재료 : ");
            boolean first = true;
            for (Map.Entry<Material, Integer> en : one.entrySet()) {
                if (!first) sb.append(", ");
                sb.append(KoreanNames.of(en.getKey())).append(" × ").append(en.getValue());
                first = false;
            }
            lore.add(loreLine(sb.toString(), NamedTextColor.GRAY));
            lore.add(loreLine("최대 " + BuilderWork.maxCrafts(ing, pool, MAX_CRAFTS.i()) + "번", NamedTextColor.GREEN));
            icon.editMeta(meta -> meta.lore(lore));
            inv.setItem(i, icon);
        }
        int pages = (list.size() - 1) / RECIPE_PAGE + 1;
        if (h.page > 0) inv.setItem(45, option(Material.ARROW, "이전 페이지", null));
        inv.setItem(49, option(Material.PAPER, "페이지 " + (h.page + 1) + " / " + pages, null, "가방 + 재료 창고의 재료로 만들 수 있는 것만"));
        if (h.page + 1 < pages) inv.setItem(53, option(Material.ARROW, "다음 페이지", null));
        p.openInventory(inv);
    }

    private void openCraftCount(Player p, Holder from, org.bukkit.inventory.Recipe r) {
        Holder h = new Holder(p.getUniqueId(), false, -8);
        h.block = from.block;
        h.pool = from.pool;
        h.page = from.page;
        h.recipe = r;
        h.ing = BuilderWork.ingredients(r);
        h.maxCrafts = Math.max(1, BuilderWork.maxCrafts(h.ing, from.pool, MAX_CRAFTS.i()));
        h.crafts = 1;
        Inventory inv = Bukkit.createInventory(h, 27, Component.text("작업대 - 몇 번 만들까요?"));
        h.inv = inv;
        renderCraftCount(h);
        p.openInventory(inv);
    }

    private static void renderCraftCount(Holder h) {
        Inventory inv = h.inv;
        int made = h.recipe.getResult().getAmount() * h.crafts;
        ItemStack icon = h.recipe.getResult().asQuantity(Math.max(1, Math.min(made, 99)));
        icon.editMeta(meta -> meta.lore(List.of(
                loreLine(h.crafts + "번 만들기 → " + made + "개", NamedTextColor.GREEN),
                loreLine("최대 " + h.maxCrafts + "번", NamedTextColor.GRAY))));
        inv.setItem(9, option(Material.RED_STAINED_GLASS_PANE, "-10", null));
        inv.setItem(10, option(Material.RED_STAINED_GLASS_PANE, "-1", null));
        inv.setItem(13, icon);
        inv.setItem(16, option(Material.LIME_STAINED_GLASS_PANE, "+1", null));
        inv.setItem(17, option(Material.LIME_STAINED_GLASS_PANE, "+10", null));
        inv.setItem(18, option(Material.ARROW, "뒤로", null));
        inv.setItem(22, option(Material.LIME_CONCRETE, "확정", null, "작업에 추가 (Q 를 누르면 마네킹이 재료를 들고 가서 만들어 옴)"));
        inv.setItem(26, option(Material.HOPPER, "최대", null));
    }

    // ----- 화로류 : 구울 것 · 연료 넣기 -----

    private void clickFurnace(Player p, State s, Block b) {
        Sel sel = s.sel;
        WorkTask old = takeTask(sel, b);
        List<ItemStack> again = new ArrayList<>();
        if (old != null) {                                      // 같은 화로를 다시 누르면 넣어 둔 것을 다시 보여줌
            again.addAll(old.smelt);
            again.addAll(old.fuel);
            old.smelt.clear();
            old.fuel.clear();
            if (old.fetchOnly) {
                plugin.getAbilityManager().flash(p, Component.text("결과 가져오기 취소", NamedTextColor.GRAY), 1.5);
                return;
            }
        }
        org.bukkit.inventory.FurnaceInventory fi = ((org.bukkit.block.Furnace) b.getState(false)).getInventory();
        boolean busy = !isEmpty(fi.getSmelting()) || !isEmpty(fi.getResult());
        if (busy && again.isEmpty()) {                          // 이미 돌아가는 화로 : 결과만 가져옴
            WorkTask t = new WorkTask(Station.FURNACE, b);
            t.fetchOnly = true;
            addTask(p, sel, t);
            return;
        }
        Holder h = new Holder(p.getUniqueId(), false, -6);
        h.block = b;
        Inventory inv = Bukkit.createInventory(h, 27, Component.text(KoreanNames.of(b.getType()) + " - 구울 것과 연료를 넣으세요"));
        h.inv = inv;
        for (ItemStack it : again) inv.addItem(it);
        p.openInventory(inv);
    }

    private static boolean furnaceItemOk(Holder h, ItemStack it) {
        return isEmpty(it) || BuilderWork.cookResult(h.block.getType(), it) != null || BuilderWork.isFuel(it);
    }

    private void closeFurnaceInv(Player p, State s, Holder h, Inventory inv) {
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack it : inv.getContents()) if (!isEmpty(it)) items.add(it.clone());
        inv.clear();
        if (items.isEmpty()) return;
        Sel sel = s == null ? null : s.sel;
        if (sel == null || !sel.work || (!sel.tasks.isEmpty() && sel.tasks.get(0).station != Station.FURNACE)) {
            deliver(p, items);
            return;
        }
        WorkTask t = new WorkTask(Station.FURNACE, h.block);
        for (ItemStack it : items) {
            if (BuilderWork.cookResult(h.block.getType(), it) != null) t.smelt.add(it);
            else if (BuilderWork.isFuel(it)) t.fuel.add(it);
            else deliver(p, List.of(it));
        }
        if (t.smelt.isEmpty()) {
            plugin.getAbilityManager().flashError(p, "구울 아이템이 없습니다");
            refundTask(p, t);
            return;
        }
        addTask(p, sel, t);
    }

    // ----- 상자류 : 가상 창에서 정리 (닫으면 넣은 것은 바로 가방에서 빠짐) -----

    private void openChestInv(Player p, State s, Block b) {
        if (!(b.getState(false) instanceof org.bukkit.block.Container c)) return;
        Sel sel = s.sel;
        WorkTask old = takeTask(sel, b);
        if (old != null) {                                      // 다시 열기 : 예약해 둔 것은 돌려주고 정리해 둔 모양으로
            deliver(p, old.reserved);
            old.reserved.clear();
        }
        Inventory real = c.getInventory();
        Holder h = new Holder(p.getUniqueId(), false, -9);
        h.block = b;
        int size = real.getSize() > 27 ? 54 : 27;
        Inventory inv = Bukkit.createInventory(h, size, Component.text(KoreanNames.of(b.getType()) + " 정리 (가상)"));
        h.inv = inv;
        if (old != null) {
            h.chestBefore = old.before;
            for (int i = 0; i < size && i < old.layout.length; i++) inv.setItem(i, old.layout[i] == null ? null : old.layout[i].clone());
        } else {
            h.chestBefore = new ItemStack[size];
            for (int i = 0; i < Math.min(size, real.getSize()); i++) {
                ItemStack it = real.getItem(i);
                h.chestBefore[i] = isEmpty(it) ? null : it.clone();
                inv.setItem(i, h.chestBefore[i] == null ? null : it.clone());
            }
        }
        ItemStack[] bag = p.getInventory().getContents();
        h.bagBefore = new ItemStack[bag.length];
        for (int i = 0; i < bag.length; i++) h.bagBefore[i] = bag[i] == null ? null : bag[i].clone();
        p.openInventory(inv);
    }

    private void closeChestInv(Player p, State s, Holder h, Inventory inv) {
        p.setItemOnCursor(null);                                  // 손에 든 것은 가상 → 버림
        ItemStack[] layout = new ItemStack[inv.getSize()];
        for (int i = 0; i < layout.length; i++) {
            ItemStack it = inv.getItem(i);
            layout[i] = isEmpty(it) || isButton(it) ? null : it.clone();
        }
        inv.clear();
        // 가방은 연 때 그대로 되돌린 뒤, 상자에 넣기로 한 것만 실제로 뺌 (뺀 것은 마네킹이 가져다줌)
        PlayerInventory pi = p.getInventory();
        for (int i = 0; i < h.bagBefore.length; i++) {
            pi.setItem(i, h.bagBefore[i]);                        // (투명 버튼 칸도 그대로 — 가상 상자 아이템이 남으면 복사됨)
        }
        Sel sel = s == null ? null : s.sel;
        if (sel == null || !sel.work) return;
        Map<ItemStack, Integer> before = BuilderWork.tally(h.chestBefore), after = BuilderWork.tally(layout);
        boolean moved = false;
        for (int i = 0; i < layout.length && !moved; i++) {
            ItemStack a = layout[i], b = i < h.chestBefore.length ? h.chestBefore[i] : null;
            moved = a == null ? b != null : !a.equals(b);
        }
        if (!moved) {
            plugin.getAbilityManager().flash(p, Component.text("바뀐 것이 없어요", NamedTextColor.GRAY), 1.5);
            return;
        }
        WorkTask t = new WorkTask(Station.CHEST, h.block);
        t.layout = layout;
        t.before = h.chestBefore;
        for (Map.Entry<ItemStack, Integer> en : after.entrySet()) {
            int d = en.getValue() - before.getOrDefault(en.getKey(), 0);
            if (d <= 0) continue;
            for (ItemStack st : BuilderWork.stacks(Map.of(en.getKey(), d))) {
                int left = 0;
                for (ItemStack l : pi.removeItem(st.clone()).values()) left += l.getAmount();
                if (st.getAmount() - left > 0) t.reserved.add(st.asQuantity(st.getAmount() - left));
            }
        }
        for (Map.Entry<ItemStack, Integer> en : before.entrySet()) {
            int d = en.getValue() - after.getOrDefault(en.getKey(), 0);
            if (d > 0) t.removeCount += d;
        }
        addTask(p, sel, t);
    }

    // ----- 모루 · 대장장이 작업대 · 마법 부여대 · 지도 제작대 · 석재 절단기 · 베틀 · 숫돌 : 진짜 창을 원격으로 -----

    @SuppressWarnings("deprecation")
    private void openRemoteUi(Player p, State s, Block b, Station st) {
        Location at = b.getLocation();
        s.sel.uiBlock = b;
        s.sel.uiStation = st;
        switch (st) {
            case ANVIL -> p.openAnvil(at, true);
            case SMITHING -> p.openSmithingTable(at, true);
            case ENCHANT -> p.openEnchanting(at, true);
            case CARTOGRAPHY -> p.openCartographyTable(at, true);
            case STONECUTTER -> p.openStonecutter(at, true);
            case LOOM -> p.openLoom(at, true);
            case GRINDSTONE -> p.openGrindstone(at, true);
            default -> {
            }
        }
        plugin.getAbilityManager().flash(p, Component.text("결과를 누르면 작업에 추가돼요 (마네킹이 만들어 옴)", NamedTextColor.AQUA), 2.0);
    }

    private static boolean remoteUiType(org.bukkit.event.inventory.InventoryType t) {
        return switch (t) {
            case ANVIL, SMITHING, ENCHANTING, CARTOGRAPHY, STONECUTTER, LOOM, GRINDSTONE -> true;
            default -> false;
        };
    }

    private static int resultSlot(Station st) {
        return switch (st) {
            case ANVIL, CARTOGRAPHY, GRINDSTONE -> 2;
            case SMITHING, LOOM -> 3;
            case STONECUTTER -> 1;
            default -> -1;
        };
    }

    /** 원격 창에서 결과를 누르면 : 결과는 안 주고 재료 · 경험치를 빼서 작업으로 예약 */
    @EventHandler(priority = EventPriority.LOW)
    public void onRemoteUiClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        Inventory top = event.getView().getTopInventory();
        if (!remoteUiType(top.getType())) return;
        if (isButton(event.getCurrentItem()) || isButton(event.getCursor())
                || (event.getHotbarButton() >= 0 && isButton(p.getInventory().getItem(event.getHotbarButton())))) {
            event.setCancelled(true);                            // 핫바 빈 칸 버튼은 못 옮김
            return;
        }
        State s = states.get(p.getUniqueId());
        if (s == null || s.sel == null || !s.sel.work || s.sel.uiStation == null) return;
        Sel sel = s.sel;
        Station st = sel.uiStation;
        int rs = resultSlot(st);
        if (rs < 0 || event.getClickedInventory() != top || event.getSlot() != rs) return;
        event.setCancelled(true);
        ItemStack result = top.getItem(rs);
        if (isEmpty(result)) return;
        AbilityManager m = plugin.getAbilityManager();
        WorkTask t = new WorkTask(st, sel.uiBlock);
        t.result = result.clone();
        boolean creative = p.getGameMode() == GameMode.CREATIVE;
        switch (st) {
            case ANVIL -> {
                org.bukkit.inventory.view.AnvilView view = (org.bukkit.inventory.view.AnvilView) event.getView();
                int cost = view.getRepairCost();
                if (cost <= 0 || (!creative && (p.getLevel() < cost || cost >= view.getMaximumRepairCost()))) {
                    m.flashError(p, "경험치 레벨이 부족합니다");
                    return;
                }
                consume(top, 0, -1, t);
                int countCost = view.getRepairItemCountCost();
                consume(top, 1, countCost > 0 ? countCost : -1, t);
                if (!creative) {
                    p.giveExpLevels(-cost);
                    t.levels = cost;
                }
            }
            case SMITHING -> {
                consume(top, 0, 1, t);
                consume(top, 1, 1, t);
                consume(top, 2, 1, t);
            }
            case CARTOGRAPHY, GRINDSTONE -> {
                consume(top, 0, 1, t);
                consume(top, 1, 1, t);
            }
            case STONECUTTER -> consume(top, 0, 1, t);
            case LOOM -> {
                consume(top, 0, 1, t);
                consume(top, 1, 1, t);
            }
            default -> {
                return;
            }
        }
        top.setItem(rs, null);
        addTask(p, sel, t);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.4f);
        Bukkit.getScheduler().runTask(plugin, p::updateInventory);
    }

    /** 창의 한 칸에서 amount 개 (-1 = 전부) 를 빼서 일에 묶음 */
    private static void consume(Inventory inv, int slot, int amount, WorkTask t) {
        ItemStack it = inv.getItem(slot);
        if (isEmpty(it)) return;
        int n = amount < 0 ? it.getAmount() : Math.min(amount, it.getAmount());
        t.consumed.add(it.asQuantity(n));
        if (n >= it.getAmount()) inv.setItem(slot, null);
        else inv.setItem(slot, it.asQuantity(it.getAmount() - n));
    }

    /** 마법 부여 : 버튼을 누르면 결과 대신 예약 */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onRemoteEnchant(org.bukkit.event.enchantment.EnchantItemEvent event) {
        Player p = event.getEnchanter();
        State s = states.get(p.getUniqueId());
        if (s == null || s.sel == null || !s.sel.work || s.sel.uiStation != Station.ENCHANT) return;
        event.setCancelled(true);
        Sel sel = s.sel;
        org.bukkit.inventory.EnchantingInventory inv = (org.bukkit.inventory.EnchantingInventory) event.getInventory();
        ItemStack item = inv.getItem();
        if (isEmpty(item)) return;
        int button = event.whichButton() + 1;
        boolean creative = p.getGameMode() == GameMode.CREATIVE;
        if (!creative && p.getLevel() < event.getExpLevelCost()) return;
        ItemStack result;
        if (item.getType() == Material.BOOK) {
            result = new ItemStack(Material.ENCHANTED_BOOK);
            result.editMeta(org.bukkit.inventory.meta.EnchantmentStorageMeta.class,
                    meta -> event.getEnchantsToAdd().forEach((e, lv) -> meta.addStoredEnchant(e, lv, true)));
        } else {
            result = item.asOne();
            result.addUnsafeEnchantments(event.getEnchantsToAdd());
        }
        WorkTask t = new WorkTask(Station.ENCHANT, sel.uiBlock);
        t.result = result;
        t.consumed.add(item.asOne());
        inv.setItem(item.getAmount() > 1 ? item.asQuantity(item.getAmount() - 1) : null);
        if (!creative) {
            ItemStack lapis = inv.getSecondary();
            if (!isEmpty(lapis)) {
                int n = Math.min(button, lapis.getAmount());
                t.consumed.add(lapis.asQuantity(n));
                inv.setSecondary(lapis.getAmount() > n ? lapis.asQuantity(lapis.getAmount() - n) : null);
            }
            p.giveExpLevels(-button);
            t.levels = button;
        }
        p.setEnchantmentSeed(java.util.concurrent.ThreadLocalRandom.current().nextInt());
        addTask(p, sel, t);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.4f);
        Bukkit.getScheduler().runTask(plugin, p::updateInventory);
    }

    // ----- 작업 창 클릭 (화로 넣기 · 레시피 · 개수 · 상자 정리) -----

    private void clickWorkInv(InventoryClickEvent event, Player p, Inventory top, Holder h) {
        int raw = event.getRawSlot();
        boolean inTop = event.getClickedInventory() == top;
        if (isButton(event.getCurrentItem()) || isButton(event.getCursor())
                || (event.getHotbarButton() >= 0 && isButton(p.getInventory().getItem(event.getHotbarButton())))) {
            event.setCancelled(true);
            return;
        }
        switch (h.store) {
            case -6 -> {                                            // 화로 : 구울 것 · 연료만
                ItemStack incoming = null;
                InventoryAction a = event.getAction();
                if (inTop) {
                    if (a == InventoryAction.HOTBAR_SWAP) incoming = event.getHotbarButton() >= 0
                            ? p.getInventory().getItem(event.getHotbarButton()) : p.getInventory().getItemInOffHand();
                    else if (a.name().startsWith("PLACE") || a == InventoryAction.SWAP_WITH_CURSOR) incoming = event.getCursor();
                } else if (a == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
                    incoming = event.getCurrentItem();
                }
                if (!furnaceItemOk(h, incoming)) {
                    event.setCancelled(true);
                    plugin.getAbilityManager().flashError(p, "이 화로로 구울 수 있는 것이나 연료만 넣을 수 있습니다");
                }
            }
            case -9 -> {                                            // 상자 정리 : 버리기만 막음
                if (event.getAction().name().startsWith("DROP") || event.getClick() == org.bukkit.event.inventory.ClickType.WINDOW_BORDER_LEFT
                        || event.getClick() == org.bukkit.event.inventory.ClickType.WINDOW_BORDER_RIGHT) event.setCancelled(true);
            }
            case -7 -> {
                event.setCancelled(true);
                if (!inTop) return;
                State s = state(p);
                if (raw == 45 && h.page > 0) Bukkit.getScheduler().runTask(plugin, () -> openRecipes(p, s, h.block, h.page - 1));
                else if (raw == 53) Bukkit.getScheduler().runTask(plugin, () -> openRecipes(p, s, h.block, h.page + 1));
                else if (raw >= 0 && raw < RECIPE_PAGE && h.page * RECIPE_PAGE + raw < h.recipes.size()) {
                    org.bukkit.inventory.Recipe r = h.recipes.get(h.page * RECIPE_PAGE + raw);
                    Bukkit.getScheduler().runTask(plugin, () -> openCraftCount(p, h, r));
                }
            }
            case -8 -> {
                event.setCancelled(true);
                if (!inTop) return;
                State s = state(p);
                int before = h.crafts;
                switch (raw) {
                    case 9 -> h.crafts -= 10;
                    case 10 -> h.crafts -= 1;
                    case 16 -> h.crafts += 1;
                    case 17 -> h.crafts += 10;
                    case 26 -> h.crafts = h.maxCrafts;
                    case 18 -> {
                        Bukkit.getScheduler().runTask(plugin, () -> openRecipes(p, s, h.block, h.page));
                        return;
                    }
                    case 22 -> {
                        if (s.sel == null || !s.sel.work) return;
                        WorkTask t = new WorkTask(Station.CRAFT, h.block);
                        t.recipe = h.recipe;
                        t.ing = h.ing;
                        t.crafts = h.crafts;
                        addTask(p, s.sel, t);
                        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.4f);
                        Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
                        return;
                    }
                    default -> {
                        return;
                    }
                }
                h.crafts = Math.max(1, Math.min(h.maxCrafts, h.crafts));
                if (h.crafts != before) {
                    renderCraftCount(h);
                    p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.6f);
                }
            }
            default -> event.setCancelled(true);
        }
    }

    // ----- 시작 -----

    private void tryStartWork(Player p, State s) {
        Sel sel = s.sel;
        AbilityManager m = plugin.getAbilityManager();
        if (sel.tasks.isEmpty()) {
            m.flashError(p, "먼저 작업할 블록을 좌클릭해주세요");
            return;
        }
        // 작업대 : 레시피마다 재료를 차례로 배정해서 지금 뺌
        Map<Material, Integer> pool = workPool(p);
        for (WorkTask t : sel.tasks) {
            if (t.station != Station.CRAFT) continue;
            t.alloc = BuilderWork.allocate(t.ing, t.crafts, pool);
            if (t.alloc == null) {
                m.flashError(p, "재료가 부족합니다 : " + taskText(t));
                return;
            }
            t.alloc.forEach((k, v) -> pool.merge(k, -v, Integer::sum));
        }
        for (WorkTask t : sel.tasks) {
            if (t.alloc == null) continue;
            for (Map.Entry<Material, Integer> en : t.alloc.entrySet()) take(p, s, en.getKey(), en.getValue());
            t.taken = true;
        }
        Worker w = new Worker();
        w.kind = Kind.WORK;
        w.tasks = new ArrayList<>(sel.tasks);
        sel.tasks.clear();                                        // (이제 마네킹이 맡음)
        int slot = sel.worker;
        Location spawnAt = sel.decoy != null && sel.decoy.isValid() ? sel.decoy.getLocation() : sel.anchor;
        // 가까운 곳부터 차례로
        List<WorkTask> order = new ArrayList<>();
        Vector at = spawnAt.toVector();
        while (!w.tasks.isEmpty()) {
            WorkTask best = null;
            double bd = Double.MAX_VALUE;
            for (WorkTask t : w.tasks) {
                double d = t.block.getLocation().toVector().distanceSquared(at);
                if (d < bd) {
                    bd = d;
                    best = t;
                }
            }
            w.tasks.remove(best);
            order.add(best);
            at = best.block.getLocation().toVector();
        }
        w.tasks = order;
        String text = tasksText(order);
        exitMenu(p, s);
        w.body = spawnWorker(p, slot, spawnAt);
        s.workers[slot] = w;
        startWorkerTask(p, s, slot, w);
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 0.6f, 1.4f);
        m.flash(p, Component.text((slot + 1) + "번 마네킹 출발 : " + text, NamedTextColor.GREEN), 2.0);
    }

    // ----- 마네킹 동작 -----

    private static int[] cell(Location l) {
        return new int[]{l.getBlockX(), l.getBlockY(), l.getBlockZ()};
    }

    private static Vector center(Block b) {
        return new Vector(b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5);
    }

    private static boolean stationOk(WorkTask t) {
        return stationOf(t.block.getType()) == t.station;
    }

    /** 일을 못 하게 됨 → 이 일에 묶인 것을 들고 다음 일로 */
    private static void taskFail(Player owner, Worker w, WorkTask t, String why) {
        owner.sendMessage(Component.text("" + why, NamedTextColor.RED));
        pick(w, t, pending(t));
        if (!t.done && t.levels > 0) w.refundLevels += t.levels;
        t.smelt.clear();
        t.fuel.clear();
        t.reserved.clear();
        t.consumed.clear();
        t.levels = 0;
        t.done = true;
        w.stage = 0;
        w.spot = null;
        w.path = null;
    }

    private void tickWork(Player owner, State s, int slot, Worker w) {
        Mannequin m = w.body;
        if (w.stage != 2 && guard(owner, s, w)) return;
        if (w.stage == 2) {
            returnHome(owner, s, slot, w);
            return;
        }
        boolean furnaces = !w.tasks.isEmpty() && w.tasks.get(0).station == Station.FURNACE;
        if (furnaces) {
            tickFurnaces(owner, w);
            return;
        }
        while (w.taskIndex < w.tasks.size() && w.tasks.get(w.taskIndex).done) {
            w.taskIndex++;
            w.stage = 0;
            w.spot = null;
            w.workTicks = 0;
        }
        if (w.taskIndex >= w.tasks.size()) {
            w.stage = 2;
            w.path = null;
            holdItem(m, w.carry.isEmpty() ? null : w.carry.get(0));
            return;
        }
        WorkTask t = w.tasks.get(w.taskIndex);
        if (!stationOk(t)) {
            taskFail(owner, w, t, stationName(t.station) + " 이(가) 사라져서 그 일은 못 했어요.");
            return;
        }
        if (w.stage == 0) {
            if (goToStation(owner, w, t)) {
                w.stage = 1;
                w.workTicks = 0;
                closeDoors(w, true);
            }
            return;
        }
        lookSlowly(m, center(t.block), TURN_MOVE);
        w.workTicks++;
        switch (t.station) {
            case CRAFT -> tickCraft(w, t);
            case CHEST -> tickChest(owner, w, t);
            default -> tickUiStation(w, t);
        }
    }

    /** 작업 블록 정면 (없으면 옆) 으로 감. 도착하면 true */
    private boolean goToStation(Player owner, Worker w, WorkTask t) {
        Mannequin m = w.body;
        Block st = t.block;
        if (!m.getWorld().equals(st.getWorld())) {
            m.teleport(st.getLocation().add(0.5, 1, 0.5));
            return false;
        }
        if (w.spot == null || !BuilderWork.standable(st.getWorld(), w.spot[0], w.spot[1], w.spot[2])
                || dangerousAt(st.getWorld(), w.spot[0], w.spot[1], w.spot[2])) {
            w.spot = BuilderWork.standSpot(st, cell(m.getLocation()));
            if (w.spot == null) {
                if (m.getLocation().toVector().distance(center(st)) <= STATION_REACH.d()) return true;   // 설 칸이 없어도 손이 닿으면
                taskFail(owner, w, t, stationName(t.station) + " 앞에 설 자리가 없어서 그 일은 못 했어요.");
                return false;
            }
        }
        return flyTo(m, w, w.spot);
    }

    private void returnHome(Player owner, State s, int slot, Worker w) {
        Mannequin m = w.body;
        Location home = owner.getLocation();
        if (!home.getWorld().equals(m.getWorld()) || home.distanceSquared(m.getLocation()) > 128 * 128) {
            m.teleport(home.clone().add(home.getDirection().setY(0).normalize().multiply(1.5)));
            return;
        }
        if (m.getLocation().distance(home) <= DELIVER_RANGE.d()) {
            face(m, home.toVector().add(new Vector(0, 1, 0)));
            m.swingMainHand();
            boolean any = !w.carry.isEmpty();
            deliver(owner, w.carry, w.carryFrom);
            w.carry.clear();
            w.carryFrom.clear();
            if (w.refundLevels > 0) owner.giveExpLevels(w.refundLevels);
            w.refundLevels = 0;
            if (any) owner.playSound(owner.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 1f);
            plugin.getAbilityManager().flash(owner, Component.text((slot + 1) + "번 마네킹이 작업을 마치고 돌아왔어요", NamedTextColor.GREEN), 2.0);
            finishWorker(owner, s, slot, true);
            return;
        }
        int[] goal = cell(home);
        if (w.pathGoal != null && Math.abs(w.pathGoal[0] - goal[0]) + Math.abs(w.pathGoal[1] - goal[1])
                + Math.abs(w.pathGoal[2] - goal[2]) <= 2) goal = w.pathGoal;   // 주인이 조금 움직인 건 경로 그대로
        flyTo(m, w, goal);
    }

    /** 작업대 : 철퇴로 (횟수만큼) 두드리고 결과를 듦 */
    private void tickCraft(Worker w, WorkTask t) {
        Mannequin m = w.body;
        holdItem(m, new ItemStack(Material.MACE));
        if (w.workTicks % CRAFT_TICKS.i() == 0) {
            m.swingMainHand();
            m.getWorld().playSound(t.block.getLocation(), Sound.BLOCK_WOOD_HIT, 0.7f, 0.9f + (float) Math.random() * 0.3f);
            m.getWorld().spawnParticle(Particle.BLOCK, center(t.block).toLocation(m.getWorld()).add(0, 0.5, 0), 4, 0.2, 0.05, 0.2, 0,
                    t.block.getBlockData());
        }
        if (w.workTicks < t.crafts * CRAFT_TICKS.i()) return;
        ItemStack result = t.recipe.getResult();
        pick(w, t, BuilderWork.stacks(Map.of(result.asOne(), result.getAmount() * t.crafts)));
        for (Map.Entry<Material, Integer> en : t.alloc.entrySet()) {       // 우유 양동이 → 빈 양동이 등
            Material rest = en.getKey().getCraftingRemainingItem();
            if (rest != null && !rest.isAir()) pick(w, t, BuilderWork.stacks(Map.of(new ItemStack(rest), en.getValue())));
        }
        m.getWorld().playSound(m.getLocation(), Sound.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 0.8f, 1f);
        holdItem(m, result.asOne());
        t.done = true;
    }

    /** 모루 등 : 잠깐 두드리고 예약한 결과를 듦 (모루는 12% 확률로 닳음) */
    private void tickUiStation(Worker w, WorkTask t) {
        Mannequin m = w.body;
        boolean hammer = t.station == Station.ANVIL || t.station == Station.SMITHING;
        holdItem(m, hammer ? new ItemStack(Material.MACE) : t.consumed.isEmpty() ? null : t.consumed.get(0));
        if (w.workTicks % 10 == 0) {
            m.swingMainHand();
            Sound snd = switch (t.station) {
                case ANVIL -> Sound.BLOCK_ANVIL_USE;
                case SMITHING -> Sound.BLOCK_SMITHING_TABLE_USE;
                case ENCHANT -> Sound.BLOCK_ENCHANTMENT_TABLE_USE;
                case CARTOGRAPHY -> Sound.UI_CARTOGRAPHY_TABLE_TAKE_RESULT;
                case STONECUTTER -> Sound.UI_STONECUTTER_TAKE_RESULT;
                case LOOM -> Sound.UI_LOOM_TAKE_RESULT;
                default -> Sound.BLOCK_GRINDSTONE_USE;
            };
            m.getWorld().playSound(t.block.getLocation(), snd, 0.5f, 1f);
        }
        if (w.workTicks < UI_WORK_TICKS.i()) return;
        pick(w, t, List.of(t.result.clone()));
        holdItem(m, t.result);
        t.consumed.clear();
        t.levels = 0;
        t.done = true;
        if (t.station == Station.ANVIL && Math.random() < 0.12) {             // 바닐라처럼 모루가 닳음
            Block b = t.block;
            Material next = switch (b.getType()) {
                case ANVIL -> Material.CHIPPED_ANVIL;
                case CHIPPED_ANVIL -> Material.DAMAGED_ANVIL;
                default -> Material.AIR;
            };
            BlockData old = b.getBlockData();
            if (next == Material.AIR) {
                b.setType(Material.AIR);
                b.getWorld().playSound(b.getLocation(), Sound.BLOCK_ANVIL_DESTROY, 0.8f, 1f);
            } else {
                BlockData nd = next.createBlockData();
                if (old instanceof org.bukkit.block.data.Directional od && nd instanceof org.bukkit.block.data.Directional ndd) ndd.setFacing(od.getFacing());
                b.setBlockData(nd);
            }
        }
    }

    /** 화로류 여러 개 : 돌아다니며 넣고, 다 구울 때까지 차례로 꺼냄. 기다리는 동안 근처 사람을 바라봄 */
    private void tickFurnaces(Player owner, Worker w) {
        Mannequin m = w.body;
        WorkTask cur = w.tasks.get(Math.min(w.taskIndex, w.tasks.size() - 1));
        if (cur.done || !stationOk(cur)) {
            if (!cur.done) taskFail(owner, w, cur, KoreanNames.of(cur.block.getType()) + " 이(가) 사라져서 못 구운 것은 가져가요.");
            WorkTask next = nextFurnace(w, m.getLocation().toVector(), true);
            if (next == null) next = nextFurnace(w, m.getLocation().toVector(), false);
            if (next == null) {
                w.stage = 2;
                w.path = null;
                holdItem(m, null);
                return;
            }
            w.taskIndex = w.tasks.indexOf(next);
            w.stage = 0;
            w.spot = null;
            return;
        }
        if (w.stage == 0) {
            if (goToStation(owner, w, cur)) {
                w.stage = 1;
                w.workTicks = 0;
                w.focus = 0;
                closeDoors(w, true);
            }
            return;
        }
        w.workTicks++;
        boolean need = furnaceNeeds(cur);
        if (need) {                                              // 일단 화로를 돌아보고 → 꺼내거나 넣음
            lookSlowly(m, center(cur.block), TURN_MOVE);
            if (++w.focus < 8) return;
            w.focus = 0;
            serviceFurnace(owner, w, cur);
            return;
        }
        w.focus = 0;
        if (w.workTicks % 20 == 0) {                             // 다른 화로가 손이 필요하면 그쪽으로
            WorkTask other = nextFurnace(w, m.getLocation().toVector(), true);
            if (other != null && other != cur) {
                w.taskIndex = w.tasks.indexOf(other);
                w.stage = 0;
                w.spot = null;
                return;
            }
            if (furnacesAllDone(w, cur)) {
                cur.done = true;
                return;
            }
        }
        idleLook(m, center(cur.block));
        holdItem(m, null);
    }

    private static boolean furnacesAllDone(Worker w, WorkTask cur) {
        for (WorkTask t : w.tasks) if (!t.done && t != cur) return false;
        return cur.smelt.isEmpty() && !furnaceNeeds(cur) && furnaceIdle(cur);
    }

    /** 이 화로가 다 끝남 (구울 칸 · 결과 칸 비어 있음) */
    private static boolean furnaceIdle(WorkTask t) {
        if (!(t.block.getState(false) instanceof org.bukkit.block.Furnace f)) return true;
        org.bukkit.inventory.FurnaceInventory inv = f.getInventory();
        return isEmpty(inv.getSmelting()) && isEmpty(inv.getResult());
    }

    /** 지금 손이 필요한가 (결과 꺼내기 · 다음 묶음 넣기 · 연료 넣기 · 연료가 다 떨어짐 · 처음 방문) */
    private static boolean furnaceNeeds(WorkTask t) {
        if (t.done) return false;
        if (!(t.block.getState(false) instanceof org.bukkit.block.Furnace f)) return true;
        org.bukkit.inventory.FurnaceInventory inv = f.getInventory();
        if (t.fetchOnly) return true;
        if (!isEmpty(inv.getResult())) return true;
        if (!isEmpty(inv.getFuel()) && inv.getFuel().getType() == Material.BUCKET) return true;
        if (isEmpty(inv.getSmelting())) return !t.smelt.isEmpty() || !t.fuel.isEmpty();
        return f.getBurnTime() <= 0 && isEmpty(inv.getFuel());
    }

    /** 가장 가까운 (손이 필요한 / 아직 안 끝난) 화로 */
    private static WorkTask nextFurnace(Worker w, Vector from, boolean needOnly) {
        WorkTask best = null;
        double bd = Double.MAX_VALUE;
        for (WorkTask t : w.tasks) {
            if (t.done || (needOnly && !furnaceNeeds(t))) continue;
            double d = center(t.block).distanceSquared(from);
            if (d < bd) {
                bd = d;
                best = t;
            }
        }
        return best;
    }

    private void serviceFurnace(Player owner, Worker w, WorkTask t) {
        Mannequin m = w.body;
        if (!(t.block.getState(false) instanceof org.bukkit.block.Furnace f)) {
            taskFail(owner, w, t, "화로가 사라졌어요.");
            return;
        }
        org.bukkit.inventory.FurnaceInventory inv = f.getInventory();
        m.swingMainHand();
        if (!isEmpty(inv.getResult())) {
            pick(w, t, List.of(inv.getResult().clone()));
            holdItem(m, inv.getResult());
            inv.setResult(null);
            m.getWorld().playSound(t.block.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.5f, 1.2f);
        }
        if (!isEmpty(inv.getFuel()) && inv.getFuel().getType() == Material.BUCKET) {
            pick(w, t, List.of(inv.getFuel().clone()));
            inv.setFuel(null);
        }
        if (t.fetchOnly) {
            t.done = true;
            return;
        }
        if (isEmpty(inv.getSmelting()) && !t.smelt.isEmpty()) inv.setSmelting(t.smelt.remove(0));
        ItemStack in = inv.getSmelting();
        if (isEmpty(in)) {                                       // 다 구움 → 남은 연료도 가져감
            pick(w, t, t.fuel);
            t.fuel.clear();
            t.done = true;
            return;
        }
        if (f.getBurnTime() <= 0 && isEmpty(inv.getFuel())) {
            if (!t.fuel.isEmpty()) {
                ItemStack fuel = t.fuel.get(0);
                inv.setFuel(fuel.asOne());
                if (fuel.getAmount() <= 1) t.fuel.remove(0);
                else fuel.setAmount(fuel.getAmount() - 1);
                t.noFuel = 0;
            } else if (borrowFuel(t, inv)) {                    // 연료로도 쓸 수 있는 재료 (통나무 등) 를 하나 태움
                t.noFuel = 0;
            } else if (f.getCookTime() > 0 && f.getBurnTime() > 0) {
                t.noFuel = 0;
            } else if (++t.noFuel >= 3) {                       // 연료를 다 씀 → 못 구운 것은 돌려줌
                pick(w, t, List.of(in.clone()));
                inv.setSmelting(null);
                pick(w, t, t.smelt);
                t.smelt.clear();
                owner.sendMessage(Component.text("연료가 부족해서 못 구운 것은 그대로 가져가요.", NamedTextColor.GOLD));
                t.done = true;
            }
        }
    }

    /** 따로 넣은 연료가 없을 때 : 구울 것 중 연료도 되는 것 하나를 연료 칸에 (구울 게 남는 경우만) */
    private static boolean borrowFuel(WorkTask t, org.bukkit.inventory.FurnaceInventory inv) {
        for (int i = t.smelt.size() - 1; i >= 0; i--) {
            ItemStack it = t.smelt.get(i);
            if (!BuilderWork.isFuel(it)) continue;
            inv.setFuel(it.asOne());
            if (it.getAmount() <= 1) t.smelt.remove(i);
            else it.setAmount(it.getAmount() - 1);
            return true;
        }
        ItemStack in = inv.getSmelting();
        if (!isEmpty(in) && BuilderWork.isFuel(in) && in.getAmount() > 1) {
            inv.setFuel(in.asOne());
            inv.setSmelting(in.asQuantity(in.getAmount() - 1));
            return true;
        }
        return false;
    }

    private void tickChest(Player owner, Worker w, WorkTask t) {
        if (!(t.block.getState(false) instanceof org.bukkit.block.Container c)) {
            taskFail(owner, w, t, "상자가 사라져서 그 일은 못 했어요.");
            return;
        }
        if (w.workTicks == 1 && c instanceof org.bukkit.block.Lidded lid) lid.open();
        if (w.workTicks == 12) {
            Inventory inv = c.getInventory();
            boolean shulker = Tag.SHULKER_BOXES.isTagged(t.block.getType());
            Map<ItemStack, Integer> pool = BuilderWork.tally(inv.getContents());
            for (ItemStack it : t.reserved) pool.merge(it.asOne(), it.getAmount(), Integer::sum);
            t.reserved.clear();
            ItemStack[] out = new ItemStack[inv.getSize()];
            for (int i = 0; i < Math.min(out.length, t.layout.length); i++) {
                ItemStack want = t.layout[i];
                if (isEmpty(want) || (shulker && Tag.SHULKER_BOXES.isTagged(want.getType()))) continue;   // 셜커 안에 셜커 X
                ItemStack key = want.asOne();
                int have = pool.getOrDefault(key, 0), use = Math.min(have, want.getAmount());
                if (use <= 0) continue;
                out[i] = want.asQuantity(use);
                pool.put(key, have - use);
            }
            pool.values().removeIf(v -> v <= 0);
            inv.setContents(out);
            pick(w, t, BuilderWork.stacks(pool));
            w.body.swingMainHand();
        }
        if (w.workTicks >= 22) {
            if (c instanceof org.bukkit.block.Lidded lid) lid.close();
            t.done = true;
        }
    }

    // ----- 길찾기 따라 날기 · 문 열고 닫기 -----

    /** A* 경로를 따라 날아감 (못 찾으면 직선, 막히면 순간이동). 목표 칸에 도착하면 true */
    private boolean flyTo(Mannequin m, Worker w, int[] goal) {
        Location loc = m.getLocation();
        World world = loc.getWorld();
        Vector target = new Vector(goal[0] + 0.5, goal[1], goal[2] + 0.5);
        if (loc.toVector().distanceSquared(target) < 0.04) return true;
        boolean fresh = w.path == null || w.pathGoal == null || !java.util.Arrays.equals(w.pathGoal, goal) || w.pathIndex >= w.path.size();
        if (fresh) {
            if (w.noPathTicks > 0) {
                w.noPathTicks--;
                moveSmart(m, w, target);
                return false;
            }
            List<int[]> raw = BuilderWork.findPath(world, cell(loc), goal);
            w.pathGoal = goal.clone();
            w.pathIndex = 0;
            if (raw == null || raw.isEmpty()) {
                w.path = null;
                w.noPathTicks = 40;
                moveSmart(m, w, target);
                return false;
            }
            w.path = BuilderWork.smooth(world, loc.toVector(), raw);
        }
        int[] next = w.path.get(w.pathIndex);
        if (!BuilderWork.standable(world, next[0], next[1], next[2])) {   // 길이 막힘 → 다시 찾기
            w.path = null;
            return false;
        }
        openDoor(world.getBlockAt(next[0], next[1], next[2]), w);
        openDoor(world.getBlockAt(next[0], next[1] + 1, next[2]), w);
        Vector nv = new Vector(next[0] + 0.5, next[1], next[2] + 0.5);
        Vector from = loc.toVector();
        Vector delta = nv.clone().subtract(from);
        double dist = delta.length();
        double speed = MOVE_SPEED.d() * w.speedMul;
        Vector to = dist <= speed ? nv : from.clone().add(delta.clone().multiply(speed / dist));
        glideTo(m, to);
        if (dist <= speed) w.pathIndex++;
        closeDoors(w, false);
        return false;
    }

    /** 멀리 갈 땐 길찾기, 가까우면 기존 직선 이동 (건축 · 파괴 공통) */
    private void travel(Mannequin m, Worker w, Vector dest) {
        int[] goal = {(int) Math.floor(dest.getX()), (int) Math.floor(dest.getY()), (int) Math.floor(dest.getZ())};
        if (m.getLocation().toVector().distanceSquared(dest) > 4 * 4 && BuilderWork.standable(m.getWorld(), goal[0], goal[1], goal[2])) {
            flyTo(m, w, goal);
            return;
        }
        w.path = null;
        moveSmart(m, w, dest);
    }

    private static void openDoor(Block b, Worker w) {
        if (!BuilderWork.openable(b) || !(b.getBlockData() instanceof org.bukkit.block.data.Openable o) || o.isOpen()) return;
        o.setOpen(true);
        b.setBlockData(o, true);
        b.getWorld().playSound(b.getLocation(), doorSound(b.getType(), true), 0.7f, 1f);
        w.openedDoors.add(new int[]{b.getX(), b.getY(), b.getZ()});
    }

    /** 지나간 문은 닫음 (all = 남은 것 모두) */
    private static void closeDoors(Worker w, boolean all) {
        if (w.openedDoors.isEmpty() || w.body == null) return;
        Location at = w.body.getLocation();
        java.util.Iterator<int[]> it = w.openedDoors.iterator();
        while (it.hasNext()) {
            int[] d = it.next();
            Block b = at.getWorld().getBlockAt(d[0], d[1], d[2]);
            if (!all && at.toVector().distanceSquared(new Vector(d[0] + 0.5, d[1], d[2] + 0.5)) < 2.5 * 2.5) continue;
            it.remove();
            if (b.getBlockData() instanceof org.bukkit.block.data.Openable o && o.isOpen()) {
                o.setOpen(false);
                b.setBlockData(o, true);
                b.getWorld().playSound(b.getLocation(), doorSound(b.getType(), false), 0.7f, 1f);
            }
        }
    }

    private static Sound doorSound(Material t, boolean open) {
        if (Tag.TRAPDOORS.isTagged(t)) return open ? Sound.BLOCK_WOODEN_TRAPDOOR_OPEN : Sound.BLOCK_WOODEN_TRAPDOOR_CLOSE;
        if (Tag.FENCE_GATES.isTagged(t)) return open ? Sound.BLOCK_FENCE_GATE_OPEN : Sound.BLOCK_FENCE_GATE_CLOSE;
        return open ? Sound.BLOCK_WOODEN_DOOR_OPEN : Sound.BLOCK_WOODEN_DOOR_CLOSE;
    }

    // ----- 유체 이탈 중 문 · 다락문 · 울타리 문 통과 -----

    private static boolean doorLike(Block b) {
        Material t = b.getType();
        return Tag.DOORS.isTagged(t) || Tag.TRAPDOORS.isTagged(t) || Tag.FENCE_GATES.isTagged(t);
    }

    /** 가려는 쪽이 문류로 막혀 있으면 문 너머로 옮겨 줌 */
    private void phaseDoors(Player p, Sel sel) {
        if (sel.phaseCooldown > 0) {
            sel.phaseCooldown--;
            return;
        }
        org.bukkit.Input in = p.getCurrentInput();
        int fwd = (in.isForward() ? 1 : 0) - (in.isBackward() ? 1 : 0);
        int side = (in.isRight() ? 1 : 0) - (in.isLeft() ? 1 : 0);
        int up = (in.isJump() ? 1 : 0) - (in.isSneak() ? 1 : 0);
        World world = p.getWorld();
        Location loc = p.getLocation();
        org.bukkit.util.BoundingBox box = p.getBoundingBox();
        if (fwd != 0 || side != 0) {
            Vector dir = AbilityUtil.horizontalForward(p).multiply(fwd).add(AbilityUtil.horizontalRight(p).multiply(side));
            if (dir.lengthSquared() > 1e-6) {
                dir.normalize();
                if (!AbilityUtil.canFit(world, box, dir.clone().multiply(0.3)) && blockedByDoor(world, box, dir.clone().multiply(0.3))) {
                    for (double d = 1.0; d <= 2.0; d += 0.25) {
                        Vector off = dir.clone().multiply(d);
                        if (AbilityUtil.canFit(world, box, off)) {
                            p.teleport(loc.clone().add(off));
                            sel.phaseCooldown = 6;
                            return;
                        }
                    }
                }
            }
        }
        if (up != 0) {
            Vector v = new Vector(0, up * 0.3, 0);
            if (!AbilityUtil.canFit(world, box, v) && blockedByDoor(world, box, v)) {
                for (double d = 1.0; d <= 2.6; d += 0.2) {
                    Vector off = new Vector(0, up * d, 0);
                    if (AbilityUtil.canFit(world, box, off)) {
                        p.teleport(loc.clone().add(off));
                        sel.phaseCooldown = 6;
                        return;
                    }
                }
            }
        }
    }

    /** 몸을 offset 만큼 옮겼을 때 부딪히는 블록이 문류뿐인지 */
    private static boolean blockedByDoor(World world, org.bukkit.util.BoundingBox box, Vector offset) {
        org.bukkit.util.BoundingBox moved = box.clone().shift(offset).expand(-0.01);
        boolean door = false;
        for (int x = (int) Math.floor(moved.getMinX()); x <= (int) Math.floor(moved.getMaxX()); x++)
            for (int y = (int) Math.floor(moved.getMinY()); y <= (int) Math.floor(moved.getMaxY()); y++)
                for (int z = (int) Math.floor(moved.getMinZ()); z <= (int) Math.floor(moved.getMaxZ()); z++) {
                    Block b = world.getBlockAt(x, y, z);
                    boolean hits = false;
                    for (org.bukkit.util.BoundingBox bb : b.getCollisionShape().getBoundingBoxes()) {
                        if (bb.clone().shift(x, y, z).overlaps(moved)) {
                            hits = true;
                            break;
                        }
                    }
                    if (!hits) continue;
                    if (!doorLike(b)) return false;
                    door = true;
                }
        return door;
    }

    // =========================================================================
    // 지형 기록 · 설치 (2026-12-08)
    // =========================================================================

    private int terrainLimit(Player p) {
        return TERRAIN_BASE.i() + (int) Math.max(0, Math.floor(StatBridge.getMagic(p)));
    }

    /** 지형 기록·설치에는 모양 창의 모드를 쓰지 않음 (설치는 부수고 놓기 · 재료 부족 무시 · 그래비티만 따름) */
    private static void plainSelection(Sel sel, boolean keepWork) {
        sel.onTop = sel.onCeiling = sel.replaceMode = sel.dirMode = false;
        sel.shovel = ShovelMode.OFF;
        sel.stripe = Stripe.OFF;
        sel.floor = true;
        if (!keepWork) sel.breakAndPlace = sel.ignoreShortage = sel.gravity = false;
    }

    private void startRecord(Player p, State s, Shape shape) {
        if (s.picked < 0 || s.sel != null) return;
        startSelection(p, s, true, shape);
        Sel sel = s.sel;
        if (sel == null) return;
        sel.record = true;
        plainSelection(sel, false);
        p.sendMessage(Component.text("기록할 구역을 「" + shape.label + "」 으로 고르세요. (좌클릭 - 첫 지점, 우클릭 꾹 - 둘째 지점 + 길이)", NamedTextColor.AQUA));
    }

    /** 기록 구역 안의 칸 (모양 그대로) */
    private List<int[]> recordCells(Sel sel) {
        return shapeCells(sel);
    }

    /** 기록할 블록 데이터 (빼는 칸이면 null). 두 칸짜리는 아래쪽·발쪽만, 물 머금음은 뺌. */
    private static BlockData recordData(Block b) {
        Material t = b.getType();
        if (t.isAir() || t.getHardness() < 0) return null;
        BlockData d = b.getBlockData();
        if (d instanceof Bisected bi && bi.getHalf() == Bisected.Half.TOP
                && (d instanceof org.bukkit.block.data.type.Door || isPlant(t))) return null;
        if (d instanceof org.bukkit.block.data.type.Bed bed && bed.getPart() == org.bukkit.block.data.type.Bed.Part.HEAD) return null;
        Material item = d.getPlacementMaterial();
        if (item == null || item.isAir() || !isBuildingMaterial(item)) return null;
        if (d instanceof org.bukkit.block.data.Waterlogged wl) wl.setWaterlogged(false);
        if (d instanceof org.bukkit.block.data.type.Piston piston) piston.setExtended(false);
        return d;
    }

    /** 기록할 수 없는 이유 (없으면 null) */
    private String recordProblem(Player p, Sel sel) {
        int[][] box = buildBox(sel);
        if (box == null) return "지점이 없습니다.";
        int[] lo = box[0], hi = box[1];
        long volume = (long) (hi[0] - lo[0] + 1) * (hi[1] - lo[1] + 1) * (hi[2] - lo[2] + 1);
        if (volume > buildMax(sel)) return "영역이 너무 큽니다.";
        int limit = terrainLimit(p);
        String key = sel.shape + java.util.Arrays.toString(lo) + java.util.Arrays.toString(hi) + "|" + sel.thickness + "|" + sel.sidesIndex
                + "|" + sel.rotation + "|" + limit + "|" + (sel.ticks / 40);
        if (!key.equals(sel.recordKey)) {
            sel.recordKey = key;
            World w = sel.anchor.getWorld();
            int n = 0;
            for (int[] c : recordCells(sel)) {
                if (recordData(w.getBlockAt(c[0], c[1], c[2])) != null && ++n > limit) break;
            }
            sel.recordCount = n;
        }
        if (sel.recordCount == 0) return "기록할 블록이 없습니다.";
        if (sel.recordCount > limit) return "블록이 너무 많습니다 (최대 " + limit + "개).";
        return null;
    }

    /** 지형 저장 칸 창 (record = 저장할 칸 고르기 / 아니면 불러올 지형 고르기). 파일은 비동기로 읽음 */
    private void openTerrainSlots(Player p, State s, boolean record) {
        UUID id = p.getUniqueId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            BuilderTerrainStorage.Header[] headers = new BuilderTerrainStorage.Header[BuilderTerrainStorage.SLOTS];
            for (int i = 0; i < headers.length; i++) {
                try {
                    headers[i] = terrains.header(id, i);
                } catch (java.io.IOException e) {
                    plugin.getLogger().warning("지형 파일을 읽지 못함 (" + id + " " + (i + 1) + "번) : " + e.getMessage());
                }
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!p.isOnline()) return;
                if (record ? s.sel == null || !s.sel.record || s.sel.phase != BuildPhase.CONFIRM
                        : s.menu != Menu.SUB || s.sel != null) return;
                Holder h = new Holder(id, false, record ? -4 : -5);
                Inventory inv = Bukkit.createInventory(h, 54,
                        Component.text(record ? "지형 기록 - 저장할 칸 선택" : "지형 설치 - 불러올 지형 선택"));
                h.inv = inv;
                h.headers = headers;
                for (int i = 0; i < headers.length; i++) inv.setItem(i, terrainIcon(headers[i], i, record));
                ItemStack wall = new ItemStack(Material.BARRIER);
                wall.editMeta(meta -> meta.customName(Component.text(" ")));
                for (int i = headers.length; i < 54; i++) inv.setItem(i, wall);
                p.openInventory(inv);
                p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1f);
            });
        });
    }

    private static ItemStack terrainIcon(BuilderTerrainStorage.Header h, int slot, boolean record) {
        if (h == null) {
            return option(Material.PAPER, (slot + 1) + "번 - 빈 칸", null, record ? "클릭 - 여기에 저장" : "저장된 지형이 없습니다");
        }
        BuilderTerrainStorage.Size size = h.size();
        return option(Material.WRITABLE_BOOK, h.name(), null, (slot + 1) + "번 칸",
                "블록 " + h.count() + "개 · 크기 " + size.x() + "×" + size.y() + "×" + size.z(),
                record ? "클릭 - 덮어쓰기" : "클릭 - 설치");
    }

    private void clickTerrainSlot(Player p, State s, Holder h, int slot) {
        BuilderTerrainStorage.Header old = h.headers[slot];
        if (h.store == -4) {
            Sel sel = s.sel;
            if (sel == null || !sel.record || sel.phase != BuildPhase.CONFIRM) return;
            sel.recordSlot = slot;
            sel.phase = BuildPhase.RECORD_NAME;
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.4f);
            Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
            p.sendMessage(Component.text("지형 이름을 채팅에 입력하세요. (최대 " + BuilderTerrainStorage.NAME_MAX + "자"
                    + (old != null ? ", 「" + old.name() + "」 덮어씀" : "") + ", F = 지점 다시 지정)", NamedTextColor.AQUA));
            return;
        }
        if (old == null) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
            return;
        }
        if (s.picked < 0 || s.workers[s.picked] != null) return;
        Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
        UUID id = p.getUniqueId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            BuilderTerrainStorage.Terrain t;
            try {
                t = terrains.load(id, slot);
            } catch (java.io.IOException e) {
                plugin.getLogger().warning("지형 파일을 읽지 못함 (" + id + " " + (slot + 1) + "번) : " + e.getMessage());
                Bukkit.getScheduler().runTask(plugin, () -> p.sendMessage(Component.text("지형 파일을 읽지 못했습니다.", NamedTextColor.RED)));
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> beginInstall(p, s, t));
        });
    }

    private void beginInstall(Player p, State s, BuilderTerrainStorage.Terrain t) {
        if (!p.isOnline() || p.isDead() || s.menu != Menu.SUB || s.sel != null || s.picked < 0 || s.workers[s.picked] != null) return;
        List<int[]> rel = new ArrayList<>();
        List<BlockData> base = new ArrayList<>();
        int broken = 0;
        for (BuilderTerrainStorage.Cell c : t.cells()) {
            BlockData d;
            try {
                d = Bukkit.createBlockData(c.data());
            } catch (IllegalArgumentException e) {
                broken++;
                continue;
            }
            Material item = d.getPlacementMaterial();
            if (item == null || item.isAir() || !isBuildingMaterial(item)) {
                broken++;
                continue;
            }
            rel.add(new int[]{c.pos().x(), c.pos().y(), c.pos().z()});
            base.add(d);
        }
        if (rel.isEmpty()) {
            p.sendMessage(Component.text("설치할 수 있는 블록이 없는 지형입니다.", NamedTextColor.RED));
            return;
        }
        startSelection(p, s, true, Shape.BOX_FULL);
        Sel sel = s.sel;
        if (sel == null) return;
        plainSelection(sel, true);
        sel.install = rel;
        sel.instBase = base;
        sel.instX = t.header().size().x();
        sel.instZ = t.header().size().z();
        sel.installName = t.header().name();
        sel.phase = BuildPhase.INSTALL;
        p.sendMessage(Component.text("「" + sel.installName + "」 : 좌클릭 - 기준 블록, 우클릭 - 90° 회전, Q - 시작, F - 취소", NamedTextColor.AQUA));
        if (broken > 0) p.sendMessage(Component.text("지금 서버에 없는 블록 " + broken + "개는 빼고 설치해요.", NamedTextColor.GOLD));
    }

    /** 기준점 + 내가 있는 사분면 + 회전 → 놓일 칸 (모양은 뒤집지 않고 내 쪽으로 밀기만) */
    private static void placeInstall(Player p, Sel sel) {
        int sx = p.getLocation().getX() >= sel.a[0] + 0.5 ? 1 : -1;
        int sz = p.getLocation().getZ() >= sel.a[2] + 0.5 ? 1 : -1;
        int rot = sel.instRot;
        int w = rot % 2 == 0 ? sel.instX : sel.instZ, d = rot % 2 == 0 ? sel.instZ : sel.instX;
        int baseX = sx > 0 ? sel.a[0] : sel.a[0] - (w - 1);
        int baseZ = sz > 0 ? sel.a[2] : sel.a[2] - (d - 1);
        org.bukkit.block.structure.StructureRotation sr = org.bukkit.block.structure.StructureRotation.values()[rot];
        World world = sel.anchor.getWorld();
        sel.instCells = new ArrayList<>(sel.install.size());
        sel.instData = new ArrayList<>(sel.install.size());
        for (int i = 0; i < sel.install.size(); i++) {
            int[] c = sel.install.get(i);
            int x = c[0], z = c[2];
            int rx = switch (rot) {
                case 1 -> sel.instZ - 1 - z;
                case 2 -> sel.instX - 1 - x;
                case 3 -> z;
                default -> x;
            };
            int rz = switch (rot) {
                case 1 -> x;
                case 2 -> sel.instZ - 1 - z;
                case 3 -> sel.instX - 1 - x;
                default -> z;
            };
            int y = sel.a[1] + c[1];
            if (y < world.getMinHeight() || y >= world.getMaxHeight()) continue;
            BlockData data = sel.instBase.get(i).clone();
            if (rot != 0) data.rotate(sr);
            sel.instCells.add(new int[]{baseX + rx, y, baseZ + rz});
            sel.instData.add(data);
        }
    }

    private void tickInstall(Player p, State s, Sel sel) {
        if (sel.a == null) {
            for (BlockDisplay d : sel.cells) d.remove();
            sel.cells.clear();
            sel.previewKey = null;
            return;
        }
        int sx = p.getLocation().getX() >= sel.a[0] + 0.5 ? 1 : -1;
        int sz = p.getLocation().getZ() >= sel.a[2] + 0.5 ? 1 : -1;
        String key = java.util.Arrays.toString(sel.a) + sx + sz + "|" + sel.instRot + "|" + (sel.ticks / 20);
        if (key.equals(sel.cellsKey)) return;
        sel.cellsKey = key;
        placeInstall(p, sel);
        sel.needed = sel.instCells.size();
        boolean red = !sel.ignoreShortage && !installShortage(p, s, installNeeds(sel)).isEmpty();
        showCells(p, sel, sel.instCells, red, key);
    }

    private static Map<Material, Integer> installNeeds(Sel sel) {
        Map<Material, Integer> need = new java.util.LinkedHashMap<>();
        for (BlockData d : sel.instData) need.merge(d.getPlacementMaterial(), 1, Integer::sum);
        return need;
    }

    /** 모자란 재료 "이름 × 개수" 목록 */
    private List<String> installShortage(Player p, State s, Map<Material, Integer> need) {
        List<String> lack = new ArrayList<>();
        for (Map.Entry<Material, Integer> en : need.entrySet()) {
            int have = count(p, s, en.getKey());
            if (have < en.getValue()) lack.add(KoreanNames.of(en.getKey()) + " × " + (en.getValue() - have));
        }
        return lack;
    }

    private void tryStartInstall(Player p, State s) {
        Sel sel = s.sel;
        AbilityManager m = plugin.getAbilityManager();
        if (sel.a == null) {
            m.flashError(p, "좌클릭으로 기준 블록을 먼저 정해주세요");
            return;
        }
        placeInstall(p, sel);
        World world = sel.anchor.getWorld();
        Map<Long, BuildRules> rules = new HashMap<>();
        List<int[]> solid = new ArrayList<>(), soft = new ArrayList<>();
        Map<Material, Integer> need = new java.util.LinkedHashMap<>();
        for (int i = 0; i < sel.instCells.size(); i++) {
            int[] c = sel.instCells.get(i);
            BlockData d = sel.instData.get(i);
            Block b = world.getBlockAt(c[0], c[1], c[2]);
            if (b.getBlockData().matches(d)) continue;                     // 이미 같은 블록
            if (!isOpen(b) && !(sel.breakAndPlace && b.getType().getHardness() >= 0
                    && !(b.getState(false) instanceof Container))) continue;   // 막힌 칸 (부수고 놓기가 아니면 건너뜀)
            Material item = d.getPlacementMaterial();
            rules.put(pack(c[0], c[1], c[2]), new BuildRules(item, d, ShovelMode.OFF, false, false, false, null,
                    sel.breakAndPlace, sel.gravity));
            (d.getMaterial().isSolid() ? solid : soft).add(c);
            need.merge(item, 1, Integer::sum);
        }
        if (rules.isEmpty()) {
            m.flashError(p, "설치할 칸이 없습니다 (이미 같거나 막혀 있음)");
            return;
        }
        if (!sel.ignoreShortage) {
            List<String> lack = installShortage(p, s, need);
            if (!lack.isEmpty()) {
                m.flashError(p, "재료가 부족합니다");
                p.sendMessage(Component.text("재료가 부족해서 설치를 시작할 수 없습니다.", NamedTextColor.RED));
                for (String line : lack) p.sendMessage(Component.text("  " + line, NamedTextColor.RED));
                return;
            }
        }
        int slot = sel.worker;
        String name = sel.installName;
        Location spawnAt = sel.decoy != null && sel.decoy.isValid() ? sel.decoy.getLocation() : sel.anchor;
        exitMenu(p, s);
        // 받침이 필요한 블록 (횃불·식물·문 등) 은 단단한 블록을 다 지은 뒤에
        List<int[]> order = buildOrder(solid, spawnAt.getBlockX(), spawnAt.getBlockZ());
        int[] last = order.isEmpty() ? new int[]{spawnAt.getBlockX(), 0, spawnAt.getBlockZ()} : order.get(order.size() - 1);
        order.addAll(buildOrder(soft, last[0], last[2]));
        Worker w = new Worker();
        w.kind = Kind.BUILD;
        w.build = order;
        w.terrain = rules;
        int[] first = order.get(0);
        w.rules = rules.get(pack(first[0], first[1], first[2]));
        w.ignoreShortage = sel.ignoreShortage;
        w.body = spawnWorker(p, slot, spawnAt);
        s.workers[slot] = w;
        startWorkerTask(p, s, slot, w);
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 0.6f, 1.5f);
        p.sendMessage(Component.text("「" + name + "」 설치를 시작합니다. (" + order.size() + "칸)", NamedTextColor.GREEN));
    }

    private void saveTerrain(Player p, State s, String name) {
        Sel sel = s.sel;
        int len = name.codePointCount(0, name.length());
        if (name.isBlank() || len > BuilderTerrainStorage.NAME_MAX) {
            p.sendMessage(Component.text("이름은 1 ~ " + BuilderTerrainStorage.NAME_MAX + "자로 입력해주세요.", NamedTextColor.RED));
            return;
        }
        if (buildBox(sel) == null || sel.recordSlot < 0) return;
        World w = sel.anchor.getWorld();
        List<int[]> found = new ArrayList<>();
        List<String> datas = new ArrayList<>();
        int[] lo = null, hi = null;
        for (int[] c : recordCells(sel)) {
            BlockData d = recordData(w.getBlockAt(c[0], c[1], c[2]));
            if (d == null) continue;
            found.add(c);
            datas.add(d.getAsString());
            lo = lo == null ? c.clone() : min(lo, c);
            hi = hi == null ? c.clone() : max(hi, c);
        }
        List<BuilderTerrainStorage.Cell> cells = new ArrayList<>(found.size());
        for (int i = 0; i < found.size(); i++) {
            int[] c = found.get(i);
            cells.add(new BuilderTerrainStorage.Cell(new BuilderTerrainStorage.Position(c[0] - lo[0], c[1] - lo[1], c[2] - lo[2]), datas.get(i)));
        }
        int limit = terrainLimit(p);
        if (cells.isEmpty() || cells.size() > limit) {
            sel.phase = BuildPhase.CONFIRM;
            sel.recordKey = null;
            String problem = cells.isEmpty() ? "기록할 블록이 없습니다." : "블록이 너무 많습니다 (" + cells.size() + " / 최대 " + limit + "개).";
            sel.buildError = problem;
            p.sendMessage(Component.text("" + problem, NamedTextColor.RED));
            return;
        }
        BuilderTerrainStorage.Header h = new BuilderTerrainStorage.Header(name, java.time.Instant.now(),
                new BuilderTerrainStorage.Size(hi[0] - lo[0] + 1, hi[1] - lo[1] + 1, hi[2] - lo[2] + 1), cells.size());
        BuilderTerrainStorage.Terrain t = new BuilderTerrainStorage.Terrain(h, cells);
        int slot = sel.recordSlot;
        UUID id = p.getUniqueId();
        exitMenu(p, s);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                terrains.save(id, slot, t);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    p.sendMessage(Component.text("지형 「" + name + "」 을(를) " + (slot + 1) + "번 칸에 저장했어요. (블록 "
                            + cells.size() + "개)", NamedTextColor.GREEN));
                    p.playSound(p.getLocation(), Sound.ITEM_BOOK_PUT, 1f, 1f);
                });
            } catch (java.io.IOException e) {
                plugin.getLogger().warning("지형 저장 실패 (" + id + " " + (slot + 1) + "번) : " + e.getMessage());
                Bukkit.getScheduler().runTask(plugin, () -> p.sendMessage(Component.text("지형을 저장하지 못했습니다.", NamedTextColor.RED)));
            }
        });
    }

    private void tryStartBuild(Player p, State s) {
        Sel sel = s.sel;
        List<int[]> cells = buildCells(sel);
        String problem = buildProblem(p, s, cells);
        if (problem != null) {
            sel.buildError = problem;
            plugin.getAbilityManager().flashError(p, problem);
            return;
        }
        int slot = sel.worker;
        Location spawnAt = sel.decoy != null && sel.decoy.isValid() ? sel.decoy.getLocation() : sel.anchor;
        exitMenu(p, s);                                          // 나는 원래 자리로
        // 💡 재료는 미리 빼지 않고 실제로 한 칸 놓을 때마다 1개씩 뺌 (못 놓은 칸 재료가 사라지는 일 없음)
        Worker w = new Worker();
        w.kind = Kind.BUILD;
        w.build = buildOrder(cells, spawnAt.getBlockX(), spawnAt.getBlockZ());
        w.rules = sel.rules();
        w.ignoreShortage = sel.ignoreShortage;
        w.shovelStartSlot = sel.shovelStartSlot;
        w.body = spawnWorker(p, slot, spawnAt);
        s.workers[slot] = w;
        startWorkerTask(p, s, slot, w);
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 0.6f, 1.5f);
    }

    /**
     * 건축 순서 (2026-12-06 사용자 : 왔다 갔다 줄이기) — 아래층부터, 같은 층 안에서는 "지금 칸에서 가장 가까운 남은 칸" 을 다음으로.
     * 거리가 같으면 방금 가던 방향을 그대로 이어감 → 네모는 바깥에서 안으로 도는 나선, 동그라미는 둘레를 따라 돎.
     * 다음 층은 이전 층 마지막 칸 근처에서 시작. 가까운 칸 찾기는 칸 격자에서 고리 모양으로 넓혀 가며 (큰 판도 빠르게)
     */
    private static List<int[]> buildOrder(List<int[]> cells, int startX, int startZ) {
        java.util.TreeMap<Integer, List<int[]>> layers = new java.util.TreeMap<>();
        for (int[] c : cells) layers.computeIfAbsent(c[1], k -> new ArrayList<>()).add(c);
        List<int[]> out = new ArrayList<>(cells.size());
        int cx = startX, cz = startZ, dx = 0, dz = 0;
        for (List<int[]> layer : layers.values()) {
            int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
            for (int[] c : layer) {
                minX = Math.min(minX, c[0]);
                maxX = Math.max(maxX, c[0]);
                minZ = Math.min(minZ, c[2]);
                maxZ = Math.max(maxZ, c[2]);
            }
            int w = maxX - minX + 1, h = maxZ - minZ + 1;
            int[][] grid = new int[w][h];                       // 0 = 없음, 아니면 layer 번호 + 1
            for (int i = 0; i < layer.size(); i++) grid[layer.get(i)[0] - minX][layer.get(i)[2] - minZ] = i + 1;
            for (int left = layer.size(); left > 0; left--) {
                int bx = 0, bz = 0;
                long bestD = Long.MAX_VALUE;
                boolean bestStraight = false;
                int maxR = Math.max(Math.max(Math.abs(cx - minX), Math.abs(cx - maxX)), Math.max(Math.abs(cz - minZ), Math.abs(cz - maxZ)));
                for (int r = 0; r <= maxR; r++) {
                    if ((long) r * r > bestD) break;                // 이 고리의 칸은 모두 r 이상 떨어짐
                    int x0 = Math.max(minX, cx - r), x1 = Math.min(maxX, cx + r), z0 = Math.max(minZ, cz - r), z1 = Math.min(maxZ, cz + r);
                    for (int x = x0; x <= x1; x++) {
                        boolean edgeX = x == cx - r || x == cx + r;
                        for (int z = z0; z <= z1; z++) {
                            if (!edgeX && z != cz - r && z != cz + r) {   // 고리 안쪽은 건너뜀
                                if (cz + r > z1) break;
                                z = cz + r - 1;
                                continue;
                            }
                            if (grid[x - minX][z - minZ] == 0) continue;
                            long ddx = x - cx, ddz = z - cz, d = ddx * ddx + ddz * ddz;
                            boolean straight = ddx == dx && ddz == dz;
                            if (d < bestD || (d == bestD && straight && !bestStraight)) {
                                bestD = d;
                                bx = x;
                                bz = z;
                                bestStraight = straight;
                            }
                        }
                    }
                }
                out.add(layer.get(grid[bx - minX][bz - minZ] - 1));
                grid[bx - minX][bz - minZ] = 0;
                dx = bx - cx;
                dz = bz - cz;
                cx = bx;
                cz = bz;
            }
        }
        return out;
    }

    /** 모양의 칸 중 실제 작업 칸. 눈은 설치 위치로 옮기고 키 큰 식물은 윗칸을 함께 확보. */
    private List<int[]> buildCells(Sel sel) {
        BuildRules rules = sel.rules();
        World world = sel.anchor.getWorld();
        List<int[]> cells = new ArrayList<>();
        BlockFace partner = rules.partnerFace();
        Set<Long> occupied = rules.snow() || partner != null ? new HashSet<>() : null;
        for (int[] pos : shapeCells(sel)) {
            Block at = world.getBlockAt(pos[0], pos[1], pos[2]);
            if (rules.snow() && at.getType().isSolid()) {
                if (pos[1] + 1 >= world.getMaxHeight()) continue;
                at = at.getRelative(BlockFace.UP);
                pos = new int[]{pos[0], pos[1] + 1, pos[2]};
            }
            if (!cellOk(at, rules)) continue;
            if (occupied != null && !occupied.add(pack(pos[0], pos[1], pos[2]))) continue;
            if (partner != null) {
                int[] o = {pos[0] + partner.getModX(), pos[1] + partner.getModY(), pos[2] + partner.getModZ()};
                if (!occupied.add(pack(o[0], o[1], o[2]))) continue;
            }
            cells.add(pos);
        }
        return cells;
    }

    /** 모양 자체의 칸. 같은 기둥은 아래부터 순회하여 두 칸짜리 식물의 충돌도 검사할 수 있게 함. */
    private List<int[]> shapeCells(Sel sel) {
        List<int[]> out = new ArrayList<>();
        int[][] box = buildBox(sel);
        if (box == null) return out;
        int[] lo = box[0], hi = box[1];
        int polygon = sel.shape.polygonSides;
        int third = polygon == 0 || (polygon == 3 && sel.extent == 0) ? sel.fixedAxis : 1;
        boolean rotateWall = polygon == 3 && third != 1 && sel.rotation != 0;
        int ax1 = third == 0 ? (polygon == 3 ? 2 : 1) : 0;
        int ax2 = third == 2 || (third == 0 && polygon == 3) ? 1 : 2;
        int n1 = hi[ax1] - lo[ax1] + 1, n2 = hi[ax2] - lo[ax2] + 1, n3 = hi[third] - lo[third] + 1;
        if ((long) n1 * n2 * n3 > buildMax(sel)) return out;
        int[] stripeLo = lo, stripeHi = hi;
        if (rotateWall) {
            int[] cornerA = rotateWallTriangle(lo, lo, hi, sel.rotation);
            int[] cornerB = rotateWallTriangle(hi, lo, hi, sel.rotation);
            stripeLo = min(cornerA, cornerB);
            stripeHi = max(cornerA, cornerB);
        }
        int longAxis = stripeHi[0] - stripeLo[0] >= stripeHi[2] - stripeLo[2] ? 0 : 2;
        int stripeAxis = sel.stripe == Stripe.VERTICAL ? longAxis : hi[1] > lo[1] ? 1 : 2 - longAxis;
        World world = sel.anchor.getWorld();
        int t = sel.shape.needsThickness ? sel.thickness : 0;
        int sides = SIDES[sel.sidesIndex];
        double angle = Math.toRadians(sel.rotation);
        int[] pos = new int[3];
        for (int i = 0; i < n1; i++) {
            for (int j = 0; j < n2; j++) {
                if (polygon > 0 && !inBuildPolygon(polygon, i, j, n1, n2, 0, third == 1 ? sel.rotation : 0, angle)) continue;
                boolean rim = polygon > 0 && t > 0
                        && !inBuildPolygon(polygon, i, j, n1, n2, t, third == 1 ? sel.rotation : 0, angle);
                for (int k = 0; k < n3; k++) {
                    pos[ax1] = lo[ax1] + i;
                    pos[ax2] = lo[ax2] + j;
                    pos[third] = lo[third] + k;
                    int y = pos[1] - lo[1];
                    boolean cap = hasHorizontalCap(y, hi[1] - lo[1] + 1, t, sel.floor);
                    if (polygon > 0) {
                        if (t > 0 && !rim && (third != 1 || !cap)) continue;
                    } else if (sel.shape == Shape.BOX_HOLLOW) {
                        if (!cap && Math.min(pos[0] - lo[0], hi[0] - pos[0]) >= t
                                && Math.min(pos[2] - lo[2], hi[2] - pos[2]) >= t) continue;
                    } else {
                        int kk = sel.extent >= 0 ? k : n3 - 1 - k;  // 0 = 첫 판 쪽
                        boolean base = sel.floor || third != 1 || sel.extent < 0;
                        if (!inShape(sel.shape, i, j, kk, n1, n2, n3, t, sides, base)) continue;
                    }
                    int[] cell = rotateWall ? rotateWallTriangle(pos, lo, hi, sel.rotation) : pos;
                    if (sel.stripe != Stripe.OFF && ((cell[stripeAxis] - stripeLo[stripeAxis]) & 1) != 0) continue;
                    if (cell[1] >= world.getMinHeight() && cell[1] < world.getMaxHeight()) out.add(cell == pos ? pos.clone() : cell);
                }
            }
        }
        return out;
    }

    private static boolean hasHorizontalCap(int y, int height, int thickness, boolean floor) {
        return (floor && y < thickness) || (y > 0 && height - 1 - y < thickness);
    }

    /** 수직 삼각형은 위아래를 유지하고 수평 중심을 기준으로 판 자체를 돌림. */
    private static int[] rotateWallTriangle(int[] pos, int[] lo, int[] hi, int rotation) {
        int centerX = lo[0] + hi[0], centerZ = lo[2] + hi[2];
        int x = 2 * pos[0] - centerX, z = 2 * pos[2] - centerZ;
        return switch (rotation) {
            case 90 -> new int[]{Math.floorDiv(centerX - z, 2), pos[1], Math.floorDiv(centerZ + x, 2)};
            case 180 -> new int[]{Math.floorDiv(centerX - x, 2), pos[1], Math.floorDiv(centerZ - z, 2)};
            case 270 -> new int[]{Math.floorDiv(centerX + z, 2), pos[1], Math.floorDiv(centerZ - x, 2)};
            default -> pos.clone();
        };
    }

    /** 삼각형은 판에 맞춘 이등변, 오각·육각은 가로·세로 중 짧은 쪽에 내접. */
    private static boolean inBuildPolygon(int sides, int i, int j, int n1, int n2, int inset, int rotation, double angle) {
        double r1 = n1 / 2.0 - inset, r2 = n2 / 2.0 - inset;
        if (r1 <= 0 || r2 <= 0) return false;
        double x = i + 0.5 - n1 / 2.0, z = j + 0.5 - n2 / 2.0;
        if (sides != 3) {
            double radius = Math.min(r1, r2);
            return inPolygon(x / radius, z / radius, sides, angle);
        }
        double u = x / r1, v = z / r2;
        double across = rotation == 90 || rotation == 270 ? v : u;
        double along = switch (rotation) {
            case 90 -> -u;
            case 180 -> -v;
            case 270 -> u;
            default -> v;
        };
        double halfCell = 0.5 / (rotation == 90 || rotation == 270 ? r2 : r1);
        return along >= -1 && along <= 1 && Math.abs(across) <= (1 - along) / 2 + halfCell;
    }

    /** (i, j) = 판 안 위치, k = 판에서 떨어진 정도 (0 = 첫 판). n = 각 크기, t = 두께 */
    private static boolean inShape(Shape shape, int i, int j, int k, int n1, int n2, int n3, int t, int sides, boolean base) {
        switch (shape) {
            case BOX_FULL -> {
                return true;
            }
            case BOX_FRAME -> {
                int edges = (i < t || i > n1 - 1 - t ? 1 : 0) + (j < t || j > n2 - 1 - t ? 1 : 0) + (k < t || k > n3 - 1 - t ? 1 : 0);
                return edges >= 2;
            }
            case SPHERE_FULL, SPHERE_HOLLOW -> {
                double r1 = n1 / 2.0, r2 = n2 / 2.0, r3 = n3 / 2.0;
                double x = (i + 0.5 - r1), y = (j + 0.5 - r2), z = (k + 0.5 - r3);
                boolean outer = sq(x / r1) + sq(y / r2) + sq(z / r3) <= 1.0;
                if (!outer || shape == Shape.SPHERE_FULL) return outer;
                double q1 = r1 - t, q2 = r2 - t, q3 = r3 - t;
                if (q1 <= 0 || q2 <= 0 || q3 <= 0) return true;
                return sq(x / q1) + sq(y / q2) + sq(z / q3) > 1.0;
            }
            case PYRAMID_FULL, PYRAMID_HOLLOW -> {
                double f = 1.0 - (k + 0.5) / n3;                     // 첫 판 = 바닥, 멀어질수록 좁아짐
                double h1 = n1 / 2.0 * f, h2 = n2 / 2.0 * f;
                double x = Math.abs(i + 0.5 - n1 / 2.0), y = Math.abs(j + 0.5 - n2 / 2.0);
                boolean outer = x <= h1 + 0.5 && y <= h2 + 0.5;
                if (!outer || shape == Shape.PYRAMID_FULL) return outer;
                if (base && k < t) return true;                      // 바닥
                return !(x <= h1 + 0.5 - t && y <= h2 + 0.5 - t);
            }
            case CYLINDER_FULL, CYLINDER_HOLLOW -> {
                double r1 = n1 / 2.0, r2 = n2 / 2.0;
                double x = i + 0.5 - r1, y = j + 0.5 - r2;
                boolean outer = inPolygon(x / r1, y / r2, sides, 0);
                if (!outer || shape == Shape.CYLINDER_FULL) return outer;
                double q1 = r1 - t, q2 = r2 - t;
                if (q1 <= 0 || q2 <= 0) return true;
                return !inPolygon(x / q1, y / q2, sides, 0);
            }
        }
        return false;
    }

    /** 단위원 안에 내접한 정 N각형 안인지 */
    private static boolean inPolygon(double x, double y, int n, double angle) {
        double r = Math.sqrt(x * x + y * y);
        if (r < 1e-9) return true;
        double seg = Math.PI * 2 / n;
        double a = (Math.atan2(y, x) - angle + 4 * Math.PI) % (2 * Math.PI);
        double local = (a % seg) - seg / 2;
        double edge = Math.cos(seg / 2) / Math.cos(local);
        return r <= edge + 1e-9;
    }

    private static double sq(double v) {
        return v * v;
    }

    private void tickBuild(Player owner, State s, int slot, Worker w) {
        Mannequin m = w.body;
        World world = m.getWorld();
        if (w.index >= w.build.size()) {
            owner.sendMessage(Component.text((slot + 1) + "번 마네킹이 건축을 완료했어요.", NamedTextColor.GREEN));
            finishWorker(owner, s, slot, true);
            return;
        }
        int[] c = w.build.get(w.index);
        Block blk = world.getBlockAt(c[0], c[1], c[2]);
        if (w.terrain != null) w.rules = w.terrain.get(pack(c[0], c[1], c[2]));   // 지형 설치 : 칸마다 다른 블록
        BuildRules rules = w.rules;
        if (!cellOk(blk, rules)) {
            nextBuildCell(blk, w);
            return;
        }
        if (rules.shovel() == ShovelMode.OFF && !hasBuildMaterial(owner, s, slot, w)) {
            if (w.miningData != null) resetBuildMining(blk, w);
            return;
        }
        Vector center = new Vector(c[0] + 0.5, c[1] + 0.5, c[2] + 0.5);
        Vector eye = m.getLocation().toVector().add(new Vector(0, 1.5, 0));
        // 2026-12-06 : 손이 닿는 끝에서 멈췄다 놓고 다시 걷기를 반복하면 앞으로 지을 때 느림
        //   → 몇 칸 앞 칸 쪽으로 계속 걸으면서, 손이 닿으면 걷는 중에도 놓음 (가까우면 멈춰 서서 놓음)
        int[] ahead = w.build.get(Math.min(w.build.size() - 1, w.index + BUILD_LOOKAHEAD));
        Vector walkTo = new Vector(ahead[0] + 0.5, ahead[1] + 1, ahead[2] + 0.5);
        // 2026-12-08 : 앞 칸이 지금 칸에서 멀면 (물 위 등 순서가 건너뛸 때) 앞 칸에 도착해도 지금 칸에 손이 안 닿아
        //   제자리에 멈춰 버림 (도착하면 막힘 순간이동도 초기화됨) → 그럴 땐 지금 칸 위로 감
        if (walkTo.clone().add(new Vector(0, 1.5, 0)).distance(center) > WORK_REACH.d() - 0.5)
            walkTo = new Vector(c[0] + 0.5, c[1] + 1, c[2] + 0.5);
        double reach = eye.distance(center);
        if (reach > WORK_REACH.d()) {
            travel(m, w, walkTo);                               // 멀면 길찾기
            return;
        }
        w.stuck = 0;
        if (rules.breakAndPlace() && !isOpen(blk)) {
            face(m, center);
            tickBuildMining(owner, s, w, blk);
            return;
        }
        if (w.miningData != null) resetBuildMining(blk, w);
        if (reach > BUILD_WALK_KEEP) moveSmart(m, w, walkTo);
        face(m, center);
        holdItem(m, new ItemStack(rules.item()));
        if (w.placeNeed == 0) w.placeNeed = workTicks(owner, w, BUILD_INTERVAL.i(), false);
        if (++w.progress < w.placeNeed) return;
        if (rules.shovel() != ShovelMode.OFF) {
            ShovelSlot shovel = findShovel(owner, s, rules.item(), w.shovelStartSlot);
            if (shovel == null) {
                owner.sendMessage(Component.text("" + shovelShortage(rules.item()), NamedTextColor.RED));
                finishWorker(owner, s, slot, true);
                return;
            }
            if (placeBuild(owner, s, blk, rules, null) == Placement.PLACED) {
                wearShovel(owner, s, shovel);
                m.swingMainHand();
            }
        } else if (rules.item() == Material.BONE_MEAL) {
            if (blk.applyBoneMeal(BlockFace.UP)) {
                take(owner, s, rules.item(), 1);
                m.swingMainHand();
            }
        } else {
            Placement placement = placeBuild(owner, s, blk, rules, null);
            if (placement == Placement.SHORTAGE) return;
            if (placement == Placement.PLACED) m.swingMainHand();
        }
        nextBuildCell(blk, w);
    }

    private boolean hasBuildMaterial(Player owner, State s, int slot, Worker w) {
        Material item = w.rules.item();
        if (count(owner, s, item) > 0) {
            w.shortageSince = 0;
            return true;
        }
        if (!w.ignoreShortage) {
            owner.sendMessage(Component.text("" + KoreanNames.of(item) + " 재료가 떨어져서 마네킹 "
                    + (slot + 1) + "번이 건축을 멈춥니다.", NamedTextColor.RED));
            finishWorker(owner, s, slot, true);
            return false;
        }
        long now = System.currentTimeMillis();
        if (w.shortageSince == 0) {
            w.shortageSince = now;
            owner.sendMessage(Component.text("" + KoreanNames.of(item) + " 재료를 기다립니다. (최대 10분)", NamedTextColor.YELLOW));
        } else if (now - w.shortageSince >= BUILD_SHORTAGE_MS.l()) {
            owner.sendMessage(Component.text("재료가 부족하여 하던 작업이 중단되었습니다", NamedTextColor.RED));
            finishWorker(owner, s, slot, true);
        }
        return false;
    }

    private void tickBuildMining(Player owner, State s, Worker w, Block blk) {
        Inventory inv = tools(owner, s);
        BlockData data = blk.getBlockData();
        if (w.miningData == null || !data.equals(w.miningData)
                || !w.miningTool.equals(inv.getItem(w.curTool))) {
            resetBuildMining(blk, w);
            w.curTool = chooseTool(blk, inv);
            if (w.curTool < 0) {
                nextBuildCell(blk, w);
                return;
            }
            w.miningData = data;
            w.miningTool = inv.getItem(w.curTool).clone();
            w.needed = workTicks(owner, w, breakTicks(blk, w.miningTool), true);
        }
        holdItem(w.body, w.miningTool);
        if (!animateMining(blk, w)) return;
        if (!allowWorkerBreak(blk, owner) || !blk.getBlockData().equals(data)) {
            nextBuildCell(blk, w);
            return;
        }
        if (count(owner, s, w.rules.item()) <= 0) {
            resetBuildMining(blk, w);
            return;
        }
        List<ItemStack> drops = miningDrops(blk, w.miningTool, owner);
        holdItem(w.body, new ItemStack(w.rules.item()));
        Placement placement = placeBuild(owner, s, blk, w.rules, data);
        if (placement == Placement.SHORTAGE) {
            resetBuildMining(blk, w);
            return;
        }
        if (placement == Placement.PLACED) {
            if (w.miningTool.equals(inv.getItem(w.curTool))) wearTool(owner, s, w.curTool);
            for (ItemStack drop : drops) giveOrDrop(owner, drop);
            w.body.swingMainHand();
        }
        nextBuildCell(blk, w);
    }

    private static void resetBuildMining(Block blk, Worker w) {
        if (w.miningData != null) showMiningDamage(blk, w.body, 0);
        w.miningData = null;
        w.miningTool = null;
        w.progress = 0;
        w.placeNeed = 0;
    }

    private static void nextBuildCell(Block blk, Worker w) {
        resetBuildMining(blk, w);
        w.index++;
    }

    /** 보호 플러그인이 허용한 설치만 확정. 두 칸짜리 식물과 부수고 놓기는 함께 되돌림. */
    private Placement placeBuild(Player owner, State s, Block blk, BuildRules rules, BlockData brokenData) {
        BlockState before = blk.getState();
        Block below = blk.getRelative(BlockFace.DOWN);
        ItemStack item = new ItemStack(rules.item());
        BlockData data = rules.data();
        boolean physics = !rules.gravity();
        if (brokenData != null) blk.setType(Material.AIR, false);
        BlockState upperBefore = null;
        BlockPlaceEvent event;
        BlockFace partner = rules.partnerFace();
        if (partner != null) {                                  // 두 칸짜리 (키 큰 식물 · 문 · 침대)
            Block upper = blk.getRelative(partner);
            upperBefore = upper.getState();
            BlockData lower = rules.mainData();
            BlockData top = rules.partnerData();
            blk.setBlockData(lower, false);
            if (rules.tallPlant() && !top.isSupported(upper)) {
                before.update(true, false);
                return Placement.SKIPPED;
            }
            upper.setBlockData(top, physics);
            event = new BlockMultiPlaceEvent(List.of(before, upperBefore), below, item, owner, true, EquipmentSlot.HAND);
        } else {
            blk.setBlockData(data, physics);
            event = new BlockPlaceEvent(blk, before, below, item, owner, true, EquipmentSlot.HAND);
        }
        callWorkerEvent(event);
        boolean skipped = event.isCancelled() || !event.canBuild();
        boolean shortage = !skipped && rules.shovel() == ShovelMode.OFF && !take(owner, s, rules.item(), 1);
        if (skipped || shortage) {
            if (upperBefore != null) upperBefore.update(true, false);
            before.update(true, false);
            return skipped ? Placement.SKIPPED : Placement.SHORTAGE;
        }
        Material old = before.getType();
        if (rules.replace() && old.isItem() && !old.isAir()) giveOrDrop(owner, new ItemStack(old));
        if (brokenData != null) playMiningBreak(blk, brokenData);
        blk.getWorld().playSound(blk.getLocation(), data.getSoundGroup().getPlaceSound(), 0.6f, 1f);
        return Placement.PLACED;
    }

    private ShovelSlot findShovel(Player owner, State s, Material type, int preferred) {
        PlayerInventory bag = owner.getInventory();
        if (s.buttonsOn && s.saved != null && usableShovel(s.saved[preferred], type)) return new ShovelSlot(null, preferred);
        if (usableShovel(bag.getItem(preferred), type)) return new ShovelSlot(bag, preferred);
        ItemStack[] contents = bag.getStorageContents();
        for (int i = 0; i < contents.length; i++) {
            if (usableShovel(contents[i], type)) return new ShovelSlot(bag, i);
        }
        if (s.buttonsOn && s.saved != null) {
            for (int i = 0; i < s.saved.length; i++) {
                if (usableShovel(s.saved[i], type)) return new ShovelSlot(null, i);
            }
        }
        Inventory inv = tools(owner, s);
        for (int i = 0; i < inv.getSize(); i++) {
            if (usableShovel(inv.getItem(i), type)) return new ShovelSlot(inv, i);
        }
        return null;
    }

    private static boolean usableShovel(ItemStack it, Material type) {
        return it != null && it.getType() == type && remainingDurability(it) > 0;
    }

    private void wearShovel(Player owner, State s, ShovelSlot source) {
        ItemStack shovel = source.item(s);
        if (shovel == null || !shovel.getType().name().endsWith("_SHOVEL") || sparesTool(owner)) return;
        ItemStack worn = wornTool(owner, shovel);
        if (source.inventory() == null) {
            s.saved[source.slot()] = worn;
            hotbar.updateSaved(owner, s.saved);
        } else {
            source.inventory().setItem(source.slot(), worn);
            if (source.inventory() == s.tools) saveTools(owner, s);
        }
    }

    private static String shovelShortage(Material type) {
        return KoreanNames.of(type) + " 내구도가 남아 있지 않아 작업을 할 수 없습니다.";
    }

    /** 손에 든 재료 (삽 모드면 삽, 나머지는 건축용 아이템). */
    private static Material heldBlock(Player p, ShovelMode shovel) {
        Material m = p.getInventory().getItemInMainHand().getType();
        if (shovel != ShovelMode.OFF) return m.name().endsWith("_SHOVEL") ? m : null;
        return isBuildingMaterial(m) ? m : null;
    }

    static boolean isBuildingMaterial(Material m) {
        if (m.isAir() || m == Material.WATER || m == Material.LAVA || m.name().endsWith("_BUCKET")) return false;
        return m == Material.BONE_MEAL || ITEM_TO_BLOCK.containsKey(m) || m.isBlock();
    }

    static boolean isPlantingItem(Material m) {
        return ITEM_TO_BLOCK.containsKey(m) && m != Material.REDSTONE && m != Material.STRING && m != Material.SNOWBALL;
    }

    /** 씨앗처럼 아이템과 놓이는 블록 이름이 다른 것들 */
    private static final Map<Material, Material> ITEM_TO_BLOCK = new HashMap<>();
    static {
        ITEM_TO_BLOCK.put(Material.SNOWBALL, Material.SNOW);
        ITEM_TO_BLOCK.put(Material.WHEAT_SEEDS, Material.WHEAT);
        ITEM_TO_BLOCK.put(Material.BEETROOT_SEEDS, Material.BEETROOTS);
        ITEM_TO_BLOCK.put(Material.CARROT, Material.CARROTS);
        ITEM_TO_BLOCK.put(Material.POTATO, Material.POTATOES);
        ITEM_TO_BLOCK.put(Material.MELON_SEEDS, Material.MELON_STEM);
        ITEM_TO_BLOCK.put(Material.PUMPKIN_SEEDS, Material.PUMPKIN_STEM);
        ITEM_TO_BLOCK.put(Material.TORCHFLOWER_SEEDS, Material.TORCHFLOWER_CROP);
        ITEM_TO_BLOCK.put(Material.PITCHER_POD, Material.PITCHER_CROP);
        ITEM_TO_BLOCK.put(Material.SWEET_BERRIES, Material.SWEET_BERRY_BUSH);
        ITEM_TO_BLOCK.put(Material.GLOW_BERRIES, Material.CAVE_VINES);
        ITEM_TO_BLOCK.put(Material.COCOA_BEANS, Material.COCOA);
        ITEM_TO_BLOCK.put(Material.REDSTONE, Material.REDSTONE_WIRE);
        ITEM_TO_BLOCK.put(Material.STRING, Material.TRIPWIRE);
    }

    /** 재료 아이템 → 실제로 놓을 블록 (뼛가루면 null) */
    private static BlockData placeDataOf(Material item, ShovelMode shovel) {
        if (item == null || item == Material.BONE_MEAL) return null;
        Material b = shovel != ShovelMode.OFF ? shovel.result : ITEM_TO_BLOCK.getOrDefault(item, item);
        try {
            return b.createBlockData();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** 설치 또는 변환을 할 수 있는 칸 (작업 시에도 다시 검사). */
    private static boolean cellOk(Block at, BuildRules rules) {
        Material current = at.getType();
        if (rules.shovel() != ShovelMode.OFF) {
            return switch (rules.shovel()) {
                case GRASS -> current == Material.DIRT;
                case FARMLAND -> (current == Material.DIRT || current == Material.GRASS_BLOCK || current == Material.DIRT_PATH)
                        && at.getY() + 1 < at.getWorld().getMaxHeight() && isAirOrReplaceable(at.getRelative(BlockFace.UP));
                case PATH -> switch (current) {
                    case DIRT, GRASS_BLOCK, PODZOL, MYCELIUM, COARSE_DIRT, ROOTED_DIRT ->
                            at.getY() + 1 < at.getWorld().getMaxHeight() && at.getRelative(BlockFace.UP).getType().isAir();
                    default -> false;
                };
                case OFF -> false;
            };
        }
        if (rules.item() == Material.BONE_MEAL) {
            return at.getBlockData() instanceof org.bukkit.block.data.Ageable ag && ag.getAge() < ag.getMaximumAge();
        }
        BlockData data = rules.data();
        if (data == null) return false;
        if (rules.snow()) {
            return current.isAir() && at.getY() > at.getWorld().getMinHeight()
                    && at.getRelative(BlockFace.DOWN).getBlockData().isFaceSturdy(BlockFace.UP, BlockSupport.FULL)
                    && data.isSupported(at);
        }
        if (rules.replace()) {
            if (rules.replaceTarget() == null ? current.isAir() : current != rules.replaceTarget()) return false;
        } else if (!isOpen(at)) {
            if (!rules.breakAndPlace() || current.getHardness() < 0 || at.getState(false) instanceof Container) return false;
        }
        if (rules.onTop() || rules.onCeiling()) {
            boolean top = rules.onTop() && at.getRelative(BlockFace.DOWN).getType().isSolid();
            boolean ceiling = rules.onCeiling() && at.getRelative(BlockFace.UP).getType().isSolid();
            if (!top && !ceiling) return false;
        }
        Material type = data.getMaterial();
        boolean plant = isPlant(type);
        boolean floating = rules.gravity() && gravityBlock(type);
        boolean checkSupport = plant || (!type.isSolid() && !floating);
        if (checkSupport && !data.isSupported(at)) return false;
        BlockFace partner = rules.partnerFace();
        if (partner == null) return true;
        if (partner == BlockFace.UP && at.getY() + 1 >= at.getWorld().getMaxHeight()) return false;
        return isOpen(at.getRelative(partner));
    }

    private static boolean isOpen(Block at) {
        return isAirOrReplaceable(at) || at.isLiquid();
    }

    private static boolean isAirOrReplaceable(Block at) {
        return at.getType().isAir() || at.isReplaceable();
    }

    private static boolean isPlant(Material material) {
        return switch (material) {
            case CACTUS, SUGAR_CANE, BAMBOO, BAMBOO_SAPLING, BROWN_MUSHROOM, RED_MUSHROOM,
                    CRIMSON_FUNGUS, WARPED_FUNGUS, AZALEA, FLOWERING_AZALEA, MANGROVE_PROPAGULE,
                    SWEET_BERRY_BUSH, CAVE_VINES, COCOA, NETHER_WART, SHORT_GRASS, TALL_GRASS, FERN, LARGE_FERN,
                    SEAGRASS, TALL_SEAGRASS, SMALL_DRIPLEAF, BIG_DRIPLEAF, PITCHER_PLANT -> true;
            default -> Tag.FLOWERS.isTagged(material) || Tag.SAPLINGS.isTagged(material) || Tag.CROPS.isTagged(material);
        };
    }

    private static boolean gravityBlock(Material material) {
        return material.hasGravity() || switch (material) {
            case ANVIL, CHIPPED_ANVIL, DAMAGED_ANVIL, POINTED_DRIPSTONE, SCAFFOLDING -> true;
            default -> false;
        };
    }

    /**
     * 재료 수 = 가방 + (선택모드라 잠시 빠져 있는) 원래 핫바 + 재료 창고 1·2.
     * 버튼 아이템은 이름표(메타)가 있어서 저절로 빠짐.
     */
    private int count(Player p, State s, Material m) {
        int n = countIn(p.getInventory().getStorageContents(), m);
        if (s.buttonsOn && s.saved != null) n += countIn(s.saved, m);
        return n + storage.count(p, m);
    }

    private static int countIn(ItemStack[] items, Material m) {
        int n = 0;
        for (ItemStack it : items) if (it != null && it.getType() == m && !it.hasItemMeta()) n += it.getAmount();
        return n;
    }

    private boolean take(Player p, State s, Material m, int amount) {
        int requested = amount;
        ItemStack[] contents = p.getInventory().getStorageContents();
        int left = takeFrom(contents, m, amount);
        if (left < amount) p.getInventory().setStorageContents(contents);
        amount = left;
        if (amount > 0 && s.buttonsOn && s.saved != null) {          // 잠시 빠져 있는 원래 핫바에서도 (저장본도 같이 고침)
            left = takeFrom(s.saved, m, amount);
            if (left < amount) hotbar.updateSaved(p, s.saved);
            amount = left;
        }
        if (amount > 0) amount = storage.take(p, m, amount);
        if (amount < requested) storage.markUsed(p, m);
        return amount == 0;
    }

    private static int takeFrom(ItemStack[] contents, Material m, int amount) {
        for (int i = 0; i < contents.length && amount > 0; i++) {
            ItemStack it = contents[i];
            if (it == null || it.getType() != m || it.hasItemMeta()) continue;
            int use = Math.min(amount, it.getAmount());
            it.setAmount(it.getAmount() - use);
            amount -= use;
            contents[i] = it.getAmount() <= 0 ? null : it;
        }
        return amount;
    }

    // =========================================================================
    // 일하는 마네킹 공통
    // =========================================================================

    private Mannequin spawnWorker(Player owner, int slot, Location at) {
        World w = at.getWorld();
        Mannequin m = w.spawn(at, Mannequin.class, e -> {
            AbilityUtil.own(e, owner);
            e.setProfile(io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile(owner.getPlayerProfile()));
            e.setDescription(Component.text("마네킹 " + (slot + 1), NamedTextColor.GRAY));
            e.setPersistent(false);
            e.setImmovable(true);
            e.setGravity(false);
            e.getPersistentDataContainer().set(workerKey, PersistentDataType.STRING, owner.getUniqueId() + ":" + slot);
            EntityEquipment eq = e.getEquipment();
            if (eq != null) {
                eq.setHelmet(new ItemStack(Material.CHAINMAIL_HELMET));
                eq.setChestplate(new ItemStack(Material.CHAINMAIL_CHESTPLATE));
                eq.setLeggings(new ItemStack(Material.CHAINMAIL_LEGGINGS));
                eq.setBoots(new ItemStack(Material.CHAINMAIL_BOOTS));
                for (EquipmentSlot es : EquipmentSlot.values()) {
                    try {
                        eq.setDropChance(es, 0f);
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        });
        w.spawnParticle(Particle.CLOUD, at.clone().add(0, 1, 0), 10, 0.3, 0.5, 0.3, 0.02);
        w.playSound(at, Sound.ITEM_ARMOR_EQUIP_CHAIN, 1f, 1f);
        return m;
    }

    /** 마네킹이 있는 청크에 플러그인 티켓 (움직이면 옮김) → 주인이 멀어져도 계속 일함 */
    private void holdChunk(Worker w) {
        Location at = w.body.getLocation();
        World world = at.getWorld();
        int cx = at.getBlockX() >> 4, cz = at.getBlockZ() >> 4;
        if (world == w.ticketWorld && cx == w.ticketX && cz == w.ticketZ) return;
        releaseChunk(w);
        if (world.addPluginChunkTicket(cx, cz, plugin)) {
            w.ticketWorld = world;
            w.ticketX = cx;
            w.ticketZ = cz;
        }
    }

    private void releaseChunk(Worker w) {
        if (w.ticketWorld == null) return;
        World world = w.ticketWorld;
        int cx = w.ticketX, cz = w.ticketZ;
        w.ticketWorld = null;
        if (!anotherWorkerHolds(world, cx, cz)) world.removePluginChunkTicket(cx, cz, plugin);
    }

    /** 다른 마네킹도 같은 청크 티켓을 쓰고 있으면 지우지 않음 (티켓은 플러그인당 하나) */
    private boolean anotherWorkerHolds(World world, int cx, int cz) {
        for (State st : states.values())
            for (Worker o : st.workers)
                if (o != null && o.ticketWorld == world && o.ticketX == cx && o.ticketZ == cz) return true;
        return false;
    }

    private boolean isWorker(Entity e) {
        return e instanceof Mannequin m && m.getPersistentDataContainer().has(workerKey, PersistentDataType.STRING);
    }

    private void startWorkerTask(Player owner, State s, int slot, Worker w) {
        UUID ownerId = owner.getUniqueId();
        w.task = new BukkitRunnable() {
            @Override
            public void run() {
                if (s.workers[slot] != w || w.finishing) {
                    cancel();
                    return;
                }
                if (w.body == null) {
                    cancel();
                    return;
                }
                if (!w.body.isValid()) {                          // 청크가 내려감 → 멈추지 말고 기다림 (전엔 여기서 영원히 멈춤)
                    if (++w.unloadedTicks >= WORKER_UNLOADED_GIVEUP_TICKS) {
                        finishWorker(Bukkit.getPlayer(ownerId), s, slot, false);
                        cancel();
                    }
                    return;
                }
                w.unloadedTicks = 0;
                holdChunk(w);
                w.ticks++;
                Player o = Bukkit.getPlayer(ownerId);
                if (o == null) {                                  // 주인이 나가면 작업 중단
                    finishWorker(null, s, slot, false);
                    cancel();
                    return;
                }
                if (w.ticks == 1 || w.ticks % 20 == 0) {
                    boolean first = w.ticks == 1;
                    if (first) w.rush = on(o, RUSH);
                    mirrorOwner(o, w.body, w);                    // 본체 스펙 따라감
                    if (first) {
                        var mh = w.body.getAttribute(Attribute.MAX_HEALTH);
                        if (mh != null) w.body.setHealth(mh.getValue());   // 처음엔 꽉 찬 체력
                    }
                }
                if (w.ticks % COFFEE_TICKS.i() == 0 && on(o, COFFEE)) w.body.heal(1);
                if (retaliate(o, s, w)) return;                   // 맞았으면 먼저 반격
                switch (w.kind) {
                    case ATTACK -> tickAttack(o, s, slot, w);
                    case DESTROY -> tickDestroy(o, s, slot, w);
                    case BUILD -> tickBuild(o, s, slot, w);
                    case WORK -> tickWork(o, s, slot, w);
                    case PATROL -> tickPatrol(o, s, slot, w);
                    case CARRY -> tickCarry(o, s, slot, w);
                }
            }
        };
        w.task.runTaskTimer(plugin, 1L, 1L);
    }

    /** 일 끝 (done = 다 끝남 → 1초 뒤 사라짐 / 아니면 바로 사라짐) */
    private void finishWorker(Player owner, State s, int slot, boolean done) {
        Worker w = s.workers[slot];
        if (w == null) return;
        s.workers[slot] = null;
        w.finishing = true;
        if (w.task != null) w.task.cancel();
        releaseChunk(w);
        // 근무시간 : 일한 시간 (몸이 불러와져 움직인 틱) 의 50% 동안 쉼. 쓰러졌으면 25% + 20분
        long worked = w.ticks * 50L;
        double share = (w.died ? DEATH_REST.d() : WORK_REST.d()) * (w.rush ? RUSH_REST.d() : 1);
        long rest = (long) (worked * share) + (w.died ? WORKER_DEATH_LOCK_MS.l() : 0);
        if (rest >= 1000) {
            s.lockUntil[slot] = Math.max(s.lockUntil[slot], System.currentTimeMillis() + rest);
            if (owner != null) {
                long left = s.lockUntil[slot] - System.currentTimeMillis();
                owner.sendMessage(Component.text("" + (slot + 1) + "번 " + restText(left), w.died ? NamedTextColor.RED : NamedTextColor.AQUA));
            }
        }
        if (w.kind == Kind.ATTACK && w.target != null) s.attackLock.put(w.target.getUniqueId(), System.currentTimeMillis() + RETARGET_LOCK_MS.l());
        Mannequin body = w.body;
        removeSeat(w);
        closeDoors(w, true);
        if (w.kind == Kind.WORK) {
            int levels = w.refundLevels;
            if (w.tasks != null) for (WorkTask t : w.tasks) {
                if (!t.done) {
                    levels += t.levels;
                    pick(w, t, pending(t));
                }
                t.done = true;
            }
            List<ItemStack> left = new ArrayList<>(w.carry);
            w.refundLevels = 0;
            if (owner != null && levels > 0) owner.giveExpLevels(levels);
            if (owner != null) deliver(owner, left, w.carryFrom);
            else for (ItemStack it : left) {                      // 주인이 없으면 원래 있던 곳에
                Location at = w.carryFrom.get(it);
                if (at == null && body != null && body.isValid()) at = body.getLocation();
                if (at != null) at.getWorld().dropItemNaturally(at, it);
            }
            w.carry.clear();
            w.carryFrom.clear();
        }
        if (w.miningData != null && body != null && body.isValid()) {
            int[] pos = w.build.get(w.index);
            resetBuildMining(body.getWorld().getBlockAt(pos[0], pos[1], pos[2]), w);
        }
        if (body != null && body.isValid()) {
            Runnable vanish = () -> {
                if (!body.isValid()) return;
                body.getWorld().spawnParticle(Particle.CLOUD, body.getLocation().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0.02);
                body.getWorld().playSound(body.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 0.8f, 0.7f);
                body.remove();
            };
            if (done) Bukkit.getScheduler().runTaskLater(plugin, vanish, 20L);
            else vanish.run();
        }
        if (owner != null && s.buttonsOn && s.menu == Menu.MAIN) setMainButtons(owner, s);
    }

    /** 누군가 마네킹을 죽이면 그 칸 20분 사용 불가 */
    @EventHandler
    public void onWorkerDeath(EntityDeathEvent event) {
        if (!isWorker(event.getEntity())) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        String tag = event.getEntity().getPersistentDataContainer().get(workerKey, PersistentDataType.STRING);
        if (tag == null) return;
        String[] parts = tag.split(":");
        UUID owner = UUID.fromString(parts[0]);
        int slot = Integer.parseInt(parts[1]);
        State s = states.get(owner);
        if (s == null) return;
        Worker w = s.workers[slot];
        if (w == null || w.body != event.getEntity()) return;
        Player o = Bukkit.getPlayer(owner);
        w.body = null;
        w.died = true;
        if (o != null) o.sendMessage(Component.text("마네킹 " + (slot + 1) + " 이(가) 쓰러졌습니다.", NamedTextColor.RED));
        finishWorker(o, s, slot, false);                       // (쉬는 시간 = 일한 시간 25% + 20분)
        if (o != null) {
            if (s.buttonsOn && s.menu == Menu.MAIN) setMainButtons(o, s);
        }
    }

    /** 마네킹 타격 : 무기 효과 (시리즈 등) 는 마네킹이 든 무기로. 맨손이면 무기 효과 없음 (내 손 무기의 효과가 나오지 않게) */
    private static void workerHit(LivingEntity target, double dmg, Player owner, ItemStack hand) {
        if (hand == null || hand.getType().isAir())
            org.ratta.minecraftCookieAbility.auric.AuricGear.plainDamage(target, dmg, owner);
        else AbilityUtil.abilityDamage(target, dmg, owner, hand, AbilityUtil.Kind.EXTRA);
    }

    /** 손에 든 모습 = 그 아이템 그대로 (모델 · 색 등 부품 포함, 1개 복사본). 2026-12-10 : 전에는 종류만 복사해 시리즈 무기가 네더라이트로 보였음 */
    private static void holdItem(Mannequin m, ItemStack item) {
        EntityEquipment eq = m.getEquipment();
        if (eq == null) return;
        ItemStack cur = eq.getItemInMainHand();
        if (item == null || item.getType().isAir()) {
            if (!cur.getType().isAir()) eq.setItemInMainHand(null);
        } else if (!cur.isSimilar(item)) {
            eq.setItemInMainHand(item.asOne());                  // 드롭 확률은 마네킹에 못 씀 (오류) — 쓰러질 때 드롭은 onWorkerDeath 에서 지움
        }
    }

    private static void face(Mannequin m, Vector target) {
        Vector d = target.clone().subtract(m.getLocation().toVector().add(new Vector(0, 1.5, 0)));
        if (d.lengthSquared() < 1e-6) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-d.getX(), d.getZ()));
        float pitch = (float) Math.toDegrees(-Math.atan2(d.getY(), Math.sqrt(d.getX() * d.getX() + d.getZ() * d.getZ())));
        Location l = m.getLocation();                            // 2026-12-08 : 한 번에 홱 돌지 않고 부드럽게
        m.setRotation(turn(l.getYaw(), yaw, 30f), turn(l.getPitch(), pitch, 30f));
    }

    /**
     * 순간이동 없이 걸어가기/날아가기 : 바로 갈 수 있으면 직진, 막히면 위로 넘어가거나 옆으로 비켜 감.
     * 3초 넘게 전혀 못 움직이면 그때만 블록을 통과해서 감.
     */
    private static void moveSmart(Mannequin m, Worker w, Vector dest) {
        Location cur = m.getLocation();
        Vector from = cur.toVector();
        Vector delta = dest.clone().subtract(from);
        double dist = delta.length();
        if (dist < 0.05) {
            w.moveAnchor = null;
            w.noMoveTicks = 0;
            return;
        }
        World world = cur.getWorld();
        float faceYaw = (float) Math.toDegrees(Math.atan2(-delta.getX(), delta.getZ()));
        if (w.kind != Kind.ATTACK) {                            // 공격모드는 순간이동 X
            if (w.moveAnchor == null || w.moveAnchor.distanceSquared(from) >= 1.0) {
                w.moveAnchor = from.clone();
                w.noMoveTicks = 0;
            } else if (++w.noMoveTicks >= STUCK_TELEPORT_TICKS) {   // 5초 동안 1칸도 못 감 → 그냥 순간이동
                w.moveAnchor = null;
                w.noMoveTicks = 0;
                w.stuck = 0;
                Location to = dest.toLocation(world);
                to.setYaw(faceYaw);
                to.setPitch(0);
                world.spawnParticle(Particle.PORTAL, cur.clone().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.2);
                m.teleport(to);
                world.playSound(to, Sound.ENTITY_ENDERMAN_TELEPORT, 0.4f, 1.4f);
                return;
            }
        }
        org.bukkit.util.BoundingBox box = m.getBoundingBox();
        double speed = MOVE_SPEED.d() * w.speedMul;
        Vector step = delta.clone().normalize().multiply(Math.min(speed, dist));
        Vector[] tries = {
                step,
                step.clone().setY(Math.max(step.getY(), 0) + speed),         // 위로 넘어가기
                new Vector(step.getX(), 0, 0), new Vector(0, 0, step.getZ()),  // 한 축씩
                new Vector(0, speed, 0)                                       // 그냥 위로
        };
        Vector chosen = null;
        for (Vector t : tries) {
            if (t.lengthSquared() < 1e-6) continue;
            if (AbilityUtil.canFit(world, box, t)) {
                chosen = t;
                break;
            }
        }
        if (chosen == null) {
            if (++w.stuck < STUCK_PHASE_TICKS) return;
            chosen = step;                                      // 오래 막혀 있으면 통과
        } else {
            w.stuck = 0;
        }
        Location to = from.clone().add(chosen).toLocation(world);
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.getX(), delta.getZ()));
        to.setYaw(turn(cur.getYaw(), yaw, TURN_MOVE));            // 2026-12-08 : 방향은 부드럽게 꺾음
        to.setPitch(turn(cur.getPitch(), 0, TURN_MOVE));
        m.teleport(to);
    }

    private static void giveOrDrop(Player p, ItemStack it) {
        HotbarStash.giveOrDrop(p, it);
    }

    // =========================================================================
    // 지점선택 중 제한 : 못 때림 · 설치 X · 부수기 X · 안 맞음 · 몹이 못 노림 / 분신 피해 25% 기록
    // =========================================================================

    private boolean selecting(Entity e) {
        if (!(e instanceof Player p)) return false;
        State s = states.get(p.getUniqueId());
        return s != null && s.sel != null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity victim = event.getEntity();
        if (selecting(victim)) {
            event.setCancelled(true);
            return;
        }
        if (event instanceof EntityDamageByEntityEvent by) {
            Entity d = by.getDamager();
            if (d instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) d = shooter;
            if (selecting(d)) {
                event.setCancelled(true);
                return;
            }
        }
        if (!(victim instanceof Mannequin m)) return;
        if (isWorker(m) && (event.getCause() == EntityDamageEvent.DamageCause.SUFFOCATION
                || event.getCause() == EntityDamageEvent.DamageCause.FALL)) {
            event.setCancelled(true);                          // 일하다 블록에 끼거나 떨어져서 죽지 않게
            return;
        }
        for (State s : states.values()) {
            Sel sel = s.sel;
            if (sel == null || sel.decoy != m) continue;
            event.setCancelled(true);
            if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                    || event.getCause() == EntityDamageEvent.DamageCause.SUFFOCATION) return;
            sel.recorded += event.getDamage() * DECOY_SHARE.d();
            m.playHurtAnimation(0);
            return;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || s.menu == Menu.NONE || workerAction) return;   // (작업모드 권한 확인용 이벤트는 그대로)
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!workerAction && inAnyModeStrict(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (!workerAction && inAnyModeStrict(event.getPlayer())) event.setCancelled(true);
    }

    /** 실제 플레이어 행동만 (마네킹이 내 이름으로 보낸 이벤트는 내가 메뉴 밖일 때만 생기므로 영향 없음) */
    private boolean inAnyModeStrict(Player p) {
        State s = states.get(p.getUniqueId());
        return s != null && s.menu != Menu.NONE;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(org.bukkit.event.player.PlayerBucketEmptyEvent event) {
        if (inAnyModeStrict(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(org.bukkit.event.player.PlayerBucketFillEvent event) {
        if (inAnyModeStrict(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onToggleFlight(org.bukkit.event.player.PlayerToggleFlightEvent event) {
        if (!event.isFlying() && selecting(event.getPlayer())) event.setCancelled(true);   // 지점선택 중 비행 끄기 막음
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        if (selecting(event.getTarget())) event.setCancelled(true);
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    private void tickAll() {
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            State s = en.getValue();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) continue;
            if (s.sel != null) {
                if (p.isDead()) continue;
                tickSelection(p, s);
            } else if (s.buttonsOn && p.getTicksLived() % 20 == 0 && s.menu == Menu.MAIN) {
                setMainButtons(p, s);                             // 작업 끝·잠금 풀림 반영
            }
            if (s.menu == Menu.ATTACK && s.designated != null && p.getTicksLived() % 4 == 0) {
                LivingEntity t = s.designated;
                if (!t.isValid() || t.isDead()) s.designated = null;
                else p.spawnParticle(Particle.DUST, t.getLocation().add(0, t.getHeight() + 0.4, 0), 4, 0.15, 0.1, 0.15, 0,
                        new Particle.DustOptions(org.bukkit.Color.RED, 1.2f));
            }
            if (s.menu != Menu.NONE) plugin.getAbilityManager().showActionBar(p);
        }
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    private static String kindName(Kind k) {
        return switch (k) {
            case ATTACK -> "공격";
            case DESTROY -> "파괴";
            case BUILD -> "건축";
            case WORK -> "작업";
            case PATROL -> "순찰";
            case CARRY -> "어부바";
        };
    }

    /** 쉬는 시간 문구 (근무시간) */
    private static String restText(long ms) {
        long sec = Math.max(0, (ms + 999) / 1000);
        String t = String.format("(%02d:%02d)", sec / 60, sec % 60);
        long min5 = 5 * 60, min20 = 20 * 60, min40 = 40 * 60;
        if (sec <= min5) return "마네킹은 잠시 쉴게요. Zzz.  " + t;
        if (sec <= min20) return "마네킹이 오늘 반차를 쓰겠다고 하네요. (/>w<)/   " + t;
        if (sec < min40) return "마네킹이 오늘 연차를 사용했어요! 피곤한 일이 있었을까요?  " + t;
        return "마네킹이 휴가를 다녀오겠데요. 회복의 시간이 필요한가봐요! (∪.∪ )...zzz";
    }

    private static String mmss(long ms) {
        long sec = Math.max(0, ms / 1000);
        return String.format("%d:%02d", sec / 60, sec % 60);
    }

    private static String buildModeHints(Player p, Sel sel) {
        List<String> hints = new ArrayList<>();
        Material held = sel.material != null ? sel.material : heldBlock(p, sel.shovel);
        if (sel.shovel != ShovelMode.OFF) hints.add("삽 " + sel.shovel.label + " (내구도 1/칸)");
        else if (held == Material.SNOWBALL) hints.add("눈 한 겹");
        else if (held != null && isPlant(ITEM_TO_BLOCK.getOrDefault(held, held))) hints.add("받침에만 심기");
        if (sel.stripe != Stripe.OFF) hints.add(sel.stripe.label);
        if (sel.rules().breakAndPlace()) hints.add("부수고 놓기");
        if (sel.ignoreShortage) hints.add("부족하면 10분 대기");
        if (sel.gravity) hints.add("그래비티");
        if (sel.shape == Shape.BOX_HOLLOW || sel.shape == Shape.PYRAMID_HOLLOW
                || (sel.shape.polygonSides > 0 && sel.shape.needsThickness)) hints.add(sel.floor ? "바닥 켜짐" : "바닥 끔");
        return String.join(" · ", hints);
    }

    @Override
    public Component actionBar(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s == null || s.menu == Menu.NONE) return null;
        int slot = p.getInventory().getHeldItemSlot();
        long now = System.currentTimeMillis();
        Component sep = Component.text(" | ", NamedTextColor.DARK_GRAY);
        switch (s.menu) {
            case MAIN -> {
                if (slot < WORKERS) {
                    if (s.lockUntil[slot] > now) return Component.text(restText(s.lockUntil[slot] - now), NamedTextColor.AQUA);
                    Worker w = s.workers[slot];
                    if (w == null) return Component.text("현재 작업중이지 않음. 좌클릭으로 선택.", NamedTextColor.WHITE);
                    if (w.shortageSince > 0) {
                        return Component.text("재료 대기 " + mmss(BUILD_SHORTAGE_MS.l() - (now - w.shortageSince))
                                + " · 좌클릭 - 취소", NamedTextColor.YELLOW);
                    }
                    return Component.text("현재: " + kindName(w.kind) + " 작업중. 작업을 취소할까요?", NamedTextColor.YELLOW);
                }
                if (slot == 5) return Component.text("좌클릭을 눌러 인벤토리를 수정합니다", NamedTextColor.GOLD);
                if (slot == 6 || slot == 7) return Component.text("좌클릭 - 재료 창고 " + (slot - 5) + " 열기 (10페이지 · 450칸)", NamedTextColor.YELLOW);
                if (slot == 8) return Component.text("좌클릭을 눌러 현재 선택을 취소합니다", NamedTextColor.GRAY);
                return Component.text("슬롯번호를 선택해주세요.", NamedTextColor.WHITE);
            }
            case SUB -> {
                return switch (slot) {
                    case 0 -> Component.text("공격모드. 좌클릭으로 선택", NamedTextColor.RED);
                    case 1 -> Component.text("파괴모드. 좌클릭으로 선택", NamedTextColor.GOLD);
                    case 2 -> Component.text("건축모드. 좌클릭으로 선택", NamedTextColor.AQUA);
                    case 3 -> Component.text("작업모드 (작업대 · 화로 · 상자). 좌클릭으로 선택", NamedTextColor.GREEN);
                    case 4 -> Component.text("순찰모드 (움직인 길 5초 → 보이는 대상 발광). 좌클릭으로 선택", NamedTextColor.LIGHT_PURPLE);
                    case 5 -> Component.text("어부바모드 (기록한 길로 업어서 데려다 줌). 좌클릭으로 선택", NamedTextColor.YELLOW);
                    case 8 -> Component.text("좌클릭을 눌러 현재 선택을 취소합니다", NamedTextColor.GRAY);
                    default -> Component.text("1 공격", NamedTextColor.RED).append(sep)
                            .append(Component.text("2 파괴", NamedTextColor.GOLD)).append(sep)
                            .append(Component.text("3 건축", NamedTextColor.AQUA)).append(sep)
                            .append(Component.text("4 작업", NamedTextColor.GREEN)).append(sep)
                            .append(Component.text("5 순찰", NamedTextColor.LIGHT_PURPLE)).append(sep)
                            .append(Component.text("6 말", NamedTextColor.YELLOW));
                };
            }
            case ATTACK -> {
                if (s.designated != null) {
                    return Component.text("대상: " + displayName(s.designated), NamedTextColor.RED).append(sep)
                            .append(Component.text("좌클릭 - 출발", NamedTextColor.WHITE, TextDecoration.BOLD)).append(sep)
                            .append(Component.text("F - 지정 취소", NamedTextColor.GRAY));
                }
                return Component.text("좌클릭으로 공격할 대상을 지정", NamedTextColor.RED).append(sep)
                        .append(Component.text("F - 모드 취소", NamedTextColor.GRAY));
            }
            case POINT_DESTROY -> {
                Sel sel = s.sel;
                Component time = Component.text("지점선택 " + String.format("%.0f", (SEL_MAX_TICKS.i() - sel.ticks) / 20.0) + "s", NamedTextColor.GOLD);
                int mode = p.getInventory().getHeldItemSlot();
                Component modeText = Component.text("[" + DM_NAME[mode] + "] ", NamedTextColor.YELLOW);
                Component info;
                if (sel.planError != null) info = Component.text(sel.planError, NamedTextColor.RED);
                else if (sel.confirm && sel.digMode == DM_LIQUID) info = Component.text("액체 " + sel.liquidCount + "칸을 바로 제거할까요? ("
                                + (sel.worker + 1) + "번 마네킹 " + mmss(sel.liquidCount * LIQUID_LOCK_MS_PER_BLOCK.l()) + " 사용 불가) ", NamedTextColor.GOLD)
                        .append(Component.text("Q - 시작", NamedTextColor.WHITE, TextDecoration.BOLD)).append(sep)
                        .append(Component.text("F - 취소", NamedTextColor.GRAY));
                else if (sel.confirm && sel.excluded > 0) info = Component.text("도구 내구도가 부족합니다. 이러한 블록(" + sel.excluded
                                + "개)을 제외하고 작업할까요? ", NamedTextColor.GOLD)
                        .append(Component.text("Q - 시작", NamedTextColor.WHITE, TextDecoration.BOLD)).append(sep)
                        .append(Component.text("F - 취소", NamedTextColor.GRAY));
                else if (sel.confirm) info = Component.text("진짜로 파괴를 시작할까요? ", NamedTextColor.GOLD)
                        .append(Component.text("Q - 시작", NamedTextColor.WHITE, TextDecoration.BOLD)).append(sep)
                        .append(Component.text("F - 취소", NamedTextColor.GRAY));
                else if (sel.a != null && sel.b != null) info = Component.text("휠로 방식 선택", NamedTextColor.WHITE).append(sep)
                        .append(Component.text("Q - 확정", NamedTextColor.WHITE, TextDecoration.BOLD)).append(sep)
                        .append(Component.text("F - 지점 삭제", NamedTextColor.GRAY));
                else info = Component.text("좌클릭 - 1번 지점" + (sel.a != null ? " ✔" : ""), NamedTextColor.WHITE).append(sep)
                        .append(Component.text("우클릭 - 2번 지점" + (sel.b != null ? " ✔" : ""), NamedTextColor.WHITE)).append(sep)
                        .append(Component.text("F - 지점 삭제", NamedTextColor.GRAY));
                return time.append(sep).append(modeText).append(info);
            }
            case POINT_ROUTE -> {
                Sel sel = s.sel;
                String rec = String.format("%.1f", sel.recTicks / 20.0);
                Component head = Component.text((sel.route == 5 ? "순찰 " : "어부바 ")
                        + String.format("%.0f", (SEL_MAX_TICKS.i() - sel.ticks) / 20.0) + "s", sel.route == 5 ? NamedTextColor.LIGHT_PURPLE : NamedTextColor.YELLOW);
                Component info;
                if (sel.route == 5) {
                    info = sel.recording
                            ? Component.text("길 기록 중 " + rec + " / 5초", NamedTextColor.WHITE).append(sep)
                                    .append(Component.text("Q - 바로 출발", NamedTextColor.WHITE, TextDecoration.BOLD)).append(sep)
                                    .append(Component.text("F - 다시", NamedTextColor.GRAY))
                            : Component.text("움직이면 5초 동안 길을 기록", NamedTextColor.WHITE).append(sep)
                                    .append(Component.text("F - 취소", NamedTextColor.GRAY));
                } else if (sel.recording) {
                    info = Component.text("길 기록 중 " + rec + " / 10초", NamedTextColor.WHITE).append(sep)
                            .append(Component.text("좌클릭 - 도착 지점", NamedTextColor.WHITE)).append(sep)
                            .append(Component.text("Q - 시작", NamedTextColor.WHITE, TextDecoration.BOLD)).append(sep)
                            .append(Component.text("F - 다시", NamedTextColor.GRAY));
                } else if (sel.routeDone) {
                    info = Component.text("길 기록 끝", NamedTextColor.GREEN).append(sep)
                            .append(Component.text("Q - 시작", NamedTextColor.WHITE, TextDecoration.BOLD)).append(sep)
                            .append(Component.text("F - 다시", NamedTextColor.GRAY));
                } else {
                    info = Component.text("좌클릭 - 출발 지점", NamedTextColor.WHITE).append(sep)
                            .append(Component.text("F - 취소", NamedTextColor.GRAY));
                }
                return head.append(sep).append(info);
            }
            case POINT_WORK -> {
                Sel sel = s.sel;
                Component time = Component.text("작업모드 " + String.format("%.0f", (SEL_MAX_TICKS.i() - sel.ticks) / 20.0) + "s", NamedTextColor.GREEN);
                if (sel.tasks.isEmpty()) {
                    return time.append(sep).append(Component.text("작업대 · 화로류 · 상자류 · 모루 · 마법 부여대 등을 좌클릭", NamedTextColor.WHITE))
                            .append(sep).append(Component.text("F - 취소", NamedTextColor.GRAY));
                }
                return time.append(sep).append(Component.text(tasksText(sel.tasks), NamedTextColor.YELLOW)).append(sep)
                        .append(Component.text("Q - 시작", NamedTextColor.WHITE, TextDecoration.BOLD)).append(sep)
                        .append(Component.text("좌클릭 - 같은 종류 더 고르기", NamedTextColor.WHITE)).append(sep)
                        .append(Component.text("F - 작업 취소", NamedTextColor.GRAY));
            }
            case POINT_BUILD -> {
                Sel sel = s.sel;
                String label = sel.install != null ? "지형 설치 「" + sel.installName + "」" : sel.record ? "지형 기록" : sel.shape.label;
                Component time = Component.text(label + " " + String.format("%.0f", (SEL_MAX_TICKS.i() - sel.ticks) / 20.0) + "s", NamedTextColor.AQUA);
                Component info = switch (sel.phase) {
                    case FIRST -> Component.text("좌클릭 - 첫 지점", NamedTextColor.WHITE).append(sep)
                            .append(Component.text("F - 취소", NamedTextColor.GRAY));
                    case SECOND -> Component.text("우클릭 꾹 - 둘째 지점 + 길이 조절", NamedTextColor.WHITE).append(sep)
                            .append(Component.text("F - 다시 지정", NamedTextColor.GRAY));
                    case HOLD -> Component.text("마우스를 움직여 길이 조절 → 떼면 확정", NamedTextColor.WHITE);
                    case SIDES -> Component.text("휠 - 각진 정도 " + SIDES[sel.sidesIndex] + "각형", NamedTextColor.WHITE).append(sep)
                            .append(Component.text("Q - 확정", NamedTextColor.WHITE, TextDecoration.BOLD));
                    case THICKNESS -> Component.text("채팅에 벽 두께(숫자)를 입력하세요", NamedTextColor.YELLOW);
                    case RECORD_NAME -> Component.text("채팅에 지형 이름을 입력하세요 (최대 " + BuilderTerrainStorage.NAME_MAX + "자)", NamedTextColor.YELLOW)
                            .append(sep).append(Component.text("F - 다시 지정", NamedTextColor.GRAY));
                    case INSTALL -> (sel.a == null
                            ? Component.text("좌클릭 - 기준 블록", NamedTextColor.WHITE)
                            : Component.text("Q - 시작", NamedTextColor.WHITE, TextDecoration.BOLD).append(sep)
                                    .append(Component.text("좌클릭 - 기준 다시", NamedTextColor.WHITE)))
                            .append(sep).append(Component.text("우클릭 - 회전 " + sel.instRot * 90 + "°", NamedTextColor.AQUA))
                            .append(sep).append(Component.text("F - 취소", NamedTextColor.GRAY));
                    case PICK_TARGET -> Component.text("바꿀 블록을 고르세요", NamedTextColor.YELLOW).append(sep)
                            .append(Component.text("Q - 목록 다시 열기", NamedTextColor.WHITE)).append(sep)
                            .append(Component.text("F - 다시 지정", NamedTextColor.GRAY));
                    case CONFIRM -> (sel.buildError != null
                            ? Component.text(sel.buildError, NamedTextColor.RED)
                            : Component.text(sel.record ? "지형을 기록할까요?" : "건축을 시작할까요?", NamedTextColor.AQUA)).append(sep)
                                    .append(Component.text(sel.record ? "Q - 저장할 칸 선택" : needsReplaceTarget(sel) ? "Q - 바꿀 블록 선택" : "Q - 시작",
                                            NamedTextColor.WHITE, TextDecoration.BOLD)).append(sep)
                                    .append(sel.dirMode && sel.placeData != null
                                            ? Component.text((sel.shape.rotationStep > 0 ? "앉기 + " : "")
                                                    + "우클릭 - 블록 방향", NamedTextColor.AQUA).append(sep)
                                            : Component.empty())
                                    .append(Component.text("F - 다시 지정", NamedTextColor.GRAY));
                };
                if (sel.shape.rotationStep > 0 && (sel.phase == BuildPhase.CONFIRM || sel.phase == BuildPhase.THICKNESS)) {
                    info = info.append(sep).append(Component.text("우클릭 - 회전 " + sel.rotation + "°", NamedTextColor.AQUA));
                }
                Component mat = Component.empty();
                if (sel.material != null && sel.c != null) {
                    if (sel.shovel != ShovelMode.OFF) {
                        mat = sep.append(Component.text(sel.needed + "칸", NamedTextColor.GREEN));
                    } else {
                        int have = count(p, s, sel.material);
                        NamedTextColor color = sel.needed <= have ? NamedTextColor.GREEN
                                : sel.ignoreShortage ? NamedTextColor.YELLOW : NamedTextColor.RED;
                        mat = sep.append(Component.text(sel.needed + " / " + have + "개", color));
                    }
                }
                if (sel.record && sel.phase == BuildPhase.CONFIRM) {
                    int limit = terrainLimit(p);
                    mat = sep.append(Component.text("블록 " + (sel.recordCount > limit ? limit + "+" : sel.recordCount) + " / " + limit,
                            sel.recordCount > limit ? NamedTextColor.RED : NamedTextColor.GREEN));
                } else if (sel.install != null && sel.a != null) {
                    mat = sep.append(Component.text(sel.needed + "칸", NamedTextColor.GREEN));
                }
                String hints = sel.record ? "" : buildModeHints(p, sel);
                if (!hints.isEmpty()) mat = mat.append(sep).append(Component.text(hints, NamedTextColor.YELLOW));
                return time.append(sep).append(info).append(mat);
            }
            default -> {
                return null;
            }
        }
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.get(uuid);
        if (s == null) return;
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) {
            storage.release(p);
            if (s.sel != null) endSelection(p, s, true);
            restoreHotbar(p, s);
            saveTools(p, s);
        }
        for (int i = 0; i < WORKERS; i++) finishWorker(p, s, i, false);
        states.remove(uuid);
    }

    /** 나갈 때 : clear 와 같지만 마네킹 칸 잠금 (죽은 마네킹 20분 등) 은 남김 */
    @Override
    public void onQuit(UUID uuid) {
        State old = states.get(uuid);
        clear(uuid);
        if (old == null) return;
        long now = System.currentTimeMillis();
        boolean any = false;
        for (long l : old.lockUntil) any |= l > now;
        if (!any) return;
        State keep = new State();
        System.arraycopy(old.lockUntil, 0, keep.lockUntil, 0, WORKERS);
        states.put(uuid, keep);
    }

    /** 캐릭터 전환 : 재료 창고 메모리를 비움 (내용은 넣고 뺄 때마다 PDC 에 저장됨) — 안 비우면 다른 캐릭터에 그대로 보여 복사됨 */
    @Override
    public void onCharacterLeave(Player player) {
        onQuit(player.getUniqueId());
        storage.release(player);
    }

    /** 다시 들어오면 나가 있던 시간만큼 잠금을 미룸 */
    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s == null) return;
        long quit = System.currentTimeMillis() - offlineMs;
        for (int i = 0; i < WORKERS; i++) if (s.lockUntil[i] > quit) s.lockUntil[i] += offlineMs;
    }
}
