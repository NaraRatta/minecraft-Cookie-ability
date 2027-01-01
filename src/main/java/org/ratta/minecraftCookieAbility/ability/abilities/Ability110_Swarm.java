package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Dolphin;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.ClientGlow;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.PackModel;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 110번 - 곤충 무리 (2027-01-01 사용자, 첫 단계 : 꽃 · 이동 · 회수만. 이름은 임시)
 *
 * [우클릭 + F] 바라보는 바닥에 꽃 (최대 12개, 바닥 윗면만)
 *   - 곤충이 없으면 내 발밑에서 나와 꽃으로 감. 꽃을 만든 차례대로 이동, 도착한 꽃은 부서지고 다음 꽃으로, 마지막이면 그 자리에서 대기
 *   - 벽 옆면을 보면 그 블록 윗면, 안 되면 벽 아래 바닥 (2칸까지) — (258)
 *   - 이동 속도 = 내 이동 속도 220%, 오르는 높이 = 내 점프 높이 1.5배 — (258)
 *   - 날지 않고 바닥으로 길을 찾아 감 (A*). 갈 수 없는 곳은 꽃을 못 만듦. 물 · 용암 속 X, 물 · 용암 · 가루눈 위 O
 *   - 이동 중 길의 블록이 바뀌면 다시 길을 찾고, 못 가면 남은 꽃이 모두 부서짐
 *   - 꽃 체력 = 내 최대 체력 50%, 한 번에 25% 까지만 (누구나, 나도, 능력으로도). 몸 = 보이지 않는 돼지
 * 곤충 체력 (259) = 내 최대 체력 400%, 누구나 (나도) 때릴 수 있음. 파괴 = 쿨타임 (곤충 최대 체력 × 2)초, 회수 = (잃은 체력 × 2)초와 7초 중 긴 쪽. 다시 만들면 가득
 *   - 몸 = 보이지 않는 돌고래 (크기 2.2배 = 2.0 × 1.3m). 평화로움에서도 안 사라지는 것 중 모습과 가장 비슷한 크기
 * 감지 (258) : 이동 중 4m 안 대상마다 3초에 한 번 → 3초 동안 나만 보이는 발광 + 에너지 10 (1초에 한 번만)
 * [우클릭 꾹 + 좌클릭] (근접 무기) 침 : 에너지 30. 좌클릭한 순간의 방향으로 공중에 생기고 1초 뒤 날아감, 공격력 100%. 누른 뒤 0.6초 공격 X
 *   - 에너지 최대 100 + 마법 5당 1, 초당 0.5. 우클릭만으로는 나가지 않음 (2027-01-01 사용자, (266)) → 우클릭 + F 꽃과 안 겹침
 * [앉기 + F] 곤충 자리로 순간이동. 에너지 32, 쿨타임 32초 (곤충이 사라지거나 몸이 안 들어가면 취소 · 에너지 돌려줌)
 *   - 선딜 = 1초 + 누른 순간 곤충까지 1m 당 0.1초. 그동안 꽃 · 침 · 회수 X (평타는 됨), 액션바 = 남은 시간만 — (267)
 * 애드온 6개 (268, 사용자) : 꿀벌떼 · 벌침 · 일벌 · 효율적인 설계 · 달콤한 실험 · 꽃가루. 감지로 차는 에너지 = collect() 한 곳
 * 액션바는 이 능력의 키를 누른 뒤 10초 동안만
 * [앉기 + Q] 회수 : 곤충 · 꽃 모두 사라짐. 쿨타임 7초 (cool_ab). 나가면 사라지고 들어올 때 15초
 *
 * 모습 : 리소스팩 cookie_swarm:swarm_a · b · c (tools/swarm_rp.py) 를 겹쳐 조금씩 흔듦 + 파티클 조금. 2 × 1.2 × 2m
 */
public class Ability110_Swarm implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MAX_FLOWERS = Patch.ofInt(110, "right F flower", "max_flowers", 12, "꽃 최대 개수");
    private static final Patch.Val RANGE = Patch.of(110, "right F flower", "range", 60, "꽃을 만들 수 있는 거리 (내 위치부터)");
    private static final Patch.Val FLOWER_HP = Patch.of(110, "right F flower", "flower_hp", 0.5, "꽃 체력 = 시전자 최대 체력 비율");
    private static final Patch.Val FLOWER_CAP = Patch.of(110, "right F flower", "flower_cap", 0.25, "한 번에 받는 피해 한도 = 시전자 최대 체력 비율");
    private static final Patch.Val SPEED = Patch.of(110, "swarm", "speed_mult", 2.2, "이동 속도 = 내 걷는 속도 × 이 값 (이동 속도 스탯 반영, 달리기 X)");
    private static final Patch.Val CLIMB_MULT = Patch.of(110, "swarm", "climb_mult", 1.5, "오르는 높이 = 내 점프 높이 × 이 값");
    private static final Patch.Val MAX_DROP = Patch.of(110, "swarm", "max_drop", 3.0, "한 번에 내려가는 높이 — 임의로 정한 값");
    private static final Patch.Val MAX_NODES = Patch.ofInt(110, "swarm", "max_nodes", 6000, "길찾기 한 번에 살펴보는 칸 수 (서버 부담)");
    private static final Patch.Val RECALL_COOLDOWN = Patch.of(110, "sit Q recall", "recall_cooldown", 7, "회수 뒤 다시 만들기까지");
    private static final Patch.Val QUIT_COOLDOWN = Patch.of(110, "sit Q recall", "quit_cooldown", 15, "곤충이 있을 때 나갔다 들어오면");
    private static final Patch.Val SENSE_RANGE = Patch.of(110, "sense", "sense_range", 4, "이동 중 감지 범위");
    private static final Patch.Val SENSE_EVERY_MS = Patch.ofInt(110, "sense", "sense_every_ms", 3000, "같은 대상을 다시 감지하기까지");
    private static final Patch.Val GLOW_MS = Patch.ofInt(110, "sense", "glow_ms", 3000, "나만 보이는 발광 시간");
    private static final Patch.Val SENSE_ENERGY = Patch.of(110, "sense", "sense_energy", 10, "감지 한 번에 차는 에너지");
    private static final Patch.Val CHARGE_EVERY_MS = Patch.ofInt(110, "sense", "charge_every_ms", 1000, "감지로 차는 간격");
    private static final Patch.Val ENERGY_MAX = Patch.of(110, "energy", "energy_max", 100, "에너지 최대");
    private static final Patch.Val MAGIC_PER_ENERGY = Patch.of(110, "energy", "magic_per_energy", 5, "마법 이만큼마다 에너지 최대 +1");
    private static final Patch.Val ENERGY_REGEN = Patch.of(110, "energy", "energy_regen", 0.5, "초당 차는 에너지");
    private static final Patch.Val NEEDLE_COST = Patch.of(110, "right needle", "needle_cost", 30, "침 에너지 소모");
    private static final Patch.Val NEEDLE_DAMAGE = Patch.of(110, "right needle", "needle_damage", 1.0, "침 피해 = 공격력 비율");
    private static final Patch.Val NEEDLE_WAIT_MS = Patch.ofInt(110, "right needle", "needle_wait_ms", 1000, "생긴 뒤 날아가기까지 (검 기준)");
    private static final Patch.Val NEEDLE_LOCK_MS = Patch.ofInt(110, "right needle", "needle_lock_ms", 600, "후딜 : 공격 · 다음 침 X (검 기준)");
    private static final Patch.Val NEEDLE_SPEED = Patch.of(110, "right needle", "needle_speed", 2.5, "침 속도 (틱당 m) — 임의로 정한 값");
    private static final Patch.Val NEEDLE_RANGE = Patch.of(110, "right needle", "needle_range", 50, "침 사거리 — 임의로 정한 값");
    private static final Patch.Val NEEDLE_RADIUS = Patch.of(110, "right needle", "needle_radius", 0.25, "침 판정 반지름 — 임의로 정한 값");
    private static final Patch.Val WARP_WAIT = Patch.ofInt(110, "sit F warp", "warp_wait", 20, "순간이동까지 기본 1초 (틱)");
    private static final Patch.Val WARP_PER_BLOCK = Patch.of(110, "sit F warp", "warp_per_block", 0.1, "곤충까지 1m 당 늘어나는 선딜 (초)");
    private static final Patch.Val WARP_COST = Patch.of(110, "sit F warp", "warp_cost", 32, "순간이동 에너지 소모");
    private static final Patch.Val WARP_COOLDOWN = Patch.of(110, "sit F warp", "warp_cooldown", 32, "순간이동한 뒤부터");
    private static final Patch.Val UI_MS = Patch.ofInt(110, "ui", "ui_ms", 10000, "키를 안 누르면 액션바를 숨기기까지");
    private static final Patch.Val SWARM_HP = Patch.of(110, "swarm", "swarm_hp", 4.0, "곤충 체력 = 시전자 최대 체력 비율");
    private static final Patch.Val LOST_COOLDOWN = Patch.of(110, "swarm", "lost_cooldown", 2, "잃은 체력 1당 쿨타임 (초). 파괴 = 최대 체력 전부");
    private static final Patch.Val BEES_EVERY_MS = Patch.ofInt(110, "addon", "bees_every_ms", 500, "꿀벌떼 : 감지로 차는 간격이 줄어드는 만큼");
    private static final Patch.Val STING_MS = Patch.ofInt(110, "addon", "sting_ms", 2000, "벌침 : 쏜 뒤 이 안에 또 쏘면 할인");
    private static final Patch.Val STING_COST = Patch.of(110, "addon", "sting_cost", 0.5, "벌침 : 할인된 에너지 소모 비율");
    private static final Patch.Val WORKER_SPEED = Patch.of(110, "addon", "worker_speed", 0.15, "일벌 : 이동 속도 증가");
    private static final Patch.Val WORKER_MS = Patch.ofInt(110, "addon", "worker_ms", 3000, "일벌 : 지속");
    private static final Patch.Val DESIGN_AP = Patch.of(110, "addon", "design_ap", 0.05, "효율적인 설계 : 더 차는 에너지 = 마법 × 이 값");
    private static final Patch.Val SWEET_FOOD = Patch.of(110, "addon", "sweet_food", 0.10, "달콤한 실험 : 적용된 쿨타임 (초) × 이 값 (버림)");
    private static final Patch.Val POLLEN_SHARE = Patch.of(110, "addon", "pollen_share", 0.03, "꽃가루 : 곤충으로 모은 에너지 중 기록하는 비율");
    private static final Patch.Val POLLEN_OVER = Patch.of(110, "addon", "pollen_over", 0.5, "꽃가루 : 최대치를 넘을 수 있는 비율");
    // ===== 여기까지 =====
    private static final int BEES = 0, STING = 1, WORKER = 2, DESIGN = 3, SWEET = 4, POLLEN = 5;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("꿀벌떼", Material.BEE_NEST, "곤충이 에너지를 모을 수 있는 간격이", "0.5초 줄어든다."),
            AddOn.of("벌침", Material.PRISMARINE_SHARD, "침을 쏜 뒤 2초 안에 다시 쏘는 침은", "에너지를 50% 덜 쓴다.", "쏠 때마다 2초를 다시 센다."),
            AddOn.of("일벌", Material.SUGAR, "곤충이 에너지를 얻으면", "3초 동안 내 이동 속도가 15% 증가한다."),
            AddOn.of("효율적인 설계", Material.BEEHIVE, "곤충이 에너지를 얻을 때", "마법의 5% 만큼 더 얻는다."),
            AddOn.of("달콤한 실험", Material.HONEY_BOTTLE, "순간이동하면 적용된 쿨타임의 10% 만큼", "배고픔을 회복한다. (소수점 버림)", "배고픔이 가득 차고 남은 만큼은 체력으로 회복한다."),
            AddOn.of("꽃가루", Material.GLOWSTONE_DUST, "곤충이 모은 에너지의 3% 를 기록해 두고", "회수하면 기록한 만큼 에너지를 회복한다.", "최대치의 50% 까지 넘겨서 채울 수 있다."));
    private static final String WORKER_SOURCE = "swarm_worker";
    private static final double MIN_CLIMB = 1.05, MIN_SPEED = 2;   // 내가 묶여서 점프 · 이동이 0 이어도 곤충은 움직임 — 임의로 정한 값
    private static final double WALK_MPS = 4.317;            // 기본 걷는 속도
    private static final int WALL_DOWN = 2;                  // 벽을 봤을 때 아래로 찾는 칸
    private static final NamespacedKey NEEDLE = new NamespacedKey("cookie_swarm", "needle");
    private static final double BODY_HALF = 0.3, BODY_HEIGHT = 1.2;   // 길찾기 몸 크기 : 폭 1칸 · 높이 2칸 틈까지 지나감
    private static final int CHECK_TICKS = 5;                // 길이 그대로인지 보는 간격
    private static final long GUI_DROP_MS = 100, AFTER_RECALL_MS = 500;
    private static final String TAG = "cookie_swarm_flower", BODY_TAG = "cookie_swarm_body";
    private static final double BODY_SCALE = 2.2;
    private static final NamespacedKey[] MODELS = {
            new NamespacedKey("cookie_swarm", "swarm_a"), new NamespacedKey("cookie_swarm", "swarm_b"), new NamespacedKey("cookie_swarm", "swarm_c")};
    private static final Vector3f CENTER = new Vector3f(8, 8, 8);
    private static final Particle.DustOptions BLUE = new Particle.DustOptions(Color.fromRGB(96, 150, 245), 0.55f);
    private static final Particle.DustOptions PALE = new Particle.DustOptions(Color.fromRGB(205, 228, 255), 0.4f);

    /** 서 있을 수 있는 자리 : 칸 + 실제 발 높이 */
    private record Node(int x, int y, int z, double h) {
        Vector point() {
            return new Vector(x + 0.5, h, z + 0.5);
        }

        boolean sameCell(Node o) {
            return o != null && x == o.x && y == o.y && z == o.z;
        }
    }

    private static final class Flower {
        Node node;
        Location at;
        Pig body;
        BlockDisplay look;
        double cap;
        boolean gone;
    }

    private static final class Swarm {
        World world;
        Vector pos;                                     // 바닥 가운데
        Dolphin body;                                   // 맞는 몸 (안 보임)
        final List<Flower> flowers = new ArrayList<>();
        List<Node> path = new ArrayList<>();            // 앞으로 지날 자리
        Flower target;                                  // path 가 향하는 꽃
        Node on;                                        // 마지막으로 지난 자리 (오르내리는 중 발밑 확인)
        boolean moving;
        double pollen;                                  // 꽃가루 : 회수하면 돌려받을 에너지
        final ItemDisplay[] look = new ItemDisplay[MODELS.length];
        final Vector[] sway = new Vector[MODELS.length];
        final Vector[] swayTo = new Vector[MODELS.length];
        int tick;
    }

    /** 플레이어별 에너지 · 감지 */
    private static final class State {
        double energy;
        long stingUntil, workerUntil;                       // 애드온 : 할인되는 시각 · 이동 속도가 끝나는 시각 (0 = 없음)
        long lockUntil, nextCharge, used;                   // used = 마지막으로 이 능력의 키를 누른 시각
        int warp;                                           // 순간이동까지 남은 틱 (0 = 안 함)
        double warpCost;
        final Map<UUID, Long> sensed = new HashMap<>();     // 대상 → 다시 감지할 수 있는 시각
        final Map<Entity, Long> glow = new HashMap<>();     // 대상 → 발광 끝
    }

    private static final class Needle {
        Player owner;
        Location pos;
        Vector dir;
        double damage, traveled;
        long goAt;
        boolean flying;
        ItemDisplay look;
        ItemStack weapon;
        WaterShot water;
        AbilityUtil.Pierce pierce;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final List<Needle> needles = new ArrayList<>();
    private final NamespacedKey ownerKey;
    private final Map<UUID, Swarm> swarms = new HashMap<>();
    private final Map<UUID, Flower> bodies = new HashMap<>();       // 꽃의 몸 → 꽃
    private final Map<UUID, Long> recalledAt = new HashMap<>();
    private final Map<UUID, Long> invClick = new HashMap<>();
    private final Map<UUID, Double> quitWith = new HashMap<>();     // 곤충이 있을 때 나감 → 들어올 때 쿨타임

    public Ability110_Swarm(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.ownerKey = new NamespacedKey(plugin, "swarm_flower_owner");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        AbilityUtil.addCcImmunity(Ability110_Swarm::ours);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 110;
    }

    @Override
    public String name() {
        return "곤충 무리";
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private static boolean has(Player p, int addOn) {
        return AddOns.on(p, 110, addOn);
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private static double maxHealth(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? 20 : a.getValue();
    }

    // =========================================================================
    // 우클릭 + F : 꽃
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        if (AbilityUtil.isUtilCombo(p)) {
            touch(p, m);
            startWarp(p, m);
            return true;
        }
        if (!AbilityUtil.isAttackCombo(m, p)) return false;
        if (warping(p)) return true;
        touch(p, m);
        plant(p, m);
        return true;
    }

    /** 이 능력의 키를 누름 → 액션바를 10초 더 보여 줌 */
    private void touch(Player p, AbilityManager m) {
        state(p).used = System.currentTimeMillis();
        m.showActionBar(p);
    }

    // ===== 앉기 + F : 1초 + 1m 당 0.1초 뒤 곤충 자리로 =====

    private void startWarp(Player p, AbilityManager m) {
        State st = state(p);
        if (st.warp > 0) return;
        if (!m.isReady(p, Cool.AC) || st.energy + 1e-6 < WARP_COST.d()) {
            m.coolSound(p);
            return;
        }
        Swarm s = swarms.get(p.getUniqueId());
        if (s == null) {
            m.flashError(p, "곤충이 없습니다");
            return;
        }
        st.warpCost = WARP_COST.d();
        st.energy -= st.warpCost;
        double far = s.world == p.getWorld() ? s.pos.distance(p.getLocation().toVector()) : 0;
        st.warp = Math.max(1, WARP_WAIT.i() + (int) Math.round(far * WARP_PER_BLOCK.d() * 20));
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_PORTAL_TRIGGER, 0.4f, 1.9f);
    }

    /** 순간이동을 기다리는 중 = 다른 기술 X */
    private boolean warping(Player p) {
        State st = states.get(p.getUniqueId());
        return st != null && st.warp > 0;
    }

    private void tickWarps() {
        for (Map.Entry<UUID, State> en : new ArrayList<>(states.entrySet())) {
            State st = en.getValue();
            if (st.warp <= 0) continue;
            Player p = Bukkit.getPlayer(en.getKey());
            Swarm s = swarms.get(en.getKey());
            if (p == null || p.isDead() || s == null) {
                cancelWarp(st);
                continue;
            }
            p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1, 0), 3, 0.35, 0.6, 0.35, 0, BLUE);
            if (--st.warp > 0) continue;
            warp(p, s, st);
            touch(p, plugin.getAbilityManager());            // 기다린 시간이 길어도 평소 액션바로 이어지게
        }
    }

    private void cancelWarp(State st) {
        if (st.warpCost > 0) st.energy += st.warpCost;
        st.warp = 0;
        st.warpCost = 0;
    }

    private void warp(Player p, Swarm s, State st) {
        AbilityManager m = plugin.getAbilityManager();
        Location to = s.pos.toLocation(s.world, p.getLocation().getYaw(), p.getLocation().getPitch());
        Vector move = to.toVector().subtract(p.getLocation().toVector()).add(new Vector(0, 0.02, 0));
        boolean fits = !s.world.hasCollisionsIn(p.getBoundingBox().shift(move).expand(-0.01));
        if (!fits || Root.isRooted(p)) {
            cancelWarp(st);
            m.flashError(p, fits ? "지금은 이동할 수 없습니다" : "곤충이 있는 곳이 너무 좁습니다");
            return;
        }
        Location from = p.getLocation().add(0, 1, 0);
        p.leaveVehicle();
        if (!p.teleport(to)) {
            cancelWarp(st);
            return;
        }
        st.warpCost = 0;
        p.setVelocity(new Vector());
        p.setFallDistance(0);
        m.setCooldown(p, Cool.AC, WARP_COOLDOWN.d());
        if (has(p, SWEET)) sweet(p, (int) Math.floor(m.get(p, Cool.AC) * SWEET_FOOD.d() + 1e-9));
        for (Location at : new Location[]{from, to.clone().add(0, 1, 0)}) {
            at.getWorld().spawnParticle(Particle.DUST, at, 40, 0.4, 0.7, 0.4, 0, PALE);
            at.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.6f);
        }
    }

    /** 달콤한 실험 : 배고픔 먼저, 넘친 만큼 체력 */
    private static void sweet(Player p, int amount) {
        if (amount <= 0) return;
        int food = Math.min(amount, Math.max(0, 20 - p.getFoodLevel()));
        if (food > 0) p.setFoodLevel(p.getFoodLevel() + food);
        if (amount > food) p.heal(amount - food);
        p.playSound(p.getLocation(), Sound.ITEM_HONEY_BOTTLE_DRINK, 0.7f, 1.3f);
    }

    private void plant(Player p, AbilityManager m) {
        Swarm s = swarms.get(p.getUniqueId());
        if (s == null && !m.isReady(p, Cool.AB)) {
            m.coolSound(p);
            return;
        }
        if (s != null && s.flowers.size() >= MAX_FLOWERS.i()) {
            m.flashError(p, "꽃은 " + MAX_FLOWERS.i() + "개까지 만들 수 있습니다");
            return;
        }
        Location eye = p.getEyeLocation();
        World w = p.getWorld();
        RayTraceResult hit = w.rayTraceBlocks(eye, eye.getDirection(), RANGE.d(), FluidCollisionMode.ALWAYS, true);
        List<Node> spots = hit == null ? List.of() : spots(w, hit);
        if (spots.isEmpty()) {
            m.flashError(p, hit != null && hit.getHitBlockFace() == BlockFace.UP && !hit.getHitBlock().isLiquid()
                    ? "곤충이 갈 수 없는 곳입니다" : "바닥에만 만들 수 있습니다");
            return;
        }
        Node from;
        if (s == null) {
            Location g = AbilityUtil.groundBelow(p.getLocation(), 10);
            from = g == null ? nodeUnder(w, p.getLocation().toVector(), 10) : nodeUnder(w, g.toVector().add(new Vector(0, 0.01, 0)), 2);
            if (from == null) from = nodeUnder(w, p.getLocation().toVector(), 10);      // 물 · 용암 위
        } else if (!s.flowers.isEmpty()) {
            from = s.flowers.getLast().node;
        } else {
            from = nodeUnder(w, s.pos, 3);
        }
        Node goal = null;
        for (Node n : spots) {
            if (s != null && s.flowers.stream().anyMatch(f -> f.node.sameCell(n))) {
                m.flashError(p, "이미 꽃이 있습니다");
                return;
            }
            if (from == null || findPath(w, from, n, climb(p)) == null) continue;
            goal = n;
            break;
        }
        if (goal == null) {
            m.flashError(p, "곤충이 갈 수 없는 곳입니다");
            return;
        }
        if (s == null) {
            s = spawn(p, from);
            swarms.put(p.getUniqueId(), s);
        }
        s.flowers.add(flower(p, w, goal));
        m.showActionBar(p);
    }

    /** 바라본 곳 → 꽃 자리 후보 (앞쪽부터). 바닥 = 그 자리 / 벽 옆면 = 그 블록 윗면, 다음은 벽 바로 아래 바닥 (2칸까지) */
    private static List<Node> spots(World w, RayTraceResult hit) {
        List<Node> out = new ArrayList<>();
        Block b = hit.getHitBlock();
        BlockFace face = hit.getHitBlockFace();
        if (b == null || face == null || b.isLiquid()) return out;
        Vector at = hit.getHitPosition();
        if (face == BlockFace.UP) {
            Node n = nodeNear(w, at.getBlockX(), (int) Math.floor(at.getY() + 0.01), at.getBlockZ(), 0, 1);
            if (n != null) out.add(n);
        } else if (face.getModY() == 0) {
            Node top = nodeNear(w, b.getX(), b.getY() + 1, b.getZ(), 0, 1);      // 반블록 등은 그 칸 안이 윗면
            if (top != null) out.add(top);
            Node low = nodeNear(w, b.getX() + face.getModX(), b.getY(), b.getZ() + face.getModZ(), 0, WALL_DOWN);
            if (low != null) out.add(low);
        }
        return out;
    }

    /** 내 걷는 속도 × 220% (초당 m). 달리기는 빼고 이동 속도 스탯 · 효과는 반영 */
    private static double speed(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MOVEMENT_SPEED);
        double v = a == null ? 0.1 : a.getValue();
        if (p.isSprinting()) v /= 1.3;
        return Math.max(MIN_SPEED, WALK_MPS * v / 0.1 * p.getWalkSpeed() / PlayerSpeed.DEFAULT_WALK * SPEED.d());
    }

    /** 내 점프 높이 × 1.5 (기본 1.25m → 1.88m). 점프력 · 중력 스탯과 점프 강화 반영 */
    private static double climb(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.JUMP_STRENGTH), g = p.getAttribute(Attribute.GRAVITY);
        double v = a == null ? 0.42 : a.getValue(), down = g == null ? 0.08 : Math.max(0.01, g.getValue()), h = 0;
        PotionEffect jump = p.getPotionEffect(PotionEffectType.JUMP_BOOST);
        if (jump != null) v += 0.1 * (jump.getAmplifier() + 1);
        for (int i = 0; i < 200 && v > 0; i++) {
            h += v;
            v = (v - down) * 0.98;
        }
        return Math.clamp(h * CLIMB_MULT.d(), MIN_CLIMB, 12);
    }

    private Flower flower(Player p, World w, Node n) {
        Flower f = new Flower();
        f.node = n;
        f.at = n.point().toLocation(w);
        double hp = Math.max(1, maxHealth(p) * FLOWER_HP.d());
        f.cap = Math.max(0.5, maxHealth(p) * FLOWER_CAP.d());
        f.body = w.spawn(f.at, Pig.class, b -> {
            b.addScoreboardTag(TAG);
            b.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, p.getUniqueId().toString());
            b.setPersistent(false);
            b.setRemoveWhenFarAway(false);
            b.setAdult();
            b.setAgeLock(true);
            b.setAI(false);
            b.setGravity(false);
            b.setSilent(true);
            b.setInvisible(true);
            b.setCollidable(false);
            AttributeInstance a = b.getAttribute(Attribute.MAX_HEALTH);
            if (a != null) a.setBaseValue(hp);
            b.setHealth(hp);
        });
        float k = 1.1f;
        f.look = w.spawn(f.at, BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.setBlock(Material.BLUE_ORCHID.createBlockData());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(-k / 2, 0, -k / 2), new Quaternionf(), new Vector3f(k), new Quaternionf()));
        });
        bodies.put(f.body.getUniqueId(), f);
        w.playSound(f.at, Sound.BLOCK_AZALEA_LEAVES_PLACE, 1f, 1.3f);
        w.playSound(f.at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.5f);
        w.spawnParticle(Particle.DUST, f.at.clone().add(0, 0.5, 0), 14, 0.3, 0.3, 0.3, 0, BLUE);
        return f;
    }

    /** 꽃 없애기 (목록에서는 부른 쪽이 뺌) */
    private void breakFlower(Flower f, boolean effect) {
        if (f.gone) return;
        f.gone = true;
        bodies.remove(f.body.getUniqueId());
        if (!f.body.isDead()) f.body.remove();
        f.look.remove();
        if (!effect) return;
        World w = f.at.getWorld();
        w.playSound(f.at, Sound.BLOCK_AZALEA_LEAVES_BREAK, 1f, 1.1f);
        w.spawnParticle(Particle.BLOCK, f.at.clone().add(0, 0.5, 0), 16, 0.25, 0.3, 0.25, 0, Material.BLUE_ORCHID.createBlockData());
    }

    private void breakAll(Swarm s, boolean effect) {
        for (Flower f : s.flowers) breakFlower(f, effect);
        s.flowers.clear();
        s.target = null;
        s.path = new ArrayList<>();
    }

    // =========================================================================
    // 꽃이 맞음
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFlowerHurt(EntityDamageEvent event) {
        Flower f = bodies.get(event.getEntity().getUniqueId());
        Swarm s = f != null ? null : swarmOf(event.getEntity());
        if (f == null && s == null) return;
        EntityDamageEvent.DamageCause c = event.getCause();
        if (c == EntityDamageEvent.DamageCause.KILL || c == EntityDamageEvent.DamageCause.VOID) return;
        if (event.getDamageSource().getCausingEntity() == null) {       // 불 · 낙하 · 질식 등은 X
            event.setCancelled(true);
            return;
        }
        if (s != null) {
            Location at = center(s);
            s.world.playSound(at, Sound.ENTITY_BEE_HURT, 0.9f, 1.4f);
            s.world.spawnParticle(Particle.DUST, at, 14, 0.6, 0.35, 0.6, 0, PALE);
            return;
        }
        double fin = event.getFinalDamage();
        if (fin > f.cap) event.setDamage(event.getDamage() * f.cap / fin);
        World w = f.at.getWorld();
        w.playSound(f.at, Sound.BLOCK_GRASS_BREAK, 1f, 1.3f);
        w.spawnParticle(Particle.BLOCK, f.at.clone().add(0, 0.5, 0), 6, 0.2, 0.25, 0.2, 0, Material.BLUE_ORCHID.createBlockData());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onFlowerDeath(EntityDeathEvent event) {
        Flower f = bodies.get(event.getEntity().getUniqueId());
        if (f == null) {
            destroyed(event);
            return;
        }
        event.getDrops().clear();
        event.setDroppedExp(0);
        for (Swarm s : swarms.values()) s.flowers.remove(f);
        breakFlower(f, true);
        Bukkit.getScheduler().runTask(plugin, () -> event.getEntity().remove());      // 쓰러지는 연기 X
    }

    /** 곤충이 파괴됨 → 꽃도 사라지고 쿨타임 (곤충 최대 체력 × 2)초 */
    private void destroyed(EntityDeathEvent event) {
        Swarm s = swarmOf(event.getEntity());
        if (s == null) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        double max = bodyMax(s);
        UUID owner = swarms.entrySet().stream().filter(e -> e.getValue() == s).map(Map.Entry::getKey).findFirst().orElse(null);
        swarms.remove(owner);
        vanish(s, true);
        s.world.playSound(center(s), Sound.ENTITY_BEE_DEATH, 1f, 0.9f);
        Player p = owner == null ? null : Bukkit.getPlayer(owner);
        if (p == null) return;
        AbilityManager m = plugin.getAbilityManager();
        m.setCooldown(p, Cool.AB, Math.max(RECALL_COOLDOWN.d(), max * LOST_COOLDOWN.d()));
        m.flashError(p, "곤충이 파괴되었습니다");
    }

    private Swarm swarmOf(Entity e) {
        if (!e.getScoreboardTags().contains(BODY_TAG)) return null;
        for (Swarm s : swarms.values()) if (s.body.getUniqueId().equals(e.getUniqueId())) return s;
        return null;
    }

    /** 꽃 · 곤충의 몸 */
    private static boolean ours(Entity e) {
        return e.getScoreboardTags().contains(TAG) || e.getScoreboardTags().contains(BODY_TAG);
    }

    private static double bodyMax(Swarm s) {
        AttributeInstance a = s.body.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? s.body.getHealth() : a.getValue();
    }

    /** 잃은 체력 × 2 초와 기본 쿨타임 중 긴 쪽 */
    private static double lostCooldown(Swarm s, double base) {
        return Math.max(base, Math.max(0, bodyMax(s) - s.body.getHealth()) * LOST_COOLDOWN.d());
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (event.getTarget() != null && ours(event.getTarget())) event.setCancelled(true);
    }

    /** 당근 · 끈 · 안장 등 X */
    @EventHandler(ignoreCancelled = true)
    public void onClickFlower(PlayerInteractEntityEvent event) {
        if (ours(event.getRightClicked())) event.setCancelled(true);
    }

    // =========================================================================
    // 앉기 + Q : 회수
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player p && owns(p)) invClick.put(p.getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!p.isSneaking() || !owns(p)) return;
        long now = System.currentTimeMillis();
        if (now - invClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_MS) return;       // 인벤토리 창에서 버린 것
        if (now - recalledAt.getOrDefault(p.getUniqueId(), 0L) <= AFTER_RECALL_MS) {       // 연달아 눌러서 무기를 버리지 않게
            event.setCancelled(true);
            return;
        }
        if (!swarms.containsKey(p.getUniqueId())) return;
        event.setCancelled(true);
        if (warping(p)) return;
        recalledAt.put(p.getUniqueId(), now);
        touch(p, plugin.getAbilityManager());
        recall(p);
    }

    /** 사라지고 쿨타임 */
    private void recall(Player p) {
        Swarm s = swarms.remove(p.getUniqueId());
        if (s == null) return;
        double cooldown = lostCooldown(s, RECALL_COOLDOWN.d());
        if (s.pollen > 0 && has(p, POLLEN)) {
            State st = state(p);
            st.energy = Math.max(st.energy, Math.min(energyMax(p) * (1 + POLLEN_OVER.d()), st.energy + s.pollen));
        }
        vanish(s, true);
        AbilityManager m = plugin.getAbilityManager();
        m.setCooldown(p, Cool.AB, cooldown);
        m.showActionBar(p);
    }

    private void vanish(Swarm s, boolean effect) {
        breakAll(s, effect);
        for (ItemDisplay d : s.look) PackModel.remove(d);
        s.body.remove();
        if (!effect) return;
        Location at = s.pos.toLocation(s.world).add(0, 0.6, 0);
        s.world.playSound(at, Sound.ENTITY_BEE_POLLINATE, 1f, 1.4f);
        s.world.spawnParticle(Particle.DUST, at, 50, 0.6, 0.35, 0.6, 0, BLUE);
    }

    // =========================================================================
    // 곤충 : 생성 · 매 틱
    // =========================================================================

    private Swarm spawn(Player p, Node from) {
        Swarm s = new Swarm();
        s.world = p.getWorld();
        s.pos = from.point();
        for (int i = 0; i < MODELS.length; i++) {
            s.sway[i] = new Vector();
            s.swayTo[i] = new Vector();
            s.look[i] = PackModel.spawn(center(s), MODELS[i], new Quaternionf(), new Vector(), CENTER, 1f, true);
        }
        double hp = Math.clamp(maxHealth(p) * SWARM_HP.d(), 1, 1024);
        s.body = s.world.spawn(s.pos.toLocation(s.world), Dolphin.class, b -> {
            b.addScoreboardTag(BODY_TAG);
            b.customName(Component.text("곤충 무리"));
            b.setPersistent(false);
            b.setRemoveWhenFarAway(false);
            b.setAI(false);
            b.setGravity(false);
            b.setSilent(true);
            b.setInvisible(true);
            b.setCollidable(false);
            b.setCanPickupItems(false);
            AttributeInstance size = b.getAttribute(Attribute.SCALE), a = b.getAttribute(Attribute.MAX_HEALTH);
            if (size != null) size.setBaseValue(BODY_SCALE);
            if (a != null) a.setBaseValue(hp);
            b.setHealth(a == null ? b.getHealth() : a.getValue());
        });
        Location at = center(s);
        s.world.playSound(at, Sound.ENTITY_BEE_LOOP_AGGRESSIVE, 1f, 1.5f);
        s.world.spawnParticle(Particle.DUST, at, 40, 0.6, 0.35, 0.6, 0, PALE);
        return s;
    }

    private static Location center(Swarm s) {
        return s.pos.toLocation(s.world).add(0, 0.62, 0);
    }

    private void tickAll() {
        tickNeedles();
        tickWarps();
        tickWorker();
        if (Bukkit.getCurrentTick() % 2 == 0) tickGlow();
        if (swarms.isEmpty()) return;
        for (Map.Entry<UUID, Swarm> en : new ArrayList<>(swarms.entrySet())) {
            Player p = Bukkit.getPlayer(en.getKey());
            Swarm s = en.getValue();
            if (p == null) continue;
            if (p.getWorld() != s.world || !loaded(s.world, s.pos.getBlockX(), s.pos.getBlockZ()) || !s.look[0].isValid() || !s.body.isValid()) {
                recall(p);                                       // 다른 세계로 감 · 너무 멀어서 지형이 내려감
                continue;
            }
            s.tick++;
            tickFlowers(s);
            Vector was = s.pos.clone();
            tickMove(p, s);
            s.moving = was.distanceSquared(s.pos) > 1e-6;
            if (s.moving && s.tick % 2 == 0 && swarms.get(en.getKey()) == s) sense(p, s);
            if (swarms.get(en.getKey()) != s) continue;
            s.body.teleport(s.pos.toLocation(s.world));
            s.body.setFireTicks(0);
            draw(s);
        }
    }

    private void tickFlowers(Swarm s) {
        boolean check = s.tick % CHECK_TICKS == 0;
        for (Flower f : new ArrayList<>(s.flowers)) {
            boolean floor = !check || !loaded(s.world, f.node.x, f.node.z) || same(f.node, node(s.world, f.node.x, f.node.y, f.node.z));
            if (!f.body.isValid() || !floor) {                   // 바닥이 사라졌거나 막힘
                s.flowers.remove(f);
                breakFlower(f, true);
                continue;
            }
            if (f.body.getLocation().distanceSquared(f.at) > 0.01) f.body.teleport(f.at);      // 당기기 · 넉백 X
        }
    }

    private void tickMove(Player p, Swarm s) {
        Node here = nodeUnder(s.world, s.pos, 0.6);
        if (here == null && !s.path.isEmpty()) {                 // 높은 곳을 오르내리는 중 = 지난 자리나 다음 자리가 그대로면 괜찮음
            Node to = s.path.getFirst();
            if (still(s.world, to)) here = to;
            else if (s.on != null && still(s.world, s.on)) here = s.on;
        }
        if (here == null) {                                      // 발밑이 사라짐 → 떨어짐
            s.pos.setY(s.pos.getY() - 0.5);
            s.target = null;
            s.on = null;
            s.path = new ArrayList<>();
            if (s.pos.getY() < s.world.getMinHeight()) recall(p);
            return;
        }
        if (s.flowers.isEmpty()) {
            s.target = null;
            if (!s.path.isEmpty()) s.path = new ArrayList<>();
            s.pos.setY(s.pos.getY() + (here.h - s.pos.getY()) * 0.4);
            return;
        }
        Flower next = s.flowers.getFirst();
        boolean again = s.target != next;
        if (!again && s.tick % CHECK_TICKS == 0) {               // 길의 블록이 바뀌었는지
            for (Node n : s.path) {
                if (still(s.world, n)) continue;
                again = true;
                break;
            }
        }
        if (again) {
            List<Node> path = findPath(s.world, here, next.node, climb(p));
            if (path == null) {                                  // 못 감 → 남은 꽃이 모두 부서짐
                breakAll(s, true);
                plugin.getAbilityManager().flashError(p, "곤충이 갈 길이 막혔습니다");
                return;
            }
            s.target = next;
            s.path = path;
            s.on = here;
        }
        double left = speed(p) / 20;
        while (left > 1e-6 && !s.path.isEmpty()) {
            Node n = s.path.getFirst();
            Vector end = n.point(), to = end;
            double up = n.h - s.pos.getY();
            if (up > 0.6) to = s.pos.clone().setY(n.h);          // 높은 곳 : 위로 먼저, 그다음 옆으로
            else if (up < -0.6 && Math.hypot(end.getX() - s.pos.getX(), end.getZ() - s.pos.getZ()) > 1e-4) to = end.clone().setY(s.pos.getY());
            Vector d = to.clone().subtract(s.pos);
            double len = d.length();
            if (len <= left) {
                s.pos = to.clone();
                left -= len;
                if (to != end) continue;
                s.on = n;
                s.path.removeFirst();
            } else {
                s.pos.add(d.multiply(left / len));
                left = 0;
            }
        }
        if (s.path.isEmpty()) {                                  // 도착
            s.flowers.remove(next);
            breakFlower(next, true);
            s.target = null;
            s.world.playSound(center(s), Sound.ENTITY_BEE_POLLINATE, 0.9f, 1.2f);
            plugin.getAbilityManager().showActionBar(p);
        }
    }

    /** 모델 3장을 따로 흔들기 + 파티클 조금 */
    private void draw(Swarm s) {
        Location at = center(s);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < s.look.length; i++) {
            if ((s.tick + i * 3) % 9 == 0) s.swayTo[i] = new Vector(r.nextDouble(-0.09, 0.09), r.nextDouble(-0.06, 0.06), r.nextDouble(-0.09, 0.09));
            s.sway[i].add(s.swayTo[i].clone().subtract(s.sway[i]).multiply(0.18));
            PackModel.move(s.look[i], at, new Quaternionf().rotateY((float) (Math.PI / 2 * i)), s.sway[i], CENTER, 1f);
        }
        if (s.tick % 2 == 0) {
            for (int i = 0; i < 3; i++) {
                Location pt = at.clone().add(r.nextDouble(-1, 1), r.nextDouble(-0.6, 0.6), r.nextDouble(-1, 1));
                s.world.spawnParticle(Particle.DUST, pt, 1, 0, 0, 0, 0, i == 0 ? PALE : BLUE);
            }
        }
        if (s.tick % 40 == 1) s.world.playSound(at, Sound.ENTITY_BEE_LOOP, 0.35f, 1.7f);
    }

    // =========================================================================
    // 감지 · 에너지
    // =========================================================================

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    private static double energyMax(Player p) {
        return ENERGY_MAX.d() + Math.floor(Math.max(0, StatBridge.getMagic(p)) / Math.max(0.01, MAGIC_PER_ENERGY.d()));
    }

    /** 이동 중 : 4m 안 대상마다 3초에 한 번 → 나만 보이는 발광, 에너지는 1초에 한 번만 */
    private void sense(Player p, Swarm s) {
        State st = state(p);
        long now = System.currentTimeMillis();
        double range = SENSE_RANGE.d();
        Location at = center(s);
        Vector c = at.toVector();
        st.sensed.values().removeIf(until -> until <= now);
        boolean any = false;
        for (Entity e : s.world.getNearbyEntities(at, range + 1, range + 1, range + 1)) {
            if (!(e instanceof LivingEntity le) || ours(e) || e.getScoreboardTags().contains(CowboyTraps.TAG) || !AbilityUtil.canHit(p, e)) continue;
            if (st.sensed.containsKey(e.getUniqueId()) || AbilityUtil.distanceToBody(c, le) > range) continue;
            st.sensed.put(e.getUniqueId(), now + SENSE_EVERY_MS.i());
            st.glow.put(e, now + GLOW_MS.i());
            ClientGlow.show(p, e);
            any = true;
        }
        if (!any) return;
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.7f);
        if (now < st.nextCharge) return;
        st.nextCharge = now + Math.max(0, CHARGE_EVERY_MS.i() - (has(p, BEES) ? BEES_EVERY_MS.i() : 0));
        collect(p, s, st, now);
    }

    /** 곤충이 에너지를 얻음 (가득 차 있어도 일벌 · 꽃가루는 됨) */
    private void collect(Player p, Swarm s, State st, long now) {
        double gain = SENSE_ENERGY.d() + (has(p, DESIGN) ? Math.max(0, StatBridge.getMagic(p)) * DESIGN_AP.d() : 0);
        st.energy = Math.min(Math.max(st.energy, energyMax(p)), st.energy + gain);
        if (has(p, POLLEN)) s.pollen += gain * POLLEN_SHARE.d();
        if (!has(p, WORKER)) return;
        st.workerUntil = now + WORKER_MS.i();
        PlayerSpeed.set(p, WORKER_SOURCE, 1 + WORKER_SPEED.d(), 1, false);
    }

    private void tickWorker() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            if (en.getValue().workerUntil > 0 && now >= en.getValue().workerUntil) endWorker(en.getKey(), en.getValue());
        }
    }

    private static void endWorker(UUID id, State st) {
        if (st.workerUntil <= 0) return;
        st.workerUntil = 0;
        Player p = Bukkit.getPlayer(id);
        if (p != null) PlayerSpeed.clear(p, WORKER_SOURCE);
    }

    /** 지금 침 한 번에 드는 에너지 */
    private static double needleCost(Player p, State st) {
        return NEEDLE_COST.d() * (System.currentTimeMillis() < st.stingUntil && has(p, STING) ? STING_COST.d() : 1);
    }

    private void tickGlow() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            if (en.getValue().glow.isEmpty()) continue;
            Player p = Bukkit.getPlayer(en.getKey());
            Iterator<Map.Entry<Entity, Long>> it = en.getValue().glow.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Entity, Long> g = it.next();
                if (p == null || !g.getKey().isValid() || g.getKey().getWorld() != p.getWorld()) it.remove();
                else if (now >= g.getValue()) {
                    ClientGlow.hide(p, g.getKey());
                    it.remove();
                } else ClientGlow.show(p, g.getKey());
            }
        }
    }

    // =========================================================================
    // 우클릭 꾹 + 좌클릭 : 침
    // =========================================================================

    /** 우클릭만으로는 아무 일 X (침을 쏠 수 있을 때는 도끼 · 괭이의 블록 우클릭만 막음) */
    @Override
    public boolean onRightClick(Player p, AbilityManager m) {
        if (!AbilityUtil.isMeleeWeapon(p.getInventory().getItemInMainHand())) return false;
        if (warping(p)) return true;
        touch(p, m);
        State st = state(p);
        return System.currentTimeMillis() < st.lockUntil || st.energy + 1e-6 >= needleCost(p, st);
    }

    /** 우클릭을 누른 채 좌클릭 = 침. 후딜 0.6초 동안은 공격 X */
    @Override
    public boolean onLeftClick(Player p, AbilityManager m) {
        long now = System.currentTimeMillis();
        State st = state(p);
        if (now < st.lockUntil) return true;
        ItemStack weapon = p.getInventory().getItemInMainHand();
        if (st.warp > 0 || !m.isHoldingRightClick(p) || !AbilityUtil.isMeleeWeapon(weapon)) return false;
        touch(p, m);
        double cost = needleCost(p, st);
        if (st.energy + 1e-6 < cost) {
            m.coolSound(p);
            return false;
        }
        st.energy -= cost;
        st.stingUntil = now + STING_MS.i();
        st.lockUntil = now + AbilityUtil.attackInterval(p, NEEDLE_LOCK_MS.i());
        Vector dir = p.getEyeLocation().getDirection();
        AbilityUtil.useWear(p, null);
        needle(p, dir, weapon, now);
        if (AbilityUtil.multishot(p)) for (Vector d : AbilityUtil.multiDirs(dir)) needle(p, d, weapon, now);   // 다중 발사 : 양옆 +2
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.9f, 1.6f);
        m.showActionBar(p);
        return true;
    }

    /** 머리 오른쪽 위 공중에, 누른 순간 조준점을 보게 생김. 그 뒤 내가 움직여도 그대로 */
    private void needle(Player p, Vector dir, ItemStack weapon, long now) {
        Location eye = p.getEyeLocation();
        World w = p.getWorld();
        Vector side = new Vector(-Math.cos(Math.toRadians(eye.getYaw())), 0, -Math.sin(Math.toRadians(eye.getYaw())));
        Vector off = side.multiply(0.65).add(new Vector(0, 0.35, 0)).add(dir.clone().multiply(0.5));
        RayTraceResult wall = w.rayTraceBlocks(eye, off, off.length() + 0.1, FluidCollisionMode.NEVER, true);
        Location at = wall == null ? eye.clone().add(off) : eye.clone();
        RayTraceResult aim = w.rayTrace(eye, dir, NEEDLE_RANGE.d(), FluidCollisionMode.NEVER, true, 0.1, e -> AbilityUtil.canHit(p, e));
        Vector to = aim != null ? aim.getHitPosition() : eye.toVector().add(dir.clone().multiply(NEEDLE_RANGE.d()));
        Vector line = to.subtract(at.toVector());
        Needle n = new Needle();
        n.owner = p;
        n.pos = at;
        n.dir = aim != null && line.length() < 2 ? dir.clone().normalize() : line.normalize();
        n.damage = StatBridge.getAttackDamage(p) * NEEDLE_DAMAGE.d();
        n.goAt = now + AbilityUtil.attackInterval(p, NEEDLE_WAIT_MS.i());
        n.weapon = weapon.clone();
        n.water = new WaterShot(NEEDLE_RANGE.d());
        n.pierce = new AbilityUtil.Pierce(p);
        n.look = PackModel.spawn(at, NEEDLE, CubeModel.lookAlong(n.dir), new Vector(), CENTER, 1f, true);
        needles.add(n);
        w.spawnParticle(Particle.DUST, at, 8, 0.15, 0.15, 0.15, 0, PALE);
    }

    private void dropNeedles(UUID owner) {
        needles.removeIf(n -> {
            if (owner != null && !n.owner.getUniqueId().equals(owner)) return false;
            PackModel.remove(n.look);
            return true;
        });
    }

    private void tickNeedles() {
        if (needles.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (Needle n : new ArrayList<>(needles)) {
            if (!needles.contains(n)) continue;
            boolean keep = n.owner.isOnline() && n.look.isValid() && (n.flying || now < n.goAt || launch(n)) && (!n.flying || fly(n));
            if (keep) continue;
            PackModel.remove(n.look);
            needles.remove(n);
        }
    }

    private boolean launch(Needle n) {
        n.flying = true;
        n.pos.getWorld().playSound(n.pos, Sound.ITEM_TRIDENT_THROW, 0.8f, 1.7f);
        return true;
    }

    /** 한 틱 날아감. 끝나면 false */
    private boolean fly(Needle n) {
        World w = n.pos.getWorld();
        double len = NEEDLE_SPEED.d() * n.water.speed();
        while (len > 1e-6) {
            RayTraceResult hit = w.rayTrace(n.pos, n.dir, len, FluidCollisionMode.NEVER, true, NEEDLE_RADIUS.d(),
                    e -> AbilityUtil.canHit(n.owner, e) && n.pierce.fresh(e));
            double go = hit == null ? len : Math.min(len, n.pos.toVector().distance(hit.getHitPosition()));
            Vector from = n.pos.toVector(), next = from.clone().add(n.dir.clone().multiply(go));
            if (!n.water.advance(w, from, next)) return false;
            w.spawnParticle(Particle.DUST, n.pos, 2, 0.02, 0.02, 0.02, 0, BLUE);
            n.pos = next.toLocation(w);
            n.traveled += go;
            len -= go;
            PackModel.move(n.look, n.pos, CubeModel.lookAlong(n.dir), new Vector(), CENTER, 1f);
            if (hit == null) return n.traveled < NEEDLE_RANGE.d();
            w.spawnParticle(Particle.DUST, n.pos, 10, 0.12, 0.12, 0.12, 0, PALE);
            if (!(hit.getHitEntity() instanceof LivingEntity le)) {
                w.playSound(n.pos, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 0.8f, 1.5f);
                return false;
            }
            le.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(le, n.damage * n.water.damage() * n.pierce.mult(), n.owner, n.weapon, AbilityUtil.Kind.PROJECTILE, from);
            w.playSound(n.pos, Sound.ENTITY_BEE_STING, 1f, 1.2f);
            if (!n.pierce.after(le)) return false;
        }
        return true;
    }

    // =========================================================================
    // 길찾기 (바닥)
    // =========================================================================

    private static boolean loaded(World w, int x, int z) {
        return w.isChunkLoaded(x >> 4, z >> 4);
    }

    private static boolean still(World w, Node n) {
        return same(n, node(w, n.x, n.y, n.z));
    }

    private static boolean same(Node a, Node b) {
        return b != null && Math.abs(a.h - b.h) < 0.01;
    }

    private static boolean wet(Block b) {
        return b.isLiquid() || b.getType() == Material.BUBBLE_COLUMN || b.getBlockData() instanceof Waterlogged wl && wl.isWaterlogged();
    }

    /** 이 블록이 막는 높이 (0 = 안 막음, 울타리 1.5) */
    private static double top(Block b) {
        if (b.isEmpty()) return 0;
        double t = 0;
        for (BoundingBox bb : b.getCollisionShape().getBoundingBoxes()) t = Math.max(t, bb.getMaxY());
        return t;
    }

    private static boolean free(World w, double x, double y, double z) {
        return !w.hasCollisionsIn(new BoundingBox(x - BODY_HALF, y + 0.02, z - BODY_HALF, x + BODY_HALF, y + BODY_HEIGHT, z + BODY_HALF));
    }

    /** 그 칸에 서 있을 수 있으면 자리, 아니면 null. 물 · 용암 · 가루눈 속 X, 그 위는 O */
    private static Node node(World w, int x, int y, int z) {
        if (y <= w.getMinHeight() || y >= w.getMaxHeight() - 1 || !loaded(w, x, z)) return null;
        Block b = w.getBlockAt(x, y, z);
        if (wet(b) || b.getType() == Material.POWDER_SNOW) return null;
        double t = top(b);
        if (t >= 0.999) return null;                             // 꽉 찬 블록 · 울타리
        if (t <= 0) {
            Block under = b.getRelative(BlockFace.DOWN);
            boolean surface = under.isLiquid() || under.getType() == Material.BUBBLE_COLUMN || under.getType() == Material.POWDER_SNOW;
            double ut = top(under);
            if (!surface && (ut < 0.999 || ut > 1.001)) return null;
        }
        return free(w, x + 0.5, y + t, z + 0.5) ? new Node(x, y, z, y + t) : null;
    }

    /** y 에서 up 칸 위 ~ down 칸 아래까지 처음 나오는 자리 */
    private static Node nodeNear(World w, int x, int y, int z, int up, int down) {
        for (int yy = y + up; yy >= y - down; yy--) {
            Node n = node(w, x, yy, z);
            if (n != null) return n;
        }
        return null;
    }

    /** 지금 위치 아래 depth 안의 자리. 몸이 걸친 옆 칸도 봄 */
    private static Node nodeUnder(World w, Vector at, double depth) {
        Node best = null;
        double near = Double.MAX_VALUE;
        int bx = at.getBlockX(), bz = at.getBlockZ(), by = (int) Math.floor(at.getY() + 1.1);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                double ox = Math.abs(bx + dx + 0.5 - at.getX()), oz = Math.abs(bz + dz + 0.5 - at.getZ());
                if (ox > 0.85 || oz > 0.85) continue;
                for (int y = by; y >= at.getY() - depth - 1; y--) {
                    Node n = node(w, bx + dx, y, bz + dz);
                    if (n == null || n.h > at.getY() + MIN_CLIMB || n.h < at.getY() - depth) continue;
                    double d = ox * ox + oz * oz + Math.abs(n.h - at.getY()) * 0.5;
                    if (d < near) {
                        near = d;
                        best = n;
                    }
                    break;
                }
            }
        }
        return best;
    }

    private static long key(int x, int y, int z) {
        return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | (y & 0xFFFL);
    }

    private static final class Step {
        final Node n;
        Step from;
        double g;
        boolean done;

        Step(Node n) {
            this.n = n;
        }
    }

    private record Open(Step s, double f) {}

    private static double guess(Node a, Node b) {
        int dx = Math.abs(a.x - b.x), dz = Math.abs(a.z - b.z);
        return (Math.max(dx, dz) + (Math.sqrt(2) - 1) * Math.min(dx, dz)) * 1.001;      // 8방향 거리, 살짝 크게 = 똑같은 길을 여러 번 안 봄
    }

    /** from → goal 로 지날 자리 (from 포함 X). 못 가면 null, 이미 거기면 빈 목록 */
    private static List<Node> findPath(World w, Node from, Node goal, double climb) {
        List<Node> out = new ArrayList<>();
        if (from.sameCell(goal)) {
            out.add(goal);
            return out;
        }
        Map<Long, Node> cells = new HashMap<>();                 // 이번 길찾기 동안 본 칸 (null = 못 섬)
        Map<Long, Step> steps = new HashMap<>();
        PriorityQueue<Open> open = new PriorityQueue<>((a, b) -> Double.compare(a.f, b.f));
        Step first = new Step(from);
        steps.put(key(from.x, from.y, from.z), first);
        open.add(new Open(first, guess(from, goal)));
        int drop = (int) Math.ceil(MAX_DROP.d()), rises = (int) Math.ceil(climb), seen = 0;
        while (!open.isEmpty() && seen < MAX_NODES.i()) {
            Step s = open.poll().s;
            if (s.done) continue;
            s.done = true;
            seen++;
            if (s.n.sameCell(goal)) {
                for (Step k = s; k.from != null; k = k.from) out.addFirst(k.n);
                return out;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    for (int y = s.n.y + rises; y >= s.n.y - drop; y--) {
                        int x = s.n.x + dx, z = s.n.z + dz;
                        long k = key(x, y, z);
                        Node n = cells.get(k);
                        if (n == null && !cells.containsKey(k)) cells.put(k, n = node(w, x, y, z));
                        if (n == null) continue;
                        double rise = n.h - s.n.h;
                        if (rise > climb) continue;
                        if (rise < -MAX_DROP.d()) break;
                        if (!canStep(w, s.n, n, dx, dz)) continue;
                        Step to = steps.computeIfAbsent(k, q -> new Step(cells.get(q)));
                        double g = s.g + Math.sqrt(dx * dx + dz * dz) + Math.abs(rise) * 0.4;
                        if (!to.done && (to.from == null && to != first || g < to.g)) {
                            to.from = s;
                            to.g = g;
                            open.add(new Open(to, g + guess(n, goal)));
                        }
                        if (rise <= 0.01) break;                 // 그 아래는 이 바닥에 막힘
                    }
                }
            }
        }
        return null;
    }

    /** 그 자리에서 low → high 로 몸이 곧게 오르내릴 수 있는지 */
    private static boolean shaft(World w, double x, double low, double high, double z) {
        for (double y = high; y > low + 0.01; y -= 1) if (!free(w, x, y, z)) return false;
        return true;
    }

    /** 이웃 칸으로 넘어갈 때 막히지 않는지 : 높은 쪽 높이로 몸이 지나가는지, 대각선은 양옆도 */
    private static boolean canStep(World w, Node a, Node b, int dx, int dz) {
        double h = Math.max(a.h, b.h);
        double ax = a.x + 0.5, az = a.z + 0.5;
        if (b.h > a.h && !shaft(w, ax, a.h, h, az)) return false;
        if (a.h > b.h && !shaft(w, ax + dx, b.h, h, az + dz)) return false;
        if (!free(w, ax + dx * 0.5, h, az + dz * 0.5)) return false;
        return dx == 0 || dz == 0 || free(w, ax + dx, h, az) && free(w, ax, h, az + dz);
    }

    // =========================================================================
    // 액션바 · 정리
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player p, AbilityManager m) {
        State st = state(p);
        double max = energyMax(p);
        if (!p.isDead() && st.energy < max) st.energy = Math.min(max, st.energy + ENERGY_REGEN.d() / 10);      // 0.1초마다
        if (System.currentTimeMillis() - st.used < UI_MS.i()) m.showActionBar(p);
    }

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        Swarm s = swarms.get(p.getUniqueId());
        State st = state(p);
        if (st.warp > 0) return Component.text("순간이동까지 " + Cool.format(st.warp / 20.0) + "s", NamedTextColor.AQUA);
        if (System.currentTimeMillis() - st.used >= UI_MS.i()) return null;       // 10초 동안 안 누르면 숨김
        Component line = Component.text("에너지 " + (int) Math.floor(st.energy + 1e-6) + "/" + (int) energyMax(p),
                st.energy + 1e-6 >= needleCost(p, st) ? NamedTextColor.AQUA : NamedTextColor.GRAY);
        Component bar = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        if (!m.isReady(p, Cool.AC)) line = line.append(bar).append(Component.text("순간이동 " + Cool.format(m.get(p, Cool.AC)) + "s", NamedTextColor.GRAY));
        if (s != null) {
            if (has(p, POLLEN)) line = line.append(bar).append(Component.text("꽃가루 " + Cool.format(s.pollen), NamedTextColor.YELLOW));
            line = line.append(bar).append(Component.text("곤충 체력 " + (int) Math.ceil(s.body.getHealth()) + "/" + (int) Math.ceil(bodyMax(s)), NamedTextColor.WHITE));
            return line.append(bar).append(Component.text("꽃 " + s.flowers.size() + "/" + MAX_FLOWERS.i(), NamedTextColor.WHITE))
                    .append(bar).append(Component.text("앉기 + Q : 회수", NamedTextColor.GRAY));
        }
        if (m.isReady(p, Cool.AB)) return line;
        return line.append(bar).append(Component.text("곤충 " + Cool.format(m.get(p, Cool.AB)) + "s", NamedTextColor.GRAY));
    }

    @Override
    public boolean inUse(Player p) {
        return swarms.containsKey(p.getUniqueId());
    }

    @Override
    public void clear(UUID uuid) {
        Swarm s = swarms.remove(uuid);
        if (s != null) vanish(s, false);
        dropNeedles(uuid);
        stopGlow(uuid);
        if (states.remove(uuid) instanceof State st) endWorker(uuid, st);
        quitWith.remove(uuid);
        recalledAt.remove(uuid);
        invClick.remove(uuid);
    }

    private void stopGlow(UUID uuid) {
        State st = states.get(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (st == null) return;
        if (p != null) for (Entity e : st.glow.keySet()) ClientGlow.hide(p, e);
        st.glow.clear();
    }

    /** 나가면 사라짐 → 들어올 때 쿨타임. 에너지는 그대로 남음 */
    @Override
    public void onQuit(UUID uuid) {
        Swarm s = swarms.remove(uuid);
        if (s != null) {
            quitWith.put(uuid, lostCooldown(s, QUIT_COOLDOWN.d()));
            vanish(s, true);
        }
        dropNeedles(uuid);
        stopGlow(uuid);
        if (states.get(uuid) instanceof State st) {
            cancelWarp(st);
            endWorker(uuid, st);
        }
        recalledAt.remove(uuid);
        invClick.remove(uuid);
    }

    @Override
    public void onRejoin(Player p, long offlineMs) {
        if (!owns(p)) return;
        Double cooldown = quitWith.remove(p.getUniqueId());
        if (cooldown != null) plugin.getAbilityManager().setCooldown(p, Cool.AB, cooldown);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        recall(event.getEntity());
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Swarm s : swarms.values()) vanish(s, false);
        swarms.clear();
        dropNeedles(null);
    }
}
