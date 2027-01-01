package dev.unimute.host;

import dev.unimute.adapt.client.ClientDisposition;
import dev.unimute.adapt.client.ClientEventSurfaces;
import dev.unimute.adapt.client.ClientHook;
import dev.unimute.adapt.client.ClientRegistration;
import dev.unimute.adapt.client.ClientRule;
import dev.unimute.adapt.client.UnmappedClientDeclaration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * 客户端钩子注册的**类文件级**扫描器：从模组的字节码里认出 {@code ClientTickEvents.<PHASE>.register(...)}
 * 与 {@code ResourceManagerHelper...registerReloadListener(...)}（{@link ClientHook} 白名单里的两类）。
 *
 * <p>为什么必须有它：{@code adapt/client/**} 里的 {@link ClientRegistration} 与
 * {@link UnmappedClientDeclaration} 此前只有测试在构造，产品路径上一个产出点都没有——报表里
 * 「客户端声明 0 条」于是有一半是**没人往里写**，不是真的没有。这个扫描器把这一半补上：
 * 认出来的交 {@link ClientRegistration}（由 {@code ClientBinder} 真的挂到宿主钩子上），
 * 认不出的按规则给 {@link ClientRule#HOOK} / {@link ClientRule#LISTENER} 的未映射条目。
 *
 * <p>判据边界（写清，免得下一个人以为是遗漏）：
 * <ul>
 *   <li>白名单注册点（{@link ClientHook}）：{@code ClientTickEvents.<PHASE>.register}、
 *       {@code ResourceManagerHelper...registerReloadListener}，以及
 *       {@code ClientLifecycleEvents.<PHASE>.register}（{@code CLIENT_STARTING / CLIENT_STARTED /
 *       CLIENT_STOPPING}——无头宿主同样有这条相位序列，走 {@code ClientHook.LIFECYCLE} 真派发）。
 *       它们交 {@link ClientRegistration}，由 {@code ClientBinder} 真的挂到宿主钩子上。</li>
 *   <li>已登记书面依据的客户端面（{@link ClientEventSurfaces}）：仍逐条产出
 *       {@link UnmappedClientDeclaration}（形态、位置、依据都在），但处置是
 *       {@link ClientDisposition#HEADLESS_NOT_TRIGGERED}——按上游语义，这些面只在客户端有
 *       屏幕/视窗/渲染循环/客户端世界/网络连接/聊天时才会被调用，无头宿主里合法地不触发；
 *       {@code ClientBinder} 不把它们折成开放缺口，台账另记核销行。**不是静默删债**。</li>
 *   <li>既不在白名单、也不在 {@link ClientEventSurfaces} 里的 {@code net/fabricmc/fabric/api/client/**}
 *       {@code register*} 调用落 {@link ClientRule#HOOK} 且处置为 {@link ClientDisposition#OPEN_GAP}
 *       ——那是适配面不全（加载器自己的问题），不是模组写错。</li>
 *   <li>客户端**事件面**上的注册（{@code HudRenderCallback.EVENT} / {@code ScreenEvents.AFTER_INIT} /
 *       {@code ClientChunkEvents.CHUNK_LOAD} 这一类）同样逐条记：它们的调用形态是
 *       {@code GETSTATIC <客户端类>.<EVENT>} 之后 {@code Event#register}，owner 是 {@code Event}、
 *       不是客户端类，所以下面那条 {@code register*} 兜底看不见它们。</li>
 *   <li>监听器只认**有静态目标**的形态（方法引用：{@code this::onTick}）。lambda 体与匿名类在字节码里
 *       没有可调用的名字，落 {@link ClientRule#LISTENER}，并在理由里说清「我们没法静态命名它」。</li>
 *   <li>事件面那一档按「最近一次压栈的 {@code Event} 字段」认 register 的接收者。已知限制：客户端事件先
 *       存进局部变量、中间又压了一个**非客户端** {@code Event} 字段、再对那个局部变量调 {@code register}
 *       时，这一笔会漏记（接收者与栈上最近的字段不一致）。标准形态 {@code GETSTATIC; …; register} 不受影响；
 *       这种形态在语料里没有出现过，遇到时按缺口补，不按「没有声明」算。</li>
 *   <li>类字节读不出来（ASM 抛）时落 {@link ClientRule#SOURCE_UNPARSABLE}：这是「我们看不见」，
 *       不是「模组没有声明」，两者不能混。</li>
 * </ul>
 */
final class ClientHookScanner {

    /** 扫描结果：认出来的注册、认不出的声明、读过多少类。 */
    record Scan(List<ClientRegistration> mapped, List<UnmappedClientDeclaration> unmapped, int scannedClasses) {

        Scan {
            mapped = List.copyOf(mapped);
            unmapped = List.copyOf(unmapped);
        }

        boolean scanned() {
            return scannedClasses > 0;
        }
    }

    private static final String TICK_EVENTS =
            "net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientTickEvents";

    private static final String RESOURCE_HELPER = "net/fabricmc/fabric/api/resource/ResourceManagerHelper";

    /** 客户端生命周期事件容器：它的静态字段（{@code CLIENT_STARTING/CLIENT_STARTED/CLIENT_STOPPING}）是 Event 类型。 */
    private static final String LIFECYCLE_EVENTS = dev.unimute.boot.ClientEventAnchors.CLIENT_LIFECYCLE_EVENTS_CLASS
            .replace('.', '/');

    private static final String FABRIC_CLIENT_PREFIX = "net/fabricmc/fabric/api/client/";

    /** 客户端事件面注册的调用 owner：{@code HudRenderCallback.EVENT.register(...)} 的 {@code register} 在这里。 */
    private static final String FABRIC_EVENT = "net/fabricmc/fabric/api/event/Event";

    /** 客户端事件字段的类型；靠它区分「事件对象」与「注册表对象」。 */
    private static final String FABRIC_EVENT_TYPE = "Lnet/fabricmc/fabric/api/event/Event;";

    private ClientHookScanner() {
    }

    static Scan scan(Map<String, byte[]> classes) {
        List<ClientRegistration> mapped = new ArrayList<>();
        List<UnmappedClientDeclaration> unmapped = new ArrayList<>();
        List<String> names = new ArrayList<>(classes.keySet());
        names.sort(Comparator.naturalOrder());
        int scanned = 0;
        for (String binaryName : names) {
            // 三种结局各有一格：读到了、读不出（带码）、字节缺席（同样带码）。**没有「静默跳过」那一格**——
            // 「模组没声明」与「我们看不见」在报表上必须是两个数，跳过就是把后者抹成前者。
            // 读不出那两档的声明由 parse 落进 unmapped，所以这里只消费「读到了」这一档。
            if (parse(binaryName, classes.get(binaryName), unmapped) instanceof Parsed.Opened opened) {
                scanned++;
                scanClass(opened.node(), mapped, unmapped);
            }
        }
        return new Scan(mapped, unmapped, scanned);
    }

    /** 一个类的解析结局：读到了，或读不出（带原因）。没有 null 这一态，调用方不必猜。 */
    private sealed interface Parsed {

        record Opened(ClassNode node) implements Parsed {}

        record Unreadable(String reason) implements Parsed {}
    }

    private static Parsed parse(String binaryName, byte[] bytes, List<UnmappedClientDeclaration> unmapped) {
        if (bytes == null) {
            return new Parsed.Unreadable(refuseUnreadable(
                    binaryName, "制品类表里有这个名字，但字节为空", unmapped));
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return new Parsed.Opened(node);
        } catch (RuntimeException broken) {
            return new Parsed.Unreadable(refuseUnreadable(
                    binaryName,
                    "类字节读不出来（" + broken.getClass().getSimpleName() + "），这个类的客户端声明加载器看不见",
                    unmapped));
        }
    }

    /**
     * 读不出字节的唯一出口：落一条 {@link ClientRule#SOURCE_UNPARSABLE} 的声明，并回一句原因。
     *
     * <p>为什么它叫 {@code refuse*}：闸门按名字认「提出路」的方法（{@code refuse*} 是登记过的形态），
     * 而 {@code catch} 里既没有 throw 也没有别的拒绝汇时会被记成静默吞掉。读不出字节的结局是
     * 「我们看不见这个类」，它<b>必须</b>有记录——所以这里就是那条记录的产出口，不是一个用来过闸门的空壳：
     * 返回的对象被加进 unmapped，报表按码聚合时能看到它。
     */
    private static String refuseUnreadable(
            String binaryName, String reason, List<UnmappedClientDeclaration> unmapped) {
        unmapped.add(new UnmappedClientDeclaration(
                ClientRule.SOURCE_UNPARSABLE,
                ClientRule.SOURCE_UNPARSABLE.field(),
                binaryName,
                reason,
                binaryName));
        return reason;
    }

    private static void scanClass(
            ClassNode node, List<ClientRegistration> mapped, List<UnmappedClientDeclaration> unmapped) {
        for (MethodNode method : node.methods) {
            scanMethod(node.name, method, mapped, unmapped);
        }
    }

    private static void scanMethod(
            String classInternalName,
            MethodNode method,
            List<ClientRegistration> mapped,
            List<UnmappedClientDeclaration> unmapped) {
        InsnList insns = method.instructions;
        String tickPoint = null;
        boolean resourceAnchor = false;
        // 最近一次压栈的事件对象（GETSTATIC 客户端/非客户端事件字段都可能）；register 只看它。
        String eventFieldOwner = null;
        String eventFieldName = null;
        for (AbstractInsnNode insn = insns.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn instanceof FieldInsnNode field && field.getOpcode() == Opcodes.GETSTATIC) {
                if (TICK_EVENTS.equals(field.owner)) {
                    tickPoint = field.name;
                    continue;
                }
                if (FABRIC_EVENT_TYPE.equals(field.desc)) {
                    eventFieldOwner = field.owner;
                    eventFieldName = field.name;
                    continue;
                }
            }
            if (insn instanceof MethodInsnNode call && RESOURCE_HELPER.equals(call.owner)) {
                resourceAnchor = true;
                continue;
            }
            if (!(insn instanceof MethodInsnNode call)) {
                continue;
            }
            String ref = classInternalName.replace('/', '.') + "#" + method.name;
            if (tickPoint != null && "register".equals(call.name)) {
                String point = tickPoint;
                tickPoint = null;
                emit(ClientHook.TICK, point, ref, call, insn, mapped, unmapped);
                continue;
            }
            if (eventFieldOwner != null && FABRIC_EVENT.equals(call.owner) && "register".equals(call.name)) {
                String owner = eventFieldOwner;
                String surfaceField = eventFieldName;
                eventFieldOwner = null;
                eventFieldName = null;
                if (LIFECYCLE_EVENTS.equals(owner) && ClientHook.LIFECYCLE.supportsPoint(surfaceField)) {
                    // 客户端生命周期三档：无头宿主同样有这条相位序列，是真派发的钩子（不是核销）。
                    emit(ClientHook.LIFECYCLE, surfaceField, ref, call, insn, mapped, unmapped);
                    continue;
                }
                if (owner.startsWith(FABRIC_CLIENT_PREFIX)) {
                    String surface = owner.replace('/', '.') + "." + surfaceField;
                    String callShape = surface + "#register" + call.desc;
                    Optional<ClientEventSurfaces.Surface> matched =
                            ClientEventSurfaces.eventField(owner, surfaceField);
                    if (matched.isPresent()) {
                        // 面认得、依据在：逐条留痕，但按上游语义无头不触发 → 核销，不是开放缺口。
                        unmapped.add(new UnmappedClientDeclaration(
                                ClientRule.HOOK,
                                ClientRule.HOOK.field(),
                                callShape,
                                settledReason("客户端事件面 " + surface, matched.get()),
                                ref,
                                ClientDisposition.HEADLESS_NOT_TRIGGERED));
                    } else {
                        unmapped.add(new UnmappedClientDeclaration(
                                ClientRule.HOOK,
                                ClientRule.HOOK.field(),
                                callShape,
                                "客户端事件面 " + surface + " 不在宿主派发的面里（只派发 tick、资源重载与客户端生命周期）——"
                                        + "适配面不全，是加载器侧缺口：这个事件登记得上，但永远不会被派发",
                                ref));
                    }
                }
                continue;
            }
            if (resourceAnchor && "registerReloadListener".equals(call.name)) {
                resourceAnchor = false;
                emit(ClientHook.RESOURCE_RELOAD, "CLIENT_RESOURCES", ref, call, insn, mapped, unmapped);
                continue;
            }
            if (call.owner.startsWith(FABRIC_CLIENT_PREFIX) && call.name.startsWith("register")) {
                String callShape = call.owner.replace('/', '.') + "#" + call.name + call.desc;
                Optional<ClientEventSurfaces.Surface> matched = ClientEventSurfaces.staticCall(call.owner, call.name);
                if (matched.isPresent()) {
                    // 同上：面认得、依据在 → 逐条留痕并按上游语义无头不触发核销，不计开放缺口。
                    unmapped.add(new UnmappedClientDeclaration(
                            ClientRule.HOOK,
                            ClientRule.HOOK.field(),
                            callShape,
                            settledReason("客户端注册面 " + call.owner.replace('/', '.') + "#" + call.name, matched.get()),
                            ref,
                            ClientDisposition.HEADLESS_NOT_TRIGGERED));
                } else {
                    unmapped.add(new UnmappedClientDeclaration(
                            ClientRule.HOOK,
                            ClientRule.HOOK.field(),
                            callShape,
                            "这个客户端注册面不在白名单里（只认 " + ClientHook.TICK.declarationShape() + "、"
                                    + ClientHook.RESOURCE_RELOAD.declarationShape() + " 与 "
                                    + ClientHook.LIFECYCLE.declarationShape() + "）——适配面不全，是加载器侧缺口",
                            ref));
                }
            }
        }
    }

    private static void emit(
            ClientHook hook,
            String point,
            String sourceRef,
            MethodInsnNode call,
            AbstractInsnNode callInsn,
            List<ClientRegistration> mapped,
            List<UnmappedClientDeclaration> unmapped) {
        Listener listener = listenerOf(callInsn.getPrevious());
        if (listener.name() == null) {
            unmapped.add(new UnmappedClientDeclaration(
                    ClientRule.LISTENER,
                    ClientRule.LISTENER.field(),
                    listener.shape(),
                    "监听器在字节码里没有可静态命名的目标（lambda 体 / 匿名类 / 运行期取值），"
                            + "加载器无法把它登记成可调用的监听器——适配面不全，是加载器侧缺口",
                    sourceRef));
            return;
        }
        if (!hook.supportsPoint(point)) {
            unmapped.add(new UnmappedClientDeclaration(
                    ClientRule.POINT,
                    ClientRule.POINT.field(),
                    point,
                    reasonForPoint(hook, point),
                    sourceRef));
            return;
        }
        mapped.add(new ClientRegistration(hook, point, listener.name(), sourceRef));
    }

    /**
     * 已登记面的核销理由：面认得、逐条留痕，但按上游语义无头宿主下不触发。依据编号与原文都写进理由，
     * 核销行（{@code LoaderMain}）与复查者读的是同一句，不另写一份。
     *
     * <p>措辞仍点明这一条属于「加载器侧缺口」那一族（派发面没做），只是按书面依据结算、不计开放缺口——
     * 「核销」不是「当成没有这条声明」。
     */
    static String settledReason(String surface, ClientEventSurfaces.Surface matched) {
        return surface + " 在无头宿主下按上游语义不触发（basis=" + matched.basisId() + "：" + matched.basis()
                + "）；它属于加载器侧缺口（宿主没有该面的派发点）——已按书面依据核销（"
                + ClientDisposition.HEADLESS_NOT_TRIGGERED + "），不计入开放缺口";
    }

    /**
     * 认得这个锚点、但我们没有它的派发点：**这不是「未实现这个 API」**，是「注册会被接受、永远不会被调用」。
     * 两件事必须能分开读，所以理由里写死 {@code reason=no-dispatch-point}。
     */
    private static final java.util.Set<String> NO_DISPATCH_POINTS =
            java.util.Set.of("START_WORLD_TICK", "END_WORLD_TICK");

    /** 白名单外的锚点怎么记：世界 tick 两族给 {@code no-dispatch-point}，其余按「不在白名单里」。 */
    static String reasonForPoint(ClientHook hook, String point) {
        if (NO_DISPATCH_POINTS.contains(point)) {
            return "锚点 " + point + " 加载器认得，但今天没有 world tick 的派发点（reason=no-dispatch-point）："
                    + "收下它就等于「注册被接受、永不被调用」，所以仍记缺口；"
                    + "挂点（class_638#tick）归 inject/**，不在这条泳道";
        }
        return "这个锚点不在 " + hook.key() + " 的白名单里（允许 " + hook.points() + "）";
    }

    /** 监听器实参的可静态命名形态：{@code this::x} / {@code Some::x} 的方法引用。 */
    private static Listener listenerOf(AbstractInsnNode argument) {
        if (argument instanceof InvokeDynamicInsnNode indy && indy.bsmArgs.length >= 2
                && indy.bsmArgs[1] instanceof Handle handle) {
            return new Listener(handle.getOwner().replace('/', '.') + "#" + handle.getName(),
                    handle.getOwner().replace('/', '.') + "::" + handle.getName());
        }
        if (argument instanceof TypeInsnNode created && created.getOpcode() == Opcodes.NEW) {
            return new Listener(null, "new " + created.desc.replace('/', '.') + "(...)");
        }
        if (argument instanceof VarInsnNode local) {
            return new Listener(null, "局部变量#" + local.var);
        }
        return new Listener(null, argument == null ? "（没有实参）" : argument.getClass().getSimpleName());
    }

    private record Listener(String name, String shape) {
    }
}
