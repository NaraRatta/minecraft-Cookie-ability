package org.ratta.minecraftCookieAbility.test;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Input;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.ratta.minecraftCookieAbility.AbilityCommand;

import java.time.Duration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * [테스트] /move-test <초>
 *
 * 지정한 시간(최대 60초) 동안 자신이 누르고 있는 이동 키를 화면 가운데 자막(서브타이틀)으로 보여줍니다.
 *   W A S D  |  Space  Shift  Ctrl  |  L  R  F
 * L · R (좌 · 우클릭) : 서버는 마우스를 누르고 있는지 모르고 "눌렀다" 는 신호만 받음 → 누른 뒤 0.2초 동안 켜짐.
 *   우클릭으로 쓰는 중인 아이템 (활 당기기 · 방패 · 먹기 등) 은 누르고 있는 동안 계속 켜짐.
 * F : 서버는 누르고 있는지 모르고 키 반복 신호만 받음 → 신호 뒤 0.2초 동안 켜짐.
 *   꾹 눌렀다 놓으면 첫 반복까지 걸린 시간 · 반복 간격을 채팅으로 알려줌.
 * 누르고 있는 키는 초록색, 안 누른 키는 회색으로 표시됩니다.
 * /move-test 0 을 입력하면 즉시 끕니다.
 *
 * 키 입력은 Paper 의 player.getCurrentInput() 으로 읽습니다.
 * (서버는 "키보드 자판"이 아니라 "앞으로/뒤로/왼쪽/오른쪽/점프/웅크리기/달리기" 입력을 받습니다.
 *  키 설정을 바꿨다면 바꾼 키 기준으로 동작합니다.)
 */
public class MoveTest implements org.bukkit.event.Listener {

    public static final int MAX_SECONDS = 60;

    /** 매 틱(0.05초)마다 갱신 — 테스트 중인 사람이 있을 때만 타이머가 돕니다. */
    private static final long UPDATE_INTERVAL = 1L;

    /** 자막이 잔상 없이 바로 바뀌고, 끝나면 금방 사라지도록 설정 */
    private static final Title.Times TIMES = Title.Times.times(Duration.ZERO, Duration.ofMillis(300), Duration.ZERO);

    private final Plugin plugin;
    /** 테스트 중인 플레이어 → 남은 틱 */
    private final Map<UUID, Integer> remainingTicks = new HashMap<>();
    private BukkitTask task;

    public MoveTest(Plugin plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    // ===== 좌 · 우클릭 (2026-12-09) =====
    /** 클릭 표시가 켜져 있는 틱 */
    private static final int CLICK_SHOW_TICKS = 4;
    private final Map<UUID, Integer> lastLeft = new HashMap<>(), lastRight = new HashMap<>();

    private void click(Player p, boolean left) {
        if (!remainingTicks.containsKey(p.getUniqueId())) return;
        (left ? lastLeft : lastRight).put(p.getUniqueId(), Bukkit.getCurrentTick());
    }

    private boolean shown(Map<UUID, Integer> m, Player p) {
        Integer t = m.get(p.getUniqueId());
        return t != null && Bukkit.getCurrentTick() - t < CLICK_SHOW_TICKS;
    }

    // 능력들이 취소한 클릭도 보이게 MONITOR + 취소 무시 X
    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
    public void onInteract(org.bukkit.event.player.PlayerInteractEvent e) {
        if (e.getAction().isLeftClick()) click(e.getPlayer(), true);
        else if (e.getAction().isRightClick()) click(e.getPlayer(), false);
    }

    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
    public void onAttack(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
        click(e.getPlayer(), true);                          // 엔티티를 때린 좌클릭 (허공 · 블록은 onInteract)
    }

    /** 창 찌르기처럼 좌클릭 신호 없이 바로 맞힌 평타 (허공 찌르기는 서버가 알 수 없음) */
    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
    public void onMelee(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
        if (org.ratta.minecraftCookieAbility.ability.AbilityUtil.isDealingAbilityDamage()) return;      // 능력 · 연소 · 무기 효과 피해는 좌클릭이 아님
        if (e.getDamager() instanceof Player p && e.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK) click(p, true);
    }

    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
    public void onInteractEntity(org.bukkit.event.player.PlayerInteractEntityEvent e) {
        click(e.getPlayer(), false);
    }

    // ===== F (2026-12-30) =====
    /** 반복 신호가 이만큼 끊기면 놓은 것 / 첫 반복을 기다리는 가장 긴 시간 (윈도우 재입력 시간 0.25~1초) */
    private static final int F_GAP_TICKS = 4, F_FIRST_TICKS = 24;

    /** 이어지는 F 신호 한 묶음 */
    private static final class Hold {
        int count, lastTick;
        long first, second, last;
    }

    private final Map<UUID, Hold> holds = new HashMap<>();

    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
    public void onSwap(org.bukkit.event.player.PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (!remainingTicks.containsKey(p.getUniqueId())) return;
        Hold h = holds.computeIfAbsent(p.getUniqueId(), k -> new Hold());
        h.last = System.currentTimeMillis();
        h.lastTick = Bukkit.getCurrentTick();
        if (++h.count == 1) h.first = h.last;
        else if (h.count == 2) h.second = h.last;
    }

    /** F 신호가 끊겼으면 묶음을 끝내고, 꾹 누른 것이었으면 (3번 이상) 시간을 알려줌 */
    private void endHold(Player p) {
        Hold h = holds.get(p.getUniqueId());
        if (h == null || Bukkit.getCurrentTick() - h.lastTick < (h.count == 1 ? F_FIRST_TICKS : F_GAP_TICKS)) return;
        holds.remove(p.getUniqueId());
        if (h.count < 3) return;
        p.sendMessage(Component.text(String.format("F 꾹 : 첫 반복까지 %.2f초 · 그 뒤 %.3f초마다 · 모두 %.2f초 (%d번)",
                (h.second - h.first) / 1000.0, (h.last - h.second) / 1000.0 / (h.count - 2), (h.last - h.first) / 1000.0, h.count), NamedTextColor.AQUA));
    }

    private boolean fShown(Player p) {
        Hold h = holds.get(p.getUniqueId());
        return h != null && Bukkit.getCurrentTick() - h.lastTick < CLICK_SHOW_TICKS;
    }

    // =========================================================================
    // 명령어
    // =========================================================================

    /** /move-test 만 입력했을 때 사용할 기본 시간 */
    public static final int DEFAULT_SECONDS = 10;

    public LiteralCommandNode<CommandSourceStack> build() {
        return Commands.literal("move-test")
                .requires(source -> source.getSender() instanceof Player
                        && source.getSender().hasPermission(AbilityCommand.PERMISSION))
                // /move-test        → 기본 10초
                .executes(ctx -> start((Player) ctx.getSource().getSender(), DEFAULT_SECONDS))
                // /move-test <초>   → 0~60초 (0 = 종료)
                .then(Commands.argument("초", IntegerArgumentType.integer(0, MAX_SECONDS))
                        .executes(this::execute))
                .build();
    }

    private int execute(CommandContext<CommandSourceStack> ctx) {
        return start((Player) ctx.getSource().getSender(), IntegerArgumentType.getInteger(ctx, "초"));
    }

    private int start(Player player, int seconds) {
        if (seconds == 0) {
            stop(player);
            player.sendMessage(Component.text("이동 입력 테스트를 종료했습니다.", NamedTextColor.GRAY));
            return Command.SINGLE_SUCCESS;
        }

        remainingTicks.put(player.getUniqueId(), seconds * 20);
        ensureRunning();
        player.sendMessage(Component.text(seconds + "초 동안 이동 입력을 표시합니다. (/move-test 0 으로 종료)", NamedTextColor.YELLOW));
        return Command.SINGLE_SUCCESS;
    }

    // =========================================================================
    // 표시
    // =========================================================================

    private void ensureRunning() {
        if (task == null || task.isCancelled()) {
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 0L, UPDATE_INTERVAL);
        }
    }

    private void tick() {
        Iterator<Map.Entry<UUID, Integer>> it = remainingTicks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> entry = it.next();
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) {
                it.remove();
                continue;
            }

            int left = entry.getValue() - (int) UPDATE_INTERVAL;
            if (left <= 0) {
                it.remove();
                player.clearTitle();
                player.sendMessage(Component.text("이동 입력 테스트가 끝났습니다.", NamedTextColor.GRAY));
                continue;
            }
            entry.setValue(left);
            endHold(player);

            player.showTitle(Title.title(Component.empty(), render(player), TIMES));
        }

        // 테스트 중인 사람이 없으면 타이머도 멈춤
        if (remainingTicks.isEmpty() && task != null) {
            task.cancel();
            task = null;
        }
    }

    /** 예: W A S D  |  Space Shift Ctrl  (누른 키만 초록색) */
    private Component render(Player player) {
        Input input = player.getCurrentInput();
        TextComponent.Builder line = Component.text();
        line.append(key("W", input.isForward())).append(Component.space());
        line.append(key("A", input.isLeft())).append(Component.space());
        line.append(key("S", input.isBackward())).append(Component.space());
        line.append(key("D", input.isRight()));
        line.append(Component.text("   |   ", NamedTextColor.DARK_GRAY));
        line.append(key("Space", input.isJump())).append(Component.space());
        line.append(key("Shift", input.isSneak())).append(Component.space());
        line.append(key("Ctrl", input.isSprint()));
        line.append(Component.text("   |   ", NamedTextColor.DARK_GRAY));
        line.append(key("L", shown(lastLeft, player))).append(Component.space());
        line.append(key("R", shown(lastRight, player) || player.isHandRaised())).append(Component.space());
        line.append(key("F", fShown(player)));
        return line.build();
    }

    private Component key(String label, boolean pressed) {
        Component text = Component.text(label, pressed ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY);
        return pressed ? text.decorate(TextDecoration.BOLD) : text;
    }

    private void stop(Player player) {
        lastLeft.remove(player.getUniqueId());
        lastRight.remove(player.getUniqueId());
        holds.remove(player.getUniqueId());
        if (remainingTicks.remove(player.getUniqueId()) != null) {
            player.clearTitle();
        }
    }
}
