package dev.unimute.inject.injectAt;

import dev.unimute.inject.TypeAssignability;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 处理器返回值落到落点类型上的那一段转换：把「处理器声明的返回类型」按 JVM 规则变成「落点要求的类型」。
 *
 * <p>为什么这件事必须由我们做：{@code @Redirect} 把一次调用原地换成处理器调用，栈上形状必须和原来一样。
 * 处理器声明返回 {@code int}、被替换的调用却返回 {@code long} 时，JVM 不会替我们补 {@code I2L}——
 * 校验器在同一条指令上看到 {@code long} 位置压着一个 {@code int}，判的是坏字节码；如果那一段恰好没被走到，
 * 就一直是「编译过、加载不报错、跑一半才炸」。所以宽度差必须在写字节时补成指令，或者带码拒绝，
 * 不许原样留着。
 *
 * <p>生成的指令按 JVM 的转换规则分四族，<b>判据一条都不合并</b>：
 *
 * <ul>
 *   <li><b>同型</b>：不插任何指令（连 {@code CHECKCAST} 都不插——多余指令会让反编译出来的证据变脏）；</li>
 *   <li><b>基本类型宽度</b>：{@code int}/{@code byte}/{@code char}/{@code short}/{@code boolean} 在栈上都是
 *       {@code int}，互相之间不插指令；{@code I2L}、{@code L2I}、{@code F2D} 等按两端排序查表，
 *       查不到（含 {@code void} 一侧）就拒绝；</li>
 *   <li><b>引用类型</b>：{@code Object} 一侧不查表（任何引用都能赋给 {@code Object}，是 JVM 层事实）；
 *       处理器声明宽（目标类型是它的子类型）要补 {@code CHECKCAST}，宽度由类型层级查询回答，
 *       {@code UNKNOWN} 归加载器自己的问题、{@code NO} 归模组；</li>
 *   <li><b>装箱 / 拆箱</b>：{@code I} ⇄ {@code Ljava/lang/Integer;} 这类精确的包装对，
 *       插 {@code Integer.valueOf} / {@code Integer.intValue}；拆箱前按包装类补 {@code CHECKCAST}。</li>
 * </ul>
 *
 * <p>引用方向的宽松转换仍以 {@code @Coerce} 为前提（上游语义）：没标 {@code @Coerce} 而声明了一个比目标宽的
 * 返回类型，是模组写错了签名，不能由我们替它放行。基本类型的宽度转换不受这条限制——它不改变引用身份、
 * 不产生新的异常点，是纯粹的栈上值改写。
 */
public final class ReturnConversion {

    /** 一步转换，方向与 {@link MethodVisitor} 的调用一一对应。 */
    public sealed interface Step permits Primitive, Cast, Invoke {

        /** 把这一步写进方法体。 */
        void emit(MethodVisitor visitor);

        /** 记录表与用例里可读的文本（例如 {@code I2L}、{@code CHECKCAST bench/Ticker}）。 */
        String describe();
    }

    /** 基本类型之间的宽度转换：一条 {@code visitInsn}。 */
    public record Primitive(int opcode, String mnemonic) implements Step {

        @Override
        public void emit(MethodVisitor visitor) {
            visitor.visitInsn(opcode);
        }

        @Override
        public String describe() {
            return mnemonic;
        }
    }

    /** 引用类型的窄化：{@code CHECKCAST} 到落点类型。 */
    public record Cast(String internalName) implements Step {

        @Override
        public void emit(MethodVisitor visitor) {
            visitor.visitTypeInsn(Opcodes.CHECKCAST, internalName);
        }

        @Override
        public String describe() {
            return "CHECKCAST " + internalName;
        }
    }

    /** 装箱 / 拆箱：对包装类的一次静态或实例调用。 */
    public record Invoke(int opcode, String owner, String name, String descriptor) implements Step {

        @Override
        public void emit(MethodVisitor visitor) {
            visitor.visitMethodInsn(opcode, owner, name, descriptor, false);
        }

        @Override
        public String describe() {
            return (opcode == Opcodes.INVOKESTATIC ? "INVOKESTATIC " : "INVOKEVIRTUAL ")
                    + owner + "." + name + descriptor;
        }
    }

    private static final ReturnConversion NONE = new ReturnConversion(List.of());

    private final List<Step> steps;

    private ReturnConversion(List<Step> steps) {
        this.steps = List.copyOf(steps);
    }

    /** 不需要任何指令的转换（同型、int 族互换、引用赋给 {@code Object}）。 */
    public static ReturnConversion none() {
        return NONE;
    }

    /** 这条转换要写的指令，按执行顺序。 */
    public List<Step> steps() {
        return steps;
    }

    /** 这条转换要不要写指令。 */
    public boolean isEmpty() {
        return steps.isEmpty();
    }

    /** 把整段转换写进方法体；调用点必须已经把处理器的返回值压在栈顶。 */
    public void emit(MethodVisitor visitor) {
        for (Step step : steps) {
            step.emit(visitor);
        }
    }

    /** 一段转换的可读文本，例如 {@code [I2L]}；空转换是 {@code []}。 */
    public String describe() {
        List<String> parts = new ArrayList<>(steps.size());
        for (Step step : steps) {
            parts.add(step.describe());
        }
        return parts.toString();
    }

    /**
     * 判决：从 {@code declared}（处理器声明的返回类型）到 {@code expected}（落点要求的类型）该怎么转。
     *
     * @param subject       写进拒绝理由的主语（处理器名 + 描述符），用例与记录表里能直接对上人
     * @param declared      处理器声明的返回类型
     * @param expected      落点要求的类型
     * @param returnCoerced 处理器方法上有没有 {@code @Coerce}（只影响引用方向的宽松转换）
     * @param types         类型层级查询端口；没有数据时传 {@link TypeAssignability#NONE}
     * @param modDefectCode 确知不可赋值时用的码（各变换器自己的模组缺陷码）
     */
    public static Outcome between(
            String subject,
            Type declared,
            Type expected,
            boolean returnCoerced,
            TypeAssignability types,
            TransformRejectionCode modDefectCode) {
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(declared, "declared");
        Objects.requireNonNull(expected, "expected");
        Objects.requireNonNull(types, "types");
        if (declared.equals(expected)) {
            return Outcome.accepted(NONE);
        }
        if (declared.getSort() == Type.VOID || expected.getSort() == Type.VOID) {
            return Outcome.refused(modDefectCode, subject + " 的返回类型 " + declared.getDescriptor()
                    + " 与落点要求的 " + expected.getDescriptor() + "，其中一侧是 void："
                    + "返回值与「没有返回值」之间没有可写的转换指令");
        }
        if (isPrimitive(declared) && isPrimitive(expected)) {
            return primitives(subject, declared, expected, modDefectCode);
        }
        if (isPrimitive(declared)) {
            return boxed(subject, declared, expected, returnCoerced, types, modDefectCode);
        }
        if (isPrimitive(expected)) {
            return unboxed(subject, declared, expected, returnCoerced);
        }
        return references(subject, declared, expected, returnCoerced, types, modDefectCode);
    }

    private static Outcome primitives(
            String subject, Type declared, Type expected, TransformRejectionCode modDefectCode) {
        if (isIntFamily(declared) && isIntFamily(expected)) {
            // JVM 里 Z/B/C/S 就是 int：栈上一个 int 既可以是 byte 也可以是 boolean，不需要指令。
            return Outcome.accepted(NONE);
        }
        Step step = primitiveStep(declared, expected);
        if (step == null) {
            return Outcome.refused(TransformRejectionCode.HANDLER_COERCION_UNSUPPORTED,
                    subject + " 的返回类型 " + declared.getDescriptor() + " 到落点要的 "
                            + expected.getDescriptor() + " 之间没有加载器支持的宽度转换："
                            + "这是加载器的能力缺口，不是模组写错");
        }
        return Outcome.accepted(new ReturnConversion(List.of(step)));
    }

    /** 基本类型宽度转换表：只收录两端都是数值类型的组合，查不到就是 {@code null}。 */
    private static Step primitiveStep(Type declared, Type expected) {
        int to = normalize(expected.getSort());
        if (to < 0) {
            return null;
        }
        return switch (normalize(declared.getSort())) {
            case Type.INT -> switch (to) {
                case Type.LONG -> new Primitive(Opcodes.I2L, "I2L");
                case Type.FLOAT -> new Primitive(Opcodes.I2F, "I2F");
                case Type.DOUBLE -> new Primitive(Opcodes.I2D, "I2D");
                default -> null;
            };
            case Type.LONG -> switch (to) {
                case Type.INT -> new Primitive(Opcodes.L2I, "L2I");
                case Type.FLOAT -> new Primitive(Opcodes.L2F, "L2F");
                case Type.DOUBLE -> new Primitive(Opcodes.L2D, "L2D");
                default -> null;
            };
            case Type.FLOAT -> switch (to) {
                case Type.INT -> new Primitive(Opcodes.F2I, "F2I");
                case Type.LONG -> new Primitive(Opcodes.F2L, "F2L");
                case Type.DOUBLE -> new Primitive(Opcodes.F2D, "F2D");
                default -> null;
            };
            case Type.DOUBLE -> switch (to) {
                case Type.INT -> new Primitive(Opcodes.D2I, "D2I");
                case Type.LONG -> new Primitive(Opcodes.D2L, "D2L");
                case Type.FLOAT -> new Primitive(Opcodes.D2F, "D2F");
                default -> null;
            };
            default -> null;
        };
    }

    /** 装箱：基本类型 → 包装类（或 {@code Object}）。 */
    private static Outcome boxed(
            String subject,
            Type declared,
            Type expected,
            boolean returnCoerced,
            TypeAssignability types,
            TransformRejectionCode modDefectCode) {
        String wrapper = wrapperOf(declared);
        if (wrapper == null) {
            return Outcome.refused(TransformRejectionCode.HANDLER_COERCION_UNSUPPORTED,
                    subject + " 声明返回 " + declared.getDescriptor() + "，落点要 " + expected.getDescriptor()
                            + "：没有从 " + declared.getDescriptor() + " 到包装类的装箱转换");
        }
        Type boxed = Type.getObjectType(wrapper);
        // 装箱之后剩下的那一段就是一次普通的引用转换，交给同一条判据，不在这里复写一遍宽度规则。
        Outcome tail = between(subject, boxed, expected, returnCoerced, types, modDefectCode);
        if (!tail.accepted()) {
            return tail;
        }
        List<Step> steps = new ArrayList<>();
        steps.add(new Invoke(Opcodes.INVOKESTATIC, wrapper, "valueOf",
                "(" + declared.getDescriptor() + ")L" + wrapper + ";"));
        steps.addAll(tail.conversion().steps());
        return Outcome.accepted(new ReturnConversion(steps));
    }

    /** 拆箱：包装类（或 {@code Object}）→ 基本类型。 */
    private static Outcome unboxed(
            String subject, Type declared, Type expected, boolean returnCoerced) {
        String wrapper = wrapperOf(expected);
        if (wrapper == null) {
            return Outcome.refused(TransformRejectionCode.HANDLER_COERCION_UNSUPPORTED,
                    subject + " 声明返回 " + declared.getDescriptor() + "，落点要 " + expected.getDescriptor()
                            + "：这个基本类型没有包装类，拆箱在这里没有对应物");
        }
        Type wrapperType = Type.getObjectType(wrapper);
        boolean exact = wrapperType.equals(declared);
        if (!exact && !"Ljava/lang/Object;".equals(declared.getDescriptor())) {
            return Outcome.refused(TransformRejectionCode.HANDLER_COERCION_UNSUPPORTED,
                    subject + " 声明返回 " + declared.getDescriptor() + "，落点要 " + expected.getDescriptor()
                            + "：拆箱只认得精确的包装类 " + wrapper + "（或 Object），"
                            + "其余引用类型要先强转，而强转在这里没有可判定的宽度");
        }
        if (!exact && !returnCoerced) {
            return Outcome.refused(TransformRejectionCode.HANDLER_COERCION_UNSUPPORTED,
                    subject + " 声明返回 " + declared.getDescriptor() + "，落点要 " + expected.getDescriptor()
                            + "：从 Object 拆箱要先强转到 " + wrapper + "，上游要求方法上标 @Coerce");
        }
        List<Step> steps = new ArrayList<>();
        if (!exact) {
            steps.add(new Cast(wrapper));
        }
        steps.add(new Invoke(Opcodes.INVOKEVIRTUAL, wrapper, unboxName(expected), "()" + expected.getDescriptor()));
        return Outcome.accepted(new ReturnConversion(steps));
    }

    /** 引用类型之间：{@code Object} 一侧免查表，其余由类型层级回答方向。 */
    private static Outcome references(
            String subject,
            Type declared,
            Type expected,
            boolean returnCoerced,
            TypeAssignability types,
            TransformRejectionCode modDefectCode) {
        if (!returnCoerced) {
            return Outcome.refused(modDefectCode, subject + " 声明返回 " + declared.getDescriptor()
                    + "，落点要 " + expected.getDescriptor()
                    + "：上游这里要求方法上标 @Coerce，否则算签名错误");
        }
        if ("Ljava/lang/Object;".equals(expected.getDescriptor())) {
            // 凡引用类型都能赋给 Object：这是 JVM 层事实，不查表也不插指令。
            return Outcome.accepted(NONE);
        }
        ReturnConversion narrow = narrowTo(declared, expected, types);
        if (narrow != null) {
            return Outcome.accepted(narrow);
        }
        TypeAssignability.Answer forward = types.assignable(
                declared.getInternalName(), expected.getInternalName());
        if (forward == TypeAssignability.Answer.YES) {
            // 处理器声明的是目标的子类型：JVM 直接接受，不插多余指令。
            return Outcome.accepted(NONE);
        }
        if (forward == TypeAssignability.Answer.NO) {
            return Outcome.refused(modDefectCode, subject + " 声明返回 " + declared.getDescriptor()
                    + "，落点要 " + expected.getDescriptor()
                    + "：两者之间没有可赋值的方向，上游在同一个位置也会判签名错误");
        }
        return Outcome.refused(TransformRejectionCode.HANDLER_COERCION_UNSUPPORTED,
                subject + " 声明返回 " + declared.getDescriptor() + "，落点要 " + expected.getDescriptor()
                        + "：这个方向上能不能赋值加载器查不到（索引里没有这两端的层级）："
                        + "这是加载器的缺口，不是模组写错");
    }

    /**
     * 「宽返回窄落点」这一方向的强转，返回 {@code null} 表示这个方向判不出来（调用方按自己的口径拒绝）。
     */
    private static ReturnConversion narrowTo(Type declared, Type expected, TypeAssignability types) {
        if (!types.suppliable(expected.getInternalName())) {
            // 目标类型运行期拿不出字节：补这条 CHECKCAST 就是把一个解析不到的引用写进宿主方法
            // （真机 NoClassDefFoundError: class_3611）。返回 null 让调用方按「加载器自己的问题」拒绝这一条。
            return null;
        }
        if (!"Ljava/lang/Object;".equals(declared.getDescriptor())) {
            TypeAssignability.Answer backward =
                    types.assignable(expected.getInternalName(), declared.getInternalName());
            if (backward == TypeAssignability.Answer.UNKNOWN) {
                return null;
            }
            if (backward == TypeAssignability.Answer.NO) {
                return null;
            }
        }
        return new ReturnConversion(List.of(new Cast(expected.getInternalName())));
    }

    private static boolean isPrimitive(Type type) {
        return type.getSort() >= Type.BOOLEAN && type.getSort() <= Type.DOUBLE;
    }

    private static boolean isIntFamily(Type type) {
        return switch (type.getSort()) {
            case Type.BOOLEAN, Type.BYTE, Type.CHAR, Type.SHORT, Type.INT -> true;
            default -> false;
        };
    }

    /** 把基本类型归一到 JVM 栈上的四种宽度；{@code void} 与引用返回 {@code -1}。 */
    private static int normalize(int sort) {
        return switch (sort) {
            case Type.BOOLEAN, Type.BYTE, Type.CHAR, Type.SHORT, Type.INT -> Type.INT;
            case Type.LONG, Type.FLOAT, Type.DOUBLE -> sort;
            default -> -1;
        };
    }

    private static String wrapperOf(Type primitive) {
        return switch (primitive.getSort()) {
            case Type.BOOLEAN -> "java/lang/Boolean";
            case Type.BYTE -> "java/lang/Byte";
            case Type.CHAR -> "java/lang/Character";
            case Type.SHORT -> "java/lang/Short";
            case Type.INT -> "java/lang/Integer";
            case Type.LONG -> "java/lang/Long";
            case Type.FLOAT -> "java/lang/Float";
            case Type.DOUBLE -> "java/lang/Double";
            default -> null;
        };
    }

    private static String unboxName(Type primitive) {
        return switch (primitive.getSort()) {
            case Type.BOOLEAN -> "booleanValue";
            case Type.BYTE -> "byteValue";
            case Type.CHAR -> "charValue";
            case Type.SHORT -> "shortValue";
            case Type.INT -> "intValue";
            case Type.LONG -> "longValue";
            case Type.FLOAT -> "floatValue";
            case Type.DOUBLE -> "doubleValue";
            default -> throw new IllegalStateException("没有包装类的基本类型 " + primitive);
        };
    }

    /**
     * 一次判决的结果：放行时带要写的指令，拒绝时带码与理由。两者必居其一，不会两边都空/都填。
     */
    public record Outcome(ReturnConversion conversion, TransformRejectionCode code, String refusal) {

        static Outcome accepted(ReturnConversion conversion) {
            return new Outcome(conversion, null, null);
        }

        static Outcome refused(TransformRejectionCode code, String reason) {
            return new Outcome(null, code, reason);
        }

        /** 放行了吗。 */
        public boolean accepted() {
            return refusal == null;
        }
    }
}
