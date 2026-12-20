package net.minecraftforge.server.command;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * 上游 Forge 47.4.28 的 {@code EnumArgument}：把「枚举名」做成一个 brigadier 参数类型。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是**类型引用**（模组注册命令参数）；形状按基线 MEMBER 行。
 *
 * <p><b>实现了</b>：上表全部——{@code enumArgument(Class)} 工厂、{@code parse}（按名字解析，
 * **大小写不敏感**，解析不了抛 brigadier 的 {@code CommandSyntaxException} 并列出可选值）、
 * {@code listSuggestions}（给出全部枚举名）与 {@code getExamples}。
 *
 * <p><b>没实现</b>：无。
 */
public class EnumArgument<T extends Enum<T>> implements ArgumentType<T> {

    private final Class<T> enumClass;

    private EnumArgument(Class<T> enumClass) {
        this.enumClass = enumClass;
    }

    public static <T extends Enum<T>> EnumArgument<T> enumArgument(Class<T> enumClass) {
        if (enumClass == null) {
            throw new IllegalArgumentException("枚举类不得为空：没有它就无法按名字解析");
        }
        return new EnumArgument<>(enumClass);
    }

    @Override
    public T parse(StringReader reader) throws CommandSyntaxException {
        String text = reader.readUnquotedString();
        for (T constant : enumClass.getEnumConstants()) {
            if (constant.name().equalsIgnoreCase(text)) {
                return constant;
            }
        }
        String message = "未知的 " + enumClass.getSimpleName() + " 取值：" + text
                + "（可选：" + String.join(", ", names()) + "）";
        throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(() -> message)
                .createWithContext(reader);
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        String remaining = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String name : names()) {
            if (name.toLowerCase(Locale.ROOT).startsWith(remaining)) {
                builder.suggest(name);
            }
        }
        return builder.buildFuture();
    }

    @Override
    public Collection<String> getExamples() {
        return List.of(names().toArray(new String[0]));
    }

    private Set<String> names() {
        Set<String> names = new LinkedHashSet<>();
        for (T constant : enumClass.getEnumConstants()) {
            names.add(constant.name());
        }
        return names;
    }
}
