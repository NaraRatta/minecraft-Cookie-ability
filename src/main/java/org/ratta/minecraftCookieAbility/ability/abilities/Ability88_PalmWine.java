package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.HealBan;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WingAbility;
import org.ratta.minecraftCookieAbility.ability.Wings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 88번 - Palm wine (Claude, 2026-12-02)
 *   [앉기 + F] 검은 날개 꺼내기 · 넣기 : 2블록 떠오른 뒤 비행 (겉날개 활공이 아님, 크리에이티브식). 시간 제한 X.
 *        달리기 X, 이동 · 비행 속도 −60%, 지면에서 최대 50m + 마법 3당 1m. 땅에 닿아도 날개는 남고 점프 두 번으로 다시 남
 *        최대 높이를 넘으면 비행 권한을 거두고 (떨어짐), 그 안으로 들어오면 돌려줌. 넣으면 쿨타임 동안 날개를 천천히 접음 (쿨타임 글자 X)
 *   [비행 중 달리기 키 유지] 빠른 활공 : 바라보는 방향으로 초속 22m, 겉날개 타는 모습
 *   배고픔 : 나는 동안 10초마다 1 (0.5칸). 활공 = 3배 빠르게, 포화 버프가 있으면 2배 · 활공 4배 (평소 기준). 2분 안에 다시 날면 세던 시간을 이어감. 0 이면 못 남. 크리에이티브 제외
 *   [날개를 꺼낸 채 무기 들고 우클릭] 술잔 3개 (정면 + 좌우 사선), 간격 = 내 공격속도, 초속 40m 곡사
 *        맞은 대상 = 재생 20초. 또 맞으면 +20초 (한 번 던진 것에서는 한 번만, 이미 60초 이상이면 X) · 술잔마다 한 단계 ↑ (최대 VI). VI 에서 또 맞으면 치유금지 (HealBan, 재생이 끝날 때까지)
 *        치유금지인 대상에게 맞히면 공격력 150% (한 번 던질 때 대상마다 한 번). 맞은 대상은 30초간 재생으로 체력이 차지 않음
 *        치유금지 대상 한 명당 나는 초당 1 회복, 30초 동안 술병 피해를 안 받으면 2초마다 위더 피해 (HealBan)
 */
public class Ability88_PalmWine extends WingAbility {

    private static final String SPEED_SOURCE = "palm_wine";
    private static final double MOVE_MULT = 0.4;                 // −60%
    private static final double MAX_HEIGHT = 50, AP_PER_METER = 3;
    private static final double TAKEOFF_HEIGHT = 2;
    private static final int TAKEOFF_TICKS = 9;                  // 떠오르는 동안 (그 뒤 비행) — 임의로 정한 값
    private static final double BOOST_SPEED = 1.1;               // 블록/틱 = 초속 22m — 임의로 정한 값
    private static final double RECALL_COOLDOWN = 3;             // 넣은 뒤 다시 꺼내기까지 — 임의로 정한 값
    private static final long FALL_SAFE_MS = 10_000;             // 날개를 넣거나 배고파서 떨어질 때 — 임의로 정한 값
    // 배고픔
    private static final int HUNGER_TICKS = 200;
    private static final int RATE = 1, RATE_BOOST = 3, RATE_SAT = 2, RATE_SAT_BOOST = 4;
    private static final long COUNT_KEEP_MS = 120_000;
    // 술잔
    private static final long THROW_MS = 625;                    // 검 (공격속도 1.6) 기준 간격 = 1초 ÷ 공격속도
    private static final double SPEED = 2.0, GRAVITY = 0.05;     // 초속 40m, 중력은 임의로 정한 값
    private static final double SIDE_DEG = 15;                   // 사선 각도 — 임의로 정한 값
    private static final double HIT_RADIUS = 0.3, RANGE = 60;    // — 임의로 정한 값
    private static final float GLASS_SCALE = 0.5f;               // — 임의로 정한 값
    private static final int REGEN_TICKS = 400, REGEN_MAX_AMP = 5;
    private static final int REGEN_NO_EXTEND = 1200;             // 재생이 60초 이상 남았으면 연장 X
    private static final long REGEN_PAUSE_MS = 30_000;           // 맞으면 재생으로 체력이 차는 것을 멈춤
    private static final double DAMAGE = 1.5;
    private static final Particle.DustOptions WINE = new Particle.DustOptions(Color.fromRGB(240, 110, 160), 1.0f);
    private static final TextColor PINK = TextColor.color(0xFF8CC0);

    private static final class State {
        boolean prevAllowFlight;
        int takeoff;                 // 남은 떠오르기 틱
        boolean sneakHeld;           // 꺼낼 때 누르고 있던 앉기를 아직 안 뗌 (내려가지 않게)
        boolean boosting;
        double boost;                // 지금 활공 속도
        boolean over;                // 최대 높이를 넘어 비행 권한을 거둔 상태
        int hungerCount;
        long lastFly;
        long nextThrow;
        long fallSafeUntil;
    }

    /** 한 번에 던진 술잔 3개가 같이 쓰는 기록 */
    private static final class Volley {
        UUID owner;
        double damage;
        final Set<UUID> extended = new HashSet<>(), damaged = new HashSet<>(), banned = new HashSet<>();
    }

    private static final class Glass {
        Volley volley;
        Location pos;
        Vector vel;
        double traveled;
        float spin;
        ItemDisplay display;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final List<Glass> glasses = new ArrayList<>();

    public Ability88_PalmWine(MinecraftCookieAbility plugin) {
        super(plugin, Wings.DEMON, Sound.ENTITY_ENDER_DRAGON_FLAP);
        this.plugin = plugin;
        Root.init(plugin);
        HealBan.init(plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID id : new ArrayList<>(states.keySet())) {
                Player p = Bukkit.getPlayer(id);
                if (p != null && worn(id)) tickFlight(p, states.get(id));
            }
            tickGlasses();
        }, 1L, 1L);
    }

    @Override
    public int id() {
        return 88;
    }

    @Override
    public String name() {
        return "Palm wine";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    private static boolean survival(Player p) {
        return p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE;
    }

    private static boolean starving(Player p) {
        return survival(p) && p.getFoodLevel() <= 0;
    }

    private static double maxHeight(Player p) {
        return MAX_HEIGHT + Math.floor(StatBridge.getMagic(p) / AP_PER_METER);
    }

    // ----- 꺼내기 · 넣기 -----

    @Override
    public boolean onSwapHand(Player p, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(p)) return false;
        if (worn(p.getUniqueId())) {
            stow(p);
            return true;
        }
        if (!manager.isReady(p, Cool.AB) || starving(p) || p.isInsideVehicle()) {
            manager.coolSound(p);
            return true;
        }
        State s = state(p);
        s.prevAllowFlight = p.getAllowFlight();
        s.takeoff = TAKEOFF_TICKS;
        s.sneakHeld = true;
        s.boosting = false;
        s.boost = 0;
        s.over = false;
        wear(p);
        PlayerSpeed.set(p, SPEED_SOURCE, MOVE_MULT, MOVE_MULT, false);
        p.setAllowFlight(true);
        p.setSprinting(false);
        p.setVelocity(p.getVelocity().setY(AbilityUtil.upwardSpeedForHeight(TAKEOFF_HEIGHT)));
        p.getWorld().spawnParticle(Particle.SMOKE, p.getLocation().add(0, 0.2, 0), 25, 0.6, 0.1, 0.6, 0.03);
        manager.showActionBar(p);
        return true;
    }

    /** 날개를 넣음 + 다시 꺼내기 쿨타임 */
    private void stow(Player p) {
        if (!worn(p.getUniqueId())) return;
        land(p);
        plugin.getAbilityManager().setCooldown(p, Cool.AB, RECALL_COOLDOWN);
        foldAway(p, (int) Math.ceil(plugin.getAbilityManager().get(p, Cool.AB) * 20));
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 비행 · 속도 되돌리기 */
    private void land(Player p) {
        State s = state(p);
        endBoost(p, s, false);
        PlayerSpeed.clear(p, SPEED_SOURCE);
        if (survival(p)) {
            p.setFlying(false);
            p.setAllowFlight(s.prevAllowFlight);
        } else {
            p.setAllowFlight(true);
        }
        s.over = false;
        p.setFallDistance(0);
        s.takeoff = 0;
        s.fallSafeUntil = System.currentTimeMillis() + FALL_SAFE_MS;
    }

    // ----- 비행 -----

    private void tickFlight(Player p, State s) {
        if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR) {
            stow(p);
            return;
        }
        long now = System.currentTimeMillis();
        double max = maxHeight(p);
        if (s.over) {                                              // 최대 높이 안으로 들어올 때까지 떨어짐
            p.setFallDistance(0);
            if (heightAbove(p) > max) {
                if (p.getAllowFlight()) p.setAllowFlight(false);
                return;
            }
            s.over = false;
            p.setAllowFlight(true);
            if (!p.isOnGround() && !starving(p)) p.setFlying(true);
        }
        if (!p.getAllowFlight()) p.setAllowFlight(true);           // 게임 모드가 바뀌면 풀림
        boolean key = p.getCurrentInput().isSprint();
        if (s.sneakHeld && !p.isSneaking()) s.sneakHeld = false;
        if (s.takeoff > 0) {
            if (--s.takeoff == 0 && !starving(p)) p.setFlying(true);
            p.setFallDistance(0);
            return;
        }
        boolean flying = p.isFlying() || s.boosting;
        if (!flying) {
            if (p.isSprinting()) p.setSprinting(false);
            return;
        }
        if (starving(p)) {
            endBoost(p, s, false);
            p.setFlying(false);
            s.fallSafeUntil = now + FALL_SAFE_MS;
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_BURP, 0.7f, 0.6f);
            return;
        }
        p.setFallDistance(0);
        if (heightAbove(p) > max) {                                // 비행 권한 회수
            endBoost(p, s, false);
            s.over = true;
            p.setFlying(false);
            p.setAllowFlight(false);
            return;
        }
        if (key && !Root.isRooted(p) && !p.isInWater()) {
            boost(p, s);
        } else {
            if (s.boosting) endBoost(p, s, true);
            if (p.isSprinting()) p.setSprinting(false);
            if (s.sneakHeld) p.setVelocity(p.getVelocity().setY(0.12));     // 꺼낼 때 누른 앉기로 바로 내려가지 않게
        }
        hunger(p, s, now);
    }

    private void boost(Player p, State s) {
        if (!s.boosting) {
            s.boosting = true;
            s.boost = 0.35;
            p.setFlying(false);
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 0.8f, 1.5f);
        } else if (p.isOnGround()) {
            endBoost(p, s, false);
            return;
        }
        if (p.isFlying()) p.setFlying(false);
        if (!p.isGliding()) p.setGliding(true);
        s.boost += (BOOST_SPEED - s.boost) * 0.12;
        p.setVelocity(p.getEyeLocation().getDirection().multiply(s.boost));
        if (p.getTicksLived() % 2 == 0) p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 0.4, 0), 2, 0.5, 0.2, 0.5, 0, WINE);
    }

    private void endBoost(Player p, State s, boolean keepFlying) {
        if (!s.boosting) return;
        s.boosting = false;                                        // 먼저 꺼야 활공 해제가 막히지 않음 (onGlide)
        p.setGliding(false);
        if (keepFlying && p.getAllowFlight()) {
            p.setFlying(true);
            p.setVelocity(p.getVelocity().multiply(0.4));
        }
    }

    /** 발밑 지면 (물 포함) 까지 높이. 아무것도 없으면 월드 바닥까지 */
    private static double heightAbove(Player p) {
        Location at = p.getLocation();
        World w = p.getWorld();
        double depth = at.getY() - w.getMinHeight();
        if (depth <= 0) return 0;
        RayTraceResult r = w.rayTraceBlocks(at, new Vector(0, -1, 0), depth, FluidCollisionMode.ALWAYS, true);
        return r == null ? depth : at.getY() - r.getHitPosition().getY();
    }

    private void hunger(Player p, State s, long now) {
        if (now - s.lastFly > COUNT_KEEP_MS) s.hungerCount = 0;
        s.lastFly = now;
        if (!survival(p)) return;
        boolean sat = p.hasPotionEffect(PotionEffectType.SATURATION);
        s.hungerCount += sat ? (s.boosting ? RATE_SAT_BOOST : RATE_SAT) : (s.boosting ? RATE_BOOST : RATE);
        if (s.hungerCount >= HUNGER_TICKS) {
            s.hungerCount -= HUNGER_TICKS;
            p.setFoodLevel(Math.max(0, p.getFoodLevel() - 1));
        }
    }

    /** 겉날개가 없어도 활공 모습 유지 (서버가 매 틱 끄려고 함) */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGlide(EntityToggleGlideEvent event) {
        if (event.isGliding() || !(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.boosting && worn(p.getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        Player p = event.getPlayer();
        if (event.isFlying() && worn(p.getUniqueId()) && starving(p)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL && event.getCause() != EntityDamageEvent.DamageCause.FLY_INTO_WALL) return;
        State s = states.get(p.getUniqueId());
        if (s != null && (worn(p.getUniqueId()) || System.currentTimeMillis() < s.fallSafeUntil)) event.setCancelled(true);
    }

    // ----- 술잔 -----

    private static boolean weapon(ItemStack it) {
        if (it == null || it.isEmpty()) return false;
        if (AbilityUtil.isMeleeWeapon(it)) return true;
        Material m = it.getType();
        return m == Material.BOW || m == Material.CROSSBOW || m == Material.TRIDENT || m == Material.MACE || m.name().endsWith("_SPEAR");
    }

    @Override
    public boolean onRightClick(Player p, AbilityManager manager) {
        if (!worn(p.getUniqueId()) || !weapon(AbilityUtil.mainHand(p))) return false;
        State s = state(p);
        long now = System.currentTimeMillis();
        if (now < s.nextThrow || Root.isDisarmed(p)) return true;
        s.nextThrow = now + AbilityUtil.attackInterval(p, THROW_MS);
        Volley v = new Volley();
        v.owner = p.getUniqueId();
        double atk = StatBridge.getAttackDamage(p);
        v.damage = atk * DAMAGE;
        HealBan.attack(p, atk);
        Location eye = p.getEyeLocation();
        // 좌우 사선 = 내 시선의 위쪽 축을 기준으로 벌림 (위아래를 봐도 좌우로 퍼짐)
        Vector look = eye.getDirection(), up = look.clone().getCrossProduct(AbilityUtil.horizontalRight(p)).multiply(-1).normalize();
        for (int i = -1; i <= 1; i++) launch(p, v, eye, look.clone().rotateAroundNonUnitAxis(up, Math.toRadians(SIDE_DEG * i)));
        p.swingMainHand();
        p.getWorld().playSound(eye, Sound.ENTITY_SPLASH_POTION_THROW, 0.8f, 0.9f);
        p.getWorld().playSound(eye, Sound.BLOCK_GLASS_HIT, 0.5f, 1.6f);
        return true;
    }

    private void launch(Player p, Volley v, Location eye, Vector dir) {
        Glass g = new Glass();
        g.volley = v;
        g.pos = eye.clone().subtract(0, 0.15, 0);
        g.pos.setYaw(0);
        g.pos.setPitch(0);
        double f = AbilityUtil.arcSlow(p);                         // 곡사 = 공격속도 (느릴 때만)
        AbilityUtil.setArc(g, f);
        g.vel = dir.normalize().multiply(SPEED / f);
        ItemStack it = new ItemStack(Material.PAPER);
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("auric", "palm_wine_glass"));
        it.setItemMeta(meta);
        g.display = p.getWorld().spawn(g.pos, ItemDisplay.class, d -> {
            d.setItemStack(it);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setInterpolationDuration(1);
            d.setTransformation(tumble(g));
        });
        glasses.add(g);
    }

    /** 날아가는 방향으로 빙글빙글 */
    private static Transformation tumble(Glass g) {
        return new Transformation(new Vector3f(), CubeModel.lookAlong(g.vel).rotateX(g.spin), new Vector3f(GLASS_SCALE), new Quaternionf());
    }

    private void tickGlasses() {
        for (Iterator<Glass> it = glasses.iterator(); it.hasNext(); ) {
            Glass g = it.next();
            Player owner = Bukkit.getPlayer(g.volley.owner);
            World w = g.pos.getWorld();
            if (owner == null || !g.display.isValid() || g.traveled >= RANGE) {
                g.display.remove();
                it.remove();
                continue;
            }
            double len = g.vel.length();
            RayTraceResult hit = w.rayTrace(g.pos, g.vel.clone().normalize(), len, FluidCollisionMode.NEVER, true, HIT_RADIUS,
                    e -> e instanceof LivingEntity le && le != owner && le.isValid() && !le.isDead() && !(le instanceof ArmorStand)
                            && !(le instanceof Player pl && (pl.getGameMode() == GameMode.SPECTATOR || pl.getGameMode() == GameMode.CREATIVE)));
            if (hit != null) {
                Location at = hit.getHitPosition().toLocation(w);
                w.playSound(at, Sound.BLOCK_GLASS_BREAK, 0.8f, 1.3f);
                w.spawnParticle(Particle.BLOCK, at, 10, 0.12, 0.12, 0.12, 0, Material.PINK_STAINED_GLASS.createBlockData());
                w.spawnParticle(Particle.DUST, at, 12, 0.25, 0.2, 0.25, 0, WINE);
                g.display.remove();
                it.remove();
                if (hit.getHitEntity() instanceof LivingEntity target) splash(owner, g.volley, target);
                continue;
            }
            g.pos.add(g.vel);
            g.traveled += len;
            g.vel.setY(g.vel.getY() - GRAVITY * AbilityUtil.arcOf(g));
            g.spin += 0.45f;
            g.display.teleport(g.pos);
            g.display.setInterpolationDelay(0);
            g.display.setTransformation(tumble(g));
        }
    }

    private void splash(Player owner, Volley v, LivingEntity t) {
        UUID id = t.getUniqueId();
        HealBan.pauseRegen(t, REGEN_PAUSE_MS);
        if (HealBan.isBanned(t)) {
            if (!v.banned.contains(id)) hurt(owner, v, t);         // 방금 건 술잔 묶음은 피해 X
            return;
        }
        PotionEffect cur = t.getPotionEffect(PotionEffectType.REGENERATION);
        if (cur != null && cur.getAmplifier() >= REGEN_MAX_AMP) {
            if (HealBan.apply(t, owner)) v.banned.add(id);
            return;
        }
        boolean extend = v.extended.add(id) && (cur == null || cur.getDuration() < REGEN_NO_EXTEND);                       // 한 번 던진 것에서는 시간은 한 번만, 단계는 술잔마다
        int amp = cur == null ? 0 : cur.getAmplifier() + 1;
        int ticks = cur == null ? REGEN_TICKS : cur.isInfinite() ? PotionEffect.INFINITE_DURATION : cur.getDuration() + (extend ? REGEN_TICKS : 0);
        t.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, ticks, amp));
        if (!t.hasPotionEffect(PotionEffectType.REGENERATION)) {   // 언데드 등 재생이 안 걸리는 대상 = 바로 피해
            hurt(owner, v, t);
            return;
        }
        t.getWorld().playSound(t.getLocation(), Sound.ENTITY_GENERIC_DRINK, 0.7f, 0.8f + amp * 0.12f);
    }

    /** 한 번 던질 때 대상마다 한 번만 */
    private void hurt(Player owner, Volley v, LivingEntity t) {
        if (!v.damaged.add(t.getUniqueId())) return;
        HealBan.glassHit(t);
        t.setNoDamageTicks(0);
        AbilityUtil.abilityDamage(t, v.damage, owner);
        t.getWorld().spawnParticle(Particle.CRIT, t.getLocation().add(0, t.getHeight() / 2, 0), 10, 0.3, 0.4, 0.3, 0.2);
    }

    // ----- 액션바 · 정리 -----

    @Override
    public Component actionBar(Player p, AbilityManager manager) {
        if (worn(p.getUniqueId())) {
            State s = state(p);
            if (starving(p)) return Component.text("배고파서 날 수 없음", NamedTextColor.RED);
            return s.boosting ? Component.text("활공!", PINK)
                    : p.isFlying() || s.takeoff > 0 ? Component.text("달리기 - 활공", NamedTextColor.WHITE)
                    : s.over ? null : Component.text("점프 두 번 - 비행", NamedTextColor.WHITE);
        }
        return null;                                               // 쿨타임은 날개 접는 모션으로
    }

    @Override
    public void clear(UUID uuid) {
        onQuit(uuid);
        states.remove(uuid);
    }

    /** 나가면 날개만 넣음 (배고픔을 세던 시간은 남김) */
    @Override
    public void onQuit(UUID uuid) {
        Player p = Bukkit.getPlayer(uuid);
        if (p != null && worn(uuid)) land(p);
        unwear(uuid);
    }

    /** 경직 = 날개를 강제로 넣음 */
    @Override
    public void interrupt(Player p) {
        stow(p);
    }

    @Override
    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Glass g : glasses) g.display.remove();
        glasses.clear();
        super.onDisable(event);
    }
}
