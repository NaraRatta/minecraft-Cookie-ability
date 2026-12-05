package org.ratta.minecraftCookieAbility.ability.abilities;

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
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.Objective;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 99번 - 열심히 먹엉 ㅎㅎ (Claude, 2026-12-05) — 모델 : 사용자 제공 Little Bakery (빵 6종) · Grand Strawberry Cake
 *   [우클릭 꾹] 2초 준비 (검 기준, 공격속도 영향). 무기 공격 쿨타임이 다 찼을 때만 시작 (같은 종류 무기로 바꾼 것은 괜찮음)
 *   [우클릭 꾹 + F] 음식 던지기 — 간격 = 공격 간격 × 1.2. ap 30 당 0.05초 간격으로 1개 더
 *        맞으면 배고픔 +1 → 배고픔이 꽉 차면 포화 +1 → 포화도 꽉 찬 뒤 맞을 때마다 스코어보드 can't_another_bite +1 (대상마다 따로)
 *        스코어가 대상 방어력 (갑옷 포함) 에 닿으면 그때부터 방어 무시 피해 공격력 75%. 플레이어 = 30초, 몹 = 20초 (내부 값) 변동 없으면 0
 *        맞은 대상의 배고픔 · 포화 · 스코어를 액션바에 표시. 내 편 몹이 이 대상을 함께 공격
 *   [우클릭 꾹 + Q] 음식 5개 (0.05초 간격). 5개 모두 한 대상에 맞으면 테이밍
 *        몹 (슬라임 · 마그마큐브 · 위더 · 엔더드래곤 · 워든 · 엘더가디언 제외) = 내 편 : 나를 안 때림, 30m 멀어지면 따라옴, 50m 넘으면 내 옆으로 순간이동,
 *        누가 (나 빼고) 때리면 반격. 내가 나가면 바로 사라짐, 20분 뒤 사라짐
 *        플레이어 = 채팅으로 알리고 20초 동안 그 플레이어가 나에게 주는 피해 0
 *   음식 : 최대 60 + ap 5 당 1개, 3초마다 1개 (기술가속 O). 30초 동안 안 쓰면 초당 5개
 *   [앉기 + F] 거대한 케이크 준비 (검 공격 간격 × 2) → 모델 크기만큼 내려침. 맞은 대상 배고픔 강제 +10 (넘친 만큼 포화 → 스코어),
 *        스코어가 방어력에 닿은 뒤 넘친 1 당 공격력 75% (방어 무시)
 */
public class Ability99_Bakery implements Ability, Listener {

    private static final long SWORD_SWING_MS = 625;                 // 검 공격 간격 (1 ÷ 1.6)
    private static final long PREP_MS = 2000;                       // 우클릭 준비 (검 기준)
    private static final double THROW_GAP_MULT = 1.2;               // 던지는 간격 = 공격 간격 × 1.2
    private static final double AP_PER_EXTRA = 30;                  // ap 30 당 1개 더 (0.05초 = 1틱 간격)
    private static final int AMMO_BASE = 60;
    private static final double AP_PER_AMMO = 5;
    private static final double REGEN_SEC = 3;                      // 3초마다 1개 (기술가속 O)
    private static final long IDLE_MS = 30_000;                     // 30초 안 쓰면
    private static final double IDLE_PER_SEC = 5;                   // 초당 5개
    private static final double DMG_MULT = 0.75;                    // 넘친 1 당 공격력 75%
    private static final long PLAYER_RESET_MS = 30_000;             // 스코어보드 30초 변동 없으면 0
    private static final long MOB_RESET_MS = 20_000;                // 몹 내부 값 20초 변동 없으면 처음으로
    private static final int FOOD_MAX = 20;
    private static final float SAT_MAX = 20f;
    private static final float MOB_SAT_START = 5f;                  // 몹의 처음 포화 (플레이어 처음 접속 값) — 임의로 정한 값
    private static final int VOLLEY = 5;                            // Q : 5개
    private static final double VOLLEY_COOLDOWN = 15;               // Q 쿨타임 (AB) — 임의로 정한 값
    private static final long PEACE_MS = 20_000;                    // 플레이어 테이밍 : 20초 동안 나에게 피해 0
    private static final double ALLY_FOLLOW = 30, ALLY_TP = 50;
    private static final long ALLY_LIFE_MS = 20 * 60_000L;          // 20분
    private static final long CAKE_PREP_MS = SWORD_SWING_MS * 2;    // 케이크 준비 = 검 공격 간격 × 2
    private static final double CAKE_COOLDOWN = 20;                 // 앉기+F (AC) — 사용자 확인 (기본 20초)
    private static final float CAKE_SCALE = 6f;                     // 케이크 크기 (지름 약 4.9m · 높이 약 3.1m) — 임의로 정한 값
    private static final double CAKE_RADIUS = 13.0 / 16 * CAKE_SCALE / 2, CAKE_HEIGHT = 8.3 / 16 * CAKE_SCALE;
    private static final double CAKE_DIST = 4;                      // 내 앞 4m 바닥에 — 임의로 정한 값
    private static final double CAKE_DROP_H = 6;                    // 준비 동안 6m 위에 떠 있음 — 임의로 정한 값
    private static final int CAKE_FALL_TICKS = 4, CAKE_STAY_TICKS = 20;
    private static final int CAKE_HUNGER = 10;
    private static final double FOOD_SPEED = 1.4, FOOD_GRAVITY = 0.03;   // — 임의로 정한 값
    private static final int FOOD_LIFE = 40;                        // 2초 — 임의로 정한 값
    private static final double FOOD_HIT = 0.45;                    // 맞는 거리 — 임의로 정한 값
    private static final float FOOD_SCALE = 0.7f;
    private static final long INFO_MS = 3000;                       // 맞은 대상 정보 표시 시간 — 임의로 정한 값
    private static final String[] FOODS = {"bread", "cake", "cookie", "croissant", "cupcake", "donut"};
    private static final NamespacedKey CAKE_MODEL = new NamespacedKey("grand_cake", "strawberry_tiers");
    private static final String OBJECTIVE = "can't_another_bite";
    private static final TextColor PINK = TextColor.color(0xFF9EC4);
    private static final long GUI_DROP_WINDOW_MS = 100;

    private final MinecraftCookieAbility plugin;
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
        long prepStart, prepMs;
        boolean prepReady;
        long nextThrow;
        double ammo = -1;               // -1 = 꽉 참 (처음)
        double regen;
        long lastUse;
        long lastSwing;
        boolean sameKindSwitch;
        final List<int[]> pending = new ArrayList<>();      // {틱, 연발 번호 (0 = F)}
        double pendingAtk;
        final Map<Integer, Map<UUID, Integer>> volleyHits = new HashMap<>();
        UUID infoTarget;
        long infoUntil;
        Cake cake;
    }

    private static final class Food {
        ItemDisplay d;
        Location pos;
        Vector vel;
        int life, volley;
        UUID owner;
        double atk;
        Quaternionf spin;
        float angle;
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

    private static final class Cake {
        ItemDisplay d;
        Location ground;
        long readyAt;
        int fallTick = -1, stayTick;
        double atk;
    }

    public Ability99_Bakery(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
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
        return AMMO_BASE + (int) Math.floor(StatBridge.getMagic(p) / AP_PER_AMMO);
    }

    private static double ammo(Player p, State s) {
        int max = maxAmmo(p);
        if (s.ammo < 0 || s.ammo > max) s.ammo = max;
        return s.ammo;
    }

    // =========================================================================
    // 우클릭 준비
    // =========================================================================

    private static String kind(ItemStack it) {
        if (it == null || it.getType().isAir()) return "HAND";
        String n = it.getType().name();
        int i = n.lastIndexOf('_');
        return i < 0 ? n : n.substring(i + 1);
    }

    /** 무기 공격 쿨타임이 다 찼는지 (같은 종류 무기로 바꿔서 줄어든 것은 무시) */
    private static boolean weaponReady(Player p, State s) {
        if (p.getAttackCooldown() >= 0.95f) return true;
        return s.sameKindSwitch && System.currentTimeMillis() - s.lastSwing >= AbilityUtil.attackInterval(p, SWORD_SWING_MS);
    }

    @Override
    public boolean onRightClick(Player p, AbilityManager m) {
        State s = state(p);
        if (s.prepStart != 0) return false;
        if (AbilityUtil.isSilenced(p)) return false;
        if (!weaponReady(p, s)) {
            if (m.isFreshRightClick(p)) m.coolSound(p);
            return false;
        }
        s.prepStart = System.currentTimeMillis();
        s.prepMs = AbilityUtil.attackInterval(p, PREP_MS);
        s.prepReady = false;
        m.showActionBar(p);
        return false;
    }

    private static boolean prepared(State s) {
        return s.prepStart != 0 && s.prepReady;
    }

    // =========================================================================
    // F : 던지기 / 앉기+F : 케이크
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        if (AbilityUtil.isUtilCombo(p)) {
            tryCake(p, m);
            return true;
        }
        if (m.isHoldingRightClick(p) || state(p).prepStart != 0) {
            tryThrow(p, m, false);
            return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        AbilityManager m = plugin.getAbilityManager();
        if (!m.isHoldingRightClick(p) && state(p).prepStart == 0) return;      // 우클릭을 안 누르고 있으면 보통 버리기
        event.setCancelled(true);
        tryThrow(p, m, true);
    }

    private void tryThrow(Player p, AbilityManager m, boolean volley) {
        State s = state(p);
        if (AbilityUtil.isSilenced(p)) return;
        long now = System.currentTimeMillis();
        if (!prepared(s) || now < s.nextThrow) {           // 준비 · 던지는 간격 대기 = 쿨타임 (소리만, 규칙 14)
            m.coolSound(p);
            return;
        }
        if (volley && !m.isReady(p, Cool.AB)) {
            m.coolSound(p);
            return;
        }
        double have = ammo(p, s);
        int need = volley ? VOLLEY : 1;
        if (have < need) {
            m.flashError(p, volley ? "음식이 부족해요 (5개 필요)" : "음식이 없어요");
            return;
        }
        int tick = Bukkit.getCurrentTick();
        int id = 0;
        int count;
        if (volley) {
            id = ++volleySeq;
            count = VOLLEY;
            s.ammo = have - VOLLEY;                         // 미리 5개
            m.setCooldown(p, Cool.AB, VOLLEY_COOLDOWN);
        } else {
            count = 1 + (int) Math.floor(StatBridge.getMagic(p) / AP_PER_EXTRA);
        }
        for (int i = 0; i < count; i++) s.pending.add(new int[]{tick + i, id});
        s.pendingAtk = StatBridge.getAttackDamage(p);
        s.nextThrow = now + Math.round(AbilityUtil.attackInterval(p, SWORD_SWING_MS) * THROW_GAP_MULT);
        s.lastUse = now;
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
        f.vel = look.multiply(FOOD_SPEED);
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
            double len = f.vel.length();
            RayTraceResult blk = w.rayTraceBlocks(f.pos, f.vel.clone().normalize(), len, FluidCollisionMode.NEVER, true);
            Vector a = f.pos.toVector();
            Vector b = blk != null ? blk.getHitPosition() : a.clone().add(f.vel);
            LivingEntity best = null;
            double bestT = Double.MAX_VALUE;
            Location mid = a.clone().add(b).multiply(0.5).toLocation(w);
            for (LivingEntity e : w.getNearbyLivingEntities(mid, len / 2 + 2)) {
                if (!AbilityUtil.canHit(f.owner, e)) continue;
                if (AbilityUtil.distanceToSegment(a, b, e) > FOOD_HIT) continue;
                double t = e.getBoundingBox().getCenter().distanceSquared(a);
                if (t < bestT) {
                    bestT = t;
                    best = e;
                }
            }
            if (best != null) {
                foodHit(f, best);
                f.d.remove();
                it.remove();
                continue;
            }
            if (blk != null) {
                w.spawnParticle(Particle.ITEM, b.getX(), b.getY(), b.getZ(), 6, 0.1, 0.1, 0.1, 0.05, f.d.getItemStack());
                f.d.remove();
                it.remove();
                continue;
            }
            f.pos.add(f.vel);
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
        feed(p, e, 1, f.atk);
        State s = state(p);
        s.infoTarget = e.getUniqueId();
        s.infoUntil = System.currentTimeMillis() + INFO_MS;
        plugin.getAbilityManager().showActionBar(p);
        if (f.volley == 0) {
            commandAllies(p, e);
        } else {
            Map<UUID, Integer> hits = s.volleyHits.computeIfAbsent(f.volley, k -> new HashMap<>());
            int n = hits.merge(e.getUniqueId(), 1, Integer::sum);
            if (n >= VOLLEY) {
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

    /** units 만큼 먹임 : 배고픔 → 포화 → 넘친 것마다 스코어 +1, 스코어 ≥ 방어력이면 1 당 공격력 75% 방어 무시 피해 */
    private void feed(Player owner, LivingEntity e, int units, double atk) {
        int need = armorNeed(e);
        int dmgUnits = 0;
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
                    b.stack++;
                    if (b.stack >= need) dmgUnits++;
                }
            }
            b.last = now;
        }
        if (dmgUnits > 0) {
            e.setNoDamageTicks(0);
            AbilityUtil.pierceDamage(e, dmgUnits * atk * DMG_MULT, owner);
            e.getWorld().spawnParticle(Particle.DUST, e.getBoundingBox().getCenter().toLocation(e.getWorld()), 10, 0.3, 0.4, 0.3, 0,
                    new Particle.DustOptions(Color.fromRGB(0xFF6FA8), 1.2f));
        }
    }

    private Belly belly(LivingEntity e, long now) {
        Belly b = bellies.get(e.getUniqueId());
        if (b == null || now - b.last > MOB_RESET_MS) {
            b = new Belly();
            bellies.put(e.getUniqueId(), b);
        }
        return b;
    }

    private void resetStale(long now) {
        bellies.values().removeIf(b -> now - b.last > MOB_RESET_MS);
        for (Iterator<Map.Entry<UUID, Long>> it = scoreChanged.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Long> en = it.next();
            if (now - en.getValue() < PLAYER_RESET_MS) continue;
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
            peace.computeIfAbsent(t.getUniqueId(), k -> new HashMap<>()).put(p.getUniqueId(), System.currentTimeMillis() + PEACE_MS);
            Bukkit.broadcast(Component.text(p.getName() + " 님이 푸짐한 선물을 주어 20초간 " + t.getName() + " 님이 " + p.getName()
                    + " 님에게 가하는 피해가 0이 됩니다.", PINK));
            w.spawnParticle(Particle.HEART, c.add(0, 0.6, 0), 6, 0.4, 0.3, 0.4, 0);
            w.playSound(c, Sound.ENTITY_PLAYER_BURP, 1f, 1f);
            return;
        }
        if (!(e instanceof Mob mob) || untamable(e) || allies.containsKey(e.getUniqueId())) return;
        Ally a = new Ally();
        a.owner = p.getUniqueId();
        a.until = System.currentTimeMillis() + ALLY_LIFE_MS;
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
            boolean otherWorld = mob.getWorld() != o.getWorld();
            double d = otherWorld ? Double.MAX_VALUE : mob.getLocation().distance(o.getLocation());
            if (d > ALLY_TP) {
                ThreadLocalRandom r = ThreadLocalRandom.current();
                Location to = o.getLocation().add(r.nextDouble(-2, 2), 0, r.nextDouble(-2, 2));
                if (!to.getBlock().isPassable()) to = o.getLocation();
                mob.setTarget(null);
                mob.teleport(to);
            } else if (d > ALLY_FOLLOW) {
                mob.setTarget(null);
                mob.getPathfinder().moveTo(o, 1.3);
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
    // 케이크 (앉기 + F)
    // =========================================================================

    private void tryCake(Player p, AbilityManager m) {
        State s = state(p);
        if (AbilityUtil.isSilenced(p) || s.cake != null) return;
        if (!m.isReady(p, Cool.AC)) {
            m.coolSound(p);
            return;
        }
        Location ground = AbilityUtil.floorAhead(p, CAKE_DIST, 3, 6, 1);
        if (ground == null) {
            Vector fwd = AbilityUtil.horizontalForward(p);
            ground = p.getLocation().add(fwd.multiply(CAKE_DIST));
        }
        ground.setYaw(0);
        ground.setPitch(0);
        Cake c = new Cake();
        c.ground = ground;
        long prep = AbilityUtil.attackInterval(p, CAKE_PREP_MS);
        c.readyAt = System.currentTimeMillis() + prep;
        c.atk = StatBridge.getAttackDamage(p);
        ItemStack it = new ItemStack(Material.CAKE);
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(CAKE_MODEL);
        it.setItemMeta(meta);
        float yaw = (float) Math.toRadians(-p.getLocation().getYaw());
        int prepTicks = (int) Math.max(1, prep / 50);
        c.d = p.getWorld().spawn(ground.clone().add(0, CAKE_DROP_H, 0), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(it);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setViewRange(2f);
            d.setTransformation(cakeTr(CAKE_SCALE * 0.2f, yaw));
        });
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (c.d.isValid()) {
                c.d.setInterpolationDelay(0);
                c.d.setInterpolationDuration(prepTicks);
                c.d.setTransformation(cakeTr(CAKE_SCALE, yaw));
            }
        }, 1L);
        s.cake = c;
        m.setCooldown(p, Cool.AC, CAKE_COOLDOWN);
        p.getWorld().playSound(ground, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 0.6f);
    }

    private static Transformation cakeTr(float sc, float yaw) {
        return new Transformation(new Vector3f(0, sc * 0.5f, 0), new Quaternionf().rotateY(yaw), new Vector3f(sc), new Quaternionf());
    }

    private void tickCake(Player p, State s, long now, int tick) {
        Cake c = s.cake;
        if (c == null) return;
        World w = c.ground.getWorld();
        if (c.fallTick < 0) {
            if (tick % 2 == 0) {                                // 떨어질 자리 표시
                for (int i = 0; i < 24; i++) {
                    double a = Math.PI * 2 * i / 24;
                    w.spawnParticle(Particle.DUST, c.ground.getX() + Math.cos(a) * CAKE_RADIUS, c.ground.getY() + 0.1, c.ground.getZ() + Math.sin(a) * CAKE_RADIUS,
                            1, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(0xFF9EC4), 1.2f));
                }
            }
            if (now >= c.readyAt) {
                c.fallTick = 0;
                c.d.setTeleportDuration(CAKE_FALL_TICKS);
                c.d.teleport(c.ground);
                w.playSound(c.ground, Sound.ENTITY_PHANTOM_SWOOP, 1f, 0.6f);
            }
            return;
        }
        if (c.fallTick < CAKE_FALL_TICKS) {
            if (++c.fallTick == CAKE_FALL_TICKS) cakeSlam(p, c);
            return;
        }
        if (++c.stayTick >= CAKE_STAY_TICKS) {
            w.spawnParticle(Particle.BLOCK, c.ground.clone().add(0, 1, 0), 40, CAKE_RADIUS * 0.6, 1, CAKE_RADIUS * 0.6, 0, Material.CAKE.createBlockData());
            c.d.remove();
            s.cake = null;
        }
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
            feed(p, e, CAKE_HUNGER, c.atk);
            w.playSound(e.getLocation(), Sound.ENTITY_GENERIC_EAT, 1f, 0.8f);
            last = e;
        }
        if (last != null) {
            State s = state(p);
            s.infoTarget = last.getUniqueId();
            s.infoUntil = System.currentTimeMillis() + INFO_MS;
        }
    }

    private void removeCake(State s) {
        if (s.cake != null && s.cake.d != null) s.cake.d.remove();
        s.cake = null;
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
                if (pd[1] == 0) {                               // F (추가분 포함) : 던질 때 1개씩
                    if (ammo(p, s) < 1) continue;
                    s.ammo -= 1;
                }
                spawnFood(p, s, pd[1]);
            }
            tickCake(p, s, now, tick);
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
        // 음식 충전
        int max = maxAmmo(p);
        double have = ammo(p, s);
        if (have < max) {
            double per;
            if (s.lastUse != 0 && now - s.lastUse >= IDLE_MS) per = IDLE_PER_SEC * 0.1;
            else {
                double haste = Math.max(0, Math.min(90, StatBridge.getSkillHaste(p)));
                per = 0.1 / (REGEN_SEC * (1 - haste / 100.0));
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
        // 준비
        if (s.prepStart != 0) {
            if (!m.isHoldingRightClick(p) || AbilityUtil.isSilenced(p)) {
                s.prepStart = 0;
                s.prepReady = false;
            } else if (!s.prepReady && now - s.prepStart >= s.prepMs) {
                s.prepReady = true;
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.6f);
            }
            m.showActionBar(p);
        }
        if (s.cake != null || s.infoUntil > now) m.showActionBar(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwing(PlayerAnimationEvent event) {
        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING || !owns(event.getPlayer())) return;
        State s = state(event.getPlayer());
        s.lastSwing = System.currentTimeMillis();
        s.sameKindSwitch = false;
    }

    @EventHandler(ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        ItemStack from = p.getInventory().getItem(event.getPreviousSlot());
        ItemStack to = p.getInventory().getItem(event.getNewSlot());
        state(p).sameKindSwitch = kind(from).equals(kind(to));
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

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Food f : foods) if (f.d != null) f.d.remove();
        foods.clear();
        for (State s : states.values()) removeCake(s);
        for (UUID id : new ArrayList<>(allies.keySet())) removeAlly(id);
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        State s = state(p);
        long now = System.currentTimeMillis();
        List<Component> parts = new ArrayList<>();
        if (s.prepStart != 0) {
            if (s.prepReady) parts.add(Component.text("준비 완료 · F 던지기 · Q 한아름", PINK));
            else parts.add(Component.text("준비 " + Cool.format(Math.max(0, s.prepStart + s.prepMs - now) / 1000.0) + "s", NamedTextColor.GRAY));
        }
        int max = maxAmmo(p);
        int have = (int) Math.floor(ammo(p, s));
        if (have < max || s.prepStart != 0) parts.add(Component.text("음식 " + have + "/" + max, have > 0 ? NamedTextColor.WHITE : NamedTextColor.GRAY));
        if (!m.isReady(p, Cool.AB)) parts.add(Component.text("한아름 " + Cool.format(m.get(p, Cool.AB)) + "s", NamedTextColor.GRAY));
        if (s.cake != null) parts.add(Component.text("케이크!", PINK));
        else if (!m.isReady(p, Cool.AC)) parts.add(Component.text("케이크 " + Cool.format(m.get(p, Cool.AC)) + "s", NamedTextColor.GRAY));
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
            if (b == null || now - b.last > MOB_RESET_MS) b = new Belly();
            food = b.food;
            sat = b.sat;
            stack = b.stack;
            name = e.customName() != null ? net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(e.customName()) : e.getName();
        }
        int need = armorNeed(le);
        return Component.text(name + " 배고픔 " + food + "/" + FOOD_MAX + " · 포화 " + (int) Math.floor(sat) + "/" + (int) SAT_MAX
                + " · 한입 더 " + stack + "/" + need, PINK);
    }

    // =========================================================================
    // 초기화
    // =========================================================================

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s != null) removeCake(s);
        removeAlliesOf(uuid);
    }

    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s != null) {                                    // 진행 중인 것만 끝내고 음식 개수는 남김 (규칙 12)
            removeCake(s);
            s.pending.clear();
            s.prepStart = 0;
            s.prepReady = false;
            s.volleyHits.clear();
        }
        removeAlliesOf(uuid);                               // 내 편 몹은 나가면 바로 사라짐
    }

    @Override
    public void onRejoin(Player p, long offlineMs) {
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        if (s.lastUse != 0) s.lastUse += offlineMs;         // 나가 있는 동안은 "안 쓴 시간" 으로 안 셈
        s.nextThrow += offlineMs;
    }
}
