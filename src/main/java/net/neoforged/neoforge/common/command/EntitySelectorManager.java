package net.neoforged.neoforge.common.command;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Arrays;
import java.util.HashMap;

/**
 * NeoForge 1.21.1 的 {@code EntitySelectorManager}：模组自定义实体选择器 token（{@code @<token>}）的登记表。
 *
 * <p>与上游一字不差：{@link #register} 校验 token（非空、不与原版 {@code p/a/r/s/e} 撞车、只含 unquoted 合法字符），
 * {@link #parseSelector} 在解析器里读 token 并交给注册的 {@link IEntitySelectorType#build}，
 * {@link #fillSelectorSuggestions} 给补全加上 {@code @<token>} 与提示。
 */
public final class EntitySelectorManager {

    private static final HashMap<String, IEntitySelectorType> REGISTRY = new HashMap<>();

    private EntitySelectorManager() {
    }

    public static void register(String token, IEntitySelectorType type) {
        if (token.isEmpty()) {
            throw new IllegalArgumentException("Token must not be empty");
        }
        if (Arrays.asList("p", "a", "r", "s", "e").contains(token)) {
            throw new IllegalArgumentException("Token clashes with vanilla @" + token);
        }
        for (char c : token.toCharArray()) {
            if (!StringReader.isAllowedInUnquotedString(c)) {
                throw new IllegalArgumentException("Token must only contain allowed characters");
            }
        }
        REGISTRY.put(token, type);
    }

    public static net.minecraft.class_2300 parseSelector(net.minecraft.class_2303 parser) throws CommandSyntaxException {
        if (parser.method_9835().canRead()) {
            int i = parser.method_9835().getCursor();
            String token = parser.method_9835().readUnquotedString();
            IEntitySelectorType type = REGISTRY.get(token);
            if (type != null) {
                return type.build(parser);
            }
            parser.method_9835().setCursor(i);
        }
        return null;
    }

    public static void fillSelectorSuggestions(SuggestionsBuilder suggestionBuilder) {
        REGISTRY.forEach((token, type) -> suggestionBuilder.suggest("@" + token, type.getSuggestionTooltip()));
    }
}
