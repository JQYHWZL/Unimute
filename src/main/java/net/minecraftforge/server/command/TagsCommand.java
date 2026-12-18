package net.minecraftforge.server.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.class_124;
import net.minecraft.class_2168;
import net.minecraft.class_2170;
import net.minecraft.class_2172;
import net.minecraft.class_2232;
import net.minecraft.class_2378;
import net.minecraft.class_2558;
import net.minecraft.class_2561;
import net.minecraft.class_2564;
import net.minecraft.class_2568;
import net.minecraft.class_5250;
import net.minecraft.class_2583;
import net.minecraft.class_2960;
import net.minecraft.class_5321;
import net.minecraft.class_6862;
import net.minecraft.class_6880;
import net.minecraft.class_6885;
import net.minecraft.class_7079;

/**
 * {@code /forge tags}（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.server.command.TagsCommand}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c -s -v '…TagsCommand'} 逐条对照（dump 存
 * {@code ~/.capy/work/forge-shims/tags.txt} 与 {@code tags-v.txt}，后者带 BootstrapMethods，
 * 用来还原 lambda 与拼接常量）。
 *
 * <p><b>上游语义与实现范围</b>
 * <ul>
 *   <li>命令树照字节码：{@code literal("tags")} → {@code requires(hasPermission(2))}
 *       → {@code registry} 参数（{@code ResourceKeyArgument.argument(ROOT_REGISTRY_KEY)}，建议来自
 *       {@code registryAccess().registries()}）→ 三个子命令 {@code list [page]} /
 *       {@code get <tag> [page]} / {@code query <element> [page]}，{@code page} 一律 {@code integer(1)}，
 *       不带 page 时按 {@code 1} 处理（字节码里无参那两个 {@code executes} 直接传 1）。</li>
 *   <li>三个执行体的骨架照字节码：取 {@code registry} 键 → 取注册表（取不到抛 {@code UNKNOWN_REGISTRY}）
 *       → 按 {@code getTags()} / {@code getTag(tagKey)} / {@code getHolder(elementKey)} 取数据
 *       （取不到分别抛 {@code UNKNOWN_TAG} / {@code UNKNOWN_ELEMENT}）→ 发一行（{@code sendSuccess(…, false)}）→
 *       返回<b>总条数</b>（不是本页条数）。</li>
 *   <li>{@link #createMessage} 的结构照字节码：先把全部名字排序拼成剪贴板文本；{@code pages = (total-1)/8+1}；
 *       {@code page} 用 {@code Mth.clamp(page, 1, pages)} 收进范围；表头按 {@code countKey} 出总数，
 *       {@code total>0} 时给它挂「绿色 + 点击复制 + 悬停看 {copyKey}」的样式并追加一行 {@code page_info}；
 *       最后按页 {@code skip 8*(page-1)} / {@code limit 8} 逐行 {@code "\n -" + 名字}（用 {@code color} 上色）。</li>
 *   <li><b>一处化简</b>：上游 {@code lambda$listTags$14} 在 {@code getTags()} 之后连做两次 {@code map}，
 *       第一次是 {@code Named#unwrap()} → {@code Either.map(TagKey#location, Object#toString)}，
 *       第二次的目标在字节码里是一个纯恒等转发（输出与第一次相同）。这里只写一次 {@code map}，
 *       输出逐字符相同；少一次 {@code Stream} 遍历，不改变任何可见结果。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
class TagsCommand {

    private static final long PAGE_SIZE = 8L;

    private static final class_5321<class_2378<class_2378<?>>> ROOT_REGISTRY_KEY =
            class_5321.method_29180(new class_2960("root"));

    private static final DynamicCommandExceptionType UNKNOWN_REGISTRY = new DynamicCommandExceptionType(
            key -> class_2561.method_43469("commands.forge.tags.error.unknown_registry", key));

    private static final Dynamic2CommandExceptionType UNKNOWN_TAG = new Dynamic2CommandExceptionType(
            (tag, registry) -> class_2561.method_43469("commands.forge.tags.error.unknown_tag", tag, registry));

    private static final Dynamic2CommandExceptionType UNKNOWN_ELEMENT = new Dynamic2CommandExceptionType(
            (element, registry) ->
                    class_2561.method_43469("commands.forge.tags.error.unknown_element", element, registry));

    public static ArgumentBuilder<class_2168, ?> register() {
        return class_2170.method_9247("tags")
                .requires(source -> source.method_9259(2))
                .then(class_2170.method_9244("registry", class_7079.method_41224(ROOT_REGISTRY_KEY))
                        .suggests(TagsCommand::suggestRegistries)
                        .then(class_2170.method_9247("list")
                                .executes(ctx -> listTags(ctx, 1))
                                .then(class_2170.method_9244("page", IntegerArgumentType.integer(1))
                                        .executes(ctx -> listTags(ctx,
                                                IntegerArgumentType.getInteger(ctx, "page")))))
                        .then(class_2170.method_9247("get")
                                .then(class_2170.method_9244("tag", class_2232.method_9441())
                                        .suggests(suggestFromRegistry(TagsCommand::tagIds))
                                        .executes(ctx -> listTagElements(ctx, 1))
                                        .then(class_2170.method_9244("page", IntegerArgumentType.integer(1))
                                                .executes(ctx -> listTagElements(ctx,
                                                        IntegerArgumentType.getInteger(ctx, "page"))))))
                        .then(class_2170.method_9247("query")
                                .then(class_2170.method_9244("element", class_2232.method_9441())
                                        .suggests(suggestFromRegistry(registry -> registry.method_10235()))
                                        .executes(ctx -> queryElementTags(ctx, 1))
                                        .then(class_2170.method_9244("page", IntegerArgumentType.integer(1))
                                                .executes(ctx -> queryElementTags(ctx,
                                                        IntegerArgumentType.getInteger(ctx, "page")))))));
    }

    private static int listTags(CommandContext<class_2168> ctx, int page) throws CommandSyntaxException {
        class_5321<class_2378<?>> registryKey =
                TagsCommand.<class_2378<?>>getResourceKey(ctx, "registry", ROOT_REGISTRY_KEY).orElseThrow();
        class_2378<?> registry = registryOf(ctx, registryKey);
        long count = registry.method_40272().count();
        ctx.getSource().method_9226(() -> createMessage(
                        class_2561.method_43469("commands.forge.tags.registry_key",
                                class_2561.method_43470(registryKey.method_29177().toString())
                                        .method_27692(class_124.field_1065)),
                        "commands.forge.tags.tag_count", "commands.forge.tags.copy_tag_names",
                        count, page, class_124.field_1077, () -> allTagNames(registry)),
                false);
        return (int) count;
    }

    private static int listTagElements(CommandContext<class_2168> ctx, int page) throws CommandSyntaxException {
        class_5321<class_2378<?>> registryKey =
                TagsCommand.<class_2378<?>>getResourceKey(ctx, "registry", ROOT_REGISTRY_KEY).orElseThrow();
        class_2378<?> registry = registryOf(ctx, registryKey);
        class_2960 tagId = class_2232.method_9443(ctx, "tag");
        class_6862<?> tagKey = class_6862.method_40092(TagsCommand.cast(registryKey), tagId);
        class_6885.class_6888<?> tag = namedTag(registry, tagKey)
                .orElseThrow(() -> UNKNOWN_TAG.create(tagKey.comp_327(), registryKey.method_29177()));
        ctx.getSource().method_9226(() -> createMessage(
                        class_2561.method_43469("commands.forge.tags.tag_key",
                                class_2561.method_43470(tagKey.comp_326().method_29177().toString())
                                        .method_27692(class_124.field_1065),
                                class_2561.method_43470(tagKey.comp_327().toString())
                                        .method_27692(class_124.field_1077)),
                        "commands.forge.tags.element_count", "commands.forge.tags.copy_element_names",
                        tag.method_40247(), page, class_124.field_1054,
                        () -> allElementNames(tag)),
                false);
        return tag.method_40247();
    }

    private static int queryElementTags(CommandContext<class_2168> ctx, int page) throws CommandSyntaxException {
        class_5321<class_2378<?>> registryKey =
                TagsCommand.<class_2378<?>>getResourceKey(ctx, "registry", ROOT_REGISTRY_KEY).orElseThrow();
        class_2378<?> registry = registryOf(ctx, registryKey);
        class_2960 elementId = class_2232.method_9443(ctx, "element");
        class_5321<?> elementKey = class_5321.method_29179(TagsCommand.cast(registryKey), elementId);
        class_6880<?> holder = holderOf(registry, elementKey)
                .orElseThrow(() -> UNKNOWN_ELEMENT.create(elementId, registryKey.method_29177()));
        long count = holder.method_40228().count();
        ctx.getSource().method_9226(() -> createMessage(
                        class_2561.method_43469("commands.forge.tags.element",
                                class_2561.method_43470(registryKey.method_29177().toString())
                                        .method_27692(class_124.field_1065),
                                class_2561.method_43470(elementId.toString())
                                        .method_27692(class_124.field_1054)),
                        "commands.forge.tags.containing_tag_count", "commands.forge.tags.copy_tag_names",
                        count, page, class_124.field_1077, () -> tagsOf(holder)),
                false);
        return (int) count;
    }

    /** 上游在通配上直接调 {@code registry.getTag(tagKey)}；这里收窄成 raw 调用，避免通配捕获打架。 */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Optional<class_6885.class_6888<?>> namedTag(class_2378<?> registry, class_6862<?> tagKey) {
        return ((class_2378) registry).method_40266((class_6862) tagKey);
    }

    /** 同上，取某个元素在注册表里的 holder。 */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Optional<class_6880<?>> holderOf(class_2378<?> registry, class_5321<?> elementKey) {
        return ((class_2378) registry).method_40264((class_5321) elementKey);
    }

    private static class_2378<?> registryOf(CommandContext<class_2168> ctx, class_5321<class_2378<?>> key)
            throws CommandSyntaxException {
        return ctx.getSource().method_30497().method_33310(key)
                .orElseThrow(() -> UNKNOWN_REGISTRY.create(key.method_29177()));
    }

    /** 建议面用它：某注册表里所有 tag 的 id（上游 {@code lambda$register$6} 的那条链）。 */
    private static Iterable<class_2960> tagIds(class_2378<?> registry) {
        return registry.method_40273().map(class_6862::comp_327).toList();
    }

    private static Stream<String> allTagNames(class_2378<?> registry) {
        return registry.method_40273().map(tagKey -> tagKey.comp_327().toString());
    }

    private static Stream<String> allElementNames(class_6885.class_6888<?> tag) {
        return tag.method_40239()
                .map(holder -> holder.method_40229().map(
                        elementKey -> elementKey.method_29177().toString(), ValueNames::decoded));
    }

    private static Stream<String> tagsOf(class_6880<?> holder) {
        return holder.method_40228().map(tagKey -> tagKey.comp_327().toString());
    }

    /** 上游 {@code getTags()} 那条链里 {@code Either} 右侧的 {@code toString}（字节码是 {@code Object#toString}）。 */
    private static final class ValueNames {

        private ValueNames() {
        }

        static String decoded(Object value) {
            return String.valueOf(value);
        }
    }

    private static class_5250 createMessage(
            class_5250 header,
            String countKey,
            String copyKey,
            long total,
            long page,
            class_124 color,
            Supplier<Stream<String>> names) {
        String all = names.get().sorted().collect(Collectors.joining("\n"));
        long pages = (total - 1) / PAGE_SIZE + 1;
        long current = (long) net.minecraft.class_3532.method_15363((float) page, 1.0F, (float) pages);
        class_5250 message = class_2561.method_43469(countKey, total);
        if (total > 0) {
            message = class_2564.method_10885(message.method_27694((class_2583 style) -> style
                    .method_10977(class_124.field_1060)
                    .method_10958(new class_2558(class_2558.class_2559.field_21462, all))
                    .method_10949(new class_2568(class_2568.class_5247.field_24342,
                            class_2561.method_43471(copyKey)))));
            message = class_2561.method_43469("commands.forge.tags.page_info", message, current, pages);
        }
        class_5250 body = class_2561.method_43470("").method_10852(message);
        names.get().sorted()
                .skip(PAGE_SIZE * (current - 1))
                .limit(PAGE_SIZE)
                .map(class_2561::method_43470)
                .map(component -> component.method_27692(color))
                .map(component -> class_2561.method_43471("\n -").method_10852(component))
                .forEach(body::method_10852);
        return header.method_27693("\n").method_10852(body);
    }

    private static CompletableFuture<Suggestions> suggestRegistries(
            CommandContext<class_2168> ctx, SuggestionsBuilder builder) {
        ctx.getSource().method_30497().method_40311()
                .map(entry -> entry.comp_350())
                .map(key -> key.method_29177())
                .map(class_2960::toString)
                .forEach(builder::suggest);
        return builder.buildFuture();
    }

    private static SuggestionProvider<class_2168> suggestFromRegistry(
            Function<class_2378<?>, Iterable<class_2960>> keys) {
        return (ctx, builder) -> TagsCommand.<class_2378<?>>getResourceKey(ctx, "registry", ROOT_REGISTRY_KEY)
                .flatMap(key -> ctx.getSource().method_30497().method_33310(key)
                        .map(registry -> suggest(keys.apply(registry), builder)))
                .orElseGet(builder::buildFuture);
    }

    private static CompletableFuture<Suggestions> suggest(Iterable<class_2960> values,
            SuggestionsBuilder builder) {
        class_2172.method_9270(values, builder);
        return builder.buildFuture();
    }

    private static <T> Optional<class_5321<T>> getResourceKey(
            CommandContext<class_2168> ctx, String name, class_5321<class_2378<T>> registryKey) {
        class_5321<?> key = ctx.getArgument(name, class_5321.class);
        return TagsCommand.<class_5321<T>>cast(key).method_39752(registryKey);
    }

    @SuppressWarnings("unchecked")
    private static <O> O cast(Object value) {
        return (O) value;
    }
}
