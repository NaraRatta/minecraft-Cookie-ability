package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.data.FaceAttachable;
import org.bukkit.block.data.Hangable;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Bell;
import org.bukkit.block.data.type.Chest;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.block.data.type.PointedDripstone;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Shulker;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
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
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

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
 * 103번 - 히든 블록 (2026-12-12, 사용자 기획)   [유틸: 앉기 + F]
 *   [앉기 + F] 블록 고르기 : 2초 안에 내 주변 4m + 마법 7당 1m 안의 블록을 조준하고 좌클릭 = 확정 (조준한 블록이 나에게만 빛남).
 *       1×1×1 블록만 (문 · 침대 · 키 큰 식물 등 두 칸짜리 X). 쿨타임 15초, 확정한 순간부터 (cool_ab).
 *       확정 → 1초 은신 (투명, 장비 안 보임) → 그 블록으로 변신. 은신 중 F = 바로 변신.
 *   변신 : 겉모습만 그 블록 (블록의 기능 X). 이동 속도 −20%. 변신하고 3초 뒤부터 F = 해제.
 *       고정 중이고 충돌이 있는 블록이면 다른 대상이 부딪힘 (보이지 않는 셜커, 맞으면 피해는 나에게).
 *       어그로 : 변신을 확정할 때 이미 나를 노리던 몹은 계속 쫓아옴, 다른 몹은 새로 노리지 않음.
 *           변신 중 내가 때린 대상은 다시 노릴 수 있음.
 *   [변신 중 앉기] 고정 ↔ 이동 : 고정 = 그 자리 블록 칸에 딱 맞게 서고 움직이지 않음.
 *       벽에 붙는 블록 (횃불 · 사다리 · 버튼 · 표지판 · 덩굴 등) 은 바라보는 쪽 벽에 붙어 있으면 벽에 붙음,
 *       아니면 천장에 달리는 블록 (랜턴 · 종 · 버튼 · 뾰족한 점적석 등) 은 위가 막혀 있으면 천장에 달림.
 *   [변신 중 Q] 블록 다시 고르기 (쿨타임 공유) : 2초 안에 좌클릭 = 확정 → 지금 블록을 30초 동안 남기고,
 *       고른 블록 옆으로 순간이동해 그 블록으로 변신 (은신 없이 바로, 이동 상태로). 손이 비어 있으면 Q 신호가 안 옴.
 */
public class Ability103_HiddenBlock implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(103, "sit F", "cooldown", 15, "변신 쿨타임 (확정한 순간부터, Q 와 공유)");
    private static final Patch.Val RANGE_BASE = Patch.of(103, "sit F", "range_base", 4, "고를 수 있는 거리 4m");
    private static final Patch.Val RANGE_AP = Patch.of(103, "sit F", "range_ap", 7, "+ 마법 7당 1m");
    private static final Patch.Val SELECT_MS = Patch.ofInt(103, "sit F", "select_ms", 2000, "2초 안에 확정");
    private static final Patch.Val STEALTH_TICKS = Patch.ofInt(103, "sit F", "stealth_ticks", 20, "은신 1초 뒤 변신");
    private static final Patch.Val RELEASE_LOCK_MS = Patch.ofInt(103, "disguise", "release_lock_ms", 3000, "변신 3초 뒤부터 F 해제");
    private static final Patch.Val SPEED_MULT = Patch.of(103, "disguise", "speed_mult", 0.8, "이동 속도 −20%");
    private static final Patch.Val DECOY_MS = Patch.ofInt(103, "Q swap", "decoy_ms", 30_000, "남겨 두는 블록 30초");
    // ===== 여기까지 =====
    private static final long GUI_DROP_WINDOW_MS = 100;      // 인벤토리 창에서 버린 것은 Q 로 안 침
    private static final double FIX_PULL = 0.15;             // 고정 중 이만큼 넘게 밀리면 제자리로 — 임의로 정한 값
    private static final String SPEED_SOURCE = "hidden_block";
    private static final String HOLD_SOURCE = "hidden_block_fix";

    private enum Phase { NONE, SELECT, STEALTH, DISGUISED }

    private static final class Decoy {
        BlockDisplay display;
        Shulker wall;
        long until;
    }

    private static final class State {
        Phase phase = Phase.NONE;
        boolean swapping;               // SELECT 가 Q 로 시작됨 (변신 중)
        long selectUntil;
        Block aim;
        BlockDisplay aimMark;
        BlockData chosen;               // 변신한 (할) 블록 원래 모양
        BlockData shown;                // 지금 보이는 모양 (벽 · 천장에 붙인 것)
        int stealthLeft;
        long disguisedAt;
        boolean fixed;
        Location fixAt;                 // 고정한 칸의 발 위치 (칸 가운데)
        BlockDisplay display;
        Shulker wall;
        PotionEffect prevInvis;
        final Set<UUID> chasers = new HashSet<>();   // 계속 쫓아와도 되는 몹
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final List<Decoy> decoys = new ArrayList<>();
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();

    public Ability103_HiddenBlock(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 103;
    }

    @Override
    public String name() {
        return "히든 블록";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private static double range(Player p) {
        return RANGE_BASE.d() + Math.floor(StatBridge.getMagic(p) / RANGE_AP.d());
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        switch (s.phase) {
            case SELECT -> {                                 // 고르는 중 F = 그만두기 — 임의로 정한 동작
                endSelect(player, s);
                if (s.swapping) s.phase = Phase.DISGUISED;
                else s.phase = Phase.NONE;
                s.swapping = false;
                manager.showActionBar(player);
                return true;
            }
            case STEALTH -> {                                // 은신 중 F = 바로 변신
                disguise(player, s);
                return true;
            }
            case DISGUISED -> {
                if (System.currentTimeMillis() - s.disguisedAt < RELEASE_LOCK_MS.l()) {
                    manager.coolSound(player);               // 대기 시간 = 소리만 (규칙 14)
                    return true;
                }
                endAll(player, s);
                player.getWorld().playSound(player.getLocation(), Sound.BLOCK_WOOD_BREAK, 0.8f, 1.2f);
                return true;
            }
            default -> {
            }
        }
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (!manager.isReady(player, Cool.AB)) {
            manager.coolSound(player);
            return true;
        }
        startSelect(player, s, false);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.phase != Phase.SELECT) return false;
        confirm(player, s);
        return true;
    }

    /** Q = 변신 중 블록 다시 고르기 (고르는 중 · 은신 중에도 Q 는 버리지 않음) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || s.phase == Phase.NONE) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        event.setCancelled(true);
        if (s.phase != Phase.DISGUISED) return;
        AbilityManager m = plugin.getAbilityManager();
        if (!m.isReady(p, Cool.AB)) {
            m.coolSound(p);
            return;
        }
        startSelect(p, s, true);
    }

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

    /** 변신 중 앉기 = 고정 ↔ 이동 */
    @EventHandler(ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || s.phase != Phase.DISGUISED) return;
        if (s.fixed) unfix(p, s);
        else fix(p, s);
        plugin.getAbilityManager().showActionBar(p);
    }

    // =========================================================================
    // 고르기 (2초, 조준한 블록이 나에게만 빛남)
    // =========================================================================

    private void startSelect(Player p, State s, boolean swap) {
        s.phase = Phase.SELECT;
        s.swapping = swap;
        s.selectUntil = System.currentTimeMillis() + SELECT_MS.l();
        s.aim = null;
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.5f);
        updateAim(p, s);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void endSelect(Player p, State s) {
        removeMark(s);
        s.aim = null;
    }

    private static void removeMark(State s) {
        if (s.aimMark != null) s.aimMark.remove();
        s.aimMark = null;
    }

    /** 조준한 블록 (벽에 막힘, 거리 안) — 변신할 수 없는 블록이면 null */
    private Block findAim(Player p) {
        Location eye = p.getEyeLocation();
        double r = range(p);
        RayTraceResult hit = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), r, FluidCollisionMode.NEVER, false);
        if (hit == null || hit.getHitBlock() == null) return null;
        Block b = hit.getHitBlock();
        if (b.getLocation().add(0.5, 0.5, 0.5).distance(eye) > r + 0.5) return null;
        return canBecome(b.getBlockData()) ? b : null;
    }

    private void updateAim(Player p, State s) {
        Block b = findAim(p);
        if (b == null ? s.aim == null : b.equals(s.aim)) return;
        removeMark(s);
        s.aim = b;
        if (b == null) return;
        BlockData data = b.getBlockData();
        s.aimMark = b.getWorld().spawn(b.getLocation().add(-0.005, -0.005, -0.005), BlockDisplay.class, d -> {
            d.setBlock(data);
            d.setVisibleByDefault(false);
            d.setPersistent(false);
            d.setGlowing(true);
            d.setGlowColorOverride(Color.WHITE);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1.01f, 1.01f, 1.01f), new Quaternionf()));
        });
        p.showEntity(plugin, s.aimMark);
    }

    /** 좌클릭 확정 */
    private void confirm(Player p, State s) {
        Block b = findAim(p);
        if (b == null) b = s.aim;
        if (b == null) {
            plugin.getAbilityManager().flashError(p, "변신할 수 있는 블록을 조준하세요 (1×1×1)");
            return;
        }
        BlockData data = single(b.getBlockData());
        endSelect(p, s);
        plugin.getAbilityManager().setCooldown(p, Cool.AB, COOLDOWN.d());   // 쿨타임 = 확정한 순간부터
        if (s.swapping) {
            s.swapping = false;
            swapTo(p, s, b, data);
            return;
        }
        s.chosen = data;
        rememberChasers(p, s);
        s.phase = Phase.STEALTH;
        s.stealthLeft = STEALTH_TICKS.i();
        s.prevInvis = p.getPotionEffect(PotionEffectType.INVISIBILITY);
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        hideGear(p);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 0.8f, 1.4f);
        plugin.getAbilityManager().showActionBar(p);
    }

    // =========================================================================
    // 변신
    // =========================================================================

    private void disguise(Player p, State s) {
        s.phase = Phase.DISGUISED;
        s.disguisedAt = System.currentTimeMillis();
        s.fixed = false;
        s.shown = faced(s.chosen, p.getFacing());
        spawnDisplay(p, s);
        PlayerSpeed.set(p, SPEED_SOURCE, SPEED_MULT.d(), 1, false);
        p.getWorld().playSound(p.getLocation(), s.chosen.getSoundGroup().getPlaceSound(), 1.0f, 1.0f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void spawnDisplay(Player p, State s) {
        if (s.display != null) s.display.remove();
        BlockData data = s.shown;
        s.display = p.getWorld().spawn(displayAt(p, s), BlockDisplay.class, d -> {
            d.setBlock(data);
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
        AbilityUtil.own(s.display, p);
    }

    /** 이동 중 = 발 가운데에 블록, 고정 중 = 그 칸 그대로 (yaw · pitch 0) */
    private static Location displayAt(Player p, State s) {
        Location base = s.fixed && s.fixAt != null ? s.fixAt : p.getLocation();
        return new Location(base.getWorld(), base.getX() - 0.5, base.getY(), base.getZ() - 0.5, 0f, 0f);
    }

    /** 고정 : 블록 칸에 딱 맞게 서고, 벽 · 천장에 붙을 수 있으면 붙임 */
    private void fix(Player p, State s) {
        Location me = p.getLocation();
        World w = me.getWorld();
        int bx = me.getBlockX(), bz = me.getBlockZ();
        int by = (int) Math.floor(me.getY() + 0.5);          // 반 칸 위에 있으면 그 위 칸
        Location spot = new Location(w, bx + 0.5, by, bz + 0.5, me.getYaw(), me.getPitch());
        Vector shift = spot.toVector().subtract(me.toVector());
        if (!AbilityUtil.canFit(w, p.getBoundingBox(), shift)) {
            spot = new Location(w, bx + 0.5, me.getY(), bz + 0.5, me.getYaw(), me.getPitch());
            if (!AbilityUtil.canFit(w, p.getBoundingBox(), spot.toVector().subtract(me.toVector()))) spot = me.clone();
        }
        p.teleport(spot);
        p.setVelocity(new Vector());
        s.fixed = true;
        s.fixAt = spot.clone();
        Root.hold(p, HOLD_SOURCE);
        Block cell = w.getBlockAt(bx, (int) Math.floor(spot.getY()), bz);
        s.shown = attach(faced(s.chosen, p.getFacing()), cell, p.getFacing());
        if (s.display != null) {
            s.display.setBlock(s.shown);
            s.display.teleport(displayAt(p, s));
        }
        if (s.shown.getMaterial().isSolid()) s.wall = spawnWall(p, s.fixAt, true);
        p.playSound(p.getLocation(), Sound.BLOCK_STONE_PLACE, 0.6f, 1.6f);
    }

    private void unfix(Player p, State s) {
        s.fixed = false;
        s.fixAt = null;
        Root.release(p, HOLD_SOURCE);
        if (s.wall != null) s.wall.remove();
        s.wall = null;
        s.shown = faced(s.chosen, p.getFacing());
        if (s.display != null) s.display.setBlock(s.shown);
        p.playSound(p.getLocation(), Sound.BLOCK_STONE_HIT, 0.6f, 1.4f);
    }

    /** 충돌용 보이지 않는 셜커 (주인에게는 안 보여서 주인은 안 부딪힘) */
    private Shulker spawnWall(Player owner, Location feet, boolean forward) {
        Location at = new Location(feet.getWorld(), Math.floor(feet.getX()) + 0.5, Math.floor(feet.getY()), Math.floor(feet.getZ()) + 0.5, 0f, 0f);
        Shulker sh = at.getWorld().spawn(at, Shulker.class, e -> {
            e.setAI(false);
            e.setSilent(true);
            e.setInvisible(true);
            e.setPersistent(false);
            e.setGravity(false);
            e.setPeek(0f);
            e.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        });
        AbilityUtil.own(sh, owner);
        owner.hideEntity(plugin, sh);
        if (forward) sh.addScoreboardTag("hidden_block_wall");
        return sh;
    }

    /** Q 로 고른 블록 옆으로 순간이동 → 그 블록으로 (지금 블록은 30초 남김) */
    private void swapTo(Player p, State s, Block target, BlockData data) {
        leaveDecoy(p, s);
        if (s.fixed) unfix(p, s);
        Location spot = spotNear(p, target);
        if (spot != null) {
            spot.setYaw(p.getLocation().getYaw());
            spot.setPitch(p.getLocation().getPitch());
            p.teleport(spot);
            p.setFallDistance(0);
        }
        s.chosen = data;
        s.shown = data;
        s.phase = Phase.DISGUISED;
        spawnDisplay(p, s);
        p.getWorld().playSound(p.getLocation(), data.getSoundGroup().getPlaceSound(), 1.0f, 1.0f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void leaveDecoy(Player p, State s) {
        if (s.display == null) return;
        Decoy d = new Decoy();
        d.display = s.display;                               // 지금 블록을 그대로 남김
        s.display = null;
        if (s.fixed && s.wall != null) {
            d.wall = s.wall;                                 // 고정 중이었으면 부딪히는 것도 남김 (맞아도 피해 X)
            d.wall.removeScoreboardTag("hidden_block_wall");
            s.wall = null;
        }
        d.until = System.currentTimeMillis() + DECOY_MS.l();
        decoys.add(d);
    }

    /** 고른 블록 옆 (내 쪽 먼저) 의 몸이 들어가는 자리 */
    private static Location spotNear(Player p, Block b) {
        Location center = b.getLocation().add(0.5, 0, 0.5);
        Vector toMe = p.getLocation().toVector().subtract(center.toVector()).setY(0);
        Vector first = Math.abs(toMe.getX()) >= Math.abs(toMe.getZ())
                ? new Vector(toMe.getX() >= 0 ? 1 : -1, 0, 0)
                : new Vector(0, 0, toMe.getZ() >= 0 ? 1 : -1);
        List<Vector> tries = new ArrayList<>();
        tries.add(first);
        tries.add(new Vector(first.getZ(), 0, first.getX()));
        tries.add(new Vector(-first.getZ(), 0, -first.getX()));
        tries.add(first.clone().multiply(-1));
        tries.add(new Vector(0, 1, 0));
        Vector feet = p.getLocation().toVector();
        World w = b.getWorld();
        for (Vector t : tries) {
            for (double up : new double[]{0, 1, -1}) {
                Vector c = center.toVector().add(t).add(new Vector(0, up, 0));
                Location ground = AbilityUtil.groundBelow(c.toLocation(w).add(0, 0.5, 0), 2);
                Vector at = ground != null ? ground.toVector() : c;
                if (AbilityUtil.canFit(w, p.getBoundingBox(), at.clone().subtract(feet))) return at.toLocation(w);
            }
        }
        return null;
    }

    // =========================================================================
    // 블록 모양 (1×1×1 · 벽 · 천장)
    // =========================================================================

    private static final Set<Material> NOT_BLOCKS = Set.of(Material.WATER, Material.LAVA, Material.BUBBLE_COLUMN, Material.LIGHT,
            Material.BARRIER, Material.STRUCTURE_VOID, Material.MOVING_PISTON, Material.PISTON_HEAD, Material.NETHER_PORTAL,
            Material.END_PORTAL, Material.END_GATEWAY, Material.FIRE, Material.SOUL_FIRE);

    private static boolean canBecome(BlockData d) {
        Material m = d.getMaterial();
        if (m.isAir() || !m.isBlock()) return false;
        if (NOT_BLOCKS.contains(m)) return false;
        if (d instanceof Door || d instanceof Bed) return false;
        if (d instanceof Bisected && !(d instanceof Stairs) && !(d instanceof TrapDoor)) return false;   // 키 큰 식물 등 두 칸
        return true;
    }

    /** 큰 상자 반쪽 → 한 칸 상자 */
    private static BlockData single(BlockData d) {
        BlockData c = d.clone();
        if (c instanceof Chest ch) ch.setType(Chest.Type.SINGLE);
        return c;
    }

    /**
     * 방향이 있는 블록 = 내가 바라보는 쪽 (동서남북, 90도 단위) 을 보게 (2026-12-13 사용자).
     * 화로 · 계단 · 상자 등 Directional, 표지판 · 머리 · 깃발 등 Rotatable. 그 밖은 그대로
     */
    private static BlockData faced(BlockData d, BlockFace look) {
        if (d == null || look == null) return d;
        if (d instanceof Directional dir) {
            if (dir.getFacing() == look || !dir.getFaces().contains(look)) return d;
            if (!dir.getFacing().isCartesian() || dir.getFacing().getModY() != 0) return d;   // 위 · 아래를 보는 것 (관찰자 등) 은 그대로
            BlockData c = d.clone();
            ((Directional) c).setFacing(look);
            return c;
        }
        if (d instanceof Rotatable rot) {
            if (rot.getRotation() == look) return d;
            BlockData c = d.clone();
            ((Rotatable) c).setRotation(look);
            return c;
        }
        return d;
    }

    /** 고정한 칸에서 : 바라보는 쪽 벽에 붙을 수 있으면 벽, 아니면 위가 막혀 있고 천장에 달릴 수 있으면 천장 */
    private static BlockData attach(BlockData d, Block cell, BlockFace facing) {
        if (facing != null && cell.getRelative(facing).getType().isSolid()) {
            BlockData wall = wallVersion(d, facing);
            if (wall != null) return wall;
        }
        if (cell.getRelative(BlockFace.UP).getType().isSolid()) {
            BlockData ceil = ceilingVersion(d);
            if (ceil != null) return ceil;
        }
        return d;
    }

    private static final String[][] WALL_NAMES = {
            {"_CORAL_FAN", "_CORAL_WALL_FAN"}, {"_HANGING_SIGN", "_WALL_HANGING_SIGN"}, {"_SIGN", "_WALL_SIGN"},
            {"_BANNER", "_WALL_BANNER"}, {"_HEAD", "_WALL_HEAD"}, {"_SKULL", "_WALL_SKULL"}, {"_TORCH", "_WALL_TORCH"}};

    /** 벽에 붙인 모양 (toWall = 벽이 있는 쪽). 붙을 수 없으면 null */
    private static BlockData wallVersion(BlockData d, BlockFace toWall) {
        BlockFace away = toWall.getOppositeFace();
        Material m = d.getMaterial();
        String n = m.name();
        if (!n.contains("_WALL_")) {
            String wallName = null;
            if (n.equals("TORCH")) wallName = "WALL_TORCH";
            else {
                for (String[] pair : WALL_NAMES) {
                    if (n.endsWith(pair[0])) {
                        wallName = n.substring(0, n.length() - pair[0].length()) + pair[1];
                        break;
                    }
                }
            }
            Material wm = wallName == null ? null : Material.matchMaterial(wallName);
            if (wm != null && wm.isBlock()) {
                BlockData wd = wm.createBlockData();
                if (wd instanceof Directional dir && dir.getFaces().contains(away)) dir.setFacing(away);
                return wd;
            }
        }
        BlockData c = d.clone();
        if (c instanceof FaceAttachable fa) {                 // 버튼 · 레버 · 숫돌
            fa.setAttachedFace(FaceAttachable.AttachedFace.WALL);
            if (c instanceof Directional dir && dir.getFaces().contains(away)) dir.setFacing(away);
            return c;
        }
        if (n.contains("_WALL_") || m == Material.LADDER || m == Material.TRIPWIRE_HOOK) {   // 이미 벽 모양 · 사다리 · 철사 덫 갈고리
            if (c instanceof Directional dir && dir.getFaces().contains(away)) {
                dir.setFacing(away);
                return c;
            }
        }
        if (c instanceof MultipleFacing mf && mf.getAllowedFaces().contains(toWall)) {   // 덩굴 · 발광 이끼 · 스컬크 맥
            for (BlockFace f : mf.getAllowedFaces()) mf.setFace(f, false);
            mf.setFace(toWall, true);
            return c;
        }
        return null;
    }

    /** 천장에 단 모양. 달릴 수 없으면 null */
    private static BlockData ceilingVersion(BlockData d) {
        BlockData c = d.clone();
        if (c instanceof Lantern l) {
            l.setHanging(true);
            return c;
        }
        if (c instanceof Hangable h) {
            h.setHanging(true);
            return c;
        }
        if (c instanceof Bell bell) {
            bell.setAttachment(Bell.Attachment.CEILING);
            return c;
        }
        if (c instanceof FaceAttachable fa) {
            fa.setAttachedFace(FaceAttachable.AttachedFace.CEILING);
            return c;
        }
        if (c instanceof PointedDripstone pd) {
            pd.setVerticalDirection(BlockFace.DOWN);
            return c;
        }
        if (c instanceof MultipleFacing mf && mf.getAllowedFaces().contains(BlockFace.UP)) {
            for (BlockFace f : mf.getAllowedFaces()) mf.setFace(f, false);
            mf.setFace(BlockFace.UP, true);
            return c;
        }
        return null;
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    private void tick() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            State s = en.getValue();
            if (s.phase == Phase.NONE) continue;
            Player p = plugin.getServer().getPlayer(en.getKey());
            if (p == null || !owns(p) || p.isDead()) continue;
            switch (s.phase) {
                case SELECT -> {
                    if (now >= s.selectUntil) {              // 2초 안에 확정하지 못함
                        endSelect(p, s);
                        s.phase = s.swapping ? Phase.DISGUISED : Phase.NONE;
                        s.swapping = false;
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
                    } else {
                        updateAim(p, s);
                    }
                    if (s.phase == Phase.DISGUISED || s.swapping) followDisplay(p, s);
                }
                case STEALTH -> {
                    if (--s.stealthLeft <= 0) disguise(p, s);
                    else if (s.stealthLeft % 5 == 0) hideGear(p);
                }
                case DISGUISED -> followDisplay(p, s);
                default -> {
                }
            }
            plugin.getAbilityManager().showActionBar(p);
        }
        Iterator<Decoy> it = decoys.iterator();
        while (it.hasNext()) {
            Decoy d = it.next();
            if (now < d.until) continue;
            if (d.display != null) d.display.remove();
            if (d.wall != null) d.wall.remove();
            it.remove();
        }
    }

    private void followDisplay(Player p, State s) {
        if (s.fixed && s.fixAt != null) {
            Location me = p.getLocation();
            if (!me.getWorld().equals(s.fixAt.getWorld()) || me.distanceSquared(s.fixAt) > FIX_PULL * FIX_PULL) {
                Location back = s.fixAt.clone();             // 밀려나도 제자리 (시선은 그대로)
                back.setYaw(me.getYaw());
                back.setPitch(me.getPitch());
                p.teleport(back);
                p.setVelocity(new Vector());
            }
        } else if (s.display != null) {
            s.display.teleport(displayAt(p, s));
            BlockData want = faced(s.chosen, p.getFacing());       // 바라보는 쪽으로 돌림 (90도 단위)
            if (want != null && !want.equals(s.shown)) {
                s.shown = want;
                s.display.setBlock(want);
            }
        }
        if (s.display == null && s.shown != null) spawnDisplay(p, s);
        if (p.getTicksLived() % 5 == 0) hideGear(p);
    }

    // =========================================================================
    // 어그로 · 피해
    // =========================================================================

    private void rememberChasers(Player p, State s) {
        s.chasers.clear();
        for (Entity e : p.getWorld().getNearbyEntities(p.getLocation(), 64, 64, 64)) {
            if (e instanceof Mob mob && mob.getTarget() == p) s.chasers.add(mob.getUniqueId());
        }
    }

    /** 원래 쫓던 몹 · 내가 때린 몹만 나를 노림 */
    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (!(event.getTarget() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || (s.phase != Phase.STEALTH && s.phase != Phase.DISGUISED && !(s.phase == Phase.SELECT && s.swapping))) return;
        if (!s.chasers.contains(event.getEntity().getUniqueId())) event.setCancelled(true);
    }

    private static Entity attacker(Entity damager) {
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) return shooter;
        return damager;
    }

    /** 변신 중 내가 때린 대상 = 나를 노릴 수 있음 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(attacker(event.getDamager()) instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || s.phase == Phase.NONE) return;
        if (event.getEntity() instanceof Mob mob) s.chasers.add(mob.getUniqueId());
    }

    /** 충돌용 셜커 : 맞으면 취소, 변신 중인 것은 피해를 주인에게 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onWallDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Shulker sh)) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            if (en.getValue().wall != sh) continue;
            event.setCancelled(true);
            Player owner = plugin.getServer().getPlayer(en.getKey());
            if (owner == null) return;
            Entity source = event instanceof EntityDamageByEntityEvent by ? attacker(by.getDamager()) : null;
            if (source == owner) return;
            owner.setNoDamageTicks(0);
            if (source != null) owner.damage(event.getDamage(), source);
            else owner.damage(event.getDamage());
            return;
        }
        for (Decoy d : decoys) {
            if (d.wall == sh) {
                event.setCancelled(true);
                return;
            }
        }
    }

    // =========================================================================
    // 장비 숨기기 (다른 사람에게, 본인 손은 그대로 — Q 신호)
    // =========================================================================

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};

    private static void hideGear(Player p) {
        Map<EquipmentSlot, ItemStack> air = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : SLOTS) air.put(slot, new ItemStack(Material.AIR));
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, air);
        }
    }

    private static void showGear(Player p) {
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
    // 끝내기
    // =========================================================================

    /** 고르기 · 은신 · 변신 모두 끝 (남겨 둔 블록은 시간대로) */
    private void endAll(Player p, State s) {
        endSelect(p, s);
        boolean wasHidden = s.phase == Phase.STEALTH || s.phase == Phase.DISGUISED || s.swapping;
        s.phase = Phase.NONE;
        s.swapping = false;
        if (s.display != null) s.display.remove();
        s.display = null;
        if (s.wall != null) s.wall.remove();
        s.wall = null;
        s.fixed = false;
        s.fixAt = null;
        s.chosen = null;
        s.shown = null;
        s.chasers.clear();
        if (p != null) {
            Root.release(p, HOLD_SOURCE);
            PlayerSpeed.clear(p, SPEED_SOURCE);
            if (wasHidden) {
                p.removePotionEffect(PotionEffectType.INVISIBILITY);
                if (s.prevInvis != null) p.addPotionEffect(s.prevInvis);
                showGear(p);
            }
            plugin.getAbilityManager().showActionBar(p);
        }
        s.prevInvis = null;
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        State s = states.get(event.getEntity().getUniqueId());
        if (s != null && s.phase != Phase.NONE) endAll(event.getEntity(), s);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) endAll(plugin.getServer().getPlayer(en.getKey()), en.getValue());
        for (Decoy d : decoys) {
            if (d.display != null) d.display.remove();
            if (d.wall != null) d.wall.remove();
        }
        decoys.clear();
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        long now = System.currentTimeMillis();
        List<Component> parts = new ArrayList<>();
        if (s != null) {
            switch (s.phase) {
                case SELECT -> parts.add(Component.text("블록 고르기 " + String.format("%.1f", Math.max(0, s.selectUntil - now) / 1000.0) + "s · "
                        + (s.aim != null ? "좌클릭 확정" : "블록을 조준") + " · F 취소", NamedTextColor.WHITE));
                case STEALTH -> parts.add(Component.text("은신 " + String.format("%.1f", s.stealthLeft / 20.0) + "s · F 바로 변신", NamedTextColor.AQUA));
                case DISGUISED -> {
                    long wait = RELEASE_LOCK_MS.l() - (now - s.disguisedAt);
                    String name = s.chosen != null ? s.chosen.getMaterial().name().toLowerCase() : "";
                    parts.add(Component.text("변신 " + name + " · " + (s.fixed ? "고정" : "이동") + " (앉기)", NamedTextColor.AQUA));
                    parts.add(Component.text(wait > 0 ? "해제 " + String.format("%.1f", wait / 1000.0) + "s" : "F 해제",
                            wait > 0 ? NamedTextColor.GRAY : NamedTextColor.WHITE));
                }
                default -> {
                }
            }
        }
        double cd = manager.get(player, Cool.AB);
        if (cd > 0) parts.add(Component.text("변신 " + Cool.format(cd) + "s", NamedTextColor.GRAY));
        if (parts.isEmpty()) return null;
        Component out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) out = out.append(Component.text("  |  ", NamedTextColor.DARK_GRAY));
            out = out.append(parts.get(i));
        }
        return out;
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        if (manager.get(player, Cool.AB) > 0) manager.showActionBar(player);
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s != null) endAll(plugin.getServer().getPlayer(uuid), s);
    }
}
