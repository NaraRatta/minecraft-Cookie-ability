package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.bukkit.util.BoundingBox;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 94번 - 성전사 (Claude, 2026-12-04)   [유틸: 앉기 + F]
 *   [앉기 + F] 무장 : 오른손 망치 (리소스팩 duskforge:war_hammer), 왼손 방패 (진짜 방패, 우클릭 = 막기). 이동 속도 +25%.
 *              휠 · 숫자 키로 칸을 바꾸면 해제 (원래 아이템이 돌아옴). 피해 = 무장 직전 들고 있던 무기 공격력
 *   방패 : 10초 동안 안 쓰면 (막기 · 들기 X) 내구도 초당 3 회복. 부서지지 않고 1 남으면 5초 못 듦 — 임의로 정한 값
 *   누적 : 방패로 막은 피해 × 2.5 를 쌓음 (최대 공격력 300%) → F 강공격에 모두 씀
 *   좌클릭 = 오른쪽 아래 → 왼쪽 위 긋기 0.5초 (오른쪽 대상부터), 225%, 사거리 × 1.75, 약한 넉백. 다음 공격까지 1.4초 (공격속도 적용)
 *   F = 강공격 (자체 쿨타임 4초) : 뒤로 젖혔다 비스듬히 올려 치기 0.6초, 사거리 × 2, 100% + 누적 피해, 띄우기 + 속박. 다음 공격까지 2.5초
 *   판정 = 궤적 : 망치가 지나간 면 (중심 → 사거리, 시선 위아래 따라 기울어짐) 의 점이 몸에 닿으면. 공격 중 받는 피해 -75%
 *   Q = 도약 (쿨타임 24초, cool_ab) : 바라보는 쪽으로 8m + 마법 5당 0.5m 날아가 착지 지점 앞에 망치를 내려꽂음, 반지름 3m 300%
 */
public class Ability94_Crusader implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val WALK = Patch.of(94, "sit F arm", "walk", 1.25, "WALK");
    private static final Patch.Val SHIELD_IDLE_MS = Patch.ofInt(94, "sit F arm", "shield_idle_ms", 10_000, "SHIELD_IDLE_MS");
    private static final Patch.Val SHIELD_REGEN = Patch.ofInt(94, "sit F arm", "shield_regen", 3, "SHIELD_REGEN");
    private static final Patch.Val SHIELD_MAX = Patch.ofInt(94, "sit F arm", "shield_max", 168, "방패 최대 내구도 = 바닐라 336 의 절반 (2026-12-04 메모)");
    private static final Patch.Val SHIELD_BROKEN_WAIT_MS = Patch.ofInt(94, "sit F arm", "shield_broken_wait_ms", 20_000, "다 쓰면 : 20초 뒤부터 초당 1 회복, 다 찰 때까지 못 듦 (2026-12-04 메모, 3분 잠금 대신)");
    private static final Patch.Val SHIELD_BROKEN_REGEN = Patch.ofInt(94, "sit F arm", "shield_broken_regen", 1, "SHIELD_BROKEN_REGEN");
    private static final Patch.Val SHIELD_AFTER_MS = Patch.ofInt(94, "sit F arm", "shield_after_ms", 400, "좌클릭 · F · Q 중 + 끝난 뒤 0.4초 동안 방패 X (2026-12-04 메모)");
    private static final Patch.Val STORE_MULT = Patch.of(94, "sit F arm", "store_mult", 0.5, "막은 피해 × 0.5, 최대 공격력 250% (2026-12-04 메모)");
    private static final Patch.Val STORE_CAP = Patch.of(94, "sit F arm", "store_cap", 2.5, "막은 피해 × 0.5, 최대 공격력 250% (2026-12-04 메모)");
    private static final Patch.Val BASIC_RATIO = Patch.of(94, "left basic", "basic_ratio", 1.75, "2026-12-04 메모 : 좌클릭 175%, 강공격 75% + 누적");
    private static final Patch.Val BASIC_REACH = Patch.of(94, "left basic", "basic_reach", 1.75, "2026-12-04 메모 : 좌클릭 175%, 강공격 75% + 누적");
    private static final Patch.Val BASIC_DELAY_MS = Patch.ofInt(94, "left basic", "basic_delay_ms", 1400, "다음 공격까지 (검 공격 속도 기준, 공격 속도 영향) — 사용자 2026-12-04");
    private static final Patch.Val BASIC_WIND = Patch.ofInt(94, "left basic", "basic_wind", 4, "좌클릭 선딜 0.2초 : 망치는 바로 오른쪽 뒤로 움직이지만 판정은 그 뒤부터 (사용자)");
    private static final Patch.Val BASIC_TICKS = Patch.ofInt(94, "left basic", "basic_ticks", 10, "0.5초 · 0.6초 (처음 0.2초 = 망치를 뒤로 젖힘 — 임의로 정한 값)");
    private static final Patch.Val BASIC_KNOCK = Patch.of(94, "left basic", "basic_knock", 0.35, "— 임의로 정한 값");
    private static final Patch.Val ATTACK_SLOW = Patch.of(94, "left basic", "attack_slow", 0.5, "좌클릭 · F 동작 중 이동 속도 (공중 포함) -50% (사용자)");
    private static final Patch.Val ATTACK_TAKEN = Patch.of(94, "left basic", "attack_taken", 0.25, "공격 중 받는 피해 -75% (사용자)");
    private static final Patch.Val SWITCH_MS = Patch.ofInt(94, "left basic", "switch_ms", 200, "좌클릭 → F, F → 좌클릭 으로 바꿀 때는 간격 + 0.2초 (사용자)");
    private static final Patch.Val HEAVY_RATIO = Patch.of(94, "F heavy", "heavy_ratio", 0.75, "2026-12-04 메모 : 좌클릭 175%, 강공격 75% + 누적");
    private static final Patch.Val HEAVY_REACH = Patch.of(94, "F heavy", "heavy_reach", 2, "2026-12-04 메모 : 좌클릭 175%, 강공격 75% + 누적");
    private static final Patch.Val HEAVY_DELAY_MS = Patch.ofInt(94, "F heavy", "heavy_delay_ms", 1200, "다음 공격까지 (검 공격 속도 기준, 공격 속도 영향) — 사용자 2026-12-04");
    private static final Patch.Val HEAVY_COOLDOWN_MS = Patch.ofInt(94, "F heavy", "heavy_cooldown_ms", 4000, "강공격 자체 쿨타임 (사용자, 공격 속도 영향 X)");
    private static final Patch.Val HEAVY_LAUNCH = Patch.of(94, "F heavy", "heavy_launch", 1.0, "맞으면 위로 (약 5블록, 사용자 \"더 띄우기\") — 임의로 정한 값");
    private static final Patch.Val HEAVY_ROOT_MS = Patch.ofInt(94, "F heavy", "heavy_root_ms", 1500, "맞으면 속박 1.5초 — 임의로 정한 값");
    private static final Patch.Val HEAVY_ROOT_PER_10AP = Patch.ofInt(94, "F heavy", "heavy_root_per_10ap", 100, "마법 10당 속박 +0.1초 (2026-12-04 메모)");
    private static final Patch.Val HEAVY_KNOCK = Patch.of(94, "F heavy", "heavy_knock", 0.6, "— 임의로 정한 값");
    private static final Patch.Val LEAP_COOLDOWN = Patch.of(94, "Q leap", "leap_cooldown", 24, "LEAP_COOLDOWN");
    private static final Patch.Val LEAP_DIST = Patch.of(94, "Q leap", "leap_dist", 8, "LEAP_DIST");
    private static final Patch.Val LEAP_PER_5AP = Patch.of(94, "Q leap", "leap_per_5ap", 0.5, "LEAP_PER_5AP");
    private static final Patch.Val LEAP_HEIGHT = Patch.of(94, "Q leap", "leap_height", 2.5, "— 임의로 정한 값");
    private static final Patch.Val SLAM_RATIO = Patch.of(94, "Q leap", "slam_ratio", 3, "SLAM_RATIO");
    private static final Patch.Val SLAM_RADIUS = Patch.of(94, "Q leap", "slam_radius", 3, "SLAM_RADIUS");
    // ===== 여기까지 =====
    private static final int HEAVY_TICKS = 12, HEAVY_DROP = 4;   // 0.5초 · 0.6초 (처음 0.2초 = 망치를 뒤로 젖힘 — 임의로 정한 값)
    private static final double HEAVY_BACK = 140, HEAVY_TURN = 220;  // 강공격 : 뒤 아래 (140도) 에서 아래 → 앞 → 위로 220도 (사용자)
    private static final double HEAVY_SLANT = 35;                // 강공격 면 기울기 : 오른쪽 뒤 아래 → 왼쪽 위 (비스듬히) — 임의로 정한 값
    private static final double HEAVY_HIT_FROM = 40.0 / 220;     // 망치가 뒤 아래 (140도) 에서 100도 (바로 아래 조금 뒤) 를 지난 뒤부터 판정
    private static final double HIT_PAD = 0.4, SAMPLE_STEP = 0.5; // 판정 : 궤적 위 점들 (0.5블록 간격) 이 몸 (+0.4) 에 닿으면 — 임의로 정한 값
    private static final String SOURCE_ATK = "crusader_attack";
    private static final double RISE = 25;                       // 오른쪽 아래 → 왼쪽 위로 25도 올라가며 긋기 (사용자)
    private static final double ARC = 90;                        // 오른쪽 90도 → 왼쪽 90도 (반원) — 임의로 정한 값
    private static final double KNOCK_UP = 0.2;   // — 임의로 정한 값
    // Q
    private static final int LEAP_TICKS = 16, LEAP_WAIT = 60;    // 0.8초에 걸쳐 날아감, 착지 기다리기 최대 3초 — 임의로 정한 값
    private static final double SLAM_FORWARD = 1.5;
    private static final int SLAM_TICKS = 8, SLAM_HIT = 4;       // 착지 → 0.2초 동안 치켜들었다 내려침, 0.2초 멈춤 — 임의로 정한 값
    // 방패
    private static final long GUI_DROP_WINDOW_MS = 100;
    // 모습
    private static final float PROP_SCALE = 0.6f;
    private static final float GRIP = -1.0f;                     // 모델 중심에서 손잡이 잡는 곳 (블록, 모델 +Y = 머리) — 임의로 정한 값
    private static final NamespacedKey HAMMER_MODEL = new NamespacedKey("duskforge", "war_hammer");
    private static final String SOURCE = "crusader";
    private static final TextColor GOLD = TextColor.color(0xD8A845), STEEL = TextColor.color(0xA8B4C0);
    private static final Particle.DustOptions SPARK = new Particle.DustOptions(Color.fromRGB(0xC8C8D0), 1.2f);
    private static final Particle.DustTransition TRAIL_HEAVY = new Particle.DustTransition(Color.fromRGB(0xFFD36A), Color.fromRGB(0x8A3A10), 1.6f);   // 강공격 = 금색 → 적갈색 — 임의로 정한 값
    private static final Particle.DustTransition TRAIL = new Particle.DustTransition(Color.fromRGB(0xB8C0CC), Color.fromRGB(0x2A2D33), 1.4f);
    private static final double[] TRAIL_R = {0.55, 0.8, 1};      // 궤적 = 실제 판정 사거리의 55 · 80 · 100% 자리

    private enum Move { NONE, BASIC, HEAVY, LEAP, SLAM }

    private static final class State {
        boolean on;
        int slot;                        // 망치가 든 칸
        ItemStack main, off;             // 무장 전 주 손 · 왼손 (해제할 때 돌려줌)
        double atk, reach = 3, stored;
        long nextAttack, nextHeavy, shieldUsed;     // nextAttack = 다음 좌클릭, nextHeavy = 다음 F (좌클릭 간격 + 0.2초)
        Move move = Move.NONE;
        int t, total;
        double heavyBonus;
        final Set<UUID> hit = new HashSet<>();
        // 도약
        Vector leapFrom, leapDir;
        double leapDist;
        ItemDisplay prop;
        long heavyReady;                 // 강공격 자체 쿨타임 끝
        long shieldLockUntil;            // 이 시각까지 방패 X (공격 중 + 0.4초)
        boolean handHidden;
        boolean restoreOnRespawn;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey itemKey, savedMain, savedOff, savedSlot, shieldDmgKey, shieldBrokenKey;
    private final Map<UUID, State> states = new HashMap<>();
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();

    public Ability94_Crusader(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        itemKey = new NamespacedKey(plugin, "crusader_item");
        savedMain = new NamespacedKey(plugin, "crusader_saved_main");
        savedOff = new NamespacedKey(plugin, "crusader_saved_off");
        savedSlot = new NamespacedKey(plugin, "crusader_saved_slot");
        shieldDmgKey = new NamespacedKey(plugin, "crusader_shield_damage");      // 해제해도 방패 내구도 기억 (나갔다 와도)
        shieldBrokenKey = new NamespacedKey(plugin, "crusader_shield_depleted"); // 고갈된 방패의 다음 회복 시각 (ms) — 있으면 못 듦
        PlayerSpeed.init(plugin);
        Root.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 94;
    }

    @Override
    public String name() {
        return "성전사";
    }

    private State state(UUID id) {
        return states.computeIfAbsent(id, k -> new State());
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager() != null && plugin.getAbilityManager().getAbility(p) == this;
    }

    private boolean equipped(Player p) {
        State s = states.get(p.getUniqueId());
        return s != null && s.on;
    }

    private boolean ours(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(itemKey, PersistentDataType.STRING);
    }

    // =========================================================================
    // 무장 · 해제
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s != null && s.on) {
            heavy(p, s);
            return true;
        }
        if (!AbilityUtil.isUtilCombo(p)) return false;
        equip(p, state(p.getUniqueId()));
        return true;
    }

    private void equip(Player p, State s) {
        PlayerInventory inv = p.getInventory();
        s.slot = inv.getHeldItemSlot();
        s.main = cloneOrNull(inv.getItem(s.slot));
        s.off = cloneOrNull(inv.getItemInOffHand());
        s.atk = StatBridge.getAttackDamage(p);                    // 무장 직전 무기 기준 (아이템을 바꾸기 전에)
        AttributeInstance reach = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        s.reach = reach == null ? 3 : reach.getValue();
        PersistentDataContainer pdc = p.getPersistentDataContainer();    // 서버가 갑자기 꺼져도 돌려받게
        if (s.main != null) pdc.set(savedMain, PersistentDataType.BYTE_ARRAY, s.main.serializeAsBytes());
        if (s.off != null) pdc.set(savedOff, PersistentDataType.BYTE_ARRAY, s.off.serializeAsBytes());
        pdc.set(savedSlot, PersistentDataType.INTEGER, s.slot);
        inv.setItem(s.slot, hammerItem());
        pdc.remove(new NamespacedKey(plugin, "crusader_shield_broken"));    // 예전 3분 잠금 기록
        int dmg = pdc.getOrDefault(shieldDmgKey, PersistentDataType.INTEGER, 0);
        pdc.set(shieldDmgKey, PersistentDataType.INTEGER, depletedRegen(p, Math.min(SHIELD_MAX.i() - 1, dmg), System.currentTimeMillis()));   // 해제 중에도 고갈 회복은 흐름
        inv.setItemInOffHand(shieldItem(p));
        if (pdc.has(shieldBrokenKey)) p.setCooldown(Material.SHIELD, 20 * 600);
        AbilityUtil.setStanceWeapon(p.getUniqueId(), s.main);      // 무기 효과 · 공격속도 · 내구도 = 무장 직전 무기
        AbilityUtil.setStashed(p.getUniqueId(), true);
        PlayerSpeed.set(p, SOURCE, WALK.d(), 1, false);
        s.on = true;
        s.move = Move.NONE;
        s.shieldUsed = 0;
        s.stored = 0;                                              // 다시 무장하면 누적 초기화
        s.handHidden = false;
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1f, 0.75f);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, 0.5f, 0.6f);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 해제 : 망치 · 방패를 지우고 원래 아이템을 돌려줌 (slot = 망치가 있던 칸) */
    private void unequip(Player p, State s) {
        if (!s.on) return;
        s.on = false;
        endMove(p, s);
        PlayerInventory inv = p.getInventory();
        rememberShield(p);
        for (int i = 0; i < inv.getSize(); i++) if (ours(inv.getItem(i))) inv.setItem(i, null);
        if (ours(inv.getItemInOffHand())) inv.setItemInOffHand(null);
        put(p, s.slot, s.main);
        if (s.off != null && !s.off.getType().isAir()) {
            if (inv.getItemInOffHand().getType().isAir()) inv.setItemInOffHand(s.off);
            else giveOrDrop(p, s.off);
        }
        s.main = s.off = null;
        clearSaved(p);
        AbilityUtil.setStanceWeapon(p.getUniqueId(), null);
        AbilityUtil.setStashed(p.getUniqueId(), false);
        PlayerSpeed.clear(p, SOURCE);
        PlayerSpeed.clear(p, SOURCE_ATK);
        p.setCooldown(Material.SHIELD, 0);                         // 다른 방패는 막지 않게
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 0.8f, 0.9f);
    }

    private static void put(Player p, int slot, ItemStack it) {
        if (it == null || it.getType().isAir() || it.getAmount() <= 0) return;
        PlayerInventory inv = p.getInventory();
        ItemStack cur = inv.getItem(slot);
        if (cur == null || cur.getType().isAir()) inv.setItem(slot, it);
        else giveOrDrop(p, it);
    }

    private static void giveOrDrop(Player p, ItemStack it) {
        for (ItemStack left : p.getInventory().addItem(it).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
    }

    private void clearSaved(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.remove(savedMain);
        pdc.remove(savedOff);
        pdc.remove(savedSlot);
    }

    private static ItemStack cloneOrNull(ItemStack it) {
        return it == null || it.getType().isAir() ? null : it.clone();
    }

    /** 좌클릭 때 : 망치 · 방패 손이 뒤바뀌어 있으면 (방패가 오른손 · 망치가 왼손) 원래대로 (2026-12-04) */
    private void fixHands(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack main = inv.getItemInMainHand(), off = inv.getItemInOffHand();
        boolean mainShield = ours(main) && main.getType() == Material.SHIELD;
        boolean offHammer = ours(off) && off.getType() != Material.SHIELD;
        if (!mainShield && !offHammer) return;
        inv.setItemInMainHand(off.getType().isAir() ? null : off.clone());
        inv.setItemInOffHand(main.getType().isAir() ? null : main.clone());
    }

    private ItemStack hammerItem() {
        ItemStack it = new ItemStack(Material.STICK);
        ItemMeta meta = it.getItemMeta();
        meta.customName(Component.text("성전사의 망치", GOLD).decoration(TextDecoration.ITALIC, false));
        meta.setItemModel(HAMMER_MODEL);
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "hammer");
        it.setItemMeta(meta);
        return it;
    }

    /** 방패 내구도 기억 (왼손 또는 가방 어딘가의 내 방패) */
    private void rememberShield(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack sh = ours(inv.getItemInOffHand()) && inv.getItemInOffHand().getType() == Material.SHIELD ? inv.getItemInOffHand() : null;
        for (int i = 0; sh == null && i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (ours(it) && it.getType() == Material.SHIELD) sh = it;
        }
        if (sh != null && sh.getItemMeta() instanceof Damageable dm)
            p.getPersistentDataContainer().set(shieldDmgKey, PersistentDataType.INTEGER, dm.getDamage());
    }

    private ItemStack shieldItem(Player p) {
        ItemStack it = new ItemStack(Material.SHIELD);
        ItemMeta meta = it.getItemMeta();
        int dmg = p.getPersistentDataContainer().getOrDefault(shieldDmgKey, PersistentDataType.INTEGER, 0);
        if (meta instanceof Damageable dm) {
            dm.setMaxDamage(SHIELD_MAX.i());
            dm.setDamage(Math.max(0, Math.min(SHIELD_MAX.i() - 1, dmg)));
        }
        meta.customName(Component.text("성전사의 방패", STEEL).decoration(TextDecoration.ITALIC, false));
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "shield");
        it.setItemMeta(meta);
        return it;
    }

    /** 휠 · 숫자 키로 칸을 바꾸면 해제 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s != null && s.on) unequip(p, s);
    }

    // =========================================================================
    // 좌클릭 · F
    // =========================================================================

    @Override
    public boolean onLeftClick(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s == null || !s.on) return false;
        fixHands(p);
        long now = System.currentTimeMillis();
        if (s.move != Move.NONE || now < s.nextAttack || Root.isDisarmed(p)) return true;
        long interval = AbilityUtil.attackInterval(p, BASIC_DELAY_MS.l());
        s.nextAttack = now + interval;
        s.nextHeavy = Math.max(s.nextHeavy, now + interval + SWITCH_MS.l());
        start(s, Move.BASIC, BASIC_WIND.i() + BASIC_TICKS.i());
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 0.7f, 0.6f);
        return true;
    }

    /** 우클릭 = 방패 막기 (바닐라) */
    @Override
    public boolean onRightClick(Player p, AbilityManager manager) {
        return false;
    }

    private void heavy(Player p, State s) {
        long now = System.currentTimeMillis();
        if (s.move != Move.NONE || now < s.nextHeavy || Root.isDisarmed(p)) return;   // 좌클릭 간격 (1.4초) + 0.2초 동안은 못 씀
        if (now < s.heavyReady) {
            plugin.getAbilityManager().coolSound(p);
            return;
        }
        s.heavyReady = now + HEAVY_COOLDOWN_MS.l();
        s.nextAttack = now + AbilityUtil.attackInterval(p, HEAVY_DELAY_MS.l()) + SWITCH_MS.l();   // F → 좌클릭 = 1.2초 + 0.2초
        s.heavyBonus = s.stored;                                   // 누적 피해를 모두 씀
        s.stored = 0;
        start(s, Move.HEAVY, HEAVY_TICKS);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 0.9f, 0.5f);
    }

    private static void start(State s, Move m, int ticks) {
        s.move = m;
        s.t = 0;
        s.total = ticks;
        s.hit.clear();
    }

    /** a → b 사이에 막히는 블록이 없으면 */
    private static boolean clear(World w, Location a, Location b) {
        Vector d = b.toVector().subtract(a.toVector());
        double len = d.length();
        return len < 1e-4 || w.rayTraceBlocks(a, d.multiply(1 / len), len, org.bukkit.FluidCollisionMode.NEVER, true) == null;
    }

    private static boolean clear(World w, Location a, LivingEntity e) {
        return clear(w, a, e.getLocation().add(0, e.getHeight() / 2, 0)) || clear(w, a, e.getEyeLocation());
    }

    /** 좌클릭 망치 방향 (k = 0 ~ 1) */
    private static Vector3f basicDir(double k) {
        double a = ARC + 20 - (2 * ARC + 20) * k;
        return sph(a, rise(a));                                    // 오른쪽 아래 → 왼쪽 위
    }

    /** 강공격 : dip (앞 = 0, 아래 = 90, 뒤 = 180) 을 HEAVY_SLANT 만큼 기운 면에서 — 아래쪽은 오른쪽, 위쪽은 왼쪽 */
    private static Vector3f heavyDir(double dip) {
        double d = Math.toRadians(dip), sl = Math.toRadians(HEAVY_SLANT);
        return new Vector3f((float) (-Math.sin(d) * Math.sin(sl)), (float) (-Math.sin(d) * Math.cos(sl)), (float) Math.cos(d));
    }

    /** 시선 기준 (+X 왼쪽, +Y 위, +Z 앞) : a = 오른쪽 +, dip = 아래 + */
    private static Vector3f sph(double a, double dip) {
        double ar = Math.toRadians(a), dr = Math.toRadians(dip);
        return new Vector3f((float) (-Math.cos(dr) * Math.sin(ar)), (float) -Math.sin(dr), (float) (Math.cos(dr) * Math.cos(ar)));
    }

    /** 휘두르는 중심 (오른쪽 어깨 아래) */
    private static Location swingCenter(Player p, Quaternionf look) {
        Vector3f off = look.transform(new Vector3f(-0.35f, -0.5f, 0.2f));
        return p.getEyeLocation().add(off.x, off.y, off.z);
    }

    /** 이번 틱에 망치가 지나간 면 (k0 → k1) : 궤적 = 판정 사거리 그대로, 그 면의 점에 닿은 대상 */
    private void arc(Player p, State s, java.util.function.DoubleFunction<Vector3f> dirAt, double k0, double k1,
                     double reach, double dmg, double knock, boolean launch, Particle.DustTransition dust) {
        if (k1 <= k0) return;
        World w = p.getWorld();
        Quaternionf look = CubeModel.look(p.getEyeLocation().getYaw(), p.getEyeLocation().getPitch());   // 위아래로 보면 면도 같이 기울어짐
        Location c = swingCenter(p, look);
        if (!c.getBlock().isPassable()) c = p.getEyeLocation();   // 벽에 붙어 어깨가 벽 속이면 눈에서
        Vector cv = c.toVector();
        int steps = 6;
        List<Vector> pts = new ArrayList<>();
        for (int j = 0; j <= steps; j++) {
            Vector3f d3 = look.transform(dirAt.apply(k0 + (k1 - k0) * j / steps));
            Vector d = new Vector(d3.x, d3.y, d3.z);
            double max = reach;                                    // 벽 · 땅에 막히면 거기까지만 (판정 · 궤적 둘 다)
            for (double r = SAMPLE_STEP; r <= reach + 1e-6; r += SAMPLE_STEP) {
                Vector q = cv.clone().add(d.clone().multiply(r));
                if (!w.getBlockAt(q.getBlockX(), q.getBlockY(), q.getBlockZ()).isPassable()) {
                    max = r - SAMPLE_STEP;
                    break;
                }
                pts.add(q);
            }
            if (j > 0) for (double f : TRAIL_R) {
                if (reach * f > max + 1e-6) break;
                Vector q = cv.clone().add(d.clone().multiply(reach * f));
                w.spawnParticle(Particle.DUST_COLOR_TRANSITION, q.getX(), q.getY(), q.getZ(), 1, 0, 0, 0, 0, dust);
            }
        }
        Vector fwd = AbilityUtil.horizontalForward(p);
        boolean any = false;
        for (LivingEntity e : w.getNearbyLivingEntities(c, reach + 2)) {
            if (!AbilityUtil.canHit(p, e) || s.hit.contains(e.getUniqueId())) continue;
            BoundingBox box = e.getBoundingBox().expand(HIT_PAD);
            boolean touched = false;
            for (Vector q : pts) if (box.contains(q)) {
                touched = true;
                break;
            }
            if (!touched) continue;
            s.hit.add(e.getUniqueId());
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, dmg, p);
            Vector rel = e.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
            Vector kb = rel.lengthSquared() < 1e-4 ? fwd.clone() : rel.normalize();
            if (launch) {                                          // 강공격 : 띄우고 속박 (뜨는 건 허용)
                Root.apply(e, HEAVY_ROOT_MS.l() + (long) Math.floor(StatBridge.getMagic(p) / 10) * HEAVY_ROOT_PER_10AP.l(), Particle.WITCH, true);
                Cc.push(e, Cc.Type.LAUNCH, kb.multiply(0.15).setY(HEAVY_LAUNCH.d()));
            } else {
                Cc.push(e, Cc.Type.KNOCKBACK, e.getVelocity().add(kb.multiply(knock).setY(KNOCK_UP)));
            }
            Location at = e.getLocation().add(0, e.getHeight() / 2, 0);
            w.spawnParticle(Particle.DUST, at, 10, 0.25, 0.3, 0.25, 0, SPARK);
            w.spawnParticle(Particle.CRIT, at, 8, 0.2, 0.3, 0.2, 0.3);
            if (!any) {
                any = true;
                w.playSound(at, Sound.ITEM_MACE_SMASH_GROUND, 0.9f, 1.1f);
                w.playSound(at, Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.8f, 0.5f);
            }
        }
    }

    // =========================================================================
    // Q 도약
    // =========================================================================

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

    @EventHandler(priority = EventPriority.LOW)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!ours(event.getItemDrop().getItemStack())) return;
        event.setCancelled(true);                                  // 망치 · 방패는 못 버림
        State s = states.get(p.getUniqueId());
        if (s == null || !s.on || !owns(p)) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        if (AbilityUtil.isSilenced(p)) return;
        AbilityManager m = plugin.getAbilityManager();
        if (s.move != Move.NONE || Root.isRooted(p) || Root.isDisarmed(p)) return;
        if (!m.isReady(p, Cool.AB)) {
            m.coolSound(p);
            return;
        }
        m.setCooldown(p, Cool.AB, LEAP_COOLDOWN.d());
        s.leapFrom = p.getLocation().toVector();
        s.leapDir = p.getLocation().getDirection();                // 위아래도 바라보는 방향 그대로 (사용자)
        if (p.isOnGround() && s.leapDir.getY() < 0) {               // 땅에서 아래를 보면 수평으로
            s.leapDir.setY(0);
            s.leapDir = s.leapDir.lengthSquared() < 1e-4 ? AbilityUtil.horizontalForward(p) : s.leapDir.normalize();
        }
        s.leapDist = LEAP_DIST.d() + Math.floor(StatBridge.getMagic(p) / 5) * LEAP_PER_5AP.d();
        start(s, Move.LEAP, LEAP_TICKS);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1f, 0.6f);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 0.7f, 0.6f);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.2, 0), 15, 0.4, 0.1, 0.4, 0.05);
    }

    /** 정해 둔 포물선을 따라 날아감 (벽에 막히면 그 자리에서 떨어짐) → 땅에 닿으면 내려꽂기 */
    private void tickLeap(Player p, State s) {
        p.setFallDistance(0);
        if (s.t <= LEAP_TICKS) {
            double k = s.t / (double) LEAP_TICKS;
            Vector want = s.leapFrom.clone().add(s.leapDir.clone().multiply(s.leapDist * k)).add(new Vector(0, 4 * LEAP_HEIGHT.d() * k * (1 - k), 0));
            Vector step = want.subtract(p.getLocation().toVector());
            if (step.lengthSquared() > 9) step.normalize().multiply(3);
            if (!AbilityUtil.canFit(p.getWorld(), p.getBoundingBox(), step.clone().setY(Math.max(0, step.getY())))) {
                s.t = LEAP_TICKS + 1;                              // 막힘 → 떨어지기
                p.setVelocity(new Vector(0, Math.min(0, p.getVelocity().getY()), 0));
            } else {
                p.setVelocity(step);
            }
            if (s.t % 2 == 0) p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1, 0), 3, 0.2, 0.3, 0.2, 0, SPARK);
            return;
        }
        if (p.isOnGround() || s.t > LEAP_TICKS + LEAP_WAIT) {
            start(s, Move.SLAM, SLAM_TICKS);                      // 머리 위로 치켜들었다가 망치 머리로 내려침 (SLAM_HIT 틱에 피해)
        }
    }

    private void slam(Player p, State s) {
        World w = p.getWorld();
        Location c = p.getLocation().add(AbilityUtil.horizontalForward(p).multiply(SLAM_FORWARD));
        if (!clear(w, p.getLocation().add(0, 0.5, 0), c.clone().add(0, 0.5, 0))) c = p.getLocation();   // 앞이 벽이면 제자리
        double dmg = s.atk * SLAM_RATIO.d();
        for (LivingEntity e : w.getNearbyLivingEntities(c, SLAM_RADIUS.d() + 2, 3, SLAM_RADIUS.d() + 2)) {
            if (!AbilityUtil.canHit(p, e)) continue;
            if (AbilityUtil.distanceToBody(c.toVector().add(new Vector(0, 0.5, 0)), e) > SLAM_RADIUS.d()) continue;
            if (!clear(w, c.clone().add(0, 0.5, 0), e)) continue;     // 벽 너머 X
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, dmg, p);
        }
        Block ground = c.clone().subtract(0, 0.5, 0).getBlock();
        if (!ground.getType().isAir())
            w.spawnParticle(Particle.BLOCK, c.clone().add(0, 0.1, 0), 60, SLAM_RADIUS.d() * 0.5, 0.1, SLAM_RADIUS.d() * 0.5, 0.1, ground.getBlockData());
        w.spawnParticle(Particle.EXPLOSION, c.clone().add(0, 0.3, 0), 2, 0.5, 0.1, 0.5, 0);
        AbilityUtil.ring(c.clone().add(0, 0.1, 0), SLAM_RADIUS.d(), SPARK, 40);
        w.playSound(c, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.4f, 0.7f);
        w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.4f);
        w.playSound(c, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1f, 0.5f);
    }

    // =========================================================================
    // 틱
    // =========================================================================

    private void tickAll() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            State s = en.getValue();
            if (!s.on) continue;
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) continue;
            if (!owns(p) || p.isDead()) {
                unequip(p, s);
                continue;
            }
            tickShield(p, s, now);
            boolean swinging = s.move == Move.BASIC || s.move == Move.HEAVY;
            if (swinging != PlayerSpeed.has(p, SOURCE_ATK)) {          // 휘두르는 동안 이동 -50% (공중 포함)
                if (swinging) PlayerSpeed.slow(p, SOURCE_ATK, ATTACK_SLOW.d());
                else PlayerSpeed.clear(p, SOURCE_ATK);
            }
            tickMove(p, s);
            tickLook(p, s);
        }
    }

    private void tickMove(Player p, State s) {
        if (s.move == Move.NONE) return;
        s.t++;
        switch (s.move) {
            case BASIC -> {
                int i = s.t - BASIC_WIND.i();
                if (i > 0) arc(p, s, Ability94_Crusader::basicDir, (i - 1) / (double) BASIC_TICKS.i(), i / (double) BASIC_TICKS.i(),
                        s.reach * BASIC_REACH.d(), s.atk * BASIC_RATIO.d(), BASIC_KNOCK.d(), false, TRAIL);
                if (i == 1) p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_THROW, 0.9f, 0.5f);
            }
            case HEAVY -> {
                if (s.t == HEAVY_DROP) {                           // 뒤로 젖힌 망치가 땅에 닿음
                    Location at = p.getLocation().subtract(AbilityUtil.horizontalForward(p).multiply(1.0));
                    Block b = at.clone().subtract(0, 0.5, 0).getBlock();
                    if (!b.getType().isAir()) p.getWorld().spawnParticle(Particle.BLOCK, at, 15, 0.3, 0.1, 0.3, 0.1, b.getBlockData());
                    p.getWorld().playSound(at, Sound.ITEM_MACE_SMASH_GROUND, 0.8f, 0.6f);
                    p.getWorld().playSound(at, Sound.BLOCK_GRINDSTONE_USE, 0.5f, 0.5f);
                }
                if (s.t > HEAVY_DROP) {
                    int n = HEAVY_TICKS - HEAVY_DROP, i = s.t - HEAVY_DROP;
                    arc(p, s, k -> heavyDir(heavyDip(k)), Math.max(HEAVY_HIT_FROM, (i - 1) / (double) n), i / (double) n,
                            s.reach * HEAVY_REACH.d(), s.atk * HEAVY_RATIO.d() + s.heavyBonus, HEAVY_KNOCK.d(), true, TRAIL_HEAVY);
                    if (i == 1) p.getWorld().playSound(p.getLocation(), Sound.ITEM_MACE_SMASH_AIR, 1f, 0.6f);
                }
            }
            case LEAP -> {
                tickLeap(p, s);
                return;
            }
            case SLAM -> {
                if (s.t == SLAM_HIT) slam(p, s);
            }
            default -> {
            }
        }
        if (s.t >= s.total) s.move = Move.NONE;
    }

    /** 고갈된 방패 회복 : 20초 뒤부터 초당 1, 다 차면 다시 사용 가능. 회복한 뒤 손상값을 돌려줌 */
    private int depletedRegen(Player p, int dmg, long now) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        Long next = pdc.get(shieldBrokenKey, PersistentDataType.LONG);
        if (next == null) return dmg;
        if (now >= next) {
            long n = (now - next) / 1000 + 1;
            dmg = (int) Math.max(0, dmg - n * SHIELD_BROKEN_REGEN.i());
            next += n * 1000;
        }
        if (dmg <= 0) {
            pdc.remove(shieldBrokenKey);
            p.setCooldown(Material.SHIELD, 0);
            p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 0.8f, 1.4f);
        } else {
            pdc.set(shieldBrokenKey, PersistentDataType.LONG, next);
        }
        return dmg;
    }

    /** 방패 : 쓰면 시간 기록, 10초 안 쓰면 초당 3 회복. 고갈 = 다 찰 때까지 X, 공격 중 + 0.4초 = X */
    private void tickShield(Player p, State s, long now) {
        if (p.getPersistentDataContainer().has(shieldBrokenKey)) {
            if (p.isHandRaised()) p.clearActiveItem();
            if (p.getCooldown(Material.SHIELD) < 40) p.setCooldown(Material.SHIELD, 20 * 600);
            ItemStack sh = p.getInventory().getItemInOffHand();
            if (ours(sh) && sh.getItemMeta() instanceof Damageable dm) {
                int after = depletedRegen(p, dm.getDamage(), now);
                if (after != dm.getDamage()) {
                    dm.setDamage(after);
                    sh.setItemMeta(dm);
                    p.getInventory().setItemInOffHand(sh);
                }
            }
            return;
        }
        if (s.move != Move.NONE) s.shieldLockUntil = now + SHIELD_AFTER_MS.l();
        long lock = s.shieldLockUntil - now;
        if (lock > 0) {
            if (p.isHandRaised()) p.clearActiveItem();
            int ticks = (int) Math.ceil(lock / 50.0);
            if (p.getCooldown(Material.SHIELD) < ticks) p.setCooldown(Material.SHIELD, ticks);
        }
        if (p.isBlocking() || p.isHandRaised()) s.shieldUsed = now;
        if (now - s.shieldUsed < SHIELD_IDLE_MS.l() || p.getTicksLived() % 20 != 0) return;
        ItemStack sh = p.getInventory().getItemInOffHand();
        if (!ours(sh) || !(sh.getItemMeta() instanceof Damageable dm) || dm.getDamage() <= 0) return;
        dm.setDamage(Math.max(0, dm.getDamage() - SHIELD_REGEN.i()));
        sh.setItemMeta(dm);
        p.getInventory().setItemInOffHand(sh);
    }

    // =========================================================================
    // 모습 : 평소 = 손의 망치, 휘두르는 · 날아가는 동안 = ItemDisplay (손의 망치는 숨김)
    // =========================================================================

    private void tickLook(Player p, State s) {
        boolean prop = s.move != Move.NONE;
        hideHand(p, s, prop);
        if (!prop) {
            removeProp(s);
            return;
        }
        // dir = 망치 방향 (시선 기준 +X 왼쪽, +Y 위, +Z 앞)
        Vector3f dir;
        double right = 0.35, down = 0.55, forward = 0.25;
        double k = Math.min(1, s.t / (double) Math.max(1, s.total));
        switch (s.move) {
            case BASIC -> {
                if (s.t <= BASIC_WIND.i()) {                           // 선딜 : 평소 자세 → 오른쪽 뒤 (긋기 시작 자리)
                    double d = s.t / (double) BASIC_WIND.i(), a = 20 + (ARC + 20 - 20) * d;
                    dir = sph(a, 15 + (rise(a) - 15) * d);
                } else {
                    dir = basicDir((s.t - BASIC_WIND.i()) / (double) BASIC_TICKS.i());
                }
                down = 0.55 - 0.15 * dir.y / Math.sin(Math.toRadians(RISE));
            }
            case HEAVY -> {
                if (s.t <= HEAVY_DROP) {
                    double d = s.t / (double) HEAVY_DROP;
                    dir = heavyDir(15 + (HEAVY_BACK - 15) * d);     // 오른쪽 뒤 아래로 젖힘 (손잡이는 잡은 채)
                    down = 0.55 - 0.15 * d;
                    forward = 0.25 - 0.35 * d;
                } else {
                    double d = (s.t - HEAVY_DROP) / (double) (HEAVY_TICKS - HEAVY_DROP);
                    dir = heavyDir(heavyDip(d));                   // 아래 → 앞 → 왼쪽 위로 비스듬히 올려 침
                    down = 0.4;
                    forward = -0.1 + 0.5 * d;
                }
            }
            case LEAP -> {                                         // 머리 위로 치켜듦
                dir = sph(0, -75);
                down = 0.1;
                forward = 0.1;
            }
            default -> {                                           // 내려치기 : 머리 뒤로 더 젖혔다가 앞 땅바닥으로
                double d = Math.min(1, s.t / (double) SLAM_HIT);
                if (d < 0.4) {
                    dir = sph(0, -75 - 35 * (d / 0.4));
                    down = 0.1;
                    forward = 0.1;
                } else {
                    double e = (d - 0.4) / 0.6;
                    dir = sph(0, -110 + 180 * e * e);              // 점점 빨라지게
                    down = 0.1 + 0.6 * e;
                    forward = 0.1 + 0.5 * e;
                }
            }
        }
        Location eye = p.getEyeLocation();
        Quaternionf look = CubeModel.look(eye.getYaw(), s.move == Move.BASIC || s.move == Move.HEAVY ? eye.getPitch() : 0);
        Vector3f off = look.transform(new Vector3f((float) -right, (float) -down, (float) forward));
        Location at = eye.clone().add(off.x, off.y, off.z);
        at.setYaw(0);
        at.setPitch(0);
        dir.normalize();
        Quaternionf rot = new Quaternionf(look).mul(new Quaternionf().rotationTo(0, 1, 0, dir.x, dir.y, dir.z));     // 모델 +Y = 망치 머리
        Transformation tr = new Transformation(rot.transform(new Vector3f(0, -GRIP * PROP_SCALE, 0)), rot, new Vector3f(PROP_SCALE), new Quaternionf());
        if (s.prop != null && (!s.prop.isValid() || s.prop.getWorld() != p.getWorld())) removeProp(s);
        if (s.prop == null) {
            ItemStack it = new ItemStack(Material.STICK);
            ItemMeta meta = it.getItemMeta();
            meta.setItemModel(HAMMER_MODEL);
            it.setItemMeta(meta);
            s.prop = p.getWorld().spawn(at, ItemDisplay.class, d -> {
                d.setPersistent(false);
                d.setItemStack(it);
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setTeleportDuration(1);
                d.setTransformation(tr);
            });
            return;
        }
        s.prop.teleport(at);
        s.prop.setInterpolationDelay(0);
        s.prop.setInterpolationDuration(1);
        s.prop.setTransformation(tr);
    }

    private static double heavyDip(double k) {
        return HEAVY_BACK - HEAVY_TURN * k;
    }

    /** 긋는 면을 RISE 만큼 기울임 : 오른쪽 (a > 0) 은 아래 (+), 왼쪽은 위 (-) */
    private static double rise(double a) {
        return Math.toDegrees(Math.asin(Math.sin(Math.toRadians(a)) * Math.sin(Math.toRadians(RISE))));
    }

    private void hideHand(Player p, State s, boolean hide) {
        if (s.handHidden == hide) return;
        ItemStack it = p.getInventory().getItem(s.slot);
        if (!ours(it)) return;
        s.handHidden = hide;
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(hide ? NamespacedKey.minecraft("air") : HAMMER_MODEL);
        it.setItemMeta(meta);
        p.getInventory().setItem(s.slot, it);
    }

    private static void removeProp(State s) {
        if (s.prop != null) s.prop.remove();
        s.prop = null;
    }

    private void endMove(Player p, State s) {
        s.move = Move.NONE;
        removeProp(s);
        if (p != null && s.on) hideHand(p, s, false);
    }

    // =========================================================================
    // 방패 : 누적 · 부서지지 않게
    // =========================================================================

    /** 공격 중 (좌클릭 · F · Q) 받는 피해 -75% */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurtWhileAttacking(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || !s.on || s.move == Move.NONE) return;
        event.setDamage(event.getDamage() * ATTACK_TAKEN.d());
    }

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlocked(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || !s.on) return;
        double blocked = 0;
        if (event.isApplicable(EntityDamageEvent.DamageModifier.BLOCKING)) blocked = -event.getDamage(EntityDamageEvent.DamageModifier.BLOCKING);
        if (blocked <= 0) return;
        s.shieldUsed = System.currentTimeMillis();
        double before = s.stored;
        s.stored = Math.min(s.atk * STORE_CAP.d(), s.stored + blocked * STORE_MULT.d());
        if (s.stored > before) p.playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.5f, 0.8f + (float) (s.stored / Math.max(1, s.atk * STORE_CAP.d())));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShieldWear(PlayerItemDamageEvent event) {
        ItemStack it = event.getItem();
        if (!ours(it) || it.getType() != Material.SHIELD || !(it.getItemMeta() instanceof Damageable dm)) return;
        int max = dm.hasMaxDamage() ? dm.getMaxDamage() : SHIELD_MAX.i(), left = max - dm.getDamage();
        if (event.getDamage() < left) return;
        event.setDamage(Math.max(0, left - 1));                   // 부서지지 않고 1 남김 → 20초 뒤부터 초당 1 회복, 다 찰 때까지 못 듦
        event.getPlayer().setCooldown(Material.SHIELD, 20 * 600);
        event.getPlayer().clearActiveItem();
        event.getPlayer().getPersistentDataContainer().set(shieldBrokenKey, PersistentDataType.LONG, System.currentTimeMillis() + SHIELD_BROKEN_WAIT_MS.l());
        event.getPlayer().playSound(event.getPlayer().getLocation(), Sound.ITEM_SHIELD_BREAK, 1f, 0.8f);
    }

    // =========================================================================
    // 아이템 보호 · 죽음 · 접속
    // =========================================================================

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        boolean on = equipped(p);
        if (ours(event.getCurrentItem()) || ours(event.getCursor())) event.setCancelled(true);
        else if (event.getHotbarButton() >= 0 && ours(p.getInventory().getItem(event.getHotbarButton()))) event.setCancelled(true);
        else if (on && event.getClick() == ClickType.SWAP_OFFHAND) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (ours(event.getOldCursor())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        event.getDrops().removeIf(this::ours);
        State s = states.get(p.getUniqueId());
        if (s == null || !s.on) return;
        if (event.getKeepInventory()) {
            s.restoreOnRespawn = true;
            return;
        }
        s.on = false;
        endMove(p, s);
        if (s.main != null) event.getDrops().add(s.main);
        if (s.off != null) event.getDrops().add(s.off);
        s.main = s.off = null;
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (ours(inv.getItem(i))) inv.setItem(i, null);
        clearSaved(p);
        AbilityUtil.setStanceWeapon(p.getUniqueId(), null);
        AbilityUtil.setStashed(p.getUniqueId(), false);
        PlayerSpeed.clear(p, SOURCE);
        PlayerSpeed.clear(p, SOURCE_ATK);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || !s.restoreOnRespawn) return;
        s.restoreOnRespawn = false;
        Bukkit.getScheduler().runTask(plugin, () -> unequip(p, s));
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onQuitEvent(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s != null && s.on) unequip(p, s);                       // 저장되기 전에 원래 아이템으로
        lastInventoryClick.remove(p.getUniqueId());
    }

    /** 서버가 갑자기 꺼졌던 경우 : 남은 망치 · 방패를 지우고 원래 아이템을 돌려줌 */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (ours(inv.getItem(i))) inv.setItem(i, null);
        if (ours(inv.getItemInOffHand())) inv.setItemInOffHand(null);
        if (!pdc.has(savedSlot, PersistentDataType.INTEGER)) return;
        int slot = pdc.getOrDefault(savedSlot, PersistentDataType.INTEGER, 0);
        byte[] main = pdc.get(savedMain, PersistentDataType.BYTE_ARRAY), off = pdc.get(savedOff, PersistentDataType.BYTE_ARRAY);
        if (main != null) put(p, slot, ItemStack.deserializeBytes(main));
        if (off != null) {
            ItemStack o = ItemStack.deserializeBytes(off);
            if (inv.getItemInOffHand().getType().isAir()) inv.setItemInOffHand(o);
            else giveOrDrop(p, o);
        }
        clearSaved(p);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null) unequip(p, en.getValue());
            removeProp(en.getValue());
        }
        states.clear();
    }

    // =========================================================================
    // 액션바 · 정리
    // =========================================================================

    @Override
    public Component actionBar(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s == null || !s.on) return null;
        List<Component> parts = new ArrayList<>();
        double cap = s.atk * STORE_CAP.d();
        parts.add(Component.text("누적 " + Math.round(s.stored * 10) / 10.0 + "/" + Math.round(cap * 10) / 10.0,
                s.stored >= cap - 1e-6 && cap > 0 ? GOLD : NamedTextColor.WHITE));
        long heavyLeft = s.heavyReady - System.currentTimeMillis();
        parts.add(heavyLeft > 0 ? Component.text("강공격 " + Cool.format(heavyLeft / 1000.0) + "s", NamedTextColor.GRAY) : Component.text("F - 강공격", NamedTextColor.WHITE));
        double ab = manager.get(p, Cool.AB);
        parts.add(ab > 0 ? Component.text("도약 " + Cool.format(ab) + "s", NamedTextColor.GRAY) : Component.text("Q - 도약", NamedTextColor.WHITE));
        if (p.getPersistentDataContainer().has(shieldBrokenKey)) {
            ItemStack sh = p.getInventory().getItemInOffHand();
            int dmg = ours(sh) && sh.getItemMeta() instanceof Damageable dm ? dm.getDamage() : 0;
            parts.add(Component.text("방패 회복 중 " + (SHIELD_MAX.i() - dmg) + "/" + SHIELD_MAX.i(), NamedTextColor.RED));
        }
        Component out = parts.get(0);
        for (int i = 1; i < parts.size(); i++) out = out.append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(parts.get(i));
        return out;
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.get(uuid);
        if (s == null) return;
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) {
            unequip(p, s);
            p.getPersistentDataContainer().remove(shieldDmgKey);         // 능력이 바뀌면 방패 기억도 지움
            p.getPersistentDataContainer().remove(shieldBrokenKey);
        }
        removeProp(s);
        states.remove(uuid);
    }

    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s == null) return;
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) unequip(p, s);
        removeProp(s);
        s.stored = 0;
    }

    /** 경직 = 하던 공격 · 도약만 끊김 (무장은 그대로) */
    @Override
    public void interrupt(Player p) {
        State s = states.get(p.getUniqueId());
        if (s != null) endMove(p, s);
    }
}
