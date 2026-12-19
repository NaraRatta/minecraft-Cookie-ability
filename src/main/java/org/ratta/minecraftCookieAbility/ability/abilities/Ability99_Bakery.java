package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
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
import org.bukkit.entity.ElderGuardian;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Slime;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wither;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.Objective;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WingFlight;
import org.ratta.minecraftCookieAbility.ability.Wings;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 99번 - 열심히 먹엉 ㅎㅎ (Claude, 2026-12-05) — 모델 : 사용자 제공 Little Bakery (빵 6종) · Grand Strawberry Cake · 요리사의 날개
 *   [앉기 + F] 요리사의 날개 꺼내기 · 넣기, 비행 · 활공 · 배고픔 = 88 · 89 공통 규칙 (WingFlight). 아래 기술은 날개를 꺼낸 동안만
 *   [우클릭 (무기)] 음식 던지기 — 간격 = 공격 간격 × 1.2. 한 번에 2개, ap 30 당 2개 더 (0.05초 간격, 2026-12-06)
 *        맞으면 배고픔 +1 → 배고픔이 꽉 차면 포화 +1 → 포화도 꽉 찬 뒤 맞을 때마다 스코어보드 can't_another_bite +1 (대상마다 따로)
 *        스코어가 대상 방어력 (갑옷 포함) 에 닿으면 그때부터 방어 무시 피해 공격력 75%. 플레이어 = 30초, 몹 = 20초 (내부 값) 변동 없으면 0
 *        맞은 대상의 배고픔 · 포화 · 스코어를 액션바에 표시. 내 편 몹이 이 대상을 함께 공격
 *   [Q] 음식 5개 (0.05초 간격). 5개 모두 한 대상에 맞으면 테이밍
 *        몹 (슬라임 · 마그마큐브 · 위더 · 엔더드래곤 · 워든 · 엘더가디언 제외) = 내 편 : 나를 안 때림, 30m 멀어지면 따라옴, 50m 넘으면 내 옆으로 순간이동,
 *        누가 (나 빼고) 때리면 반격. 내가 나가면 바로 사라짐, 20분 뒤 사라짐
 *        플레이어 = 채팅으로 알리고 20초 동안 그 플레이어가 나에게 주는 피해 0
 *   음식 : 최대 60 + ap 5 당 1개, 3초마다 1개 (기술가속 O). 15초 동안 안 쓰면 초당 6개
 *   [패시브] 포화까지 꽉 찬 대상에게 던진 음식이 맞으면 내 배고픔 +1 (8초마다)
 *   [F] 거대한 케이크 : 준비 (검 공격 간격 × 2) 동안 머리 위에 들고 따라다님 (우클릭 · Q X, 인벤토리를 열면 취소)
 *        준비가 끝나면 석궁 자세로 내 앞에 내려침. 공중이면 케이크를 든 채 땅에 닿을 때까지 떨어짐
 *        맞은 대상 배고픔 강제 +10 (넘친 만큼 포화 → 스코어), 스코어가 방어력에 닿은 뒤 넘친 1 당 공격력 75% (방어 무시). 쿨타임 = 내려친 때부터
 */
public class Ability99_Bakery extends WingFlight {

    private static final long SWORD_SWING_MS = 625;                 // 검 공격 간격 (1 ÷ 1.6)
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val THROW_GAP_MULT = Patch.of(99, "right throw", "throw_gap_mult", 1.2, "던지는 간격 = 공격 간격 × 1.2");
    private static final Patch.Val THROW_BASE = Patch.ofInt(99, "right throw", "throw_base", 2, "우클릭 한 번에 2개 (2026-12-06 상향 : 1 → 2)");
    private static final Patch.Val AP_PER_EXTRA = Patch.of(99, "right throw", "ap_per_extra", 30, "ap 30 당");
    private static final Patch.Val THROW_PER_EXTRA = Patch.ofInt(99, "right throw", "throw_per_extra", 2, "2개 더 (2026-12-06 : 1 → 2), 0.05초 = 1틱 간격");
    private static final Patch.Val DMG_MULT = Patch.of(99, "right throw", "dmg_mult", 0.75, "넘친 1 당 공격력 75%");
    private static final Patch.Val FOOD_SPEED = Patch.of(99, "right throw", "food_speed", 1.4, "— 임의로 정한 값");
    private static final Patch.Val AMMO_BASE = Patch.ofInt(99, "ammo", "ammo_base", 60, "AMMO_BASE");
    private static final Patch.Val AP_PER_AMMO = Patch.of(99, "ammo", "ap_per_ammo", 5, "AP_PER_AMMO");
    private static final Patch.Val REGEN_SEC = Patch.of(99, "ammo", "regen_sec", 3, "3초마다 1개 (기술가속 O)");
    private static final Patch.Val IDLE_MS = Patch.ofInt(99, "ammo", "idle_ms", 15_000, "15초 안 쓰면 (2026-12-05 : 30 → 15)");
    private static final Patch.Val IDLE_PER_SEC = Patch.of(99, "ammo", "idle_per_sec", 6, "초당 6개 (2026-12-05 : 5 → 6)");
    private static final Patch.Val SELF_FEED_MS = Patch.ofInt(99, "passive", "self_feed_ms", 8000, "패시브 : 포화가 꽉 찬 대상을 맞히면 내 배고픔 +1, 8초마다");
    private static final Patch.Val PLAYER_RESET_MS = Patch.ofInt(99, "passive", "player_reset_ms", 30_000, "스코어보드 30초 변동 없으면 0");
    private static final Patch.Val MOB_RESET_MS = Patch.ofInt(99, "passive", "mob_reset_ms", 20_000, "몹 내부 값 20초 변동 없으면 처음으로");
    private static final Patch.Val VOLLEY = Patch.ofInt(99, "Q volley", "volley", 5, "Q : 5개");
    private static final Patch.Val VOLLEY_COOLDOWN = Patch.of(99, "Q volley", "volley_cooldown", 15, "Q 쿨타임 (PS, AB 는 날개 다시 꺼내기) — 임의로 정한 값");
    private static final Patch.Val PEACE_MS = Patch.ofInt(99, "Q volley", "peace_ms", 20_000, "플레이어 테이밍 : 20초 동안 나에게 피해 0");
    private static final Patch.Val ALLY_LIFE_MS = Patch.ofInt(99, "Q volley", "ally_life_ms", 20 * 60_000L, "20분");
    private static final Patch.Val CAKE_COOLDOWN = Patch.of(99, "F cake", "cake_cooldown", 20, "F (AC) — 사용자 확인 (기본 20초)");
    private static final Patch.Val CAKE_HUNGER = Patch.ofInt(99, "F cake", "cake_hunger", 10, "CAKE_HUNGER");
    private static final Patch.Val CAKE_STAY_TICKS = Patch.ofInt(99, "F cake", "cake_stay_ticks", 20, "CAKE_STAY_TICKS");
    // ===== 여기까지 =====
    private static final int FOOD_MAX = 20;
    private static final float SAT_MAX = 20f;
    private static final float MOB_SAT_START = 5f;                  // 몹의 처음 포화 (플레이어 처음 접속 값) — 임의로 정한 값
    private static final double ALLY_FOLLOW = 30, ALLY_TP = 50;
    private static final double ALLY_GROUND_DEPTH = 128;            // 주인 아래 땅을 찾는 깊이 (없으면 주인 위치) — 임의로 정한 값
    private static final long CAKE_PREP_MS = SWORD_SWING_MS * 2;    // 케이크 준비 = 검 공격 간격 × 2
    private static final float CAKE_SCALE = 6f;                     // 케이크 크기 (지름 약 4.9m · 높이 약 3.1m) — 임의로 정한 값
    private static final double CAKE_RADIUS = 13.0 / 16 * CAKE_SCALE / 2, CAKE_HEIGHT = 8.3 / 16 * CAKE_SCALE;
    private static final double CAKE_FRONT = CAKE_RADIUS + 0.6;     // 내려칠 때 케이크 가운데 = 내 앞 약 3m — 임의로 정한 값
    private static final float HOLD_GAP = 0.3f;                     // 들고 있을 때 머리 위 틈
    private static final int SWING_DOWN_TICKS = 3;                  // 머리 위 → 앞으로 내리는 시간 — 임의로 정한 값
    private static final double SLAM_FALL = 1.6;                    // 공중에서 들고 떨어지는 속도 (블록/틱) — 임의로 정한 값
    private static final int SLAM_MAX_TICKS = 100;                  // 5초 넘게 떨어지면 그 자리에서 — 임의로 정한 값
    private static final double FOOD_GRAVITY = 0.03;   // — 임의로 정한 값
    private static final int FOOD_LIFE = 40;                        // 2초 — 임의로 정한 값
    private static final double FOOD_HIT = 0.45;                    // 맞는 거리 — 임의로 정한 값
    private static final float FOOD_SCALE = 0.7f;
    private static final long INFO_MS = 3000;                       // 맞은 대상 정보 표시 시간 — 임의로 정한 값
    private static final String[] FOODS = {"bread", "cake", "cookie", "croissant", "cupcake", "donut"};
    private static final NamespacedKey CAKE_MODEL = new NamespacedKey("grand_cake", "strawberry_tiers");
    private static final String OBJECTIVE = "can't_another_bite";
    private static final int PINK_RGB = 0xFF9EC4;
    private static final TextColor PINK = TextColor.color(PINK_RGB);
    private static final long GUI_DROP_WINDOW_MS = 100;

    private final Map<UUID, State> states = new HashMap<>();
    private final List<Food> foods = new ArrayList<>();
    private final Map<UUID, Belly> bellies = new HashMap<>();          // 몹 (내부 값)
    private final Map<UUID, Long> scoreChanged = new HashMap<>();      // 플레이어 스코어 마지막 변동
    private final Map<UUID, Ally> allies = new HashMap<>();            // 내 편 몹
    private final Map<UUID, Map<UUID, Long>> peace = new HashMap<>();  // 대상 플레이어 → (주인 → 끝 시각)
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();
    private int volleySeq = 0;
    private Objective objective;

    private static final class State {
        long nextThrow;
        double ammo = -1;               // -1 = 꽉 참 (처음)
        double regen;
        long lastUse;
        final List<int[]> pending = new ArrayList<>();      // {틱, 연발 번호 (0 = 우클릭)}
        double pendingAtk;
        final Map<Integer, Map<UUID, Integer>> volleyHits = new HashMap<>();
        UUID infoTarget;
        long infoUntil;
        long selfFeedAt;
        Cake cake;
    }

    private static final class Food {
        final WaterShot water = new WaterShot(FOOD_LIFE * (FOOD_SPEED.d() + FOOD_GRAVITY * FOOD_LIFE / 2));
        ItemDisplay d;
        Location pos;
        Vector vel;
        int life, volley;
        UUID owner;
        double atk;
        Quaternionf spin;
        float angle;
        AbilityUtil.Pierce pc;      // 관통 인챈트 (처음 움직일 때 만듦)
    }

    private static final class Belly {
        int food = FOOD_MAX;
        float sat = MOB_SAT_START;
        int stack;
        long last;
    }

    private static final class Ally {
        UUID owner;
        long until;
    }

    private enum Phase { HOLD, SLAM, LANDED }

    private static final class Cake {
        ItemDisplay d;
        Phase phase = Phase.HOLD;
        long readyAt;
        int ticks;
        Vector fwd;
        Location ground;
        double atk;
    }

    public Ability99_Bakery(MinecraftCookieAbility plugin) {
        super(plugin, Wings.PASTRY, Sound.ENTITY_ENDER_DRAGON_FLAP, PINK_RGB, "음식 던지기");
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 99;
    }

    @Override
    public String name() {
        return "열심히 먹엉 ㅎㅎ";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager() != null && plugin.getAbilityManager().getAbility(p) == this;
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    // =========================================================================
    // 음식 개수
    // =========================================================================

    private static int maxAmmo(Player p) {
        return AMMO_BASE.i() + (int) Math.floor(StatBridge.getMagic(p) / AP_PER_AMMO.d());
    }

    private static double ammo(Player p, State s) {
        int max = maxAmmo(p);
        if (s.ammo < 0 || s.ammo > max) s.ammo = max;
        return s.ammo;
    }

    // =========================================================================
    // 우클릭 · Q : 던지기
    // =========================================================================

    @Override
    public boolean onRightClick(Player p, AbilityManager m) {
        if (!canRightClick(p)) return false;
        tryThrow(p, m, false);
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!owns(p) || !worn(p.getUniqueId())) return;          // 날개를 꺼낸 동안만 Q = 한아름
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        event.setCancelled(true);
        tryThrow(p, plugin.getAbilityManager(), true);
    }

    private void tryThrow(Player p, AbilityManager m, boolean volley) {
        State s = state(p);
        if (s.cake != null && s.cake.phase != Phase.LANDED) return;        // 케이크를 든 동안 X
        if (AbilityUtil.isSilenced(p)) return;
        long now = System.currentTimeMillis();
        if (now < s.nextThrow) {                                           // 던지는 간격 (우클릭을 꾹 누르면 알아서 이어 던짐)
            if (volley) m.coolSound(p);
            return;
        }
        if (volley && !m.isReady(p, Cool.PS)) {
            m.coolSound(p);
            return;
        }
        double have = ammo(p, s);
        int need = volley ? VOLLEY.i() : 1;
        if (have < need) {
            if (volley || m.isFreshRightClick(p)) m.flashError(p, volley ? "음식이 부족해요 (5개 필요)" : "음식이 없어요");
            return;
        }
        int tick = Bukkit.getCurrentTick();
        int id = 0;
        int count;
        if (volley) {
            id = ++volleySeq;
            count = VOLLEY.i();
            s.ammo = have - VOLLEY.i();                         // 미리 5개
            m.setCooldown(p, Cool.PS, VOLLEY_COOLDOWN.d());
        } else {
            count = THROW_BASE.i() + THROW_PER_EXTRA.i() * (int) Math.floor(StatBridge.getMagic(p) / AP_PER_EXTRA.d());
        }
        for (int i = 0; i < count; i++) s.pending.add(new int[]{tick + i, id, 0});
        if (AbilityUtil.multishot(p))                       // 다중 발사 : 디저트를 쓰지 않는 2개 더 (과식 피해만, 테이밍 수에는 안 셈)
            for (int i = 0; i < 2; i++) s.pending.add(new int[]{tick + count + i, 0, 1});
        s.pendingAtk = StatBridge.getAttackDamage(p);
        s.nextThrow = now + Math.round(AbilityUtil.attackInterval(p, SWORD_SWING_MS) * THROW_GAP_MULT.d());
        s.lastUse = now;
        p.swingMainHand();
        m.showActionBar(p);
    }

    private void spawnFood(Player p, State s, int volley) {
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection().normalize();
        Location at = eye.clone().add(look.clone().multiply(0.6)).add(AbilityUtil.horizontalRight(p).multiply(0.25)).subtract(0, 0.2, 0);
        at.setYaw(0);
        at.setPitch(0);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        ItemStack it = new ItemStack(Material.BREAD);
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("little_bakery", FOODS[r.nextInt(FOODS.length)]));
        it.setItemMeta(meta);
        Food f = new Food();
        f.pos = at;
        f.vel = look.multiply(FOOD_SPEED.d());
        f.volley = volley;
        f.owner = p.getUniqueId();
        f.atk = s.pendingAtk;
        f.spin = new Quaternionf().rotateXYZ(r.nextFloat() * 6.28f, r.nextFloat() * 6.28f, 0);
        f.d = p.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(it);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTeleportDuration(1);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(f.spin), new Vector3f(FOOD_SCALE), new Quaternionf()));
        });
        foods.add(f);
        p.getWorld().playSound(at, Sound.ENTITY_SNOWBALL_THROW, 0.6f, 1.3f);
    }

    private void tickFoods() {
        for (Iterator<Food> it = foods.iterator(); it.hasNext(); ) {
            Food f = it.next();
            if (f.d == null || f.d.isDead() || ++f.life > FOOD_LIFE) {
                if (f.d != null) f.d.remove();
                it.remove();
                continue;
            }
            World w = f.pos.getWorld();
            Vector move = f.vel.clone().multiply(f.water.speed());
            double len = move.length();
            RayTraceResult blk = w.rayTraceBlocks(f.pos, f.vel.clone().normalize(), len, FluidCollisionMode.NEVER, true);
            Vector a = f.pos.toVector();
            Vector b = blk != null ? blk.getHitPosition() : a.clone().add(move);
            if (!f.water.advance(w, a, b)) {
                f.d.remove();
                it.remove();
                continue;
            }
            if (f.pc == null) {
                Player o = Bukkit.getPlayer(f.owner);
                if (o != null) f.pc = new AbilityUtil.Pierce(o);
            }
            LivingEntity best = null;
            double bestT = Double.MAX_VALUE;
            Location mid = a.clone().add(b).multiply(0.5).toLocation(w);
            for (LivingEntity e : w.getNearbyLivingEntities(mid, len / 2 + 2)) {
                if (!AbilityUtil.canHit(f.owner, e) || (f.pc != null && !f.pc.fresh(e))) continue;
                if (AbilityUtil.distanceToSegment(a, b, e) > FOOD_HIT) continue;
                double t = e.getBoundingBox().getCenter().distanceSquared(a);
                if (t < bestT) {
                    bestT = t;
                    best = e;
                }
            }
            if (best != null) {
                double atk0 = f.atk;
                if (f.pc != null) f.atk *= f.pc.mult();
                foodHit(f, best);
                f.atk = atk0;
                if (f.pc == null || !f.pc.after(best)) {
                    f.d.remove();
                    it.remove();
                    continue;
                }                                           // 관통 : 계속 날아감
            }
            if (blk != null) {
                w.spawnParticle(Particle.ITEM, b.getX(), b.getY(), b.getZ(), 6, 0.1, 0.1, 0.1, 0.05, f.d.getItemStack());
                f.d.remove();
                it.remove();
                continue;
            }
            f.pos.add(move);
            f.vel.setY(f.vel.getY() - FOOD_GRAVITY);
            f.angle += 0.5f;
            f.d.teleport(f.pos);
            f.d.setInterpolationDelay(0);
            f.d.setInterpolationDuration(1);
            f.d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(f.spin).rotateY(f.angle), new Vector3f(FOOD_SCALE), new Quaternionf()));
        }
    }

    private void foodHit(Food f, LivingEntity e) {
        Player p = Bukkit.getPlayer(f.owner);
        World w = e.getWorld();
        Location c = e.getBoundingBox().getCenter().toLocation(w);
        w.spawnParticle(Particle.ITEM, c, 8, 0.2, 0.2, 0.2, 0.05, f.d.getItemStack());
        w.playSound(c, Sound.ENTITY_GENERIC_EAT, 0.8f, 1.1f);
        if (p == null) return;
        int over = feed(p, e, 1, f.atk * f.water.damage());
        State s = state(p);
        long now = System.currentTimeMillis();
        if (over > 0 && now >= s.selfFeedAt && p.getFoodLevel() < FOOD_MAX) {     // 패시브 : 나도 한입
            s.selfFeedAt = now + SELF_FEED_MS.l();
            p.setFoodLevel(p.getFoodLevel() + 1);
            p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EAT, 0.6f, 1.4f);
        }
        s.infoTarget = e.getUniqueId();
        s.infoUntil = System.currentTimeMillis() + INFO_MS;
        plugin.getAbilityManager().showActionBar(p);
        if (f.volley == 0) {
            commandAllies(p, e);
        } else {
            Map<UUID, Integer> hits = s.volleyHits.computeIfAbsent(f.volley, k -> new HashMap<>());
            int n = hits.merge(e.getUniqueId(), 1, Integer::sum);
            if (n >= VOLLEY.i()) {
                s.volleyHits.remove(f.volley);
                tame(p, e);
            }
            if (s.volleyHits.size() > 8) s.volleyHits.clear();
        }
    }

    // =========================================================================
    // 배고픔 · 포화 · 스코어 (can't_another_bite)
    // =========================================================================

    private Objective objective() {
        if (objective != null) {
            try {
                objective.getName();
                return objective;
            } catch (IllegalStateException ex) {
                objective = null;
            }
        }
        var board = Bukkit.getScoreboardManager().getMainScoreboard();
        objective = board.getObjective(OBJECTIVE);
        if (objective == null) {
            try {
                objective = board.registerNewObjective(OBJECTIVE, Criteria.DUMMY, Component.text("can't another bite"));
            } catch (IllegalArgumentException ex) {            // 이름의 ' 를 못 쓰는 경우 대비
                objective = board.getObjective("cant_another_bite");
                if (objective == null) objective = board.registerNewObjective("cant_another_bite", Criteria.DUMMY, Component.text("can't another bite"));
            }
        }
        return objective;
    }

    private static int armorNeed(LivingEntity e) {
        AttributeInstance a = e.getAttribute(Attribute.ARMOR);
        return a == null ? 0 : (int) Math.ceil(a.getValue() - 1e-6);
    }

    /** units 만큼 먹임 : 배고픔 → 포화 → 넘친 것마다 스코어 +1, 스코어 ≥ 방어력이면 1 당 공격력 75% 방어 무시 피해. 돌려주는 값 = 넘친 수 */
    private int feed(Player owner, LivingEntity e, int units, double atk) {
        int need = armorNeed(e);
        int dmgUnits = 0, over = 0;
        long now = System.currentTimeMillis();
        if (e instanceof Player t) {
            int food = t.getFoodLevel();
            float sat = t.getSaturation();
            var score = objective().getScore(t.getName());
            int stack = score.isScoreSet() ? score.getScore() : 0;
            boolean stackChanged = false;
            for (int i = 0; i < units; i++) {
                if (food < FOOD_MAX) food++;
                else if (sat < SAT_MAX) sat = Math.min(SAT_MAX, sat + 1);
                else {
                    over++;
                    stack++;
                    stackChanged = true;
                    if (stack >= need) dmgUnits++;
                }
            }
            t.setFoodLevel(food);
            t.setSaturation(sat);
            if (stackChanged) {
                score.setScore(stack);
                scoreChanged.put(t.getUniqueId(), now);
            }
        } else {
            Belly b = belly(e, now);
            for (int i = 0; i < units; i++) {
                if (b.food < FOOD_MAX) b.food++;
                else if (b.sat < SAT_MAX) b.sat = Math.min(SAT_MAX, b.sat + 1);
                else {
                    over++;
                    b.stack++;
                    if (b.stack >= need) dmgUnits++;
                }
            }
            b.last = now;
        }
        if (dmgUnits > 0) {
            e.setNoDamageTicks(0);
            AbilityUtil.pierceDamage(e, dmgUnits * atk * DMG_MULT.d(), owner);
            e.getWorld().spawnParticle(Particle.DUST, e.getBoundingBox().getCenter().toLocation(e.getWorld()), 10, 0.3, 0.4, 0.3, 0,
                    new Particle.DustOptions(Color.fromRGB(0xFF6FA8), 1.2f));
        }
        return over;
    }

    private Belly belly(LivingEntity e, long now) {
        Belly b = bellies.get(e.getUniqueId());
        if (b == null || now - b.last > MOB_RESET_MS.l()) {
            b = new Belly();
            bellies.put(e.getUniqueId(), b);
        }
        return b;
    }

    private void resetStale(long now) {
        bellies.values().removeIf(b -> now - b.last > MOB_RESET_MS.l());
        for (Iterator<Map.Entry<UUID, Long>> it = scoreChanged.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Long> en = it.next();
            if (now - en.getValue() < PLAYER_RESET_MS.l()) continue;
            it.remove();
            Player t = Bukkit.getPlayer(en.getKey());
            String name = t != null ? t.getName() : Bukkit.getOfflinePlayer(en.getKey()).getName();
            if (name != null) objective().getScore(name).setScore(0);
        }
        for (Iterator<Map<UUID, Long>> it = peace.values().iterator(); it.hasNext(); ) {
            Map<UUID, Long> m = it.next();
            m.values().removeIf(u -> u < now);
            if (m.isEmpty()) it.remove();
        }
    }

    // =========================================================================
    // 테이밍 · 내 편 몹
    // =========================================================================

    private static boolean untamable(LivingEntity e) {
        return e instanceof Slime || e instanceof Wither || e instanceof EnderDragon || e instanceof Warden || e instanceof ElderGuardian;
    }

    private void tame(Player p, LivingEntity e) {
        World w = e.getWorld();
        Location c = e.getBoundingBox().getCenter().toLocation(w);
        if (e instanceof Player t) {
            peace.computeIfAbsent(t.getUniqueId(), k -> new HashMap<>()).put(p.getUniqueId(), System.currentTimeMillis() + PEACE_MS.l());
            Bukkit.broadcast(Component.text(p.getName() + " 님이 푸짐한 선물을 주어 20초간 " + t.getName() + " 님이 " + p.getName()
                    + " 님에게 가하는 피해가 0이 됩니다.", PINK));
            w.spawnParticle(Particle.HEART, c.add(0, 0.6, 0), 6, 0.4, 0.3, 0.4, 0);
            w.playSound(c, Sound.ENTITY_PLAYER_BURP, 1f, 1f);
            return;
        }
        if (Cc.bossTame(e)) {                                // 보스 = 테이밍 대신 5초 공격 금지
            w.spawnParticle(Particle.ANGRY_VILLAGER, c, 6, 0.4, 0.3, 0.4, 0);
            w.playSound(c, Sound.ENTITY_PLAYER_BURP, 1f, 0.7f);
            return;
        }
        if (!(e instanceof Mob mob) || untamable(e) || allies.containsKey(e.getUniqueId()) || Cc.blocked(e, Cc.Type.TAME)) return;
        Ally a = new Ally();
        a.owner = p.getUniqueId();
        a.until = System.currentTimeMillis() + ALLY_LIFE_MS.l();
        allies.put(e.getUniqueId(), a);
        AbilityUtil.own(mob, p);
        mob.setTarget(null);
        mob.setRemoveWhenFarAway(false);
        mob.setPersistent(false);                           // 서버가 꺼지면 남지 않음
        mob.customName(Component.text("♥ " + p.getName(), PINK));
        mob.setCustomNameVisible(true);
        bellies.remove(e.getUniqueId());
        w.spawnParticle(Particle.HEART, c.add(0, 0.6, 0), 8, 0.5, 0.4, 0.5, 0);
        w.playSound(c, Sound.ENTITY_PLAYER_BURP, 1f, 1.2f);
    }

    private void commandAllies(Player p, LivingEntity target) {
        if (allies.containsKey(target.getUniqueId())) return;
        for (Map.Entry<UUID, Ally> en : allies.entrySet()) {
            if (!en.getValue().owner.equals(p.getUniqueId())) continue;
            if (Bukkit.getEntity(en.getKey()) instanceof Mob mob && mob.getWorld() == target.getWorld() && mob != target) mob.setTarget(target);
        }
    }

    private void removeAlly(UUID id) {
        allies.remove(id);
        Entity e = Bukkit.getEntity(id);
        if (e != null) {
            e.getWorld().spawnParticle(Particle.POOF, e.getLocation().add(0, 0.5, 0), 8, 0.3, 0.3, 0.3, 0.02);
            e.remove();
        }
    }

    private void removeAlliesOf(UUID owner) {
        List<UUID> ids = new ArrayList<>();
        for (Map.Entry<UUID, Ally> en : allies.entrySet()) if (en.getValue().owner.equals(owner)) ids.add(en.getKey());
        for (UUID id : ids) removeAlly(id);
    }

    private void tickAllies(long now) {
        for (UUID id : new ArrayList<>(allies.keySet())) {
            Ally a = allies.get(id);
            Entity en = Bukkit.getEntity(id);
            Player o = Bukkit.getPlayer(a.owner);
            if (!(en instanceof Mob mob) || mob.isDead() || o == null || now > a.until) {
                removeAlly(id);
                continue;
            }
            // 기준 = 주인이 공중에 있으면 그 아래 땅 (날개로 날아도 몹이 하늘로 순간이동하지 않게, 2026-12-05)
            Location anchor = o.getLocation();
            if (!o.isOnGround()) {
                Location g = AbilityUtil.groundBelow(anchor, ALLY_GROUND_DEPTH);
                if (g != null) anchor = g;
            }
            boolean otherWorld = mob.getWorld() != o.getWorld();
            double d = otherWorld ? Double.MAX_VALUE : mob.getLocation().distance(anchor);
            if (d > ALLY_TP) {
                ThreadLocalRandom r = ThreadLocalRandom.current();
                Location to = anchor.clone().add(r.nextDouble(-2, 2), 0, r.nextDouble(-2, 2));
                if (!to.getBlock().isPassable()) to = anchor.clone();
                mob.setTarget(null);
                mob.teleport(to);
            } else if (d > ALLY_FOLLOW) {
                mob.setTarget(null);
                mob.getPathfinder().moveTo(anchor, 1.3);
            }
        }
    }

    private static Entity attacker(Entity damager) {
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Entity sh) return sh;
        return damager;
    }

    private boolean sameSide(UUID owner, Entity e) {
        if (e.getUniqueId().equals(owner)) return true;
        Ally a = allies.get(e.getUniqueId());
        return a != null && a.owner.equals(owner);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        Ally a = allies.get(event.getEntity().getUniqueId());
        if (a == null || event.getTarget() == null) return;
        // 내 편 : 나 · 같은 편은 노리지 않음. 스스로 고른 대상도 X (내 명령 · 반격 = setTarget 만)
        if (sameSide(a.owner, event.getTarget()) || event.getReason() != EntityTargetEvent.TargetReason.CUSTOM) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        Entity src = attacker(event.getDamager());
        Entity victim = event.getEntity();
        // 내 편 몹이 주인 · 같은 편을 때림 → X
        Ally byAlly = allies.get(src.getUniqueId());
        if (byAlly != null && sameSide(byAlly.owner, victim)) {
            event.setCancelled(true);
            return;
        }
        // 플레이어 테이밍 : 20초 동안 나에게 피해 0
        Map<UUID, Long> pc = peace.get(src.getUniqueId());
        if (pc != null && pc.getOrDefault(victim.getUniqueId(), 0L) > System.currentTimeMillis()) {
            event.setCancelled(true);
            return;
        }
        // 누가 (주인 빼고) 내 편을 때리면 반격
        Ally a = allies.get(victim.getUniqueId());
        if (a != null && victim instanceof Mob mob && src instanceof LivingEntity le && !sameSide(a.owner, src) && le != mob) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (mob.isValid() && le.isValid()) mob.setTarget(le);
            });
        }
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        UUID id = event.getEntity().getUniqueId();
        allies.remove(id);
        bellies.remove(id);
    }

    // =========================================================================
    // F : 케이크 (머리 위에 들기 → 내 앞에 내려치기)
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        if (AbilityUtil.isUtilCombo(p)) return super.onSwapHand(p, m);     // 날개 꺼내기 · 넣기
        if (!worn(p.getUniqueId())) return false;
        tryCake(p, m);
        return true;
    }

    private void tryCake(Player p, AbilityManager m) {
        State s = state(p);
        if (AbilityUtil.isSilenced(p) || s.cake != null) return;
        if (!m.isReady(p, Cool.AC)) {
            m.coolSound(p);
            return;
        }
        Cake c = new Cake();
        long prep = AbilityUtil.attackInterval(p, CAKE_PREP_MS);
        c.readyAt = System.currentTimeMillis() + prep;
        c.atk = StatBridge.getAttackDamage(p);
        ItemStack it = new ItemStack(Material.CAKE);
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(CAKE_MODEL);
        it.setItemMeta(meta);
        Location at = p.getLocation();
        at.setYaw(0);
        at.setPitch(0);
        float yaw = yawRad(p);
        int prepTicks = (int) Math.max(1, prep / 50);
        c.d = p.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(it);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setViewRange(2f);
            d.setTransformation(holdTr(CAKE_SCALE * 0.2f, yaw));
        });
        p.addPassenger(c.d);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (s.cake == c && c.phase == Phase.HOLD && c.d.isValid()) {
                c.d.setInterpolationDelay(0);
                c.d.setInterpolationDuration(prepTicks);
                c.d.setTransformation(holdTr(CAKE_SCALE, yaw));
            }
        }, 1L);
        s.cake = c;
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 0.6f);
        m.showActionBar(p);
    }

    private static float yawRad(Player p) {
        return (float) Math.toRadians(-p.getLocation().getYaw());
    }

    /** 머리 위 (탑승한 디스플레이 기준점 = 발 + 키) */
    private static Transformation holdTr(float sc, float yaw) {
        return new Transformation(new Vector3f(0, HOLD_GAP + sc * 0.5f, 0), new Quaternionf().rotateY(yaw), new Vector3f(sc), new Quaternionf());
    }

    /** 내 앞 바닥 (발 높이) */
    private static Transformation frontTr(Player p, Vector fwd, float yaw) {
        float h = (float) p.getHeight();
        return new Transformation(new Vector3f((float) (fwd.getX() * CAKE_FRONT), -h + CAKE_SCALE * 0.5f, (float) (fwd.getZ() * CAKE_FRONT)),
                new Quaternionf().rotateY(yaw), new Vector3f(CAKE_SCALE), new Quaternionf());
    }

    private void tickCake(Player p, State s) {
        Cake c = s.cake;
        if (c == null) return;
        if (c.phase != Phase.LANDED && (p.isDead() || !worn(p.getUniqueId()) || c.d == null || !c.d.isValid() || c.d.getVehicle() != p)) {
            cancelCake(p, s);
            return;
        }
        switch (c.phase) {
            case HOLD -> {
                c.ticks++;
                if (c.ticks % 2 == 0 && c.ticks > 2) {              // 내가 보는 쪽으로 돌림
                    c.d.setInterpolationDelay(0);
                    c.d.setInterpolationDuration(2);
                    c.d.setTransformation(holdTr(CAKE_SCALE, yawRad(p)));
                }
                if (System.currentTimeMillis() >= c.readyAt) startSlam(p, c);
            }
            case SLAM -> {
                c.ticks++;
                boolean ground = p.isOnGround() || groundNear(p);
                if (c.ticks >= SWING_DOWN_TICKS && ground || c.ticks >= SLAM_MAX_TICKS) {
                    impact(p, s, c);
                    return;
                }
                if (!ground) {                                      // 케이크를 든 채 그대로 떨어짐
                    p.setFlying(false);
                    p.setVelocity(new Vector(0, -SLAM_FALL, 0));
                    p.setFallDistance(0);
                }
            }
            case LANDED -> {
                if (++c.ticks >= CAKE_STAY_TICKS.i()) {
                    c.ground.getWorld().spawnParticle(Particle.BLOCK, c.ground.clone().add(0, 1, 0), 40, CAKE_RADIUS * 0.6, 1, CAKE_RADIUS * 0.6, 0,
                            Material.CAKE.createBlockData());
                    c.d.remove();
                    s.cake = null;
                }
            }
        }
    }

    private static boolean groundNear(Player p) {
        return p.getWorld().hasCollisionsIn(p.getBoundingBox().shift(0, -0.3, 0).expand(-0.02)) || p.isInWater();
    }

    private void startSlam(Player p, Cake c) {
        c.phase = Phase.SLAM;
        c.ticks = 0;
        c.fwd = AbilityUtil.horizontalForward(p);
        float yaw = yawRad(p);
        c.d.setInterpolationDelay(0);
        c.d.setInterpolationDuration(SWING_DOWN_TICKS);
        c.d.setTransformation(frontTr(p, c.fwd, yaw));
        stopBoost(p);
        p.setFlying(false);
        crossbowPose(p, true);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PHANTOM_SWOOP, 1f, 0.6f);
    }

    private void impact(Player p, State s, Cake c) {
        Location feet = p.getLocation();
        c.ground = feet.clone().add(c.fwd.clone().multiply(CAKE_FRONT));
        c.ground.setYaw(0);
        c.ground.setPitch(0);
        c.phase = Phase.LANDED;
        c.ticks = 0;
        Transformation tr = c.d.getTransformation();
        p.removePassenger(c.d);
        c.d.setTeleportDuration(0);
        c.d.teleport(c.ground);
        c.d.setInterpolationDuration(0);
        c.d.setTransformation(new Transformation(new Vector3f(0, CAKE_SCALE * 0.5f, 0), tr.getLeftRotation(), tr.getScale(), new Quaternionf()));
        crossbowPose(p, false);
        p.setVelocity(new Vector());
        p.setFallDistance(0);
        plugin.getAbilityManager().setCooldown(p, Cool.AC, CAKE_COOLDOWN.d());
        cakeSlam(p, c);
    }

    private void cakeSlam(Player p, Cake c) {
        World w = c.ground.getWorld();
        w.playSound(c.ground, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.4f);
        w.playSound(c.ground, Sound.BLOCK_WOOL_PLACE, 1.5f, 0.5f);
        w.spawnParticle(Particle.BLOCK, c.ground.clone().add(0, 0.3, 0), 80, CAKE_RADIUS * 0.7, 0.2, CAKE_RADIUS * 0.7, 0, Material.CAKE.createBlockData());
        double gy = c.ground.getY();
        LivingEntity last = null;
        for (LivingEntity e : w.getNearbyLivingEntities(c.ground, CAKE_RADIUS + 2, CAKE_HEIGHT + 2)) {
            if (!AbilityUtil.canHit(p, e)) continue;
            var box = e.getBoundingBox();
            if (box.getMaxY() < gy - 0.5 || box.getMinY() > gy + CAKE_HEIGHT) continue;
            double dx = box.getCenterX() - c.ground.getX(), dz = box.getCenterZ() - c.ground.getZ();
            if (Math.sqrt(dx * dx + dz * dz) > CAKE_RADIUS + box.getWidthX() / 2) continue;
            feed(p, e, CAKE_HUNGER.i(), c.atk);
            w.playSound(e.getLocation(), Sound.ENTITY_GENERIC_EAT, 1f, 0.8f);
            last = e;
        }
        if (last != null) {
            State s = state(p);
            s.infoTarget = last.getUniqueId();
            s.infoUntil = System.currentTimeMillis() + INFO_MS;
        }
    }

    /** 준비 · 내려치기 도중 취소 (쿨타임 X) */
    private void cancelCake(Player p, State s) {
        Cake c = s.cake;
        if (c == null) return;
        if (c.d != null) {
            if (p != null && c.d.isValid()) c.d.getWorld().spawnParticle(Particle.POOF, p.getLocation().add(0, p.getHeight() + 1, 0), 10, 0.6, 0.4, 0.6, 0.02);
            c.d.remove();
        }
        if (p != null && c.phase == Phase.SLAM) crossbowPose(p, false);
        s.cake = null;
    }

    /** 석궁 자세 : 보이지 않는 장전된 석궁을 왼손에 든 것처럼 보냄 (실제 인벤토리는 그대로) */
    private static void crossbowPose(Player p, boolean on) {
        ItemStack it;
        if (on) {
            it = new ItemStack(Material.CROSSBOW);
            if (it.getItemMeta() instanceof CrossbowMeta cm) {
                cm.addChargedProjectile(new ItemStack(Material.ARROW));
                cm.setItemModel(NamespacedKey.minecraft("air"));
                it.setItemMeta(cm);
            }
        } else {
            it = p.getInventory().getItemInOffHand();
        }
        for (Player v : p.getWorld().getPlayers()) v.sendEquipmentChange(p, EquipmentSlot.OFF_HAND, it);
        if (!on) p.updateInventory();
    }

    @Override
    protected boolean moving(Player p) {
        State s = states.get(p.getUniqueId());
        return s != null && s.cake != null && s.cake.phase == Phase.SLAM;   // 내려치는 동안 비행이 띄우지 않게
    }

    /** 케이크를 드는 동안 인벤토리를 열면 취소 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player p) holdInterrupted(p);
    }

    private void holdInterrupted(Player p) {
        State s = states.get(p.getUniqueId());
        if (s != null && s.cake != null && s.cake.phase == Phase.HOLD) {
            cancelCake(p, s);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.6f);
        }
    }

    // =========================================================================
    // 틱
    // =========================================================================

    private void tickAll() {
        long now = System.currentTimeMillis();
        int tick = Bukkit.getCurrentTick();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null || !owns(p)) continue;
            for (Iterator<int[]> it = s.pending.iterator(); it.hasNext(); ) {
                int[] pd = it.next();
                if (pd[0] > tick) continue;
                it.remove();
                if (pd[1] == 0 && pd[2] == 0) {                 // 우클릭 (추가분 포함) : 던질 때 1개씩 (다중 발사 추가분 = 소모 X)
                    if (ammo(p, s) < 1) continue;
                    s.ammo -= 1;
                }
                spawnFood(p, s, pd[1]);
            }
            tickCake(p, s);
        }
        tickFoods();
        if (tick % 20 == 0) {
            tickAllies(now);
            resetStale(now);
        }
    }

    @Override
    public void onTick(Player p, AbilityManager m) {
        State s = state(p);
        long now = System.currentTimeMillis();
        int max = maxAmmo(p);
        double have = ammo(p, s);
        if (have < max) {
            double per;
            if (s.lastUse != 0 && now - s.lastUse >= IDLE_MS.l()) per = IDLE_PER_SEC.d() * 0.1;
            else {
                double haste = Math.max(0, Math.min(90, StatBridge.getSkillHaste(p)));
                per = 0.1 / (REGEN_SEC.d() * (1 - haste / 100.0));
            }
            s.regen += per;
            if (s.regen >= 1) {
                int add = (int) Math.floor(s.regen);
                s.regen -= add;
                s.ammo = Math.min(max, have + add);
            }
            m.showActionBar(p);
        } else {
            s.regen = 0;
        }
        if (s.cake != null || s.infoUntil > now || !m.isReady(p, Cool.PS) || !m.isReady(p, Cool.AC)) m.showActionBar(p);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvClick(InventoryClickEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
        if (event.getWhoClicked() instanceof Player p) holdInterrupted(p);     // 내 인벤토리는 열어도 신호가 없어서 클릭으로 확인
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvDrag(InventoryDragEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
        if (event.getWhoClicked() instanceof Player p) holdInterrupted(p);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCreative(InventoryCreativeEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @Override
    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Food f : foods) if (f.d != null) f.d.remove();
        foods.clear();
        for (Map.Entry<UUID, State> en : states.entrySet()) cancelCake(Bukkit.getPlayer(en.getKey()), en.getValue());
        for (UUID id : new ArrayList<>(allies.keySet())) removeAlly(id);
        super.onDisable(event);
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    protected Component rightBar(Player p) {
        State s = state(p);
        int max = maxAmmo(p);
        int have = (int) Math.floor(ammo(p, s));
        return Component.text("우클릭 - 음식 " + have + "/" + max, have > 0 ? NamedTextColor.WHITE : NamedTextColor.GRAY);
    }

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        State s = state(p);
        long now = System.currentTimeMillis();
        List<Component> parts = new ArrayList<>();
        Component base = super.actionBar(p, m);
        if (base != null) parts.add(base);
        else if (worn(p.getUniqueId()) || ammo(p, s) < maxAmmo(p)) parts.add(rightBar(p).color(NamedTextColor.GRAY));
        if (!m.isReady(p, Cool.PS)) parts.add(Component.text("Q 한아름 " + Cool.format(m.get(p, Cool.PS)) + "s", NamedTextColor.GRAY));
        if (s.cake != null && s.cake.phase != Phase.LANDED) parts.add(Component.text("케이크!", PINK));
        else if (!m.isReady(p, Cool.AC)) parts.add(Component.text("F 케이크 " + Cool.format(m.get(p, Cool.AC)) + "s", NamedTextColor.GRAY));
        if (s.infoUntil > now && s.infoTarget != null) {
            Component info = targetInfo(s.infoTarget, now);
            if (info != null) parts.add(info);
        }
        if (parts.isEmpty()) return null;
        Component out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) out = out.append(Component.text("  |  ", NamedTextColor.DARK_GRAY));
            out = out.append(parts.get(i));
        }
        return out;
    }

    private Component targetInfo(UUID id, long now) {
        Entity e = Bukkit.getEntity(id);
        if (!(e instanceof LivingEntity le) || le.isDead()) return null;
        int food, stack;
        float sat;
        String name;
        if (e instanceof Player t) {
            food = t.getFoodLevel();
            sat = t.getSaturation();
            var sc = objective().getScore(t.getName());
            stack = sc.isScoreSet() ? sc.getScore() : 0;
            name = t.getName();
        } else {
            Belly b = bellies.get(id);
            if (b == null || now - b.last > MOB_RESET_MS.l()) b = new Belly();
            food = b.food;
            sat = b.sat;
            stack = b.stack;
            name = e.customName() != null ? net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(e.customName()) : e.getName();
        }
        // 배고픔이 덜 찼으면 포화는 오를 수 없음 → 지금 차는 것 하나만 (2026-12-05)
        if (food < FOOD_MAX) return Component.text(name + " 배고픔 " + food + "/" + FOOD_MAX, PINK);
        if (sat < SAT_MAX) return Component.text(name + " 포화 " + (int) Math.floor(sat) + "/" + (int) SAT_MAX, PINK);
        return Component.text(name + " 한입 더 " + stack + "/" + armorNeed(le), PINK);
    }

    // =========================================================================
    // 초기화
    // =========================================================================

    @Override
    protected void stow(Player p) {
        State s = states.get(p.getUniqueId());
        if (s != null) cancelCake(p, s);                    // 날개를 넣으면 케이크도 취소
        super.stow(p);
    }

    @Override
    public void clear(UUID uuid) {
        super.clear(uuid);                                  // → onQuit
        State s = states.remove(uuid);
        if (s != null) cancelCake(Bukkit.getPlayer(uuid), s);
    }

    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s != null) {                                    // 진행 중인 것만 끝내고 음식 개수는 남김 (규칙 12)
            cancelCake(Bukkit.getPlayer(uuid), s);
            s.pending.clear();
            s.volleyHits.clear();
        }
        removeAlliesOf(uuid);                               // 내 편 몹은 나가면 바로 사라짐
        super.onQuit(uuid);
    }

    @Override
    public void onRejoin(Player p, long offlineMs) {
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        if (s.lastUse != 0) s.lastUse += offlineMs;         // 나가 있는 동안은 "안 쓴 시간" 으로 안 셈
        s.nextThrow += offlineMs;
    }
}
