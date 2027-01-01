package org.ratta.minecraftCookieAbility.ability;

import io.papermc.paper.event.entity.EntityKnockbackEvent;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.ratta.minecraftCookieAbility.stat.StatEffects;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 저지불가 공용 관리 (2026-12-22 사용자) — 모든 CC 기 · 디버프를 무시
 *   Unstoppable.apply(대상, "출처", 밀리초)     // 같은 출처는 새 시간으로, 출처가 여럿이면 모두 끝나야 끝남
 *   Unstoppable.release(대상, "출처")          // 일찍 끝내기
 *   Unstoppable.is(대상)
 *
 * 저지불가 동안
 *   - 새 CC · 해로운 포션 효과 · 넉백 · 끌기 · 띄우기 = 안 걸림 (AbilityUtil.isCcImmune + Cc 규칙 배율 0)
 *   - 이미 걸려 있던 것 = 멈춰 둠. 시간은 계속 흐르므로 끝난 뒤 남은 만큼만 다시 적용
 *       포션 = 여기서 떼어 뒀다가 다시 줌 / Root · Slow · Disarm · 침묵 · StatEffects · HealBan = 각자 is() 를 확인
 *   - 피해형 디버프 (독 · 위더 · 불 · 얼음) = 효과는 그대로 두고 피해만 무시
 * 새로 시간제 디버프 관리 도구를 만들면 is() 를 확인하고, 속성 · 속도를 건드리는 것은 onChange 로 풀고 다시 걸 것
 */
public final class Unstoppable implements Listener {

    private record Stored(PotionEffect effect, int atTick) {}

    private static final class State {
        LivingEntity e;
        final Map<String, Long> until = new HashMap<>();
        final List<Stored> stored = new ArrayList<>();
    }

    private static final Particle.DustOptions GOLD = new Particle.DustOptions(Color.fromRGB(255, 205, 90), 0.9f);
    private static final Map<UUID, State> states = new HashMap<>();
    private static final List<Consumer<LivingEntity>> changes = new ArrayList<>();
    private static JavaPlugin plugin;

    private Unstoppable() {
    }

    static void init(JavaPlugin p) {
        if (plugin != null) return;
        plugin = p;
        AbilityUtil.addCcImmunity(Unstoppable::is);
        Cc.addRule((e, t) -> is(e) ? 0 : 1);
        changes.add(Root::refresh);
        changes.add(Slow::refresh);
        changes.add(StatEffects::refresh);
        p.getServer().getPluginManager().registerEvents(new Unstoppable(), p);
        Bukkit.getScheduler().runTaskTimer(p, Unstoppable::tick, 1L, 1L);
    }

    /** 시작 · 끝에 불림 (그때 is() 를 보고 풀거나 다시 걸 것) */
    public static void onChange(Consumer<LivingEntity> c) {
        changes.add(c);
    }

    public static boolean is(Entity e) {
        return e != null && !states.isEmpty() && states.containsKey(e.getUniqueId());
    }

    public static void apply(LivingEntity e, String source, long ms) {
        if (e == null || e.isDead() || ms <= 0) return;
        State s = states.get(e.getUniqueId());
        boolean fresh = s == null;
        if (fresh) s = new State();
        s.e = e;
        s.until.put(source, System.currentTimeMillis() + ms);
        if (!fresh) return;
        states.put(e.getUniqueId(), s);
        int now = Bukkit.getCurrentTick();
        for (PotionEffect pe : new ArrayList<>(e.getActivePotionEffects())) {
            if (!debuff(pe.getType())) continue;
            s.stored.add(new Stored(pe, now));
            e.removePotionEffect(pe.getType());
        }
        for (Consumer<LivingEntity> c : changes) c.accept(e);
    }

    public static void release(Entity e, String source) {
        State s = e == null ? null : states.get(e.getUniqueId());
        if (s == null || s.until.remove(source) == null) return;
        if (s.until.isEmpty()) end(s, true);
    }

    /** 멈춰 둔 포션 디버프도 지움 (정화). @return 있었으면 true */
    static boolean forget(Entity e, java.util.Set<PotionEffectType> keep) {
        State s = states.get(e.getUniqueId());
        return s != null && s.stored.removeIf(st -> !keep.contains(st.effect.getType()));
    }

    private static void end(State s, boolean restore) {
        if (states.remove(s.e.getUniqueId()) == null) return;
        if (restore) {
            int now = Bukkit.getCurrentTick();
            Cc.unscaled(() -> {
                for (Stored st : s.stored) {
                    PotionEffect pe = st.effect;
                    if (!pe.isInfinite()) {
                        int left = pe.getDuration() - (now - st.atTick);
                        if (left <= 0) continue;
                        pe = pe.withDuration(left);
                    }
                    s.e.addPotionEffect(pe);
                }
            });
        }
        for (Consumer<LivingEntity> c : changes) c.accept(s.e);
    }

    /** 막고 멈춰 둘 포션 효과 (독 · 위더 = 피해만 무시, 즉시 피해 = 디버프가 아니라 피해) */
    private static boolean debuff(PotionEffectType t) {
        if (t.equals(PotionEffectType.POISON) || t.equals(PotionEffectType.WITHER) || t.equals(PotionEffectType.INSTANT_DAMAGE)) return false;
        return t.getEffectCategory() == PotionEffectType.Category.HARMFUL || Cc.potionType(t) != null;
    }

    private static void tick() {
        if (states.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (State s : new ArrayList<>(states.values())) {
            if (s.e.isDead() || !(s.e instanceof Player) && !s.e.isValid()) {
                end(s, false);
                continue;
            }
            s.until.values().removeIf(u -> now >= u);
            if (s.until.isEmpty()) {
                end(s, true);
                continue;
            }
            if (Bukkit.getCurrentTick() % 4 == 0) {
                double a = Bukkit.getCurrentTick() * 0.25, r = s.e.getWidth() / 2 + 0.3;
                for (int i = 0; i < 2; i++) {
                    s.e.getWorld().spawnParticle(Particle.DUST, s.e.getLocation().add(Math.cos(a + i * Math.PI) * r, 0.25, Math.sin(a + i * Math.PI) * r), 1, 0, 0, 0, 0, GOLD);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPotion(EntityPotionEffectEvent event) {
        PotionEffect ne = event.getNewEffect();
        if (ne != null && is(event.getEntity()) && debuff(ne.getType())) event.setCancelled(true);
    }

    /** 피해형 디버프 = 피해만 무시. 누가 때린 피해 (위더 종류를 빌린 방어 무시 공격 등) 는 그대로 */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!is(event.getEntity()) || event.getDamageSource().getCausingEntity() != null) return;
        switch (event.getCause()) {
            case POISON, WITHER, FIRE_TICK, FREEZE -> event.setCancelled(true);
            default -> { }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onKnockback(EntityKnockbackEvent event) {
        if (is(event.getEntity())) event.setCancelled(true);
    }

    /** 우유 = 멈춰 둔 디버프도 지움 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMilk(PlayerItemConsumeEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null && event.getItem().getType() == Material.MILK_BUCKET) s.stored.clear();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        State s = states.get(event.getEntity().getUniqueId());
        if (s != null) end(s, false);
    }

    /** 나가면 끝 (디버프를 돌려준 뒤 저장됨) */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null) end(s, true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (State s : new ArrayList<>(states.values())) end(s, true);
    }
}
