package org.ratta.minecraftCookieAbility.ability.abilities;

import io.papermc.paper.entity.TeleportFlag;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 86번 - 야만인 (Claude, 2026-12-01)
 *   [앉기 + F → 2초 안에 앉기 떼기] 돼지 탑승 (바닐라 돼지, AI 없음 — 움직임은 직접 계산) : WASD 로 움직임 (보는 방향 기준), 점프 키 = 3m 점프 (땅에서만).
 *        속도 = 내 달리기 속도의 120%. 1.5칸까지 그냥 올라감. 앉기 = 내리기.
 *        타는 동안 : 속박 · 경직 · 무장해제 · 해킹 · 납치 면역, 해로운 포션 효과 (발광 · 위더 · 독 · 실명 · 어둠 · 구속 · 나약함 등) 무시 (탈 때 있던 것도 지움).
 *        내가 받는 피해는 모두 돼지가 대신 받음 (낙하 · 불 · 용암 포함). 돼지 체력 = 내 최대 체력 200%.
 *        지속시간 120 → 90 → 60 → 30초 (그 뒤로는 30초) : 돼지가 죽거나 · 스스로 내리거나 · 시간이 끝난 뒤 5분 안에 다시 타면 한 단계 짧아짐, 5분 지나면 120초로.
 *        내린 뒤 다시 타기 쿨타임 30초 (cool_ab)
 *   [타는 동안 달리기 키] 돌진 : 바라보던 방향으로 일직선 13m + 마법 5당 1m (초속 20m, 방향 전환 X, 1.5칸까지 올라감, 벽에 막히면 끝).
 *        처음 맞은 대상 하나만 : 공격력 100% + 돼지 앞에 붙어 계속 밀려감 + 경직 (돌진이 끝난 뒤 0.25초까지). 쿨타임 10초 (cool_ac, 돌진 시작부터)
 */
public class Ability86_Barbarian implements Ability, Listener {

    private static final int[] DURATIONS = {120, 90, 60, 30};
    private static final long TIER_RESET_MS = 5 * 60_000L;
    private static final double REMOUNT_COOLDOWN = 30;
    private static final double SPEED_MULT = 1.2;                 // 달리기 속도의 120%
    private static final double WALK_MPS_PER_ATTR = 43.17, SPRINT_MULT = 1.3;   // 이동 속도 속성 0.1 = 걷기 4.317m/s
    private static final double STEP = 1.5;
    private static final double JUMP_HEIGHT = 3.0;
    private static final double PIG_HP_MULT = 2.0;
    private static final double GRAVITY = 0.08, DRAG = 0.98;
    // 돌진
    private static final double DASH_BASE = 13, DASH_PER_5AP = 1, DASH_SPEED = 1.0;   // 블록/틱 = 초속 20m
    private static final double DASH_DMG = 1.0, DASH_COOLDOWN = 10;
    private static final long DASH_STAGGER_EXTRA_MS = 250;
    private static final double CARRY_AHEAD = 1.4;

    private static final class Ride {
        Pig pig;
        Vector pos;
        double vy;
        boolean onGround;
        long until;
        int tier;
        boolean jumpPrev, sprintPrev;
        // 돌진
        int dashLeft;
        Vector dashDir;
        LivingEntity carried;
    }

    private static final long MOUNT_WINDOW_MS = 2000;              // 앉기 + F 뒤 2초 안에 앉기를 떼면 탑승 (2026-12-01)

    private static final class State {
        Ride ride;
        long mountPendingUntil;          // 앉기 + F 누른 뒤 앉기를 뗄 때까지 기다림
        int lastTier = -1;
        long lastEnd;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey pigKey;
    private final Map<UUID, State> states = new HashMap<>();
    private boolean redirecting;

    public Ability86_Barbarian(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.pigKey = new NamespacedKey(plugin, "barbarian_pig");
        Root.init(plugin);
        AbilityUtil.addCcImmunity(e -> e instanceof Player p && riding(p));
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
        return 86;
    }

    @Override
    public String name() {
        return "야만인";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    private boolean riding(Player p) {
        State s = states.get(p.getUniqueId());
        return s != null && s.ride != null;
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return riding(player);
        State s = state(player);
        if (s.ride != null) return true;
        if (!manager.isReady(player, Cool.AB)) {
            manager.coolSound(player);                      // 쿨타임 = 소리만 (규칙 14)
            return true;
        }
        // 바로 타면 누르고 있던 앉기 때문에 내려짐 → 2초 안에 앉기를 떼면 탐
        s.mountPendingUntil = System.currentTimeMillis() + MOUNT_WINDOW_MS;
        player.playSound(player.getLocation(), Sound.ENTITY_PIG_AMBIENT, 0.6f, 1.4f);
        manager.showActionBar(player);
        return true;
    }

    /** 다음 지속시간 단계 : 지난번 끝난 뒤 5분 안이면 한 단계 짧게 */
    private static int nextTier(State s, long now) {
        if (s.lastTier < 0 || now - s.lastEnd > TIER_RESET_MS) return 0;
        return Math.min(DURATIONS.length - 1, s.lastTier + 1);
    }

    private void mount(Player p, State s, AbilityManager m) {
        long now = System.currentTimeMillis();
        if (p.getVehicle() != null) p.leaveVehicle();
        Ride r = new Ride();
        r.tier = nextTier(s, now);
        r.until = now + DURATIONS[r.tier] * 1000L;
        Location at = p.getLocation();
        r.pos = at.toVector();
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        double hp = (mh == null ? 20 : mh.getValue()) * PIG_HP_MULT;
        r.pig = p.getWorld().spawn(at, Pig.class, pig -> {
            pig.setAI(false);
            pig.setPersistent(false);
            pig.setRemoveWhenFarAway(false);
            pig.setAdult();
            AttributeInstance a = pig.getAttribute(Attribute.MAX_HEALTH);
            if (a != null) a.setBaseValue(hp);
            pig.setHealth(hp);
            pig.getPersistentDataContainer().set(pigKey, PersistentDataType.STRING, p.getUniqueId().toString());
            pig.customName(Component.text(p.getName() + "의 돼지", NamedTextColor.GOLD));
            pig.setCustomNameVisible(false);
        });
        r.pig.addPassenger(p);
        s.ride = r;
        // 탈 때 걸려 있던 해로운 효과 지우기
        for (PotionEffect pe : p.getActivePotionEffects()) if (harmful(pe.getType())) p.removePotionEffect(pe.getType());
        Root.clear(p);
        AbilityUtil.unsilence(p.getUniqueId());
        org.ratta.minecraftCookieAbility.stat.Disarm.init(plugin);
        p.getWorld().playSound(at, Sound.ENTITY_PIG_AMBIENT, 1.2f, 0.7f);
        p.getWorld().playSound(at, Sound.ENTITY_RAVAGER_ROAR, 0.6f, 1.4f);
        p.getWorld().spawnParticle(Particle.CLOUD, at.clone().add(0, 0.5, 0), 15, 0.5, 0.3, 0.5, 0.03);
        m.showActionBar(p);
    }

    /** 끝 (사망 · 스스로 내림 · 시간 끝 · 퇴장 등) : 다음 단계 기록 + 다시 타기 쿨타임 30초 */
    private void endRide(Player p, State s, boolean countTier) {
        Ride r = s.ride;
        if (r == null) return;
        s.ride = null;
        if (r.carried != null) r.carried = null;
        if (r.pig != null && r.pig.isValid()) {
            r.pig.eject();
            if (!r.pig.isDead()) r.pig.remove();
        }
        if (countTier) {
            s.lastTier = r.tier;
            s.lastEnd = System.currentTimeMillis();
        }
        if (p != null && p.isOnline()) {
            plugin.getAbilityManager().setCooldown(p, Cool.AB, REMOUNT_COOLDOWN);
            p.setFallDistance(0);
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PIG_HURT, 1.0f, 0.8f);
            plugin.getAbilityManager().showActionBar(p);
        }
    }

    // =========================================================================
    // 매 틱 : 움직임 · 점프 · 돌진
    // =========================================================================

    private void tickAll() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            State s = en.getValue();
            if (s.mountPendingUntil != 0 && s.ride == null) {
                Player q = Bukkit.getPlayer(en.getKey());
                if (q == null || !q.isOnline() || q.isDead() || now > s.mountPendingUntil) {
                    s.mountPendingUntil = 0;                       // 2초 안에 앉기를 안 떼면 취소
                } else if (!q.isSneaking()) {
                    s.mountPendingUntil = 0;
                    if (plugin.getAbilityManager().isReady(q, Cool.AB)) mount(q, s, plugin.getAbilityManager());
                }
            }
            Ride r = s.ride;
            if (r == null) continue;
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null || !p.isOnline() || p.isDead()) {
                endRide(p, s, true);
                continue;
            }
            if (r.pig == null || !r.pig.isValid() || r.pig.isDead()) {
                endRide(p, s, true);
                continue;
            }
            if (now >= r.until) {
                p.sendActionBar(Component.text("돼지가 지쳤습니다", NamedTextColor.GRAY));
                endRide(p, s, true);
                continue;
            }
            if (p.getVehicle() != r.pig) r.pig.addPassenger(p);
            tickRide(p, s, r, now);
        }
    }

    private static double pigSpeed(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MOVEMENT_SPEED);
        double attr = a == null ? 0.1 : a.getValue();
        return attr * WALK_MPS_PER_ATTR * SPRINT_MULT * SPEED_MULT / 20.0;     // 블록/틱
    }

    private void tickRide(Player p, State s, Ride r, long now) {
        World w = r.pig.getWorld();
        Input in = p.getCurrentInput();
        AbilityManager m = plugin.getAbilityManager();
        // 돌진 시작 (달리기 키를 누르는 순간)
        boolean sprint = in.isSprint();
        if (sprint && !r.sprintPrev && r.dashLeft <= 0) {
            if (!m.isReady(p, Cool.AC)) m.coolSound(p);
            else startDash(p, r, m);
        }
        r.sprintPrev = sprint;
        Vector move;
        if (r.dashLeft > 0) {
            move = r.dashDir.clone().multiply(DASH_SPEED);
            r.dashLeft--;
        } else {
            int fwd = (in.isForward() ? 1 : 0) - (in.isBackward() ? 1 : 0);
            int side = (in.isRight() ? 1 : 0) - (in.isLeft() ? 1 : 0);
            move = new Vector();
            if (fwd != 0 || side != 0) {
                Vector f = AbilityUtil.horizontalForward(p), rt = AbilityUtil.horizontalRight(p);
                move = f.multiply(fwd).add(rt.multiply(side));
                if (move.lengthSquared() > 1e-6) move.normalize().multiply(pigSpeed(p));
            }
            // 점프 (땅에서만)
            boolean jump = in.isJump();
            if (jump && !r.jumpPrev && r.onGround) {
                r.vy = jumpVelocity(JUMP_HEIGHT);
                r.onGround = false;
                w.playSound(r.pig.getLocation(), Sound.ENTITY_PIG_SADDLE, 0.8f, 1.4f);
            }
            r.jumpPrev = jump;
        }
        boolean blocked = horizontal(w, r, move);
        vertical(w, r);
        if (r.dashLeft > 0 || r.carried != null) tickDashHit(p, r, blocked);
        Location to = r.pos.toLocation(w);
        to.setYaw(r.dashLeft > 0 ? (float) Math.toDegrees(Math.atan2(-r.dashDir.getX(), r.dashDir.getZ())) : p.getLocation().getYaw());
        to.setPitch(0);
        r.pig.teleport(to, TeleportFlag.EntityState.RETAIN_PASSENGERS);
        r.pig.setFallDistance(0);
        p.setFallDistance(0);
        if (r.dashLeft > 0 && now % 100 < 50) w.spawnParticle(Particle.CLOUD, to.clone().add(0, 0.3, 0), 3, 0.3, 0.1, 0.3, 0.02);
    }

    /** 수평 이동 (1.5칸까지 올라감). 막혔으면 true */
    private boolean horizontal(World w, Ride r, Vector move) {
        if (move.lengthSquared() < 1e-8) return false;
        BoundingBox box = box(r);
        BoundingBox tgt = box.clone().shift(move.getX(), 0, move.getZ());
        if (!w.hasCollisionsIn(tgt)) {
            r.pos.add(new Vector(move.getX(), 0, move.getZ()));
            return false;
        }
        for (double up = 0.25; up <= STEP + 1e-6; up += 0.25) {
            if (!w.hasCollisionsIn(box.clone().shift(move.getX(), up, move.getZ()))) {
                r.pos.add(new Vector(move.getX(), up, move.getZ()));
                r.vy = 0;
                return false;
            }
        }
        // 벽 : 한 축씩 미끄러지기
        if (!w.hasCollisionsIn(box.clone().shift(move.getX(), 0, 0))) r.pos.add(new Vector(move.getX(), 0, 0));
        else if (!w.hasCollisionsIn(box.clone().shift(0, 0, move.getZ()))) r.pos.add(new Vector(0, 0, move.getZ()));
        return true;
    }

    /** 중력 · 착지 */
    private void vertical(World w, Ride r) {
        r.vy = (r.vy - GRAVITY) * DRAG;
        BoundingBox box = box(r);
        if (!w.hasCollisionsIn(box.clone().shift(0, r.vy, 0))) {
            r.pos.add(new Vector(0, r.vy, 0));
            r.onGround = false;
        } else {
            double step = r.vy < 0 ? -0.05 : 0.05;
            double moved = 0;
            while (Math.abs(moved + step) <= Math.abs(r.vy) && !w.hasCollisionsIn(box.clone().shift(0, moved + step, 0))) moved += step;
            r.pos.add(new Vector(0, moved, 0));
            if (r.vy < 0) r.onGround = true;
            r.vy = 0;
        }
        if (r.pos.getY() < w.getMinHeight() - 10) r.pos.setY(w.getMinHeight() - 10);
    }

    private static BoundingBox box(Ride r) {
        double h = 0.45;
        return new BoundingBox(r.pos.getX() - h, r.pos.getY() + 0.01, r.pos.getZ() - h, r.pos.getX() + h, r.pos.getY() + 0.9, r.pos.getZ() + h);
    }

    private static double jumpVelocity(double h) {
        double lo = 0, hi = 3;
        for (int i = 0; i < 40; i++) {
            double mid = (lo + hi) / 2, v = mid, y = 0;
            while (v > 0) {
                y += v;
                v = (v - GRAVITY) * DRAG;
            }
            if (y < h) lo = mid;
            else hi = mid;
        }
        return hi;
    }

    // ----- 돌진 -----

    private void startDash(Player p, Ride r, AbilityManager m) {
        double dist = DASH_BASE + Math.floor(StatBridge.getMagic(p) / 5) * DASH_PER_5AP;
        r.dashDir = AbilityUtil.horizontalForward(p);
        r.dashLeft = (int) Math.max(1, Math.round(dist / DASH_SPEED));
        r.carried = null;
        m.setCooldown(p, Cool.AC, DASH_COOLDOWN);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1.0f, 1.2f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PIG_AMBIENT, 1.5f, 0.6f);
    }

    /** 돌진 : 처음 맞은 대상 하나를 돼지 앞에 붙여 밀고 감 + 경직 (끝난 뒤 0.25초까지) */
    private void tickDashHit(Player p, Ride r, boolean blocked) {
        World w = r.pig.getWorld();
        if (blocked && r.dashLeft > 0) r.dashLeft = 0;                // 벽에 막히면 끝
        if (r.carried == null && r.dashLeft > 0) {
            BoundingBox hit = box(r).clone().expand(0.6, 0.6, 0.6).shift(r.dashDir.clone().multiply(0.6));
            for (Entity e : w.getNearbyEntities(hit)) {
                if (!(e instanceof LivingEntity le) || le == p || le == r.pig || le.isDead() || le instanceof ArmorStand) continue;
                if (le instanceof Player pp && (pp.getGameMode() == GameMode.SPECTATOR || pp.getGameMode() == GameMode.CREATIVE)) continue;
                if (le.getPersistentDataContainer().has(pigKey, PersistentDataType.STRING)) continue;
                r.carried = le;
                le.setNoDamageTicks(0);
                AbilityUtil.abilityDamage(le, StatBridge.getAttackDamage(p) * DASH_DMG, p);
                Root.stagger(le, r.dashLeft * 50L + DASH_STAGGER_EXTRA_MS);
                w.playSound(le.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.2f, 0.6f);
                w.spawnParticle(Particle.CRIT, le.getLocation().add(0, le.getHeight() / 2, 0), 12, 0.3, 0.3, 0.3, 0.2);
                break;
            }
        }
        LivingEntity c = r.carried;
        if (c == null) return;
        if (c.isDead() || !c.isValid() || c.getWorld() != w || r.dashLeft <= 0) {
            if (c.isValid() && !c.isDead()) c.setVelocity(r.dashDir.clone().multiply(0.6).setY(0.25));   // 끝날 때 살짝 밀림
            r.carried = null;
            return;
        }
        Location front = r.pos.toLocation(w).add(r.dashDir.clone().multiply(CARRY_AHEAD));
        if (w.hasCollisionsIn(c.getBoundingBox().shift(front.toVector().subtract(c.getLocation().toVector())))) return;
        if (c instanceof Player cp) {
            front.setYaw(0);
            front.setPitch(0);
            cp.teleport(front, PlayerTeleportEvent.TeleportCause.PLUGIN, TeleportFlag.Relative.YAW, TeleportFlag.Relative.PITCH);
        } else {
            front.setYaw(c.getLocation().getYaw());
            c.teleport(front);
        }
        c.setFallDistance(0);
    }

    // =========================================================================
    // 면역 · 피해 대신 받기
    // =========================================================================

    private static boolean harmful(PotionEffectType t) {
        if (t == PotionEffectType.GLOWING) return true;
        try {
            return t.getEffectCategory() == PotionEffectType.Category.HARMFUL;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPotion(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player p) || !riding(p)) return;
        PotionEffect ne = event.getNewEffect();
        if (ne == null) return;
        if (event.getAction() != EntityPotionEffectEvent.Action.ADDED && event.getAction() != EntityPotionEffectEvent.Action.CHANGED) return;
        if (harmful(ne.getType())) event.setCancelled(true);
    }

    /** 탄 사람이 받는 피해 → 돼지가 대신 (모든 원인) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRiderDamage(EntityDamageEvent event) {
        if (redirecting || !(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || s.ride == null || s.ride.pig == null || !s.ride.pig.isValid()) return;
        double dmg = event.getFinalDamage();
        event.setCancelled(true);
        if (dmg <= 0) return;
        Pig pig = s.ride.pig;
        redirecting = true;
        try {
            pig.setNoDamageTicks(0);
            Entity src = event instanceof EntityDamageByEntityEvent ee ? ee.getDamager() : null;
            if (src instanceof Projectile pr && pr.getShooter() instanceof Entity sh) src = sh;
            if (src != null && src != p) pig.damage(dmg, src);
            else pig.damage(dmg);
        } finally {
            redirecting = false;
        }
    }

    /** 내 돼지 : 내가 때린 피해는 X */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPigHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Pig pig)) return;
        String owner = pig.getPersistentDataContainer().get(pigKey, PersistentDataType.STRING);
        if (owner == null) return;
        Entity src = event.getDamager();
        if (src instanceof Projectile pr && pr.getShooter() instanceof Entity sh) src = sh;
        if (src.getUniqueId().toString().equals(owner)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPigFall(EntityDamageEvent event) {
        if (event.getEntity() instanceof Pig pig && pig.getPersistentDataContainer().has(pigKey, PersistentDataType.STRING)
                && (event.getCause() == EntityDamageEvent.DamageCause.FALL || event.getCause() == EntityDamageEvent.DamageCause.SUFFOCATION)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPigDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Pig pig)) return;
        String owner = pig.getPersistentDataContainer().get(pigKey, PersistentDataType.STRING);
        if (owner == null) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        Player p = Bukkit.getPlayer(UUID.fromString(owner));
        State s = p == null ? null : states.get(p.getUniqueId());
        if (s != null && s.ride != null && s.ride.pig == pig) {
            p.sendActionBar(Component.text("돼지가 쓰러졌습니다", NamedTextColor.RED));
            endRide(p, s, true);
        }
    }

    /** 앉기 (스스로 내림) = 끝 */
    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player p) || !(event.getDismounted() instanceof Pig pig)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || s.ride == null || s.ride.pig != pig) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (s.ride != null && s.ride.pig == pig && p.getVehicle() != pig) endRide(p, s, true);
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onPigInteract(PlayerInteractEntityEvent event) {
        if (event.getRightClicked() instanceof Pig pig && pig.getPersistentDataContainer().has(pigKey, PersistentDataType.STRING)) event.setCancelled(true);
    }

    // =========================================================================
    // 액션바 · 정리
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        Component sep = Component.text(" | ", NamedTextColor.DARK_GRAY);
        long now = System.currentTimeMillis();
        if (s != null && s.ride != null) {
            Ride r = s.ride;
            double hp = r.pig == null ? 0 : r.pig.getHealth();
            AttributeInstance mh = r.pig == null ? null : r.pig.getAttribute(Attribute.MAX_HEALTH);
            Component c = Component.text("돼지 " + Cool.format(Math.max(0, (r.until - now) / 1000.0)) + "s", NamedTextColor.GOLD)
                    .append(sep).append(Component.text("체력 " + (int) Math.ceil(hp) + "/" + (int) Math.ceil(mh == null ? hp : mh.getValue()), NamedTextColor.GREEN));
            double cd = manager.get(player, Cool.AC);
            c = c.append(sep).append(r.dashLeft > 0 ? Component.text("돌진!", NamedTextColor.RED)
                    : cd > 0 ? Component.text("돌진 " + Cool.format(cd) + "s", NamedTextColor.GRAY) : Component.text("달리기 - 돌진", NamedTextColor.WHITE));
            return c;
        }
        if (s != null && s.mountPendingUntil != 0) {
            return Component.text("앉기를 떼면 탑승 (" + Cool.format(Math.max(0, (s.mountPendingUntil - now) / 1000.0)) + "s)", NamedTextColor.GOLD);
        }
        double cd = manager.get(player, Cool.AB);
        if (cd > 0) {
            int next = s == null ? 0 : nextTier(s, now);
            return Component.text("돼지 " + Cool.format(cd) + "s", NamedTextColor.GRAY).append(sep)
                    .append(Component.text("다음 " + DURATIONS[next] + "초", NamedTextColor.YELLOW));
        }
        return null;
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s != null) endRide(Bukkit.getPlayer(uuid), s, false);
    }

    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s != null) endRide(Bukkit.getPlayer(uuid), s, true);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) endRide(Bukkit.getPlayer(en.getKey()), en.getValue(), false);
    }
}
