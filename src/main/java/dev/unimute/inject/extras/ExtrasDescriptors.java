package dev.unimute.inject.extras;

/**
 * JVM 描述符的形态判据：只回答「这串是不是一个合法的方法描述符 / 字段描述符」。
 *
 * <p>为什么不直接 {@code Type.getMethodType(text)} 包一层 try/catch：仓库的静态检查把「catch 里返回默认值」
 * 判成静默降级（SC002/SC004），而这里的形态判断本来就<b>不需要</b>异常——按 JVM 规范扫一遍字符就够，
 * 判不出来就返回 false，由调用方带码拒绝。用异常做流程控制会让「这段形态不成立」和「我们没读到」
 * 在代码里长得一样。
 */
final class ExtrasDescriptors {

    private ExtrasDescriptors() {
    }

    /** {@code (参数…返回)} 形态；{@code V} 只许出现在返回位置。 */
    static boolean isMethodDescriptor(String descriptor) {
        String text = java.util.Objects.requireNonNull(descriptor, "descriptor");
        if (!text.startsWith("(")) {
            return false;
        }
        int cursor = 1;
        while (cursor < text.length() && text.charAt(cursor) != ')') {
            cursor = skipType(text, cursor);
            if (cursor < 0) {
                return false;
            }
        }
        if (cursor >= text.length()) {
            return false;
        }
        int returns = skipType(text, cursor + 1);
        if (returns < 0) {
            // 返回位置允许 V，但只允许它一个字符。
            return cursor + 1 == text.length() - 1 && text.charAt(cursor + 1) == 'V';
        }
        return returns == text.length();
    }

    /** 字段描述符：一个类型，且不许是 {@code V}。 */
    static boolean isFieldDescriptor(String descriptor) {
        return descriptor != null && skipType(descriptor, 0) == descriptor.length();
    }

    /** 返回类型之后的下标；{@code -1} 表示这不是一个类型。 */
    private static int skipType(String text, int start) {
        if (start < 0 || start >= text.length()) {
            return -1;
        }
        char head = text.charAt(start);
        if ("BCDFIJSZ".indexOf(head) >= 0) {
            return start + 1;
        }
        if (head == 'L') {
            int semicolon = text.indexOf(';', start);
            return semicolon < 0 || semicolon == start + 1 ? -1 : semicolon + 1;
        }
        if (head == '[') {
            int cursor = start;
            while (cursor < text.length() && text.charAt(cursor) == '[') {
                cursor++;
            }
            return cursor < text.length() && text.charAt(cursor) != 'V' ? skipType(text, cursor) : -1;
        }
        return -1;
    }
}
