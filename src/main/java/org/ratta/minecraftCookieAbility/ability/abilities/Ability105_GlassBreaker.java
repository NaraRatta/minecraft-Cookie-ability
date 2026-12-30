package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import io.papermc.paper.math.Position;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.type.Wall;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Slime;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.HotbarWheel;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.ShotTouch;
import org.ratta.minecraftCookieAbility.ability.SprintDash;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 105번 - 유리브레이커 (Claude, 2026-12-21)   [유틸: 앉기 + F]
 *   [앉기 + F] 유리권총 : 든 칸이 유리권총으로 (다시 누르거나 칸을 바꾸면 해제, 원래 아이템이 돌아옴). 탄약 없음
 *     [좌클릭] 사격 : 무장 직전 공격력 60%, 초속 190m, 최대 120m. 간격 2.5초 (빠른 장전 1단계당 -0.6초, 공격속도 비례)
 *       유리 (진짜 · 가짜) 를 통과하고, 통과한 뒤 맞히면 피해 +100%. 내 유리 벽은 깨지고 +120%, 그렇게 맞히면 다음 사격까지 1초 단축
 *       쏠 때마다 공용 대시 쿨타임 초기화. 활 · 석궁을 들고 무장하면 활 공격력 기준
 *       관통 1단계당 1명 더 (공용 규칙), 무한 = 15초마다 한 번, 유리를 통과해 맞히면 사격 대기 초기화
 *     [우클릭] 능력 X → 문 · 다락문 · 버튼 등은 그대로 상호작용
 *     [Q] 유리 세상 (쿨타임 60초, 쓴 순간부터) : 땅에 서서, 밟은 블록부터 반경 22m + 마법 10당 1m 안 블록이 나에게만 유리로 보임. 끝나면 바깥부터 빠르게 원상복구
 *     [F] 유리 벽 (쿨타임 15초) : 자리를 골라 좌클릭 → 7 × 4 유리판. 30초 뒤 사라짐. 남의 공격 · 능력 · 광역 · 화살 · 폭발에 맞은 칸만 깨짐 (칸마다 따로)
 */
public class Ability105_GlassBreaker implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val SHOT_RATIO = Patch.of(105, "sit F gun", "shot_ratio", 0.60, "공격력 60%");
    private static final Patch.Val SHOT_SPEED = Patch.of(105, "sit F gun", "shot_speed", 190, "초속 (m)");
    private static final Patch.Val SHOT_RANGE = Patch.of(105, "sit F gun", "shot_range", 120, "최대 사거리");
    private static final Patch.Val SHOT_GAP_MS = Patch.ofInt(105, "sit F gun", "shot_gap_ms", 2500, "사격 간격 (공격속도 비례)");
    private static final Patch.Val QUICK_MS = Patch.ofInt(105, "sit F gun", "quick_ms", 600, "빠른 장전 1단계당 줄어드는 간격 (3단계까지)");
    private static final Patch.Val GLASS_MULT = Patch.of(105, "sit F gun", "glass_mult", 2.0, "유리를 통과한 뒤 피해 배율 (1배 증가)");
    private static final Patch.Val WALL_MULT = Patch.of(105, "sit F gun", "wall_mult", 2.2, "내 유리 벽을 깬 뒤 피해 배율 (1.2배 증가)");
    private static final Patch.Val WALL_REFUND_MS = Patch.ofInt(105, "sit F gun", "wall_refund_ms", 1000, "내 유리 벽을 깨고 맞히면 다음 사격 단축");
    private static final Patch.Val INFINITY_SEC = Patch.of(105, "sit F gun", "infinity_sec", 15, "무한 인챈트 : 유리를 통과해 맞히면 사격 대기 초기화, 이 시간마다 한 번");
    private static final Patch.Val VIEW_COOLDOWN = Patch.of(105, "Q view", "view_cooldown", 60, "쿨타임 (cool_ac)");
    private static final Patch.Val VIEW_RADIUS = Patch.of(105, "Q view", "view_radius", 22, "반경 (마법 포함 최대 36)");
    private static final Patch.Val VIEW_RADIUS_PER_10AP = Patch.of(105, "Q view", "view_radius_per_10ap", 1, "마법 10당 늘어나는 반경");
    private static final Patch.Val VIEW_SPREAD = Patch.of(105, "Q view", "view_spread", 8, "번지는 속도 (m/초) — 임의로 정한 값");
    private static final Patch.Val VIEW_SEC = Patch.of(105, "Q view", "view_sec", 12, "지속시간 (쓴 순간부터) — 임의로 정한 값");
    private static final Patch.Val VIEW_BACK_SEC = Patch.of(105, "Q view", "view_back_sec", 0.4, "원상복구에 걸리는 시간 — 임의로 정한 값");
    private static final Patch.Val WALL_COOLDOWN = Patch.of(105, "F wall", "wall_cooldown", 15, "쿨타임 (cool_ab) — 임의로 정한 값");
    private static final Patch.Val WALL_SEC = Patch.of(105, "F wall", "wall_sec", 30, "유지 시간");
    private static final Patch.Val WALL_WIDTH = Patch.ofInt(105, "F wall", "wall_width", 7, "폭");
    private static final Patch.Val WALL_HEIGHT = Patch.ofInt(105, "F wall", "wall_height", 4, "높이");
    private static final Patch.Val WALL_REACH = Patch.of(105, "F wall", "wall_reach", 15, "놓을 수 있는 거리 — 임의로 정한 값");
    private static final Patch.Val WALL_NO_SHOT_MS = Patch.ofInt(105, "F wall", "wall_no_shot_ms", 200, "세운 뒤 이 시간 동안 사격 X (세우는 클릭에 총이 나가지 않게)");
    // ===== 여기까지 =====
    private static final double HIT_RADIUS = 0.1;
    private static final long MIN_GAP_MS = 250;                // 아무리 빨라도 — 임의로 정한 값
    private static final double AIM_MIN = 2, AIM_START = 5, AIM_STEP = 0.4;
    private static final int MAX_RADIUS = 36;
    private static final float GUN_SCALE = 0.5f;                  // 모델 26px → 약 0.8블록
    private static final double GUN_RIGHT = 0.36, GUN_DOWN = 0.36, GUN_FWD = 0.55, MUZZLE_FWD = 0.68, MUZZLE_UP = 0.12, RECOIL_DEG = 22, RECOIL_DECAY = 0.7;
    private static final TextColor GLASS_BLUE = TextColor.color(0xA8E6FF);
    private static final Particle.DustOptions TRAIL_DUST = new Particle.DustOptions(Color.fromRGB(0xBFEFFF), 0.6f);
    private static final String PROXY_TAG = "cookie_glass_proxy";
    private static final BlockData GLASS = Material.GLASS.createBlockData();
    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};
    private static final Set<Material> GLASSES = new HashSet<>();
    /** 가까운 순서로 줄 세운 상대 좌표 {x, y, z} (반경 MAX_RADIUS) */
    private static List<int[]> offsets;

    static {
        for (Material m : Material.values()) {
            String n = m.name();
            if (!n.startsWith("LEGACY_") && m.isBlock() && (n.endsWith("GLASS") || n.endsWith("GLASS_PANE"))) GLASSES.add(m);
        }
    }

    private static final class State {
        boolean on;
        int slot;
        ItemStack main;
        double atk;
        long nextShot, infinityReady, noShotUntil;
        int dropTick = -100;
        double recoil;
        CubeModel.Instance gun;
        boolean restoreOnRespawn;
        boolean aiming;
        double aimDist = AIM_START;
        boolean rcReleased;
        GlassWall wall;
        View view;
    }

    /** 나에게만 보이는 유리 세상 */
    private static final class View {
        World world;
        int x, y, z;                    // 시작 블록
        int start;                      // 시작 틱
        int next;                       // 다음에 볼 offsets 번호
        double radius;
        boolean back;                   // 되돌리는 중
        int perTick;
        final LinkedHashMap<Block, BlockData> fakes = new LinkedHashMap<>();   // 번진 순서대로
        List<Block> order;              // 되돌릴 때
    }

    /** 유리 벽 */
    private static final class GlassWall {
        UUID owner;
        World world;
        final Map<Block, BlockData> old = new LinkedHashMap<>();
        final Map<Block, Slime> proxies = new HashMap<>();       // 칸마다 광역 판정용 몸
        int until;
        boolean gone;
    }

    private static final class Bullet {
        UUID owner;
        World world;
        Vector pos, dir, tracer;
        double travelled;
        double damage;
        ItemStack weapon;
        WaterShot water;
        AbilityUtil.Pierce pierce;
        boolean glass, wall, refunded;
    }

    /** 총알 길 위의 유리 (at = 거리, wall = 유리 벽이면) */
    private record Pane(double at, GlassWall wall, Block block) {
    }

    private final MinecraftCookieAbility plugin;
    private final CubeModel gunModel;
    private final Map<UUID, State> states = new HashMap<>();
    private final Map<Block, GlassWall> wallBlocks = new HashMap<>();
    private final List<Bullet> bullets = new ArrayList<>();
    private final NamespacedKey itemKey, savedMain, savedSlot;

    public Ability105_GlassBreaker(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        itemKey = new NamespacedKey(plugin, "glass_item");
        savedMain = new NamespacedKey(plugin, "glass_saved_main");
        savedSlot = new NamespacedKey(plugin, "glass_saved_slot");
        offsets();                                               // 처음 쓸 때 멈칫하지 않게 미리
        gunModel = CubeModel.load(plugin, "models/glass_pistol.txt");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 105;
    }

    @Override
    public String name() {
        return "유리브레이커";
    }

    private State state(UUID id) {
        return states.computeIfAbsent(id, k -> new State());
    }

    private boolean ours(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(itemKey, PersistentDataType.STRING);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        State s = state(p.getUniqueId());
        if (s.aiming) {
            endAim(p, s);
            return true;
        }
        if (AbilityUtil.isUtilCombo(p)) {
            if (s.on) unequip(p, s);
            else equip(p, s);
            return true;
        }
        if (!s.on) return false;
        if (!m.isReady(p, Cool.AB)) {
            m.coolSound(p);
            return true;
        }
        s.aiming = true;
        s.aimDist = Math.min(AIM_START, WALL_REACH.d());
        s.rcReleased = false;
        m.showActionBar(p);
        return true;
    }

    @Override
    public boolean onLeftClick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null || !s.on) return false;
        if (Bukkit.getCurrentTick() - s.dropTick <= 1) return true;      // Q 를 누를 때 같이 오는 팔 휘두르기
        if (s.aiming) placeWall(p, s, m);
        else shoot(p, s);
        return true;
    }

    /** 문 · 버튼 같은 블록은 여기까지 안 옴 (AbilityListener) → 그대로 상호작용. 그 밖 = 석궁이 쏘이지 않게 막음 */
    @Override
    public boolean onRightClick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        return s != null && s.on;
    }

    /** Q = 유리 세상 (무장 중) */
    @EventHandler(priority = EventPriority.HIGH)
    public void onDrop(PlayerDropItemEvent event) {
        if (!ours(event.getItemDrop().getItemStack())) return;
        event.setCancelled(true);
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || !s.on) return;
        s.dropTick = Bukkit.getCurrentTick();
        AbilityManager m = plugin.getAbilityManager();
        if (AbilityUtil.isSilenced(p)) return;
        if (!m.isReady(p, Cool.AC) || s.view != null) {
            m.coolSound(p);
            return;
        }
        startView(p, s, m);
    }

    // =========================================================================
    // 무장 · 해제
    // =========================================================================

    private void equip(Player p, State s) {
        PlayerInventory inv = p.getInventory();
        s.slot = inv.getHeldItemSlot();
        ItemStack cur = inv.getItem(s.slot);
        s.main = cur == null || cur.getType().isAir() ? null : cur.clone();
        s.atk = StatBridge.getBowAttack(p, s.main);                 // 활 · 석궁이면 활 공격력, 아니면 평소 공격력
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (s.main != null) pdc.set(savedMain, PersistentDataType.BYTE_ARRAY, s.main.serializeAsBytes());
        pdc.set(savedSlot, PersistentDataType.INTEGER, s.slot);
        inv.setItem(s.slot, gunItem());
        AbilityUtil.setStanceWeapon(p.getUniqueId(), s.main);
        AbilityUtil.setStashed(p.getUniqueId(), true);
        s.on = true;
        s.recoil = 0;
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.4f);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_GLASS_PLACE, 0.8f, 1.5f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void unequip(Player p, State s) {
        if (!s.on) return;
        if (s.aiming) endAim(p, s);
        s.on = false;
        removeGun(s);
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (ours(inv.getItem(i))) inv.setItem(i, null);
        if (s.main != null && s.main.getAmount() > 0) {
            ItemStack cur = inv.getItem(s.slot);
            if (cur == null || cur.getType().isAir()) inv.setItem(s.slot, s.main);
            else giveOrDrop(p, s.main);
        }
        s.main = null;
        clearSaved(p);
        AbilityUtil.setStanceWeapon(p.getUniqueId(), null);
        AbilityUtil.setStashed(p.getUniqueId(), false);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_GLASS_HIT, 0.8f, 1.2f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private static void giveOrDrop(Player p, ItemStack it) {
        for (ItemStack left : p.getInventory().addItem(it).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
    }

    private void clearSaved(Player p) {
        p.getPersistentDataContainer().remove(savedMain);
        p.getPersistentDataContainer().remove(savedSlot);
    }

    /** 장전된 석궁 (모양 숨김) = 다른 사람에게 총을 든 자세로 보임. 총 모양은 블록 디스플레이 */
    private ItemStack gunItem() {
        ItemStack it = new ItemStack(Material.CROSSBOW);
        CrossbowMeta cm = (CrossbowMeta) it.getItemMeta();
        cm.addChargedProjectile(new ItemStack(Material.ARROW));
        it.setItemMeta(cm);
        ItemMeta meta = it.getItemMeta();
        meta.customName(Component.text("유리권총", GLASS_BLUE).decoration(TextDecoration.ITALIC, false));
        meta.setItemModel(NamespacedKey.minecraft("air"));
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "gun");
        it.setItemMeta(meta);
        return it;
    }

    private static Location gunAt(Player p, double extraForward, double extraUp) {
        Location eye = p.getEyeLocation();
        Vector3f off = CubeModel.look(eye.getYaw(), eye.getPitch())
                .transform(new Vector3f((float) -GUN_RIGHT, (float) (extraUp - GUN_DOWN), (float) (GUN_FWD + extraForward)));
        return eye.add(off.x, off.y, off.z);
    }

    private void updateGun(Player p, State s) {
        s.recoil *= RECOIL_DECAY;
        Location at = gunAt(p, 0, 0);
        Location eye = p.getEyeLocation();
        Quaternionf rot = CubeModel.look(eye.getYaw(), (float) (eye.getPitch() - RECOIL_DEG * s.recoil));
        if (s.gun != null && (!s.gun.isValid() || s.gun.location().getWorld() != p.getWorld())) removeGun(s);
        if (s.gun == null) {
            s.gun = gunModel.spawn(at, rot, GUN_SCALE, new Vector3f(), 1.5f);
            return;
        }
        s.gun.moveTo(at);
        s.gun.pose(rot, GUN_SCALE, 1);
    }

    private static void removeGun(State s) {
        if (s.gun != null) s.gun.remove();
        s.gun = null;
    }

    // =========================================================================
    // 사격
    // =========================================================================

    private static long gap(Player p, State s) {
        int quick = s.main == null ? 0 : Math.min(3, s.main.getEnchantmentLevel(Enchantment.QUICK_CHARGE));
        return Math.max(MIN_GAP_MS, AbilityUtil.attackInterval(p, Math.max(0, SHOT_GAP_MS.i() - QUICK_MS.i() * quick)));
    }

    private void shoot(Player p, State s) {
        long now = System.currentTimeMillis();
        if (now < s.nextShot || now < s.noShotUntil) return;
        s.nextShot = now + gap(p, s);
        s.recoil = 1;
        AbilityUtil.useWear(p, s.main);
        SprintDash.resetCooldown(p);
        Bullet b = new Bullet();
        b.owner = p.getUniqueId();
        b.world = p.getWorld();
        b.pos = p.getEyeLocation().toVector();
        b.dir = p.getEyeLocation().getDirection().normalize();
        b.damage = s.atk * SHOT_RATIO.d();
        b.weapon = s.main == null ? null : s.main.clone();
        b.water = new WaterShot(SHOT_RANGE.d());
        b.pierce = new AbilityUtil.Pierce(p);
        Location muzzle = gunAt(p, MUZZLE_FWD, MUZZLE_UP);
        b.tracer = muzzle.toVector();
        World w = b.world;
        w.spawnParticle(Particle.END_ROD, muzzle, 5, 0.04, 0.04, 0.04, 0.04);
        w.playSound(muzzle, Sound.BLOCK_GLASS_BREAK, 0.7f, 1.9f);
        w.playSound(muzzle, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f, 1.7f);
        w.playSound(muzzle, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1f, 1.6f);
        if (tickBullet(b)) bullets.add(b);
    }

    /** 한 틱 날아감. false = 끝 */
    private boolean tickBullet(Bullet b) {
        Player owner = Bukkit.getPlayer(b.owner);
        if (owner == null) return false;
        World w = b.world;
        double step = Math.min(SHOT_SPEED.d() / 20 * b.water.speed(), SHOT_RANGE.d() - b.travelled);
        if (step <= 1e-6) return false;
        Vector far = at(b, step);
        if (!w.isChunkLoaded(far.getBlockX() >> 4, far.getBlockZ() >> 4)) return false;
        State s = states.get(b.owner);

        // 1) 블록 : 유리는 지나가며 기록, 그 밖의 블록에서 멈춤
        List<Pane> panes = new ArrayList<>();
        double stop = step, from = 0;
        Block solid = null;
        for (int i = 0; i < 64 && from < step; i++) {
            RayTraceResult rt = w.rayTraceBlocks(at(b, from).toLocation(w), b.dir, step - from, FluidCollisionMode.NEVER, true);
            if (rt == null || rt.getHitBlock() == null) break;
            Block hit = rt.getHitBlock();
            double d = from + rt.getHitPosition().distance(at(b, from));
            GlassWall gw = wallBlocks.get(hit);
            boolean fake = s != null && s.view != null && s.view.world == w && s.view.fakes.containsKey(hit);
            if (gw == null && !fake && !GLASSES.contains(hit.getType())) {
                stop = d;
                solid = hit;
                break;
            }
            panes.add(new Pane(d, gw, hit));
            from = Math.max(d, exit(b, hit)) + 1e-3;
        }

        // 2) 대상 : 가까운 순서로 (관통 인챈트면 계속)
        boolean done = solid != null;
        double cur = 0;
        int seen = 0;
        while (cur < stop) {
            RayTraceResult rt = w.rayTraceEntities(at(b, cur).toLocation(w), b.dir, stop - cur, HIT_RADIUS,
                    e -> AbilityUtil.canHit(b.owner, e) && !e.getScoreboardTags().contains(PROXY_TAG) && b.pierce.fresh(e));
            if (rt == null || !(rt.getHitEntity() instanceof LivingEntity le)) break;
            double d = cur + rt.getHitPosition().distance(at(b, cur));
            seen = pass(b, panes, seen, d);
            Vector hitAt = rt.getHitPosition();
            double mult = b.wall ? WALL_MULT.d() : b.glass ? GLASS_MULT.d() : 1;
            try (var look = DamageLook.special(owner, b.glass || b.wall)) {
                AbilityUtil.bowDamage(le, b.damage * b.water.damage() * b.pierce.mult() * mult, owner, b.weapon,
                        AbilityUtil.Kind.PROJECTILE, at(b, Math.max(0, d - 0.5)));
            }
            if (b.wall && !b.refunded && s != null) {             // 내 유리 벽을 깨고 맞힘 = 다음 사격 1초 단축
                b.refunded = true;
                s.nextShot -= WALL_REFUND_MS.i();
            }
            long ms = System.currentTimeMillis();                 // 무한 : 유리를 통과해 맞힘 = 사격 대기 초기화 (15초마다 한 번)
            if (b.glass && s != null && b.weapon != null && b.weapon.getEnchantmentLevel(Enchantment.INFINITY) > 0 && ms >= s.infinityReady) {
                s.infinityReady = ms + Math.round(INFINITY_SEC.d() * 1000);
                s.nextShot = 0;
                owner.playSound(owner.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 1f, 1.8f);
            }
            w.spawnParticle(Particle.CRIT, hitAt.getX(), hitAt.getY(), hitAt.getZ(), 8, 0.1, 0.1, 0.1, 0.2);
            if (mult > 1) {
                w.spawnParticle(Particle.BLOCK, hitAt.getX(), hitAt.getY(), hitAt.getZ(), 20, 0.2, 0.2, 0.2, 0.1, GLASS);
                owner.playSound(owner.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_BREAK, 1f, 1.5f);
            }
            if (!b.pierce.after(le)) {
                stop = d;
                done = true;
                solid = null;
                break;
            }
            cur = d + 1e-3;
        }
        pass(b, panes, seen, stop);

        Vector end = at(b, stop);
        trail(b, end);
        if (solid != null) {
            w.spawnParticle(Particle.BLOCK, end.getX(), end.getY(), end.getZ(), 6, 0.05, 0.05, 0.05, 0, solid.getBlockData());
            w.playSound(end.toLocation(w), Sound.BLOCK_GLASS_HIT, 0.7f, 1.4f);
        }
        boolean alive = b.water.advance(w, b.pos, end);          // 물 · 문 · 버튼
        b.pos = end;
        b.travelled += stop;
        return !done && alive && b.travelled < SHOT_RANGE.d() - 1e-6;
    }

    private static Vector at(Bullet b, double d) {
        return b.pos.clone().add(b.dir.clone().multiply(d));
    }

    /** seen 번째부터 거리 upTo 까지의 유리를 지난 것으로. 벽이면 그 칸이 깨짐 */
    private int pass(Bullet b, List<Pane> panes, int seen, double upTo) {
        while (seen < panes.size() && panes.get(seen).at() <= upTo) {
            Pane pn = panes.get(seen++);
            b.glass = true;
            if (pn.wall() == null) continue;
            if (pn.wall().owner.equals(b.owner)) b.wall = true;
            crack(pn.wall(), pn.block());
        }
        return seen;
    }

    /** 총알이 이 칸을 빠져나가는 거리 */
    private static double exit(Bullet b, Block cell) {
        double t = Double.MAX_VALUE;
        double[] p = {b.pos.getX(), b.pos.getY(), b.pos.getZ()}, d = {b.dir.getX(), b.dir.getY(), b.dir.getZ()};
        int[] c = {cell.getX(), cell.getY(), cell.getZ()};
        for (int i = 0; i < 3; i++) if (Math.abs(d[i]) > 1e-9) t = Math.min(t, ((d[i] > 0 ? c[i] + 1 : c[i]) - p[i]) / d[i]);
        return t;
    }

    private static void trail(Bullet b, Vector end) {
        Vector seg = end.clone().subtract(b.tracer);
        double len = seg.length();
        for (double d = 0; d < len; d += 0.6) {
            Vector q = b.tracer.clone().add(seg.clone().multiply(d / len));
            b.world.spawnParticle(Particle.DUST, q.getX(), q.getY(), q.getZ(), 1, 0, 0, 0, 0, TRAIL_DUST);
        }
        b.tracer = end.clone();
    }

    // =========================================================================
    // Q 유리 세상 (나에게만 보이는 가상 블록)
    // =========================================================================

    private static List<int[]> offsets() {
        if (offsets != null) return offsets;
        List<int[]> l = new ArrayList<>();
        int r = MAX_RADIUS;
        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) if (x * x + y * y + z * z <= r * r) l.add(new int[]{x, y, z});
            }
        }
        l.sort(Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1] + o[2] * o[2]));
        return offsets = l;
    }

    private void startView(Player p, State s, AbilityManager m) {
        Block ground = groundOf(p);
        if (ground == null) {
            m.flashError(p, "땅에 서 있어야 합니다");
            return;
        }
        View v = new View();
        v.world = p.getWorld();
        v.x = ground.getX();
        v.y = ground.getY();
        v.z = ground.getZ();
        v.start = Bukkit.getCurrentTick();
        v.radius = Math.min(MAX_RADIUS, VIEW_RADIUS.d() + Math.floor(StatBridge.getMagic(p) / 10) * VIEW_RADIUS_PER_10AP.d());
        s.view = v;
        m.setCooldown(p, Cool.AC, VIEW_COOLDOWN.d());
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.5f, 0.8f);
        p.playSound(p.getLocation(), Sound.BLOCK_GLASS_PLACE, 1f, 0.6f);
        m.showActionBar(p);
    }

    /** 밟고 있는 블록 (발 모서리까지 봄). 공중이면 null */
    private static Block groundOf(Player p) {
        BoundingBox bb = p.getBoundingBox();
        World w = p.getWorld();
        int y = (int) Math.floor(bb.getMinY() - 0.05);
        Block mid = w.getBlockAt(p.getLocation().getBlockX(), y, p.getLocation().getBlockZ());
        if (!mid.isPassable()) return mid;
        for (double x : new double[]{bb.getMinX(), bb.getMaxX()}) {
            for (double z : new double[]{bb.getMinZ(), bb.getMaxZ()}) {
                Block b = w.getBlockAt((int) Math.floor(x), y, (int) Math.floor(z));
                if (!b.isPassable()) return b;
            }
        }
        return null;
    }

    /** 이 블록이 어떤 유리로 보일지 (null = 그대로) */
    private static BlockData fakeOf(Block b) {
        Material m = b.getType();
        if (m.isAir() || GLASSES.contains(m) || m == Material.BARRIER || m == Material.MOVING_PISTON) return null;
        if (m.isOccluding() || Tag.LEAVES.isTagged(m)) return GLASS;
        if (!m.isSolid()) return null;
        BlockData data = b.getBlockData();
        boolean thin = data instanceof MultipleFacing && (Tag.FENCES.isTagged(m) || m.name().endsWith("_BARS"));
        if (thin || data instanceof Wall) {
            MultipleFacing pane = (MultipleFacing) Material.GLASS_PANE.createBlockData();
            for (BlockFace f : SIDES) {
                pane.setFace(f, data instanceof Wall wl ? wl.getHeight(f) != Wall.Height.NONE : ((MultipleFacing) data).hasFace(f));
            }
            return pane;
        }
        // 꽉 찬 칸만 (계단 · 반블록 · 문은 부딪히는 모양이 달라서 X)
        Collection<BoundingBox> boxes = b.getCollisionShape().getBoundingBoxes();
        return boxes.size() == 1 && boxes.iterator().next().getVolume() > 0.999 ? GLASS : null;
    }

    private static Position posOf(Block b) {
        return Position.block(b.getX(), b.getY(), b.getZ());
    }

    private static boolean loaded(Block b) {
        return b.getWorld().isChunkLoaded(b.getX() >> 4, b.getZ() >> 4);
    }

    private void tickView(Player p, State s, View v) {
        if (p.getWorld() != v.world) {
            s.view = null;                                       // 다른 월드 = 클라이언트가 이미 잊음
            return;
        }
        int age = Bukkit.getCurrentTick() - v.start;
        if (!v.back && age >= VIEW_SEC.d() * 20) startBack(p, v);
        Map<Position, BlockData> send = new HashMap<>();
        if (v.back) {
            for (int i = 0; i < v.perTick && !v.order.isEmpty(); i++) {
                Block b = v.order.remove(v.order.size() - 1);     // 바깥부터
                v.fakes.remove(b);
                if (loaded(b)) send.put(posOf(b), b.getBlockData());
            }
            if (!send.isEmpty()) p.sendMultiBlockChange(send);
            if (v.order.isEmpty()) {
                s.view = null;
                plugin.getAbilityManager().showActionBar(p);
            }
            return;
        }
        double r = Math.min(v.radius, 1 + age / 20.0 * VIEW_SPREAD.d());
        List<int[]> all = offsets();
        while (v.next < all.size()) {
            int[] o = all.get(v.next);
            if (o[0] * o[0] + o[1] * o[1] + o[2] * o[2] > r * r) break;
            v.next++;
            int y = v.y + o[1];
            if (y < v.world.getMinHeight() || y >= v.world.getMaxHeight()) continue;
            if (!v.world.isChunkLoaded((v.x + o[0]) >> 4, (v.z + o[2]) >> 4)) continue;
            Block b = v.world.getBlockAt(v.x + o[0], y, v.z + o[2]);
            BlockData f = fakeOf(b);
            if (f == null) continue;
            v.fakes.put(b, f);
            send.put(posOf(b), f);
        }
        if (!send.isEmpty()) p.sendMultiBlockChange(send);
        if (r < v.radius && age % 4 == 0) p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.5f, (float) (0.7 + r / v.radius));
        if (age % 20 == 10) {                                     // 이웃 변화로 풀린 것 다시
            Location l = p.getLocation();
            resend(p, v, l.getBlockX() - 6, l.getBlockY() - 6, l.getBlockZ() - 6, l.getBlockX() + 6, l.getBlockY() + 6, l.getBlockZ() + 6);
        }
    }

    /** 이 범위의 유리를 다시 보내기. 그 사이 진짜 블록이 바뀌었으면 거기에 맞춤 (부서졌으면 뺌) */
    private static void resend(Player p, View v, int x0, int y0, int z0, int x1, int y1, int z1) {
        if (v.back) return;
        Map<Position, BlockData> send = new HashMap<>();
        int r = (int) Math.ceil(v.radius);
        for (int x = Math.max(x0, v.x - r); x <= Math.min(x1, v.x + r); x++) {
            for (int z = Math.max(z0, v.z - r); z <= Math.min(z1, v.z + r); z++) {
                if (!v.world.isChunkLoaded(x >> 4, z >> 4)) continue;
                for (int y = Math.max(y0, v.y - r); y <= Math.min(y1, v.y + r); y++) {
                    Block b = v.world.getBlockAt(x, y, z);
                    if (!v.fakes.containsKey(b)) continue;
                    BlockData f = fakeOf(b);
                    if (f == null) {
                        v.fakes.remove(b);
                        continue;
                    }
                    v.fakes.put(b, f);
                    send.put(posOf(b), f);
                }
            }
        }
        if (!send.isEmpty()) p.sendMultiBlockChange(send);
    }

    private static void startBack(Player p, View v) {
        v.back = true;
        v.order = new ArrayList<>(v.fakes.keySet());
        v.perTick = Math.max(1, (int) Math.ceil(v.order.size() / Math.max(1, VIEW_BACK_SEC.d() * 20)));
        p.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 1f, 0.7f);
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1f, 1.8f);
    }

    /** 바로 원래대로 (죽음 · 능력 변경 · 서버 종료) */
    private static void endView(Player p, State s) {
        View v = s.view;
        s.view = null;
        if (v == null || p.getWorld() != v.world) return;
        Map<Position, BlockData> send = new HashMap<>();
        for (Block b : v.fakes.keySet()) if (loaded(b)) send.put(posOf(b), b.getBlockData());
        if (!send.isEmpty()) p.sendMultiBlockChange(send);
    }

    /** 유리로 보이는 블록을 클릭하면 서버가 진짜 모습을 다시 보냄 → 곧바로 다시 덮음 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onClickFake(PlayerInteractEvent event) {
        Block c = event.getClickedBlock();
        if (c == null) return;
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || s.view == null) return;
        View v = s.view;
        for (long delay : new long[]{1L, 4L}) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (s.view != v || !p.isOnline()) return;
                resend(p, v, c.getX() - 1, c.getY() - 1, c.getZ() - 1, c.getX() + 1, c.getY() + 1, c.getZ() + 1);
            }, delay);
        }
    }

    @EventHandler
    public void onChunk(PlayerChunkLoadEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || s.view == null || event.getWorld() != s.view.world) return;
        View v = s.view;
        int cx = event.getChunk().getX(), cz = event.getChunk().getZ();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (s.view == v && p.isOnline()) resend(p, v, cx << 4, Integer.MIN_VALUE, cz << 4, (cx << 4) + 15, Integer.MAX_VALUE, (cz << 4) + 15);
        });
    }

    // =========================================================================
    // F 유리 벽
    // =========================================================================

    private void endAim(Player p, State s) {
        s.aiming = false;
        HotbarWheel.restore(p);
        plugin.getAbilityManager().showActionBar(p);
    }

    private static boolean alongX(Player p) {
        Vector f = AbilityUtil.horizontalForward(p);
        return Math.abs(f.getZ()) >= Math.abs(f.getX());
    }

    /** 벽이 놓일 칸들 (바라보는 쪽을 막게 동서 · 남북 가운데 하나로). 바닥이 없으면 빈 목록 */
    private static List<Block> wallCells(Player p, double dist) {
        List<Block> out = new ArrayList<>();
        Location base = AbilityUtil.floorAhead(p, dist, 8, 12, 1);
        if (base == null) return out;
        boolean alongX = alongX(p);
        int w = WALL_WIDTH.i(), y0 = (int) Math.ceil(base.getY() - 1e-6);
        for (int i = 0; i < w; i++) {
            for (int h = 0; h < WALL_HEIGHT.i(); h++) {
                int o = i - w / 2;
                Block b = p.getWorld().getBlockAt(base.getBlockX() + (alongX ? o : 0), y0 + h, base.getBlockZ() + (alongX ? 0 : o));
                if (b.getY() < p.getWorld().getMaxHeight() && (b.getType().isAir() || b.isReplaceable() && !b.isLiquid())) out.add(b);
            }
        }
        return out;
    }

    private void placeWall(Player p, State s, AbilityManager m) {
        List<Block> cells = wallCells(p, s.aimDist);
        cells.removeIf(wallBlocks::containsKey);
        if (cells.isEmpty()) {
            m.flashError(p, "여기에는 유리 벽을 세울 수 없습니다");
            return;
        }
        boolean alongX = alongX(p);
        endAim(p, s);
        if (s.wall != null) shatter(s.wall);
        GlassWall gw = new GlassWall();
        gw.owner = p.getUniqueId();
        gw.world = p.getWorld();
        gw.until = Bukkit.getCurrentTick() + (int) Math.round(WALL_SEC.d() * 20);
        BlockFace[] sides = alongX ? new BlockFace[]{BlockFace.EAST, BlockFace.WEST} : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH};
        Set<Block> set = new HashSet<>(cells);
        for (Block b : cells) gw.old.put(b, b.getBlockData());
        for (Block b : cells) {
            MultipleFacing pane = (MultipleFacing) Material.GLASS_PANE.createBlockData();
            for (BlockFace f : sides) {
                Block n = b.getRelative(f);
                pane.setFace(f, set.contains(n) || n.getType().isOccluding());
            }
            b.setBlockData(pane, false);
            wallBlocks.put(b, gw);
            ShotTouch.breakable(b, () -> crack(gw, b));        // 능력 투사체 · 즉시 명중
        }
        // 광역 능력은 살아 있는 대상만 맞힘 → 안 보이는 판정용 슬라임 (엔드 수정과 같은 방식). 칸마다 하나 = 범위에 든 칸만 깨짐
        for (Block b : cells) gw.proxies.put(b, proxy(p, b));
        s.wall = gw;
        s.noShotUntil = System.currentTimeMillis() + WALL_NO_SHOT_MS.i();
        m.setCooldown(p, Cool.AB, WALL_COOLDOWN.d());
        Location c = center(gw);
        gw.world.playSound(c, Sound.BLOCK_GLASS_PLACE, 1.5f, 0.8f);
        gw.world.playSound(c, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, 1.2f);
    }

    private static Slime proxy(Player owner, Block b) {
        return b.getWorld().spawn(b.getLocation().add(0.5, 0.2, 0.5), Slime.class, sl -> {
            sl.addScoreboardTag(PROXY_TAG);
            sl.setSize(1);
            sl.setAI(false);
            sl.setSilent(true);
            sl.setGravity(false);
            sl.setCollidable(false);
            sl.setPersistent(false);
            sl.setRemoveWhenFarAway(false);
            sl.setVisibleByDefault(false);
            sl.setInvisible(true);
            AbilityUtil.own(sl, owner);                          // 내 능력에는 안 맞음 (내 총은 블록으로 판정)
        });
    }

    private static Location center(GlassWall gw) {
        Vector v = new Vector();
        for (Block b : gw.old.keySet()) v.add(new Vector(b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5));
        return v.multiply(1.0 / gw.old.size()).toLocation(gw.world);
    }

    /** 유리판 한 칸만 깨짐. 마지막 칸이면 벽 끝 */
    private void crack(GlassWall gw, Block b) {
        if (gw.gone || !gw.old.containsKey(b)) return;
        takeOut(gw, b);
        for (BlockFace f : SIDES) {                              // 옆 유리판의 이어진 모양도 풀림
            Block n = b.getRelative(f);
            if (wallBlocks.get(n) != gw || !(n.getBlockData() instanceof MultipleFacing mf)) continue;
            mf.setFace(f.getOppositeFace(), false);
            n.setBlockData(mf, false);
        }
        gw.world.spawnParticle(Particle.BLOCK, b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, 20, 0.3, 0.3, 0.3, 0.05, GLASS);
        gw.world.playSound(b.getLocation().add(0.5, 0.5, 0.5), Sound.BLOCK_GLASS_BREAK, 1f, 1.1f);
        if (gw.old.isEmpty()) finish(gw);
    }

    /** 칸 하나를 원래 블록으로 (연출 X) */
    private void takeOut(GlassWall gw, Block b) {
        BlockData before = gw.old.remove(b);
        Slime sl = gw.proxies.remove(b);
        if (sl != null) sl.remove();
        wallBlocks.remove(b);
        ShotTouch.unbreakable(b);
        if (b.getType() == Material.GLASS_PANE) b.setBlockData(before, false);
    }

    /** 남은 벽을 모두 없앰 (시간 끝 · 새 벽 · 능력 변경) */
    private void shatter(GlassWall gw) {
        if (gw.gone) return;
        if (!gw.old.isEmpty()) gw.world.playSound(center(gw), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 0.7f);
        for (Block b : new ArrayList<>(gw.old.keySet())) takeOut(gw, b);
        finish(gw);
    }

    private void finish(GlassWall gw) {
        gw.gone = true;
        State s = states.get(gw.owner);
        if (s != null && s.wall == gw) s.wall = null;
    }

    private void tickAim(Player p, State s) {
        boolean holding = plugin.getAbilityManager().isHoldingRightClick(p);
        if (!holding) s.rcReleased = true;
        else if (s.rcReleased) s.aimDist += AIM_STEP;
        if (p.isSneaking()) s.aimDist -= AIM_STEP;
        s.aimDist = Math.max(AIM_MIN, Math.min(WALL_REACH.d(), s.aimDist));
        HotbarWheel.restoreIfIdle(p);
        if (Bukkit.getCurrentTick() % 3 != 0) return;
        List<Block> cells = wallCells(p, s.aimDist);
        boolean alongX = alongX(p);
        BlockFace[] edges = alongX ? new BlockFace[]{BlockFace.EAST, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN}
                : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.UP, BlockFace.DOWN};
        Set<Block> set = new HashSet<>(cells);
        for (Block b : cells) {                                 // 바깥 테두리만 (나에게만 보임)
            for (BlockFace f : edges) {
                if (set.contains(b.getRelative(f))) continue;
                double x = b.getX() + 0.5 + f.getModX() * 0.5, y = b.getY() + 0.5 + f.getModY() * 0.5, z = b.getZ() + 0.5 + f.getModZ() * 0.5;
                boolean flat = f.getModY() != 0;
                for (double t = -0.5; t < 0.5; t += 0.34) {
                    p.spawnParticle(Particle.DUST, x + (flat && alongX ? t : 0), y + (flat ? 0 : t), z + (flat && !alongX ? t : 0), 1, 0, 0, 0, 0, TRAIL_DUST);
                }
            }
        }
    }

    // ----- 벽 부수기 · 보호 -----

    /** 다른 사람이 때림 (맨손 · 무기 좌클릭) */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onHitWall(PlayerInteractEvent event) {
        if (event.getAction() != Action.LEFT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        GlassWall gw = wallBlocks.get(event.getClickedBlock());
        if (gw != null && !gw.owner.equals(event.getPlayer().getUniqueId())) crack(gw, event.getClickedBlock());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        GlassWall gw = wallBlocks.get(event.getBlock());
        if (gw == null) return;
        event.setCancelled(true);
        crack(gw, event.getBlock());
    }

    /** 화살 · 눈덩이 등 모든 엔티티 투사체 (몹이 쏜 것도) */
    @EventHandler(ignoreCancelled = true)
    public void onProjectile(ProjectileHitEvent event) {
        if (event.getHitEntity() != null && event.getHitEntity().getScoreboardTags().contains(PROXY_TAG)) {
            event.setCancelled(true);                            // 판정용 몸은 지나가고 유리에 맞음
            return;
        }
        GlassWall gw = event.getHitBlock() == null ? null : wallBlocks.get(event.getHitBlock());
        if (gw != null) Bukkit.getScheduler().runTask(plugin, () -> crack(gw, event.getHitBlock()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        blast(event.blockList());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        blast(event.blockList());
    }

    private void blast(List<Block> list) {
        list.removeIf(b -> {
            GlassWall gw = wallBlocks.get(b);
            if (gw != null) crack(gw, b);
            return gw != null;
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonOut(BlockPistonExtendEvent event) {
        for (Block b : event.getBlocks()) if (wallBlocks.containsKey(b)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonIn(BlockPistonRetractEvent event) {
        for (Block b : event.getBlocks()) if (wallBlocks.containsKey(b)) event.setCancelled(true);
    }

    /** 판정용 몸이 맞음 = 근접 · 광역 · 폭발 */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onProxyDamage(EntityDamageEvent event) {
        Entity e = event.getEntity();
        if (!e.getScoreboardTags().contains(PROXY_TAG)) return;
        event.setCancelled(true);
        Entity cause = event.getDamageSource().getCausingEntity();
        EntityDamageEvent.DamageCause dc = event.getCause();
        boolean blast = dc == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION || dc == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION;
        if (cause == null && !blast) return;                     // 질식 · 불 등
        Block b = e.getLocation().getBlock();                    // 몸은 그 칸 가운데에 가만히 있음
        GlassWall gw = wallBlocks.get(b);
        if (gw != null) Bukkit.getScheduler().runTask(plugin, () -> crack(gw, b));      // 능력이 대상을 훑는 중일 수 있으니 다음 틱
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onProxyAttack(EntityDamageByEntityEvent event) {
        if (event.getDamager().getScoreboardTags().contains(PROXY_TAG)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onProxyTarget(EntityTargetEvent event) {
        if (event.getTarget() != null && event.getTarget().getScoreboardTags().contains(PROXY_TAG)) event.setCancelled(true);
    }

    // =========================================================================
    // 틱
    // =========================================================================

    private void tickAll() {
        bullets.removeIf(b -> !tickBullet(b));
        if (states.isEmpty()) return;
        int now = Bukkit.getCurrentTick();
        AbilityManager m = plugin.getAbilityManager();
        for (Map.Entry<UUID, State> en : new ArrayList<>(states.entrySet())) {
            State s = en.getValue();
            if (s.wall != null && now >= s.wall.until) shatter(s.wall);
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) continue;
            if (s.view != null) tickView(p, s, s.view);
            if (!s.on || s.restoreOnRespawn) continue;
            if (m.getAbility(p) != this) {
                unequip(p, s);
                continue;
            }
            updateGun(p, s);
            if (s.aiming) tickAim(p, s);
            if (now % 2 == 0) m.showActionBar(p);
        }
    }

    // =========================================================================
    // 아이템 보호 · 죽음 · 접속
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || !s.on) return;
        if (!s.aiming) {
            unequip(p, s);
            return;
        }
        int steps = HotbarWheel.steps(event);                    // 벽 고르는 중 휠 = 거리
        if (steps == 0) return;
        s.aimDist = Math.max(AIM_MIN, Math.min(WALL_REACH.d(), s.aimDist + steps * HotbarWheel.METERS_PER_STEP));
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 다른 사람에게 보이는 팔 휘두르기 취소 (총 든 자세 유지) */
    @EventHandler(ignoreCancelled = true)
    public void onSwing(PlayerAnimationEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null && s.on) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onShootBow(EntityShootBowEvent event) {
        if (ours(event.getBow())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        if (ours(event.getCurrentItem()) || ours(event.getCursor())) event.setCancelled(true);
        else if (event.getHotbarButton() >= 0 && ours(p.getInventory().getItem(event.getHotbarButton()))) event.setCancelled(true);
        else if (event.getClick() == ClickType.SWAP_OFFHAND && ours(p.getInventory().getItemInMainHand())) event.setCancelled(true);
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
        if (s == null) return;
        endView(p, s);
        if (!s.on) return;
        if (s.aiming) endAim(p, s);
        removeGun(s);
        if (event.getKeepInventory()) {
            s.restoreOnRespawn = true;
            return;
        }
        s.on = false;
        if (s.main != null && s.main.getAmount() > 0) event.getDrops().add(s.main);
        s.main = null;
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (ours(inv.getItem(i))) inv.setItem(i, null);
        clearSaved(p);
        AbilityUtil.setStanceWeapon(p.getUniqueId(), null);
        AbilityUtil.setStashed(p.getUniqueId(), false);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || !s.restoreOnRespawn) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            s.restoreOnRespawn = false;
            unequip(p, s);
        });
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null) s.view = null;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onQuitEvent(PlayerQuitEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null) stop(event.getPlayer(), s);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (ours(inv.getItem(i))) inv.setItem(i, null);
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (!pdc.has(savedSlot, PersistentDataType.INTEGER)) return;
        int slot = pdc.getOrDefault(savedSlot, PersistentDataType.INTEGER, 0);
        byte[] main = pdc.get(savedMain, PersistentDataType.BYTE_ARRAY);
        if (main != null) {                                      // 서버가 갑자기 꺼졌던 경우
            ItemStack it = ItemStack.deserializeBytes(main);
            ItemStack cur = inv.getItem(slot);
            if (cur == null || cur.getType().isAir()) inv.setItem(slot, it);
            else giveOrDrop(p, it);
        }
        clearSaved(p);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null) stop(p, en.getValue());
            else removeGun(en.getValue());
        }
        for (GlassWall gw : new HashSet<>(wallBlocks.values())) shatter(gw);
        bullets.clear();
    }

    /** 무장 · 유리 세상만 끝냄 (벽 · 쿨타임은 남음) */
    private void stop(Player p, State s) {
        s.restoreOnRespawn = false;
        unequip(p, s);
        endView(p, s);
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.get(uuid);
        if (s == null) return;
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) stop(p, s);
        if (s.wall != null) shatter(s.wall);
        states.remove(uuid);
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        if (s != null && s.aiming) {
            return Component.text("유리 벽 " + String.format("%.1f", s.aimDist) + "m", NamedTextColor.WHITE)
                    .append(sep).append(Component.text("우클릭 - 거리증가", NamedTextColor.GRAY))
                    .append(sep).append(Component.text("좌클릭 - 설치", NamedTextColor.WHITE, TextDecoration.BOLD))
                    .append(sep).append(Component.text("F - 취소", NamedTextColor.GRAY))
                    .append(sep).append(Component.text("앉기 - 줄이기", NamedTextColor.WHITE));
        }
        List<Component> parts = new ArrayList<>();
        boolean on = s != null && s.on;
        if (on) {
            double left = Math.max(0, (s.nextShot - System.currentTimeMillis()) / 1000.0);
            parts.add(left > 0 ? Component.text("사격 " + Cool.format(left) + "s", NamedTextColor.GRAY) : Component.text("사격 준비", NamedTextColor.WHITE));
        }
        double ab = m.get(p, Cool.AB), ac = m.get(p, Cool.AC);
        if (s != null && s.wall != null) {
            double left = Math.max(0, (s.wall.until - Bukkit.getCurrentTick()) / 20.0);
            parts.add(Component.text("유리 벽 " + Cool.format(left) + "s", GLASS_BLUE));
        } else if (ab > 0) parts.add(Component.text("유리 벽 " + Cool.format(ab) + "s", NamedTextColor.GRAY));
        else if (on) parts.add(Component.text("F 유리 벽", NamedTextColor.WHITE));
        if (s != null && s.view != null) {
            double left = Math.max(0, VIEW_SEC.d() - (Bukkit.getCurrentTick() - s.view.start) / 20.0);
            parts.add(Component.text("유리 세상 " + Cool.format(left) + "s", GLASS_BLUE));
        } else if (ac > 0) parts.add(Component.text("유리 세상 " + Cool.format(ac) + "s", NamedTextColor.GRAY));
        else if (on) parts.add(Component.text("Q 유리 세상", NamedTextColor.WHITE));
        if (parts.isEmpty()) return null;
        Component bar = parts.get(0);
        for (int i = 1; i < parts.size(); i++) bar = bar.append(sep).append(parts.get(i));
        return bar;
    }
}
