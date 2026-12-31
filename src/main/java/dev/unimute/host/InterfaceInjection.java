package dev.unimute.host;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.failure.HostCodes;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * Forge 的 <b>interface injection</b>：给原版类补上 {@code implements IForge*}。
 *
 * <h2>这不是补方法，也没有方法可补</h2>
 *
 * <p>{@code ItemStack#getBurnTime} 是 {@code IForgeItemStack} 上的 {@code default} 方法，
 * {@code isCorrectToolForDrops} 挂在 {@code IForgeItem} 上、接收者是 {@code Item}。上游自己就是这么编的：
 * {@code IForgeItemStack.getBurnTime} 的字节码是 {@code invokeinterface} → {@code invokevirtual Item.getBurnTime}，
 * 而 JVMS 5.4.3.3 的方法解析在类里找不到时会去搜「maximally-specific superinterface methods」。
 * 所以**只要接收者类真的 implements 那个接口**，一条 {@code default} 就能解析成功，方法体一行都不用写。
 *
 * <h2>表的身份只有内容</h2>
 *
 * <p>表随加载器发布在 classpath 上（{@code dev/unimute/host/forge-interface-injection.tsv}），
 * 旁边一份 properties 写着产物自身的 sha256 与四个输入 jar 的 sha256。读表时先核产物指纹，
 * 不符就带码拒——这份产物被并发改写过一次，拿着来历不明的表去补接口，结论会集体错在别人身上。
 *
 * <h2>两件事走同一张表、同一个定义期钩子</h2>
 *
 * <p>表里的 {@code addedInterfaces} 与 {@code superChanged} 两列由这里**同一个** {@link #apply} 消费：
 * 补接口与换超类都必须在 {@code defineClass} 之前完成，而两条路径各自改一份字节迟早会在某个类上互相覆盖，
 * 那种覆盖不报错、只让其中一条静默失效。所以它们共用一次改写、一次计数、一次自证。
 *
 * <p>{@code superChanged} 换的是超类：{@code class_1799} 等四个原版类改成继承
 * {@code net/minecraftforge/common/capabilities/CapabilityProvider}，那是真有状态的容器（挂载 key → 提供者、
 * {@code LazyOptional} 生命周期、成批失效/复活、NBT 序列化），不是空壳。
 *
 * <p><b>唯一不能换的那一条</b>：{@code class_1508}（{@code EnderDragonPart}）→ {@code PartEntity}。
 * 原版构造器调的是 {@code super(EntityType, Level)}，而 {@code PartEntity} 只有 {@code (T parent)}；
 * 只换超类会把构造期调用变成 {@code NoSuchMethodError}，而症状落在龙身上。这条逐行打出
 * {@code INTERFACE_INJECTION_SUPER_UNSUPPORTED}，不静默跳过。
 */
final class InterfaceInjection {

    /** 表里声明了某个类要补接口、而字节最终没变：表与字节对不上，按加载器缺陷响亮失败。 */
    // 本族诊断码一律引用 failure/HostCodes 里的常量（码的字符串只在登记表里定义一次）；
    // 算加载器自己的问题的那几枚走 failure/CapabilityGapCodes。这里各持一份同名常量迟早分出两个字面值。

    private static final String TABLE_RESOURCE = "dev/unimute/host/forge-interface-injection.tsv";
    private static final String PROVENANCE_RESOURCE = "dev/unimute/host/forge-interface-injection.properties";

    private static final AtomicInteger INJECTED = new AtomicInteger();
    private static final AtomicInteger CLASSES = new AtomicInteger();
    private static final AtomicInteger SUPERS = new AtomicInteger();
    private static final Set<String> APPLIED = ConcurrentHashMap.newKeySet();
    private static final Set<String> SUPER_GAPS = ConcurrentHashMap.newKeySet();
    /** 表里点名却取不到字节的类：一条一行，与「补了但没生效」分开。 */
    private static final Set<String> MISSING_TARGETS = ConcurrentHashMap.newKeySet();

    /** 表里有、但我们没实现那个垫片的接口（一行一条事实，只报一次）。 */
    private static final Set<String> ABSENT_INTERFACES = ConcurrentHashMap.newKeySet();

    /** 表里要换的超类在本视图里取不到（只在不许硬拒的视图里记）。 */
    private static final Set<String> ABSENT_SUPERS = ConcurrentHashMap.newKeySet();
    /** 第几次加载：每次 {@link #install} 换代一次，自证行里印出来，免得两次加载的计数混成一份账。 */
    private static final AtomicInteger LOAD = new AtomicInteger();

    /** 表里针对一个原版类的两件事：要补的接口、要换成的超类（后者没写就是 {@code null}）。 */
    record Row(List<String> addedInterfaces, String superClass) {}

    /**
     * 换超类做不到的那一条，以及**为什么**。
     *
     * <p>这不是「暂时懒得做」的名单：换超类只改 {@code super_class} 这一个字段，改不了构造器里那句
     * {@code super(...)} 的实参。{@code EnderDragonPart} 的构造器传的是 {@code (EntityType, Level)}，
     * 而 {@code PartEntity} 声明的是 {@code (T parent)}——字段换了，构造期调用就对不上，报的是
     * {@code NoSuchMethodError} 且栈指向龙自己。要让这条成立必须改写构造器字节（L4 的地盘），
     * 或者补丁面（我们没有），所以这里显式记缺口。
     */
    private static final Map<String, String> SUPER_UNSUPPORTED = Map.of(
            "net/minecraftforge/entity/PartEntity",
            "原版构造器调 super(EntityType, Level)，PartEntity 只有 (T parent)：换 super_class 会把构造期调用变成 NoSuchMethodError");

    /** 内部名 → 要补的接口内部名。{@code null} 表示本次启动没装表（与「装了空表」不是一回事）。 */
    private static volatile Map<String, Row> table;
    /** 装表时记下的来历（properties 里的指纹摘要），只进报告不进玩家摘要。 */
    private static volatile String provenance = "none";

    private InterfaceInjection() {
    }

    /**
     * 接口注入表**整体缺席**时的原因；表在的时候为空。
     *
     * <p>为什么要一个取值器而不是让读者去 {@link #line} 里找 {@code table=absent}：报告与启动摘要要的是
     * 一条事实（「这次一个 IForge* 都没补进去」），从一行自证里切字符串是第二份判据，两份判据迟早分叉。
     * 返回的是给人读的一句话，因为它会原样进「本次加载我们放弃了什么」那一节。
     */
    /**
     * 表里打算改的宿主类个数（按内部名去重后的行数）。
     *
     * <p>0 与「表不在」是两件事，但都对玩家同样致命：一个是没装、一个是装了却一行都对不上。
     * 装表之后这个数必须 > 0，否则「装好了」只是一句自述。
     */
    static Set<String> plannedClasses() {
        Map<String, Row> current = table;
        return current == null ? Set.of() : Set.copyOf(current.keySet());
    }

    /**
     * 表里点名、但宿主类视图里取不到字节的类：一条行、带码，不是静默跳过。
     *
     * <p>「取不到」只有两种成因：这个版本本来没有这个类，或者它不在我们的视图里。两种都必须看得见——
     * 静默跳过会让 {@code interface-injection=0/78} 看起来像「一条都没命中」，而真相是「一个目标都没到」。
     */
    static void reportAbsentTarget(String internalName) {
        // 写成 Optional 链而不是三个空守卫：`表没装`（table==null）、`表里没这一行`、`已经报过`
        // 三种情形在这里都是「不该再打印」，而它们的修法各不相同——折成早退之后，「表根本没装」
        // 会被读成「这一行没问题」。链式写法让「只在有这一行且第一次报」这一个条件成立时才出事实。
        Optional.ofNullable(table)
                .map(current -> current.get(internalName))
                .filter(row -> MISSING_TARGETS.add(internalName))
                .ifPresent(row -> HostJournal.out().println("interface-injection gap class=" + internalName
                        + " interfaces=" + String.join(",", row.addedInterfaces())
                        + " reason=target-class-not-in-host-view"
                        + " (" + HostCodes.HOST_CLASS_ABSENT + ")"
                        + "（表里这一行没有可改的字节：原版类不在宿主视图里，模组引用这些接口时会在链接期失败）"));
    }

    static int injectedClassCount() {
        Map<String, Row> current = table;
        return current == null ? 0 : current.size();
    }

    static Optional<String> absenceReason() {
        if (table != null) {
            return Optional.empty();
        }
        return Optional.of("接口注入表缺席（" + TABLE_RESOURCE + " 没装上）：Forge 的 IForge* 家族一个都没补进原版类，"
                + "引用它们的模组会在链接期响亮失败");
    }

    /**
     * 启动装配期装表的**唯一入口**：命令行（{@code LoaderMain}）与产品路径（{@code HostLauncher.assemble}）都走这里。
     *
     * <p>为什么必须是同一处：此前只有 {@code LoaderMain} 调 {@link #loadDefault()}，产品路径一次都不调，
     * 于是产品上 {@link #absenceReason()} 恒非空、{@code IForge*} 一个都没补进原版类——模组在
     * {@code cast IForgeItemStack} 处链接期失败，而日志里只有一行 {@code table=absent}。同一个装配步骤两条路各写一份，
     * 迟早只有一条被维护；这里只留一份。
     *
     * <p><b>装不上不许静默</b>：读不到表、指纹不符一律抛（消息里带 {@code INTERFACE_INJECTION_ABSENT}），
     * 由调用方转成带码拒绝。装「空表」与「没装」是两件事，前者合法、后者是缺陷。
     *
     * @param external 外部表文件（{@code --forge-interfaces} 只用于试验）；空则读随加载器发布的那份
     * @throws IOException 表不在、指纹不符或内容读不出来
     */
    public static void installForStartup(Optional<Path> external) throws IOException {
        if (external != null && external.isPresent()) {
            install(read(external.get()));
            return;
        }
        loadDefault();
    }

    /** 从 classpath 读随加载器发布的表；先把产物指纹核一遍。 */
    static void loadDefault() throws IOException {
        ClassLoader own = InterfaceInjection.class.getClassLoader();
        byte[] tsv;
        try (InputStream stream = own.getResourceAsStream(TABLE_RESOURCE)) {
            if (stream == null) {
                throw new IOException(HostCodes.INTERFACE_INJECTION_ABSENT + ": classpath 上找不到 " + TABLE_RESOURCE
                        + "——表没随加载器发出去；「表不在」与「表是空的」是两件事，前者必须响亮");
            }
            tsv = stream.readAllBytes();
        }
        Properties declared = new Properties();
        try (InputStream stream = own.getResourceAsStream(PROVENANCE_RESOURCE)) {
            if (stream == null) {
                throw new IOException(HostCodes.INTERFACE_INJECTION_ABSENT + ": classpath 上找不到 " + PROVENANCE_RESOURCE
                        + "——没有指纹就无法判断这份表是不是加载器发布的");
            }
            declared.load(stream);
        }
        String expected = declared.getProperty("product.sha256", "");
        String actual = sha256(tsv);
        if (expected.isEmpty() || !expected.equalsIgnoreCase(actual)) {
            throw new IllegalStateException(HostCodes.INTERFACE_INJECTION_PROVENANCE_MISMATCH
                    + ": 表 sha256=" + actual + "，properties 记的是 " + (expected.isEmpty() ? "(空)" : expected)
                    + "——拿着来历不明的表去补接口，错会落在模组头上");
        }
        install(parse(tsv), "product=" + actual.substring(0, 8)
                + " generator=" + declared.getProperty("generator.sha256", "").substring(0, 8)
                + " delta-classes=" + declared.getProperty("delta.classes", "?"));
    }

    /**
     * 只保留被需要的接口行：{@code keep} 收到接口的**内部名**（{@code net/minecraftforge/...}）。
     *
     * <p>需求来源有两路，缺一路就会错：①本次加载集合里的制品引用了这个接口；②**加载器自己的垫片**引用了它
     * （我们的 {@code IForgeBlock} 之类会 {@code (IForge*) (Object) vanilla} 收窄，缺了就是 ClassCastException，
     * 而栈看起来像原版类「少实现了一个方法」）。两路都由调用方算好传进来。
     *
     * <p>一行里只要还有被需要的接口就留下（其余接口置空），一行都没有了才整行丢——否则会把
     * 「另一个接口仍需要」的类一起丢掉。
     *
     * @return 被整行丢掉的类数（调用方据此打一行读数）
     */
    static synchronized int retainReferenced(java.util.function.Predicate<String> keep) {
        // 表还没装时按「空表」处理（`Optional` 链，不留 null 守卫分支）：空表收窄之后仍是空表，
        // 读数那行会写 `rows=0/0`，与「装了但全被丢掉」在日志里分得开。
        Map<String, Row> current = java.util.Optional.ofNullable(table).orElseGet(java.util.Map::of);
        Map<String, Row> kept = new LinkedHashMap<>();
        int droppedRows = 0;
        int droppedInterfaces = 0;
        for (Map.Entry<String, Row> entry : current.entrySet()) {
            Row row = entry.getValue();
            List<String> wanted = new ArrayList<>();
            for (String name : row.addedInterfaces()) {
                if (keep.test(name)) {
                    wanted.add(name);
                }
            }
            droppedInterfaces += row.addedInterfaces().size() - wanted.size();
            // 换超类同样要判需求：没人用这个父类时把它换上去，就是替原版类改类型层级（改错的表现是
            // 第一次实例化时的 NoSuchMethodError，栈落在我们替它换的构造器上）。
            boolean superWanted = row.superClass() != null && keep.test(row.superClass());
            if (wanted.isEmpty() && !superWanted) {
                droppedRows++;
                continue;
            }
            kept.put(entry.getKey(), new Row(List.copyOf(wanted), superWanted ? row.superClass() : null));
        }
        table = Map.copyOf(kept);
        HostJournal.out().println("interface-injection demand rows=" + kept.size() + "/" + current.size()
                + " dropped-rows=" + droppedRows + " dropped-interfaces=" + droppedInterfaces
                + " note=没被引用的接口不注入；两路需求：本次制品 + 加载器自己的垫片");
        return droppedRows;
    }

    /** 装表；同一份表重复安装是执行器缺陷，直接抛。 */
    static synchronized void install(Map<String, Row> source) {
        install(source, "external");
    }

    /**
     * 装表，并把它当作**一次加载的开始**：表与四个计数一起换代。
     *
     * <p>此前这里是「表装了第二次就抛」——那等于假定「一个 JVM 只加载一次」。测试里两条用例就互相打死，
     * 生产里也没人写下过这条假设。现在的口径是显式的：**一次 install 打开一代（{@code load=N}）**，
     * 同一次加载里再装第二份表才带码拒——判据是宿主加载器句柄在不在（{@code runHost} 登记、结束清掉），
     * 那是「本次加载已经开始」的唯一现成信号。
     */
    private static synchronized void install(Map<String, Row> source, String origin) {
        if (HostLoaderHandle.present()) {
            throw new IllegalStateException(HostCodes.INTERFACE_INJECTION_TABLE_TWICE + ": 本次加载已经开始"
                    + "（宿主加载器已登记），再装一份接口注入表会让「命中了几条」分不清是谁的账");
        }
        Map<String, Row> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Row> entry : source.entrySet()) {
            List<String> interfaces = new ArrayList<>(new LinkedHashSet<>(entry.getValue().addedInterfaces()));
            String superClass = entry.getValue().superClass();
            if (interfaces.isEmpty() && superClass == null) {
                throw new IllegalArgumentException(HostCodes.INTERFACE_INJECTION_TABLE_EMPTY_ROW + ": " + entry.getKey()
                        + " 这一行既没有接口也没有超类——空行会把「声明了要改」变成「改了个寂寞」，必须在读表时就拒");
            }
            copy.put(entry.getKey(), new Row(List.copyOf(interfaces), superClass));
        }
        table = Map.copyOf(copy);
        provenance = origin;
        // 换代：上一条加载的计数不许跟到这一条里来——`interface-injection=3/78` 混着两条加载的命中数，
        // 读者无从知道这 3 条属于哪一次。行里带 `load=` 就是为这件事。
        LOAD.incrementAndGet();
        INJECTED.set(0);
        CLASSES.set(0);
        SUPERS.set(0);
        APPLIED.clear();
        SUPER_GAPS.clear();
        MISSING_TARGETS.clear();
        ABSENT_INTERFACES.clear();
        ABSENT_SUPERS.clear();
    }

    /** 读 TSV：{@code 原版名<TAB>intermediary 名<TAB>加上的接口,…<TAB>换掉的超类<TAB>说明}。 */
    /**
     * 一个宿主加载器关闭时忘掉「已补过」的类名：这条集合的用途是拦「同一个 loader 里同一类被补两次」，
     * 不是跨 loader 的全局去重。新开一个 loader 是对同一份原版字节重新变换一次，属正常重新装载；
     * 全局不清会让后开的 loader（或测试里的下一个 HostClassLoader）一碰同样的类就
     * INTERFACE_INJECTION_APPLIED_TWICE——它其实拦的是「上一次装载已经结束」这件事。
     */
    static void forgetAppliedAfterClose() {
        APPLIED.clear();
    }

    static Map<String, Row> parse(byte[] content) {
        Map<String, Row> parsed = new LinkedHashMap<>();
        for (String raw : new String(content, StandardCharsets.UTF_8).split("\n")) {
            String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] cells = line.split("\t", -1);
            if (cells.length < 3) {
                throw new IllegalArgumentException(HostCodes.INTERFACE_INJECTION_TABLE_MALFORMED + ": 行不足三列: " + line);
            }
            List<String> interfaces = new ArrayList<>();
            if (!cells[2].isBlank()) {
                for (String name : cells[2].split(",")) {
                    String internal = name.strip().replace('.', '/');
                    if (!internal.isEmpty()) {
                        interfaces.add(internal);
                    }
                }
            }
            String superClass = null;
            if (cells.length > 3 && !cells[3].isBlank()) {
                // 第四列后面跟着「(vanilla …)」这样的注记：取第一个词，注记不参与判据。
                String first = cells[3].strip().split("\\s+", 2)[0];
                superClass = first.replace('.', '/');
            }
            if (!interfaces.isEmpty() || superClass != null) {
                parsed.put(cells[1].strip(), new Row(interfaces, superClass));
            }
        }
        return parsed;
    }

    /** 读外部文件（同一套五列格式），用于验证与试验。 */
    static Map<String, Row> read(Path file) throws IOException {
        return parse(Files.readAllBytes(file));
    }

    /**
     * 给一份字节补上表里声明给它的接口。
     *
     * @return 补完的字节；表里没有这个类、或接口本来就在，返回原字节
     */
    static byte[] apply(String internalName, byte[] original, java.util.function.Predicate<String> resolvable) {
        return apply(internalName, original, resolvable, unused -> true, true);
    }

    /**
     * 同上，另回答「这个接口本身在我们的视图里取不取得到」。
     *
     * <p>为什么必须问：表里那一行要点名一个接口，而**垫片可能根本没实现**。把不存在的接口写进
     * {@code interfaces} 表，运行期是 {@code NoClassDefFoundError}，编译期是 javac 直接编不过——
     * 两种都比「这一行我们这次没做」贵得多。所以取不到就跳过并逐条留一行带码的事实，不静默。
     *
     * <p><b>别把「这个视图看不见」当成「我们没实现」</b>：编译视图由 {@code atgen} 跑，它的 classpath 上
     * 没有本工程主输出，早先那条判据因此把 49 个我们自己有的接口全判成缺席（见 {@code CompileView}
     * 里 {@code suppliesInCompileView} 为什么多问一条源码路）。这条判据的答案是「我们将不将通过它」，
     * 不是「我们有没有这个垫片」——两者混起来，读日志的人会去补 49 个根本不缺的类。
     */
    static byte[] apply(
            String internalName,
            byte[] original,
            java.util.function.Predicate<String> resolvable,
            java.util.function.Predicate<String> interfaceResolvable,
            boolean strictSuper) {
        Map<String, Row> current = table;
        if (current == null) {
            return original;
        }
        Row row = current.get(internalName);
        if (row == null) {
            return original;
        }
        ClassReader reader = new ClassReader(original);
        Set<String> present = new LinkedHashSet<>(List.of(reader.getInterfaces()));
        List<String> missing = new ArrayList<>();
        for (String name : row.addedInterfaces()) {
            if (present.contains(name)) {
                continue;
            }
            if (!interfaceResolvable.test(name)) {
                // 按接口名去重而不是按「类#接口」：缺的是**这个接口的垫片**，同一个接口被表里 20 行点名时
                // 打 20 行只会把「我们少一个类」刷成一片噪音。行里带一处 class= 作证据就够了。
                if (ABSENT_INTERFACES.add(name)) {
                    HostJournal.out().println("interface-injection gap class=" + internalName + " interface=" + name
                            + " reason=interface-shim-absent (" + HostCodes.HOST_CLASS_ABSENT + ")"
                            + "（表里这一行要补这个接口，但垫片里没有它：写进 interfaces 表会让这个类"
                            + "在链接期 NoClassDefFoundError、编译期 javac 直接编不过。缺的是垫片实现，不是模组的问题）");
                }
                continue;
            }
            missing.add(name);
        }
        String superNext = null;
        String wantedSuper = row.superClass();
        if (wantedSuper != null && !wantedSuper.equals(reader.getSuperName())) {
            String unsupported = SUPER_UNSUPPORTED.get(wantedSuper);
            if (unsupported != null) {
                if (SUPER_GAPS.add(internalName)) {
                    HostJournal.out().println("interface-injection super-unsupported class=" + internalName
                            + " target=" + wantedSuper + " reason=" + unsupported
                            + " (" + CapabilityGapCodes.Code.INTERFACE_INJECTION_SUPER_UNSUPPORTED.code() + ")");
                }
            } else if (!resolvable.test(wantedSuper)) {
                // 换上去就等于把一个取不到的父类写进字节：类能定义（延迟解析），第一次实例化才炸，
                // 而那时候栈在我们替原版类换的构造器上。运行期必须带码拒（strictSuper=true，上面那条 throw）。
                //
                // 构建期是另一种结局：编译视图的消费者是 javac，它只看得到本进程 classpath。父类不在那儿时
                // 写进去等于让**所有引用这个类的源码**编不过（实测：`CapabilityProvider` 不在 atgen 的
                // classpath 上，`class_1799` 一换，整次构建红）。所以这一档跳过并留痕，运行期那份不受影响。
                if (strictSuper) {
                    throw new IllegalStateException(HostCodes.INTERFACE_INJECTION_SUPER_UNRESOLVED + ": "
                            + internalName + " 的超类要换成 " + wantedSuper + "，但宿主加载器里取不到这个类");
                }
                if (ABSENT_SUPERS.add(internalName + "#" + wantedSuper)) {
                    HostJournal.out().println("interface-injection gap class=" + internalName + " super=" + wantedSuper
                            + " reason=super-shim-absent (" + HostCodes.HOST_CLASS_ABSENT + ")"
                            + "（这一行要换的超类不在本视图的 classpath 上：写进字节会让引用它的源码全部编不过，"
                            + "所以本视图跳过；运行期那份由宿主加载器自己判，取不到会带码拒）");
                }
            } else {
                superNext = wantedSuper;
            }
        }
        if (missing.isEmpty() && superNext == null) {
            return original;
        }
        if (!APPLIED.add(internalName)) {
            throw new IllegalStateException(HostCodes.INTERFACE_INJECTION_APPLIED_TWICE + ": " + internalName
                    + " 被补了两次接口——同一个类只能有一次，否则 JVM 报 ClassFormatError 而栈指向别处");
        }
        ClassWriter writer = new ClassWriter(reader, 0);
        List<String> added = List.copyOf(missing);
        String replacedSuper = superNext;
        String originalSuper = reader.getSuperName();
        ClassVisitor adder = new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName,
                    String[] interfaces) {
                Set<String> merged = new LinkedHashSet<>();
                if (interfaces != null) {
                    merged.addAll(List.of(interfaces));
                }
                merged.addAll(added);
                super.visit(version, access, name, signature, replacedSuper == null ? superName : replacedSuper,
                        merged.toArray(new String[0]));
            }

            @Override
            public org.objectweb.asm.MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                org.objectweb.asm.MethodVisitor base =
                        super.visitMethod(access, name, descriptor, signature, exceptions);
                if (replacedSuper == null || !"<init>".equals(name)) {
                    return base;
                }
                // 换父类之后构造器里那句 invokespecial originalSuper.<init>()V 必须改指向新父类：
                // 校验器要求 <init> 只许调直接父类的构造器（否则 VerifyError: Bad <init> method call）。
                // 新父类（CapabilityProvider）有无参构造，原调用正是无参形态；其它描述符一律当场拒绝，
                // 不写一条到运行期才炸的字节。
                return new org.objectweb.asm.MethodVisitor(Opcodes.ASM9, base) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String methodName, String methodDescriptor,
                            boolean isInterface) {
                        if (opcode == Opcodes.INVOKESPECIAL && "<init>".equals(methodName)
                                && owner.equals(originalSuper)) {
                            if (!"()V".equals(methodDescriptor)) {
                                throw new IllegalStateException(
                                        "INTERFACE_INJECTION_SUPER_CTOR_SHAPE: " + internalName
                                                + " 的构造器调 " + originalSuper + ".<init>" + methodDescriptor
                                                + "，换父类后无法改写（新父类只有无参构造）");
                            }
                            super.visitMethodInsn(opcode, replacedSuper, methodName, methodDescriptor, isInterface);
                            return;
                        }
                        super.visitMethodInsn(opcode, owner, methodName, methodDescriptor, isInterface);
                    }
                };
            }
        };
        reader.accept(adder, 0);
        INJECTED.addAndGet(added.size());
        if (replacedSuper != null) {
            SUPERS.incrementAndGet();
        }
        CLASSES.incrementAndGet();
        // 一条一行：目标类、补的接口、换的超类、合成了几个方法、有没有本来就存在的那几个。
        // `synthesized=0` 是事实不是省略：上游的接口注入只往接口表里加名字，方法由接口的 default 兜住
        // （JVMS 5.4.3.3 的 maximally-specific superinterface method 解析）。给 default 再合成一份实现
        // 会把它盖掉，那是改上游语义。
        HostJournal.out().println("interface-injection applied class=" + internalName
                + " interfaces=" + String.join(",", added)
                + " super=" + (replacedSuper == null ? "-" : replacedSuper)
                + " synthesized=0 method-source=interface-default"
                + " already-present=" + present.size());
        return writer.toByteArray();
    }

    /**
     * 能力容器是否真的成了某个原版类的超类。
     *
     * <p>它回答的是「能力数据不落盘」这条缺口**有没有受影响者**：容器没注入，就没有对象挂着能力可丢，
     * 这条不该作为本次启动的缺口出现（不打印的缺口与没人读的常量一样，是噪音）。
     */
    static boolean capabilityContainerInjected() {
        // 「表还没建」与「建了但没补容器」在这里是同一个结局：没有表就没有容器进过类，本次没有能力可丢。
        // 写成 Optional 链而不是 null 早退，是因为本类的 {@link #line} 已经在用同一形状表达同一个状态
        // （table=absent 那一行），两处对「缺席」的说法必须一致。
        return Optional.ofNullable(table)
                .map(current -> current.values().stream()
                        .anyMatch(row -> "net/minecraftforge/common/capabilities/CapabilityProvider"
                                .equals(row.superClass())))
                .orElse(false);
    }

    /**
     * 启动摘要里的自证行：命中几条、**分母是谁**、覆盖几个类、表在不在、来历是什么。
     *
     * <p><b>为什么带 {@code phase}</b>：计数器只在 {@code defineClass} 前逐类累加，所以加载器构造期印出来的那一行
     * 必然全是 0——那不是「一条没注入」，是「还没开始定义」。同一行在 {@code phase=loading}（构造期）与
     * {@code phase=loaded}（入口点跑完之后）各印一次，读者才分得出「还没走到」与「走了但没命中」。
     *
     * <p><b>分母为什么印两个</b>：{@code rows} 是**表里的条数**（{@code table} 里所有行声明的接口数之和），
     * {@code classes} 是**本次真正被我们改写的类数**。运行时只有被定义到的类会命中，所以
     * {@code injected/rows} 天然小于 1；只印一个分数时，{@code 0/78} 分不清「一条没注入」与「一个类都没加载到」。
     */
    static String line(String phase) {
        Map<String, Row> current = table;
        if (current == null) {
            return "interface-injection=0/0 rows=0 classes=0 table=absent phase=" + phase
                    + "（本次启动没有接口注入表：Forge 的 IForge* 家族一个都没补进原版类，"
                    + "引用它们的模组会在链接期响亮失败）";
        }
        int rows = current.values().stream().mapToInt(row -> row.addedInterfaces().size()).sum();
        long superRows = current.values().stream().filter(row -> row.superClass() != null).count();
        return "interface-injection=" + INJECTED.get() + "/" + rows
                + " rows=" + rows + " classes=" + CLASSES.get()
                + " super-injection=" + SUPERS.get() + "/" + superRows
                + " super-gaps=" + SUPER_GAPS.size()
                + " table=present provenance=" + provenance + " load=" + LOAD.get() + " phase=" + phase;
    }

    /** 「事实层面这个类拿得到吗」：自证只认这一路的**事实**（生产是宿主加载器，测试可替身）。 */
    @FunctionalInterface
    interface ClassProbe {
        Class<?> load(String binaryName) throws ClassNotFoundException;
    }

    /**
     * 自证：加载之后反射看 {@code class_1799}（{@code ItemStack}）的接口表里到底有没有表里要补的接口。
     *
     * <p>只有这一条能把「表读了」与「类真被改了」分开——{@link #line()} 数的是我们改了几份字节，
     * 读者一侧看到的变化必须由读者自己证明。
     */
    static String selfProof(HostClassLoader loader) {
        return selfProof(loader::supplies, name -> Class.forName(name, false, loader));
    }

    /**
     * 自证的核心：**事实（{@code probe}）说了算，视图（{@code claimsPresent}）只用来解释「事实为什么拿不到」**。
     *
     * <p>三种结局，**一种都不许把整次加载打死**（2026-12-22 真机：一件模组让 `architectury`+`fabric-api`
     * 那批以 `INTERNAL_DEFECT` 崩在自证上，其余件全没跑）：
     *
     * <ul>
     *   <li>{@code ok=yes}：表里要补的接口与超类都真的落在类上；</li>
     *   <li>{@code ok=no code=…}：视图说有、字节里没有；或表说要补、字节里没补上 —— **记一条我方缺口，继续加载**。
     *       它是一次**可归因的缺口**（`InterfaceInjection` 的视图与真实字节不一致），不是一个处理器缺陷；</li>
     *   <li>{@code not-applicable reason=host-class-absent}：事实与视图都说没有这个类，本次没有可证的对象。</li>
     * </ul>
     *
     * <p>判据只认事实：早先这一档先问 {@code supplies}（视图），视图说「有」就直接反射，反射抛就把整批打死；
     * 视图说「没有」则连试都不试——**两头都是拿视图当事实**。现在先试事实，再用视图给失败分类。
     */
    static String selfProof(java.util.function.Predicate<String> claimsPresent, ClassProbe probe) {
        String probeInternal = "net/minecraft/class_1799";
        String probeBinary = "net.minecraft.class_1799";
        Map<String, Row> current = table;
        if (current == null) {
            return "interface-injection self-proof class_1799=" + probeInternal + "=no reason=table-absent"
                    + " load=" + LOAD.get();
        }
        Class<?> type;
        try {
            type = probe.load(probeBinary);
        } catch (ClassNotFoundException unexplained) {
            if (!claimsPresent.test(probeBinary)) {
                // 事实与视图一致地「没有这个类」：没有可证的对象。夹具里的宿主本来就不含它。
                return "interface-injection self-proof class_1799=" + probeInternal
                        + "=unknown selfProof=not-applicable reason=host-class-absent load=" + LOAD.get()
                        + "（宿主里没有这个类：本次没有可证的对象，继续加载）";
            }
            // 视图说在、字节里取不到：这是「我们回答『有没有』的那一面与真实字节不一致」。
            return reportDefect(probeInternal,
                    "视图（supplies）说 " + probeInternal + " 在，Class.forName 却抛 ClassNotFoundException"
                            + "（" + unexplained.getClass().getName() + "）——索引/视图与真实字节不一致，"
                            + "补进 interfaces 的接口在这个类上一个都取不到",
                    CapabilityGapCodes.Code.INTERFACE_INJECTION_REFERENCE_UNREACHED.code(),
                    "view-says-present-bytes-absent");
        }
        Row row = current.get(probeInternal);
        // 期望值取自**表里那一行**，不写死在这里：写死的话，表改了而自证不改，会拿旧常量判新表
        // （上一版把 IForgeItemStack 与 CapabilityProvider 两个常量写死在方法体里，正是这一类）。
        List<String> wanted = row == null || row.addedInterfaces().isEmpty()
                ? List.of(IFORGE_ITEM_STACK)
                : row.addedInterfaces();
        Set<String> presentInterfaces = new LinkedHashSet<>();
        for (Class<?> implemented : type.getInterfaces()) {
            presentInterfaces.add(implemented.getName().replace('.', '/'));
        }
        List<String> missing = new ArrayList<>();
        for (String wantedInterface : wanted) {
            if (!presentInterfaces.contains(wantedInterface)) {
                missing.add(wantedInterface);
            }
        }
        if (!missing.isEmpty()) {
            return reportDefect(probeInternal,
                    "表里这一行要补 " + wanted.size() + " 个接口，类上少了 " + missing
                            + "（实际有 " + presentInterfaces.size() + " 个）——表装了却没生效，"
                            + "接口注入那一步没走到定义期",
                    CapabilityGapCodes.Code.INTERFACE_INJECTION_REFERENCE_UNREACHED.code(),
                    "table-says-apply-but-missing interfaces=" + missing);
        }
        // 第二条自证：换超类有没有真的落到类上。期望值同样取自表里那一行；表里没要求换就不判这一条。
        Class<?> actualSuper = type.getSuperclass();
        String superName = actualSuper == null ? "" : actualSuper.getName().replace('.', '/');
        String expectedSuper = row == null ? null : row.superClass();
        if (expectedSuper != null && !superName.equals(expectedSuper)) {
            return reportDefect(probeInternal,
                    "类上父类是 " + (superName.isEmpty() ? "(无)" : superName) + "，表里要求换成 " + expectedSuper
                            + "——换超类那一步没走到定义期，能力容器不在继承链上",
                    CapabilityGapCodes.Code.INTERFACE_INJECTION_SUPER_UNSUPPORTED.code(),
                    "super-not-on-class expected=" + expectedSuper);
        }
        return "interface-injection self-proof class_1799=" + probeInternal + " implements "
                + String.join(",", wanted) + "=yes interfaces=" + presentInterfaces.size()
                + " super=" + superName + " expected="
                + (expectedSuper == null ? "(表里没要求换超类)" : expectedSuper) + " ok=yes load=" + LOAD.get();
    }

    /** 自证要探的那个接口：表里那一行没写时用的兜底（只为「有东西可证」，不当作表的第二份来源）。 */
    private static final String IFORGE_ITEM_STACK = "net/minecraftforge/common/extensions/IForgeItemStack";

    /**
     * **本类唯一的失败汇**：记一条我方缺口 + 返回一行带码的事实，绝不抛。
     *
     * <p>为什么不抛：这份自证是对「我们补进去了没有」的观测。观测失败说明我们的视图与字节不一致
     * （那是缺口，玩家该知道），但它不该把整次加载变成加载器崩溃——真机代价是同一批里其余件全没跑。
     *
     * <p>名字必须是 {@code reportDefect}：静态检查 SC008 只认这一个汇名，别名就是第二个入口，
     * 重写时必然分叉（三次真实事故都是这么丢的）。码只用**已登记**的两枚
     * （{@code INTERFACE_INJECTION_REFERENCE_UNREACHED} / {@code INTERFACE_INJECTION_SUPER_UNSUPPORTED}），不新造码。
     */
    private static String reportDefect(String subject, String detail, String code, String reason) {
        HostBridge.recordGap(code, "self-proof:" + subject, detail + "；" + reason, HostBridge.ATTRIBUTION_OURS);
        // `diagnostic=` 那一格保留旧码名：它是「这一次自证没成立」的诊断名（`HostCodes` 表里仍登记着），
        // 与上面记进缺口表的**缺口码**是两件事——一个是「哪一步的观测失败了」，一个是「玩家少了什么」。
        // 两栏都真实，谁也不冒充谁；按旧码名 grep 日志的人仍能搜到。
        return "interface-injection self-proof class_1799=" + subject + " ok=no code=" + code
                + " diagnostic=" + HostCodes.INTERFACE_INJECTION_SELF_PROOF_FAILED
                + " reason=" + reason + " detail=" + detail + " load=" + LOAD.get()
                + "（记加载器侧缺口，本次继续加载：观测不成立不等于加载器崩溃）";
    }

    /** 表里所有被补上去的接口（内部名），给「模组引用了表里没有的接口」那条缺口用。 */
    static Set<String> declaredInterfaces() {
        Map<String, Row> current = table;
        if (current == null) {
            throw new IllegalStateException(HostCodes.INTERFACE_INJECTION_ABSENT
                    + ": 接口注入表还没装就问「补了哪些接口」——这个调用只该发生在装表之后，空集会让缺口漏报");
        }
        Set<String> all = new LinkedHashSet<>();
        current.values().forEach(row -> all.addAll(row.addedInterfaces()));
        return all;
    }

    private static final Pattern FORGE_INTERFACE = Pattern.compile("net/minecraftforge/[A-Za-z0-9_/$]*I[A-Z][A-Za-z0-9_$]*");

    /**
     * 模组字节里引用了哪些 {@code net/minecraftforge} 包下以 {@code I} 开头的接口 接口，而表里没有任何原版类被补成实现它们。
     *
     * <p>这是一条**粗判据**（常量池文本扫描，取首段 {@code I} 开头的大驼峰名），它只用来在启动摘要里
     * 点名「这个制品引用了我们没铺好的接口」，不构成「我们会解析它」的声明。
     */
    static List<String> unreachedInterfaces(Map<String, byte[]> classes) {
        Set<String> declared = declaredInterfaces();
        if (declared.isEmpty()) {
            return List.of();
        }
        Set<String> missing = new LinkedHashSet<>();
        for (byte[] bytes : classes.values()) {
            Matcher matcher = FORGE_INTERFACE.matcher(new String(bytes, StandardCharsets.ISO_8859_1));
            while (matcher.find()) {
                String found = matcher.group();
                if (!declared.contains(found)) {
                    missing.add(found);
                }
            }
        }
        return new ArrayList<>(missing);
    }

    static String sha256(byte[] content) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content);
            StringBuilder text = new StringBuilder(64);
            for (byte value : digest) {
                text.append(String.format(Locale.ROOT, "%02x", value));
            }
            return text.toString();
        } catch (NoSuchAlgorithmException absent) {
            throw new IllegalStateException("JDK 没有 SHA-256，无法核对表的来历", absent);
        }
    }

    /** 已经装表了吗（给「装配」与「装了但没命中」分开用）。 */
    static Optional<String> installedProvenance() {
        return table == null ? Optional.empty() : Optional.of(provenance);
    }
}
