package dev.unimute.check;

import com.sun.source.tree.AnnotatedTypeTree;
import com.sun.source.tree.AnnotationTree;
import com.sun.source.tree.ArrayTypeTree;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.BreakTree;
import com.sun.source.tree.CaseLabelTree;
import com.sun.source.tree.CaseTree;
import com.sun.source.tree.CatchTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.ContinueTree;
import com.sun.source.tree.EmptyStatementTree;
import com.sun.source.tree.EnhancedForLoopTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.ForLoopTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.IfTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.InstanceOfTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ModifiersTree;
import com.sun.source.tree.NewArrayTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ParameterizedTypeTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.SwitchTree;
import com.sun.source.tree.ThrowTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.tree.YieldTree;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import dev.unimute.failure.HostCodes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.lang.model.element.Modifier;

/**
 * 规则实现。全部基于 javac 的语法树，而不是正则：正则无法区分“catch 里抛异常”与
 * “catch 里把异常变量名当字符串提到”。
 *
 * <p>合法的失败出路：抛出、调用拒绝汇、或 {@code return new …} 一个显式实现
 * {@link dev.unimute.failure.RefusalEvidence} 的失败证据类型。最后一种只让「判据点产失败值、
 * 唯一裁决点定码与退出码」的写法按类型被认出，普通 DTO 记录或改名方法都不能借此绕过。
 */
final class RuleScanner extends TreePathScanner<Void, Void> {

    /** 码常量的形态：全大写下划线标识符（{@code DRAW_FAILED}、{@code UI_NOTICE_SHOWN} 这类）。 */
    private static final java.util.regex.Pattern CODE_CONSTANT =
            java.util.regex.Pattern.compile("^[A-Z][A-Z0-9_]{3,}$");

    /**
     * {@link HostCodes} 登记表的全部码值。SC009 拿它比对字面量：与登记值逐字相同、而声明又不在登记表本身的常量，
     * 就是「登记与产出分处两地」——报表按码聚合时，两份定义里总有一份对不上号。
     *
     * <p>取的是登记表自己的公开查询入口，规则侧不再维护第二份码表（两份码表本身就是这条规则要拦的形态）。
     */
    private static final Set<String> REGISTERED_HOST_CODES = HostCodes.all();

    /**
     * 认可的拒绝汇方法名。{@code recordGap} 必须在这里：宿主侧的缺口记录表就这一个入口，
     * 而判据只看**最后一段方法名**（`dev.unimute.host.HostBridge.recordGap(...)` 与裸 `recordGap(...)` 同形），
     * 于是全限定写法不会再被判成「catch 里什么都没记录」。
     */
    private static final Set<String> SINK_NAMES =
            Set.of("refuse", "emitRefusal", "reportDefect", "requirePresent", "failWith", "recordGap");
    /** 拒绝记录的唯一构造入口：对它的调用不依赖调用点命名，总是构成合法出路。 */
    private static final List<String> REFUSALS_RECEIVERS = List.of("Refusals", "dev.unimute.failure.Refusals");
    private static final List<String> EMPTY_FACTORIES =
            List.of("Optional.empty", "Collections.emptyList", "Collections.emptySet", "Collections.emptyMap", "List.of",
                    "Map.of", "Set.of");
    /** {@code Objects.isNull(x)} 为真即目标缺失；{@code Objects.nonNull(x)} 为真即目标存在。 */
    private static final List<String> OBJECTS_MISSING_WHEN_TRUE =
            List.of("Objects.isNull", "java.util.Objects.isNull");
    private static final List<String> OBJECTS_MISSING_WHEN_FALSE =
            List.of("Objects.nonNull", "java.util.Objects.nonNull");
    private static final List<String> OPTIONAL_FACTORIES =
            List.of("Optional.of", "Optional.ofNullable", "java.util.Optional.of", "java.util.Optional.ofNullable");
    /** 语法可判定的常量产出：字面量、字段访问、无参裸名方法调用。带参数调用与运算结果都不在其列。 */
    private static final Set<Tree.Kind> LITERAL_KINDS = Set.of(
            Tree.Kind.STRING_LITERAL,
            Tree.Kind.INT_LITERAL,
            Tree.Kind.LONG_LITERAL,
            Tree.Kind.FLOAT_LITERAL,
            Tree.Kind.DOUBLE_LITERAL,
            Tree.Kind.CHAR_LITERAL,
            Tree.Kind.BOOLEAN_LITERAL,
            Tree.Kind.NULL_LITERAL);

    /**
     * 上游包名前缀：这些目录下的类是**兼容垫片**，它们按上游语义返回 null / 兜底值不是我们的缺陷。
     *
     * <p>为什么是范围豁免而不是逐个方法加 {@code @ExplicitAbstain}：「上游返回 null 就是语义」是目录级的
     * 事实，逐方法加弃权会让弃权数膨胀（阈值 ≤8 立刻失去意义），真缺陷会被淹在一堆豁免里。
     *
     * <p>豁免的条件是**可单独审计**的：该类型的 javadoc 里必须有一行 {@code upstream:} 写明对标版本与方法。
     * 没有这一行就不是「我们知道上游怎么写的」，而是「我们没看就返回了 null」，照旧报。
     */
    private static final java.util.List<String> SHIM_ROOTS = java.util.List.of(
            "org/spongepowered/", "net/fabricmc/", "net/minecraftforge/", "org/apache/logging/", "cpw/mods/",
            "com/lmax/disruptor/", "org/apache/commons/csv/", "org/apache/tools/", "javax/jms/", "javax/mail/",
            "net/minecraft/launchwrapper/", "com/electronwill/", "javax/activation/", "com/sun/mail/",
            "com/sun/activation/");

    /**
     * SC002/SC003/SC004 的垫片豁免根：与 SC010 裸名豁免根 {@link #SHIM_ROOTS} <b>分开维护</b>，
     * 多 {@code net/neoforged/}（NeoForge 1.21.1 垫片，与 {@code net/minecraftforge/} 同为上游兼容垫片）。
     *
     * <p>为什么不并进 {@link #SHIM_ROOTS}：那个列表还被 {@link #shimPackage} 用于豁免 SC010，
     * 直接加根会把 NeoForge 垫片包也排除出同名遮蔽检查，属于夹带放宽。分开后 SC010 判据完全不变。
     *
     * <p>豁免条件不变：文件 javadoc 必须有规范 {@code upstream:} 凭据行；缺凭据行照旧报。
     * SC001（空 catch）与 SC005–SC011 不在 {@link #SHIM_EXEMPT_RULES} 内，永不豁免。
     */
    private static final java.util.List<String> GUARD_SHIM_ROOTS = java.util.List.of(
            "org/spongepowered/", "net/fabricmc/", "net/minecraftforge/", "org/apache/logging/", "cpw/mods/",
            "net/neoforged/", "com/llamalad7/",
            "com/lmax/disruptor/", "org/apache/commons/csv/", "org/apache/tools/", "org/apache/maven/",
            "javax/jms/", "javax/mail/",
            "net/minecraft/launchwrapper/", "com/electronwill/", "javax/activation/", "com/sun/mail/",
            "com/sun/activation/");

    /** 豁免的规则：垫片的 null 守卫 / 吞异常 / 兜底返回。SC001、SC005–SC011 一律不豁免。 */
    private static final java.util.Set<RuleId> SHIM_EXEMPT_RULES =
            java.util.Set.of(RuleId.SC002, RuleId.SC003, RuleId.SC004);

    /**
     * SC011：身份分支唯一合法的定义处（带来源指纹的数据表）。
     *
     * <p>为什么是「一个文件」而不是一份排除名单：这是一条<b>构造</b>规定，不是豁免——身份分支在别处没有
     * 第二种合法写法。名单式的排除会随讨论膨胀，而这里的判据只有「这个字面量是不是在数据表的条目里」。
     */
    static final String IDENTITY_TABLE_FILE = "src/main/java/dev/unimute/plan/ModIdentityBranch.java";

    /** SC011 的数据表条目构造函数名：`new Entry(modId, artifact, sha256, evidence)`。 */
    private static final String IDENTITY_ENTRY_TYPE = "Entry";

    /** sha256 的形态：64 位小写十六进制。指纹写成别的形态等于没有指纹。 */
    private static final java.util.regex.Pattern SHA256_SHAPE =
            java.util.regex.Pattern.compile("[0-9a-f]{64}");

    /** 身份证据的最小长度：与数据表构造器同一口径（{@code ModIdentityBranch.Entry}）。 */
    private static final int MIN_IDENTITY_EVIDENCE = 32;

    /**
     * SC011 里「参与匹配」的方法名：比较、查表、按键读写。<b>不含</b> {@code List.of} 一类有序构造——
     * 方法名前缀表（`List.of("get","is","set","new","create")`）与身份名单长得一样但语义相反，
     * 把 {@code create} 这类常见词撞进去只会逼人加豁免，而豁免正是这条规则要堵的口子。
     */
    private static final java.util.Set<String> IDENTITY_MATCH_METHODS = java.util.Set.of(
            "equals", "equalsIgnoreCase", "contains", "containsKey", "containsValue", "startsWith", "endsWith",
            "matches", "compareTo", "indexOf", "lastIndexOf", "get", "getOrDefault", "put", "putIfAbsent",
            "computeIfAbsent");

    /** Set/Map 形态的名单在这里成形：{@code Set<String> X = Set.of("…")} 就是一份身份名单。 */
    private static final java.util.Set<String> IDENTITY_SET_FACTORIES =
            java.util.Set.of("Set.of", "Map.of", "Map.ofEntries", "Set.copyOf");

    /** 语料身份词表的路径（`tools/modidentity/scan.py` 生成，逐条带制品 sha256）。 */
    private static final String IDENTITY_VOCAB_FILE = "rules/mod-identity.tsv";

    private final CompilationUnitTree unit;
    private final Trees trees;
    private final String file;
    private final List<Finding> findings;
    private final SealedIndex sealedIndex;
    /** 跨包同名类目录（SC010）：单看一个编译单元看不出「这个名字在别的包里也有一个 public 类」。 */
    private final PublicTypeIndex publicTypes;
    private final RefusalEvidenceIndex refusalEvidenceIndex;
    /** 本编译单元内声明为 Optional 的变量名 —— javac 只 parse 不 analyze，Optional 归属靠这个语法事实判定。 */
    private final Set<String> optionalVariables;
    /** 本编译单元内「拒绝汇名 + 声明全是空体」的方法名：调用它们等于什么都没做，不构成提出路。 */
    private final Set<String> emptySinkDeclarations;
    /** 本编译单元是否就是 {@link HostCodes} 本身——码表自己当然要写下每一个已登记的字面量。 */
    private final boolean hostCodeRegistry;
    /**
     * 本编译单元里<b>接口</b>内声明的 String 常量字段名：接口字段隐含 {@code public static final}，
     * 一个字都不写也是常量——`LaunchChoice.UNAVAILABLE = "UI_LAUNCH_CHOICE_UNAVAILABLE"` 就是这么漏过去的。
     */
    private final Set<String> interfaceStringConstants;
    /** 本单元**单类型** import 的简单名（SC010：写了 import 就是明确指名，不判）。 */
    private final Set<String> importedSimpleNames;
    /** 本单元通配符 import 的包（SC010：从那个包 import 的裸名算指名到包，不判）。 */
    private final Set<String> wildcardPackages;
    /** SC011 报过的位置（`起点偏移:位置名`）：同一个字面量可能在实参与接收者两处被看到。 */
    private final Set<String> reportedIdentities = new HashSet<>();

    private RuleScanner(
            CompilationUnitTree unit, Trees trees, String file, List<Finding> findings, SealedIndex sealedIndex,
            PublicTypeIndex publicTypes) {
        this(unit, trees, file, findings, sealedIndex, publicTypes, RefusalEvidenceIndex.of(List.of(unit)));
    }

    private RuleScanner(
            CompilationUnitTree unit, Trees trees, String file, List<Finding> findings, SealedIndex sealedIndex,
            PublicTypeIndex publicTypes, RefusalEvidenceIndex refusalEvidenceIndex) {
        this.unit = unit;
        this.trees = trees;
        this.file = file;
        this.findings = findings;
        this.sealedIndex = sealedIndex;
        this.publicTypes = publicTypes;
        this.refusalEvidenceIndex = refusalEvidenceIndex;
        this.optionalVariables = optionalVariables(unit);
        this.emptySinkDeclarations = collectEmptySinkDeclarations(unit);
        this.hostCodeRegistry = isHostCodeRegistry(unit);
        this.interfaceStringConstants = interfaceStringConstantNames(unit);
        this.importedSimpleNames = importedSimpleNames(unit);
        this.wildcardPackages = wildcardImportedPackages(unit);
    }

    static List<Finding> scan(CompilationUnitTree unit, Trees trees, String file) {
        return scan(unit, trees, file, SealedIndex.empty(), PublicTypeIndex.empty());
    }

    static List<Finding> scan(CompilationUnitTree unit, Trees trees, String file, SealedIndex sealedIndex) {
        return scan(unit, trees, file, sealedIndex, PublicTypeIndex.empty());
    }

    static List<Finding> scan(
            CompilationUnitTree unit, Trees trees, String file, SealedIndex sealedIndex, PublicTypeIndex publicTypes) {
        return scan(unit, trees, file, sealedIndex, publicTypes, RefusalEvidenceIndex.of(List.of(unit)));
    }

    static List<Finding> scan(
            CompilationUnitTree unit, Trees trees, String file, SealedIndex sealedIndex, PublicTypeIndex publicTypes,
            RefusalEvidenceIndex refusalEvidenceIndex) {
        List<Finding> findings = new ArrayList<>();
        new RuleScanner(unit, trees, file, findings, sealedIndex, publicTypes, refusalEvidenceIndex).scan(unit, null);
        return findings;
    }

    @Override
    public Void visitCatch(CatchTree node, Void unused) {
        List<? extends StatementTree> statements = node.getBlock().getStatements();
        boolean anyRealStatement = statements.stream().anyMatch(statement -> !(statement instanceof EmptyStatementTree));
        if (!anyRealStatement) {
            report(RuleId.SC001, node, "catch 块为空：" + describeCaught(node) + " 被完全吞掉");
        } else if (!reportsFailure(node.getBlock()) && !shimExempt(RuleId.SC002)) {
            report(
                    RuleId.SC002,
                    node,
                    "catch 块既不抛出也不生成拒绝记录：" + describeCaught(node) + " 被静默处理");
            if (returnsDefault(node.getBlock()) && !shimExempt(RuleId.SC004)) {
                report(RuleId.SC004, node, "catch 块以默认值兜底返回：" + describeCaught(node) + " 被降级为默认结果");
            }
        }
        return super.visitCatch(node, unused);
    }

    /**
     * SC008：同一个失败汇只许有一个名字。
     *
     * <p>这条规则来自三次真实事故，形态完全一致：一个类里既存在 {@code reportDefect}（认可的汇），
     * 又出现另一个「记一条码 + 印一行」的私有方法（{@code reportFailure} 之类）。重写文件的人凭记忆写第二个名字，
     * <b>编译挡不住</b>（名不同、语义同），于是一整条失败出路被静默带走：
     *
     * <ol>
     *   <li>{@code ModsButton#fieldValue} 的汇被整体重写带回 {@code println}；</li>
     *   <li>{@code SplashStatus} 新写的两处 catch 各自另起 {@code reportFailure}；</li>
     *   <li>{@code WindowBrand#applyGlfwTitle} 调了不存在的 {@code reportFailure}，编译直接不过。</li>
     * </ol>
     *
     * <p>判据是语法可判定的：方法体里<b>同时</b>出现「码常量（全大写下划线标识符）」与「印一行的调用」，
     * 而方法名又不在 {@link #SINK_NAMES} 里。这一形态除了失败汇没有别的用途。
     */
    @Override
    public Void visitMethod(MethodTree node, Void unused) {
        if (!abstained() && node.getBody() != null && !isSinkName(node.getName().toString())
                && takesNoOutputTarget(node) && isThinSink(node.getBody())) {
            report(
                    RuleId.SC008,
                    node,
                    "第二个「记码 + 印一行」的失败汇：" + node.getName() + "——只许 reportDefect 这一个名字，"
                            + "别名就是第二个入口，重写时必然分叉");
        }
        // SC010：方法签名上的类型位置（返回类型、形参、throws）同样只许写 import 或全限定名。
        judgeTypePosition(node.getReturnType());
        node.getParameters().forEach(parameter -> judgeTypePosition(parameter.getType()));
        node.getThrows().forEach(this::judgeTypePosition);
        return super.visitMethod(node, unused);
    }

    /**
     * SC009：已登记诊断码只许有一份字面量定义，而且必须就在 {@link HostCodes} 里。
     *
     * <p>这条规则的由来是一次真实断裂：{@code UI_LOAD_REPORT_UNAVAILABLE} 在两个宿主类里各写了一遍字面量，
     * 报表按码聚合时那张表里没有它——两份定义谁都认不下号，一条真实降级就这么从统计里消失。
     * 它之前那一版约定是「产出点各自持一份同名常量」（{@code ModsButton.BUILD_FAILED} 这类），
     * 于是「登记一个码就要有产出点、长出产出点就要登记」全靠人眼复核；这条规则把那一半降成机器判据。
     *
     * <p>判据是语法 + 登记表比对的合取，三个条件同时成立才报：
     * <ol>
     *   <li>声明是 {@code static final String X = "字面量"}（实例字段、局部变量、非字面量初始化式都不在范围内）；</li>
     *   <li>字面量的值逐字等于登记表里的某个码（{@link HostCodes#all()}，不另立码表）；</li>
     *   <li>声明不在 {@link HostCodes} 这个编译单元本身里——码表当然要写下每一个登记值。</li>
     * </ol>
     *
     * <p>正确的写法是引用 {@code HostCodes.<同名常量>}：值只有一个来源，重命名时编译期就会一起报错。
     */
    @Override
    public Void visitVariable(VariableTree node, Void unused) {
        if (!hostCodeRegistry) {
            constantValue(node)
                    .filter(REGISTERED_HOST_CODES::contains)
                    .ifPresent(code -> report(
                            RuleId.SC009,
                            node,
                            "已登记诊断码的第二份字面量定义：" + node.getName() + " = \"" + code
                                    + "\"——登记与产出分处两地，报表按码聚合时对不上号；改为引用 HostCodes 里的同名常量"));
        }
        // SC011：`Set<String> X = Set.of("sodium", …)` 这种形态就是一份身份名单——它的字面量在
        // Set/Map 里成形，与「方法名前缀表」（List.of）长得一样但语义相反，所以按声明类型判。
        if (identityContainer(node)) {
            identityLiteralsIn(node.getInitializer())
                    .forEach(literal -> reportIdentity(
                            literal,
                            "Set/Map 名单",
                            String.valueOf(literal.getValue()),
                            identityOf(String.valueOf(literal.getValue())).orElse("-")));
        }
        // SC010：变量声明处的类型位置（字段、局部变量、形参）。
        judgeTypePosition(node.getType());
        return super.visitVariable(node, unused);
    }

    /**
     * SC011：产品匹配路径里出现语料里的模组 id / 模组名即失败。
     *
     * <p>这条红线不是风格：项目的判定必须只按<b>宿主形状</b>。一旦匹配路径上出现「我认得这个名字」，
     * 判据就从「字节呈现出什么」变成「作者记得哪些模组」，而记得的与没记得的之间没有任何可审计的边界——
     * 新模组会被静默当成正常模组，难啃的模组会被静默当成缺陷。此前这条只靠自觉维持，唯一违规是
     * {@code host/LoaderPipeline} 里那五个渲染 id。
     *
     * <p>判据是「字面量 + 语法位置」的合取：<b>参与匹配</b>的位置是
     * ①{@code ==}/{@code !=} 的一侧；②比较/查表方法的实参与接收者（{@code equals}、{@code contains}、
     * {@code get}/{@code put} 一族）；③{@code Set}/{@code Map} 形态的名单（含 {@code Set.of} 实参）；
     * ④{@code switch} 的 case 标签。消息文案、日志文本、javadoc 里的模组名都不在其中——
     * <b>说得出某个模组叫什么不构成缺陷</b>，据此改变判定才构成。
     *
     * <p>唯一的合法形态是带来源指纹的数据表：{@value #IDENTITY_TABLE_FILE}。
     * {@code @ExplicitAbstain} 对这条规则<b>无效</b>（不开第二条豁免通道）：身份分支要么有证据，
     * 要么没有——弃权标注本身不构成证据。数据表里每个条目还必须带发布制品的 sha256 与一条可复核的
     * 字节证据，缺一项同样失败（见 {@link #judgeIdentityEntry}）。
     */
    @Override
    public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
        String select = node.getMethodSelect().toString();
        String called = select.contains(".") ? select.substring(select.lastIndexOf('.') + 1) : select;
        if (IDENTITY_MATCH_METHODS.contains(called)) {
            node.getArguments().forEach(argument -> judgeIdentityLiteral(argument, "比较/查表"));
            if (node.getMethodSelect() instanceof MemberSelectTree memberSelect) {
                judgeIdentityLiteral(memberSelect.getExpression(), "比较/查表");
            }
        }
        if (IDENTITY_SET_FACTORIES.contains(select)) {
            node.getArguments().forEach(argument -> judgeIdentityLiteral(argument, "Set/Map 名单"));
        }
        return super.visitMethodInvocation(node, unused);
    }

    /** SC011：{@code id == "sodium"} 形态（字符串用 {@code ==} 比较本身也是缺陷，身份字面量先拦）。 */
    @Override
    public Void visitBinary(BinaryTree node, Void unused) {
        if (node.getKind() == Tree.Kind.EQUAL_TO || node.getKind() == Tree.Kind.NOT_EQUAL_TO) {
            judgeIdentityLiteral(node.getLeftOperand(), "比较");
            judgeIdentityLiteral(node.getRightOperand(), "比较");
        }
        return super.visitBinary(node, unused);
    }

    /** SC011：{@code switch (id) { case "sodium" -> … }}——case 标签是身份分支最直白的一处。 */
    @Override
    public Void visitCase(CaseTree node, Void unused) {
        for (ExpressionTree expression : node.getExpressions()) {
            judgeIdentityLiteral(expression, "switch 分支");
        }
        return super.visitCase(node, unused);
    }

    /**
     * SC011 的第二半：身份字面量只许出现在数据表的条目里。
     *
     * <p>这一条挡的是「表里放一份、代码里再放一份」：表条目之外再出现同一个 id，说明有人绕过表
     * 直接按名字判了。数据表文件里的证据文本不是身份字面量（它的值是整句话，不是某个 id），
     * 所以这一条不会把证据误判成违规。
     */
    @Override
    public Void visitLiteral(LiteralTree node, Void unused) {
        if (inIdentityTable() && node.getValue() instanceof String value && !entryArgument()) {
            identityOf(value).ifPresent(kind ->
                    reportIdentity(node, "数据表之外的引用", value, kind));
        }
        return super.visitLiteral(node, unused);
    }

    /** 当前字面量是不是某个 {@code Entry(…)} 的实参（数据表条目的字段位）。 */
    private boolean entryArgument() {
        return Optional.ofNullable(getCurrentPath())
                .map(TreePath::getParentPath)
                .map(TreePath::getLeaf)
                .filter(NewClassTree.class::isInstance)
                .map(NewClassTree.class::cast)
                .map(creation -> IDENTITY_ENTRY_TYPE.equals(simpleNameOf(creation.getIdentifier().toString())))
                .orElse(false);
    }

    /** 数据表条目：四个实参、指纹是 sha256、证据够长。 */
    private void judgeIdentityEntry(NewClassTree node) {
        List<? extends ExpressionTree> arguments = node.getArguments();
        if (arguments.size() != 4) {
            report(RuleId.SC011, node, "身份分支条目必须给四个值：" + IDENTITY_ENTRY_TYPE
                    + "(modId, artifact, artifactSha256, evidence)，实际 " + arguments.size() + " 个");
            return;
        }
        String sha = literalOrEmpty(arguments.get(2));
        String evidence = literalOrEmpty(arguments.get(3));
        if (!SHA256_SHAPE.matcher(sha).matches()) {
            report(RuleId.SC011, node, "身份分支条目缺发布制品的 sha256（需要 64 位小写十六进制），实际: \"" + sha + "\"");
        }
        if (evidence.length() < MIN_IDENTITY_EVIDENCE) {
            report(RuleId.SC011, node, "身份分支条目缺字节证据（至少 " + MIN_IDENTITY_EVIDENCE
                    + " 字，写明哪份字节的哪一处），实际: \"" + evidence + "\"");
        }
    }

    private static String literalOrEmpty(ExpressionTree expression) {
        if (expression instanceof LiteralTree literal && literal.getValue() instanceof String value) {
            return value;
        }
        return "";
    }

    /** 变量声明是不是 Set/Map 形态的身份名单（`Set<String>`、`Map<String, …>`、全限定写法同样算）。 */
    private static boolean identityContainer(VariableTree node) {
        Set<Modifier> flags = node.getModifiers().getFlags();
        if (!flags.contains(Modifier.STATIC) && !flags.contains(Modifier.FINAL)) {
            return false;
        }
        String declared = node.getType() == null ? "" : node.getType().toString();
        return declared.contains("Set<") || declared.contains("Map<")
                || declared.contains("java.util.Set") || declared.contains("java.util.Map");
    }

    /** 初始式里所有的身份字面量（任意深度：{@code Set.of(...)} 直接给实参，或嵌在 {@code Map.ofEntries} 里）。 */
    private static List<LiteralTree> identityLiteralsIn(Tree initializer) {
        List<LiteralTree> found = new ArrayList<>();
        if (initializer == null) {
            return found;
        }
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitLiteral(LiteralTree literal, Void unused) {
                if (literal.getValue() instanceof String value && identityOf(value).isPresent()) {
                    found.add(literal);
                }
                return null;
            }
        }.scan(initializer, null);
        return found;
    }

    /** 一个字面量的值算「身份」时给出身份的种类（模组 id / 模组名）；不算时为空。 */
    private static Optional<String> identityOf(String value) {
        return Optional.ofNullable(IdentityVocabulary.ENTRIES.get(value));
    }

    /** 匹配位置上的一个表达式：它是身份字面量就报。 */
    private void judgeIdentityLiteral(Tree expression, String position) {
        if (expression instanceof LiteralTree literal && literal.getValue() instanceof String value) {
            identityOf(value).ifPresent(kind -> reportIdentity(literal, position, value, kind));
        }
    }

    /** 报一条 SC011（同一位置只报一次：同一字面量可能既是实参又是接收者）。 */
    private void reportIdentity(Tree node, String position, String value, String kind) {
        SourcePositions positions = trees.getSourcePositions();
        long start = positions.getStartPosition(unit, node);
        if (!reportedIdentities.add(Long.toString(start))) {
            return;
        }
        report(RuleId.SC011, node, "产品匹配路径里的" + kind + " 字面量 \"" + value + "\"（" + position
                + "）：判定只按宿主形状；确实必须按身份分支的，移进 " + IDENTITY_TABLE_FILE
                + " 的数据表并写清发布制品 sha256 与字节证据");
    }

    /** 本编译单元是不是那张数据表本身。 */
    private boolean inIdentityTable() {
        return file.replace('\\', '/').endsWith(IDENTITY_TABLE_FILE);
    }

    private static String simpleNameOf(String name) {
        return name.contains(".") ? name.substring(name.lastIndexOf('.') + 1) : name;
    }

    /**
     * SC009 认的常量形态：显式的 {@code static final String}，或接口里那个隐含 static final 的字段。
     */
    private Optional<String> constantValue(VariableTree node) {
        Optional<String> explicit = stringConstantValue(node);
        if (explicit.isPresent()) {
            return explicit;
        }
        if (!interfaceStringConstants.contains(node.getName().toString())) {
            return Optional.empty();
        }
        return literalString(node);
    }

    /** 本编译单元里接口内的 String 常量字段名（接口字段的修饰符是隐含的，语法树上读不到）。 */
    private static Set<String> interfaceStringConstantNames(CompilationUnitTree unit) {
        Set<String> names = new LinkedHashSet<>();
        for (Tree type : unit.getTypeDecls()) {
            collectInterfaceConstants(type, names);
        }
        return names;
    }

    private static void collectInterfaceConstants(Tree type, Set<String> names) {
        if (!(type instanceof ClassTree clazz) || clazz.getKind() != Tree.Kind.INTERFACE) {
            return;
        }
        for (Tree member : clazz.getMembers()) {
            if (member instanceof VariableTree variable) {
                String declared = variable.getType() == null ? "" : variable.getType().toString();
                if (("String".equals(declared) || "java.lang.String".equals(declared))
                        && literalString(variable).isPresent()) {
                    names.add(variable.getName().toString());
                }
            } else if (member instanceof ClassTree nested) {
                collectInterfaceConstants(nested, names);
            }
        }
    }

    /** 初始化式是不是字符串字面量；是就返回它的值。 */
    private static Optional<String> literalString(VariableTree node) {
        if (node.getInitializer() instanceof LiteralTree literal
                && literal.getKind() == Tree.Kind.STRING_LITERAL
                && literal.getValue() instanceof String value) {
            return Optional.of(value);
        }
        return Optional.empty();
    }

    /**
     * {@code static final String X = "字面量"} 里的那个字面量；其余形态一律视为「不在本规则范围内」，
     * 返回空而不是某个哨兵值——哨兵值会让「不是常量」与「常量值是空串」在调用点上长得一样。
     */
    private static Optional<String> stringConstantValue(VariableTree node) {
        Set<Modifier> flags = node.getModifiers().getFlags();
        if (!flags.contains(Modifier.STATIC) || !flags.contains(Modifier.FINAL)) {
            return Optional.empty();
        }
        String type = node.getType() == null ? "" : node.getType().toString();
        if (!"String".equals(type) && !"java.lang.String".equals(type)) {
            return Optional.empty();
        }
        return literalString(node);
    }

    /** 本编译单元是不是 {@code package dev.unimute.failure;} 下的顶层类型 {@code HostCodes}。 */
    private static boolean isHostCodeRegistry(CompilationUnitTree unit) {
        String packageName = unit.getPackageName() == null ? "" : unit.getPackageName().toString();
        return "dev.unimute.failure".equals(packageName)
                && unit.getTypeDecls().stream()
                        .anyMatch(declaration -> declaration instanceof ClassTree clazz
                                && "HostCodes".contentEquals(clazz.getSimpleName()));
    }

    /**
     * 「薄失败汇」的语法形态：<b>方法体的每一条语句都只是在记码或印一行</b>，没有分支、没有循环、没有业务动作。
     *
     * <p>判据必须这么窄。第一版只要「出现码常量 + 出现印一行」就报，结果 CLI 的 {@code main}/{@code usage}、
     * 计划的 {@code printPlan} 全被扫进来——一条把正常输出判成缺陷的规则，噪声会把它自己废掉。
     * 真正的形态是「这个方法除了报失败什么都不做」：那样它才是汇的第二个名字。
     */
    private boolean isThinSink(BlockTree body) {
        boolean[] prints = new boolean[1];
        boolean[] codes = new boolean[1];
        for (StatementTree statement : body.getStatements()) {
            if (statement instanceof ReturnTree) {
                continue;
            }
            if (!expressionOf(statement).map(RuleScanner::isPrintOrRecordCall).orElse(false)) {
                return false;
            }
            prints[0] = true;
        }
        if (!prints[0]) {
            return false;
        }
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitIdentifier(IdentifierTree identifier, Void unused) {
                if (CODE_CONSTANT.matcher(identifier.getName().toString()).matches()) {
                    codes[0] = true;
                }
                return super.visitIdentifier(identifier, unused);
            }
        }.scan(body, null);
        return codes[0];
    }

    /**
     * 汇是「自己找出口」的：它不接收别人递进来的输出目标。
     *
     * <p>这一条把 CLI 与汇总打印摘出去——{@code printPlan(PrintStream, LaunchPlan)}、{@code usage(PrintStream, String)}
     * 这类方法体同样「只印不干别的」，但它们印到调用方给的流上，是打印器而不是失败汇。
     * 一次实测：判据不加这一条，四个打印器被报成「第二个失败汇」，而它们一个都不是。
     */
    private static boolean takesNoOutputTarget(MethodTree node) {
        if (node.getParameters().isEmpty()) {
            return false;
        }
        for (VariableTree parameter : node.getParameters()) {
            String type = parameter.getType().toString();
            if (type.endsWith("PrintStream") || type.endsWith("PrintWriter") || type.endsWith("Writer")
                    || type.endsWith("OutputStream") || type.endsWith("Consumer")
                    || type.endsWith("StringBuilder")) {
                return false;
            }
        }
        return true;
    }

    /** 一条语句里的那个表达式：表达式语句取自身，带初始化的变量声明取初始化式，其余没有表达式。 */
    private static Optional<ExpressionTree> expressionOf(StatementTree statement) {
        if (statement instanceof com.sun.source.tree.ExpressionStatementTree statement0) {
            return Optional.of(statement0.getExpression());
        }
        if (statement instanceof VariableTree variable) {
            return Optional.ofNullable(variable.getInitializer());
        }
        return Optional.empty();
    }

    /** 一次「印一行」或「记一条码」的调用。 */
    private static boolean isPrintOrRecordCall(ExpressionTree expression) {
        if (!(expression instanceof MethodInvocationTree invocation)) {
            return false;
        }
        String called = invocation.getMethodSelect().toString();
        return called.endsWith("println") || called.endsWith("printf") || called.endsWith("print")
                || called.endsWith("recordGap") || called.endsWith("emitRefusal");
    }

    @Override
    public Void visitIf(IfTree node, Void unused) {
        if (!abstained()) {
            Tree.Kind relation = nullComparisonKind(node.getCondition());
            if (relation != null) {
                reportGuardedDefault(
                        RuleId.SC003,
                        node,
                        relation == Tree.Kind.EQUAL_TO ? node.getThenStatement() : node.getElseStatement());
            }
            List<Guard> guards = new ArrayList<>();
            collectGuards(node.getCondition(), false, guards);
            for (Guard guard : guards) {
                reportGuardedDefault(
                        guard.rule(), node, guard.missingNow() ? node.getThenStatement() : node.getElseStatement());
            }
        }
        return super.visitIf(node, unused);
    }

    /** 守卫分支（单语句块取其唯一语句）直接退出 / 返回默认值，且子树内既无 throw 也无拒绝汇。 */
    private void reportGuardedDefault(RuleId rule, IfTree node, StatementTree branch) {
        if (shimExempt(rule)) {
            return;
        }
        if (branch != null && isSilentExit(branch) && !reportsFailure(branch)) {
            report(rule, node, guardMessage(rule) + node.getCondition());
        }
    }

    private static String guardMessage(RuleId rule) {
        return switch (rule) {
            case SC003 -> "null 守卫分支直接退出/返回默认值，未生成拒绝记录也未显式弃权：";
            case SC005 -> "Objects.isNull/Objects.nonNull 守卫分支直接退出/返回默认值，未生成拒绝记录也未显式弃权：";
            case SC006 -> "Optional.isEmpty/Optional.isPresent 守卫分支直接退出/返回默认值，未生成拒绝记录也未显式弃权：";
            default -> throw new IllegalArgumentException("规则 " + rule + " 不是守卫规则，没有对应的守卫消息");
        };
    }

    /** sealed 结果类型的 switch 语句：失败分支必须被消费（匹配并处理，或显式传播）。 */
    @Override
    public Void visitSwitch(SwitchTree node, Void unused) {
        if (!abstained()) {
            inspectSealedSwitch(node.getExpression(), node.getCases(), node);
        }
        return super.visitSwitch(node, unused);
    }

    /** sealed 结果类型的 switch 表达式：同上。 */
    @Override
    public Void visitSwitchExpression(SwitchExpressionTree node, Void unused) {
        if (!abstained()) {
            inspectSealedSwitch(node.getExpression(), node.getCases(), node);
        }
        return super.visitSwitchExpression(node, unused);
    }

    /**
     * SC007 的四种判定形态（范围限制见 docs/static-check-rules.md）：
     * <ol>
     *   <li>有 default，但 default 体里没有 throw —— 未匹配到的分支被静默丢弃；</li>
     *   <li>没有 default，且 case 未覆盖索引里的全部叶子子类型 —— 分支被丢弃；</li>
     *   <li>某个 case 体为空或只有 break —— 匹配了却不处理；</li>
     *   <li>混合形态下，某个 case 体只产出一个常量 —— 匹配到的结果被一个兜底常量顶替。</li>
     * </ol>
     */
    private void inspectSealedSwitch(ExpressionTree selector, List<? extends CaseTree> cases, Tree switchTree) {
        ExpressionTree selected = selector;
        while (selected instanceof ParenthesizedTree parenthesized) {
            selected = parenthesized.getExpression();
        }
        if (selected instanceof IdentifierTree identifier) {
            sealedIndex
                    .resolve(declaredTypeOf(identifier.getName().toString()), unit)
                    .ifPresent(sealed -> judgeSealedSwitch(sealed, cases, switchTree));
        }
    }

    private void judgeSealedSwitch(SealedIndex.SealedType sealed, List<? extends CaseTree> cases, Tree switchTree) {
        List<? extends CaseTree> defaultCases =
                cases.stream().filter(RuleScanner::isDefaultCase).toList();
        if (defaultCases.isEmpty()) {
            List<String> missing = missingPermitted(sealed, cases);
            if (!missing.isEmpty()) {
                report(
                        RuleId.SC007,
                        switchTree,
                        "sealed 结果类型 " + sealed.relativeName()
                                + " 的 switch 没有 default 且未覆盖全部叶子子类型，缺失分支: "
                                + String.join(", ", missing));
            }
        } else {
            for (CaseTree defaultCase : defaultCases) {
                if (!throwsOutright(defaultCase)) {
                    report(
                            RuleId.SC007,
                            defaultCase,
                            "sealed 结果类型 " + sealed.relativeName() + " 的 default 分支没有抛出：未匹配的失败分支被静默丢弃");
                }
            }
        }
        boolean mixedBranches = cases.stream()
                .filter(caseTree -> !isDefaultCase(caseTree))
                .anyMatch(caseTree -> usesBinding(caseBody(caseTree), bindingNames(caseTree)));
        for (int index = 0; index < cases.size(); index++) {
            CaseTree caseTree = cases.get(index);
            if (isDefaultCase(caseTree)) {
                continue;
            }
            List<? extends Tree> body = caseBody(caseTree);
            if (isDroppedBody(body, mayFallThrough(caseTree, index, cases.size()))) {
                report(
                        RuleId.SC007,
                        caseTree,
                        "sealed 结果类型 " + sealed.relativeName() + " 的 case 分支未处理匹配到的结果（空体或仅 break）");
            } else if (mixedBranches
                    && isConstantPlaceholder(body, bindingNames(caseTree))
                    && coversSealedResult(sealed, caseTree)) {
                report(
                        RuleId.SC007,
                        caseTree,
                        "sealed 结果类型 " + sealed.relativeName()
                                + " 的 case 分支只产出一个常量：匹配到的结果被兜底常量顶替，失败分支被静默丢弃");
            }
        }
    }

    /** 该 case 的标签覆盖到至少一个叶子子类型；标签不是 sealed 子类型/父类型时不在常量兜底形态内。 */
    private boolean coversSealedResult(SealedIndex.SealedType sealed, CaseTree caseTree) {
        return caseTree.getLabels().stream()
                .filter(label -> label.getKind() != Tree.Kind.DEFAULT_CASE_LABEL)
                .anyMatch(label -> !sealedIndex
                        .coveredPermitted(sealed, labelTypeName(label), unit)
                        .isEmpty());
    }

    /** 语句式 case 的空体可以靠落穿交给下一个 case 处理；规则式 case 与末尾 case 没有落穿对象。 */
    private static boolean mayFallThrough(CaseTree caseTree, int index, int caseCount) {
        return caseTree.getCaseKind() == CaseTree.CaseKind.STATEMENT && index < caseCount - 1;
    }

    private List<String> missingPermitted(SealedIndex.SealedType sealed, List<? extends CaseTree> cases) {
        Set<String> covered = new TreeSet<>();
        for (CaseTree caseTree : cases) {
            for (CaseLabelTree label : caseTree.getLabels()) {
                if (label.getKind() != Tree.Kind.DEFAULT_CASE_LABEL) {
                    covered.addAll(sealedIndex.coveredPermitted(sealed, labelTypeName(label), unit));
                }
            }
        }
        return sealedIndex.leaves(sealed).stream().filter(leaf -> !covered.contains(leaf)).toList();
    }

    private static boolean isDefaultCase(CaseTree caseTree) {
        return caseTree.getLabels().stream().anyMatch(label -> label.getKind() == Tree.Kind.DEFAULT_CASE_LABEL);
    }

    /** case 体的顶层语句序列：规则式取 {@code body}（块则取其语句），语句式取 {@code statements}。 */
    private static List<? extends Tree> caseBody(CaseTree caseTree) {
        if (caseTree.getCaseKind() == CaseTree.CaseKind.RULE) {
            Tree body = caseTree.getBody();
            if (body instanceof BlockTree block) {
                return block.getStatements();
            }
            return body == null ? List.of() : List.of(body);
        }
        List<? extends StatementTree> statements = caseTree.getStatements();
        return statements == null ? List.of() : statements;
    }

    /** default 是否显式传播失败：只看顶层语句里有没有 throw，不做异常类型与嵌套条件的语义判定。 */
    private static boolean throwsOutright(CaseTree defaultCase) {
        return caseBody(defaultCase).stream().anyMatch(statement -> statement instanceof ThrowTree);
    }

    /**
     * case 体是否「匹配了却不处理」：只有 break / 空语句即违规；空体在规则式下总是违规，
     * 在语句式下只有末尾 case（无可落穿的下一分支）才算违规。
     */
    private static boolean isDroppedBody(List<? extends Tree> body, boolean mayFallThrough) {
        if (body.isEmpty()) {
            return !mayFallThrough;
        }
        return body.stream()
                .allMatch(statement -> statement instanceof BreakTree || statement instanceof EmptyStatementTree);
    }

    /**
     * case 体是否「用一个常量顶替匹配到的结果」：体只由一个语法可判定的常量产出构成 —— 字面量、
     * 字段访问、无参裸名方法调用，或 {@code return}/{@code yield} 其中一种。只在混合形态下才判定，
     * 由调用方保证；整表都产常量的 switch 属于该类型的正常取值，不是兜底顶替。
     */
    private static boolean isConstantPlaceholder(List<? extends Tree> body, Set<String> bindings) {
        return body.size() == 1 && isConstantProduction(body.get(0), bindings);
    }

    private static boolean isConstantProduction(Tree statement, Set<String> bindings) {
        if (statement instanceof ReturnTree returnTree) {
            return returnTree.getExpression() != null && isConstantValue(returnTree.getExpression(), bindings);
        }
        if (statement instanceof YieldTree yieldTree) {
            return isConstantValue(yieldTree.getValue(), bindings);
        }
        return statement instanceof ExpressionTree expression && isConstantValue(expression, bindings);
    }

    /**
     * 语法可判定的常量取值：字面量、成员选择形式的字段访问（{@code X.Y}，接收者是本 case 绑定变量的除外 ——
     * 那是在用绑定变量）、无参且以裸名调用的方法（{@code foo()}）。带参数的方法调用、三元、字符串拼接等
     * 无法静态定值，明确不判定（见 docs/static-check-rules.md）。
     */
    private static boolean isConstantValue(ExpressionTree expression, Set<String> bindings) {
        ExpressionTree candidate = withoutParentheses(expression);
        if (LITERAL_KINDS.contains(candidate.getKind())) {
            return true;
        }
        if (candidate instanceof MemberSelectTree fieldAccess) {
            return !(withoutParentheses(fieldAccess.getExpression()) instanceof IdentifierTree receiver
                    && bindings.contains(receiver.getName().toString()));
        }
        return candidate instanceof MethodInvocationTree invocation
                && invocation.getArguments().isEmpty()
                && invocation.getMethodSelect() instanceof IdentifierTree;
    }

    private static ExpressionTree withoutParentheses(ExpressionTree expression) {
        ExpressionTree candidate = expression;
        while (candidate instanceof ParenthesizedTree parenthesized) {
            candidate = parenthesized.getExpression();
        }
        return candidate;
    }

    /** case 标签绑定的变量名：{@code case Ok ok ->} 得到 {@code ok}，{@code case Ok ok when ...} 同样得到 {@code ok}。 */
    private static Set<String> bindingNames(CaseTree caseTree) {
        Set<String> names = new HashSet<>();
        for (CaseLabelTree label : caseTree.getLabels()) {
            String text = label.toString();
            int space = text.indexOf(' ');
            if (space < 0) {
                continue;
            }
            String name = text.substring(space + 1).strip();
            for (char boundary : new char[] {' ', ',', '(', ')'}) {
                int index = name.indexOf(boundary);
                if (index >= 0) {
                    name = name.substring(0, index);
                }
            }
            name = name.strip();
            if (!name.isEmpty() && Character.isJavaIdentifierStart(name.charAt(0))) {
                names.add(name);
            }
        }
        return names;
    }

    /** case 体是否使用了自己的绑定变量：调用它的方法、读它的字段都表现为该名字的标识符出现。 */
    private static boolean usesBinding(List<? extends Tree> body, Set<String> bindings) {
        if (bindings.isEmpty()) {
            return false;
        }
        boolean[] used = {false};
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitIdentifier(IdentifierTree node, Void unused) {
                if (bindings.contains(node.getName().toString())) {
                    used[0] = true;
                }
                return null;
            }
        }.scan(body, null);
        return used[0];
    }

    /** case 标签里的类型名文本：{@code Ok ok} → {@code Ok}，{@code Result.Refused r} → {@code Result.Refused}。 */
    private static Optional<String> labelTypeName(CaseLabelTree label) {
        String text = label.toString();
        int cut = text.length();
        for (char boundary : new char[] {' ', '\t', '(', ','}) {
            int index = text.indexOf(boundary);
            if (index >= 0 && index < cut) {
                cut = index;
            }
        }
        String type = text.substring(0, cut).strip();
        return type.isEmpty() || "null".equals(type) ? Optional.empty() : Optional.of(type);
    }

    /** switch 选择子标识符的声明类型文本；按最内层作用域查找，找不到即判定范围外。 */
    private Optional<String> declaredTypeOf(String name) {
        List<Tree> ancestry = new ArrayList<>();
        for (TreePath path = getCurrentPath(); path != null; path = path.getParentPath()) {
            ancestry.add(path.getLeaf());
        }
        return ancestry.stream()
                .map(leaf -> declaredIn(leaf, name))
                .flatMap(Optional::stream)
                .findFirst();
    }

    private static Optional<String> declaredIn(Tree leaf, String name) {
        if (leaf instanceof MethodTree method) {
            return declaredType(method.getParameters(), name);
        }
        if (leaf instanceof BlockTree block) {
            return declaredType(block.getStatements(), name);
        }
        if (leaf instanceof ClassTree clazz) {
            return declaredType(clazz.getMembers(), name);
        }
        if (leaf instanceof EnhancedForLoopTree loop) {
            return matchingName(loop.getVariable(), name);
        }
        if (leaf instanceof ForLoopTree forLoop) {
            return declaredType(forLoop.getInitializer(), name);
        }
        if (leaf instanceof CatchTree caught) {
            return matchingName(caught.getParameter(), name);
        }
        if (leaf instanceof LambdaExpressionTree lambda) {
            return declaredType(lambda.getParameters(), name);
        }
        return Optional.empty();
    }

    private static Optional<String> declaredType(List<? extends Tree> declarations, String name) {
        return declarations.stream()
                .filter(declaration -> declaration instanceof VariableTree variable
                        && name.equals(variable.getName().toString()))
                .map(declaration -> (VariableTree) declaration)
                .findFirst()
                .flatMap(RuleScanner::typeTextOf);
    }

    private static Optional<String> matchingName(VariableTree variable, String name) {
        return name.equals(variable.getName().toString()) ? typeTextOf(variable) : Optional.empty();
    }

    private static Optional<String> typeTextOf(VariableTree variable) {
        return Optional.ofNullable(variable.getType()).map(Tree::toString);
    }

    /** 一条守卫谓词：{@code missingNow} 为真时守卫分支是 then，否则是 else。 */
    private record Guard(RuleId rule, boolean missingNow) {}

    /** 收集条件里的守卫谓词；{@code negated} 记录上层 {@code !} 的翻转，复合条件下该翻转传到两侧（近似，宁多报不漏报）。 */
    private void collectGuards(Tree condition, boolean negated, List<Guard> guards) {
        if (condition instanceof ParenthesizedTree parenthesized) {
            collectGuards(parenthesized.getExpression(), negated, guards);
        } else if (condition instanceof UnaryTree unary && unary.getKind() == Tree.Kind.LOGICAL_COMPLEMENT) {
            collectGuards(unary.getExpression(), !negated, guards);
        } else if (condition instanceof BinaryTree binary) {
            collectGuards(binary.getLeftOperand(), negated, guards);
            collectGuards(binary.getRightOperand(), negated, guards);
        } else if (condition instanceof MethodInvocationTree invocation) {
            classifyGuard(invocation, negated, guards);
        }
    }

    private void classifyGuard(MethodInvocationTree invocation, boolean negated, List<Guard> guards) {
        String select = invocation.getMethodSelect().toString();
        if (OBJECTS_MISSING_WHEN_TRUE.contains(select)) {
            guards.add(new Guard(RuleId.SC005, true != negated));
        } else if (OBJECTS_MISSING_WHEN_FALSE.contains(select)) {
            guards.add(new Guard(RuleId.SC005, false != negated));
        } else if (invocation.getMethodSelect() instanceof MemberSelectTree memberSelect
                && isOptionalReceiver(memberSelect.getExpression())) {
            String name = memberSelect.getIdentifier().toString();
            if ("isEmpty".equals(name)) {
                guards.add(new Guard(RuleId.SC006, true != negated));
            } else if ("isPresent".equals(name)) {
                guards.add(new Guard(RuleId.SC006, false != negated));
            }
        }
    }

    /** Optional 归属只按语法事实判定：本单元声明为 Optional 的变量，或 Optional.of/ofNullable 的直接调用。 */
    private boolean isOptionalReceiver(ExpressionTree receiver) {
        if (receiver instanceof IdentifierTree identifier) {
            return optionalVariables.contains(identifier.getName().toString());
        }
        if (receiver instanceof MethodInvocationTree invocation) {
            return OPTIONAL_FACTORIES.contains(invocation.getMethodSelect().toString());
        }
        return false;
    }

    private static Set<String> optionalVariables(CompilationUnitTree unit) {
        Set<String> names = new HashSet<>();
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitVariable(VariableTree node, Void unused) {
                Tree declaredType = node.getType();
                String type = declaredType == null ? "" : declaredType.toString();
                if (type.startsWith("Optional") || type.startsWith("java.util.Optional")) {
                    names.add(node.getName().toString());
                }
                return super.visitVariable(node, unused);
            }
        }.scan(unit, null);
        return Set.copyOf(names);
    }

    /** 在 catch / null 守卫的子树里找“提出路”：throw、调用拒绝汇，或直接 {@code return new RefusalEvidence 实现(...)}。 */
    boolean reportsFailure(Tree subtree) {
        boolean[] found = {false};
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitThrow(ThrowTree node, Void unused) {
                found[0] = true;
                return null;
            }

            @Override
            public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
                if (reportsThroughCall(node)) {
                    found[0] = true;
                    return null;
                }
                return super.visitMethodInvocation(node, unused);
            }

            @Override
            public Void visitReturn(ReturnTree node, Void unused) {
                if (node.getExpression() instanceof NewClassTree creation
                        && refusalEvidenceIndex.isEvidence(creation, unit)) {
                    found[0] = true;
                    return null;
                }
                return super.visitReturn(node, unused);
            }
        }.scan(subtree, null);
        return found[0];
    }

    /**
     * 一次调用是否构成提出路。两条判定：
     * <ul>
     *   <li>调用 {@code Refusals} 的汇聚方法是唯一审计过的出口，与调用点命名无关，总是成立；</li>
     *   <li>名为拒绝汇的方法调用按名字放行，但同一个编译单元里该名字的声明若是空体，调用它等于什么都没做，
     *       不放行 —— 「一个空方法即可放行」正是这条规则要堵的漏。</li>
     * </ul>
     * 跨编译单元的拒绝汇名调用仍按名字放行，这是已写入 docs 的能力边界（语法层看不到别的文件的实现）。
     */
    private boolean reportsThroughCall(MethodInvocationTree invocation) {
        if (invocation.getMethodSelect() instanceof MemberSelectTree memberSelect
                && REFUSALS_RECEIVERS.contains(memberSelect.getExpression().toString())) {
            return true;
        }
        String name = invocationName(invocation);
        return isSinkName(name) && !emptySinkDeclarations.contains(name);
    }

    /** 本单元内「拒绝汇名 + 声明全是空体」的方法名；重载里只要有一个非空体，该名字就仍可放行。 */
    private static Set<String> collectEmptySinkDeclarations(CompilationUnitTree unit) {
        Map<String, Boolean> hasBody = new HashMap<>();
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitMethod(MethodTree node, Void unused) {
                String name = node.getName().toString();
                if (isSinkName(name)) {
                    boolean nonEmpty = node.getBody() != null && !node.getBody().getStatements().isEmpty();
                    hasBody.merge(name, nonEmpty, Boolean::logicalOr);
                }
                return super.visitMethod(node, unused);
            }
        }.scan(unit, null);
        Set<String> empty = new HashSet<>();
        hasBody.forEach((name, nonEmpty) -> {
            if (!nonEmpty) {
                empty.add(name);
            }
        });
        return Set.copyOf(empty);
    }

    static boolean isSinkName(String name) {
        if (SINK_NAMES.contains(name)) {
            return true;
        }
        return name.startsWith("refuse") && name.length() > "refuse".length()
                && Character.isUpperCase(name.charAt("refuse".length()));
    }

    static String invocationName(MethodInvocationTree node) {
        ExpressionTree select = node.getMethodSelect();
        if (select instanceof IdentifierTree identifier) {
            return identifier.getName().toString();
        }
        if (select instanceof MemberSelectTree memberSelect) {
            return memberSelect.getIdentifier().toString();
        }
        return "";
    }

    /**
     * 当前编译单元是否属于「上游包名前缀垫片 + javadoc 有 {@code upstream:} 行」，且该规则属于可豁免的三条。
     *
     * <p>产品代码（{@code dev/unimute/**}）永远返回 false：我们自己的代码不享受这条。
     */
    private boolean shimExempt(RuleId rule) {
        if (!SHIM_EXEMPT_RULES.contains(rule)) {
            return false;
        }
        String normalized = file.replace('\\', '/');
        boolean inShim = false;
        for (String root : GUARD_SHIM_ROOTS) {
            if (normalized.contains(root)) {
                inShim = true;
                break;
            }
        }
        if (!inShim || normalized.contains("dev/unimute/")) {
            return false;
        }
        return hasUpstreamLine();
    }

    /** 文件里有没有一行 {@code upstream:}——那是这条豁免唯一的凭据，没有它就不是垫片语义，是没看就返回。 */
    private boolean hasUpstreamLine() {
        java.nio.file.Path path = java.nio.file.Path.of(file);
        if (!java.nio.file.Files.isRegularFile(path)) {
            return false;
        }
        try {
            String source = java.nio.file.Files.readString(path, java.nio.charset.StandardCharsets.UTF_8);
            return java.util.regex.Pattern.compile("(?m)^\\s*\\*?\\s*upstream:(\\s|\\S)").matcher(source).find();
        } catch (java.io.IOException unreadable) {
            // 读不出来就当没有凭据：豁免要有证据，读不到文件不是豁免理由。
            throw new java.io.UncheckedIOException("读不出待检查的源文件，无法核实 upstream: 行: " + file, unreadable);
        }
    }

    private boolean abstained() {
        TreePath path = getCurrentPath();
        while (path != null) {
            Tree leaf = path.getLeaf();
            ModifiersTree modifiers = null;
            if (leaf instanceof MethodTree method) {
                modifiers = method.getModifiers();
            } else if (leaf instanceof ClassTree clazz) {
                modifiers = clazz.getModifiers();
            }
            if (modifiers != null) {
                for (AnnotationTree annotation : modifiers.getAnnotations()) {
                    if (annotation.getAnnotationType().toString().endsWith("ExplicitAbstain")) {
                        return true;
                    }
                }
            }
            if (leaf instanceof CompilationUnitTree) {
                return false;
            }
            path = path.getParentPath();
        }
        return false;
    }

    private static Tree.Kind nullComparisonKind(Tree condition) {
        if (condition instanceof BinaryTree binary) {
            if (isNullComparison(binary)) {
                return binary.getKind();
            }
            Tree.Kind left = nullComparisonKind(binary.getLeftOperand());
            if (left != null) {
                return left;
            }
            return nullComparisonKind(binary.getRightOperand());
        }
        if (condition instanceof ParenthesizedTree parenthesized) {
            return nullComparisonKind(parenthesized.getExpression());
        }
        return null;
    }

    private static boolean isNullComparison(BinaryTree binary) {
        if (binary.getKind() != Tree.Kind.EQUAL_TO && binary.getKind() != Tree.Kind.NOT_EQUAL_TO) {
            return false;
        }
        return binary.getRightOperand().getKind() == Tree.Kind.NULL_LITERAL
                || binary.getLeftOperand().getKind() == Tree.Kind.NULL_LITERAL;
    }

    private static boolean isSilentExit(StatementTree branch) {
        StatementTree statement = branch;
        if (branch instanceof BlockTree block && block.getStatements().size() == 1) {
            statement = block.getStatements().get(0);
        }
        if (statement instanceof ReturnTree returnTree) {
            return returnsDefaultValue(returnTree);
        }
        return statement instanceof ContinueTree || statement instanceof BreakTree;
    }

    private static boolean returnsDefaultValue(ReturnTree returnTree) {
        ExpressionTree expression = returnTree.getExpression();
        if (expression == null) {
            return true;
        }
        if (expression instanceof LiteralTree literal) {
            Object value = literal.getValue();
            if (value == null || Boolean.FALSE.equals(value)) {
                return true;
            }
            if (value instanceof Number number) {
                return number.doubleValue() == 0d;
            }
            return "".equals(value);
        }
        if (expression instanceof MethodInvocationTree invocation) {
            return EMPTY_FACTORIES.contains(invocation.getMethodSelect().toString());
        }
        return false;
    }

    private static boolean returnsDefault(Tree subtree) {
        boolean[] found = {false};
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitReturn(ReturnTree node, Void unused) {
                if (returnsDefaultValue(node)) {
                    found[0] = true;
                }
                return null;
            }
        }.scan(subtree, null);
        return found[0];
    }

    private static String describeCaught(CatchTree node) {
        return node.getParameter().getType() + " " + node.getParameter().getName();
    }

    /** 单类型 import 的简单名集合：`import a.b.Foo;` → `Foo`。static import 不算（它引入的是成员，不是类型）。 */
    private static Set<String> importedSimpleNames(CompilationUnitTree unit) {
        Set<String> names = new TreeSet<>();
        for (ImportTree importTree : unit.getImports()) {
            if (importTree.isStatic()) {
                continue;
            }
            Tree qualified = importTree.getQualifiedIdentifier();
            if (qualified instanceof MemberSelectTree select && !(select.getIdentifier().contentEquals("*"))) {
                names.add(select.getIdentifier().toString());
            }
        }
        return names;
    }

    /** 通配符 import 的包：`import a.b.*;` → `a.b`。 */
    private static Set<String> wildcardImportedPackages(CompilationUnitTree unit) {
        Set<String> packages = new TreeSet<>();
        for (ImportTree importTree : unit.getImports()) {
            if (importTree.isStatic()) {
                continue;
            }
            Tree qualified = importTree.getQualifiedIdentifier();
            if (qualified instanceof MemberSelectTree select && select.getIdentifier().contentEquals("*")) {
                String text = select.getExpression().toString();
                packages.add(text);
            }
        }
        return packages;
    }

    // ------------------------------------------------------------------ SC010

    /**
     * SC010：本包存在同名类型且本文件确实 import 了另一个包的同名类型（import 被同包类静默盖住）才判红；
     * 有 import 但本包无同名、写全限定名、以及垫片包一律不判。
     *
     * <p>为什么必须单列一条：`import` 会被**同包同名类**遮蔽，而 javac 报错只说 `location: class X`，
     * 读者看不出「你用的其实是另一个 X」；反过来，靠通配符 import 才能编译的裸名，改动一个包里新增的同名类
     * 就会静默改掉落点。两种形态在编译期都不响，所以只能在这里判。
     *
     * <p>只判**类型位置**上的裸名（继承、字段/参数/返回类型、new、强转、instanceof、注解、泛型参数、数组元素）：
     * 在那里出现的名字本来就只能是类型，这条判据不会把它们与同名的变量混淆。
     */
    @Override
    public Void visitClass(ClassTree node, Void unused) {
        judgeTypePosition(node.getExtendsClause());
        node.getImplementsClause().forEach(this::judgeTypePosition);
        node.getPermitsClause().forEach(this::judgeTypePosition);
        return super.visitClass(node, unused);
    }

    @Override
    public Void visitNewClass(NewClassTree node, Void unused) {
        judgeTypePosition(node.getIdentifier());
        // SC011 的第二半：数据表条目必须自带来源指纹（同一方法里判两件事：类型位置与身份指纹）。
        // Entry(modId, artifact, sha256, evidence) 四个实参缺一不可，后两个的形态要机器可判：
        // sha256 是 64 位小写十六进制、证据至少 MIN_IDENTITY_EVIDENCE 字。运行期构造器也校验同一件事，
        // 这里再加一道静态的：让「新族出现时随手加一个名字」在构建期就红。
        if (inIdentityTable() && IDENTITY_ENTRY_TYPE.equals(simpleNameOf(node.getIdentifier().toString()))) {
            judgeIdentityEntry(node);
        }
        return super.visitNewClass(node, unused);
    }

    @Override
    public Void visitNewArray(NewArrayTree node, Void unused) {
        judgeTypePosition(node.getType());
        return super.visitNewArray(node, unused);
    }

    @Override
    public Void visitTypeCast(TypeCastTree node, Void unused) {
        judgeTypePosition(node.getType());
        return super.visitTypeCast(node, unused);
    }

    @Override
    public Void visitInstanceOf(InstanceOfTree node, Void unused) {
        judgeTypePosition(node.getType());
        return super.visitInstanceOf(node, unused);
    }

    @Override
    public Void visitAnnotation(AnnotationTree node, Void unused) {
        judgeTypePosition(node.getAnnotationType());
        return super.visitAnnotation(node, unused);
    }

    @Override
    public Void visitParameterizedType(ParameterizedTypeTree node, Void unused) {
        judgeTypePosition(node.getType());
        node.getTypeArguments().forEach(this::judgeTypePosition);
        return super.visitParameterizedType(node, unused);
    }

    @Override
    public Void visitArrayType(ArrayTypeTree node, Void unused) {
        judgeTypePosition(node.getType());
        return super.visitArrayType(node, unused);
    }

    /** 剥掉数组/泛型/注解包装，只留下最内层的类型树。 */
    private void judgeTypePosition(Tree typeTree) {
        Tree current = typeTree;
        while (true) {
            if (current instanceof ArrayTypeTree array) {
                current = array.getType();
            } else if (current instanceof ParameterizedTypeTree parameterized) {
                current = parameterized.getType();
            } else if (current instanceof AnnotatedTypeTree annotated) {
                current = annotated.getUnderlyingType();
            } else {
                break;
            }
        }
        if (current instanceof IdentifierTree identifier) {
            judgeBareTypeName(identifier, identifier.getName().toString());
        }
        // MemberSelectTree 是**全限定名**（`dev.unimute.x.Foo`）或嵌套类型引用——那正是本规则要求写出来的形态，不判。
    }

    private void judgeBareTypeName(IdentifierTree node, String name) {
        String packageName = unit.getPackageName() == null ? "" : unit.getPackageName().toString();
        if (shimPackage(packageName)) {
            // 垫片包按上游形态写：那里的裸名是**上游自己的**嵌套类型用法（`ILaunchPluginService.Phase`），
            // 与我们某个包里恰好同名的类型无关。整包豁免，见 CREW 的「谁提供类，三分」。
            return;
        }
        if (!publicTypes.declaredIn(name, packageName)) {
            // 本包没有同名类型时，裸名要么是 import 进来的（写明了要哪一个），要么根本编译不过——都不该报。
            return;
        }
        if (!importedSimpleNames.contains(name)) {
            // 本包有同名类型、但本文件没 import 另一个包的同名类：裸名只能指本包那一个（`VersionRange` 在自己
            // 文件里就是这么用的），作用域里没有第二个候选，也就没有遮蔽。这一条是判据的关键——少了它，
            // 凡是「我们某个包里有个类、恰好与第三方同名」都会中招（`depend/VersionRange` 对 maven 的
            // `VersionRange`、`inject/AtReader` 对 Mixin 的 `InjectionPoint`），正是第一版被叫停的形状。
            return;
        }
        if (fullNameConflicts(name, packageName).isEmpty()) {
            // 本包有同名类型、但别的包里没有同名 public 类：没有第二个候选，不构成歧义。
            return;
        }
        List<String> declaredAt = fullNameConflicts(name, packageName);
        report(
                RuleId.SC010,
                node,
                "[SC010] 本包裸名引用了另一个包的类：" + name + "（使用处 " + file + ":" + lineOf(node)
                        + "；声明处 " + String.join(", ", declaredAt) + "；本包也有同名类型，import 的那一个被遮蔽了）"
                        + System.lineSeparator() + "正确写法：import " + declaredAt.get(0) + "; 或写全限定名"
                        + System.lineSeparator()
                        + "为什么：同包类会遮蔽 import；javac 只会说 location: class " + name);
    }

    /** 垫片包：这些目录下的类按上游形态写，裸名用得多且合法，整包豁免。 */
    private static boolean shimPackage(String packageName) {
        String path = packageName.replace('.', '/');
        for (String root : SHIM_ROOTS) {
            if ((path + "/").startsWith(root)) {
                return true;
            }
        }
        return false;
    }

    /** 别的包里与本包同名的 public 类型全名；空表示没有第二个候选。 */
    private List<String> fullNameConflicts(String name, String packageName) {
        return publicTypes.packagesOtherThan(name, packageName).isEmpty()
                ? List.of()
                : publicTypes.declarationsOutside(name, packageName);
    }

    private long lineOf(Tree tree) {
        long position = trees.getSourcePositions().getStartPosition(unit, tree);
        return unit.getLineMap().getLineNumber(position);
    }

    private void report(RuleId rule, Tree tree, String message) {
        SourcePositions positions = trees.getSourcePositions();
        long position = positions.getStartPosition(unit, tree);
        long line = unit.getLineMap().getLineNumber(position);
        long column = unit.getLineMap().getColumnNumber(position);
        findings.add(new Finding(rule, file, line, column, message));
    }

    /**
     * 跨编译单元的 sealed 类型索引：sealed 类型全名 → permitted 子类型全名集合。
     *
     * <p>索引由 {@link StaticCheckRunner} 在解析完全部单元后一次性构建（单个单元看不出「这个接口是不是 sealed、
     * 有哪些 permitted 子类型」）。构建结果按全名排序、permitted 集合去重排序，与文件遍历顺序无关。
     *
     * <p>permitted 子类型有任何一个解析不到时，该 sealed 类型整体不进索引：覆盖度不可判定，就不做判定
     * （不确定时默认拒绝，而不是猜一个覆盖集）。
     *
     * <p>覆盖判定沿 permitted 边传递展开：一个 case 标签覆盖的类型是「标签类型自身 ∪ 它的全部传递子类型」，
     * 因此 {@code case Step other ->} 这种父类型兜底算覆盖 {@code Step} 的全部子类型。
     */
    static final class SealedIndex {

        record SealedType(String fqn, String packageName, String relativeName, List<String> permitted) {

            String simpleName() {
                int dot = fqn.lastIndexOf('.');
                return dot < 0 ? fqn : fqn.substring(dot + 1);
            }
        }

        private record Declaration(String fqn, String packageName, String relativeName, ClassTree clazz) {}

        private final List<SealedType> types;
        /** 索引里全部声明的全名（含非 sealed 的 permitted 子类型），用于把 case 标签解析成全名。 */
        private final List<String> declaredTypes;
        /** sealed 类型全名 → 可判定的 permitted 子类型全名；只收解析完整的 sealed 类型，展开时不会走出索引。 */
        private final Map<String, List<String>> permittedByFqn;

        private SealedIndex(List<SealedType> types, List<String> declaredTypes, Map<String, List<String>> permittedByFqn) {
            this.types = types;
            this.declaredTypes = declaredTypes;
            this.permittedByFqn = permittedByFqn;
        }

        static SealedIndex empty() {
            return new SealedIndex(List.of(), List.of(), Map.of());
        }

        static SealedIndex of(List<CompilationUnitTree> units) {
            List<Declaration> declarations = new ArrayList<>();
            for (CompilationUnitTree unit : units) {
                String packageName = packageName(unit);
                for (Tree type : unit.getTypeDecls()) {
                    if (type instanceof ClassTree clazz) {
                        collect(clazz, packageName, "", declarations);
                    }
                }
            }
            Set<String> declared = new TreeSet<>();
            for (Declaration declaration : declarations) {
                declared.add(declaration.fqn());
            }
            Map<String, SealedType> byFqn = new TreeMap<>();
            for (Declaration declaration : declarations) {
                if (declaration.clazz().getModifiers().getFlags().contains(Modifier.SEALED)) {
                    permittedNames(declaration, declared).ifPresent(permitted -> byFqn.put(
                            declaration.fqn(),
                            new SealedType(
                                    declaration.fqn(),
                                    declaration.packageName(),
                                    declaration.relativeName(),
                                    permitted)));
                }
            }
            Map<String, List<String>> permittedByFqn = new TreeMap<>();
            for (SealedType type : byFqn.values()) {
                permittedByFqn.put(type.fqn(), type.permitted());
            }
            return new SealedIndex(
                    List.copyOf(byFqn.values()), List.copyOf(declared), Map.copyOf(permittedByFqn));
        }

        /** 声明文本对应的 sealed 类型；解析不到或有歧义（多个同名候选）时为空，即不判定。 */
        Optional<SealedType> resolve(Optional<String> declaredTypeText, CompilationUnitTree unit) {
            String packageName = packageName(unit);
            List<String> imports = imports(unit);
            return declaredTypeText
                    .map(SealedIndex::normalizeType)
                    .filter(declared -> !declared.isEmpty())
                    .flatMap(declared -> single(types.stream()
                            .filter(type -> visibleAs(type, declared, packageName, imports))
                            .toList()));
        }

        /**
         * 覆盖判定的计量单位：本 sealed 层级里的**叶子**子类型（自身没有 permitted 子类型）。完整性要求每个叶子
         * 都被某个标签覆盖；中间节点不单独计入「已覆盖」，因为覆盖中间节点就等于覆盖它展开的全部叶子。
         *
         * <p>嵌套 sealed 因此不会再把中间节点报成「缺失分支」：{@code Tree permits Leaf, Group} 且
         * {@code Group extends Tree permits Pair, Single} 时，逐叶子列出 {@code Leaf / Pair / Single} 即穷尽。
         */
        List<String> leaves(SealedType sealed) {
            Set<String> reached = new TreeSet<>(sealed.permitted());
            Deque<String> pending = new ArrayDeque<>(sealed.permitted());
            while (!pending.isEmpty()) {
                for (String child : permittedByFqn.getOrDefault(pending.removeFirst(), List.of())) {
                    if (reached.add(child)) {
                        pending.addLast(child);
                    }
                }
            }
            return reached.stream()
                    .filter(fqn -> permittedByFqn.getOrDefault(fqn, List.of()).isEmpty())
                    .toList();
        }

        /**
         * case 标签覆盖到的叶子子类型全名集合：标签类型自身 ∪ 它沿 permitted 边传递展开的全部子类型，
         * 再与叶子集合求交。
         *
         * <p>标签既可能是某个叶子子类型，也可能是它们之上的父类型（{@code case Step other}）。
         * 候选只保留「能覆盖到本 sealed 层级某个叶子子类型」的声明，外部类型
         * （{@code java.lang.String}、索引外的第三方类型）因此天然得到空集：它覆盖不到任何叶子子类型。
         * 解析不到或有歧义（多个同名候选都能覆盖）时同样按空集处理。
         */
        Set<String> coveredPermitted(SealedType sealed, Optional<String> labelTypeText, CompilationUnitTree unit) {
            String packageName = packageName(unit);
            List<String> imports = imports(unit);
            Set<String> leaves = Set.copyOf(leaves(sealed));
            Optional<String> labelType = labelTypeText
                    .map(SealedIndex::normalizeType)
                    .filter(declared -> !declared.isEmpty())
                    .flatMap(declared -> single(declaredTypes.stream()
                            .filter(fqn -> namesMatch(fqn, declared, packageName, imports))
                            .filter(fqn -> descendants(fqn).stream().anyMatch(leaves::contains))
                            .toList()));
            Set<String> covered = new TreeSet<>();
            labelType.ifPresent(fqn -> descendants(fqn).stream()
                    .filter(leaves::contains)
                    .forEach(covered::add));
            return Set.copyOf(covered);
        }

        /** 类型全名 + 沿 permitted 边传递展开的全部子类型全名；索引用尽的边即止，不会走出索引。 */
        private Set<String> descendants(String fqn) {
            Set<String> reached = new TreeSet<>();
            Deque<String> pending = new ArrayDeque<>();
            pending.add(fqn);
            while (!pending.isEmpty()) {
                String current = pending.removeFirst();
                if (reached.add(current)) {
                    pending.addAll(permittedByFqn.getOrDefault(current, List.of()));
                }
            }
            return reached;
        }

        /** 唯一候选才算判定得出来；零个或多个都返回空。 */
        private static <T> Optional<T> single(List<T> candidates) {
            return candidates.size() == 1 ? Optional.of(candidates.get(0)) : Optional.empty();
        }

        private static Optional<List<String>> permittedNames(Declaration sealed, Set<String> declared) {
            List<? extends Tree> explicit = sealed.clazz().getPermitsClause();
            if (explicit.isEmpty()) {
                List<String> nested = new ArrayList<>();
                for (Tree member : sealed.clazz().getMembers()) {
                    if (member instanceof ClassTree type) {
                        nested.add(sealed.fqn() + "." + type.getSimpleName());
                    }
                }
                List<String> sorted = List.copyOf(new TreeSet<>(nested));
                return sorted.isEmpty() ? Optional.empty() : Optional.of(sorted);
            }
            List<Optional<String>> resolved = explicit.stream()
                    .map(permit -> resolvePermit(permit.toString(), sealed, declared))
                    .toList();
            List<String> complete = resolved.stream().flatMap(Optional::stream).toList();
            if (complete.size() != resolved.size()) {
                return Optional.empty();
            }
            return Optional.of(List.copyOf(new TreeSet<>(complete)));
        }

        private static Optional<String> resolvePermit(String name, Declaration sealed, Set<String> declared) {
            String text = name.replace(" ", "");
            List<String> candidates = new ArrayList<>();
            candidates.add(text);
            for (String prefix : new String[] {sealed.packageName(), sealed.fqn(), enclosing(sealed.fqn())}) {
                if (!prefix.isEmpty()) {
                    candidates.add(prefix + "." + text);
                }
            }
            Optional<String> direct = candidates.stream().filter(declared::contains).findFirst();
            if (direct.isPresent()) {
                return direct;
            }
            String simple = text.substring(text.lastIndexOf('.') + 1);
            return single(declared.stream()
                    .filter(fqn -> fqn.equals(simple) || fqn.endsWith("." + simple))
                    .toList());
        }

        private static void collect(
                ClassTree clazz, String packageName, String enclosingRelative, List<Declaration> out) {
            String simple = clazz.getSimpleName().toString();
            String relative = simple.isEmpty() ? enclosingRelative : join(enclosingRelative, simple);
            if (!simple.isEmpty()) {
                out.add(new Declaration(join(packageName, relative), packageName, relative, clazz));
            }
            for (Tree member : clazz.getMembers()) {
                if (member instanceof ClassTree nested) {
                    collect(nested, packageName, relative, out);
                }
            }
        }

        private static boolean visibleAs(SealedType type, String declared, String packageName, List<String> imports) {
            if (declared.equals(type.fqn())) {
                return true;
            }
            if (packageName.equals(type.packageName())
                    && (declared.equals(type.relativeName()) || declared.equals(type.simpleName()))) {
                return true;
            }
            for (String candidate : importedCandidates(declared, imports)) {
                if (candidate.equals(type.fqn())) {
                    return true;
                }
            }
            return false;
        }

        private static boolean namesMatch(String fqn, String declared, String packageName, List<String> imports) {
            if (declared.equals(fqn)) {
                return true;
            }
            if (!packageName.isEmpty() && (packageName + "." + declared).equals(fqn)) {
                return true;
            }
            // 裸名与**限定嵌套名**都靠这一条：permits 给的是全限定名 Outer.Inner.Item，
            // 而 case 标签在声明方眼里只能写成 Inner.Item（Outer 那一段在作用域里是隐式的）。
            // 曾经这里要求 !declared.contains(".")，于是带外层类型名的标签永远解析不到——
            // 表现为「模组/我们自己的代码明明覆盖了全部分支，闸门却说少了」。
            // 反方向仍有闸：permits 列了而 case 没写的类型，任何写法都匹配不上，照样报 SC007。
            if (fqn.endsWith("." + declared)) {
                return true;
            }
            for (String candidate : importedCandidates(declared, imports)) {
                if (candidate.equals(fqn)) {
                    return true;
                }
            }
            return false;
        }

        /** 按 import 把声明文本展开成可能的全名：显式导入、外层类型导入、按需导入。 */
        private static List<String> importedCandidates(String declared, List<String> imports) {
            List<String> candidates = new ArrayList<>();
            for (String imported : imports) {
                if (imported.endsWith(".*")) {
                    candidates.add(imported.substring(0, imported.length() - 2) + "." + declared);
                    continue;
                }
                candidates.add(imported);
                candidates.add(imported + "." + declared);
                int dot = imported.lastIndexOf('.');
                if (dot < 0) {
                    continue;
                }
                String simple = imported.substring(dot + 1);
                if (declared.startsWith(simple + ".")) {
                    candidates.add(imported + declared.substring(simple.length()));
                }
            }
            return candidates;
        }

        private static String normalizeType(String text) {
            String type = text.replaceAll("\\s+", "");
            int generic = type.indexOf('<');
            if (generic >= 0) {
                type = type.substring(0, generic);
            }
            type = type.replace("[]", "").replace("...", "");
            return type;
        }

        private static String packageName(CompilationUnitTree unit) {
            return unit.getPackageName() == null ? "" : unit.getPackageName().toString();
        }

        private static List<String> imports(CompilationUnitTree unit) {
            List<String> imports = new ArrayList<>();
            unit.getImports().forEach(imported -> imports.add(imported.getQualifiedIdentifier().toString()));
            return imports;
        }

        private static String enclosing(String fqn) {
            int dot = fqn.lastIndexOf('.');
            return dot < 0 ? "" : fqn.substring(0, dot);
        }

        private static String join(String prefix, String name) {
            return prefix.isEmpty() ? name : prefix + "." + name;
        }
    }

    /**
     * SC011 的判据词表：语料里读出来的模组 id 与显示名（`rules/mod-identity.tsv`）。
     *
     * <p>词表落成文件而不是写死在规则里，是为了让「哪些字面量算身份」本身可复核：每一行都带制品名与
     * 发布制品的 sha256（见 `tools/modidentity/scan.py`）。规则侧只负责比对，不再维护第二份名单——
     * 两份名单就是这条规则要拦的那种形态。
     *
     * <p><b>读不到就抛，不许当成空词表</b>：空词表会让这条规则永远不命中，而它看起来仍在「通过」。
     * 用持有者类延迟加载，是为了不让 {@link RuleScanner} 的类初始化依赖工作目录（那只会在
     * 类初始化探针里炸得很远）。
     */
    private static final class IdentityVocabulary {

        /** 字面量值 → 身份种类（模组 id / 模组名）。 */
        static final java.util.Map<String, String> ENTRIES = load();

        private IdentityVocabulary() {}

        private static java.util.Map<String, String> load() {
            java.nio.file.Path path = java.nio.file.Path.of(IDENTITY_VOCAB_FILE);
            if (!java.nio.file.Files.isRegularFile(path)) {
                throw new IllegalStateException(
                        "SC011 的身份词表缺失: " + path.toAbsolutePath()
                                + " —— 用 `python tools/modidentity/scan.py` 从语料生成；"
                                + "空词表会让这条规则永远不命中，所以这里拒绝在缺表时给结论");
            }
            java.util.Map<String, String> vocabulary = new java.util.LinkedHashMap<>();
            List<String> lines;
            try {
                lines = java.nio.file.Files.readAllLines(path, java.nio.charset.StandardCharsets.UTF_8);
            } catch (java.io.IOException failure) {
                throw new IllegalStateException("SC011 的身份词表读不出来: " + path.toAbsolutePath(), failure);
            }
            for (int index = 1; index < lines.size(); index++) {
                String line = lines.get(index);
                if (line.isBlank()) {
                    continue;
                }
                String[] columns = line.split("	", -1);
                if (columns.length < 2) {
                    throw new IllegalStateException("身份词表第 " + (index + 1) + " 行列数不足: " + line);
                }
                if (columns[2].contains("#provides")) {
                    // provides 是能力声明，不是制品身份：fabric-api 就 provides "fabric"，而 "fabric"
                    // 在我们的代码里是**加载器名**。把它收进词表只会逼人加豁免，而豁免是这条规则要堵的口子。
                    // 真正的模组 id 仍由它自己的制品那一行覆盖（例：oculus provides "iris"，而 iris 另有一行）。
                    continue;
                }
                if (!columns[0].isBlank()) {
                    vocabulary.putIfAbsent(columns[0], "模组 id");
                }
                if (!columns[1].isBlank()) {
                    vocabulary.putIfAbsent(columns[1], "模组名");
                }
            }
            if (vocabulary.isEmpty()) {
                throw new IllegalStateException("身份词表是空的: " + path.toAbsolutePath()
                        + " —— 空词表让 SC011 永远不命中，与「没有违规」长得一模一样");
            }
            return java.util.Collections.unmodifiableMap(vocabulary);
        }
    }
}
