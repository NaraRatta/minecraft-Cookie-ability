package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.HealBan;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WingFlight;
import org.ratta.minecraftCookieAbility.ability.Wings;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 88번 - Palm wine (Claude, 2026-12-02)
 *   [앉기 + F] 검은 날개 꺼내기 · 넣기, 비행 · 활공 · 배고픔 = 공통 규칙 (WingFlight)
 *   [날개를 꺼낸 채 무기 들고 우클릭] 술잔 3개 (정면 + 좌우 사선), 간격 = 내 공격속도, 초속 40m 곡사
 *        9번 던질 수 있고 (한 번에 1 감소) 2.5초 동안 안 던지면 바로 9 (2026-12-03)
 *        맞은 대상 = 재생 20초. 또 맞으면 +20초 (한 번 던진 것에서는 한 번만, 이미 60초 이상이면 X) · 술잔마다 한 단계 ↑ (최대 VI). VI 에서 또 맞으면 치유금지 (HealBan, 재생이 끝날 때까지)
 *        치유금지인 대상에게 맞히면 공격력 150% (한 번 던질 때 대상마다 한 번). 맞은 대상은 30초간 재생으로 체력이 차지 않음
 *        치유금지 대상 한 명당 나는 초당 1 회복, 30초 동안 술병 피해를 안 받으면 2초마다 위더 피해 (HealBan)
 */
public class Ability88_PalmWine extends WingFlight {

    // 술잔
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val THROW_MS = Patch.ofInt(88, "wing right cups", "throw_ms", 625, "검 (공격속도 1.6) 기준 간격 = 1초 ÷ 공격속도");
    private static final Patch.Val CUPS = Patch.ofInt(88, "wing right cups", "cups", 9, "던질 수 있는 횟수 (한 번 = 3개)");
    private static final Patch.Val REFILL_MS = Patch.ofInt(88, "wing right cups", "refill_ms", 2500, "안 던지면 한꺼번에 다 참");
    private static final Patch.Val DAMAGE = Patch.of(88, "wing right cups", "damage", 1.2, "치유금지 대상 술잔 피해 (2026-12-04 메모 : 150 → 120%)");
    private static final Patch.Val SPEED = Patch.of(88, "wing right cups", "speed", 2.0, "초속 40m, 중력은 임의로 정한 값");
    private static final Patch.Val SIDE_DEG = Patch.of(88, "wing right cups", "side_deg", 15, "사선 각도 — 임의로 정한 값");
    private static final Patch.Val RANGE = Patch.of(88, "wing right cups", "range", 60, "— 임의로 정한 값");
    private static final Patch.Val REGEN_TICKS = Patch.ofInt(88, "wing right cups", "regen_ticks", 400, "REGEN_TICKS");
    private static final Patch.Val REGEN_MAX_AMP = Patch.ofInt(88, "wing right cups", "regen_max_amp", 5, "REGEN_MAX_AMP");
    private static final Patch.Val REGEN_NO_EXTEND = Patch.ofInt(88, "wing right cups", "regen_no_extend", 1200, "재생이 60초 이상 남았으면 연장 X");
    private static final Patch.Val REGEN_PAUSE_MS = Patch.ofInt(88, "wing right cups", "regen_pause_ms", 30_000, "맞으면 재생으로 체력이 차는 것을 멈춤");
    // ===== 여기까지 =====
    private static final double GRAVITY = 0.05;   // 초속 40m, 중력은 임의로 정한 값
    private static final double HIT_RADIUS = 0.1;   // — 임의로 정한 값
    private static final float GLASS_SCALE = 0.5f;               // — 임의로 정한 값
    private static final Particle.DustOptions WINE = new Particle.DustOptions(Color.fromRGB(240, 110, 160), 1.0f);

    private static final class State {
        long nextThrow, lastThrow;
        int cups = CUPS.i();
    }

    /** 한 번에 던진 술잔 3개가 같이 쓰는 기록 */
    private static final class Volley {
        UUID owner;
        double damage;
        ItemStack weapon;            // 던질 때 들고 있던 무기 (시리즈 효과)
        final Set<UUID> extended = new HashSet<>(), damaged = new HashSet<>(), banned = new HashSet<>();
    }

    private static final class Glass {
        final WaterShot water = new WaterShot(RANGE.d());
        AbilityUtil.Pierce pc;      // 관통 인챈트
        Volley volley;
        Location pos;
        Vector vel;
        double traveled;
        float spin;
        ItemDisplay display;
    }

    private final Map<UUID, State> states = new HashMap<>();
    private final List<Glass> glasses = new ArrayList<>();

    public Ability88_PalmWine(MinecraftCookieAbility plugin) {
        super(plugin, Wings.DEMON, Sound.ENTITY_ENDER_DRAGON_FLAP, 0xFF8CC0, "한잔해!");
        HealBan.init(plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickGlasses, 1L, 1L);
    }

    @Override
    public int id() {
        return 88;
    }

    @Override
    public String name() {
        return "Palm wine";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    // ----- 술잔 -----

    @Override
    public boolean onRightClick(Player p, AbilityManager manager) {
        if (!worn(p.getUniqueId()) || !weapon(AbilityUtil.mainHand(p))) return false;
        State s = state(p);
        long now = System.currentTimeMillis();
        if (now < s.nextThrow || Root.isDisarmed(p)) return true;
        refill(s, now);
        if (s.cups <= 0) {
            manager.coolSound(p);
            return true;
        }
        s.cups--;
        s.lastThrow = now;
        s.nextThrow = now + AbilityUtil.attackInterval(p, THROW_MS.l());
        Volley v = new Volley();
        v.owner = p.getUniqueId();
        v.weapon = AbilityUtil.mainHand(p).clone();
        double atk = StatBridge.getAttackDamage(p);
        v.damage = atk * DAMAGE.d();
        HealBan.attack(p, atk);
        Location eye = p.getEyeLocation();
        // 좌우 사선 = 내 시선의 위쪽 축을 기준으로 벌림 (위아래를 봐도 좌우로 퍼짐)
        Vector look = eye.getDirection(), up = look.clone().getCrossProduct(AbilityUtil.horizontalRight(p)).multiply(-1).normalize();
        int side = AbilityUtil.multishot(p) ? 2 : 1;   // 다중 발사 : 술잔 3 → 5
        for (int i = -side; i <= side; i++) launch(p, v, eye, look.clone().rotateAroundNonUnitAxis(up, Math.toRadians(SIDE_DEG.d() * i)));
        p.swingMainHand();
        p.getWorld().playSound(eye, Sound.ENTITY_SPLASH_POTION_THROW, 0.8f, 0.9f);
        p.getWorld().playSound(eye, Sound.BLOCK_GLASS_HIT, 0.5f, 1.6f);
        return true;
    }

    private static void refill(State s, long now) {
        if (s.cups < CUPS.i() && now - s.lastThrow >= REFILL_MS.l()) s.cups = CUPS.i();
    }

    @Override
    protected Component rightBar(Player p) {
        State s = state(p);
        refill(s, System.currentTimeMillis());
        return Component.text("마셔라! " + s.cups + "/" + CUPS.i(), s.cups > 0 ? NamedTextColor.WHITE : NamedTextColor.GRAY);
    }

    private void launch(Player p, Volley v, Location eye, Vector dir) {
        AbilityUtil.useWear(p, v.weapon);
        Glass g = new Glass();
        g.volley = v;
        g.pc = new AbilityUtil.Pierce(p);
        g.pos = eye.clone().subtract(0, 0.15, 0);
        g.pos.setYaw(0);
        g.pos.setPitch(0);
        double f = AbilityUtil.arcSlow(p);                         // 곡사 = 공격속도 (느릴 때만)
        AbilityUtil.setArc(g, f);
        g.vel = dir.normalize().multiply(SPEED.d() / f);
        ItemStack it = new ItemStack(Material.PAPER);
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("auric", "palm_wine_glass"));
        it.setItemMeta(meta);
        g.display = p.getWorld().spawn(g.pos, ItemDisplay.class, d -> {
            d.setItemStack(it);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setInterpolationDuration(1);
            d.setTransformation(tumble(g));
        });
        glasses.add(g);
    }

    /** 날아가는 방향으로 빙글빙글 */
    private static Transformation tumble(Glass g) {
        return new Transformation(new Vector3f(), CubeModel.lookAlong(g.vel).rotateX(g.spin), new Vector3f(GLASS_SCALE), new Quaternionf());
    }

    private void tickGlasses() {
        for (Iterator<Glass> it = glasses.iterator(); it.hasNext(); ) {
            Glass g = it.next();
            Player owner = Bukkit.getPlayer(g.volley.owner);
            World w = g.pos.getWorld();
            if (owner == null || !g.display.isValid() || g.traveled >= RANGE.d()) {
                g.display.remove();
                it.remove();
                continue;
            }
            Vector move = g.vel.clone().multiply(g.water.speed());
            double len = move.length();
            RayTraceResult hit = w.rayTrace(g.pos, g.vel.clone().normalize(), len, FluidCollisionMode.NEVER, true, HIT_RADIUS,
                    e -> e.isValid() && AbilityUtil.canHit(owner, e) && g.pc.fresh(e));
            Vector next = hit != null ? hit.getHitPosition() : g.pos.toVector().add(move);
            if (!g.water.advance(w, g.pos.toVector(), next) && (g.water.range() < RANGE.d() || g.water.speed() < WaterShot.MIN_SPEED)) {
                g.display.remove();
                it.remove();
                continue;
            }
            if (hit != null && hit.getHitEntity() instanceof LivingEntity pt && g.pc.canPass() && g.pc.fresh(pt)) {   // 관통 : 맞히고 계속 날아감
                double pm = g.pc.mult();
                g.pc.after(pt);
                splash(owner, g.volley, pt, g.water.damage() * pm);
                g.traveled += g.pos.toVector().distance(next);
                g.pos = next.toLocation(w);
                continue;
            }
            if (hit != null) {
                Location at = hit.getHitPosition().toLocation(w);
                w.playSound(at, Sound.BLOCK_GLASS_BREAK, 0.8f, 1.3f);
                w.spawnParticle(Particle.BLOCK, at, 10, 0.12, 0.12, 0.12, 0, Material.PINK_STAINED_GLASS.createBlockData());
                w.spawnParticle(Particle.DUST, at, 12, 0.25, 0.2, 0.25, 0, WINE);
                g.display.remove();
                it.remove();
                if (hit.getHitEntity() instanceof LivingEntity target) splash(owner, g.volley, target, g.water.damage() * g.pc.mult());
                continue;
            }
            g.pos.add(move);
            g.traveled += len;
            g.vel.setY(g.vel.getY() - GRAVITY * AbilityUtil.arcOf(g));
            g.spin += 0.45f;
            g.display.teleport(g.pos);
            g.display.setInterpolationDelay(0);
            g.display.setTransformation(tumble(g));
        }
    }

    private void splash(Player owner, Volley v, LivingEntity t, double damageMult) {
        UUID id = t.getUniqueId();
        HealBan.pauseRegen(t, REGEN_PAUSE_MS.l());
        if (HealBan.isBanned(t)) {
            if (!v.banned.contains(id)) hurt(owner, v, t, damageMult);         // 방금 건 술잔 묶음은 피해 X
            return;
        }
        PotionEffect cur = t.getPotionEffect(PotionEffectType.REGENERATION);
        if (cur != null && cur.getAmplifier() >= REGEN_MAX_AMP.i()) {
            if (HealBan.apply(t, owner)) v.banned.add(id);
            return;
        }
        boolean extend = v.extended.add(id) && (cur == null || cur.getDuration() < REGEN_NO_EXTEND.i());                       // 한 번 던진 것에서는 시간은 한 번만, 단계는 술잔마다
        int amp = cur == null ? 0 : cur.getAmplifier() + 1;
        int ticks = cur == null ? REGEN_TICKS.i() : cur.isInfinite() ? PotionEffect.INFINITE_DURATION : cur.getDuration() + (extend ? REGEN_TICKS.i() : 0);
        t.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, ticks, amp));
        if (!t.hasPotionEffect(PotionEffectType.REGENERATION)) {   // 언데드 등 재생이 안 걸리는 대상 = 바로 피해
            hurt(owner, v, t, damageMult);
            return;
        }
        t.getWorld().playSound(t.getLocation(), Sound.ENTITY_GENERIC_DRINK, 0.7f, 0.8f + amp * 0.12f);
    }

    /** 한 번 던질 때 대상마다 한 번만 */
    private void hurt(Player owner, Volley v, LivingEntity t, double damageMult) {
        if (!v.damaged.add(t.getUniqueId())) return;
        HealBan.glassHit(t);
        t.setNoDamageTicks(0);
        AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(t, v.damage * damageMult, owner, v.weapon, AbilityUtil.Kind.PROJECTILE));
        t.getWorld().spawnParticle(Particle.CRIT, t.getLocation().add(0, t.getHeight() / 2, 0), 10, 0.3, 0.4, 0.3, 0.2);
    }

    // ----- 정리 -----

    @Override
    public void clear(UUID uuid) {
        super.clear(uuid);
        states.remove(uuid);
    }

    @Override
    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Glass g : glasses) g.display.remove();
        glasses.clear();
        super.onDisable(event);
    }
}
