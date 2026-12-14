package dev.unimute.host;

import dev.unimute.adapt.event.EventKind;
import dev.unimute.adapt.event.EventRule;
import dev.unimute.adapt.event.EventScanResult;
import dev.unimute.adapt.event.EventSubscription;
import dev.unimute.adapt.event.UnmappedEventSubscription;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Fabric 事件订阅的**字节码**扫描器：从模组自己的类里认出
 * 「{@code <EventHolder>.<CONSTANT>} + {@code register(...)}」这种注册形态。
 *
 * <p>判据与 Forge 那一栏对齐：产出 {@link EventScanResult}（认出的订阅 + 未映射 + 是否真的扫过），
 * 由同一个 {@code EventBinder} 绑定、同一行 summary 报数。**常量表只有一张**——直接拿
 * {@link EventKind#whitelist()} 的 {@code fabricConstant} 当匹配键，扫描器里不硬编码任何字符串，
 * 否则就是第三份定义。
 *
 * <p>能静态命名的回调只有一种：实参是 {@code invokedynamic} 且引导方法为 {@code LambdaMetafactory} 时，
 * 第一个引导实参里的 impl {@code Handle} 就是「哪个类的哪个方法」。其余形态（匿名类实例、运行期取值）
 * 按 {@link EventRule#CALLBACK} 记未映射，理由写清是「匿名类/运行期取值所以没命名」——
 * 与「我们不认识这个 API」（{@link EventRule#EVENT_TYPE}）分开读。
 */
final class FabricEventScanner {

    /** 扫描结果：与 Forge 同形的订阅结果 + 真的扫过的类数。 */
    record Scan(
            EventScanResult result,
            java.util.List<FabricEventDispatch.Registration> registrations,
            int scannedClasses) {

        Scan {
            registrations = java.util.List.copyOf(registrations);
        }

        boolean scanned() {
            return scannedClasses > 0;
        }

        static Scan notScanned() {
            return new Scan(EventScanResult.notScanned(), java.util.List.of(), 0);
        }
    }

    /** 常量表达式 → 事件种类；键形如 {@code ServerPlayConnectionEvents.JOIN}。 */
    private static final Map<String, EventKind> BY_CONSTANT = EventKind.whitelist();

    /** 白名单里出现过的容器类简单名（用来把「认得容器、常量没登记」与「完全不认识」分开）。 */
    private static final java.util.Set<String> KNOWN_HOLDERS = holders();

    private static final String REGISTER = "register";
    private static final String LAMBDA_METAFACTORY = "java/lang/invoke/LambdaMetafactory";

    private FabricEventScanner() {}

    static Scan scan(Map<String, byte[]> classes) {
        List<EventSubscription> subscriptions = new ArrayList<>();
        List<UnmappedEventSubscription> unmapped = new ArrayList<>();
        List<FabricEventDispatch.Registration> registrations = new ArrayList<>();
        int scanned = 0;
        for (Map.Entry<String, byte[]> entry : new TreeMap<>(classes).entrySet()) {
            scanned++;
            scanClass(entry.getKey(), entry.getValue(), subscriptions, unmapped, registrations);
        }
        return new Scan(new EventScanResult(subscriptions, unmapped, scanned > 0), registrations, scanned);
    }

    private static void scanClass(
            String binaryName,
            byte[] bytes,
            List<EventSubscription> subscriptions,
            List<UnmappedEventSubscription> unmapped,
            List<FabricEventDispatch.Registration> registrations) {
        String simpleClass = simpleName(binaryName.replace('.', '/'));
        ClassReader reader = new ClassReader(bytes);
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                return new RegistrationVisitor(binaryName, simpleClass, subscriptions, unmapped, registrations);
            }
        }, ClassReader.SKIP_FRAMES);
    }

    /** 一次方法体内的配对：记住最近一次 {@code GETSTATIC} 命中的事件常量与最近一条指令的形态。 */
    private static final class RegistrationVisitor extends MethodVisitor {

        private final String modClass;
        private final String simpleClass;
        private final List<EventSubscription> subscriptions;
        private final List<UnmappedEventSubscription> unmapped;
        private final List<FabricEventDispatch.Registration> registrations;
        private EventKind pending;
        private String pendingHolderClass;
        private String pendingHolder;
        private String pendingField;
        private Handle lastLambdaImpl;
        private int line = -1;

        RegistrationVisitor(
                String modClass,
                String simpleClass,
                List<EventSubscription> subscriptions,
                List<UnmappedEventSubscription> unmapped,
                List<FabricEventDispatch.Registration> registrations) {
            super(Opcodes.ASM9);
            this.modClass = modClass;
            this.simpleClass = simpleClass;
            this.registrations = registrations;
            this.subscriptions = subscriptions;
            this.unmapped = unmapped;
        }

        @Override
        public void visitLineNumber(int lineNumber, org.objectweb.asm.Label start) {
            line = lineNumber;
        }

        @Override
        public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
            lastLambdaImpl = null;
            if (opcode != Opcodes.GETSTATIC) {
                return;
            }
            String holder = simpleName(owner);
            EventKind kind = BY_CONSTANT.get(holder + "." + name);
            if (kind != null) {
                pending = kind;
                pendingHolderClass = owner.replace('/', '.');
                pendingHolder = holder;
                pendingField = name;
                return;
            }
            if (KNOWN_HOLDERS.contains(holder)) {
                unmapped.add(new UnmappedEventSubscription(
                        EventRule.EVENT_TYPE,
                        EventRule.EVENT_TYPE.field(),
                        holder + "." + name,
                        "这个事件常量不在能力白名单里（认得容器 " + holder + "，但这个常量没登记）："
                                + "我们没承载它，不是模组写错",
                        sourceRef(),
                        UnmappedEventSubscription.DEFAULT_CODE));
                pending = null;
            }
        }

        @Override
        public void visitInvokeDynamicInsn(
                String name, String descriptor, Handle bootstrapMethodHandle, Object... bootstrapMethodArguments) {
            lastLambdaImpl = null;
            if (LAMBDA_METAFACTORY.equals(bootstrapMethodHandle.getOwner())
                    && bootstrapMethodArguments.length >= 2
                    && bootstrapMethodArguments[1] instanceof Handle impl) {
                lastLambdaImpl = impl;
            }
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
            if (!REGISTER.equals(name) || pending == null) {
                lastLambdaImpl = null;
                return;
            }
            EventKind kind = pending;
            pending = null;
            if (lastLambdaImpl != null) {
                subscriptions.add(new EventSubscription(
                        kind.key(), simpleName(lastLambdaImpl.getOwner()), lastLambdaImpl.getName(), sourceRef()));
                registrations.add(new FabricEventDispatch.Registration(
                        kind.key(), pendingHolderClass, pendingHolder, pendingField));
                lastLambdaImpl = null;
                return;
            }
            unmapped.add(new UnmappedEventSubscription(
                    EventRule.CALLBACK,
                    EventRule.CALLBACK.field(),
                    "register(" + descriptor + ")",
                    "监听器是匿名类实例或运行期取值，字节码里没有可静态命名的目标（lambda 的方法引用才有 impl Handle），"
                            + "所以这一条我们没登记——适配面不全，是我方债",
                    sourceRef(),
                    UnmappedEventSubscription.DEFAULT_CODE));
        }

        private String sourceRef() {
            return simpleClass + (line > 0 ? ":" + line : "");
        }
    }

    private static java.util.Set<String> holders() {
        java.util.Set<String> holders = new java.util.TreeSet<>();
        for (String constant : BY_CONSTANT.keySet()) {
            int dot = constant.indexOf('.');
            if (dot > 0) {
                holders.add(constant.substring(0, dot));
            }
        }
        return java.util.Set.copyOf(holders);
    }

    private static String simpleName(String internalName) {
        int slash = internalName.lastIndexOf('/');
        return slash < 0 ? internalName : internalName.substring(slash + 1);
    }
}
