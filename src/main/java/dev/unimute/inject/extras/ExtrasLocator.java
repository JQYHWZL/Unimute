package dev.unimute.inject.extras;

import dev.unimute.inject.AtKind;
import dev.unimute.inject.ConstantArgs;
import dev.unimute.inject.ConstantValue;
import dev.unimute.inject.InjectionPoint;
import dev.unimute.inject.LedgerCodes;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * 落点定位：把一条 {@code @At} 定到目标方法里的<b>指令序号</b>上。
 *
 * <p>三条口径与上游一致，且每条都在记录表上留痕：
 *
 * <ol>
 *   <li><b>{@code ordinal} 缺省是 -1，含义是「全部匹配」</b>，不是「第一条」。一条 {@code @WrapOperation}
 *       在方法里命中三处同名调用就改三处——取第一条会让玩家少两处功能，而日志里看不出少了。</li>
 *   <li><b>匹配不到是硬事实</b>，由调用方按 {@code require}/{@code expect} 判「拒绝」还是「宽容跳过」，
 *       定位层不替它决定。</li>
 *   <li><b>位移（{@code shift}）挪出方法范围</b>时带码拒绝：落点在方法外就没有可注入的指令，
 *       静默夹到边界等于把注入挪到另一条指令上。</li>
 * </ol>
 *
 * <p>加载器只解释 {@code INVOKE}/{@code FIELD}/{@code NEW}/{@code CONSTANT}/{@code RETURN}/{@code TAIL}
 * 这几类注入点；其余形态在解析期就被带码拒绝，走不到这里。
 */
final class ExtrasLocator {

    private ExtrasLocator() {
    }

    /**
     * 一次定位的结果。
     *
     * @param indices 命中的指令序号（已过 ordinal 与 shift），空表示没匹配到
     * @param code    失败码；成功时为空串
     * @param reason  人可读的理由
     */
    record Found(List<Integer> indices, String code, String reason) {

        Found {
            indices = List.copyOf(indices);
        }

        static Found of(List<Integer> indices) {
            return new Found(indices, "", "");
        }

        static Found refused(String code, String reason) {
            return new Found(List.of(), code, reason);
        }

        boolean located() {
            return indices.isEmpty() && code.isEmpty();
        }
    }

    static Found locate(InsnList instructions, InjectionPoint at, ExtrasKind kind) {
        List<Integer> matches = candidates(instructions, at, kind);
        if (matches.isEmpty()) {
            return Found.refused(LedgerCodes.POINT_UNMATCHED,
                    "注入点 " + at.describe() + " 在目标方法里一处都没匹配");
        }
        List<Integer> selected = matches;
        OptionalInt ordinal = at.ordinal();
        if (ordinal.isPresent()) {
            if (ordinal.getAsInt() >= matches.size()) {
                return Found.refused(LedgerCodes.POINT_ORDINAL_OUT_OF_RANGE,
                        "注入点 " + at.describe() + " 的 ordinal 越界：方法里只匹配到 " + matches.size()
                                + " 处，而 ordinal 要第 " + ordinal.getAsInt() + " 处");
            }
            selected = List.of(matches.get(ordinal.getAsInt()));
        }
        int delta = at.shiftDelta();
        if (delta == 0) {
            return Found.of(selected);
        }
        List<Integer> shifted = new ArrayList<>();
        for (Integer index : selected) {
            int target = index + delta;
            if (target < 0 || target >= instructions.size()) {
                return Found.refused(LedgerCodes.POINT_SHIFT_OUT_OF_RANGE,
                        "注入点 " + at.describe() + " 按 shift 挪 " + delta + " 条后落到方法外（第 "
                                + index + " 条 → 第 " + target + " 条，方法共 " + instructions.size() + " 条）");
            }
            shifted.add(target);
        }
        return Found.of(shifted);
    }

    private static List<Integer> candidates(InsnList instructions, InjectionPoint at, ExtrasKind kind) {
        List<Integer> matches = new ArrayList<>();
        AtKind atKind = at.kind();
        if (atKind == AtKind.HEAD) {
            matches.add(0);
            return matches;
        }
        if (atKind == AtKind.TAIL) {
            int last = lastReturn(instructions, kind);
            if (last >= 0) {
                matches.add(last);
            }
            return matches;
        }
        if (atKind == AtKind.RETURN) {
            for (int index = 0; index < instructions.size(); index++) {
                if (matchesReturn(instructions.get(index), kind)) {
                    matches.add(index);
                }
            }
            return matches;
        }
        if (atKind == AtKind.CONSTANT) {
            // 常量指令：判别式来自 @At("CONSTANT") 的 args（解析期已保证它存在）。
            // 读值走 ConstantValue、判匹配走 ConstantArgs；@ModifyConstant 那一族在 ConstantTransform 里
            // 另有一套取值实现（两份尚未合并），这里不声称「全仓一份」。
            Optional<ConstantArgs> discriminator = at.constant();
            if (discriminator.isEmpty()) {
                return matches;
            }
            for (int index = 0; index < instructions.size(); index++) {
                AbstractInsnNode instruction = instructions.get(index);
                Optional<ConstantValue> constant = ExtrasConstantPoint.constantOf(instruction);
                if (constant.isPresent() && ExtrasConstantPoint.matches(discriminator.get(), constant.get())
                        && matchesOpcode(instruction, at)) {
                    matches.add(index);
                }
            }
            return matches;
        }
        Optional<ExtrasTargetRef> target = at.target().flatMap(ExtrasTargetRef::parse);
        if (target.isEmpty()) {
            return matches;
        }
        ExtrasTargetRef wanted = target.get();
        for (int index = 0; index < instructions.size(); index++) {
            AbstractInsnNode instruction = instructions.get(index);
            if (matches(instruction, atKind, wanted) && matchesOpcode(instruction, at)) {
                matches.add(index);
            }
        }
        return matches;
    }

    /**
     * {@code @At.opcode} 的收窄：写了就只留这个操作码的指令。
     *
     * <p>它必须真的筛，不能承载后忽略：{@code @At(value="FIELD", target="Lhost;x:I")} 在
     * {@code x = x + 1} 里同时命中 {@code GETFIELD} 与 {@code PUTFIELD}，忽略 opcode 会把注入多落一处，
     * 而台账照样写 APPLIED——多出来的那一处在玩家眼里是一段没人要求的行为改变。
     */
    private static boolean matchesOpcode(AbstractInsnNode instruction, InjectionPoint at) {
        return at.opcode().isEmpty() || instruction.getOpcode() == at.opcode().getAsInt();
    }

    private static boolean matches(AbstractInsnNode instruction, AtKind atKind, ExtrasTargetRef wanted) {
        if (atKind == AtKind.INVOKE) {
            if (!(instruction instanceof MethodInsnNode call)) {
                return false;
            }
            return call.owner.equals(wanted.owner())
                    && wanted.name().map(name -> name.equals(call.name)).orElse(false)
                    && wanted.descriptor().equals(call.desc);
        }
        if (atKind == AtKind.FIELD) {
            if (!(instruction instanceof FieldInsnNode field)) {
                return false;
            }
            return field.owner.equals(wanted.owner())
                    && wanted.name().map(name -> name.equals(field.name)).orElse(false)
                    && wanted.descriptor().equals(field.desc);
        }
        if (atKind == AtKind.NEW) {
            return instruction instanceof TypeInsnNode type
                    && type.getOpcode() == Opcodes.NEW
                    && type.desc.equals(wanted.owner());
        }
        return false;
    }

    private static boolean matchesReturn(AbstractInsnNode instruction, ExtrasKind kind) {
        int opcode = instruction.getOpcode();
        if (opcode == Opcodes.RETURN) {
            // @ModifyReturnValue 要改的是「值」，void 返回没有值可改；上游对这一档是硬失败，
            // 所以不进候选，而是由变换期按「注入点不接受这个形态」带码拒绝。
            return kind != ExtrasKind.MODIFY_RETURN_VALUE;
        }
        return opcode >= Opcodes.IRETURN && opcode <= Opcodes.ARETURN;
    }

    private static int lastReturn(InsnList instructions, ExtrasKind kind) {
        for (int index = instructions.size() - 1; index >= 0; index--) {
            int opcode = instructions.get(index).getOpcode();
            if (opcode >= Opcodes.IRETURN && opcode <= Opcodes.RETURN
                    && matchesReturn(instructions.get(index), kind)) {
                return index;
            }
        }
        return -1;
    }
}
