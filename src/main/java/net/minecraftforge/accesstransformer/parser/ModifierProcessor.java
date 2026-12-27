package net.minecraftforge.accesstransformer.parser;

import java.util.Locale;
import net.minecraftforge.accesstransformer.AccessTransformer;

/**
 * 上游 Forge 47.4.28 的 {@code ModifierProcessor}：把 AT 文件里的访问级词（{@code public+f} 这类）
 * 拆成 {@code Modifier} 与 {@code FinalState} 两档。
 */
public final class ModifierProcessor {

    private ModifierProcessor() {
    }

    public static AccessTransformer.Modifier modifier(String modifierString) {
        String modifier = modifierString.toUpperCase(Locale.ROOT);
        String ending = modifier.substring(modifier.length() - 2);
        if ("+F".equals(ending) || "-F".equals(ending)) {
            return AccessTransformer.Modifier.valueOf(modifier.substring(0, modifier.length() - 2));
        }
        return AccessTransformer.Modifier.valueOf(modifier);
    }

    public static AccessTransformer.FinalState finalState(String modifierString) {
        String modifier = modifierString.toUpperCase(Locale.ROOT);
        String ending = modifier.substring(modifier.length() - 2);
        if ("+F".equals(ending)) {
            return AccessTransformer.FinalState.MAKEFINAL;
        }
        if ("-F".equals(ending)) {
            return AccessTransformer.FinalState.REMOVEFINAL;
        }
        return AccessTransformer.FinalState.LEAVE;
    }
}
