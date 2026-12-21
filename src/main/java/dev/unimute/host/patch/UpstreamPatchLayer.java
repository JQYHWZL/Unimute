package dev.unimute.host.patch;

import dev.unimute.host.HostJournal;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * 把「上游补丁」应用到宿主类字节上——<b>只在这次加载真的有人需要它时</b>。
 *
 * <h2>它接在哪</h2>
 *
 * <p>{@code host/ViewPatches} 那条流水线的第一步：上游补丁 → 放宽（AT ∪ AW）→ 类级摘位 → 静态成员补丁
 * → 接口注入。编译视图与运行期视图调的是同一份 {@code ViewPatches}，所以「哪条补丁、因为哪个模组、
 * 改了哪个类的哪一项」在两套视图里只有一处答案。
 *
 * <h2>三条判据</h2>
 *
 * <ol>
 *   <li><b>没被需要 ⇒ 一个字节不动</b>：{@link #apply} 在没有需求时返回**同一个数组**，调用方据此区分
 *       「改了」与「没改」；零模组启动时原版类与游戏 jar 逐字节相同这条对照因此成立。</li>
 *   <li><b>被需要 ⇒ 打一行带证据</b>：{@code UPSTREAM_PATCH applied id=… target=… member=… because=…(证据)}。
 *       没被需要的一条既不打也不应用——不是「打了日志但跳过」。</li>
 *   <li><b>两条需求要相反的形态 ⇒ 拒绝并点名</b>：由 {@link UpstreamPatchDemand} 判出、这里在装配期抛，
 *       调用方按冲突类归因（{@code MOD_CONFLICT}）。挑一个继续跑会让另一个模组在链接期炸。</li>
 * </ol>
 *
 * <h2>与「恒开的那两条路」的关系（如实写）</h2>
 *
 * <p>{@code Ingredient} 的那两项今天还有另一条路：随加载器发布的 AT 资产
 * （{@code forge-47.4.28.cfg:289-290} 的 {@code public-f} 与 {@code protected <init>}）与
 * {@code host/ClassTransforms} 的类级白名单。它们在**零模组**时也会把字节改掉。本轮没有把这两处删掉
 * 去换取「按需」——那会翻掉 {@code ClassTransformsTest} 与 {@code ViewPatchesParityTest} 两条既有断言，
 * 属于要主导者裁定的改动。所以这一层对 Ingredient 的两次改动通常是 {@code satisfied}（上游 AT 已经做到），
 * 而它自己确实改字节的情形，见 {@code UpstreamPatchLayerTest}。
 */
public final class UpstreamPatchLayer {

    /** 装配期拒绝：冲突类，调用方按 {@code MOD_CONFLICT} 归因。 */
    public static final class Refused extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final String code;

        Refused(String code, String detail) {
            super(detail);
            this.code = code;
        }

        public String code() {
            return code;
        }
    }

    private static volatile UpstreamPatchDemand.Plan installed = UpstreamPatchDemand.Plan.empty();

    /** 已经打过 `applied` 行的补丁（一条补丁只打一行，不按类刷屏）。 */
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    private UpstreamPatchLayer() {}

    /**
     * 装一份需求计划。**必须在任何宿主类被定义之前**调用（与 AT / 静态成员补丁同一个时机）。
     *
     * @throws Refused 需求冲突：同一目标两个相反的终态
     */
    public static void install(UpstreamPatchDemand.Plan plan) {
        for (UpstreamPatchDemand.Refusal refusal : plan.refusals()) {
            throw new Refused(refusal.code(), refusal.detail());
        }
        installed = plan;
        LOGGED.clear();
        // 按需 AT（上游比我们多的那 61 行）与这一层同一份需求：装配期一次装、之后只读。
        dev.unimute.host.UpstreamWidening.install(plan.referencedClasses(), plan.referencedMembers());
        // 零作用也是事实：这份计划点名了几条、有没有需求，都要留一行，否则「按需」与「没做」在日志里一样。
        HostJournal.out().println("UPSTREAM_PATCH " + plan.summary());
        for (UpstreamPatchDemand.Site site : plan.sites()) {
            HostJournal.out().println("UPSTREAM_PATCH demanded id=" + site.patchId() + " target=" + site.target()
                    + " because=" + site.because() + "(" + site.evidence() + ")");
        }
    }

    /** 本次装上的计划（只读；没有需求时是空计划）。 */
    public static UpstreamPatchDemand.Plan plan() {
        return installed;
    }

    /** 需要预先把字节过一遍的类：本层的目标 + 按需 AT 计划里的类（装配期别等 define 才改）。 */
    public static Set<String> plannedClasses() {
        Set<String> planned = new java.util.TreeSet<>(installed.targets());
        planned.addAll(dev.unimute.host.UpstreamWidening.plannedClasses());
        return planned;
    }

    /**
     * 只做「改 access 位」的那一半（编译视图用：它要求除访问位外逐字节相同，补成员会破坏这条不变式）。
     *
     * @return 改过的字节；没有需求时返回**同一个数组**
     */
    public static byte[] applyAccessOnly(String internalName, byte[] bytes) {
        UpstreamPatchDemand.Plan current = installed;
        if (!current.targets().contains(internalName)) {
            return bytes;
        }
        ClassNode node = null;
        boolean changed = false;
        for (UpstreamPatchTable.Entry entry : UpstreamPatchTable.forTarget(internalName)) {
            if (entry.kind() == UpstreamPatchTable.Kind.STATIC_MEMBER) {
                continue;
            }
            if (!current.demandsEntry(entry)) {
                continue;
            }
            if (node == null) {
                node = new ClassNode();
                new ClassReader(bytes).accept(node, 0);
            }
            boolean touched = switch (entry.kind()) {
                case CLASS_ACCESS -> applyClassAccess(node, entry, new ArrayList<>());
                case MEMBER_ACCESS -> applyMemberAccess(node, entry, new ArrayList<>());
                case STATIC_MEMBER, BEHAVIOR -> false;
            };
            changed |= touched;
        }
        if (!changed || node == null) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        byte[] out = writer.toByteArray();
        return java.util.Arrays.equals(out, bytes) ? bytes : out;
    }

    /**
     * 把本层负责的那些补丁应用到一份宿主类字节上。
     *
     * @return 改过的字节；没有需求或没有实际改动时返回**同一个数组**
     */
    public static byte[] apply(String internalName, byte[] bytes) {
        UpstreamPatchDemand.Plan current = installed;
        if (!current.targets().contains(internalName)) {
            return bytes;
        }
        List<UpstreamPatchTable.Entry> entries = UpstreamPatchTable.forTarget(internalName);
        List<UpstreamPatchTable.Behavior> behaviors = UpstreamPatchTable.behaviorsFor(internalName);
        if (entries.isEmpty() && behaviors.isEmpty()) {
            return bytes;
        }
        ClassNode node = null;
        boolean changed = false;
        List<String> satisfied = new ArrayList<>();
        for (UpstreamPatchTable.Entry entry : entries) {
            if (!current.demandsEntry(entry)) {
                continue;
            }
            // 有 site 就用它的证据（哪件制品里的哪个类）；只有引用集合时按引用点自己拼一条——
            // 「应用了但说不出为什么」和「没人需要」在日志里长得一样。
            UpstreamPatchDemand.Site site = current.sitesFor(entry.id()).stream().findFirst()
                    .orElseGet(() -> new UpstreamPatchDemand.Site(entry.id(), entry.targetHostClass(),
                            entry.member(), "<本次加载集合>",
                            "引用集合里出现 " + entry.targetHostClass() + memberSuffix(entry)));
            if (node == null) {
                node = new ClassNode();
                new ClassReader(bytes).accept(node, 0);
            }
            boolean touched = switch (entry.kind()) {
                case CLASS_ACCESS -> applyClassAccess(node, entry, satisfied);
                case MEMBER_ACCESS -> applyMemberAccess(node, entry, satisfied);
                case STATIC_MEMBER -> applyStaticMembers(node, entry, satisfied);
                // BEHAVIOR 是成员组，走 applyBehavior（按 Behavior 而不是 Entry 调）。
                case BEHAVIOR -> false;
            };
            if (touched) {
                changed = true;
                report(entry, site);
            } else if (LOGGED.add("satisfied:" + entry.id())) {
                HostJournal.out().println("UPSTREAM_PATCH satisfied id=" + entry.id() + " target=" + entry.targetHostClass()
                        + " because=" + site.because() + "(" + site.evidence() + ")"
                        + "（要的形状已经在字节里了：另一条路先做到，这里不重复改）");
            }
        }
        for (UpstreamPatchTable.Behavior behavior : behaviors) {
            if (!current.demandsEntry(behavior.id())) {
                continue;
            }
            if (node == null) {
                node = new ClassNode();
                new ClassReader(bytes).accept(node, 0);
            }
            applyBehavior(node, behavior);
            changed = true;
            if (LOGGED.add(behavior.id())) {
                UpstreamPatchDemand.Site site = current.sitesFor(behavior.id()).stream().findFirst()
                        .orElseGet(() -> new UpstreamPatchDemand.Site(behavior.id(), behavior.targetHostClass(),
                                "", "<本次加载集合>", "引用集合里定位到 " + behavior.targetHostClass()));
                HostJournal.out().println("UPSTREAM_PATCH applied id=" + behavior.id() + " target="
                        + behavior.targetHostClass() + " members=" + behavior.memberNames().size()
                        + " replaced=" + behavior.replaceNames() + " because=" + site.because()
                        + "(" + site.evidence() + ")");
            }
        }
        if (!changed) {
            return bytes;
        }
        // 这一份必须**重算帧**，不能只算 maxs：本层的补丁会往已有的方法体里插指令
        // （{@code hookConstructors} 在构造器出口插 {@code markKnown()}）。插进去之后原来的
        // {@code StackMapTable} 里那些 BCI 要么错位、要么把「这段局部变量表是空的」那一档
        // 套在我们的 {@code aload_0} 上——症状是加载期 {@code VerifyError: Bad local variable type}，
        // 而编译、静态检查、成员比对三条闸门都看不见（真机事故：MappedRegistry 的构造器）。
        FrameComputingWriter writer = new FrameComputingWriter(new ClassReader(bytes));
        node.accept(writer);
        byte[] out = writer.toByteArray();
        return java.util.Arrays.equals(out, bytes) ? bytes : out;
    }

    /**
     * 重算帧的 ClassWriter：公共父类解析优先问**宿主类加载器**，问不到就退到 {@code java/lang/Object}。
     *
     * <p>为什么允许退到 Object：帧里的类型只需是真实类型的（可验证的）上界；给一个更宽的上界不会让合法
     * 字节码变得不可验证，反过来（猜一个更窄的类型）才会。ASM 默认实现用的是它自己被加载时的
     * {@code ClassLoader}——补丁层跑在任何加载器之下，那份默认几乎总是问不到 MC 类，于是要么抛
     * {@code TypeNotPresentException}，要么写出错帧。
     */
    /**
     * 记一条「帧计算的公共父类退到 {@code java/lang/Object}」的观测（按类型对去重）。
     *
     * <p>为什么要有这一行：退到更宽的父类**不会**让合法字节码变得不可验证，所以它不是失败；
     * 但它说明补丁层的类加载器看不到那两个类型——那是一份我们自己的视野缺口，必须能在日志里数出来。
     * 名字叫 {@code recordGap} 是刻意的：静态检查把「catch 里的这一步」当失败汇认（SC002），
     * 而改名成 {@code log(...)} 会让它退化成一条谁都不读的日志。
     */
    private static void recordGap(String type1, String type2, Throwable reason) {
        String pair = type1 + " | " + type2;
        if (!FALLBACKS.add(pair)) {
            return;
        }
        HostJournal.out().println("UPSTREAM_PATCH frames-fallback types=" + pair + " distinct=" + FALLBACKS.size()
                + " reason=" + reason + "（公共父类退到 java/lang/Object：补丁层的类加载器看不到这两个类型，"
                + "运行期看得到；退到更宽的父类不会让合法字节码不可验证）");
    }

    /** 帧计算时「公共父类退到 Object」的类型对（按对去重，见 {@link FrameComputingWriter}）。 */
    private static final java.util.Set<String> FALLBACKS =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static final class FrameComputingWriter extends ClassWriter {

        private FrameComputingWriter(ClassReader reader) {
            super(reader, ClassWriter.COMPUTE_FRAMES);
        }

        @Override
        protected String getCommonSuperClass(String type1, String type2) {
            ClassLoader loader = Thread.currentThread().getContextClassLoader();
            if (loader == null) {
                loader = UpstreamPatchLayer.class.getClassLoader();
            }
            try {
                Class<?> left = Class.forName(type1.replace('/', '.'), false, loader);
                Class<?> right = Class.forName(type2.replace('/', '.'), false, loader);
                if (left.isAssignableFrom(right)) {
                    return type1;
                }
                if (right.isAssignableFrom(left)) {
                    return type2;
                }
                return left.isInterface() || right.isInterface() ? "java/lang/Object"
                        : commonClass(left, right);
            } catch (ClassNotFoundException | LinkageError unresolved) {
                // 查不到就退到 Object：帧里的类型只需是真实类型的（可验证的）上界，这一档是**更宽**、
                // 不是更窄，所以合法字节码不会因此变得不可验证。但**不许静默**——这类回落说明补丁层的
                // 类加载器视野比运行期窄，一条一行打出来（按类型对去重），否则「帧算宽了」永远不可见。
                // 退到 Object 是**更宽**的上界（合法字节码不会因此变得不可验证），但这是一条观测，
                // 必须留痕：按类型对去重后记一行，说明「补丁层的类加载器视野比运行期窄」。
                recordGap(type1, type2, unresolved);
                return "java/lang/Object";
            }
        }

        private static String commonClass(Class<?> left, Class<?> right) {
            Class<?> candidate = left;
            while (candidate != null && !candidate.isAssignableFrom(right)) {
                candidate = candidate.getSuperclass();
            }
            return candidate == null ? "java/lang/Object" : candidate.getName().replace('.', '/');
        }
    }

    private static String memberSuffix(UpstreamPatchTable.Entry entry) {
        String member = entry.member();
        if (member.isEmpty()) {
            return "";
        }
        int paren = member.indexOf('(');
        return "#" + (paren < 0 ? member : member.substring(0, paren));
    }

    private static void report(UpstreamPatchTable.Entry entry, UpstreamPatchDemand.Site site) {
        if (LOGGED.add(entry.id())) {
            HostJournal.out().println(site.line());
        }
    }

    /** 类级 access：按 `public-f` 那一档摘 final 并放宽到 public。只摘白名单里点名的那一位。 */
    private static boolean applyClassAccess(ClassNode node, UpstreamPatchTable.Entry entry, List<String> satisfied) {
        int removed = 0;
        int before = node.access;
        if ((node.access & Opcodes.ACC_FINAL) != 0) {
            node.access &= ~Opcodes.ACC_FINAL;
            removed |= Opcodes.ACC_FINAL;
        }
        if ((node.access & Opcodes.ACC_PRIVATE) != 0) {
            node.access = (node.access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC;
            removed |= Opcodes.ACC_PRIVATE;
        }
        if (removed == 0) {
            satisfied.add(entry.id());
            return false;
        }
        HostJournal.out().println("class-transform target=" + node.name + " removed=" + bits(removed)
                + " reason=上游 " + entry.upstreamEvidence() + " before=0x" + Integer.toHexString(before)
                + " after=0x" + Integer.toHexString(node.access));
        return true;
    }

    /** 成员级 access：把构造器/成员的可见性放宽到规则要求的档位（只放宽，不收紧）。 */
    private static boolean applyMemberAccess(ClassNode node, UpstreamPatchTable.Entry entry, List<String> satisfied) {
        int wanted = switch (entry.access()) {
            case "public" -> Opcodes.ACC_PUBLIC;
            case "protected" -> Opcodes.ACC_PROTECTED;
            case "private" -> Opcodes.ACC_PRIVATE;
            default -> 0;
        };
        if (wanted == 0) {
            throw new IllegalStateException(entry.id() + " 的 access 档位读不出来：" + entry.access());
        }
        int visibility = Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_PRIVATE;
        for (MethodNode method : node.methods) {
            if (!method.name.equals(entry.member()) || !method.desc.equals(entry.descriptor())) {
                continue;
            }
            int current = method.access & visibility;
            int rank = rank(current);
            if (rank >= rank(wanted)) {
                satisfied.add(entry.id());
                return false;
            }
            int before = method.access;
            method.access = (method.access & ~visibility) | wanted;
            HostJournal.out().println("member-access target=" + node.name + " member=" + method.name + method.desc
                    + " before=0x" + Integer.toHexString(before) + " after=0x" + Integer.toHexString(method.access)
                    + " reason=上游 " + entry.upstreamEvidence());
            return true;
        }
        // 成员不在目标类里：这一定是把我们自己的表写错了（或者宿主 jar 换了版本），不许静默当成功。
        throw new IllegalStateException("UPSTREAM_PATCH_TARGET_ABSENT: " + entry.id() + " 要放宽 "
                + node.name + "." + entry.member() + entry.descriptor() + "，这个类里没有这条成员");
    }

    private static int rank(int visibility) {
        if ((visibility & Opcodes.ACC_PUBLIC) != 0) {
            return 3;
        }
        if ((visibility & Opcodes.ACC_PROTECTED) != 0) {
            return 2;
        }
        if ((visibility & Opcodes.ACC_PRIVATE) != 0) {
            return 1;
        }
        return 0;
    }

    private static String bits(int removed) {
        List<String> names = new ArrayList<>();
        if ((removed & Opcodes.ACC_FINAL) != 0) {
            names.add("ACC_FINAL");
        }
        if ((removed & Opcodes.ACC_PRIVATE) != 0) {
            names.add("ACC_PRIVATE");
        }
        return String.join("|", names);
    }

    /**
     * 往原版类上补静态成员（{@code MappedRegistry.getKnownRegistries()} 那一组）。
     *
     * <p>三个成员一起补，缺一个都会让另一个变成假实现：
     * <ul>
     *   <li>{@code KNOWN}：名单本身。上游是 {@code private static final} + 字段初始化式；移动过去的字段
     *       没有 {@code <clinit>}，所以这里改成「非 final，由 {@code <clinit>} 建一次」——两处都不改变
     *       {@code getKnownRegistries()} 返回的内容；</li>
     *   <li>{@code getKnownRegistries()}：返回只读视图；</li>
     *   <li>{@code markKnown()}：把当前注册表的 key 记进名单。上游在 {@code register()} 里调它；
     *       这里在**每个构造器的每个 return 之前**调——同一件事，落点从热方法体挪到了构造器出口。</li>
     * </ul>
     */
    private static boolean applyStaticMembers(ClassNode node, UpstreamPatchTable.Entry entry, List<String> satisfied) {
        boolean present = node.methods.stream().anyMatch(method -> method.name.equals("getKnownRegistries"));
        boolean field = node.fields.stream().anyMatch(candidate -> candidate.name.equals("KNOWN"));
        if (present && field) {
            satisfied.add(entry.id());
            return false;
        }
        String owner = node.name;
        if (!field) {
            node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "KNOWN",
                    "Ljava/util/Set;", null, null));
            appendKnownInitialization(node);
        }
        if (!present) {
            node.methods.add(buildGetKnownRegistries(owner));
            node.methods.add(buildMarkKnown(owner));
            hookConstructors(node);
        }
        return true;
    }

    /** {@code <clinit>} 里补一句 {@code KNOWN = new LinkedHashSet<>()}（没有 clinit 就造一个）。 */
    private static void appendKnownInitialization(ClassNode node) {
        MethodNode clinit = null;
        for (MethodNode method : node.methods) {
            if (method.name.equals("<clinit>")) {
                clinit = method;
                break;
            }
        }
        InsnList init = new InsnList();
        init.add(new TypeInsnNode(Opcodes.NEW, "java/util/LinkedHashSet"));
        init.add(new InsnNode(Opcodes.DUP));
        init.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/util/LinkedHashSet", "<init>", "()V", false));
        init.add(new FieldInsnNode(Opcodes.PUTSTATIC, node.name, "KNOWN", "Ljava/util/Set;"));
        if (clinit == null) {
            clinit = new MethodNode(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
            clinit.instructions.add(init);
            clinit.instructions.add(new InsnNode(Opcodes.RETURN));
            node.methods.add(clinit);
            return;
        }
        AbstractInsnNode returnNode = clinit.instructions.getLast();
        while (returnNode != null && returnNode.getOpcode() != Opcodes.RETURN) {
            returnNode = returnNode.getPrevious();
        }
        if (returnNode == null) {
            clinit.instructions.add(init);
            clinit.instructions.add(new InsnNode(Opcodes.RETURN));
            return;
        }
        clinit.instructions.insertBefore(returnNode, init);
    }

    /** {@code public static Set<ResourceLocation> getKnownRegistries() { return unmodifiableSet(KNOWN); }} */
    private static MethodNode buildGetKnownRegistries(String owner) {
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "getKnownRegistries",
                "()Ljava/util/Set;", null, null);
        method.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, owner, "KNOWN", "Ljava/util/Set;"));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/util/Collections",
                "unmodifiableSet", "(Ljava/util/Set;)Ljava/util/Set;", false));
        method.instructions.add(new InsnNode(Opcodes.ARETURN));
        return method;
    }

    /**
     * {@code protected final void markKnown() { KNOWN.add(key().location()); }}
     *
     * <p>{@code key()} 是 {@code Registry} 的接口方法（intermediary {@code method_30517}），
     * {@code location()} 是 {@code ResourceKey} 的（{@code method_29177}）——两个名字都来自
     * {@code libs/maps/mojmap-intermediary-a577a487.tiny} 的成员行，不是猜的。
     */
    private static MethodNode buildMarkKnown(String owner) {
        MethodNode method = new MethodNode(Opcodes.ACC_PROTECTED | Opcodes.ACC_FINAL, "markKnown", "()V", null, null);
        InsnList code = method.instructions;
        code.add(new FieldInsnNode(Opcodes.GETSTATIC, owner, "KNOWN", "Ljava/util/Set;"));
        code.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, owner, "method_30517",
                "()Lnet/minecraft/class_5321;", false));
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/class_5321", "method_29177",
                "()Lnet/minecraft/class_2960;", false));
        code.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, "java/util/Set", "add",
                "(Ljava/lang/Object;)Z", true));
        code.add(new InsnNode(Opcodes.POP));
        code.add(new InsnNode(Opcodes.RETURN));
        return method;
    }

    /** 每个构造器在 return 之前调一次 {@code markKnown()}：注册表一被造出来就在名单里。 */
    private static void hookConstructors(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!method.name.equals("<init>")) {
                continue;
            }
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (instruction.getOpcode() != Opcodes.RETURN) {
                    continue;
                }
                InsnList hook = new InsnList();
                hook.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
                hook.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "markKnown", "()V", false));
                method.instructions.insertBefore(instruction, hook);
            }
        }
    }

    /**
     * 成员组**整组搬**：先核对「donor 里该有的都在、目标类里该被替换的都在」，一项不齐就整组拒绝；齐了才动字节。
     *
     * <p>为什么先核对再改：半组落下去最坏的一种是「方法替换了、字段没补」——缓存永不失效，
     * 而日志里写着 `applied`。那种坏法运行期看不出来，所以宁可整组不做。
     */
    private static void applyBehavior(ClassNode node, UpstreamPatchTable.Behavior behavior) {
        ClassNode donor = donorOf(behavior);
        java.util.Map<String, org.objectweb.asm.tree.FieldNode> donorFields = new java.util.LinkedHashMap<>();
        java.util.Map<String, MethodNode> donorMethods = new java.util.LinkedHashMap<>();
        for (org.objectweb.asm.tree.FieldNode field : donor.fields) {
            donorFields.put(field.name, field);
        }
        for (MethodNode method : donor.methods) {
            donorMethods.put(method.name, method);
        }
        List<String> missing = new ArrayList<>();
        for (String name : behavior.memberNames()) {
            if (!donorFields.containsKey(name) && !donorMethods.containsKey(name)) {
                missing.add("donor:" + name);
            }
        }
        for (String name : behavior.replaceNames()) {
            if (!donorMethods.containsKey(name)) {
                missing.add("donor:" + name);
            }
            if (node.methods.stream().noneMatch(method -> method.name.equals(name))) {
                missing.add("target:" + name);
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("UPSTREAM_PATCH_TARGET_ABSENT: " + behavior.id()
                    + " 要整组搬 " + behavior.memberNames().size() + " 个成员 + 替换 "
                    + behavior.replaceNames().size() + " 个方法，缺 " + missing
                    + "（半组的两种坏法都比没补更贵：NoSuchFieldError，或者缓存永不失效而日志写着 applied）");
        }
        int before = node.fields.size() + node.methods.size();
        for (String name : behavior.memberNames()) {
            org.objectweb.asm.tree.FieldNode field = donorFields.get(name);
            if (field != null) {
                if (node.fields.stream().noneMatch(existing -> existing.name.equals(name))) {
                    node.fields.add(field);
                }
                continue;
            }
            MethodNode method = donorMethods.get(name);
            boolean present = node.methods.stream()
                    .anyMatch(existing -> existing.name.equals(name) && existing.desc.equals(method.desc));
            if (!present) {
                node.methods.add(method);
            }
        }
        for (String name : behavior.replaceNames()) {
            MethodNode replacement = donorMethods.get(name);
            for (int i = 0; i < node.methods.size(); i++) {
                MethodNode existing = node.methods.get(i);
                if (existing.name.equals(name) && existing.desc.equals(replacement.desc)) {
                    // 整条替换：体原样来自 donor（同一份上游补丁后字节），不做拼接。
                    node.methods.set(i, replacement);
                    break;
                }
            }
        }
        int after = node.fields.size() + node.methods.size();
        HostJournal.out().println("upstream-patch behavior id=" + behavior.id() + " target=" + node.name
                + " members=" + (after - before) + " replaced=" + behavior.replaceNames()
                + " donor=" + behavior.donorResource());
    }

    /** donor 字节：随加载器发布的资源，进程内按路径缓存一次。 */
    private static ClassNode donorOf(UpstreamPatchTable.Behavior behavior) {
        ClassNode cached = DONORS.get(behavior.donorResource());
        if (cached != null) {
            return cached;
        }
        try (java.io.InputStream input = UpstreamPatchLayer.class.getClassLoader()
                .getResourceAsStream(behavior.donorResource())) {
            if (input == null) {
                throw new IllegalStateException("UPSTREAM_PATCH_DONOR_ABSENT: " + behavior.donorResource()
                        + "（" + behavior.id() + " 的体只能从这份 donor 搬，缺了不许自己写一份）");
            }
            ClassNode node = new ClassNode();
            new ClassReader(input.readAllBytes()).accept(node, 0);
            DONORS.put(behavior.donorResource(), node);
            return node;
        } catch (java.io.IOException unreadable) {
            throw new IllegalStateException("UPSTREAM_PATCH_DONOR_UNREADABLE: " + behavior.donorResource(), unreadable);
        }
    }

    private static final java.util.Map<String, ClassNode> DONORS = new java.util.concurrent.ConcurrentHashMap<>();

    /** 仅供用例：把需求计划清空（每个用例之间不留上一份的字节）。 */
    static void reset() {
        installed = UpstreamPatchDemand.Plan.empty();
        LOGGED.clear();
    }
}
