package dev.unimute.inject.extras;

import dev.unimute.inject.ConstantArgs;
import dev.unimute.inject.ConstantValue;
import java.util.Optional;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;

/**
 * 常量指令的两种读法：这一条指令是不是常量（及它的值），以及它的值在 JVM 里是什么类型。
 *
 * <p>为什么要单独一个类：{@code @At("CONSTANT")} 的落点筛选（{@code ExtrasLocator}）与改写（
 * {@code ExtrasTransform}）都要读同一件事，而 {@code @WrapOperation(constant = @Constant(…))} 也要它。
 * 判据写两份，将来会在 {@code nullValue} / 类字面量这些边角上分叉——分叉的症状是一条注入「定位到了但
 * 改写时判成没有值」。
 *
 * <p>取值口径用 {@link ConstantValue#of}（本包内两处消费点共用它），本类只补「值 → JVM 类型」这一步。
 * <b>它不等于「全仓只有一份」</b>：{@code @ModifyConstant} 那一族在
 * {@code inject/constant/ConstantTransform} 里另有一套取值实现（连 {@code TypeInsnNode} 都算常量），
 * 与本类并不相同；两份尚未合并，读的人不要按「同一份」去推。
 */
final class ExtrasConstantPoint {

    private ExtrasConstantPoint() {
    }

    /** 这条指令是常量指令时给出它的值；不是常量时为空。 */
    static Optional<ConstantValue> constantOf(AbstractInsnNode instruction) {
        int opcode = instruction.getOpcode();
        if (instruction instanceof LdcInsnNode constant) {
            return ConstantValue.of(opcode, constant.cst, 0);
        }
        if (instruction instanceof IntInsnNode immediate) {
            return ConstantValue.of(opcode, null, immediate.operand);
        }
        return ConstantValue.of(opcode, null, 0);
    }

    /** 判别式与这条常量指令是否匹配；没有判别式时（{@code @WrapOperation} 的按类型匹配未承载）不匹配。 */
    static boolean matches(ConstantArgs discriminator, ConstantValue constant) {
        return discriminator.matches(constant);
    }

    /**
     * 常量在 JVM 里的类型。
     *
     * <p>{@code null} 常量按 {@code Object} 算：{@code ACONST_NULL} 自己不带类型，能确定它「是引用」而
     * 不能确定是哪个引用类型。按 {@code Object} 判处理器形状时，作者写 {@code Object} 形参能过、
     * 写更窄的类型会被拒——拒绝理由说的是「第一个形参不是被改的值类型」，不会把窄类型静默当成对的。
     */
    static Type typeOf(ConstantValue constant) {
        return switch (constant.kind()) {
            case INT -> Type.INT_TYPE;
            case LONG -> Type.LONG_TYPE;
            case FLOAT -> Type.FLOAT_TYPE;
            case DOUBLE -> Type.DOUBLE_TYPE;
            case STRING -> Type.getType(String.class);
            case CLASS -> Type.getType(Class.class);
            case NULL -> Type.getType(Object.class);
            case BY_TYPE -> throw new IllegalArgumentException(
                    "常量指令没有「按类型匹配」这一种取值形态：BY_TYPE 只属于 @Constant 判别式");
        };
    }

    /** 记录表与拒绝理由里的说法，例如 {@code CONSTANT intValue=5}。 */
    static String describe(ConstantValue constant) {
        return "CONSTANT " + constant.describe();
    }
}
