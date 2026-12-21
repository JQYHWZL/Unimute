package dev.unimute.inject;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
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
 * 接口 Mixin / 只声明接口的 Mixin：把混入类自己声明的父接口挂到宿主类（或宿主**接口**）的 {@code interfaces} 上。
 *
 * <p><b>为什么单独一条路。</b>上游 Mixin 的语义是「{@code @Mixin} 类自己 {@code implements} 的东西也归目标类」，
 * 与它有没有处理器无关。我们的注入引擎是按**处理器**建计划的：一个只有接口、没有任何 {@code @Inject} 的
 * {@code @Mixin}（真机 {@code RegistryMixin}: {@code @Mixin(value = class_2378) interface RegistryMixin extends
 * FabricRegistry}）一条计划都不产生，于是 {@code MixinMerge} 从来没被调用过，宿主的 {@code interfaces} 永远不涨。
 * 模组侧随后按接口分支（{@code registry instanceof ListenableRegistry}），拿到的永远是 {@code false}。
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

        // 宿主 → 待挂接口 → 第一个声明它的混入类（确定性：按名字排序取第一个）
        Map<String, Map<String, String>> pending = new TreeMap<>();
        for (Map.Entry<String, byte[]> mixin : new TreeMap<>(mixins).entrySet()) {
            ClassHeader header = header(mixin.getValue());
            if (header.interfaces().isEmpty()) {
                continue;
            }
            for (String target : targets(mixin.getValue())) {
                String host = target.replace('.', '/');
                if (!hosts.containsKey(host)) {
                    continue;
                }
                Set<String> present = new LinkedHashSet<>(header(hosts.get(host)).interfaces());
                Map<String, String> entry = pending.computeIfAbsent(host, unused -> new TreeMap<>());
                for (String adopted : header.interfaces()) {
                    if (present.contains(adopted) || header.name().equals(adopted)) {
                        continue;
                    }
                    entry.putIfAbsent(adopted, header.name());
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
                OptionalByte hidden = hiddenInterface(iface, hosts, modClasses);
                if (hidden.hidden()) {
                    lines.add(REJECTION + " host=" + host + " interface=" + iface + " mixin=" + candidate.getValue()
                            + " basis=宿主类要挂的父接口在模组侧且包私有：" + hidden.reason()
                            + "；不挂也不复制（副本会是第二个 Class，模组侧 instanceof 当场分叉）");
                    continue;
                }
                String uncovered = uncoveredMethod(iface, host, mixins, hosts, modClasses);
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
                lines.add("interface-mixin host=" + host + " added=" + iface
                        + " mixin=" + hostEntry.getValue().get(iface)
                        + " basis=上游语义：@Mixin 类自己声明的父接口也归目标类");
            }
        }
        return new Result(changed, lines);
    }

    /** 包私有接口的判据：类表里有它、且没有 {@code ACC_PUBLIC}。类表里没有就判不了，按可挂处理（public 是常态）。 */
    private record OptionalByte(boolean hidden, String reason) {}

    private static OptionalByte hiddenInterface(String iface, Map<String, byte[]> hosts, Map<String, byte[]> mods) {
        byte[] bytes = hosts.containsKey(iface) ? hosts.get(iface) : mods.get(iface);
        boolean hidden = bytes != null && (header(bytes).access() & Opcodes.ACC_PUBLIC) == 0;
        return new OptionalByte(hidden, hidden ? "它没有 ACC_PUBLIC" : "");
    }

    /**
     * 这个接口里**没人提供实现**的抽象方法；空串表示全都有着落。
     *
     * <p>三种结局，逐个方法判：接口（含它的父接口）的每个非 {@code static}/非 {@code default} 方法，必须在
     * ① 宿主自己的继承链上，或 ② 某个以它为目标的混入类（含其父类链）里有同名同描述符的声明。
     *
     * <p>**判不出来也记「没人提供」**：接口或实现者的字节不在任何一张表里时，我们无法证明确实有人提供，
     * 那就按不确定处理——不挂，带码印一行。这与全仓「不确定默认拒绝」同一条。
     */
    private static String uncoveredMethod(
            String iface, String host, Map<String, byte[]> mixins, Map<String, byte[]> hosts,
            Map<String, byte[]> mods) {
        Set<String> required = abstractMethods(iface, hosts, mods);
        if (required.isEmpty()) {
            return "";
        }
        Set<String> provided = new LinkedHashSet<>();
        provided.addAll(methodsOfChain(host, hosts, mods));
        for (Map.Entry<String, byte[]> mixin : mixins.entrySet()) {
            if (!targets(mixin.getValue()).contains(host.replace('/', '.'))) {
                continue;
            }
            // 混入类自己的字节就在这张表里（它不在 modClasses / hosts 里），所以先记它自己声明的，
            // 再沿它的父链在两张类表里继续找。漏掉第一步的后果是「提供者明明声明了，我们判成没人提供」，
            // 那一档会把本来能挂的接口整批拒掉（真机会把 class_2370 的三条全拒）。
            provided.addAll(declaredMethods(mixin.getValue()));
            provided.addAll(methodsOfChain(header(mixin.getValue()).superName(), mods, hosts));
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
    private static Set<String> abstractMethods(String iface, Map<String, byte[]> hosts, Map<String, byte[]> mods) {
        Set<String> methods = new TreeSet<>();
        Deque<String> queue = new ArrayDeque<>();
        Set<String> seen = new LinkedHashSet<>();
        queue.add(iface);
        while (!queue.isEmpty()) {
            String current = queue.poll();
            if (!seen.add(current)) {
                continue;
            }
            byte[] bytes = hosts.containsKey(current) ? hosts.get(current) : mods.get(current);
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
