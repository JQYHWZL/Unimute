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
 * 落点定位：把一条 {@code @At}（或 {@code @At.desc}）定到目标方法里的<b>指令序号</b>上。
 *
 * <p>三条口径与加载器自研设计一致，且每条都在记录表上留痕：
 *
 * <ol>
 *   <li><b>{@code ordinal} 缺省是 -1，含义是「全部匹配」</b>，不是「第一条」。一条 {@code @WrapOperation}
 *       在方法里命中三处同名调用就改三处——取第一条会让玩家少两处功能，而日志里看不出少了。</li>
 *   <li><b>匹配不到是硬事实</b>，由调用方按 {@code require}/{@code expect} 判「拒绝」还是「宽容跳过」，
 *       定位层不替它决定（自研 fail-soft 语义保留）。</li>
 *   <li><b>位移（{@code shift}）挪出方法范围</b>时带码拒绝：落点在方法外就没有可注入的指令，
 *       静默夹到边界等于把注入挪到另一条指令上。</li>
 * </ol>
 *
 * <p>{@code @Slice} 区间口径（依据上游 mixin-0.8.5.jar 的 {@code MethodSlice} 与
 * {@code MethodSlice$InsnListSlice} 字节码，映射进本加载器自研结果对象、不抛上游异常）：
 * <ul>
 *   <li><b>闭区间 {@code [fromIndex, toIndex]}</b>：上游 {@code InsnListSlice.size()} 字节码为
 *       {@code end - start + 1}（含 {@code to} 指令本身），这也保证缺省 {@code to=TAIL} 时 {@code RETURN}
 *       指令自身落在区间内。</li>
 *   <li>端点在<b>整个方法的指令表</b>上搜索（上游 {@code MethodSlice.find} 每次用整个
 *       {@code method.instructions} 建只读视图），不在前一个端点裁出的子区间里搜。</li>
 *   <li>端点未写时：{@code from} 缺省为索引 {@code 0}，{@code to} 缺省为 {@code size - 1}；
 *       端点未写 {@code ordinal} 且匹配多处时：{@code from} 取第一条匹配、{@code to} 取最后一条匹配；
 *       端点写了 {@code ordinal} 而匹配数不足该序号时视为声明无效（上游 {@code Selector.ONE} 拒绝）。</li>
 *   <li>端点未匹配到（未写 {@code ordinal}）时：{@code from} 回退到 {@code 0}，{@code to} 回退到
 *       {@code fromIndex}（上游 {@code getSlice} 把 {@code iload_3}（fromIndex）作为 {@code to} 的 fallback 传入，
 *       字节码偏移 51/158–160 实证）；{@code fromIndex > toIndex} 视为无效区间（上游抛 negative size）。</li>
 *   <li>选哪条 slice：{@code @At.slice} 写了 id 就选该 id（解析期已校验存在）；没写时选 {@code id} 为空串的
 *       {@code @Slice}，若没有 {@code id} 为空的 slice 则不启用区间限制（上游 {@code MethodSlices.get("")} 在
 *       HashMap 里取不到返回 null 时回全方法的语义）。</li>
 *   <li>{@code ordinal} 在<b>slice 窗口内</b>计数（窗口先限定搜索范围，再在窗口内按 ordinal 选取、最后 shift），
 *       这与上游在 {@code InsnListSlice} 视图内调用 {@code InjectionPoint.find} 一致。</li>
 * </ul>
 */
final class ExtrasLocator {

    private ExtrasLocator() {
    }

    /**
     * 一次定位的结果。
     *
     * @param indices 命中的指令序号（已过窗口、desc/opcode 筛选、ordinal 与 shift），空表示没匹配到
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

    /**
     * 闭区间搜索窗口 {@code [from, to]}；{@code errorCode} 非空表示 slice 声明本身无效（调用方直接 REFUSED，
     * 不走 fail-soft 的 0 命中 SKIPPED——声明写错不能伪装成「模组没命中」）。
     */
    record Window(int from, int to, String errorCode, String errorReason) {
        public Window {
            errorCode = errorCode == null ? "" : errorCode;
            errorReason = errorReason == null ? "" : errorReason;
        }


        static Window full(InsnList instructions) {
            return new Window(0, Math.max(0, instructions.size() - 1), "", "");
        }

        static Window invalid(String code, String reason) {
            return new Window(0, -1, code, reason);
        }

        boolean valid() {
            return errorCode.isEmpty();
        }
    }

    static Found locate(InsnList instructions, InjectionPoint at, ExtrasKind kind) {
        return locate(instructions, at, kind, Window.full(instructions));
    }

    static Found locate(InsnList instructions, InjectionPoint at, ExtrasKind kind, Window window) {
        List<Integer> matches = candidates(instructions, at, kind, window);
        return selectAndShift(matches, at.ordinal(), at.shiftDelta(), "注入点 " + at.describe(), instructions.size());
    }

    /** 由 {@code @At.desc} 指定的注入点定位：先在窗口内按成员筛选与 opcode 匹配，再过 ordinal 与 shift。 */
    static Found locateDesc(InsnList instructions, ExtrasPlan.DescPoint descPoint, ExtrasKind kind,
            Window window) {
        List<Integer> matches = new ArrayList<>();
        AtKind atKind = descPoint.kind();
        ExtrasPlan.DescFilter filter = descPoint.filter();
        int from = Math.max(0, window.from());
        int to = Math.min(window.to(), instructions.size() - 1);
        for (int index = from; index <= to; index++) {
            AbstractInsnNode instruction = instructions.get(index);
            boolean kindMatches;
            if (atKind == AtKind.INVOKE) {
                kindMatches = instruction instanceof MethodInsnNode call
                        && filter.matchesMethod(call);
            } else if (atKind == AtKind.FIELD) {
                kindMatches = instruction instanceof FieldInsnNode field
                        && filter.matchesField(field);
            } else {
                kindMatches = false;
            }
            if (kindMatches && matchesOpcode(instruction, descPoint.opcode())) {
                matches.add(index);
            }
        }
        return selectAndShift(matches, descPoint.ordinal(), descPoint.shiftDelta(),
                "注入点 " + descPoint.describe(), instructions.size());
    }

    private static Found selectAndShift(List<Integer> matches, OptionalInt ordinal, int delta,
            String label, int instructionCount) {
        if (matches.isEmpty()) {
            return Found.refused(LedgerCodes.POINT_UNMATCHED,
                    label + " 在目标方法的搜索区间内一处都没匹配");
        }
        List<Integer> selected = matches;
        if (ordinal.isPresent()) {
            if (ordinal.getAsInt() >= matches.size()) {
                return Found.refused(LedgerCodes.POINT_ORDINAL_OUT_OF_RANGE,
                        label + " 的 ordinal 越界：搜索区间内只匹配到 " + matches.size()
                                + " 处，而 ordinal 要第 " + ordinal.getAsInt() + " 处");
            }
            selected = List.of(matches.get(ordinal.getAsInt()));
        }
        if (delta == 0) {
            return Found.of(selected);
        }
        List<Integer> shifted = new ArrayList<>();
        for (Integer index : selected) {
            int target = index + delta;
            if (target < 0 || target >= instructionCount) {
                return Found.refused(LedgerCodes.POINT_SHIFT_OUT_OF_RANGE,
                        label + " 按 shift 挪 " + delta + " 条后落到方法外（第 "
                                + index + " 条 → 第 " + target + " 条，方法共 " + instructionCount + " 条）");
            }
            shifted.add(target);
        }
        return Found.of(shifted);
    }

    /** 按上游 {@code MethodSlice.getSlice} 语义求闭区间 {@code [from, to]}；slice 声明非法时返回带码无效窗口。 */
        /**
     * 把自研 {@code InstructionRange.resolve} 算出的闭区间逻辑指令序号（HostScan 口径：不含 label/line/frame 伪指令）
     * 精确换算成 ASM {@link InsnList} 的闭区间节点下标，供 {@code locate(..., Window)} 在窗口内搜落点。
     */
    static Window windowFromRange(InsnList insns, int fromLogical, int toLogical) {
        if (fromLogical < 0 || toLogical < fromLogical) {
            return Window.invalid(LedgerCodes.SLICE_REVERSED,
                    "slice 闭区间下界越界或大于上界：" + fromLogical + " .. " + toLogical);
        }
        int logical = 0;
        int startNode = -1;
        int endNode = -1;
        int nodePos = 0;
        for (org.objectweb.asm.tree.AbstractInsnNode insn = insns.getFirst(); insn != null; insn = insn.getNext(), nodePos++) {
            if (insn.getOpcode() >= 0) {
                if (logical == fromLogical) {
                    startNode = nodePos;
                }
                if (logical == toLogical) {
                    endNode = nodePos;
                    break;
                }
                logical++;
            }
        }
        if (startNode < 0 || endNode < startNode) {
            return Window.invalid(LedgerCodes.POINT_UNMATCHED,
                    "slice 窗口 [" + fromLogical + " .. " + toLogical + "] 超出方法指令序列");
        }
        return new Window(startNode, endNode, null, null);
    }

    private record EndpointResult(int index, String code, String reason) {
        static EndpointResult ok(int index) {
            return new EndpointResult(index, "", "");
        }

        static EndpointResult error(String code, String reason) {
            return new EndpointResult(-1, code, reason);
        }

        boolean error() {
            return !code.isEmpty();
        }
    }

    private static EndpointResult endpointIndex(InsnList instructions, Optional<InjectionPoint> endpoint,
            ExtrasKind kind, boolean isFrom, int fallback, int lim) {
        if (endpoint.isEmpty()) {
            return EndpointResult.ok(fallback);
        }
        InjectionPoint at = endpoint.get();
        List<Integer> rawMatches = candidates(instructions, at, kind, new Window(0, lim, "", ""));
        int chosen;
        if (at.ordinal().isPresent()) {
            int want = at.ordinal().getAsInt();
            if (want >= rawMatches.size()) {
                return EndpointResult.error(LedgerCodes.POINT_ORDINAL_OUT_OF_RANGE,
                        at.describe() + " 指定 ordinal=" + want + " 但端点只匹配到 " + rawMatches.size()
                                + " 处（上游 MethodSlice 对显式 ordinal 的端点要求恰好命中该序号）");
            }
            chosen = rawMatches.get(want);
        } else if (rawMatches.isEmpty()) {
            chosen = fallback;
        } else {
            chosen = isFrom ? rawMatches.get(0) : rawMatches.get(rawMatches.size() - 1);
        }
        int delta = at.shiftDelta();
        if (delta != 0) {
            chosen += delta;
            if (chosen < 0 || chosen > lim) {
                return EndpointResult.error(LedgerCodes.POINT_SHIFT_OUT_OF_RANGE,
                        at.describe() + " 端点按 shift 位移 " + delta + " 后越界（有效下标 0.." + lim + "）");
            }
        }
        return EndpointResult.ok(chosen);
    }

    private static List<Integer> candidates(InsnList instructions, InjectionPoint at, ExtrasKind kind,
            Window window) {
        List<Integer> matches = new ArrayList<>();
        if (!window.valid() || instructions.size() == 0) {
            return matches;
        }
        int from = Math.max(0, window.from());
        int to = Math.min(window.to(), instructions.size() - 1);
        if (from > to) {
            return matches;
        }
        AtKind atKind = at.kind();
        if (atKind == AtKind.HEAD) {
            // 在 slice 窗口内 HEAD 是窗口的第一条指令；全方法窗口时 from=0，与原行为完全一致。
            matches.add(from);
            return matches;
        }
        if (atKind == AtKind.TAIL) {
            int last = lastReturn(instructions, kind, from, to);
            if (last >= 0) {
                matches.add(last);
            }
            return matches;
        }
        if (atKind == AtKind.RETURN) {
            for (int index = from; index <= to; index++) {
                if (matchesReturn(instructions.get(index), kind)) {
                    matches.add(index);
                }
            }
            return matches;
        }
        if (atKind == AtKind.CONSTANT) {
            Optional<ConstantArgs> discriminator = at.constant();
            if (discriminator.isEmpty()) {
                return matches;
            }
            for (int index = from; index <= to; index++) {
                AbstractInsnNode instruction = instructions.get(index);
                Optional<ConstantValue> value = ExtrasConstantPoint.constantOf(instruction);
                if (value.isPresent() && ExtrasConstantPoint.matches(discriminator.get(), value.get())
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
        for (int index = from; index <= to; index++) {
            AbstractInsnNode instruction = instructions.get(index);
            if (matches(instruction, atKind, wanted) && matchesOpcode(instruction, at)) {
                matches.add(index);
            }
        }
        return matches;
    }

    private static boolean matchesOpcode(AbstractInsnNode instruction, InjectionPoint at) {
        return matchesOpcode(instruction, at.opcode());
    }

    private static boolean matchesOpcode(AbstractInsnNode instruction, OptionalInt opcode) {
        return opcode.isEmpty() || instruction.getOpcode() == opcode.getAsInt();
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
            return kind != ExtrasKind.MODIFY_RETURN_VALUE;
        }
        return opcode >= Opcodes.IRETURN && opcode <= Opcodes.ARETURN;
    }

    private static int lastReturn(InsnList instructions, ExtrasKind kind, int from, int to) {
        for (int index = to; index >= from; index--) {
            int opcode = instructions.get(index).getOpcode();
            if (opcode >= Opcodes.IRETURN && opcode <= Opcodes.RETURN
                    && matchesReturn(instructions.get(index), kind)) {
                return index;
            }
        }
        return -1;
    }
}
