package net.minecraftforge.server.command;

import com.google.common.collect.Maps;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.class_1297;
import net.minecraft.class_1923;
import net.minecraft.class_1937;
import net.minecraft.class_2168;
import net.minecraft.class_2170;
import net.minecraft.class_2172;
import net.minecraft.class_2181;
import net.minecraft.class_2561;
import net.minecraft.class_2960;
import net.minecraft.class_3218;
import net.minecraft.class_5321;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.commons.lang3.tuple.MutablePair;
import org.apache.commons.lang3.tuple.Pair;

/**
 * {@code /forge entity}（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.server.command.EntityCommand}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c -s '…EntityCommand'} 与
 * {@code '…EntityCommand$EntityListCommand'} 逐条对照（dump 存
 * {@code ~/.capy/work/forge-shims/cmd-sigs.txt} 与 {@code entity-list.txt}）。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>{@link #register()} 只有一条语句，照字节码的字面顺序：
 *       {@code literal("entity").then(EntityListCommand.register())}，没有 {@code requires}、没有 {@code executes}。</li>
 *   <li>子命令 {@link EntityListCommand} 的命令树照字节码：{@code literal("list")}
 *       → {@code requires(hasPermission(2))} → {@code argument("filter", string()).suggests(...)}
 *       → 子分支 {@code argument("dim", DimensionArgument.dimension()).executes(...)}，再回落两级 {@code executes}。</li>
 *   <li>过滤串的换算照字节码：先把 {@code ?} 换成 {@code .?}、再把 {@code *} 换成 {@code .*?}，
 *       然后用 {@code String.matches} 拿实体类型 id 的 {@code toString()} 去试；命中集合为空即
 *       {@code INVALID_FILTER}（{@code commands.forge.entity.list.invalid}）。</li>
 *   <li>维度查不到（{@code MinecraftServer#getLevel} 返回 null）即 {@code INVALID_DIMENSION}
 *       （{@code commands.forge.entity.list.invalidworld}，把维度键当参数）。</li>
 *   <li>聚合照字节码：每个实体按「实体类型 id → (总数, 区块 → 条数)」累加；
 *       恰好命中一个类型时走单类型分支（表头 {@code single.header} 带「类型 id、总数」，随后按区块发最多
 *       <b>10</b> 行，每行 {@code <条数>: <区块 x>, <区块 z>}，返回<b>全部区块数</b>而不是发出的行数）；
 *       否则走多类型分支（只保留命中集合里的类型，按总数降序、同数按 id 升序，表头 {@code multiple.header}
 *       带总数，随后每类型一行 {@code <条数>: <类型 id>}，返回行数）。</li>
 *   <li>两处比较器的次序照字节码：先比「条数是否相等」，相等才按名字升序，否则按条数<b>降序</b>。</li>
 *   <li><b>一处用访问器而非字段</b>：上游字节码直接读写 {@code MutablePair.left/right}，本类改用
 *       {@code setLeft/getLeft/getRight}——语义相同，只是不需要依赖那个字段的可见性。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
class EntityCommand {

    static ArgumentBuilder<class_2168, ?> register() {
        return class_2170.method_9247("entity").then(EntityListCommand.register());
    }

    private EntityCommand() {
    }

    static class EntityListCommand {

        private static final SimpleCommandExceptionType INVALID_FILTER = new SimpleCommandExceptionType(
                class_2561.method_43471("commands.forge.entity.list.invalid"));

        private static final DynamicCommandExceptionType INVALID_DIMENSION = new DynamicCommandExceptionType(
                key -> class_2561.method_43469("commands.forge.entity.list.invalidworld", key));

        private static final SimpleCommandExceptionType NO_ENTITIES = new SimpleCommandExceptionType(
                class_2561.method_43471("commands.forge.entity.list.none"));

        private EntityListCommand() {
        }

        static ArgumentBuilder<class_2168, ?> register() {
            return class_2170.method_9247("list")
                    .requires(source -> source.method_9259(2))
                    .then(class_2170.method_9244("filter", StringArgumentType.string())
                            .suggests(EntityListCommand::suggestFilters)
                            .then(class_2170.method_9244("dim", class_2181.method_9288())
                                    .executes(ctx -> execute(
                                            ctx.getSource(),
                                            StringArgumentType.getString(ctx, "filter"),
                                            class_2181.method_9289(ctx, "dim").method_27983())))
                            .executes(ctx -> execute(
                                    ctx.getSource(),
                                    StringArgumentType.getString(ctx, "filter"),
                                    ctx.getSource().method_9225().method_27983())))
                    .executes(ctx -> execute(
                            ctx.getSource(), "*", ctx.getSource().method_9225().method_27983()));
        }

        private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions>
                suggestFilters(com.mojang.brigadier.context.CommandContext<class_2168> ctx,
                        com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
            return class_2172.method_9264(ForgeRegistries.ENTITY_TYPES.getKeys().stream()
                    .map(class_2960::toString)
                    .map(StringArgumentType::escapeIfRequired), builder);
        }

        private static int execute(class_2168 source, String filter, class_5321<class_1937> dimensionKey)
                throws CommandSyntaxException {
            String pattern = filter.replace("?", ".?").replace("*", ".*?");
            Set<class_2960> matched = ForgeRegistries.ENTITY_TYPES.getKeys().stream()
                    .filter(key -> key.toString().matches(pattern))
                    .collect(Collectors.toSet());
            if (matched.isEmpty()) {
                throw INVALID_FILTER.create();
            }
            class_3218 level = source.method_9211().method_3847(dimensionKey);
            if (level == null) {
                throw INVALID_DIMENSION.create(dimensionKey);
            }
            Map<class_2960, MutablePair<Integer, Map<class_1923, Integer>>> counts = Maps.newHashMap();
            level.method_31592().method_31803().forEach(entity -> accumulate(counts, entity));
            if (matched.size() == 1) {
                class_2960 only = matched.iterator().next();
                Pair<Integer, Map<class_1923, Integer>> found = counts.get(only);
                if (found == null) {
                    throw NO_ENTITIES.create();
                }
                source.method_9226(() -> class_2561.method_43469(
                        "commands.forge.entity.list.single.header", only, found.getLeft()), false);
                List<Map.Entry<class_1923, Integer>> chunks = new ArrayList<>();
                chunks.addAll(found.getRight().entrySet());
                chunks.sort(EntityListCommand::compareChunks);
                long remaining = 10L;
                for (Map.Entry<class_1923, Integer> entry : chunks) {
                    if (remaining-- == 0) {
                        break;
                    }
                    source.method_9226(() -> class_2561.method_43470(
                            String.valueOf(entry.getValue()) + ": "
                                    + entry.getKey().field_9181 + ", " + entry.getKey().field_9180), false);
                }
                return chunks.size();
            }
            List<Pair<class_2960, Integer>> shown = new ArrayList<>();
            counts.forEach((key, pair) -> {
                if (matched.contains(key)) {
                    shown.add(Pair.of(key, pair.getLeft()));
                }
            });
            shown.sort(EntityListCommand::compareTypes);
            if (shown.isEmpty()) {
                throw NO_ENTITIES.create();
            }
            int total = shown.stream().mapToInt(Pair::getRight).sum();
            source.method_9226(() -> class_2561.method_43469(
                    "commands.forge.entity.list.multiple.header", total), false);
            shown.forEach(pair -> source.method_9226(() -> class_2561.method_43470(
                    String.valueOf(pair.getValue()) + ": " + pair.getKey()), false));
            return shown.size();
        }

        private static void accumulate(Map<class_2960, MutablePair<Integer, Map<class_1923, Integer>>> counts,
                class_1297 entity) {
            MutablePair<Integer, Map<class_1923, Integer>> pair = counts.computeIfAbsent(
                    ForgeRegistries.ENTITY_TYPES.getKey(entity.method_5864()),
                    key -> MutablePair.of(0, Maps.newHashMap()));
            class_1923 pos = new class_1923(entity.method_24515());
            pair.setLeft(pair.getLeft() + 1);
            pair.getRight().put(pos, pair.getRight().getOrDefault(pos, 0) + 1);
        }

        private static int compareChunks(Map.Entry<class_1923, Integer> left,
                Map.Entry<class_1923, Integer> right) {
            if (Objects.equals(left.getValue(), right.getValue())) {
                return left.getKey().toString().compareTo(right.getKey().toString());
            }
            return right.getValue() - left.getValue();
        }

        private static int compareTypes(Pair<class_2960, Integer> left, Pair<class_2960, Integer> right) {
            if (Objects.equals(left.getRight(), right.getRight())) {
                return left.getKey().toString().compareTo(right.getKey().toString());
            }
            return right.getRight() - left.getRight();
        }
    }
}
