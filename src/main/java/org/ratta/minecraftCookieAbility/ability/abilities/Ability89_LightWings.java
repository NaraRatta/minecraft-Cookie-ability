package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WingFlight;
import org.ratta.minecraftCookieAbility.ability.Wings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 89번 - 빛의 날개 (Claude, 2026-12-02 / 기술 6개 : 2026-12-03)
 *   [앉기 + F] 빛의 날개 꺼내기 · 넣기, 비행 · 활공 · 배고픔 = 공통 규칙 (WingFlight)
 *   [날개를 꺼낸 채 무기 들고 우클릭] 7초 동안 활성화 + 바로 간파 베기. 다시 누를 때마다 다음 기술, 간격 0.3초 (공격속도 영향, 표시 X)
 *     3초 미만 남았을 때 쓰면 +0.5초 (3초까지만). 끝나면 최대 체력 5% + 마법 10당 1 회복 + 쿨타임 12초. 날개를 넣으면 바로 끝 (회복 X, 쿨타임 O)
 *     사거리 (2026-12-06) : 간파 베기 5.75m · 간파 찌르기 9.5m · 유성 올리기 / 단죄 3.25m + 내 공격 사거리 (아래 숫자는 처음 기준)
 *     1 간파 베기   : 바라보는 쪽 120도, 6m + 마법 30당 1m, 100%
 *     2 간파 찌르기 : 급류처럼 돌며 9m + 마법 5당 1m, 지나간 대상 125%. 0.3초 동안 피해 면역
 *     3 유성 올리기 : 폭 1.5m · 길이 4m + 마법 30당 1m, 50% + 위로 6m
 *     4 유성 찌르기 : 1초 동안 0.1초마다 (공격속도 영향) 10%, 공격 사거리의 150%. 찌르는 동안 다음 기술 X
 *     5 단죄        : 범위 = 유성 올리기, 150%. 공중 대상은 떨어뜨리고 50% 더 (225%)
 *     6 단죄의 성흔 : (9m + 내 공격 사거리) 안 바닥에 X 를 남기고 바로 순간이동, 칼이 꽂히며 폭 (지름) 2.5m + 마법 28당 1m 안 200%. 쓰면 바로 끝 (회복 O)
 *   [패시브] 능력으로 피해를 주면 10초 동안 나는 배고픔 카운트가 멈춤 (2026-12-05)
 */
public class Ability89_LightWings extends WingFlight {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val HUNGER_PAUSE_MS = Patch.ofInt(89, "passive", "hunger_pause_ms", 10_000, "HUNGER_PAUSE_MS");
    private static final Patch.Val COOLDOWN = Patch.of(89, "wing right", "cooldown", 12, "2026-12-05 : 최대 체력 5% + 마법 10당 1");
    private static final Patch.Val DURATION_MS = Patch.ofInt(89, "wing right", "duration_ms", 7000, "DURATION_MS");
    private static final Patch.Val EXTEND_BELOW_MS = Patch.ofInt(89, "wing right", "extend_below_ms", 3000, "EXTEND_BELOW_MS");
    private static final Patch.Val EXTEND_MS = Patch.ofInt(89, "wing right", "extend_ms", 500, "EXTEND_MS");
    private static final Patch.Val GAP_MS = Patch.ofInt(89, "wing right", "gap_ms", 300, "GAP_MS");
    private static final Patch.Val HEAL = Patch.of(89, "wing right", "heal", 0.05, "2026-12-05 : 최대 체력 5% + 마법 10당 1");
    private static final Patch.Val HEAL_PER_AP = Patch.of(89, "wing right", "heal_per_ap", 10, "2026-12-05 : 최대 체력 5% + 마법 10당 1");
    private static final Patch.Val RANGE_MULT = Patch.of(89, "wing right", "range_mult", 1.25, "2026-12-05 : 사거리 = 마법 대신 기본의 +25% (지금은 성흔 지름만)");
    private static final Patch.Val GUARD_MS = Patch.ofInt(89, "wing right", "guard_ms", 300, "2번 (간파 찌르기) 말고 기술을 쓰면 0.3초 동안 받는 피해 −50%");
    private static final Patch.Val GUARD_MULT = Patch.of(89, "wing right", "guard_mult", 0.5, "GUARD_MULT");
    private static final Patch.Val SLASH_RATIO = Patch.of(89, "1 slash", "slash_ratio", 1.1, "2026-12-04 메모 : 기술 1 ~ 6 = 110 · 160 · 70 · 13.5 · 175 · 225%, 사거리 모두 +1m");
    private static final Patch.Val SLASH_PLUS = Patch.of(89, "1 slash", "slash_plus", 5.75, "SLASH_PLUS");
    private static final Patch.Val SLASH_RANGE = Patch.of(89, "1 slash", "slash_range", 7, "두께 ±1.5m — 임의로 정한 값");
    private static final Patch.Val SLASH_PER_AP = Patch.of(89, "1 slash", "slash_per_ap", 30, "두께 ±1.5m — 임의로 정한 값");
    private static final Patch.Val SLASH_HALF_DEG = Patch.of(89, "1 slash", "slash_half_deg", 60, "두께 ±1.5m — 임의로 정한 값");
    private static final Patch.Val SLASH_THICK = Patch.of(89, "1 slash", "slash_thick", 1.5, "두께 ±1.5m — 임의로 정한 값");
    private static final Patch.Val DASH_RATIO = Patch.of(89, "2 dash", "dash_ratio", 1.6, "속도 — 임의로 정한 값");
    private static final Patch.Val DASH_PLUS = Patch.of(89, "2 dash", "dash_plus", 9.5, "DASH_PLUS");
    private static final Patch.Val DASH = Patch.of(89, "2 dash", "dash", 10, "속도 — 임의로 정한 값");
    private static final Patch.Val DASH_PER_AP = Patch.of(89, "2 dash", "dash_per_ap", 5, "속도 — 임의로 정한 값");
    private static final Patch.Val DASH_SPEED = Patch.of(89, "2 dash", "dash_speed", 1.2, "속도 — 임의로 정한 값");
    private static final Patch.Val DASH_REACH = Patch.of(89, "2 dash", "dash_reach", 0.6, "지나가며 맞는 여유 — 임의로 정한 값");
    private static final Patch.Val IMMUNE_MS = Patch.ofInt(89, "2 dash", "immune_ms", 300, "IMMUNE_MS");
    private static final Patch.Val RISE_RATIO = Patch.of(89, "3 meteor rise", "rise_ratio", 0.7, "RISE_RATIO");
    private static final Patch.Val RISE_HEIGHT = Patch.of(89, "3 meteor rise", "rise_height", 6, "RISE_HEIGHT");
    private static final Patch.Val METEOR_PLUS = Patch.of(89, "3 meteor rise", "meteor_plus", 3.25, "METEOR_PLUS");
    private static final Patch.Val METEOR_LEN = Patch.of(89, "3 meteor rise", "meteor_len", 5, "위아래 ±2m — 임의로 정한 값");
    private static final Patch.Val METEOR_PER_AP = Patch.of(89, "3 meteor rise", "meteor_per_ap", 30, "위아래 ±2m — 임의로 정한 값");
    private static final Patch.Val METEOR_HALF = Patch.of(89, "3 meteor rise", "meteor_half", 0.75, "위아래 ±2m — 임의로 정한 값");
    private static final Patch.Val METEOR_TALL = Patch.of(89, "3 meteor rise", "meteor_tall", 2, "위아래 ±2m — 임의로 정한 값");
    private static final Patch.Val THRUST_RATIO = Patch.of(89, "4 thrust", "thrust_ratio", 0.135, "THRUST_RATIO");
    private static final Patch.Val THRUST_TICKS = Patch.ofInt(89, "4 thrust", "thrust_ticks", 20, "THRUST_TICKS");
    private static final Patch.Val THRUST_EVERY = Patch.of(89, "4 thrust", "thrust_every", 2, "THRUST_EVERY");
    private static final Patch.Val THRUST_REACH = Patch.of(89, "4 thrust", "thrust_reach", 1.5, "THRUST_REACH");
    private static final Patch.Val THRUST_PLUS = Patch.of(89, "4 thrust", "thrust_plus", 1, "THRUST_PLUS");
    private static final Patch.Val JUDGE_RATIO = Patch.of(89, "5 judge", "judge_ratio", 1.75, "JUDGE_RATIO");
    private static final Patch.Val JUDGE_AIR = Patch.of(89, "5 judge", "judge_air", 1.5, "JUDGE_AIR");
    private static final Patch.Val JUDGE_DROP = Patch.of(89, "5 judge", "judge_drop", 2.0, "JUDGE_DROP");
    private static final Patch.Val STIGMA_RATIO = Patch.of(89, "6 stigma", "stigma_ratio", 2.25, "STIGMA_RATIO");
    private static final Patch.Val STIGMA_BASE = Patch.of(89, "6 stigma", "stigma_base", 9, "순간이동 거리 = 9m + 내 공격 사거리 (2026-12-05, 기본 3 → 12m)");
    private static final Patch.Val STIGMA_WIDTH = Patch.of(89, "6 stigma", "stigma_width", 2.5, "STIGMA_WIDTH");
    private static final Patch.Val STIGMA_PER_AP = Patch.of(89, "6 stigma", "stigma_per_ap", 28, "STIGMA_PER_AP");
    // ===== 여기까지 =====

    /** 능력 피해를 주면 배고픔 카운트 10초 멈춤 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAbilityHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p) || event.getEntity() == p || !AbilityUtil.isDealingAbilityDamage()) return;
        if (plugin.getAbilityManager() == null || plugin.getAbilityManager().getAbility(p) != this) return;
        pauseHunger(p, HUNGER_PAUSE_MS.l());
    }

    private static final String[] NAMES = {"간파 베기", "간파 찌르기", "유성 올리기", "유성 찌르기", "단죄", "단죄의 성흔"};
    // 2026-12-06 사용자 : 사거리 = 기본 + 내 공격 사거리 (공격 사거리 3m 일 때 예전과 같은 8.75 · 12.5 · 6.25m)
    private final Map<UUID, Long> guard = new HashMap<>();
    private static final int STIGMA_FALL = 4;                    // 칼이 꽂히는 시간 0.2초 — 임의로 정한 값
    private static final double STIGMA_TALL = 3;                 // 성흔 높이 — 임의로 정한 값
    private static final TextColor LIGHT = TextColor.color(0xFFE48A);
    private static final Particle.DustOptions GOLD = new Particle.DustOptions(Color.fromRGB(0xFFD84A), 1.2f);
    private static final Particle.DustOptions WHITE = new Particle.DustOptions(Color.fromRGB(0xFFF6D8), 1.0f);

    private static final class Skill {
        int next;                    // 다음에 나갈 기술 (0~5)
        long until, nextUse;
        Dash dash;
        int thrustLeft;
        double thrustClock;
        double thrustAtk;
        ItemStack thrustWeapon;
    }

    private static final class Dash {
        Vector dir;
        double left;
        double atk;
        ItemStack weapon;
        final Set<UUID> hit = new HashSet<>();
    }

    private final Map<UUID, Skill> skills = new HashMap<>();
    private final Map<UUID, Long> immune = new HashMap<>();
    private final List<ItemDisplay> swords = new ArrayList<>();

    public Ability89_LightWings(MinecraftCookieAbility plugin) {
        super(plugin, Wings.LIGHT, Sound.ITEM_ARMOR_EQUIP_ELYTRA, 0xFFE48A, NAMES[0]);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID id : new ArrayList<>(skills.keySet())) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) tickSkill(p, skills.get(id));
                else skills.remove(id);
            }
        }, 1L, 1L);
    }

    @Override
    public int id() {
        return 89;
    }

    @Override
    public String name() {
        return "빛의 날개";
    }

    @Override
    protected boolean moving(Player p) {
        Skill s = skills.get(p.getUniqueId());
        return s != null && s.dash != null;
    }

    @Override
    protected Component rightBar(Player p) {
        Skill s = skills.get(p.getUniqueId());
        if (s != null) {                                           // 남은 시간 | 다음 기술
            double left = Math.max(0, (s.until - System.currentTimeMillis()) / 1000.0);
            return Component.text(Cool.format(left), NamedTextColor.WHITE).append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(Component.text(NAMES[s.next], LIGHT));
        }
        double cd = plugin.getAbilityManager().get(p, Cool.AC);
        return cd > 0 ? Component.text(NAMES[0] + " " + Cool.format(cd) + "s", NamedTextColor.GRAY) : Component.text(NAMES[0], NamedTextColor.WHITE);
    }

    // ----- 순서 · 시간 -----

    @Override
    public boolean onRightClick(Player p, AbilityManager manager) {
        UUID id = p.getUniqueId();
        if (!worn(id) || !weapon(AbilityUtil.mainHand(p))) return false;
        Skill s = skills.get(id);
        long now = System.currentTimeMillis();
        if (Root.isDisarmed(p) || p.isInsideVehicle()) return true;
        if (s == null) {
            if (!manager.isReady(p, Cool.AC)) {
                if (manager.isFreshRightClick(p)) manager.coolSound(p);
                return true;
            }
            s = new Skill();
            s.until = now + DURATION_MS.l();
            skills.put(id, s);
        }
        if (now < s.nextUse || s.dash != null || s.thrustLeft > 0) return true;
        int step = s.next;
        if (!cast(p, s, step, manager)) return true;
        if (step == NAMES.length - 1) {
            finish(p, true);
            return true;
        }
        s.next = step + 1;
        s.nextUse = now + AbilityUtil.attackInterval(p, GAP_MS.l());
        long left = s.until - now;
        if (left < EXTEND_BELOW_MS.l()) s.until = now + Math.min(EXTEND_BELOW_MS.l(), left + EXTEND_MS.l());
        manager.showActionBar(p);
        return true;
    }

    private boolean cast(Player p, Skill s, int step, AbilityManager manager) {
        double atk = StatBridge.getAttackDamage(p);
        ItemStack weapon = AbilityUtil.mainHand(p).clone();
        switch (step) {
            case 0 -> slash(p, atk, weapon, SLASH_PLUS.d() + reach(p));
            case 1 -> {
                if (Root.isRooted(p) || !airborne(p)) return false;
                stopBoost(p);
                Dash d = new Dash();
                d.dir = p.getEyeLocation().getDirection().normalize();
                d.left = DASH_PLUS.d() + reach(p);
                d.atk = atk;
                d.weapon = weapon;
                s.dash = d;
                immune.put(p.getUniqueId(), System.currentTimeMillis() + IMMUNE_MS.l());
                p.startRiptideAttack((int) Math.ceil(d.left / DASH_SPEED.d()) + 1, 0f, new ItemStack(Material.TRIDENT));      // 회전 모습만 (피해 0)
                p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_2, 0.9f, 1.3f);
            }
            case 2 -> rise(p, atk, weapon, METEOR_PLUS.d() + reach(p));
            case 3 -> {
                s.thrustLeft = THRUST_TICKS.i();
                s.thrustClock = THRUST_EVERY.d();
                s.thrustAtk = atk;
                s.thrustWeapon = weapon;
            }
            case 4 -> judge(p, atk, weapon, METEOR_PLUS.d() + reach(p));
            default -> {
                Location at = Root.isRooted(p) ? null : AbilityUtil.findFloor(p, stigmaRange(p));
                if (at == null) {
                    if (manager.isFreshRightClick(p)) manager.flashError(p, "바닥 지정 불가");
                    return false;
                }
                stigma(p, at, atk, weapon, STIGMA_WIDTH.d() * RANGE_MULT.d() / 2);
            }
        }
        if (step != 1) {
            p.swingMainHand();
            guard.put(p.getUniqueId(), System.currentTimeMillis() + GUARD_MS.l());
        }
        return true;
    }

    private void tickSkill(Player p, Skill s) {
        UUID id = p.getUniqueId();
        if (p.isDead() || !worn(id)) {                             // 날개를 넣음 = 바로 끝 (회복 X)
            finish(p, false);
            return;
        }
        if (p.getTicksLived() % 2 == 0) plugin.getAbilityManager().showActionBar(p);      // 남은 시간 0.1초마다
        if (s.dash != null) tickDash(p, s);
        if (s.thrustLeft > 0) tickThrust(p, s);
        if (s.next == NAMES.length - 1 && p.getTicksLived() % 3 == 0) {        // 성흔 자리 미리보기 (나만)
            Location at = AbilityUtil.findFloor(p, stigmaRange(p));
            if (at != null) cross(at, 0.8, p);
        }
        if (System.currentTimeMillis() >= s.until && s.dash == null && s.thrustLeft <= 0) finish(p, true);
    }

    private void finish(Player p, boolean heal) {
        Skill s = skills.remove(p.getUniqueId());
        if (s == null) return;
        if (s.dash != null) stopSpin(p);
        if (heal && !p.isDead()) {
            AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
            p.heal((max == null ? 20 : max.getValue()) * HEAL.d() + Math.floor(StatBridge.getMagic(p) / HEAL_PER_AP.d()), EntityRegainHealthEvent.RegainReason.CUSTOM);
            p.getWorld().spawnParticle(Particle.HEART, p.getLocation().add(0, 1.2, 0), 5, 0.4, 0.4, 0.4, 0);
        }
        plugin.getAbilityManager().setCooldown(p, Cool.AC, COOLDOWN.d());
        plugin.getAbilityManager().showActionBar(p);
    }

    // ----- 맞는 대상 -----

    private static boolean target(Player p, LivingEntity e) {
        return AbilityUtil.canHit(p, e);
    }

    private static Vector center(Player p) {
        return p.getBoundingBox().getCenter();
    }

    /** 내 시선의 위쪽 축 */
    private static Vector upOf(Player p, Vector look) {
        return AbilityUtil.horizontalRight(p).crossProduct(look).normalize();
    }

    /** 앞으로 len, 좌우 half, 위아래 tall 상자 안 (시선 기준, 벽 뒤 X) */
    private static List<LivingEntity> ahead(Player p, double len, double half, double tall) {
        Vector look = p.getEyeLocation().getDirection(), right = AbilityUtil.horizontalRight(p), up = upOf(p, look), from = center(p);
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : p.getWorld().getNearbyLivingEntities(p.getLocation(), len + 3)) {
            if (!target(p, e)) continue;
            Vector rel = e.getBoundingBox().getCenter().subtract(from);
            double w = e.getWidth() / 2, h = e.getHeight() / 2, along = rel.dot(look);
            if (along < -w || along > len + Math.max(w, Math.abs(look.getY()) * h)) continue;
            if (Math.abs(rel.dot(right)) > half + w || Math.abs(rel.dot(up)) > tall + h || !p.hasLineOfSight(e)) continue;
            out.add(e);
        }
        return out;
    }

    private static void hurt(Player p, LivingEntity e, double dmg, ItemStack weapon) {
        e.setNoDamageTicks(0);
        AbilityUtil.abilityDamage(e, dmg, p, weapon);
        e.getWorld().spawnParticle(Particle.CRIT, e.getLocation().add(0, e.getHeight() / 2, 0), 8, 0.3, 0.4, 0.3, 0.15);
    }

    /** 피해의 넉백이 정해진 뒤 속도를 덮음 */
    private void push(LivingEntity e, double y) {
        if (Root.isRooted(e)) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (e.isValid() && !e.isDead()) Cc.push(e, Cc.Type.LAUNCH, new Vector(0, y, 0));
        });
    }

    // ----- 1 간파 베기 -----

    private void slash(Player p, double atk, ItemStack weapon, double range) {
        World w = p.getWorld();
        Vector look = p.getEyeLocation().getDirection(), right = AbilityUtil.horizontalRight(p), up = upOf(p, look), from = center(p);
        for (LivingEntity e : w.getNearbyLivingEntities(p.getLocation(), range + 3)) {
            if (!target(p, e) || AbilityUtil.distanceToBody(from, e) > range) continue;
            Vector rel = e.getBoundingBox().getCenter().subtract(from);
            if (Math.abs(rel.dot(up)) > SLASH_THICK.d() + e.getHeight() / 2 || !p.hasLineOfSight(e)) continue;
            double deg = Math.toDegrees(Math.abs(Math.atan2(rel.dot(right), rel.dot(look))));
            if (deg > SLASH_HALF_DEG.d() && AbilityUtil.distanceToBody(from, e) > 0.8) continue;      // 몸에 붙은 대상은 각도 무시
            hurt(p, e, atk * SLASH_RATIO.d(), weapon);
        }
        for (int i = 0; i <= 40; i++) {
            double a = Math.toRadians(-SLASH_HALF_DEG.d() + i * SLASH_HALF_DEG.d() * 2 / 40);
            Vector dir = look.clone().multiply(Math.cos(a)).add(right.clone().multiply(Math.sin(a)));
            Location at = from.clone().add(dir.clone().multiply(range)).toLocation(w);
            w.spawnParticle(Particle.DUST, at, 2, 0.05, 0.05, 0.05, 0, GOLD);
            w.spawnParticle(Particle.DUST, from.clone().add(dir.multiply(range * 0.75)).toLocation(w), 1, 0, 0, 0, 0, WHITE);
        }
        w.spawnParticle(Particle.SWEEP_ATTACK, from.clone().add(look.clone().multiply(2)).toLocation(w), 3, 0.8, 0.2, 0.8, 0);
        w.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.2f, 0.8f);
        w.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.5f);
    }

    // ----- 2 간파 찌르기 -----

    private void tickDash(Player p, Skill s) {
        Dash d = s.dash;
        World w = p.getWorld();
        double step = Math.min(DASH_SPEED.d(), d.left);
        if (d.left <= 0.01 || Root.isRooted(p) || p.isInsideVehicle() || !AbilityUtil.canFit(w, p.getBoundingBox(), d.dir.clone().multiply(Math.min(step, 0.4)))) {
            hitDash(p, d, 0);
            s.dash = null;
            stopSpin(p);
            p.setVelocity(d.dir.clone().multiply(0.15));
            return;
        }
        hitDash(p, d, step);
        if (!p.isRiptiding()) p.startRiptideAttack((int) Math.ceil(d.left / DASH_SPEED.d()) + 1, 0f, new ItemStack(Material.TRIDENT));      // 엔티티에 닿으면 회전이 풀림
        d.left -= step;
        p.setVelocity(d.dir.clone().multiply(step));
        w.spawnParticle(Particle.DUST, p.getLocation().add(0, 0.5, 0), 8, 0.4, 0.4, 0.4, 0, GOLD);
        w.spawnParticle(Particle.END_ROD, p.getLocation().add(0, 0.5, 0), 2, 0.3, 0.3, 0.3, 0.01);
    }

    private static void hitDash(Player p, Dash d, double step) {
        BoundingBox box = p.getBoundingBox();
        box = box.clone().union(box.clone().shift(d.dir.clone().multiply(step))).expand(DASH_REACH.d());
        for (var e : p.getWorld().getNearbyEntities(box)) {
            if (!(e instanceof LivingEntity le) || !target(p, le) || !d.hit.add(le.getUniqueId())) continue;
            try (var look = DamageLook.special(p)) {
                hurt(p, le, d.atk * DASH_RATIO.d(), d.weapon);
            }
        }
    }

    private static void stopSpin(Player p) {
        if (p.isRiptiding()) p.startRiptideAttack(1, 0f, new ItemStack(Material.TRIDENT));      // 회전을 바로 끝냄
    }

    /** 2번 말고 기술을 쓰고 0.3초 동안 받는 피해 −50% */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGuardDamage(EntityDamageEvent event) {
        Long until = guard.get(event.getEntity().getUniqueId());
        if (until == null) return;
        if (System.currentTimeMillis() >= until) {
            guard.remove(event.getEntity().getUniqueId());
            return;
        }
        if (event.getCause() == EntityDamageEvent.DamageCause.KILL || event.getCause() == EntityDamageEvent.DamageCause.VOID) return;
        event.setDamage(event.getDamage() * GUARD_MULT.d());
    }

    /** 간파 찌르기를 쓰고 0.3초 동안 받는 피해 X (명령 · 공허 제외) */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDashDamage(EntityDamageEvent event) {
        Long until = immune.get(event.getEntity().getUniqueId());
        if (until == null) return;
        if (System.currentTimeMillis() >= until) immune.remove(event.getEntity().getUniqueId());
        else if (event.getCause() != EntityDamageEvent.DamageCause.KILL && event.getCause() != EntityDamageEvent.DamageCause.VOID) event.setCancelled(true);
    }

    // ----- 3 유성 올리기 · 5 단죄 -----

    private void rise(Player p, double atk, ItemStack weapon, double len) {
        for (LivingEntity e : ahead(p, len, METEOR_HALF.d(), METEOR_TALL.d())) {
            hurt(p, e, atk * RISE_RATIO.d(), weapon);
            push(e, AbilityUtil.upwardSpeedForHeight(RISE_HEIGHT.d()));
        }
        arc(p, len, true);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.2f, 1.3f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1f, 1.2f);
    }

    private void judge(Player p, double atk, ItemStack weapon, double len) {
        for (LivingEntity e : ahead(p, len, METEOR_HALF.d(), METEOR_TALL.d())) {
            boolean air = AbilityUtil.isAirborne(e);
            try (var look = DamageLook.special(p)) {
                hurt(p, e, atk * JUDGE_RATIO.d() * (air ? JUDGE_AIR.d() : 1), weapon);
            }
            if (air) push(e, -JUDGE_DROP.d());
        }
        arc(p, len, false);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_MACE_SMASH_AIR, 1.2f, 0.9f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.2f, 0.7f);
    }

    /** 세로 반원 : 올리기 = 아래에서 위로, 단죄 = 위에서 아래로 (0.15초에 걸쳐 그림) */
    private void arc(Player p, double len, boolean rising) {
        Vector look = p.getEyeLocation().getDirection(), up = upOf(p, look), right = AbilityUtil.horizontalRight(p), from = center(p);
        World w = p.getWorld();
        for (int part = 0; part < 3; part++) {
            int k = part;
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                for (int i = 0; i < 10; i++) {
                    double a = Math.toRadians((-70 + (k * 10 + i) * 140 / 29.0) * (rising ? 1 : -1));
                    Vector at = from.clone().add(look.clone().multiply(Math.cos(a) * len)).add(up.clone().multiply(Math.sin(a) * METEOR_TALL.d()));
                    for (double side = -METEOR_HALF.d(); side <= METEOR_HALF.d(); side += METEOR_HALF.d())
                        w.spawnParticle(Particle.DUST, at.clone().add(right.clone().multiply(side)).toLocation(w), 1, 0.05, 0.05, 0.05, 0, side == 0 ? WHITE : GOLD);
                }
            }, k);
        }
    }

    private static double stigmaRange(Player p) {
        return STIGMA_BASE.d() + reach(p);
    }

    /** 내 공격 사거리 (기본 3m) */
    private static double reach(Player p) {
        AttributeInstance r = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        return r == null ? 3 : r.getValue();
    }

    // ----- 4 유성 찌르기 -----

    private void tickThrust(Player p, Skill s) {
        s.thrustLeft--;
        if (Root.isDisarmed(p)) {
            s.thrustLeft = 0;
            return;
        }
        double every = THRUST_EVERY.d() * AbilityUtil.attackIntervalMult(p);
        AttributeInstance r = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        double len = (r == null ? 3 : r.getValue()) * THRUST_REACH.d() + THRUST_PLUS.d();
        s.thrustClock++;
        while (s.thrustClock >= every) {
            s.thrustClock -= every;
            Vector look = p.getEyeLocation().getDirection(), from = p.getEyeLocation().toVector().subtract(new Vector(0, 0.25, 0));
            for (LivingEntity e : ahead(p, len, METEOR_HALF.d(), METEOR_HALF.d())) hurt(p, e, s.thrustAtk * THRUST_RATIO.d(), s.thrustWeapon);
            World w = p.getWorld();
            Vector off = new Vector(Math.random() - 0.5, Math.random() - 0.5, Math.random() - 0.5).multiply(0.9);
            for (double d = 0.8; d <= len; d += 0.35) w.spawnParticle(Particle.DUST, from.clone().add(look.clone().multiply(d)).add(off).toLocation(w), 1, 0, 0, 0, 0, WHITE);
            p.swingMainHand();
            w.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_NODAMAGE, 0.7f, 1.7f);
        }
    }

    // ----- 6 단죄의 성흔 -----

    private void stigma(Player p, Location at, double atk, ItemStack weapon, double radius) {
        World w = at.getWorld();
        stopBoost(p);
        w.spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1, 0), 25, 0.3, 0.6, 0.3, 0.08);
        p.teleport(at);
        p.setVelocity(new Vector());
        p.setFallDistance(0);
        Location ground = at.clone();
        ground.setYaw(0);
        ground.setPitch(0);
        w.playSound(ground, Sound.ENTITY_PLAYER_TELEPORT, 1f, 1.4f);
        Quaternionf down = new Quaternionf().rotateX((float) Math.toRadians(90)).rotateY((float) Math.toRadians(-90)).rotateZ((float) Math.toRadians(-135));
        ItemDisplay sword = w.spawn(ground, ItemDisplay.class, d -> {
            d.setItemStack(weapon);
            d.setPersistent(false);
            d.setTransformation(new Transformation(new Vector3f(0, 4f, 0), down, new Vector3f(1.6f), new Quaternionf()));
        });
        swords.add(sword);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            sword.setInterpolationDelay(0);
            sword.setInterpolationDuration(STIGMA_FALL - 1);
            sword.setTransformation(new Transformation(new Vector3f(0, 0.8f, 0), down, new Vector3f(1.6f), new Quaternionf()));
        }, 1L);
        for (int i = 0; i < 8; i++) plugin.getServer().getScheduler().runTaskLater(plugin, () -> cross(ground, Math.max(1.2, radius), null), i * 4L);
        UUID id = p.getUniqueId();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            w.playSound(ground, Sound.ITEM_TRIDENT_THUNDER, 0.6f, 1.6f);
            w.playSound(ground, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.2f, 1.0f);
            w.spawnParticle(Particle.BLOCK, ground.clone().add(0, 0.1, 0), 40, radius * 0.5, 0.1, radius * 0.5, 0, ground.clone().add(0, -0.5, 0).getBlock().getBlockData());
            w.spawnParticle(Particle.END_ROD, ground.clone().add(0, 0.5, 0), 40, 0.3, 0.6, 0.3, 0.15);
            Player src = Bukkit.getPlayer(id);
            if (src == null) return;
            for (LivingEntity e : w.getNearbyLivingEntities(ground, radius + 3, STIGMA_TALL + 1, radius + 3)) {
                if (!target(src, e)) continue;
                BoundingBox b = e.getBoundingBox();
                double dx = Math.max(0, Math.max(b.getMinX() - ground.getX(), ground.getX() - b.getMaxX()));
                double dz = Math.max(0, Math.max(b.getMinZ() - ground.getZ(), ground.getZ() - b.getMaxZ()));
                if (Math.hypot(dx, dz) > radius || b.getMinY() > ground.getY() + STIGMA_TALL || b.getMaxY() < ground.getY() - 1) continue;
                try (var look = DamageLook.special(src)) {
                    hurt(src, e, atk * STIGMA_RATIO.d(), weapon);
                }
            }
        }, STIGMA_FALL);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            swords.remove(sword);
            sword.remove();
        }, 30L);
    }

    /** 바닥의 X (only = 그 사람에게만) */
    private static void cross(Location c, double size, Player only) {
        for (double d = -size; d <= size; d += 0.2) {
            for (int sign = -1; sign <= 1; sign += 2) {
                double x = c.getX() + d * 0.707, y = c.getY() + 0.1, z = c.getZ() + d * 0.707 * sign;
                if (only != null) only.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, GOLD);
                else c.getWorld().spawnParticle(Particle.DUST, x, y, z, 2, 0.03, 0.02, 0.03, 0, GOLD);
            }
        }
    }

    // ----- 정리 -----

    @Override
    public void onQuit(UUID uuid) {
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) finish(p, false);
        skills.remove(uuid);
        immune.remove(uuid);
        super.onQuit(uuid);
    }

    @Override
    public void clear(UUID uuid) {
        skills.remove(uuid);                                       // 능력을 새로 받을 때 = 쿨타임 X
        super.clear(uuid);
    }

    @Override
    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (ItemDisplay d : swords) d.remove();
        swords.clear();
        super.onDisable(event);
    }
}
