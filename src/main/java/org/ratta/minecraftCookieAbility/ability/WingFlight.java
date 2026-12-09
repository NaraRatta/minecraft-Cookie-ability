package org.ratta.minecraftCookieAbility.ability;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 날개 비행 공통 규칙 (88 Palm wine · 89 빛의 날개, 2026-12-02)
 *   [앉기 + F] 꺼내기 · 넣기 : 2블록 떠오른 뒤 비행 (크리에이티브식). 시간 제한 X, 이동 · 비행 속도 −60%, 달리기 X
 *     꺼낸 동안은 항상 나는 상태 : 바닥에 닿으면 0.1블록쯤 띄우고 계속 남. 점프 두 번으로도 안 꺼짐
 *     최대 높이 = 지면에서 20m + 마법 4당 1m. 넘으면 비행 권한을 거두고 (떨어짐), 안으로 들어오면 돌려줌
 *     넣으면 쿨타임 동안 날개를 천천히 접음 (쿨타임 글자 X)
 *   [달리기 키 유지] 활공 : 바라보는 방향으로 초속 19.8m, 겉날개 타는 모습. 바닥에 닿으면 스치듯 계속 감
 *     활공을 끝내면 1초 뒤부터 다시 활공 (표시 X)
 *     최대 높이에 닿으면 끊기지 않고 서서히 떨어짐 (앞으로는 계속 감). 5m 내려오면 다시 오를 수 있음
 *     활공 중 무기 (검 · 도끼 · 낫 · 철퇴) 좌클릭 = 창 찌르기, 사거리 = 공격 사거리 × 1.5 (GlideStab, 2026-12-09)
 *   배고픔 : 나는 동안 10초마다 1 (0.5칸). 활공 = 3배, 포화 버프 = 2배 · 활공 4배 (평소 기준). 2분 안에 다시 날면 세던 시간을 이어감.
 *     0 이면 못 남. 크리에이티브 제외
 */
public abstract class WingFlight extends WingAbility {

    private static final String SPEED_SOURCE = "wing_flight";
    private static final double MOVE_MULT = 0.4;                 // −60%
    private static final double MAX_HEIGHT = 20, AP_PER_METER = 4;
    private static final double TAKEOFF_HEIGHT = 2;
    private static final int TAKEOFF_TICKS = 9;                  // 떠오르는 동안 (그 뒤 비행) — 임의로 정한 값
    private static final double BOOST_SPEED = 0.99;              // 블록/틱 = 초속 19.8m (2026-12-02 : 22m → −10%)
    private static final long BOOST_DELAY_MS = 1000;
    private static final double SINK = 0.12, SINK_PER_METER = 0.01, SINK_MAX = 0.6;   // 활공 중 최대 높이 : 초속 2.4m 부터, 많이 넘을수록 빠르게 — 임의로 정한 값
    private static final double SINK_ROOM = 5;                   // 이만큼 내려오면 다시 오를 수 있음 — 임의로 정한 값
    private static final double RECALL_COOLDOWN = 3;             // 넣은 뒤 다시 꺼내기까지 — 임의로 정한 값
    private static final long FALL_SAFE_MS = 10_000;             // 날개를 넣거나 배고파서 떨어질 때 — 임의로 정한 값
    private static final int HUNGER_TICKS = 200;
    private static final int RATE = 1, RATE_BOOST = 3, RATE_SAT = 2, RATE_SAT_BOOST = 4;
    private static final long COUNT_KEEP_MS = 120_000;

    private static final class Flight {
        boolean prevAllowFlight;
        int takeoff;                 // 남은 떠오르기 틱
        boolean sneakHeld;           // 꺼낼 때 누르고 있던 앉기를 아직 안 뗌 (내려가지 않게)
        boolean boosting;
        double boost;                // 지금 활공 속도
        long nextBoost;              // 활공을 끝낸 뒤 1초 동안 다시 활공 X (표시 X)
        boolean sinking;             // 활공 중 최대 높이에 닿아 내려가는 중
        double cap;                  // 활공 중 위쪽 속도 한계 (부드럽게 바뀜)
        boolean over;                // 최대 높이를 넘어 비행 권한을 거둔 상태
        Location last;               // 지난 틱 위치 (실제 움직임)
        int hungerCount;
        long lastFly;
        long fallSafeUntil;
        long hungerPauseUntil;       // 이때까지 배고픔 카운트 멈춤 (89 : 능력 피해, 2026-12-05)
    }

    protected final MinecraftCookieAbility plugin;
    private final Particle.DustOptions dust;
    private final TextColor color;
    private final String rightText;
    private final Map<UUID, Flight> flights = new HashMap<>();

    /** rightText = 액션바의 "우클릭 - ..." */
    protected WingFlight(MinecraftCookieAbility plugin, Wings.Style style, Sound sound, int rgb, String rightText) {
        super(plugin, style, sound);
        this.plugin = plugin;
        this.dust = new Particle.DustOptions(Color.fromRGB(rgb), 1.0f);
        this.color = TextColor.color(rgb);
        this.rightText = rightText;
        Root.init(plugin);
        GlideStab.init(plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID id : new ArrayList<>(flights.keySet())) {
                Player p = Bukkit.getPlayer(id);
                if (p != null && worn(id)) tickFlight(p, flights.get(id));
            }
        }, 1L, 1L);
    }

    private Flight flight(Player p) {
        return flights.computeIfAbsent(p.getUniqueId(), k -> new Flight());
    }

    /** 능력이 직접 움직이는 중 (돌진) 이면 true → 비행 쪽은 속도를 건드리지 않음 */
    protected boolean moving(Player p) {
        return false;
    }

    /** 활공 중 창 찌르기를 막음 (100 : 사슬을 푼 동안) */
    protected boolean glideStabBlocked(Player p) {
        return false;
    }

    /** 액션바의 우클릭 항목 (null = 없음) */
    protected Component rightBar(Player p) {
        return Component.text("우클릭 - " + rightText, NamedTextColor.WHITE);
    }

    private static boolean survival(Player p) {
        return p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE;
    }

    protected static boolean starving(Player p) {
        return survival(p) && p.getFoodLevel() <= 0;
    }

    private static double maxHeight(Player p) {
        return MAX_HEIGHT + Math.floor(StatBridge.getMagic(p) / AP_PER_METER);
    }

    /** 날개를 꺼냈고 무기를 들었음 (우클릭을 쓸 수 있는 상태) */
    protected boolean canRightClick(Player p) {
        return worn(p.getUniqueId()) && weapon(AbilityUtil.mainHand(p)) && !Root.isDisarmed(p);
    }

    /** 떠오르는 중 · 최대 높이를 넘어 떨어지는 중 · 배고픔이 아님 */
    protected boolean airborne(Player p) {
        Flight s = flight(p);
        return worn(p.getUniqueId()) && s.takeoff <= 0 && !s.over && !starving(p);
    }

    public static boolean weapon(ItemStack it) {
        if (it == null || it.isEmpty()) return false;
        if (AbilityUtil.isMeleeWeapon(it)) return true;
        Material m = it.getType();
        return m == Material.BOW || m == Material.CROSSBOW || m == Material.TRIDENT || m == Material.MACE || m.name().endsWith("_SPEAR");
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
        Flight s = flight(p);
        s.prevAllowFlight = p.getAllowFlight();
        s.takeoff = TAKEOFF_TICKS;
        s.sneakHeld = true;
        s.boosting = false;
        s.boost = 0;
        s.over = false;
        s.last = null;
        wear(p);
        PlayerSpeed.set(p, SPEED_SOURCE, MOVE_MULT, MOVE_MULT, false);
        p.setAllowFlight(true);
        p.setSprinting(false);
        p.setVelocity(p.getVelocity().setY(AbilityUtil.upwardSpeedForHeight(TAKEOFF_HEIGHT)));
        p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 0.2, 0), 25, 0.6, 0.1, 0.6, 0, dust);
        manager.showActionBar(p);
        return true;
    }

    /** 날개를 넣음 + 다시 꺼내기 쿨타임 */
    protected void stow(Player p) {
        if (!worn(p.getUniqueId())) return;
        land(p);
        plugin.getAbilityManager().setCooldown(p, Cool.AB, RECALL_COOLDOWN);
        foldAway(p, (int) Math.ceil(plugin.getAbilityManager().get(p, Cool.AB) * 20));
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 비행 · 속도 되돌리기 */
    private void land(Player p) {
        Flight s = flight(p);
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

    private void tickFlight(Player p, Flight s) {
        if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR) {
            stow(p);
            return;
        }
        long now = System.currentTimeMillis();
        Location at = p.getLocation();
        Vector moved = s.last == null || s.last.getWorld() != at.getWorld() ? new Vector() : at.toVector().subtract(s.last.toVector());
        if (moved.lengthSquared() > 4) moved = new Vector();       // 순간이동
        s.last = at;
        p.setFallDistance(0);
        if (s.sneakHeld && !p.isSneaking()) s.sneakHeld = false;
        if (s.takeoff > 0) {
            if (--s.takeoff == 0 && !starving(p)) p.setFlying(true);
            return;
        }
        if (starving(p)) {
            if (p.isFlying() || s.boosting) {
                endBoost(p, s, false);
                p.setFlying(false);
                s.fallSafeUntil = now + FALL_SAFE_MS;
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_BURP, 0.7f, 0.6f);
            }
            if (p.isSprinting()) p.setSprinting(false);
            return;
        }
        if (p.isInsideVehicle() || p.isSleeping()) {
            endBoost(p, s, false);
            return;
        }
        if (moving(p)) {
            hunger(p, s, now);
            return;
        }
        double height = heightAbove(p), max = maxHeight(p);
        if (p.getCurrentInput().isSprint() && !Root.isRooted(p) && !p.isInWater() && (s.boosting || now >= s.nextBoost)) {
            boost(p, s, height, max);                              // 최대 높이를 넘어도 끊지 않고 서서히 내려감
            if (!glideStabBlocked(p) && GlideStab.stabbable(p.getInventory().getItemInMainHand())) GlideStab.want(p);   // 활공 중 무기 좌클릭 = 창 찌르기
            hunger(p, s, now);
            return;
        }
        if (height > max) {                                        // 비행 권한 회수 : 안으로 들어올 때까지 떨어짐
            endBoost(p, s, false);
            s.over = true;
            if (p.isFlying()) p.setFlying(false);
            if (p.getAllowFlight()) p.setAllowFlight(false);
            return;
        }
        s.over = false;
        if (!p.getAllowFlight()) p.setAllowFlight(true);           // 게임 모드가 바뀌어도 풀림
        if (s.boosting) endBoost(p, s, true);
        if (p.isSprinting()) p.setSprinting(false);
        if (s.sneakHeld) {                                         // 꺼낼 때 누른 앉기로 바로 내려가지 않게
            if (!p.isFlying()) p.setFlying(true);
            p.setVelocity(p.getVelocity().setY(0.12));
        } else if (!Root.isRooted(p)) {
            hover(p, moved);
        }
        hunger(p, s, now);
    }

    /** 바닥에 닿으면 0.1블록쯤 띄우고 계속 나는 상태로 */
    private static void hover(Player p, Vector moved) {
        boolean touch = p.isOnGround() || near(p, 0.06);
        boolean press = p.isSneaking() && near(p, 0.2);            // 앉기로 바닥을 계속 누르는 중
        if (touch || press) {
            double up = press ? (touch ? 0.10 : 0.06) : 0.04;
            p.setVelocity(new Vector(moved.getX() * 0.91, up, moved.getZ() * 0.91));   // 가던 움직임은 그대로
        }
        if (!p.isFlying()) p.setFlying(true);
    }

    /** 발밑 down 블록 안에 단단한 바닥 */
    private static boolean near(Player p, double down) {
        return !AbilityUtil.canFit(p.getWorld(), p.getBoundingBox(), new Vector(0, -down, 0));
    }

    private void boost(Player p, Flight s, double height, double max) {
        if (!s.boosting) {
            s.boosting = true;
            s.boost = 0.35;
            s.sinking = false;
            s.cap = BOOST_SPEED;
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 0.8f, 1.5f);
        }
        if (s.over) {
            s.over = false;
            s.cap = Math.min(0, p.getVelocity().getY());
        }
        if (!p.getAllowFlight()) p.setAllowFlight(true);
        if (p.isFlying()) p.setFlying(false);
        if (!p.isGliding()) p.setGliding(true);
        s.boost += (BOOST_SPEED - s.boost) * 0.12;
        Vector v = p.getEyeLocation().getDirection().multiply(s.boost);
        if (height >= max) s.sinking = true;
        else if (height < max - SINK_ROOM) s.sinking = false;
        double want = s.sinking ? -Math.min(SINK_MAX, SINK + Math.max(0, height - max) * SINK_PER_METER) : BOOST_SPEED;
        s.cap += (want - s.cap) * 0.12;
        if (v.getY() > s.cap) v.setY(s.cap);
        if (v.getY() < 0.06 && (p.isOnGround() || near(p, 0.15))) v.setY(0.06);        // 바닥을 스치듯
        p.setVelocity(v);
        if (p.getTicksLived() % 2 == 0) p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 0.4, 0), 2, 0.5, 0.2, 0.5, 0, dust);
    }

    /** 활공을 끝내고 보통 비행으로 (돌진 시작 등) */
    protected void stopBoost(Player p) {
        endBoost(p, flight(p), true);
    }

    private void endBoost(Player p, Flight s, boolean keepFlying) {
        if (!s.boosting) return;
        s.nextBoost = System.currentTimeMillis() + BOOST_DELAY_MS;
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

    // ----- 배고픔 -----

    private void hunger(Player p, Flight s, long now) {
        if (now - s.lastFly > COUNT_KEEP_MS) s.hungerCount = 0;
        s.lastFly = now;
        if (now < s.hungerPauseUntil) return;
        boolean sat = p.hasPotionEffect(PotionEffectType.SATURATION);
        count(p, s, sat ? (s.boosting ? RATE_SAT_BOOST : RATE_SAT) : (s.boosting ? RATE_BOOST : RATE));
    }

    /** ms 동안 배고픔 카운트를 멈춤 (세던 값은 그대로) */
    protected void pauseHunger(Player p, long ms) {
        Flight s = flight(p);
        s.hungerPauseUntil = Math.max(s.hungerPauseUntil, System.currentTimeMillis() + ms);
    }

    /** 배고픔 카운트를 seconds 초만큼 더함 (10초가 차면 배고픔 1) */
    protected void addHunger(Player p, double seconds) {
        count(p, flight(p), (int) Math.round(seconds * 20));
    }

    private static void count(Player p, Flight s, int ticks) {
        if (!survival(p)) return;
        s.hungerCount += ticks;
        while (s.hungerCount >= HUNGER_TICKS) {
            s.hungerCount -= HUNGER_TICKS;
            p.setFoodLevel(Math.max(0, p.getFoodLevel() - 1));
        }
    }

    // ----- 이벤트 -----

    /** 겉날개가 없어도 활공 모습 유지 (서버가 매 틱 끄려고 함) */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGlide(EntityToggleGlideEvent event) {
        if (event.isGliding() || !(event.getEntity() instanceof Player p)) return;
        Flight s = flights.get(p.getUniqueId());
        if (s != null && s.boosting && worn(p.getUniqueId())) event.setCancelled(true);
    }

    /** 배고프면 못 켜고, 날 수 있으면 못 끔 (바닥에 닿음 · 점프 두 번) */
    @EventHandler(ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        Player p = event.getPlayer();
        if (!worn(p.getUniqueId())) return;
        if (event.isFlying() ? starving(p) : airborne(p) && !flight(p).boosting) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL && event.getCause() != EntityDamageEvent.DamageCause.FLY_INTO_WALL) return;
        Flight s = flights.get(p.getUniqueId());
        if (s != null && (worn(p.getUniqueId()) || System.currentTimeMillis() < s.fallSafeUntil)) event.setCancelled(true);
    }

    // ----- 액션바 · 정리 -----

    @Override
    public Component actionBar(Player p, AbilityManager manager) {
        if (!worn(p.getUniqueId())) return null;                   // 쿨타임은 날개 접는 모션으로
        if (starving(p)) return Component.text("배고파서 날 수 없음", NamedTextColor.RED);
        Flight s = flight(p);
        Component right = canRightClick(p) ? rightBar(p) : null;
        Component glide = s.boosting && !s.over ? Component.text("활공!", color) : null;      // "달리기 - 활공" 안내는 뺌 (2026-12-05)
        if (right == null) return glide;
        return glide == null ? right : right.append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(glide);
    }

    @Override
    public void clear(UUID uuid) {
        onQuit(uuid);
        flights.remove(uuid);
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
}
