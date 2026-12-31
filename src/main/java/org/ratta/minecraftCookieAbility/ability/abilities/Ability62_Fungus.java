package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.DamageLook;
import org.ratta.minecraftCookieAbility.ability.HealBan;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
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
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.HotbarStash;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.HotbarWheel;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 62번 - 균류
 *
 * 렌즈   [유틸: 앉기 + F]  토큰 2개 (1개당 30초, 렌즈 중에는 충전 X), 20초 지속
 *   - 누른 순간 손에 든 무기 공격력·마법(날카로움·발화·밀치기)을 저장, 렌즈 중에는 아이템 줍기 불가
 *   - 핫바가 거리 버튼으로 바뀜 : 3 / 5 / 10 / 15 / 20 / 25 / 30 / 35 / 40m (처음 3m)
 *   - 머리 1m 위에서, 바라보는 방향으로 수평 N m 떨어진 발 높이 지점을 향해 대각선으로 레이 → 처음 닿는 면에 2 × 3m 네모 (나에게만, 어두움)
 *     바닥·천장 = 앞뒤 2m × 좌우 3m, 벽 = 위아래 2m × 좌우 3m
 *   - 좌클릭 : 네모가 밝아지고 1초 뒤 면에서 3m 높이까지 이펙트 + 무기 피해. 공격 간격 = 공격속도 50% 느려진 평타 1번 시간
 *   - 0.3초 안에 좌클릭 두 번 : 네모가 면을 따라(벽·천장도) 초당 3m 로 1초 전진 후 멈추고 그 자리에서 공격.
 *     그 뒤 내가 움직이거나 화면을 돌리면 다시 슬롯 거리 기준으로
 *   - 우클릭 (공격 중 제외) : 네모 위치로 순간이동. 처음 순간이동부터 10초 동안 1번 + 마법 30당 1번 더 가능 (렌즈가 켜져 있을 때만),
 *     10초가 끝나면 순간이동 쿨타임 20초 (cool_ac)
 *
 * 가상 벽   [무기 + 우클릭 + F]  (렌즈 중에는 X)
 *   - 설치 모드 (나에게만 보이는 미리보기, 바닥에만) : 우클릭·휠 앞 = 멀리, 앉기·휠 뒤 = 가까이, 좌클릭 = 설치, F = 취소
 *   - 아주 연한 보라색, 두께 0.5 · 높이 6 · 좌우 16m, 14초. 충돌 없음, 지나가는 엔티티 (나 제외) 구속 III 2초
 *   - 벽이 있는 동안 벽에서 8m 안의 모든 엔티티 발광 (나 제외, 계속 갱신)
 *   - 렌즈 레이는 가상 벽에 막힘 (벽 면에 네모). 가상 벽에서 6m 안 블록 (벽 바닥보다 아래 제외) 은 렌즈 레이를 막지 않음
 *   - 쿨타임 25초 (cool_ab)
 *
 * 애드온 6개 (2027-01-01, 사용자) : ADD_ONS
 */
public class Ability62_Fungus implements Ability, Listener {

    // ===== 수치 설정 : 렌즈 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MAX_TOKENS = Patch.ofInt(62, "sit F lens", "max_tokens", 2, "MAX_TOKENS");
    private static final Patch.Val TOKEN_MS = Patch.ofInt(62, "sit F lens", "token_ms", 30_000, "TOKEN_MS");
    private static final Patch.Val LENS_MS = Patch.ofInt(62, "sit F lens", "lens_ms", 20_000, "10초 × 2");
    private static final Patch.Val DISTANCES = Patch.ofIntList(62, "sit F lens", "distances", new int[]{3, 5, 10, 15, 20, 25, 30, 35, 40}, "DISTANCES");
    private static final Patch.Val HALF_W = Patch.of(62, "sit F lens", "half_w", 1.5, "좌우 반폭 (3m)");
    private static final Patch.Val HALF_H = Patch.of(62, "sit F lens", "half_h", 1.0, "앞뒤(위아래) 반폭 (2m)");
    private static final Patch.Val ATTACK_HEIGHT = Patch.of(62, "sit F lens", "attack_height", 3.0, "면에서 3m 까지 피해");
    private static final Patch.Val ATTACK_DELAY_TICKS = Patch.ofInt(62, "sit F lens", "attack_delay_ticks", 20, "밝아진 뒤 1초");
    private static final Patch.Val ATTACK_SPEED_MULT = Patch.of(62, "sit F lens", "attack_speed_mult", 0.5, "ATTACK_SPEED_MULT");
    private static final Patch.Val DOUBLE_CLICK_MS = Patch.ofInt(62, "sit F lens", "double_click_ms", 300, "DOUBLE_CLICK_MS");
    private static final Patch.Val CRAWL_PER_TICK = Patch.of(62, "sit F lens", "crawl_per_tick", 12.0 / 20.0, "초당 12m (처음 3m 의 4배)");
    private static final Patch.Val CRAWL_TICKS = Patch.ofInt(62, "sit F lens", "crawl_ticks", 20, "CRAWL_TICKS");
    private static final Patch.Val TP_COOLDOWN = Patch.of(62, "lens right teleport", "tp_cooldown", 20.0, "TP_COOLDOWN");
    private static final Patch.Val TP_WINDOW_MS = Patch.ofInt(62, "lens right teleport", "tp_window_ms", 10_000, "TP_WINDOW_MS");
    private static final Patch.Val TP_EXTRA_PER_AP = Patch.of(62, "lens right teleport", "tp_extra_per_ap", 1.0 / 30.0, "TP_EXTRA_PER_AP");
    private static final Patch.Val WALL_COOLDOWN = Patch.of(62, "right F wall", "wall_cooldown", 25.0, "WALL_COOLDOWN");
    private static final Patch.Val WALL_MS = Patch.ofInt(62, "right F wall", "wall_ms", 14_000, "6초 + 8초");
    private static final Patch.Val WALL_HALF_LEN = Patch.of(62, "right F wall", "wall_half_len", 8.0, "WALL_HALF_LEN");
    private static final Patch.Val WALL_HEIGHT = Patch.of(62, "right F wall", "wall_height", 6.0, "WALL_HEIGHT");
    private static final Patch.Val WALL_MIN = Patch.of(62, "right F wall", "wall_min", 3, "임의로 정한 값");
    private static final Patch.Val WALL_MAX = Patch.of(62, "right F wall", "wall_max", 20, "임의로 정한 값");
    private static final Patch.Val WALL_START = Patch.of(62, "right F wall", "wall_start", 8, "임의로 정한 값");
    private static final Patch.Val WALL_SLOW_TICKS = Patch.ofInt(62, "right F wall", "wall_slow_ticks", 40, "WALL_SLOW_TICKS");
    private static final Patch.Val WALL_GLOW_RADIUS = Patch.of(62, "right F wall", "wall_glow_radius", 8.0, "벽에서 8m 안 발광");
    private static final Patch.Val WALL_LENS_PASS_DIST = Patch.of(62, "right F wall", "wall_lens_pass_dist", 6.0, "가상 벽에서 이 거리 안 블록은 렌즈 레이 통과 (아래 제외)");
    // 애드온
    private static final Patch.Val WINDOW_MS = Patch.ofInt(62, "addon", "window_ms", 4000, "미궁창 조정 : 순간이동마다 렌즈 연장");
    private static final Patch.Val LAMP_DAMAGE = Patch.of(62, "addon", "lamp_damage", 1.25, "무영등 : 내 가상 벽이 있는 동안 피해 배율");
    private static final Patch.Val SHADOW_MS = Patch.ofInt(62, "addon", "shadow_ms", 500, "그림자 상쇄 원리 : 이 안에 다시 누르면 횟수 X");
    private static final Patch.Val REPORT_MS = Patch.ofInt(62, "addon", "report_ms", 5000, "치료 보고서 : 치유 막기");
    private static final Patch.Val INSURANCE = Patch.of(62, "addon", "insurance", 0.5, "의료 보험 : 못 맞히면 돌려받는 토큰 충전 비율");
    private static final Patch.Val SCALING_SPEED = Patch.of(62, "addon", "scaling_speed", 1.4, "스케일링 : 이동 속도 배율");
    private static final Patch.Val SCALING_MS = Patch.ofInt(62, "addon", "scaling_ms", 3000, "스케일링 : 지속");
    // ===== 여기까지 =====

    private static final int A_WINDOW = 0, A_LAMP = 1, A_SHADOW = 2, A_REPORT = 3, A_INSURANCE = 4, A_SCALING = 5;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("미궁창 조정", Material.PURPLE_STAINED_GLASS_PANE, "순간이동을 하면", "렌즈의 지속시간이 4초 연장된다."),
            AddOn.of("무영등", Material.SEA_LANTERN, "가상 벽이 세워진 동안", "균류로 가하는 피해가 25% 증가한다."),
            AddOn.of("그림자 상쇄 원리", Material.ENDER_PEARL, "순간이동 뒤 0.5초 안에 한 번 더 하면", "횟수를 쓰지 않는다.", "순간이동 한 번당 한 번만 된다."),
            AddOn.of("치료 보고서", Material.PAPER, "맞은 대상은 5초 동안", "체력을 회복할 수 없다."),
            AddOn.of("의료 보험", Material.EMERALD, "렌즈가 끝날 때까지", "한 번도 공격을 맞히지 못했다면", "쿨타임의 50%를 돌려받는다."),
            AddOn.of("스케일링", Material.SUGAR, "렌즈가 끝나면", "3초 동안 이동 속도가 40% 증가한다."));
    private static final double CRAWL_SUBSTEP = 0.15;
    private static final Particle.DustOptions AIM_DUST = new Particle.DustOptions(Color.fromRGB(0x8A3CD8), 0.8f);
    private static final Particle.DustOptions LIT_DUST = new Particle.DustOptions(Color.fromRGB(0xD9A6FF), 1.1f);

    // ===== 수치 설정 : 가상 벽 =====
    private static final double WALL_HALF_THICK = 0.25;
    private static final int WALL_GLOW_REFRESH = 15;           // 벽 근처 발광 갱신 길이 (틱)

    private enum Attack { NONE, PENDING, CRAWL }

    /** 렌즈 네모 : 가운데 c, 면 방향 n, 좌우 u (3m), 앞뒤/위아래 v (2m) */
    private record Area(Vector c, Vector n, Vector u, Vector v) {}

    private static final class State {
        int tokens = MAX_TOKENS.i();
        long chargeMs;
        // 렌즈
        boolean lens;
        long lensUntil;
        double dmg;
        int fire, knock;
        int intervalTicks;
        Area area;
        Attack attack = Attack.NONE;
        int attackTick;
        Area attackArea;
        float lockYaw, lockPitch;   // 공격 딜레이 동안 화면 고정
        Vector crawlDir;
        Vector crawlHeading;        // 더블클릭 순간 내 수평 방향 (바닥·천장 위에서는 항상 이쪽으로)
        long lastClick;
        long lastAttackAt;
        boolean pinned;
        Location pinLoc;
        BukkitRunnable task;
        // 핫바
        ItemStack[] saved;
        int savedHeld;
        boolean buttonsOn;
        boolean restoreOnRespawn;
        // 순간이동
        long tpUntil;
        int tpLeft;
        // 애드온
        long shadowUntil;           // 그림자 상쇄 원리 : 이때까지 순간이동 1번은 횟수 X
        int rightTick, shadowTick;  // 마지막 우클릭 신호 · 꾹 누르기인지 기다리는 신호 (틱)
        boolean landed;             // 이번 렌즈로 한 번이라도 맞힘 (의료 보험)
        long fastUntil;             // 스케일링
        // 벽 설치
        boolean placing;
        double wallDist = WALL_START.d();
        BlockDisplay preview;
        BukkitRunnable placeTask;
    }

    private static final class Wall {
        UUID owner;
        World world;
        Vector center;       // 바닥 가운데
        Vector along;        // 좌우 (단위)
        Vector across;       // 두께 방향 (단위)
        long until;
        BlockDisplay display;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey buttonKey;
    private HotbarStash hotbar;                             // 핫바 보관 (공용)
    private final Map<UUID, State> states = new HashMap<>();
    private final List<Wall> walls = new ArrayList<>();
    private LivingEntity landedOn;                         // 방금 렌즈 피해가 실제로 들어간 대상

    public Ability62_Fungus(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.buttonKey = new NamespacedKey(plugin, "fungus_button");
        this.hotbar = new HotbarStash(plugin, "fungus_saved_", "fungus_saved_held", this::isButton);
        HealBan.init(plugin);
        PlayerSpeed.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickWalls();
            }
        }.runTaskTimer(plugin, 2L, 2L);
    }

    @Override
    public int id() {
        return 62;
    }

    @Override
    public String name() {
        return "균류";
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private static boolean on(Player p, int addOn) {
        return AddOns.on(p, 62, addOn);
    }

    @Override
    public boolean inUse(Player player) {
        State s = states.get(player.getUniqueId());
        return s != null && (s.lens || s.placing || s.tpUntil > 0 || s.fastUntil > 0);
    }

    /** 의료 보험 : 이번 렌즈로 한 번도 못 맞혔으면 토큰 충전을 절반 채운 채로 시작 */
    private static void refund(Player p, State s) {
        if (!s.landed && on(p, A_INSURANCE)) s.chargeMs = Math.max(s.chargeMs, (long) (tokenMs(p) * INSURANCE.d()));
    }

    private static void stopFast(Player p, State s) {
        if (s.fastUntil == 0) return;
        s.fastUntil = 0;
        if (p != null) PlayerSpeed.clear(p, "fungus_scaling");
    }

    /** 렌즈 피해가 막히거나 취소되지 않고 들어간 것 확인 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLanded(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof LivingEntity le) landedOn = le;
    }

    /** 렌즈 토큰 1개 충전 시간 (기술가속 적용, 최대 90%) */
    private static long tokenMs(Player p) {
        double haste = Math.max(0, Math.min(90, StatBridge.getSkillHaste(p)));
        return (long) (TOKEN_MS.l() * (1 - haste / 100.0));
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private AbilityManager manager() {
        return plugin.getAbilityManager();
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.placing) {                       // 설치 모드 F = 취소
            stopPlacing(player, s);
            return true;
        }
        if (s.lens) return true;               // 렌즈 중 F 는 막기만 (버튼을 왼손으로 못 옮기게)
        if (AbilityUtil.isUtilCombo(player)) {
            if (s.tokens <= 0) {
                manager.flashError(player, "렌즈 토큰이 없습니다");
                return true;
            }
            startLens(player, s);
            return true;
        }
        if (AbilityUtil.isAttackCombo(manager, player) && AbilityUtil.isMeleeWeapon(AbilityUtil.mainHand(player))) {
            if (!manager.isReady(player, Cool.AB)) {
                manager.coolSound(player);      // 쿨타임 = 소리만 (규칙 14)
                return true;
            }
            startPlacing(player, s);
            return true;
        }
        return false;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return false;
        if (s.placing) {
            placeWall(player, s);
            return true;
        }
        if (!s.lens) return false;
        long now = System.currentTimeMillis();
        if (s.attack == Attack.PENDING && now - s.lastClick <= DOUBLE_CLICK_MS.l() && s.attackTick < ATTACK_DELAY_TICKS.i()) {
            // 두 번째 클릭 → 면을 따라 "앞으로" 전진 (바닥·천장 = 내가 보는 수평 방향, 벽 = 위로)
            s.attack = Attack.CRAWL;
            s.attackTick = 0;
            Vector n = s.attackArea.n();
            s.crawlHeading = AbilityUtil.horizontalForward(player);   // 대각선이어도 그대로 (바닥·천장에서는 항상 이 방향)
            s.crawlDir = Math.abs(n.getY()) > 0.5 ? s.crawlHeading.clone() : new Vector(0, 1, 0);
            s.lastClick = 0;
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1.8f);
            return true;
        }
        if (s.attack != Attack.NONE || s.area == null) return true;
        if (now - s.lastAttackAt < s.intervalTicks * 50L) return true;
        s.lastClick = now;
        s.lastAttackAt = now;
        s.attack = Attack.PENDING;
        s.attackTick = 0;
        s.attackArea = s.area;
        s.lockYaw = player.getLocation().getYaw();
        s.lockPitch = player.getLocation().getPitch();
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.6f);
        return true;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return false;
        if (s.placing) {
            if (manager.isFreshRightClick(player)) changeWallDist(player, s, HotbarWheel.METERS_PER_STEP);
            return true;
        }
        if (!s.lens) return false;
        int tick = Bukkit.getCurrentTick(), gap = tick - s.rightTick;
        s.rightTick = tick;
        if (!manager.isFreshRightClick(player)) {
            shadowClick(player, s, manager, tick, gap);
            return true;
        }
        if (s.attack != Attack.NONE || s.area == null) return true;
        teleport(player, s, manager);
        return true;
    }

    /**
     * 그림자 상쇄 원리 : 0.3초 안의 두 번째 우클릭. 꾹 누르고 있으면 4틱마다 같은 신호가 와서,
     * 그쯤 온 신호는 5틱 기다려 보고 더 안 오면 (꾹 누른 게 아니면) 이동
     */
    private void shadowClick(Player p, State s, AbilityManager manager, int tick, int gap) {
        if (gap < 2 || s.shadowTick != 0 || System.currentTimeMillis() >= s.shadowUntil) return;
        if (gap == 2) {
            if (s.attack == Attack.NONE && s.area != null) teleport(p, s, manager);
            return;
        }
        s.shadowTick = tick;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || p.isDead() || states.get(p.getUniqueId()) != s || !s.lens || s.shadowUntil == 0
                    || s.shadowTick != tick || s.rightTick != tick || s.attack != Attack.NONE || s.area == null) return;
            s.shadowUntil = System.currentTimeMillis() + 50;
            teleport(p, s, manager);
        }, 5L);
    }

    // =========================================================================
    // 패시브 : 토큰 충전 · 순간이동 창
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return;
        long now = System.currentTimeMillis();
        if (!s.lens && s.tokens < MAX_TOKENS.i()) {
            s.chargeMs += 100;
            if (s.chargeMs >= tokenMs(player)) {
                s.chargeMs = 0;
                s.tokens++;
                player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.3f);
            }
        }
        if (s.fastUntil > 0 && now >= s.fastUntil) stopFast(player, s);
        if (s.tpUntil > 0 && now >= s.tpUntil) {
            s.tpUntil = 0;
            s.tpLeft = 0;
            manager.setCooldown(player, Cool.AC, TP_COOLDOWN.d());
        }
        if (s.lens || s.tokens < MAX_TOKENS.i() || s.tpUntil > 0 || s.placing) manager.showActionBar(player);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return null;
        if (s.placing) return placeBar();
        long now = System.currentTimeMillis();
        List<Component> parts = new ArrayList<>();
        if (s.lens) {
            parts.add(Component.text("렌즈 지속시간 : " + Cool.format(Math.max(0, (s.lensUntil - now) / 1000.0)) + "s", NamedTextColor.LIGHT_PURPLE));
        } else if (s.tokens < MAX_TOKENS.i()) {
            parts.add(Component.text("렌즈 : " + s.tokens + "/" + MAX_TOKENS.i() + " (" + Cool.format(Math.max(0, tokenMs(player) - s.chargeMs) / 1000.0) + "s)",
                    s.tokens > 0 ? NamedTextColor.WHITE : NamedTextColor.GRAY));
        }
        if (s.tpUntil > now) {
            parts.add(Component.text("순간이동 " + s.tpLeft + "회 (" + Cool.format((s.tpUntil - now) / 1000.0) + "s)", NamedTextColor.AQUA));
        } else if (manager.get(player, Cool.AC) > 0) {
            parts.add(Component.text("순간이동 " + Cool.format(manager.get(player, Cool.AC)) + "s", NamedTextColor.GRAY));
        }
        if (manager.get(player, Cool.AB) > 0) {
            parts.add(Component.text("벽 " + Cool.format(manager.get(player, Cool.AB)) + "s", NamedTextColor.GRAY));
        }
        if (parts.isEmpty()) return null;
        Component bar = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) bar = bar.append(Component.text("  |  ", NamedTextColor.DARK_GRAY));
            bar = bar.append(parts.get(i));
        }
        return bar;
    }

    private static Component placeBar() {
        return Component.text("우클릭 - 거리증가", NamedTextColor.WHITE)
                .append(Component.text(" | ", NamedTextColor.DARK_GRAY))
                .append(Component.text("좌클릭 - 설치", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text(" | ", NamedTextColor.DARK_GRAY))
                .append(Component.text("F - 취소", NamedTextColor.GRAY))
                .append(Component.text(" | ", NamedTextColor.DARK_GRAY))
                .append(Component.text("앉기 - 줄이기", NamedTextColor.WHITE));
    }

    // =========================================================================
    // 렌즈 시작 · 끝
    // =========================================================================

    private void startLens(Player p, State s) {
        // 무기 저장
        ItemStack weapon = AbilityUtil.mainHand(p);
        s.dmg = StatBridge.getAttackDamage(p);              // 날카로움 = 공통 규칙 (AbilityUtil.enchantMult, 2026-12-19)
        s.fire = weapon == null ? 0 : weapon.getEnchantmentLevel(Enchantment.FIRE_ASPECT);
        s.knock = weapon == null ? 0 : weapon.getEnchantmentLevel(Enchantment.KNOCKBACK);
        double atkSpeed = AbilityUtil.weaponAttackSpeed(p) * ATTACK_SPEED_MULT.d();   // 공통 기준 (2026-12-01)
        s.intervalTicks = (int) Math.ceil(20.0 / atkSpeed);

        s.tokens--;
        s.lens = true;
        s.lensUntil = System.currentTimeMillis() + LENS_MS.l();
        s.attack = Attack.NONE;
        s.landed = false;
        s.shadowUntil = 0;
        s.pinned = false;
        s.lastAttackAt = 0;
        saveHotbar(p, s);
        setButtons(p, s);
        p.getInventory().setHeldItemSlot(0);

        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1.0f, 1.4f);
        p.getWorld().spawnParticle(Particle.SPORE_BLOSSOM_AIR, p.getLocation().add(0, 1, 0), 30, 0.5, 0.8, 0.5, 0);
        manager().showActionBar(p);

        UUID uuid = p.getUniqueId();
        s.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = Bukkit.getPlayer(uuid);
                if (q == null || q.isDead() || states.get(uuid) != s || !s.lens) {
                    cancel();
                    return;
                }
                if (System.currentTimeMillis() >= s.lensUntil && s.attack == Attack.NONE) {
                    endLens(q, s);
                    return;
                }
                tickLens(q, s);
            }
        };
        s.task.runTaskTimer(plugin, 1L, 1L);
    }

    private void endLens(Player p, State s) {
        if (!s.lens) return;
        s.lens = false;
        if (s.task != null) s.task.cancel();
        s.attack = Attack.NONE;
        s.area = null;
        s.chargeMs = 0;
        if (p != null) {
            restoreHotbar(p, s);
            refund(p, s);
            if (on(p, A_SCALING)) {
                s.fastUntil = System.currentTimeMillis() + SCALING_MS.l();
                PlayerSpeed.set(p, "fungus_scaling", SCALING_SPEED.d(), 1, false);
            }
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 0.9f);
            manager().showActionBar(p);
        }
    }

    private static void removeDisplay(Display d) {
        if (d != null) d.remove();
    }

    // =========================================================================
    // 렌즈 매 틱
    // =========================================================================

    private void tickLens(Player p, State s) {
        // 고정 상태 : 움직이거나 화면을 돌리면 풀림
        if (s.pinned && s.pinLoc != null) {
            Location now = p.getLocation();
            if (now.toVector().distanceSquared(s.pinLoc.toVector()) > 1e-4
                    || Math.abs(now.getYaw() - s.pinLoc.getYaw()) > 0.05 || Math.abs(now.getPitch() - s.pinLoc.getPitch()) > 0.05) {
                s.pinned = false;
            }
        }

        if (s.attack != Attack.NONE) {
            // 공격 딜레이 동안 화면 고정
            Location now = p.getLocation();
            if (Math.abs(now.getYaw() - s.lockYaw) > 0.01 || Math.abs(now.getPitch() - s.lockPitch) > 0.01) {
                p.setRotation(s.lockYaw, s.lockPitch);
            }
        }

        // 조준 구역 갱신 (공격 중에도 슬롯·이동에 따라 바뀜)
        if (!s.pinned && s.attack != Attack.CRAWL) {
            int slot = p.getInventory().getHeldItemSlot();
            s.area = aim(p, DISTANCES.i(Math.max(0, Math.min(8, slot))));
        }

        if (s.attack == Attack.PENDING) {
            // 딜레이 1초 동안은 화면은 고정이지만 이동은 가능 → 공격 범위도 내 위치를 따라감
            if (s.area != null) s.attackArea = s.area;
            drawArea(p.getWorld(), s.attackArea, LIT_DUST, null, 3);
            if (++s.attackTick >= ATTACK_DELAY_TICKS.i()) fireAttack(p, s, s.attackArea);
        } else if (s.attack == Attack.CRAWL) {
            for (double moved = 0; moved < CRAWL_PER_TICK.d() - 1e-6; moved += CRAWL_SUBSTEP) {
                s.attackArea = crawl(p.getWorld(), s.attackArea, s);
            }
            drawArea(p.getWorld(), s.attackArea, LIT_DUST, null, 3);
            p.getWorld().spawnParticle(Particle.END_ROD, s.attackArea.c().toLocation(p.getWorld()), 2, 0.4, 0.05, 0.4, 0);
            if (++s.attackTick >= CRAWL_TICKS.i()) {
                s.area = s.attackArea;
                s.pinned = true;
                s.pinLoc = p.getLocation();
                fireAttack(p, s, s.attackArea);
            }
        }

        if (s.area != null && s.attack != Attack.PENDING && p.getTicksLived() % 2 == 0) drawArea(p.getWorld(), s.area, AIM_DUST, p, 0);
    }

    /**
     * 네모 테두리 파티클. viewer 가 있으면 그 사람에게만, 없으면 모두에게.
     * fill > 0 이면 안쪽도 fill 줄 만큼 채움
     */
    private static void drawArea(World w, Area a, Particle.DustOptions dust, Player viewer, int fill) {
        if (a == null) return;
        Vector c = a.c().clone().add(a.n().clone().multiply(0.05));
        double gap = 0.25;
        for (double x = -HALF_W.d(); x <= HALF_W.d() + 1e-6; x += gap) {
            dot(w, viewer, c, a, x, -HALF_H.d(), dust);
            dot(w, viewer, c, a, x, HALF_H.d(), dust);
        }
        for (double y = -HALF_H.d() + gap; y <= HALF_H.d() - gap + 1e-6; y += gap) {
            dot(w, viewer, c, a, -HALF_W.d(), y, dust);
            dot(w, viewer, c, a, HALF_W.d(), y, dust);
        }
        for (int i = 0; i < fill * 4; i++) {
            dot(w, viewer, c, a, (Math.random() * 2 - 1) * HALF_W.d(), (Math.random() * 2 - 1) * HALF_H.d(), dust);
        }
    }

    private static void dot(World w, Player viewer, Vector c, Area a, double x, double y, Particle.DustOptions dust) {
        Vector p = c.clone().add(a.u().clone().multiply(x)).add(a.v().clone().multiply(y));
        if (viewer != null) viewer.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0, dust);
        else w.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0, dust);
    }

    /** 숨길 때는 아주 멀리가 아니라 크기 0 으로 */
    private static void hideFar(BlockDisplay d) {
        Transformation t = d.getTransformation();
        d.setTransformation(new Transformation(t.getTranslation(), t.getLeftRotation(), new Vector3f(0, 0, 0), t.getRightRotation()));
    }

    // =========================================================================
    // 조준 : 머리 1m 위 → 수평 N m 떨어진 발 높이 지점을 향해
    // =========================================================================

    private Area aim(Player p, double dist) {
        World w = p.getWorld();
        Location feet = p.getLocation();
        Vector start = p.getEyeLocation().toVector().add(new Vector(0, 1, 0));
        Vector fwd = feet.getDirection().setY(0);
        if (fwd.lengthSquared() < 1e-6) fwd = new Vector(0, 0, 1);
        fwd.normalize();
        Vector target = feet.toVector().add(fwd.clone().multiply(dist));
        Vector dir = target.clone().subtract(start);
        double len = dir.length();
        dir.normalize();

        LensHit hit = rayLens(w, start, dir, len * 3 + 4);
        if (hit == null) return null;
        Vector n = hit.normal();
        Vector v;
        if (Math.abs(n.getY()) > 0.5) {
            v = fwd.clone();                                // 바닥·천장 : 앞뒤 2m
        } else {
            v = new Vector(0, 1, 0);                        // 벽 (가상 벽 포함) : 위아래 2m
        }
        Vector u = n.clone().crossProduct(v).normalize();
        return new Area(hit.pos(), n, u, v);
    }

    /** 렌즈 레이가 닿은 곳 (normal = 닿은 면 바깥 방향, 가상 벽이면 대각선일 수도 있음) */
    private record LensHit(Vector pos, Vector normal) {}

    /**
     * 렌즈 레이 : 가상 벽에 막힘. 가상 벽에서 6m 안 블록 (벽 바닥보다 아래는 제외) 은 통과.
     * 블록과 가상 벽 중 먼저 닿는 쪽
     */
    private LensHit rayLens(World w, Vector start, Vector dir, double max) {
        // 1) 가상 벽
        double wallT = Double.MAX_VALUE;
        Vector wallN = null;
        for (Wall wall : walls) {
            if (!wall.world.equals(w)) continue;
            double[] r = rayWall(wall, start, dir, max);
            if (r != null && r[0] < wallT) {
                wallT = r[0];
                wallN = new Vector(r[1], r[2], r[3]);
            }
        }
        // 2) 블록 (벽 주변 통과 블록은 건너뜀)
        Vector from = start.clone();
        double travelled = 0;
        double limit = Math.min(max, wallT);
        for (int i = 0; i < 48 && travelled < limit; i++) {
            RayTraceResult r = w.rayTraceBlocks(from.toLocation(w), dir, limit - travelled, FluidCollisionMode.NEVER, true);
            if (r == null || r.getHitBlockFace() == null) break;
            double d = r.getHitPosition().distance(from);
            Block b = r.getHitBlock();
            if (b == null || !inWallPass(b)) {
                return new LensHit(r.getHitPosition(), r.getHitBlockFace().getDirection());
            }
            travelled += d + 0.05;
            from = r.getHitPosition().add(dir.clone().multiply(0.05));
        }
        if (wallN != null) return new LensHit(start.clone().add(dir.clone().multiply(wallT)), wallN);
        return null;
    }

    /** 레이와 가상 벽 상자의 교점 : {거리, 바깥 방향 x, y, z} 또는 null (벽 기준 축 : along · 위 · across) */
    private static double[] rayWall(Wall wall, Vector start, Vector dir, double max) {
        Vector up = new Vector(0, 1, 0);
        Vector[] axes = {wall.along, up, wall.across};
        double[] lo = {-WALL_HALF_LEN.d(), 0, -WALL_HALF_THICK};
        double[] hi = {WALL_HALF_LEN.d(), WALL_HEIGHT.d(), WALL_HALF_THICK};
        Vector rel = start.clone().subtract(wall.center);
        double tMin = 0, tMax = max;
        int hitAxis = -1;
        double hitSign = 0;
        for (int i = 0; i < 3; i++) {
            double o = rel.dot(axes[i]), d = dir.dot(axes[i]);
            if (Math.abs(d) < 1e-9) {
                if (o < lo[i] || o > hi[i]) return null;
                continue;
            }
            double t1 = (lo[i] - o) / d, t2 = (hi[i] - o) / d;
            double sign = -1;                       // t1 = lo 면 (바깥 방향 -축)
            if (t1 > t2) {
                double tmp = t1;
                t1 = t2;
                t2 = tmp;
                sign = 1;
            }
            if (t1 > tMin) {
                tMin = t1;
                hitAxis = i;
                hitSign = sign;
            }
            tMax = Math.min(tMax, t2);
            if (tMin > tMax) return null;
        }
        if (hitAxis < 0) return null;               // 시작점이 벽 안
        Vector n = axes[hitAxis].clone().multiply(hitSign);
        return new double[]{tMin, n.getX(), n.getY(), n.getZ()};
    }

    /** 가상 벽에서 6m 안 블록 (벽 바닥 높이보다 아래는 제외) 은 렌즈 레이를 막지 않음 */
    private boolean inWallPass(Block b) {
        if (walls.isEmpty()) return false;
        Vector bc = new Vector(b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5);
        for (Wall wall : walls) {
            if (!wall.world.equals(b.getWorld())) continue;
            if (b.getY() < Math.floor(wall.center.getY())) continue;     // 아래 (땅속) 는 그대로 막힘
            Vector rel = bc.clone().subtract(wall.center);
            double along = Math.max(0, Math.abs(rel.dot(wall.along)) - WALL_HALF_LEN.d());
            double across = Math.max(0, Math.abs(rel.dot(wall.across)) - WALL_HALF_THICK);
            double above = Math.max(0, bc.getY() - (wall.center.getY() + WALL_HEIGHT.d()));
            if (Math.sqrt(along * along + across * across + above * above) <= WALL_LENS_PASS_DIST.d() + 0.5) return true;
        }
        return false;
    }

    // =========================================================================
    // 면을 따라 전진
    // =========================================================================

    private Area crawl(World w, Area a, State s) {
        Vector c = a.c().clone();
        Vector n = a.n().clone();
        Vector d = s.crawlDir.clone();
        double step = CRAWL_SUBSTEP;

        // 1) 앞이 막혔으면 그 면으로 올라탐 (벽 오르기, 천장으로)
        RayTraceResult ahead = w.rayTraceBlocks(c.clone().add(n.clone().multiply(0.05)).toLocation(w), d, step + 0.05,
                FluidCollisionMode.NEVER, true);
        if (ahead != null && ahead.getHitBlockFace() != null) {
            Vector nn = ahead.getHitBlockFace().getDirection();
            s.crawlDir = nextDir(s, nn, n, n);           // 바닥 → 벽 = 위로, 천장 → 벽 = 아래로, 벽 → 천장 = 내 방향
            return area(ahead.getHitPosition(), nn, s.crawlDir);
        }
        // 2) 그대로 전진, 아래(면 안쪽)에 받침이 있는지
        Vector moved = c.clone().add(d.clone().multiply(step));
        RayTraceResult support = w.rayTraceBlocks(moved.clone().add(n.clone().multiply(0.05)).toLocation(w), n.clone().multiply(-1), 0.3,
                FluidCollisionMode.NEVER, true);
        if (support != null && support.getHitBlockFace() != null) {
            return area(support.getHitPosition(), support.getHitBlockFace().getDirection(), d);
        }
        // 3) 모서리 : 아래로 감아 돎
        RayTraceResult wrap = w.rayTraceBlocks(moved.clone().subtract(n.clone().multiply(0.1)).toLocation(w), d.clone().multiply(-1), 0.4,
                FluidCollisionMode.NEVER, true);
        if (wrap != null && wrap.getHitBlockFace() != null) {
            Vector nn = wrap.getHitBlockFace().getDirection();
            s.crawlDir = nextDir(s, nn, n, n.clone().multiply(-1));   // 바닥 끝 → 벽 = 아래로, 벽 꼭대기 → 바닥 = 내 방향
            return area(wrap.getHitPosition(), nn, s.crawlDir);
        }
        return a;   // 갈 곳이 없으면 멈춤
    }

    /**
     * 새 면에서 나아갈 방향. 바닥·천장이면 항상 더블클릭 때의 내 수평 방향 (대각선 유지),
     * 벽이면 위·아래 (vertical : 이전 면 기준으로 정한 세로 방향)
     */
    private static Vector nextDir(State s, Vector newN, Vector oldN, Vector vertical) {
        if (Math.abs(newN.getY()) > 0.5) return s.crawlHeading.clone();
        if (Math.abs(vertical.getY()) > 0.5) return new Vector(0, Math.signum(vertical.getY()), 0);
        return s.crawlDir.clone();                             // 벽 → 벽 (모서리 돌기) 은 세로 방향 유지
    }

    /** 면 방향 n, 진행 방향 d 로 네모 만들기 (벽이면 위아래가 2m) */
    private static Area area(Vector c, Vector n, Vector d) {
        Vector v;
        if (Math.abs(n.getY()) > 0.5) {
            v = d.clone().setY(0);
            if (v.lengthSquared() < 1e-6) v = new Vector(0, 0, 1);
        } else {
            v = new Vector(0, 1, 0);
        }
        v.normalize();
        Vector u = n.clone().crossProduct(v).normalize();
        return new Area(c, n, u, v);
    }

    // =========================================================================
    // 공격
    // =========================================================================

    private void fireAttack(Player p, State s, Area a) {
        World w = p.getWorld();
        s.attack = Attack.NONE;
        s.attackTick = 0;
        boolean walled = walls.stream().anyMatch(x -> x.owner.equals(p.getUniqueId()));     // 내 가상 벽이 서 있는 동안

        // 이펙트 : 면에서 3m 까지 포자 기둥
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(0xB07CE0), 1.2f);
        for (double h = 0; h <= ATTACK_HEIGHT.d(); h += 0.4) {
            for (int i = 0; i < 6; i++) {
                double x = (Math.random() * 2 - 1) * HALF_W.d(), y = (Math.random() * 2 - 1) * HALF_H.d();
                Vector pt = a.c().clone().add(a.u().clone().multiply(x)).add(a.v().clone().multiply(y)).add(a.n().clone().multiply(h));
                w.spawnParticle(Particle.DUST, pt.toLocation(w), 1, 0, 0, 0, 0, dust);
            }
        }
        Vector top = a.c().clone().add(a.n().clone().multiply(ATTACK_HEIGHT.d()));
        w.spawnParticle(Particle.SPORE_BLOSSOM_AIR, top.toLocation(w), 40, HALF_W.d() * 0.7, 0.2, HALF_W.d() * 0.7, 0);
        w.spawnParticle(Particle.END_ROD, a.c().toLocation(w), 20, 1.0, 0.3, 1.0, 0.02);
        w.playSound(a.c().toLocation(w), Sound.BLOCK_NOTE_BLOCK_BELL, 1.0f, 2.0f);
        w.playSound(a.c().toLocation(w), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.2f);

        Location center = a.c().clone().add(a.n().clone().multiply(ATTACK_HEIGHT.d() / 2)).toLocation(w);
        for (LivingEntity le : w.getNearbyLivingEntities(center, 5)) {
            if (!AbilityUtil.canHit(p, le)) continue;
            if (!inBox(le, a)) continue;
            landedOn = null;
            try (var look = DamageLook.special(p, walled)) {
                AbilityUtil.abilityDamage(le, s.dmg * (walled && on(p, A_LAMP) ? LAMP_DAMAGE.d() : 1), p);
            }
            if (landedOn == le) {
                s.landed = true;
                if (on(p, A_REPORT)) HealBan.block(le, REPORT_MS.l());
            }
            if (s.fire > 0) le.setFireTicks(Math.max(le.getFireTicks(), 80 * s.fire));
            if (s.knock > 0) {
                Vector away = le.getLocation().toVector().subtract(a.c()).setY(0);
                Cc.push(le, Cc.Type.KNOCKBACK, le.getVelocity().add(AbilityUtil.knockback(away, 3.0 * s.knock, 0.3)));
            }
        }
    }

    /** 엔티티 몸통이 네모 × 3m 상자에 걸치는지 */
    private static boolean inBox(LivingEntity le, Area a) {
        BoundingBox box = le.getBoundingBox();
        Vector c = box.getCenter();
        double rx = box.getWidthX() / 2, ry = box.getHeight() / 2;
        Vector rel = c.subtract(a.c());
        double pu = Math.abs(rel.dot(a.u())), pv = Math.abs(rel.dot(a.v())), pn = rel.dot(a.n());
        double extU = rx + Math.abs(a.u().getY()) * ry;
        double extV = rx + Math.abs(a.v().getY()) * ry;
        double extN = rx + Math.abs(a.n().getY()) * ry;
        return pu <= HALF_W.d() + extU && pv <= HALF_H.d() + extV && pn >= -extN && pn <= ATTACK_HEIGHT.d() + extN;
    }

    // =========================================================================
    // 순간이동
    // =========================================================================

    private void teleport(Player p, State s, AbilityManager manager) {
        long now = System.currentTimeMillis();
        boolean free = now < s.shadowUntil;                  // 그림자 상쇄 원리 : 횟수 · 쿨타임을 안 봄
        if (free) {
            // 그대로 이동
        } else if (s.tpUntil > now) {
            if (s.tpLeft <= 0) {
                manager.flashError(p, "순간이동 횟수를 다 썼습니다");
                return;
            }
        } else if (!manager.isReady(p, Cool.AC)) {
            manager.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        Area a = s.area;
        World w = p.getWorld();
        Location dest;
        if (a.n().getY() > 0.5) {
            dest = a.c().toLocation(w);
        } else {
            Vector out = a.c().clone().add(a.n().clone().multiply(0.6));
            Location ground = AbilityUtil.groundBelow(out.toLocation(w), 3);
            dest = ground != null ? ground : out.subtract(new Vector(0, 0.9, 0)).toLocation(w);
        }
        dest.setYaw(p.getLocation().getYaw());
        dest.setPitch(p.getLocation().getPitch());
        Vector off = dest.toVector().subtract(p.getLocation().toVector());
        if (!AbilityUtil.canFit(w, p.getBoundingBox(), off)) {
            boolean ok = false;
            for (double up = 0.25; up <= 1.5; up += 0.25) {
                if (AbilityUtil.canFit(w, p.getBoundingBox(), off.clone().add(new Vector(0, up, 0)))) {
                    dest.add(0, up, 0);
                    ok = true;
                    break;
                }
            }
            if (!ok) {
                manager.flashError(p, "그곳으로 이동할 수 없습니다");
                return;
            }
        }
        s.shadowTick = 0;
        s.shadowUntil = !free && on(p, A_SHADOW) ? now + SHADOW_MS.l() : 0;
        if (!free && on(p, A_WINDOW)) s.lensUntil += WINDOW_MS.l();
        if (free) {
            // 횟수 X
        } else if (s.tpUntil <= now) {
            s.tpUntil = now + TP_WINDOW_MS.l();
            s.tpLeft = 1 + (int) Math.floor(StatBridge.getMagic(p) * TP_EXTRA_PER_AP.d());
        } else {
            s.tpLeft--;
        }
        w.spawnParticle(Particle.SPORE_BLOSSOM_AIR, p.getLocation().add(0, 1, 0), 30, 0.4, 0.8, 0.4, 0);
        p.teleport(dest);
        p.setFallDistance(0);
        w.spawnParticle(Particle.SPORE_BLOSSOM_AIR, dest.clone().add(0, 1, 0), 30, 0.4, 0.8, 0.4, 0);
        w.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 0.6f);
        s.pinned = false;
    }

    // =========================================================================
    // 가상 벽 : 설치 모드
    // =========================================================================

    private void startPlacing(Player p, State s) {
        s.placing = true;
        s.wallDist = WALL_START.d();
        s.preview = p.getWorld().spawn(p.getLocation(), BlockDisplay.class, d -> {
            d.setBlock(Material.PURPLE_STAINED_GLASS.createBlockData());
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setVisibleByDefault(false);
            d.setBrightness(new Display.Brightness(15, 15));
        });
        p.showEntity(plugin, s.preview);
        manager().showActionBar(p);
        UUID uuid = p.getUniqueId();
        s.placeTask = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = Bukkit.getPlayer(uuid);
                if (q == null || q.isDead() || !s.placing || states.get(uuid) != s) {
                    cancel();
                    return;
                }
                HotbarWheel.restoreIfIdle(q);
                Location base = wallBase(q, s.wallDist);
                if (base == null) {
                    hideFar(s.preview);
                } else {
                    placeWallDisplay(s.preview, base, AbilityUtil.horizontalRight(q));
                }
                manager().showActionBar(q);
            }
        };
        s.placeTask.runTaskTimer(plugin, 1L, 1L);
    }

    private void stopPlacing(Player p, State s) {
        s.placing = false;
        if (s.placeTask != null) s.placeTask.cancel();
        removeDisplay(s.preview);
        s.preview = null;
        if (p != null) {
            HotbarWheel.restore(p);
            manager().showActionBar(p);
        }
    }

    private void changeWallDist(Player p, State s, double delta) {
        double before = s.wallDist;
        s.wallDist = Math.max(WALL_MIN.d(), Math.min(WALL_MAX.d(), s.wallDist + delta));
        if (s.wallDist != before) p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.6f);
    }

    /** 바라보는 방향 수평 dist m 의 바닥 (없으면 null) */
    private static Location wallBase(Player p, double dist) {
        Location feet = p.getLocation();
        Vector fwd = AbilityUtil.horizontalForward(p);
        Location probe = feet.clone().add(fwd.multiply(dist)).add(0, 3, 0);
        return AbilityUtil.groundBelow(probe, 10);
    }

    private static void placeWallDisplay(BlockDisplay d, Location base, Vector right) {
        if (d == null || !d.isValid()) return;
        float theta = (float) Math.atan2(-right.getZ(), right.getX());
        Quaternionf q = new Quaternionf().rotateY(theta);
        Vector3f size = new Vector3f((float) (WALL_HALF_LEN.d() * 2), (float) WALL_HEIGHT.d(), (float) (WALL_HALF_THICK * 2));
        Vector3f trans = q.transform(new Vector3f(-size.x / 2, 0, -size.z / 2));
        d.setTransformation(new Transformation(trans, q, size, new Quaternionf()));
        // 💡 base 는 내 발 위치에서 나와서 내 yaw 가 들어 있음 → 엔티티 회전까지 겹쳐 두 배로 돌았음. 회전은 변환으로만
        Location at = base.clone();
        at.setYaw(0);
        at.setPitch(0);
        d.teleport(at);
    }

    private void placeWall(Player p, State s) {
        Location base = wallBase(p, s.wallDist);
        if (base == null) {
            manager().flashError(p, "바닥에만 설치할 수 있습니다");
            return;
        }
        Vector right = AbilityUtil.horizontalRight(p);
        stopPlacing(p, s);

        Wall wall = new Wall();
        wall.owner = p.getUniqueId();
        wall.world = base.getWorld();
        wall.center = base.toVector();
        wall.along = right.clone().normalize();
        wall.across = new Vector(-wall.along.getZ(), 0, wall.along.getX());
        wall.until = System.currentTimeMillis() + WALL_MS.l();
        Location spawnAt = base.clone();
        spawnAt.setYaw(0);
        spawnAt.setPitch(0);
        wall.display = p.getWorld().spawn(spawnAt, BlockDisplay.class, d -> {
            d.setBlock(Material.PURPLE_STAINED_GLASS.createBlockData());
            d.setPersistent(false);
            d.setBrightness(new Display.Brightness(15, 15));
        });
        placeWallDisplay(wall.display, base, right);
        walls.add(wall);
        manager().setCooldown(p, Cool.AB, WALL_COOLDOWN.d());

        World w = p.getWorld();
        w.playSound(base, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.0f, 0.8f);
        // 💡 발광은 tickWalls 에서 벽이 있는 동안 계속 (벽에서 8m 안)
    }

    private void tickWalls() {
        if (walls.isEmpty()) return;
        long now = System.currentTimeMillis();
        Iterator<Wall> it = walls.iterator();
        while (it.hasNext()) {
            Wall wall = it.next();
            if (now >= wall.until || wall.display == null || !wall.display.isValid()) {
                removeDisplay(wall.display);
                it.remove();
                continue;
            }
            World w = wall.display.getWorld();
            Location mid = wall.center.toLocation(w).add(0, WALL_HEIGHT.d() / 2, 0);
            double reach = WALL_HALF_LEN.d() + WALL_GLOW_RADIUS.d() + 2;
            for (LivingEntity le : w.getNearbyLivingEntities(mid, reach, WALL_HEIGHT.d() / 2 + WALL_GLOW_RADIUS.d() + 2, reach)) {
                if (!AbilityUtil.canHit(wall.owner, le)) continue;
                if (touchesWall(le, wall)) {
                    le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, WALL_SLOW_TICKS.i(), 2, false, true, true));
                }
                // 벽에서 8m 안 = 발광 (벽이 있는 동안 계속 갱신)
                if (distanceToWall(le, wall) <= WALL_GLOW_RADIUS.d()) {
                    le.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, WALL_GLOW_REFRESH, 0, false, false, true));
                }
            }
        }
    }

    /** 엔티티 몸 가운데와 가상 벽 상자 사이 거리 */
    private static double distanceToWall(LivingEntity le, Wall wall) {
        Vector rel = le.getBoundingBox().getCenter().subtract(wall.center);
        double along = Math.max(0, Math.abs(rel.dot(wall.along)) - WALL_HALF_LEN.d());
        double across = Math.max(0, Math.abs(rel.dot(wall.across)) - WALL_HALF_THICK);
        double y = rel.getY();
        double vert = y < 0 ? -y : Math.max(0, y - WALL_HEIGHT.d());
        return Math.sqrt(along * along + across * across + vert * vert);
    }

    private static boolean touchesWall(LivingEntity le, Wall wall) {
        BoundingBox box = le.getBoundingBox();
        Vector rel = box.getCenter().subtract(wall.center);
        double r = box.getWidthX() / 2;
        double along = Math.abs(rel.dot(wall.along)), across = Math.abs(rel.dot(wall.across));
        return along <= WALL_HALF_LEN.d() + r && across <= WALL_HALF_THICK + r
                && box.getMaxY() >= wall.center.getY() && box.getMinY() <= wall.center.getY() + WALL_HEIGHT.d();
    }

    // =========================================================================
    // 핫바 거리 버튼 (58번과 같은 방식 : 플레이어 데이터에도 저장)
    // =========================================================================

    private void setButtons(Player p, State s) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack it = new ItemStack(Material.CRIMSON_FUNGUS, DISTANCES.i(i));
            ItemMeta meta = it.getItemMeta();
            meta.customName(Component.text("렌즈 거리 " + DISTANCES.i(i) + "m", NamedTextColor.LIGHT_PURPLE).decoration(TextDecoration.ITALIC, false));
            meta.getPersistentDataContainer().set(buttonKey, PersistentDataType.STRING, "d" + i);
            it.setItemMeta(meta);
            inv.setItem(i, it);
        }
        s.buttonsOn = true;
    }

    private boolean isButton(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(buttonKey, PersistentDataType.STRING);
    }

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

    private static void giveOrDrop(Player p, ItemStack it) {
        HotbarStash.giveOrDrop(p, it);
    }

    private boolean inLens(Player p) {
        State s = states.get(p.getUniqueId());
        return s != null && s.lens;
    }

    // =========================================================================
    // 이벤트
    // =========================================================================

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (!hotbar.restoreOnJoin(p)) return;            // 공용 HotbarStash
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (isButton(event.getItemDrop().getItemStack())) event.setCancelled(true);
    }

    /** 렌즈 중에는 아이템 줍기 불가 */
    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p && inLens(p)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInvClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        if (isButton(event.getCurrentItem()) || isButton(event.getCursor())) {
            event.setCancelled(true);
            return;
        }
        if (event.getHotbarButton() >= 0 && isButton(p.getInventory().getItem(event.getHotbarButton()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (!inLens(event.getPlayer())) return;
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (isButton(event.getItemInHand()) || inLens(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        if (s.placing) {
            changeWallDist(p, s, HotbarWheel.steps(event) * HotbarWheel.METERS_PER_STEP);
            return;
        }
        if (s.lens) s.pinned = false;   // 거리 바꾸면 다시 슬롯 기준
    }

    @EventHandler(ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null && s.placing) changeWallDist(event.getPlayer(), s, -HotbarWheel.METERS_PER_STEP);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        if (s.placing) stopPlacing(p, s);
        stopFast(p, s);
        if (!s.lens) return;
        s.lens = false;
        refund(p, s);
        if (s.task != null) s.task.cancel();
        s.attack = Attack.NONE;
        if (s.buttonsOn) {
            event.getDrops().removeIf(this::isButton);
            if (event.getKeepInventory()) {
                s.restoreOnRespawn = true;
            } else {
                if (s.saved != null) for (ItemStack it : s.saved) if (it != null && !it.getType().isAir()) event.getDrops().add(it);
                for (int i = 0; i < 9; i++) if (isButton(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);
                s.saved = null;
                s.buttonsOn = false;
                clearSavedPdc(p);
            }
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || !s.restoreOnRespawn) return;
        s.restoreOnRespawn = false;
        Bukkit.getScheduler().runTask(plugin, () -> restoreHotbar(p, s));
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.get(uuid);
        if (s == null) return;
        Player p = Bukkit.getPlayer(uuid);
        if (s.placing) stopPlacing(p, s);
        if (s.lens) endLens(p, s);
        stopFast(p, s);
        states.remove(uuid);
        // 💡 설치한 벽은 6초 뒤 저절로 사라짐
    }

    /** 나갈 때 : 렌즈·설치만 끝내고 렌즈 토큰·충전 진행·순간이동 창은 남김 */
    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s == null) return;
        Player p = Bukkit.getPlayer(uuid);
        if (s.placing) stopPlacing(p, s);
        if (s.lens) endLens(p, s);
        stopFast(p, s);
    }

    /** 다시 들어오면 나가 있던 시간만큼 순간이동 창을 미룸 */
    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.tpUntil > 0) s.tpUntil += offlineMs;
    }
}
