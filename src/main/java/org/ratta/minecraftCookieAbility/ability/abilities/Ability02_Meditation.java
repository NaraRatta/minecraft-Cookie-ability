package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.Cleanse;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.Patch;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 2번 - 고유능력 : 명상
 *
 * 제자리에서 움직이지 않고 2초간 가만히 있으면 명상 시작 = 체력 1, 배고픔 1 회복. 그 뒤 5초마다 또 회복
 * (움직이면 명상 끝, 다시 2초부터. 고개만 돌리는 건 움직임으로 치지 않음. 회복 사이는 언제나 5초 이상)
 *
 * 명상 효과 (effect) = 가만히 있는 명상 (self) · 공도 (linger) · 칼로 물베기 (slash) 중 하나라도 켜져 있음
 *   애드온의 "명상 시작 · 발동" = 효과가 없다가 켜지는 순간 (begin)
 *
 * 💡 2026-12-24 : 회복 간격을 cool_ps 대신 lastHeal 로 셈 (가만히 서서 애드온 창을 보면 명상 때문에 "쿨타임 중" 이 되던 것)
 */
public class Ability02_Meditation implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val STILL_TENTHS = Patch.ofInt(2, "passive", "still_tenths", 20, "가만히 있어야 하는 시간 (0.1초 단위, 20 = 2초)");
    private static final Patch.Val INNER_COOLDOWN = Patch.of(2, "passive", "inner_cooldown", 3.0, "회복 간격 = 이 시간 + 가만히 있어야 하는 시간");
    private static final Patch.Val HEAL_AMOUNT = Patch.of(2, "passive", "heal_amount", 1.0, "회복할 체력 (1 = 하트 반 칸)");
    private static final Patch.Val FOOD_AMOUNT = Patch.ofInt(2, "passive", "food_amount", 1, "회복할 배고픔 (1 = 고기 반 칸)");
    private static final Patch.Val LINGER = Patch.of(2, "addon", "linger", 10.0, "공도 : 명상이 끝난 뒤 효과 유지 (초)");
    private static final Patch.Val SHIELD_AMOUNT = Patch.of(2, "addon", "shield_amount", 1.0, "대공지정 : 한 번에 얻는 흡수");
    private static final Patch.Val SHIELD_CAP = Patch.of(2, "addon", "shield_cap", 0.75, "대공지정 : 흡수 한도 = 최대 체력 × 75%");
    private static final Patch.Val SLASH = Patch.of(2, "addon", "slash", 6.0, "칼로 물베기 : 피해를 입었을 때 효과 시간 (초)");
    private static final Patch.Val IMMUNE = Patch.of(2, "addon", "immune", 2.0, "유수부쟁 : 모든 피해를 받지 않는 시간 (초)");
    private static final Patch.Val IMMUNE_REST = Patch.of(2, "addon", "immune_rest", 10.0, "유수부쟁 : 명상 효과가 이만큼 없어야 다시 발동 (초)");
    // ===== 여기까지 =====
    private static final double MOVE_EPSILON = 0.01;     // 이만큼 이하로 움직인 건 가만히 있는 것으로 봄
    private static final double FORGET_RANGE = 64;       // 추도단수 : 이 안에서 이미 쫓던 몹도 나를 잊음

    // 애드온 순서 (ADD_ONS 와 같게)
    private static final int PURIFY = 0, KEEP = 1, SHIELD = 2, HIDE = 3, HURT = 4, FLOW = 5;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("공의", Material.MILK_BUCKET, "명상이 시작되면", "모든 해로운 효과를 정화한다."),
            AddOn.of("공도", Material.FEATHER, "명상이 끝나고 나서도", "10초 동안 효과가 유지된다."),
            AddOn.of("대공지정", Material.GOLDEN_APPLE, "체력과 배고픔이 가득할 때", "명상 효과 중 5초마다 흡수 1 을 얻는다.", "최대 체력의 75% 까지"),
            AddOn.of("추도단수", Material.INK_SAC, "몬스터가 나를 인식하는 범위가 0m 가 된다.", "한 번 공격하면 풀리고, 다시 명상해야 돌아온다."),
            AddOn.of("칼로물베기", Material.IRON_SWORD, "피해를 입으면 6초 동안", "명상 효과가 발동한다.", "6초를 넘겨 이어지지 않는다."),
            AddOn.of("유수부쟁", Material.WATER_BUCKET, "명상 효과가 발동하면", "2초 동안 모든 피해를 받지 않는다.", "명상이 10초 동안 없었어야 다시 발동"));

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey shieldKey;

    /** 플레이어별 상태 (시각은 모두 서버 틱) */
    private final Map<UUID, State> states = new HashMap<>();

    private static final class State {
        double x, y, z;
        boolean placed;             // x y z 를 한 번이라도 적었는지
        int stillTenths;
        boolean self;               // 가만히 있어서 하는 명상
        boolean effect;             // 명상 효과가 켜져 있음
        int lastHeal = Integer.MIN_VALUE / 2;
        int lastEffect = Integer.MIN_VALUE / 2;
        int lingerUntil, slashUntil, immuneUntil;
        boolean hidden;             // 추도단수가 되고 있음 (평소에 항상, 2026-12-24 사용자)
        boolean exposed;            // 공격해서 풀림 → 다시 명상해야 돌아옴
        int calm;                   // 마지막 공격 · 움직임 뒤로 가만히 있던 시간 (0.1초)
        double shield;              // 대공지정으로 얻은 흡수
    }

    public Ability02_Meditation(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.shieldKey = new NamespacedKey(plugin, "meditation_shield");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 2;
    }

    @Override
    public String name() {
        return "명상";
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private static boolean on(Player p, int addOn) {
        return AddOns.on(p, 2, addOn);
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private static int ticks(Patch.Val seconds) {
        return (int) Math.round(seconds.d() * 20);
    }

    @Override
    public boolean ticksPassively() {
        return true; // 가만히 있는지 0.1초마다 확인해야 함
    }

    // =========================================================================
    // 0.1초마다
    // =========================================================================

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = states.computeIfAbsent(player.getUniqueId(), k -> new State());
        Location loc = player.getLocation();
        boolean moved = !s.placed || Math.abs(loc.getX() - s.x) > MOVE_EPSILON
                || Math.abs(loc.getY() - s.y) > MOVE_EPSILON
                || Math.abs(loc.getZ() - s.z) > MOVE_EPSILON;
        s.x = loc.getX();
        s.y = loc.getY();
        s.z = loc.getZ();
        s.placed = true;
        if (player.isDead()) {
            stop(player, s);
            return;
        }

        int now = Bukkit.getCurrentTick();
        boolean ready = now - s.lastHeal >= ticks(INNER_COOLDOWN) + STILL_TENTHS.i() * 2;
        if (moved) {
            s.stillTenths = s.calm = 0;
            if (s.self && on(player, KEEP)) s.lingerUntil = now + ticks(LINGER);
            s.self = false;
        } else {
            s.stillTenths++;
            s.calm++;
            if (!s.self && s.stillTenths >= STILL_TENTHS.i() && (s.effect || ready)) s.self = true;
        }

        // 도중에 끈 애드온
        if (!on(player, KEEP)) s.lingerUntil = 0;
        if (!on(player, HURT)) s.slashUntil = 0;
        if (s.shield > 0 && !on(player, SHIELD)) endShield(player, s);

        if (s.exposed && s.self && s.calm >= STILL_TENTHS.i()) {                // 공격한 뒤 새로 2초 명상
            s.exposed = false;
            player.getWorld().spawnParticle(Particle.SMOKE, loc.clone().add(0, 1, 0), 16, 0.3, 0.6, 0.3, 0.01);
        }
        boolean hide = on(player, HIDE) && !s.exposed;
        if (hide && (!s.hidden || player.getTicksLived() % 20 < 2)) forget(player);   // 이벤트 없이 잡힌 대상 (도발 등) 도 1초마다
        s.hidden = hide;

        boolean effect = s.self || now < s.lingerUntil || now < s.slashUntil;
        if (effect && !s.effect) begin(player, s, now);
        s.effect = effect;
        if (effect) {
            s.lastEffect = now;
            if (ready) {
                restore(player, s);
                s.lastHeal = now;
            }
        }
        if (actionBar(player, manager) != null) manager.showActionBar(player);
    }

    /** 명상 효과가 없다가 켜지는 순간 */
    private void begin(Player p, State s, int now) {
        Location c = p.getLocation().add(0, 1, 0);
        if (on(p, PURIFY) && Cleanse.all(p)) {
            p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, c, 14, 0.4, 0.6, 0.4, 0);
            p.getWorld().playSound(c, Sound.BLOCK_BEACON_ACTIVATE, 0.5f, 1.8f);
        }
        if (on(p, FLOW) && now - s.lastEffect >= ticks(IMMUNE_REST)) {
            s.immuneUntil = now + ticks(IMMUNE);
            p.getWorld().spawnParticle(Particle.SPLASH, c, 40, 0.5, 0.7, 0.5, 0.1);
            p.getWorld().playSound(c, Sound.ITEM_BUCKET_EMPTY, 0.7f, 1.6f);
        }
    }

    /** 이미 나를 쫓던 몹이 잊게 함 */
    private static void forget(Player p) {
        for (Entity e : p.getNearbyEntities(FORGET_RANGE, FORGET_RANGE, FORGET_RANGE)) {
            if (!(e instanceof Mob mob) || mob.getTarget() != p) continue;
            mob.setTarget(null);
            if (mob.getTarget() == p) forgetBrain(mob);
        }
    }

    /** 피글린 · 호글린 · 워든처럼 기억 (Brain) 으로 노리는 몹은 setTarget(null) 이 안 통함 → 공격 대상 · 화난 상대 기억을 지움 (API 에 없어서 리플렉션) */
    private static void forgetBrain(Mob mob) {
        mob.setMemory(org.bukkit.entity.memory.MemoryKey.ANGRY_AT, null);
        try {
            Object handle = mob.getClass().getMethod("getHandle").invoke(mob);
            Object brain = handle.getClass().getMethod("getBrain").invoke(handle);
            Class<?> type = Class.forName("net.minecraft.world.entity.ai.memory.MemoryModuleType", true, handle.getClass().getClassLoader());
            brain.getClass().getMethod("eraseMemory", type).invoke(brain, type.getField("ATTACK_TARGET").get(null));
        } catch (ReflectiveOperationException ignored) {
            // 서버 버전이 바뀌어 이름이 달라지면 이 몹들만 계속 노림
        }
    }

    private void restore(Player player, State s) {
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        double max = maxHealth == null ? 20 : maxHealth.getValue();
        if (on(player, SHIELD) && player.getHealth() >= max - 1e-3 && player.getFoodLevel() >= 20) {
            gainShield(player, s, max * SHIELD_CAP.d());
            return;
        }
        player.setHealth(Math.min(max, player.getHealth() + HEAL_AMOUNT.d()));
        player.setFoodLevel(Math.max(player.getFoodLevel(), Math.min(20, player.getFoodLevel() + FOOD_AMOUNT.i())));
    }

    // =========================================================================
    // 대공지정 : 흡수
    // =========================================================================

    /** cap = 흡수 전체 (다른 데서 얻은 것 포함) 한도 */
    private void gainShield(Player p, State s, double cap) {
        double cur = p.getAbsorptionAmount(), add = Math.min(SHIELD_AMOUNT.d(), cap - cur);
        if (add <= 1e-6) return;
        s.shield = Math.min(s.shield, cur) + add;             // 맞아서 깎인 만큼은 한도에서도 뺌
        setShieldCap(p, s.shield);
        p.setAbsorptionAmount(cur + add);
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.5f, 1.3f);
    }

    private void setShieldCap(Player p, double v) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_ABSORPTION);
        if (a == null) return;
        a.removeModifier(shieldKey);
        if (v > 0) a.addTransientModifier(new AttributeModifier(shieldKey, v, AttributeModifier.Operation.ADD_NUMBER));
    }

    private void endShield(Player p, State s) {
        if (s.shield <= 0) return;
        double left = Math.max(0, p.getAbsorptionAmount() - s.shield);
        s.shield = 0;
        setShieldCap(p, 0);
        AttributeInstance a = p.getAttribute(Attribute.MAX_ABSORPTION);
        p.setAbsorptionAmount(a == null ? left : Math.min(left, a.getValue()));
    }

    // =========================================================================
    // 피해 · 어그로
    // =========================================================================

    /** 유수부쟁 (/kill 만 통함) */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onImmune(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || event.getCause() == EntityDamageEvent.DamageCause.KILL) return;
        State s = states.get(p.getUniqueId());
        if (s != null && Bukkit.getCurrentTick() < s.immuneUntil && owns(p)) event.setCancelled(true);
    }

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        // 추도단수 : 내가 때리면 끝 (가시로 되돌려준 피해는 공격 X)
        if (event.getDamageSource().getCausingEntity() instanceof Player by && by != event.getEntity()
                && event.getEntity() instanceof LivingEntity && !(event.getEntity() instanceof ArmorStand)
                && event.getCause() != EntityDamageEvent.DamageCause.THORNS) {
            State s = states.get(by.getUniqueId());
            if (s != null && s.hidden) s.exposed = true;
            if (s != null) {
                s.hidden = false;
                s.calm = 0;
            }
        }
        // 칼로 물베기 : 이미 발동 중이면 늘리지 않음. 효과는 다음 확인 (0.1초 안) 에 켜짐
        if (!(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || !owns(p) || !on(p, HURT)) return;
        double taken = event.getFinalDamage();
        if (event.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION)) taken -= event.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION);   // 흡수로 막은 것도 피해
        int now = Bukkit.getCurrentTick();
        if (taken > 1e-6 && now >= s.slashUntil) s.slashUntil = now + ticks(SLASH);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (!(event.getTarget() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.hidden && owns(p)) event.setCancelled(true);
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return null;
        int now = Bukkit.getCurrentTick(), left = Math.max(s.lingerUntil, s.slashUntil) - now;
        StringBuilder b = new StringBuilder();
        if (now < s.immuneUntil) b.append("무적 ").append(Cool.format((s.immuneUntil - now) / 20.0)).append("s");
        if (!s.self && left > 0) b.append(b.isEmpty() ? "" : " · ").append("명상 ").append(Cool.format(left / 20.0)).append("s");
        if (s.exposed && on(player, HIDE)) b.append(b.isEmpty() ? "" : " · ").append("기척 드러남");   // 평소 (숨은 상태) 에는 안 띄움
        return b.isEmpty() ? null : Component.text(b.toString(), NamedTextColor.AQUA);
    }

    // =========================================================================
    // 끝내기
    // =========================================================================

    /** 진행 중인 것 모두 끝 (회복 간격 · 유수부쟁 간격은 남김) */
    private void stop(Player p, State s) {
        s.placed = false;
        s.stillTenths = 0;
        s.self = s.effect = s.hidden = false;
        s.lingerUntil = s.slashUntil = s.immuneUntil = 0;
        if (p != null) endShield(p, s);
        s.shield = 0;
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        State s = states.get(event.getEntity().getUniqueId());
        if (s != null) stop(event.getEntity(), s);
    }

    /** 경직 : 명상만 끊김 (얻은 흡수는 그대로) */
    @Override
    public void interrupt(Player player) {
        State s = states.get(player.getUniqueId());
        if (s == null) return;
        s.stillTenths = 0;
        s.self = s.effect = false;
        s.lingerUntil = s.slashUntil = 0;
    }

    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s != null) stop(Bukkit.getPlayer(uuid), s);
    }

    @Override
    public void clear(UUID uuid) {
        onQuit(uuid);
        states.remove(uuid);
    }
}
