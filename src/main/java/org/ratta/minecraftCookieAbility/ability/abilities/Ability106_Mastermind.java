package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import io.papermc.paper.entity.TeleportFlag;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.type.Ladder;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 106번 - 마스터마인드 (2026-12-24, 사용자 기획)
 *   [무기 (검 · 도끼 · 낫 · 철퇴 · 삼지창 · 창) 를 들고 우클릭 꾹] 차지 1.4초 (공격속도 비례).
 *       0.3초 이상 누르면 상호작용 거리 0 (문 같은 블록을 잘못 눌러 차지가 끊기는 것 방지). 차지 중 우클릭을 떼면 취소 (쿨타임 X) — 임의로 정한 값
 *   [차지가 다 된 뒤 좌클릭] 첫 번째 돌진 : 바라보는 수평 방향으로 7m + 마법 6당 1m.
 *   [그 뒤 5초 안에 좌클릭] 두 번째 돌진 : 16m + 마법 3당 1m. 이 5초 동안 F = 취소.
 *   돌진 중 · 5초 동안 : 물 · 용암 · 가루눈 위에 섬 (나에게만 보이는 발판). 돌진 중 : 사다리 · 덩굴에 걸려 느려지지 않음
 *   돌진에 처음 맞은 대상 하나 = 공격력 110% + 납치 (내 앞에 붙어 같이 감) → 돌진이 끝나면 돌진 방향으로 11m + 마법 3당 1m 날림.
 *   돌진에 맞은 대상 = 감염 (30초 + 마법 3당 1초) : 내가 주는 피해 +25%.
 *   쿨타임 9초 (cool_ab, 돌진이 다 끝난 뒤 — 두 번째 돌진 끝 · 5초 지남 · F 취소). 감염된 대상 수만큼 10% 빨리 (최대 4 = 40%).
 */
public class Ability106_Mastermind implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val CHARGE_MS = Patch.ofInt(106, "right hold", "charge_ms", 1400, "차지 1.4초 (검 기준, 공격속도 비례)");
    private static final Patch.Val NO_REACH_MS = Patch.ofInt(106, "right hold", "no_reach_ms", 300, "0.3초 이상 누르면 상호작용 거리 0");
    private static final Patch.Val DASH1_BASE = Patch.of(106, "left dash", "dash1_base", 7, "첫 번째 돌진 7m");
    private static final Patch.Val DASH1_AP = Patch.of(106, "left dash", "dash1_ap", 6, "+ 마법 6당 1m");
    private static final Patch.Val DASH2_BASE = Patch.of(106, "left dash", "dash2_base", 16, "두 번째 돌진 16m");
    private static final Patch.Val DASH2_AP = Patch.of(106, "left dash", "dash2_ap", 3, "+ 마법 3당 1m");
    private static final Patch.Val FLING_BASE = Patch.of(106, "left dash", "fling_base", 11, "날리는 거리 11m");
    private static final Patch.Val FLING_AP = Patch.of(106, "left dash", "fling_ap", 3, "+ 마법 3당 1m");
    private static final Patch.Val WINDOW_MS = Patch.ofInt(106, "left dash", "window_ms", 5000, "첫 번째 돌진이 끝난 뒤 5초 안에 두 번째");
    private static final Patch.Val DASH_SPEED = Patch.of(106, "left dash", "dash_speed", 1.2, "블록/틱 (초속 24m) — 임의로 정한 값");
    private static final Patch.Val DASH_RATIO = Patch.of(106, "left dash", "dash_ratio", 1.10, "적중 공격력 110%");
    private static final Patch.Val DASH_REACH = Patch.of(106, "left dash", "dash_reach", 1.3, "앞쪽 닿는 거리 — 임의로 정한 값");
    private static final Patch.Val FLING_LIFT = Patch.of(106, "left dash", "fling_lift", 0.45, "날릴 때 띄우는 속도 — 임의로 정한 값");
    private static final Patch.Val COOLDOWN = Patch.of(106, "left dash", "cooldown", 9, "쿨타임 (cool_ab, 돌진이 다 끝난 뒤)");
    private static final Patch.Val INFECT_SEC = Patch.of(106, "infect", "infect_sec", 30, "감염 30초");
    private static final Patch.Val INFECT_AP = Patch.of(106, "infect", "infect_ap", 3, "+ 마법 3당 1초");
    private static final Patch.Val INFECT_BONUS = Patch.of(106, "infect", "infect_bonus", 0.25, "감염된 대상에게 주는 피해 +25%");
    private static final Patch.Val INFECT_COOL = Patch.of(106, "infect", "infect_cool", 0.10, "감염된 대상 1명당 쿨타임 10% 빨리");
    private static final Patch.Val INFECT_COOL_MAX = Patch.ofInt(106, "infect", "infect_cool_max", 4, "최대 4명");
    // ===== 여기까지 =====
    private static final double CARRY_AHEAD = 1.3;            // 납치한 대상 = 내 앞 1.3m — 임의로 정한 값
    private static final int STUCK_TICKS = 5;                 // 이만큼 이어서 멈추면 벽 (+ 핑 50ms 당 1틱, 최대 6)
    private static final Particle.DustOptions INFECT_DUST = new Particle.DustOptions(org.bukkit.Color.fromRGB(120, 200, 60), 1.0f);

    private static final class Dash {
        int stage;                  // 1 · 2
        Vector dir;
        double left;
        Vector lastPos;
        int still;
        LivingEntity carried;
        int ticks;
    }

    private static final class State {
        long chargeStart;           // 0 = 차지 X
        boolean charged;
        boolean noReach;
        Dash dash;
        long windowUntil;           // 0 = 두 번째 돌진 기다림 X
        int lastLeftTick = -1;
        final Map<Block, Fake> fakes = new HashMap<>();   // 나에게만 바꿔 보낸 칸 (발판 · 사다리)
        Vector lastPos;             // 5초 동안 : 직전 틱 자리
    }

    private static final class Fake {
        BlockData data;
        int seen;                   // 마지막으로 필요했던 틱
    }

    private static final BlockData FLOOR_WATER = Bukkit.createBlockData("minecraft:barrier[waterlogged=true]");   // 물은 그대로 보이고 밟힘
    private static final BlockData FLOOR_LAVA = Material.MAGMA_BLOCK.createBlockData();
    private static final BlockData FLOOR_SNOW = Material.SNOW_BLOCK.createBlockData();
    private static final BlockData AIR = Material.AIR.createBlockData();
    private static final int FAKE_KEEP = 10;                  // 필요 없어진 칸을 되돌리기까지 (핑 여유, 틱) — 임의로 정한 값
    private static final double LIFT = 0.25;                  // 이미 잠겨 있으면 떠오르는 속도 (블록/틱) — 임의로 정한 값

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey reachKey;
    private final Map<UUID, State> states = new HashMap<>();
    /** 감염 : 건 사람 → (대상 → 끝 시각) */
    private final Map<UUID, Map<UUID, Long>> infections = new HashMap<>();

    public Ability106_Mastermind(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.reachKey = new NamespacedKey(plugin, "mastermind_reach");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 106;
    }

    @Override
    public String name() {
        return "마스터마인드";
    }

    private AbilityManager m() {
        return plugin.getAbilityManager();
    }

    private boolean owns(Player p) {
        return m().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    private static boolean weapon(ItemStack it) {
        if (it == null) return false;
        if (AbilityUtil.isMeleeWeapon(it)) return true;
        Material t = it.getType();
        return t == Material.MACE || t == Material.TRIDENT || t.name().endsWith("_SPEAR");
    }

    private static double ap(Player p) {
        return StatBridge.getMagic(p);
    }

    private static double dash1(Player p) {
        return DASH1_BASE.d() + Math.floor(ap(p) / DASH1_AP.d());
    }

    private static double dash2(Player p) {
        return DASH2_BASE.d() + Math.floor(ap(p) / DASH2_AP.d());
    }

    private static double fling(Player p) {
        return FLING_BASE.d() + Math.floor(ap(p) / FLING_AP.d());
    }

    // =========================================================================
    // 입력
    // =========================================================================

    /** 우클릭을 누르면 "사용 중" 이 되는 무기 (삼지창 · 창). 사용 중이면 우클릭 반복 신호도 좌클릭도 안 옴 → 차지 · 돌진 중엔 막음 */
    private static boolean usable(ItemStack it) {
        return it.getType() == Material.TRIDENT || it.getType().name().endsWith("_SPEAR");
    }

    /** 우클릭 꾹 = 차지 시작 (신호는 꾹 누르는 동안 계속 옴) */
    @Override
    public boolean onRightClick(Player p, AbilityManager m) {
        State s = state(p);
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!weapon(hand)) return false;
        if (s.dash != null || s.windowUntil != 0 || s.chargeStart != 0) return usable(hand);
        if (AbilityUtil.isSilenced(p)) return false;
        if (!m.isReady(p, Cool.AB)) {
            if (m.isFreshRightClick(p)) m.coolSound(p);
            return false;
        }
        s.chargeStart = System.currentTimeMillis();
        s.charged = false;
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, 0.7f, 0.7f);
        m.showActionBar(p);
        return usable(hand);
    }

    @Override
    public boolean onLeftClick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null) return false;
        int tick = Bukkit.getCurrentTick();
        boolean dup = s.lastLeftTick == tick;                  // 엔티티를 치면 공격 + 휘두름 신호가 같이 옴
        s.lastLeftTick = tick;
        if (s.dash != null) return true;
        if (s.charged) {
            if (!dup) startDash(p, s, 1);
            return true;
        }
        if (s.windowUntil != 0) {
            if (!dup) startDash(p, s, 2);
            return true;
        }
        return false;
    }

    /** F = 두 번째 돌진을 기다리는 동안 취소 (→ 쿨타임) */
    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null || s.windowUntil == 0 || s.dash != null) return false;
        s.windowUntil = 0;
        p.getWorld().playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 0.8f);
        startCooldown(p);
        return true;
    }

    // =========================================================================
    // 차지
    // =========================================================================

    private long chargeMs(Player p) {
        return AbilityUtil.attackInterval(p, CHARGE_MS.l());
    }

    private void cancelCharge(Player p, State s) {
        s.chargeStart = 0;
        s.charged = false;
        setReach(p, s, true);
    }

    private void tickCharge(Player p, State s, long now) {
        if (!m().isHoldingRightClick(p) || !weapon(p.getInventory().getItemInMainHand()) || AbilityUtil.isSilenced(p)) {
            cancelCharge(p, s);
            return;
        }
        long held = now - s.chargeStart;
        if (held >= NO_REACH_MS.l() && !s.noReach) setReach(p, s, false);
        if (!s.charged && held >= chargeMs(p)) {
            s.charged = true;
            p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 1f, 0.8f);
            p.getWorld().spawnParticle(Particle.ENCHANTED_HIT, p.getLocation().add(0, 1.2, 0), 10, 0.3, 0.3, 0.3, 0.1);
        }
        if (s.charged && Bukkit.getCurrentTick() % 4 == 0)
            p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1.0, 0), 3, 0.3, 0.4, 0.3, 0, INFECT_DUST);
    }

    /** 상호작용 거리 (블록 · 엔티티) : on = 원래대로, off = 0. 잠깐이라 저장되지 않는 수정치 */
    private void setReach(Player p, State s, boolean on) {
        if (p == null) return;
        s.noReach = !on;
        for (Attribute a : new Attribute[]{Attribute.BLOCK_INTERACTION_RANGE, Attribute.ENTITY_INTERACTION_RANGE}) {
            AttributeInstance inst = p.getAttribute(a);
            if (inst == null) continue;
            inst.removeModifier(reachKey);
            if (!on) inst.addTransientModifier(new AttributeModifier(reachKey, -1.0, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    // =========================================================================
    // 돌진
    // =========================================================================

    private void startDash(Player p, State s, int stage) {
        if (AbilityUtil.isSilenced(p)) return;
        s.chargeStart = 0;
        s.charged = false;
        setReach(p, s, true);
        s.windowUntil = 0;
        Dash d = new Dash();
        d.stage = stage;
        d.dir = AbilityUtil.horizontalForward(p);
        d.left = stage == 1 ? dash1(p) : dash2(p);
        s.dash = d;
        World w = p.getWorld();
        w.playSound(p.getLocation(), stage == 1 ? Sound.ENTITY_BREEZE_WIND_BURST : Sound.ENTITY_WITHER_SHOOT, 0.8f, stage == 1 ? 1.4f : 1.8f);
        m().showActionBar(p);
    }

    private void tickDash(Player p, State s, Dash d) {
        d.ticks++;
        double speed = Math.min(DASH_SPEED.d(), d.left);
        Vector v = d.dir.clone().multiply(speed);
        v.setY(sunk(p) ? LIFT : Math.min(0, p.getVelocity().getY()));
        p.setVelocity(v);
        p.setFallDistance(0);
        d.left -= speed;
        World w = p.getWorld();
        Location front = p.getLocation().add(0, 1, 0).add(d.dir.clone().multiply(0.7));
        w.spawnParticle(Particle.DUST, p.getLocation().add(0, 1, 0), 4, 0.3, 0.5, 0.3, 0, INFECT_DUST);
        w.spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.3, 0), 1, 0.1, 0.1, 0.1, 0.01);
        if (d.carried == null) {
            for (LivingEntity e : w.getNearbyLivingEntities(front, DASH_REACH.d() + 1.5)) {
                if (e == p || !AbilityUtil.canHit(p, e)) continue;
                if (AbilityUtil.distanceToBody(front.toVector(), e) > DASH_REACH.d()) continue;
                hit(p, d, e);
                break;
            }
        }
        carry(p, d);
        Vector now = p.getLocation().toVector();
        boolean still = d.lastPos != null && now.clone().subtract(d.lastPos).setY(0).length() < speed * 0.2;
        d.still = still ? d.still + 1 : 0;
        boolean stuck = d.still >= STUCK_TICKS + Math.min(6, p.getPing() / 50);
        d.lastPos = now;
        if (d.left <= 1e-6 || stuck) endDash(p, s, d);
    }

    /** 처음 맞은 대상 하나 : 110% + 감염 + 납치 */
    private void hit(Player p, Dash d, LivingEntity e) {
        e.setNoDamageTicks(0);
        try (var look = DamageLook.special(p, d.stage == 2)) {
            AbilityUtil.abilityDamage(e, StatBridge.getAttackDamage(p) * DASH_RATIO.d(), p);
        }
        infect(p, e);
        World w = p.getWorld();
        w.playSound(e.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1f, 0.8f);
        w.spawnParticle(Particle.CRIT, e.getLocation().add(0, e.getHeight() / 2, 0), 12, 0.3, 0.3, 0.3, 0.2);
        if (e.isDead() || AbilityUtil.isCcImmune(e) || Cc.blocked(e, Cc.Type.KIDNAP)) return;
        d.carried = e;
    }

    /** 납치 : 내 앞에 붙여서 같이 감 */
    private static void carry(Player p, Dash d) {
        LivingEntity c = d.carried;
        if (c == null) return;
        World w = p.getWorld();
        if (c.isDead() || !c.isValid() || c.getWorld() != w) {
            d.carried = null;
            return;
        }
        Location front = p.getLocation().add(d.dir.clone().multiply(CARRY_AHEAD + c.getWidth() / 2));
        if (w.hasCollisionsIn(c.getBoundingBox().shift(front.toVector().subtract(c.getLocation().toVector())))) return;
        if (c instanceof Player cp) {
            front.setYaw(0);
            front.setPitch(0);
            cp.teleport(front, PlayerTeleportEvent.TeleportCause.PLUGIN, TeleportFlag.Relative.YAW, TeleportFlag.Relative.PITCH);
        } else {
            front.setYaw(c.getLocation().getYaw());
            front.setPitch(c.getLocation().getPitch());
            c.teleport(front);
        }
        c.setFallDistance(0);
    }

    private void endDash(Player p, State s, Dash d) {
        s.dash = null;
        p.setVelocity(d.dir.clone().multiply(0.15));
        p.setFallDistance(0);
        LivingEntity c = d.carried;
        if (c != null && c.isValid() && !c.isDead()) {
            // 도착한 자리에서 돌진 방향으로 날림
            Cc.push(c, Cc.Type.KNOCKBACK, AbilityUtil.knockback(d.dir, fling(p), FLING_LIFT.d()));
            p.getWorld().playSound(c.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 1f, 0.7f);
            p.getWorld().spawnParticle(Particle.SWEEP_ATTACK, c.getLocation().add(0, c.getHeight() / 2, 0), 1);
        }
        if (d.stage == 1) {
            s.windowUntil = System.currentTimeMillis() + WINDOW_MS.l();
            m().showActionBar(p);                              // 아무도 못 맞혔으면 돌진 중에 액션바 갱신이 꺼져 있음
        } else {
            startCooldown(p);
        }
    }

    private void startCooldown(Player p) {
        int n = Math.min(INFECT_COOL_MAX.i(), infectedCount(p));
        double cd = COOLDOWN.d() * Math.max(0, 1 - INFECT_COOL.d() * n);
        m().setCooldown(p, Cool.AB, cd);
        m().showActionBar(p);
    }

    // =========================================================================
    // 물 · 용암 · 가루눈 위에 서기, 사다리 · 덩굴에 안 걸리기 (나에게만 블록을 바꿔 보냄 — 진짜 블록은 그대로)
    // =========================================================================

    /** 빠지는 블록인지 (얕게 흐르는 물 · 용암은 X) */
    private static boolean sinks(Block b) {
        return switch (b.getType()) {
            case POWDER_SNOW, BUBBLE_COLUMN, KELP, KELP_PLANT, SEAGRASS, TALL_SEAGRASS -> true;
            case WATER, LAVA -> {
                int level = b.getBlockData() instanceof Levelled l ? l.getLevel() : 0;
                yield level == 0 || level >= 8 || b.getRelative(BlockFace.DOWN).isLiquid();
            }
            default -> false;
        };
    }

    private static BlockData floorOf(Block b) {
        return switch (b.getType()) {
            case LAVA -> FLOOR_LAVA;
            case POWDER_SNOW -> FLOOR_SNOW;
            default -> FLOOR_WATER;
        };
    }

    /** 발이 잠겨 있고 수면이 가까움 (1.5블록 안) → 떠오를 수 있음 */
    private static boolean sunk(Player p) {
        Block feet = p.getLocation().getBlock();
        if (!sinks(feet)) return false;
        Block up = feet.getRelative(BlockFace.UP);
        if (sinks(up)) up = up.getRelative(BlockFace.UP);
        return !sinks(up) && up.isPassable();
    }

    private void tickSurface(Player p, State s) {
        int now = Bukkit.getCurrentTick();
        Location at = p.getLocation();
        World w = p.getWorld();
        Vector pos = at.toVector();
        // 5초 동안 잠겨 있으면 걷던 속도는 그대로 두고 떠오르게
        if (s.dash == null && s.lastPos != null && sunk(p)) p.setVelocity(pos.clone().subtract(s.lastPos).setY(LIFT));
        s.lastPos = pos;
        // 지금 자리 둘레 + 돌진할 길
        want(p, s, w, pos, 2, now);
        if (s.dash != null)
            for (double d = 1; d <= Math.min(8, s.dash.left + 1); d++) want(p, s, w, pos.clone().add(s.dash.dir.clone().multiply(d)), 1, now);
        for (Iterator<Map.Entry<Block, Fake>> it = s.fakes.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Block, Fake> en = it.next();
            if (now - en.getValue().seen <= FAKE_KEEP) continue;
            if (en.getKey().getWorld() == w) p.sendBlockChange(en.getKey().getLocation(), en.getKey().getBlockData());
            it.remove();
        }
        Block under = at.clone().subtract(0, 0.2, 0).getBlock();
        if (s.fakes.containsKey(under)) p.setFallDistance(0);          // 발판에 내려앉아도 낙하 피해 X
    }

    private static void want(Player p, State s, World w, Vector c, int r, int now) {
        double y = c.getY();
        int cx = (int) Math.floor(c.getX()), cz = (int) Math.floor(c.getZ()), fy = (int) Math.floor(y + 0.01);
        for (int x = cx - r; x <= cx + r; x++) for (int z = cz - r; z <= cz + r; z++) {
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            // 발판 : 발보다 낮은 칸 가운데 맨 위 (3칸 아래까지, 단단한 바닥이 먼저 나오면 X)
            for (int by = fy - 1; by >= fy - 3; by--) {
                Block b = w.getBlockAt(x, by, z);
                if (sinks(b)) {
                    if (!sinks(b.getRelative(BlockFace.UP))) send(p, s, b, floorOf(b), now);
                    break;
                }
                if (!b.isPassable()) break;
            }
            // 사다리 · 덩굴 : 닿으면 클라이언트가 속도를 초당 3m 로 묶음 → 돌진 중엔 타지지 않는 블록으로
            if (s.dash == null) continue;
            for (int by = fy - 1; by <= fy + 1; by++) {
                Block b = w.getBlockAt(x, by, z);
                Material m = b.getType();
                if (!Tag.CLIMBABLE.isTagged(m) || m == Material.SCAFFOLDING && by < fy) continue;
                send(p, s, b, unclimb(b), now);
            }
        }
    }

    /** 사다리 = 두께가 같은 열린 다락문 (부딪히는 모양이 서버와 같아야 안 튕김), 나머지 (덩굴 등) = 빈칸 */
    private static BlockData unclimb(Block b) {
        if (!(b.getBlockData() instanceof Ladder l)) return AIR;
        TrapDoor t = (TrapDoor) Material.OAK_TRAPDOOR.createBlockData();
        t.setFacing(l.getFacing());
        t.setOpen(true);
        t.setWaterlogged(l.isWaterlogged());
        return t;
    }

    private static void send(Player p, State s, Block b, BlockData data, int now) {
        Fake f = s.fakes.get(b);
        if (f == null || !f.data.equals(data)) {
            f = new Fake();
            f.data = data;
            s.fakes.put(b, f);
            p.sendBlockChange(b.getLocation(), data);
        } else if (now % 10 == 0 && f.seen != now) p.sendBlockChange(b.getLocation(), data);   // 물이 흘러 다시 그려진 칸
        f.seen = now;
    }

    /** 바꿔 보낸 칸을 진짜 블록으로 */
    private static void restore(Player p, State s) {
        s.lastPos = null;
        if (s.fakes.isEmpty()) return;
        if (p != null) for (Block b : s.fakes.keySet()) if (b.getWorld() == p.getWorld()) p.sendBlockChange(b.getLocation(), b.getBlockData());
        s.fakes.clear();
    }

    // =========================================================================
    // 감염
    // =========================================================================

    private void infect(Player p, LivingEntity e) {
        long ms = Math.round((INFECT_SEC.d() + Math.floor(ap(p) / INFECT_AP.d())) * 1000);
        infections.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>()).put(e.getUniqueId(), System.currentTimeMillis() + ms);
    }

    private int infectedCount(Player p) {
        Map<UUID, Long> map = infections.get(p.getUniqueId());
        if (map == null) return 0;
        long now = System.currentTimeMillis();
        int n = 0;
        for (Map.Entry<UUID, Long> en : map.entrySet()) {
            if (en.getValue() < now) continue;
            Entity e = Bukkit.getEntity(en.getKey());
            if (e instanceof LivingEntity le && !le.isDead()) n++;
        }
        return n;
    }

    private boolean infected(UUID owner, UUID target) {
        Map<UUID, Long> map = infections.get(owner);
        if (map == null) return false;
        Long until = map.get(target);
        return until != null && until >= System.currentTimeMillis();
    }

    /** 감염된 대상에게 내가 주는 피해 +25% (투사체 포함) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (infections.isEmpty()) return;
        Entity from = event.getDamager();
        if (from instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) from = shooter;
        if (!(from instanceof Player p) || !owns(p)) return;
        if (!infected(p.getUniqueId(), event.getEntity().getUniqueId())) return;
        event.setDamage(event.getDamage() * (1 + INFECT_BONUS.d()));
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    private void tick() {
        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<UUID, State>> it = states.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, State> en = it.next();
            Player p = Bukkit.getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null || !owns(p) || p.isDead()) {
                stopAll(p, s);
                it.remove();
                continue;
            }
            // 왼손 방패 등을 들어 올리면 우클릭 반복 신호 · 좌클릭이 끊김 → 차지 · 두 번째 돌진을 기다리는 동안 내림
            if ((s.chargeStart != 0 || s.windowUntil != 0) && p.hasActiveItem()) p.clearActiveItem();
            if (s.dash != null || s.windowUntil != 0) tickSurface(p, s);
            if (s.dash != null) tickDash(p, s, s.dash);
            else if (s.chargeStart != 0) tickCharge(p, s, now);
            if (s.windowUntil != 0 && now >= s.windowUntil) {
                s.windowUntil = 0;
                startCooldown(p);
            }
            if (s.dash == null && s.windowUntil == 0) restore(p, s);
        }
        // 감염 : 끝난 것 지우기 + 표시 (0.5초마다)
        boolean show = Bukkit.getCurrentTick() % 10 == 0;
        for (Iterator<Map.Entry<UUID, Map<UUID, Long>>> it = infections.entrySet().iterator(); it.hasNext(); ) {
            Map<UUID, Long> map = it.next().getValue();
            map.values().removeIf(until -> until < now);
            if (map.isEmpty()) {
                it.remove();
                continue;
            }
            if (!show) continue;
            for (UUID id : map.keySet()) {
                Entity e = Bukkit.getEntity(id);
                if (!(e instanceof LivingEntity le) || le.isDead()) continue;
                le.getWorld().spawnParticle(Particle.DUST, le.getLocation().add(0, le.getHeight() + 0.3, 0), 3, 0.2, 0.1, 0.2, 0, INFECT_DUST);
            }
        }
    }

    private void stopAll(Player p, State s) {
        if (s == null) return;
        s.chargeStart = 0;
        s.charged = false;
        s.dash = null;
        s.windowUntil = 0;
        if (p != null) setReach(p, s, true);
        restore(p, s);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) stopAll(Bukkit.getPlayer(en.getKey()), en.getValue());
    }

    // =========================================================================
    // 액션바 · 초기화
    // =========================================================================

    /** 두 번째 돌진을 쓸 수 있는 남은 시간 막대 (17번 재돌진과 같은 모양). 2초부터 노랑, 1초부터 빨강 */
    private static Component windowBar(long leftMs) {
        int filled = (int) Math.min(10, Math.ceil(leftMs * 10.0 / Math.max(1, WINDOW_MS.l())));
        NamedTextColor color = leftMs <= 1000 ? NamedTextColor.RED : leftMs <= 2000 ? NamedTextColor.YELLOW : NamedTextColor.GREEN;
        return Component.text()
                .append(Component.text("좌클릭 돌진 ", NamedTextColor.YELLOW))
                .append(Component.text("▮".repeat(filled), color))
                .append(Component.text("▮".repeat(10 - filled), NamedTextColor.DARK_GRAY))
                .append(Component.text(" " + Cool.format(leftMs / 1000.0) + "s", color))
                .append(Component.text("  F 취소", NamedTextColor.GRAY))
                .build();
    }

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        long now = System.currentTimeMillis();
        List<Component> parts = new ArrayList<>();
        if (s != null && s.chargeStart != 0) {
            if (s.charged) parts.add(Component.text("차지 완료 · 좌클릭 돌진", NamedTextColor.GREEN));
            else parts.add(Component.text("차지 " + Math.min(99, (now - s.chargeStart) * 100 / Math.max(1, chargeMs(p))) + "%", NamedTextColor.GREEN));
        } else if (s != null && s.windowUntil != 0) {
            parts.add(windowBar(Math.max(0, s.windowUntil - now)));
        }
        int n = infectedCount(p);
        if (n > 0) parts.add(Component.text("감염 " + n, NamedTextColor.GREEN));
        double cd = m.get(p, Cool.AB);
        if (cd > 0) parts.add(Component.text("돌진 " + Cool.format(cd) + "s", NamedTextColor.GRAY));
        if (parts.isEmpty()) return null;
        Component out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) out = out.append(Component.text("  |  ", NamedTextColor.DARK_GRAY));
            out = out.append(parts.get(i));
        }
        return out;
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        stopAll(Bukkit.getPlayer(uuid), s);
        infections.remove(uuid);
    }
}
