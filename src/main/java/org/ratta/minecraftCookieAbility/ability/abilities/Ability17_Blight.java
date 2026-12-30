package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 17번 - 고유능력 : 치명적인 질주   [공격: 우클릭 + F]  (블라이트 참고)
 *   돌진은 처음엔 빠르고 갈수록 서서히 느려짐 (재돌진하면 다시 처음 속도)
 *   바라보는 방향으로 빠르게 돌진. 방향은 시선을 따라 초당 최대 60도까지 꺾임.
 *   - 벽에 부딪히지 않고 4초 + 마법 1당 0.1초 동안 달리면 종료
 *   - 벽에 부딪히면 잠깐 멈추고, 2.5초 안에 F 를 누르면 다시 돌진
 *   - 토큰 5개 : 돌진 한 번마다 1개 소모 (처음 돌진 포함). 5개가 모두 차 있어야 처음 시전 가능.
 *     1개당 4초씩 충전 (cool_ab = 다음 토큰까지), 5개 다 차면 효과음 + UI 사라짐
 *   - 능력 중(재돌진 대기 포함) 좌클릭 : 평타와 다른 전용 공격 — 바라보는 방향 길이 평타 사거리 ×2 · 폭 1.4m 안 모두에게 공격력 400%
 *     → 맞든 안 맞든 능력 바로 종료. 첫 돌진 (과 그 뒤 재돌진 대기) 중에는 공격 X (2026-12-04 메모)
 *   - 벽에 부딪히면 재돌진할 수 있는 남은 시간을 액션바 막대로 보여 줌
 *   - 돌진 중(재돌진 대기 포함) 받은 피해의 90% 회복, 물 위를 걸을 수 있음, 화염 저항, 저항 II
 *   - 끝나면 구속 II · 실명 2초. 구속·실명 상태에서는 처음 시전 불가
 *   - 끝난 뒤 부작용 2초 동안에도 받은 피해 90% 회복 (2026-12-07 사용자)
 */
public class Ability17_Blight implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MAX_TOKENS = Patch.ofInt(17, "right F", "max_tokens", 5, "토큰 (돌진 한 번 = 1개)");
    private static final Patch.Val TOKEN_RECHARGE = Patch.of(17, "right F", "token_recharge", 4.0, "1개당 충전 (cool_ab)");
    private static final Patch.Val SPEED = Patch.of(17, "right F", "speed", 0.75, "돌진 시작 속도 (블록/틱)");
    private static final Patch.Val END_SPEED_RATIO = Patch.of(17, "right F", "end_speed_ratio", 0.35, "끝날 때는 시작 속도의 35% 까지 서서히 느려짐");
    private static final Patch.Val TURN_PER_TICK = Patch.of(17, "right F", "turn_per_tick", 3.0, "틱당 최대 선회 (도) → 초당 60도");
    private static final Patch.Val BASE_DURATION = Patch.of(17, "right F", "base_duration", 4.0, "한 번 돌진 최대 시간");
    private static final Patch.Val DURATION_PER_AP = Patch.of(17, "right F", "duration_per_ap", 0.1, "마법 1당 +0.1초");
    private static final Patch.Val REDASH_WINDOW_MS = Patch.ofInt(17, "right F", "redash_window_ms", 2500, "벽 충돌 후 재돌진 가능 시간");
    private static final Patch.Val HEAL_RATIO = Patch.of(17, "right F", "heal_ratio", 0.9, "받은 피해 90% 회복");
    private static final Patch.Val END_DEBUFF_TICKS = Patch.ofInt(17, "right F", "end_debuff_ticks", 40, "끝난 뒤 구속 II · 실명 2초");
    private static final Patch.Val SLASH_RATIO = Patch.of(17, "left slash", "slash_ratio", 3.0, "좌클릭 광역 = 공격력 300% (2026-12-07 사용자 : 400 → 300%)");
    private static final Patch.Val SLASH_REACH_MULT = Patch.of(17, "left slash", "slash_reach_mult", 2.0, "길이 = 평타 사거리 × 2");
    private static final Patch.Val SLASH_HALF_WIDTH = Patch.of(17, "left slash", "slash_half_width", 0.7, "폭 1.4m (2026-12-04 메모)");
    // ===== 여기까지 =====

    private enum Phase { DASH, WAIT }

    private static final class Rush {
        Phase phase = Phase.DASH;
        int dashIndex = 0;          // 0 = 첫 돌진
        long phaseStart;
        Vector dir;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Rush> rushes = new HashMap<>();
    private final Map<UUID, Integer> tokens = new HashMap<>();
    private final Map<UUID, Long> afterUntil = new HashMap<>();     // 부작용 동안도 90% 회복

    public Ability17_Blight(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 17;
    }

    @Override
    public String name() {
        return "치명적인 질주";
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        Rush rush = rushes.get(player.getUniqueId());
        if (rush != null) {
            // 재돌진 대기 중이면 F 만 눌러도 다시 돌진 (토큰 1개)
            if (rush.phase == Phase.WAIT && tokens(player) > 0) {
                useToken(player, manager);
                startDash(player, rush, rush.dashIndex + 1);
            }
            return true;
        }
        if (!AbilityUtil.isAttackCombo(manager, player)) return false;
        if (tokens(player) < MAX_TOKENS.i()) {
            manager.flashError(player, "토큰이 모두 차야 사용할 수 있습니다");
            return true;
        }
        if (player.hasPotionEffect(PotionEffectType.SLOWNESS) || player.hasPotionEffect(PotionEffectType.BLINDNESS)) {
            manager.flashError(player, "구속·실명 상태에서는 사용할 수 없습니다");
            return true;
        }
        Rush r = new Rush();
        rushes.put(player.getUniqueId(), r);
        useToken(player, manager);
        startDash(player, r, 0);
        manager.showActionBar(player);
        return true;
    }

    private int tokens(Player player) {
        return tokens.getOrDefault(player.getUniqueId(), MAX_TOKENS.i());
    }

    private void useToken(Player player, AbilityManager manager) {
        int t = tokens(player);
        if (t >= MAX_TOKENS.i()) manager.setCooldown(player, Cool.AB, TOKEN_RECHARGE.d());   // 가득 차 있었으면 지금부터 충전
        tokens.put(player.getUniqueId(), t - 1);
    }

    /** 능력 중 좌클릭 : 평타 사거리 ×2 범위 광역 400% → 바로 종료 */
    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        Rush rush = rushes.get(player.getUniqueId());
        if (rush == null) return false;
        if (rush.dashIndex == 0) return true;                 // 첫 돌진 중에는 공격 X (평타도 막음)
        slash(player);
        end(player, rush, manager);
        return true;
    }

    private void slash(Player player) {
        AttributeInstance reachAttr = player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        double length = (reachAttr == null ? 3.0 : reachAttr.getValue()) * SLASH_REACH_MULT.d();
        Location at = player.getEyeLocation();
        Vector dir = at.getDirection().normalize();
        Vector a = at.toVector(), b = a.clone().add(dir.clone().multiply(length));
        World w = player.getWorld();
        double damage = StatBridge.getAttackDamage(player) * SLASH_RATIO.d();
        for (LivingEntity e : w.getNearbyLivingEntities(at.clone().add(dir.clone().multiply(length / 2)), length / 2 + 2)) {
            if (!AbilityUtil.canHit(player, e) || AbilityUtil.distanceToSegment(a, b, e) > SLASH_HALF_WIDTH.d()) continue;
            e.setNoDamageTicks(0);
            try (var look = DamageLook.special(player)) {
                AbilityUtil.abilityDamage(e, damage, player);
            }
        }
        player.swingMainHand();
        for (double d = 0.8; d <= length; d += 0.8) {
            Location pt = at.clone().add(dir.clone().multiply(d));
            w.spawnParticle(Particle.SWEEP_ATTACK, pt, 1);
            w.spawnParticle(Particle.SQUID_INK, pt, 3, 0.25, 0.25, 0.25, 0.02);
        }
        w.playSound(at, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.2f, 0.6f);
        w.playSound(at, Sound.ENTITY_RAVAGER_ATTACK, 1.0f, 0.8f);
    }

    private void startDash(Player player, Rush rush, int index) {
        rush.phase = Phase.DASH;
        rush.dashIndex = index;
        rush.phaseStart = System.currentTimeMillis();
        rush.dir = AbilityUtil.horizontalForward(player);
        player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 40, 0, false, false));
        player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 40, 1, false, false));
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 0.8f, 1.4f);
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    /** AbilityManager 의 타이머는 2틱(0.1초)마다 → 한 번에 2틱만큼 움직임 */
    @Override
    public void onTick(Player player, AbilityManager manager) {
        // 토큰 충전 : 1개당 4초, 5개 다 차면 효과음 (UI 는 actionBar 가 null 이 되어 사라짐)
        int t = tokens(player);
        if (t < MAX_TOKENS.i() && manager.isReady(player, Cool.AB)) {
            t++;
            tokens.put(player.getUniqueId(), t);
            if (t < MAX_TOKENS.i()) manager.setCooldown(player, Cool.AB, TOKEN_RECHARGE.d());
            else player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.6f);
        }
        Rush rush = rushes.get(player.getUniqueId());
        if (rush == null) {
            if (t < MAX_TOKENS.i()) manager.showActionBar(player);
            return;
        }
        long now = System.currentTimeMillis();
        manager.showActionBar(player);

        // 효과 유지 (재돌진 대기 포함)
        player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 10, 0, false, false));
        player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 10, 1, false, false));
        walkOnWater(player);

        if (rush.phase == Phase.WAIT) {
            if (now - rush.phaseStart > REDASH_WINDOW_MS.l() || tokens(player) <= 0) end(player, rush, manager);
            return;
        }

        double duration = BASE_DURATION.d() + StatBridge.getMagic(player) * DURATION_PER_AP.d();
        double progress = (now - rush.phaseStart) / (duration * 1000);
        if (progress > 1) {
            end(player, rush, manager);
            return;
        }
        double speed = SPEED.d() * (1 - (1 - END_SPEED_RATIO.d()) * progress); // 갈수록 느려짐

        // 시선 쪽으로 최대 6도(2틱) 꺾기
        Vector want = AbilityUtil.horizontalForward(player);
        rush.dir = turnToward(rush.dir, want, Math.toRadians(TURN_PER_TICK.d() * 2));

        // 벽 충돌
        if (hitsWall(player, rush.dir, speed)) {
            player.setVelocity(new Vector(0, player.getVelocity().getY(), 0));
            // 쾅! 하고 부딪히는 소리
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, 1.0f, 0.7f);
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_BIG_FALL, 1.0f, 0.8f);
            player.getWorld().spawnParticle(Particle.BLOCK, player.getLocation().add(rush.dir.clone().multiply(0.6)).add(0, 1, 0),
                    20, 0.3, 0.4, 0.3, Material.STONE.createBlockData());
            if (tokens(player) <= 0) {
                end(player, rush, manager);
            } else {
                rush.phase = Phase.WAIT;
                rush.phaseStart = now;
            }
            return;
        }

        Vector v = rush.dir.clone().multiply(speed);
        v.setY(player.getVelocity().getY());
        // 1칸 턱은 살짝 뛰어서 넘어감
        if (player.isOnGround() && !AbilityUtil.canFit(player.getWorld(), player.getBoundingBox(), rush.dir.clone().multiply(speed))) {
            v.setY(0.42);
        }
        player.setVelocity(v);
        player.getWorld().spawnParticle(Particle.SQUID_INK, player.getLocation().add(0, 0.6, 0), 3, 0.2, 0.2, 0.2, 0.01);
    }

    private static Vector turnToward(Vector from, Vector to, double maxRad) {
        double a1 = Math.atan2(from.getZ(), from.getX());
        double a2 = Math.atan2(to.getZ(), to.getX());
        double diff = Math.atan2(Math.sin(a2 - a1), Math.cos(a2 - a1));
        double a = a1 + Math.max(-maxRad, Math.min(maxRad, diff));
        return new Vector(Math.cos(a), 0, Math.sin(a));
    }

    /** 다음 이동 위치에 몸이 들어가지 않으면 벽 (1칸 높이 계단은 넘어감) */
    private static boolean hitsWall(Player player, Vector dir, double speed) {
        BoundingBox body = player.getBoundingBox();
        Vector step = dir.clone().multiply(speed);
        World world = player.getWorld();
        if (AbilityUtil.canFit(world, body, step)) return false;
        return !AbilityUtil.canFit(world, body, step.clone().add(new Vector(0, 1.05, 0)));
    }

    /** 물 위 걷기: 발밑이 물이면 수면 위로 받쳐 줌 */
    private static void walkOnWater(Player player) {
        Location feet = player.getLocation();
        Block at = feet.getBlock();
        Block below = feet.clone().subtract(0, 0.1, 0).getBlock();
        if (at.getType() == Material.WATER) {
            Vector v = player.getVelocity();
            v.setY(0.25);
            player.setVelocity(v);
        } else if (below.getType() == Material.WATER) {
            Vector v = player.getVelocity();
            if (v.getY() < 0) v.setY(0);
            player.setVelocity(v);
            player.setFallDistance(0);
        }
    }

    private void end(Player player, Rush rush, AbilityManager manager) {
        rushes.remove(player.getUniqueId());
        afterUntil.put(player.getUniqueId(), System.currentTimeMillis() + END_DEBUFF_TICKS.i() * 50L);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, END_DEBUFF_TICKS.i(), 1));
        player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, END_DEBUFF_TICKS.i(), 0));
        manager.showActionBar(player);
    }

    // =========================================================================
    // 피해
    // =========================================================================

    /** 돌진 중 + 끝난 뒤 부작용 2초 동안 받은 피해의 90% 회복 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        Long after = afterUntil.get(player.getUniqueId());
        boolean inAfter = after != null && System.currentTimeMillis() < after;
        if (!rushes.containsKey(player.getUniqueId()) && !inAfter) return;
        double heal = event.getFinalDamage() * HEAL_RATIO.d();
        if (heal <= 0) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && !player.isDead()) player.heal(heal);
        });
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Rush rush = rushes.get(player.getUniqueId());
        int t = tokens(player);
        if (rush != null) {
            String attack = rush.dashIndex == 0 ? "" : "  |  좌클릭: 베기";
            if (rush.phase == Phase.WAIT) {
                double leftMs = Math.max(0, REDASH_WINDOW_MS.l() - (System.currentTimeMillis() - rush.phaseStart));
                int filled = (int) Math.ceil(leftMs / REDASH_WINDOW_MS.l() * 10);
                return Component.text()
                        .append(Component.text("F 재돌진 ", NamedTextColor.YELLOW))
                        .append(Component.text("▮".repeat(filled), NamedTextColor.GREEN))
                        .append(Component.text("▮".repeat(10 - filled), NamedTextColor.DARK_GRAY))
                        .append(Component.text(" " + Cool.format(leftMs / 1000.0) + "s  토큰 " + t + "/" + MAX_TOKENS.i() + attack, NamedTextColor.GRAY))
                        .build();
            }
            return Component.text("돌진 중  토큰 " + t + "/" + MAX_TOKENS.i() + attack, NamedTextColor.GREEN);
        }
        if (t >= MAX_TOKENS.i()) return null;
        return Component.text("치명적인 질주 " + t + "/" + MAX_TOKENS.i() + "  (다음 " + Cool.format(manager.get(player, Cool.AB)) + "s)",
                NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        rushes.remove(uuid);
        afterUntil.remove(uuid);
        tokens.remove(uuid);
    }

    /** 나갈 때 : 돌진만 끝내고 토큰 개수는 남김 (충전 시간은 쿨타임 칸이라 나가 있는 동안 멈춤) */
    @Override
    public void onQuit(UUID uuid) {
        rushes.remove(uuid);
        afterUntil.remove(uuid);
    }
}
