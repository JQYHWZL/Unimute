package dev.unimute.inject.injectAt;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

/**
 * <b>原始字节码</b>里每条指令执行前的操作数栈形：栈上每一个值各占几个槽（1 或 2）。
 *
 * <p>为什么注入器需要这个：`{@code @Inject}` 的落点可以是「操作数已经在栈上的那一条指令」——`@At("INVOKE")`
 * 的接收者与实参、`@At("FIELD")` 的 {@code PUT_FIELD} 接收者与值、`@At("JUMP")` 的两个操作数，在落点那一刻
 * 都还在栈上。取消短路要在那一刻插一条 `xRETURN`，而那些值<b>不会</b>被任何人消费：JVM 的校验器要求
 * `xRETURN` 之前栈上只剩返回值，多出来的值会让整类过不了校验。
 *
 * <p>（HotSpot 的运行期并不因此崩，所以这条坏字节不会在游戏里暴露——它只在后续改动上继续算错。
 * 这也正是必须在字节交出去之前用校验闸门挡住、而不是等运行期的原因。）
 *
 * <p>本类只报<b>事实</b>：落点那一刻栈上有几个值、各占几槽。丢不丢、怎么丢由调用方决定——判据只留一份。
 */
final class StackShape {

    /**
     * 这个方法分析不了：要么方法不在类里，要么方法体的数据流算不平（栈/局部量对不上号的指令）。
     *
     * <p>「算不出来」必须与「栈是空的」分开：把前者当成后者，取消短路就会在还压着操作数的地方插
     * {@code xRETURN}——正是本类存在要挡的那一类坏字节。
     */
    static final class Unavailable extends RuntimeException {

        private static final long serialVersionUID = 1L;

        Unavailable(String message) {
            super(message);
        }
    }

    private final ClassNode node;
    private final Map<String, Map<Integer, List<Integer>>> cache = new HashMap<>();

    private StackShape(ClassNode node) {
        this.node = node;
    }

    /** 读一遍类，方法按需分析（只有要取消短路的落点才会问到这里）。 */
    static StackShape of(ClassReader reader) {
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        return new StackShape(node);
    }

    /**
     * {@code member}（{@code name+descriptor}）里第 {@code instructionIndex} 条指令执行前，栈上各值占的槽数
     * （自栈底到栈顶）。
     *
     * @throws Unavailable 这个方法分析不了（数据流算不平、或方法不在类里）；调用方必须带码拒绝，
     *                      不许当成「栈是空的」
     */
    List<Integer> before(String member, int instructionIndex) {
        Map<Integer, List<Integer>> shapes = cache.get(member);
        if (shapes == null) {
            shapes = analyse(member);
            cache.put(member, shapes);
        }
        return shapes.getOrDefault(instructionIndex, List.of());
    }

    /** 分析一个方法；方法不在类里或分析器失败都抛 {@link Unavailable}（与「栈是空的」区分开）。 */
    private Map<Integer, List<Integer>> analyse(String member) {
        for (MethodNode method : node.methods) {
            if (!(method.name + method.desc).equals(member)) {
                continue;
            }
            Frame<BasicValue>[] frames;
            try {
                frames = new Analyzer<BasicValue>(new BasicInterpreter()).analyze(node.name, method);
            } catch (AnalyzerException failed) {
                throw new Unavailable("分析器在 " + node.name + "." + member + " 上失败: " + oneLine(failed));
            } catch (RuntimeException failed) {
                throw new Unavailable("分析器在 " + node.name + "." + member + " 上崩溃: " + oneLine(failed));
            }
            Map<Integer, List<Integer>> shapes = new HashMap<>();
            int position = 0;
            for (int index = 0; index < method.instructions.size(); index++) {
                AbstractInsnNode instruction = method.instructions.get(index);
                if (instruction.getOpcode() < 0) {
                    continue;
                }
                Frame<BasicValue> frame = frames[index];
                if (frame != null) {
                    List<Integer> sizes = new ArrayList<>();
                    for (int slot = 0; slot < frame.getStackSize(); slot++) {
                        BasicValue value = frame.getStack(slot);
                        sizes.add(value == null ? 1 : Math.max(1, value.getSize()));
                    }
                    shapes.put(position, List.copyOf(sizes));
                }
                position++;
            }
            return shapes;
        }
        throw new Unavailable("类 " + node.name + " 里没有方法 " + member);
    }

    private static String oneLine(Throwable failed) {
        String message = failed.getMessage() == null ? failed.toString() : failed.getMessage();
        String single = message.replace('\r', ' ').replace('\n', ' ').trim();
        return single.length() <= 200 ? single : single.substring(0, 200) + "…";
    }

    /** 方法内部名（分析器的 owner 参数用得上）。 */
    String internalName() {
        return node.name;
    }
}
