package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.data.Bisected;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BlockIterator;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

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
 * 51번 - 제이슨
 *   [검 + 우클릭 꾹] 투척 준비 : 1초를 채우면 주변 30m 에 소리가 한 번 들리고, 손 자세가 삼지창 들기 (당기기) 로 바뀜.
 *       준비 중에는 달릴 수 없음. 준비 중 F = 취소 (2026-12-12 사용자 : 좌클릭은 삼지창 자세 동안 클라이언트가 버려서 못 씀).
 *       [1초 이상 준비하고 우클릭을 놓음] 검 재료에 맞는 창을 던짐 (나무검 → 나무창 … 네더라이트검 → 네더라이트창).
 *           (2026-12-12 : 좌클릭 던지기 → 놓으면 던지기, 사용자)
 *           초당 40m, 30m 에 1블록 떨어질 정도의 약한 곡사. 지나간 자리에 흰 별 이펙트, 바람 소리.
 *           맞은 엔티티 : 공격력 200% + 14m 넉백, 창이 꽂혀서 따라다님.
 *       1초 전에 놓거나 F 로 취소하거나 던지면 후딜 2.5초. 창을 회수하기 전까지 투척 불가 (창은 손으로 돌아오지 않음, 검은 그대로).
 *       회수 (2026-12-12, 하나만 되면) : 60초 지남 / 창이 있는 곳 3m 안으로 다가감 / 창에 맞은 대상을 다시 때림 /
 *           아무 방법으로든 대상을 처치 / 깜짝폴짝 사용.
 *   [앉기 + F] 깜짝폴짝 (쿨타임 120초, 끝난 뒤, cool_ac) — 2026-12-12 개편
 *       5초. 나는 투명 (몹이 노리지 않음) + 다른 엔티티가 전부 안 보임 (내 마네킹 제외). 이동속도 +150%, 3칸까지 걸어서 올라감.
 *       내 자리에 내 갑옷·아이템을 그대로 입은 마네킹 : 2초 뒤 천천히 뒤로 물러나며 사라짐 (1초).
 *           그동안 사정거리 (내 사정거리) 안의 적대 몹 · 60초 안에 내가 때린 플레이어 · 60초 안에 나를 때린 플레이어를 때림 (공격력 100%).
 *           마네킹이 맞으면 그 피해가 나에게.
 *       시전 자리에서 40m + 마법 6당 1m 밖으로 못 나감 (가까이 가면 흰 경계 이펙트, 나에게만).
 *       그동안 나는 다른 대상을 때릴 수 없음. 조준점 (벽 너머 가능) 의 문 · 다락문 (철 · 구리 포함) · 상자 · 덫상자 · 구리 상자 ·
 *           제작대 · 통 · 엔더 상자 · 화로 3종 을 나에게만 빛나게 표시.
 *       [좌클릭] 표시된 곳으로 순간이동하며 끝 → 6m + 마법 3당 1m 안의 웅크리지 않은 엔티티 (AI 있는 것) 발광 4초.
 *       [우클릭] 취소 → 시전 자리로 돌아옴. 5초가 지나도 시전 자리로. 죽으면 바로 끝.
 *       지속 중 : 웅크리지 않고 움직이는 엔티티 (AI 있는 것, 나 제외) 가 0.4초마다 빨간 발자국 (2초, 모두에게 보임).
 */
public class Ability51_Jason implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val CHARGE_TICKS = Patch.ofInt(51, "right hold throw", "charge_ticks", 20, "1초 (채우면 삼지창 자세 · 놓으면 던짐)");
    private static final Patch.Val AFTER_MS = Patch.ofInt(51, "right hold throw", "after_ms", 2500, "놓거나 던지거나 취소하면 후딜 2.5초");
    private static final Patch.Val SPEAR_RATIO = Patch.of(51, "right hold throw", "spear_ratio", 2.0, "SPEAR_RATIO");
    private static final Patch.Val SPEAR_KNOCKBACK = Patch.of(51, "right hold throw", "spear_knockback", 14.0, "SPEAR_KNOCKBACK");
    private static final Patch.Val SPEAR_SPEED = Patch.of(51, "right hold throw", "spear_speed", 40.0 / 20.0, "블록/틱");
    private static final Patch.Val SPEAR_GRAVITY = Patch.of(51, "right hold throw", "spear_gravity", 2.0 / (15.0 * 15.0), "30m(15틱)에 1블록 떨어지도록");
    private static final Patch.Val SPEAR_LIFE_MS = Patch.ofInt(51, "right hold throw", "spear_life_ms", 60_000, "60초 지나면 회수 (2026-12-12 : 30 → 60초)");
    private static final Patch.Val PICKUP_RANGE = Patch.of(51, "right hold throw", "pickup_range", 3.0, "창 3m 안으로 오면 회수 (2026-12-12 : 2 → 3m)");
    private static final Patch.Val HOP_COOLDOWN = Patch.of(51, "sit F", "hop_cooldown", 120, "HOP_COOLDOWN");
    private static final Patch.Val HOP_MAX_TICKS = Patch.ofInt(51, "sit F", "hop_max_ticks", 100, "5초 (2026-12-12 : 30 → 5초)");
    private static final Patch.Val HOP_RANGE_BASE = Patch.of(51, "sit F", "hop_range_base", 40, "시전 자리에서 40m");
    private static final Patch.Val HOP_RANGE_AP = Patch.of(51, "sit F", "hop_range_ap", 6, "+ 마법 6당 1m");
    private static final Patch.Val HOP_SPEED_BONUS = Patch.of(51, "sit F", "hop_speed_bonus", 1.5, "이동속도 +150%");
    private static final Patch.Val HOP_STEP_HEIGHT = Patch.of(51, "sit F", "hop_step_height", 3.0, "3칸까지는 그냥 걸어서 올라감");
    private static final Patch.Val WALL_SHOW_DIST = Patch.of(51, "sit F", "wall_show_dist", 8, "경계까지 이만큼 가까워지면 흰 이펙트 — 임의로 정한 값");
    private static final Patch.Val HOP_GLOW_BASE = Patch.of(51, "sit F", "hop_glow_base", 6, "등장 발광 범위 6m");
    private static final Patch.Val HOP_GLOW_AP = Patch.of(51, "sit F", "hop_glow_ap", 3, "+ 마법 3당 1m");
    private static final Patch.Val HOP_GLOW_TICKS = Patch.ofInt(51, "sit F", "hop_glow_ticks", 80, "발광 4초");
    private static final Patch.Val BODY_STAY_TICKS = Patch.ofInt(51, "sit F mannequin", "body_stay_ticks", 40, "마네킹 2초 뒤 물러남");
    private static final Patch.Val BODY_LEAVE_TICKS = Patch.ofInt(51, "sit F mannequin", "body_leave_ticks", 20, "물러나며 사라지는 시간 1초");
    private static final Patch.Val BODY_LEAVE_SPEED = Patch.of(51, "sit F mannequin", "body_leave_speed", 0.05, "물러나는 속도 (블록/틱) — 임의로 정한 값");
    private static final Patch.Val BODY_RATIO = Patch.of(51, "sit F mannequin", "body_ratio", 1.0, "마네킹 공격 = 내 공격력 100% — 임의로 정한 값");
    private static final Patch.Val BODY_HIT_MS = Patch.ofInt(51, "sit F mannequin", "body_hit_ms", 625, "때리는 간격 (검 기준, 내 공격속도 따라감) — 임의로 정한 값");
    private static final Patch.Val FOE_MEMORY_MS = Patch.ofInt(51, "sit F mannequin", "foe_memory_ms", 60_000, "60초 안에 때린 · 맞은 플레이어");
    private static final Patch.Val STEP_GAP_TICKS = Patch.ofInt(51, "sit F footprint", "step_gap_ticks", 8, "발자국 0.4초 간격");
    private static final Patch.Val STEP_LIFE_TICKS = Patch.ofInt(51, "sit F footprint", "step_life_ticks", 40, "발자국 2초");
    // ===== 여기까지 =====
    private static final float WARN_VOLUME = 2.0f;          // 약 30m 까지 들림
    private static final float SPEAR_SCALE = 1.0f;          // 실제 아이템 크기 그대로
    private static final float SPEAR_TILT_X = -90f;          // 창끝이 뒤를 보면 -90 으로
    private static final double STEP_MOVE = 0.15;            // 0.4초 동안 이만큼 넘게 움직이면 발자국 — 임의로 정한 값

    private static final Particle.DustOptions WALL = new Particle.DustOptions(Color.fromRGB(0xFFFFFF), 1.4f);
    private static final Particle.DustOptions RING = new Particle.DustOptions(Color.fromRGB(0xFFFFFF), 1.2f);
    private static final Particle.DustOptions STEP = new Particle.DustOptions(Color.fromRGB(0xC01818), 1.1f);

    /** 삼지창 자세 (26.x 이름 TRIDENT, 예전 이름 SPEAR) */
    private static final ItemUseAnimation TRIDENT_POSE = tridentPose();

    private static ItemUseAnimation tridentPose() {
        for (String n : new String[]{"TRIDENT", "SPEAR"}) {
            try {
                return ItemUseAnimation.valueOf(n);
            } catch (IllegalArgumentException ignored) {
            }
        }
        return ItemUseAnimation.BOW;
    }

    private static final class Spear {
        WaterShot water;
        UUID owner;
        World world;
        ItemDisplay display;
        Vector pos, vel;
        double damage;
        long thrownAt;
        boolean stuck;
        LivingEntity host;
        UUID hitId;                 // 창에 맞은 대상 (죽어도 남음)
        Vector hostOffset;
        AbilityUtil.Pierce pierce;  // 관통 인챈트
    }

    private static final class Hop {
        Mannequin body;
        float bodyYaw;
        long bodyNextHit;
        Location origin;
        Location lastInside;
        double range;
        int ticks;
        PotionEffect prevInvis;
        final Set<UUID> hidden = new HashSet<>();
        final Map<UUID, Vector> lastPos = new HashMap<>();
        Block aim;                  // 조준한 문 · 상자 (아래 칸)
        final List<BlockDisplay> marks = new ArrayList<>();
        final Set<UUID> markIds = new HashSet<>();
        BukkitRunnable task;
    }

    private static final class Step {
        World world;
        double x, y, z;
        int left;
    }

    private static final class State {
        long chargeStart;           // 0 = 준비 안 함
        int chargeSlot;
        boolean warned;
        boolean posed;              // 들고 있는 검에 삼지창 자세를 붙였음
        boolean waitRelease;        // F 로 취소한 뒤 우클릭을 놓을 때까지 다시 준비 X
        long lockUntil;
        boolean spearHitting;
        Spear spear;
        Hop hop;
        final Map<UUID, Long> foes = new HashMap<>();   // 플레이어 → 마지막으로 서로 때린 시각
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final List<Step> steps = new ArrayList<>();
    private boolean forwarding = false;
    private final NamespacedKey hopKey;
    private final NamespacedKey poseKey;

    public Ability51_Jason(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.hopKey = new NamespacedKey(plugin, "jason_hop");
        this.poseKey = new NamespacedKey(plugin, "jason_pose");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickCharges();
                tickSpears();
                tickSteps();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 51;
    }

    @Override
    public String name() {
        return "제이슨";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    // =========================================================================
    // 검 재료 → 창
    // =========================================================================

    /** 검 재료와 같은 창 (나무검 → 나무창 … 네더라이트검 → 네더라이트창) */
    private static ItemStack spearFor(ItemStack sword) {
        String name = sword.getType().name();
        String spear;
        if (name.startsWith("WOODEN")) spear = "WOODEN_SPEAR";
        else if (name.startsWith("STONE")) spear = "STONE_SPEAR";
        else if (name.startsWith("COPPER")) spear = "COPPER_SPEAR";
        else if (name.startsWith("IRON")) spear = "IRON_SPEAR";
        else if (name.startsWith("GOLDEN")) spear = "GOLDEN_SPEAR";
        else if (name.startsWith("DIAMOND")) spear = "DIAMOND_SPEAR";
        else if (name.startsWith("NETHERITE")) spear = "NETHERITE_SPEAR";
        else spear = "IRON_SPEAR";
        Material m = Material.matchMaterial(spear);
        return new ItemStack(m != null ? m : Material.TRIDENT);
    }

    // =========================================================================
    // 투척 : 준비 (매 틱) · 삼지창 자세 · 놓으면 던짐
    // =========================================================================

    private void tickCharges() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Player p = plugin.getServer().getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null || !owns(p) || p.isDead()) {
                s.chargeStart = 0;
                continue;
            }
            AbilityManager m = plugin.getAbilityManager();
            boolean sword = AbilityUtil.isSword(AbilityUtil.mainHand(p));
            // 삼지창 자세 중에는 우클릭 반복이 안 오므로 '손을 든 상태' 로도 꾹 누름을 봄
            boolean holding = m.isHoldingRightClick(p) || (p.isHandRaised() && p.getHandRaised() == EquipmentSlot.HAND);   // 왼손 방패는 X
            if (!holding) s.waitRelease = false;
            if (s.chargeStart != 0 && (!sword || p.getInventory().getHeldItemSlot() != s.chargeSlot || s.hop != null)) {
                cancelCharge(p, s, holding);                // 칸을 바꿈 · 검이 아님 = 던지지 않고 취소
                continue;
            }
            boolean can = s.hop == null && s.spear == null && now >= s.lockUntil && sword && !s.waitRelease;
            if (can && holding) {
                if (s.chargeStart == 0) {
                    s.chargeStart = now;
                    s.chargeSlot = p.getInventory().getHeldItemSlot();
                    s.warned = false;
                }
                if (p.isSprinting()) p.setSprinting(false);  // 준비 중 달리기 불가
                if (!s.warned && now - s.chargeStart >= CHARGE_TICKS.i() * 50L) {
                    s.warned = true;
                    p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, WARN_VOLUME, 0.7f);
                    applyPose(p, s);                         // 1초 → 삼지창 들기 자세 (다음 우클릭 반복 때 클라이언트가 '사용' 시작)
                }
                m.showActionBar(p);
            } else if (s.chargeStart != 0) {
                boolean charged = now - s.chargeStart >= CHARGE_TICKS.i() * 50L;
                if (charged && s.spear == null && s.hop == null) {
                    throwSpear(p, s);                        // 1초 이상 준비하고 놓음 = 던짐
                } else {
                    s.chargeStart = 0;                      // 1초 전에 놓음 → 후딜 2.5초
                    if (s.spear == null) s.lockUntil = now + AFTER_MS.l();
                    endPose(p, s);
                }
                m.showActionBar(p);
            }
        }
    }

    /** 준비 취소 (F · 칸 바꿈) : 던지지 않고 후딜. 아직 누르고 있으면 놓을 때까지 다시 준비하지 않음 */
    private void cancelCharge(Player p, State s, boolean stillHolding) {
        if (s.chargeStart == 0) return;
        s.chargeStart = 0;
        s.waitRelease = stillHolding;
        if (s.spear == null) s.lockUntil = Math.max(s.lockUntil, System.currentTimeMillis() + AFTER_MS.l());
        endPose(p, s);
        p.playSound(p.getLocation(), Sound.ITEM_TRIDENT_RETURN, 0.6f, 0.6f);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 들고 있는 검에 '쓰는 동안 삼지창 자세' 를 잠깐 붙임 (표시용 PDC, 끝나면 되돌림) */
    private void applyPose(Player p, State s) {
        ItemStack it = p.getInventory().getItem(s.chargeSlot);
        if (it == null || !AbilityUtil.isSword(it) || it.hasData(DataComponentTypes.CONSUMABLE)) return;
        it.editMeta(meta -> meta.getPersistentDataContainer().set(poseKey, PersistentDataType.BYTE, (byte) 1));
        var use = io.papermc.paper.datacomponent.item.Consumable.consumable()
                .consumeSeconds(3600f)
                .animation(TRIDENT_POSE)
                .hasConsumeParticles(false);
        org.bukkit.Sound silent = org.bukkit.Registry.SOUND_EVENT.get(NamespacedKey.minecraft("intentionally_empty"));
        if (silent != null) use.sound(silent);
        it.setData(DataComponentTypes.CONSUMABLE, use.build());
        p.getInventory().setItem(s.chargeSlot, it);
        s.posed = true;
    }

    /** 삼지창 자세 끝 : 붙였던 것을 모두 되돌림 (칸을 옮겼어도 가방 전체에서 찾음) */
    private void endPose(Player p, State s) {
        if (!s.posed) return;
        s.posed = false;
        if (p.hasActiveItem()) p.clearActiveItem();
        ItemStack[] all = p.getInventory().getContents();
        for (int i = 0; i < all.length; i++) {
            if (unpose(all[i])) p.getInventory().setItem(i, all[i]);
        }
        ItemStack cursor = p.getItemOnCursor();
        if (unpose(cursor)) p.setItemOnCursor(cursor);
    }

    /** 삼지창 자세 표시가 붙은 아이템이면 되돌리고 true */
    private boolean unpose(ItemStack it) {
        if (it == null || it.getType().isAir() || !it.hasItemMeta()) return false;
        if (!it.getItemMeta().getPersistentDataContainer().has(poseKey, PersistentDataType.BYTE)) return false;
        it.resetData(DataComponentTypes.CONSUMABLE);
        it.editMeta(meta -> meta.getPersistentDataContainer().remove(poseKey));
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onSprint(PlayerToggleSprintEvent event) {
        if (!event.isSprinting()) return;
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null && s.chargeStart != 0) event.setCancelled(true);
    }

    /** 자세 중에 Q 로 버린 검도 되돌림 */
    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Item drop = event.getItemDrop();
        ItemStack it = drop.getItemStack();
        if (unpose(it)) drop.setItemStack(it);
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return false;
        if (s.hop != null) {                                // 깜짝폴짝 중 좌클릭 = 표시된 곳으로 순간이동
            hopToMark(player, s);
            return true;
        }
        return false;
    }

    // =========================================================================
    // 창 던지기 · 날아가기 · 회수
    // =========================================================================

    private void throwSpear(Player p, State s) {
        AbilityUtil.useWear(p, null);
        s.chargeStart = 0;
        s.lockUntil = System.currentTimeMillis() + AFTER_MS.l();
        ItemStack item = spearFor(AbilityUtil.mainHand(p));
        endPose(p, s);
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        Spear sp = new Spear();
        sp.owner = p.getUniqueId();
        sp.world = w;
        sp.pos = eye.toVector().add(dir.clone().multiply(0.6));
        double af = AbilityUtil.arcSlow(p);   // 곡사 = 공격속도 (2026-12-01)
        AbilityUtil.setArc(sp, af);
        sp.vel = dir.clone().multiply(SPEAR_SPEED.d() / af);
        double lifeTicks = SPEAR_LIFE_MS.l() / 50.0;
        sp.water = new WaterShot(lifeTicks * (sp.vel.length() + SPEAR_GRAVITY.d() * af * lifeTicks / 2));
        sp.damage = StatBridge.getAttackDamage(p) * SPEAR_RATIO.d();
        sp.thrownAt = System.currentTimeMillis();
        sp.pierce = new AbilityUtil.Pierce(p);
        Location at = sp.pos.toLocation(w);
        at.setDirection(sp.vel);
        sp.display = w.spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(item);
            // 💡 실제로 들었을 때와 같은 3D 창 모델(NONE)을 씀.
            //    칼 회전값(T)을 그대로 쓰면 창이 위(+Y)로 섰음 → 그 앞에 X 축 90도를 더해 위(+Y)를 앞(+Z)으로 눕힘
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            // 날 끝이 앞(+Z)으로 (검증된 칼 회전값) → 날아가는 방향(위아래 포함)을 바라봄
            d.setTransformation(new Transformation(new Vector3f(),
                    new Quaternionf().rotateX((float) Math.toRadians(SPEAR_TILT_X))
                            .rotateY((float) Math.toRadians(-90)).rotateZ((float) Math.toRadians(-135)),
                    new Vector3f(SPEAR_SCALE, SPEAR_SCALE, SPEAR_SCALE), new Quaternionf()));
        });
        s.spear = sp;
        if (AbilityUtil.multishot(p)) for (Vector d : AbilityUtil.multiDirs(dir)) extraSpear(p, item, d, sp.damage);   // 다중 발사 : 창 3개 (추가 2개 회수 X)
        p.swingMainHand();
        w.playSound(eye, Sound.ITEM_TRIDENT_THROW, 1.0f, 0.8f);
        w.playSound(eye, Sound.ENTITY_BREEZE_WIND_BURST, 0.8f, 1.4f);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 다중 발사 추가 창 : 처음 맞은 대상 · 블록에서 사라짐 (회수 · 다시 때림 X) */
    private void extraSpear(Player p, ItemStack item, Vector dir, double damage) {
        World w = p.getWorld();
        double af = AbilityUtil.arcSlow(p);
        Vector[] pos = {p.getEyeLocation().toVector().add(dir.clone().multiply(0.6))};
        Vector vel = dir.clone().multiply(SPEAR_SPEED.d() / af);
        double lifeTicks = SPEAR_LIFE_MS.l() / 50.0;
        WaterShot water = new WaterShot(lifeTicks * (vel.length() + SPEAR_GRAVITY.d() * af * lifeTicks / 2));
        AbilityUtil.Pierce pierce = new AbilityUtil.Pierce(p);
        Location at0 = pos[0].toLocation(w);
        at0.setDirection(vel);
        ItemDisplay disp = w.spawn(at0, ItemDisplay.class, d -> {
            d.setItemStack(item);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setTransformation(new Transformation(new Vector3f(),
                    new Quaternionf().rotateX((float) Math.toRadians(SPEAR_TILT_X))
                            .rotateY((float) Math.toRadians(-90)).rotateZ((float) Math.toRadians(-135)),
                    new Vector3f(SPEAR_SCALE, SPEAR_SCALE, SPEAR_SCALE), new Quaternionf()));
        });
        UUID ownerId = p.getUniqueId();
        new org.bukkit.scheduler.BukkitRunnable() {
            int ticks = 0;
            @Override
            public void run() {
                Player owner = plugin.getServer().getPlayer(ownerId);
                if (owner == null || !disp.isValid() || ++ticks > lifeTicks) {
                    disp.remove();
                    cancel();
                    return;
                }
                Vector move = vel.clone().multiply(water.speed());
                RayTraceResult hit = w.rayTrace(pos[0].toLocation(w), vel.clone().normalize(), move.length(),
                        FluidCollisionMode.NEVER, true, 0.3, e -> AbilityUtil.canHit(ownerId, e) && pierce.fresh(e));
                Vector next = hit != null ? hit.getHitPosition() : pos[0].clone().add(move);
                if (!water.advance(w, pos[0], next)) {
                    disp.remove();
                    cancel();
                    return;
                }
                if (hit != null) {
                    if (hit.getHitEntity() instanceof LivingEntity le) {
                        le.setNoDamageTicks(0);
                        AbilityUtil.abilityDamage(le, damage * water.damage() * pierce.mult(), owner, AbilityUtil.Kind.PROJECTILE, pos[0].clone());
                        w.playSound(next.toLocation(w), Sound.ITEM_TRIDENT_HIT, 1.0f, 0.9f);
                        if (pierce.after(le)) {
                            pos[0] = next;
                            return;
                        }
                    }
                    w.spawnParticle(Particle.END_ROD, next.toLocation(w), 6, 0.2, 0.2, 0.2, 0.02);
                    disp.remove();
                    cancel();
                    return;
                }
                pos[0] = next;
                vel.setY(vel.getY() - SPEAR_GRAVITY.d() * af);
                w.spawnParticle(Particle.END_ROD, next.getX(), next.getY(), next.getZ(), 1, 0, 0, 0, 0);
                Location at = next.toLocation(w);
                at.setDirection(vel);
                disp.teleport(at);
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void tickSpears() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            State s = en.getValue();
            Spear sp = s.spear;
            if (sp == null) continue;
            Player owner = plugin.getServer().getPlayer(sp.owner);
            if (sp.display == null || !sp.display.isValid() || now - sp.thrownAt >= SPEAR_LIFE_MS.l()) {
                recover(s, owner);
                continue;
            }
            if (!sp.stuck) {
                Vector move = sp.vel.clone().multiply(sp.water.speed());
                double step = move.length();
                RayTraceResult hit = sp.world.rayTrace(sp.pos.toLocation(sp.world), sp.vel.clone().normalize(), step,
                        FluidCollisionMode.NEVER, true, 0.3,
                        e -> AbilityUtil.canHit(sp.owner, e) && sp.pierce.fresh(e));
                Vector next = hit != null ? hit.getHitPosition() : sp.pos.clone().add(move);
                if (!sp.water.advance(sp.world, sp.pos, next)) {
                    recover(s, owner);
                    continue;
                }
                if (hit != null) {
                    sp.pos = next;
                    sp.stuck = true;
                    if (hit.getHitEntity() instanceof LivingEntity le) {
                        sp.host = le;
                        sp.hitId = le.getUniqueId();
                        sp.hostOffset = sp.pos.clone().subtract(le.getLocation().toVector());
                        if (owner != null) {
                            le.setNoDamageTicks(0);
                            s.spearHitting = true;           // 창 자체의 피해는 '다시 때림' 이 아님
                            try {
                                AbilityUtil.abilityDamage(le, sp.damage * sp.water.damage() * sp.pierce.mult(), owner, AbilityUtil.Kind.PROJECTILE, next.clone().subtract(move));
                            } finally {
                                s.spearHitting = false;
                            }
                            Vector kb = AbilityUtil.knockback(sp.vel, SPEAR_KNOCKBACK.d(), 0.45);
                            plugin.getServer().getScheduler().runTask(plugin, () -> {
                                if (le.isValid() && !le.isDead()) Cc.push(le, Cc.Type.KNOCKBACK, kb);
                            });
                        }
                        sp.world.playSound(sp.pos.toLocation(sp.world), Sound.ITEM_TRIDENT_HIT, 1.0f, 0.9f);
                        if (owner != null && s.spear == sp && sp.pierce.after(le)) {   // 관통 : 꽂히지 않고 계속 날아감
                            sp.stuck = false;
                            sp.host = null;
                            continue;
                        }
                    } else {
                        sp.world.playSound(sp.pos.toLocation(sp.world), Sound.ITEM_TRIDENT_HIT_GROUND, 1.0f, 0.9f);
                    }
                    if (s.spear != sp) continue;             // 맞은 대상이 죽어서 바로 회수됨
                } else {
                    sp.pos = next;
                    sp.vel.setY(sp.vel.getY() - SPEAR_GRAVITY.d() * AbilityUtil.arcOf(sp));
                    // 지나간 자리에 흰 별 + 바람 소리
                    sp.world.spawnParticle(Particle.END_ROD, sp.pos.getX(), sp.pos.getY(), sp.pos.getZ(), 1, 0, 0, 0, 0);
                    sp.world.spawnParticle(Particle.FIREWORK, sp.pos.getX(), sp.pos.getY(), sp.pos.getZ(), 1, 0.05, 0.05, 0.05, 0);
                    if ((now - sp.thrownAt) / 50 % 4 == 0) {
                        sp.world.playSound(sp.pos.toLocation(sp.world), Sound.ENTITY_BREEZE_IDLE_AIR, 0.8f, 1.6f);
                    }
                }
            }
            if (sp.stuck && sp.host != null) {
                if (sp.host.isValid() && !sp.host.isDead()) sp.pos = sp.host.getLocation().toVector().add(sp.hostOffset);
                else sp.host = null;                         // 꽂힌 대상이 죽으면 그 자리에 떨어진 창
            }
            Location at = sp.pos.toLocation(sp.world);
            at.setDirection(sp.vel);
            sp.display.teleport(at);

            // 창이 있는 곳 (박힌 자리 · 꽂힌 대상) 3m 안으로 오면 회수
            if (sp.stuck && owner != null && owner.getWorld().equals(sp.world)
                    && AbilityUtil.distanceToBody(sp.pos, owner) <= PICKUP_RANGE.d()) {
                recover(s, owner);
            }
        }
    }

    private void recover(State s, Player owner) {
        Spear sp = s.spear;
        s.spear = null;
        if (sp == null) return;
        if (sp.display != null && sp.display.isValid()) {
            sp.world.spawnParticle(Particle.END_ROD, sp.display.getLocation(), 6, 0.2, 0.2, 0.2, 0.02);
            sp.display.remove();
        }
        if (owner != null) {
            owner.playSound(owner.getLocation(), Sound.ITEM_TRIDENT_RETURN, 0.8f, 1.2f);
            plugin.getAbilityManager().showActionBar(owner);
        }
    }

    private static Entity attacker(Entity damager) {
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) return shooter;
        return damager;
    }

    /** 창에 맞은 대상을 내가 다시 때리면 회수 + 서로 때린 플레이어 기억 (마네킹 공격 대상) */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHitMonitor(EntityDamageByEntityEvent event) {
        Entity from = attacker(event.getDamager());
        Entity to = event.getEntity();
        long now = System.currentTimeMillis();
        if (from instanceof Player a) {
            State s = states.get(a.getUniqueId());
            if (s != null) {
                if (to instanceof Player b && b != a) s.foes.put(b.getUniqueId(), now);
                if (s.spear != null && s.spear.hitId != null && !s.spearHitting && to.getUniqueId().equals(s.spear.hitId)) recover(s, a);
            }
        }
        if (to instanceof Player b && from instanceof Player a && a != b) {
            State s = states.get(b.getUniqueId());
            if (s != null) s.foes.put(a.getUniqueId(), now);
        }
    }

    /** 아무 방법으로든 대상을 처치하면 회수 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null) return;
        State s = states.get(killer.getUniqueId());
        if (s != null && s.spear != null) recover(s, killer);
    }

    // =========================================================================
    // 앉기 + F : 깜짝폴짝
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.chargeStart != 0) {              // 준비 중 F = 취소 (2026-12-12 사용자)
            cancelCharge(player, s, true);
            return true;
        }
        if (!AbilityUtil.isUtilCombo(player)) return false;
        s = state(player);
        if (s.hop != null) return true;
        if (!manager.isReady(player, Cool.AC)) return true;
        startHop(player, s);
        return true;
    }

    private void startHop(Player p, State s) {
        if (s.spear != null) recover(s, p);                  // 두 번째 능력 사용 = 창 회수
        if (s.chargeStart != 0) cancelCharge(p, s, false);
        Hop h = new Hop();
        h.origin = p.getLocation();
        h.lastInside = h.origin.clone();
        h.range = HOP_RANGE_BASE.d() + Math.floor(StatBridge.getMagic(p) / HOP_RANGE_AP.d());
        h.body = AbilityUtil.spawnClone(p);                  // 갑옷·아이템 그대로
        h.body.setInvulnerable(false);                       // 맞아야 피해를 나에게 넘길 수 있음 (실제 피해는 취소)
        h.bodyYaw = h.origin.getYaw();
        AttributeInstance pMax = p.getAttribute(Attribute.MAX_HEALTH);
        AttributeInstance mMax = h.body.getAttribute(Attribute.MAX_HEALTH);
        if (pMax != null && mMax != null) {
            mMax.setBaseValue(pMax.getValue());
            h.body.setHealth(Math.min(pMax.getValue(), p.getHealth()));
        }
        h.prevInvis = p.getPotionEffect(PotionEffectType.INVISIBILITY);
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        hideArmor(p);
        addMod(p, Attribute.MOVEMENT_SPEED, HOP_SPEED_BONUS.d(), AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        AttributeInstance step = p.getAttribute(Attribute.STEP_HEIGHT);
        if (step != null) addMod(p, Attribute.STEP_HEIGHT, HOP_STEP_HEIGHT.d() - step.getBaseValue(), AttributeModifier.Operation.ADD_NUMBER);
        s.hop = h;
        s.chargeStart = 0;
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.0f, 1.2f);
        dropAggro(p);
        hideOthers(p, h);
        UUID uuid = p.getUniqueId();
        h.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || s.hop != h) {
                    cancel();
                    if (q != null && s.hop == h) endHop(q, s, null, false);
                    return;
                }
                h.ticks++;
                if (!q.getWorld().equals(h.origin.getWorld())) {
                    cancel();
                    endHop(q, s, h.origin.clone(), false);
                    return;
                }
                if (h.ticks >= HOP_MAX_TICKS.i()) {          // 5초 안에 고르지 못함 → 시전 자리로
                    cancel();
                    endHop(q, s, h.origin.clone(), false);
                    return;
                }
                keepInside(q, h);
                tickBody(q, h);
                if (h.ticks % 2 == 0) updateMark(q, h);
                if (h.ticks % STEP_GAP_TICKS.i() == 0) sampleSteps(q, h);
                if (h.ticks % 10 == 0) {
                    hideOthers(q, h);
                    dropAggro(q);
                }
                if (h.ticks % 5 == 0) hideArmor(q);
                if (h.ticks % 4 == 0) drawWall(q, h);
                plugin.getAbilityManager().showActionBar(q);
            }
        };
        h.task.runTaskTimer(plugin, 1L, 1L);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 내 마네킹 · 내 표시를 뺀 주변 엔티티를 나에게서 숨김 */
    private void hideOthers(Player p, Hop h) {
        for (Entity e : p.getWorld().getNearbyEntities(p.getLocation(), 128, 128, 128)) {
            if (e == p || e == h.body || h.markIds.contains(e.getUniqueId()) || h.hidden.contains(e.getUniqueId())) continue;
            p.hideEntity(plugin, e);
            h.hidden.add(e.getUniqueId());
        }
    }

    /** 나를 노리던 몹은 놓침 (깜짝폴짝 중에는 새로 노리지도 않음 — onTarget) */
    private static void dropAggro(Player p) {
        for (Entity e : p.getWorld().getNearbyEntities(p.getLocation(), 64, 64, 64)) {
            if (e instanceof Mob mob && mob.getTarget() == p) mob.setTarget(null);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (!(event.getTarget() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.hop != null) event.setCancelled(true);
    }

    /** 시전 자리에서 범위 밖으로 못 나감 → 마지막으로 안에 있던 자리로 */
    private static void keepInside(Player p, Hop h) {
        Location me = p.getLocation();
        double dx = me.getX() - h.origin.getX(), dz = me.getZ() - h.origin.getZ();
        if (Math.sqrt(dx * dx + dz * dz) <= h.range) {
            h.lastInside = me.clone();
            return;
        }
        Location back = h.lastInside.clone();
        back.setYaw(me.getYaw());
        back.setPitch(me.getPitch());
        p.teleport(back);
        p.setVelocity(new Vector(0, Math.min(0, p.getVelocity().getY()), 0));
    }

    /** 경계에 가까워지면 내 앞쪽 경계에 흰 파티클 벽 (나에게만) */
    private static void drawWall(Player p, Hop h) {
        Location c = h.origin;
        Location me = p.getLocation();
        double dx = me.getX() - c.getX(), dz = me.getZ() - c.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        double r = h.range;
        if (dist < r - WALL_SHOW_DIST.d()) return;
        double base = Math.atan2(dz, dx);
        double span = 12.0 / r;                              // 내 양옆 약 12m 폭
        for (double a = base - span; a <= base + span; a += 0.7 / r) {
            double x = c.getX() + Math.cos(a) * r, z = c.getZ() + Math.sin(a) * r;
            for (double y = me.getY() - 1; y <= me.getY() + 4; y += 1.0) {
                p.spawnParticle(Particle.DUST, x, y, z, 1, 0.15, 0.15, 0.15, 0, WALL);
            }
        }
    }

    // ----- 마네킹 : 2초 동안 때리고, 1초 동안 뒤로 물러나며 사라짐 -----

    private void tickBody(Player owner, Hop h) {
        Mannequin b = h.body;
        if (b == null) return;
        if (!b.isValid()) {
            h.body = null;
            return;
        }
        int stay = BODY_STAY_TICKS.i();
        if (h.ticks >= stay + BODY_LEAVE_TICKS.i()) {
            b.getWorld().spawnParticle(Particle.POOF, b.getLocation().add(0, 1, 0), 10, 0.3, 0.6, 0.3, 0.01);
            b.remove();
            h.body = null;
            return;
        }
        if (h.ticks > stay) {                                // 바라보는 쪽의 반대로 천천히
            double yaw = Math.toRadians(h.bodyYaw);
            Vector back = new Vector(Math.sin(yaw), 0, -Math.cos(yaw)).multiply(BODY_LEAVE_SPEED.d());
            Location to = b.getLocation().add(back);
            to.setYaw(h.bodyYaw);
            if (AbilityUtil.canFit(b.getWorld(), b.getBoundingBox(), back)) b.teleport(to);
        }
        long now = System.currentTimeMillis();
        if (now < h.bodyNextHit) return;
        LivingEntity target = bodyTarget(owner, h, b);
        if (target == null) return;
        h.bodyNextHit = now + AbilityUtil.attackInterval(owner, BODY_HIT_MS.l());
        Vector look = target.getLocation().toVector().subtract(b.getLocation().toVector());
        if (look.lengthSquared() > 1e-6) {
            Location face = b.getLocation().setDirection(look);
            h.bodyYaw = face.getYaw();
            b.setRotation(face.getYaw(), 0);
        }
        b.swingMainHand();
        forwarding = true;                                   // 깜짝폴짝 중 내 피해 막기를 이번만 통과
        try {
            target.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(target, StatBridge.getAttackDamage(owner) * BODY_RATIO.d(), owner);
        } finally {
            forwarding = false;
        }
    }

    /** 사정거리 (내 사정거리) 안 : 적대 몹 · 60초 안에 서로 때린 플레이어 중 가장 가까운 것 */
    private LivingEntity bodyTarget(Player owner, Hop h, Mannequin b) {
        State s = states.get(owner.getUniqueId());
        AttributeInstance reachAttr = owner.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        double reach = reachAttr != null ? reachAttr.getValue() : 3.0;
        Vector eye = b.getEyeLocation().toVector();
        long now = System.currentTimeMillis();
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity e : b.getWorld().getNearbyLivingEntities(b.getLocation(), reach + 2)) {
            if (e == owner || e == b || !AbilityUtil.canHit(owner, e)) continue;
            boolean foe;
            if (e instanceof Player pl) {
                Long t = s == null ? null : s.foes.get(pl.getUniqueId());
                foe = t != null && now - t <= FOE_MEMORY_MS.l();
            } else {
                foe = e instanceof Enemy;
            }
            if (!foe) continue;
            double d = AbilityUtil.distanceToBody(eye, e);
            if (d <= reach && d < bestD) {
                bestD = d;
                best = e;
            }
        }
        return best;
    }

    // ----- 조준한 문 · 상자 표시 (벽 너머, 나에게만) -----

    private static final Set<Material> MARKABLE = Set.of(Material.CHEST, Material.TRAPPED_CHEST, Material.CRAFTING_TABLE,
            Material.BARREL, Material.ENDER_CHEST, Material.FURNACE, Material.BLAST_FURNACE, Material.SMOKER);

    private static boolean isMarkable(Material m) {
        if (Tag.DOORS.isTagged(m) || Tag.TRAPDOORS.isTagged(m)) return true;
        String n = m.name();
        if (n.endsWith("COPPER_CHEST")) return true;
        return MARKABLE.contains(m);
    }

    /** 시선 위 (벽 무시) 에서 처음 만나는 문 · 상자 등. 시전 자리에서 범위 안만 */
    private Block findMark(Player p, Hop h) {
        Location eye = p.getEyeLocation();
        World w = p.getWorld();
        int max = (int) Math.ceil(h.range * 2);
        BlockIterator it = new BlockIterator(w, eye.toVector(), eye.getDirection(), 0, max);
        while (it.hasNext()) {
            Block b = it.next();
            if (!w.isChunkLoaded(b.getX() >> 4, b.getZ() >> 4)) return null;
            if (!isMarkable(b.getType())) continue;
            if (b.getLocation().add(0.5, 0.5, 0.5).distance(h.origin) > h.range) continue;
            if (b.getBlockData() instanceof Bisected bi && Tag.DOORS.isTagged(b.getType()) && bi.getHalf() == Bisected.Half.TOP) {
                b = b.getRelative(0, -1, 0);                // 문은 아래 칸 기준
            }
            return b;
        }
        return null;
    }

    private void updateMark(Player p, Hop h) {
        Block b = findMark(p, h);
        if (b == null ? h.aim == null : b.equals(h.aim)) return;
        clearMarks(h);
        h.aim = b;
        if (b == null) return;
        List<Block> show = new ArrayList<>();
        show.add(b);
        if (Tag.DOORS.isTagged(b.getType())) {
            Block up = b.getRelative(0, 1, 0);
            if (Tag.DOORS.isTagged(up.getType())) show.add(up);
        }
        for (Block x : show) {
            BlockDisplay d = x.getWorld().spawn(x.getLocation().add(-0.005, -0.005, -0.005), BlockDisplay.class, bd -> {
                bd.setBlock(x.getBlockData());
                bd.setVisibleByDefault(false);
                bd.setPersistent(false);
                bd.setGlowing(true);
                bd.setGlowColorOverride(Color.WHITE);
                bd.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                        new Vector3f(1.01f, 1.01f, 1.01f), new Quaternionf()));
            });
            h.marks.add(d);
            h.markIds.add(d.getUniqueId());
            p.showEntity(plugin, d);
        }
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.4f, 1.8f);
    }

    private static void clearMarks(Hop h) {
        for (BlockDisplay d : h.marks) if (d.isValid()) d.remove();
        h.marks.clear();
        h.markIds.clear();
        h.aim = null;
    }

    /** 좌클릭 : 표시된 문 · 상자 앞으로 순간이동하며 끝 */
    private void hopToMark(Player p, State s) {
        Hop h = s.hop;
        Block b = findMark(p, h);
        if (b == null) b = h.aim;
        if (b == null) {
            plugin.getAbilityManager().flashError(p, "조준한 곳에 문 · 상자가 없습니다");
            return;
        }
        // 내 쪽 면 → 나머지 면 순서로 몸이 들어가는 자리
        Location center = b.getLocation().add(0.5, 0, 0.5);
        Vector toMe = p.getLocation().toVector().subtract(center.toVector()).setY(0);
        List<Vector> sides = new ArrayList<>();
        Vector first = Math.abs(toMe.getX()) >= Math.abs(toMe.getZ())
                ? new Vector(Math.signum(toMe.getX()) == 0 ? 1 : Math.signum(toMe.getX()), 0, 0)
                : new Vector(0, 0, Math.signum(toMe.getZ()) == 0 ? 1 : Math.signum(toMe.getZ()));
        sides.add(first);
        sides.add(new Vector(first.getZ(), 0, first.getX()));
        sides.add(new Vector(-first.getZ(), 0, -first.getX()));
        sides.add(first.clone().multiply(-1));
        Location spot = null;
        for (Vector side : sides) {
            spot = fitSpot(p, center.clone().add(side.clone().multiply(0.9)));
            if (spot != null) break;
        }
        if (spot == null) {
            plugin.getAbilityManager().flashError(p, "그 앞에 설 자리가 없습니다");
            return;
        }
        if (h.task != null) h.task.cancel();
        endHop(p, s, spot, true);
    }

    /** 우클릭 = 취소하고 시전 자리로 (문 · 상자를 열지 않음) */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onHopRightClick(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || s.hop == null) return;
        event.setCancelled(true);
        if (s.hop.ticks < 5) return;                         // 시전 직후 남은 우클릭 반복은 무시
        endHop(p, s, s.hop.origin.clone(), false);
    }

    private static Location fitSpot(Player p, Location at) {
        World w = at.getWorld();
        Vector feet = p.getLocation().toVector();
        Location ground = AbilityUtil.groundBelow(at.clone().add(0, 0.5, 0), 3);
        Location base = ground != null ? ground : at;
        double[] ups = {0, 0.5, 1.0, -0.5};
        for (double up : ups) {
            Vector c = base.toVector().add(new Vector(0, up, 0));
            if (AbilityUtil.canFit(w, p.getBoundingBox(), c.clone().subtract(feet))) return c.toLocation(w);
        }
        for (double dx = -1; dx <= 1; dx += 0.5) {
            for (double dz = -1; dz <= 1; dz += 0.5) {
                for (double up : ups) {
                    Vector c = base.toVector().add(new Vector(dx, up, dz));
                    if (AbilityUtil.canFit(w, p.getBoundingBox(), c.clone().subtract(feet))) return c.toLocation(w);
                }
            }
        }
        return null;
    }

    /** 끝 : to 가 있으면 그 자리로 (pulse = 문 · 상자 순간이동 → 원 + 발광) */
    private void endHop(Player p, State s, Location to, boolean pulse) {
        Hop h = s.hop;
        if (h == null) return;
        s.hop = null;
        if (h.task != null) h.task.cancel();
        clearMarks(h);
        for (UUID id : h.hidden) {
            Entity e = plugin.getServer().getEntity(id);
            if (e != null) p.showEntity(plugin, e);
        }
        h.hidden.clear();
        if (h.body != null) h.body.remove();
        h.body = null;
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
        if (h.prevInvis != null) p.addPotionEffect(h.prevInvis);
        showArmor(p);
        removeMod(p, Attribute.MOVEMENT_SPEED);
        removeMod(p, Attribute.STEP_HEIGHT);
        if (to != null && !p.isDead()) {
            to.setYaw(p.getLocation().getYaw());
            to.setPitch(p.getLocation().getPitch());
            p.teleport(to);
            p.setFallDistance(0);
        }
        if (pulse) pulse(p);
        plugin.getAbilityManager().setCooldown(p, Cool.AC, HOP_COOLDOWN.d());
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 6m + 마법 3당 1m 원 이펙트 + 웅크리지 않은 엔티티 (AI 있는 것) 발광 4초 */
    private void pulse(Player p) {
        World w = p.getWorld();
        Location c = p.getLocation();
        double radius = HOP_GLOW_BASE.d() + Math.floor(StatBridge.getMagic(p) / HOP_GLOW_AP.d());
        w.playSound(c, Sound.ENTITY_EVOKER_CAST_SPELL, 1.0f, 1.4f);
        w.playSound(c, Sound.BLOCK_BELL_USE, 0.8f, 1.6f);
        for (LivingEntity e : w.getNearbyLivingEntities(c, radius)) {
            if (e == p || e.isDead() || !hasBrain(e)) continue;
            if (e.getLocation().distanceSquared(c) > radius * radius) continue;
            if (isSneaking(e)) continue;
            e.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, HOP_GLOW_TICKS.i(), 0, false, false, true));
        }
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                if (t++ >= 8) {
                    cancel();
                    return;
                }
                double r = radius * t / 8.0;
                AbilityUtil.ring(c, r, RING, (int) (16 + r * 8));
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** AI 가 있는 엔티티 (갑옷 거치대 · 마네킹 · AI 끈 몹 제외, 플레이어 포함) */
    private static boolean hasBrain(LivingEntity e) {
        if (e instanceof ArmorStand || e instanceof Mannequin) return false;
        if (e instanceof Player pl) return pl.getGameMode() != org.bukkit.GameMode.SPECTATOR;
        return e.hasAI();
    }

    private static boolean isSneaking(LivingEntity e) {
        if (e instanceof Player pl && pl.isSneaking()) return true;
        return e.getPose() == Pose.SNEAKING;
    }

    // ----- 빨간 발자국 (깜짝폴짝 동안, 모두에게 보임) -----

    private void sampleSteps(Player owner, Hop h) {
        World w = owner.getWorld();
        Set<UUID> seen = new HashSet<>();
        for (LivingEntity e : w.getNearbyLivingEntities(h.origin, h.range, h.range, h.range)) {
            if (e == owner || e == h.body || !hasBrain(e) || e.isDead()) continue;
            UUID id = e.getUniqueId();
            seen.add(id);
            Vector now = e.getLocation().toVector();
            Vector before = h.lastPos.put(id, now);
            if (before == null || isSneaking(e) || !e.isOnGround()) continue;
            double dx = now.getX() - before.getX(), dz = now.getZ() - before.getZ();
            if (dx * dx + dz * dz < STEP_MOVE * STEP_MOVE) continue;
            Step st = new Step();
            st.world = w;
            st.x = now.getX();
            st.y = now.getY() + 0.05;
            st.z = now.getZ();
            st.left = STEP_LIFE_TICKS.i();
            steps.add(st);
        }
        h.lastPos.keySet().retainAll(seen);
    }

    private void tickSteps() {
        Iterator<Step> it = steps.iterator();
        while (it.hasNext()) {
            Step st = it.next();
            if (st.left-- <= 0) {
                it.remove();
                continue;
            }
            if (st.left % 4 == 0) st.world.spawnParticle(Particle.DUST, st.x, st.y, st.z, 2, 0.12, 0, 0.12, 0, STEP);
        }
    }

    // =========================================================================
    // 깜짝폴짝 중 : 내가 때릴 수 없음 · 마네킹이 맞으면 나에게 · 죽으면 끝
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        Entity damager = attacker(event.getDamager());
        if (damager instanceof Player p) {
            State s = states.get(p.getUniqueId());
            if (s != null && s.hop != null && !forwarding) event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBodyDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Mannequin m)) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Hop h = en.getValue().hop;
            if (h == null || h.body != m) continue;
            event.setCancelled(true);
            if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                    || event.getCause() == EntityDamageEvent.DamageCause.SUFFOCATION) return;
            Player owner = plugin.getServer().getPlayer(en.getKey());
            if (owner == null) return;
            Entity source = null;
            if (event instanceof EntityDamageByEntityEvent by) source = attacker(by.getDamager());
            forwarding = true;
            try {
                owner.setNoDamageTicks(0);
                if (source != null && source != owner) owner.damage(event.getDamage(), source);
                else owner.damage(event.getDamage());
            } finally {
                forwarding = false;
            }
            m.playHurtAnimation(0);
            return;
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        State s = states.get(p.getUniqueId());
        for (ItemStack drop : event.getDrops()) unpose(drop);   // 자세 중에 죽어도 떨어진 검은 원래대로
        if (s == null) return;
        s.chargeStart = 0;
        endPose(p, s);
        if (s.hop != null) endHop(p, s, null, false);
    }

    private void addMod(Player p, Attribute attribute, double amount, AttributeModifier.Operation op) {
        removeMod(p, attribute);
        AttributeInstance inst = p.getAttribute(attribute);
        if (inst != null) inst.addModifier(new AttributeModifier(hopKey, amount, op));
    }

    private void removeMod(Player p, Attribute attribute) {
        AttributeInstance inst = p.getAttribute(attribute);
        if (inst == null) return;
        for (AttributeModifier mod : new ArrayList<>(inst.getModifiers())) {
            if (mod.getKey().equals(hopKey)) inst.removeModifier(mod);
        }
    }

    // =========================================================================
    // 갑옷 숨기기 (투명한 동안 다른 사람에게)
    // =========================================================================

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};

    private static void hideArmor(Player p) {
        Map<EquipmentSlot, ItemStack> air = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : SLOTS) air.put(slot, new ItemStack(Material.AIR));
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, air);
        }
    }

    private static void showArmor(Player p) {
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

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.hop != null || s.spear != null || s.chargeStart != 0 || s.lockUntil > System.currentTimeMillis()
                || manager.get(player, Cool.AC) > 0) {
            manager.showActionBar(player);
        }
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return null;
        long now = System.currentTimeMillis();
        List<String> parts = new ArrayList<>();
        NamedTextColor color = NamedTextColor.GRAY;
        if (s.hop != null) {
            parts.add("깜짝폴짝 " + String.format("%.1f", (HOP_MAX_TICKS.i() - s.hop.ticks) / 20.0) + "s  |  "
                    + (s.hop.aim != null ? "좌클릭: 표시된 곳으로" : "문 · 상자를 조준") + "  |  우클릭: 취소");
            color = NamedTextColor.WHITE;
        } else if (s.chargeStart != 0) {
            double held = (now - s.chargeStart) / 1000.0;
            parts.add(held >= CHARGE_TICKS.i() / 20.0 ? "투척 준비 완료  |  놓기: 던지기  |  F: 취소" : "투척 준비 " + String.format("%.1f", held) + "s");
            color = NamedTextColor.WHITE;
        }
        if (s.spear != null) {
            double left = Math.max(0, (SPEAR_LIFE_MS.l() - (now - s.spear.thrownAt)) / 1000.0);
            parts.add("창 회수 " + String.format("%.0f", left) + "s");
        } else if (s.lockUntil > now && s.chargeStart == 0) {
            parts.add("투척 " + String.format("%.1f", (s.lockUntil - now) / 1000.0) + "s");
        }
        double ac = manager.get(player, Cool.AC);
        if (ac > 0 && s.hop == null) parts.add("깜짝폴짝 " + Cool.format(ac) + "s");
        if (parts.isEmpty()) return null;
        return Component.text(String.join("  |  ", parts), color);
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s == null) return;
        Player p = plugin.getServer().getPlayer(uuid);
        if (p != null) endPose(p, s);
        if (s.hop != null) {
            if (p != null) endHop(p, s, s.hop.origin.clone(), false);
            else {
                if (s.hop.task != null) s.hop.task.cancel();
                if (s.hop.body != null) s.hop.body.remove();
                clearMarks(s.hop);
            }
        }
        if (s.spear != null && s.spear.display != null) s.spear.display.remove();
    }

    /** 나갈 때 : 진행 중인 것만 정리하고 투척 후딜 (lockUntil) 은 남김. 날아간 창이 있었으면 그 남은 시간만큼 후딜로 */
    @Override
    public void onQuit(UUID uuid) {
        State old = states.get(uuid);
        long now = System.currentTimeMillis();
        long lock = old == null ? 0 : old.lockUntil;
        if (old != null && old.spear != null) lock = Math.max(lock, old.spear.thrownAt + SPEAR_LIFE_MS.l());
        clear(uuid);
        if (lock > now) {
            State keep = new State();
            keep.lockUntil = lock;
            states.put(uuid, keep);
        }
    }

    /** 다시 들어오면 나가 있던 시간만큼 후딜을 미룸 */
    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.lockUntil > 0) s.lockUntil += offlineMs;
    }
}
