package dev.unimute.host;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Forge 事件订阅面的扫描：找出被 {@code @Mod.EventBusSubscriber} 标注的类，以及这些类里被
 * {@code @SubscribeEvent} 标注的回调方法。
 *
 * <p><b>为什么需要它</b>：这两样是「模组声明了监听器」的唯一静态证据，而我们**没有**把 Forge 的事件总线接进
 * 启动路径。所以每找到一个这样的事实，就有一条真实的能力缺口要报：玩家看到的是「这个模组装了但它的功能没出现」。
 *
 * <p><b>为什么类级与方法级要分开</b>：类级订阅者（{@code @Mod.EventBusSubscriber}）说明「这里有监听器」，
 * 方法级 {@code @SubscribeEvent} 说明「订阅的是哪个回调」。只有类级能认的时候我们报
 * {@code EVENT_TYPE}（我们连订阅什么都说不准）；认出方法就报 {@code CALLBACK_METHOD}（能点名到方法）。
 * 两条不许同时报同一个类——那会把同一件事数两遍。
 *
 * <p><b>没扫过要说没扫过</b>：顶层一个类字节都没有时返回 {@link Scan#notScanned()}，不返回「扫过、0 个」，
 * 否则「fabric-api 这类全在嵌套 jar 里的制品」会被读成「没有事件订阅」。
 */
final class EventSubscriberScanner {

    /** {@code net.minecraftforge.fml.common.Mod.EventBusSubscriber}（Forge 1.20.1 的真实位置）。 */
    static final String ANNOTATION = "Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber;";

    /** {@code net.minecraftforge.eventbus.api.SubscribeEvent}。 */
    static final String SUBSCRIBE_EVENT = "Lnet/minecraftforge/eventbus/api/SubscribeEvent;";

    /** Forge 的 {@code @Mod}（模组主类 / 入口点类）。 */
    static final String FORGE_MOD = "Lnet/minecraftforge/fml/common/Mod;";

    /** NeoForge 的 {@code @Mod}（同一角色，1.20.1 换包）。 */
    static final String NEOFORGE_MOD = "Lnet/neoforged/fml/common/Mod;";

    /**
     * 一条方法级订阅证据。
     *
     * <p><b>{@code isStatic} / {@code modClass} 为什么要记</b>：上游 Forge 的
     * {@code AutomaticEventSubscriber#inject} 把 {@code @Mod.EventBusSubscriber} 类交给
     * {@code IEventBus#register(Class)}，而 EventBus 的 {@code registerClass} <b>只登记 static 的
     * {@code @SubscribeEvent} 方法</b>（实例方法跳过、类也不被实例化）；模组主类（{@code @Mod}）只由 FML
     * 构造一次。宿主若拿着实例方法去建订阅，派发时只能为它 {@code new} 一次声明类——那会把模组主类多构造一遍
     * （journeymap 的 {@code JourneymapForge} 同时是 {@code @Mod} 与 {@code @EventBusSubscriber}，构造器里
     * {@code registerConfig}，第二次构造直接撞 {@code ConfigTracker} 的配置文件冲突）。读字节时就能知道这两点，
     * 所以在这里记下来，让裁定那一处不必再猜。
     *
     * @param className 订阅者类（内部名）
     * @param method    被标注的方法名
     * @param descriptor 方法描述符
     * @param isStatic  方法是不是 {@code static}（来自方法访问标志 {@code ACC_STATIC}）
     * @param modClass  声明这个方法的类是否带 {@code @Mod}（Forge 或 NeoForge 的注解）
     */
    record Callback(String className, String method, String descriptor, int priority, boolean receiveCancelled,
            boolean isStatic, boolean modClass) {

        /** 没有注解值时：{@code NORMAL}、取消后不续投（上游默认）；静态性未知时按实例方法记（不当作可派发的 static）。 */
        public Callback(String className, String method, String descriptor) {
            this(className, method, descriptor,
                    net.minecraftforge.eventbus.api.EventPriority.NORMAL.ordinal(), false, false, false);
        }

        /** 兼容旧五参形态：静态性与「是不是主类」都按「未知/否」记。 */
        public Callback(String className, String method, String descriptor, int priority, boolean receiveCancelled) {
            this(className, method, descriptor, priority, receiveCancelled, false, false);
        }

        Callback {
            if (className == null || className.isBlank() || method == null || method.isBlank()
                    || descriptor == null || descriptor.isBlank()) {
                throw new IllegalArgumentException(
                        "订阅回调的三个字段都不能为空: " + className + "#" + method + descriptor);
            }
        }
    }

    /**
     * 一个被 {@code @Mod.EventBusSubscriber} 标注的类，**连同它声明的两个维度**。
     *
     * <p>为什么必须把注解里的值读出来，而不是只记类名：
     * <ul>
     *   <li>{@code value = {Dist.CLIENT}} / {@code {Dist.DEDICATED_SERVER}} 决定这条订阅在哪个侧生效。
     *       我们拉起的是客户端，服务端专属的订阅者**不该**注册（注册了它会在客户端收到事件，
     *       而上游此时不会调它——那是凭空的副作用）；</li>
     *   <li>{@code bus = Bus.MOD} 决定它挂在模组生命周期总线上（{@code FMLCommonSetupEvent} 那一类），
     *       默认的 {@code Bus.FORGE} 才收游戏事件。</li>
     * </ul>
     * 只记类名，这两条就只能靠「猜」，而猜错的两个方向都坏：注册错侧会多出副作用，
     * 挂错总线会让订阅永远收不到。
     *
     * @param internalName 类内部名（斜杠形态）
     * @param dists        {@code value()} 里列出的侧（枚举名，如 {@code CLIENT}）；空表示两侧都算
     * @param buses        {@code bus()} 里列出的总线（枚举名，如 {@code MOD} / {@code FORGE}）；空表示默认 FORGE
     */
    record SubscriberClass(String internalName, List<String> dists, List<String> buses) {

        /** 默认总线（上游 {@code Mod.EventBusSubscriber#bus} 的缺省值是 {@code Bus.FORGE}）。 */
        static final String DEFAULT_BUS = "FORGE";

        SubscriberClass {
            if (internalName == null || internalName.isBlank()) {
                throw new IllegalArgumentException("订阅者类名不能为空");
            }
            dists = List.copyOf(dists);
            buses = List.copyOf(buses);
        }

        /** 这条订阅挂在哪条总线上；注解没写时是 {@link #DEFAULT_BUS}。 */
        String bus() {
            return buses.isEmpty() ? DEFAULT_BUS : buses.get(0);
        }
    }

    /**
     * 一次扫描的结论。
     *
     * @param subscribers    被 {@code @Mod.EventBusSubscriber} 标注的类（内部名升序）与它们声明的侧/总线
     * @param callbacks      这些类里被 {@code @SubscribeEvent} 标注的方法（按类名+方法名升序）
     * @param scannedClasses 读过的类数；0 表示没有类字节可读
     */
    record Scan(List<SubscriberClass> subscribers, List<Callback> callbacks, int scannedClasses) {

        Scan {
            subscribers = List.copyOf(subscribers);
            callbacks = List.copyOf(callbacks);
        }

        /** 只认类名的读者（报告与自证行）：内部名升序，与 {@link #subscribers()} 同源。 */
        List<String> subscriberClasses() {
            List<String> names = new ArrayList<>();
            subscribers.forEach(subscriber -> names.add(subscriber.internalName()));
            return List.copyOf(names);
        }

        boolean scanned() {
            return scannedClasses > 0;
        }

        static Scan notScanned() {
            return new Scan(List.of(), List.of(), 0);
        }
    }

    private EventSubscriberScanner() {
    }

    /** 扫一整个制品的类集合；结果与输入顺序无关（类名与回调都升序）。 */
    static Scan scan(Map<String, byte[]> classBytes) {
        if (classBytes.isEmpty()) {
            return Scan.notScanned();
        }
        List<SubscriberClass> subscribers = new ArrayList<>();
        List<Callback> callbacks = new ArrayList<>();
        List<String> names = new ArrayList<>(classBytes.keySet());
        names.sort(Comparator.naturalOrder());
        for (String binaryName : names) {
            Read result = read(classBytes.get(binaryName), binaryName);
            if (result.subscriber()) {
                subscribers.add(new SubscriberClass(binaryName, result.dists(), result.buses()));
            }
            callbacks.addAll(result.callbacks());
        }
        callbacks.sort(Comparator.comparing(Callback::className).thenComparing(Callback::method));
        return new Scan(subscribers, callbacks, classBytes.size());
    }

    private static Read read(byte[] classBytes, String binaryName) {
        boolean[] subscriber = {false};
        boolean[] modClass = {false};
        List<String> dists = new ArrayList<>();
        List<String> buses = new ArrayList<>();
        List<Callback> callbacks = new ArrayList<>();
        new ClassReader(classBytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                AnnotationVisitor outer = super.visitAnnotation(descriptor, visible);
                if (FORGE_MOD.equals(descriptor) || NEOFORGE_MOD.equals(descriptor)) {
                    modClass[0] = true;
                    return outer;
                }
                if (!ANNOTATION.equals(descriptor)) {
                    return outer;
                }
                subscriber[0] = true;
                // 两个维度都是枚举数组（`Dist[] value()`、`Bus[] bus()`）：ASM 用 visitArray + visitEnum 交付。
                // 数组缺席 = 注解没写那一项，空列表就是上游的「两侧都算 / 默认 FORGE」。
                return new AnnotationVisitor(Opcodes.ASM9, outer) {
                    @Override
                    public AnnotationVisitor visitArray(String name) {
                        AnnotationVisitor array = super.visitArray(name);
                        List<String> sink = "value".equals(name) ? dists : "bus".equals(name) ? buses : null;
                        if (sink == null) {
                            return array;
                        }
                        return new AnnotationVisitor(Opcodes.ASM9, array) {
                            @Override
                            public void visitEnum(String ignored, String enumDescriptor, String value) {
                                sink.add(value);
                                super.visitEnum(ignored, enumDescriptor, value);
                            }
                        };
                    }
                };
            }

            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                String internalName = binaryName.replace('.', '/');
                // 静态性 / 主类身份在进入方法时就能定：方法访问标志与类注解（ASM 先访问类注解再访问方法）。
                boolean isStatic = (access & Opcodes.ACC_STATIC) != 0;
                boolean onModClass = modClass[0];
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public AnnotationVisitor visitAnnotation(String annotation, boolean visible) {
                        if (SUBSCRIBE_EVENT.equals(annotation)) {
                            // 注解值要读出来：priority 决定投递次序（缺省 NORMAL），receiveCancelled 决定
                            // 事件被取消之后还叫不叫它。此前这两个值被整个丢掉，所有订阅一律落成 NORMAL。
                            int slot = callbacks.size();
                            callbacks.add(new Callback(internalName, name, descriptor,
                                    net.minecraftforge.eventbus.api.EventPriority.NORMAL.ordinal(), false,
                                    isStatic, onModClass));
                            return new AnnotationVisitor(Opcodes.ASM9) {
                                @Override
                                public void visit(String key, Object value) {
                                    if ("receiveCancelled".equals(key)) {
                                        callbacks.set(slot, new Callback(internalName, name, descriptor,
                                                callbacks.get(slot).priority(), Boolean.TRUE.equals(value),
                                                isStatic, onModClass));
                                    }
                                }

                                @Override
                                public void visitEnum(String key, String enumDescriptor, String value) {
                                    if ("priority".equals(key)) {
                                        callbacks.set(slot, new Callback(internalName, name, descriptor,
                                                net.minecraftforge.eventbus.api.EventPriority.valueOf(value).ordinal(),
                                                callbacks.get(slot).receiveCancelled(), isStatic, onModClass));
                                    }
                                }
                            };
                        }
                        return null;
                    }
                };
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return new Read(subscriber[0], dists, buses, callbacks);
    }

    private record Read(boolean subscriber, List<String> dists, List<String> buses, List<Callback> callbacks) {
    }
}
