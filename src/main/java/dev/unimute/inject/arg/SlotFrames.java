package dev.unimute.inject.arg;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

/**
 * 注入点处的 **ASM 帧证据**：由 {@link Analyzer} 在目标方法上重新算一遍，按指令序号给出某一格此刻装着
 * 什么种类（{@code int}/{@code float}/{@code long}/{@code double}/引用/空）。
 *
 * <p>它与 LocalVariableTable 是两条<b>独立</b>证据：LVT 是编译器写下的区间表，可以互相矛盾（同一槽在
 * 不同 pc 上是不同类型、映射/重写之后类型名与字节码对不上），而帧是从字节码本身推出来的。两条都有确定答案
 * 却不同，说明我们手里的宿主字节码自相矛盾——那种时候挑一边照做就是把错误写进字节码，运行期表现是
 * {@code VerifyError}，而首帧指向模组处理器。所以这一档是拒绝，不是「就按 LVT 走」。
 *
 * <p><b>「不知道」不算冲突</b>：分析器在合并点上可能给不出类型（{@link BasicValue#UNINITIALIZED_VALUE}），
 * 那一格记 {@link Category#EMPTY}，表示「这一侧没有确定答案」，不参与冲突判定。冲突只认两边都有确定答案
 * 且不同的情形——把「不知道」当冲突会把每一处正常的分支合流都判死。
 *
 * <p>用的是 {@link BasicInterpreter} 而不是校验器：这里的职责只是取证据，校验（种类必须与操作码相符）
 * 归 {@code injectAt/OutputBytecodeVerifier}。分析器只按字节码本身推，不需要类型层级，因此也不会因为
 * 宿主 jar 里某个祖先类不在类表里就把一条正常声明判死。
 */
final class SlotFrames {

    /** 一格此刻的种类。{@code EMPTY} 是「分析器在这一格没有确定答案」（TOP 或合并后退回不可知）。 */
    enum Category {
        INT,
        FLOAT,
        LONG,
        DOUBLE,
        REFERENCE,
        EMPTY
    }

    /** 某一格在某个 pc 上的帧视图：种类 + （引用类型时）描述符。 */
    record Sight(Category category, String descriptor) {}

    /**
     * 分析器在目标方法上失败：方法体的数据流算不平（栈/局部量在对不上号的指令上）。
     *
     * <p>这不是「这一格没有答案」而是「整段算不出来」，所以它是异常不是空值：调用方必须给出拒绝码，
     * 不许当成「没有帧就算了」。一个正常编译出来的宿主方法不会走到这里——走到这里说明手里这份字节码
     * 本身就过不了数据流分析（我们自己的夹具写非法字节码时就是这种形态）。
     */
    static final class AnalysisFailed extends RuntimeException {

        private static final long serialVersionUID = 1L;

        AnalysisFailed(String message) {
            super(message);
        }
    }

    /**
     * 在 {@code method} 上算一遍帧，并把结果按 {@link MethodCode} 的指令编号（不含 label/line/frame 伪指令）
     * 重排。
     *
     * @param owner  方法所属类的内部名，失败时用它说话
     * @param method 目标方法
     * @throws AnalysisFailed 分析器在该方法上失败（由调用方转成带码拒绝）
     */
    static SlotFrames of(String owner, MethodNode method) {
        Frame<BasicValue>[] computed;
        try {
            computed = new Analyzer<>(new BasicInterpreter()).analyze(owner, method);
        } catch (AnalyzerException failed) {
            throw new AnalysisFailed("分析器在 " + owner + "." + method.name + method.desc + " 上失败: " + oneLine(failed));
        } catch (RuntimeException failed) {
            throw new AnalysisFailed("分析器在 " + owner + "." + method.name + method.desc + " 上崩溃: " + oneLine(failed));
        }
        List<Frame<BasicValue>> perInstruction = new ArrayList<>();
        for (int index = 0; index < method.instructions.size(); index++) {
            AbstractInsnNode instruction = method.instructions.get(index);
            if (instruction.getOpcode() < 0) {
                continue;
            }
            perInstruction.add(computed[index]);
        }
        return new SlotFrames(List.copyOf(perInstruction));
    }

    private final List<Frame<BasicValue>> frames;

    private SlotFrames(List<Frame<BasicValue>> frames) {
        this.frames = frames;
    }

    /**
     * 第 {@code instructionIndex} 条指令执行<b>之前</b>，第 {@code slot} 格的帧视图。
     *
     * @return 空表示这一格拿不到证据：序号越界，或该指令不可达（分析器在那里没有帧）
     */
    Optional<Sight> at(int instructionIndex, int slot) {
        boolean inside = instructionIndex >= 0 && instructionIndex < frames.size();
        Frame<BasicValue> frame = inside ? frames.get(instructionIndex) : null;
        return Optional.ofNullable(frame)
                .map(found -> sightOf(slot >= 0 && slot < found.getLocals() ? found.getLocal(slot) : null));
    }

    /** {@link BasicValue} → 种类。{@code null}/{@code UNINITIALIZED} 一律记「没有确定答案」。 */
    private static Sight sightOf(BasicValue value) {
        if (value == null || value == BasicValue.UNINITIALIZED_VALUE || value.getType() == null) {
            return new Sight(Category.EMPTY, "");
        }
        Type type = value.getType();
        return switch (type.getSort()) {
            case Type.BOOLEAN, Type.CHAR, Type.BYTE, Type.SHORT, Type.INT -> new Sight(Category.INT, "I");
            case Type.FLOAT -> new Sight(Category.FLOAT, "F");
            case Type.LONG -> new Sight(Category.LONG, "J");
            case Type.DOUBLE -> new Sight(Category.DOUBLE, "D");
            case Type.ARRAY, Type.OBJECT -> new Sight(Category.REFERENCE, type.getDescriptor());
            default -> new Sight(Category.EMPTY, "");
        };
    }

    /** 代码在本项目里描述量词用「第几条指令」；异常原文里的换行会把一行证据截成两句。 */
    private static String oneLine(Throwable failed) {
        String message = failed.getMessage() == null ? failed.toString() : failed.getMessage();
        String single = message.replace('\r', ' ').replace('\n', ' ').trim();
        return single.length() <= 200 ? single : single.substring(0, 200) + "…";
    }
}
