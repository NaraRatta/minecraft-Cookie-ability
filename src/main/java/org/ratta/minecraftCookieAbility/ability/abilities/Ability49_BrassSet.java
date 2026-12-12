package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 49번 - 바상표 세트 ("공격력" = 순수 공격력 : 무기 공격력은 빼고 계산)
 *   패시브1 : 무기를 들어도 평타 공격력이 오르지 않음. 두 번째 평타마다 (3초 안에 이어서) 피해 +20%.
 *   패시브2 : 7초마다 한 번, 주는 피해 +50% → 1초 뒤 같은 대상에게 공격력 100% 한 번 더.
 *   패시브3 : 맞을 때마다 투지 +10 (최대 100). 4초 동안 안 맞으면 초당 2 감소. 투지가 있으면 액션바에 표시.
 *   [Q] 강펀치 (쿨타임 15초, cool_ab) : 투지 × 공격력 30% 피해, 앞쪽 사다리꼴 (시작 폭 3m → 8m 지점 폭 6m).
 *       투지를 모두 쓰고, 쓴 투지의 50% 만큼 흡수 4초.
 *   [달리면서 Q] (쿨타임 12초, cool_ac) : 내 앞뒤 7m (총 14m), 폭 4m 안의 엔티티를 내 앞으로 끌어옴.
 *       앞뒤 모두에 엔티티가 있었으면 끌어온 모두에게 공격력 150%.
 *   [앉기 + Q, Q] (0.5초 안에 두 번, 쿨타임 500초, cool_ps) : 3m 안 엔티티에게 빠르게 붙어 납치 →
 *       함께 포물선으로 15m 날아가 땅에 닿으면 공격력 200%.
 *   ※ Q 는 손에 아이템이 있어야 신호가 옴 (빈손이면 마인크래프트가 버리기 신호를 보내지 않음)
 */
public class Ability49_BrassSet implements Ability, Listener {

    // ===== 패시브 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COMBO_WINDOW_MS = Patch.ofInt(49, "passive", "combo_window_ms", 3000, "COMBO_WINDOW_MS");
    private static final Patch.Val SECOND_HIT_BONUS = Patch.of(49, "passive", "second_hit_bonus", 0.2, "SECOND_HIT_BONUS");
    private static final Patch.Val EMPOWER_INTERVAL_MS = Patch.ofInt(49, "passive", "empower_interval_ms", 7000, "EMPOWER_INTERVAL_MS");
    private static final Patch.Val EMPOWER_BONUS = Patch.of(49, "passive", "empower_bonus", 0.5, "EMPOWER_BONUS");
    private static final Patch.Val FOLLOWUP_TICKS = Patch.ofInt(49, "passive", "followup_ticks", 20, "FOLLOWUP_TICKS");
    private static final Patch.Val FOLLOWUP_RATIO = Patch.of(49, "passive", "followup_ratio", 1.0, "FOLLOWUP_RATIO");
    private static final Patch.Val GRIT_PER_HIT = Patch.of(49, "passive", "grit_per_hit", 10, "GRIT_PER_HIT");
    private static final Patch.Val GRIT_MAX = Patch.of(49, "passive", "grit_max", 100, "GRIT_MAX");
    private static final Patch.Val GRIT_IDLE_MS = Patch.ofInt(49, "passive", "grit_idle_ms", 4000, "GRIT_IDLE_MS");
    private static final Patch.Val GRIT_DECAY_PER_SEC = Patch.of(49, "passive", "grit_decay_per_sec", 2, "GRIT_DECAY_PER_SEC");
    private static final Patch.Val PUNCH_COOLDOWN = Patch.of(49, "Q punch", "punch_cooldown", 15, "PUNCH_COOLDOWN");
    private static final Patch.Val PUNCH_RATIO_PER_GRIT = Patch.of(49, "Q punch", "punch_ratio_per_grit", 0.3, "PUNCH_RATIO_PER_GRIT");
    private static final Patch.Val PUNCH_LENGTH = Patch.of(49, "Q punch", "punch_length", 8, "PUNCH_LENGTH");
    private static final Patch.Val PUNCH_NEAR_WIDTH = Patch.of(49, "Q punch", "punch_near_width", 3, "PUNCH_NEAR_WIDTH");
    private static final Patch.Val PUNCH_FAR_WIDTH = Patch.of(49, "Q punch", "punch_far_width", 6, "PUNCH_FAR_WIDTH");
    private static final Patch.Val PUNCH_SHIELD_RATIO = Patch.of(49, "Q punch", "punch_shield_ratio", 0.5, "PUNCH_SHIELD_RATIO");
    private static final Patch.Val PUNCH_SHIELD_TICKS = Patch.ofInt(49, "Q punch", "punch_shield_ticks", 80, "PUNCH_SHIELD_TICKS");
    private static final Patch.Val PULL_COOLDOWN = Patch.of(49, "sprint Q pull", "pull_cooldown", 12, "PULL_COOLDOWN");
    private static final Patch.Val PULL_RATIO = Patch.of(49, "sprint Q pull", "pull_ratio", 1.5, "PULL_RATIO");
    private static final Patch.Val PULL_LENGTH = Patch.of(49, "sprint Q pull", "pull_length", 7, "PULL_LENGTH");
    private static final Patch.Val PULL_WIDTH = Patch.of(49, "sprint Q pull", "pull_width", 4, "PULL_WIDTH");
    private static final Patch.Val PULL_TO = Patch.of(49, "sprint Q pull", "pull_to", 1.5, "내 앞 이 거리로 끌어옴");
    private static final Patch.Val KIDNAP_COOLDOWN = Patch.of(49, "sit Q Q kidnap", "kidnap_cooldown", 500, "KIDNAP_COOLDOWN");
    private static final Patch.Val KIDNAP_RATIO = Patch.of(49, "sit Q Q kidnap", "kidnap_ratio", 2.0, "KIDNAP_RATIO");
    private static final Patch.Val KIDNAP_GRAB_RANGE = Patch.of(49, "sit Q Q kidnap", "kidnap_grab_range", 3, "KIDNAP_GRAB_RANGE");
    private static final Patch.Val KIDNAP_DISTANCE = Patch.of(49, "sit Q Q kidnap", "kidnap_distance", 15, "KIDNAP_DISTANCE");
    private static final Patch.Val KIDNAP_PEAK = Patch.of(49, "sit Q Q kidnap", "kidnap_peak", 5, "포물선 최고 높이 (임의)");
    private static final Patch.Val KIDNAP_TICKS = Patch.ofInt(49, "sit Q Q kidnap", "kidnap_ticks", 24, "1.2초 (임의)");
    private static final Patch.Val DOUBLE_Q_MS = Patch.ofInt(49, "sit Q Q kidnap", "double_q_ms", 500, "DOUBLE_Q_MS");
    // ===== 여기까지 =====
    // ===== 강펀치 =====
    // ===== 끌어오기 =====
    private static final int PULL_TICKS = 6;                // 끌려오는 시간 0.3초 (임의)
    // ===== 납치 =====
    private static final long GUI_DROP_WINDOW_MS = 100;

    private static final Particle.DustOptions BRASS = new Particle.DustOptions(Color.fromRGB(0xD8A93B), 1.1f);
    private static final Particle.DustOptions GRIT_RED = new Particle.DustOptions(Color.fromRGB(0xE0482E), 1.0f);

    private static final class State {
        int comboCount;
        long lastHitAt;
        long empowerReadyAt;
        double grit;
        long lastHurtAt;
        long sneakQAt;
        BukkitTask pendingPunch;
        boolean kidnapping;
        BukkitTask shieldTask;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey shieldKey;
    private final Map<UUID, State> states = new HashMap<>();
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();
    private boolean dealingFollowup = false;

    public Ability49_BrassSet(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.shieldKey = new NamespacedKey(plugin, "brass_shield");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 49;
    }

    @Override
    public String name() {
        return "바상표 세트";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private static double attack(Player p) {
        return StatBridge.getPureAttack(p);
    }

    // =========================================================================
    // 패시브 1·2 : 내가 주는 피해
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDealDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p) || !owns(p) || dealingFollowup) return;
        if (!(event.getEntity() instanceof LivingEntity target) || target == p) return;
        State s = state(p);
        long now = System.currentTimeMillis();
        double damage = event.getDamage();

        // 패시브1 : 평타는 무기 공격력을 빼고 계산 + 두 번째 평타마다 +20%
        boolean melee = event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK && !AbilityUtil.isDealingAbilityDamage();
        if (melee) {
            double full = StatBridge.getAttackDamage(p);
            if (full > 0) damage *= Math.min(1.0, attack(p) / full);
            s.comboCount = now - s.lastHitAt <= COMBO_WINDOW_MS.l() ? s.comboCount + 1 : 1;
            s.lastHitAt = now;
            if (s.comboCount % 2 == 0) damage *= 1 + SECOND_HIT_BONUS.d();
        }

        // 패시브2 : 7초마다 한 번 +50%, 1초 뒤 한 번 더
        if (now >= s.empowerReadyAt) {
            s.empowerReadyAt = now + EMPOWER_INTERVAL_MS.l();
            damage *= 1 + EMPOWER_BONUS.d();
            target.getWorld().spawnParticle(Particle.DUST, target.getLocation().add(0, target.getHeight() / 2, 0), 12, 0.3, 0.4, 0.3, 0, BRASS);
            UUID uuid = p.getUniqueId();
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || !target.isValid() || target.isDead()) return;
                dealingFollowup = true;
                try {
                    target.setNoDamageTicks(0);
                    AbilityUtil.abilityDamage(target, attack(q) * FOLLOWUP_RATIO.d(), q);
                } finally {
                    dealingFollowup = false;
                }
                target.getWorld().spawnParticle(Particle.CRIT, target.getLocation().add(0, target.getHeight() / 2, 0), 12, 0.3, 0.4, 0.3, 0.2);
                target.getWorld().playSound(target.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.8f, 0.8f);
            }, FOLLOWUP_TICKS.l());
        }
        event.setDamage(damage);
    }

    // =========================================================================
    // 패시브 3 : 투지
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || !owns(p)) return;
        if (event.getFinalDamage() <= 0) return;
        State s = state(p);
        s.grit = Math.min(GRIT_MAX.d(), s.grit + GRIT_PER_HIT.d());
        s.lastHurtAt = System.currentTimeMillis();
        plugin.getAbilityManager().showActionBar(p);
    }

    // =========================================================================
    // Q
    // =========================================================================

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

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        event.setCancelled(true);                           // Q 로는 버릴 수 없음
        State s = state(p);
        if (s.kidnapping) return;
        AbilityManager manager = plugin.getAbilityManager();
        long now = System.currentTimeMillis();

        if (p.isSneaking()) {
            // 앉기 + Q, Q (0.5초 안) = 납치. 한 번만 누르고 끝나면 강펀치
            if (s.pendingPunch != null && now - s.sneakQAt <= DOUBLE_Q_MS.l()) {
                s.pendingPunch.cancel();
                s.pendingPunch = null;
                kidnap(p, s, manager);
                return;
            }
            s.sneakQAt = now;
            UUID uuid = p.getUniqueId();
            s.pendingPunch = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                s.pendingPunch = null;
                Player q = plugin.getServer().getPlayer(uuid);
                if (q != null && owns(q)) punch(q, s, manager);
            }, DOUBLE_Q_MS.l() / 50 + 1);
            return;
        }
        if (p.isSprinting()) {
            pull(p, manager);
            return;
        }
        punch(p, s, manager);
    }

    // =========================================================================
    // 강펀치 : 사다리꼴
    // =========================================================================

    private void punch(Player p, State s, AbilityManager manager) {
        if (!manager.isReady(p, Cool.AB)) return;
        if (s.grit < 1) {
            manager.flashError(p, "투지가 없습니다");
            return;
        }
        manager.setCooldown(p, Cool.AB, PUNCH_COOLDOWN.d());
        double used = Math.floor(s.grit);
        s.grit = 0;
        double damage = used * attack(p) * PUNCH_RATIO_PER_GRIT.d();
        World w = p.getWorld();
        Vector f = AbilityUtil.horizontalForward(p), r = new Vector(-f.getZ(), 0, f.getX());
        Location origin = p.getLocation();
        for (LivingEntity e : w.getNearbyLivingEntities(origin.clone().add(f.clone().multiply(PUNCH_LENGTH.d() / 2)), PUNCH_LENGTH.d() / 2 + PUNCH_FAR_WIDTH.d(), 3, PUNCH_LENGTH.d() / 2 + PUNCH_FAR_WIDTH.d())) {
            if (!AbilityUtil.canHit(p, e)) continue;
            Vector rel = e.getLocation().toVector().subtract(origin.toVector());
            double along = rel.dot(f), across = Math.abs(rel.dot(r));
            if (along < 0 || along > PUNCH_LENGTH.d() || rel.getY() < -1.5 || rel.getY() > 3) continue;
            double half = halfWidthAt(along) + e.getWidth() / 2;
            if (across > half) continue;
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, damage, p);
            Cc.push(e, Cc.Type.KNOCKBACK, f.clone().multiply(0.6).setY(0.25));
        }
        giveShield(p, s, used * PUNCH_SHIELD_RATIO.d());
        drawTrapezoid(p, origin, f, r);
        p.swingMainHand();
        w.playSound(origin, Sound.ENTITY_IRON_GOLEM_ATTACK, 1.0f, 0.7f);
        w.playSound(origin, Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.6f);
    }

    private static double halfWidthAt(double along) {
        double t = Math.max(0, Math.min(1, along / PUNCH_LENGTH.d()));
        return (PUNCH_NEAR_WIDTH.d() + (PUNCH_FAR_WIDTH.d() - PUNCH_NEAR_WIDTH.d()) * t) / 2;
    }

    private static void drawTrapezoid(Player p, Location origin, Vector f, Vector r) {
        World w = p.getWorld();
        Vector o = origin.toVector().add(new Vector(0, 0.2, 0));
        for (double a = 0; a <= PUNCH_LENGTH.d(); a += 0.4) {
            double half = halfWidthAt(a);
            for (double side : new double[]{-half, half}) {
                Vector q = o.clone().add(f.clone().multiply(a)).add(r.clone().multiply(side));
                w.spawnParticle(Particle.DUST, q.getX(), q.getY(), q.getZ(), 1, 0, 0, 0, 0, BRASS);
            }
            if (Math.abs(a % 2.0) < 0.2) {
                Vector c = o.clone().add(f.clone().multiply(a)).add(new Vector(0, 0.8, 0));
                w.spawnParticle(Particle.SWEEP_ATTACK, c.getX(), c.getY(), c.getZ(), 1, half * 0.5, 0.1, 0, 0);
            }
        }
        for (double b = -PUNCH_FAR_WIDTH.d() / 2; b <= PUNCH_FAR_WIDTH.d() / 2; b += 0.4) {
            Vector q = o.clone().add(f.clone().multiply(PUNCH_LENGTH.d())).add(r.clone().multiply(b));
            w.spawnParticle(Particle.DUST, q.getX(), q.getY(), q.getZ(), 1, 0, 0, 0, 0, BRASS);
        }
    }

    /** 흡수 (4초 뒤 남은 흡수도 사라짐) */
    private void giveShield(Player p, State s, double amount) {
        if (amount <= 0) return;
        AttributeInstance max = p.getAttribute(Attribute.MAX_ABSORPTION);
        if (max != null) {
            for (AttributeModifier mod : new ArrayList<>(max.getModifiers())) {
                if (mod.getKey().equals(shieldKey)) max.removeModifier(mod);
            }
            max.addModifier(new AttributeModifier(shieldKey, amount, AttributeModifier.Operation.ADD_NUMBER));
        }
        p.setAbsorptionAmount(Math.max(p.getAbsorptionAmount(), amount));
        if (s.shieldTask != null) s.shieldTask.cancel();
        UUID uuid = p.getUniqueId();
        s.shieldTask = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            s.shieldTask = null;
            Player q = plugin.getServer().getPlayer(uuid);
            if (q != null) removeShield(q);
        }, PUNCH_SHIELD_TICKS.i());
    }

    private void removeShield(Player p) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_ABSORPTION);
        if (max == null) return;
        boolean had = false;
        for (AttributeModifier mod : new ArrayList<>(max.getModifiers())) {
            if (mod.getKey().equals(shieldKey)) {
                max.removeModifier(mod);
                had = true;
            }
        }
        if (had) p.setAbsorptionAmount(Math.min(p.getAbsorptionAmount(), max.getValue()));
    }

    // =========================================================================
    // 달리면서 Q : 앞뒤 7m 끌어오기
    // =========================================================================

    private void pull(Player p, AbilityManager manager) {
        if (!manager.isReady(p, Cool.AC)) return;
        World w = p.getWorld();
        Vector f = AbilityUtil.horizontalForward(p), r = new Vector(-f.getZ(), 0, f.getX());
        Location origin = p.getLocation();
        List<LivingEntity> caught = new ArrayList<>();
        boolean front = false, back = false;
        for (LivingEntity e : w.getNearbyLivingEntities(origin, PULL_LENGTH.d() + 1, 3, PULL_LENGTH.d() + 1)) {
            if (!AbilityUtil.canHit(p, e)) continue;
            Vector rel = e.getLocation().toVector().subtract(origin.toVector());
            double along = rel.dot(f), across = Math.abs(rel.dot(r));
            if (Math.abs(along) > PULL_LENGTH.d() || across > PULL_WIDTH.d() / 2 + e.getWidth() / 2) continue;
            if (rel.getY() < -2 || rel.getY() > 3) continue;
            caught.add(e);
            if (along >= 0) front = true;
            else back = true;
        }
        manager.setCooldown(p, Cool.AC, PULL_COOLDOWN.d());
        Location dest = origin.clone().add(f.clone().multiply(PULL_TO.d()));
        boolean damage = front && back;
        double amount = attack(p) * PULL_RATIO.d();
        for (LivingEntity e : caught) {
            dragTo(e, dest);
            if (damage) {
                e.setNoDamageTicks(0);
                AbilityUtil.abilityDamage(e, amount, p);
            }
        }
        // 앞뒤 14m 띠 이펙트
        for (double a = -PULL_LENGTH.d(); a <= PULL_LENGTH.d(); a += 0.5) {
            for (double side : new double[]{-PULL_WIDTH.d() / 2, PULL_WIDTH.d() / 2}) {
                Vector q = origin.toVector().add(f.clone().multiply(a)).add(r.clone().multiply(side)).add(new Vector(0, 0.2, 0));
                w.spawnParticle(Particle.DUST, q.getX(), q.getY(), q.getZ(), 1, 0, 0, 0, 0, damage ? GRIT_RED : BRASS);
            }
        }
        w.playSound(origin, Sound.ITEM_TRIDENT_RETURN, 1.0f, 0.7f);
        if (damage) w.playSound(origin, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 0.8f);
    }

    /** 0.3초 동안 목표 지점으로 끌려옴 */
    private void dragTo(LivingEntity e, Location dest) {
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                if (!e.isValid() || e.isDead() || t++ >= PULL_TICKS) {
                    cancel();
                    return;
                }
                Vector to = dest.toVector().subtract(e.getLocation().toVector());
                double left = PULL_TICKS - t + 1;
                Vector v = to.multiply(1.0 / left);
                v.setY(Math.max(v.getY(), 0.05));
                Cc.push(e, Cc.Type.KIDNAP, v);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // =========================================================================
    // 앉기 + Q, Q : 납치
    // =========================================================================

    private void kidnap(Player p, State s, AbilityManager manager) {
        if (!manager.isReady(p, Cool.PS)) {
            manager.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        LivingEntity target = pickTarget(p);
        if (target == null) {
            manager.flashError(p, "3m 안에 대상이 없습니다");
            return;
        }
        manager.setCooldown(p, Cool.PS, KIDNAP_COOLDOWN.d());
        s.kidnapping = true;
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_EVOKER_PREPARE_ATTACK, 1.0f, 1.4f);
        UUID uuid = p.getUniqueId();
        new BukkitRunnable() {
            private int t = 0;
            private int phase = 0;              // 0 = 다가가기, 1 = 날아가기
            private Vector start, dir;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || !target.isValid() || target.isDead()) {
                    s.kidnapping = false;
                    cancel();
                    return;
                }
                t++;
                q.setFallDistance(0);
                if (phase == 0) {
                    Vector to = target.getLocation().toVector().subtract(q.getLocation().toVector());
                    if (to.length() <= 1.2 || t > 8) {
                        phase = 1;
                        t = 0;
                        start = q.getLocation().toVector();
                        dir = AbilityUtil.horizontalForward(q);
                        w.playSound(q.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.6f);
                        return;
                    }
                    q.setVelocity(to.normalize().multiply(0.9).setY(0.1));
                    return;
                }
                // 포물선 : 수평 15m, 최고 높이 5m
                double k = Math.min(1.0, (double) t / KIDNAP_TICKS.i());
                double kPrev = Math.max(0, (double) (t - 1) / KIDNAP_TICKS.i());
                Vector posNow = start.clone().add(dir.clone().multiply(KIDNAP_DISTANCE.d() * k)).add(new Vector(0, 4 * KIDNAP_PEAK.d() * k * (1 - k), 0));
                Vector posPrev = start.clone().add(dir.clone().multiply(KIDNAP_DISTANCE.d() * kPrev)).add(new Vector(0, 4 * KIDNAP_PEAK.d() * kPrev * (1 - kPrev), 0));
                Vector vel = posNow.clone().subtract(posPrev);
                if (k >= 1) vel.setY(-0.8);                 // 끝나면 아래로
                q.setVelocity(vel);
                // 대상은 내 앞에 붙어서 같이 날아감
                Location hold = q.getLocation().add(dir.clone().multiply(0.9)).add(0, 0.2, 0);
                hold.setYaw(target.getLocation().getYaw());
                hold.setPitch(target.getLocation().getPitch());
                target.teleport(hold);
                target.setFallDistance(0);
                if (t % 2 == 0) w.spawnParticle(Particle.DUST, q.getLocation().add(0, 1, 0), 3, 0.3, 0.3, 0.3, 0, BRASS);
                boolean landed = t > 4 && (q.isOnGround() || !q.getLocation().clone().subtract(0, 0.2, 0).getBlock().isPassable());
                if (landed || t > KIDNAP_TICKS.i() + 40) {
                    cancel();
                    s.kidnapping = false;
                    Location at = q.getLocation();
                    target.setNoDamageTicks(0);
                    AbilityUtil.abilityDamage(target, attack(q) * KIDNAP_RATIO.d(), q);
                    w.spawnParticle(Particle.EXPLOSION, at, 1, 0, 0, 0, 0);
                    w.spawnParticle(Particle.DUST, at.clone().add(0, 0.2, 0), 30, 1.2, 0.1, 1.2, 0, BRASS);
                    w.playSound(at, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.0f, 1.0f);
                    q.setFallDistance(0);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** 3m 안, 조준 방향에 가장 가까운 엔티티 */
    private static LivingEntity pickTarget(Player p) {
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection();
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : p.getWorld().getNearbyLivingEntities(p.getLocation(), KIDNAP_GRAB_RANGE.d() + 1)) {
            if (!AbilityUtil.canHit(p, e) || Cc.blocked(e, Cc.Type.KIDNAP)) continue;
            double dist = AbilityUtil.distanceToBody(eye.toVector(), e);
            if (dist > KIDNAP_GRAB_RANGE.d()) continue;
            Vector to = e.getBoundingBox().getCenter().subtract(eye.toVector());
            double angle = to.lengthSquared() < 1e-6 ? 0 : Math.toDegrees(to.angle(look));
            double score = angle + dist * 10;
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    /** 납치 중 나는 낙하 피해를 받지 않음 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        Entity e = event.getEntity();
        if (e instanceof Player p) {
            State s = states.get(p.getUniqueId());
            if (s != null && s.kidnapping) event.setCancelled(true);
        }
    }

    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.grit > 0 && System.currentTimeMillis() - s.lastHurtAt >= GRIT_IDLE_MS.l()) {
            s.grit = Math.max(0, s.grit - GRIT_DECAY_PER_SEC.d() / 10.0);
        }
        if (s.grit > 0) manager.showActionBar(player);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        StringBuilder cd = new StringBuilder();
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC), ps = manager.get(player, Cool.PS);
        if (ab > 0) cd.append("강펀치 ").append(Cool.format(ab)).append("s");
        if (ac > 0) cd.append(cd.isEmpty() ? "" : "  |  ").append("끌어오기 ").append(Cool.format(ac)).append("s");
        if (ps > 0) cd.append(cd.isEmpty() ? "" : "  |  ").append("납치 ").append(Cool.format(ps)).append("s");
        boolean showGrit = s != null && s.grit > 0;
        if (!showGrit && cd.isEmpty()) return null;
        Component bar = Component.empty();
        if (showGrit) bar = bar.append(Component.text("투지 " + (int) Math.floor(s.grit), NamedTextColor.GOLD));
        if (!cd.isEmpty()) {
            if (showGrit) bar = bar.append(Component.text("  |  ", NamedTextColor.DARK_GRAY));
            bar = bar.append(Component.text(cd.toString(), NamedTextColor.GRAY));
        }
        return bar;
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s != null) {
            if (s.pendingPunch != null) s.pendingPunch.cancel();
            if (s.shieldTask != null) s.shieldTask.cancel();
        }
        Player p = plugin.getServer().getPlayer(uuid);
        if (p != null) removeShield(p);
        lastInventoryClick.remove(uuid);
    }
}
