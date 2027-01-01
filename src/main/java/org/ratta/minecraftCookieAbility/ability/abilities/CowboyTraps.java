package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Turtle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.util.BoundingBox;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.DamageLook;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.Unstoppable;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 80번 7번 칸 덫 (2027-01-01 사용자) — 모습은 79번 보급관 곰덫 (odin_trap_open · closed), 동작은 따로
 *   - 밟으면 공격력 20% + 속박 5초 (정화 · 저지불가로 풀림, 저지불가면 속박 무시). 그 뒤 해체 상태
 *   - 작동 상태 체력 = 시전자 최대 체력 75%, 한 번에 45% 까지 → 다 닳으면 해체 (3분 뒤 다시 작동)
 *   - 해체 상태 체력 = 400%, 한 번에 100% 까지 → 다 닳으면 부서짐
 *   - 다시 작동은 4번까지 (핏빛 호일 5번), 5번째 해체되면 그대로 사라짐 (밟아서든 맞아서든 해체 = 1번, 사용자)
 *   - 1시간 지속. 주인이 나가도 · 서버가 꺼져도 남음 : 플레이어 상태가 아니라 이 목록 + 파일 (cowboy_traps.yml)
 *   - 청크가 내려가면 모델 · 몸은 사라지고 (저장 X) 값만 남았다가, 다시 올라오면 만듦
 * 맞는 몸 = 보이지 않는 거북 (0.7배 = 0.84 × 0.28m). 주인의 능력에는 안 맞음 (own), 주인이 직접 때리는 건 맞음
 */
public final class CowboyTraps implements Listener {

    private static final Patch.Val MAX = Patch.ofInt(80, "7 trap", "trap_max", 6, "한 사람이 놓을 수 있는 덫");
    private static final Patch.Val GAP = Patch.of(80, "7 trap", "trap_gap", 5, "이 거리 안에 다른 덫이 있으면 설치 X");
    private static final Patch.Val LIFE_MS = Patch.ofInt(80, "7 trap", "trap_life_ms", 60 * 60 * 1000L, "지속 시간 (1시간)");
    private static final Patch.Val DMG = Patch.of(80, "7 trap", "trap_dmg", 0.2, "밟았을 때 공격력 비율");
    private static final Patch.Val ROOT_MS = Patch.ofInt(80, "7 trap", "trap_root_ms", 5000, "속박 시간");
    private static final Patch.Val REARM_MS = Patch.ofInt(80, "7 trap", "trap_rearm_ms", 180000, "해체된 뒤 다시 작동하기까지 (3분)");
    private static final Patch.Val REARMS = Patch.ofInt(80, "7 trap", "trap_rearms", 4, "다시 작동하는 횟수 (다 쓰고 또 해체되면 사라짐)");
    private static final Patch.Val ARMED_HP = Patch.of(80, "7 trap", "trap_armed_hp", 0.75, "작동 상태 체력 = 시전자 최대 체력 비율");
    private static final Patch.Val ARMED_CAP = Patch.of(80, "7 trap", "trap_armed_cap", 0.45, "작동 상태에서 한 번에 받는 피해 한도 (시전자 최대 체력 비율)");
    private static final Patch.Val OFF_HP = Patch.of(80, "7 trap", "trap_off_hp", 4.0, "해체 상태 체력");
    private static final Patch.Val OFF_CAP = Patch.of(80, "7 trap", "trap_off_cap", 1.0, "해체 상태에서 한 번에 받는 피해 한도");
    private static final Patch.Val HALF = Patch.of(80, "7 trap", "trap_half", 0.7, "밟는 판정 반폭 (79번과 같음)");

    private static final Patch.Val FOIL_REARM_MS = Patch.ofInt(80, "addon", "foil_rearm_ms", 30000, "핏빛 호일 : 해체된 뒤 다시 작동하기까지");
    private static final Patch.Val FOIL_MAX = Patch.ofInt(80, "addon", "foil_max", 2, "핏빛 호일 : 더 놓을 수 있는 덫");
    private static final Patch.Val FOIL_REARMS = Patch.ofInt(80, "addon", "foil_rearms", 1, "핏빛 호일 : 더 다시 작동하는 횟수");
    private static final Patch.Val STONE_MS = Patch.ofInt(80, "addon", "stone_root_ms", 15000, "연마석 : 추가 속박 (이때는 피해를 입으면 풀림)");

    public static final String TAG = "cookie_cowboy_trap";
    private static final float SCALE = 0.5f;
    private static final double BODY_SCALE = 0.7;
    private static final long TICK_FROM_MS = 2000;           // 풀리기 2초 전부터 쇠 소리

    private enum State { ARMED, HOLDING, OFF }

    private static final class Trap {
        UUID owner, world;
        double x, y, z;
        float yaw;
        State state = State.ARMED;
        long expireAt, rearmAt, holdUntil;
        long extraFrom;                                     // 연마석 : 이때부터는 피해를 입으면 풀림 (0 = 없음)
        boolean foil, stone, lemon;                         // 주인이 켠 애드온 (주인이 나가 있으면 마지막 값)
        double ownerHp, atk, hp;
        int offs;                                           // 지금까지 해체된 횟수
        UUID victim;
        final Set<UUID> inside = new HashSet<>();           // 놓을 때 · 다시 작동할 때 이미 위에 있던 생물 (내려가면 지움)
        // 청크가 올라와 있을 때만
        CubeModel.Instance model;
        boolean closed, clear;
        Turtle body;

        Location at(World w) {
            return new Location(w, x, y, z, yaw, 0);
        }
    }

    private final MinecraftCookieAbility plugin;
    private final CubeModel open, shut, openClear, shutClear;
    private final List<Trap> traps = new ArrayList<>();
    private final File file;
    private boolean dirty;
    private int tick;

    CowboyTraps(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        open = CubeModel.load(plugin, "models/odin_trap_open.txt");
        shut = CubeModel.load(plugin, "models/odin_trap_closed.txt");
        openClear = CubeModel.load(plugin, "models/odin_trap_open_clear.txt");       // 레몬즙 : 반투명 (리소스팩 v74)
        shutClear = CubeModel.load(plugin, "models/odin_trap_closed_clear.txt");
        file = new File(plugin.getDataFolder(), "cowboy_traps.yml");
        load();
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        AbilityUtil.addCcImmunity(e -> e.getScoreboardTags().contains(TAG));
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    // ===== 80번이 부르는 것 =====

    static int max(Player p) {
        return MAX.i() + (Ability80_Cowboy.has(p, Ability80_Cowboy.FOIL) ? FOIL_MAX.i() : 0);
    }

    /** 주인이 켠 애드온을 덫에 옮겨 적음 (주인이 나가 있어도 이어지게) */
    private void readAddOns(Trap t) {
        Player p = Bukkit.getPlayer(t.owner);
        if (p == null || !(plugin.getAbilityManager().getAbility(p) instanceof Ability80_Cowboy)) return;
        boolean foil = Ability80_Cowboy.has(p, Ability80_Cowboy.FOIL), stone = Ability80_Cowboy.has(p, Ability80_Cowboy.STONE),
                lemon = Ability80_Cowboy.has(p, Ability80_Cowboy.LEMON);
        if (foil == t.foil && stone == t.stone && lemon == t.lemon) return;
        t.foil = foil;
        t.stone = stone;
        t.lemon = lemon;
        dirty = true;
        World w = Bukkit.getWorld(t.world);
        if (w != null && t.model != null) show(t, w);
    }

    private static int rearms(Trap t) {
        return REARMS.i() + (t.foil ? FOIL_REARMS.i() : 0);
    }

    private static long rearmMs(Trap t) {
        return t.foil ? FOIL_REARM_MS.l() : REARM_MS.l();
    }

    int count(UUID owner) {
        int n = 0;
        for (Trap t : traps) if (t.owner.equals(owner)) n++;
        return n;
    }

    int armed(UUID owner) {
        int n = 0;
        for (Trap t : traps) if (t.owner.equals(owner) && t.state == State.ARMED) n++;
        return n;
    }

    /** 놓을 수 없으면 이유, 되면 null */
    String blocked(Player p, Location at) {
        if (open.isEmpty() || shut.isEmpty()) return "덫 모델을 불러오지 못했습니다";
        if (count(p.getUniqueId()) >= max(p)) return "덫은 최대 " + max(p) + "개까지 설치할 수 있습니다";
        for (Trap t : traps) {
            if (t.world.equals(at.getWorld().getUID()) && at.toVector().distance(t.at(at.getWorld()).toVector()) < GAP.d())
                return "다른 덫과 " + (int) GAP.d() + "m 이상 떨어져야 합니다";
        }
        return null;
    }

    void place(Player p, Location at, double atk) {
        Trap t = new Trap();
        t.owner = p.getUniqueId();
        t.world = at.getWorld().getUID();
        t.x = at.getX();
        t.y = at.getY();
        t.z = at.getZ();
        t.yaw = at.getYaw();
        t.atk = atk;
        t.ownerHp = maxHealth(p);
        t.hp = t.ownerHp * ARMED_HP.d();
        t.expireAt = System.currentTimeMillis() + LIFE_MS.l();
        readAddOns(t);
        stay(t, at.getWorld());
        traps.add(t);
        dirty = true;
        show(t, at.getWorld());
        at.getWorld().playSound(at, Sound.BLOCK_IRON_TRAPDOOR_OPEN, 1f, 0.6f);
    }

    /** 능력이 바뀌면 모두 없앰 */
    void removeAll(UUID owner) {
        for (Trap t : new ArrayList<>(traps)) if (t.owner.equals(owner)) destroy(t, false);
    }

    void disable() {
        save();
        for (Trap t : traps) hide(t);
    }

    // ===== 매 틱 =====

    private static double maxHealth(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? 20 : a.getValue();
    }

    private void tickAll() {
        tick++;
        if (!traps.isEmpty()) {
            long now = System.currentTimeMillis();
            for (Trap t : new ArrayList<>(traps)) tickTrap(t, now);
        }
        if (dirty && tick % 100 == 0) save();
    }

    private void tickTrap(Trap t, long now) {
        if (tick % 20 == 0) readAddOns(t);
        World w = Bukkit.getWorld(t.world);
        boolean loaded = w != null && w.isChunkLoaded((int) Math.floor(t.x) >> 4, (int) Math.floor(t.z) >> 4);
        if (now >= t.expireAt) {
            destroy(t, loaded);
            return;
        }
        if (!loaded) {
            hide(t);
            if (t.state == State.HOLDING) turnOff(t, now);
            if (t.state == State.OFF && now >= t.rearmAt) arm(t);
            return;
        }
        if (t.body == null || !t.body.isValid() || t.model == null || !t.model.isValid()) show(t, w);
        Location at = t.at(w);
        if (t.body.getLocation().distanceSquared(at) > 0.0025) t.body.teleport(at);
        switch (t.state) {
            case ARMED -> {
                if (tick % 2 != 0) return;
                LivingEntity entered = null;
                Set<UUID> here = new HashSet<>();
                for (Entity e : near(t, w)) {
                    here.add(e.getUniqueId());
                    if (entered == null && !t.inside.contains(e.getUniqueId()) && catchable(e)) entered = (LivingEntity) e;
                }
                t.inside.retainAll(here);
                if (entered != null) trigger(t, w, entered, now);
            }
            case HOLDING -> {
                Entity v = t.victim == null ? null : Bukkit.getEntity(t.victim);
                if (v != null && Unstoppable.is(v)) Root.clear(v);                // 저지불가 = 멈춰 두지 않고 풀림
                long left = t.holdUntil - now;
                if (v == null || v.isDead() || left <= 0 || !Root.isRooted(v)) {  // 시간 끝 · 정화 · 저지불가 · CC 면역
                    turnOff(t, now);
                    return;
                }
                if (left <= TICK_FROM_MS && tick % 4 == 0) {
                    float pitch = (float) (0.7 + 1.3 * (1 - left / (double) TICK_FROM_MS));
                    w.playSound(at, Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, 0.35f, pitch);
                    w.playSound(at, Sound.BLOCK_CHAIN_STEP, 0.25f, 0.8f + pitch * 0.4f);
                }
            }
            case OFF -> {
                if (now < t.rearmAt) return;
                arm(t);
                stay(t, w);
                show(t, w);
                w.playSound(at, Sound.BLOCK_IRON_TRAPDOOR_OPEN, 1f, 0.6f);
            }
        }
    }

    private static java.util.Collection<Entity> near(Trap t, World w) {
        double h = HALF.d();
        return w.getNearbyEntities(new BoundingBox(t.x - h, t.y - 0.2, t.z - h, t.x + h, t.y + 0.4, t.z + h));
    }

    /** 지금 위에 있는 생물은 내려갔다 다시 와야 걸림 (잠깐 무적 · 대시 중이어도 기억) */
    private static void stay(Trap t, World w) {
        for (Entity e : near(t, w)) if (e instanceof LivingEntity) t.inside.add(e.getUniqueId());
    }

    /** 덫에 걸리는 생물 (주인 포함). 탈것에 탄 대상 · 무적 · 꽃 같은 AI 없는 몸 X */
    private static boolean catchable(Entity e) {
        if (!(e instanceof LivingEntity le) || le.isDead() || le.isInvulnerable() || e instanceof ArmorStand || e.isInsideVehicle()) return false;
        if (e.getScoreboardTags().contains(AbilityUtil.GHOST_TAG) || e.getScoreboardTags().contains(AbilityUtil.DECOY_TAG)) return false;
        if (e instanceof Mob m && !m.hasAI()) return false;
        return !(e instanceof Player p) || p.getGameMode() != GameMode.SPECTATOR && p.getGameMode() != GameMode.CREATIVE;
    }

    // ===== 상태 =====

    private void trigger(Trap t, World w, LivingEntity victim, long now) {
        Location at = t.at(w);
        health(t, State.HOLDING);
        t.victim = victim.getUniqueId();
        long hold = ROOT_MS.l() + (t.stone ? STONE_MS.l() : 0);
        t.holdUntil = now + hold;
        t.extraFrom = t.stone ? now + ROOT_MS.l() : 0;
        show(t, w);
        Player owner = Bukkit.getPlayer(t.owner);
        double dmg = t.atk * DMG.d();
        victim.setNoDamageTicks(0);
        try (var look = DamageLook.special(owner)) {
            if (owner != null && owner != victim) AbilityUtil.abilityDamage(victim, dmg, owner);
            else victim.damage(dmg);
        }
        if (!Unstoppable.is(victim)) Root.apply(victim, hold, Particle.CRIT, false);
        w.playSound(at, Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 1.2f, 0.5f);
        w.playSound(at, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 0.6f);
        w.spawnParticle(Particle.CRIT, at.clone().add(0, 0.3, 0), 12, 0.3, 0.2, 0.3, 0.1);
    }

    /** 상태를 바꾸고 그 상태의 체력으로 채움 (주인이 있으면 지금 최대 체력 기준) */
    private void health(Trap t, State next) {
        Player owner = Bukkit.getPlayer(t.owner);
        if (owner != null) t.ownerHp = maxHealth(owner);
        t.state = next;
        t.hp = t.ownerHp * (next == State.ARMED ? ARMED_HP.d() : OFF_HP.d());
        if (t.body != null && t.body.isValid()) applyHealth(t, t.body);
        dirty = true;
    }

    private static void applyHealth(Trap t, Turtle b) {
        AttributeInstance a = b.getAttribute(Attribute.MAX_HEALTH);
        if (a == null) return;
        a.setBaseValue(Math.clamp(t.ownerHp * (t.state == State.ARMED ? ARMED_HP.d() : OFF_HP.d()), 1, 1024));
        b.setHealth(Math.clamp(t.hp, 0.01, a.getValue()));
    }

    private void arm(Trap t) {
        t.inside.clear();
        t.victim = null;
        health(t, State.ARMED);
    }

    /** 붙잡기가 끝남 · 작동 상태에서 다 맞음 → 해체 (3분 뒤 다시 작동). 붙잡는 동안 깎인 체력은 이어짐 */
    private void turnOff(Trap t, long now) {
        if (t.state == State.ARMED) health(t, State.OFF);
        t.state = State.OFF;
        t.rearmAt = now + rearmMs(t);
        if (++t.offs > rearms(t)) t.expireAt = now;          // 다시 작동할 횟수를 다 씀 → 다음 틱에 사라짐 (피해 이벤트 안에서 몸을 지우지 않게)
        t.victim = null;
        dirty = true;
        World w = Bukkit.getWorld(t.world);
        if (w != null && t.body != null) show(t, w);
    }

    private void destroy(Trap t, boolean effect) {
        traps.remove(t);
        dirty = true;
        if (t.state == State.HOLDING && t.victim != null && Bukkit.getEntity(t.victim) instanceof Entity v) Root.clear(v);
        World w = Bukkit.getWorld(t.world);
        if (effect && w != null) {
            Location at = t.at(w);
            w.spawnParticle(Particle.BLOCK, at.clone().add(0, 0.2, 0), 20, 0.4, 0.1, 0.4, 0, Material.IRON_BLOCK.createBlockData());
            w.playSound(at, Sound.ENTITY_ITEM_BREAK, 1f, 0.7f);
        }
        hide(t);
    }

    // ===== 모습 =====

    private void show(Trap t, World w) {
        Location at = t.at(w);
        boolean closed = t.state != State.ARMED;
        if (t.model == null || !t.model.isValid() || t.closed != closed || t.clear != t.lemon) {
            if (t.model != null) t.model.remove();
            CubeModel m = t.lemon ? closed ? shutClear : openClear : closed ? shut : open;
            t.model = m.spawn(at, CubeModel.look(t.yaw, 0), SCALE, new Vector3f(), 1.5f);
            t.closed = closed;
            t.clear = t.lemon;
            BlockData floor = floorOf(at);                   // 철 블록 부분 = 바닥 블록 모양 (위장)
            if (floor != null) for (int i = 0; i < t.model.parts.size() && i < m.loose.size(); i++)
                if (m.loose.get(i).mat() == Material.IRON_BLOCK) t.model.parts.get(i).setBlock(floor);
        }
        if (t.body != null && t.body.isValid()) return;
        t.body = w.spawn(at, Turtle.class, b -> {
            b.addScoreboardTag(TAG);
            AbilityUtil.own(b, t.owner);
            b.customName(Component.text("덫"));
            b.setPersistent(false);
            b.setRemoveWhenFarAway(false);
            b.setAdult();
            b.setAgeLock(true);
            b.setAI(false);
            b.setGravity(false);
            b.setSilent(true);
            b.setInvisible(true);
            b.setCollidable(false);
            AttributeInstance size = b.getAttribute(Attribute.SCALE);
            if (size != null) size.setBaseValue(BODY_SCALE);
            applyHealth(t, b);
        });
    }

    private void hide(Trap t) {
        if (t.model != null) t.model.remove();
        if (t.body != null) t.body.remove();
        t.model = null;
        t.body = null;
    }

    private static BlockData floorOf(Location at) {
        Block b = at.clone().subtract(0, 0.05, 0).getBlock();
        Material m = b.getType();
        return m.isAir() || b.isLiquid() || !m.isSolid() && m != Material.SNOW ? null : b.getBlockData();
    }

    // ===== 맞음 =====

    /** 연마석 : 추가로 속박된 동안 피해를 입으면 탈출 (다음 틱에 덫이 해체됨) */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVictimHurt(EntityDamageEvent event) {
        if (traps.isEmpty() || event.getDamage() <= 0) return;
        UUID id = event.getEntity().getUniqueId();
        long now = System.currentTimeMillis();
        for (Trap t : traps) {
            if (t.state == State.HOLDING && t.extraFrom > 0 && now >= t.extraFrom && id.equals(t.victim)) Root.clear(event.getEntity());
        }
    }

    private Trap trapOf(Entity e) {
        if (!e.getScoreboardTags().contains(TAG)) return null;
        for (Trap t : traps) if (t.body != null && t.body.getUniqueId().equals(e.getUniqueId())) return t;
        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        Trap t = trapOf(event.getEntity());
        if (t == null) return;
        EntityDamageEvent.DamageCause c = event.getCause();
        if (c == EntityDamageEvent.DamageCause.KILL || c == EntityDamageEvent.DamageCause.VOID) return;
        if (event.getDamageSource().getCausingEntity() == null) {        // 불 · 질식 등 X
            event.setCancelled(true);
            return;
        }
        double cap = t.ownerHp * (t.state == State.ARMED ? ARMED_CAP.d() : OFF_CAP.d()), fin = event.getFinalDamage();
        if (fin > cap) {
            event.setDamage(event.getDamage() * cap / fin);
            fin = cap;
        }
        World w = t.body.getWorld();
        w.playSound(t.at(w), Sound.BLOCK_ANVIL_LAND, 0.4f, 1.8f);
        w.spawnParticle(Particle.CRIT, t.at(w).add(0, 0.2, 0), 4, 0.2, 0.1, 0.2, 0.05);
        // 맞은 만큼 반영은 다음 틱 (이벤트가 끝난 뒤의 체력). 작동 상태에서 다 닳으면 죽지 않고 해체
        if (t.state == State.ARMED && fin >= t.body.getHealth() - 1e-6) {
            event.setDamage(0);
            snapOff(t, w);
            return;
        }
        Turtle body = t.body;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (t.body != body || body.isDead()) return;
            t.hp = body.getHealth();
            dirty = true;
        });
    }

    private void snapOff(Trap t, World w) {
        turnOff(t, System.currentTimeMillis());
        w.playSound(t.at(w), Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 1.2f, 0.8f);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDeath(EntityDeathEvent event) {
        Trap t = trapOf(event.getEntity());
        if (t == null) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        if (t.state == State.ARMED) {                        // 체력을 바로 깎는 피해로 0 이 됨 → 해체
            event.setReviveHealth(1);
            event.setCancelled(true);
            snapOff(t, event.getEntity().getWorld());
            return;
        }
        destroy(t, true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (event.getTarget() != null && event.getTarget().getScoreboardTags().contains(TAG)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (event.getRightClicked().getScoreboardTags().contains(TAG)) event.setCancelled(true);
    }

    // ===== 파일 =====

    private void save() {
        dirty = false;
        YamlConfiguration y = new YamlConfiguration();
        int i = 0;
        for (Trap t : traps) {
            ConfigurationSection s = y.createSection("traps." + i++);
            s.set("owner", t.owner.toString());
            s.set("world", t.world.toString());
            s.set("x", t.x);
            s.set("y", t.y);
            s.set("z", t.z);
            s.set("yaw", (double) t.yaw);
            s.set("state", (t.state == State.ARMED ? State.ARMED : State.OFF).name());
            s.set("expire", t.expireAt);
            s.set("rearm", t.state == State.HOLDING ? System.currentTimeMillis() + rearmMs(t) : t.rearmAt);
            s.set("owner_hp", t.ownerHp);
            s.set("atk", t.atk);
            s.set("hp", t.hp);
            s.set("offs", t.offs + (t.state == State.HOLDING ? 1 : 0));      // 붙잡는 중 = 해체로 저장
            s.set("foil", t.foil);
            s.set("stone", t.stone);
            s.set("lemon", t.lemon);
        }
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("80번 덫을 저장하지 못했습니다 : " + e.getMessage());
        }
    }

    private void load() {
        ConfigurationSection all = YamlConfiguration.loadConfiguration(file).getConfigurationSection("traps");
        if (all == null) return;
        for (String k : all.getKeys(false)) {
            ConfigurationSection s = all.getConfigurationSection(k);
            if (s == null) continue;
            try {
                Trap t = new Trap();
                t.owner = UUID.fromString(s.getString("owner", ""));
                t.world = UUID.fromString(s.getString("world", ""));
                t.x = s.getDouble("x");
                t.y = s.getDouble("y");
                t.z = s.getDouble("z");
                t.yaw = (float) s.getDouble("yaw");
                t.state = State.valueOf(s.getString("state", "ARMED"));
                t.expireAt = s.getLong("expire");
                t.rearmAt = s.getLong("rearm");
                t.ownerHp = s.getDouble("owner_hp", 20);
                t.atk = s.getDouble("atk");
                t.hp = s.getDouble("hp");
                t.offs = s.getInt("offs");
                t.foil = s.getBoolean("foil");
                t.stone = s.getBoolean("stone");
                t.lemon = s.getBoolean("lemon");
                if (System.currentTimeMillis() < t.expireAt && (t.state == State.ARMED || t.offs <= rearms(t))) traps.add(t);
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("80번 덫 기록을 읽지 못했습니다 : " + k);
            }
        }
    }
}
