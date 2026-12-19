package org.ratta.minecraftCookieAbility.ability.abilities;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.FoodProperties;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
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
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 74번 - 요리사
 *   [패시브] 요리의 정석 : 능력으로 먹은 음식이 보관함에 저장됨 (넣기 X, 꺼내기만). 인벤토리 창을 닫으면 보관함이 열림 (비어 있으면 X)
 *                보관함 = 큰 상자 한 칸 (9×6 = 54칸). 꽉 차면 더 저장되지 않음. 서버가 꺼져도 남음 (플레이어 PDC)
 *   [앉기 + F] 디너 준비 : 손 앞에 그릇이 놓이고 2초 뒤 랜덤 음식 (바닐라 음식 전체, 케이크 제외) 이 올라가 바로 먹음
 *                (그 음식의 배고픔 · 포만감만큼 채움). 그 뒤 10초 + 마법 1당 1초 동안 좌클릭 = 식기 던지기
 *                나이프 → 포크 → 젓가락 (두 짝 같이) 순서. 하나당 공격력 × 25% × 랭크 배율. 판퍼짐 X, 매우 옅은 곡사, 초당 30m · 30m
 *                던지는 간격 = 1 ÷ 공격 속도 초 (검 1.6 → 0.625초). 쿨타임 5초 (cool_ab, 끝난 뒤)
 *   랭크 : F 1 · E 1.25 · C 1.5 · B 1.75 · A 2 · S 2.25. 디너 시간도 E 부터 한 단계마다 +5초 (E +5 · C +10 · B +15 · A +20 · S +25). 한 번 쓰는 동안 적중 20회당 다음 사용 랭크가 F 에서 한 단계씩 올라감 (매번 F 부터 다시 셈)
 */
public class Ability74_Cook implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(74, "sit F", "cooldown", 5.0, "COOLDOWN");
    private static final Patch.Val PREP_TICKS = Patch.ofInt(74, "sit F", "prep_ticks", 40, "2초");
    private static final Patch.Val DINNER_SECONDS = Patch.of(74, "sit F", "dinner_seconds", 10.0, "DINNER_SECONDS");
    private static final Patch.Val DINNER_PER_AP = Patch.of(74, "sit F", "dinner_per_ap", 1.0, "DINNER_PER_AP");
    private static final Patch.Val DINNER_PER_RANK = Patch.of(74, "sit F", "dinner_per_rank", 5.0, "E 부터 랭크 한 단계마다 +5초 (S = +25초)");
    private static final Patch.Val DAMAGE_RATIO = Patch.of(74, "left utensil", "damage_ratio", 0.25, "DAMAGE_RATIO");
    private static final Patch.Val RANK_MULT = Patch.ofList(74, "left utensil", "rank_mult", new double[]{1.0, 1.25, 1.5, 1.75, 2.0, 2.25}, "RANK_MULT");
    private static final Patch.Val HITS_PER_RANK = Patch.ofInt(74, "left utensil", "hits_per_rank", 20, "HITS_PER_RANK");
    private static final Patch.Val SPEED = Patch.of(74, "left utensil", "speed", 1.5, "초당 30m = 틱당 1.5칸");
    private static final Patch.Val RANGE = Patch.of(74, "left utensil", "range", 30.0, "RANGE");
    private static final Patch.Val STORAGE_SIZE = Patch.ofInt(74, "passive", "storage_size", 54, "9×6");
    // ===== 여기까지 =====
    private static final int EAT_SHOW_TICKS = 12;               // 먹는 모습 0.6초 — 임의로 정한 값
    private static final String[] RANKS = {"F", "E", "C", "B", "A", "S"};

    private static final double GRAVITY = 0.006;                // 매우 옅은 곡사 (30m 날아가면 약 1.2m 떨어짐) — 임의로 정한 값
    private static final double HIT_RADIUS = 0.2;               // 투사체 굵기 — 임의로 정한 값
    private static final double CHOPSTICK_GAP = 0.12;           // 젓가락 두 짝 사이 반 간격 — 임의로 정한 값
    private static final float UTENSIL_SCALE = 0.8f;            // — 임의로 정한 값

    private static final String[] UTENSILS = {"knife", "fork", "chopstick"};
    private static final String[] UTENSIL_NAMES = {"나이프", "포크", "젓가락"};
    private static final NamedTextColor COLOR = NamedTextColor.GOLD;

    private static final class State {
        // 준비
        boolean preparing;
        int prepTick;
        ItemDisplay bowl, food;
        Material dish;
        int eatTick = -1;
        // 디너
        boolean dining;
        long dinnerUntil;
        long nextFire;
        int nextUtensil;
        int hits;
        int useRank;                    // 이번 사용 랭크
        int useId;
        // 다음 사용 랭크 (적중 20회당 한 단계)
        int rank;
    }

    private static final class Proj {
        final WaterShot water = new WaterShot(RANGE.d());
        UUID owner;
        int useId;
        ItemDisplay display;
        Location pos;
        Vector vel;
        double traveled;
        double damage;
        AbilityUtil.Pierce pierce;
    }

    /** 보관함 창 구분용 */
    private static final class StorageHolder implements InventoryHolder {
        final UUID owner;
        Inventory inv;

        StorageHolder(UUID owner) {
            this.owner = owner;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey storageKey;
    private final Map<UUID, State> states = new HashMap<>();
    private final List<Proj> projs = new ArrayList<>();
    private List<Material> foods;

    public Ability74_Cook(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.storageKey = new NamespacedKey(plugin, "cook_storage");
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
        return 74;
    }

    @Override
    public String name() {
        return "요리사";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private boolean has(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return false;    // 앉기 + F = 디너 준비
        State s = state(player);
        if (s.preparing || s.dining) return true;
        if (!manager.isReady(player, Cool.AB)) {
            manager.coolSound(player);      // 쿨타임 = 소리만 (규칙 14)
            return true;
        }
        startPrep(player, s);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || !s.dining) return false;
        long now = System.currentTimeMillis();
        if (now >= s.nextFire) fire(player, s, now);
        return true;                                           // 디너 중 근접 공격은 식기 던지기로 대체
    }

    // =========================================================================
    // 앉기 + F 디너 준비
    // =========================================================================

    private List<Material> foods() {
        if (foods != null) return foods;
        foods = new ArrayList<>();
        for (Material m : Material.values()) {
            if (m.isLegacy() || m.isAir() || !m.isItem() || m == Material.CAKE) continue;
            try {
                if (ItemStack.of(m).getData(DataComponentTypes.FOOD) != null) foods.add(m);
            } catch (RuntimeException ignored) {
            }
        }
        if (foods.isEmpty()) foods.add(Material.BREAD);
        return foods;
    }

    private void startPrep(Player p, State s) {
        s.preparing = true;
        s.prepTick = 0;
        s.eatTick = -1;
        s.dish = null;
        removeDisplays(s);
        Location at = dishSpot(p);
        s.bowl = p.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(ItemStack.of(Material.BOWL));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateX((float) Math.toRadians(90)),
                    new Vector3f(0.45f), new Quaternionf()));
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_WOODEN_TRAPDOOR_CLOSE, 0.8f, 1.4f);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 손 앞 (눈 앞 0.7m, 조금 아래) */
    private static Location dishSpot(Player p) {
        Location eye = p.getEyeLocation();
        Vector fwd = AbilityUtil.horizontalForward(p);
        Location at = eye.clone().add(fwd.multiply(0.7)).subtract(0, 0.55, 0);
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    private void tickPrep(Player p, State s) {
        s.prepTick++;
        Location at = dishSpot(p);
        if (s.bowl != null && s.bowl.isValid()) s.bowl.teleport(at);
        if (s.food != null && s.food.isValid()) s.food.teleport(at.clone().add(0, 0.12, 0));
        if (s.prepTick < PREP_TICKS.i()) {
            if (s.prepTick % 5 == 0) p.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, at.clone().add(0, 0.2, 0), 1, 0.05, 0.02, 0.05, 0.005);
            if (s.prepTick % 10 == 0) p.getWorld().playSound(at, Sound.BLOCK_CAMPFIRE_CRACKLE, 0.6f, 1.2f);
            return;
        }
        if (s.prepTick == PREP_TICKS.i()) {
            List<Material> list = foods();
            s.dish = list.get(ThreadLocalRandom.current().nextInt(list.size()));
            Material dish = s.dish;
            s.food = p.getWorld().spawn(at.clone().add(0, 0.12, 0), ItemDisplay.class, d -> {
                d.setItemStack(ItemStack.of(dish));
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                d.setBillboard(Display.Billboard.VERTICAL);
                d.setTransformation(new Transformation(new Vector3f(0, 0.12f, 0), new Quaternionf(), new Vector3f(0.35f), new Quaternionf()));
                d.setPersistent(false);
                d.setTeleportDuration(1);
            });
            eat(p, dish);
        }
        if (s.prepTick % 4 == 0) {
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GENERIC_EAT, 0.8f, 0.9f + ThreadLocalRandom.current().nextFloat() * 0.3f);
            if (s.dish != null) {
                p.getWorld().spawnParticle(Particle.ITEM, at.clone().add(0, 0.25, 0), 5, 0.08, 0.05, 0.08, 0.03, ItemStack.of(s.dish));
            }
        }
        if (s.prepTick >= PREP_TICKS.i() + EAT_SHOW_TICKS) {
            removeDisplays(s);
            s.preparing = false;
            startDinner(p, s);
        }
    }

    /** 원래 음식의 배고픔 · 포만감만큼 채우고 보관함에 저장 */
    private void eat(Player p, Material dish) {
        FoodProperties fp = ItemStack.of(dish).getData(DataComponentTypes.FOOD);
        if (fp != null) {
            int food = Math.min(20, p.getFoodLevel() + fp.nutrition());
            p.setFoodLevel(food);
            p.setSaturation(Math.min(food, p.getSaturation() + fp.saturation()));
        }
        boolean stored = store(p, ItemStack.of(dish));
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_BURP, 0.7f, 1.0f);
        p.sendActionBar(Component.text("오늘의 요리 : ", NamedTextColor.WHITE)
                .append(Component.translatable(dish.translationKey(), COLOR))
                .append(Component.text(stored ? "" : "  (보관함이 가득 참)", NamedTextColor.GRAY)));
    }

    private void startDinner(Player p, State s) {
        s.dining = true;
        s.nextFire = 0;
        s.nextUtensil = 0;
        s.hits = 0;
        s.useRank = s.rank;
        s.dinnerUntil = System.currentTimeMillis()
                + (long) ((DINNER_SECONDS.d() + DINNER_PER_AP.d() * StatBridge.getMagic(p) + DINNER_PER_RANK.d() * s.useRank) * 1000);
        s.useId++;
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 0.6f, 1.6f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void endDinner(Player p, State s) {
        if (!s.dining) return;
        s.dining = false;
        s.rank = Math.min(RANKS.length - 1, s.hits / HITS_PER_RANK.i());     // 다음 사용 랭크
        s.useId++;
        if (p != null) {
            plugin.getAbilityManager().setCooldown(p, Cool.AB, COOLDOWN.d());
            p.sendActionBar(Component.text("디너 끝 — 적중 " + s.hits + " · 다음 랭크 " + RANKS[s.rank], COLOR));
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.3f);
        }
    }

    private void removeDisplays(State s) {
        if (s.bowl != null) s.bowl.remove();
        if (s.food != null) s.food.remove();
        s.bowl = null;
        s.food = null;
    }

    // =========================================================================
    // 식기 던지기
    // =========================================================================

    private static double attackSpeed(Player p) {
        return AbilityUtil.weaponAttackSpeed(p);         // 공통 기준 (2026-12-01)
    }

    private void fire(Player p, State s, long now) {
        s.nextFire = now + (long) (1000.0 / attackSpeed(p));
        int kind = s.nextUtensil % UTENSILS.length;
        s.nextUtensil++;
        double dmg = StatBridge.getAttackDamage(p) * DAMAGE_RATIO.d() * RANK_MULT.d(s.useRank);
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        Location start = eye.clone().add(dir.clone().multiply(0.4)).subtract(0, 0.15, 0);
        if (kind == 2) {
            Vector side = AbilityUtil.horizontalRight(p).multiply(CHOPSTICK_GAP);
            launch(p, s, "chopstick_a", start.clone().subtract(side), dir, dmg);
            launch(p, s, "chopstick_b", start.clone().add(side), dir, dmg);
        } else {
            launch(p, s, UTENSILS[kind], start, dir, dmg);
        }
        if (AbilityUtil.multishot(p)) for (Vector d : AbilityUtil.multiDirs(dir))   // 다중 발사 : 식기 양옆 +2
            launch(p, s, kind == 2 ? "chopstick_a" : UTENSILS[kind], start, d, dmg);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.5f, 1.8f);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_CHAIN_STEP, 0.6f, 1.6f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void launch(Player p, State s, String model, Location from, Vector dir, double dmg) {
        AbilityUtil.useWear(p, null);
        Proj pr = new Proj();
        pr.owner = p.getUniqueId();
        pr.useId = s.useId;
        pr.pos = from.clone();
        double af = AbilityUtil.arcSlow(p);   // 곡사 = 공격속도 (2026-12-01)
        AbilityUtil.setArc(pr, af);
        pr.vel = dir.clone().normalize().multiply(SPEED.d() / af);
        pr.damage = dmg;
        pr.pierce = new AbilityUtil.Pierce(p);
        ItemStack look = ItemStack.of(Material.STICK);
        look.setData(DataComponentTypes.ITEM_MODEL, Key.key("cook", model));
        Location at = from.clone();
        at.setYaw(0);
        at.setPitch(0);
        pr.display = p.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(look);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setTransformation(transform(pr.vel));
        });
        projs.add(pr);
    }

    /** 칼 아이콘처럼 그린 대각선 그림의 끝이 날아가는 방향을 보게 (HANDOFF 검증된 요령 : rotateY(-90).rotateZ(-135)) */
    private static Transformation transform(Vector vel) {
        Quaternionf q = CubeModel.lookAlong(vel).rotateY((float) Math.toRadians(-90)).rotateZ((float) Math.toRadians(-135));
        return new Transformation(new Vector3f(), q, new Vector3f(UTENSIL_SCALE), new Quaternionf());
    }

    private void tickProjs() {
        Iterator<Proj> it = projs.iterator();
        while (it.hasNext()) {
            Proj pr = it.next();
            Player owner = plugin.getServer().getPlayer(pr.owner);
            World w = pr.pos.getWorld();
            if (owner == null || !pr.display.isValid() || pr.traveled >= RANGE.d()) {
                pr.display.remove();
                it.remove();
                continue;
            }
            Vector move = pr.vel.clone().multiply(pr.water.speed());
            double len = move.length();
            Vector dir = pr.vel.clone().normalize();
            RayTraceResult hit = w.rayTrace(pr.pos, dir, len, FluidCollisionMode.NEVER, true, HIT_RADIUS,
                    e -> e.isValid() && AbilityUtil.canHit(owner, e) && pr.pierce.fresh(e));
            Vector next = hit != null ? hit.getHitPosition() : pr.pos.toVector().add(move);
            if (!pr.water.advance(w, pr.pos.toVector(), next) && (pr.water.range() < RANGE.d() || pr.water.speed() < WaterShot.MIN_SPEED)) {
                pr.display.remove();
                it.remove();
                continue;
            }
            if (hit != null) {
                Location at = hit.getHitPosition().toLocation(w);
                if (hit.getHitEntity() instanceof LivingEntity target) {
                    target.setNoDamageTicks(0);
                    AbilityUtil.abilityDamage(target, pr.damage * pr.water.damage() * pr.pierce.mult(), owner, AbilityUtil.Kind.PROJECTILE, pr.pos.toVector());
                    State s = states.get(pr.owner);
                    if (s != null && s.dining && s.useId == pr.useId) s.hits++;
                    w.spawnParticle(Particle.CRIT, at, 6, 0.1, 0.1, 0.1, 0.2);
                    w.playSound(at, Sound.ITEM_TRIDENT_HIT, 0.6f, 1.6f);
                    if (pr.pierce.after(target)) {          // 관통 : 계속 날아감
                        pr.traveled += pr.pos.toVector().distance(next);
                        pr.pos = next.toLocation(w);
                        continue;
                    }
                } else {
                    w.spawnParticle(Particle.BLOCK, at, 6, 0.05, 0.05, 0.05, 0, hit.getHitBlock() != null
                            ? hit.getHitBlock().getBlockData() : Material.STONE.createBlockData());
                    w.playSound(at, Sound.BLOCK_CHAIN_HIT, 0.5f, 1.7f);
                }
                pr.display.remove();
                it.remove();
                continue;
            }
            pr.pos.add(move);
            pr.traveled += len;
            pr.vel.setY(pr.vel.getY() - GRAVITY * AbilityUtil.arcOf(pr));
            Location at = pr.pos.clone();
            at.setYaw(0);
            at.setPitch(0);
            pr.display.teleport(at);
            pr.display.setTransformation(transform(pr.vel));
        }
    }

    // =========================================================================
    // 패시브 : 보관함
    // =========================================================================

    private List<ItemStack> load(Player p) {
        List<ItemStack> out = new ArrayList<>();
        byte[] raw = p.getPersistentDataContainer().get(storageKey, PersistentDataType.BYTE_ARRAY);
        if (raw == null || raw.length == 0) return out;
        try {
            for (ItemStack it : ItemStack.deserializeItemsFromBytes(raw)) {
                if (it != null && !it.isEmpty()) out.add(it);
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("요리사 보관함을 읽지 못함 : " + p.getName());
        }
        return out;
    }

    private void save(Player p, List<ItemStack> items) {
        List<ItemStack> clean = new ArrayList<>();
        for (ItemStack it : items) if (it != null && !it.isEmpty()) clean.add(it);
        if (clean.isEmpty()) p.getPersistentDataContainer().remove(storageKey);
        else p.getPersistentDataContainer().set(storageKey, PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(clean));
    }

    /** 보관함에 넣기 (꽉 차면 false) */
    private boolean store(Player p, ItemStack item) {
        Inventory tmp = Bukkit.createInventory(null, STORAGE_SIZE.i());
        for (ItemStack it : load(p)) tmp.addItem(it);
        boolean ok = tmp.addItem(item).isEmpty();
        if (ok) save(p, java.util.Arrays.asList(tmp.getContents()));
        return ok;
    }

    private void openStorage(Player p) {
        List<ItemStack> items = load(p);
        if (items.isEmpty()) return;
        StorageHolder h = new StorageHolder(p.getUniqueId());
        Inventory inv = Bukkit.createInventory(h, STORAGE_SIZE.i(), Component.text("요리의 정석 — 꺼내기만", COLOR));
        h.inv = inv;
        for (ItemStack it : items) inv.addItem(it);
        p.openInventory(inv);
    }

    /** 인벤토리 창을 닫으면 보관함을 엶 (인벤토리를 여는 건 서버가 알 수 없어서) */
    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player p)) return;
        if (event.getInventory().getHolder() instanceof StorageHolder h) {
            if (h.owner.equals(p.getUniqueId())) save(p, java.util.Arrays.asList(event.getInventory().getContents()));
            return;
        }
        if (event.getInventory().getType() != InventoryType.CRAFTING) return;
        if (event.getReason() != InventoryCloseEvent.Reason.PLAYER || !has(p)) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && has(p) && !p.isDead()) openStorage(p);
        });
    }

    /** 보관함에는 넣을 수 없음 (꺼내기만) */
    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof StorageHolder)) return;
        int top = event.getView().getTopInventory().getSize();
        boolean inTop = event.getRawSlot() >= 0 && event.getRawSlot() < top;
        InventoryAction a = event.getAction();
        if (inTop) {
            switch (a) {
                case PICKUP_ALL, PICKUP_HALF, PICKUP_ONE, PICKUP_SOME, MOVE_TO_OTHER_INVENTORY,
                     DROP_ALL_SLOT, DROP_ONE_SLOT, COLLECT_TO_CURSOR, NOTHING -> {
                }
                case HOTBAR_SWAP -> {
                    ItemStack hot = event.getHotbarButton() >= 0
                            ? event.getWhoClicked().getInventory().getItem(event.getHotbarButton())
                            : event.getWhoClicked().getInventory().getItemInOffHand();
                    if (hot != null && !hot.isEmpty()) event.setCancelled(true);
                }
                default -> event.setCancelled(true);
            }
        } else if (a == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof StorageHolder)) return;
        int top = event.getView().getTopInventory().getSize();
        for (int raw : event.getRawSlots()) {
            if (raw < top) {
                event.setCancelled(true);
                return;
            }
        }
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    private void tickAll() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : new HashMap<>(states).entrySet()) {
            Player p = plugin.getServer().getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null) continue;
            if (p.isDead()) {
                stopActive(p, s);
                continue;
            }
            if (s.preparing) tickPrep(p, s);
            if (s.dining && now >= s.dinnerUntil) endDinner(p, s);
        }
        tickProjs();
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        List<Component> parts = new ArrayList<>();
        if (s != null && s.preparing) {
            parts.add(Component.text("디너 준비 " + Cool.format(Math.max(0, (PREP_TICKS.i() - s.prepTick) / 20.0)) + "s", COLOR));
        } else if (s != null && s.dining) {
            double left = Math.max(0, (s.dinnerUntil - System.currentTimeMillis()) / 1000.0);
            parts.add(Component.text("디너 " + Cool.format(left) + "s · 랭크 " + RANKS[s.useRank], COLOR));
            parts.add(Component.text("다음 " + UTENSIL_NAMES[s.nextUtensil % UTENSILS.length], NamedTextColor.WHITE));
            parts.add(Component.text("적중 " + s.hits, NamedTextColor.WHITE));
        } else if (manager.get(player, Cool.AB) > 0) {
            parts.add(Component.text("디너 준비 " + Cool.format(manager.get(player, Cool.AB)) + "s", NamedTextColor.GRAY));
            if (s != null) parts.add(Component.text("다음 랭크 " + RANKS[s.rank], NamedTextColor.GRAY));
        }
        if (parts.isEmpty()) return null;
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        Component bar = parts.get(0);
        for (int i = 1; i < parts.size(); i++) bar = bar.append(sep).append(parts.get(i));
        return bar;
    }

    // =========================================================================
    // 초기화 · 퇴장
    // =========================================================================

    /** 진행 중인 것만 끝내기 (랭크 · 보관함은 남김). 디너 중이었으면 지금까지 적중으로 랭크 계산 + 쿨타임 */
    private void stopActive(Player p, State s) {
        removeDisplays(s);
        s.preparing = false;
        if (s.dining) endDinner(p, s);
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s != null) {
            removeDisplays(s);
            s.dining = false;
        }
    }

    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s == null) return;
        removeDisplays(s);
        s.preparing = false;
        if (s.dining) {
            s.dining = false;
            s.rank = Math.min(RANKS.length - 1, s.hits / HITS_PER_RANK.i());
            s.useId++;
        }
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (State s : states.values()) removeDisplays(s);
        for (Proj pr : projs) pr.display.remove();
        projs.clear();
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof StorageHolder h && h.owner.equals(p.getUniqueId())) {
                save(p, java.util.Arrays.asList(p.getOpenInventory().getTopInventory().getContents()));
                p.closeInventory();
            }
        }
    }
}
