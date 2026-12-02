package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WingFlight;
import org.ratta.minecraftCookieAbility.stat.StatEffects;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 90번 - 전구
 *   [무기 들고 우클릭 꾹 + 좌클릭] 0.75초 차지 (공격속도 영향) 뒤 우클릭을 누른 채 좌클릭 = 방전
 *     - 앞 4m · 폭 3m, 지형을 뚫음. 맞은 대상 발광 1초 + 공격력 감소 1초 (피해 X). 쏜 뒤 나는 0.3초 공격 불가. 쿨타임 4초 (cool_ab)
 *   [앉기 + F] 3초 차지 (취소 X) : 이동 속도 -20%, 공격 · 아이템 사용 · 상호작용 불가
 *     → 40m + 마법 1당 1m 안 모두 (지형 무시) 발광 4초 + 공격력 감소 1초. 쿨타임 80초 (cool_ac, 시작할 때부터)
 */
public class Ability90_LightBulb implements Ability, Listener {

    private static final long CHARGE_MS = 750;
    private static final double LENGTH = 4.0, HALF_WIDTH = 1.5;
    private static final double HALF_HEIGHT = 1.5;           // 위아래 판정 — 임의로 정한 값 (폭과 같게)
    private static final double WEAKEN = -0.5;               // 공격력 감소량 — 임의로 정한 값
    private static final long WEAKEN_MS = 1000;
    private static final int GLOW_TICKS = 20, GLOW_TICKS_BIG = 80;
    private static final long RECOVERY_MS = 300;
    private static final double COOLDOWN = 4.0, BIG_COOLDOWN = 80.0;
    private static final int BIG_TICKS = 60;
    private static final double BIG_RANGE = 40.0, BIG_RANGE_PER_AP = 1.0;
    private static final double BIG_SPEED = 0.8;
    private static final String SPEED_SOURCE = "bulb_charge";
    private static final Particle.DustOptions WHITE = new Particle.DustOptions(Color.WHITE, 1.2f);

    private static final class State {
        long chargeStart;           // 0 = 차지 중 아님
        boolean readySound;
        int big;                    // 큰 차지 남은 틱
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();

    public Ability90_LightBulb(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        PlayerSpeed.init(plugin);
        Root.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 90;
    }

    @Override
    public String name() {
        return "전구";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    private boolean charging(Player p) {
        State s = states.get(p.getUniqueId());
        return s != null && s.big > 0;
    }

    // ----- 입력 -----

    @Override
    public boolean onRightClick(Player p, AbilityManager manager) {
        State s = state(p);
        if (s.big > 0) return true;
        if (!WingFlight.weapon(AbilityUtil.mainHand(p))) return false;
        if (Root.isDisarmed(p)) return true;
        if (!manager.isReady(p, Cool.AB)) {
            if (manager.isFreshRightClick(p)) manager.coolSound(p);
            return true;
        }
        if (s.chargeStart == 0) {
            s.chargeStart = System.currentTimeMillis();
            s.readySound = false;
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_AMBIENT, 0.8f, 1.8f);
            manager.showActionBar(p);
        }
        return true;
    }

    private static long need(Player p) {
        return AbilityUtil.attackInterval(p, CHARGE_MS);
    }

    @Override
    public boolean onLeftClick(Player p, AbilityManager manager) {
        State s = state(p);
        if (s.big > 0) return true;
        if (s.chargeStart == 0) return false;
        if (System.currentTimeMillis() - s.chargeStart < need(p) || !manager.isHoldingRightClick(p)) return true;
        s.chargeStart = 0;
        manager.setCooldown(p, Cool.AB, COOLDOWN);
        discharge(p);
        Root.disarm(p, RECOVERY_MS);
        manager.showActionBar(p);
        return true;
    }

    @Override
    public boolean onSwapHand(Player p, AbilityManager manager) {
        State s = state(p);
        if (s.big > 0) return true;
        if (!AbilityUtil.isUtilCombo(p)) return false;
        if (!manager.isReady(p, Cool.AC)) {
            manager.coolSound(p);
            return true;
        }
        manager.setCooldown(p, Cool.AC, BIG_COOLDOWN);
        s.chargeStart = 0;
        s.big = BIG_TICKS;
        p.clearActiveItem();
        PlayerSpeed.set(p, SPEED_SOURCE, BIG_SPEED, BIG_SPEED, false);
        Root.disarm(p, BIG_TICKS * 50L);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1.5f, 1.6f);
        manager.showActionBar(p);
        return true;
    }

    // ----- 방전 -----

    private static boolean target(Player p, LivingEntity e) {
        if (e == p || e.isDead() || e instanceof ArmorStand) return false;
        return !(e instanceof Player o) || o.getGameMode() != GameMode.CREATIVE && o.getGameMode() != GameMode.SPECTATOR;
    }

    private static void shock(LivingEntity e, int glow) {
        e.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, glow, 0, false, false, true));
        StatEffects.apply(e, Attribute.ATTACK_DAMAGE, "bulb_weaken", WEAKEN, AttributeModifier.Operation.MULTIPLY_SCALAR_1, WEAKEN_MS);
        e.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, e.getLocation().add(0, e.getHeight() / 2, 0), 12, 0.3, 0.5, 0.3, 0.2);
    }

    private void discharge(Player p) {
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector f = eye.getDirection();
        Vector r = AbilityUtil.horizontalRight(p);
        Vector u = r.clone().crossProduct(f).normalize();
        Vector from = eye.toVector().subtract(new Vector(0, 0.4, 0));
        // 흰색 직선 5가닥
        for (int i = -2; i <= 2; i++) {
            for (double d = 0.6; d <= LENGTH; d += 0.15) {
                Vector at = from.clone().add(f.clone().multiply(d)).add(r.clone().multiply(i * HALF_WIDTH / 2));
                w.spawnParticle(Particle.DUST, at.getX(), at.getY(), at.getZ(), 1, 0, 0, 0, 0, WHITE);
            }
        }
        w.playSound(eye, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.6f, 1.9f);
        w.playSound(eye, Sound.ITEM_TRIDENT_THUNDER, 0.3f, 2.0f);
        for (LivingEntity e : w.getNearbyLivingEntities(eye, LENGTH + 2)) {
            if (target(p, e) && inBox(e.getBoundingBox(), from, f, r, u)) shock(e, GLOW_TICKS);
        }
    }

    /** 앞 4m · 폭 3m 상자에 몸이 닿는지 (몸 상자를 세 축에 비춰서 봄) */
    private static boolean inBox(BoundingBox b, Vector from, Vector f, Vector r, Vector u) {
        Vector c = b.getCenter().subtract(from);
        double hx = b.getWidthX() / 2, hy = b.getHeight() / 2, hz = b.getWidthZ() / 2;
        double df = c.dot(f), ef = ext(f, hx, hy, hz);
        return df + ef >= 0 && df - ef <= LENGTH
                && Math.abs(c.dot(r)) <= HALF_WIDTH + ext(r, hx, hy, hz)
                && Math.abs(c.dot(u)) <= HALF_HEIGHT + ext(u, hx, hy, hz);
    }

    private static double ext(Vector a, double hx, double hy, double hz) {
        return Math.abs(a.getX()) * hx + Math.abs(a.getY()) * hy + Math.abs(a.getZ()) * hz;
    }

    private void burst(Player p) {
        World w = p.getWorld();
        Location at = p.getLocation().add(0, 1, 0);
        double range = BIG_RANGE + Math.max(0, StatBridge.getMagic(p)) * BIG_RANGE_PER_AP;
        for (LivingEntity e : w.getNearbyLivingEntities(at, range)) {
            if (target(p, e) && AbilityUtil.distanceToBody(at.toVector(), e) <= range) shock(e, GLOW_TICKS_BIG);
        }
        w.spawnParticle(Particle.END_ROD, at, 120, 0.3, 0.5, 0.3, 0.6);
        w.spawnParticle(Particle.ELECTRIC_SPARK, at, 150, 0.5, 0.8, 0.5, 1.5);
        for (int i = 1; i <= 8; i++) {                       // 퍼지는 흰 고리
            double rad = i * 2.5;
            plugin.getServer().getScheduler().runTaskLater(plugin,
                    () -> AbilityUtil.ring(at, rad, WHITE, (int) (rad * 10)), i);
        }
        w.playSound(at, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 2.0f, 1.6f);
        w.playSound(at, Sound.BLOCK_GLASS_BREAK, 1.5f, 1.2f);
    }

    // ----- 매 틱 -----

    private void tickAll() {
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            State s = en.getValue();
            if (s.chargeStart == 0 && s.big <= 0) continue;
            Player p = plugin.getServer().getPlayer(en.getKey());
            if (p == null) continue;
            AbilityManager m = plugin.getAbilityManager();
            if (p.isDead() || m.getAbility(p) != this) {
                stop(p, s);
                continue;
            }
            if (s.chargeStart != 0) {
                if (!m.isHoldingRightClick(p) || !WingFlight.weapon(AbilityUtil.mainHand(p))) {
                    if (System.currentTimeMillis() - s.chargeStart > 100) s.chargeStart = 0;      // 놓음 (첫 신호는 바로 뒤에 기록됨)
                } else if (!s.readySound && System.currentTimeMillis() - s.chargeStart >= need(p)) {
                    s.readySound = true;
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 1.8f);
                }
            }
            if (s.big > 0) {
                s.big--;
                Location at = p.getLocation().add(0, 1, 0);
                if (s.big % 2 == 0) p.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, at, 4, 0.5, 0.8, 0.5, 0.1);
                if (s.big % 10 == 0) p.getWorld().playSound(at, Sound.BLOCK_BEACON_POWER_SELECT, 0.7f, 2.0f - s.big / 60f);
                if (s.big == 0) {
                    PlayerSpeed.clear(p, SPEED_SOURCE);
                    burst(p);
                }
            }
            m.showActionBar(p);
        }
    }

    private void stop(Player p, State s) {
        s.chargeStart = 0;
        s.big = 0;
        PlayerSpeed.clear(p, SPEED_SOURCE);
    }

    // ----- 큰 차지 중 막기 : 아이템 사용 · 문 등 상호작용 (공격은 Root.disarm) -----

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() == Action.PHYSICAL || !charging(event.getPlayer())) return;
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (charging(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteractAt(PlayerInteractAtEntityEvent event) {
        if (charging(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (charging(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player p && charging(p)) event.setCancelled(true);
    }

    // ----- 액션바 · 정리 -----

    @Override
    public Component actionBar(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s != null && s.big > 0) return Component.text("충전 " + Cool.format(s.big / 20.0) + "s", NamedTextColor.YELLOW);
        if (s != null && s.chargeStart != 0) {
            double left = (need(p) - (System.currentTimeMillis() - s.chargeStart)) / 1000.0;
            return left > 0 ? Component.text("차지 " + Cool.format(left) + "s", NamedTextColor.GRAY)
                    : Component.text("좌클릭 - 방전", NamedTextColor.WHITE);
        }
        double ab = manager.get(p, Cool.AB), ac = manager.get(p, Cool.AC);
        if (ab <= 0 && ac <= 0) return null;
        String t = ab > 0 ? "방전 " + Cool.format(ab) + "s" : "";
        if (ac > 0) t += (ab > 0 ? "  |  " : "") + "전구 " + Cool.format(ac) + "s";
        return Component.text(t, NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        Player p = plugin.getServer().getPlayer(uuid);
        if (s != null && p != null) stop(p, s);
    }
}
