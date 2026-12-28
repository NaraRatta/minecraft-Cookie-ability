package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.entity.LingeringPotionSplashEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 3번 - 고유능력 : 속도의 포션
 *
 * [검·막대기 + Ctrl(앉기) + F] 가속 ↔ 저속 모드 전환
 * [검·막대기 + 우클릭]          현재 모드의 잔류형 포션을 던짐 (포션 1개 소모)
 *                               떨어진 자리에 구름이 남아 그 안에 들어온 엔티티에게 효과 (나 포함)
 *                               가속 = 신속, 저속 = 구속
 *                               던지는 거리: 마법(ap) 1당 던지는 속도 +0.1
 * 포션은 최대 5개, 8초마다 1개씩 충전 (cool_ab = 다음 충전까지 남은 시간)
 * [패시브] 구속 (저속 포션) 에 걸리지 않음 (2026-12-07 사용자)
 * [패시브] 10초에 한 번, 내가 주는 피해 +30% (cool_ps). 포션을 던질 때마다 이 쿨타임 1초 감소 (2026-12-07 사용자)
 * 던지는 속도 : 기본 0.5 + 0.4 (초속 +8m, 2026-12-07 사용자) = 0.9 + 마법 1당 0.1
 *
 * 액션바: 포션이 5개가 아닐 때, 또는 모드 전환 후 1.5초 동안(cool_ac)
 *         "현재상태 : 가속 , 현재 포션갯수 3/5개"   (충전 시간은 표시하지 않음)
 */
public class Ability03_SpeedPotion implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MAX_POTIONS = Patch.ofInt(3, "right", "max_potions", 5, "최대 포션 개수");
    private static final Patch.Val RECHARGE = Patch.of(3, "right", "recharge", 8.0, "포션 1개 충전 시간 (cool_ab)");
    private static final Patch.Val BASE_THROW_SPEED = Patch.of(3, "right", "base_throw_speed", 0.9, "기본 던지는 속도 : 바닐라 투척 포션 0.5 + 0.4 (초속 +8m, 2026-12-07 사용자)");
    private static final Patch.Val THROW_SPEED_PER_AP = Patch.of(3, "right", "throw_speed_per_ap", 0.1, "마법 1당 던지는 속도 증가");
    private static final Patch.Val SPEED_TICKS = Patch.ofInt(3, "right", "speed_ticks", 5 * 20 * 4, "신속 (구름 안에서 한 번 맞을 때 5초)");
    private static final Patch.Val SPEED_LEVEL = Patch.ofInt(3, "right", "speed_level", 1, "신속 단계 (0 = I, 1 = II)");
    private static final Patch.Val SLOW_TICKS = Patch.ofInt(3, "right", "slow_ticks", 3 * 20 * 4, "구속 (구름 안에서 한 번 맞을 때 3초)");
    private static final Patch.Val SLOW_LEVEL = Patch.ofInt(3, "right", "slow_level", 1, "구속 단계 (0 = I, 1 = II)");
    private static final Patch.Val EMPOWER_MULT = Patch.of(3, "passive", "empower_mult", 1.3, "10초에 한 번 피해 +30% (사용자)");
    private static final Patch.Val EMPOWER_COOLDOWN = Patch.of(3, "passive", "empower_cooldown", 10, "cool_ps");
    private static final Patch.Val EMPOWER_REFUND = Patch.of(3, "passive", "empower_refund", 1, "포션 던질 때마다 −1초");
    private static final Patch.Val GLOVE_RANGE = Patch.of(3, "addon", "glove_range", 1.15, "행사용 핑거리스 장갑 : 날아가는 거리 배율");
    private static final Patch.Val CORK_COOL = Patch.of(3, "addon", "cork_cooldown", 5.0, "두꺼운 코르크 마개 : 다시 발동하기까지 (초)");
    private static final Patch.Val OIL_RATIO = Patch.of(3, "addon", "oil_ratio", 0.25, "등유통 : 직격 피해 = 공격력 × 25%");
    private static final Patch.Val AMMONIA_RADIUS = Patch.of(3, "addon", "ammonia_radius", 2.0, "암모니아수 : 구름 반지름 배율");
    // ===== 여기까지 =====
    // 애드온 순서 (ADD_ONS 와 같게)
    private static final int GLOVE = 0, CORK = 1, OIL = 2, AMMONIA = 3, RAINBOW = 4;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("행사용 핑거리스 장갑", Material.LEATHER, "던진 병이 날아가는 거리가 15% 늘어난다."),
            AddOn.of("두꺼운 코르크 마개", Material.OAK_BUTTON, "포션을 직격으로 맞히면", "포션 1개를 돌려받는다. (5초마다 한 번)"),
            AddOn.of("등유통", Material.LAVA_BUCKET, "포션을 직격으로 맞히면", "공격력의 25% 피해를 준다."),
            AddOn.of("암모니아수", Material.DRAGON_BREATH, "병이 깨지고 남는 구름의 범위가 100% 늘어난다."),
            AddOn.of("무지개 병", Material.PINK_DYE, "병과 구름의 색이 던질 때마다 바뀐다."));
    private static final double GRAVITY = 0.05, DRAG = 0.99;   // 바닐라 투척 포션
    private static final double SWITCH_DISPLAY = 1.5;         // 모드 전환 후 액션바 표시 시간 (cool_ac)
    // 잔류형 포션 구름은 원래 효과 시간의 1/4 만 걸어 주므로, 실제로 걸릴 시간 × 4 로 넣습니다.
    private static final long STAND_GRACE_MS = 1000;          // 앉기를 풀고 이 시간 동안은 F 를 눌러도 아무 일 X (손 바꾸기 막음, 2026-12-04 메모)

    private static final class State {
        boolean slowMode = false;   // false = 가속, true = 저속
        int potions = MAX_POTIONS.i();  // 처음엔 가득 찬 상태로 시작
        long lastSneak;             // 마지막으로 앉아 있던 시각
        long corkReady;             // 코르크 마개가 다시 되는 시각
        float hue;                  // 무지개 병 : 지난번 색
    }

    /** 날아가는 병 : 던질 때의 무기 · 공격력 */
    private record Thrown(ItemStack weapon, double attack) {}

    private final Map<ThrownPotion, Thrown> thrown = new HashMap<>();
    private final Map<UUID, State> states = new HashMap<>();
    private final MinecraftCookieAbility plugin;
    private final org.bukkit.NamespacedKey potionKey;

    public Ability03_SpeedPotion(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.potionKey = new org.bukkit.NamespacedKey(plugin, "speed_potion");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    @Override
    public int id() {
        return 3;
    }

    @Override
    public String name() {
        return "속도의 포션";
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private boolean on(Player p, int addOn) {
        return owns(p) && AddOns.on(p, 3, addOn);
    }

    private State state(Player player) {
        return states.computeIfAbsent(player.getUniqueId(), id -> new State());
    }

    private static boolean holdingTool(Player player) {
        var item = AbilityUtil.mainHand(player);
        return AbilityUtil.isSword(item) || AbilityUtil.isStick(item);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    /** Ctrl(앉기) + F : 모드 전환 */
    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!holdingTool(player)) return false;
        State state = state(player);
        if (!AbilityUtil.isCtrl(player)) return System.currentTimeMillis() - state.lastSneak < STAND_GRACE_MS; // 막 일어섰으면 F 무시, 아니면 원래대로

        state.slowMode = !state.slowMode;
        manager.set(player, Cool.AC, SWITCH_DISPLAY);
        player.playSound(player.getLocation(), Sound.BLOCK_BREWING_STAND_BREW, 0.6f, state.slowMode ? 0.7f : 1.4f);
        return true;
    }

    /** 우클릭 : 포션 던지기 (꾹 누르고 있어도 한 번만) */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        if (!holdingTool(player)) return false;
        if (!manager.isFreshRightClick(player)) return true;

        State state = state(player);
        if (state.potions <= 0) {
            player.playSound(player.getLocation(), Sound.BLOCK_GLASS_HIT, 0.6f, 1.5f); // 포션 없음
            return true;
        }

        boolean wasFull = state.potions == MAX_POTIONS.i();
        state.potions--;
        if (wasFull) manager.setCooldown(player, Cool.AB, RECHARGE.d()); // 가득 차 있었으면 지금부터 충전 시작

        throwPotion(player, state.slowMode);
        double ps = manager.get(player, Cool.PS);
        if (ps > 0) manager.set(player, Cool.PS, Math.max(0, ps - EMPOWER_REFUND.d()));
        return true;
    }

    private void throwPotion(Player player, boolean slow) {
        ItemStack item = new ItemStack(Material.LINGERING_POTION); // 잔류형
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        if (slow) {
            meta.addCustomEffect(new PotionEffect(PotionEffectType.SLOWNESS, SLOW_TICKS.i(), SLOW_LEVEL.i()), true);
            meta.setColor(Color.fromRGB(0x5A6C81)); // 구속 포션 색
        } else {
            meta.addCustomEffect(new PotionEffect(PotionEffectType.SPEED, SPEED_TICKS.i(), SPEED_LEVEL.i()), true);
            meta.setColor(Color.fromRGB(0x33EBFF)); // 신속 포션 색
        }
        if (on(player, RAINBOW)) {
            State s = state(player);
            s.hue = (s.hue + 0.381966f) % 1f;                    // 바로 앞 색과 늘 뚜렷이 다르게
            meta.setColor(Color.fromRGB(java.awt.Color.HSBtoRGB(s.hue, 0.85f, 1f) & 0xFFFFFF));
        }
        item.setItemMeta(meta);

        double speed = BASE_THROW_SPEED.d() + StatBridge.getMagic(player) * THROW_SPEED_PER_AP.d();
        ThrownPotion potion = player.launchProjectile(org.bukkit.entity.LingeringPotion.class);   // ThrownPotion 으로 던지면 투척용이 되어 구름이 안 남음 (2026-12-24)
        potion.setItem(item);
        Vector v = player.getLocation().getDirection().multiply(speed);
        if (on(player, GLOVE)) v.multiply(rangeMult(v, player.getEyeHeight(), GLOVE_RANGE.d()));
        potion.setVelocity(v);
        potion.getPersistentDataContainer().set(potionKey, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        thrown.keySet().removeIf(t -> !t.isValid());
        thrown.put(potion, new Thrown(player.getInventory().getItemInMainHand().clone(), StatBridge.getAttackDamage(player)));
        player.playSound(player.getLocation(), Sound.ENTITY_LINGERING_POTION_THROW, 1.0f, 1.0f);
    }

    // =========================================================================
    // 애드온
    // =========================================================================

    /** 평지에 떨어지는 거리가 range 배가 되는 속도 배율 (속도를 그냥 1.15배 하면 거리는 그보다 더 늘어남) */
    private static double rangeMult(Vector v, double eye, double range) {
        double want = flight(v, eye, 1) * range, lo = 1, hi = Math.max(1, range);
        if (want < 0.01) return 1;                             // 바로 위 · 아래로 던짐
        for (int i = 0; i < 20; i++) {
            double mid = (lo + hi) / 2;
            if (flight(v, eye, mid) < want) lo = mid;
            else hi = mid;
        }
        return hi;
    }

    /** v × k 로 던졌을 때 발 높이까지 떨어지는 동안 간 수평 거리 */
    private static double flight(Vector v, double eye, double k) {
        double h = Math.hypot(v.getX(), v.getZ()) * k, vy = v.getY() * k, x = 0, y = eye;
        for (int i = 0; i < 600; i++) {
            vy = (vy - GRAVITY) * DRAG;
            h *= DRAG;
            if (y + vy <= 0) return x + h * (y / -vy);
            x += h;
            y += vy;
        }
        return x;
    }

    /** 직격 : 코르크 마개 · 등유통 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPotionHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof ThrownPotion potion)) return;
        Thrown t = thrown.remove(potion);
        if (t == null || !(potion.getShooter() instanceof Player p) || !p.isOnline()) return;
        if (!(event.getHitEntity() instanceof LivingEntity target) || !AbilityUtil.canHit(p, target)) return;

        State state = state(p);
        long now = System.currentTimeMillis();
        if (on(p, CORK) && now >= state.corkReady && state.potions < MAX_POTIONS.i()) {
            state.corkReady = now + Math.round(CORK_COOL.d() * 1000);
            state.potions++;
            if (state.potions >= MAX_POTIONS.i()) plugin.getAbilityManager().set(p, Cool.AB, 0);   // 가득 참 = 충전 끝
            p.playSound(p.getLocation(), Sound.ITEM_BOTTLE_FILL, 0.8f, 1.3f);
        }
        if (on(p, OIL)) AbilityUtil.abilityDamage(target, t.attack * OIL_RATIO.d(), p, t.weapon, AbilityUtil.Kind.PROJECTILE, potion.getLocation().toVector());
    }

    /** 암모니아수 : 구름이 처음부터 끝까지 배율만큼 넓음 (줄어드는 속도도 같이) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSplash(LingeringPotionSplashEvent event) {
        if (!(event.getEntity().getShooter() instanceof Player p) || !on(p, AMMONIA)) return;
        if (!event.getEntity().getPersistentDataContainer().has(potionKey)) return;    // 직접 만든 잔류 포션은 X
        AreaEffectCloud c = event.getAreaEffectCloud();
        float m = (float) AMMONIA_RADIUS.d();
        c.setRadius(c.getRadius() * m);
        c.setRadiusPerTick(c.getRadiusPerTick() * m);
        c.setRadiusOnUse(c.getRadiusOnUse() * m);
    }

    // =========================================================================
    // 충전 (0.1초마다)
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State state = state(player);
        if (player.isSneaking()) state.lastSneak = System.currentTimeMillis();
        if (player.hasPotionEffect(PotionEffectType.SLOWNESS)) player.removePotionEffect(PotionEffectType.SLOWNESS);   // 혹시 걸렸으면 바로 풂
        if (state.potions >= MAX_POTIONS.i()) return;
        if (!manager.isReady(player, Cool.AB)) return;

        state.potions++;
        if (state.potions < MAX_POTIONS.i()) manager.setCooldown(player, Cool.AB, RECHARGE.d()); // 아직 덜 찼으면 다음 충전
    }

    // =========================================================================
    // 패시브
    // =========================================================================

    /** 구속에 걸리지 않음 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPotion(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player p) || !owns(p)) return;
        if (event.getNewEffect() != null && event.getNewEffect().getType().equals(PotionEffectType.SLOWNESS)) event.setCancelled(true);
    }

    /** 10초에 한 번 내가 주는 피해 +30% */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeal(EntityDamageEvent event) {
        if (!(event.getDamageSource().getCausingEntity() instanceof Player p) || p == event.getEntity() || !owns(p)) return;
        if (!(event.getEntity() instanceof org.bukkit.entity.LivingEntity) || event.getDamage() <= 0) return;
        AbilityManager m = plugin.getAbilityManager();
        if (!m.isReady(p, Cool.PS)) return;
        event.setDamage(event.getDamage() * EMPOWER_MULT.d());
        m.setCooldown(p, Cool.PS, EMPOWER_COOLDOWN.d());
        p.getWorld().playSound(event.getEntity().getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.8f, 1.3f);
        p.getWorld().spawnParticle(org.bukkit.Particle.ENCHANTED_HIT, event.getEntity().getLocation().add(0, event.getEntity().getHeight() / 2, 0), 10, 0.3, 0.4, 0.3, 0);
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State state = state(player);
        boolean notFull = state.potions < MAX_POTIONS.i();
        boolean justSwitched = !manager.isReady(player, Cool.AC);
        double ps = manager.get(player, Cool.PS);
        Component empower = ps > 0 ? Component.text("  |  ", NamedTextColor.DARK_GRAY).append(Component.text("강화 " + Cool.format(ps) + "s", NamedTextColor.GRAY)) : Component.empty();
        if (!notFull && !justSwitched) return ps > 0 ? Component.text("강화 " + Cool.format(ps) + "s", NamedTextColor.GRAY) : null;

        return Component.text()
                .append(Component.text("현재상태 : ", NamedTextColor.GRAY))
                .append(state.slowMode
                        ? Component.text("저속", NamedTextColor.BLUE)
                        : Component.text("가속", NamedTextColor.AQUA))
                .append(Component.text(" , 현재 포션갯수 " + state.potions + "/" + MAX_POTIONS.i() + "개", NamedTextColor.GRAY))
                .append(empower)
                .build();
    }

    @Override
    public void clear(UUID uuid) {
        states.remove(uuid);
    }

    /** 나갈 때 : 포션 개수는 그대로 (충전은 쿨타임 칸이라 나가 있는 동안 멈춤) */
    @Override
    public void onQuit(UUID uuid) {
    }
}
