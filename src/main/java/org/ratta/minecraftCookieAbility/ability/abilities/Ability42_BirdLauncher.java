package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Parrot;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 42번 - 새날리기
 *   [Ctrl(앉기) + F] 앵무새를 바라보는 방향으로 날림. 내 이동 속도와 같은 속도로 일직선으로 날아감 (최대 100m).
 *       지형이나 엔티티에 부딪치면 폭발 → 반경 1.5m 안의 적에게 공격력 35% 피해. 쿨타임 cool_ab 4초
 *   새 폭발로 적을 4번 맞추면 다음 [Ctrl + F] 가 "격앙"으로 바뀜 :
 *       10초 동안 근접 공격(좌클릭·휩쓸기) 피해 +40%. 쓰고 나면 다시 새날리기로 돌아옴.
 */
public class Ability42_BirdLauncher implements Ability, Listener {

    // ===== 수치 설정 =====
    private static final double COOLDOWN = 4.0;             // cool_ab
    private static final double MAX_DISTANCE = 100.0;
    private static final double EXPLODE_RADIUS = 1.5;
    private static final double EXPLODE_RATIO = 0.35;       // 공격력 35%
    private static final double HIT_RADIUS = 0.4;           // 새 몸통 충돌 판정
    private static final double SPEED_PER_ATTRIBUTE = 2.16; // 이동속도 속성 0.1 ≈ 걷기 0.216 블록/틱
    private static final double SPRINT_MULT = 1.3;
    private static final int HITS_TO_BUFF = 4;
    private static final long BUFF_MS = 10000;               // 10초
    private static final double MELEE_BONUS = 0.4;           // 근접 피해 +40%

    private static final class State {
        int hits;
        long buffUntil;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final Set<UUID> birds = new HashSet<>();

    public Ability42_BirdLauncher(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 42;
    }

    @Override
    public String name() {
        return "새날리기";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // Ctrl + F
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isCtrl(player)) return false;
        State s = state(player);
        if (s.hits >= HITS_TO_BUFF) {               // 격앙
            s.hits = 0;
            s.buffUntil = System.currentTimeMillis() + BUFF_MS;
            player.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, player.getLocation().add(0, 2.1, 0), 4, 0.3, 0.1, 0.3, 0);
            manager.showActionBar(player);
            return true;
        }
        if (!manager.isReady(player, Cool.AB)) return true;
        manager.setCooldown(player, Cool.AB, COOLDOWN);
        launch(player);
        return true;
    }

    // =========================================================================
    // 앵무새
    // =========================================================================

    private void launch(Player p) {
        World world = p.getWorld();
        Vector dir = p.getEyeLocation().getDirection().normalize();
        Location start = p.getEyeLocation().add(dir.clone().multiply(0.8)).subtract(0, 0.3, 0);
        start.setDirection(dir);
        Parrot.Variant[] variants = Parrot.Variant.values();
        Parrot bird = world.spawn(start, Parrot.class, b -> {
            b.setAI(false);
            b.setGravity(false);
            b.setInvulnerable(true);
            b.setSilent(true);
            b.setPersistent(false);
            b.setCollidable(false);
            b.setVariant(variants[ThreadLocalRandom.current().nextInt(variants.length)]);
        });
        birds.add(bird.getUniqueId());
        UUID ownerId = p.getUniqueId();

        new BukkitRunnable() {
            private final Vector pos = start.toVector();
            private double travelled = 0;

            @Override
            public void run() {
                Player owner = plugin.getServer().getPlayer(ownerId);
                if (owner == null || !bird.isValid() || !owner.getWorld().equals(world)) {
                    finish(null);
                    return;
                }
                double step = speed(owner);
                // 지형·엔티티 충돌
                RayTraceResult hit = world.rayTrace(pos.toLocation(world), dir, step, FluidCollisionMode.NEVER, true, HIT_RADIUS,
                        e -> e instanceof LivingEntity le && e != owner && e != bird && !birds.contains(e.getUniqueId())
                                && !le.isDead() && !(e instanceof Mannequin));
                if (hit != null) {
                    finish(hit.getHitPosition().toLocation(world));
                    return;
                }
                pos.add(dir.clone().multiply(step));
                travelled += step;
                if (travelled >= MAX_DISTANCE) {
                    finish(pos.toLocation(world));
                    return;
                }
                Location at = pos.toLocation(world);
                at.setDirection(dir);
                bird.teleport(at);
                bird.setVelocity(dir.clone().multiply(0.01));   // 날갯짓 모양 유지용
            }

            private void finish(Location explodeAt) {
                cancel();
                birds.remove(bird.getUniqueId());
                if (bird.isValid()) bird.remove();
                Player owner = plugin.getServer().getPlayer(ownerId);
                if (explodeAt != null && owner != null) explode(owner, explodeAt);
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** 내 이동 속도 (블록/틱) — 걷기 기준, 달리는 중이면 달리기 속도 */
    private static double speed(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MOVEMENT_SPEED);
        double base = (a == null ? 0.1 : a.getValue()) * SPEED_PER_ATTRIBUTE;
        if (p.isSprinting()) base *= SPRINT_MULT;
        return Math.max(0.05, base);
    }

    private void explode(Player owner, Location at) {
        World world = at.getWorld();
        world.spawnParticle(Particle.EXPLOSION, at, 1);
        world.spawnParticle(Particle.CLOUD, at, 10, 0.3, 0.3, 0.3, 0.05);
        double damage = StatBridge.getAttackDamage(owner) * EXPLODE_RATIO;
        boolean any = false;
        for (LivingEntity e : world.getNearbyLivingEntities(at, EXPLODE_RADIUS + 1)) {
            if (e == owner || e.isDead() || e instanceof Mannequin || birds.contains(e.getUniqueId())) continue;
            if (AbilityUtil.distanceToBody(at.toVector(), e) > EXPLODE_RADIUS) continue;
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, damage, owner);
            any = true;
        }
        if (any && owns(owner)) {
            State s = state(owner);
            if (s.hits < HITS_TO_BUFF) s.hits++;
            plugin.getAbilityManager().showActionBar(owner);
        }
    }

    // =========================================================================
    // 격앙 : 근접 피해 +40%
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMelee(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p) || event.getEntity() == p) return;
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause != EntityDamageEvent.DamageCause.ENTITY_ATTACK && cause != EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) return;
        if (AbilityUtil.isDealingAbilityDamage()) return;
        State s = states.get(p.getUniqueId());
        if (s == null || s.buffUntil < System.currentTimeMillis() || !owns(p)) return;
        event.setDamage(event.getDamage() * (1 + MELEE_BONUS));
    }

    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s != null && (s.hits > 0 || s.buffUntil > System.currentTimeMillis())) manager.showActionBar(player);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        double ab = manager.get(player, Cool.AB);
        StringBuilder text = new StringBuilder();
        long now = System.currentTimeMillis();
        if (s != null && s.buffUntil > now) {
            text.append("격앙 ").append(Cool.format((s.buffUntil - now) / 1000.0)).append("s");
        }
        if (s != null && s.hits >= HITS_TO_BUFF) {
            text.append(text.isEmpty() ? "" : "  |  ").append("격앙 준비! Ctrl + F");
        } else {
            if (s != null && s.hits > 0) text.append(text.isEmpty() ? "" : "  |  ").append("새 ").append(s.hits).append("/").append(HITS_TO_BUFF);
            if (ab > 0) text.append(text.isEmpty() ? "" : "  |  ").append("쿨타임 ").append(Cool.format(ab)).append("s");
        }
        if (text.isEmpty()) return null;
        boolean ready = s != null && s.hits >= HITS_TO_BUFF;
        return Component.text(text.toString(), ready ? NamedTextColor.GOLD : NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        states.remove(uuid);
    }
}
