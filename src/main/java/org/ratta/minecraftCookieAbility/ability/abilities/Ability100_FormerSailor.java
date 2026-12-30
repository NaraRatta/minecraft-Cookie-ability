package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.HotbarStash;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WingFlight;
import org.ratta.minecraftCookieAbility.ability.Wings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 100번 - 전직 범선가 (Claude, 2026-12-06. 처음 이름 "스톰 테더" 테스트 판)
 *   모델 : 날개 = GPT 범선가 날개 (auric:sailor_wing_0~2_l/r), 사슬 · 닻 = GPT Storm Tether (storm_tether:link · head)
 *   [앉기 + F] 범선가 날개 꺼내기 · 넣기, 비행 · 활공 · 배고픔 = 공통 규칙 (WingFlight, 88 · 89 · 99 와 같음)
 *     (2026-12-06 사용자) 사슬을 푼 동안만 들고 있던 칸 = 투명 아이템 (빈손처럼). 회수하면 · 다른 칸으로 바꾸면 (바로 회수) 원래 아이템을 돌려줌
 *     날개를 넣으면 / 죽으면 / 나가면도 복구 (서버가 갑자기 꺼졌으면 다음 접속 때, PDC)
 *     날개를 꺼낸 동안 Q 로는 아이템을 버리지 않음 (인벤토리 창에서는 버림). 빈손이면 Q 신호가 안 와서 못 풂
 *   [Q] 풀기 · 회수 : 기본은 회수 상태 (사슬 없음). Q = 바라보는 쪽으로 닻을 곧게 던져 사슬을 풂, 다시 Q = 손으로 빠르게 회수 (다 감기면 사라짐)
 *     던지는 중 · 감는 중에는 Q X (완전히 회수한 뒤에 다시 던짐)
 *   (푼 상태) [좌클릭] 2초 동안 휘두르기 → 끝나고 1초 뒤 다시 (2026-12-06 사용자)
 *     시선이 "겨냥 방향" 에서 30도 넘게 벗어나면 겨냥이 시선을 쫓아가고 (틱당 최대 20도), 쫓는 동안만 마디를 "손 + 겨냥 × i 칸" 쪽으로 끌어 속도를 줌
 *     중력은 항상 → 휘두르지 않으면 떨어짐. 손 쪽이 먼저, 닻은 사슬에 끌려 뒤늦게
 *   (푼 상태) [F] 끌기 : 닻을 나한테로 3m 끌어옴, 1초마다 (최대 사거리는 그대로)
 *   내려둔 상태 : 사슬은 바닥에 누움. 사슬 길이보다 멀어지면 닻이 끌려옴 (초속 9m + 넘친 1m 당 5m, 최대 40m, 그동안 벽 · 바닥 무시)
 *   피해 : 닻 (마지막 마디) 으로만, 휘두르는 2초 + 끝난 뒤 닻이 초속 6m 아래로 느려질 때까지만 (던지기 · 끌기 · 끌려오기는 X, 2026-12-06 사용자). 빠르게 움직일 때 몸까지 2.9m 안 (2026-12-06 : +2m) 대상에게 공격력 100%, 같은 대상 0.5초에 한 번
 *     공격력 = 날개를 꺼내기 직전 들고 있던 무기, 무기 효과 · 내구도 = 투명 아이템으로 바뀐 칸의 원래 아이템
 *   소리 : 휘두르기 1번에 1번 (피해가 들어가는 빠르기가 되면) 겉날개 바람 소리 · 끝나면 멈춤, 던질 때 한 번, 블록에 부딪히면 쇠 부딪는 소리, 대상을 맞히면 둔탁한 타격 소리 (서로 다름)
 */
public class Ability100_FormerSailor extends WingFlight {

    public static final Wings.Style SAILOR = new Wings.Style("sailor_wing", 1.35f, 0.8f, 6, 1.25f);   // 88 · 99 와 같은 틀 — 임의로 정한 값
    private static final int RGB = 0x5A5BD8;                    // 보라 남색
    private static final TextColor COLOR = TextColor.color(RGB);

    private static final int LINKS = 14;                        // 사슬 고리 수 — 임의로 정한 값
    private static final float SCALE = 2f;                      // 모델 크기 2배 — 임의로 정한 값
    private static final double SEG = 5.2 / 16 * SCALE;          // 고리 사이 0.65m, 전체 약 9.1m
    private static final double GRAVITY = 0.04;
    private static final double AIR_DAMP = 0.985;
    private static final double GROUND_FRICTION = 0.55;
    private static final double SLEEP_SPEED = 0.015;
    private static final int ITER = 10;
    // 휘두르기 — 임의로 정한 값 (2초 · 1초 = 사용자)
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val SWING_MS = Patch.ofInt(100, "left swing", "swing_ms", 2000, "SWING_MS");
    private static final Patch.Val SWING_REST_MS = Patch.ofInt(100, "left swing", "swing_rest_ms", 1000, "SWING_REST_MS");
    private static final Patch.Val HIT_RADIUS = Patch.of(100, "left swing", "hit_radius", 2.9, "0.9 + 2m (사용자)");
    private static final Patch.Val HIT_MIN_SPEED = Patch.of(100, "left swing", "hit_min_speed", 0.3, "HIT_MIN_SPEED");
    private static final Patch.Val HIT_GAP_MS = Patch.ofInt(100, "left swing", "hit_gap_ms", 500, "HIT_GAP_MS");
    private static final Patch.Val RATIO = Patch.of(100, "left swing", "ratio", 1.0, "RATIO");
    private static final Patch.Val TUG = Patch.of(100, "F tug", "tug", 3, "틱당 0.6블록, 손 0.8m 앞에서 멈춤 — 임의로 정한 값");
    private static final Patch.Val TUG_SPEED = Patch.of(100, "F tug", "tug_speed", 0.6, "틱당 0.6블록, 손 0.8m 앞에서 멈춤 — 임의로 정한 값");
    private static final Patch.Val TUG_GAP_MS = Patch.ofInt(100, "F tug", "tug_gap_ms", 1000, "TUG_GAP_MS");
    // ===== 여기까지 =====
    private static final double DEADZONE = Math.toRadians(30);
    private static final double SETTLE = Math.toRadians(3);
    private static final double TURN_MAX = Math.toRadians(20);
    private static final double PULL_NEAR = 0.35, PULL_FAR = 0.08;
    private static final double MAX_NODE_SPEED = 1.4;
    // 내려둔 상태에서 끌려오는 속도 (틱당) = 0.45 + 넘친 거리 × 0.25, 최대 2.0 (2026-12-06 : 0.18 은 너무 느림) — 임의로 정한 값
    private static final double FOLLOW_SPEED = 0.45, FOLLOW_PER_M = 0.25, FOLLOW_MAX = 2.0;
    // F 끌기 (3m · 1초 = 사용자)
    private static final double TUG_NEAR = 0.8;   // 틱당 0.6블록, 손 0.8m 앞에서 멈춤 — 임의로 정한 값
    private static final int RETRACT_TICKS = 5, THROW_TICKS = 4;
    private static final double THROW_KEEP = 0.9;
    // 소리 — 임의로 정한 값
    private static final long CLANG_GAP_MS = 250;
    // 휘두르는 소리 (2026-12-06 사용자) : 휘두르기 1번에 1번, 피해가 들어가는 빠르기가 됐을 때 — 겉날개 바람 소리 (길게), 휘두르기가 끝나면 멈춤
    private static final Sound SWING_SOUND = Sound.ITEM_ELYTRA_FLYING;
    private static final SoundCategory SWING_CAT = SoundCategory.NEUTRAL;   // 진짜 겉날개 소리 (PLAYERS) 는 멈추지 않게 다른 분류
    private static final double HEAD_RING = 0.9 / 16 * SCALE;
    private static final float HEAD_TURN = 0.3f;
    private static final NamespacedKey M_LINK = new NamespacedKey("storm_tether", "link");
    private static final NamespacedKey M_HEAD = new NamespacedKey("storm_tether", "head");
    private static final Quaternionf FLIP = new Quaternionf().rotationY((float) Math.PI);

    private enum Mode { FREE, RETRACT, THROW }

    private static final class State {
        // 손
        int slot;
        ItemStack saved;
        double atk;
        // 사슬
        boolean out;
        World world;
        final Vector[] pos = new Vector[LINKS + 1];
        final Vector[] prev = new Vector[LINKS + 1];
        final boolean[] grounded = new boolean[LINKS + 1];
        final Quaternionf[] linkRot = new Quaternionf[LINKS];
        final Quaternionf headRot = new Quaternionf();
        Vector headX = new Vector(1, 0, 0);
        final List<ItemDisplay> links = new ArrayList<>();
        ItemDisplay head;
        boolean swing;
        long swingUntil, swingReady;
        Vector aim;
        boolean chasing;
        double seg = SEG;
        boolean following;
        double tugLeft;
        long tugReady;
        boolean clanged;                                        // 이번 틱 닻이 블록에 부딪힘
        boolean hidden;                                         // 든 칸을 투명 아이템으로 바꿔 둠 (사슬을 푼 동안만)
        boolean armed;                                          // 피해를 줄 수 있음 = 휘두르는 중 + 끝난 뒤 닻이 느려질 때까지
        boolean swingSounded;                                   // 이번 휘두르기 소리를 냈음
        long clangAt;
        Mode mode = Mode.FREE;
        int modeTick;
        Vector[] from;
        Vector throwDir;
        final Map<UUID, Long> hitAt = new HashMap<>();
    }

    private final Map<UUID, State> states = new HashMap<>();
    private final NamespacedKey itemKey, savedItem, savedSlot;

    public Ability100_FormerSailor(MinecraftCookieAbility plugin) {
        super(plugin, SAILOR, Sound.ENTITY_ENDER_DRAGON_FLAP, RGB, "");
        itemKey = new NamespacedKey(plugin, "tether_hand");
        savedItem = new NamespacedKey(plugin, "tether_saved_item");
        savedSlot = new NamespacedKey(plugin, "tether_saved_slot");
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 100;
    }

    @Override
    public String name() {
        return "전직 범선가";
    }

    /** 사슬을 푼 동안은 활공 중 창 찌르기 X (2026-12-09 사용자) */
    @Override
    protected boolean glideStabBlocked(Player p) {
        State st = states.get(p.getUniqueId());
        return st != null && st.out;
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager() != null && plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        if (AbilityUtil.isUtilCombo(p)) return super.onSwapHand(p, m);     // 날개 꺼내기 · 넣기
        State s = states.get(p.getUniqueId());
        if (s == null || !s.out) return false;
        if (s.mode != Mode.FREE || s.tugLeft > 0) return true;
        long now = System.currentTimeMillis();
        if (now < s.tugReady) {
            m.coolSound(p);
            return true;
        }
        s.tugLeft = TUG.d();
        s.tugReady = now + TUG_GAP_MS.l();
        p.getWorld().playSound(s.pos[LINKS].toLocation(s.world), Sound.BLOCK_CHAIN_HIT, 0.9f, 0.6f);
        m.showActionBar(p);
        return true;
    }

    @Override
    public boolean onRightClick(Player p, AbilityManager m) {
        return false;
    }

    @Override
    public boolean onLeftClick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null || !s.out) return false;
        long now = System.currentTimeMillis();
        if (s.mode != Mode.FREE || s.swing || now < s.swingReady) return true;
        s.swing = true;
        s.armed = true;
        s.swingSounded = false;
        s.swingUntil = now + SWING_MS.l();
        s.aim = p.getEyeLocation().getDirection();
        s.chasing = false;
        m.showActionBar(p);
        return true;
    }

    private static final long GUI_DROP_WINDOW_MS = 300;        // 인벤토리 창에서 버린 것은 Q 로 안 침
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();

    /** Q : 풀기 · 회수. 날개를 꺼낸 동안 Q 로는 아이템을 버리지 않음 (빈손이면 게임이 Q 신호를 안 보냄) */
    @EventHandler(priority = EventPriority.LOW)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        boolean mine = ours(event.getItemDrop().getItemStack());
        if (mine) event.setCancelled(true);
        State s = states.get(p.getUniqueId());
        if (s == null || !worn(p.getUniqueId()) || !owns(p)) return;
        if (!mine && System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        event.setCancelled(true);
        if (s.mode != Mode.FREE) return;                        // 던지는 중 · 감는 중
        if (!s.out) {
            // 취소된 버리기는 이 틱 끝에 아이템을 손에 되돌려 놓으므로, 투명 아이템으로 바꾸기는 다음 틱에
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (states.get(p.getUniqueId()) != s || s.out || s.mode != Mode.FREE || !worn(p.getUniqueId())) return;
                hideHand(p, s, p.getInventory().getHeldItemSlot());
                throwOut(p, s);
                plugin.getAbilityManager().showActionBar(p);
            });
            return;
        }
        startRetract(p, s);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 회수 시작 : 원래 아이템은 바로 돌려주고, 사슬은 손으로 감김 */
    private void startRetract(Player p, State s) {
        restoreHand(p, s);
        if (s.swing) stopSwingSound(s);
        s.mode = Mode.RETRACT;
        s.modeTick = 0;
        s.armed = false;
        s.swing = false;
        s.tugLeft = 0;
        s.from = new Vector[LINKS + 1];
        for (int i = 0; i <= LINKS; i++) s.from[i] = s.pos[i].clone();
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_CHAIN_BREAK, 0.8f, 1.6f);
    }

    // =========================================================================
    // 날개 상태 따라가기 : 꺼내면 손을 숨기고, 넣으면 사슬 · 손을 되돌림
    // =========================================================================

    private void tickAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            State s = states.get(id);
            boolean on = owns(p) && worn(id) && !p.isDead();
            if (on && s == null) {
                s = new State();
                states.put(id, s);
                plugin.getAbilityManager().showActionBar(p);
            } else if (!on && s != null) {
                end(p);
                continue;
            }
            if (s == null || !s.out) continue;
            if (p.getWorld() != s.world) {                      // 다른 월드 : 사슬은 감은 상태로
                pack(s);
                restoreHand(p, s);
                continue;
            }
            if (s.swing && System.currentTimeMillis() >= s.swingUntil) {
                s.swing = false;
                stopSwingSound(s);
                s.chasing = false;
                s.swingReady = System.currentTimeMillis() + SWING_REST_MS.l();
                plugin.getAbilityManager().showActionBar(p);
            }
            step(p, s);
            if (!s.out) continue;                               // 다 감김
            render(s);
            sounds(s);
            hits(p, s);
        }
    }

    /** 사슬 · 손 모두 원래대로 (날개를 넣음 · 능력 바뀜 · 나감) */
    private void end(Player p) {
        State s = states.remove(p.getUniqueId());
        if (s == null) return;
        pack(s);
        restoreHand(p, s);
    }

    /** 사슬을 지움 (감은 상태) */
    private static void pack(State s) {
        if (s.swing) stopSwingSound(s);
        for (ItemDisplay d : s.links) d.remove();
        s.links.clear();
        if (s.head != null) s.head.remove();
        s.head = null;
        s.out = false;
        s.armed = false;
        s.swing = false;
        s.chasing = false;
        s.following = false;
        s.tugLeft = 0;
        s.mode = Mode.FREE;
    }

    /** Q : 바라보는 쪽으로 곧게 던져 풂 */
    private void throwOut(Player p, State s) {
        s.world = p.getWorld();
        Vector hand = hand(p);
        for (int i = 0; i <= LINKS; i++) {
            s.pos[i] = hand.clone();
            s.prev[i] = hand.clone();
            s.grounded[i] = false;
        }
        for (int i = 0; i < LINKS; i++) s.linkRot[i] = new Quaternionf();
        s.headRot.identity();
        s.seg = SEG;
        s.hitAt.clear();
        Location at = hand.toLocation(s.world);
        for (int i = 0; i < LINKS; i++) s.links.add(display(at, M_LINK));
        s.head = display(at, M_HEAD);
        s.out = true;
        s.mode = Mode.THROW;
        s.modeTick = 0;
        s.throwDir = p.getEyeLocation().getDirection();
        s.world.playSound(hand.toLocation(s.world), Sound.ITEM_TRIDENT_THROW, 0.8f, 0.8f);     // 던질 때 한 번
        render(s);
    }

    private ItemDisplay display(Location at, NamespacedKey model) {
        ItemStack it = new ItemStack(Material.IRON_NUGGET);
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(model);
        it.setItemMeta(meta);
        return at.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(it);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setBillboard(Display.Billboard.FIXED);
            d.setTeleportDuration(1);
            d.setInterpolationDuration(1);
            d.setViewRange(2f);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(SCALE), new Quaternionf()));
        });
    }

    // =========================================================================
    // 손 : 들고 있던 칸 → 투명 아이템
    // =========================================================================

    private boolean ours(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(itemKey, PersistentDataType.BYTE);
    }

    private ItemStack handItem() {
        ItemStack it = new ItemStack(Material.IRON_NUGGET);
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(NamespacedKey.minecraft("air"));          // 손에 아무것도 안 보이게
        meta.customName(Component.text("범선가의 닻 사슬", COLOR).decoration(TextDecoration.ITALIC, false));
        meta.setMaxStackSize(1);
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        return it;
    }

    private void hideHand(Player p, State s, int slot) {
        PlayerInventory inv = p.getInventory();
        s.hidden = true;
        s.atk = StatBridge.getAttackDamage(p);                     // 아이템을 바꾸기 전 무기 기준
        s.slot = slot;
        ItemStack cur = inv.getItem(slot);
        s.saved = cur == null || cur.getType().isAir() || ours(cur) ? null : cur.clone();
        PersistentDataContainer pdc = p.getPersistentDataContainer();   // 서버가 갑자기 꺼져도 돌려받게
        if (s.saved != null) pdc.set(savedItem, PersistentDataType.BYTE_ARRAY, s.saved.serializeAsBytes());
        else pdc.remove(savedItem);
        pdc.set(savedSlot, PersistentDataType.INTEGER, slot);
        inv.setItem(slot, handItem());
        AbilityUtil.setStanceWeapon(p.getUniqueId(), s.saved);
        AbilityUtil.setStashed(p.getUniqueId(), true);
    }

    private void restoreHand(Player p, State s) {
        if (!s.hidden) return;
        s.hidden = false;
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (ours(inv.getItem(i))) inv.setItem(i, null);
        put(p, s.slot, s.saved);
        s.saved = null;
        clearSaved(p);
        AbilityUtil.setStanceWeapon(p.getUniqueId(), null);
        AbilityUtil.setStashed(p.getUniqueId(), false);
    }

    private static void put(Player p, int slot, ItemStack it) {
        if (it == null || it.getType().isAir() || it.getAmount() <= 0) return;
        ItemStack cur = p.getInventory().getItem(slot);
        if (cur == null || cur.getType().isAir()) p.getInventory().setItem(slot, it);
        else HotbarStash.giveOrDrop(p, it);
    }

    private void clearSaved(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.remove(savedItem);
        pdc.remove(savedSlot);
    }

    /** 사슬을 푼 채 다른 칸으로 바꾸면 바로 회수 + 원래 아이템을 돌려줌 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || !s.hidden) return;
        if (s.out && s.mode != Mode.RETRACT) startRetract(p, s);
        else restoreHand(p, s);
        plugin.getAbilityManager().showActionBar(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        lastInventoryClick.put(p.getUniqueId(), System.currentTimeMillis());
        if (ours(event.getCurrentItem()) || ours(event.getCursor())) event.setCancelled(true);
        else if (event.getHotbarButton() >= 0 && ours(p.getInventory().getItem(event.getHotbarButton()))) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (ours(event.getOldCursor())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        event.getDrops().removeIf(this::ours);
        State s = states.remove(p.getUniqueId());
        if (s == null) return;
        pack(s);
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (ours(inv.getItem(i))) inv.setItem(i, null);
        if (s.saved != null) {
            if (event.getKeepInventory()) put(p, s.slot, s.saved);
            else event.getDrops().add(s.saved);
        }
        clearSaved(p);
        AbilityUtil.setStanceWeapon(p.getUniqueId(), null);
        AbilityUtil.setStashed(p.getUniqueId(), false);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onQuitEvent(PlayerQuitEvent event) {            // 저장되기 전에 원래 아이템으로
        lastInventoryClick.remove(event.getPlayer().getUniqueId());
        end(event.getPlayer());
    }

    /** 서버가 갑자기 꺼졌던 경우 : 남은 투명 아이템을 지우고 원래 아이템을 돌려줌 */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (ours(inv.getItem(i))) inv.setItem(i, null);
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (!pdc.has(savedSlot, PersistentDataType.INTEGER)) return;
        byte[] raw = pdc.get(savedItem, PersistentDataType.BYTE_ARRAY);
        if (raw != null) put(p, pdc.getOrDefault(savedSlot, PersistentDataType.INTEGER, 0), ItemStack.deserializeBytes(raw));
        clearSaved(p);
    }

    @EventHandler
    public void onPluginOff(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (UUID id : new ArrayList<>(states.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) end(p);
        }
    }

    @Override
    public void clear(UUID uuid) {
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) end(p);
        super.clear(uuid);
    }

    @Override
    public void onQuit(UUID uuid) {
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) end(p);
        super.onQuit(uuid);
    }

    // =========================================================================
    // 사슬 물리
    // =========================================================================

    private void step(Player p, State s) {
        Vector hand = hand(p);
        Vector look = p.getEyeLocation().getDirection();
        s.pos[0] = hand.clone();
        s.prev[0] = hand.clone();
        s.clanged = false;

        if (s.mode == Mode.RETRACT) {                           // 모든 마디를 손으로 (벽 무시) → 다 감기면 사라짐
            double t = Math.min(1, (double) ++s.modeTick / RETRACT_TICKS);
            double e = t * t;
            for (int i = 1; i <= LINKS; i++) {
                s.prev[i] = s.pos[i].clone();
                s.pos[i] = s.from[i].clone().multiply(1 - e).add(hand.clone().multiply(e));
            }
            if (t >= 1) {
                pack(s);
                p.getWorld().playSound(p.getLocation(), Sound.BLOCK_CHAIN_PLACE, 0.8f, 1.3f);
                plugin.getAbilityManager().showActionBar(p);
            }
            return;
        }
        if (s.mode == Mode.THROW) {                             // 곧게 뻗어 나감 (닻이 맨 앞, 벽에 닿은 마디는 멈춤)
            double t = Math.min(1, (double) ++s.modeTick / THROW_TICKS);
            for (int i = 1; i <= LINKS; i++) {
                Vector want = hand.clone().add(s.throwDir.clone().multiply(i * SEG * t));
                s.prev[i] = s.pos[i].clone();
                if (!solid(s.world, want)) s.pos[i] = want;
                else if (i == LINKS) s.clanged = true;
            }
            if (t >= 1) {
                s.mode = Mode.FREE;
                for (int i = 1; i <= LINKS; i++)
                    s.prev[i] = s.pos[i].clone().subtract(s.throwDir.clone().multiply(THROW_KEEP * i / LINKS));
                s.aim = look.clone();
                s.chasing = false;
                plugin.getAbilityManager().showActionBar(p);
            }
            return;
        }

        // ---- 휘두르기 (2초) : 30도 데드존 → 겨냥이 시선을 쫓으며 그 회전만큼 힘 ----
        Vector omega = null;
        if (s.swing) {
            if (s.aim == null) s.aim = look.clone();
            double ang = s.aim.angle(look);
            if (!s.chasing && ang > DEADZONE) s.chasing = true;
            if (s.chasing) {
                double turn = Math.min(ang, TURN_MAX);
                Vector axis = s.aim.getCrossProduct(look);
                if (axis.lengthSquared() > 1e-9 && turn > 1e-6) {
                    axis.normalize();
                    s.aim = rotate(s.aim, axis, turn);
                    omega = axis.multiply(turn);
                }
                if (s.aim.angle(look) < SETTLE) s.chasing = false;
            }
        }

        // ---- F 끌기 : 닻을 손 쪽으로 3m (벽은 막힘) ----
        boolean tugging = false;
        double dist = s.pos[LINKS].distance(hand);
        if (s.tugLeft > 0) {
            double mv = Math.min(Math.min(TUG_SPEED.d(), s.tugLeft), dist - TUG_NEAR);
            if (mv <= 0.01) s.tugLeft = 0;
            else {
                tugging = true;
                s.tugLeft -= mv;
                Vector old = s.pos[LINKS].clone();
                Vector hook = old.clone().add(hand.clone().subtract(old).normalize().multiply(mv));
                Vector pushed = pushOut(s.world, old, hook);
                if (pushed.distanceSquared(hook) > 1e-6) {          // 벽에 걸리면 끌기 끝
                    s.clanged = true;
                    s.tugLeft = 0;
                }
                s.prev[LINKS] = old;
                s.pos[LINKS] = pushed;
            }
        }

        // ---- 내려둔 상태 : 사슬 길이보다 멀어지면 닻이 천천히 끌려옴 (벽 무시) ----
        s.following = !tugging && !s.swing && dist > LINKS * SEG + 0.05;
        if (s.following) {
            Vector toHand = hand.clone().subtract(s.pos[LINKS]).normalize();
            double over = dist - LINKS * SEG;
            Vector hook = s.pos[LINKS].clone().add(toHand.multiply(Math.min(FOLLOW_MAX, FOLLOW_SPEED + over * FOLLOW_PER_M)));
            s.prev[LINKS] = hook.clone();
            s.pos[LINKS] = hook;
            s.seg = Math.max(SEG, hook.distance(hand) / LINKS);
        } else {
            s.seg = Math.max(SEG, s.seg - 0.03);
        }

        // ---- 적분 ----
        boolean pinHook = s.following || tugging;
        int last = pinHook ? LINKS - 1 : LINKS;
        for (int i = 1; i <= last; i++) {
            Vector cur = s.pos[i];
            Vector vel = cur.clone().subtract(s.prev[i]).multiply(AIR_DAMP);
            if (s.grounded[i]) {
                vel.setX(vel.getX() * GROUND_FRICTION);
                vel.setZ(vel.getZ() * GROUND_FRICTION);
                if (vel.lengthSquared() < SLEEP_SPEED * SLEEP_SPEED) vel.zero();
            }
            if (omega != null) {
                double f = (double) i / LINKS;
                double k = PULL_NEAR + (PULL_FAR - PULL_NEAR) * f;
                Vector target = hand.clone().add(s.aim.clone().multiply(i * SEG * 0.98));
                vel.add(target.subtract(cur.clone().add(vel)).multiply(k));
            }
            vel.setY(vel.getY() - GRAVITY);
            if (vel.lengthSquared() > MAX_NODE_SPEED * MAX_NODE_SPEED) vel.normalize().multiply(MAX_NODE_SPEED);
            s.prev[i] = cur.clone();
            s.pos[i] = cur.clone().add(vel);
        }
        double hookSpeed = s.pos[LINKS].distance(s.prev[LINKS]);

        // ---- 길이 맞추기 + 지형 ----
        boolean ghost = s.following;
        for (int it = 0; it < ITER; it++) {
            for (int i = 0; i < LINKS; i++) {
                Vector a = s.pos[i], b = s.pos[i + 1];
                Vector d = b.clone().subtract(a);
                double len = d.length();
                if (len < 1e-6 || len <= s.seg) continue;
                Vector corr = d.multiply((len - s.seg) / len);
                boolean pinA = i == 0, pinB = i + 1 == LINKS && pinHook;
                if (pinA && pinB) continue;
                if (pinA) s.pos[i + 1] = b.clone().subtract(corr);
                else if (pinB) s.pos[i] = a.clone().add(corr);
                else {
                    s.pos[i] = a.clone().add(corr.clone().multiply(0.5));
                    s.pos[i + 1] = b.clone().subtract(corr.clone().multiply(0.5));
                }
            }
            if (!ghost) for (int i = 1; i <= LINKS; i++) {
                Vector before = s.pos[i];
                s.pos[i] = pushOut(s.world, s.prev[i], before);
                if (i == LINKS && hookSpeed > HIT_MIN_SPEED.d() && s.pos[i].distanceSquared(before) > 0.01) s.clanged = true;
            }
        }
        for (int i = 1; i <= LINKS; i++) {
            Vector d = s.pos[i].clone().subtract(hand);
            double max = i * s.seg;
            if (d.lengthSquared() > max * max) s.pos[i] = hand.clone().add(d.multiply(max / d.length()));
        }
        for (int i = 1; i <= LINKS; i++) s.grounded[i] = !ghost && solid(s.world, s.pos[i].clone().add(new Vector(0, -0.08, 0)));

        if (s.pos[LINKS].distanceSquared(hand) > Math.pow(LINKS * SEG + 30, 2)) {
            for (int i = 1; i <= LINKS; i++) { s.pos[i] = hand.clone(); s.prev[i] = hand.clone(); }
        }
    }

    private static Vector pushOut(World w, Vector prev, Vector v) {
        Block b = w.getBlockAt(v.getBlockX(), v.getBlockY(), v.getBlockZ());
        if (b.isPassable()) return v;
        for (BoundingBox box : b.getCollisionShape().getBoundingBoxes()) {
            box = box.shift(b.getX(), b.getY(), b.getZ());
            if (!box.contains(v)) continue;
            double top = box.getMaxY() + 0.02;
            Vector up = new Vector(v.getX(), top, v.getZ());
            if (top - v.getY() < 0.6 && prev.getY() >= box.getMaxY() - 0.6 && !solid(w, up)) return up;
            Vector flat = new Vector(v.getX(), prev.getY(), v.getZ());
            if (!solid(w, flat)) return flat;
            return solid(w, prev) ? up : prev.clone();
        }
        return v;
    }

    private static boolean solid(World w, Vector v) {
        Block b = w.getBlockAt(v.getBlockX(), v.getBlockY(), v.getBlockZ());
        if (b.isPassable()) return false;
        for (BoundingBox box : b.getCollisionShape().getBoundingBoxes()) {
            if (box.shift(b.getX(), b.getY(), b.getZ()).contains(v)) return true;
        }
        return false;
    }

    private static Vector rotate(Vector v, Vector axis, double angle) {
        double c = Math.cos(angle), sn = Math.sin(angle);
        return v.clone().multiply(c).add(axis.getCrossProduct(v).multiply(sn)).add(axis.clone().multiply(axis.dot(v) * (1 - c)));
    }

    // =========================================================================
    // 그리기
    // =========================================================================

    private static void render(State s) {
        for (int i = 0; i < LINKS; i++) {
            Vector a = s.pos[i], b = s.pos[i + 1];
            Vector dir = b.clone().subtract(a);
            if (dir.lengthSquared() > 0.0025) {
                Quaternionf q = along(dir);
                if (i % 2 == 1) q.rotateX((float) Math.PI / 2);
                s.linkRot[i] = q;
            }
            place(s.links.get(i), a.clone().add(b).multiply(0.5), s.linkRot[i], new Vector3f());
        }
        Vector hook = s.pos[LINKS];
        Vector x = hook.clone().subtract(s.pos[LINKS - 1]);
        if (x.lengthSquared() > 0.0025) s.headX = x.normalize();
        x = s.headX.clone();
        Vector vel = hook.clone().subtract(s.prev[LINKS]);
        Vector side = vel.clone().subtract(x.clone().multiply(vel.dot(x)));
        Vector y, z;
        if (side.lengthSquared() > 0.0016) {
            y = side.normalize();
            z = x.getCrossProduct(y);
        } else {
            Vector upPerp = new Vector(0, 1, 0).subtract(x.clone().multiply(x.getY()));
            if (upPerp.lengthSquared() < 1e-4) upPerp = new Vector(1, 0, 0).subtract(x.clone().multiply(x.getX()));
            z = upPerp.normalize();
            y = z.getCrossProduct(x);
        }
        Matrix3f m = new Matrix3f(
                (float) x.getX(), (float) x.getY(), (float) x.getZ(),
                (float) y.getX(), (float) y.getY(), (float) y.getZ(),
                (float) z.getX(), (float) z.getY(), (float) z.getZ());
        Quaternionf target = new Quaternionf().setFromNormalized(m);
        if (s.headRot.dot(target) < 0) target.mul(-1f);
        s.headRot.slerp(target, HEAD_TURN).normalize();
        Vector3f off = new Quaternionf(s.headRot).transform(new Vector3f((float) -HEAD_RING, 0, 0));
        place(s.head, hook, s.headRot, off);
    }

    private static void place(ItemDisplay d, Vector at, Quaternionf q, Vector3f translation) {
        if (d == null || d.isDead()) return;
        Location l = at.toLocation(d.getWorld());
        l.setYaw(0);
        l.setPitch(0);
        d.teleport(l);
        d.setInterpolationDelay(0);
        d.setTransformation(new Transformation(translation, new Quaternionf(q), new Vector3f(SCALE), new Quaternionf(FLIP)));
    }

    private static Quaternionf along(Vector dir) {
        Vector3f d = new Vector3f((float) dir.getX(), (float) dir.getY(), (float) dir.getZ());
        if (d.lengthSquared() < 1e-8) return new Quaternionf();
        d.normalize();
        return new Quaternionf().rotationTo(new Vector3f(1, 0, 0), d);
    }

    // =========================================================================
    // 소리 · 피해
    // =========================================================================

    /** 휘두르는 소리 (휘두르기 1번에 1번, 피해가 들어가는 빠르기일 때) · 블록에 부딪는 소리 */
    private static void sounds(State s) {
        long now = System.currentTimeMillis();
        Vector hook = s.pos[LINKS];
        Location at = hook.toLocation(s.world);
        double speed = hook.distance(s.prev[LINKS]);
        if (s.swing && !s.swingSounded && !s.following && speed >= HIT_MIN_SPEED.d()) {
            s.swingSounded = true;
            s.world.playSound(s.pos[0].toLocation(s.world), SWING_SOUND, SWING_CAT, 0.8f, 1.3f);
            s.world.playSound(at, Sound.BLOCK_CHAIN_STEP, 0.6f, 1.4f);
        }
        if (s.clanged && now - s.clangAt >= CLANG_GAP_MS) {
            s.clangAt = now;
            s.world.playSound(at, Sound.BLOCK_ANVIL_PLACE, 0.35f, 1.7f);
            s.world.playSound(at, Sound.BLOCK_CHAIN_HIT, 1f, 0.7f);
            s.world.spawnParticle(Particle.CRIT, at, 8, 0.15, 0.15, 0.15, 0.1);
        }
    }

    /** 휘두르기가 끝나면 긴 바람 소리를 멈춤 (근처 사람 모두) */
    private static void stopSwingSound(State s) {
        if (!s.swingSounded || s.world == null || s.pos[0] == null) return;
        Location at = s.pos[0].toLocation(s.world);
        for (Player near : s.world.getPlayers())
            if (near.getLocation().distanceSquared(at) < 64 * 64) near.stopSound(SWING_SOUND, SWING_CAT);
    }

    private void hits(Player p, State s) {
        if (!s.armed || s.following || s.mode == Mode.RETRACT) return;
        Vector hook = s.pos[LINKS];
        double speed = hook.distance(s.prev[LINKS]);
        if (speed < HIT_MIN_SPEED.d()) {
            if (!s.swing) s.armed = false;                      // 휘두르기가 끝나고 닻이 느려지면 피해 끝
            return;
        }
        long now = System.currentTimeMillis();
        Location at = hook.toLocation(s.world);
        double r = HIT_RADIUS.d() + 2;
        for (Entity e : s.world.getNearbyEntities(at, r, r, r)) {
            if (!(e instanceof LivingEntity t) || !AbilityUtil.canHit(p, e)) continue;
            if (AbilityUtil.distanceToBody(hook, t) > HIT_RADIUS.d()) continue;
            Long last = s.hitAt.get(t.getUniqueId());
            if (last != null && now - last < HIT_GAP_MS.l()) continue;
            s.hitAt.put(t.getUniqueId(), now);
            t.setNoDamageTicks(0);
            try (var look = DamageLook.special(p)) {
                AbilityUtil.abilityDamage(t, s.atk * RATIO.d(), p, s.saved);
            }
            Location tl = t.getLocation().add(0, t.getHeight() * 0.5, 0);
            s.world.spawnParticle(Particle.SPLASH, tl, 20, 0.3, 0.3, 0.3, 0.2);
            s.world.spawnParticle(Particle.DAMAGE_INDICATOR, tl, 3, 0.2, 0.2, 0.2, 0.1);
            s.world.playSound(tl, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1f, 0.7f);
            s.world.playSound(tl, Sound.ITEM_TRIDENT_HIT, 0.9f, 0.8f);
        }
    }

    // =========================================================================
    // 위치 · 액션바
    // =========================================================================

    /** 오른손 위치 (눈 기준 오른쪽 0.35 · 아래 0.55 · 앞 0.3) — 임의로 정한 값 */
    private static Vector hand(Player p) {
        Location eye = p.getEyeLocation();
        double yaw = Math.toRadians(eye.getYaw());
        Vector right = new Vector(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vector flat = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        return eye.toVector().add(right.multiply(0.35)).add(new Vector(0, -0.55, 0)).add(flat.multiply(0.3));
    }

    @Override
    protected Component rightBar(Player p) {
        return null;
    }

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        if (!worn(p.getUniqueId())) return null;
        Component base = super.actionBar(p, m);                     // 배고픔 · 활공
        State s = states.get(p.getUniqueId());
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        List<Component> parts = new ArrayList<>();
        if (base != null) parts.add(base);
        if (s != null) {
            long now = System.currentTimeMillis();
            boolean busy = s.mode != Mode.FREE;
            parts.add(Component.text(s.out ? "[Q] 회수" : "[Q] 풀기", busy ? NamedTextColor.GRAY : COLOR));
            if (s.out) {
                Component swing = s.swing ? Component.text("휘두르는 중!", COLOR)
                        : now < s.swingReady ? Component.text("좌클릭 - 휘두르기 " + String.format("%.1f", (s.swingReady - now) / 1000.0) + "s", NamedTextColor.GRAY)
                        : Component.text("좌클릭 - 휘두르기", busy ? NamedTextColor.GRAY : NamedTextColor.WHITE);
                parts.add(swing);
                parts.add(Component.text("F - 끌기", busy || now < s.tugReady || s.tugLeft > 0 ? NamedTextColor.GRAY : NamedTextColor.WHITE));
            }
        }
        if (parts.isEmpty()) return null;
        Component out = parts.get(0);
        for (int i = 1; i < parts.size(); i++) out = out.append(sep).append(parts.get(i));
        return out;
    }
}
