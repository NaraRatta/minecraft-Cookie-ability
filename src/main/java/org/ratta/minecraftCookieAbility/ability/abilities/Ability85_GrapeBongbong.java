package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.HotbarStash;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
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
 * 85번 - 포도봉봉 (Claude, 2026-11-30)
 *   사용자 모델 : Black_Bomb_Vanilla_BlockDisplay (블록 디스플레이 데이터팩) → tools/display_to_cubes.py center → models/grape_bomb.txt, 0.4배 (약 1칸)
 *
 *   [우클릭 + F] 십자폭탄 : 네모난 폭탄을 곡사로 던짐. 땅에 닿고 나서 카운트 시작 (폭탄 위에 남은 초 : 10초 미만 빨강, 그 이상 노랑).
 *        카운트가 끝나면 주위 5m 안의 (내) 폭탄과 함께 터짐 (연쇄로 이어짐). 십자 모양 : 가운데 3×3 + 폭 3m · 길이 8m (한쪽) 팔 4개, 높이 3칸.
 *        (2026-12-01) 십자 방향 = 던질 때 바라본 방향 기준 (앞뒤 · 좌우). 팔은 바닥을 따라감 : 한 걸음 (0.5m) 에 최대 2m 오르내림,
 *        더 높은 벽 = 거기서 멈춤, 2m 넘게 꺼진 곳 (낭떠러지) = 높이 그대로 일자로. 폭 3m = 1m 간격 세 줄이 각자 바닥을 따라감. 터지는 모습 = 불꽃
 *        공격력 50% — 여러 폭탄 범위에 겹쳐 맞아도 한 번만. 나는 피해 X, 넉백만 (내 폭발 규칙 14m + 마법 1당 1m), 넉백 뒤 2초 동안 낙하 피해 X.
 *        한 번에 같이 터진 폭탄 중 나를 범위에 넣은 폭탄이 여럿이면 하나 더할 때마다 넉백 +25% (중첩)
 *        토큰 최대 6, 8초마다 1개 충전
 *   [앉기 + F] 카운트 조정 : 핫바가 2 · 5 · 10 · 15 · 20 · 25 · 30 · 35 · 40초로 바뀜 → 칸을 골라 좌클릭 = 확정, 우클릭 · F = 취소.
 *        처음 카운트 2초. 다음에 던지는 폭탄부터 적용
 */
public class Ability85_GrapeBongbong implements Ability, Listener {

    // ===== 수치 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MAX_TOKENS = Patch.ofInt(85, "right F", "max_tokens", 6, "MAX_TOKENS");
    private static final Patch.Val TOKEN_MS = Patch.ofInt(85, "right F", "token_ms", 8000, "TOKEN_MS");
    private static final Patch.Val DAMAGE = Patch.of(85, "right F", "damage", 0.5, "DAMAGE");
    private static final Patch.Val MULTI_RATIO = Patch.of(85, "right F", "multi_ratio", 0.25, "다중 발사 : 0.1초 뒤 한 번 더 = 25% (75% 감소)");
    private static final Patch.Val MULTI_DELAY_TICKS = Patch.ofInt(85, "right F", "multi_delay_ticks", 2, "다중 발사 : 0.1초 뒤");
    private static final Patch.Val CHAIN_RADIUS = Patch.of(85, "right F", "chain_radius", 5, "CHAIN_RADIUS");
    private static final Patch.Val CENTER_HALF = Patch.of(85, "right F", "center_half", 1.5, "가운데 3×3, 팔 폭 3m · 길이 8m");
    private static final Patch.Val ARM_LEN = Patch.of(85, "right F", "arm_len", 8, "가운데 3×3, 팔 폭 3m · 길이 8m");
    private static final Patch.Val ARM_HALF = Patch.of(85, "right F", "arm_half", 1.5, "가운데 3×3, 팔 폭 3m · 길이 8m");
    private static final Patch.Val BLAST_DOWN = Patch.of(85, "right F", "blast_down", 0.5, "높이 3칸 — 임의로 정한 값");
    private static final Patch.Val BLAST_UP = Patch.of(85, "right F", "blast_up", 2.5, "높이 3칸 — 임의로 정한 값");
    private static final Patch.Val THROW_SPEED = Patch.of(85, "right F", "throw_speed", 0.9, "THROW_SPEED");
    private static final Patch.Val SELF_BLAST_BASE = Patch.of(85, "self knockback", "self_blast_base", 14.0, "SELF_BLAST_BASE");
    private static final Patch.Val SELF_BLAST_PER_AP = Patch.of(85, "self knockback", "self_blast_per_ap", 1.0, "SELF_BLAST_PER_AP");
    private static final Patch.Val SELF_STACK = Patch.of(85, "self knockback", "self_stack", 0.25, "같이 터진 폭탄 범위가 겹칠 때마다 내 넉백 +25% (2026-12-01)");
    private static final Patch.Val SELF_FALL_SAFE_MS = Patch.ofInt(85, "self knockback", "self_fall_safe_ms", 2000, "내 폭탄 넉백 뒤 2초 동안 낙하 피해 X (2026-12-01)");
    private static final Patch.Val COUNTS = Patch.ofIntList(85, "sit F", "counts", new int[]{2, 5, 10, 15, 20, 25, 30, 35, 40}, "COUNTS");
    private static final Patch.Val DEFAULT_COUNT = Patch.ofInt(85, "sit F", "default_count", 2, "DEFAULT_COUNT");
    // ===== 여기까지 =====
    private static final double FOLLOW_STEP = 0.5, FOLLOW_MAX = 2.0;                 // 바닥 따라가기 : 걸음 · 최대 오르내림
    private static final double CELL_HALF = 0.55;                                    // 판정 칸 반폭 (1m 줄 사이 틈 없게)
    // 던지기 — 임의로 정한 값
    private static final double THROW_LIFT = 0.25, GRAVITY = 0.06;
    private static final int MAX_FLIGHT_TICKS = 200;
    private static final long MENU_TIMEOUT_MS = 20000;
    // 모델
    private static final float BOMB_SCALE = 0.4f;
    private static final double LABEL_Y = 1.25;

    private static final class Bomb {
        WaterShot water;
        UUID owner;
        World world;
        Vector pos, vel;
        boolean landed;
        int flight;
        long countMs, explodeAt;
        double atk;
        CubeModel.Instance model;
        TextDisplay label;
        float spin;
        Vector fwd;                 // 던질 때 바라본 수평 방향 (십자 기준)
        boolean multi;              // 다중 발사 : 터진 뒤 0.1초 뒤 25% 로 한 번 더
    }


    private static final class State {
        long tokenMs;               // 빠른 장전이 걸린 충전 시간 (던질 때 무기 기준, 0 = 기본)
        long fallSafeUntil;
        int tokens = MAX_TOKENS.i();
        long nextToken;
        int count = DEFAULT_COUNT.i();
        // 카운트 메뉴
        boolean menu;
        ItemStack[] saved;
        int savedHeld;
        long menuAt;
        boolean restoreOnRespawn;
    }

    private final MinecraftCookieAbility plugin;
    private final CubeModel bombModel;
    private final NamespacedKey menuKey;
    private final HotbarStash hotbar;
    private final Map<UUID, State> states = new HashMap<>();
    private final List<Bomb> bombs = new ArrayList<>();

    public Ability85_GrapeBongbong(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.bombModel = CubeModel.load(plugin, "models/grape_bomb.txt");
        this.menuKey = new NamespacedKey(plugin, "grape_menu");
        this.hotbar = new HotbarStash(plugin, "grape_saved", "grape_held", this::isMenuItem);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickAll();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 85;
    }

    @Override
    public String name() {
        return "포도봉봉";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.menu) {                                   // 메뉴 중 F = 취소
            closeMenu(player, s, false);
            return true;
        }
        if (AbilityUtil.isAttackCombo(manager, player)) {
            throwBomb(player, s, manager);
            return true;
        }
        if (AbilityUtil.isUtilCombo(player)) {
            openMenu(player, s);
            return true;
        }
        return false;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || !s.menu) return false;
        closeMenu(player, s, true);
        return true;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || !s.menu) return false;
        if (manager.isFreshRightClick(player)) closeMenu(player, s, false);
        return true;
    }

    // =========================================================================
    // 토큰 · 던지기
    // =========================================================================

    private static long tokenMs(State s) {
        return s.tokenMs > 0 ? s.tokenMs : TOKEN_MS.l();
    }

    private void refillTokens(State s, long now) {
        if (s.tokens >= MAX_TOKENS.i()) {
            s.nextToken = 0;
            return;
        }
        if (s.nextToken == 0) s.nextToken = now + tokenMs(s);
        while (s.tokens < MAX_TOKENS.i() && now >= s.nextToken) {
            s.tokens++;
            s.nextToken = s.tokens < MAX_TOKENS.i() ? s.nextToken + tokenMs(s) : 0;
        }
    }

    private void throwBomb(Player p, State s, AbilityManager m) {
        long now = System.currentTimeMillis();
        refillTokens(s, now);
        if (s.tokens <= 0) {
            m.coolSound(p);                                 // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        if (bombModel.isEmpty()) {
            m.flashError(p, "폭탄 모델을 불러오지 못했습니다");
            return;
        }
        s.tokens--;
        s.tokenMs = AbilityUtil.quick(p, TOKEN_MS.l());        // 빠른 장전
        if (s.nextToken == 0) s.nextToken = now + tokenMs(s);
        Bomb b = new Bomb();
        b.owner = p.getUniqueId();
        b.world = p.getWorld();
        Location eye = p.getEyeLocation();
        b.pos = eye.toVector().add(eye.getDirection().multiply(0.6)).add(new Vector(0, -0.4, 0));
        double af = AbilityUtil.arcSlow(p);   // 곡사 = 공격속도 (2026-12-01)
        AbilityUtil.setArc(b, af);
        b.vel = eye.getDirection().normalize().multiply(THROW_SPEED.d()).add(new Vector(0, THROW_LIFT, 0)).multiply(1 / af);
        b.water = new WaterShot(MAX_FLIGHT_TICKS * (b.vel.length() + GRAVITY * af * (MAX_FLIGHT_TICKS + 1) / 2));
        b.countMs = s.count * 1000L;
        b.fwd = AbilityUtil.horizontalForward(p);
        b.atk = StatBridge.getAttackDamage(p);
        b.multi = AbilityUtil.multishot(p);
        b.model = bombModel.spawn(b.pos.toLocation(b.world), new Quaternionf(), BOMB_SCALE, new Vector3f(), 2f);
        bombs.add(b);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 1.0f, 0.6f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_TNT_PRIMED, 0.5f, 1.6f);
        m.showActionBar(p);
    }

    // =========================================================================
    // 폭탄 매 틱
    // =========================================================================

    private void tickBombs(long now) {
        List<Bomb> due = new ArrayList<>();
        for (Iterator<Bomb> it = bombs.iterator(); it.hasNext(); ) {
            Bomb b = it.next();
            Player owner = Bukkit.getPlayer(b.owner);
            if (owner == null || !b.model.isValid()) {
                removeBomb(b);
                it.remove();
                continue;
            }
            if (!b.landed) {
                if (!fly(b)) {
                    removeBomb(b);
                    it.remove();
                    continue;
                }
            } else if (now >= b.explodeAt) {
                due.add(b);
                continue;
            } else {
                updateLabel(b, now);
                if ((b.explodeAt - now) < 3000 && now % 250 < 50) {
                    b.world.spawnParticle(Particle.SMOKE, b.pos.toLocation(b.world).add(0, 1.0, 0), 2, 0.05, 0.05, 0.05, 0.01);
                    b.world.playSound(b.pos.toLocation(b.world), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.8f);
                }
            }
            // 심지 불꽃
            if (now % 200 < 50) b.world.spawnParticle(Particle.SMALL_FLAME, b.pos.toLocation(b.world).add(0, 1.0, 0), 1, 0.02, 0.02, 0.02, 0.005);
        }
        for (Bomb b : due) {
            if (bombs.contains(b)) detonate(b);
        }
    }

    /** 곡사 : 윗면에 닿으면 착지 (카운트 시작), 옆 · 아랫면이면 가로 속도를 잃고 떨어짐 */
    private boolean fly(Bomb b) {
        b.flight++;
        b.vel.setY(b.vel.getY() - GRAVITY * AbilityUtil.arcOf(b));
        Vector move = b.vel.clone().multiply(b.water.speed());
        double len = move.length();
        Location from = b.pos.toLocation(b.world);
        RayTraceResult hit = len > 1e-6 ? b.world.rayTraceBlocks(from, b.vel.clone().normalize(), len, FluidCollisionMode.NEVER, true) : null;
        Vector next = hit != null ? hit.getHitPosition() : b.pos.clone().add(move);
        if (!b.water.advance(b.world, b.pos, next)) {
            if (b.water.speed() < WaterShot.MIN_SPEED) return false;
            b.pos = next;
            land(b);
            return true;
        }
        if (hit != null && hit.getHitBlock() != null) {
            Vector hp = hit.getHitPosition();
            if (hit.getHitBlockFace() == BlockFace.UP) {
                b.pos = hp.clone().add(new Vector(0, 0.01, 0));
                land(b);
                return true;
            }
            Vector n = hit.getHitBlockFace() == null ? new Vector() : hit.getHitBlockFace().getDirection();
            b.pos = hp.clone().add(n.multiply(0.3));
            b.vel.setX(0).setZ(0);
            if (b.vel.getY() > 0) b.vel.setY(0);
            b.world.playSound(b.pos.toLocation(b.world), Sound.BLOCK_STONE_HIT, 0.6f, 1.2f);
        } else {
            b.pos = next;
        }
        if (b.flight >= MAX_FLIGHT_TICKS || b.pos.getY() < b.world.getMinHeight()) {
            land(b);
            return true;
        }
        b.spin += 18;
        b.model.moveTo(b.pos.toLocation(b.world));
        b.model.pose(new Quaternionf().rotateY((float) Math.toRadians(b.spin)).rotateX((float) Math.toRadians(b.spin * 0.6)), BOMB_SCALE, 1);
        return true;
    }

    private void land(Bomb b) {
        b.landed = true;
        b.explodeAt = System.currentTimeMillis() + b.countMs;
        b.model.moveTo(b.pos.toLocation(b.world));
        b.model.pose(new Quaternionf().rotateY((float) Math.toRadians(b.spin)), BOMB_SCALE, 2);
        b.world.playSound(b.pos.toLocation(b.world), Sound.BLOCK_ANVIL_PLACE, 0.4f, 1.6f);
        b.world.spawnParticle(Particle.BLOCK, b.pos.toLocation(b.world), 6, 0.2, 0.05, 0.2, 0,
                b.pos.toLocation(b.world).add(0, -0.2, 0).getBlock().getBlockData());
        Location at = b.pos.toLocation(b.world).add(0, LABEL_Y, 0);
        b.label = b.world.spawn(at, TextDisplay.class, t -> {
            t.setPersistent(false);
            t.setBillboard(Display.Billboard.CENTER);
            t.setShadowed(true);
            t.setSeeThrough(false);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setViewRange(1.5f);
        });
        updateLabel(b, System.currentTimeMillis());
    }

    /** 남은 초 : 10초 미만 빨강, 그 이상 노랑 */
    private void updateLabel(Bomb b, long now) {
        if (b.label == null || !b.label.isValid()) return;
        double left = Math.max(0, (b.explodeAt - now) / 1000.0);
        int shown = (int) Math.ceil(left);
        b.label.text(Component.text(String.valueOf(shown), left < 10 ? NamedTextColor.RED : NamedTextColor.YELLOW, TextDecoration.BOLD));
    }

    private void removeBomb(Bomb b) {
        if (b.model != null) b.model.remove();
        if (b.label != null) b.label.remove();
    }

    // =========================================================================
    // 폭발 (연쇄)
    // =========================================================================

    private void detonate(Bomb first) {
        // 5m 안의 내 폭탄 (착지한 것) 을 연쇄로 모음
        List<Bomb> group = new ArrayList<>();
        group.add(first);
        for (int i = 0; i < group.size(); i++) {
            Bomb g = group.get(i);
            for (Bomb o : bombs) {
                if (group.contains(o) || !o.landed || !o.owner.equals(first.owner) || o.world != g.world) continue;
                if (o.pos.distance(g.pos) <= CHAIN_RADIUS.d()) group.add(o);
            }
        }
        bombs.removeAll(group);
        Player owner = Bukkit.getPlayer(first.owner);
        World w = first.world;
        Set<UUID> done = new HashSet<>();
        boolean selfHit = false;
        double atk = 0;
        for (Bomb b : group) atk = Math.max(atk, b.atk);
        if (owner != null) atk = Math.max(atk, StatBridge.getAttackDamage(owner));
        Vector selfFrom = null;
        int selfCount = 0;                                    // 한 번에 터진 폭탄 중 나를 범위에 넣은 수 (넉백 중첩)
        List<Bomb> again = new ArrayList<>();
        for (Bomb b : group) {
            removeBomb(b);
            List<Vector> cells = cells(b);
            flameEffect(b, cells);
            if (b.multi) again.add(b);
            if (owner == null) continue;
            double r = CENTER_HALF.d() + ARM_LEN.d() + 2;
            for (Entity e : w.getNearbyEntities(b.pos.toLocation(w).add(0, 1, 0), r, 6, r)) {
                if (!(e instanceof LivingEntity le) || le.isDead() || e instanceof ArmorStand) continue;
                if (!inCells(cells, le.getBoundingBox())) continue;
                if (le == owner) {
                    selfFrom = selfFrom == null ? b.pos.clone() : selfFrom.add(b.pos);   // 겹친 폭탄 가운데의 평균 쪽에서 밀림
                    selfCount++;
                    selfHit = true;
                    continue;
                }
                if (!AbilityUtil.canHit(owner, le)) continue;
                if (!done.add(le.getUniqueId())) continue;            // 여러 폭탄에 겹쳐도 한 번만
                le.setNoDamageTicks(0);
                AbilityUtil.abilityDamage(le, atk * DAMAGE.d() * b.water.damage(), owner);
            }
        }
        if (owner != null && selfHit && selfFrom != null) {
            selfBlast(owner, selfFrom.multiply(1.0 / selfCount), 1 + SELF_STACK.d() * (selfCount - 1));   // 겹친 폭탄 하나마다 +25%
            state(owner).fallSafeUntil = System.currentTimeMillis() + SELF_FALL_SAFE_MS.l();
        }
        if (!again.isEmpty()) {                               // 다중 발사 : 0.1초 뒤 25% 로 한 번 더 (나는 안 밀림)
            final double atk2 = atk;
            UUID ownerId = first.owner;
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> reBlast(ownerId, again, atk2), MULTI_DELAY_TICKS.i());
        }
        Location at = first.pos.toLocation(w);
        w.playSound(at, Sound.ITEM_FIRECHARGE_USE, (float) Math.min(4, 1.5 + group.size() * 0.3), 0.7f);
        w.playSound(at, Sound.ENTITY_BLAZE_SHOOT, 1.2f, 0.6f);
        w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 1.4f);
    }

    private void reBlast(UUID ownerId, List<Bomb> group, double atk) {
        Player owner = Bukkit.getPlayer(ownerId);
        Set<UUID> done = new HashSet<>();
        for (Bomb b : group) {
            World w = b.world;
            List<Vector> cells = cells(b);
            flameEffect(b, cells);
            w.playSound(b.pos.toLocation(w), Sound.ENTITY_BLAZE_SHOOT, 1.0f, 0.9f);
            if (owner == null) continue;
            double r = CENTER_HALF.d() + ARM_LEN.d() + 2;
            for (Entity e : w.getNearbyEntities(b.pos.toLocation(w).add(0, 1, 0), r, 6, r)) {
                if (!(e instanceof LivingEntity le) || le.isDead() || e instanceof ArmorStand || le == owner) continue;
                if (!inCells(cells, le.getBoundingBox()) || !AbilityUtil.canHit(owner, le) || !done.add(le.getUniqueId())) continue;
                le.setNoDamageTicks(0);
                AbilityUtil.abilityDamage(le, atk * DAMAGE.d() * b.water.damage() * MULTI_RATIO.d(), owner);
            }
        }
    }

    /**
     * 십자 판정 칸 (바닥 높이) : 던진 방향 앞 · 뒤 · 좌 · 우 팔마다 1m 간격 세 줄, 0.5m 걸음으로 가운데부터 9.5m 까지 바닥을 따라감.
     * 걸음마다 바닥이 ±2m 안이면 그 높이로, 더 높은 벽이면 그 줄은 멈춤, 바닥이 2m 넘게 아래면 높이 그대로 (일자)
     */
    private static List<Vector> cells(Bomb b) {
        List<Vector> out = new ArrayList<>();
        Vector f = b.fwd == null ? new Vector(0, 0, 1) : b.fwd.clone();
        Vector r = new Vector(-f.getZ(), 0, f.getX());
        Vector[] dirs = {f, f.clone().multiply(-1), r, r.clone().multiply(-1)};
        double far = CENTER_HALF.d() + ARM_LEN.d();
        for (Vector d : dirs) {
            Vector side = new Vector(-d.getZ(), 0, d.getX());
            for (int lane = -1; lane <= 1; lane++) {
                double y = b.pos.getY();
                Vector at = b.pos.clone().add(side.clone().multiply(lane));
                out.add(new Vector(at.getX(), y, at.getZ()));
                for (double t = FOLLOW_STEP; t <= far + 1e-6; t += FOLLOW_STEP) {
                    Vector next = at.clone().add(d.clone().multiply(FOLLOW_STEP));
                    double ny = followY(b.world, next.getX(), next.getZ(), y);
                    if (Double.isNaN(ny)) break;                                  // 벽 = 여기서 멈춤
                    at = next;
                    y = ny;
                    out.add(new Vector(at.getX(), y, at.getZ()));
                }
            }
        }
        return out;
    }

    /** 다음 걸음의 바닥 높이 : ±2m 안의 서 있을 수 있는 윗면 (가장 높은 것). 없고 몸 높이에 블록이 있으면 벽 (NaN), 없으면 그대로 */
    private static double followY(World w, double x, double z, double y) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int base = (int) Math.floor(y + 1e-3);
        for (int by = base + (int) FOLLOW_MAX - 1; by >= base - (int) FOLLOW_MAX - 1; by--) {
            org.bukkit.block.Block bl = w.getBlockAt(bx, by, bz);
            if (bl.isPassable()) continue;
            double top = by;
            for (BoundingBox bb : bl.getCollisionShape().getBoundingBoxes()) top = Math.max(top, by + bb.getMaxY());
            if (top - y > FOLLOW_MAX + 1e-3 || y - top > FOLLOW_MAX + 1e-3) continue;
            boolean room = w.getBlockAt(bx, (int) Math.floor(top + 0.01), bz).isPassable()
                    && w.getBlockAt(bx, (int) Math.floor(top + 1.01), bz).isPassable();
            if (room) return top;
        }
        // 서 있을 곳이 없음 : 지금 높이 (몸) 에 막힌 블록이 있으면 벽, 아니면 일자로
        boolean wall = !w.getBlockAt(bx, (int) Math.floor(y + 0.5), bz).isPassable() || !w.getBlockAt(bx, (int) Math.floor(y + 1.5), bz).isPassable();
        return wall ? Double.NaN : y;
    }

    /** 칸 (가로 1.1m 정사각형, 높이 바닥 −0.5 ~ +2.5) 하나라도 겹치면 맞음 */
    private static boolean inCells(List<Vector> cells, BoundingBox box) {
        for (Vector c : cells) {
            if (box.getMaxY() < c.getY() - BLAST_DOWN.d() || box.getMinY() > c.getY() + BLAST_UP.d()) continue;
            if (box.getMaxX() >= c.getX() - CELL_HALF && box.getMinX() <= c.getX() + CELL_HALF
                    && box.getMaxZ() >= c.getZ() - CELL_HALF && box.getMinZ() <= c.getZ() + CELL_HALF) return true;
        }
        return false;
    }

    /** 터지는 모습 : 칸마다 바닥에서 솟는 불꽃 (범위가 그대로 보이게) + 가운데 큰 불길 */
    private static void flameEffect(Bomb b, List<Vector> cells) {
        World w = b.world;
        Location c = b.pos.toLocation(w).add(0, 0.6, 0);
        w.spawnParticle(Particle.FLAME, c, 60, 0.9, 0.5, 0.9, 0.12, null, true);
        w.spawnParticle(Particle.LAVA, c, 8, 0.6, 0.2, 0.6, 0, null, true);
        w.spawnParticle(Particle.LARGE_SMOKE, c.clone().add(0, 0.8, 0), 8, 0.6, 0.4, 0.6, 0.02, null, true);
        int i = 0;
        for (Vector v : cells) {
            Location l = v.toLocation(w).add(0, 0.15, 0);
            w.spawnParticle(Particle.FLAME, l, 3, 0.22, 0.05, 0.22, 0.06, null, true);
            if ((i++ & 1) == 0) w.spawnParticle(Particle.SMALL_FLAME, l.clone().add(0, 0.5, 0), 2, 0.2, 0.4, 0.2, 0.03, null, true);
        }
    }

    /** 내 폭발에 내가 있으면 : 피해 X, 14m + 마법 1당 1m 넉백 (CombatStance 와 같은 규칙) */
    private static void selfBlast(Player owner, Vector center, double mult) {
        double dist = (SELF_BLAST_BASE.d() + StatBridge.getMagic(owner) * SELF_BLAST_PER_AP.d()) * mult;
        Vector dir = owner.getLocation().add(0, owner.getHeight() / 2, 0).toVector().subtract(center);
        if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 1, 0);
        dir.normalize();
        Vector v = dir.multiply(dist / 8.0);
        v.setY(Math.max(v.getY(), 0.5));
        owner.setVelocity(v);
        owner.setFallDistance(0);
    }

    // =========================================================================
    // 앉기 + F : 카운트 메뉴 (핫바)
    // =========================================================================

    private boolean isMenuItem(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(menuKey, PersistentDataType.INTEGER);
    }

    private ItemStack menuItem(int idx, boolean current) {
        int sec = COUNTS.i(idx);
        ItemStack it = new ItemStack(sec < 10 ? Material.RED_DYE : Material.YELLOW_DYE, Math.min(64, sec));
        ItemMeta meta = it.getItemMeta();
        meta.customName(Component.text("카운트 " + sec + "초" + (current ? " (지금)" : ""), sec < 10 ? NamedTextColor.RED : NamedTextColor.YELLOW)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("좌클릭 = 확정 · 우클릭 / F = 취소", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(menuKey, PersistentDataType.INTEGER, sec);
        if (current) meta.setEnchantmentGlintOverride(true);
        it.setItemMeta(meta);
        return it;
    }

    private void openMenu(Player p, State s) {
        s.saved = hotbar.save(p);
        s.savedHeld = p.getInventory().getHeldItemSlot();
        int cur = 0;
        for (int i = 0; i < COUNTS.len(); i++) {
            if (COUNTS.i(i) == s.count) cur = i;
            p.getInventory().setItem(i, menuItem(i, COUNTS.i(i) == s.count));
        }
        p.getInventory().setHeldItemSlot(cur);
        s.menu = true;
        s.menuAt = System.currentTimeMillis();
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void closeMenu(Player p, State s, boolean confirm) {
        if (!s.menu) return;
        if (confirm) {
            ItemStack held = p.getInventory().getItemInMainHand();
            if (isMenuItem(held)) {
                Integer sec = held.getItemMeta().getPersistentDataContainer().get(menuKey, PersistentDataType.INTEGER);
                if (sec != null) s.count = sec;
            }
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.4f);
        } else {
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 0.8f);
        }
        s.menu = false;
        hotbar.restore(p, s.saved, s.savedHeld);
        s.saved = null;
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 내 폭탄에 넉백된 뒤 2초 동안 낙하 피해 X */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onSelfFall(org.bukkit.event.entity.EntityDamageEvent event) {
        if (event.getCause() != org.bukkit.event.entity.EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && System.currentTimeMillis() < s.fallSafeUntil) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (isMenuItem(event.getCurrentItem()) || isMenuItem(event.getCursor())) event.setCancelled(true);
        if (event.getHotbarButton() >= 0 && isMenuItem(p.getInventory().getItem(event.getHotbarButton()))) event.setCancelled(true);
        if (s != null && s.menu && event.getSlotType() == org.bukkit.event.inventory.InventoryType.SlotType.QUICKBAR) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMenuDrop(PlayerDropItemEvent event) {
        if (isMenuItem(event.getItemDrop().getItemStack())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMenuPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.menu) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMenuInteract(PlayerInteractEvent event) {
        if (isMenuItem(event.getItem())) event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMenuDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        event.getDrops().removeIf(this::isMenuItem);
        State s = states.get(p.getUniqueId());
        if (s == null || !s.menu) return;
        s.menu = false;
        if (event.getKeepInventory()) {
            s.restoreOnRespawn = true;
        } else {
            if (s.saved != null) for (ItemStack it : s.saved) if (it != null && !it.getType().isAir()) event.getDrops().add(it);
            for (int i = 0; i < 9; i++) if (isMenuItem(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);
            s.saved = null;
            hotbar.clearPdc(p);
        }
    }

    @EventHandler
    public void onMenuRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || !s.restoreOnRespawn) return;
        s.restoreOnRespawn = false;
        Bukkit.getScheduler().runTask(plugin, () -> {
            hotbar.restore(p, s.saved, s.savedHeld);
            s.saved = null;
        });
    }

    @EventHandler
    public void onMenuJoin(PlayerJoinEvent event) {
        hotbar.restoreOnJoin(event.getPlayer());
    }

    // =========================================================================
    // 매 틱 · 액션바
    // =========================================================================

    private void tickAll() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            State s = en.getValue();
            refillTokens(s, now);
            if (!s.menu) continue;
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) continue;
            if (now - s.menuAt >= MENU_TIMEOUT_MS || p.isDead()) closeMenu(p, s, false);
        }
        tickBombs(now);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return null;
        Component sep = Component.text(" | ", NamedTextColor.DARK_GRAY);
        if (s.menu) {
            return Component.text("카운트 선택", NamedTextColor.GOLD).append(sep)
                    .append(Component.text("좌클릭 - 확정 · 우클릭 / F - 취소", NamedTextColor.WHITE));
        }
        long now = System.currentTimeMillis();
        int mine = 0;
        for (Bomb b : bombs) if (b.owner.equals(player.getUniqueId())) mine++;
        if (s.tokens >= MAX_TOKENS.i() && mine == 0 && s.count == DEFAULT_COUNT.i()) return null;
        Component c = Component.text("폭탄 " + s.tokens + "/" + MAX_TOKENS.i(), s.tokens > 0 ? NamedTextColor.LIGHT_PURPLE : NamedTextColor.GRAY);
        if (s.tokens < MAX_TOKENS.i() && s.nextToken > 0) c = c.append(Component.text(" (" + Cool.format(Math.max(0, (s.nextToken - now) / 1000.0)) + "s)", NamedTextColor.GRAY));
        c = c.append(sep).append(Component.text("카운트 " + s.count + "초", s.count < 10 ? NamedTextColor.RED : NamedTextColor.YELLOW));
        if (mine > 0) c = c.append(sep).append(Component.text("설치 " + mine, NamedTextColor.WHITE));
        return c;
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    // =========================================================================
    // 정리
    // =========================================================================

    private void removeBombsOf(UUID id) {
        for (Iterator<Bomb> it = bombs.iterator(); it.hasNext(); ) {
            Bomb b = it.next();
            if (!b.owner.equals(id)) continue;
            removeBomb(b);
            it.remove();
        }
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (s != null && s.menu && p != null) closeMenu(p, s, false);
        removeBombsOf(uuid);
    }

    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (s != null && s.menu && p != null) closeMenu(p, s, false);
        removeBombsOf(uuid);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null && en.getValue().menu) closeMenu(p, en.getValue(), false);
        }
        for (Bomb b : bombs) removeBomb(b);
        bombs.clear();
    }
}
