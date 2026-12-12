package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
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
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.HotbarWheel;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 52번 - 수도사
 *   [우클릭 + F] 고통의 소환 (막대기·검·도끼·낫·곡괭이)
 *     1) 조준 : 바라보는 방향 3m ~ (7m + 마법 20당 1m). 벽 너머도 가능, 그 지점이 막혀 있으면 바로 앞 빈 곳.
 *        (설치 모드 공통 규칙 : 우클릭 - 거리증가 | 좌클릭 - 시전 | F - 취소 | 앉기 - 줄이기 | 휠 1칸 = 2m)
 *     2) 시전 : 내 자리에 마네킹(갑옷·무기 그대로), 나는 투명해지고 카메라가 0.3초 동안 그 지점으로 빠르게 날아감 (움직일 수 없음). 최대 5초.
 *        그동안 나와 다른 대상은 서로 못 때림. 마네킹이 맞은 피해는 모아 뒀다가 끝날 때 50% 를 나에게.
 *     3) [좌클릭] (한 번, 시전 후 0.3초부터) 선 : 초당 7m → 14m 로 점점 빨라지며 2초, 바라보는 쪽으로 방향을 틀 수 있음. 카메라가 선 끝을 따라감.
 *        대상에 맞으면 대상에서 땅까지 대각선으로 선이 이어지고 2초 동안 이동 불가 (피해 없음, 공격·스킬은 가능).
 *        맞거나 · 벽에 닿거나 · 2초가 지나면 바로 마네킹 자리로 돌아오며 끝.
 *     4) [달리기] (좌클릭 전에만) 지금 카메라 자리로 텔레포트 + 마네킹 회수. 텔레포트 쿨타임 50초 따로 (cool_ac)
 *     5) [F] 취소 → 마네킹 자리로. 쿨타임 50% 반환.
 *   쿨타임 20초 (끝난 뒤, cool_ab). 텔레포트 쿨타임은 시전 중에만 표시.
 */
public class Ability52_Monk implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(52, "right F", "cooldown", 6.0, "COOLDOWN");
    private static final Patch.Val AIM_MIN = Patch.of(52, "right F", "aim_min", 3.0, "AIM_MIN");
    private static final Patch.Val AIM_BASE_MAX = Patch.of(52, "right F", "aim_base_max", 7.0, "AIM_BASE_MAX");
    private static final Patch.Val AIM_PER_MAGIC = Patch.of(52, "right F", "aim_per_magic", 20.0, "마법 20당 +1m");
    private static final Patch.Val AIM_STEP_PER_TICK = Patch.of(52, "right F", "aim_step_per_tick", 0.5, "우클릭 꾹 / 앉기 : 초당 10m (45~47번과 같음)");
    private static final Patch.Val CAST_MAX_TICKS = Patch.ofInt(52, "right F", "cast_max_ticks", 100, "5초");
    private static final Patch.Val DAMAGE_SHARE = Patch.of(52, "right F", "damage_share", 0.5, "끝난 뒤 마네킹 피해의 50%");
    private static final Patch.Val LINE_SPEED_START = Patch.of(52, "cast left line", "line_speed_start", 7.0 / 20.0, "처음 초당 7m (블록/틱)");
    private static final Patch.Val LINE_SPEED_END = Patch.of(52, "cast left line", "line_speed_end", 14.0 / 20.0, "2초 끝에 초당 14m 까지 점점 빨라짐 (임의)");
    private static final Patch.Val LINE_TICKS = Patch.ofInt(52, "cast left line", "line_ticks", 40, "2초");
    private static final Patch.Val ROOT_TICKS = Patch.ofInt(52, "cast left line", "root_ticks", 40, "2초");
    private static final Patch.Val CLICK_LOCK_TICKS = Patch.ofInt(52, "cast left line", "click_lock_ticks", 6, "시전 후 0.3초 동안은 좌클릭해도 선이 안 나감");
    private static final Patch.Val TELEPORT_COOLDOWN = Patch.of(52, "cast sprint · F", "teleport_cooldown", 50.0, "TELEPORT_COOLDOWN");
    private static final Patch.Val CANCEL_REFUND = Patch.of(52, "cast sprint · F", "cancel_refund", 0.5, "CANCEL_REFUND");
    private static final Patch.Val ROOTED_BONUS = Patch.of(52, "passive", "rooted_bonus", 1.10, "속박된 대상에게 주는 피해 +10% (2026-12-04 메모)");
    // ===== 여기까지 =====

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHitRooted(EntityDamageByEntityEvent event) {
        org.bukkit.entity.Entity d = event.getDamager();
        if (d instanceof Projectile pr && pr.getShooter() instanceof org.bukkit.entity.Entity sh) d = sh;
        if (!(d instanceof Player p) || event.getEntity() == p || !Root.isRooted(event.getEntity())) return;
        if (plugin.getAbilityManager().getAbility(p) != this) return;
        event.setDamage(event.getDamage() * ROOTED_BONUS.d());
    }

    private static final int FLY_TICKS = 6;                 // 시전하면 0.3초 동안 카메라가 그 자리로 빠르게 날아감

    private static final Particle.DustOptions AIM_DOT = new Particle.DustOptions(Color.fromRGB(0xE8E0D0), 1.0f);
    private static final Particle.DustOptions LINE = new Particle.DustOptions(Color.fromRGB(0x8E1B1B), 0.9f);
    private static final Particle.DustOptions CHAIN = new Particle.DustOptions(Color.fromRGB(0x5A1010), 1.1f);

    private static final class Cast {
        Mannequin body;
        ItemDisplay camera;
        Location origin;
        Vector eye;                 // 카메라(눈) 위치
        Vector flyFrom;             // 날아가기 시작한 곳 (시전할 때 내 눈)
        double eyeOffset = 1.6;
        int ticks;
        double stored;              // 마네킹이 받은 피해 합
        boolean launched;
        int lineTicks;
        Vector head;                // 선 끝
        final List<Vector> path = new ArrayList<>();
        PotionEffect prevInvis;
        BukkitRunnable task;
    }

    private static final class State {
        boolean aiming;
        double aimDist;
        boolean rcReleased;
        BukkitRunnable aimTask;
        Cast cast;
        boolean sprintKey;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final java.util.Set<UUID> lined = new java.util.HashSet<>();   // 선을 그리는 중인 대상 (이동 불가 자체는 공용 Root)

    public Ability52_Monk(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        Root.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 52;
    }

    @Override
    public String name() {
        return "수도사";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private static boolean weaponOk(ItemStack item) {
        return AbilityUtil.isStick(item) || AbilityUtil.isSword(item) || AbilityUtil.isAxe(item)
                || AbilityUtil.isHoe(item) || (item != null && item.getType().name().endsWith("_PICKAXE"));
    }

    private static double aimMax(Player p) {
        return AIM_BASE_MAX.d() + Math.floor(StatBridge.getMagic(p) / AIM_PER_MAGIC.d());
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.aiming) {                                     // 조준 중 F = 취소 (쿨타임 없음)
            cancelAim(player, s);
            return true;
        }
        if (s.cast != null) {                               // 시전 중 F = 취소 (쿨타임 50% 반환)
            end(player, s, false, true);
            return true;
        }
        if (!AbilityUtil.isAttackCombo(manager, player) || !weaponOk(AbilityUtil.mainHand(player))) return false;
        if (!manager.isReady(player, Cool.AB)) return true;
        startAim(player, s, manager);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return false;
        if (s.aiming) {
            confirm(player, s);
            return true;
        }
        if (s.cast != null) {
            if (!s.cast.launched && s.cast.ticks >= CLICK_LOCK_TICKS.i()) launch(player, s.cast);
            return true;                                    // 시전 중에는 평타 X
        }
        return false;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        return s != null && (s.aiming || s.cast != null);
    }

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        boolean sprint = event.getInput().isSprint();
        boolean edge = sprint && !s.sprintKey;
        s.sprintKey = sprint;
        if (!edge || s.cast == null) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (s.cast != null && p.isOnline()) teleport(p, s);
        });
    }

    // =========================================================================
    // 조준
    // =========================================================================

    private void startAim(Player p, State s, AbilityManager manager) {
        s.aiming = true;
        s.aimDist = AIM_MIN.d();
        s.rcReleased = false;
        UUID uuid = p.getUniqueId();
        s.aimTask = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || !s.aiming) {
                    s.aiming = false;
                    if (q != null) HotbarWheel.restore(q);
                    cancel();
                    return;
                }
                AbilityManager m = plugin.getAbilityManager();
                double max = aimMax(q);
                boolean holding = m.isHoldingRightClick(q);
                if (!holding) s.rcReleased = true;
                else if (s.rcReleased) s.aimDist = Math.min(max, s.aimDist + AIM_STEP_PER_TICK.d());
                if (q.isSneaking()) s.aimDist = Math.max(AIM_MIN.d(), s.aimDist - AIM_STEP_PER_TICK.d());
                s.aimDist = Math.min(max, s.aimDist);
                Vector spot = aimSpot(q, s.aimDist);
                drawAim(q, spot);
                m.showActionBar(q);
                HotbarWheel.restoreIfIdle(q);
            }
        };
        s.aimTask.runTaskTimer(plugin, 0L, 1L);
        manager.showActionBar(p);
    }

    /** 눈에서 바라보는 방향 dist m (벽 너머 가능). 그 자리가 막혀 있으면 내 쪽으로 물러난 첫 빈 곳 */
    private static Vector aimSpot(Player p, double dist) {
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        for (double d = dist; d >= 0.5; d -= 0.25) {
            Vector at = eye.toVector().add(dir.clone().multiply(d));
            if (isFree(w, at)) return at;
        }
        return eye.toVector();
    }

    /** 카메라(눈)가 들어갈 수 있는 곳인지 */
    private static boolean isFree(World w, Vector at) {
        if (at.getY() < w.getMinHeight() || at.getY() > w.getMaxHeight()) return false;
        BoundingBox box = new BoundingBox(at.getX() - 0.2, at.getY() - 0.2, at.getZ() - 0.2,
                at.getX() + 0.2, at.getY() + 0.2, at.getZ() + 0.2);
        return !w.hasCollisionsIn(box);
    }

    /** 조준점 표시 (나에게만) */
    private static void drawAim(Player p, Vector spot) {
        p.spawnParticle(Particle.DUST, spot.getX(), spot.getY(), spot.getZ(), 3, 0.05, 0.05, 0.05, 0, AIM_DOT);
        for (int i = 0; i < 10; i++) {
            double a = Math.PI * 2 * i / 10;
            p.spawnParticle(Particle.DUST, spot.getX() + Math.cos(a) * 0.4, spot.getY(), spot.getZ() + Math.sin(a) * 0.4,
                    1, 0, 0, 0, 0, AIM_DOT);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onWheel(PlayerItemHeldEvent event) {
        Player q = event.getPlayer();
        State s = states.get(q.getUniqueId());
        if (s == null || !s.aiming) return;
        int steps = HotbarWheel.steps(event);
        if (steps == 0) return;
        s.aimDist = Math.max(AIM_MIN.d(), Math.min(aimMax(q), s.aimDist + steps * HotbarWheel.METERS_PER_STEP));
        plugin.getAbilityManager().showActionBar(q);
    }

    private void cancelAim(Player p, State s) {
        s.aiming = false;
        HotbarWheel.restore(p);
        if (s.aimTask != null) s.aimTask.cancel();
        s.aimTask = null;
        plugin.getAbilityManager().showActionBar(p);
    }

    private void confirm(Player p, State s) {
        Vector spot = aimSpot(p, s.aimDist);
        cancelAim(p, s);
        startCast(p, s, spot);
    }

    // =========================================================================
    // 시전
    // =========================================================================

    private void startCast(Player p, State s, Vector spot) {
        World w = p.getWorld();
        Cast c = new Cast();
        c.origin = p.getLocation();
        c.eye = spot.clone();
        c.flyFrom = p.getEyeLocation().toVector();
        c.body = AbilityUtil.spawnClone(p);                  // 갑옷·무기 그대로
        c.body.setInvulnerable(false);                       // 맞아야 피해를 모을 수 있음 (실제 피해는 취소)
        AttributeInstance pMax = p.getAttribute(Attribute.MAX_HEALTH);
        AttributeInstance mMax = c.body.getAttribute(Attribute.MAX_HEALTH);
        if (pMax != null && mMax != null) {
            mMax.setBaseValue(pMax.getValue());
            c.body.setHealth(Math.min(pMax.getValue(), p.getHealth()));
        }
        c.camera = w.spawn(c.flyFrom.toLocation(w).subtract(0, c.eyeOffset, 0), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
        c.camera.addPassenger(p);
        c.prevInvis = p.getPotionEffect(PotionEffectType.INVISIBILITY);
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        hideEquipment(p);
        s.cast = c;
        w.playSound(c.origin, Sound.ENTITY_EVOKER_PREPARE_SUMMON, 0.8f, 0.7f);
        w.playSound(spot.toLocation(w), Sound.BLOCK_CHAIN_PLACE, 1.0f, 0.6f);
        w.spawnParticle(Particle.SOUL, spot.getX(), spot.getY(), spot.getZ(), 10, 0.2, 0.2, 0.2, 0.02);

        UUID uuid = p.getUniqueId();
        c.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || s.cast != c || !c.body.isValid() || !c.camera.isValid()) {
                    cancel();
                    if (q != null && s.cast == c) end(q, s, false, false);
                    return;
                }
                c.ticks++;
                if (q.getVehicle() != c.camera) c.camera.addPassenger(q);
                if (c.launched && tickLine(q, s, c)) return;   // 선이 끝나서 이미 정리됨
                moveCamera(q, c, c.launched ? c.head : flyPoint(c));
                if (c.ticks % 5 == 0) hideEquipment(q);
                if (!c.launched && c.ticks % 4 == 0) {
                    q.getWorld().spawnParticle(Particle.SOUL, c.eye.getX(), c.eye.getY() - 0.4, c.eye.getZ(), 1, 0.15, 0.1, 0.15, 0.01);
                }
                if (c.ticks >= CAST_MAX_TICKS.i()) {
                    end(q, s, false, false);
                    return;
                }
                plugin.getAbilityManager().showActionBar(q);
            }
        };
        c.task.runTaskTimer(plugin, 1L, 1L);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 시전 직후 0.3초 : 내 눈 → 시전 지점으로 빠르게 (처음 빠르고 끝에서 부드럽게 멈춤) */
    private static Vector flyPoint(Cast c) {
        if (c.ticks >= FLY_TICKS) return c.eye;
        double t = c.ticks / (double) FLY_TICKS;
        double ease = 1 - Math.pow(1 - t, 3);
        return c.flyFrom.clone().add(c.eye.clone().subtract(c.flyFrom).multiply(ease));
    }

    /** 눈이 eye 에 오도록 카메라 이동 (43번 슬라이드와 같은 방식) */
    private static void moveCamera(Player q, Cast c, Vector eye) {
        double off = q.getEyeLocation().getY() - c.camera.getLocation().getY();
        if (off > 0.1 && off < 3) c.eyeOffset = off;
        Location at = eye.toLocation(c.camera.getWorld()).subtract(0, c.eyeOffset, 0);
        at.setYaw(0);
        at.setPitch(0);
        c.camera.teleport(at);
    }

    // =========================================================================
    // 좌클릭 : 선
    // =========================================================================

    private void launch(Player p, Cast c) {
        c.launched = true;
        c.lineTicks = 0;
        c.head = c.eye.clone();
        c.path.add(c.head.clone());
        World w = p.getWorld();
        w.playSound(c.head.toLocation(w), Sound.ENTITY_EVOKER_FANGS_ATTACK, 0.8f, 0.8f);
        w.playSound(c.head.toLocation(w), Sound.ITEM_ARMOR_EQUIP_CHAIN, 1.0f, 0.6f);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** @return true 면 이번 틱에 끝났음 */
    private boolean tickLine(Player q, State s, Cast c) {
        World w = q.getWorld();
        c.lineTicks++;
        Vector dir = q.getEyeLocation().getDirection().normalize();   // 바라보는 쪽으로 조종
        double speed = LINE_SPEED_START.d() + (LINE_SPEED_END.d() - LINE_SPEED_START.d()) * Math.min(1.0, c.lineTicks / (double) LINE_TICKS.i());
        Location from = c.head.toLocation(w);

        // 대상에 맞으면 묶기
        RayTraceResult hitE = w.rayTraceEntities(from, dir, speed, 0.35,
                e -> e != c.body && AbilityUtil.canHit(q, e));
        RayTraceResult hitB = w.rayTraceBlocks(from, dir, speed, FluidCollisionMode.NEVER, true);
        double dE = hitE == null ? Double.MAX_VALUE : hitE.getHitPosition().distance(c.head);
        double dB = hitB == null ? Double.MAX_VALUE : hitB.getHitPosition().distance(c.head);

        if (hitE != null && dE <= dB && hitE.getHitEntity() instanceof LivingEntity target) {
            c.head = hitE.getHitPosition();
            c.path.add(c.head.clone());
            drawPath(w, c);
            root(target, dir);
            end(q, s, false, false);
            return true;
        }
        if (hitB != null) {                                  // 벽에 닿아도 끝
            c.head = hitB.getHitPosition();
            c.path.add(c.head.clone());
            drawPath(w, c);
            w.playSound(c.head.toLocation(w), Sound.BLOCK_CHAIN_HIT, 1.0f, 0.7f);
            end(q, s, false, false);
            return true;
        }
        c.head.add(dir.multiply(speed));
        c.path.add(c.head.clone());
        drawPath(w, c);
        if (c.lineTicks % 4 == 0) w.playSound(c.head.toLocation(w), Sound.BLOCK_CHAIN_STEP, 0.7f, 0.8f);
        if (c.lineTicks >= LINE_TICKS.i()) {
            end(q, s, false, false);
            return true;
        }
        return false;
    }

    private static void drawPath(World w, Cast c) {
        for (int i = 1; i < c.path.size(); i++) {
            Vector a = c.path.get(i - 1), b = c.path.get(i);
            double len = a.distance(b);
            int n = Math.max(1, (int) Math.ceil(len / 0.3));
            for (int k = 0; k < n; k++) {
                Vector pt = a.clone().add(b.clone().subtract(a).multiply(k / (double) n));
                w.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, LINE);
            }
        }
        Vector h = c.head;
        w.spawnParticle(Particle.SOUL_FIRE_FLAME, h.getX(), h.getY(), h.getZ(), 1, 0.02, 0.02, 0.02, 0);
    }

    // =========================================================================
    // 묶기 : 대상 → 땅 대각선 선, 2초 이동 불가 (피해 X)
    // =========================================================================

    private void root(LivingEntity target, Vector lineDir) {
        World w = target.getWorld();
        Vector back = lineDir.clone().setY(0);
        if (back.lengthSquared() < 1e-6) back = new Vector(1, 0, 0);
        back.normalize().multiply(-2.0);                     // 선이 날아온 쪽 2m 앞 땅에 박힘
        Location base = target.getLocation().add(back);
        Location ground = AbilityUtil.groundBelow(base.clone().add(0, 1.5, 0), 6);
        Vector anchor = (ground != null ? ground : base).toVector();

        Root.apply(target, ROOT_TICKS.i() * 50L, null, false);   // 이동 불가 = 공용 Root
        w.playSound(target.getLocation(), Sound.BLOCK_CHAIN_PLACE, 1.2f, 0.5f);
        w.playSound(target.getLocation(), Sound.ENTITY_EVOKER_FANGS_ATTACK, 1.0f, 0.6f);
        if (!lined.add(target.getUniqueId())) return;        // 이미 묶여 있으면 시간만 갱신 (선은 그대로)

        UUID id = target.getUniqueId();
        new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                if (!target.isValid() || target.isDead() || !Root.isRooted(target)) {
                    lined.remove(id);
                    cancel();
                    return;
                }
                if (t++ % 2 == 0) {
                    Vector top = target.getBoundingBox().getCenter();
                    double len = top.distance(anchor);
                    int n = Math.max(2, (int) Math.ceil(len / 0.3));
                    for (int k = 0; k <= n; k++) {
                        Vector pt = top.clone().add(anchor.clone().subtract(top).multiply(k / (double) n));
                        w.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, CHAIN);
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // =========================================================================
    // 달리기 : 카메라 자리로 텔레포트
    // =========================================================================

    private void teleport(Player p, State s) {
        Cast c = s.cast;
        AbilityManager m = plugin.getAbilityManager();
        if (c.launched) {
            m.flashError(p, "선을 쏜 뒤에는 텔레포트할 수 없습니다");
            return;
        }
        if (!m.isReady(p, Cool.AC)) {
            m.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        Location spot = fitSpot(p, c.eye.clone().subtract(new Vector(0, p.getEyeHeight(), 0)).toLocation(p.getWorld()));
        if (spot == null) {
            m.flashError(p, "이동할 자리가 없습니다");
            return;
        }
        m.setCooldown(p, Cool.AC, TELEPORT_COOLDOWN.d());
        end(p, s, true, false, spot);
    }

    /** 몸이 들어가는 자리 (원래 자리 → 위아래 → 주변 1칸) */
    private static Location fitSpot(Player p, Location at) {
        World w = at.getWorld();
        Vector feet = p.getLocation().toVector();
        BoundingBox body = p.getBoundingBox();
        double[] ups = {0, -0.5, 0.5, -1.0, 1.0, -1.5};
        for (double up : ups) {
            Vector cnd = at.toVector().add(new Vector(0, up, 0));
            if (AbilityUtil.canFit(w, body, cnd.clone().subtract(feet))) return cnd.toLocation(w);
        }
        for (double dx = -1; dx <= 1; dx += 0.5) {
            for (double dz = -1; dz <= 1; dz += 0.5) {
                for (double up : ups) {
                    Vector cnd = at.toVector().add(new Vector(dx, up, dz));
                    if (AbilityUtil.canFit(w, body, cnd.clone().subtract(feet))) return cnd.toLocation(w);
                }
            }
        }
        return null;
    }

    // =========================================================================
    // 끝
    // =========================================================================

    private void end(Player p, State s, boolean teleported, boolean cancelled) {
        end(p, s, teleported, cancelled, null);
    }

    /** teleported = 달리기 텔레포트 (to 로 이동), 아니면 마네킹 자리로. cancelled = F 취소 (쿨타임 50%) */
    private void end(Player p, State s, boolean teleported, boolean cancelled, Location to) {
        Cast c = s.cast;
        if (c == null) return;
        s.cast = null;
        if (c.task != null) c.task.cancel();
        Location back = c.body != null && c.body.isValid() ? c.body.getLocation() : c.origin;
        p.leaveVehicle();
        if (c.camera != null) c.camera.remove();
        if (c.body != null) c.body.remove();
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
        if (c.prevInvis != null) p.addPotionEffect(c.prevInvis);
        showEquipment(p);
        if (!p.isDead()) {
            Location dest = teleported && to != null ? to : back;
            dest.setYaw(p.getLocation().getYaw());
            dest.setPitch(p.getLocation().getPitch());
            p.teleport(dest);
            p.setFallDistance(0);
            World w = p.getWorld();
            if (teleported) {
                w.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 0.7f);
                w.spawnParticle(Particle.SOUL, dest.clone().add(0, 1, 0), 12, 0.3, 0.6, 0.3, 0.02);
            }
            // 마네킹이 받은 피해의 50%
            if (c.stored > 0) {
                double dmg = c.stored * DAMAGE_SHARE.d();
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    if (p.isOnline() && !p.isDead()) {
                        p.setNoDamageTicks(0);
                        p.damage(dmg);
                    }
                });
            }
        }
        AbilityManager m = plugin.getAbilityManager();
        m.setCooldown(p, Cool.AB, cancelled ? COOLDOWN.d() * CANCEL_REFUND.d() : COOLDOWN.d());
        m.showActionBar(p);
    }

    // =========================================================================
    // 시전 중 : 서로 못 때림 · 마네킹 피해 모으기
    // =========================================================================

    private boolean casting(Entity e) {
        if (!(e instanceof Player p)) return false;
        State s = states.get(p.getUniqueId());
        return s != null && s.cast != null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity victim = event.getEntity();
        if (casting(victim)) {                               // 카메라에 있는 나는 맞지 않음
            event.setCancelled(true);
            return;
        }
        if (event instanceof EntityDamageByEntityEvent by) {
            Entity damager = by.getDamager();
            if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) damager = shooter;
            if (casting(damager)) {                          // 나도 못 때림
                event.setCancelled(true);
                return;
            }
        }
        if (!(victim instanceof Mannequin m)) return;
        for (State s : states.values()) {
            Cast c = s.cast;
            if (c == null || c.body != m) continue;
            event.setCancelled(true);
            if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                    || event.getCause() == EntityDamageEvent.DamageCause.SUFFOCATION) return;
            c.stored += event.getDamage();
            m.playHurtAnimation(0);
            return;
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (casting(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        if (s.aiming) cancelAim(p, s);
        if (s.cast != null) end(p, s, false, false);
    }

    // =========================================================================
    // 장비 숨기기 (투명한 동안 다른 사람에게) — 손은 숨기지 않음 (입력 신호가 끊김)
    // =========================================================================

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};

    private static void hideEquipment(Player p) {
        Map<EquipmentSlot, ItemStack> air = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : SLOTS) air.put(slot, new ItemStack(Material.AIR));
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, air);
        }
    }

    private static void showEquipment(Player p) {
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
    // 액션바 : 조준 / 시전 중 (텔레포트 쿨타임은 시전 중에만) / 평소엔 쿨타임만
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        if (s != null && s.aiming) {
            return Component.text("고통의 소환 " + String.format("%.1f", s.aimDist) + "m", NamedTextColor.WHITE)
                    .append(sep).append(Component.text("우클릭 - 거리증가", NamedTextColor.GRAY))
                    .append(sep).append(Component.text("좌클릭 - 시전", NamedTextColor.WHITE, TextDecoration.BOLD))
                    .append(sep).append(Component.text("F - 취소", NamedTextColor.GRAY))
                    .append(sep).append(Component.text("앉기 - 줄이기", NamedTextColor.WHITE));
        }
        if (s != null && s.cast != null) {
            Cast c = s.cast;
            double left = Math.max(0, (CAST_MAX_TICKS.i() - c.ticks) / 20.0);
            Component bar = Component.text("고통의 소환 " + String.format("%.1f", left) + "s", NamedTextColor.WHITE);
            if (c.launched) {
                double line = Math.max(0, (LINE_TICKS.i() - c.lineTicks) / 20.0);
                return bar.append(sep).append(Component.text("선 " + String.format("%.1f", line) + "s", NamedTextColor.WHITE));
            }
            double tp = manager.get(player, Cool.AC);
            Component tpText = tp > 0
                    ? Component.text("텔레포트 " + Cool.format(tp) + "s", NamedTextColor.GRAY)
                    : Component.text("달리기 - 텔레포트", NamedTextColor.WHITE);
            return bar.append(sep).append(Component.text("좌클릭 - 선", NamedTextColor.WHITE, TextDecoration.BOLD))
                    .append(sep).append(tpText)
                    .append(sep).append(Component.text("F - 취소", NamedTextColor.GRAY));
        }
        double ab = manager.get(player, Cool.AB);
        if (ab <= 0) return null;
        return Component.text("고통의 소환 " + Cool.format(ab) + "s", NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s == null) return;
        Player p = plugin.getServer().getPlayer(uuid);
        if (s.aimTask != null) s.aimTask.cancel();
        if (p != null) HotbarWheel.restore(p);
        if (s.cast != null) {
            if (p != null) {
                states.put(uuid, s);
                end(p, s, false, false);
                states.remove(uuid);
            } else {
                if (s.cast.task != null) s.cast.task.cancel();
                if (s.cast.body != null) s.cast.body.remove();
                if (s.cast.camera != null) s.cast.camera.remove();
            }
        }
    }
}
