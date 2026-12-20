package dev.unimute.inject.arg;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LocalVariableNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * 一个宿主方法的只读指令模型：按字节码顺序编号的指令、方法访问标志、LocalVariableTable，以及注入点处的
 * ASM 帧视图（{@link SlotFrames}）。
 *
 * <p>只读、不改写。编号是<b>指令序号</b>（从 0 起，不含 label/line/frame 伪指令），不是字节偏移：
 * {@link ArgPoint} 用它定位"改第几条指令"，重编译引起的常量池微调不会让它漂移。
 *
 * <p>局部变量表的作用域用 label 的位置换算成指令序号，而不是用字节偏移：label 在读取时按出现顺序
 * 映射到"下一条指令的序号"，同一份 class 字节给出的作用域与 JVM 语义一致且与读取顺序无关。
 *
 * <p><b>为什么槽位查询要带 {@code pc}</b>：LocalVariableTable 是<b>区间表</b>，同一个槽号在不同区间里
 * 可以是完全不同的变量（`{@code int i = 0; … }` 之后同一个槽位再放一个 `{@code float f}` 是常态）。
 * 只按槽号取"第一条"条目，等于把"这个槽曾经是什么"当成"注入点上这个槽是什么"——类型一错，写出来的
 * {@code xLOAD}/{@code xSTORE} 就是错的宽度，运行期表现是 {@code VerifyError}，而首帧指向模组处理器。
 * 所以本类只提供 `{@code 槽号 + pc}` 的查询，不提供"某槽的类型"这种不带位置的问法。
 */
final class MethodCode {

    /**
     * 一条指令：序号、操作码、成员信息（方法/字段/类型）或局部变量槽位，以及常量指令的取值。
     *
     * <p>{@code constant} 是 {@code @At("CONSTANT")} 唯一的匹配依据：它不是"操作码看起来像常量"，
     * 而是上游 {@code Bytecode.isConstant} 认定的那几种常量指令所承载的值。
     */
    record Instruction(int index, int opcode, String owner, String name, String descriptor, int varIndex,
            java.util.Optional<dev.unimute.inject.ConstantValue> constant) {

        Instruction(int index, int opcode, String owner, String name, String descriptor, int varIndex) {
            this(index, opcode, owner, name, descriptor, varIndex, java.util.Optional.empty());
        }

        boolean isMethodCall() {
            return opcode == Opcodes.INVOKEVIRTUAL
                    || opcode == Opcodes.INVOKESPECIAL
                    || opcode == Opcodes.INVOKESTATIC
                    || opcode == Opcodes.INVOKEINTERFACE;
        }

        boolean isFieldAccess() {
            return opcode == Opcodes.GETFIELD
                    || opcode == Opcodes.PUTFIELD
                    || opcode == Opcodes.GETSTATIC
                    || opcode == Opcodes.PUTSTATIC;
        }

        boolean isNew() {
            return opcode == Opcodes.NEW;
        }

        boolean isReturn() {
            return opcode >= Opcodes.IRETURN && opcode <= Opcodes.RETURN;
        }

        boolean isStore() {
            return opcode >= Opcodes.ISTORE && opcode <= Opcodes.ASTORE;
        }

        boolean isLoad() {
            return opcode >= Opcodes.ILOAD && opcode <= Opcodes.ALOAD;
        }

        boolean isVariableAccess() {
            return isStore() || isLoad() || opcode == Opcodes.IINC;
        }

        /**
         * 这条存取指令承载的值的种类；不是存/取指令时为空。
         *
         * <p>它是「这一条指令往那一格写/从那一格读的是几类值」的判据，与 LVT 的类型是两件事：
         * LVT 说那个变量声明成什么，指令说这一次搬运的是什么。两者必须同类，否则就是写错宽度。
         */
        Optional<SlotFrames.Category> variableCategory() {
            return switch (opcode) {
                case Opcodes.ILOAD, Opcodes.ISTORE, Opcodes.IINC -> Optional.of(SlotFrames.Category.INT);
                case Opcodes.FLOAD, Opcodes.FSTORE -> Optional.of(SlotFrames.Category.FLOAT);
                case Opcodes.LLOAD, Opcodes.LSTORE -> Optional.of(SlotFrames.Category.LONG);
                case Opcodes.DLOAD, Opcodes.DSTORE -> Optional.of(SlotFrames.Category.DOUBLE);
                case Opcodes.ALOAD, Opcodes.ASTORE -> Optional.of(SlotFrames.Category.REFERENCE);
                default -> Optional.empty();
            };
        }

        String describe() {
            String opcodeName = opcodeName(opcode);
            if (isMethodCall() || isFieldAccess()) {
                return opcodeName + ' ' + owner + '.' + name + descriptor;
            }
            if (isNew()) {
                return opcodeName + ' ' + descriptor;
            }
            if (isVariableAccess()) {
                return opcodeName + ' ' + varIndex;
            }
            return opcodeName;
        }
    }

    /** 一条 LocalVariableTable 条目；作用域已换算成指令序号区间 {@code [startIndex, endIndex)}。 */
    record Local(int slot, String name, String descriptor, int startIndex, int endIndex) {

        boolean covers(int instructionIndex) {
            return instructionIndex >= startIndex && instructionIndex < endIndex;
        }

        int size() {
            return Type.getType(descriptor).getSize();
        }
    }

    /** 目标方法。帧证据按需计算：不是每条计划都需要它，而它要把整个方法走一遍数据流。 */
    static final class Method {

        private final String owner;
        private final MethodNode node;
        private final int access;
        private final String name;
        private final String descriptor;
        private final List<Instruction> instructions;
        private final List<Local> locals;
        private final int maxLocals;
        private SlotFrames frames;

        private Method(String owner, MethodNode node, int access, String name, String descriptor,
                List<Instruction> instructions, List<Local> locals, int maxLocals) {
            this.owner = owner;
            this.node = node;
            this.access = access;
            this.name = name;
            this.descriptor = descriptor;
            this.instructions = List.copyOf(instructions);
            this.locals = List.copyOf(locals);
            this.maxLocals = maxLocals;
        }

        int access() {
            return access;
        }

        String name() {
            return name;
        }

        String descriptor() {
            return descriptor;
        }

        List<Instruction> instructions() {
            return instructions;
        }

        List<Local> locals() {
            return locals;
        }

        int maxLocals() {
            return maxLocals;
        }

        boolean isStatic() {
            return (access & Opcodes.ACC_STATIC) != 0;
        }

        Type[] argumentTypes() {
            return Type.getArgumentTypes(descriptor);
        }

        /** 形参占用的局部变量槽位数（含 {@code this}）。 */
        int argumentSlots() {
            int slots = baseArgIndex();
            for (Type argument : argumentTypes()) {
                slots += argument.getSize();
            }
            return slots;
        }

        /** 第一个形参槽：实例方法是 1（{@code this} 占 0），静态方法是 0。{@code this} 永不进入候选。 */
        int baseArgIndex() {
            return isStatic() ? 0 : 1;
        }

        /**
         * 方法有没有可改写的方法体。
         *
         * <p>{@code abstract}/{@code native} 方法没有 {@code Code} 属性：注入点、局部变量表、帧三者都不存在，
         * 上游在同一处也是硬失败。它与「方法不存在」是两件事——那个由调用方按成员名单判。
         */
        boolean hasBody() {
            if ((access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) {
                return false;
            }
            return !instructions.isEmpty();
        }

        /** 注入点处的 ASM 帧视图；同一次扫描里只算一遍。 */
        synchronized SlotFrames frames() {
            if (frames == null) {
                frames = SlotFrames.of(owner, node);
            }
            return frames;
        }

        /** 覆盖 {@code pc} 且在 {@code slot} 上的 LocalVariableTable 条目，按作用域起点排序。 */
        List<Local> localsCovering(int slot, int pc) {
            List<Local> found = new ArrayList<>();
            for (Local local : locals) {
                if (local.slot() == slot && local.covers(pc)) {
                    found.add(local);
                }
            }
            found.sort(Comparator.comparingInt(Local::startIndex));
            return List.copyOf(found);
        }

        /** 这个方法在 {@code slot} 上有没有过任何条目（不论作用域）。用来把「越界」与「此刻不在作用域」分开。 */
        boolean mentionsSlot(int slot) {
            for (Local local : locals) {
                if (local.slot() == slot) {
                    return true;
                }
            }
            return false;
        }

        /** 槽位是形参时给出它的描述符；落在 {@code long}/{@code double} 的第二格或不是形参槽时为空。 */
        Optional<String> parameterDescriptorAt(int slot) {
            int current = baseArgIndex();
            for (Type argument : argumentTypes()) {
                if (current == slot) {
                    return Optional.of(argument.getDescriptor());
                }
                current += argument.getSize();
            }
            return Optional.empty();
        }

        /**
         * {@code slot} 是某个两格变量（形参或 LVT 局部量）的<b>第二格</b>时，给出那个变量的起始槽。
         *
         * <p>这一格在 JVM 里是 TOP，永远不能当作独立变量读写：`{@code index}` 指到它上面时，
         * 读出来的是 `{@code long}/{@code double}` 的高半截。上游把它排除在候选之外，本方法让拒绝理由
         * 能说出"这是哪个变量的第二格"。
         */
        OptionalInt secondHalfOf(int slot, int pc) {
            int current = baseArgIndex();
            for (Type argument : argumentTypes()) {
                if (argument.getSize() == 2 && current + 1 == slot) {
                    return OptionalInt.of(current);
                }
                current += argument.getSize();
            }
            for (Local local : locals) {
                if (local.covers(pc) && local.size() == 2 && local.slot() + 1 == slot) {
                    return OptionalInt.of(local.slot());
                }
            }
            return OptionalInt.empty();
        }
    }

    /** 一个 class 的读取结果：{@code method} 为空表示类里没有目标方法。 */
    record ClassScan(String className, Optional<Method> method) {
        ClassScan {
            method = method == null ? Optional.empty() : method;
        }
    }

    private MethodCode() {}

    /**
     * 读取 {@code classBytes} 里的 {@code methodName+methodDescriptor}。
     *
     * @throws RuntimeException class 字节码无法解析（由调用方转成 {@link ArgRefusalCode#UNREADABLE_CLASS}）
     */
    static ClassScan scan(byte[] classBytes, String methodName, String methodDescriptor) {
        ClassNode node = new ClassNode();
        new ClassReader(classBytes).accept(node, 0);
        String className = node.name == null ? "" : node.name.replace('/', '.');
        if (node.methods != null) {
            for (MethodNode method : node.methods) {
                if (!method.name.equals(methodName) || !method.desc.equals(methodDescriptor)) {
                    continue;
                }
                return new ClassScan(className, Optional.of(build(node.name, method)));
            }
        }
        return new ClassScan(className, Optional.empty());
    }

    /** 把 {@link MethodNode} 摊平成"按指令序号编号"的模型；label 的位置 = 它前面有多少条实指令。 */
    private static Method build(String owner, MethodNode node) {
        List<Instruction> instructions = new ArrayList<>();
        Map<LabelNode, Integer> labelPositions = new HashMap<>();
        int position = 0;
        for (AbstractInsnNode instruction : node.instructions) {
            if (instruction instanceof LabelNode label) {
                labelPositions.put(label, position);
                continue;
            }
            if (instruction.getOpcode() < 0) {
                continue;
            }
            instructions.add(instruction(position, instruction));
            position++;
        }
        List<Local> locals = new ArrayList<>();
        if (node.localVariables != null) {
            for (LocalVariableNode local : node.localVariables) {
                int start = labelPositions.getOrDefault(local.start, 0);
                int end = labelPositions.getOrDefault(local.end, instructions.size());
                locals.add(new Local(local.index, local.name, local.desc, start, end));
            }
        }
        return new Method(owner, node, node.access, node.name, node.desc, instructions, locals, node.maxLocals);
    }

    private static Instruction instruction(int index, AbstractInsnNode instruction) {
        int opcode = instruction.getOpcode();
        if (instruction instanceof VarInsnNode variable) {
            return new Instruction(index, opcode, "", "", "", variable.var);
        }
        if (instruction instanceof MethodInsnNode call) {
            return new Instruction(index, opcode, call.owner, call.name, call.desc, -1);
        }
        if (instruction instanceof FieldInsnNode field) {
            return new Instruction(index, opcode, field.owner, field.name, field.desc, -1);
        }
        if (instruction instanceof TypeInsnNode type) {
            return new Instruction(index, opcode, type.desc, "", "L" + type.desc + ";", -1);
        }
        if (instruction instanceof IntInsnNode integer) {
            return new Instruction(index, opcode, "", "", "", -1,
                    dev.unimute.inject.ConstantValue.of(opcode, null, integer.operand));
        }
        if (instruction instanceof LdcInsnNode constant) {
            return new Instruction(index, opcode, "", "", "", -1,
                    dev.unimute.inject.ConstantValue.of(opcode, constant.cst, 0));
        }
        if (instruction instanceof InvokeDynamicInsnNode dynamic) {
            return new Instruction(index, opcode, "", dynamic.name, dynamic.desc, -1);
        }
        if (instruction instanceof IincInsnNode increment) {
            return new Instruction(index, opcode, "", "", "", increment.var);
        }
        if (instruction instanceof MultiANewArrayInsnNode array) {
            return new Instruction(index, opcode, "", "", array.desc, -1);
        }
        if (instruction instanceof JumpInsnNode || instruction instanceof TableSwitchInsnNode
                || instruction instanceof LookupSwitchInsnNode) {
            return new Instruction(index, opcode, "", "", "", -1);
        }
        return new Instruction(index, opcode, "", "", "", -1,
                dev.unimute.inject.ConstantValue.of(opcode, null, 0));
    }

    private static String opcodeName(int opcode) {
        String name = opcodeNames.get(opcode);
        return name == null ? "OPCODE_" + opcode : name;
    }

    private static final Map<Integer, String> opcodeNames = opcodeNames();

    private static Map<Integer, String> opcodeNames() {
        Map<Integer, String> names = new HashMap<>();
        names.put(Opcodes.NOP, "NOP");
        names.put(Opcodes.ACONST_NULL, "ACONST_NULL");
        names.put(Opcodes.ICONST_M1, "ICONST_M1");
        names.put(Opcodes.ICONST_0, "ICONST_0");
        names.put(Opcodes.ICONST_1, "ICONST_1");
        names.put(Opcodes.ICONST_2, "ICONST_2");
        names.put(Opcodes.ICONST_3, "ICONST_3");
        names.put(Opcodes.ICONST_4, "ICONST_4");
        names.put(Opcodes.ICONST_5, "ICONST_5");
        names.put(Opcodes.LCONST_0, "LCONST_0");
        names.put(Opcodes.LCONST_1, "LCONST_1");
        names.put(Opcodes.FCONST_0, "FCONST_0");
        names.put(Opcodes.FCONST_1, "FCONST_1");
        names.put(Opcodes.FCONST_2, "FCONST_2");
        names.put(Opcodes.DCONST_0, "DCONST_0");
        names.put(Opcodes.DCONST_1, "DCONST_1");
        names.put(Opcodes.BIPUSH, "BIPUSH");
        names.put(Opcodes.SIPUSH, "SIPUSH");
        names.put(Opcodes.LDC, "LDC");
        names.put(Opcodes.ILOAD, "ILOAD");
        names.put(Opcodes.LLOAD, "LLOAD");
        names.put(Opcodes.FLOAD, "FLOAD");
        names.put(Opcodes.DLOAD, "DLOAD");
        names.put(Opcodes.ALOAD, "ALOAD");
        names.put(Opcodes.IALOAD, "IALOAD");
        names.put(Opcodes.LALOAD, "LALOAD");
        names.put(Opcodes.FALOAD, "FALOAD");
        names.put(Opcodes.DALOAD, "DALOAD");
        names.put(Opcodes.AALOAD, "AALOAD");
        names.put(Opcodes.BALOAD, "BALOAD");
        names.put(Opcodes.CALOAD, "CALOAD");
        names.put(Opcodes.SALOAD, "SALOAD");
        names.put(Opcodes.ISTORE, "ISTORE");
        names.put(Opcodes.LSTORE, "LSTORE");
        names.put(Opcodes.FSTORE, "FSTORE");
        names.put(Opcodes.DSTORE, "DSTORE");
        names.put(Opcodes.ASTORE, "ASTORE");
        names.put(Opcodes.IASTORE, "IASTORE");
        names.put(Opcodes.LASTORE, "LASTORE");
        names.put(Opcodes.FASTORE, "FASTORE");
        names.put(Opcodes.DASTORE, "DASTORE");
        names.put(Opcodes.AASTORE, "AASTORE");
        names.put(Opcodes.BASTORE, "BASTORE");
        names.put(Opcodes.CASTORE, "CASTORE");
        names.put(Opcodes.SASTORE, "SASTORE");
        names.put(Opcodes.POP, "POP");
        names.put(Opcodes.POP2, "POP2");
        names.put(Opcodes.DUP, "DUP");
        names.put(Opcodes.DUP_X1, "DUP_X1");
        names.put(Opcodes.DUP_X2, "DUP_X2");
        names.put(Opcodes.DUP2, "DUP2");
        names.put(Opcodes.DUP2_X1, "DUP2_X1");
        names.put(Opcodes.DUP2_X2, "DUP2_X2");
        names.put(Opcodes.SWAP, "SWAP");
        names.put(Opcodes.IADD, "IADD");
        names.put(Opcodes.LADD, "LADD");
        names.put(Opcodes.FADD, "FADD");
        names.put(Opcodes.DADD, "DADD");
        names.put(Opcodes.ISUB, "ISUB");
        names.put(Opcodes.LSUB, "LSUB");
        names.put(Opcodes.FSUB, "FSUB");
        names.put(Opcodes.DSUB, "DSUB");
        names.put(Opcodes.IMUL, "IMUL");
        names.put(Opcodes.LMUL, "LMUL");
        names.put(Opcodes.FMUL, "FMUL");
        names.put(Opcodes.DMUL, "DMUL");
        names.put(Opcodes.IDIV, "IDIV");
        names.put(Opcodes.LDIV, "LDIV");
        names.put(Opcodes.FDIV, "FDIV");
        names.put(Opcodes.DDIV, "DDIV");
        names.put(Opcodes.IREM, "IREM");
        names.put(Opcodes.LREM, "LREM");
        names.put(Opcodes.FREM, "FREM");
        names.put(Opcodes.DREM, "DREM");
        names.put(Opcodes.INEG, "INEG");
        names.put(Opcodes.LNEG, "LNEG");
        names.put(Opcodes.FNEG, "FNEG");
        names.put(Opcodes.DNEG, "DNEG");
        names.put(Opcodes.ISHL, "ISHL");
        names.put(Opcodes.LSHL, "LSHL");
        names.put(Opcodes.ISHR, "ISHR");
        names.put(Opcodes.LSHR, "LSHR");
        names.put(Opcodes.IUSHR, "IUSHR");
        names.put(Opcodes.LUSHR, "LUSHR");
        names.put(Opcodes.IAND, "IAND");
        names.put(Opcodes.LAND, "LAND");
        names.put(Opcodes.IOR, "IOR");
        names.put(Opcodes.LOR, "LOR");
        names.put(Opcodes.IXOR, "IXOR");
        names.put(Opcodes.LXOR, "LXOR");
        names.put(Opcodes.IINC, "IINC");
        names.put(Opcodes.I2L, "I2L");
        names.put(Opcodes.I2F, "I2F");
        names.put(Opcodes.I2D, "I2D");
        names.put(Opcodes.L2I, "L2I");
        names.put(Opcodes.L2F, "L2F");
        names.put(Opcodes.L2D, "L2D");
        names.put(Opcodes.F2I, "F2I");
        names.put(Opcodes.F2L, "F2L");
        names.put(Opcodes.F2D, "F2D");
        names.put(Opcodes.D2I, "D2I");
        names.put(Opcodes.D2L, "D2L");
        names.put(Opcodes.D2F, "D2F");
        names.put(Opcodes.I2B, "I2B");
        names.put(Opcodes.I2C, "I2C");
        names.put(Opcodes.I2S, "I2S");
        names.put(Opcodes.LCMP, "LCMP");
        names.put(Opcodes.FCMPL, "FCMPL");
        names.put(Opcodes.FCMPG, "FCMPG");
        names.put(Opcodes.DCMPL, "DCMPL");
        names.put(Opcodes.DCMPG, "DCMPG");
        names.put(Opcodes.IFEQ, "IFEQ");
        names.put(Opcodes.IFNE, "IFNE");
        names.put(Opcodes.IFLT, "IFLT");
        names.put(Opcodes.IFGE, "IFGE");
        names.put(Opcodes.IFGT, "IFGT");
        names.put(Opcodes.IFLE, "IFLE");
        names.put(Opcodes.IF_ICMPEQ, "IF_ICMPEQ");
        names.put(Opcodes.IF_ICMPNE, "IF_ICMPNE");
        names.put(Opcodes.IF_ICMPLT, "IF_ICMPLT");
        names.put(Opcodes.IF_ICMPGE, "IF_ICMPGE");
        names.put(Opcodes.IF_ICMPGT, "IF_ICMPGT");
        names.put(Opcodes.IF_ICMPLE, "IF_ICMPLE");
        names.put(Opcodes.IF_ACMPEQ, "IF_ACMPEQ");
        names.put(Opcodes.IF_ACMPNE, "IF_ACMPNE");
        names.put(Opcodes.GOTO, "GOTO");
        names.put(Opcodes.JSR, "JSR");
        names.put(Opcodes.RET, "RET");
        names.put(Opcodes.TABLESWITCH, "TABLESWITCH");
        names.put(Opcodes.LOOKUPSWITCH, "LOOKUPSWITCH");
        names.put(Opcodes.IRETURN, "IRETURN");
        names.put(Opcodes.LRETURN, "LRETURN");
        names.put(Opcodes.FRETURN, "FRETURN");
        names.put(Opcodes.DRETURN, "DRETURN");
        names.put(Opcodes.ARETURN, "ARETURN");
        names.put(Opcodes.RETURN, "RETURN");
        names.put(Opcodes.GETSTATIC, "GETSTATIC");
        names.put(Opcodes.PUTSTATIC, "PUTSTATIC");
        names.put(Opcodes.GETFIELD, "GETFIELD");
        names.put(Opcodes.PUTFIELD, "PUTFIELD");
        names.put(Opcodes.INVOKEVIRTUAL, "INVOKEVIRTUAL");
        names.put(Opcodes.INVOKESPECIAL, "INVOKESPECIAL");
        names.put(Opcodes.INVOKESTATIC, "INVOKESTATIC");
        names.put(Opcodes.INVOKEINTERFACE, "INVOKEINTERFACE");
        names.put(Opcodes.INVOKEDYNAMIC, "INVOKEDYNAMIC");
        names.put(Opcodes.NEW, "NEW");
        names.put(Opcodes.NEWARRAY, "NEWARRAY");
        names.put(Opcodes.ANEWARRAY, "ANEWARRAY");
        names.put(Opcodes.ARRAYLENGTH, "ARRAYLENGTH");
        names.put(Opcodes.ATHROW, "ATHROW");
        names.put(Opcodes.CHECKCAST, "CHECKCAST");
        names.put(Opcodes.INSTANCEOF, "INSTANCEOF");
        names.put(Opcodes.MONITORENTER, "MONITORENTER");
        names.put(Opcodes.MONITOREXIT, "MONITOREXIT");
        names.put(Opcodes.MULTIANEWARRAY, "MULTIANEWARRAY");
        names.put(Opcodes.IFNULL, "IFNULL");
        names.put(Opcodes.IFNONNULL, "IFNONNULL");
        return Map.copyOf(names);
    }
}
