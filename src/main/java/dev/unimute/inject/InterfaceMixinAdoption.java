package dev.unimute.inject;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 接口 Mixin：把混入类自己声明的父接口挂到宿主类（或宿主**接口**）的 {@code interfaces} 上。
 *
 * <p><b>两种形态，同一条上游语义「{@code @Mixin} 类自己 {@code implements}/{@code extends} 的东西也归目标类」：</b>
 * <ul>
 *   <li><b>类混入类</b>（{@code @Mixin(Target.class) class M implements Extra}）：挂的是类头里那串父接口；
 *   <li><b>接口混入类</b>（{@code @Mixin(Target.class) interface M}，accessor / invoker 接口就是这一族）：
 *       上游 Mixin 让**目标类实现这个混入接口本身**——Fabric 里 {@code (BlockPropertiesAccessor) properties}
 *       这种 checkcast 能成立，靠的就是目标类头上有 {@code M}。所以这里挂的是混入接口自己（连同它
 *       {@code extends} 的父接口，冗余但无害、且与上游「类混入类挂父接口」那半保持同一形状）。
 *       真机形态（Botania-1.20.1-456-FABRIC）：{@code @Mixin(BlockBehaviour.Properties.class) interface
 *       BlockPropertiesAccessor} 的三个 {@code @Accessor} 桥方法已经写进了 {@code class_4970$class_2251}，
 *       但类头上没有这个接口，{@code SolidVineBlock.unsetVanillaProps} 的 {@code checkcast} 当场
 *       {@code ClassCastException}（{@code class_4970$class_2251 cannot be cast to BlockPropertiesAccessor}）。
 * </ul>
 *
 * <p><b>为什么单独一条路。</b>上游 Mixin 的语义与它有没有处理器无关。我们的注入引擎是按**处理器**建计划的：
 * 一个只有接口、没有任何 {@code @Inject} 的 {@code @Mixin}（真机 {@code RegistryMixin}: {@code @Mixin(value =
 * class_2378) interface RegistryMixin extends FabricRegistry}）一条计划都不产生，于是 {@code MixinMerge} 从来没被调用过，
 * 宿主的 {@code interfaces} 永远不涨。模组侧随后按接口分支（{@code registry instanceof ListenableRegistry}），
 * 拿到的永远是 {@code false}；accessor 接口那一族更隐蔽——{@code @Accessor} 计划确实产出了桥方法
 * （{@code GeneratedMemberTransform} 往宿主写了 {@code public synthetic} 方法），缺的只有类头那一条接口。
 *
 * <p><b>它与 {@code MixinMerge.interfaceMerge} 的分工。</b>那条在「有处理器、本来就要合入成员」时顺手把接口接上，
 * 并且要核对成员、搬成员；这条只动类头的 {@code interfaces} 数组，一个成员都不碰，也因此在宿主**接口**上同样成立
 * （接口的 {@code interfaces} 就是它的 {@code extends} 列表）。
 *
 * <p><b>可见性判据与复制那条同源。</b>被挂上去的接口必须能从宿主类的加载器访问：public 直接挂；
 * 包私有的**不挂也不复制**——副本会成为第二个 {@code Class}，模组侧 {@code instanceof} / {@code checkcast}
 * 当场分叉（那比缺接口更难查）。这一档带码拒绝并印一行，不静默少做。
 */
public final class InterfaceMixinAdoption {

    /** 拒绝码：与「合入字节引用了模组侧宿主访问不到的类型」同一个码，理由里写清是「接口挂不上去」。 */
    static final String REJECTION = dev.unimute.inject.injectAt.TransformRejectionCode
            .MERGE_FOREIGN_TYPE_INACCESSIBLE.name();

    /** {@code @Implements}：类级「目标类要实现这些接口」的软实现声明（上游 MixinInfo.readImplementations）。 */
    private static final String IMPLEMENTS = dev.unimute.upstream.MixinAnnotations.IMPLEMENTS;

    /** 「挂上去也没人实现」这一档的码：与合入侧「声明的成员没有落点」同一个码，理由里写清是哪一格。 */
    static final String MEMBER_ABSENT = dev.unimute.inject.injectAt.TransformRejectionCode
            .MERGE_MEMBER_ABSENT.name();

    private InterfaceMixinAdoption() {}

    /** 一次采纳的产出：改动过的宿主字节 + 逐条人话行（成功与拒绝各一种）。 */
    public record Result(Map<String, byte[]> hosts, List<String> lines) {

        public Result {
            Map<String, byte[]> copy = new LinkedHashMap<>();
            hosts.forEach((key, value) -> copy.put(key, value.clone()));
            hosts = Map.copyOf(copy);
            lines = List.copyOf(lines);
        }
    }

    /**
     * 把每个 Mixin 类声明的父接口挂到它 {@code @Mixin} 指向的宿主类上。
     *
     * @param mixins     本批全部混入类字节（内部名 → 字节）
     * @param hosts      宿主表（内部名 → 字节）：命中才动；命中不了说明这个目标不在本次可见范围
     * @param modClasses 模组类表（内部名 → 字节）：接口与实现者的字节常常只在这张表里
     * @param current    当前已改写的宿主字节（内部名 → 字节）：有就用它当底，避免覆盖别的变换写下的接口
     */
    public static Result adopt(Map<String, byte[]> mixins, Map<String, byte[]> hosts, Map<String, byte[]> modClasses,
            Map<String, byte[]> current) {
        Objects.requireNonNull(mixins, "mixins");
        Objects.requireNonNull(hosts, "hosts");
        Objects.requireNonNull(modClasses, "modClasses");
        Objects.requireNonNull(current, "current");

        // 宿主表的两份视角：`hosts` 是原字节（判「类表里有没有这个宿主」「它自己声明了什么」），
        // `current` 是本轮注入已经写下去的那一份（含 GeneratedMemberTransform 写进去的 accessor/invoker 桥）。
        // 判「抽象方法有没有人提供」必须看**当前**那份：只认原字节会把「桥方法刚刚生成好」判成没人提供，
        // 于是一个本来该挂的 accessor 接口被拒，宿主的 checkcast 照旧 ClassCastException。
        Map<String, byte[]> hostView = new TreeMap<>(hosts);
        hostView.putAll(current);
        // 宿主 → 以它为目标的混入类字节：覆盖判据要逐个问「这个混入类有没有把方法合进去」。
        // 预建一次表，别在「候选接口 × 全部混入类」的两层循环里反复解析每个混入类的 @Mixin 注解。
        Map<String, List<byte[]>> mixinsByHost = new HashMap<>();
        for (Map.Entry<String, byte[]> mixin : new TreeMap<>(mixins).entrySet()) {
            for (String target : targets(mixin.getValue())) {
                mixinsByHost.computeIfAbsent(target.replace('.', '/'), unused -> new ArrayList<>())
                        .add(mixin.getValue());
            }
        }

        // 宿主 → 待挂接口 → 第一个声明它的混入类（确定性：按名字排序取第一个）
        Map<String, Map<String, String>> pending = new TreeMap<>();
        for (Map.Entry<String, byte[]> mixin : new TreeMap<>(mixins).entrySet()) {
            ClassHeader header = header(mixin.getValue());
            List<String> adopted = adoptedBy(header, mixin.getValue());
            if (adopted.isEmpty()) {
                continue;
            }
            for (String target : targets(mixin.getValue())) {
                String host = target.replace('.', '/');
                if (!hosts.containsKey(host)) {
                    continue;
                }
                Set<String> present = new LinkedHashSet<>(header(hostView.getOrDefault(host, hosts.get(host))).interfaces());
                Map<String, String> entry = pending.computeIfAbsent(host, unused -> new TreeMap<>());
                for (String candidate : adopted) {
                    if (present.contains(candidate)) {
                        continue;
                    }
                    entry.putIfAbsent(candidate, header.name());
                }
            }
        }

        Map<String, byte[]> changed = new TreeMap<>();
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, Map<String, String>> hostEntry : pending.entrySet()) {
            String host = hostEntry.getKey();
            // 待挂清单只收「宿主表里真的有这个类」的名字（上面那段判据），所以底份一定取得到。
            byte[] base = Objects.requireNonNull(current.getOrDefault(host, hosts.get(host)),
                    () -> "待挂接口的宿主不在类表里: " + host);
            if (hostEntry.getValue().isEmpty()) {
                continue;
            }
            List<String> added = new ArrayList<>();
            for (Map.Entry<String, String> candidate : hostEntry.getValue().entrySet()) {
                String iface = candidate.getKey();
                OptionalByte hidden = hiddenInterface(iface, hostView, modClasses, mixins);
                if (hidden.hidden()) {
                    lines.add(REJECTION + " host=" + host + " interface=" + iface + " mixin=" + candidate.getValue()
                            + " basis=宿主类要挂的父接口在模组侧且包私有：" + hidden.reason()
                            + "；不挂也不复制（副本会是第二个 Class，模组侧 instanceof 当场分叉）");
                    continue;
                }
                String uncovered = uncoveredMethod(iface, host, mixins, mixinsByHost.getOrDefault(host, List.of()),
                        hostView, modClasses);
                if (!uncovered.isEmpty()) {
                    // 不确定性默认拒绝：挂上一个抽象方法没人实现的接口，运行期是 AbstractMethodError，
                    // 栈上只有模组的名字，玩家与下一个人都会以为是模组的问题。
                    lines.add(MEMBER_ABSENT + " host=" + host + " interface=" + iface + " mixin="
                            + candidate.getValue() + " basis=接口的抽象方法没人提供：" + uncovered
                            + "；不挂（挂上去就是运行期 AbstractMethodError，且归因不到加载器）");
                    continue;
                }
                added.add(iface);
            }
            if (added.isEmpty()) {
                continue;
            }
            changed.put(host, withInterfaces(base, added));
            for (String iface : added) {
                String mixinOf = hostEntry.getValue().get(iface);
                lines.add("interface-mixin host=" + host + " added=" + iface + " mixin=" + mixinOf
                        + (iface.equals(mixinOf)
                                ? " basis=上游语义：接口混入类本身要被目标类实现（目标类 implements 它）"
                                : " basis=上游语义：@Mixin 类自己声明的父接口也归目标类"));
            }
        }
        return new Result(changed, lines);
    }

    /**
     * 一个混入类往目标类头上挂的接口清单。
     *
     * <p>类混入类：它自己 {@code implements} 的那串（上游「{@code @Mixin} 类自己声明的父接口也归目标类」）。
     * 接口混入类：<b>混入接口自己</b>（上游 Mixin 让目标类实现它），后面跟上它 {@code extends} 的父接口——
     * 后者是冗余的（实现了子接口自然就是父接口的实例），但保留「类混入类挂父接口」那一半的形状，
     * 也让「哪个混入接口带来的这条接口」在台账行里看得出来。
     */
    private static List<String> adoptedBy(ClassHeader header, byte[] mixinBytes) {
        Set<String> adopted = new LinkedHashSet<>();
        if ((header.access() & Opcodes.ACC_INTERFACE) == 0) {
            adopted.addAll(header.interfaces());
        } else {
            adopted.add(header.name());
            adopted.addAll(header.interfaces());
        }
        // @Implements 与「类头 implements」是同一件事的上游两条写法（MixinInfo.readImplementations 把
        // 注解里的 iface 逐个加进 interfaces）。只读类头会漏掉纯软实现的混入类，于是接口挂不上、
        // 运行期 checkcast 失败——而转换层那边它已经不再记缺口了。
        adopted.addAll(implementedByAnnotation(mixinBytes));
        return List.copyOf(adopted);
    }

    /** 类级 {@code @Implements(@Interface(iface = …))} 里点名的接口（内部名）。 */
    private static List<String> implementedByAnnotation(byte[] mixinBytes) {
        List<String> ifaces = new ArrayList<>();
        for (MixinScanner.Annotated annotation : MixinScanner.scan(mixinBytes).classLevel()) {
            if (!IMPLEMENTS.equals(annotation.descriptor())) {
                continue;
            }
            for (AnnotationElements iface : annotation.elements().nestedAll("value")) {
                iface.text("iface").map(InterfaceMixinAdoption::internalName).ifPresent(ifaces::add);
            }
        }
        return ifaces;
    }

    /** 注解里的类字面量是描述符 {@code L…;}；点分名与内部名两种写法都接受。 */
    private static String internalName(String declared) {
        if (declared.startsWith("L") && declared.endsWith(";")) {
            return declared.substring(1, declared.length() - 1);
        }
        return declared.replace('.', '/');
    }

    /** 包私有接口的判据：类表里有它、且没有 {@code ACC_PUBLIC}。类表里没有就判不了，按可挂处理（public 是常态）。 */
    private record OptionalByte(boolean hidden, String reason) {}

    private static OptionalByte hiddenInterface(String iface, Map<String, byte[]> hosts, Map<String, byte[]> mods,
            Map<String, byte[]> mixins) {
        byte[] bytes = bytesOf(iface, hosts, mods, mixins);
        boolean hidden = bytes != null && (header(bytes).access() & Opcodes.ACC_PUBLIC) == 0;
        return new OptionalByte(hidden, hidden ? "它没有 ACC_PUBLIC" : "");
    }

    /**
     * 三张表里取一份字节：宿主侧（含本轮已写下去的字节）→ 模组类表 → 混入类表。
     *
     * <p>混入类表必须在内：<b>接口混入类</b>（{@code @Mixin interface BlockPropertiesAccessor}）自己就是被挂的
     * 接口，它的字节既不在宿主表里也不在模组类表里，只在混入类表里。少了这一格，「这个接口要求哪些方法」
     * 与「它是不是 public」都判不出来，接口混入类整批会被当成「判不了」拒掉。
     */
    private static byte[] bytesOf(String name, Map<String, byte[]> hosts, Map<String, byte[]> mods,
            Map<String, byte[]> mixins) {
        byte[] bytes = hosts.get(name);
        if (bytes == null) {
            bytes = mods.get(name);
        }
        if (bytes == null) {
            bytes = mixins.get(name);
        }
        return bytes;
    }

    /**
     * 这个接口里**没人提供实现**的抽象方法；空串表示全都有着落。
     *
     * <p>三种结局，逐个方法判：接口（含它的父接口）的每个非 {@code static}/非 {@code default} 方法，必须在
     * ① 宿主**当前**的继承链上（含本轮刚写进宿主的 accessor/invoker 桥），或 ② 某个以它为目标的**类**混入类
     * （含其父类链）里有同名同描述符的声明，或 ③ 某个以它为目标的**接口**混入类自己给出的 default/static 实现。
     *
     * <p><b>接口混入类自己声明的抽象方法不算「有人提供」</b>：{@code @Accessor}/{@code @Invoker} 接口里的方法
     * 本来就是 {@code abstract}，实现要靠 {@code GeneratedMemberTransform} 写进宿主的那条桥。把「接口自己声明了」
     * 当成「有人提供」，等于把「桥被拒了」这一档也照样把接口挂上去，运行期是 {@code AbstractMethodError}。
     *
     * <p>**判不出来也记「没人提供」**：接口或实现者的字节不在任何一张表里时，我们无法证明确实有人提供，
     * 那就按不确定处理——不挂，带码印一行。这与全仓「不确定默认拒绝」同一条。
     */
    private static String uncoveredMethod(
            String iface, String host, Map<String, byte[]> mixins, List<byte[]> targetMixins,
            Map<String, byte[]> hosts, Map<String, byte[]> mods) {
        Set<String> required = abstractMethods(iface, hosts, mods, mixins);
        if (required.isEmpty()) {
            return "";
        }
        Set<String> provided = new LinkedHashSet<>();
        provided.addAll(methodsOfChain(host, hosts, mods));
        for (byte[] mixin : targetMixins) {
            ClassHeader header = header(mixin);
            if ((header.access() & Opcodes.ACC_INTERFACE) != 0) {
                // 接口混入类：只有带体的方法（default / static / private）真的“提供了实现”。
                provided.addAll(concreteMethods(mixin));
                continue;
            }
            // 混入类自己的字节就在这张表里（它不在 modClasses / hosts 里），所以先记它自己声明的，
            // 再沿它的父链在两张类表里继续找。漏掉第一步的后果是「提供者明明声明了，我们判成没人提供」，
            // 那一档会把本来能挂的接口整批拒掉（真机会把 class_2370 的三条全拒）。
            provided.addAll(declaredMethods(mixin));
            provided.addAll(methodsOfChain(header.superName(), mods, hosts));
        }
        List<String> missing = new ArrayList<>();
        for (String method : required) {
            if (!provided.contains(method)) {
                missing.add(method);
            }
        }
        return String.join(", ", missing);
    }

    /** 接口（含父接口）里所有必须由实现方提供的抽象方法：{@code name+descriptor}。 */
    private static Set<String> abstractMethods(String iface, Map<String, byte[]> hosts, Map<String, byte[]> mods,
            Map<String, byte[]> mixins) {
        Set<String> methods = new TreeSet<>();
        Deque<String> queue = new ArrayDeque<>();
        Set<String> seen = new LinkedHashSet<>();
        queue.add(iface);
        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (!seen.add(current)) {
                continue;
            }
            byte[] bytes = bytesOf(current, hosts, mods, mixins);
            if (bytes == null) {
                // 看不到这个接口（或它的父接口）：按不确定处理，要求方由调用方记成「没人提供」。
                methods.add(current + "（字节不在类表里，判不了）");
                continue;
            }
            methods.addAll(abstractMethodsOf(bytes));
            queue.addAll(header(bytes).interfaces());
        }
        return methods;
    }

    /** 一份接口字节里带方法体（default / static / private）的方法：它们本身就“提供了实现”。 */
    private static Set<String> concreteMethods(byte[] bytes) {
        Set<String> methods = new TreeSet<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                boolean concrete = (access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0
                        || (access & Opcodes.ACC_ABSTRACT) == 0;
                if (concrete) {
                    methods.add(name + descriptor);
                }
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return methods;
    }

    private static Set<String> abstractMethodsOf(byte[] bytes) {
        Set<String> methods = new TreeSet<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                boolean concrete = (access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0
                        || (access & Opcodes.ACC_ABSTRACT) == 0;
                if (!concrete && !name.equals("<clinit>")) {
                    methods.add(name + descriptor);
                }
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return methods;
    }

    /** 一份字节自己声明的方法键：{@code name+descriptor}。 */
    private static Set<String> declaredMethods(byte[] bytes) {
        Set<String> methods = new TreeSet<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(
                    int access, String name, String descriptor, String signature, String[] exceptions) {
                methods.add(name + descriptor);
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return methods;
    }

    /** 一个类（沿类表里的父链）声明的方法键：{@code name+descriptor}。 */
    private static Set<String> methodsOfChain(String type, Map<String, byte[]> primary, Map<String, byte[]> secondary) {
        Set<String> methods = new TreeSet<>();
        String current = type;
        Set<String> seen = new LinkedHashSet<>();
        while (current != null && seen.add(current)) {
            byte[] bytes = primary.containsKey(current) ? primary.get(current) : secondary.get(current);
            if (bytes == null) {
                return methods;
            }
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(
                        int access, String name, String descriptor, String signature, String[] exceptions) {
                    methods.add(name + descriptor);
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            current = header(bytes).superName();
        }
        return methods;
    }

    /** 混合类自己声明的 {@code @Mixin} 目标（与上游 {@code @Mixin.value/targets} 同一个来源，已规范成点分名）。 */
    private static List<String> targets(byte[] mixinBytes) {
        MixinScanner.Scan scan = MixinScanner.scan(mixinBytes);
        return scan.hasMixin() ? scan.targetClasses() : List.of();
    }

    /** 只改类头的 {@code interfaces}：成员、属性、帧一字不动。 */
    private static byte[] withInterfaces(byte[] hostBytes, List<String> adopted) {
        ClassReader reader = new ClassReader(hostBytes);
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName,
                    String[] interfaces) {
                Set<String> merged = new TreeSet<>();
                if (interfaces != null) {
                    merged.addAll(List.of(interfaces));
                }
                merged.addAll(adopted);
                super.visit(version, access, name, signature, superName, merged.toArray(new String[0]));
            }
        }, 0);
        return writer.toByteArray();
    }

    private record ClassHeader(int access, String name, String superName, List<String> interfaces) {}

    /** 类头。读不出类头只可能是「这根本不是一份类字节」——那是我们自己的记录错了，抛而不是返回空。 */
    private static ClassHeader header(byte[] bytes) {
        ClassHeader[] header = new ClassHeader[1];
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName,
                    String[] interfaces) {
                header[0] = new ClassHeader(access, name, superName,
                        interfaces == null ? List.of() : List.of(interfaces));
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return Objects.requireNonNull(header[0], "类头读不出来：这不是一份类字节");
    }
}
