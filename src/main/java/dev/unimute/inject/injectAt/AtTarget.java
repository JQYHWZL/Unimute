package dev.unimute.inject.injectAt;

import java.util.Optional;

/**
 * 解析后的 {@code at.target}：宿主调用所属的类、方法名与方法描述符，三段分开存。
 *
 * <p>形如 {@code Lcom/mojang/blaze3d/systems/RenderSystem;isOnRenderThread()Z} 的字面量被拆成
 * {@code owner = com/mojang/blaze3d/systems/RenderSystem}、{@code name = isOnRenderThread}、
 * {@code descriptor = ()Z}。不是 Minecraft 自己包里的类同样成立：目标过滤只看字面量，不按包名放行或拦截。
 *
 * <p>解析不抛异常：不合法的字面量返回空 {@link Optional}，由调用方落成
 * {@link TransformRejectionCode#AT_TARGET_MALFORMED}——这样"写错 target"和"代码抛异常"不会混成一条路径。
 * 描述符校验是手写的逐字符扫描，不借 {@code Type.getMethodType}：后者对畸形输入抛
 * {@link IllegalArgumentException}，在只读判定的位置抛异常会让失败失去拒绝码。
 */
public record AtTarget(String owner, String name, String descriptor) {

    public AtTarget {
        // owner 允许为空：refmap 的**键**有三种形态，其中 `"<init>"` 与 `"<init>()V"` 只给名字、不给 owner。
        // 空 owner 不是「随便写的名字」——它只由 {@link #parse} 为这两种形态产出；带 owner 的形态仍逐字校验。
        if (!owner.isEmpty() && !isInternalName(owner)) {
            throw new IllegalArgumentException("atTarget.owner 不是合法的内部类名: " + owner);
        }
        if (!isMemberName(name)) {
            throw new IllegalArgumentException("atTarget.name 不是合法的方法名: " + name);
        }
        // 描述符可以缺席，但只对 {@code <init>}/{@code <clinit>} 成立：构造器注入不需要描述符也成立
        // （refmap 的**键**就是裸 {@code <init>}，值才带描述符）。普通方法缺席描述符仍按非法拒——
        // 那是「不知道指的是哪条重载」，与「构造器只有一个名字」是两件事。
        // 字段落点写成 {@code name:desc}：描述符以 ':' 起头，校验的是字段类型描述符（不许 V）。
        if (descriptor.startsWith(":")) {
            if (!isFieldDescriptor(descriptor.substring(1))) {
                throw new IllegalArgumentException("atTarget.descriptor 不是合法的字段描述符: " + descriptor);
            }
        } else if (descriptor.isEmpty() ? !isSpecialMethodName(name) : !isMethodDescriptor(descriptor)) {
            throw new IllegalArgumentException("atTarget.descriptor 不是合法的方法描述符: " + descriptor);
        }
    }

    /** 这是字段落点吗（描述符形如 {@code :Lowner;…} / {@code :I}）。 */
    public boolean isField() {
        return descriptor.startsWith(":");
    }

    /**
     * 把 {@code at.target} 字面量解析成三段。
     *
     * @return 空表示字面量不是 {@code L<owner>;<name><methodDescriptor>} 形态
     */
    public static Optional<AtTarget> parse(String literal) {
        String text = literal == null ? "" : literal.trim();
        if (text.isEmpty()) {
            return Optional.empty();
        }
        // 形态④：{@code Lowner;name:desc} —— 字段落点。refmap 的字段条目与 @At(FIELD) 都是这一形态；
        // 引擎按字段键 {@code Lowner;name:desc} 匹配字节码，不认它就等于 FIELD 落点永远匹配不到。
        if (text.startsWith("L")) {
            int ownerEnd = text.indexOf(';');
            if (ownerEnd > 1) {
                String owner = text.substring(1, ownerEnd);
                String tail = text.substring(ownerEnd + 1);
                if (tail.indexOf('(') < 0) {
                    int colon = tail.indexOf(':');
                    if (colon > 0 && colon + 1 < tail.length()) {
                        String fieldName = tail.substring(0, colon);
                        String fieldDescriptor = tail.substring(colon + 1);
                        if (isInternalName(owner) && isMemberName(fieldName)
                                && isFieldDescriptor(fieldDescriptor)) {
                            return Optional.of(new AtTarget(owner, fieldName, ":" + fieldDescriptor));
                        }
                        return Optional.empty();
                    }
                }
            }
        }
        // 形态⑤：Mixin 旧写法 {@code owner.name(desc)ret}（Fabric API 的 INVOKE_ASSIGN 真语料：
        // {@code com/google/common/collect/Maps.newHashMap()Ljava/util/HashMap;}）。包分隔是 '/'，
        // 成员分隔是最后一个 '.'；不认它，这类落点在引擎里一处都匹配不上。
        if (!text.startsWith("L")) {
            int parenthesis = text.indexOf('(');
            if (parenthesis > 0) {
                int dot = text.lastIndexOf('.', parenthesis - 1);
                if (dot > 0 && text.substring(0, dot).indexOf('/') >= 0) {
                    String owner = text.substring(0, dot);
                    String name = text.substring(dot + 1, parenthesis);
                    String descriptor = text.substring(parenthesis);
                    if (isInternalName(owner) && isMemberName(name) && isMethodDescriptor(descriptor)) {
                        return Optional.of(new AtTarget(owner, name, descriptor));
                    }
                    return Optional.empty();
                }
            }
        }
        // 三种形态都合法（refmap 的键与值各是其中两种）：
        //   ① {@code "<init>"}                   —— 特殊名，无 owner、无描述符；
        //   ② {@code "<init>()V"}                —— 特殊名 + 描述符，无 owner；
        //   ③ {@code "L…;<init>(…)V"}            —— owner + 特殊名 + 描述符。
        // 判据按形态解析（可选 {@code L…;} 前缀 + 名字 + 可选描述符），**不给 {@code <init>} 开白名单**：
        // 普通名字仍然要求描述符，特殊名才允许缺席——那是 JVM 的规则，不是我们的特例。
        String owner = "";
        String tail = text;
        if (text.startsWith("L")) {
            int ownerEnd = text.indexOf(';');
            if (ownerEnd <= 1) {
                return Optional.empty();
            }
            owner = text.substring(1, ownerEnd);
            tail = text.substring(ownerEnd + 1);
        }
        int parenthesis = tail.indexOf('(');
        String name = parenthesis < 0 ? tail : tail.substring(0, parenthesis);
        String descriptor = parenthesis < 0 ? "" : tail.substring(parenthesis);
        if (!isMemberName(name)) {
            return Optional.empty();
        }
        if (descriptor.isEmpty() ? !isSpecialMethodName(name) : !isMethodDescriptor(descriptor)) {
            return Optional.empty();
        }
        if (!owner.isEmpty() && !isInternalName(owner)) {
            return Optional.empty();
        }
        if (owner.isEmpty() && !isSpecialMethodName(name)) {
            // 无 owner 的形态只对特殊方法名成立（refmap 的两种键）。`tick()V` 这种是选择器，不是目标。
            return Optional.empty();
        }
        return Optional.of(new AtTarget(owner, name, descriptor));
    }

    /** 还原成 {@code at.target} 原文形态，用于拒绝理由与测试断言。 */
    public String describe() {
        return owner.isEmpty() ? name + descriptor : "L" + owner + ";" + name + descriptor;
    }

    /** {@code <init>}/{@code <clinit>}：JVM 里唯二的特殊方法名，可以不带描述符。 */
    private static boolean isSpecialMethodName(String text) {
        return "<init>".equals(text) || "<clinit>".equals(text);
    }

    private static boolean isInternalName(String text) {
        return text != null && !text.isEmpty() && internalNameCharacters(text);
    }

    private static boolean internalNameCharacters(String text) {
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (!Character.isJavaIdentifierPart(character) && character != '/') {
                return false;
            }
        }
        return true;
    }

    private static boolean isMemberName(String text) {
        return text != null && !text.isEmpty() && memberNameCharacters(text);
    }

    private static boolean memberNameCharacters(String text) {
        if (text.indexOf('<') >= 0 || text.indexOf('>') >= 0) {
            // JVMS 4.2.2：方法名里除 `<init>` / `<clinit>` 之外不许出现 `<` `>`。
            // 原来这一族只在「不是标识符字符」那一支里被放过，于是 `<init>x` 也能过。
            return isSpecialMethodName(text);
        }
        boolean identifier = false;
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (Character.isJavaIdentifierPart(character)) {
                identifier = true;
            } else if (character != '<' && character != '>') {
                return false;
            }
        }
        return identifier;
    }

    /** 字段类型描述符：单个类型、不许 void、必须整段吃完（`:Z` 传进来的是 `Z`）。 */
    private static boolean isFieldDescriptor(String text) {
        boolean absentOrVoid = text == null || text.isEmpty() || text.charAt(0) == 'V';
        return !absentOrVoid && endOfType(text, 0, text.length(), false) == text.length();
    }

    private static boolean isMethodDescriptor(String text) {
        boolean opened = text != null && text.startsWith("(");
        int close = opened ? text.indexOf(')') : -1;
        if (!opened || close < 0) {
            return false;
        }
        int cursor = 1;
        while (cursor < close) {
            cursor = endOfType(text, cursor, close, false);
            if (cursor < 0) {
                return false;
            }
        }
        if (cursor != close) {
            return false;
        }
        return endOfType(text, close + 1, text.length(), true) == text.length();
    }

    /** 从 {@code start} 读一个类型描述符，返回它之后的下标；不合法返回 {@code -1}。 */
    private static int endOfType(String text, int start, int limit, boolean allowVoid) {
        if (start >= limit) {
            return -1;
        }
        char kind = text.charAt(start);
        if (kind == 'V') {
            return allowVoid && start + 1 == limit ? start + 1 : -1;
        }
        if (kind == 'Z' || kind == 'B' || kind == 'C' || kind == 'S'
                || kind == 'I' || kind == 'J' || kind == 'F' || kind == 'D') {
            return start + 1;
        }
        if (kind == '[') {
            return endOfType(text, start + 1, limit, false);
        }
        if (kind == 'L') {
            int nameStart = start + 1;
            int end = text.indexOf(';', nameStart);
            if (end < 0 || end >= limit) {
                return -1;
            }
            return isInternalName(text.substring(nameStart, end)) ? end + 1 : -1;
        }
        return -1;
    }
}
