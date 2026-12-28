package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 9번 - 손도끼
 *
 * [도끼 + 우클릭 꾹]      차징 (0 ~ 5초, 5초가 되면 "띵!" 소리). 도중에 우클릭을 놓으면 차징이 풀림.
 * [차징 중 좌클릭]        손도끼를 던짐. 회전하면서 곡선으로 날아감 (최대 150m).
 *                         피해 = 공격력 × 15% × 차징한 초 (1초마다 15%, 최대 5초 = 75%)
 *                         맞은 대상은 5m + 마법 10당 1m 넉백되고, 도끼가 꽂힌 채로 따라다님.
 *                         날아가는 길에 흰색 궤적 + 도끼 재질 색 반짝임 (인챈트가 있으면 마법 문양, 발화면 불꽃)
 *                         던지는 속도 = (순수 공격력 × 30% + 무기 공격력 × 20%) × 차징 비율 + 초속 7m
 * [도끼가 나가 있을 때 우클릭] 회수. 돌아오는 길에 닿은 엔티티에게도 같은 피해 + 구속 II 3초.
 *                         도끼는 꽂힌 뒤 최대 5초 동안만 남아 있고, 그 뒤엔 자동으로 돌아옴.
 * 회수가 끝나면 쿨타임: cool_ab 3초
 *
 * [Ctrl(앉기) + F] 깜짝폴짝: 0.5초 뒤 주변(10m + 마법 15당 1m)에서 가장 가까운 문·다락문으로 순간이동
 *                  범위 안에 없으면 "Nm 내에 문이나 다락문이 없습니다." 를 1초 표시. 쿨타임 cool_ac 25초
 *
 * 💡 던지는 도끼는 손에 든 도끼의 "모양만" 복사한 것이라, 실제 아이템은 손에 그대로 남아 있습니다.
 */
public class Ability09_HandAxe implements Ability {

    // ===== 수치 설정 =====
    private static final double MIN_CHARGE = 0.0;            // 최소 차징 (초)
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MAX_CHARGE = Patch.of(9, "right charge · left throw", "max_charge", 5.0, "최대 차징 (초)");
    private static final Patch.Val DAMAGE_PER_SECOND = Patch.of(9, "right charge · left throw", "damage_per_second", 0.15, "차징 1초마다 공격력의 15%");
    private static final Patch.Val PURE_SPEED_RATIO = Patch.of(9, "right charge · left throw", "pure_speed_ratio", 0.3, "던지는 속도: 순수 공격력의 30%");
    private static final Patch.Val WEAPON_SPEED_RATIO = Patch.of(9, "right charge · left throw", "weapon_speed_ratio", 0.2, "던지는 속도: 무기 공격력의 20%");
    private static final Patch.Val MIN_SPEED = Patch.of(9, "right charge · left throw", "min_speed", 0.5, "던지는 속도 하한 (블록/틱)");
    private static final Patch.Val MAX_SPEED = Patch.of(9, "right charge · left throw", "max_speed", 3.5, "던지는 속도 상한 (블록/틱)");
    private static final Patch.Val BONUS_SPEED = Patch.of(9, "right charge · left throw", "bonus_speed", 7.0 / 20, "초속 +7m (2026-12-04, 빨라진 만큼 덜 휘어짐)");
    private static final Patch.Val MAX_TRAVEL = Patch.of(9, "right charge · left throw", "max_travel", 150.0, "최대 비행 거리 (m)");
    private static final Patch.Val STICK_TIME_MS = Patch.ofInt(9, "right charge · left throw", "stick_time_ms", 5000, "꽂힌 뒤 남아 있는 최대 시간");
    private static final Patch.Val HIT_KNOCKBACK = Patch.of(9, "right charge · left throw", "hit_knockback", 5.0, "맞은 대상 넉백 (m)");
    private static final Patch.Val KNOCKBACK_PER_AP = Patch.ofInt(9, "right charge · left throw", "knockback_per_ap", 10, "마법 10당 +1m");
    private static final Patch.Val COOLDOWN = Patch.of(9, "right recall", "cooldown", 3.0, "회수 후 쿨타임 (cool_ab)");
    private static final Patch.Val RECALL_PULL = Patch.of(9, "right recall", "recall_pull", 4.0, "회수 시 맞은 대상을 끌어오는 거리 (m)");
    private static final Patch.Val RETURN_SPEED = Patch.of(9, "right recall", "return_speed", 1.6, "돌아오는 속도 (블록/틱)");
    private static final Patch.Val RETURN_HIT_RADIUS = Patch.of(9, "right recall", "return_hit_radius", 0.8, "돌아오는 도끼 피해 판정 굵기");
    private static final Patch.Val RETURN_SLOW_TICKS = Patch.ofInt(9, "right recall", "return_slow_ticks", 60, "돌아오는 도끼에 맞으면 구속 II 3초");
    private static final Patch.Val HOP_COOLDOWN = Patch.of(9, "sit F hop", "hop_cooldown", 25.0, "깜짝폴짝 쿨타임 (cool_ac)");
    private static final Patch.Val HOP_BASE = Patch.of(9, "sit F hop", "hop_base", 10.0, "깜짝폴짝 거리");
    private static final Patch.Val HOP_PER_AP = Patch.ofInt(9, "sit F hop", "hop_per_ap", 15, "마법 15당 +1m");
    private static final Patch.Val HOP_WINDUP_TICKS = Patch.ofInt(9, "sit F hop", "hop_windup_ticks", 10, "선딜 0.5초");
    // ===== 여기까지 =====
    // 애드온 (구상안에서 사용자가 고름, 허수아비는 사용자 메모대로, 2026-12-29)
    private static final Patch.Val HOOK_PULL = Patch.of(9, "addon", "hook_pull", 3.0, "갈고리 도끼날 : 회수할 때 맞은 대상을 당기는 거리 (m)");
    private static final Patch.Val LIGHT_CHARGE = Patch.of(9, "addon", "light_charge", 3.0, "가벼운 자루 : 최대 차징 (초)");
    private static final Patch.Val LIGHT_SPEED = Patch.of(9, "addon", "light_speed", 1.3, "가벼운 자루 : 날아가는 속도 배율");
    private static final Patch.Val SCARECROW_TICKS = Patch.ofInt(9, "addon", "scarecrow_ticks", 120, "허수아비 : 맞은 대상 발광 6초");
    // 애드온 순서 (ADD_ONS 와 같게)
    private static final int SENSE = 0, HOOK = 1, LIGHT = 2, SCARECROW = 3;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("나무꾼의 감", Material.OAK_SAPLING, "차징하는 동안 도끼가 떨어질 곳이", "나에게만 보인다."),
            AddOn.of("갈고리 도끼날", Material.TRIPWIRE_HOOK, "도끼를 회수할 때 맞은 대상을", "내 쪽으로 3m 당긴다."),
            AddOn.of("가벼운 자루", Material.STICK, "최대 차징이 5초에서 3초로 줄고", "날아가는 속도가 30% 빨라진다.", "최대 피해도 3초만큼이다."),
            AddOn.of("허수아비", Material.CARVED_PUMPKIN, "도끼에 맞은 대상을", "6초 동안 발광시킨다."));
    private static final Particle.DustOptions LANDING = new Particle.DustOptions(Color.fromRGB(0xFFB347), 1.2f);
    private static final double MIN_CHARGE_SPEED = 0.4;      // 최소 차징일 때 던지는 속도 비율 (5초 = 100%)
    private static final double GRAVITY = 0.05;              // 곡선 (틱당 아래로 당기는 힘)
    private static final double DRAG = 0.99;                 // 공기저항
    private static final long RECALL_LOCK_MS = 300;          // 던진 직후 회수가 안 되는 시간
    private static final float SPIN_PER_TICK = 0.7f;         // 회전 속도 (라디안/틱)
    private static final float SPIN_DIRECTION = 1f;          // 회전 방향 (반대로 돌리려면 -1f)
    private static final float BASE_TURN_DEGREES = -90f;     // 기본 모양에서 좌로 90도 돌린 뒤 회전
    private static final float BASE_TILT_DEGREES = 45f;      // 아이템 그림이 원래 45도 기울어져 있는 것 보정 (손잡이가 아래로 오게)
    private static final Particle.DustOptions TRAIL_WHITE = new Particle.DustOptions(Color.fromRGB(0xFFFFFF), 0.8f);

    /** 날아가는 도끼 1개 */
    private static final class Thrown {
        final WaterShot water = new WaterShot(MAX_TRAVEL.d());
        WaterShot returnWater;
        ItemDisplay display;
        World world;
        Vector pos;
        Vector vel;
        float yaw;              // 도끼가 향하는 좌우 방향 (던진 방향에서 좌로 90도)
        float angle;
        double damage;
        double travelled;
        long thrownAt;
        boolean stuck;
        long stuckAt;
        LivingEntity stuckEntity;
        Vector stuckOffset;
        LivingEntity hitTarget;
        boolean returning;
        boolean pulled;             // 직접 회수하며 맞은 대상을 이미 끌어옴
        AbilityUtil.Pierce pierce;   // 관통 인챈트
        boolean extra;          // 다중 발사 추가 도끼 = 돌아오지 않고 꽂힌 뒤 사라짐
        final java.util.Set<UUID> returnHits = new java.util.HashSet<>();
        ItemStack look;
        double knockback;
        int ticks;
        BukkitTask task;
    }

    private static final class State {
        long chargeStart;   // 0 = 차징 안 하는 중
        boolean dinged;
        Thrown axe;         // null = 도끼가 손에 있음
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();

    public Ability09_HandAxe(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
    }

    @Override
    public int id() {
        return 9;
    }

    @Override
    public String name() {
        return "손도끼";
    }

    private State state(Player player) {
        return states.computeIfAbsent(player.getUniqueId(), id -> new State());
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private boolean on(Player p, int addOn) {
        return plugin.getAbilityManager().getAbility(p) == this && AddOns.on(p, 9, addOn);
    }

    @Override
    public boolean inUse(Player player) {
        State s = states.get(player.getUniqueId());
        return s != null && (s.chargeStart > 0 || s.axe != null);
    }

    private double maxCharge(Player p) {
        return on(p, LIGHT) ? LIGHT_CHARGE.d() : MAX_CHARGE.d();
    }

    private double chargeSeconds(Player p, State s) {
        return Math.min(maxCharge(p), (System.currentTimeMillis() - s.chargeStart) / 1000.0);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    /** 우클릭: 도끼가 나가 있으면 회수, 아니면 차징 시작/유지 */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = state(player);
        boolean holdingAxe = AbilityUtil.isAxe(AbilityUtil.mainHand(player));

        if (s.axe != null) {
            boolean fresh = manager.isFreshRightClick(player); // 던질 때 누르고 있던 우클릭이 이어진 건 무시
            if (fresh && !s.axe.returning && System.currentTimeMillis() - s.axe.thrownAt > RECALL_LOCK_MS) {
                startReturn(player, s.axe, true);
            }
            return holdingAxe;
        }

        if (!holdingAxe) return false;
        if (!manager.isReady(player, Cool.AB)) return true; // 쿨타임 중 (도끼로 나무 껍질 벗기기 방지)

        if (s.chargeStart == 0 || manager.isFreshRightClick(player)) {
            s.chargeStart = System.currentTimeMillis();
            s.dinged = false;
        }
        manager.showActionBar(player);
        return true;
    }

    /** 좌클릭: 1초 이상 차징 중이면 던지기 */
    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.chargeStart == 0 || s.axe != null) return false;
        if (!AbilityUtil.isAxe(AbilityUtil.mainHand(player)) || !manager.isHoldingRightClick(player)) {
            s.chargeStart = 0;
            return false;
        }

        double charge = chargeSeconds(player, s);
        if (charge < MIN_CHARGE) return true; // 아직 1초가 안 됨 (공격도 막음)

        throwAxe(player, s, charge);
        s.chargeStart = 0;
        return true;
    }

    // =========================================================================
    // 차징 감시 (0.1초마다)
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return;

        if (s.chargeStart > 0) {
            boolean stillCharging = s.axe == null
                    && AbilityUtil.isAxe(AbilityUtil.mainHand(player))
                    && manager.isHoldingRightClick(player);
            if (!stillCharging) {
                s.chargeStart = 0; // 우클릭을 놓으면 차징이 풀림
            } else if (!s.dinged && chargeSeconds(player, s) >= maxCharge(player)) {
                s.dinged = true;
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1.0f, 2.0f); // 띵!
            }
        }
        if (s.chargeStart > 0 && s.axe == null && on(player, SENSE)) showLanding(player, chargeSeconds(player, s));
        if (s.chargeStart > 0 || s.axe != null) manager.showActionBar(player);
    }

    /** 던지는 속도 (블록/틱) */
    private double launchSpeed(Player player, double charge) {
        double chargeRatio = MIN_CHARGE_SPEED + (1 - MIN_CHARGE_SPEED) * Math.max(0, charge - MIN_CHARGE) / (maxCharge(player) - MIN_CHARGE);
        double baseSpeed = StatBridge.getPureAttack(player) * PURE_SPEED_RATIO.d()
                + StatBridge.getWeaponAttack(player) * WEAPON_SPEED_RATIO.d();
        double speed = Math.max(MIN_SPEED.d(), Math.min(MAX_SPEED.d(), baseSpeed * chargeRatio)) + BONUS_SPEED.d();
        return on(player, LIGHT) ? speed * LIGHT_SPEED.d() : speed;
    }

    /** 나무꾼의 감 : 지금 던지면 닿을 곳을 나에게만 (던질 때와 같은 계산, 물속 감속은 뺌) */
    private void showLanding(Player player, double charge) {
        World w = player.getWorld();
        Vector pos = player.getEyeLocation().toVector();
        double af = AbilityUtil.arcSlow(player), gone = 0;
        Vector v = player.getEyeLocation().getDirection().multiply(launchSpeed(player, charge) / af);
        for (int i = 0; i < 400 && gone < MAX_TRAVEL.d() && pos.getY() > w.getMinHeight(); i++) {
            if (!w.isChunkLoaded(pos.getBlockX() >> 4, pos.getBlockZ() >> 4)) return;
            double len = v.length();
            RayTraceResult hit = w.rayTrace(pos.toLocation(w), v, len, FluidCollisionMode.NEVER, true, 0.3, e -> AbilityUtil.canHit(player, e));
            if (hit != null) {
                Vector c = hit.getHitPosition();
                for (int k = 0; k < 12; k++) {
                    double a = Math.PI * 2 * k / 12;
                    player.spawnParticle(Particle.DUST, c.getX() + Math.cos(a) * 0.6, c.getY() + 0.1, c.getZ() + Math.sin(a) * 0.6, 1, 0, 0, 0, 0, LANDING, true);
                }
                for (int k = 0; k < 5; k++) player.spawnParticle(Particle.DUST, c.getX(), c.getY() + 0.2 + k * 0.3, c.getZ(), 1, 0, 0, 0, 0, LANDING, true);
                return;
            }
            pos.add(v);
            gone += len;
            v.multiply(DRAG).setY(v.getY() - GRAVITY * af);
        }
    }

    private void light(Player owner, LivingEntity e) {
        if (on(owner, SCARECROW)) e.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.GLOWING, SCARECROW_TICKS.i(), 0, false, false, true));
    }

    // =========================================================================
    // 던지기
    // =========================================================================

    private void throwAxe(Player player, State s, double charge) {
        AbilityUtil.useWear(player, null);
        Vector dir = player.getEyeLocation().getDirection();
        launchAxe(player, s, charge, dir, false);
        if (AbilityUtil.multishot(player)) for (Vector d : AbilityUtil.multiDirs(dir)) launchAxe(player, s, charge, d, true); // 다중 발사 : 도끼 3개 (추가 2개는 회수 X)
    }

    private void launchAxe(Player player, State s, double charge, Vector aim, boolean extra) {
        Location eye = player.getEyeLocation().setDirection(aim);
        World world = eye.getWorld();

        double speed = launchSpeed(player, charge);

        ItemStack look = AbilityUtil.mainHand(player).clone();
        look.setAmount(1);

        Thrown t = new Thrown();
        t.world = world;
        t.pos = eye.toVector();
        double af = AbilityUtil.arcSlow(player);   // 곡사 = 공격속도 (2026-12-01)
        AbilityUtil.setArc(t, af);
        t.vel = eye.getDirection().multiply(speed / af);
        // 기본 모양(인벤토리 아이콘처럼 정면을 보는 상태)에서 좌로 90도 돌려, 납작한 면이 옆을 보게 함
        t.yaw = player.getLocation().getYaw() + BASE_TURN_DEGREES;
        t.damage = StatBridge.getAttackDamage(player) * DAMAGE_PER_SECOND.d() * Math.floor(charge);
        t.knockback = HIT_KNOCKBACK.d() + Math.floor(StatBridge.getMagic(player) / KNOCKBACK_PER_AP.i());
        t.look = look;
        t.thrownAt = System.currentTimeMillis();
        t.extra = extra;
        t.pierce = new AbilityUtil.Pierce(player);
        if (extra) t.yaw = eye.getYaw() + BASE_TURN_DEGREES;
        t.display = world.spawn(eye, ItemDisplay.class, d -> {
            d.setItemStack(look);
            d.setPersistent(false);      // 서버가 꺼지면 남지 않음
            d.setTeleportDuration(1);    // 움직임 부드럽게
            d.setRotation(t.yaw, 0);     // 처음부터 좌로 90도 돌린 상태
        });

        if (!extra) s.axe = t;
        UUID uuid = player.getUniqueId();
        t.task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> tickAxe(uuid, s, t), 1L, 1L);

        world.playSound(eye, Sound.ITEM_TRIDENT_THROW, 1.0f, 0.8f);
    }

    // =========================================================================
    // 도끼 움직임 (매 틱)
    // =========================================================================

    private void tickAxe(UUID uuid, State s, Thrown t) {
        Player player = plugin.getServer().getPlayer(uuid);
        if (player == null || !t.display.isValid()) {
            discard(s, t);
            return;
        }
        long now = System.currentTimeMillis();
        t.ticks++;

        // ----- 돌아오는 중 -----
        if (t.returning) {
            Vector target = player.getEyeLocation().toVector().subtract(new Vector(0, 0.4, 0));
            Vector to = target.subtract(t.pos);
            double dist = to.length();
            if (dist < 1.2 || !player.getWorld().equals(t.world)) {
                finishReturn(player, s, t);
                return;
            }
            Vector from = t.pos.clone();
            Vector next = from.clone().add(to.normalize().multiply(Math.min(RETURN_SPEED.d() * t.water.speed() * t.returnWater.speed(), dist)));
            if (!t.returnWater.advance(t.world, from, next) || t.water.speed() * t.returnWater.speed() < WaterShot.MIN_SPEED) {
                finishReturn(player, s, t);
                return;
            }
            t.pos = next;
            returnHits(player, t, from, t.pos);
            trail(t, from, t.pos);
            render(t, true);
            return;
        }

        // ----- 꽂혀 있는 중 -----
        if (t.stuck) {
            if (t.stuckEntity != null) {
                if (t.stuckEntity.isValid()) t.pos = t.stuckEntity.getLocation().toVector().add(t.stuckOffset);
                else t.stuckEntity = null;
            }
            render(t, false);
            if (t.extra) {   // 추가 도끼 = 1초 뒤 사라짐
                if (now - t.stuckAt > 1000) discard(s, t);
                return;
            }
            if (now - t.stuckAt > STICK_TIME_MS.l()) startReturn(player, t, false); // 5초 지나면 자동 회수
            return;
        }

        // ----- 날아가는 중 -----
        Vector move = t.vel.clone().multiply(t.water.speed());
        double len = move.length();
        Vector dir = len > 1e-4 ? t.vel.clone().normalize() : new Vector();
        RayTraceResult hit = len > 1e-4 ? t.world.rayTrace(t.pos.toLocation(t.world), dir, len,
                FluidCollisionMode.NEVER, true, 0.3, e -> AbilityUtil.canHit(player, e) && t.pierce.fresh(e)) : null;
        Vector next = hit != null ? hit.getHitPosition() : t.pos.clone().add(move);
        if (!t.water.advance(t.world, t.pos, next)) {
            if (t.water.speed() < WaterShot.MIN_SPEED) {
                finishReturn(player, s, t);
                return;
            }
            if (t.water.range() < MAX_TRAVEL.d()) {
                t.pos = next;
                t.stuck = true;
                t.stuckAt = now;
                render(t, true);
                return;
            }
        }
        if (hit != null) {
            Vector at = next;
            if (hit.getHitEntity() instanceof LivingEntity victim) {
                if (t.damage > 0) AbilityUtil.throwDamage(victim, t.damage * t.water.damage() * t.pierce.mult(), player, t.look, t.pos.clone());
                Cc.push(victim, Cc.Type.KNOCKBACK, AbilityUtil.knockback(dir, t.knockback, 0.35));
                light(player, victim);
                t.hitTarget = victim;
                if (t.pierce.after(victim)) {           // 관통 : 꽂히지 않고 계속 날아감
                    t.world.playSound(at.toLocation(t.world), Sound.ITEM_TRIDENT_HIT, 1.0f, 1.2f);
                    t.travelled += t.pos.distance(at);
                    t.pos = at;
                    render(t, true);
                    return;
                }
                t.stuckEntity = victim;
                t.stuckOffset = at.clone().subtract(victim.getLocation().toVector());
                t.pos = at;
                t.world.playSound(at.toLocation(t.world), Sound.ITEM_TRIDENT_HIT, 1.0f, 1.0f);
            } else {
                t.pos = at.subtract(dir.multiply(0.15)); // 블록 표면 살짝 앞
                t.world.playSound(t.pos.toLocation(t.world), Sound.ITEM_TRIDENT_HIT_GROUND, 1.0f, 1.0f);
            }
            t.stuck = true;
            t.stuckAt = now;
            render(t, false);
            return;
        }
        Vector before = t.pos.clone();
        t.pos = next;
        trail(t, before, t.pos);
        t.travelled += len;
        t.vel.multiply(DRAG).setY(t.vel.getY() - GRAVITY * AbilityUtil.arcOf(t));
        if (t.travelled >= MAX_TRAVEL.d() || t.pos.getY() < t.world.getMinHeight()) {
            t.stuck = true; // 150m 를 넘으면 그 자리에 멈춤 (5초 뒤 자동 회수)
            t.stuckAt = now;
        }
        render(t, true);
    }

    /** 회수 시작 (byPlayer = 직접 회수한 경우에만 맞은 대상을 끌어옴) */
    private void startReturn(Player player, Thrown t, boolean byPlayer) {
        t.returning = true;
        t.returnWater = new WaterShot(MAX_TRAVEL.d() + player.getEyeLocation().toVector().distance(t.pos));
        t.stuck = false;
        t.returnHits.clear();

        if (byPlayer && t.hitTarget != null && t.hitTarget.isValid() && t.hitTarget.getWorld().equals(player.getWorld())) {
            Vector toMe = player.getLocation().toVector().subtract(t.hitTarget.getLocation().toVector());
            t.pulled = true;
            Cc.push(t.hitTarget, Cc.Type.PULL, AbilityUtil.knockback(toMe, RECALL_PULL.d(), 0.35));
        }
        t.stuckEntity = null;
        t.world.playSound(t.pos.toLocation(t.world), Sound.ITEM_TRIDENT_RETURN, 1.0f, 1.0f);
    }

    private void finishReturn(Player player, State s, Thrown t) {
        discard(s, t);
        if (t.extra) return;
        player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 1.0f, 1.2f);
        plugin.getAbilityManager().setCooldown(player, Cool.AB, COOLDOWN.d());
    }

    private void discard(State s, Thrown t) {
        if (t.task != null) t.task.cancel();
        if (t.display != null) t.display.remove();
        if (s.axe == t) s.axe = null;
    }

    /** 돌아오는 도끼: 경로 위 엔티티에게 같은 피해 + 구속 II 3초 (엔티티당 1번) */
    private void returnHits(Player owner, Thrown t, Vector from, Vector to) {
        Vector mid = from.clone().add(to).multiply(0.5);
        double reach = from.distance(to) / 2 + RETURN_HIT_RADIUS.d() + 1;
        for (LivingEntity e : t.world.getNearbyLivingEntities(mid.toLocation(t.world), reach)) {
            if (!AbilityUtil.canHit(owner, e)) continue;
            if (AbilityUtil.distanceToSegment(from, to, e) > RETURN_HIT_RADIUS.d()) continue;
            if (!t.returnHits.add(e.getUniqueId())) continue;
            e.setNoDamageTicks(0);
            if (t.damage > 0) AbilityUtil.throwDamage(e, t.damage * t.water.damage() * t.returnWater.damage(), owner, t.look, from);
            e.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, RETURN_SLOW_TICKS.i(), 1));
            light(owner, e);
            if (on(owner, HOOK)) {                                  // 직접 회수로 이미 끌려오는 대상은 4 + 3m
                Vector toMe = owner.getLocation().toVector().subtract(e.getLocation().toVector()).setY(0);
                double far = HOOK_PULL.d() + (t.pulled && e == t.hitTarget ? RECALL_PULL.d() : 0);
                Cc.push(e, Cc.Type.PULL, AbilityUtil.knockback(toMe, Math.min(far, Math.max(0, toMe.length() - 1)), 0.35));
            }
            t.world.playSound(e.getLocation(), Sound.ITEM_TRIDENT_HIT, 0.8f, 1.3f);
        }
    }

    /** 흰색 궤적 + 도끼 재질 색 반짝임 (+ 인챈트 문양 / 발화 불꽃) */
    private static void trail(Thrown t, Vector from, Vector to) {
        Vector d = to.clone().subtract(from);
        double len = d.length();
        if (len < 1e-3) return;
        d.multiply(1 / len);
        for (double x = 0; x < len; x += 0.35) {
            Vector p = from.clone().add(d.clone().multiply(x));
            t.world.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0, TRAIL_WHITE);
        }
        Particle.DustOptions tint = new Particle.DustOptions(axeColor(t.look), 0.6f);
        Vector p = from.clone().add(d.clone().multiply(Math.random() * len));
        t.world.spawnParticle(Particle.DUST, p.getX() + (Math.random() - 0.5) * 0.5, p.getY() + (Math.random() - 0.5) * 0.5,
                p.getZ() + (Math.random() - 0.5) * 0.5, 1, 0, 0, 0, 0, tint);
        if (t.look != null && !t.look.getEnchantments().isEmpty() && Math.random() < 0.5) {
            t.world.spawnParticle(Particle.ENCHANT, p.getX(), p.getY(), p.getZ(), 2, 0.2, 0.2, 0.2, 0.3);
        }
        if (t.look != null && t.look.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.FIRE_ASPECT) > 0) {
            t.world.spawnParticle(Particle.SMALL_FLAME, p.getX(), p.getY(), p.getZ(), 1, 0.1, 0.1, 0.1, 0.01);
        }
    }

    private static Color axeColor(ItemStack item) {
        if (item == null) return Color.fromRGB(0xFFFFFF);
        return switch (item.getType().name()) {
            case "WOODEN_AXE" -> Color.fromRGB(0xA0763C);
            case "STONE_AXE" -> Color.fromRGB(0x9A9A9A);
            case "COPPER_AXE" -> Color.fromRGB(0xE07A4B);
            case "IRON_AXE" -> Color.fromRGB(0xD8D8E0);
            case "GOLDEN_AXE" -> Color.fromRGB(0xFFD83D);
            case "DIAMOND_AXE" -> Color.fromRGB(0x5CF0E4);
            case "NETHERITE_AXE" -> Color.fromRGB(0x6B4E5E);
            default -> Color.fromRGB(0xFFFFFF);
        };
    }

    // =========================================================================
    // 깜짝폴짝: 가장 가까운 문·다락문으로 순간이동
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isCtrl(player)) return false;
        if (!manager.isReady(player, Cool.AC)) return true;
        int range = (int) (HOP_BASE.d() + Math.floor(StatBridge.getMagic(player) / HOP_PER_AP.i()));
        Location dest = findDoor(player, range);
        if (dest == null) {
            manager.flash(player, Component.text(range + "m 내에 문이나 다락문이 없습니다.", NamedTextColor.RED), 1.0);
            return true;
        }
        manager.setCooldown(player, Cool.AC, HOP_COOLDOWN.d());
        World world = player.getWorld();
        world.spawnParticle(Particle.PORTAL, player.getLocation().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.3);
        world.spawnParticle(Particle.PORTAL, dest.clone().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.3);
        world.playSound(player.getLocation(), Sound.BLOCK_WOODEN_DOOR_OPEN, 1.0f, 1.4f);
        UUID uuid = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Player p = plugin.getServer().getPlayer(uuid);
            if (p == null || p.isDead() || !p.getWorld().equals(dest.getWorld())) return;
            Location to = dest.clone();
            to.setYaw(p.getLocation().getYaw());
            to.setPitch(p.getLocation().getPitch());
            p.teleport(to);
            p.setFallDistance(0);
            p.getWorld().playSound(to, Sound.BLOCK_WOODEN_DOOR_CLOSE, 1.0f, 1.4f);
            p.getWorld().spawnParticle(Particle.CLOUD, to.clone().add(0, 0.5, 0), 10, 0.3, 0.3, 0.3, 0.02);
        }, HOP_WINDUP_TICKS.i());
        return true;
    }

    /** 범위 안에서 가장 가까운 문·다락문 옆(또는 위)의 설 수 있는 자리 */
    private static Location findDoor(Player player, int range) {
        World world = player.getWorld();
        Location me = player.getLocation();
        org.bukkit.util.BoundingBox body = player.getBoundingBox();
        Vector feet = me.toVector();
        Location best = null;
        double bestDist = Double.MAX_VALUE;
        int cx = me.getBlockX(), cy = me.getBlockY(), cz = me.getBlockZ();
        for (int x = cx - range; x <= cx + range; x++) {
            for (int y = Math.max(world.getMinHeight(), cy - range); y <= Math.min(world.getMaxHeight() - 1, cy + range); y++) {
                for (int z = cz - range; z <= cz + range; z++) {
                    org.bukkit.block.Block b = world.getBlockAt(x, y, z);
                    boolean door = org.bukkit.Tag.DOORS.isTagged(b.getType());
                    boolean trap = org.bukkit.Tag.TRAPDOORS.isTagged(b.getType());
                    if (!door && !trap) continue;
                    if (door && b.getBlockData() instanceof org.bukkit.block.data.Bisected half
                            && half.getHalf() == org.bukkit.block.data.Bisected.Half.TOP) continue;
                    double d = b.getLocation().add(0.5, 0.5, 0.5).distance(me);
                    if (d > range || d >= bestDist) continue;
                    // 문 자리 → 앞뒤좌우 → (다락문) 위 순서로 몸이 들어가는 곳
                    Vector[] spots = {
                            new Vector(x + 0.5, y, z + 0.5),
                            new Vector(x + 1.5, y, z + 0.5), new Vector(x - 0.5, y, z + 0.5),
                            new Vector(x + 0.5, y, z + 1.5), new Vector(x + 0.5, y, z - 0.5),
                            new Vector(x + 0.5, b.getBoundingBox().getMaxY(), z + 0.5)};
                    for (Vector spot : spots) {
                        if (AbilityUtil.canFit(world, body, spot.clone().subtract(feet))) {
                            best = spot.toLocation(world);
                            bestDist = d;
                            break;
                        }
                    }
                }
            }
        }
        return best;
    }

    /**
     * 위치 이동 + 회전
     * 1) 엔티티 방향(yaw)을 던진 방향에서 좌로 90도 → 도끼의 납작한 면이 옆을 봄
     * 2) 그 상태에서 도끼 그림의 평면 안에서(= 로컬 Z축 기준) 빙글빙글 회전 → 앞으로 구르듯 날아감
     */
    private void render(Thrown t, boolean spin) {
        if (spin) t.angle += SPIN_PER_TICK;
        float roll = (float) Math.toRadians(BASE_TILT_DEGREES) + SPIN_DIRECTION * t.angle;
        Quaternionf rotation = new Quaternionf().rotateZ(roll);
        t.display.setInterpolationDelay(0);
        t.display.setInterpolationDuration(1);
        t.display.setTransformation(new Transformation(new Vector3f(), rotation, new Vector3f(1, 1, 1), new Quaternionf()));

        Location loc = t.pos.toLocation(t.world);
        loc.setYaw(t.yaw);
        loc.setPitch(0);
        t.display.teleport(loc);
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.chargeStart > 0 && s.axe == null) {
            double charge = chargeSeconds(player, s);
            if (charge >= maxCharge(player)) return Component.text("차징 완료! 좌클릭으로 던지기", NamedTextColor.GOLD);
            return Component.text("차징 : " + Cool.format(charge) + " / " + Cool.format(maxCharge(player)) + "s", NamedTextColor.YELLOW);
        }
        // 손도끼 : n.ns / 깜짝폴짝 : n.ns  (둘 다 쿨타임이 아니면 표시 안 함)
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC);
        if (ab <= 0 && ac <= 0) return null;
        return Component.text("손도끼 : " + Cool.format(ab) + "s / 깜짝폴짝 : " + Cool.format(ac) + "s", NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s != null && s.axe != null) discard(s, s.axe);
    }
}
