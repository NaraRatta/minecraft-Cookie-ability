package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Creaking;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Cleanse;
import org.ratta.minecraftCookieAbility.ability.ClientGlow;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.stat.StatEffects;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 90번 전구의 패시브 '감전' (2027-01-01, 사용자)
 *   능력에 맞을 때마다 한 단계 위로 (I 180초 · II 120초 · III 60초), 시간이 끝나면 한 단계 아래로 (그 단계의 시간 전부). III 에서 또 맞으면 60초부터 다시
 *   단계를 먼저 올리고, 올라간 단계의 효과를 줌. 맞거나 단계가 바뀌면 머리 위에 흰 글씨 3초
 *     I   : 약화 1초, 점프 X 1초
 *     II  : 약화 2초, 점프 X 1초. 3초마다 20% 로 2초 동안 엔티티가 안 보임
 *     III : 약화 2.5초. 1초마다 15% 로 2초 동안 엔티티가 안 보임 + 맞을 때마다 바로 2초 (다시 셈)
 *   안 보임 = 플레이어는 hideEntity, 몹은 대상을 놓치고 새로 노리지 못함
 *   카운트 : 재생 · 저항 · 화염 저항 · 포화의 단계 합 × 8% 빨리 감 + 실제로 찬 체력 1 당 1초 (체력이 늘어난 만큼이라 초과 치료는 저절로 빠짐)
 *   카운트 30초마다 전구에게만 발광. II 이상인 엔티티마다 전구 이동 속도 +5% (최대 +100%, 불러와진 엔티티만)
 *   정화 (Cleanse) = 단계와 상관없이 감전이 모두 지워짐 (안 보이던 것도 바로 보임)
 *   전구가 아닌 능력도 걸 수 있음 (37번 애드온) : BulbShock.jolt(시전자, 대상, 최대 단계) — 이동 속도는 전구가 건 것만, 이미 걸린 감전의 주인은 안 바뀜
 * 대상마다 감전은 하나, 주인 = 마지막에 맞힌 전구.
 *
 * ⚠ 설명 · 도감 · 채팅에 적지 않는 것 (사용자) : react · 크리퍼 · 크리킹 · 철골렘 처리
 */
final class BulbShock implements Listener {

    private static final Patch.Val[] STAGE_SEC = {
            Patch.of(90, "shock", "stage1_sec", 180, "감전 I 지속 (초)"),
            Patch.of(90, "shock", "stage2_sec", 120, "감전 II 지속 (초)"),
            Patch.of(90, "shock", "stage3_sec", 60, "감전 III 지속 (초)")};
    private static final Patch.Val[] WEAKEN_MS = {
            Patch.ofInt(90, "shock", "weaken1_ms", 1000, "I 약화 시간"),
            Patch.ofInt(90, "shock", "weaken2_ms", 2000, "II 약화 시간"),
            Patch.ofInt(90, "shock", "weaken3_ms", 2500, "III 약화 시간")};
    private static final Patch.Val WEAKEN = Patch.of(90, "shock", "weaken", -0.5, "공격력 감소량 — 임의로 정한 값");
    private static final Patch.Val NO_JUMP_MS = Patch.ofInt(90, "shock", "no_jump_ms", 1000, "I · II 점프를 막는 시간");
    private static final Patch.Val BLIND_MS = Patch.ofInt(90, "shock", "blind_ms", 2000, "엔티티를 볼 수 없는 시간");
    private static final Patch.Val BLIND2_EVERY = Patch.ofInt(90, "shock", "blind2_every_ticks", 60, "II 확률을 굴리는 간격");
    private static final Patch.Val BLIND2_CHANCE = Patch.of(90, "shock", "blind2_chance", 0.20, "II 확률");
    private static final Patch.Val BLIND3_EVERY = Patch.ofInt(90, "shock", "blind3_every_ticks", 20, "III 확률을 굴리는 간격");
    private static final Patch.Val BLIND3_CHANCE = Patch.of(90, "shock", "blind3_chance", 0.15, "III 확률");
    private static final Patch.Val BLIND_RANGE = Patch.of(90, "shock", "blind_range", 96, "숨길 엔티티를 찾는 거리 — 임의로 정한 값");
    private static final Patch.Val BUFF_FASTER = Patch.of(90, "shock", "buff_faster", 0.08, "버프 단계마다 카운트가 빨라지는 비율");
    private static final Patch.Val HEAL_SEC = Patch.of(90, "shock", "heal_sec", 1.0, "찬 체력 1 당 카운트 (초)");
    private static final Patch.Val GLOW_EVERY = Patch.of(90, "shock", "glow_every_sec", 30, "카운트가 이만큼 갈 때마다 나만 보이는 발광");
    private static final Patch.Val GLOW_TICKS = Patch.ofInt(90, "shock", "shock_glow_ticks", 60, "나만 보이는 발광 시간 — 임의로 정한 값");
    private static final Patch.Val LABEL_TICKS = Patch.ofInt(90, "shock", "label_ticks", 60, "머리 위 글자 시간");
    private static final Patch.Val SPEED_PER = Patch.of(90, "shock", "speed_per", 0.05, "II 이상 엔티티마다 이동 속도");
    private static final Patch.Val SPEED_MAX = Patch.of(90, "shock", "speed_max", 1.0, "이동 속도 최대 증가");
    private static final Patch.Val REACT_BONE = Patch.of(90, "react", "bone", 0.10, "스켈레톤 · 스켈레톤 말");
    private static final Patch.Val REACT_COPPER = Patch.of(90, "react", "copper", 0.10, "대상의 구리 갑옷 · 구리 도구 1개당");
    private static final Patch.Val REACT_WATER = Patch.of(90, "react", "water", 0.05, "물속");
    private static final Patch.Val REACT_RAIN = Patch.of(90, "react", "rain", 0.15, "비를 맞는 중");

    private static final PotionEffectType[] BUFFS = {PotionEffectType.REGENERATION, PotionEffectType.RESISTANCE,
            PotionEffectType.FIRE_RESISTANCE, PotionEffectType.SATURATION};
    private static final String[] ROMAN = {"I", "II", "III"};
    private static final String SPEED_SOURCE = "bulb_shock";

    private static final class Shock {
        UUID owner;
        boolean bulb;                                       // 주인이 전구인지 (이동 속도)
        int stage;                                          // 1 ~ 3
        double left;                                        // 이 단계에서 남은 카운트 (초)
        double counted;                                     // 발광용으로 쌓인 카운트
        double health;
        int nextRoll;
        long blindUntil;
        boolean blind;
        final Set<UUID> hidden = new HashSet<>();
        TextDisplay label;
        int labelUntil;
        int glowUntil;
        Player glowFor;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Shock> shocks = new HashMap<>();
    private final Map<UUID, Integer> sped = new HashMap<>();   // 전구 → 지금 걸어 둔 이동 속도의 엔티티 수
    private int now;

    private static BulbShock instance;

    BulbShock(MinecraftCookieAbility plugin) {
        instance = this;
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Cleanse.onCleanse(e -> drop(e.getUniqueId()));
    }

    // ----- 맞힘 -----

    void hit(Player owner, LivingEntity e) {
        Shock s = shocks.computeIfAbsent(e.getUniqueId(), k -> new Shock());
        if (s.glowFor != null && !owner.getUniqueId().equals(s.owner)) endGlow(s, e);
        s.owner = owner.getUniqueId();
        s.bulb = true;
        raise(s, e, 3);
    }

    /** 다른 능력이 거는 감전 : cap 단계까지만 올림. 이미 그보다 높으면 그대로 */
    static void jolt(Player owner, LivingEntity e, int cap) {
        if (instance == null || e.isDead()) return;
        Shock s = instance.shocks.get(e.getUniqueId());
        if (s != null && s.stage > cap) return;
        if (s == null) {
            s = new Shock();
            s.owner = owner.getUniqueId();
            instance.shocks.put(e.getUniqueId(), s);
        }
        instance.raise(s, e, cap);
    }

    private void raise(Shock s, LivingEntity e, int cap) {
        if (s.stage == 0) s.health = e.getHealth();
        int before = s.stage;
        s.stage = Math.min(cap, s.stage + 1);
        s.left = STAGE_SEC[s.stage - 1].d();
        if (s.stage != before) s.nextRoll = now + every(s.stage);
        label(s, e);
        if (e instanceof Creeper c) {                       // 효과 X, III = 충전된 크리퍼 (체력 등은 그대로)
            if (s.stage == 3 && !c.isPowered()) {
                c.setPowered(true);
                c.getWorld().playSound(c.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.8f, 1.6f);
            }
            return;
        }
        long weak = WEAKEN_MS[s.stage - 1].l();
        StatEffects.apply(e, Attribute.ATTACK_DAMAGE, "bulb_weaken", WEAKEN.d(), AttributeModifier.Operation.MULTIPLY_SCALAR_1, weak);
        if (s.stage < 3 && !AbilityUtil.isCcImmune(e)) {
            StatEffects.apply(e, Attribute.JUMP_STRENGTH, "bulb_no_jump", -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1, NO_JUMP_MS.l());
        }
        if (e instanceof Creaking || e instanceof IronGolem) Root.stagger(e, weak);
        if (s.stage == 3) blind(s, e);
    }

    /** 공격력에 곱할 비율 (0 = 피해 없음) */
    static double react(LivingEntity e) {
        if (e instanceof Creeper) return 0;
        double r = e.getType() == EntityType.SKELETON || e.getType() == EntityType.SKELETON_HORSE ? REACT_BONE.d() : 0;
        EntityEquipment eq = e.getEquipment();
        if (eq != null) {
            int n = 0;
            for (ItemStack it : eq.getArmorContents()) if (copper(it, "_HELMET", "_CHESTPLATE", "_LEGGINGS", "_BOOTS")) n++;
            if (copper(eq.getItemInMainHand(), TOOLS)) n++;
            if (copper(eq.getItemInOffHand(), TOOLS)) n++;
            r += n * REACT_COPPER.d();
        }
        if (e.isInWater()) r += REACT_WATER.d();
        if (e.isInRain()) r += REACT_RAIN.d();
        return r;
    }

    private static final String[] TOOLS = {"_SWORD", "_AXE", "_PICKAXE", "_SHOVEL", "_HOE", "_SPEAR"};

    private static boolean copper(ItemStack it, String... ends) {
        if (it == null || it.getType() == Material.AIR || !it.getType().name().startsWith("COPPER_")) return false;
        for (String end : ends) if (it.getType().name().endsWith(end)) return true;
        return false;
    }

    // ----- 매 틱 -----

    void tick() {
        now++;
        if (shocks.isEmpty() && sped.isEmpty()) return;
        Map<UUID, Integer> strong = new HashMap<>();
        for (Map.Entry<UUID, Shock> en : new ArrayList<>(shocks.entrySet())) {
            Shock s = en.getValue();
            LivingEntity e = plugin.getServer().getEntity(en.getKey()) instanceof LivingEntity le && le.isValid() ? le : null;
            double step = 0.05;
            if (e != null) {
                if (e.isDead()) {
                    drop(en.getKey());
                    continue;
                }
                step *= 1 + buffLevels(e) * BUFF_FASTER.d();
                step += Math.max(0, e.getHealth() - s.health) * HEAL_SEC.d();
                s.health = e.getHealth();
            }
            if (!count(s, e, step)) {
                drop(en.getKey());
                continue;
            }
            if (e == null) continue;                        // 나가 있거나 불러와지지 않음 = 시간만 흐름
            if (s.stage >= 2) {
                if (s.bulb) strong.merge(s.owner, 1, Integer::sum);
                roll(s, e);
            }
            tickBlind(s, e);
            tickLabel(s, e);
            tickGlow(s, e);
        }
        speed(strong);
    }

    /** 카운트를 step 초 진행. @return 감전이 모두 끝났으면 false */
    private boolean count(Shock s, LivingEntity e, double step) {
        s.left -= step;
        s.counted += step;
        if (s.counted >= GLOW_EVERY.d()) {
            s.counted %= Math.max(0.05, GLOW_EVERY.d());
            s.glowUntil = now + GLOW_TICKS.i();
        }
        boolean down = false;
        while (s.left <= 0) {
            if (--s.stage <= 0) return false;
            s.left += STAGE_SEC[s.stage - 1].d();
            down = true;
        }
        if (down) {
            s.nextRoll = now + every(s.stage);
            if (e != null) label(s, e);
        }
        return true;
    }

    private static int buffLevels(LivingEntity e) {
        int n = 0;
        for (PotionEffectType t : BUFFS) {
            PotionEffect pe = e.getPotionEffect(t);
            if (pe != null) n += Math.max(0, pe.getAmplifier()) + 1;
        }
        return n;
    }

    private static int every(int stage) {
        return Math.max(1, stage == 3 ? BLIND3_EVERY.i() : BLIND2_EVERY.i());
    }

    private void roll(Shock s, LivingEntity e) {
        if (now < s.nextRoll) return;
        s.nextRoll = now + every(s.stage);
        if (ThreadLocalRandom.current().nextDouble() < (s.stage == 3 ? BLIND3_CHANCE.d() : BLIND2_CHANCE.d())) blind(s, e);
    }

    // ----- 엔티티가 안 보임 -----

    private void blind(Shock s, LivingEntity e) {
        if (e instanceof Creeper || AbilityUtil.isCcImmune(e)) return;
        long ms = Cc.ms(e, Cc.Type.BLIND, BLIND_MS.l());
        if (ms <= 0) return;
        s.blindUntil = Math.max(s.blindUntil, System.currentTimeMillis() + ms);
        if (s.blind) return;
        s.blind = true;
        e.getWorld().playSound(e.getLocation(), Sound.BLOCK_REDSTONE_TORCH_BURNOUT, 0.6f, 1.4f);
        cover(s, e);
    }

    private void tickBlind(Shock s, LivingEntity e) {
        if (!s.blind) return;
        if (System.currentTimeMillis() >= s.blindUntil || AbilityUtil.isCcImmune(e)) endBlind(s, e);
        else if (now % 5 == 0) cover(s, e);                 // 새로 다가온 것도
    }

    private void cover(Shock s, LivingEntity e) {
        if (e instanceof Mob mob) {
            mob.setTarget(null);
            return;
        }
        if (!(e instanceof Player p)) return;
        double r = BLIND_RANGE.d();
        for (Entity o : p.getNearbyEntities(r, r, r)) {
            if (o.equals(p.getVehicle()) || p.getPassengers().contains(o) || !p.canSee(o)) continue;   // 원래 안 보이던 것은 건드리지 않음 (끝날 때 보이게 되지 않도록)
            p.hideEntity(plugin, o);
            s.hidden.add(o.getUniqueId());
        }
    }

    private void endBlind(Shock s, Entity e) {
        s.blind = false;
        s.blindUntil = 0;
        if (e instanceof Player p && p.isOnline()) {
            for (UUID id : s.hidden) {
                Entity o = plugin.getServer().getEntity(id);
                if (o != null) p.showEntity(plugin, o);
            }
        }
        s.hidden.clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (event.getTarget() == null) return;
        Shock s = shocks.get(event.getEntity().getUniqueId());
        if (s != null && s.blind) event.setCancelled(true);
    }

    // ----- 머리 위 글자 · 발광 · 이동 속도 -----

    private static Location above(LivingEntity e) {
        Location at = e.getLocation().add(0, e.getHeight() + 0.9, 0);
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    private void label(Shock s, LivingEntity e) {
        s.labelUntil = now + LABEL_TICKS.i();
        if (s.label == null || !s.label.isValid()) {
            if (s.label != null) s.label.remove();
            s.label = e.getWorld().spawn(above(e), TextDisplay.class, d -> {
                d.setPersistent(false);
                d.setBillboard(Display.Billboard.CENTER);
                d.setShadowed(true);
                d.setTeleportDuration(1);
                d.setBrightness(new Display.Brightness(15, 15));
            });
        }
        s.label.text(Component.text("감전 " + ROMAN[s.stage - 1], NamedTextColor.WHITE));
    }

    private void tickLabel(Shock s, LivingEntity e) {
        if (s.label == null) return;
        if (now >= s.labelUntil || s.label.getWorld() != e.getWorld()) endLabel(s);
        else s.label.teleport(above(e));
    }

    private static void endLabel(Shock s) {
        if (s.label != null) s.label.remove();
        s.label = null;
    }

    private void tickGlow(Shock s, LivingEntity e) {
        Player p = plugin.getServer().getPlayer(s.owner);
        if (now >= s.glowUntil || p == null || p.getWorld() != e.getWorld()) {
            endGlow(s, e);
            return;
        }
        s.glowFor = p;
        if (now % 2 == 0) ClientGlow.show(p, e);
    }

    private static void endGlow(Shock s, Entity e) {
        if (s.glowFor != null && e != null) ClientGlow.hide(s.glowFor, e);
        s.glowFor = null;
    }

    private void speed(Map<UUID, Integer> strong) {
        for (UUID id : new ArrayList<>(sped.keySet())) {
            if (strong.containsKey(id)) continue;
            sped.remove(id);
            Player p = plugin.getServer().getPlayer(id);
            if (p != null) PlayerSpeed.clear(p, SPEED_SOURCE);
        }
        for (Map.Entry<UUID, Integer> en : strong.entrySet()) {
            Player p = plugin.getServer().getPlayer(en.getKey());
            if (p == null || en.getValue().equals(sped.get(en.getKey()))) continue;
            sped.put(en.getKey(), en.getValue());
            PlayerSpeed.set(p, SPEED_SOURCE, 1 + Math.min(SPEED_MAX.d(), en.getValue() * SPEED_PER.d()), 1, false);
        }
    }

    // ----- 정리 -----

    /** @return 감전이 있었으면 true */
    private boolean drop(UUID target) {
        Shock s = shocks.remove(target);
        if (s == null) return false;
        Entity e = plugin.getServer().getEntity(target);
        endBlind(s, e);
        endGlow(s, e);
        endLabel(s);
        return true;
    }

    /** 능력이 바뀜 : 이 전구가 건 감전을 모두 지움 */
    void dropOwner(UUID owner) {
        List<UUID> mine = new ArrayList<>();
        for (Map.Entry<UUID, Shock> en : shocks.entrySet()) if (owner.equals(en.getValue().owner)) mine.add(en.getKey());
        mine.forEach(this::drop);
        Player p = plugin.getServer().getPlayer(owner);
        if (sped.remove(owner) != null && p != null) PlayerSpeed.clear(p, SPEED_SOURCE);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        drop(event.getEntity().getUniqueId());
    }

    /** 나가면 시간만 계속 흐름 (다시 들어오면 이어짐). 공용 PlayerSpeed 는 나갈 때 스스로 지워짐 */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        sped.remove(id);
        for (Shock s : shocks.values()) if (s.glowFor == event.getPlayer()) s.glowFor = null;
        Shock s = shocks.get(id);
        if (s == null) return;
        endBlind(s, event.getPlayer());
        endLabel(s);
    }
}
