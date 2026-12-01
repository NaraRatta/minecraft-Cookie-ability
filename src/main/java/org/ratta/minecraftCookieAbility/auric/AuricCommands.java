package org.ratta.minecraftCookieAbility.auric;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Auric 관리 명령어 (2026-11-17, 권한 cookieability.admin = 기본 OP)
 *
 * /wepon-give <시리즈> <종류>               내게 그 아이템 하나 (예 : /wepon-give resin sword, /wepon-give 수지 검)
 *                                           종류 = 검 · 도끼 · 곡괭이 · 삽 · 괭이 · 창 · 활 · 석궁 · 장검 · 투구 · 흉갑 · 레깅스 · 부츠 · 주괴
 *                                           달 시리즈만 : 편지 (세계밖에서 떨어진 찢어진 편지) · 운석
 * /wepon-give inventory (인벤토리)         auric 아이템 전부를 54칸 창으로 (페이지, 클릭 = 1개 · Shift = 한 묶음)
 * /wepon-cancel <대상>                      auric 제작법을 전부 회수 (처음 상태)
 * /wepon-cancel <대상> <시리즈> <종류>       그 제작법만 회수 (주괴는 두 배치 모두)
 * 시리즈 · 종류는 영어 (resin, sword) 와 한국어 (수지, 검) 둘 다 받음
 */
public final class AuricCommands {

    public static final String PERMISSION = "cookieability.admin";

    private static final Map<String, String> SERIES = new LinkedHashMap<>();
    private static final Map<String, String> KINDS = new LinkedHashMap<>();

    static {
        String[][] s = {{"star", "별"}, {"amethyst", "자수정"}, {"echo", "메아리"}, {"resin", "수지"}, {"tear", "눈물바랜"},
                {"frost", "프로스트"}, {"prismarine", "프리즈머린"}, {"jade", "비취"}, {"magma", "마그마"},
                {"cherry", "체리"}, {"berry", "열매"}, {"moon", "달"},
                {"slime", "슬라임"}, {"honey", "꿀"}, {"wheat", "밀"}, {"carrot", "당근"}, {"quartz", "석영"}, {"lapis", "청금석"}};
        for (String[] p : s) {
            SERIES.put(p[0], p[0]);
            SERIES.put(p[1], p[0]);
        }
        String[][] k = {{"sword", "검"}, {"axe", "도끼"}, {"pickaxe", "곡괭이"}, {"shovel", "삽"}, {"hoe", "괭이"},
                {"spear", "창"}, {"bow", "활"}, {"crossbow", "석궁"}, {"greatsword", "장검"}, {"darksword", "어두운검"}, {"lightsword", "빛의검"}, {"helmet", "투구"},
                {"chestplate", "흉갑"}, {"leggings", "레깅스"}, {"boots", "부츠"}, {"ingot", "주괴"},
                {"letter", "편지"}, {"meteor", "운석"}};
        for (String[] p : k) {
            KINDS.put(p[0], p[0]);
            KINDS.put(p[1], p[0]);
        }
        KINDS.put("낫", "hoe");
        KINDS.put("대검", "greatsword");          // 예전 이름 (2026-12-01 시리즈 대검도 장검으로)
    }

    private AuricCommands() {
    }

    /** 시리즈 · 종류 → 아이템 · 레시피 이름 (없는 조합이면 null) */
    static String itemName(String series, String kind) {
        String s = SERIES.get(series), k = KINDS.get(kind);
        if (s == null || k == null) return null;
        switch (k) {
            case "letter":
                return "moon".equals(s) ? "torn_letter" : null;
            case "meteor":
                return "moon".equals(s) ? "meteor" : null;
            case "ingot":
                if ("amethyst".equals(s)) return "enchanted_amethyst_ingot";
                if ("echo".equals(s)) return "echo_shard_ingot";
                return s + "_ingot";
            default:
                return s + "_" + k;
        }
    }

    /*
     * 2026-11-17 : word() 인자는 영어 · 숫자 · _-.+ 만 받아서 한글 (수지 검) 이 파싱 단계에서 막혔음
     * → "<시리즈> <종류>" 를 greedyString 하나로 받고 공백으로 나눔 (한글 OK). 자동완성은 아래 ARG_SUGGEST.
     */
    private static final String ARG = "시리즈_종류";

    private static final SuggestionProvider<CommandSourceStack> ARG_SUGGEST = (c, b) -> {
        String rem = b.getRemainingLowerCase();
        int sp = rem.indexOf(' ');
        if (sp < 0) {
            for (String key : SERIES.keySet()) if (key.startsWith(rem)) b.suggest(key);
        } else {
            String head = b.getRemaining().substring(0, sp + 1), tail = rem.substring(sp + 1).trim();
            for (String key : KINDS.keySet()) if (key.startsWith(tail)) b.suggest(head + key);
        }
        return b.buildFuture();
    };

    /** "수지 검" → 아이템 이름 (형식이 틀리면 null) */
    private static String parse(CommandContext<CommandSourceStack> ctx) {
        String[] parts = StringArgumentType.getString(ctx, ARG).trim().toLowerCase().split("\\s+");
        return parts.length == 2 ? itemName(parts[0], parts[1]) : null;
    }

    public static LiteralCommandNode<CommandSourceStack> give() {
        return Commands.literal("wepon-give")
                .requires(src -> src.getSender().hasPermission(PERMISSION))
                .then(Commands.literal("inventory").executes(AuricCommands::doBrowse))
                .then(Commands.literal("인벤토리").executes(AuricCommands::doBrowse))
                .then(Commands.argument(ARG, StringArgumentType.greedyString()).suggests(ARG_SUGGEST)
                        .executes(AuricCommands::doGive))
                .build();
    }

    /** /wepon-give inventory : auric 아이템 전부를 페이지 창으로 (2026-12-01) */
    private static int doBrowse(CommandContext<CommandSourceStack> ctx) {
        if (!(ctx.getSource().getExecutor() instanceof Player p)) {
            ctx.getSource().getSender().sendMessage(Component.text("플레이어만 열 수 있습니다.", NamedTextColor.RED));
            return 0;
        }
        AuricBrowser.open(p);
        return Command.SINGLE_SUCCESS;
    }

    private static int doGive(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!(ctx.getSource().getExecutor() instanceof Player p)) {
            sender.sendMessage(Component.text("플레이어만 받을 수 있습니다.", NamedTextColor.RED));
            return 0;
        }
        String name = parse(ctx);
        ItemStack it = name == null ? null : AuricRecipes.item(name);
        if (it == null) {
            sender.sendMessage(Component.text("그런 아이템이 없습니다. (편지 · 운석은 달 시리즈)", NamedTextColor.RED));
            return 0;
        }
        for (ItemStack left : p.getInventory().addItem(it).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
        sender.sendMessage(Component.text(name + " 을(를) 받았습니다.", NamedTextColor.GREEN));
        return Command.SINGLE_SUCCESS;
    }

    public static LiteralCommandNode<CommandSourceStack> cancel() {
        return Commands.literal("wepon-cancel")
                .requires(src -> src.getSender().hasPermission(PERMISSION))
                .then(Commands.argument("대상", ArgumentTypes.players())
                        .executes(c -> doCancel(c, false, null))
                        .then(Commands.argument(ARG, StringArgumentType.greedyString()).suggests(ARG_SUGGEST)
                                .executes(c -> doCancel(c, true, parse(c)))))
                .build();
    }

    private static int doCancel(CommandContext<CommandSourceStack> ctx, boolean one, String name) throws CommandSyntaxException {
        CommandSender sender = ctx.getSource().getSender();
        List<Player> targets = ctx.getArgument("대상", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
        List<NamespacedKey> keys;
        if (one) {
            keys = name == null ? new ArrayList<>() : AuricRecipes.recipeKeys(name);
            if (keys.isEmpty()) {
                sender.sendMessage(Component.text("그런 제작법이 없습니다.", NamedTextColor.RED));
                return 0;
            }
        } else {
            keys = AuricRecipes.allKeys();
        }
        for (Player t : targets) t.undiscoverRecipes(keys);
        String who = targets.size() == 1 ? targets.get(0).getName() : targets.size() + "명";
        sender.sendMessage(Component.text(who + " 의 제작법 " + keys.size() + "개를 회수했습니다.", NamedTextColor.YELLOW));
        return Command.SINGLE_SUCCESS;
    }
}
