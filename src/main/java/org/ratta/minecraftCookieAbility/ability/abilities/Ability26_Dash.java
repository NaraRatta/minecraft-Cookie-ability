package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Input;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 26번 - 고유능력 : 대시   (액션바: W A S D J P)
 *   글자 색: 사용 가능 = 연두색 / 쿨타임은 남은 비율에 따라 회색 → 빨강 → 주황 → 노랑 순으로 밝아짐
 *   모든 대시가 사용 가능해지면 1초 뒤 액션바를 숨김 (대시를 쓰면 다시 나타남)
 *   - A / S / D : 그 키를 누르고 0.7초 안에 달리기 키 → 왼쪽 / 뒤 / 오른쪽으로 대시
 *   - W         : 이미 달리고 있는 중에 달리기 키를 한 번 더 → 앞으로 대시 (W + 달리기로 달리기 시작하는 건 대시 아님)
 *   - J         : 이동키를 아무것도 안 누르고 점프 → 0.7초 안에 달리기 키 → 위로 6m 점프 (이 점프의 낙하 피해 없음)
 *   - P         : 쓰려는 대시가 쿨타임이면 대신 P 를 사용 (거리 50%)
 *   - 대시 거리 = 5칸 (점프는 6m) + 마법 15당 1m. 대시 중에는 1칸 높이 블록을 그대로 타고 넘어감
 *   - 각각 쿨타임 16초 (기술가속 적용). 하나를 쓰면 나머지 대시의 쿨타임이 1초씩 줄어듦
 *   - 대시 후 2초 안에 처음 주는 피해에 공격력 50% 추가 피해 (같은 공격에 더해지므로 무적시간에 씹히지 않음)
 */
public class Ability26_Dash implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(26, "sprint dash", "cooldown", 16.0, "각 대시 쿨타임");
    private static final Patch.Val REFUND = Patch.of(26, "sprint dash", "refund", 1.0, "하나를 쓰면 나머지 -1초");
    private static final Patch.Val DASH_DISTANCE = Patch.of(26, "sprint dash", "dash_distance", 5.0, "대시 거리 (칸)");
    private static final Patch.Val JUMP_HEIGHT = Patch.of(26, "sprint dash", "jump_height", 6.0, "점프 높이");
    private static final Patch.Val DIST_PER_AP = Patch.ofInt(26, "sprint dash", "dist_per_ap", 15, "마법 15당 +1m");
    private static final Patch.Val P_RATIO = Patch.of(26, "sprint dash", "p_ratio", 0.5, "P 사용 시 거리 50%");
    private static final Patch.Val COMBO_MS = Patch.ofInt(26, "sprint dash", "combo_ms", 700, "방향키·점프 후 달리기 키까지 허용 시간");
    private static final Patch.Val MAX_SKILL_HASTE = Patch.of(26, "sprint dash", "max_skill_haste", 90.0, "MAX_SKILL_HASTE");
    private static final Patch.Val BONUS_WINDOW_MS = Patch.ofInt(26, "passive", "bonus_window_ms", 2000, "대시 후 추가 피해 시간");
    private static final Patch.Val BONUS_RATIO = Patch.of(26, "passive", "bonus_ratio", 0.5, "공격력 50%");
    // ===== 여기까지 =====
    private static final long SPRINT_SETTLE_MS = 300;       // 달리기 시작 후 이 시간이 지나야 W 대시 인정
    private static final int DASH_TICKS = 6;                // 대시에 걸리는 틱
    private static final double DASH_LIFT = 0.25;           // 처음에 살짝(약 0.5칸) 띄우기
    private static final double STEP_BONUS = 0.5;           // 대시 중 오르는 높이 0.6 → 1.1칸
    private static final long HIDE_AFTER_MS = 1000;         // 전부 사용 가능해진 뒤 이 시간이 지나면 액션바 숨김

    private enum Key { W, A, S, D, J, P }

    private static final class State {
        final EnumMap<Key, Long> readyAt = new EnumMap<>(Key.class);
        final EnumMap<Key, Long> cooldownMs = new EnumMap<>(Key.class); // 마지막으로 걸린 쿨타임 길이 (색 계산용)
        boolean left, back, right, jump, sprint;     // 직전 입력
        long leftAt, backAt, rightAt, jumpAt;        // 마지막으로 누른 시각
        long sprintingSince;
        long bonusUntil;
        long noFallUntil;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey stepKey;
    private final Map<UUID, State> states = new HashMap<>();

    public Ability26_Dash(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.stepKey = new NamespacedKey(plugin, "ability26_step");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 26;
    }

    @Override
    public String name() {
        return "대시";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private boolean ready(State s, Key k) {
        return s.readyAt.getOrDefault(k, 0L) <= System.currentTimeMillis();
    }

    // =========================================================================
    // 입력 감지
    // =========================================================================

    @EventHandler
    public void onSprintToggle(PlayerToggleSprintEvent event) {
        if (event.isSprinting() && owns(event.getPlayer())) state(event.getPlayer()).sprintingSince = System.currentTimeMillis();
    }

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        State s = state(p);
        Input in = event.getInput();
        long now = System.currentTimeMillis();

        if (in.isLeft() && !s.left) s.leftAt = now;
        if (in.isBackward() && !s.back) s.backAt = now;
        if (in.isRight() && !s.right) s.rightAt = now;
        if (in.isJump() && !s.jump) s.jumpAt = now;
        boolean sprintPressed = in.isSprint() && !s.sprint;
        s.left = in.isLeft();
        s.back = in.isBackward();
        s.right = in.isRight();
        s.jump = in.isJump();
        s.sprint = in.isSprint();
        if (!sprintPressed) return;

        Key key = pickKey(p, s, in, now);
        if (key != null) tryDash(p, s, key);
    }

    private Key pickKey(Player p, State s, Input in, long now) {
        boolean noMove = !in.isForward() && !in.isBackward() && !in.isLeft() && !in.isRight();
        if (noMove && in.isJump() && now - s.jumpAt <= COMBO_MS.l()) return Key.J;

        // A·S·D 중 0.7초 안에 가장 최근에 누른 키
        Key best = null;
        long bestAt = 0;
        if (now - s.leftAt <= COMBO_MS.l() && s.leftAt > bestAt) { best = Key.A; bestAt = s.leftAt; }
        if (now - s.backAt <= COMBO_MS.l() && s.backAt > bestAt) { best = Key.S; bestAt = s.backAt; }
        if (now - s.rightAt <= COMBO_MS.l() && s.rightAt > bestAt) { best = Key.D; bestAt = s.rightAt; }
        if (best != null) return best;

        // 이미 달리는 중에 달리기 키를 한 번 더
        if (in.isForward() && p.isSprinting() && s.sprintingSince > 0 && now - s.sprintingSince >= SPRINT_SETTLE_MS) {
            return Key.W;
        }
        return null;
    }

    // =========================================================================
    // 대시
    // =========================================================================

    private void tryDash(Player p, State s, Key key) {
        Key used;
        double ratio;
        if (ready(s, key)) {
            used = key;
            ratio = 1.0;
        } else if (ready(s, Key.P)) {
            used = Key.P;
            ratio = P_RATIO.d();
        } else {
            return;
        }

        long now = System.currentTimeMillis();
        double haste = Math.max(0, Math.min(MAX_SKILL_HASTE.d(), StatBridge.getSkillHaste(p)));
        long cd = (long) (COOLDOWN.d() * (1 - haste / 100.0) * 1000);
        s.readyAt.put(used, now + cd);
        s.cooldownMs.put(used, cd);
        for (Key other : Key.values()) {
            if (other == used) continue;
            Long at = s.readyAt.get(other);
            if (at != null && at > now) s.readyAt.put(other, at - (long) (REFUND.d() * 1000));
        }
        s.bonusUntil = now + BONUS_WINDOW_MS.l();

        double extra = Math.floor(StatBridge.getMagic(p) / DIST_PER_AP.i());
        if (key == Key.J) {
            double height = (JUMP_HEIGHT.d() + extra) * ratio;
            Vector v = p.getVelocity();
            v.setY(AbilityUtil.upwardSpeedForHeight(height));
            p.setVelocity(v);
            s.noFallUntil = now + 5000;
            p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 12, 0.3, 0.05, 0.3, 0.05);
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1.0f, 1.2f);
            return;
        }

        Vector forward = AbilityUtil.horizontalForward(p);
        Vector right = AbilityUtil.horizontalRight(p);
        Vector dir = switch (key) {
            case A -> right.clone().multiply(-1);
            case D -> right.clone();
            case S -> forward.clone().multiply(-1);
            default -> forward.clone();
        };
        dash(p, dir, (DASH_DISTANCE.d() + extra) * ratio);
    }

    private void dash(Player p, Vector dir, double distance) {
        AttributeInstance step = p.getAttribute(Attribute.STEP_HEIGHT);
        if (step != null) {
            removeStep(step);
            step.addModifier(new AttributeModifier(stepKey, STEP_BONUS, AttributeModifier.Operation.ADD_NUMBER));
        }
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 0.8f, 1.4f);
        double perTick = distance / DASH_TICKS;
        UUID uuid = p.getUniqueId();

        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player pl = plugin.getServer().getPlayer(uuid);
                if (pl == null || t >= DASH_TICKS) {
                    cancel();
                    // 끝나고 조금 뒤에 오르는 높이 원래대로
                    plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                        Player q = plugin.getServer().getPlayer(uuid);
                        if (q == null) return;
                        AttributeInstance st = q.getAttribute(Attribute.STEP_HEIGHT);
                        if (st != null) removeStep(st);
                    }, 4L);
                    return;
                }
                Vector v = dir.clone().multiply(perTick);
                v.setY(t == 0 ? DASH_LIFT : Math.min(pl.getVelocity().getY(), 0.1));
                pl.setVelocity(v);
                pl.getWorld().spawnParticle(Particle.CLOUD, pl.getLocation().add(0, 0.2, 0), 2, 0.2, 0.05, 0.2, 0.01);
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void removeStep(AttributeInstance step) {
        for (AttributeModifier mod : new ArrayList<>(step.getModifiers())) {
            if (mod.getKey().equals(stepKey)) step.removeModifier(mod);
        }
    }

    // =========================================================================
    // 대시 후 추가 피해 · 점프 낙하 피해 없음
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDealDamage(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) damager = shooter;
        if (!(damager instanceof Player p) || event.getEntity() == p) return;
        State s = states.get(p.getUniqueId());
        if (s == null || s.bonusUntil < System.currentTimeMillis() || !owns(p)) return;
        s.bonusUntil = 0; // 한 번만
        event.setDamage(event.getDamage() + StatBridge.getAttackDamage(p) * BONUS_RATIO.d());
        p.getWorld().spawnParticle(Particle.CRIT, event.getEntity().getLocation().add(0, 1, 0), 10, 0.3, 0.3, 0.3, 0.2);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.noFallUntil > System.currentTimeMillis()) {
            event.setCancelled(true);
            s.noFallUntil = 0;
        }
    }

    // =========================================================================
    // 액션바 (항상 표시)
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        if (lastNotReady(state(player)) + HIDE_AFTER_MS > System.currentTimeMillis()) manager.showActionBar(player);
    }

    /** 가장 늦게 쿨타임이 끝나는(끝난) 시각 */
    private static long lastNotReady(State s) {
        long latest = 0;
        for (long at : s.readyAt.values()) latest = Math.max(latest, at);
        return latest;
    }

    /** 남은 쿨타임 비율에 따른 색: 많이 남음 회색 → 빨강 → 주황 → 노랑, 사용 가능 연두 */
    private static net.kyori.adventure.text.format.TextColor colorOf(State s, Key k) {
        long now = System.currentTimeMillis();
        long at = s.readyAt.getOrDefault(k, 0L);
        if (at <= now) return NamedTextColor.GREEN;
        double total = Math.max(1, s.cooldownMs.getOrDefault(k, (long) (COOLDOWN.d() * 1000)));
        double left = (at - now) / total;
        if (left > 0.75) return NamedTextColor.GRAY;
        if (left > 0.5) return NamedTextColor.RED;
        if (left > 0.25) return net.kyori.adventure.text.format.TextColor.color(0xFFA500); // 주황
        return NamedTextColor.YELLOW;
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = state(player);
        if (lastNotReady(s) + HIDE_AFTER_MS <= System.currentTimeMillis()) return null; // 전부 사용 가능 → 숨김
        Component bar = Component.empty();
        boolean first = true;
        for (Key k : Key.values()) {
            if (!first) bar = bar.append(Component.text(" "));
            first = false;
            bar = bar.append(Component.text(k.name(), colorOf(s, k)));
        }
        return bar;
    }

    @Override
    public void clear(UUID uuid) {
        onQuit(uuid);
        states.remove(uuid);   // 능력을 새로 받으면 대시 쿨타임도 모두 초기화
    }

    /** 다시 들어오면 나가 있던 시간만큼 대시 쿨타임을 미룸 */
    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s == null) return;
        long quit = System.currentTimeMillis() - offlineMs;
        s.readyAt.replaceAll((k, at) -> at > quit ? at + offlineMs : at);
    }

    /** 나갈 때 : 입력 상태만 정리하고 대시 쿨타임은 남김 */
    @Override
    public void onQuit(UUID uuid) {
        Player p = plugin.getServer().getPlayer(uuid);
        if (p != null) {
            AttributeInstance step = p.getAttribute(Attribute.STEP_HEIGHT);
            if (step != null) removeStep(step);
        }
        // 쿨타임 기록은 남겨 둠 (나갔다 와도 유지) — 능력을 바꾸면 의미 없으므로 상태만 정리
        State s = states.get(uuid);
        if (s != null) {
            s.left = s.back = s.right = s.jump = s.sprint = false;
            s.bonusUntil = 0;
        }
    }
}
