package org.ratta.minecraftCookieAbility;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.Patch;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * /rk-patch <번호>                 : 그 능력의 수치 목록 (묶음별)
 * /rk-patch <번호> <이름>          : 수치 하나 (기본값 · 설명)
 * /rk-patch <번호> <이름> <수치>   : 바꾸고 patch.yml 에 저장 → 다음 사용부터 적용
 * /rk-patch <번호> <이름> reset    : 기본값으로
 * 목록 수치는 /rk-patch 14 shots 0.35, 0.7, 0.92, 1.25, 1.6 (개수는 그대로)
 * /rk-patch reload                 : patch.yml 을 직접 고친 뒤 다시 읽기
 * 권한: cookieability.admin (기본값 OP)
 */
public class PatchCommand {

    private final AbilityManager manager;

    public PatchCommand(AbilityManager manager) {
        this.manager = manager;
    }

    public LiteralCommandNode<CommandSourceStack> build() {
        return Commands.literal("rk-patch")
                .requires(source -> source.getSender().hasPermission(AbilityCommand.PERMISSION))
                .then(Commands.literal("reload").executes(this::reload))
                .then(Commands.argument("번호", IntegerArgumentType.integer(0))
                        .executes(this::showAll)
                        .then(Commands.argument("이름", StringArgumentType.word())
                                .suggests((ctx, b) -> {
                                    int id = IntegerArgumentType.getInteger(ctx, "번호");
                                    String typed = b.getRemaining().toLowerCase();
                                    for (Patch.Val v : Patch.list(id)) {
                                        if (v.key.startsWith(typed)) b.suggest(v.key);
                                    }
                                    return b.buildFuture();
                                })
                                .executes(this::showOne)
                                .then(Commands.argument("수치", StringArgumentType.greedyString())
                                        .suggests((ctx, b) -> {
                                            b.suggest("reset");
                                            return b.buildFuture();
                                        })
                                        .executes(this::set))))
                .build();
    }

    private String nameOf(int id) {
        if (id == 0) return "공용 대시";   // 0 = 능력 밖 공용 기능
        Ability a = manager.getAbilityById(id);
        return a != null ? a.name() : "?";
    }

    private int reload(CommandContext<CommandSourceStack> ctx) {
        Patch.load();
        ctx.getSource().getSender().sendMessage(Component.text("patch.yml 을 다시 읽었습니다.", NamedTextColor.GREEN));
        return Command.SINGLE_SUCCESS;
    }

    private int showAll(CommandContext<CommandSourceStack> ctx) {
        CommandSender s = ctx.getSource().getSender();
        int id = IntegerArgumentType.getInteger(ctx, "번호");
        Collection<Patch.Val> vals = Patch.list(id);
        s.sendMessage(Component.text("[" + id + "] " + nameOf(id), NamedTextColor.GOLD));
        if (vals.isEmpty()) {
            s.sendMessage(Component.text("  아직 수치가 등록되지 않은 능력입니다.", NamedTextColor.GRAY));
            return Command.SINGLE_SUCCESS;
        }
        // 묶음별로 (처음 나온 순서), 묶음 안은 등록 순서
        Map<String, List<Patch.Val>> groups = new LinkedHashMap<>();
        for (Patch.Val v : vals) groups.computeIfAbsent(v.category, k -> new ArrayList<>()).add(v);
        for (Map.Entry<String, List<Patch.Val>> g : groups.entrySet()) {
            s.sendMessage(Component.text("• " + g.getKey(), NamedTextColor.AQUA));
            for (Patch.Val v : g.getValue()) s.sendMessage(line(v));
        }
        s.sendMessage(Component.text("  (줄을 누르면 명령어가 채워짐 · 노란색 = 바꾼 값)", NamedTextColor.DARK_GRAY));
        return Command.SINGLE_SUCCESS;
    }

    /** "  * cooldown : 20.0" — 마우스를 올리면 설명 · 기본값, 누르면 /rk-patch 번호 이름 채움 */
    private Component line(Patch.Val v) {
        Component c = Component.text("    * " + v.key + " : ", NamedTextColor.WHITE)
                .append(Component.text(v.showValue(), v.changed() ? NamedTextColor.YELLOW : NamedTextColor.GREEN));
        if (v.changed()) c = c.append(Component.text("  (기본 " + v.showDefault() + ")", NamedTextColor.GRAY));
        Component hover = Component.text(v.note, NamedTextColor.WHITE)
                .append(Component.newline())
                .append(Component.text("기본 " + v.showDefault() + (v.integer ? " (정수)" : "")
                        + (v.list ? " — " + v.len() + "개를 쉼표로" : ""), NamedTextColor.GRAY));
        return c.hoverEvent(HoverEvent.showText(hover))
                .clickEvent(ClickEvent.suggestCommand("/rk-patch " + v.ability + " " + v.key + " "));
    }

    private Patch.Val find(CommandContext<CommandSourceStack> ctx) {
        int id = IntegerArgumentType.getInteger(ctx, "번호");
        String key = StringArgumentType.getString(ctx, "이름").toLowerCase();
        Patch.Val v = Patch.get(id, key);
        if (v == null) {
            ctx.getSource().getSender().sendMessage(Component.text(
                    id + "번에 '" + key + "' 수치가 없습니다. /rk-patch " + id + " 로 목록을 보세요.", NamedTextColor.RED));
        }
        return v;
    }

    private int showOne(CommandContext<CommandSourceStack> ctx) {
        Patch.Val v = find(ctx);
        if (v == null) return 0;
        CommandSender s = ctx.getSource().getSender();
        s.sendMessage(Component.text("[" + v.ability + "] " + nameOf(v.ability) + " • " + v.category, NamedTextColor.GOLD));
        s.sendMessage(line(v));
        s.sendMessage(Component.text("    " + v.note, NamedTextColor.GRAY));
        return Command.SINGLE_SUCCESS;
    }

    private int set(CommandContext<CommandSourceStack> ctx) {
        Patch.Val v = find(ctx);
        if (v == null) return 0;
        CommandSender s = ctx.getSource().getSender();
        String raw = StringArgumentType.getString(ctx, "수치").trim();
        String before = v.showValue();
        if (raw.equalsIgnoreCase("reset")) {
            Patch.set(v, null);
        } else {
            // 목록은 "0.35, 0.7, 0.92" 처럼 쉼표 (또는 띄어쓰기) 로
            String[] parts = raw.split("[,\\s]+");
            if (parts.length != v.len()) {
                s.sendMessage(Component.text(v.key + " 는 숫자 " + v.len() + "개여야 합니다. (지금 " + v.showValue() + ")", NamedTextColor.RED));
                return 0;
            }
            double[] x = new double[parts.length];
            for (int n = 0; n < parts.length; n++) {
                try {
                    x[n] = Double.parseDouble(parts[n]);
                } catch (NumberFormatException e) {
                    s.sendMessage(Component.text("'" + parts[n] + "' 은 숫자가 아닙니다. (기본값으로 = reset)", NamedTextColor.RED));
                    return 0;
                }
                if (Double.isNaN(x[n]) || Double.isInfinite(x[n])) {
                    s.sendMessage(Component.text("쓸 수 없는 숫자입니다.", NamedTextColor.RED));
                    return 0;
                }
                if (v.integer && x[n] != Math.rint(x[n])) {
                    s.sendMessage(Component.text(v.key + " 는 정수만 됩니다. (" + Math.round(x[n]) + " 로 저장)", NamedTextColor.GRAY));
                }
            }
            Patch.set(v, x);
        }
        s.sendMessage(Component.text("[" + v.ability + "] " + nameOf(v.ability) + " • " + v.category + " • " + v.key + " : "
                        + before + " → ", NamedTextColor.YELLOW)
                .append(Component.text(v.showValue(), NamedTextColor.GREEN))
                .append(Component.text(v.changed() ? "  (다음 사용부터 적용)" : "  (기본값)", NamedTextColor.GRAY)));
        return Command.SINGLE_SUCCESS;
    }
}
