package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 50번 - 프레야
 *   패시브 - 중력 정조준 (슬롯 0번에서 가장 가까운 석궁 하나에만)
 *       장전 안 된 석궁을 들고 있으면 1.5초 뒤 장전 (장전 소리), 안 들고 있으면 마지막 사용 후 4초 뒤 장전 (화살 필요 없음).
 *       바닐라 발사는 막음.
 *       공격력 = 그 석궁의 화살당 피해 (낮은 값) 기준 (StatBridge.getBowAttack, 2026-12-03).
 *   [장전된 석궁 + 우클릭 꾹] 줌 : 이동속도 -70% (시야 약 1.5배 확대). 처음 1초 동안 중력이 느려짐
 *       (남는 중력 : 올라갈 때 1/6, 떨어질 때 1/12). 줌을 켠 뒤 1초 동안 낙하 피해 없음. 줌을 풀면 후딜 0.3초.
 *   [줌 중 좌클릭] 사격 : 석궁 장전이 풀리고 화살이 중력 없이 초당 25m + 마법 1당 1m 로 일직선. 줌 해제.
 *       지형·엔티티에 꽂힘 → 0.8초 동안 띵띵띵띵띵 → 1.5m 폭발.
 *       꽂힐 때 공격력 40%, 폭발 : 꽂힌 대상 160% / 주변 40% / 나 15%. 10초 동안 안 맞으면 그 자리에서 바로 폭발.
 *   재빠른 돌진 (무기 상관없이, 토큰 2개, 1개당 15초, 기술가속 적용)
 *       공중에서 이동 키를 누른 채 → 그다음 달리기 : 이동 방향으로 수평 5m + 마법 15당 1m, 수직 0.25m.
 *       (달리기를 먼저 누른 경우는 X)
 *       점프 → 0.4초 안에 달리기 (또는 점프를 누른 채 달리기) : 수직 3m + 마법 30당 1m.
 *       이동 키를 누르고 있으면 수평이 우선 (2026-11-28 변경, 예전엔 수직 우선).
 *       쓰면 석궁 즉시 장전 + 줌 후딜 즉시 해제.
 *   [Q] 상승기류 (쿨타임 30초, cool_ac) : Q 로 버리기는 항상 막힘 (인벤토리 창은 허용). 0.2초 뒤 12m 수직으로 튀어 오름.
 *   UI : 재빠른 돌진 n/2 (15.0s) | 상승기류 : 30s  (토큰이 가득이고 상승기류가 준비면 안 띄움)
 */
public class Ability50_Freya implements Ability, Listener {

    // ===== 석궁 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val AUTO_LOAD_MS = Patch.ofInt(50, "passive reload", "auto_load_ms", 4000, "석궁을 안 들고 있을 때 : 마지막 사용 후 4초");
    private static final Patch.Val RELOAD_TICKS = Patch.ofInt(50, "passive reload", "reload_ticks", 30, "석궁을 들고 있을 때 : 1.5초");
    private static final Patch.Val ZOOM_SLOW = Patch.of(50, "right zoom", "zoom_slow", -0.7, "이동속도 -70% → 시야 약 1.5배");
    private static final Patch.Val ZOOM_GRAVITY_TICKS = Patch.ofInt(50, "right zoom", "zoom_gravity_ticks", 20, "처음 1초");
    private static final Patch.Val ZOOM_FALL_SAFE_MS = Patch.ofInt(50, "right zoom", "zoom_fall_safe_ms", 1000, "ZOOM_FALL_SAFE_MS");
    private static final Patch.Val ZOOM_DELAY_MS = Patch.ofInt(50, "right zoom", "zoom_delay_ms", 300, "ZOOM_DELAY_MS");
    private static final Patch.Val HIT_RATIO = Patch.of(50, "zoom left shot", "hit_ratio", 0.4, "HIT_RATIO");
    private static final Patch.Val EXPLODE_HIT_RATIO = Patch.of(50, "zoom left shot", "explode_hit_ratio", 1.6, "EXPLODE_HIT_RATIO");
    private static final Patch.Val EXPLODE_AREA_RATIO = Patch.of(50, "zoom left shot", "explode_area_ratio", 0.4, "EXPLODE_AREA_RATIO");
    private static final Patch.Val EXPLODE_SELF_RATIO = Patch.of(50, "zoom left shot", "explode_self_ratio", 0.15, "EXPLODE_SELF_RATIO");
    private static final Patch.Val EXPLODE_RADIUS = Patch.of(50, "zoom left shot", "explode_radius", 1.5, "EXPLODE_RADIUS");
    private static final Patch.Val ARROW_SPEED = Patch.of(50, "zoom left shot", "arrow_speed", 25.0, "초당 m");
    private static final Patch.Val ARROW_SPEED_PER_AP = Patch.of(50, "zoom left shot", "arrow_speed_per_ap", 1.0, "마법 1당 초당 +1m");
    private static final Patch.Val ARROW_MAX_TICKS = Patch.ofInt(50, "zoom left shot", "arrow_max_ticks", 200, "10초");
    private static final Patch.Val FUSE_TICKS = Patch.ofInt(50, "zoom left shot", "fuse_ticks", 16, "0.8초");
    private static final Patch.Val REPEAT_RATIO = Patch.of(50, "zoom left shot", "repeat_ratio", 0.2, "다중 발사 (각도 = 바닐라)");
    private static final Patch.Val DASH_TOKENS = Patch.ofInt(50, "air sprint dash", "dash_tokens", 2, "DASH_TOKENS");
    private static final Patch.Val DASH_TOKEN_SECONDS = Patch.of(50, "air sprint dash", "dash_token_seconds", 15, "DASH_TOKEN_SECONDS");
    private static final Patch.Val DASH_BASE = Patch.of(50, "air sprint dash", "dash_base", 5, "DASH_BASE");
    private static final Patch.Val DASH_PER_AP = Patch.ofInt(50, "air sprint dash", "dash_per_ap", 15, "DASH_PER_AP");
    private static final Patch.Val DASH_LIFT = Patch.of(50, "air sprint dash", "dash_lift", 0.25, "DASH_LIFT");
    private static final Patch.Val VERT_BASE = Patch.of(50, "air sprint dash", "vert_base", 3, "VERT_BASE");
    private static final Patch.Val VERT_PER_AP = Patch.ofInt(50, "air sprint dash", "vert_per_ap", 30, "VERT_PER_AP");
    private static final Patch.Val VERT_WINDOW_MS = Patch.ofInt(50, "air sprint dash", "vert_window_ms", 400, "VERT_WINDOW_MS");
    private static final Patch.Val UPDRAFT_COOLDOWN = Patch.of(50, "Q updraft", "updraft_cooldown", 30, "UPDRAFT_COOLDOWN");
    private static final Patch.Val UPDRAFT_DELAY_TICKS = Patch.ofInt(50, "Q updraft", "updraft_delay_ticks", 4, "0.2초");
    private static final Patch.Val UPDRAFT_HEIGHT = Patch.of(50, "Q updraft", "updraft_height", 12, "UPDRAFT_HEIGHT");
    // ===== 여기까지 =====
    // ===== 줌 =====
    private static final double GRAVITY_UP = -(1 - 0.5 / 3);     // 남는 중력 1/6 (예전 1/2 의 1/3)
    private static final double GRAVITY_DOWN = -(1 - 0.25 / 3);  // 남는 중력 1/12 (예전 1/4 의 1/3)
    // ===== 화살 =====
    // ===== 재빠른 돌진 =====
    // ===== 상승기류 =====
    private static final long GUI_DROP_WINDOW_MS = 100;

    private static final Particle.DustOptions TRAIL = new Particle.DustOptions(Color.fromRGB(0xBFE9FF), 0.7f);
    private static final Particle.DustOptions FUSE = new Particle.DustOptions(Color.fromRGB(0xFFD24A), 0.9f);
    private static final float[] FUSE_PITCH = {0.8f, 1.0f, 1.25f, 1.5f, 1.9f};

    /** 한 번에 쏜 화살 묶음 : 같은 대상에게 두 번째 꽂힘 · 폭발부터는 20% */
    private static final class Volley {
        final Set<UUID> hit = new HashSet<>(), blast = new HashSet<>();
        boolean worn;

        double hitMult(LivingEntity e) {
            return hit.add(e.getUniqueId()) ? 1 : REPEAT_RATIO.d();
        }

        double blastMult(LivingEntity e) {
            return blast.add(e.getUniqueId()) ? 1 : REPEAT_RATIO.d();
        }

        /** 한 번 쏘면 석궁 내구도는 한 번만 */
        AbilityUtil.Kind kind(AbilityUtil.Kind first, AbilityUtil.Kind later) {
            if (worn) return later;
            worn = true;
            return first;
        }
    }

    private static final double MULTI_ANGLE = Math.toRadians(10);   // 다중 발사 (각도 = 바닐라)

    private static final class Shot {
        WaterShot water;
        Volley volley;
        UUID owner;
        Arrow arrow;
        World world;
        Vector pos, dir;
        double step;            // 틱당 이동 거리
        double base;            // 쏠 때의 공격력
        ItemStack weapon;       // 쏜 석궁 (무기 효과)
        int age;
        boolean stuck;
        LivingEntity host;
        Vector hostOffset;
        int fuse = -1;
    }

    private static final class State {
        long lastUsedAt;
        int reloadLeft;         // > 0 이면 장전 중
        int reloadTotal;
        int reloadSlot = -1;
        boolean zooming;
        long zoomStart;
        int zoomTicks;
        long zoomLockUntil;
        double lastY;
        int tokens = DASH_TOKENS.i();
        long nextTokenAt;
        boolean fw, bw, left, right, jump, sprint;
        long jumpPressedAt;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey zoomKey;
    private final NamespacedKey gravityKey;
    private final Map<UUID, State> states = new HashMap<>();
    private final List<Shot> shots = new ArrayList<>();
    private final Set<UUID> ourArrows = new HashSet<>();
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();

    public Ability50_Freya(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.zoomKey = new NamespacedKey(plugin, "freya_zoom");
        this.gravityKey = new NamespacedKey(plugin, "freya_gravity");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickPlayers();
                tickShots();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 50;
    }

    @Override
    public String name() {
        return "프레야";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private static long hasteMs(Player p, double seconds) {
        double haste = Math.max(0, Math.min(90, StatBridge.getSkillHaste(p)));
        return (long) (seconds * (1 - haste / 100.0) * 1000);
    }

    // =========================================================================
    // 석궁 · 무기 찾기
    // =========================================================================

    /** 슬롯 0번에서 가장 가까운 석궁 슬롯 (없으면 -1) */
    private static int crossbowSlot(Player p) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack it = inv.getItem(i);
            if (it != null && it.getType() == Material.CROSSBOW) return i;
        }
        return -1;
    }

    private static boolean isCharged(ItemStack item) {
        return item != null && item.getItemMeta() instanceof CrossbowMeta cm && cm.hasChargedProjectiles();
    }

    private static void setCharged(Player p, int slot, boolean charged) {
        ItemStack item = p.getInventory().getItem(slot);
        if (item == null || item.getType() != Material.CROSSBOW) return;
        item.editMeta(CrossbowMeta.class, cm -> {
            if (charged) cm.setChargedProjectiles(List.of(new ItemStack(Material.ARROW)));
            else cm.setChargedProjectiles(new ArrayList<>());
        });
        p.getInventory().setItem(slot, item);
    }

    private static int reloadTicks(ItemStack crossbow) {
        return Math.max(1, (int) Math.round(RELOAD_TICKS.i() * quickOf(crossbow)));   // 빠른 장전 (그 석궁 기준)
    }

    /** 빠른 장전 배율 (1 · 0.9 · 0.8 · 0.7) — 석궁 자체 인챈트 */
    private static double quickOf(ItemStack crossbow) {
        return crossbow == null ? 1 : 1 - 0.1 * Math.min(3, crossbow.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.QUICK_CHARGE));
    }

    // =========================================================================
    // 매 틱 : 장전 · 줌
    // =========================================================================

    private void tickPlayers() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Player p = plugin.getServer().getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null || p.isDead() || !owns(p)) {
                if (p != null && s.zooming) endZoom(p, s, false);
                continue;
            }
            int slot = crossbowSlot(p);
            if (slot < 0) {
                if (s.zooming) endZoom(p, s, false);
                s.reloadLeft = 0;
                continue;
            }
            ItemStack bow = p.getInventory().getItem(slot);
            boolean held = p.getInventory().getHeldItemSlot() == slot;
            boolean charged = isCharged(bow);
            if (held) s.lastUsedAt = now;

            // 장전 : 들고 있으면 장전 시간만큼 (소리), 안 들고 1.5초 지나면 바로
            if (!charged) {
                if (held && now >= s.zoomLockUntil) {
                    if (s.reloadLeft <= 0 || s.reloadSlot != slot) {
                        s.reloadTotal = reloadTicks(bow);
                        s.reloadLeft = s.reloadTotal;
                        s.reloadSlot = slot;
                        p.getWorld().playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, 0.8f, 1.0f);
                    }
                    s.reloadLeft--;
                    if (s.reloadLeft == s.reloadTotal / 2) {
                        p.getWorld().playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_MIDDLE, 0.8f, 1.0f);
                    }
                    if (s.reloadLeft <= 0) {
                        setCharged(p, slot, true);
                        p.getWorld().playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 0.9f, 1.0f);
                        charged = true;
                    }
                } else {
                    s.reloadLeft = 0;
                    if (!held && now - s.lastUsedAt >= Math.round(AUTO_LOAD_MS.l() * quickOf(bow))) {
                        setCharged(p, slot, true);
                        charged = true;
                    }
                }
            } else {
                s.reloadLeft = 0;
            }

            // 줌 : 장전된 석궁을 들고 우클릭을 꾹 누르는 동안
            boolean want = held && charged && now >= s.zoomLockUntil
                    && plugin.getAbilityManager().isHoldingRightClick(p);
            if (want && !s.zooming) startZoom(p, s);
            else if (!want && s.zooming) endZoom(p, s, true);
            if (s.zooming) tickZoom(p, s, now);
        }
    }

    private void startZoom(Player p, State s) {
        s.zooming = true;
        s.zoomStart = System.currentTimeMillis();
        s.zoomTicks = 0;
        s.lastY = p.getLocation().getY();
        addMod(p, Attribute.MOVEMENT_SPEED, zoomKey, ZOOM_SLOW.d(), AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        p.playSound(p.getLocation(), Sound.ITEM_SPYGLASS_USE, 0.7f, 1.2f);
    }

    /** lock = 후딜 0.3초를 줄지 */
    private void endZoom(Player p, State s, boolean lock) {
        s.zooming = false;
        removeMod(p, Attribute.MOVEMENT_SPEED, zoomKey);
        removeMod(p, Attribute.GRAVITY, gravityKey);
        if (lock) s.zoomLockUntil = System.currentTimeMillis() + ZOOM_DELAY_MS.l();
        p.playSound(p.getLocation(), Sound.ITEM_SPYGLASS_STOP_USING, 0.7f, 1.2f);
    }

    /** 처음 1초 : 올라갈 때 중력 -50%, 떨어질 때 -75%. 낙하 거리도 쌓이지 않음 */
    private void tickZoom(Player p, State s, long now) {
        s.zoomTicks++;
        double y = p.getLocation().getY();
        if (s.zoomTicks <= ZOOM_GRAVITY_TICKS.i()) {
            double amount = y > s.lastY + 1e-4 ? GRAVITY_UP : GRAVITY_DOWN;
            addMod(p, Attribute.GRAVITY, gravityKey, amount, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        } else {
            removeMod(p, Attribute.GRAVITY, gravityKey);
        }
        s.lastY = y;
        if (now - s.zoomStart < ZOOM_FALL_SAFE_MS.l()) p.setFallDistance(0);
    }

    // =========================================================================
    // 입력 : 바닐라 석궁 막기 · 줌 · 사격
    // =========================================================================

    private boolean holdingOurBow(Player p) {
        int slot = crossbowSlot(p);
        return slot >= 0 && p.getInventory().getHeldItemSlot() == slot;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        return holdingOurBow(player);                       // 바닐라 발사·장전은 막음 (줌은 꾹 누르는 것으로 판단)
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || !s.zooming || !holdingOurBow(player)) return false;
        fire(player, s);
        return true;
    }

    /** 혹시 새는 바닐라 발사도 막음 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player p) || !owns(p)) return;
        if (event.getBow() != null && event.getBow().getType() == Material.CROSSBOW && holdingOurBow(p)) {
            event.setCancelled(true);
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                int slot = crossbowSlot(p);
                if (slot >= 0) setCharged(p, slot, true);
                p.updateInventory();
            });
        }
    }

    private void fire(Player p, State s) {
        int slot = crossbowSlot(p);
        if (slot < 0) return;
        setCharged(p, slot, false);
        s.lastUsedAt = System.currentTimeMillis();
        endZoom(p, s, true);

        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        ItemStack weapon = p.getInventory().getItem(slot).clone();
        AbilityUtil.useWear(p, weapon);
        double base = StatBridge.getBowAttack(p, p.getInventory().getItem(slot));
        Volley volley = new Volley();
        launch(p, dir, base, weapon, volley);
        if (weapon.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.MULTISHOT) > 0) {     // 다중 발사 = 3발
            Location up = eye.clone();
            up.setPitch(eye.getPitch() - 90);
            Vector axis = up.getDirection();
            launch(p, dir.clone().rotateAroundAxis(axis, MULTI_ANGLE), base, weapon, volley);
            launch(p, dir.clone().rotateAroundAxis(axis, -MULTI_ANGLE), base, weapon, volley);
        }
        w.playSound(eye, Sound.ITEM_CROSSBOW_SHOOT, 1.0f, 1.3f);
        p.swingMainHand();
    }

    private void launch(Player p, Vector dir, double base, ItemStack weapon, Volley volley) {
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Shot shot = new Shot();
        shot.volley = volley;
        shot.owner = p.getUniqueId();
        shot.world = w;
        shot.dir = dir;
        shot.pos = eye.toVector().add(dir.clone().multiply(0.4));
        shot.base = base;
        shot.weapon = weapon;
        shot.step = (ARROW_SPEED.d() + Math.floor(StatBridge.getMagic(p)) * ARROW_SPEED_PER_AP.d()) / 20.0;
        shot.water = new WaterShot(shot.step * ARROW_MAX_TICKS.i());
        Location at = arrowFacing(shot.pos.toLocation(w), dir);
        shot.arrow = w.spawn(at, Arrow.class, a -> {
            a.setGravity(false);
            a.setPersistent(false);
            a.setSilent(true);
            a.setShooter(p);
            a.setDamage(0);
            a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            a.setVelocity(dir.clone().multiply(shot.step));
        });
        ourArrows.add(shot.arrow.getUniqueId());
        shots.add(shot);
    }

    // =========================================================================
    // 화살
    // =========================================================================

    private void tickShots() {
        for (Shot shot : new ArrayList<>(shots)) {
            Player owner = plugin.getServer().getPlayer(shot.owner);
            if (shot.arrow == null || !shot.arrow.isValid()) {
                removeShot(shot);
                continue;
            }
            shot.age++;
            if (!shot.stuck) {
                double step = shot.step * shot.water.speed();
                RayTraceResult hit = shot.world.rayTrace(shot.pos.toLocation(shot.world), shot.dir, step,
                        FluidCollisionMode.NEVER, true, 0.2,
                        e -> AbilityUtil.canHit(shot.owner, e));
                Vector next = hit != null ? hit.getHitPosition() : shot.pos.clone().add(shot.dir.clone().multiply(step));
                if (!shot.water.advance(shot.world, shot.pos, next)) {
                    if (shot.water.speed() < WaterShot.MIN_SPEED) {
                        removeShot(shot);
                        continue;
                    }
                    if (shot.water.range() < shot.step * ARROW_MAX_TICKS.i()) {
                        shot.pos = next;
                        explode(shot, owner);
                        continue;
                    }
                }
                if (hit != null) {
                    shot.pos = next;
                    shot.stuck = true;
                    shot.fuse = 0;
                    if (hit.getHitEntity() instanceof LivingEntity le) {
                        shot.host = le;
                        shot.hostOffset = shot.pos.clone().subtract(le.getLocation().toVector());
                        if (owner != null) {
                            AbilityUtil.bowDamage(le, shot.base * shot.water.damage() * HIT_RATIO.d() * shot.volley.hitMult(le), owner, shot.weapon,
                                    shot.volley.kind(AbilityUtil.Kind.PROJECTILE, AbilityUtil.Kind.PROJECTILE_EXTRA));
                        }
                        shot.world.playSound(shot.pos.toLocation(shot.world), Sound.ENTITY_ARROW_HIT, 1.0f, 1.2f);
                    } else {
                        shot.world.playSound(shot.pos.toLocation(shot.world), Sound.ENTITY_ARROW_HIT, 0.8f, 0.9f);
                    }
                    shot.arrow.setVelocity(new Vector(0, 0, 0));
                } else {
                    shot.pos = next;
                    if (shot.age % 2 == 0) {
                        shot.world.spawnParticle(Particle.DUST, shot.pos.getX(), shot.pos.getY(), shot.pos.getZ(), 1, 0, 0, 0, 0, TRAIL);
                    }
                    if (shot.age >= ARROW_MAX_TICKS.i()) {                // 10초 동안 아무것도 안 맞음 → 바로 폭발
                        explode(shot, owner);
                        continue;
                    }
                }
            }
            if (shot.stuck && shot.host != null && shot.host.isValid() && !shot.host.isDead()) {
                shot.pos = shot.host.getLocation().toVector().add(shot.hostOffset);
            }
            Location at = arrowFacing(shot.pos.toLocation(shot.world), shot.dir);
            shot.arrow.teleport(at);
            shot.arrow.setRotation(at.getYaw(), at.getPitch());
            if (!shot.stuck) shot.arrow.setVelocity(shot.dir.clone().multiply(shot.step * shot.water.speed()));
            else shot.arrow.setVelocity(new Vector(0, 0, 0));

            if (shot.stuck) {
                // 0.8초 동안 띵띵띵띵띵 (점점 높게)
                if (shot.fuse % 4 == 0 && shot.fuse / 4 < FUSE_PITCH.length) {
                    shot.world.playSound(at, Sound.BLOCK_NOTE_BLOCK_BELL, 1.0f, FUSE_PITCH[shot.fuse / 4]);
                    shot.world.spawnParticle(Particle.DUST, at, 4, 0.1, 0.1, 0.1, 0, FUSE);
                }
                shot.fuse++;
                if (shot.fuse >= FUSE_TICKS.i()) explode(shot, owner);
            }
        }
    }

    /**
     * 화살(투사체)은 일반 엔티티와 방향 계산이 반대 (yaw = atan2(x, z), 위를 보면 pitch +)
     * → Location.setDirection 을 그대로 쓰면 좌우가 뒤집혀 남쪽으로 틀어져 보였음
     */
    private static Location arrowFacing(Location at, Vector dir) {
        double h = Math.sqrt(dir.getX() * dir.getX() + dir.getZ() * dir.getZ());
        at.setYaw((float) Math.toDegrees(Math.atan2(dir.getX(), dir.getZ())));
        at.setPitch((float) Math.toDegrees(Math.atan2(dir.getY(), h)));
        return at;
    }

    private void explode(Shot shot, Player owner) {
        Location c = shot.pos.toLocation(shot.world);
        World w = shot.world;
        if (owner != null) AbilityUtil.withoutWear(() -> {   // 폭발 = 쏠 때 이미 내구도 1 (2026-12-19)
            if (shot.host != null && shot.host.isValid() && !shot.host.isDead()) {
                AbilityUtil.bowDamage(shot.host, shot.base * shot.water.damage() * EXPLODE_HIT_RATIO.d() * shot.volley.blastMult(shot.host), owner, shot.weapon,
                        shot.volley.kind(AbilityUtil.Kind.ATTACK, AbilityUtil.Kind.EXTRA));
            }
            for (LivingEntity e : w.getNearbyLivingEntities(c, EXPLODE_RADIUS.d() + 1)) {
                if (e == shot.host || e.isDead() || e != owner && !AbilityUtil.canHit(owner, e)) continue;
                if (AbilityUtil.distanceToBody(c.toVector(), e) > EXPLODE_RADIUS.d()) continue;
                e.setNoDamageTicks(0);
                double mult = shot.volley.blastMult(e);
                if (e == owner) owner.damage(shot.base * shot.water.damage() * EXPLODE_SELF_RATIO.d() * mult);
                else AbilityUtil.bowDamage(e, shot.base * shot.water.damage() * EXPLODE_AREA_RATIO.d() * mult, owner, shot.weapon, shot.volley.kind(AbilityUtil.Kind.ATTACK, AbilityUtil.Kind.EXTRA));
            }
        });
        w.spawnParticle(Particle.EXPLOSION, c, 1, 0, 0, 0, 0);
        w.spawnParticle(Particle.DUST, c, 20, 0.6, 0.6, 0.6, 0, FUSE);
        w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.5f);
        removeShot(shot);
    }

    private void removeShot(Shot shot) {
        shots.remove(shot);
        if (shot.arrow != null) {
            ourArrows.remove(shot.arrow.getUniqueId());
            shot.arrow.remove();
        }
    }

    /** 우리 화살은 바닐라 충돌·피해 없음 (판정은 직접 함) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArrowHit(ProjectileHitEvent event) {
        if (ourArrows.contains(event.getEntity().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArrowDamage(EntityDamageByEntityEvent event) {
        if (ourArrows.contains(event.getDamager().getUniqueId())) event.setCancelled(true);
    }

    // =========================================================================
    // 재빠른 돌진 (입력)
    // =========================================================================

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        State s = state(p);
        var in = event.getInput();
        boolean jumpEdge = in.isJump() && !s.jump;
        boolean sprintEdge = in.isSprint() && !s.sprint;
        s.fw = in.isForward();
        s.bw = in.isBackward();
        s.left = in.isLeft();
        s.right = in.isRight();
        s.jump = in.isJump();
        s.sprint = in.isSprint();
        long now = System.currentTimeMillis();
        if (jumpEdge) s.jumpPressedAt = now;
        if (!sprintEdge) return;                            // 달리기를 "마지막에" 눌렀을 때만

        boolean moving = s.fw || s.bw || s.left || s.right;
        boolean jumped = s.jump || now - s.jumpPressedAt <= VERT_WINDOW_MS.l();
        // 2026-11-28 : "무조건 위로 감" — 점프하고 공중에서 이동 키 + 달리기를 누르면 점프 직후라 늘 수직으로 갔음
        //   → 이동 키를 누르고 있으면 수평이 우선, 이동 키 없이 점프 + 달리기일 때만 수직
        if (moving && (!p.isOnGround() || jumped)) {
            dash(p, s, false);                              // 이동 키 + 달리기 (공중, 또는 점프와 함께)
        } else if (jumped) {
            dash(p, s, true);                               // 이동 키 없이 점프 + 달리기 = 수직
        }
    }

    private void dash(Player p, State s, boolean vertical) {
        tickTokens(p, s);
        if (s.tokens <= 0) return;
        if (s.tokens >= DASH_TOKENS.i()) s.nextTokenAt = System.currentTimeMillis() + hasteMs(p, DASH_TOKEN_SECONDS.d());
        s.tokens--;
        double magic = StatBridge.getMagic(p);
        if (vertical) {
            double h = VERT_BASE.d() + Math.floor(magic / VERT_PER_AP.i());
            Vector v = p.getVelocity();
            p.setVelocity(new Vector(v.getX(), AbilityUtil.upwardSpeedForHeight(h), v.getZ()));
        } else {
            Vector f = AbilityUtil.horizontalForward(p), r = AbilityUtil.horizontalRight(p);
            Vector dir = f.multiply((s.fw ? 1 : 0) - (s.bw ? 1 : 0)).add(r.multiply((s.right ? 1 : 0) - (s.left ? 1 : 0)));
            if (dir.lengthSquared() < 1e-6) dir = AbilityUtil.horizontalForward(p);
            double dist = DASH_BASE.d() + Math.floor(magic / DASH_PER_AP.i());
            p.setVelocity(AbilityUtil.knockback(dir, dist, AbilityUtil.upwardSpeedForHeight(DASH_LIFT.d())));
        }
        // 석궁 즉시 장전 + 줌 후딜 해제
        int slot = crossbowSlot(p);
        if (slot >= 0) setCharged(p, slot, true);
        s.reloadLeft = 0;
        s.zoomLockUntil = 0;
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 0.8f, 1.3f);
        w.spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.5, 0), 8, 0.3, 0.2, 0.3, 0.05);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void tickTokens(Player p, State s) {
        long now = System.currentTimeMillis();
        while (s.tokens < DASH_TOKENS.i() && s.nextTokenAt > 0 && now >= s.nextTokenAt) {
            s.tokens++;
            s.nextTokenAt = s.tokens < DASH_TOKENS.i() ? s.nextTokenAt + hasteMs(p, DASH_TOKEN_SECONDS.d()) : 0;
        }
    }

    // =========================================================================
    // Q : 상승기류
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

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        event.setCancelled(true);                           // Q 로는 항상 버릴 수 없음
        AbilityManager manager = plugin.getAbilityManager();
        if (!manager.isReady(p, Cool.AC)) return;
        manager.setCooldown(p, Cool.AC, UPDRAFT_COOLDOWN.d());
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_CHARGE, 1.0f, 1.0f);
        w.spawnParticle(Particle.CLOUD, p.getLocation(), 10, 0.4, 0.1, 0.4, 0.02);
        UUID uuid = p.getUniqueId();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Player q = plugin.getServer().getPlayer(uuid);
            if (q == null || q.isDead()) return;
            Vector v = q.getVelocity();
            q.setVelocity(new Vector(v.getX(), AbilityUtil.upwardSpeedForHeight(UPDRAFT_HEIGHT.d()), v.getZ()));
            q.getWorld().playSound(q.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1.0f, 0.8f);
            q.getWorld().spawnParticle(Particle.GUST, q.getLocation(), 1, 0, 0, 0, 0);
        }, UPDRAFT_DELAY_TICKS.l());
    }

    // =========================================================================
    // 낙하 피해 : 줌을 켠 뒤 1초 동안 무효
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.zooming && System.currentTimeMillis() - s.zoomStart < ZOOM_FALL_SAFE_MS.l()) event.setCancelled(true);
    }

    // =========================================================================

    private static void addMod(Player p, Attribute attribute, NamespacedKey key, double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = p.getAttribute(attribute);
        if (inst == null) return;
        for (AttributeModifier mod : new ArrayList<>(inst.getModifiers())) {
            if (mod.getKey().equals(key)) {
                if (mod.getAmount() == amount) return;      // 같으면 그대로
                inst.removeModifier(mod);
            }
        }
        inst.addModifier(new AttributeModifier(key, amount, op));
    }

    private static void removeMod(Player p, Attribute attribute, NamespacedKey key) {
        AttributeInstance inst = p.getAttribute(attribute);
        if (inst == null) return;
        for (AttributeModifier mod : new ArrayList<>(inst.getModifiers())) {
            if (mod.getKey().equals(key)) inst.removeModifier(mod);
        }
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        tickTokens(player, state(player));
        manager.showActionBar(player);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return null;
        long now = System.currentTimeMillis();
        String dash = "재빠른 돌진 " + s.tokens + "/" + DASH_TOKENS.i();
        if (s.tokens < DASH_TOKENS.i()) dash += " (" + String.format("%.1f", Math.max(0, (s.nextTokenAt - now) / 1000.0)) + "s)";
        double ac = manager.get(player, Cool.AC);
        if (s.tokens >= DASH_TOKENS.i() && ac <= 0) return null;          // 모두 쿨타임이 아니면 안 띄움
        String up = ac > 0 ? "상승기류 : " + (int) Math.ceil(ac) + "s" : "상승기류 : 준비";
        return Component.text(dash, NamedTextColor.WHITE)
                .append(Component.text("  |  ", NamedTextColor.DARK_GRAY))
                .append(Component.text(up, ac > 0 ? NamedTextColor.GRAY : NamedTextColor.WHITE));
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        Player p = plugin.getServer().getPlayer(uuid);
        if (p != null) {
            removeMod(p, Attribute.MOVEMENT_SPEED, zoomKey);
            removeMod(p, Attribute.GRAVITY, gravityKey);
        }
        for (Shot shot : new ArrayList<>(shots)) if (shot.owner.equals(uuid)) removeShot(shot);
        lastInventoryClick.remove(uuid);
    }

    /** 나갈 때 : 진행 중인 것만 정리하고 돌진 토큰은 남김 */
    @Override
    public void onQuit(UUID uuid) {
        State old = states.get(uuid);
        clear(uuid);
        if (old != null) {
            State keep = new State();
            keep.tokens = old.tokens;
            keep.nextTokenAt = old.nextTokenAt;
            states.put(uuid, keep);
        }
    }

    /** 다시 들어오면 나가 있던 시간만큼 다음 충전을 미룸 */
    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.nextTokenAt > 0) s.nextTokenAt += offlineMs;
    }
}
