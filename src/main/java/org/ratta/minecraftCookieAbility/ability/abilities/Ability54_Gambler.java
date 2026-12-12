package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 54번 - 나사빠진 도박꾼
 *   [달리기 + F] 앞·왼쪽·뒤·오른쪽 중 랜덤 방향으로 15m 넉백. 쿨타임 3 ~ 30초 랜덤 (cool_ac)
 *   [앉기 + F] 내 운에 운명을 걸지 : 아래 29가지 중 하나 (모두 같은 확률). 쿨타임 5초 ~ 10분 랜덤 (cool_ab)
 *     결과는 채팅으로 알려줌.
 */
public class Ability54_Gambler implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val STEP_DISTANCE = Patch.of(54, "sprint F", "step_distance", 15.0, "STEP_DISTANCE");
    private static final Patch.Val STEP_CD_MIN = Patch.of(54, "sprint F", "step_cd_min", 3, "STEP_CD_MIN");
    private static final Patch.Val STEP_CD_MAX = Patch.of(54, "sprint F", "step_cd_max", 30, "STEP_CD_MAX");
    private static final Patch.Val GAMBLE_CD_MIN = Patch.of(54, "sit F", "gamble_cd_min", 5, "GAMBLE_CD_MIN");
    private static final Patch.Val GAMBLE_CD_MAX = Patch.of(54, "sit F", "gamble_cd_max", 600, "GAMBLE_CD_MAX");
    private static final Patch.Val EXPLOSION_DAMAGE = Patch.of(54, "sit F", "explosion_damage", 15, "EXPLOSION_DAMAGE");
    private static final Patch.Val EXPLOSION_RADIUS = Patch.of(54, "sit F", "explosion_radius", 4, "(임의) 주변도 같이 맞음");
    private static final Patch.Val MOB_CALL_RADIUS = Patch.of(54, "sit F", "mob_call_radius", 32, "(임의)");
    private static final Patch.Val TELEPORT_SEARCH = Patch.of(54, "sit F", "teleport_search", 100, "(임의) 가까운 사람·엔티티 찾는 범위");
    private static final Patch.Val FLY_TICKS = Patch.ofInt(54, "sit F", "fly_ticks", 400, "20초");
    // ===== 여기까지 =====

    private static final PotionEffectType[] POTION_POOL = {
            PotionEffectType.SPEED, PotionEffectType.SLOWNESS, PotionEffectType.STRENGTH, PotionEffectType.WEAKNESS,
            PotionEffectType.REGENERATION, PotionEffectType.POISON, PotionEffectType.JUMP_BOOST, PotionEffectType.NAUSEA,
            PotionEffectType.FIRE_RESISTANCE, PotionEffectType.WATER_BREATHING, PotionEffectType.INVISIBILITY,
            PotionEffectType.BLINDNESS, PotionEffectType.NIGHT_VISION, PotionEffectType.HUNGER, PotionEffectType.RESISTANCE,
            PotionEffectType.HASTE, PotionEffectType.MINING_FATIGUE, PotionEffectType.LEVITATION, PotionEffectType.SLOW_FALLING,
            PotionEffectType.GLOWING, PotionEffectType.ABSORPTION, PotionEffectType.LUCK, PotionEffectType.UNLUCK};

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Boolean> sprintKey = new HashMap<>();

    public Ability54_Gambler(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 54;
    }

    @Override
    public String name() {
        return "나사빠진 도박꾼";
    }

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player p = event.getPlayer();
        if (plugin.getAbilityManager().getAbility(p) != this) return;
        sprintKey.put(p.getUniqueId(), event.getInput().isSprint());
    }

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (AbilityUtil.isUtilCombo(player)) {              // 앉기 + F
            if (!manager.isReady(player, Cool.AB)) return true;
            gamble(player, manager);
            return true;
        }
        boolean sprint = player.isSprinting() || sprintKey.getOrDefault(player.getUniqueId(), false);
        if (!sprint) return false;
        if (!manager.isReady(player, Cool.AC)) return true;
        randomStep(player, manager);
        return true;
    }

    // =========================================================================
    // 달리기 + F : 랜덤 방향 15m
    // =========================================================================

    private void randomStep(Player p, AbilityManager manager) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Vector fwd = AbilityUtil.horizontalForward(p);
        Vector right = AbilityUtil.horizontalRight(p);
        Vector dir;
        String name;
        switch (r.nextInt(4)) {
            case 0 -> { dir = fwd; name = "앞"; }
            case 1 -> { dir = right.clone().multiply(-1); name = "왼쪽"; }
            case 2 -> { dir = fwd.clone().multiply(-1); name = "뒤"; }
            default -> { dir = right; name = "오른쪽"; }
        }
        p.setVelocity(AbilityUtil.knockback(dir, STEP_DISTANCE.d(), 0.35));
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 0.9f, 1.2f);
        w.spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.3, 0), 12, 0.3, 0.1, 0.3, 0.05);
        manager.setCooldown(p, Cool.AC, randomSeconds(STEP_CD_MIN.d(), STEP_CD_MAX.d()));
        manager.flash(p, Component.text("🎲 " + name + "!", NamedTextColor.YELLOW), 1.0);
    }

    private static double randomSeconds(double min, double max) {
        return Math.round(ThreadLocalRandom.current().nextDouble(min, max) * 10) / 10.0;
    }

    // =========================================================================
    // 앉기 + F : 운명 뽑기
    // =========================================================================

    private static final int OUTCOMES = 29;

    private void gamble(Player p, AbilityManager manager) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        World w = p.getWorld();
        Location at = p.getLocation();
        w.playSound(at, Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.5f);
        w.spawnParticle(Particle.ENCHANT, at.clone().add(0, 1.2, 0), 30, 0.4, 0.5, 0.4, 0.5);
        boolean reroll = false;
        String msg;
        switch (r.nextInt(OUTCOMES)) {
            case 0 -> {
                int dmg = r.nextInt(2, 21);
                p.damage(dmg);
                msg = "피해를 " + dmg + " 입었습니다!";
            }
            case 1 -> {
                explode(p);
                msg = "펑! 15 의 폭발 피해를 받았습니다!";
            }
            case 2 -> {
                int heal = r.nextInt(5, 31);
                AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
                double cap = max == null ? 20 : max.getValue();
                p.setHealth(Math.min(cap, p.getHealth() + heal));
                w.spawnParticle(Particle.HEART, at.clone().add(0, 2, 0), 5, 0.4, 0.2, 0.4, 0);
                msg = "체력을 " + heal + " 회복했습니다!";
            }
            case 3 -> {
                p.setFoodLevel(0);
                p.setSaturation(0);
                p.setExhaustion(0);
                msg = "배고픔을 모두 소모했습니다...";
            }
            case 4 -> {
                p.setFoodLevel(20);
                p.setSaturation(20);
                msg = "배고픔이 가득 찼습니다!";
            }
            case 5 -> {
                give(p, new ItemStack(Material.CAKE, 5));
                msg = "케이크 5개를 선물 받았습니다!";
            }
            case 6 -> {
                give(p, new ItemStack(Material.EMERALD, 2));
                msg = "에메랄드 2개를 선물 받았습니다!";
            }
            case 7 -> msg = loseRandomItem(p);
            case 8 -> {
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (hand.getType().isAir()) {
                    msg = "들고 있는 아이템을 버리려 했지만... 빈손이었습니다!";
                } else {
                    p.getInventory().setItemInMainHand(null);
                    w.dropItemNaturally(p.getEyeLocation(), hand);
                    msg = "들고 있던 아이템을 버렸습니다!";
                }
            }
            case 9 -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 100, 4));
                msg = "5초간 무적에 가까운 저항을 얻었습니다!";
            }
            case 10 -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 300, 2));
                msg = "15초간 신속 III!";
            }
            case 11 -> {
                p.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 200, 0));
                UUID id = p.getUniqueId();
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                    Player q = plugin.getServer().getPlayer(id);
                    if (q != null && !q.isDead()) q.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 300, 0));
                }, 200L);
                msg = "독 10초... 그 뒤엔 재생 15초!";
            }
            case 12 -> msg = "놀랍게도 아무 일도 발생하지 않았다!";
            case 13 -> {
                give(p, new ItemStack(Material.IRON_BLOCK, 1));
                msg = "철 블록 1개를 획득했습니다!";
            }
            case 14 -> {
                give(p, new ItemStack(Material.COAL, 24));
                msg = "석탄 24개를 획득했습니다!";
            }
            case 15 -> {
                give(p, randomPotion());
                give(p, randomPotion());
                msg = "수상한 물약 2개를 획득했습니다!";
            }
            case 16 -> {
                flight(p);
                msg = "20초간 날 수 있습니다!";
            }
            case 17 -> {
                int n = callMonsters(p);
                msg = "주변의 모든 몬스터가 나를 공격하러 옵니다! (" + n + "마리)";
            }
            case 18 -> {
                w.strikeLightning(at);
                msg = "번개가 내려칩니다!";
            }
            case 19 -> {
                w.spawn(at, Pig.class);
                w.spawn(at, Cow.class);
                w.spawn(at, Sheep.class);
                w.spawn(at, Chicken.class);
                msg = "돼지·소·양·닭이 나타났습니다!";
            }
            case 20 -> {
                p.giveExpLevels(10);
                msg = "경험치 레벨 +10!";
            }
            case 21 -> {
                p.setLevel(Math.max(0, p.getLevel() - 13));
                msg = "경험치 레벨 -13...";
            }
            case 22 -> {
                give(p, new ItemStack(Material.WATER_BUCKET, 1));
                msg = "물 양동이를 획득했습니다!";
            }
            case 23 -> {
                give(p, new ItemStack(Material.BAKED_POTATO, 1));
                give(p, new ItemStack(Material.POTATO, 1));
                give(p, new ItemStack(Material.POISONOUS_POTATO, 1));
                msg = "감자! 감자! 감자!";
            }
            case 24 -> {
                p.leaveVehicle();
                Minecart cart = w.spawn(at, Minecart.class);
                cart.addPassenger(p);
                msg = "마인카트에 탑승했습니다!";
            }
            case 25 -> {
                give(p, new ItemStack(Material.ICE, 1));
                msg = "얼음 블록 1개를 획득했습니다!";
            }
            case 26 -> {
                reroll = true;
                msg = "리롤권 획득! 이번 뽑기는 무효, 쿨타임이 돌아옵니다!";
            }
            case 27 -> msg = teleportToNearest(p, true);
            default -> msg = teleportToNearest(p, false);
        }
        p.sendMessage(Component.text("[도박] ", NamedTextColor.GOLD).append(Component.text(msg, NamedTextColor.YELLOW)));
        if (reroll) {
            manager.set(p, Cool.AB, 0);
            w.playSound(at, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.6f);
        } else {
            manager.setCooldown(p, Cool.AB, randomSeconds(GAMBLE_CD_MIN.d(), GAMBLE_CD_MAX.d()));
        }
        manager.showActionBar(p);
    }

    /** 아이템 주기 (가방이 꽉 차면 발밑에 떨어뜨림) */
    private static void give(Player p, ItemStack item) {
        for (ItemStack left : p.getInventory().addItem(item).values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), left);
        }
    }

    /** 15 의 폭발 피해 : 나 + 주변 4m (블록은 안 부서짐) */
    private void explode(Player p) {
        World w = p.getWorld();
        Location at = p.getLocation();
        w.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1);
        w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.0f);
        p.setNoDamageTicks(0);
        p.damage(EXPLOSION_DAMAGE.d());
        for (LivingEntity e : w.getNearbyLivingEntities(at, EXPLOSION_RADIUS.d())) {
            if (!AbilityUtil.canHit(p, e)) continue;
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, EXPLOSION_DAMAGE.d(), p);
        }
    }

    /** 무기·장비를 뺀 아이템 중 하나(한 칸)를 잃어버림 */
    private static String loseRandomItem(Player p) {
        PlayerInventory inv = p.getInventory();
        List<Integer> slots = new ArrayList<>();
        ItemStack[] storage = inv.getStorageContents();
        for (int i = 0; i < storage.length; i++) {
            ItemStack it = storage[i];
            if (it == null || it.getType().isAir() || isWeaponOrGear(it)) continue;
            slots.add(i);
        }
        ItemStack off = inv.getItemInOffHand();
        boolean offOk = !off.getType().isAir() && !isWeaponOrGear(off);
        int total = slots.size() + (offOk ? 1 : 0);
        if (total == 0) return "아이템을 잃어버리려 했지만... 잃을 게 없었습니다!";
        int pick = ThreadLocalRandom.current().nextInt(total);
        ItemStack lost;
        if (pick < slots.size()) {
            lost = storage[slots.get(pick)];
            inv.setItem(slots.get(pick), null);
        } else {
            lost = off;
            inv.setItemInOffHand(null);
        }
        return lost.getAmount() + "개의 " + lost.getType().name().toLowerCase() + " 을(를) 잃어버렸습니다...";
    }

    private static boolean isWeaponOrGear(ItemStack it) {
        Material m = it.getType();
        String n = m.name();
        if (AbilityUtil.isSword(it) || AbilityUtil.isAxe(it) || AbilityUtil.isHoe(it)) return true;
        if (n.endsWith("_SPEAR") || n.endsWith("_PICKAXE") || n.endsWith("_SHOVEL")) return true;
        if (m == Material.BOW || m == Material.CROSSBOW || m == Material.TRIDENT || m == Material.MACE
                || m == Material.SHIELD || m == Material.ELYTRA || m == Material.STICK) return true;
        EquipmentSlot slot = m.getEquipmentSlot();
        return slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST || slot == EquipmentSlot.LEGS
                || slot == EquipmentSlot.FEET || slot == EquipmentSlot.BODY;
    }

    /** 효과가 2개 들어 있는 랜덤 물약 */
    private static ItemStack randomPotion() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        ItemStack potion = new ItemStack(Material.POTION);
        PotionMeta meta = (PotionMeta) potion.getItemMeta();
        PotionEffectType a = POTION_POOL[r.nextInt(POTION_POOL.length)];
        PotionEffectType b;
        do {
            b = POTION_POOL[r.nextInt(POTION_POOL.length)];
        } while (b == a);
        meta.addCustomEffect(new PotionEffect(a, r.nextInt(20, 61) * 20, r.nextInt(2)), true);
        meta.addCustomEffect(new PotionEffect(b, r.nextInt(20, 61) * 20, r.nextInt(2)), true);
        meta.setColor(Color.fromRGB(r.nextInt(0x1000000)));
        meta.customName(Component.text("수상한 물약", NamedTextColor.LIGHT_PURPLE));
        potion.setItemMeta(meta);
        return potion;
    }

    /** 20초 비행. 끝나면 떨어지면서 죽지 않게 낙하 거리 초기화 + 느린 낙하 4초 (임의) */
    private void flight(Player p) {
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        p.setAllowFlight(true);
        p.setFlying(true);
        UUID id = p.getUniqueId();
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(id);
                if (q == null) {
                    cancel();
                    return;
                }
                t++;
                if (t >= FLY_TICKS.i() || q.isDead()) {
                    if (q.getGameMode() == GameMode.SURVIVAL || q.getGameMode() == GameMode.ADVENTURE) {
                        q.setFlying(false);
                        q.setAllowFlight(false);
                    }
                    q.setFallDistance(0);
                    if (!q.isDead()) q.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 80, 0));
                    cancel();
                    return;
                }
                if (t % 20 == 0 && FLY_TICKS.i() - t <= 60) {
                    q.sendActionBar(Component.text("비행 " + (FLY_TICKS.i() - t) / 20 + "초", NamedTextColor.YELLOW));
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** 주변 몬스터 전부 나를 노림 */
    private static int callMonsters(Player p) {
        int n = 0;
        for (Entity e : p.getWorld().getNearbyEntities(p.getLocation(), MOB_CALL_RADIUS.d(), MOB_CALL_RADIUS.d(), MOB_CALL_RADIUS.d())) {
            if (e instanceof Monster m && !m.isDead()) {
                m.setTarget(p);
                n++;
            }
        }
        p.getWorld().playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 1.0f, 1.0f);
        return n;
    }

    /** 가까운 사람(player = true) / 가까운 엔티티에게 순간이동 */
    private static String teleportToNearest(Player p, boolean player) {
        Location me = p.getLocation();
        Entity best = null;
        double bestD = Double.MAX_VALUE;
        for (Entity e : p.getWorld().getNearbyEntities(me, TELEPORT_SEARCH.d(), TELEPORT_SEARCH.d(), TELEPORT_SEARCH.d())) {
            if (e == p || e instanceof Mannequin) continue;
            if (player) {
                if (!(e instanceof Player o) || o.getGameMode() == GameMode.SPECTATOR) continue;
            } else if (!(e instanceof LivingEntity) || e instanceof Player) {
                continue;
            }
            double d = e.getLocation().distanceSquared(me);
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        if (best == null) return player ? "가까운 사람에게 가려 했지만... 아무도 없었습니다!"
                : "가까운 엔티티에게 가려 했지만... 아무것도 없었습니다!";
        p.leaveVehicle();
        Location to = best.getLocation();
        to.setYaw(me.getYaw());
        to.setPitch(me.getPitch());
        p.teleport(to);
        p.setFallDistance(0);
        p.getWorld().playSound(to, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.0f);
        String who = best instanceof Player o ? o.getName() : best.getName();
        return who + " 에게 순간이동했습니다!";
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        double ab = manager.get(player, Cool.AB);
        double ac = manager.get(player, Cool.AC);
        if (ab <= 0 && ac <= 0) return null;
        StringBuilder sb = new StringBuilder();
        if (ab > 0) sb.append("운명 ").append(Cool.format(ab)).append("s");
        if (ac > 0) {
            if (sb.length() > 0) sb.append("  |  ");
            sb.append("랜덤 넉백 ").append(Cool.format(ac)).append("s");
        }
        return Component.text(sb.toString(), NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        sprintKey.remove(uuid);
    }
}
