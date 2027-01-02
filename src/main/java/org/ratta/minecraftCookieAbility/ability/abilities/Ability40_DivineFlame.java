package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 40번 - 신염
 *   [앉기 + F] 흡수(추가 체력) 3칸 + 마법 30당 1칸 (1칸 = 하트 1개 = 체력 2), 15초 지속. 쿨타임 cool_ab 20초
 *       (지속 중 다시 쓰면 새로 덮어씀)
 *   패시브 : 흡수가 남아 있는 동안 근접 공격(좌클릭·휩쓸기) 피해 +40%
 *
 * 흡수는 몫 (Pool) 으로 나눠 기억 : 앉기 + F 의 흡수 · '아픔의 보험' 의 흡수. 깎일 때 = 다른 데서 얻은 흡수 → 먼저 끝나는 몫 차례, 끝나면 그 몫의 남은 만큼만 사라짐
 * 애드온 6개 (269, 사용자) : 주체불가능한 열의 · 나만 아플 수 없지 · 누구도 앵콜하라 하지 않았습니다 · 다시 한번의 기회 · 아픔의 보험 · 천천히 아프기!
 *   피해 처리 차례 : HIGH 받는 피해 +20% → HIGHEST 천천히 (나눠 받기) → MONITOR 실제로 깎이는 흡수 · 체력 세기
 */
public class Ability40_DivineFlame implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(40, "sit F", "cooldown", 20.0, "cool_ab");
    private static final Patch.Val BASE_HEARTS = Patch.of(40, "sit F", "base_hearts", 3, "기본 3칸");
    private static final Patch.Val HEART_PER_AP = Patch.ofInt(40, "sit F", "heart_per_ap", 30, "마법 30당 +1칸");
    private static final Patch.Val DURATION_TICKS = Patch.ofInt(40, "sit F", "duration_ticks", 300, "15초");
    private static final Patch.Val MELEE_BONUS = Patch.of(40, "passive", "melee_bonus", 0.4, "근접 피해 +40%");
    private static final Patch.Val SELF_FIRE_TICKS = Patch.ofInt(40, "addon", "self_fire_ticks", 100, "주체불가능한 열의 : 내가 불타는 시간");
    private static final Patch.Val HIT_FIRE_TICKS = Patch.ofInt(40, "addon", "hit_fire_ticks", 100, "주체불가능한 열의 : 맞은 대상이 불타는 시간 — 임의로 정한 값");
    private static final Patch.Val SHARE_TAKEN = Patch.of(40, "addon", "share_taken", 0.20, "나만 아플 수 없지 : 받는 피해 증가");
    private static final Patch.Val SHARE_RATIO = Patch.of(40, "addon", "share_ratio", 0.20, "나만 아플 수 없지 : 받은 피해 중 주변에 주는 비율");
    private static final Patch.Val SHARE_RANGE = Patch.of(40, "addon", "share_range", 3, "나만 아플 수 없지 : 범위");
    private static final Patch.Val SHARE_EVERY_MS = Patch.ofInt(40, "addon", "share_every_ms", 1000, "나만 아플 수 없지 : 간격");
    private static final Patch.Val ENCORE_EVERY_MS = Patch.ofInt(40, "addon", "encore_every_ms", 60000, "앵콜 : 쿨타임 초기화 간격");
    private static final Patch.Val ENCORE_COOLDOWN = Patch.of(40, "addon", "encore_cooldown", 1.3, "앵콜 : 쿨타임 배율");
    private static final Patch.Val ENCORE_DURATION = Patch.of(40, "addon", "encore_duration", 1.2, "앵콜 : 지속시간 배율");
    private static final Patch.Val CHANCE_SHARE = Patch.of(40, "addon", "chance_share", 0.10, "다시 한번의 기회 : 깎인 흡수 중 기록하는 비율");
    private static final Patch.Val INSURE_SHARE = Patch.of(40, "addon", "insure_share", 0.50, "아픔의 보험 : 깎인 체력 중 흡수로 바뀌는 비율");
    private static final Patch.Val INSURE_TICKS = Patch.ofInt(40, "addon", "insure_ticks", 100, "아픔의 보험 : 흡수 지속");
    private static final Patch.Val SLOW_PARTS = Patch.ofInt(40, "addon", "slow_parts", 6, "천천히 아프기 : 나눠 받는 횟수 (첫 번은 바로) — 임의로 정한 값");
    private static final Patch.Val SLOW_TICKS = Patch.ofInt(40, "addon", "slow_ticks", 60, "천천히 아프기 : 모두 받기까지");
    // ===== 여기까지 =====
    private static final int ZEAL = 0, SHARE = 1, ENCORE = 2, CHANCE = 3, INSURE = 4, SLOW = 5;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("주체불가능한 열의", Material.BLAZE_POWDER, "내가 불타고 있을 때 근접 피해를 주면", "대상도 불태운다.", "앉기 + F 를 쓰면 5초 동안 내가 불탄다."),
            AddOn.of("나만 아플 수 없지", Material.CACTUS, "흡수가 있는 동안 받는 피해가 20% 늘어나고", "받은 피해의 20% 만큼 3m 안의 대상에게 피해를 준다.", "피해는 1초마다 한 번 준다."),
            AddOn.of("누구도 앵콜하라 하지 않았습니다", Material.JUKEBOX, "60초마다 한 번, 앉기 + F 를 쓰면", "쿨타임이 바로 초기화된다.", "쿨타임이 30%, 지속 시간이 20% 늘어난다."),
            AddOn.of("다시 한번의 기회", Material.GHAST_TEAR, "깎인 흡수의 10% 를 기록해 두고", "1이 될 때마다 체력을 1 회복한다.", "체력이 가득 차 있어도 쓰인다."),
            AddOn.of("아픔의 보험", Material.PAPER, "체력이 깎이면 깎인 만큼의 50% 를", "5초 동안 흡수로 얻는다.", "먼저 끝나는 흡수부터 깎인다."),
            AddOn.of("천천히 아프기!", Material.TURTLE_SCUTE, "받는 피해를 3초에 걸쳐 나눠 받는다.", "나눠 받는 동안 새로 받은 피해가", "남은 피해보다 크면 그 피해로 바뀌고, 작으면 무시한다."));

    /** 흡수 한 몫 */
    private static final class Pool {
        final boolean main;                                 // 앉기 + F 로 얻은 것
        final double full;
        double left;
        final long until;

        Pool(boolean main, double amount, long until) {
            this.main = main;
            this.full = amount;
            this.left = amount;
            this.until = until;
        }
    }

    private static final class State {
        final List<Pool> pools = new ArrayList<>();
        double chance;                                      // 다시 한번의 기회 : 기록
        long shareAt;
        double slowPart;                                    // 천천히 : 한 번에 받을 피해
        int slowLeft, slowNext, slowGap;                    // 남은 횟수 · 다음까지 남은 틱 · 간격

        Pool main() {
            for (Pool x : pools) if (x.main) return x;
            return null;
        }
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey key;
    private final Map<UUID, State> states = new HashMap<>();
    private final Map<UUID, Long> encoreAt = new HashMap<>();      // 다음에 초기화되는 시각. 경직 · 접속 종료로 지워지지 않게 따로
    private boolean slowHit;                                       // 지금 들어가는 피해 = 나눠 받는 몫

    public Ability40_DivineFlame(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "ability40_shield");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 40;
    }

    @Override
    public String name() {
        return "신염";
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private static boolean has(Player p, int addOn) {
        return AddOns.on(p, 40, addOn);
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // 앉기 + F : 흡수
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (!manager.isReady(player, Cool.AB)) return true;
        boolean encore = has(player, ENCORE);
        long now = System.currentTimeMillis();
        manager.setCooldown(player, Cool.AB, COOLDOWN.d() * (encore ? ENCORE_COOLDOWN.d() : 1));
        if (encore && now >= encoreAt.getOrDefault(player.getUniqueId(), 0L)) {
            encoreAt.put(player.getUniqueId(), now + ENCORE_EVERY_MS.l());
            manager.setCooldown(player, Cool.AB, 0);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1.5f);
        }

        State s = state(player);
        drop(player, s, s.main());   // 지속 중이면 남은 것 정리 후 새로
        double hearts = BASE_HEARTS.d() + Math.floor(StatBridge.getMagic(player) / HEART_PER_AP.i());
        give(player, s, new Pool(true, hearts * 2, now + Math.round(DURATION_TICKS.i() * 50L * (encore ? ENCORE_DURATION.d() : 1))));
        if (has(player, ZEAL)) player.setFireTicks(Math.max(player.getFireTicks(), SELF_FIRE_TICKS.i()));

        player.getWorld().spawnParticle(Particle.FLAME, player.getLocation().add(0, 1, 0), 40, 0.4, 0.7, 0.4, 0.05);
        player.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, player.getLocation().add(0, 1, 0), 15, 0.4, 0.7, 0.4, 0.03);
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, 0.8f, 1.2f);
        manager.showActionBar(player);
        return true;
    }

    private void give(Player p, State s, Pool pool) {
        double had = p.getAbsorptionAmount();                // 한도를 바꾸는 동안 잘리지 않게 먼저 읽음
        s.pools.add(pool);
        cap(p, s);
        p.setAbsorptionAmount(had + pool.left);
    }

    /** 이 몫의 남은 흡수만 뺌 */
    private void drop(Player p, State s, Pool pool) {
        if (pool == null || !s.pools.remove(pool)) return;
        double left = Math.max(0, p.getAbsorptionAmount() - pool.left);
        cap(p, s);
        p.setAbsorptionAmount(left);
    }

    /** 최대 흡수 보정 = 지금 있는 몫의 합 */
    private void cap(Player p, State s) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_ABSORPTION);
        if (max == null) return;
        max.removeModifier(key);
        double sum = 0;
        for (Pool x : s.pools) sum += x.full;
        if (sum > 0) max.addModifier(new AttributeModifier(key, sum, AttributeModifier.Operation.ADD_NUMBER));
    }

    private void tickAll() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : new ArrayList<>(states.entrySet())) {
            Player p = plugin.getServer().getPlayer(en.getKey());
            if (p == null) continue;
            State s = en.getValue();
            for (Pool x : new ArrayList<>(s.pools)) if (now >= x.until) drop(p, s, x);
            if (s.slowLeft > 0 && --s.slowNext <= 0) slowTick(p, s);
        }
    }

    // =========================================================================
    // 피해를 받을 때 (애드온)
    // =========================================================================

    /** 나만 아플 수 없지 : 흡수가 있으면 더 아픔 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurtMore(EntityDamageEvent event) {
        if (slowHit || !(event.getEntity() instanceof Player p) || !owns(p) || p.getAbsorptionAmount() <= 0 || !has(p, SHARE)) return;
        event.setDamage(event.getDamage() * (1 + SHARE_TAKEN.d()));
    }

    /** 방어 · 저항까지 계산된 피해 (흡수로 막는 것 포함) */
    private static double taken(EntityDamageEvent event) {
        return event.getFinalDamage() + absorbed(event);
    }

    private static double absorbed(EntityDamageEvent event) {
        return event.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION) ? Math.max(0, -event.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION)) : 0;
    }

    /** 방어 · 저항을 다시 계산하지 않고 딱 이만큼 (흡수부터) */
    private static void exactly(EntityDamageEvent event, Player p, double amount) {
        for (EntityDamageEvent.DamageModifier m : EntityDamageEvent.DamageModifier.values()) {
            if (m == EntityDamageEvent.DamageModifier.BASE || !event.isApplicable(m)) continue;
            event.setDamage(m, m == EntityDamageEvent.DamageModifier.ABSORPTION ? -Math.min(p.getAbsorptionAmount(), amount) : 0);
        }
        event.setDamage(EntityDamageEvent.DamageModifier.BASE, amount);
    }

    /** 천천히 아프기 : 첫 몫만 바로, 나머지는 slowTick. 넉백 · 맞는 소리는 그대로 */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHurtSlow(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || !owns(p)) return;
        State s = state(p);
        if (slowHit) {
            exactly(event, p, s.slowPart);
            return;
        }
        if (!has(p, SLOW)) return;
        switch (event.getCause()) {
            case VOID, KILL, SUICIDE -> {
                return;
            }
            default -> {
            }
        }
        double total = taken(event);
        if (total <= 0) return;
        if (total <= s.slowLeft * s.slowPart) {
            exactly(event, p, 0);
            return;
        }
        int parts = Math.max(1, SLOW_PARTS.i());
        s.slowPart = total / parts;
        s.slowLeft = parts - 1;
        s.slowGap = Math.max(1, SLOW_TICKS.i() / Math.max(1, parts - 1));
        s.slowNext = s.slowGap;
        exactly(event, p, s.slowPart);
    }

    private void slowTick(Player p, State s) {
        s.slowLeft--;
        s.slowNext = s.slowGap;
        if (p.isDead()) {
            s.slowLeft = 0;
            return;
        }
        int was = p.getNoDamageTicks();
        p.setNoDamageTicks(0);
        slowHit = true;
        try {
            AbilityUtil.asAbilityDamage(() -> p.damage(s.slowPart, DamageSource.builder(DamageType.MAGIC).build()));
        } finally {
            slowHit = false;
        }
        p.setNoDamageTicks(was);
    }

    /** 실제로 깎이는 흡수 · 체력. 회복 · 흡수 · 주변 피해는 이 피해가 들어간 다음 틱에 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || !owns(p)) return;
        State s = state(p);
        double shield = p.getAbsorptionAmount(), lost = Math.min(absorbed(event), shield), health = Math.min(event.getFinalDamage(), p.getHealth());
        if (lost > 0) {
            double mine = 0;
            for (Pool x : s.pools) mine += x.left;
            double use = lost - Math.max(0, shield - mine);          // 다른 데서 얻은 흡수가 먼저 깎임
            s.pools.sort(Comparator.comparingLong(x -> x.until));
            for (Pool x : s.pools) {
                if (use <= 0) break;
                double d = Math.min(use, x.left);
                x.left -= d;
                use -= d;
            }
        }
        int heal = 0;
        if (lost > 0 && has(p, CHANCE)) {
            s.chance += lost * CHANCE_SHARE.d();
            heal = (int) Math.floor(s.chance + 1e-9);
            s.chance = Math.max(0, s.chance - heal);
        }
        double insure = health > 0 && has(p, INSURE) ? health * INSURE_SHARE.d() : 0;
        double share = 0;
        long now = System.currentTimeMillis();
        if (shield > 0 && lost + health > 0 && now >= s.shareAt && has(p, SHARE)) {
            s.shareAt = now + SHARE_EVERY_MS.l();
            share = (lost + Math.max(0, health)) * SHARE_RATIO.d();
        }
        if (heal <= 0 && insure <= 0 && share <= 0) return;
        final double h = heal, i = insure, d = share;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || p.isDead() || states.get(p.getUniqueId()) != s) return;
            if (h > 0) p.heal(h);
            if (i > 0) give(p, s, new Pool(false, i, System.currentTimeMillis() + INSURE_TICKS.i() * 50L));
            if (d > 0) share(p, d);
        });
    }

    private void share(Player p, double amount) {
        Location at = p.getLocation().add(0, 1, 0);
        p.getWorld().spawnParticle(Particle.FLAME, at, 30, 0.3, 0.4, 0.3, 0.12);
        for (LivingEntity e : p.getWorld().getNearbyLivingEntities(at, SHARE_RANGE.d() + 1)) {
            if (!AbilityUtil.canHit(p, e) || AbilityUtil.distanceToBody(at.toVector(), e) > SHARE_RANGE.d()) continue;
            int was = e.getNoDamageTicks();
            e.setNoDamageTicks(0);
            AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(e, amount, p, AbilityUtil.Kind.EXTRA));
            e.setNoDamageTicks(was);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        reset(event.getEntity().getUniqueId());
    }

    /** 주체불가능한 열의 : 내가 불타는 중이면 맞은 대상도 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onIgnite(EntityDamageByEntityEvent event) {
        if (!melee(event) || !(event.getDamager() instanceof Player p) || p.getFireTicks() <= 0 || !owns(p) || !has(p, ZEAL)) return;
        if (taken(event) > 0) event.getEntity().setFireTicks(Math.max(event.getEntity().getFireTicks(), HIT_FIRE_TICKS.i()));
    }

    /** 좌클릭 · 휩쓸기로 다른 대상을 때림 (기술 피해 제외) */
    private static boolean melee(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player) || !(event.getEntity() instanceof LivingEntity) || event.getEntity() == event.getDamager()) return false;
        EntityDamageEvent.DamageCause cause = event.getCause();
        return (cause == EntityDamageEvent.DamageCause.ENTITY_ATTACK || cause == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK)
                && !AbilityUtil.isDealingAbilityDamage();
    }

    // =========================================================================
    // 패시브 : 흡수가 있을 때 근접 피해 +40%
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMelee(EntityDamageByEntityEvent event) {
        if (!melee(event) || !(event.getDamager() instanceof Player p)) return;
        if (!owns(p) || p.getAbsorptionAmount() <= 0) return;
        event.setDamage(event.getDamage() * (1 + MELEE_BONUS.d()));
        p.getWorld().spawnParticle(Particle.FLAME, event.getEntity().getLocation().add(0, 1, 0), 6, 0.2, 0.3, 0.2, 0.02);
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State st = states.get(player.getUniqueId());
        Pool s = st == null ? null : st.main();
        double ab = manager.get(player, Cool.AB);
        StringBuilder text = new StringBuilder();
        if (s != null) {
            double left = Math.max(0, (s.until - System.currentTimeMillis()) / 1000.0);
            text.append("신염 ").append(Cool.format(left)).append("s");
        }
        if (ab > 0) text.append(text.isEmpty() ? "" : "  |  ").append("쿨타임 ").append(Cool.format(ab)).append("s");
        long encore = has(player, ENCORE) ? encoreAt.getOrDefault(player.getUniqueId(), 0L) - System.currentTimeMillis() : 0;
        if (encore > 0 && !text.isEmpty()) text.append("  |  앵콜 ").append(Cool.format(encore / 1000.0)).append("s");
        if (text.isEmpty()) return null;
        return Component.text(text.toString(), s != null ? NamedTextColor.GOLD : NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        reset(uuid);
    }

    private void reset(UUID uuid) {
        State s = states.remove(uuid);
        Player p = plugin.getServer().getPlayer(uuid);
        if (p == null) return;
        if (s != null) for (Pool x : new ArrayList<>(s.pools)) drop(p, s, x);
        AttributeInstance max = p.getAttribute(Attribute.MAX_ABSORPTION);
        if (max != null) max.removeModifier(key);
    }
}
