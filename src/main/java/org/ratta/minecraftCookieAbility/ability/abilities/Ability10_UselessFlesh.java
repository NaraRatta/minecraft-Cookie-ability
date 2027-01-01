package org.ratta.minecraftCookieAbility.ability.abilities;

import io.papermc.paper.entity.TeleportFlag;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.Cleanse;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.Unstoppable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 10번 - 고유능력 : 쓸모 없는 피와 살   [유틸: 앉기 + F]
 *
 * 최대 체력의 10% 를 소모하고, 지속시간 동안
 *   - 이동속도 +30%
 *   - 사정거리(공격·블록 상호작용 거리) +1m
 *   - 흡수 보호막: 최대 체력의 100% + 마법 1당 0.5칸(1)
 * 지속시간 = 3초 + 마법 1당 0.1초 (cool_ac 로 표시). 끝나면 모든 효과(남은 보호막 포함)가 사라짐.
 * 쿨타임: 효과가 끝난 뒤 cool_ab 2초
 *
 * 애드온 (2027-01-01 사용자) — F 를 쓰는 것은 시전하고 0.2초 뒤부터, 한 번 시전할 때 F 1회 (재활용 수거함 = 2회)
 *   실뜨기의 경직은 Root.stagger 를 쓰지 않음 (저지불가에 막히고, 하던 기술 = 이 능력을 끊음)
 */
public class Ability10_UselessFlesh implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(10, "sit F", "cooldown", 2.0, "쿨타임 (cool_ab) — 2026-12-04 메모 : 20 → 2초, 기술가속 적용 X");
    private static final Patch.Val COST_RATIO = Patch.of(10, "sit F", "cost_ratio", 0.10, "최대 체력의 10% 소모");
    private static final Patch.Val BASE_DURATION = Patch.of(10, "sit F", "base_duration", 3.0, "기본 지속시간 (초)");
    private static final Patch.Val DURATION_PER_AP = Patch.of(10, "sit F", "duration_per_ap", 0.1, "마법 1당 +0.1초");
    private static final Patch.Val SPEED_BONUS = Patch.of(10, "sit F", "speed_bonus", 0.30, "이동속도 +30%");
    private static final Patch.Val REACH_BONUS = Patch.of(10, "sit F", "reach_bonus", 1.0, "사정거리 +1m");
    private static final Patch.Val SHIELD_RATIO = Patch.of(10, "sit F", "shield_ratio", 1.0, "보호막 = 최대 체력 × 100%");
    private static final Patch.Val SHIELD_PER_AP = Patch.of(10, "sit F", "shield_per_ap", 1.0, "마법 1당 보호막 +0.5칸 (= 체력 1)");
    private static final Patch.Val F_DELAY = Patch.of(10, "addon", "f_delay", 0.2, "시전 (또는 지난 F) 뒤 F 를 못 누르는 시간 (초)");
    private static final Patch.Val HUNGER_RATIO = Patch.of(10, "addon", "hunger_ratio", 0.10, "제물 : 배고픔 게이지 (20) 소모 비율");
    private static final Patch.Val FREEZE = Patch.of(10, "addon", "freeze", 0.5, "실뜨기 : 저지불가 · 무적 · 경직, 지속시간 중단 (초)");
    private static final Patch.Val FLIGHT = Patch.of(10, "addon", "flight", 1.5, "마리 인형 : 비행 (초)");
    private static final Patch.Val LIFT = Patch.of(10, "addon", "lift", 0.4, "마리 인형 : 시전 때 띄우는 높이");
    private static final Patch.Val WICK_COST = Patch.of(10, "addon", "wick_cost", 0.05, "타버린 심 : 소모 비율에 더함 (10 → 15%)");
    private static final Patch.Val WICK_DURATION = Patch.of(10, "addon", "wick_duration", 2.0, "타버린 심 : 지속시간 배율");
    private static final Patch.Val WICK_SHIELD = Patch.of(10, "addon", "wick_shield", 0.25, "타버린 심 : 흡수의 최대 체력 비율에 더함 (100 → 125%)");
    private static final Patch.Val EXTEND = Patch.of(10, "addon", "extend", 3.0, "재활용 수거함 : 연장 (초)");
    // ===== 여기까지 =====

    // 애드온 순서 (ADD_ONS 와 같게)
    private static final int OFFERING = 0, YARN = 1, MARIONETTE = 2, DOLL = 3, WICK = 4, BIN = 5;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("제물", Material.ROTTEN_FLESH, "배고픔 게이지를 10% 먼저 바친다.", "모자라면 기존처럼 생명력을 바친다."),
            AddOn.of("실뜨기", Material.STRING, "'강화' 중 F 를 누르면 0.5초 동안", "저지불가가 되고 모든 공격을 받지 않지만 경직된다.", "그동안 지속시간이 줄지 않는다."),
            AddOn.of("마리오네트", Material.ARMOR_STAND, "'강화' 중 디버프나 방해 효과가 걸리면 정화한다.", "스스로 건 것과 넉백은 제외한다."),
            AddOn.of("마리 인형", Material.FEATHER, "'강화' 중 F 를 누르면", "0.4블록 떠올라 1.5초 동안 비행한다."),
            AddOn.of("타버린 심", Material.CANDLE, "바치는 자원이 5% 늘어난다.", "지속시간이 100%, 흡수가 25% 증가한다."),
            AddOn.of("재활용 수거함", Material.CAULDRON, "'강화' 중 F 를 누르면 지속시간이 3초 늘어나고", "F 를 누를 수 있는 횟수가 1회 증가한다.", "'강화' 한 번에 한 번만 된다."));

    private static final String SOURCE = "ability10_yarn";

    /** 애드온 F 상태 (시각은 모두 서버 틱) */
    private static final class Run {
        int lockUntil, freezeUntil, flyUntil, left = 1, soundAt;
        boolean extended, pendingFly, flying, granted;
        float yaw, pitch;
        BukkitTask task;
    }

    private final Map<UUID, Run> runs = new HashMap<>();
    private final Map<UUID, Set<PotionEffectType>> selfMade = new HashMap<>();  // 스스로 건 해로운 효과 (마리오네트 제외)
    private final Map<UUID, Integer> selfSplash = new HashMap<>();

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey modKey;
    private final Set<UUID> active = new HashSet<>();

    public Ability10_UselessFlesh(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.modKey = new NamespacedKey(plugin, "ability10_flesh");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 10;
    }

    @Override
    public String name() {
        return "쓸모 없는 피와 살";
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private static boolean has(Player p, int addOn) {
        return AddOns.on(p, 10, addOn);
    }

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (active.contains(player.getUniqueId()) && (has(player, YARN) || has(player, DOLL) || has(player, BIN))) {
            useF(player, manager);
            return true;
        }
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (active.contains(player.getUniqueId()) || !manager.isReady(player, Cool.AB)) return true;

        AttributeInstance maxHealthAttr = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealthAttr == null) return true;
        double maxHealth = maxHealthAttr.getValue();
        double ap = StatBridge.getMagic(player);

        // 체력 소모 (이걸로 죽지는 않게 최소 1 남김)
        boolean wick = has(player, WICK);
        double extra = wick ? WICK_COST.d() : 0;
        int food = (int) Math.round(20 * (HUNGER_RATIO.d() + extra));
        if (has(player, OFFERING) && player.getFoodLevel() >= food) player.setFoodLevel(player.getFoodLevel() - food);
        else player.setHealth(Math.max(1.0, player.getHealth() - maxHealth * (COST_RATIO.d() + extra)));

        // 효과 적용
        addMod(player, Attribute.MOVEMENT_SPEED, SPEED_BONUS.d(), AttributeModifier.Operation.ADD_SCALAR);
        addMod(player, Attribute.ENTITY_INTERACTION_RANGE, REACH_BONUS.d(), AttributeModifier.Operation.ADD_NUMBER);
        addMod(player, Attribute.BLOCK_INTERACTION_RANGE, REACH_BONUS.d(), AttributeModifier.Operation.ADD_NUMBER);
        double shield = maxHealth * (SHIELD_RATIO.d() + (wick ? WICK_SHIELD.d() : 0)) + ap * SHIELD_PER_AP.d();
        addMod(player, Attribute.MAX_ABSORPTION, shield, AttributeModifier.Operation.ADD_NUMBER); // 흡수 한도부터 열어 줌
        player.setAbsorptionAmount(shield);

        active.add(player.getUniqueId());
        manager.set(player, Cool.AC, (BASE_DURATION.d() + ap * DURATION_PER_AP.d()) * (wick ? WICK_DURATION.d() : 1)); // 지속시간 (쿨타임 아님)
        startRun(player);

        player.getWorld().spawnParticle(Particle.DUST, player.getLocation().add(0, 1, 0), 40, 0.4, 0.6, 0.4, 0,
                new Particle.DustOptions(Color.fromRGB(0x8B0000), 1.4f));
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_HURT_SWEET_BERRY_BUSH, 1.0f, 0.6f);
        return true;
    }

    // =========================================================================
    // 애드온
    // =========================================================================

    private static int ticks(Patch.Val seconds) {
        return (int) Math.round(seconds.d() * 20);
    }

    private void startRun(Player p) {
        stopRun(p);
        Run r = new Run();
        r.lockUntil = Bukkit.getCurrentTick() + ticks(F_DELAY);
        r.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tickRun(p, r), 1L, 1L);
        runs.put(p.getUniqueId(), r);
    }

    private void stopRun(Player p) {
        Run r = runs.remove(p.getUniqueId());
        if (r == null) return;
        r.task.cancel();
        if (r.freezeUntil > 0) unfreeze(p, r);
        stopFlight(p, r);
    }

    /** F 한 번 = 켜 둔 F 애드온이 모두 발동 (실뜨기 + 마리 인형이면 경직이 풀린 뒤 비행) */
    private void useF(Player p, AbilityManager manager) {
        Run r = runs.get(p.getUniqueId());
        int now = Bukkit.getCurrentTick();
        if (r == null || p.isDead() || now < r.lockUntil || r.freezeUntil > 0 || r.left <= 0 || manager.isReady(p, Cool.AC)) return;
        r.lockUntil = now + ticks(F_DELAY);
        r.left--;
        boolean yarn = has(p, YARN), doll = has(p, DOLL);
        double add = 0;
        if (has(p, BIN) && !r.extended) {
            r.extended = true;
            if (yarn || doll) r.left++;                 // 재활용 수거함만 켰으면 더 쓸 것이 없음
            add += EXTEND.d();
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_COMPOSTER_READY, 0.8f, 0.8f);
        }
        if (yarn) {
            add += FREEZE.d();                          // 멈춘 만큼 늘림 = 지속시간 중단
            freeze(p, r, now);
        }
        if (add > 0) manager.set(p, Cool.AC, manager.get(p, Cool.AC) + add);
        if (doll) {
            if (yarn) r.pendingFly = true;
            else fly(p, r, now);
        }
    }

    private void freeze(Player p, Run r, int now) {
        r.freezeUntil = now + ticks(FREEZE);
        r.yaw = p.getLocation().getYaw();
        r.pitch = p.getLocation().getPitch();
        Unstoppable.apply(p, SOURCE, Math.round(FREEZE.d() * 1000));
        PlayerSpeed.set(p, SOURCE, 0, 0, true);     // Root.hold 는 비행 속도를 안 막음
        p.setVelocity(new Vector(0, Math.min(0, p.getVelocity().getY()), 0));
        p.getWorld().spawnParticle(Particle.ITEM, p.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0.02, new ItemStack(Material.STRING));
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_WOOL_PLACE, 1f, 0.6f);
    }

    private void unfreeze(Player p, Run r) {
        r.freezeUntil = 0;
        PlayerSpeed.clear(p, SOURCE);
        Unstoppable.release(p, SOURCE);
    }

    private void fly(Player p, Run r, int now) {
        r.flyUntil = Math.max(now, r.flyUntil) + ticks(FLIGHT);   // 비행 중에 또 누르면 이어서
        if (r.flying) return;
        r.flying = true;
        if (p.isInsideVehicle()) p.leaveVehicle();
        double lift = LIFT.d();
        if (AbilityUtil.canFit(p.getWorld(), p.getBoundingBox(), new Vector(0, lift, 0))) move(p, p.getLocation().add(0, lift, 0));
        r.granted = !p.getAllowFlight();
        if (r.granted) p.setAllowFlight(true);
        p.setFlying(true);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 12, 0.3, 0.05, 0.3, 0.02);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BAT_TAKEOFF, 0.6f, 1.3f);
    }

    private void stopFlight(Player p, Run r) {
        if (!r.flying) return;
        r.flying = false;
        r.flyUntil = 0;
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        p.setFlying(false);
        if (r.granted) p.setAllowFlight(false);
    }

    /** 움직이던 속도 · 입력은 그대로 두고 자리 · 시야만 */
    private static void move(Player p, Location to) {
        p.teleport(to, PlayerTeleportEvent.TeleportCause.PLUGIN, TeleportFlag.Relative.VELOCITY_X,
                TeleportFlag.Relative.VELOCITY_Y, TeleportFlag.Relative.VELOCITY_Z);
    }

    private void tickRun(Player p, Run r) {
        int now = Bukkit.getCurrentTick();
        if (p.isDead() || !p.isOnline()) {
            r.pendingFly = false;
            if (r.freezeUntil > 0) unfreeze(p, r);
            stopFlight(p, r);
            return;
        }
        if (r.freezeUntil > 0) {
            if (now >= r.freezeUntil) {
                unfreeze(p, r);
                if (r.pendingFly) fly(p, r, now);
                r.pendingFly = false;
            } else {
                Vector v = p.getVelocity();
                if (v.getX() != 0 || v.getZ() != 0 || v.getY() > 0) p.setVelocity(new Vector(0, Math.min(0, v.getY()), 0));
                Location l = p.getLocation();
                if (Math.abs(l.getYaw() - r.yaw) > 0.5 || Math.abs(l.getPitch() - r.pitch) > 0.5) {   // 화면 고정 (경직)
                    l.setYaw(r.yaw);
                    l.setPitch(r.pitch);
                    p.teleport(l, PlayerTeleportEvent.TeleportCause.PLUGIN, TeleportFlag.Relative.X, TeleportFlag.Relative.Y,
                            TeleportFlag.Relative.Z, TeleportFlag.Relative.VELOCITY_X, TeleportFlag.Relative.VELOCITY_Y,
                            TeleportFlag.Relative.VELOCITY_Z);
                }
            }
        }
        if (r.flying) {
            if (now >= r.flyUntil) stopFlight(p, r);
            else if (!p.isFlying() && !((org.bukkit.entity.Entity) p).isOnGround()) {
                if (!p.getAllowFlight()) p.setAllowFlight(true);
                p.setFlying(true);
            }
        }
        if (has(p, MARIONETTE) && Cleanse.all(p, selfMade.getOrDefault(p.getUniqueId(), Set.of())) && now >= r.soundAt) {
            r.soundAt = now + 10;
            p.getWorld().spawnParticle(Particle.ITEM, p.getLocation().add(0, 1.6, 0), 14, 0.3, 0.4, 0.3, 0.05, new ItemStack(Material.STRING));
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_SHEEP_SHEAR, 0.8f, 1.5f);
        }
    }

    /** 마리오네트 : 경직으로 끊기지 않음 (다음 틱에 정화됨) */
    @Override
    public void interrupt(Player player) {
        if (active.contains(player.getUniqueId()) && has(player, MARIONETTE)) return;
        Ability.super.interrupt(player);
    }

    private boolean frozen(org.bukkit.entity.Entity e) {
        Run r = e == null || runs.isEmpty() ? null : runs.get(e.getUniqueId());
        return r != null && Bukkit.getCurrentTick() < r.freezeUntil;
    }

    /** 실뜨기 : 모든 피해 X (/kill 만 통함) */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onImmune(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.KILL && frozen(event.getEntity())) event.setCancelled(true);
    }

    /** 실뜨기 : 경직 중에는 나도 공격 X */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        org.bukkit.entity.Entity by = event.getDamager();
        if (by instanceof Projectile pr && pr.getShooter() instanceof Player shooter) by = shooter;
        if (frozen(by)) event.setCancelled(true);
    }

    /** 마리오네트 : 먹거나 마시거나 스스로 던진 포션의 효과는 정화하지 않음 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSplash(PotionSplashEvent event) {
        if (event.getPotion().getShooter() instanceof Player p && event.getAffectedEntities().contains(p)) {
            selfSplash.put(p.getUniqueId(), Bukkit.getCurrentTick());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPotion(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player p) || event.getNewEffect() == null) return;
        if (event.getAction() == EntityPotionEffectEvent.Action.CLEARED || event.getAction() == EntityPotionEffectEvent.Action.REMOVED) return;
        boolean self = switch (event.getCause()) {
            case FOOD, POTION_DRINK -> true;
            case POTION_SPLASH -> Objects.equals(selfSplash.get(p.getUniqueId()), Bukkit.getCurrentTick());
            default -> false;
        };
        PotionEffectType type = event.getNewEffect().getType();
        if (self) selfMade.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>()).add(type);
        else if (selfMade.containsKey(p.getUniqueId())) selfMade.get(p.getUniqueId()).remove(type);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        selfMade.remove(event.getPlayer().getUniqueId());
        selfSplash.remove(event.getPlayer().getUniqueId());
    }

    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        if (!active.contains(player.getUniqueId())) return;
        if (manager.isReady(player, Cool.AC)) {
            end(player);
            manager.set(player, Cool.AB, COOLDOWN.d());   // 기술가속 X
        }
    }

    private void end(Player player) {
        stopRun(player);
        active.remove(player.getUniqueId());
        removeMod(player, Attribute.MOVEMENT_SPEED);
        removeMod(player, Attribute.ENTITY_INTERACTION_RANGE);
        removeMod(player, Attribute.BLOCK_INTERACTION_RANGE);
        player.setAbsorptionAmount(0); // 남은 보호막도 함께 사라짐
        removeMod(player, Attribute.MAX_ABSORPTION);
        player.playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.7f, 1.4f);
    }

    private void addMod(Player player, Attribute attribute, double amount, AttributeModifier.Operation op) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        removeMod(player, attribute);
        instance.addModifier(new AttributeModifier(modKey, amount, op));
    }

    private void removeMod(Player player, Attribute attribute) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        for (AttributeModifier mod : new ArrayList<>(instance.getModifiers())) {
            if (mod.getKey().equals(modKey)) instance.removeModifier(mod);
        }
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        double left = manager.get(player, Cool.AC);
        if (active.contains(player.getUniqueId()) && left > 0) {
            Run r = runs.get(player.getUniqueId());
            boolean f = r != null && r.left > 0 && (has(player, YARN) || has(player, DOLL) || has(player, BIN));
            return Component.text("쓸모 없는 피와 살 : " + Cool.format(left) + "s" + (f ? " · F " + r.left + "회" : ""), NamedTextColor.DARK_RED);
        }
        double ab = manager.get(player, Cool.AB);
        if (ab > 0) return Component.text("피와 살 쿨타임 : " + Cool.format(ab) + "s", NamedTextColor.GRAY);
        return null;
    }

    @Override
    public void clear(UUID uuid) {
        Player player = plugin.getServer().getPlayer(uuid);
        if (player != null && active.contains(uuid)) end(player);
        active.remove(uuid);
    }
}
