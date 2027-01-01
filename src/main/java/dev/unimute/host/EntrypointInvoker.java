package dev.unimute.host;

import dev.unimute.failure.CapabilityGapCodes;
import dev.unimute.ir.UmIr;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.objectweb.asm.Type;

/**
 * 入口点执行：把 UMIR 里声明的入口点变成一次真实的调用。
 *
 * <p>UMIR 只描述「谁、在哪个插槽、哪个类的哪个方法」；这里负责剩下的部分：
 * 用 {@link ModClassLoader} 装载声明类、按描述符找方法（{@code name+descriptor} 精确匹配，
 * 沿父类与接口链查找）、实例入口点先用无参构造器实例化、带参入口点向
 * {@link EntrypointArgumentProvider} 取实参（与预检读同一份能力声明）。
 *
 * <p>失败一律带码（CLS-022），且「谁的责任」按证据形态分开：
 * 模组自己抛异常 / 类里没有这个方法 / 没有无参构造器 → {@code MOD_DEFECT}；
 * 宿主没有这个类、没有这个参数类型的实参来源 → {@code LOADER_DEFECT}（能力缺口）。
 *
 * <p>本类不打印探针、不写 stdout：入口点执行后模组自己打印的东西由宿主进程的 stdout 承接，
 * 这里只回答「这次调用真的发生了」这一事实（{@link Execution}）。
 */
public final class EntrypointInvoker {

    static final String COMPONENT = "entrypoint-executor";

    /** 「制品文件系统自证行」是否已经打过：一次运行只打一次，`HostBridge#reset()` 清掉。 */
    private static final java.util.concurrent.atomic.AtomicBoolean FILESYSTEMS_REPORTED =
            new java.util.concurrent.atomic.AtomicBoolean();

    /** 一次运行开始时清掉自证状态，否则第二次启动的日志里一行都没有。 */
    static void resetEvidence() {
        FILESYSTEMS_REPORTED.set(false);
        ModJarFileSystems.resetEvidence();
    }

    /** Kotlin 给每个类都打的注解（RUNTIME 保留）：按全名认，不在编译期依赖 Kotlin 运行时。 */
    private static final String KOTLIN_METADATA = "kotlin.Metadata";

    /** Kotlin {@code object} 的单例字段名（上游 kotlin 适配器取的就是它）。 */
    private static final String INSTANCE_FIELD = "INSTANCE";
    private static final String CONSTRUCTOR = "<init>";
    private static final String STATIC_INITIALIZER = "<clinit>";

    /**
     * 原版引导守卫的消息前缀（1.20.1 {@code net.minecraft.server.Bootstrap#createBootstrapError}）：
     * 未引导时 {@code MappedRegistry} 的构造器调它，抛 {@code IllegalArgumentException: Not bootstrapped
     * (called from registry …)}。认前缀而不是 {@code contains}：模组自己的异常里提到这几个词不算守卫。
     */
    private static final String BOOTSTRAP_GUARD_PREFIX = "Not bootstrapped";

    private final EntrypointArgumentProvider arguments;

    /**
     * @param arguments 入口点实参来源；预检与执行必须用同一份能力声明，因此这里不接受 null
     */
    public EntrypointInvoker(EntrypointArgumentProvider arguments) {
        this.arguments = Objects.requireNonNull(arguments, "arguments");
    }

    /** 一次成功的调用：插槽、声明类、方法名与描述符，都是 UMIR 里的原值，不加工。 */
    public record Execution(UmIr.Slot slot, String modId, String className, String methodName, String descriptor) {

        /** 一行可审计的执行记录：{@code modId@SLOT 类#方法描述符}。 */
        public String describe() {
            return modId + "@" + slot.name() + " " + className + "#" + methodName + descriptor;
        }
    }

    /**
     * 入口点对象只构造一次：我们的执行与模组自己的 {@code FabricLoader#getEntrypoints} 必须拿到**同一个对象**。
     *
     * <p>上游就是这么做的（{@code EntrypointStorage} 按容器缓存实例）：模组在 {@code onInitialize} 里
     * 问「谁注册了 main 入口点」时拿到的就是别人正在跑的那个对象，身份相等。两次各构造一个，
     * 模组按 {@code ==} 判同一性的分支会走错，而日志里什么都没有。
     */
    private final Map<String, Object> entrypointInstances = new LinkedHashMap<>();

    /**
     * 取（必要时构造并缓存）一个入口点对象的实例。
     *
     * <p>只对该入口点**声明的方法**做准备，不调用它——调用是 {@link #invoke} 的事。构造期失败照旧带码抛。
     */
    public Object entrypointInstance(ModClassLoader loader, String modId, UmIr.Entrypoint entrypoint) {
        Objects.requireNonNull(loader, "loader");
        Objects.requireNonNull(modId, "modId");
        Objects.requireNonNull(entrypoint, "entrypoint");
        String key = modId + "|" + entrypoint.className();
        Object cached = entrypointInstances.get(key);
        if (cached != null) {
            return cached;
        }
        Class<?> declared = loader.load(entrypoint.className());
        Object instance = instantiate(declared, loader, modId, entrypoint);
        entrypointInstances.put(key, instance);
        return instance;
    }

    /** 自定义 Fabric 入口点键（jei_mod_plugin 等）的按需实例化；同一 (mod, 类) 缓存同一份对象。 */
    public Object customEntrypointInstance(ModClassLoader loader, String modId, String className) {
        Objects.requireNonNull(loader, "loader");
        Objects.requireNonNull(modId, "modId");
        Objects.requireNonNull(className, "className");
        String key = modId + "|custom:" + className;
        Object cached = entrypointInstances.get(key);
        if (cached != null) {
            return cached;
        }
        UmIr.Entrypoint synthetic = new UmIr.Entrypoint(UmIr.Slot.INIT, className, "<custom-entrypoint>", "()V",
                "", className.replace('.', '/') + ".class",
                new UmIr.Origin("fabric.mod.json", "fabric.mod.json", "/entrypoints/" + className), null);
        Class<?> declared = loader.load(className);
        Object instance = instantiate(declared, loader, modId, synthetic);
        entrypointInstances.put(key, instance);
        return instance;
    }

    /**
     * 执行一个入口点。
     *
     * @throws ModClassLoader.HostFailureException 任何失败形态，携带具体码与归因
     */
    public Execution invoke(ModClassLoader loader, String modId, UmIr.Entrypoint entrypoint) {
        // 一次运行只打一次：第一个入口点执行前，把「制品文件系统开着几个」报出来。
        // 放在这里而不是装载处，是因为装载处没有「一次运行」的边界；入口点执行是模组第一次真正用文件系统的地方。
        if (FILESYSTEMS_REPORTED.compareAndSet(false, true)) {
            HostJournal.out().println(ModJarFileSystems.summaryLine());
        }
        Objects.requireNonNull(loader, "loader");
        Objects.requireNonNull(modId, "modId");
        Objects.requireNonNull(entrypoint, "entrypoint");
        if (STATIC_INITIALIZER.equals(entrypoint.methodName())) {
            throw malformed(
                    modId, entrypoint, "入口点方法名是 <clinit>：静态初始化器不能被当作入口点调用，它由类装载自动触发");
        }
        Type[] parameterTypes;
        try {
            parameterTypes = Type.getArgumentTypes(entrypoint.descriptor());
        } catch (IllegalArgumentException malformedDescriptor) {
            throw malformed(
                    modId,
                    entrypoint,
                    "描述符不是合法方法描述符: " + entrypoint.descriptor() + "（" + malformedDescriptor.getMessage() + "）");
        }

        System.err.println("entrypoint-start class=" + entrypoint.className() + " method="
                + entrypoint.methodName() + entrypoint.descriptor() + " mod=" + modId);
        Class<?> declared = loader.load(entrypoint.className());
        System.err.println("entrypoint-loaded class=" + declared.getName() + " classLoader="
                + declared.getClassLoader() + " super=" + declared.getSuperclass());
        Class<?>[] parameters = parameterClasses(loader, modId, entrypoint, parameterTypes);
        // 实参能不能凑出来先判：那是我们的能力缺口（LOADER_DEFECT），比「模组方法不在」更该先说。
        // 顺序反过来会把「宿主喂不了参数」一路掩盖成「模组方法不存在」，玩家看到的是指责模组。
        // 构造器入口点与实例方法入口点走**同一份**实参来源：上游按构造器签名给参数（Forge @Mod 的
        // (IEventBus, ModContainer) 是常规形态）。写死 new Object[0] 会让带参构造器在 newInstance 时抛
        // IllegalArgumentException，而它不在下面的 catch 覆盖里——入口点不执行，也不成带码缺口。
        Object[] supplied = arguments(loader, modId, entrypoint, parameterTypes);
        // 构造器入口点（Forge @Mod 的常规形态）必须先于方法查找：反射的方法列表里没有 <init>，
        // 先查方法会让「构造器明明在」的制品被判成 ENTRYPOINT_METHOD_ABSENT，那是误报不是缺口。
        if (CONSTRUCTOR.equals(entrypoint.methodName())) {
            return construct(declared, loader, modId, entrypoint, parameters, supplied);
        }
        Method found = lookup(loader, modId, entrypoint, declared);
        if (found == null) {
            String detail = "入口点 " + entrypoint.slot() + " 声明的 " + entrypoint.className() + "#"
                    + entrypoint.methodName() + entrypoint.descriptor()
                    + " 在类及其父类/接口链里不存在；声明与制品字节码不一致"
                    + "；诊断=这个 Class 上实际声明的方法 " + declaredMethods(declared)
                    + "，super=" + (declared.getSuperclass() == null ? "null" : declared.getSuperclass().getName())
                    + "，classLoader=" + declared.getClassLoader()
                    + "，jar=" + loader.jar();
            // 诊断行走 stderr：用例普遍用 System.setOut 收 stdout，这一行因此会被收走、拿不到——
            // 而它正是「findMethod 为什么全空」的唯一现场。stderr 不被收，落进 JUnit 的 system-err。
            System.err.println("entrypoint-method-absent " + detail);
            throw new ModClassLoader.HostFailureException(HostFailure.refuseModDefect(
                    modId,
                    HostFailure.ENTRYPOINT_METHOD_ABSENT,
                    "CLS-022",
                    detail,
                    List.of(entrypoint.classEntry(), entrypoint.origin().pointer())));
        }
        Method method = found;
        Object instance = Modifier.isStatic(method.getModifiers())
                ? null
                : entrypointInstance(loader, modId, entrypoint);
        // 诊断：入口点到底调了没、在哪个加载器里调的、类对象是谁。stderr 不被用例的 System.setOut 收走，
        // 下一次 JUnit XML 的 system-err 能看到——「跑过但计数为 0」只可能是调失败或调进了另一个同名类。
        System.err.println("entrypoint-invoke class=" + declared.getName()
                + " classLoader=" + declared.getClassLoader()
                + " method=" + method.getName() + Type.getMethodDescriptor(method)
                + " static=" + Modifier.isStatic(method.getModifiers())
                + " instanceLoader=" + (instance == null ? "null" : instance.getClass().getClassLoader())
                + " mod=" + modId + " thread=" + Thread.currentThread().getName());
        try {
            call(method, instance, loader, modId, entrypoint, supplied);
        } catch (ModClassLoader.HostFailureException failure) {
            System.err.println("entrypoint-invoke-failed class=" + declared.getName()
                    + " classLoader=" + declared.getClassLoader()
                    + " code=" + failure.failure().code()
                    + " detail=" + failure.failure().detail());
            throw failure;
        }
        System.err.println("entrypoint-invoke-ok class=" + declared.getName());
        return new Execution(
                entrypoint.slot(), modId, entrypoint.className(), entrypoint.methodName(), entrypoint.descriptor());
    }

    /**
     * 找入口点方法。反射读方法签名会把参数类型解析成 {@code Class}，宿主缺某个类型时 JVM 在这里抛
     * {@code NoClassDefFoundError}——那是我们的 API 缺口，不能让它裸逃到进程边界被读成「加载器崩了」。
     *
     * @return 找到的方法；没有同名同描述符的方法时返回 {@code null}
     */
    private static Method lookup(
            ModClassLoader loader, String modId, UmIr.Entrypoint entrypoint, Class<?> declared) {
        try {
            return findMethod(declared, entrypoint.methodName(), entrypoint.descriptor()).orElse(null);
        } catch (LinkageError broken) {
            throw new ModClassLoader.HostFailureException(ModClassLoader.classifyLinkage(
                    modId,
                    loader.jar(),
                    loader.getParent(),
                    broken,
                    "入口点 " + entrypoint.className() + "#" + entrypoint.methodName() + entrypoint.descriptor()
                            + " 的方法签名无法解析",
                    List.of(entrypoint.classEntry(), entrypoint.origin().pointer())));
        }
    }

    /** 描述符里的参数类型 → Class：类型解析不出来说明宿主缺这个类，按能力缺口拒绝。 */
    private static Class<?>[] parameterClasses(
            ModClassLoader loader, String modId, UmIr.Entrypoint entrypoint, Type[] parameterTypes) {
        Class<?>[] classes = new Class<?>[parameterTypes.length];
        for (int index = 0; index < parameterTypes.length; index++) {
            classes[index] = switch (parameterTypes[index].getSort()) {
                case Type.OBJECT -> loadParameterType(loader, parameterTypes[index].getClassName());
                case Type.ARRAY -> arrayClass(loader, parameterTypes[index]);
                case Type.BOOLEAN -> boolean.class;
                case Type.BYTE -> byte.class;
                case Type.CHAR -> char.class;
                case Type.SHORT -> short.class;
                case Type.INT -> int.class;
                case Type.FLOAT -> float.class;
                case Type.LONG -> long.class;
                case Type.DOUBLE -> double.class;
                case Type.VOID -> throw malformed(modId, entrypoint, "描述符的参数列表中出现了 void");
                default -> throw malformed(
                        modId, entrypoint, "描述符参数类型无法解析: " + parameterTypes[index].getDescriptor());
            };
        }
        return classes;
    }

    /**
     * 参数类型的请求名先按命名空间翻译一次：Fabric 线宿主的索引是 intermediary（{@code class_2561}），
     * 而制品按 mojmap 写原版类（{@code net.minecraft.network.chat.Component}）——按原名装载必然
     * 「既不在制品内、也不在宿主可见范围内」。请求名翻到宿主命名空间后宿主答得出就继续；
     * 翻不出（或翻译结果与原名相同）按原名装载，原有的拒绝判据不变——这不是放宽，
     * 是「请求名在另一个命名空间」这个事实的翻译。
     */
    private static Class<?> loadParameterType(ModClassLoader loader, String binaryName) {
        try {
            return loader.load(binaryName);
        } catch (ModClassLoader.HostFailureException unresolved) {
            String translated = ModByteProjection.projectedClassName(binaryName.replace('.', '/'))
                    .map(internal -> internal.replace('/', '.'))
                    .filter(candidate -> !candidate.equals(binaryName))
                    .orElse(null);
            if (translated == null) {
                throw unresolved;
            }
            return loader.load(translated);
        }
    }

    private static Class<?> arrayClass(ModClassLoader loader, Type arrayType) {
        Class<?> component = arrayType.getElementType().getSort() == Type.OBJECT
                ? loadParameterType(loader, arrayType.getElementType().getClassName())
                : primitive(arrayType.getElementType());
        return arrayClass(component, arrayType.getDimensions());
    }

    /**
     * 按维度数建数组类。
     *
     * <p>为什么维度要显式传：{@code Type.getElementType()} 剥掉的是**全部**维度，
     * {@code [[I} 的元素类型是 {@code I}。按「元素类型 + 一层数组」去构造，得到的是 {@code int[]}，
     * 而方法参数声明的是 {@code int[][]}——反射调用当场 {@code IllegalArgumentException}，
     * 且报错只说参数不匹配，不指向这里。
     */
    static Class<?> arrayClass(Class<?> component, int dimensions) {
        if (dimensions <= 0) {
            throw new IllegalArgumentException("数组维度必须为正: " + dimensions);
        }
        return java.lang.reflect.Array.newInstance(component, new int[dimensions]).getClass();
    }

    private static Class<?> primitive(Type type) {
        return switch (type.getSort()) {
            case Type.BOOLEAN -> boolean.class;
            case Type.BYTE -> byte.class;
            case Type.CHAR -> char.class;
            case Type.SHORT -> short.class;
            case Type.INT -> int.class;
            case Type.FLOAT -> float.class;
            case Type.LONG -> long.class;
            case Type.DOUBLE -> double.class;
            default -> throw new IllegalArgumentException("不是基本类型: " + type);
        };
    }

    /** 取实参：先问能力声明，再向来源要对象；两侧任一缺失都带码，绝不传 null 顶替。 */
    private Object[] arguments(
            ModClassLoader loader, String modId, UmIr.Entrypoint entrypoint, Type[] parameterTypes) {
        if (parameterTypes.length == 0) {
            return new Object[0];
        }
        List<String> missing = new ArrayList<>();
        for (Type parameterType : parameterTypes) {
            String typeName = EntrypointArgumentProvider.typeName(parameterType);
            if (!arguments.supplies(typeName)) {
                missing.add(typeName);
            }
        }
        if (!missing.isEmpty()) {
            throw new ModClassLoader.HostFailureException(HostFailure.refuseLoaderGap(
                    COMPONENT,
                    CapabilityGapCodes.Code.ENTRYPOINT_ARGUMENT_UNSUPPORTED.code(),
                    "CLS-004",
                    modId,
                    "入口点 " + entrypoint.className() + "#" + entrypoint.methodName() + entrypoint.descriptor()
                            + " 需要的参数类型 " + missing + " 不在宿主可提供清单内（宿主能提供: "
                            + new java.util.TreeSet<>(arguments.suppliedTypes()) + "），拒绝用占位对象顶替"));
        }
        try {
            Object[] supplied = arguments.argumentsFor(entrypoint.className(), entrypoint.descriptor());
            if (supplied.length != parameterTypes.length) {
                throw new ModClassLoader.HostFailureException(HostFailure.refuseLoaderGap(
                        COMPONENT,
                        HostFailure.ENTRYPOINT_ARGUMENT_SOURCE_MISSING,
                        "CLS-004",
                        modId,
                        "实参来源为 " + entrypoint.className() + entrypoint.descriptor() + " 返回了 "
                                + supplied.length + " 个对象，描述符要求 " + parameterTypes.length
                                + " 个：运行时与能力声明不一致"));
            }
            return supplied;
        } catch (IllegalArgumentException refused) {
            throw new ModClassLoader.HostFailureException(HostFailure.refuseLoaderGap(
                    COMPONENT,
                    CapabilityGapCodes.Code.ENTRYPOINT_ARGUMENT_UNSUPPORTED.code(),
                    "CLS-004",
                    modId,
                    "实参来源拒绝为 " + entrypoint.className() + entrypoint.descriptor() + " 提供对象: "
                            + refused.getMessage()));
        } catch (IllegalStateException missingSource) {
            throw new ModClassLoader.HostFailureException(HostFailure.refuseLoaderGap(
                    COMPONENT,
                    HostFailure.ENTRYPOINT_ARGUMENT_SOURCE_MISSING,
                    "CLS-004",
                    modId,
                    "宿主执行器没有安装实参来源: " + missingSource.getMessage()));
        }
    }

    /**
     * 实例入口点：先认 {@code object} 单例，再走无参构造器；构造器自己抛异常按模组缺陷定责。
     *
     * <p><b>为什么先认单例</b>：Kotlin 的 {@code object Foo : ModInitializer} 编译出来是「私有构造器 +
     * 公开静态 {@code INSTANCE} 字段」。只按 {@code getDeclaredConstructor()} 走，会有两种坏结果：
     * 私有构造器可访问时我们造出**第二个实例**（模组写在 object 里的状态从此分叉，乐观分支全错），
     * 构造器**真的不存在**时以 {@code ENTRYPOINT_CONSTRUCTOR_ABSENT}（MOD_DEFECT）失败——那是模组写错了；
     * 构造器**存在但不可访问**时以 {@code ENTRYPOINT_INACCESSIBLE}（LOADER_DEFECT）失败——那是我们的债
     * （主流加载器在这里做 {@code setAccessible}）。旧注释曾把这两件事都记成模组的错，那笔账已按原因拆开。
     * 上游 Fabric 的 kotlin 语言适配器就是取 {@code INSTANCE}，我们按同一形态判定，不猜。
     *
     * <p><b>判据（可证伪）</b>：类上有 {@code kotlin.Metadata} 注解**且**有一个公开静态、
     * 类型可赋给自己的 {@code INSTANCE} 字段。两个条件同时成立才当 Kotlin object——只看字段名会把普通单例
     * 类的构造路径换成取字段，那是把上游 Java 适配器的语义改掉了。
     */
    private static Object instantiate(
            Class<?> type, ModClassLoader loader, String modId, UmIr.Entrypoint entrypoint) {
        Optional<Object> singleton = kotlinSingleton(type, loader);
        if (singleton.isPresent()) {
            return singleton.get();
        }
        boolean kotlinClass = hasKotlinMetadata(type);
        Constructor<?> constructor;
        try {
            constructor = type.getDeclaredConstructor();
        } catch (NoSuchMethodException absent) {
            if (kotlinClass) {
                throw new ModClassLoader.HostFailureException(HostFailure.refuseLoaderGap(
                        COMPONENT,
                        CapabilityGapCodes.Code.LANGUAGE_ADAPTER_UNSUPPORTED.code(),
                        "CLS-022",
                        modId,
                        "Kotlin 入口点 " + type.getName() + " 既没有无参构造器，也没有可用的 INSTANCE 单例字段："
                                + "上游靠 kotlin 语言适配器实例化的形态加载器还没做完（这是能力缺口，不是模组写错）"));
            }
            throw new ModClassLoader.HostFailureException(HostFailure.refuseModDefect(
                    modId,
                    HostFailure.ENTRYPOINT_CONSTRUCTOR_ABSENT,
                    "CLS-022",
                    "实例入口点 " + type.getName() + " 没有无参构造器，宿主无法实例化后调用 "
                            + entrypoint.methodName() + entrypoint.descriptor(),
                    List.of(entrypoint.classEntry(), entrypoint.origin().pointer())));
        }
        if (!constructor.trySetAccessible()) {
            throw new ModClassLoader.HostFailureException(HostFailure.refuseLoaderGap(
                    COMPONENT,
                    HostFailure.ENTRYPOINT_INACCESSIBLE,
                    "CLS-022",
                    modId,
                    "入口点类 " + type.getName() + " 的无参构造器不可访问（模块或可见性限制）"));
        }
        String previousMod = enterModContext(modId);
        Thread contextThread = Thread.currentThread();
        ClassLoader previousContext = contextThread.getContextClassLoader();
        contextThread.setContextClassLoader(loader);
        try {
            return constructor.newInstance();
        } catch (InvocationTargetException thrown) {
            throw aware(loader, modId, entrypoint, "入口点类的构造器抛出异常", thrown.getCause());
        } catch (ReflectiveOperationException | LinkageError broken) {
            throw aware(loader, modId, entrypoint, "入口点类无法实例化", broken);
        } finally {
            contextThread.setContextClassLoader(previousContext);
            leaveModContext(previousMod);
        }
    }

    /**
     * 读 Kotlin {@code object} 单例（{@code INSTANCE}）时也要把 TCCL 切到模组加载器：读静态字段会触发
     * 该类的 {@code <clinit>}，而 {@code <clinit>} 里读资源 / 走 {@code ServiceLoader} 的模组代码要看见
     * 自己的制品（与构造器、入口点方法同一口径）。
     */
    private static Optional<Object> kotlinSingleton(Class<?> type, ModClassLoader loader) {
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        thread.setContextClassLoader(loader);
        try {
            return kotlinObject(type);
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    /**
     * 进入某模组的入口点执行上下文：把 {@link HostBridge#currentMod()} 切到本模组。
     *
     * <p>{@code HostBridge} 的契约是「进入某个模组的执行上下文（入口点调用前后由执行器成对调用）」，
     * 而 {@code ModLoadingContext.container()} 正是读 {@code HostBridge.currentMod()} 来决定当前配置
     * 属于哪个模组容器。此前这里只切了线程上下文类加载器、没切 {@code HostBridge}，导致多个模组各自在
     * 构造器里注册默认文件名（{@code <modId>-server.toml}）的配置时，全部以 {@code minecraft} 身份
     * 登记 {@code minecraft-server.toml}，第二个模组直接撞 ConfigTracker「Config conflict detected」。
     *
     * <p>沿用 {@code EventDispatch} 的成对惯例：返回进入前的归属模组，退出时成对恢复（允许嵌套）。
     */
    private static String enterModContext(String modId) {
        String previousMod = HostBridge.currentMod();
        HostBridge.enter(modId);
        return previousMod;
    }

    private static void leaveModContext(String previousMod) {
        if (previousMod != null) {
            HostBridge.enter(previousMod);
        } else {
            HostBridge.leave();
        }
    }

    /** 类上有没有 {@code kotlin.Metadata}：按注解全名认，不在编译期依赖 Kotlin 运行时。 */
    static boolean hasKotlinMetadata(Class<?> type) {
        for (java.lang.annotation.Annotation annotation : type.getDeclaredAnnotations()) {
            if (annotation.annotationType().getName().equals(KOTLIN_METADATA)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Kotlin {@code object} 的单例：公开静态 {@code INSTANCE} 字段，且类型可赋给入口点类本身。
     *
     * <p>读不到（没有这个字段、不是静态、不可访问、类型不符）就返回空——由调用方回落到构造器路径。
     * 这里不抛：它只是「这个类不是 object 形态」的一种回答，不是错误。
     */
    static Optional<Object> kotlinObject(Class<?> type) {
        if (!hasKotlinMetadata(type)) {
            return Optional.empty();
        }
        // 用「取字段表再筛」而不是 `getField` + catch：没有这个字段是**这个类不是 object 形态**的正常回答，
        // 不该靠异常表达；catch 里再返回默认值正是 SC002/SC004 要拦的形态（把「没读到」写成「没有」）。
        return java.util.Arrays.stream(type.getFields())
                .filter(candidate -> candidate.getName().equals(INSTANCE_FIELD))
                .filter(candidate -> Modifier.isStatic(candidate.getModifiers()))
                .filter(candidate -> type.isAssignableFrom(candidate.getType()))
                .findFirst()
                .flatMap(EntrypointInvoker::singletonValue);
    }

    /** 取静态单例字段的值；取不到（不可访问）是加载器视角的错误，必须抛而不是回落。 */
    private static Optional<Object> singletonValue(Field field) {
        try {
            return Optional.ofNullable(field.get(null));
        } catch (IllegalAccessException denied) {
            throw new IllegalStateException("Kotlin object 的 " + field.getDeclaringClass().getName() + "."
                    + INSTANCE_FIELD + " 不可访问（模块或可见性限制）：入口点无法取到那个唯一实例", denied);
        }
    }

    private static Execution construct(
            Class<?> type,
            ModClassLoader loader,
            String modId,
            UmIr.Entrypoint entrypoint,
            Class<?>[] parameters,
            Object[] supplied) {
        Constructor<?> constructor;
        try {
            constructor = type.getDeclaredConstructor(parameters);
        } catch (NoSuchMethodException absent) {
            throw new ModClassLoader.HostFailureException(HostFailure.refuseModDefect(
                    modId,
                    HostFailure.ENTRYPOINT_CONSTRUCTOR_ABSENT,
                    "CLS-022",
                    "构造器入口点 " + type.getName() + " 缺少 " + entrypoint.descriptor() + " 的构造器"
                            + "（构造器不继承，这一档只可能是不一致或无参形态对不上）",
                    List.of(entrypoint.classEntry(), entrypoint.origin().pointer())));
        }
        if (!constructor.trySetAccessible()) {
            throw new ModClassLoader.HostFailureException(HostFailure.refuseLoaderGap(
                    COMPONENT,
                    HostFailure.ENTRYPOINT_INACCESSIBLE,
                    "CLS-022",
                    modId,
                    "构造器入口点 " + type.getName() + entrypoint.descriptor() + " 不可访问"));
        }
        // 构造器入口点同样要在模组自己的上下文里跑（见 call 里那段理由），且 HostBridge 归属必须同步切到本模组。
        Thread thread = Thread.currentThread();
        ClassLoader previousContext = thread.getContextClassLoader();
        thread.setContextClassLoader(loader);
        String previousMod = enterModContext(modId);
        try {
            constructor.newInstance(supplied);
        } catch (InvocationTargetException thrown) {
            throw aware(loader, modId, entrypoint, "构造器入口点抛出异常", thrown.getCause());
        } catch (ReflectiveOperationException | LinkageError broken) {
            throw aware(loader, modId, entrypoint, "构造器入口点无法调用", broken);
        } finally {
            leaveModContext(previousMod);
            thread.setContextClassLoader(previousContext);
        }
        return new Execution(
                entrypoint.slot(), modId, entrypoint.className(), entrypoint.methodName(), entrypoint.descriptor());
    }

    private static void call(
            Method method,
            Object instance,
            ModClassLoader loader,
            String modId,
            UmIr.Entrypoint entrypoint,
            Object[] supplied) {
        if (!method.trySetAccessible()) {
            throw new ModClassLoader.HostFailureException(HostFailure.refuseLoaderGap(
                    COMPONENT,
                    HostFailure.ENTRYPOINT_INACCESSIBLE,
                    "CLS-022",
                    modId,
                    "入口点方法 " + method.getDeclaringClass().getName() + "#" + entrypoint.methodName()
                            + entrypoint.descriptor() + " 不可访问（不是 public 且无法开放反射访问）"));
        }
        // 上下文类加载器：入口点执行期间必须是**这个模组自己的加载器**。
        // 模组读自己 jar 里的资源（语言文件、配置模板、data/）普遍走
        // Thread.currentThread().getContextClassLoader().getResourceAsStream(...)，而这条线程的 TCCL
        // 在接缝里被设成宿主加载器——宿主加载器看不到任何模组 jar，那些读取会静默拿到 null，
        // 症状是模组入口点里一个 NPE，报错指向模组自己（与 CodeSource 位置为 null 同一族病）。
        Thread thread = Thread.currentThread();
        ClassLoader previousContext = thread.getContextClassLoader();
        thread.setContextClassLoader(loader);
        String previousMod = enterModContext(modId);
        try {
            // 返回值（例如 Forge 的 main）不参与任何分配：调用发生过就是全部事实。
            method.invoke(instance, supplied);
        } catch (InvocationTargetException thrown) {
            throw aware(loader, modId, entrypoint, "入口点方法抛出异常", thrown.getCause());
        } catch (IllegalArgumentException mismatch) {
            // 归因：实参是我们自己供的（EntrypointArgumentProvider / 各加载器族的实参映射），供错了是加载器的债。
            // 归成 MOD_DEFECT 会让玩家去删一个正确的模组，而问题在这一侧的实参构造。
            throw new ModClassLoader.HostFailureException(HostFailure.refuseLoaderGap(
                    COMPONENT,
                    HostFailure.ENTRYPOINT_ARGUMENT_SHAPE_MISMATCH,
                    "CLS-004",
                    modId,
                    shapeMismatchDetail(entrypoint, method.getParameterTypes(), supplied, mismatch.getMessage())));
        } catch (IllegalAccessException refused) {
            throw new ModClassLoader.HostFailureException(HostFailure.refuseLoaderGap(
                    COMPONENT,
                    HostFailure.ENTRYPOINT_INACCESSIBLE,
                    "CLS-022",
                    modId,
                    "入口点方法 " + entrypoint.methodName() + entrypoint.descriptor() + " 拒绝反射调用: "
                            + refused.getMessage()));
        } catch (LinkageError broken) {
            throw aware(loader, modId, entrypoint, "入口点调用触发链接错误", broken);
        } finally {
            leaveModContext(previousMod);
            thread.setContextClassLoader(previousContext);
        }
    }

    /**
     * 「实参与形参对不上」这一行 detail 的**唯一来源**：产出点与用例都取它。
     *
     * <p>下标是 **0 基**（与 {@code Object[] supplied} 一致），并写明实参个数、那一格的实际类型与形参期望类型——
     * 只写「类型不匹配」的话，读的人还得再猜一次是哪一格。
     */
    static String shapeMismatchDetail(
            UmIr.Entrypoint entrypoint, Class<?>[] parameterTypes, Object[] supplied, String reflectionMessage) {
        int mismatchAt = firstShapeMismatch(supplied, parameterTypes);
        String where = mismatchAt < 0
                ? "逐个比过类型也没找到不符的那一格，反射自己报的是：" + reflectionMessage
                : "第 " + mismatchAt + " 个（0 基）是 " + describeShape(supplied[mismatchAt])
                        + "，形参要 " + parameterTypes[mismatchAt].getName();
        return "入口点 " + entrypoint.className() + "#" + entrypoint.methodName() + entrypoint.descriptor()
                + " 的实参与形参对不上：加载器供了 " + supplied.length + " 个，" + where;
    }

    /**
     * 第一个「实参与形参对不上」的下标（**0 基**，与 {@code Object[] supplied} 的下标一致）；全对得上返回 {@code -1}。
     *
     * <p>{@code Method.invoke} 抛的 {@code IllegalArgumentException} 不带下标，所以这一格必须我们自己算——
     * 否则 detail 只能写「类型不匹配」，读的人还得再猜一次是哪一格。
     *
     * <p>归一同反射的接受规则：引用类型按 {@code isInstance}；基本类型按装箱 + 数值拓宽
     * （{@code byte → short/int/long/float/double} 这类），否则会把反射本来接受的实参报成不符。
     */
    static int firstShapeMismatch(Object[] supplied, Class<?>[] parameterTypes) {
        if (supplied.length != parameterTypes.length) {
            return -1;
        }
        for (int index = 0; index < supplied.length; index++) {
            if (!accepts(parameterTypes[index], supplied[index])) {
                return index;
            }
        }
        return -1;
    }

    private static boolean accepts(Class<?> parameter, Object value) {
        if (value == null) {
            return !parameter.isPrimitive();
        }
        if (!parameter.isPrimitive()) {
            return parameter.isInstance(value);
        }
        if (parameter == boolean.class) {
            return value instanceof Boolean;
        }
        if (parameter == char.class) {
            return value instanceof Character;
        }
        if (parameter == byte.class) {
            return value instanceof Byte;
        }
        if (parameter == short.class) {
            return value instanceof Byte || value instanceof Short;
        }
        if (parameter == int.class) {
            return value instanceof Byte || value instanceof Short || value instanceof Character
                    || value instanceof Integer;
        }
        if (parameter == long.class) {
            return value instanceof Byte || value instanceof Short || value instanceof Character
                    || value instanceof Integer || value instanceof Long;
        }
        if (parameter == float.class) {
            return value instanceof Byte || value instanceof Short || value instanceof Character
                    || value instanceof Integer || value instanceof Long || value instanceof Float;
        }
        if (parameter == double.class) {
            return value instanceof Byte || value instanceof Short || value instanceof Character
                    || value instanceof Integer || value instanceof Long || value instanceof Float
                    || value instanceof Double;
        }
        return false;
    }

    private static String describeShape(Object value) {
        return value == null ? "null" : value.getClass().getName();
    }

    /**
     * 异常链里有没有原版引导守卫。
     *
     * <p>1.20.1 的守卫抛的是 {@code IllegalArgumentException}：{@code Bootstrap.createBootstrapError} 在
     * {@code MappedRegistry} 构造器里看到 {@code !isBootstrapped} 时给出
     * {@code "Not bootstrapped (called from registry ResourceKey[minecraft:root / minecraft:root])"}，
     * 再被注册表类的 {@code <clinit>} 包成 {@code ExceptionInInitializerError}（实测：balm / curios /
     * Botania / fabric-registry-sync）。此前这里只认 {@code IllegalStateException}，真实失败于是穿到
     * {@code ExceptionInInitializerError} 分支被记成 {@code MOD_CLASS_INIT_FAILED}（模组缺陷）——
     * 类型判据错了，归责就整条反了。{@code IllegalStateException} 仍一并认，兼容已有的夹具与旧形态。
     */
    static boolean notBootstrapped(Throwable thrown) {
        for (Throwable current = thrown; current != null; current = current.getCause()) {
            if (isBootstrapGuard(current)) {
                return true;
            }
            if (current.getCause() == current) {
                break;
            }
        }
        return false;
    }

    /** 一个异常对象是不是原版引导守卫：类型是 {@code Bootstrap.createBootstrapError} 的两种 Runtime 形态之一，且消息以守卫原文开头。 */
    private static boolean isBootstrapGuard(Throwable current) {
        if (!(current instanceof IllegalArgumentException) && !(current instanceof IllegalStateException)) {
            return false;
        }
        String message = current.getMessage();
        return message != null && message.startsWith(BOOTSTRAP_GUARD_PREFIX);
    }

    /**
     * 逃逸异常的可复核描述：**类型 + 消息 + 整条 cause 链 + 首帧与宿主帧**。
     *
     * <p><b>为什么必须有帧</b>：只打 {@code 类型: 消息} 时，{@code FileSystemNotFoundException: null} 这类
     * 「消息本身就是 null」的异常在日志里等于没有线索——读的人分不清是模组自己要读包内资源、还是我们给的
     * 类来源/资源 URL 不是它期待的形状。首帧说明「谁抛的」，模组帧说明「它当时在干什么」，我们的帧
     * （{@code HostClassLoader}/{@code ModClassLoader}）说明「是不是在我们这一侧折的」。
     *
     * <p>选帧规则：先取前 {@value #FRAME_LIMIT} 帧原文，再额外附上第一条属于宿主加载器的帧（如果不在前面出现过）。
     * 两条都缺时明说「无帧」，不许留空——空串与「没有栈」在读日志时长得一样。
     */
    static String describe(Throwable thrown) {
        if (thrown == null) {
            return "（没有异常对象）";
        }
        StringBuilder text = new StringBuilder(thrown.getClass().getName()).append(": ").append(thrown.getMessage());
        int depth = 0;
        for (Throwable cause = thrown.getCause(); cause != null && depth < CAUSE_LIMIT; cause = cause.getCause()) {
            text.append(" | cause=").append(cause.getClass().getName()).append(": ").append(cause.getMessage());
            if (cause.getCause() == cause) {
                break;
            }
            depth++;
        }
        StackTraceElement[] frames = thrown.getStackTrace();
        if (frames.length == 0) {
            return text.append(" | 无帧").toString();
        }
        int shown = Math.min(FRAME_LIMIT, frames.length);
        for (int i = 0; i < shown; i++) {
            text.append(" | at ").append(frames[i]);
        }
        if (frames.length > shown) {
            text.append(" | +").append(frames.length - shown).append("帧");
        }
        for (StackTraceElement frame : frames) {
            if (frame.getClassName().startsWith(LOADER_FRAME_PREFIX)) {
                text.append(" | loader=").append(frame);
                break;
            }
        }
        return text.toString();
    }

    /** {@code describe} 里「首几帧」的上限：够看出模组在干什么，又不至于把一行日志撑成一段。 */
    private static final int FRAME_LIMIT = 6;

    /** {@code cause} 链的上限：真实形态很少超过三层，多了是环。 */
    private static final int CAUSE_LIMIT = 4;

    /** 属于「我们这一侧」的帧前缀：命中它就把那一帧单独标出来（是不是在我们这里折的）。 */
    private static final String LOADER_FRAME_PREFIX = "dev.unimute.host.";

    /**
     * 把调用中逃出来的东西折成具体码：静态初始化失败 → {@code MOD_CLASS_INIT_FAILED}，
     * 链接错误 → {@code MOD_CLASS_LINK_FAILED}，其余（模组自己抛的）→ {@code ENTRYPOINT_INVOCATION_FAILED}。
     */
    private static ModClassLoader.HostFailureException aware(
            ModClassLoader loader, String modId, UmIr.Entrypoint entrypoint, String what, Throwable thrown) {
        String reference = "入口点 " + entrypoint.className() + "#" + entrypoint.methodName()
                + entrypoint.descriptor();
        // 判据：入口点执行的前提条件不满足时，归加载器缺陷，不归模组缺陷——前提是我们该负责的运行时状态。
        // 原版 Bootstrap 的守卫原文是 "Not bootstrapped"，而唯一调 Bootstrap.bootStrap() 的是
        // net.minecraft.client.main.Main（字节码 1170 处 invokestatic acs.a()），我们在这之前跑入口点。
        if (notBootstrapped(thrown)) {
            return new ModClassLoader.HostFailureException(HostFailure.refuseLoaderGap(
                    "entrypoint",
                    HostFailure.REGISTRY_NOT_BOOTSTRAPPED,
                    "CLS-022",
                    reference,
                    reference + " 执行时原版注册表未引导（运行路径未完成 Bootstrap.bootStrap()）："
                            + describe(thrown)));
        }
        // 无头 --run 没有真实客户端实例：若入口点里的 NPE 来自 Minecraft.getInstance() 返回 null，
        // 那是加载器运行环境缺口（不是模组写错）。装了最小客户端实例后正常不会走到这里；
        // 装不上时由本分支兜底，把它记成加载器缺口而不是 MOD_DEFECT。
        if (HeadlessClientAnchor.isMissingClientInstance(thrown)) {
            return new ModClassLoader.HostFailureException(HostFailure.refuseLoaderGap(
                    "headless-client",
                    HostFailure.ENTRYPOINT_UNEXPECTED_FAILURE,
                    "CLS-022",
                    modId,
                    reference + " 执行失败，" + what + "：入口点访问 Minecraft 客户端实例时得到 null"
                            + "（无头 --run 路径没有可用的客户端实例；这是加载器运行时缺口，不是模组缺陷）："
                            + describe(thrown)));
        }
        // ExceptionInInitializerError 是 LinkageError 的子类：先判它，否则「静态初始化失败」永远被
        // 折成 MOD_CLASS_LINK_FAILED，下面那句 MOD_CLASS_INIT_FAILED 就成了永不产出的死分支。
        if (thrown instanceof ExceptionInInitializerError initializerFailed) {
            Throwable cause = initializerFailed.getCause() == null ? initializerFailed : initializerFailed.getCause();
            // describe(cause) 带 cause 链、首几帧与宿主帧标记：只写「类型: 消息」时 NPE 一类
            // 消息为 null 的初始化失败在日志里没有栈帧，读的人分不清炸在模组类还是垫片里。
            String initDetail = reference + " 的静态初始化器抛出异常：" + describe(cause);
            // 抛出点在我们自己的垫片/宿主里（或消息带我方标记）⇒ 加载器自己的问题。反过来，抛在模组类里才是模组缺陷。
            // 这条判据此前写死成 refuseModDefect：solmaid 的入口点初始化撞上 log4j 垫片的桩，
            // 被记成 MOD_DEFECT——玩家去找模组作者，而作者是对的。
            java.util.Optional<String> ours = HostBlame.ourEvidence(cause);
            if (ours.isPresent()) {
                return new ModClassLoader.HostFailureException(HostFailure.refuseLoaderGap(
                        "entrypoint",
                        HostFailure.SHIM_MEMBER_UNIMPLEMENTED,
                        "CLS-022",
                        reference,
                        initDetail + "；归因=加载器：" + ours.get()));
            }
            return new ModClassLoader.HostFailureException(HostFailure.refuseModDefect(
                    modId,
                    HostFailure.MOD_CLASS_INIT_FAILED,
                    "CLS-022",
                    initDetail,
                    List.of(entrypoint.classEntry(), entrypoint.origin().pointer())));
        }
        if (thrown instanceof LinkageError broken) {
            return new ModClassLoader.HostFailureException(ModClassLoader.classifyLinkage(
                    modId,
                    loader.jar(),
                    loader.getParent(),
                    broken,
                    what + "（" + reference + "）",
                    List.of(entrypoint.classEntry(), entrypoint.origin().pointer())));
        }
        String description = what + "：" + describe(thrown);
        // 同上：抛出点在垫片/宿主里就归我方。这条兜底此前也无条件 refuseModDefect。
        java.util.Optional<String> ours = HostBlame.ourEvidence(thrown);
        if (ours.isPresent()) {
            return new ModClassLoader.HostFailureException(HostFailure.refuseLoaderGap(
                    "entrypoint",
                    HostFailure.SHIM_MEMBER_UNIMPLEMENTED,
                    "CLS-022",
                    reference,
                    reference + " 执行失败，" + description + "；归因=加载器：" + ours.get()));
        }
        return new ModClassLoader.HostFailureException(HostFailure.refuseModDefect(
                modId,
                HostFailure.ENTRYPOINT_INVOCATION_FAILED,
                "CLS-022",
                reference + " 执行失败，" + description,
                List.of(entrypoint.classEntry(), entrypoint.origin().pointer())));
    }

    private static ModClassLoader.HostFailureException malformed(
            String modId, UmIr.Entrypoint entrypoint, String detail) {
        return new ModClassLoader.HostFailureException(HostFailure.refuseLoaderGap(
                COMPONENT,
                HostFailure.ENTRYPOINT_DESCRIPTOR_MALFORMED,
                "CLS-006",
                modId,
                "入口点 " + entrypoint.className() + "#" + entrypoint.methodName() + entrypoint.descriptor()
                        + " 的声明不合法：" + detail));
    }

    /** {@code name+descriptor} 精确匹配，沿父类链与已实现的接口（含父接口）查找。 */
    static Optional<Method> findMethod(Class<?> type, String name, String descriptor) {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (method.getName().equals(name) && Type.getMethodDescriptor(method).equals(descriptor)) {
                    return Optional.of(method);
                }
            }
        }
        for (Class<?> iface : allInterfaces(type)) {
            for (Method method : iface.getDeclaredMethods()) {
                if (method.getName().equals(name) && Type.getMethodDescriptor(method).equals(descriptor)) {
                    return Optional.of(method);
                }
            }
        }
        return Optional.empty();
    }

    /**
     * 诊断用：这个类**自己声明**的方法（{@code 名字+描述符}，排序），用于 {@code METHOD_ABSENT} 的现场。
     *
     * <p>为什么要有它：{@code METHOD_ABSENT} 是兜底码，它只说明「按名字+描述符没找到」，说不出
     * 「这个 Class 到底有没有方法、是不是装载到了另一份字节」。把实际的成员表贴进 detail，读的人一眼能判
     * 「类装载错了」还是「声明写错了」——而此前这句话只能靠再加一次断点。
     */
    private static String declaredMethods(Class<?> type) {
        List<String> each = new ArrayList<>();
        for (Method method : type.getDeclaredMethods()) {
            each.add(method.getName() + Type.getMethodDescriptor(method));
        }
        java.util.Collections.sort(each);
        return each.toString();
    }

    private static Set<Class<?>> allInterfaces(Class<?> type) {
        Set<Class<?>> collected = new LinkedHashSet<>();
        Deque<Class<?>> pending = new ArrayDeque<>();
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            for (Class<?> iface : current.getInterfaces()) {
                pending.add(iface);
            }
        }
        while (!pending.isEmpty()) {
            Class<?> iface = pending.removeFirst();
            if (collected.add(iface)) {
                for (Class<?> parent : iface.getInterfaces()) {
                    pending.addLast(parent);
                }
            }
        }
        return collected;
    }
}
