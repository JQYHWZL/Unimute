package net.neoforged.neoforge.common.util;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * NeoForge 1.21.1 的 {@code InsertingContents}（{@code net/neoforged/neoforge/common/util/InsertingContents.java`}）：
 * 翻译文本参数插入时的重入保护栈。
 *
 * <p>已实现：{@link #pushTranslation}（同一 {@code TranslatableContents} 已经在栈里就返回 {@code false}，
 * 防止循环展开；否则入栈并返回 {@code true}）与 {@link #popTranslation}（出栈）。
 * 1.21.1 的 {@code ComponentContents} 接入（{@code visit} 等）在 1.20.1 没有对应点，未移植。
 */
public final class InsertingContents {

    private static final ThreadLocal<Deque<net.minecraft.class_2588>> TRANSLATION_STACK =
            ThreadLocal.withInitial(ArrayDeque::new);

    private InsertingContents() {
    }

    public static boolean pushTranslation(net.minecraft.class_2588 contents) {
        for (net.minecraft.class_2588 other : TRANSLATION_STACK.get()) {
            if (contents == other) {
                return false;
            }
        }
        TRANSLATION_STACK.get().push(contents);
        return true;
    }

    public static void popTranslation() {
        TRANSLATION_STACK.get().pop();
    }
}
