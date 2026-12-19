package dev.unimute.preflight.host;

import dev.unimute.ir.UmIr;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * {@code accessWideners} 的宿主侧视图：把 UMIR 里逐条的访问放宽声明，变成「这个类/成员被放宽了没有」。
 *
 * <h2>为什么需要一层视图</h2>
 *
 * <p>IR 里的目标是**模组声明的写法**（多半是 mojmap 或 intermediary 名），而访问裁决发生在宿主命名空间的
 * 字节码事实上。直接拿两边字符串比，命中与否取决于巧合。所以这里把目标归一到宿主命名空间再比对。
 *
 * <h2>成员按名字匹配，不带描述符</h2>
 *
 * <p>放宽的语义按**名字**：一个名字命中多个重载时放宽的是**全部**重载——这与 Fabric 的行为一致，
 * 不是我们的宽松；要收紧就必须改文件格式，而那不是我们定义的格式。
 *
 * <p>但**目标文本里带描述符**：AW 文件的成员行有第四、五段（{@code field/method <owner> <name> <descriptor>}），
 * 转换器把两段直接接到 {@code #} 后面。所以这里记录前必须把描述符切掉（{@link #memberNameOf}）——
 * 不切的话记录的是整串、问的是裸名，这条判据**永远命中不了**，而它看起来完全正常。
 *
 * <h2>两条不做的</h2>
 *
 * <ol>
 *   <li><b>不推断</b>：类级 {@code accessible} 不等于它的成员都 accessible（Fabric 语义如此），
 *       所以成员放宽必须有成员条目，缺就是缺。</li>
 *   <li><b>不兜底</b>：查不到就返回 false，由调用方给出「未放宽」的裁决与证据，而不是在这里放行。</li>
 * </ol>
 */
public final class AccessWidenerView {

    private static final String METHOD_PREFIX = "M|";
    private static final String FIELD_PREFIX = "F|";

    private final Set<String> classesByModifier = new TreeSet<>();
    private final Set<String> membersByModifier = new TreeSet<>();
    /**
     * 把宿主命名空间里的类名换到条目记的另一个命名空间；没有投影时是恒等。
     *
     * <p>用恒等函数而不是 {@code null} 判断：这样查询路径里没有「因为没配投影所以提前返回」的分支，
     * 也就没有一条看起来像静默降级的空返回——恒等本身就是正确语义（两边同名）。
     */
    private final java.util.function.UnaryOperator<String> ownerAlias;

    private AccessWidenerView(java.util.function.UnaryOperator<String> ownerAlias) {
        this.ownerAlias = ownerAlias;
    }

    /** 空视图：任何访问都不被放宽。等价于「这个模组没有 access widener」。 */
    public static AccessWidenerView empty() {
        return new AccessWidenerView(owner -> owner);
    }

    public static AccessWidenerView of(List<UmIr.AccessWidener> wideners) {
        return of(wideners, null, null);
    }

    /**
     * 建视图，并可选地把目标归一到宿主命名空间。
     *
     * @param projection      为 null 表示目标已经是宿主命名空间的名字，不做投影
     * @param targetNamespace 要投影到的命名空间（通常是宿主索引的命名空间）
     */
    public static AccessWidenerView of(
            List<UmIr.AccessWidener> wideners, HostMemberProjection projection, String targetNamespace) {
        Objects.requireNonNull(wideners, "accessWideners 不得为空（没有就传空列表）");
        if (projection == null ^ targetNamespace == null) {
            throw new IllegalArgumentException("投影与目标命名空间必须同时给或同时不给");
        }
        java.util.function.UnaryOperator<String> alias = projection == null
                ? owner -> owner
                : owner -> normalize(projection.projectClassTo(
                        targetNamespace.equals(projection.mojmapNamespace())
                                ? projection.intermediaryNamespace()
                                : projection.mojmapNamespace(),
                        owner));
        AccessWidenerView view = new AccessWidenerView(alias);
        for (UmIr.AccessWidener widener : wideners) {
            for (UmIr.AccessWidenerDeclaration declaration : widener.declarations()) {
                view.record(declaration);
            }
        }
        return view;
    }

    /** 类级条目：{@code accessible class X} 这类。 */
    public boolean widenedClass(String className, UmIr.AccessModifier modifier) {
        return classesByModifier.contains(classKey(modifier, normalize(className)));
    }

    /**
     * 成员级条目：{@code accessible field X#y} 这类，按名字匹配不带描述符。
     *
     * @param memberName 方法名或字段名
     */
    public boolean widenedMember(
            UmIr.AccessTargetKind kind, UmIr.AccessModifier modifier, String className, String memberName) {
        String owner = normalize(className);
        String member = memberName.trim();
        if (membersByModifier.contains(memberKey(modifier, kind, owner, member))) {
            return true;
        }
        String alias = ownerAlias.apply(owner);
        return !alias.equals(owner) && membersByModifier.contains(memberKey(modifier, kind, alias, member));
    }

    private void record(UmIr.AccessWidenerDeclaration declaration) {
        String target = declaration.target().trim();
        int hash = target.indexOf('#');
        String owner = normalize(hash < 0 ? target : target.substring(0, hash));
        if (hash < 0) {
            if (declaration.kind() != UmIr.AccessTargetKind.CLASS) {
                throw new IllegalArgumentException("access widener 目标 '" + target + "' 没有 #成员名，"
                        + "但声明的是 " + declaration.kind() + "；类目标必须写 kind=CLASS，成员目标必须带 #成员名");
            }
            classesByModifier.add(classKey(declaration.modifier(), owner));
            return;
        }
        String memberName = memberNameOf(target.substring(hash + 1).trim(), target);
        if (memberName.isEmpty()) {
            throw new IllegalArgumentException("access widener 目标 '" + target + "' 的成员名为空");
        }
        if (declaration.kind() == UmIr.AccessTargetKind.CLASS) {
            throw new IllegalArgumentException("access widener 目标 '" + target + "' 带了 #成员名，"
                    + "但声明的是 CLASS；成员目标必须写 METHOD 或 FIELD");
        }
        membersByModifier.add(memberKey(declaration.modifier(), declaration.kind(), owner, memberName));
    }

    /**
     * 从 {@code #} 之后那段里取出**成员名**，把描述符切掉。
     *
     * <p>为什么必须切：IR 里的目标写作 {@code owner#name+descriptor}（转换器把 AW 文件第三、四段直接接起来，
     * 例如 {@code class_265#field_1401Lnet/minecraft/class_251;}）。而这里的判定按**名字**匹配、不带描述符
     * ——Fabric 的 AW 语义就是一个名字命中全部重载。两处写法不一致时，这条判据会**永远查到空**：
     * 记录的是带描述符的整串、问的是裸名，于是 {@code WIDENED} 一档从来产不出来，而"放宽写入没生效"
     * 与"生效了但这条本来就可访问"在报表上长得一样。这正是本类最容易被读成"已实现"的那种错。
     *
     * <p>切法按三种真实形态来，不做启发式猜测：
     *
     * <ol>
     *   <li>含 {@code (}：方法描述符在括号处开始，取前面的名字；</li>
     *   <li>含 {@code :}：{@code name:descriptor} 这种带分隔符的写法，取冒号前的名字；</li>
     *   <li>既没有括号也没有冒号：整串是「标识符 + 描述符」的直接拼接。此时按 JVM 描述符文法枚举**所有**
     *       使得「前缀是合法标识符、后缀是完整描述符」的切点，只有在**恰好一个**切点时才切——
     *       多于一个说明这个词有两种读法，那时不猜（保留整串，这条声明就匹配不到任何成员，
     *       结局是"没放宽"，方向安全）。</li>
     * </ol>
     */
    private static String memberNameOf(String memberText, String target) {
        int paren = memberText.indexOf('(');
        if (paren >= 0) {
            return memberText.substring(0, paren);
        }
        int colon = memberText.indexOf(':');
        if (colon >= 0) {
            return memberText.substring(0, colon);
        }
        int split = -1;
        for (int index = 1; index <= memberText.length(); index++) {
            if (!isIdentifier(memberText.substring(0, index)) || !isDescriptor(memberText.substring(index))) {
                continue;
            }
            if (split >= 0) {
                // 两个切点都成立：这个词有两种读法。保留整串（见上面第 3 条），不替模组挑一个。
                return memberText;
            }
            split = index;
        }
        return split > 0 ? memberText.substring(0, split) : memberText;
    }

    private static boolean isIdentifier(String text) {
        if (text.isEmpty()) {
            return false;
        }
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            boolean first = index == 0;
            boolean legal = Character.isJavaIdentifierPart(character)
                    && character != '$'
                    && character != '['
                    && character != ']'
                    && character != '/'
                    && character != ';'
                    && character != '|'
                    && (first ? Character.isJavaIdentifierStart(character) : true);
            if (!legal) {
                return false;
            }
        }
        return true;
    }

    /** JVM 字段描述符文法：{@code [* (B|C|D|F|I|J|S|Z|L…;)}，必须整段吃满。 */
    private static boolean isDescriptor(String text) {
        if (text.isEmpty()) {
            return false;
        }
        int index = 0;
        while (index < text.length() && text.charAt(index) == '[') {
            index++;
        }
        if (index >= text.length()) {
            return false;
        }
        char base = text.charAt(index);
        if ("BCDFIJSZ".indexOf(base) >= 0) {
            return index + 1 == text.length();
        }
        if (base == 'L') {
            int end = text.indexOf(';', index);
            return end == text.length() - 1 && end > index + 1 && text.substring(index + 1, end).indexOf('/') >= 0;
        }
        return false;
    }

    private static String classKey(UmIr.AccessModifier modifier, String owner) {
        return modifier.name() + "|" + owner;
    }

    private static String memberKey(
            UmIr.AccessModifier modifier, UmIr.AccessTargetKind kind, String owner, String memberName) {
        return modifier.name() + "|" + (kind == UmIr.AccessTargetKind.METHOD ? METHOD_PREFIX : FIELD_PREFIX) + owner
                + "#" + memberName;
    }

    private static String normalize(String className) {
        String trimmed = className.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("access widener 目标类名不得为空");
        }
        return trimmed.replace('/', '.');
    }
}
