package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Dolphin;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 77번 - 물고기
 *   [앉기 + F] 헤엄 : 30초 동안 공기 중에서도 바라보는 방향으로 헤엄. 땅에서 20m 위까지만 —
 *     (플레이어 자세는 서버가 바꿀 수 없어서 : 다른 사람에게는 진짜 나를 숨기고 내 모습 마네킹을 수영 자세로 매 틱 따라가게. 나에게는 마네킹 숨김)
 *     넘으면 헤엄이 풀려 떨어지고 다시 20m 안으로 들어오면 돌아옴. 다시 앉기 + F = 끝. 쿨타임 40초 (cool_ac, 끝난 뒤)
 *   [달리기 + F] 급류 : 삼지창 급류처럼 빙글 돌며 바라보는 방향으로 돌진 (부딪힌 대상 공격력 100%). 토큰 3개, 1개당 20초
 *   [우클릭 + F] 돌고래 : 내 자리 (한 칸 위) 에 바라보는 방향으로 돌고래 소환 (가만히 있음, 최대 3마리). 처음 소환부터 최대 30초.
 *     좌클릭 = 모든 돌고래가 바라보던 방향으로 돌진 (32m + 마법 1당 1m), 부딪힌 대상 공격력 150%. 소리는 첨벙. 날리거나 30초가 지나면 쿨타임 20초 (cool_ab)
 */
public class Ability77_Fish implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val SWIM_COOLDOWN = Patch.of(77, "sit F swim", "swim_cooldown", 40.0, "SWIM_COOLDOWN");
    private static final Patch.Val SWIM_TICKS = Patch.ofInt(77, "sit F swim", "swim_ticks", 600, "30초");
    private static final Patch.Val SWIM_MAX_H = Patch.of(77, "sit F swim", "swim_max_h", 20.0, "SWIM_MAX_H");
    private static final Patch.Val SWIM_SPEED = Patch.of(77, "sit F swim", "swim_speed", 0.2, "블록/틱 = 초당 4m (2026-11-23 : 너무 빨라서 0.42 → 0.2) — 임의로 정한 값");
    private static final Patch.Val SWIM_SPRINT = Patch.of(77, "sit F swim", "swim_sprint", 0.28, "달리기 누르면 초당 5.6m (바닐라 수영 달리기와 비슷) — 임의로 정한 값");
    private static final Patch.Val SWIM_FLY_MULT = Patch.of(77, "sit F swim", "swim_fly_mult", 0.37, "비행 속도 배율 (기본 비행 초당 약 11m → 약 4m) — 임의로 정한 값");
    private static final Patch.Val RIPTIDE_TOKENS = Patch.ofInt(77, "sprint F riptide", "riptide_tokens", 3, "RIPTIDE_TOKENS");
    private static final Patch.Val RIPTIDE_TOKEN_SECONDS = Patch.of(77, "sprint F riptide", "riptide_token_seconds", 20.0, "RIPTIDE_TOKEN_SECONDS");
    private static final Patch.Val RIPTIDE_RATIO = Patch.of(77, "sprint F riptide", "riptide_ratio", 1.0, "— 임의로 정한 값 (기획에 피해 없음)");
    private static final Patch.Val RIPTIDE_TICKS = Patch.ofInt(77, "sprint F riptide", "riptide_ticks", 20, "— 임의로 정한 값");
    private static final Patch.Val RIPTIDE_SPEED = Patch.of(77, "sprint F riptide", "riptide_speed", 2.2, "— 임의로 정한 값");
    private static final Patch.Val DOLPHIN_COOLDOWN = Patch.of(77, "right F dolphin", "dolphin_cooldown", 20.0, "DOLPHIN_COOLDOWN");
    private static final Patch.Val MAX_DOLPHINS = Patch.ofInt(77, "right F dolphin", "max_dolphins", 3, "MAX_DOLPHINS");
    private static final Patch.Val DOLPHIN_LIFE_MS = Patch.ofInt(77, "right F dolphin", "dolphin_life_ms", 30_000, "DOLPHIN_LIFE_MS");
    private static final Patch.Val DOLPHIN_RATIO = Patch.of(77, "right F dolphin", "dolphin_ratio", 1.5, "DOLPHIN_RATIO");
    private static final Patch.Val DOLPHIN_SPEED = Patch.of(77, "right F dolphin", "dolphin_speed", 1.1, "블록/틱 — 임의로 정한 값");
    private static final Patch.Val DOLPHIN_RANGE = Patch.of(77, "right F dolphin", "dolphin_range", 32.0, "+ 마법 1당 1m — 임의로 정한 값");
    private static final Patch.Val DOLPHIN_RANGE_PER_AP = Patch.of(77, "right F dolphin", "dolphin_range_per_ap", 1.0, "DOLPHIN_RANGE_PER_AP");
    // ===== 여기까지 =====
    private static final long NO_FALL_MS = 4000;               // 헤엄 · 급류 뒤 낙하 피해 X — 임의로 정한 값
    private static final double DOLPHIN_UP = 1.4;             // 소환 높이 (발 + 1.4 = 예전보다 한 칸 위)

    private static final class Swim {
        int ticks;
        org.bukkit.entity.Mannequin body;   // 남에게 보이는 수영 자세 분신
        boolean prevAllowFlight;
        boolean grounded;          // 20m 넘어서 헤엄이 풀린 상태
    }

    private static final class Fly {
        Dolphin d;
        Vector dir;
        double travelled;
        double range;
        final Set<UUID> hit = new HashSet<>();
    }

    private static final class State {
        Swim swim;
        long noFallUntil;
        int tokens = RIPTIDE_TOKENS.i();
        long riptideUntil;
        long nextTokenAt;
        final List<Dolphin> dolphins = new ArrayList<>();
        long dolphinsUntil;
        final List<Fly> flying = new ArrayList<>();
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey tagKey;
    private final Map<UUID, State> states = new HashMap<>();

    public Ability77_Fish(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.tagKey = new NamespacedKey(plugin, "fish_dolphin");
        PlayerSpeed.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        DamageLook.window(p -> {                            // 급류로 부딪힌 피해는 바닐라가 줌 → 도는 동안의 피해
            State s = states.get(p.getUniqueId());
            return s != null && p.isRiptiding() && System.currentTimeMillis() < s.riptideUntil;
        });
        new BukkitRunnable() {
            @Override
            public void run() {
                tickAll();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 77;
    }

    @Override
    public String name() {
        return "물고기";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager manager) {
        State s = state(p);
        if (AbilityUtil.isAttackCombo(manager, p)) {             // 우클릭 + F = 돌고래
            summonDolphin(p, s, manager);
            return true;
        }
        if (AbilityUtil.isUtilCombo(p)) {                        // 앉기 + F = 헤엄
            if (s.swim != null) {
                endSwim(p, s);
                return true;
            }
            if (!manager.isReady(p, Cool.AC)) {
                manager.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
                return true;
            }
            startSwim(p, s);
            return true;
        }
        if (p.isSprinting() || p.getCurrentInput().isSprint()) { // 달리기 + F = 급류 (토큰)
            refill(p, s);
            if (s.tokens <= 0) {
                manager.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
                return true;
            }
            if (s.tokens == RIPTIDE_TOKENS.i()) s.nextTokenAt = System.currentTimeMillis() + tokenMs(p);
            s.tokens--;
            riptide(p, s, manager);
            return true;
        }
        return false;
    }

    @Override
    public boolean onLeftClick(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s == null || s.dolphins.isEmpty()) return false;
        launchDolphins(p, s, manager);
        return true;
    }

    // =========================================================================
    // 앉기 + F 헤엄
    // =========================================================================

    private void startSwim(Player p, State s) {
        Swim sw = new Swim();
        sw.prevAllowFlight = p.getAllowFlight();
        s.swim = sw;
        p.setAllowFlight(true);
        p.setFlying(true);
        PlayerSpeed.set(p, "fish_swim", 1, SWIM_FLY_MULT.d(), false);   // 뒤 · 옆 · 위아래 (바닐라 비행) 도 헤엄 속도쯤으로
        sw.body = AbilityUtil.spawnClone(p);
        sw.body.setGravity(false);
        sw.body.setCollidable(false);
        sw.body.setPose(Pose.SWIMMING, true);
        p.hideEntity(plugin, sw.body);                           // 나에게는 분신 숨김 (1인칭 화면을 가리지 않게)
        for (Player o : plugin.getServer().getOnlinePlayers()) if (o != p) o.hidePlayer(plugin, p);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_SPLASH, 1.0f, 1.0f);
        p.getWorld().spawnParticle(Particle.SPLASH, p.getLocation().add(0, 1, 0), 30, 0.4, 0.5, 0.4, 0.1);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void tickSwim(Player p, State s) {
        Swim sw = s.swim;
        sw.ticks++;
        double h = heightAboveGround(p);
        if (h > SWIM_MAX_H.d()) {                                     // 20m 넘으면 헤엄이 풀려 떨어짐
            if (!sw.grounded) {
                sw.grounded = true;
                p.setFlying(false);
                p.setAllowFlight(false);
            }
        } else if (sw.grounded) {
            sw.grounded = false;
            p.setAllowFlight(true);
            p.setFlying(true);
        }
        p.setFallDistance(0);
        if (sw.body != null && sw.body.isValid()) {             // 분신이 나를 따라감 (시선 = 수영 기울기)
            Location l = p.getLocation();
            sw.body.teleport(l);
            sw.body.setRotation(l.getYaw(), l.getPitch());
            sw.body.setBodyYaw(l.getYaw());
            if (sw.body.getPose() != Pose.SWIMMING) sw.body.setPose(Pose.SWIMMING, true);
        }
        if (!sw.grounded) {
            if (!p.isFlying() && p.getAllowFlight()) p.setFlying(true);
            var in = p.getCurrentInput();
            if (in.isForward()) {                                 // 바라보는 방향으로 헤엄 (위아래 포함)
                Vector dir = p.getEyeLocation().getDirection().normalize();
                double sp = in.isSprint() || p.isSprinting() ? SWIM_SPRINT.d() : SWIM_SPEED.d();
                Vector v = dir.multiply(sp);
                if (h > SWIM_MAX_H.d() - 1 && v.getY() > 0) v.setY(0);
                p.setVelocity(v);
            }
            if (sw.ticks % 4 == 0) p.getWorld().spawnParticle(Particle.BUBBLE_POP, p.getLocation().add(0, 0.4, 0), 3, 0.3, 0.2, 0.3, 0.02);
        }
        if (sw.ticks >= SWIM_TICKS.i()) endSwim(p, s);
    }

    private static double heightAboveGround(Player p) {
        Location l = p.getLocation();
        RayTraceResult r = p.getWorld().rayTraceBlocks(l, new Vector(0, -1, 0), 64, FluidCollisionMode.ALWAYS, true);
        return r == null ? 999 : l.getY() - r.getHitPosition().getY();
    }

    private void endSwim(Player p, State s) {
        Swim sw = s.swim;
        if (sw == null) return;
        s.swim = null;
        if (p == null) {
            if (sw.body != null) sw.body.remove();
            return;
        }
        p.setFlying(false);
        p.setAllowFlight(sw.prevAllowFlight || p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR);
        if (sw.body != null) sw.body.remove();
        PlayerSpeed.clear(p, "fish_swim");
        for (Player o : plugin.getServer().getOnlinePlayers()) if (o != p) o.showPlayer(plugin, p);
        s.noFallUntil = System.currentTimeMillis() + NO_FALL_MS;
        plugin.getAbilityManager().setCooldown(p, Cool.AC, SWIM_COOLDOWN.d());
        plugin.getAbilityManager().showActionBar(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p) {
            State s = states.get(p.getUniqueId());
            if (s != null && event.getCause() == EntityDamageEvent.DamageCause.FALL
                    && (s.swim != null || System.currentTimeMillis() < s.noFallUntil)) event.setCancelled(true);
            return;
        }
        if (event.getEntity().getPersistentDataContainer().has(tagKey, PersistentDataType.BYTE)) event.setCancelled(true);
    }

    // =========================================================================
    // 달리기 + F 급류
    // =========================================================================

    private void riptide(Player p, State s, AbilityManager manager) {
        Vector dir = p.getEyeLocation().getDirection().normalize();
        Vector v = dir.multiply(RIPTIDE_SPEED.d());
        if (p.isOnGround() && v.getY() < 0.4) v.setY(Math.max(v.getY(), 0.4));
        p.setVelocity(v);
        p.startRiptideAttack(RIPTIDE_TICKS.i(), (float) (StatBridge.getAttackDamage(p) * RIPTIDE_RATIO.d()), new ItemStack(Material.TRIDENT));
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_3, 1.0f, 1.0f);
        s.noFallUntil = System.currentTimeMillis() + NO_FALL_MS;
        s.riptideUntil = System.currentTimeMillis() + RIPTIDE_TICKS.i() * 50L + 100;
        manager.showActionBar(p);
    }

    private long tokenMs(Player p) {
        double haste = Math.min(90, Math.max(0, StatBridge.getSkillHaste(p)));
        return (long) (RIPTIDE_TOKEN_SECONDS.d() * 1000 * (1 - haste / 100.0));
    }

    private void refill(Player p, State s) {
        long now = System.currentTimeMillis();
        while (s.tokens < RIPTIDE_TOKENS.i() && now >= s.nextTokenAt) {
            s.tokens++;
            if (s.tokens < RIPTIDE_TOKENS.i()) s.nextTokenAt += tokenMs(p);
        }
    }

    // =========================================================================
    // 우클릭 + F 돌고래
    // =========================================================================

    /** 다중 발사 = 돌고래 +1 마리 */
    private static int maxDolphins(Player p) {
        return MAX_DOLPHINS.i() + (AbilityUtil.multishot(p) ? 1 : 0);
    }

    private void summonDolphin(Player p, State s, AbilityManager manager) {
        if (s.dolphins.isEmpty() && !manager.isReady(p, Cool.AB)) {
            manager.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        s.dolphins.removeIf(d -> !d.isValid());
        if (s.dolphins.size() >= maxDolphins(p)) {
            manager.flashError(p, "돌고래는 " + maxDolphins(p) + "마리까지 — 좌클릭으로 날리기");
            return;
        }
        Location at = p.getLocation().clone();
        float yaw = at.getYaw(), pitch = at.getPitch();
        Dolphin d = p.getWorld().spawn(at.clone().add(0, DOLPHIN_UP, 0), Dolphin.class, e -> {
            e.getPersistentDataContainer().set(tagKey, PersistentDataType.BYTE, (byte) 1);
            e.setAI(false);
            e.setGravity(false);
            e.setInvulnerable(true);
            e.setSilent(true);
            e.setPersistent(false);
            e.setCollidable(false);
            e.setRemoveWhenFarAway(false);
            e.setRotation(yaw, pitch);
            e.setBodyYaw(yaw);
        });
        if (s.dolphins.isEmpty()) s.dolphinsUntil = System.currentTimeMillis() + DOLPHIN_LIFE_MS.l();
        s.dolphins.add(d);
        p.getWorld().playSound(at, Sound.ENTITY_PLAYER_SPLASH, 1.0f, 1.1f);
        p.getWorld().spawnParticle(Particle.SPLASH, at.clone().add(0, 0.8, 0), 25, 0.4, 0.3, 0.4, 0.1);
        manager.showActionBar(p);
    }

    private void launchDolphins(Player p, State s, AbilityManager manager) {
        for (Dolphin d : s.dolphins) {
            if (!d.isValid()) continue;
            Fly f = new Fly();
            f.d = d;
            Location l = d.getLocation();
            f.dir = l.getDirection().normalize();
            f.range = DOLPHIN_RANGE.d() + DOLPHIN_RANGE_PER_AP.d() * StatBridge.getMagic(p);
            s.flying.add(f);
            d.getWorld().playSound(l, Sound.ENTITY_PLAYER_SPLASH_HIGH_SPEED, 1.0f, 1.0f);
        }
        s.dolphins.clear();
        manager.setCooldown(p, Cool.AB, DOLPHIN_COOLDOWN.d());
        manager.showActionBar(p);
    }

    private void tickFlying(Player p, State s) {
        Iterator<Fly> it = s.flying.iterator();
        while (it.hasNext()) {
            Fly f = it.next();
            Dolphin d = f.d;
            if (!d.isValid()) {
                it.remove();
                continue;
            }
            World w = d.getWorld();
            Location l = d.getLocation();
            RayTraceResult wall = w.rayTraceBlocks(l.clone().add(0, 0.3, 0), f.dir, DOLPHIN_SPEED.d(), FluidCollisionMode.NEVER, true);
            Location next = l.clone().add(f.dir.clone().multiply(DOLPHIN_SPEED.d()));
            d.teleport(next);
            f.travelled += DOLPHIN_SPEED.d();
            boolean hitSomething = false;
            for (Entity e : w.getNearbyEntities(next.clone().add(0, 0.3, 0), 1.2, 1.2, 1.2)) {
                if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(p, le) || e.getPersistentDataContainer().has(tagKey, PersistentDataType.BYTE)) continue;
                if (!d.getBoundingBox().clone().expand(0.3).overlaps(le.getBoundingBox()) || f.hit.contains(le.getUniqueId())) continue;
                f.hit.add(le.getUniqueId());
                le.setNoDamageTicks(0);
                try (var look = DamageLook.special(p, false)) {
                    AbilityUtil.abilityDamage(le, StatBridge.getAttackDamage(p) * DOLPHIN_RATIO.d(), p);
                }
                hitSomething = true;
            }
            if (hitSomething || wall != null || f.travelled >= f.range) {
                w.spawnParticle(Particle.SPLASH, d.getLocation().add(0, 0.5, 0), 30, 0.4, 0.4, 0.4, 0.2);
                w.spawnParticle(Particle.BUBBLE_POP, d.getLocation().add(0, 0.5, 0), 15, 0.3, 0.3, 0.3, 0.05);
                w.playSound(d.getLocation(), Sound.ENTITY_GENERIC_SPLASH, 1.0f, hitSomething ? 0.8f : 1.1f);
                d.remove();
                it.remove();
            } else if (f.travelled % 3 < DOLPHIN_SPEED.d()) {
                w.spawnParticle(Particle.SPLASH, d.getLocation().add(0, 0.4, 0), 4, 0.2, 0.2, 0.2, 0.05);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDolphinTarget(EntityTargetEvent event) {
        if (event.getEntity().getPersistentDataContainer().has(tagKey, PersistentDataType.BYTE)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDolphinInteract(PlayerInteractEntityEvent event) {
        if (event.getRightClicked().getPersistentDataContainer().has(tagKey, PersistentDataType.BYTE)) event.setCancelled(true);
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    private void tickAll() {
        long now = System.currentTimeMillis();
        AbilityManager m = plugin.getAbilityManager();
        for (Map.Entry<UUID, State> en : new HashMap<>(states).entrySet()) {
            Player p = plugin.getServer().getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null) continue;
            if (p.isDead() || m.getAbility(p) != this) {
                stopActive(p, s);
                continue;
            }
            refill(p, s);
            if (s.swim != null) tickSwim(p, s);
            if (!s.dolphins.isEmpty()) {
                for (Dolphin d : s.dolphins) if (d.isValid()) d.setRemainingAir(d.getMaximumAir());
                if (now >= s.dolphinsUntil) {                      // 30초가 지나면 사라짐 → 쿨타임
                    for (Dolphin d : s.dolphins) {
                        if (!d.isValid()) continue;
                        d.getWorld().spawnParticle(Particle.POOF, d.getLocation().add(0, 0.5, 0), 10, 0.3, 0.3, 0.3, 0.02);
                        d.remove();
                    }
                    s.dolphins.clear();
                    m.setCooldown(p, Cool.AB, DOLPHIN_COOLDOWN.d());
                }
            }
            if (!s.flying.isEmpty()) tickFlying(p, s);
            if (s.swim != null || !s.dolphins.isEmpty() || s.tokens < RIPTIDE_TOKENS.i()) m.showActionBar(p);
        }
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        long now = System.currentTimeMillis();
        List<Component> parts = new ArrayList<>();
        if (s != null && s.swim != null) {
            double left = (SWIM_TICKS.i() - s.swim.ticks) / 20.0;
            parts.add(Component.text("헤엄 " + Cool.format(left) + "s" + (s.swim.grounded ? " (20m 넘음)" : ""), NamedTextColor.AQUA));
        } else if (manager.get(player, Cool.AC) > 0) {
            parts.add(Component.text("헤엄 " + Cool.format(manager.get(player, Cool.AC)) + "s", NamedTextColor.GRAY));
        }
        if (s != null && s.tokens < RIPTIDE_TOKENS.i()) {
            String dots = "●".repeat(s.tokens) + "○".repeat(RIPTIDE_TOKENS.i() - s.tokens);
            parts.add(Component.text("급류 " + dots + " (" + Cool.format(Math.max(0, (s.nextTokenAt - now) / 1000.0)) + "s)",
                    s.tokens > 0 ? NamedTextColor.WHITE : NamedTextColor.GRAY));
        }
        if (s != null && !s.dolphins.isEmpty()) {
            parts.add(Component.text("돌고래 " + s.dolphins.size() + "/" + maxDolphins(player) + " (" + Cool.format(Math.max(0, (s.dolphinsUntil - now) / 1000.0))
                    + "s) 좌클릭 - 날리기", NamedTextColor.AQUA));
        } else if (manager.get(player, Cool.AB) > 0) {
            parts.add(Component.text("돌고래 " + Cool.format(manager.get(player, Cool.AB)) + "s", NamedTextColor.GRAY));
        }
        if (parts.isEmpty()) return null;
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        Component bar = parts.get(0);
        for (int i = 1; i < parts.size(); i++) bar = bar.append(sep).append(parts.get(i));
        return bar;
    }

    // =========================================================================
    // 초기화 · 퇴장
    // =========================================================================

    private void stopActive(Player p, State s) {
        if (s.swim != null) {
            if (p != null) endSwim(p, s);
            else s.swim = null;
        }
        for (Dolphin d : s.dolphins) d.remove();
        s.dolphins.clear();
        for (Fly f : s.flying) f.d.remove();
        s.flying.clear();
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s != null) stopActive(plugin.getServer().getPlayer(uuid), s);
    }

    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s != null) stopActive(plugin.getServer().getPlayer(uuid), s);
    }

    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.tokens < RIPTIDE_TOKENS.i()) s.nextTokenAt += offlineMs;
    }

    @EventHandler
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent event) {
        Player joined = event.getPlayer();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            if (en.getValue().swim == null) continue;
            Player h = plugin.getServer().getPlayer(en.getKey());
            if (h != null && h != joined) joined.hidePlayer(plugin, h);
        }
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) stopActive(plugin.getServer().getPlayer(en.getKey()), en.getValue());
    }
}
