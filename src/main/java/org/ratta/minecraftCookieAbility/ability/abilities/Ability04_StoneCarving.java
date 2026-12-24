package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 4번 - 고유능력 : 돌맹이 깍기
 *
 * [Ctrl(앉기) + F]                  10초 동안 던질 준비 (cool_ac). 이 자체에는 쿨타임 없음 (다시 누르면 10초로 갱신)
 * [준비 중 검·도끼·막대기·낫 + 우클릭] 돌맹이(조약돌 모양 눈덩이)를 바라보는 방향으로 던짐 (1개 소모)
 *                                    맞은 엔티티에게 던질 때 공격력 (무기 포함 전체) 의 40% 피해. 던지는 간격 = 공격속도 1회 (기본 0.25초, 느린 무기는 더 김)
 * 돌맹이는 최대 4개 + 마법 10당 1개, 10초마다 1개씩 충전 (cool_ab = 다음 충전까지 남은 시간)
 *
 * 액션바: 10개가 다 차 있지 않거나 준비 중일 때
 *         "돌맹이 7/10개   [돌맹이를 7.3초동안 던질수 있습니다!]"   (뒤쪽은 준비 중일 때만, 충전 시간은 표시하지 않음)
 */
public class Ability04_StoneCarving implements Ability, Listener {

    /** 날아가는 돌 하나 (던질 때의 값) */
    private static final class Stone {
        double attack, ratio;
        ItemStack weapon;
        boolean snow, lump, dark;
        int bounces, floors;        // 남은 튕김 (floors = 그중 바닥)
        ItemDisplay display;
    }

    private final Map<Entity, Stone> thrown = new java.util.WeakHashMap<>();
    private final Map<Snowball, ItemDisplay> lumps = new HashMap<>();
    /** 난사 중 : 다음에 던질 시각 */
    private final Map<UUID, Long> bursts = new HashMap<>();
    /** 위험한 장난감 : 대상 → 다시 걸 수 있는 시각 */
    private final Map<UUID, Long> darkened = new HashMap<>();
    private final MinecraftCookieAbility plugin;

    public Ability04_StoneCarving(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val READY_TIME = Patch.of(4, "sit F", "ready_time", 10.0, "Ctrl + F 후 던질 수 있는 시간 (cool_ac)");
    private static final Patch.Val BASE_STONES = Patch.ofInt(4, "sit F", "base_stones", 4, "최대 돌맹이 개수 (기본)");
    private static final Patch.Val STONES_PER_MAGIC = Patch.of(4, "sit F", "stones_per_magic", 10.0, "마법 10당 +1개");
    private static final Patch.Val RECHARGE = Patch.of(4, "sit F", "recharge", 10.0, "돌맹이 1개 충전 시간 (cool_ab)");
    private static final Patch.Val DAMAGE_RATIO = Patch.of(4, "right", "damage_ratio", 0.40, "피해 = 공격력 × 40% (2026-12-04 메모 : 25% → 40%)");
    private static final Patch.Val THROW_SPEED = Patch.of(4, "right", "throw_speed", 1.6, "던지는 속도 (눈덩이 기본 ≈ 1.5)");
    private static final Patch.Val MORE = Patch.ofInt(4, "addon", "more_stones", 1, "더 많은 조약돌! : 충전될 때 추가 개수");
    private static final Patch.Val STATUE_MULT = Patch.of(4, "addon", "statue_mult", 1.10, "조각상에서 떼온 돌 : 피해 배율");
    private static final Patch.Val BURST_INTERVAL = Patch.of(4, "addon", "burst_interval", 0.5, "돌맹이 난사 : 던지는 간격 배율");
    private static final Patch.Val BURST_RECHARGE = Patch.of(4, "addon", "burst_recharge", 0.7, "돌맹이 난사 : 충전 시간 배율");
    private static final Patch.Val DARK_TIME = Patch.of(4, "addon", "dark_time", 7.0, "위험한 장난감 : 어둠 시간 (초)");
    private static final Patch.Val DARK_COOL = Patch.of(4, "addon", "dark_cooldown", 30.0, "위험한 장난감 : 같은 대상에게 다시 걸기까지 (초)");
    private static final Patch.Val LUMP_USE = Patch.ofInt(4, "addon", "lump_use", 3, "연석 : 한 번에 쓰는 돌맹이");
    private static final Patch.Val LUMP_RATIO = Patch.of(4, "addon", "lump_ratio", 0.75, "연석 : 피해 = 공격력 × 75%");
    private static final Patch.Val LUMP_ROOT = Patch.of(4, "addon", "lump_root", 2.0, "연석 : 속박 (초)");
    private static final Patch.Val LOVE_CUT = Patch.of(4, "addon", "love_cut", 2.0, "돌이 좋아 : 피해를 줄 때마다 줄어드는 충전 시간 (초)");
    private static final Patch.Val BOUNCES = Patch.ofInt(4, "addon", "bounces", 3, "홍길동의 기수 : 튕기는 횟수 (바닥 포함)");
    private static final Patch.Val FLOOR_BOUNCES = Patch.ofInt(4, "addon", "floor_bounces", 1, "홍길동의 기수 : 그중 바닥에서 튕기는 횟수");
    private static final Patch.Val BOUNCE_KEEP = Patch.of(4, "addon", "bounce_keep", 0.8, "홍길동의 기수 : 튕긴 뒤 남는 속도");
    // ===== 여기까지 =====
    private static final double LUMP_SCALE = 0.8;         // 연석 덩이 크기 (블록)
    // 애드온 순서 (ADD_ONS 와 같게)
    private static final int EXTRA = 0, SNOW = 1, STATUE = 2, BURST = 3, DARK = 4, LUMP = 5, LOVE = 6, BOUNCE = 7;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("더 많은 조약돌!", Material.COBBLESTONE, "돌맹이가 충전될 때 하나 더 충전된다."),
            AddOn.of("눈덩이에 넣기 좋은 돌", Material.SNOWBALL, "돌맹이가 눈덩이 모습으로 바뀐다."),
            AddOn.of("조각상에서 떼온 돌", Material.CHISELED_STONE_BRICKS, "돌맹이 피해가 10% 늘어난다."),
            AddOn.of("돌맹이 난사", Material.DISPENSER, "던지기 시작하면 절반의 간격으로", "모든 돌맹이를 난사한다.", "돌맹이 충전 시간 30% 감소"),
            AddOn.of("위험한 장난감", Material.SCULK, "돌맹이를 맞은 대상에게 7초 동안 어둠을 건다.", "같은 대상에게는 30초에 한 번"),
            AddOn.of("연석", Material.ANDESITE, "돌맹이 3개를 거대한 한 덩이로 던져", "공격력의 75% 피해를 주고 2초 동안 속박한다."),
            AddOn.of("돌이 좋아", Material.STONE_PICKAXE, "피해를 줄 때마다", "돌맹이 충전 시간이 2초 줄어든다."),
            AddOn.of("홍길동의 기수", Material.SLIME_BALL, "돌맹이가 벽에 부딪히면 튕긴다. (최대 3번)", "바닥에서는 한 번만 튕긴다."));

    /** 플레이어별 남은 돌맹이 수 (처음엔 가득 찬 상태) */
    private final Map<UUID, Integer> stones = new HashMap<>();
    /** 마지막으로 던진 시각 (간격 계산용) */
    private final Map<UUID, Long> lastThrow = new HashMap<>();

    @Override
    public int id() {
        return 4;
    }

    @Override
    public String name() {
        return "돌맹이 깍기";
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private boolean on(Player p, int addOn) {
        return plugin.getAbilityManager().getAbility(p) == this && AddOns.on(p, 4, addOn);
    }

    private static int maxStones(Player player) {
        return BASE_STONES.i() + (int) Math.floor(StatBridge.getMagic(player) / STONES_PER_MAGIC.d());
    }

    private int count(Player player) {
        int max = maxStones(player);
        return Math.min(max, stones.getOrDefault(player.getUniqueId(), max));
    }

    /** 던지는 간격(ms) = 공격속도 1회 (기본 공격속도 4 → 0.25초, 무기가 느리면 더 김) */
    private static long throwIntervalMs(Player player) {
        // 2026-12-01 공통 기준 : 검 (1.6) = 0.625초 × (1.6 ÷ 내 공격속도), 빨라지는 쪽은 2배까지
        return Math.round(1000.0 / AbilityUtil.weaponAttackSpeed(player));
    }

    private static boolean holdingTool(Player player) {
        var item = AbilityUtil.mainHand(player);
        return AbilityUtil.isMeleeWeapon(item) || AbilityUtil.isStick(item); // 검·도끼·낫·막대기
    }

    // =========================================================================
    // 입력
    // =========================================================================

    /** Ctrl(앉기) + F : 10초 동안 던질 준비 */
    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isCtrl(player)) return false; // 그냥 F 는 원래대로

        manager.set(player, Cool.AC, READY_TIME.d());
        player.playSound(player.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 0.6f, 1.4f);
        return true;
    }

    /** 준비 중 우클릭 : 돌맹이 던지기 (꾹 누르면 간격마다 연속으로). 난사 = 한 번 누르면 다 떨어질 때까지 저절로 */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        if (manager.isReady(player, Cool.AC) || !holdingTool(player)) return false; // 준비 중이 아니면 원래대로
        if (bursts.containsKey(player.getUniqueId())) return true;
        long now = System.currentTimeMillis();
        Long last = lastThrow.get(player.getUniqueId());
        if (last != null && now - last < throwIntervalMs(player)) return true;

        if (!throwOnce(player, manager)) {
            player.playSound(player.getLocation(), Sound.BLOCK_STONE_HIT, 0.6f, 1.6f); // 돌맹이 없음
            return true;
        }
        lastThrow.put(player.getUniqueId(), now);
        if (on(player, BURST)) bursts.put(player.getUniqueId(), now + burstIntervalMs(player));
        return true;
    }

    private static long burstIntervalMs(Player player) {
        return Math.round(throwIntervalMs(player) * BURST_INTERVAL.d());
    }

    private double recharge(Player player) {
        return RECHARGE.d() * AbilityUtil.quickCharge(player) * (on(player, BURST) ? BURST_RECHARGE.d() : 1);
    }

    /** 한 번 던지기 (연석 = 3개를 한 덩이로). @return 돌맹이가 모자라면 false */
    private boolean throwOnce(Player player, AbilityManager manager) {
        int count = count(player), use = on(player, LUMP) ? LUMP_USE.i() : 1;
        if (count < use) return false;
        if (count >= maxStones(player)) manager.setCooldown(player, Cool.AB, recharge(player)); // 가득 차 있었으면 지금부터 충전 시작
        stones.put(player.getUniqueId(), count - use);
        AbilityUtil.useWear(player, null);

        Vector dir = player.getLocation().getDirection();
        throwStone(player, manager, dir);
        if (AbilityUtil.multishot(player)) for (Vector d : AbilityUtil.multiDirs(dir)) throwStone(player, manager, d); // 다중 발사 : 돌 1개로 3개

        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 1.0f, use > 1 ? 0.4f : 0.6f);
        return true;
    }

    private void throwStone(Player player, AbilityManager manager, Vector dir) {
        Stone t = new Stone();
        t.attack = StatBridge.getAttackDamage(player);
        t.weapon = AbilityUtil.mainHand(player).clone();
        t.snow = on(player, SNOW);
        t.lump = on(player, LUMP);
        t.dark = on(player, DARK);
        t.ratio = (t.lump ? LUMP_RATIO.d() : DAMAGE_RATIO.d()) * (on(player, STATUE) ? STATUE_MULT.d() : 1);
        t.bounces = on(player, BOUNCE) ? BOUNCES.i() : 0;
        t.floors = on(player, BOUNCE) ? FLOOR_BOUNCES.i() : 0;

        launch(player, manager, player.launchProjectile(Snowball.class), dir.clone().multiply(THROW_SPEED.d()), t);
    }

    /** 돌 엔티티 하나를 꾸며서 날림 (던질 때 · 튕길 때) */
    private void launch(Player player, AbilityManager manager, Snowball stone, Vector velocity, Stone t) {
        ItemStack look = new ItemStack(t.snow ? Material.SNOWBALL : Material.COBBLESTONE); // 조약돌 모양
        if (t.lump) look.editMeta(m -> m.setItemModel(NamespacedKey.minecraft("air")));       // 덩이는 디스플레이로
        stone.setItem(look);
        stone.setVelocity(velocity);
        manager.tagProjectile(stone, this);
        thrown.put(stone, t);
        if (!t.lump) return;
        if (t.display == null) t.display = stone.getWorld().spawn(stone.getLocation(), ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(t.snow ? Material.SNOW_BLOCK : Material.COBBLESTONE));
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateXYZ(0.5f, 0.7f, 0.3f), new Vector3f((float) LUMP_SCALE), new Quaternionf()));
        });
        lumps.put(stone, t.display);
    }

    /** 돌맹이가 맞았을 때 */
    @Override
    public void onProjectileHit(Player shooter, ProjectileHitEvent event, AbilityManager manager) {
        Snowball stone = (Snowball) event.getEntity();
        Location at = stone.getLocation();
        Stone t = thrown.get(stone);                          // get : 관통으로 다음 대상을 맞혀도 던질 때 값 그대로 (WeakHashMap 이라 알아서 비워짐, (188))
        if (t == null) return;
        Material dust = t.snow ? Material.SNOW_BLOCK : Material.COBBLESTONE;
        at.getWorld().spawnParticle(Particle.BLOCK, at, t.lump ? 40 : 12, 0.15, 0.15, 0.15, dust.createBlockData());

        if (event.getHitEntity() == null && event.getHitBlock() != null && bounce(shooter, manager, stone, t, event.getHitBlockFace())) return;

        Entity hit = event.getHitEntity();
        if (!(hit instanceof LivingEntity target) || hit == shooter) return;
        AbilityUtil.abilityDamage(target, t.attack * t.ratio, shooter, t.weapon, AbilityUtil.Kind.PROJECTILE, at.toVector().subtract(stone.getVelocity()));
        at.getWorld().playSound(at, t.snow ? Sound.BLOCK_SNOW_BREAK : Sound.BLOCK_STONE_BREAK, t.lump ? 1.2f : 0.8f, t.lump ? 0.7f : 1.2f);
        if (target.isDead() || !AbilityUtil.canHit(shooter, target)) return;
        if (t.lump) Root.apply(target, Math.round(LUMP_ROOT.d() * 1000));      // 방패로 막으면 Cc 규칙이 무효로
        if (t.dark) dark(target);
    }

    // =========================================================================
    // 애드온
    // =========================================================================

    /** 위험한 장난감 : 대상마다 30초에 한 번 (누가 던졌든) */
    private void dark(LivingEntity target) {
        long now = System.currentTimeMillis();
        darkened.values().removeIf(u -> now >= u);
        if (darkened.containsKey(target.getUniqueId())) return;
        if (target.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, (int) Math.round(DARK_TIME.d() * 20), 0)))
            darkened.put(target.getUniqueId(), now + Math.round(DARK_COOL.d() * 1000));
    }

    /**
     * 홍길동의 기수 : 면에 맞춰 튕김. 바닥 (블록 윗면) 은 따로 1번까지. @return 튕겼으면 true
     * 눈덩이는 이벤트를 취소해도 블록에 닿으면 서버가 지움 → 그 자리에서 같은 값의 돌을 새로 날림
     */
    private boolean bounce(Player shooter, AbilityManager manager, Snowball stone, Stone t, BlockFace face) {
        if (t.bounces <= 0 || face == null || face == BlockFace.SELF) return false;
        if (face == BlockFace.UP && t.floors <= 0) return false;
        t.bounces--;
        if (face == BlockFace.UP) t.floors--;
        Vector n = face.getDirection(), v = stone.getVelocity();
        v.subtract(n.clone().multiply(2 * v.dot(n))).multiply(BOUNCE_KEEP.d());
        t.ratio *= WaterShot.ratio(stone);                      // 물에서 약해진 만큼은 이어 감
        lumps.remove(stone);
        thrown.remove(stone);
        Snowball next = stone.getWorld().spawn(stone.getLocation().add(n.clone().multiply(0.05)), Snowball.class, q -> q.setShooter(shooter));
        launch(shooter, manager, next, v, t);
        stone.getWorld().playSound(stone.getLocation(), t.snow ? Sound.BLOCK_SNOW_HIT : Sound.BLOCK_STONE_HIT, 1f, 1.5f);
        return true;
    }

    /** 매 틱 : 난사 · 덩이 모습 */
    private void tick() {
        for (var it = lumps.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            if (en.getKey().isValid()) en.getValue().teleport(en.getKey().getLocation());
            else {
                en.getValue().remove();
                it.remove();
            }
        }
        if (bursts.isEmpty()) return;
        AbilityManager manager = plugin.getAbilityManager();
        long now = System.currentTimeMillis();
        for (var it = bursts.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null || p.isDead() || !on(p, BURST) || !holdingTool(p) || AbilityUtil.isSilenced(p)) {
                it.remove();
                continue;
            }
            if (now < en.getValue()) continue;
            if (!throwOnce(p, manager)) {
                it.remove();
                continue;
            }
            lastThrow.put(p.getUniqueId(), now);
            en.setValue(now + burstIntervalMs(p));
        }
    }

    /** 돌이 좋아 : 내가 준 피해마다 충전 2초 감소 (가시로 되돌려준 피해는 X) */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeal(EntityDamageEvent event) {
        if (!(event.getDamageSource().getCausingEntity() instanceof Player p) || p == event.getEntity() || !on(p, LOVE)) return;
        if (!(event.getEntity() instanceof LivingEntity) || event.getEntity() instanceof ArmorStand || event.getDamage() <= 0
                || event.getCause() == EntityDamageEvent.DamageCause.THORNS) return;
        AbilityManager m = plugin.getAbilityManager();
        double left = m.get(p, Cool.AB);
        if (left > 0) m.set(p, Cool.AB, Math.max(0, left - LOVE_CUT.d()));
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() == plugin) for (ItemDisplay d : lumps.values()) d.remove();
    }

    @Override
    public boolean inUse(Player player) {
        return bursts.containsKey(player.getUniqueId());
    }

    // =========================================================================
    // 충전 (0.1초마다)
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        int count = count(player);
        int max = maxStones(player);
        if (count >= max) return;
        if (!manager.isReady(player, Cool.AB)) return;

        count = Math.min(max, count + 1 + (on(player, EXTRA) ? MORE.i() : 0));
        stones.put(player.getUniqueId(), count);
        if (count < max) manager.setCooldown(player, Cool.AB, recharge(player)); // 아직 덜 찼으면 다음 충전
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        int count = count(player);
        int max = maxStones(player);
        double ready = manager.get(player, Cool.AC);
        if (count >= max && ready <= 0) return null; // 다 차 있고 준비 중도 아니면 띄우지 않음

        Component bar = Component.text("돌맹이 " + count + "/" + max + "개", NamedTextColor.GRAY);
        if (ready > 0) {
            bar = bar.append(Component.text("   [돌맹이를 " + Cool.format(ready) + "초동안 던질수 있습니다!]", NamedTextColor.YELLOW));
        }
        return bar;
    }

    @Override
    public void clear(UUID uuid) {
        bursts.remove(uuid);
        stones.remove(uuid);
        lastThrow.remove(uuid);
    }

    /** 나갈 때 : 돌맹이 개수는 그대로 (충전은 쿨타임 칸이라 나가 있는 동안 멈춤) */
    @Override
    public void onQuit(UUID uuid) {
        bursts.remove(uuid);
        lastThrow.remove(uuid);
    }
}
