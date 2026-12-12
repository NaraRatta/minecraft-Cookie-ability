package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 76번 - 차투랑가 (2026-11-22 다시 만듦 : 판 없음)
 *   [앉기 + F] 수 (조준 시작, F = 끝) : 커서가 가리키는 땅에 영역 표시 (나에게만 보이는 반투명 네모)
 *     가까우면 (7m 안) 폰 : 나 → 커서까지 폭 2m 로 길게 뻗은 네모 / 멀면 (24m + 마법 10당 1m 까지) 다른 기물 : 커서 자리 4×4m 네모
 *     표시 색 = 흰색 (보낼 수 있음) / 빨강 (그 기물 쿨타임 중)
 *     좌클릭 = 보내기 (연달아 가능). 기물이 내 뒤 2m · 위 1.5m 에서 나와 옆으로 살짝 휜 곡사로 날아가 두 바퀴 빙글 돌며 착지 →
 *       그 영역 안 모두에게 공격력 100%, 1초 뒤 사라짐. 보낼 때마다 백 · 흑 번갈아
 *     먼 기물 순서 = 쿨타임이 끝난 것 중 나이트 → 비숍 → 룩 → 퀸 → 킹. 쿨타임 폰 6초 · 나머지 15초 (보낼 때, 기술가속 적용), 색으로만 (검정 → 회색 → 흰색)
 *   [조준 중 Q] 주사위 3개 → 합만큼 (블록) 내가 바라보는 방향 땅에 도착 지점 표시 (나에게만, 고개를 돌리면 실시간으로 바뀜). 10초 안에
 *     [우클릭] = 내 모습이 사라지고 (다른 사람에게 숨김, 갑옷 포함) 1블록씩 "띵" 하며 빠르게 이동 → 도착 지점에서 다시 나타남. 쿨타임 30초 (cool_ab, 굴릴 때)
 */
public class Ability76_Chaturanga implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val DAMAGE = Patch.of(76, "sit F aim · left", "damage", 1.00, "DAMAGE");
    private static final Patch.Val PAWN_RANGE = Patch.of(76, "sit F aim · left", "pawn_range", 7.0, "— 임의로 정한 값");
    private static final Patch.Val MAX_RANGE = Patch.of(76, "sit F aim · left", "max_range", 24.0, "— 임의로 정한 값");
    private static final Patch.Val AP_PER_M = Patch.of(76, "sit F aim · left", "ap_per_m", 10.0, "마법 10당 1m — 임의로 정한 값");
    private static final Patch.Val PAWN_WIDTH = Patch.of(76, "sit F aim · left", "pawn_width", 2.0, "— 임의로 정한 값");
    private static final Patch.Val LAND_SIZE = Patch.of(76, "sit F aim · left", "land_size", 4.0, "— 임의로 정한 값");
    private static final Patch.Val HIT_HEIGHT = Patch.of(76, "sit F aim · left", "hit_height", 3.0, "HIT_HEIGHT");
    private static final Patch.Val PAWN_COOLDOWN = Patch.of(76, "sit F aim · left", "pawn_cooldown", 6.0, "— 임의로 정한 값");
    private static final Patch.Val PIECE_COOLDOWN = Patch.of(76, "sit F aim · left", "piece_cooldown", 15.0, "— 임의로 정한 값");
    private static final Patch.Val FLY_SPEED = Patch.of(76, "sit F aim · left", "fly_speed", 0.9, "블록/틱 — 임의로 정한 값");
    private static final Patch.Val LINGER_MS = Patch.ofInt(76, "sit F aim · left", "linger_ms", 1000, "LINGER_MS");
    private static final Patch.Val DICE = Patch.ofInt(76, "Q dice", "dice", 3, "DICE");
    private static final Patch.Val DICE_COOLDOWN = Patch.of(76, "Q dice", "dice_cooldown", 30.0, "DICE_COOLDOWN");
    private static final Patch.Val DICE_WINDOW_MS = Patch.ofInt(76, "Q dice", "dice_window_ms", 10_000, "DICE_WINDOW_MS");
    // ===== 여기까지 =====
    private static final int FLY_MIN_TICKS = 10;
    private static final double ARC_BASE = 2.0, ARC_PER_M = 0.15, BOW = 1.2;   // 곡사 높이 · 옆으로 휘는 정도 — 임의로 정한 값
    private static final int SPINS = 2;
    private static final float PIECE_SCALE = 1.0f;
    // 주사위
    private static final int DICE_ROLL_TICKS = 18;
    private static final long GUI_DROP_WINDOW_MS = 100;

    private enum Kind {
        KING("킹", "♔", "king"), PAWN("폰", "♙", "pawn"), KNIGHT("나이트", "♘", "knight"),
        BISHOP("비숍", "♗", "bishop"), ROOK("룩", "♖", "rook"), QUEEN("퀸", "♕", "queen");
        final String ko, icon, file;

        Kind(String ko, String icon, String file) {
            this.ko = ko;
            this.icon = icon;
            this.file = file;
        }
    }

    private static final Kind[] FAR_ORDER = {Kind.KNIGHT, Kind.BISHOP, Kind.ROOK, Kind.QUEEN, Kind.KING};
    private static final Kind[] BAR_ORDER = {Kind.PAWN, Kind.KNIGHT, Kind.BISHOP, Kind.ROOK, Kind.QUEEN, Kind.KING};

    /** 날아가는 기물 */
    private static final class Flight {
        Kind kind;
        CubeModel.Instance model;
        Vector from, to, side, pos;
        WaterShot water;
        double progress, range;
        Vector areaA, areaB;        // 폰 = 나 → 커서 선분 / 그 밖 = 착지 가운데 (areaA)
        boolean pawn;
        float yaw;
        int t, total;
        double arc, bow;
        long removeAt;              // 착지 뒤 사라질 시각 (0 = 날아가는 중)
    }

    private static final class State {
        boolean aiming;
        BlockDisplay area;
        boolean areaPawn;
        Vector aim;
        final long[] readyAt = new long[Kind.values().length];
        boolean white = true;
        boolean bowLeft;
        long lastClick;
        final List<Flight> flights = new ArrayList<>();
        // 주사위
        final List<CubeModel.Instance> dice = new ArrayList<>();
        int diceTick = -1;
        int[] diceValues;
        Vector[] diceFrom, diceTo;
        int diceSum;
        long diceUntil;
        BlockDisplay goal;
        // 사라져서 이동
        List<Location> dash;
        int dashIdx;
        boolean hidden;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final Map<Kind, CubeModel> white = new HashMap<>(), black = new HashMap<>();
    private final CubeModel diceModel;
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();

    public Ability76_Chaturanga(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        for (Kind k : Kind.values()) {
            white.put(k, CubeModel.load(plugin, "models/chess_" + k.file + "_white.txt"));
            black.put(k, CubeModel.load(plugin, "models/chess_" + k.file + "_black.txt"));
        }
        diceModel = CubeModel.load(plugin, "models/chess_dice.txt");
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
        return 76;
    }

    @Override
    public String name() {
        return "차투랑가";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager manager) {
        State s = state(p);
        if (s.dash != null) return true;
        if (s.aiming) {                                     // F = 끝
            stopAim(p, s);
            return true;
        }
        if (!AbilityUtil.isUtilCombo(p)) return false;      // 앉기 + F = 조준 시작
        s.aiming = true;
        p.playSound(p, Sound.BLOCK_WOODEN_BUTTON_CLICK_ON, SoundCategory.PLAYERS, 0.8f, 0.8f);
        manager.showActionBar(p);
        return true;
    }

    @Override
    public boolean onLeftClick(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s == null || !s.aiming) return false;
        if (s.dash != null) return true;
        long now = System.currentTimeMillis();
        if (now - s.lastClick < 150) return true;          // 허공 휘두름 + 엔티티 때리기가 같이 들어오는 것 막기
        s.lastClick = now;
        if (s.aim == null) return true;
        Kind k = pick(s, s.areaPawn, now);
        if (k == null) {
            p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.6f, 0.6f);
            return true;
        }
        send(p, s, k, now);
        manager.showActionBar(p);
        return true;
    }

    @Override
    public boolean onRightClick(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s == null || !s.aiming) return false;
        if (s.dash == null && s.diceSum > 0 && s.diceTick < 0 && System.currentTimeMillis() < s.diceUntil) {
            startDash(p, s);
        }
        return true;
    }

    /** 조준 중 Q = 주사위 (인벤토리 창에서 버린 것은 허용) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || !s.aiming) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        event.setCancelled(true);
        AbilityManager manager = plugin.getAbilityManager();
        if (s.diceTick >= 0 || s.dash != null) return;
        if (!manager.isReady(p, Cool.AB)) {
            manager.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        rollDice(p, s);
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

    // =========================================================================
    // 조준 · 영역 표시
    // =========================================================================

    private double maxRange(Player p) {
        return MAX_RANGE.d() + StatBridge.getMagic(p) / AP_PER_M.d();
    }

    /** 커서가 가리키는 땅 (최대 거리, 수평 거리로 자름) */
    private Vector aimPoint(Player p) {
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector d = eye.getDirection().normalize();
        double max = maxRange(p);
        RayTraceResult r = w.rayTraceBlocks(eye, d, max * 1.5, FluidCollisionMode.NEVER, true);
        Vector hit = r != null ? r.getHitPosition() : eye.toVector().add(d.clone().multiply(max));
        Vector feet = p.getLocation().toVector();
        Vector flat = hit.clone().subtract(feet).setY(0);
        if (flat.length() > max) hit = feet.clone().add(flat.normalize().multiply(max)).setY(hit.getY());
        double g = ground(w, hit.getX(), hit.getY() + 1.0, hit.getZ());
        return new Vector(hit.getX(), Double.isNaN(g) ? feet.getY() : g, hit.getZ());
    }

    private static double ground(World w, double x, double fromY, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int start = (int) Math.floor(fromY);
        for (int yy = Math.min(start, w.getMaxHeight() - 1); yy >= Math.max(w.getMinHeight(), start - 24); yy--) {
            Block b = w.getBlockAt(bx, yy, bz);
            if (!b.isPassable()) {
                BoundingBox box = b.getBoundingBox();
                return box.getVolume() > 0 ? box.getMaxY() : yy + 1;
            }
        }
        return Double.NaN;
    }

    /** +Z 를 v 쪽으로 (위아래 포함) */
    private static Quaternionf lookQuat(Vector v) {
        double h = Math.hypot(v.getX(), v.getZ());
        return new Quaternionf().rotateY((float) Math.atan2(v.getX(), v.getZ())).rotateX((float) -Math.atan2(v.getY(), h));
    }

    private void updateArea(Player p, State s, long now) {
        Vector aim = aimPoint(p);
        s.aim = aim;
        Vector feet = p.getLocation().toVector();
        double dist = aim.clone().subtract(feet).setY(0).length();
        s.areaPawn = dist <= PAWN_RANGE.d();
        boolean ready = pick(s, s.areaPawn, now) != null;
        Material mat = ready ? Material.WHITE_STAINED_GLASS : Material.RED_STAINED_GLASS;
        Location at;
        Transformation tr;
        if (s.areaPawn) {                                   // 나 → 커서 길쭉한 네모
            Vector from = feet.clone().add(new Vector(0, 0.06, 0));
            Vector seg = aim.clone().add(new Vector(0, 0.06, 0)).subtract(from);
            double len = Math.max(0.3, seg.length());
            Quaternionf q = lookQuat(seg);
            at = from.toLocation(p.getWorld());
            tr = new Transformation(q.transform(new Vector3f((float) -PAWN_WIDTH.d() / 2, 0, 0)), q,
                    new Vector3f((float) PAWN_WIDTH.d(), 0.04f, (float) len), new Quaternionf());
        } else {                                            // 착지 4×4
            Vector dir = aim.clone().subtract(feet).setY(0);
            Quaternionf q = new Quaternionf().rotateY((float) Math.atan2(dir.getX(), dir.getZ()));
            at = aim.clone().add(new Vector(0, 0.06, 0)).toLocation(p.getWorld());
            tr = new Transformation(q.transform(new Vector3f((float) -LAND_SIZE.d() / 2, 0, (float) -LAND_SIZE.d() / 2)), q,
                    new Vector3f((float) LAND_SIZE.d(), 0.04f, (float) LAND_SIZE.d()), new Quaternionf());
        }
        if (s.area == null || !s.area.isValid()) {
            final Transformation tr0 = tr;
            s.area = p.getWorld().spawn(at, BlockDisplay.class, d -> {
                d.setPersistent(false);
                d.setVisibleByDefault(false);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTeleportDuration(1);
                d.setTransformation(tr0);
            });
            p.showEntity(plugin, s.area);
        }
        if (s.area.getBlock().getMaterial() != mat) s.area.setBlock(mat.createBlockData());
        s.area.teleport(at);
        s.area.setInterpolationDelay(0);
        s.area.setInterpolationDuration(1);
        s.area.setTransformation(tr);
    }

    private void stopAim(Player p, State s) {
        s.aiming = false;
        if (s.area != null) s.area.remove();
        s.area = null;
        s.aim = null;
        clearDice(s);
        if (p != null) {
            p.playSound(p, Sound.BLOCK_WOODEN_BUTTON_CLICK_OFF, SoundCategory.PLAYERS, 0.8f, 0.8f);
            plugin.getAbilityManager().showActionBar(p);
        }
    }

    // =========================================================================
    // 기물 보내기
    // =========================================================================

    private Kind pick(State s, boolean pawn, long now) {
        if (pawn) return now >= s.readyAt[Kind.PAWN.ordinal()] ? Kind.PAWN : null;
        for (Kind k : FAR_ORDER) if (now >= s.readyAt[k.ordinal()]) return k;
        return null;
    }

    private void send(Player p, State s, Kind k, long now) {
        double haste = Math.max(0, Math.min(90, StatBridge.getSkillHaste(p)));
        double cd = k == Kind.PAWN ? PAWN_COOLDOWN.d() : PIECE_COOLDOWN.d();
        s.readyAt[k.ordinal()] = now + (long) (cd * (1 - haste / 100.0) * 1000);
        Vector fwd = AbilityUtil.horizontalForward(p);
        Vector feet = p.getLocation().toVector();
        Flight f = new Flight();
        f.kind = k;
        f.pawn = k == Kind.PAWN;
        f.from = feet.clone().subtract(fwd.clone().multiply(2)).add(new Vector(0, 1.5, 0));
        f.to = s.aim.clone();
        f.areaA = f.pawn ? feet.clone() : s.aim.clone();
        f.areaB = s.aim.clone();
        double dist = f.to.clone().subtract(f.from).setY(0).length();
        f.total = Math.max(FLY_MIN_TICKS, (int) Math.ceil(dist / FLY_SPEED.d()));
        f.arc = ARC_BASE + ARC_PER_M * dist;
        Vector dir = f.to.clone().subtract(f.from).setY(0);
        if (dir.lengthSquared() < 1e-6) dir = fwd.clone();
        dir.normalize();
        s.bowLeft = !s.bowLeft;
        f.side = new Vector(-dir.getZ(), 0, dir.getX()).multiply(s.bowLeft ? 1 : -1);
        f.bow = BOW;
        f.pos = f.from.clone();
        f.range = f.from.distance(f.to) + 2 * (f.arc + f.bow);
        f.water = new WaterShot(f.range);
        f.yaw = (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ()));
        CubeModel model = (s.white ? white : black).get(k);
        s.white = !s.white;
        f.model = model.spawn(f.from.toLocation(p.getWorld()), CubeModel.look(f.yaw, 0), PIECE_SCALE, new Vector3f(), 64f);
        s.flights.add(f);
        p.getWorld().playSound(f.from.toLocation(p.getWorld()), Sound.ENTITY_BREEZE_SHOOT, 0.8f, 1.4f);
    }

    private void tickFlight(Player p, State s, Flight f, long now) {
        World w = p.getWorld();
        if (f.removeAt > 0) return;
        f.t++;
        f.progress += f.water.speed();
        double a = Math.min(1.0, f.progress / f.total);
        Vector pos = f.from.clone().multiply(1 - a).add(f.to.clone().multiply(a))
                .add(new Vector(0, 4 * f.arc * a * (1 - a), 0))
                .add(f.side.clone().multiply(f.bow * Math.sin(Math.PI * a)));
        if (!f.water.advance(w, f.pos, pos) && (f.water.range() < f.range || f.water.speed() < WaterShot.MIN_SPEED)) {
            f.removeAt = now;
            return;
        }
        f.pos = pos;
        f.model.moveTo(pos.toLocation(w));
        float spin = (float) (360.0 * SPINS * a);
        f.model.pose(CubeModel.look(f.yaw + spin, 0), PIECE_SCALE, 1);
        if (f.t % 2 == 0) w.spawnParticle(Particle.END_ROD, pos.toLocation(w).add(0, 0.6, 0), 1, 0.1, 0.1, 0.1, 0.01);
        if (a < 1) return;
        f.model.pose(CubeModel.look(f.yaw, 0), PIECE_SCALE, 2);
        land(p, f, w);
        f.removeAt = now + LINGER_MS.l();
    }

    /** 착지 : 영역 안 모두 공격력 100% */
    private void land(Player p, Flight f, World w) {
        double dmg = StatBridge.getAttackDamage(p) * DAMAGE.d() * f.water.damage();
        Location c = f.to.toLocation(w);
        w.spawnParticle(Particle.BLOCK, c.clone().add(0, 0.2, 0), 30, 1.2, 0.1, 1.2, 0, Material.STONE.createBlockData());
        w.spawnParticle(Particle.CRIT, c.clone().add(0, 0.5, 0), 20, 1.2, 0.3, 1.2, 0.2);
        w.playSound(c, Sound.BLOCK_ANVIL_LAND, 0.7f, 1.4f);
        Vector mid = f.areaA.clone().add(f.areaB).multiply(0.5);
        double half = f.areaA.distance(f.areaB) / 2 + LAND_SIZE.d();
        for (Entity e : w.getNearbyEntities(mid.toLocation(w), half, HIT_HEIGHT.d() + 3, half)) {
            if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(p, le) || !le.isValid()) continue;
            Vector lc = le.getLocation().toVector();
            double base = Math.min(f.areaA.getY(), f.areaB.getY());
            if (lc.getY() > Math.max(f.areaA.getY(), f.areaB.getY()) + HIT_HEIGHT.d() || lc.getY() + le.getHeight() < base - 0.5) continue;
            double hw = le.getWidth() / 2;
            boolean in;
            if (f.pawn) {
                in = segDistXZ(f.areaA, f.areaB, lc) <= PAWN_WIDTH.d() / 2 + hw;
            } else {
                in = Math.abs(lc.getX() - f.to.getX()) <= LAND_SIZE.d() / 2 + hw && Math.abs(lc.getZ() - f.to.getZ()) <= LAND_SIZE.d() / 2 + hw;
            }
            if (!in) continue;
            le.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(le, dmg, p);
        }
    }

    private static double segDistXZ(Vector a, Vector b, Vector p) {
        double abx = b.getX() - a.getX(), abz = b.getZ() - a.getZ();
        double len = abx * abx + abz * abz;
        double t = len < 1e-9 ? 0 : Math.max(0, Math.min(1, ((p.getX() - a.getX()) * abx + (p.getZ() - a.getZ()) * abz) / len));
        double dx = p.getX() - (a.getX() + abx * t), dz = p.getZ() - (a.getZ() + abz * t);
        return Math.sqrt(dx * dx + dz * dz);
    }

    // =========================================================================
    // 주사위 · 사라져서 이동
    // =========================================================================

    private static Quaternionf faceUp(int v) {
        return switch (v) {
            case 6 -> new Quaternionf().rotateX((float) Math.PI);
            case 2 -> new Quaternionf().rotateX((float) Math.toRadians(-90));
            case 5 -> new Quaternionf().rotateX((float) Math.toRadians(90));
            case 3 -> new Quaternionf().rotateZ((float) Math.toRadians(90));
            case 4 -> new Quaternionf().rotateZ((float) Math.toRadians(-90));
            default -> new Quaternionf();
        };
    }

    private void rollDice(Player p, State s) {
        clearDice(s);
        s.diceValues = new int[DICE.i()];
        s.diceFrom = new Vector[DICE.i()];
        s.diceTo = new Vector[DICE.i()];
        Location eye = p.getEyeLocation();
        Vector f = AbilityUtil.horizontalForward(p), r = AbilityUtil.horizontalRight(p);
        Vector feet = p.getLocation().toVector();
        for (int i = 0; i < DICE.i(); i++) {
            s.diceValues[i] = ThreadLocalRandom.current().nextInt(1, 7);
            double side = (i - (DICE.i() - 1) / 2.0) * 1.1;
            s.diceFrom[i] = eye.toVector().add(f.clone().multiply(0.6)).add(r.clone().multiply(side * 0.3)).subtract(new Vector(0, 0.3, 0));
            Vector land = feet.clone().add(f.clone().multiply(3.0)).add(r.clone().multiply(side));
            double g = ground(p.getWorld(), land.getX(), feet.getY() + 2, land.getZ());
            land.setY((Double.isNaN(g) ? feet.getY() : g) + 0.26);
            s.diceTo[i] = land;
            s.dice.add(diceModel.spawn(s.diceFrom[i].toLocation(p.getWorld()), new Quaternionf(), 1f, new Vector3f(), 48f));
        }
        s.diceTick = 0;
        s.diceSum = 0;
        plugin.getAbilityManager().setCooldown(p, Cool.AB, DICE_COOLDOWN.d());
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 1.0f, 0.8f);
    }

    private void tickDice(Player p, State s) {
        if (s.diceTick < 0) return;
        s.diceTick++;
        double a = Math.min(1.0, s.diceTick / (double) DICE_ROLL_TICKS);
        for (int i = 0; i < s.dice.size(); i++) {
            CubeModel.Instance d = s.dice.get(i);
            Vector pos = s.diceFrom[i].clone().multiply(1 - a).add(s.diceTo[i].clone().multiply(a)).add(new Vector(0, 4.4 * a * (1 - a), 0));
            d.moveTo(pos.toLocation(p.getWorld()));
            Quaternionf rot = a < 1 ? new Quaternionf().rotateXYZ((float) (s.diceTick * 0.55 + i), (float) (s.diceTick * 0.3), (float) (s.diceTick * 0.42 + i * 2))
                    : faceUp(s.diceValues[i]);
            d.pose(rot, 1f, a < 1 ? 1 : 3);
        }
        if (s.diceTick == DICE_ROLL_TICKS) {
            int sum = 0;
            for (int v : s.diceValues) sum += v;
            s.diceSum = sum;
            s.diceUntil = System.currentTimeMillis() + DICE_WINDOW_MS.l();
            s.diceTick = -1;
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_WOOD_HIT, 1.0f, 1.3f);
        }
    }

    /** 바라보는 수평 방향으로 sum 블록 — 블록마다 땅 높이 (없으면 이전 높이) */
    private List<Location> dashPath(Player p, int sum) {
        List<Location> out = new ArrayList<>();
        World w = p.getWorld();
        Location start = p.getLocation();
        Vector dir = AbilityUtil.horizontalForward(p);
        double y = start.getY();
        for (int i = 1; i <= sum; i++) {
            Vector v = start.toVector().add(dir.clone().multiply(i));
            double g = ground(w, v.getX(), y + 2.5, v.getZ());
            if (!Double.isNaN(g) && Math.abs(g - y) <= 3) y = g;
            Location l = new Location(w, v.getX(), y, v.getZ());
            out.add(l);
        }
        return out;
    }

    /** 도착 지점 표시 (나에게만, 고개를 돌리면 실시간) */
    private void updateGoal(Player p, State s) {
        if (s.diceSum <= 0 || s.diceTick >= 0 || s.dash != null) {
            if (s.goal != null) s.goal.remove();
            s.goal = null;
            return;
        }
        List<Location> path = dashPath(p, s.diceSum);
        Location end = path.get(path.size() - 1).clone().add(0, 0.05, 0);
        if (s.goal == null || !s.goal.isValid()) {
            s.goal = p.getWorld().spawn(end, BlockDisplay.class, d -> {
                d.setBlock(Material.LIGHT_BLUE_STAINED_GLASS.createBlockData());
                d.setPersistent(false);
                d.setVisibleByDefault(false);
                d.setBrightness(new Display.Brightness(15, 15));
                d.setTeleportDuration(1);
                d.setTransformation(new Transformation(new Vector3f(-0.6f, 0, -0.6f), new Quaternionf(), new Vector3f(1.2f, 0.06f, 1.2f), new Quaternionf()));
            });
            p.showEntity(plugin, s.goal);
        }
        s.goal.teleport(end);
        if (s.diceTick < 0 && (System.currentTimeMillis() / 250) % 2 == 0) {
            p.spawnParticle(Particle.END_ROD, end.clone().add(0, 0.3, 0), 1, 0.2, 0.1, 0.2, 0.01);
        }
    }

    private void startDash(Player p, State s) {
        s.dash = dashPath(p, s.diceSum);
        s.dashIdx = 0;
        clearDice(s);
        hide(p, s, true);
        p.playSound(p, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, SoundCategory.PLAYERS, 0.8f, 1.4f);
    }

    private void tickDash(Player p, State s) {
        if (s.dash == null) return;
        Location to = s.dash.get(s.dashIdx).clone();
        to.setYaw(p.getLocation().getYaw());
        to.setPitch(p.getLocation().getPitch());
        p.teleport(to);
        p.setFallDistance(0);
        p.playSound(p, Sound.BLOCK_NOTE_BLOCK_BELL, SoundCategory.PLAYERS, 0.7f, (float) (1.0 + 0.6 * s.dashIdx / Math.max(1, s.dash.size() - 1)));
        s.dashIdx++;
        if (s.dashIdx < s.dash.size()) return;
        s.dash = null;
        hide(p, s, false);
        p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1, 0), 25, 0.3, 0.7, 0.3, 0.05);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.0f, 1.0f);
    }

    /** 다른 사람에게 숨김 (갑옷 · 손 아이템 포함, 투명화 효과 X) + 몹이 노리지 않음 */
    private void hide(Player p, State s, boolean on) {
        if (s.hidden == on) return;
        s.hidden = on;
        for (Player o : plugin.getServer().getOnlinePlayers()) {
            if (o == p) continue;
            if (on) o.hidePlayer(plugin, p);
            else o.showPlayer(plugin, p);
        }
        if (on) {
            for (Entity e : p.getNearbyEntities(48, 48, 48)) if (e instanceof Mob mob && mob.getTarget() == p) mob.setTarget(null);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (!(event.getTarget() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.hidden) event.setCancelled(true);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player joined = event.getPlayer();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            if (!en.getValue().hidden) continue;
            Player h = plugin.getServer().getPlayer(en.getKey());
            if (h != null && h != joined) joined.hidePlayer(plugin, h);
        }
    }

    private void clearDice(State s) {
        for (CubeModel.Instance d : s.dice) d.remove();
        s.dice.clear();
        s.diceTick = -1;
        s.diceSum = 0;
        if (s.goal != null) s.goal.remove();
        s.goal = null;
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    private void tickAll() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : new HashMap<>(states).entrySet()) {
            Player p = plugin.getServer().getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null) continue;
            if (p.isDead() || !owns(p)) {
                stopAll(p, s);
                continue;
            }
            Iterator<Flight> it = s.flights.iterator();
            while (it.hasNext()) {
                Flight f = it.next();
                tickFlight(p, s, f, now);
                if (f.removeAt > 0 && now >= f.removeAt) {
                    f.model.location().getWorld().spawnParticle(Particle.POOF, f.model.location().add(0, 1, 0), 8, 0.3, 0.5, 0.3, 0.02);
                    f.model.remove();
                    it.remove();
                }
            }
            tickDash(p, s);
            if (!s.aiming) continue;
            if (s.dash == null) updateArea(p, s, now);
            tickDice(p, s);
            if (s.diceSum > 0 && s.diceTick < 0 && now >= s.diceUntil && s.dash == null) clearDice(s);
            updateGoal(p, s);
            plugin.getAbilityManager().showActionBar(p);
        }
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        long now = System.currentTimeMillis();
        boolean anyCd = false;
        if (s != null) for (long t : s.readyAt) if (t > now) anyCd = true;
        boolean aiming = s != null && s.aiming;
        if (!aiming && !anyCd && manager.get(player, Cool.AB) <= 0) return null;
        Component bar = Component.empty();
        for (Kind k : BAR_ORDER) {                          // 쿨타임 = 색으로만 (검정 → 회색 → 흰색)
            long left = s == null ? 0 : s.readyAt[k.ordinal()] - now;
            double full = (k == Kind.PAWN ? PAWN_COOLDOWN.d() : PIECE_COOLDOWN.d()) * 1000;
            double frac = left / full;
            NamedTextColor col = left <= 0 ? NamedTextColor.WHITE : frac > 0.66 ? NamedTextColor.BLACK
                    : frac > 0.33 ? NamedTextColor.DARK_GRAY : NamedTextColor.GRAY;
            bar = bar.append(Component.text(k.icon + " ", col));
        }
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        if (aiming) {
            if (s.dash != null) bar = bar.append(sep).append(Component.text("이동 중", NamedTextColor.AQUA));
            else if (s.diceSum > 0) bar = bar.append(sep).append(Component.text("주사위 " + s.diceSum + " (" + Cool.format(Math.max(0, (s.diceUntil - now) / 1000.0)) + "s) 우클릭 - 이동", NamedTextColor.AQUA));
            else bar = bar.append(sep).append(Component.text("좌클릭 - 보내기", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                    .append(Component.text(" | Q - 주사위", manager.get(player, Cool.AB) > 0 ? NamedTextColor.DARK_GRAY : NamedTextColor.GRAY))
                    .append(Component.text(" | F - 끝", NamedTextColor.WHITE));
        }
        if (manager.get(player, Cool.AB) > 0) bar = bar.append(sep).append(Component.text("주사위 " + Cool.format(manager.get(player, Cool.AB)) + "s", NamedTextColor.GRAY));
        return bar;
    }

    // =========================================================================
    // 초기화 · 퇴장
    // =========================================================================

    private void stopAll(Player p, State s) {
        if (s.aiming) stopAim(p, s);
        clearDice(s);
        for (Flight f : s.flights) f.model.remove();
        s.flights.clear();
        s.dash = null;
        if (p != null) hide(p, s, false);
        else s.hidden = false;
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s != null) stopAll(plugin.getServer().getPlayer(uuid), s);
        lastInventoryClick.remove(uuid);
    }

    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s != null) stopAll(plugin.getServer().getPlayer(uuid), s);
    }

    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s == null) return;
        for (int i = 0; i < s.readyAt.length; i++) if (s.readyAt[i] > 0) s.readyAt[i] += offlineMs;
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) stopAll(plugin.getServer().getPlayer(en.getKey()), en.getValue());
    }
}
