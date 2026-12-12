package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.HotbarWheel;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 65번 - 광대 (이름은 임의로 정함)
 *   패시브 암습 : 엔티티의 뒤를 때리면 피해 +30% 그리고 3초 동안 모습을 감춤 (쿨타임 4초, cool_ps)
 *                은신 중 때리면 +40%, 남은 체력 30% 미만 대상에게 주는 피해 +30% (모두 더해서 적용)
 *                모습을 감추거나 투명화 효과가 있는 동안 이동 속도 +30%
 *   [Q] 속임수 : 지점 선택 (설치 모드 공통 규칙) → 좌클릭 = 그 자리로 순간이동하고 3.5초 은신.
 *                공격 모션(좌클릭)을 하면 바로 해제. 은신 중 몹이 나를 노리지 않음. 끝나면 쿨타임 12초 (cool_ac)
 *   [우클릭 + F] 깜짝상자 : 지점 선택 → 좌클릭 = 상자 설치 (토큰 3개, 1개당 35초). 2초 뒤 다른 사람에게 안 보임, 30초 지속.
 *                2m 안에 들어온 엔티티를 2초 동안 속박하고 사라짐
 *   [앉기 + F] 분신 : 1초 은신 → 내 옆에 분신이 나타남 (45초). 지속 중 F = 분신과 자리 바꾸기.
 *                분신이나 내가 죽거나 시간이 끝나면 쿨타임 60초 (cool_ab)
 *
 * "모습을 감춤" = 다른 플레이어에게서 숨김 (hidePlayer) + 투명화 효과 (몹용, 파티클 X)
 */
public class Ability65_Jester implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val BACK_BONUS = Patch.of(65, "passive", "back_bonus", 0.30, "BACK_BONUS");
    private static final Patch.Val STEALTH_BONUS = Patch.of(65, "passive", "stealth_bonus", 0.40, "STEALTH_BONUS");
    private static final Patch.Val EXECUTE_BONUS = Patch.of(65, "passive", "execute_bonus", 0.30, "EXECUTE_BONUS");
    private static final Patch.Val EXECUTE_RATIO = Patch.of(65, "passive", "execute_ratio", 0.30, "EXECUTE_RATIO");
    private static final Patch.Val BACK_DOT = Patch.of(65, "passive", "back_dot", -0.5, "뒤 판정 : 대상 정면과 나 사이 각도 120도 넘게 (뒤쪽 120도 부채꼴) — 임의로 정한 값");
    private static final Patch.Val PASSIVE_HIDE_MS = Patch.ofInt(65, "passive", "passive_hide_ms", 3000, "PASSIVE_HIDE_MS");
    private static final Patch.Val PASSIVE_COOLDOWN = Patch.of(65, "passive", "passive_cooldown", 4.0, "PASSIVE_COOLDOWN");
    private static final Patch.Val SPEED_BONUS = Patch.of(65, "passive", "speed_bonus", 0.30, "SPEED_BONUS");
    private static final Patch.Val Q_COOLDOWN = Patch.of(65, "Q", "q_cooldown", 12.0, "Q_COOLDOWN");
    private static final Patch.Val Q_HIDE_MS = Patch.ofInt(65, "Q", "q_hide_ms", 3500, "Q_HIDE_MS");
    private static final Patch.Val Q_MIN = Patch.of(65, "Q", "q_min", 3, "순간이동 거리 — 임의로 정한 값");
    private static final Patch.Val Q_MAX = Patch.of(65, "Q", "q_max", 16, "순간이동 거리 — 임의로 정한 값");
    private static final Patch.Val Q_START = Patch.of(65, "Q", "q_start", 8, "순간이동 거리 — 임의로 정한 값");
    private static final Patch.Val BOX_MAX_TOKENS = Patch.ofInt(65, "right F box", "box_max_tokens", 3, "BOX_MAX_TOKENS");
    private static final Patch.Val BOX_TOKEN_SEC = Patch.of(65, "right F box", "box_token_sec", 35.0, "BOX_TOKEN_SEC");
    private static final Patch.Val BOX_MIN = Patch.of(65, "right F box", "box_min", 2, "상자 설치 거리 — 임의로 정한 값");
    private static final Patch.Val BOX_MAX = Patch.of(65, "right F box", "box_max", 12, "상자 설치 거리 — 임의로 정한 값");
    private static final Patch.Val BOX_START = Patch.of(65, "right F box", "box_start", 5, "상자 설치 거리 — 임의로 정한 값");
    private static final Patch.Val BOX_HIDE_TICKS = Patch.ofInt(65, "right F box", "box_hide_ticks", 40, "BOX_HIDE_TICKS");
    private static final Patch.Val BOX_LIFE_TICKS = Patch.ofInt(65, "right F box", "box_life_ticks", 20 * 30, "BOX_LIFE_TICKS");
    private static final Patch.Val BOX_RADIUS = Patch.of(65, "right F box", "box_radius", 2.0, "BOX_RADIUS");
    private static final Patch.Val ROOT_MS = Patch.ofInt(65, "right F box", "root_ms", 2000, "ROOT_MS");
    private static final Patch.Val CLONE_COOLDOWN = Patch.of(65, "sit F clone", "clone_cooldown", 60.0, "CLONE_COOLDOWN");
    private static final Patch.Val CLONE_HIDE_MS = Patch.ofInt(65, "sit F clone", "clone_hide_ms", 1000, "CLONE_HIDE_MS");
    private static final Patch.Val CLONE_MS = Patch.ofInt(65, "sit F clone", "clone_ms", 45_000, "CLONE_MS");
    private static final Patch.Val SWAP_GAP_MS = Patch.ofInt(65, "sit F clone", "swap_gap_ms", 1000, "자리 바꾸기 최소 간격 — 임의로 정한 값");
    // ===== 여기까지 =====




    private static final double AIM_STEP_PER_TICK = 0.5;
    private static final long GUI_DROP_WINDOW_MS = 100;

    private enum AimKind { NONE, BLINK, BOX }

    private static final class State {
        // 은신
        long passiveUntil;
        boolean qActive;
        long qUntil;
        long cloneHideUntil;
        boolean hiddenApplied;
        boolean addedInvis;
        PotionEffect prevInvis;
        boolean speedApplied;
        // 조준
        AimKind aim = AimKind.NONE;
        double aimDist;
        boolean rcReleased;
        BukkitRunnable aimTask;
        // 상자 토큰
        int boxTokens = BOX_MAX_TOKENS.i();
        double boxCharge;            // 0.1초 단위 진행
        // 분신
        Mannequin clone;
        long cloneAt;                // 분신이 나타날 시각 (0 = 대기 X)
        long cloneUntil;
        long lastSwap;
        BukkitRunnable cloneTask;
    }

    private static final class Box {
        UUID owner;
        Location center;
        BlockDisplay body, lid;
        int age;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final List<Box> boxes = new ArrayList<>();
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();

    public Ability65_Jester(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        PlayerSpeed.init(plugin);
        Root.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        // 상자 · 속박은 주인이 없어도 돌아가야 하므로 따로 매 틱
        new BukkitRunnable() {
            @Override
            public void run() {
                tickBoxes();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 65;
    }

    @Override
    public String name() {
        return "광대";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.aim != AimKind.NONE) {                        // 조준 중 F = 취소
            endAim(player, s);
            return true;
        }
        if (AbilityUtil.isAttackCombo(manager, player)) {   // 우클릭 + F = 깜짝상자
            if (s.boxTokens <= 0) {
                manager.flashError(player, "깜짝상자 토큰이 없습니다");
                return true;
            }
            startAim(player, s, AimKind.BOX);
            return true;
        }
        if (AbilityUtil.isUtilCombo(player)) {              // 앉기 + F = 분신
            if (s.clone != null || s.cloneAt != 0) return true;
            if (!manager.isReady(player, Cool.AB)) {
                manager.coolSound(player);      // 쿨타임 = 소리만 (규칙 14)
                return true;
            }
            startClone(player, s);
            return true;
        }
        if (s.clone != null) {                              // 단일 F = 분신과 자리 바꾸기
            swap(player, s);
            return true;
        }
        return false;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return false;
        if (s.aim != AimKind.NONE) {
            confirmAim(player, s, manager);
            return true;
        }
        // 속임수 은신 중 공격 모션 = 해제 (이번 타격의 은신 추가 피해가 먼저 들어가도록 다음 틱에)
        if (s.qActive) {
            UUID uuid = player.getUniqueId();
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q != null && s.qActive) endQ(q, s);
            });
        }
        return false;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        return s != null && s.aim != AimKind.NONE;
    }

    /** Q = 속임수 (인벤토리 창에서 버린 것은 허용) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        event.setCancelled(true);
        State s = state(p);
        AbilityManager manager = plugin.getAbilityManager();
        if (s.aim != AimKind.NONE || s.qActive) return;
        if (!manager.isReady(p, Cool.AC)) {
            manager.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        startAim(p, s, AimKind.BLINK);
    }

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

    // =========================================================================
    // 조준 (설치 모드 공통 규칙)
    // =========================================================================

    private void startAim(Player p, State s, AimKind kind) {
        s.aim = kind;
        s.aimDist = kind == AimKind.BLINK ? Q_START.d() : BOX_START.d();
        s.rcReleased = false;
        UUID uuid = p.getUniqueId();
        s.aimTask = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || s.aim == AimKind.NONE) {
                    s.aim = AimKind.NONE;
                    if (q != null) HotbarWheel.restore(q);
                    cancel();
                    return;
                }
                AbilityManager m = plugin.getAbilityManager();
                boolean holding = m.isHoldingRightClick(q);
                if (!holding) s.rcReleased = true;
                else if (s.rcReleased) s.aimDist = Math.min(aimMax(s), s.aimDist + AIM_STEP_PER_TICK);
                if (q.isSneaking()) s.aimDist = Math.max(aimMin(s), s.aimDist - AIM_STEP_PER_TICK);
                Location spot = aimSpot(q, s.aimDist);
                if (spot != null) {
                    Color c = s.aim == AimKind.BLINK ? Color.fromRGB(150, 60, 200) : Color.fromRGB(255, 200, 40);
                    selfRing(q, spot, s.aim == AimKind.BLINK ? 0.6 : BOX_RADIUS.d(), c);
                }
                m.showActionBar(q);
                HotbarWheel.restoreIfIdle(q);
            }
        };
        s.aimTask.runTaskTimer(plugin, 0L, 1L);
        plugin.getAbilityManager().showActionBar(p);
    }

    private static double aimMin(State s) {
        return s.aim == AimKind.BLINK ? Q_MIN.d() : BOX_MIN.d();
    }

    private static double aimMax(State s) {
        return s.aim == AimKind.BLINK ? Q_MAX.d() : BOX_MAX.d();
    }

    private void endAim(Player p, State s) {
        s.aim = AimKind.NONE;
        HotbarWheel.restore(p);
        if (s.aimTask != null) s.aimTask.cancel();
        s.aimTask = null;
        plugin.getAbilityManager().showActionBar(p);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onWheel(PlayerItemHeldEvent event) {
        Player q = event.getPlayer();
        State s = states.get(q.getUniqueId());
        if (s == null || s.aim == AimKind.NONE) return;
        int steps = HotbarWheel.steps(event);
        if (steps == 0) return;
        s.aimDist = Math.max(aimMin(s), Math.min(aimMax(s), s.aimDist + steps * HotbarWheel.METERS_PER_STEP));
        plugin.getAbilityManager().showActionBar(q);
    }

    private void confirmAim(Player p, State s, AbilityManager manager) {
        Location spot = aimSpot(p, s.aimDist);
        if (spot == null) {
            manager.flashError(p, "설 수 있는 바닥이 없습니다");
            return;
        }
        AimKind kind = s.aim;
        endAim(p, s);
        if (kind == AimKind.BLINK) blink(p, s, spot);
        else placeBox(p, s, spot);
    }

    /** 바라보는 수평 방향으로 dist m 의 바닥 (위로 2칸 비어 있는 곳) — 공용 AbilityUtil.floorAhead */
    private static Location aimSpot(Player p, double dist) {
        return AbilityUtil.floorAhead(p, dist, 6, 16, 2);
    }

    private static void selfRing(Player p, Location c, double r, Color color) {
        AbilityUtil.selfRing(p, c, r, color, 1.0f, 14);
    }

    // =========================================================================
    // Q 속임수
    // =========================================================================

    private void blink(Player p, State s, Location spot) {
        Location from = p.getLocation();
        World w = p.getWorld();
        w.spawnParticle(Particle.LARGE_SMOKE, from.clone().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.02);
        w.playSound(from, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.0f, 1.3f);
        Location to = spot.clone();
        to.setYaw(from.getYaw());
        to.setPitch(from.getPitch());
        p.setFallDistance(0);
        p.teleport(to);
        w.spawnParticle(Particle.LARGE_SMOKE, to.clone().add(0, 1, 0), 12, 0.3, 0.6, 0.3, 0.02);

        s.qActive = true;
        s.qUntil = System.currentTimeMillis() + Q_HIDE_MS.l();
        // 이미 나를 노리던 몹은 놓침
        for (Entity e : p.getNearbyEntities(48, 48, 48)) {
            if (e instanceof Mob mob && mob.getTarget() == p) mob.setTarget(null);
        }
        refreshHide(p, s);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void endQ(Player p, State s) {
        if (!s.qActive) return;
        s.qActive = false;
        s.qUntil = 0;
        plugin.getAbilityManager().setCooldown(p, Cool.AC, Q_COOLDOWN.d());
        refreshHide(p, s);
    }

    /** 속임수 은신 중에는 몹이 나를 노리지 않음 */
    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (!(event.getTarget() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.qActive) event.setCancelled(true);
    }

    // =========================================================================
    // 은신 공통
    // =========================================================================

    private static boolean shouldHide(State s, long now) {
        return now < s.passiveUntil || (s.qActive && now < s.qUntil) || now < s.cloneHideUntil;
    }

    private static boolean isHidden(State s) {
        return s != null && s.hiddenApplied;
    }

    /** 은신 상태를 지금 시각에 맞게 적용 / 해제 */
    private void refreshHide(Player p, State s) {
        boolean want = shouldHide(s, System.currentTimeMillis()) && !p.isDead();
        if (want == s.hiddenApplied) return;
        s.hiddenApplied = want;
        if (want) {
            for (Player other : plugin.getServer().getOnlinePlayers()) if (other != p) other.hidePlayer(plugin, p);
            s.prevInvis = p.getPotionEffect(PotionEffectType.INVISIBILITY);
            p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false, false, true));
            s.addedInvis = true;
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_PREPARE_MIRROR, 0.6f, 1.6f);
        } else {
            for (Player other : plugin.getServer().getOnlinePlayers()) other.showPlayer(plugin, p);
            if (s.addedInvis) {
                p.removePotionEffect(PotionEffectType.INVISIBILITY);
                if (s.prevInvis != null && !s.prevInvis.isInfinite()) p.addPotionEffect(s.prevInvis);
                s.addedInvis = false;
                s.prevInvis = null;
            }
            p.getWorld().spawnParticle(Particle.SMOKE, p.getLocation().add(0, 1, 0), 10, 0.3, 0.5, 0.3, 0.01);
        }
        updateSpeed(p, s);
    }

    /** 모습을 감추거나 투명화 효과가 있으면 이동 속도 +30% (공용 PlayerSpeed : 시야 변화 X, 다른 효과와 곱해짐) */
    private void updateSpeed(Player p, State s) {
        boolean want = s.hiddenApplied || p.hasPotionEffect(PotionEffectType.INVISIBILITY);
        if (want == s.speedApplied) return;
        s.speedApplied = want;
        if (want) PlayerSpeed.set(p, "jester_speed", 1 + SPEED_BONUS.d(), 1, false);
        else removeSpeed(p);
    }

    private void removeSpeed(Player p) {
        PlayerSpeed.clear(p, "jester_speed");
    }

    /** 나중에 들어온 사람에게도 안 보이게 + 남은 표시 정리 */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player joined = event.getPlayer();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            if (!en.getValue().hiddenApplied) continue;
            Player hidden = plugin.getServer().getPlayer(en.getKey());
            if (hidden != null && hidden != joined) joined.hidePlayer(plugin, hidden);
        }
        State s = states.get(joined.getUniqueId());
        if (s != null) s.speedApplied = false;         // 나갈 때 PlayerSpeed 가 풀어 둠 → 다음 틱에 다시 판단
    }

    // =========================================================================
    // 패시브 암습 (피해 보정)
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target)) return;
        Entity damager = event.getDamager();
        boolean melee = false;
        Player p;
        if (damager instanceof Player pl) {
            p = pl;
            EntityDamageEvent.DamageCause cause = event.getCause();
            melee = !AbilityUtil.isDealingAbilityDamage()
                    && (cause == EntityDamageEvent.DamageCause.ENTITY_ATTACK || cause == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK);
        } else if (damager instanceof Projectile proj && proj.getShooter() instanceof Player pl) {
            p = pl;
        } else {
            return;
        }
        if (target == p || !owns(p)) return;
        State s = state(p);
        if (target == s.clone) return;

        double bonus = 0;
        // 남은 체력 30% 미만
        AttributeInstance maxHp = target.getAttribute(Attribute.MAX_HEALTH);
        if (maxHp != null && target.getHealth() < maxHp.getValue() * EXECUTE_RATIO.d()) bonus += EXECUTE_BONUS.d();

        if (melee) {
            if (isHidden(s)) bonus += STEALTH_BONUS.d();
            if (isBehind(p, target)) {
                bonus += BACK_BONUS.d();
                AbilityManager manager = plugin.getAbilityManager();
                if (manager.isReady(p, Cool.PS)) {
                    manager.setCooldown(p, Cool.PS, PASSIVE_COOLDOWN.d());
                    s.passiveUntil = System.currentTimeMillis() + PASSIVE_HIDE_MS.l();
                    // 이번 타격이 끝난 뒤에 숨김 (같은 틱 공격 모션 해제와 겹치지 않게)
                    UUID uuid = p.getUniqueId();
                    plugin.getServer().getScheduler().runTask(plugin, () -> {
                        Player q = plugin.getServer().getPlayer(uuid);
                        if (q != null) refreshHide(q, s);
                    });
                }
                target.getWorld().spawnParticle(Particle.CRIT, target.getLocation().add(0, target.getHeight() * 0.6, 0), 12, 0.3, 0.3, 0.3, 0.2);
            }
        }
        if (bonus > 0) event.setDamage(event.getDamage() * (1 + bonus));
    }

    /** 내가 대상의 뒤쪽 120도 안에 있는지 */
    private static boolean isBehind(Player p, LivingEntity target) {
        Vector facing = target.getLocation().getDirection().setY(0);
        Vector toMe = p.getLocation().toVector().subtract(target.getLocation().toVector()).setY(0);
        if (facing.lengthSquared() < 1e-6 || toMe.lengthSquared() < 1e-6) return false;
        return facing.normalize().dot(toMe.normalize()) < BACK_DOT.d();
    }

    // =========================================================================
    // 우클릭 + F 깜짝상자
    // =========================================================================

    private void placeBox(Player p, State s, Location spot) {
        if (s.boxTokens <= 0) return;
        s.boxTokens--;
        World w = p.getWorld();
        Box b = new Box();
        b.owner = p.getUniqueId();
        b.center = spot.clone();
        Location at = spot.clone();
        at.setYaw(0);
        at.setPitch(0);
        b.body = w.spawn(at, BlockDisplay.class, d -> {
            d.setBlock(Material.PURPLE_GLAZED_TERRACOTTA.createBlockData());
            d.setPersistent(false);
            d.setTransformation(new Transformation(new Vector3f(-0.3f, 0f, -0.3f), new Quaternionf(),
                    new Vector3f(0.6f, 0.5f, 0.6f), new Quaternionf()));
        });
        b.lid = w.spawn(at, BlockDisplay.class, d -> {
            d.setBlock(Material.YELLOW_CONCRETE.createBlockData());
            d.setPersistent(false);
            d.setTransformation(new Transformation(new Vector3f(-0.33f, 0.5f, -0.33f), new Quaternionf(),
                    new Vector3f(0.66f, 0.1f, 0.66f), new Quaternionf()));
        });
        boxes.add(b);
        w.playSound(spot, Sound.BLOCK_WOOD_PLACE, 1.0f, 1.2f);
        w.playSound(spot, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.6f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void tickBoxes() {
        Iterator<Box> it = boxes.iterator();
        while (it.hasNext()) {
            Box b = it.next();
            b.age++;
            if (b.body == null || !b.body.isValid() || b.age > BOX_LIFE_TICKS.i()) {
                removeBox(b);
                it.remove();
                continue;
            }
            if (b.age == BOX_HIDE_TICKS.i()) {
                // 다른 사람에게는 안 보이게 (설치한 사람은 계속 보임)
                Player owner = plugin.getServer().getPlayer(b.owner);
                for (BlockDisplay d : new BlockDisplay[]{b.body, b.lid}) {
                    d.setVisibleByDefault(false);
                    if (owner != null) owner.showEntity(plugin, d);
                }
                b.center.getWorld().spawnParticle(Particle.SMOKE, b.center.clone().add(0, 0.3, 0), 6, 0.2, 0.1, 0.2, 0.01);
            }
            Player owner = plugin.getServer().getPlayer(b.owner);
            List<LivingEntity> caught = new ArrayList<>();
            for (Entity e : b.center.getWorld().getNearbyEntities(b.center, BOX_RADIUS.d() + 1, BOX_RADIUS.d() + 1, BOX_RADIUS.d() + 1)) {
                if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(b.owner, e)) continue;
                State os = states.get(b.owner);
                if (os != null && e == os.clone) continue;
                if (AbilityUtil.distanceToBody(b.center.toVector(), le) > BOX_RADIUS.d()) continue;
                caught.add(le);
            }
            if (caught.isEmpty()) continue;
            // 발동 : 뚜껑이 튀어 오르고 2초 속박
            World w = b.center.getWorld();
            w.spawnParticle(Particle.FIREWORK, b.center.clone().add(0, 0.6, 0), 30, 0.3, 0.3, 0.3, 0.15);
            w.spawnParticle(Particle.DUST, b.center.clone().add(0, 0.6, 0), 30, 0.6, 0.4, 0.6, 0,
                    new Particle.DustOptions(Color.fromRGB(170, 60, 220), 1.4f));
            w.playSound(b.center, Sound.ENTITY_EVOKER_PREPARE_WOLOLO, 1.0f, 1.6f);
            w.playSound(b.center, Sound.BLOCK_CHEST_OPEN, 1.0f, 1.4f);
            for (LivingEntity le : caught) Root.apply(le, ROOT_MS.l());
            if (owner != null) owner.sendActionBar(Component.text("깜짝상자 발동! (" + caught.size() + ")", NamedTextColor.LIGHT_PURPLE));
            removeBox(b);
            it.remove();
        }
    }

    private void removeBox(Box b) {
        if (b.body != null) b.body.remove();
        if (b.lid != null) b.lid.remove();
    }

    // =========================================================================
    // 앉기 + F 분신
    // =========================================================================

    private void startClone(Player p, State s) {
        long now = System.currentTimeMillis();
        s.cloneHideUntil = now + CLONE_HIDE_MS.l();
        s.cloneAt = now + CLONE_HIDE_MS.l();
        refreshHide(p, s);
        p.getWorld().spawnParticle(Particle.LARGE_SMOKE, p.getLocation().add(0, 1, 0), 25, 0.4, 0.7, 0.4, 0.02);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_CAST_SPELL, 1.0f, 1.2f);
        UUID uuid = p.getUniqueId();
        s.cloneTask = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || !owns(q)) {
                    cancel();
                    return;
                }
                long t = System.currentTimeMillis();
                if (s.cloneAt != 0 && t >= s.cloneAt) {
                    s.cloneAt = 0;
                    spawnClone(q, s);
                }
                if (s.clone != null) {
                    if (!s.clone.isValid() || s.clone.isDead() || t >= s.cloneUntil) {
                        endClone(q, s, true);
                        cancel();
                        return;
                    }
                }
                plugin.getAbilityManager().showActionBar(q);
            }
        };
        s.cloneTask.runTaskTimer(plugin, 1L, 1L);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void spawnClone(Player p, State s) {
        refreshHide(p, s);
        Mannequin c = AbilityUtil.spawnClone(p);
        // 내 오른쪽 1.5m (막혀 있으면 내 자리)
        Vector right = AbilityUtil.horizontalRight(p).multiply(1.5);
        if (AbilityUtil.canFit(p.getWorld(), p.getBoundingBox(), right)) {
            Location at = p.getLocation().add(right);
            c.teleport(at);
        }
        c.setInvulnerable(false);
        AttributeInstance cm = c.getAttribute(Attribute.MAX_HEALTH);
        AttributeInstance pm = p.getAttribute(Attribute.MAX_HEALTH);
        if (cm != null && pm != null) {
            cm.setBaseValue(pm.getValue());
            c.setHealth(pm.getValue());
        }
        s.clone = c;
        s.cloneUntil = System.currentTimeMillis() + CLONE_MS.l();
        s.lastSwap = 0;
        p.getWorld().spawnParticle(Particle.LARGE_SMOKE, c.getLocation().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.02);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.0f, 0.9f);
    }

    private void swap(Player p, State s) {
        if (s.clone == null || !s.clone.isValid()) return;
        long now = System.currentTimeMillis();
        if (now - s.lastSwap < SWAP_GAP_MS.l()) return;
        s.lastSwap = now;
        Location me = p.getLocation();
        Location cl = s.clone.getLocation();
        if (me.getWorld() != cl.getWorld()) return;
        Location toMe = cl.clone();
        toMe.setYaw(me.getYaw());
        toMe.setPitch(me.getPitch());
        Location toClone = me.clone();
        toClone.setYaw(cl.getYaw());
        toClone.setPitch(cl.getPitch());
        p.setFallDistance(0);
        p.teleport(toMe);
        s.clone.teleport(toClone);
        World w = p.getWorld();
        w.spawnParticle(Particle.PORTAL, me.clone().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.3);
        w.spawnParticle(Particle.PORTAL, cl.clone().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.3);
        w.playSound(toMe, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.4f);
    }

    /** 분신 끝 (분신·나 사망, 시간 끝) → 쿨타임 60초 */
    private void endClone(Player p, State s, boolean cooldown) {
        boolean was = s.clone != null || s.cloneAt != 0;
        if (s.cloneTask != null) s.cloneTask.cancel();
        s.cloneTask = null;
        s.cloneAt = 0;
        s.cloneHideUntil = 0;
        if (s.clone != null) {
            if (s.clone.isValid()) {
                s.clone.getWorld().spawnParticle(Particle.LARGE_SMOKE, s.clone.getLocation().add(0, 1, 0), 15, 0.3, 0.6, 0.3, 0.02);
                s.clone.remove();
            }
            s.clone = null;
        }
        if (p != null) {
            if (was && cooldown) plugin.getAbilityManager().setCooldown(p, Cool.AB, CLONE_COOLDOWN.d());
            refreshHide(p, s);
            plugin.getAbilityManager().showActionBar(p);
        }
    }

    @EventHandler
    public void onCloneDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Mannequin m)) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            if (en.getValue().clone == m) {
                event.getDrops().clear();
                event.setDroppedExp(0);
                Player p = plugin.getServer().getPlayer(en.getKey());
                if (p != null) endClone(p, en.getValue(), true);
                return;
            }
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        if (s.aim != AimKind.NONE) endAim(p, s);
        s.passiveUntil = 0;
        s.qUntil = 0;
        if (s.qActive) endQ(p, s);
        endClone(p, s, true);
        refreshHide(p, s);
    }

    // =========================================================================
    // 패시브 틱 : 은신 시간 · 상자 토큰 충전 · 이동 속도
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = state(player);
        long now = System.currentTimeMillis();
        if (s.qActive && now >= s.qUntil) endQ(player, s);
        refreshHide(player, s);
        updateSpeed(player, s);

        if (s.boxTokens < BOX_MAX_TOKENS.i()) {
            s.boxCharge += 1;
            if (s.boxCharge >= boxTokenTicks(player)) {
                s.boxCharge = 0;
                s.boxTokens++;
            }
        } else {
            s.boxCharge = 0;
        }
        if (actionBar(player, manager) != null) manager.showActionBar(player);
    }

    /** 상자 토큰 1개 충전 시간 (0.1초 단위, 기술가속 적용) */
    private static double boxTokenTicks(Player p) {
        double haste = Math.max(0, Math.min(90, StatBridge.getSkillHaste(p)));
        return BOX_TOKEN_SEC.d() * 10 * (1 - haste / 100.0);
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        if (s != null && s.aim != AimKind.NONE) {
            String what = s.aim == AimKind.BLINK ? "속임수 " : "깜짝상자 ";
            return Component.text(what + String.format("%.1f", s.aimDist) + "m", NamedTextColor.WHITE)
                    .append(sep).append(Component.text("우클릭 - 거리증가", NamedTextColor.GRAY))
                    .append(sep).append(Component.text(s.aim == AimKind.BLINK ? "좌클릭 - 이동" : "좌클릭 - 설치", NamedTextColor.WHITE, TextDecoration.BOLD))
                    .append(sep).append(Component.text("F - 취소", NamedTextColor.GRAY))
                    .append(sep).append(Component.text("앉기 - 줄이기", NamedTextColor.WHITE));
        }
        List<Component> parts = new ArrayList<>();
        long now = System.currentTimeMillis();
        if (s != null && s.qActive) {
            parts.add(Component.text("은신 " + Cool.format(Math.max(0, (s.qUntil - now) / 1000.0)) + "s", NamedTextColor.LIGHT_PURPLE));
        } else if (manager.get(player, Cool.AC) > 0) {
            parts.add(Component.text("속임수 " + Cool.format(manager.get(player, Cool.AC)) + "s", NamedTextColor.GRAY));
        }
        if (s != null && s.boxTokens < BOX_MAX_TOKENS.i()) {
            double left = Math.max(0, (boxTokenTicks(player) - s.boxCharge) / 10.0);
            parts.add(Component.text("상자 " + s.boxTokens + "/" + BOX_MAX_TOKENS.i() + " (" + Cool.format(left) + "s)",
                    s.boxTokens > 0 ? NamedTextColor.WHITE : NamedTextColor.GRAY));
        }
        if (s != null && s.clone != null) {
            parts.add(Component.text("분신 " + Cool.format(Math.max(0, (s.cloneUntil - now) / 1000.0)) + "s · F 자리 바꾸기", NamedTextColor.WHITE));
        } else if (manager.get(player, Cool.AB) > 0) {
            parts.add(Component.text("분신 " + Cool.format(manager.get(player, Cool.AB)) + "s", NamedTextColor.GRAY));
        }
        if (manager.get(player, Cool.PS) > 0) {
            parts.add(Component.text("암습 " + Cool.format(manager.get(player, Cool.PS)) + "s", NamedTextColor.DARK_GRAY));
        }
        if (parts.isEmpty()) return null;
        Component bar = parts.get(0);
        for (int i = 1; i < parts.size(); i++) bar = bar.append(sep).append(parts.get(i));
        return bar;
    }

    // =========================================================================
    // 초기화 · 퇴장
    // =========================================================================

    /** 진행 중인 것 끝내기 (토큰은 남김) */
    private void stopActive(UUID uuid, State s) {
        Player p = plugin.getServer().getPlayer(uuid);
        if (s.aimTask != null) s.aimTask.cancel();
        s.aimTask = null;
        s.aim = AimKind.NONE;
        if (p != null) HotbarWheel.restore(p);
        s.passiveUntil = 0;
        s.cloneHideUntil = 0;
        if (s.qActive) {
            s.qActive = false;
            if (p != null) plugin.getAbilityManager().setCooldown(p, Cool.AC, Q_COOLDOWN.d());
        }
        endClone(p, s, true);
        if (p != null) {
            refreshHide(p, s);
            removeSpeed(p);
        }
        s.speedApplied = false;
        boxes.removeIf(b -> {
            if (!b.owner.equals(uuid)) return false;
            removeBox(b);
            return true;
        });
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s == null) return;
        // 능력을 바꿀 때 쿨타임을 걸지 않도록 분신은 먼저 정리
        if (s.cloneTask != null) s.cloneTask.cancel();
        s.cloneTask = null;
        if (s.clone != null) s.clone.remove();
        s.clone = null;
        s.cloneAt = 0;
        stopActive(uuid, s);
    }

    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s != null) stopActive(uuid, s);
        lastInventoryClick.remove(uuid);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : new HashMap<>(states).entrySet()) stopActive(en.getKey(), en.getValue());
        for (Box b : boxes) removeBox(b);
        boxes.clear();
    }
}
