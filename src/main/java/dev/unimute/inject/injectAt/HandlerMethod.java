package dev.unimute.inject.injectAt;

import java.util.Set;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * 一个处理器方法在 Mixin 类字节码里的事实：所属类、名称、描述符、访问标志。
 *
 * <p>字段取自字节码而不是调用方声称的计划文本：计划里的 {@code handler} 只是 {@code name+descriptor}，
 * 它是否真的存在、是不是 {@code static}、对宿主类可不可见，都只能从 Mixin 类自身读出来。
 *
 * @param owner             处理器所属类（内部名，取自 Mixin 类自己的字节码）
 * @param name              方法名
 * @param descriptor        方法描述符
 * @param access            方法访问标志
 * @param ownerIsInterface  所属类是不是接口（决定 {@code INVOKESTATIC} 的 {@code itf} 标志）
 * @param coerced           标了 {@code @Coerce} 的形参下标（0 起）：这些位置允许声明一个与目标形参不同的类型，
 *                          发调用前按声明类型做一次 {@code CHECKCAST}。上游 {@code CallbackInjector#checkDescriptor}
 *                          就是这么判的：位置相同即过，不同则必须带 {@code @Coerce}，且 {@code canCoerce} 肯才行
 * @param returnCoerced     方法本身标了 {@code @Coerce}：返回值允许声明成目标类型的<b>父类型</b>
 *                          （例如目标要 {@code Flag}、处理器返回 {@code Object}），发调用后按目标类型补一次
 *                          {@code CHECKCAST}。上游 {@code Injector#validateParams} 用
 *                          {@code checkCoerce(-1, …)} 读这一位，{@code RedirectInjector} 据它决定是否
 *                          在 {@code :407} 处插 {@code CHECKCAST}
 */
public record HandlerMethod(String owner, String name, String descriptor, int access, boolean ownerIsInterface,
        Set<Integer> coerced, boolean returnCoerced) {

    /** 没有 {@code @Coerce} 形参的处理器：绝大多数处理器都是这一形态。 */
    public HandlerMethod(
            String owner, String name, String descriptor, int access, boolean ownerIsInterface) {
        this(owner, name, descriptor, access, ownerIsInterface, Set.of(), false);
    }

    /** 只有形参标了 {@code @Coerce}、方法本身没标的处理器。 */
    public HandlerMethod(String owner, String name, String descriptor, int access, boolean ownerIsInterface,
            Set<Integer> coerced) {
        this(owner, name, descriptor, access, ownerIsInterface, coerced, false);
    }

    public HandlerMethod {
        if (owner == null || owner.isBlank()) {
            throw new IllegalArgumentException("handlerMethod.owner 不得为空");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("handlerMethod.name 不得为空");
        }
        if (descriptor == null || descriptor.isBlank()) {
            throw new IllegalArgumentException("handlerMethod.descriptor 不得为空");
        }
        coerced = coerced == null ? Set.of() : Set.copyOf(coerced);
    }

    /** 第 {@code index} 个形参有没有 {@code @Coerce}。 */
    public boolean isCoerced(int index) {
        return coerced.contains(index);
    }

    /** 处理器的返回类型。 */
    public Type returnType() {
        return Type.getReturnType(descriptor);
    }

    /**
     * 返回值这一位：上游 {@code Injector#validateParams} 里那一行 {@code checkCoerce(-1, ...)}，
     * 落到我们这里是一次真正的字节码改写——差别见 {@link ReturnConversion}。
     *
     * <p>此前这里只认三种形态（同型 / {@code IBSCZ -> I} / {@code @Coerce} 宽返回补
     * {@code CHECKCAST}），其余一律拒绝。那样一来，一个声明返回 {@code int}、被替换的调用却返回
     * {@code long} 的处理器会被整条拒掉——我们丢的是模组的功能；而一旦某个入口漏过这条判据，
     * 留下来的是缺 {@code I2L} 的坏字节码，跑一半才炸。两头的病根是同一个：宽度差没有对应的指令。
     *
     * <p>现在判决交给 {@link ReturnConversion#between}：宽度差补 {@code I2L}/{@code L2I} 一类，
     * 引用窄化补 {@code CHECKCAST}，装箱拆箱补 {@code valueOf}/xxxValue；判不出方向的才带码拒绝，
     * 且「我们的债」与「模组写错」各用各的码。
     *
     * @param expected     调用点要求的返回类型
     * @param types        类型层级查询端口；没有数据时传 {@link dev.unimute.inject.TypeAssignability#NONE}
     * @param modDefectCode 确知不可赋值时用的码（各变换器自己的模组缺陷码）
     */
    public ReturnCoercion returnCoercion(
            Type expected, dev.unimute.inject.TypeAssignability types, TransformRejectionCode modDefectCode) {
        ReturnConversion.Outcome outcome = ReturnConversion.between(
                "处理器 " + name + descriptor, returnType(), expected, returnCoerced, types, modDefectCode);
        return outcome.accepted()
                ? ReturnCoercion.accepted(outcome.conversion())
                : ReturnCoercion.refused(outcome.code(), outcome.refusal());
    }

    /**
     * 返回值这一位的判决：放行时给要写的转换（{@link ReturnConversion#none()} 表示不用写指令），
     * 拒绝时给码与理由。
     */
    public record ReturnCoercion(ReturnConversion conversion, TransformRejectionCode code, String refusal) {

        static ReturnCoercion accepted(ReturnConversion conversion) {
            return new ReturnCoercion(conversion, null, null);
        }

        static ReturnCoercion refused(TransformRejectionCode code, String reason) {
            return new ReturnCoercion(ReturnConversion.none(), code, reason);
        }

        /** 放行了吗。 */
        public boolean accepted() {
            return refusal == null;
        }
    }

    /** 处理器的形参类型表。 */
    public Type[] argumentTypes() {
        return Type.getArgumentTypes(descriptor);
    }

    public boolean isStatic() {
        return (access & Opcodes.ACC_STATIC) != 0;
    }

    /**
     * 处理器能不能被宿主类直接调用。private 一律不行；包可见 / protected 只在同一个包里才行。
     *
     * <p>已经合入宿主的实例处理器（{@code owner} 就是宿主）不受这条限制：它在合入后就是宿主的私有成员，
     * 同类的 {@code INVOKESPECIAL} 天然可见。
     *
     * <p>这道核对的作用是让 {@code IllegalAccessError} 在变换期就变成带码的拒绝，而不是等运行期才炸。
     */
    public boolean isAccessibleFrom(String hostClass) {
        if ((access & Opcodes.ACC_PUBLIC) != 0) {
            return true;
        }
        if ((access & Opcodes.ACC_PRIVATE) != 0) {
            return false;
        }
        return packageOf(owner).equals(packageOf(hostClass));
    }

    /**
     * 把处理器调用写进目标方法。
     *
     * <p>静态处理器走 {@code INVOKESTATIC}；实例处理器走 {@code ALOAD 0} + {@link #emitInstanceCallInsn}——
     * 前提是它已经被合入宿主（{@code owner} 就是宿主本身），调用方在调用本方法前必须核对这一点。
     * 两种形态都不改变参数栈形状，只有实例形态多压一次 {@code this}，所以调用方要相应抬高 {@code max_stack}。
     */
    public void emitInvocation(MethodVisitor visitor) {
        if (!isStatic()) {
            visitor.visitVarInsn(Opcodes.ALOAD, 0);
            emitInstanceCallInsn(visitor);
            return;
        }
        visitor.visitMethodInsn(Opcodes.INVOKESTATIC, owner, name, descriptor, ownerIsInterface);
    }

    /**
     * 写一条「已合入宿主的实例处理器」调用指令；调用前 {@code this} 与全部实参必须已在栈上就位。
     *
     * <p>宿主是类时走 {@code INVOKESPECIAL} + {@code Methodref}（itf=false）。宿主是接口时（例如
     * Fabric {@code RecipeMixin} 合入原版 {@code Recipe} 接口），符号引用必须是 {@code InterfaceMethodref}
     * （itf=true）：接口的 {@code private} 实例方法按 JVMS 用 {@code INVOKESPECIAL}（itf=true）调用，
     * 接口的 {@code default}/{@code public} 实例方法用 {@code INVOKEINTERFACE}（itf=true）调用。
     *
     * <p>此前写死 {@code INVOKESPECIAL} + {@code false} 会在接口宿主上写出「Methodref 指向接口」，
     * 先被 {@code WrittenBytecodeVerification.selfCallFamilyMismatch} 以 {@code WRITTEN_BYTECODE_INVALID}
     * 拒掉（实证：iris 与 appleskin 加载 fabric-api 的 {@code RecipeMixin#captureStack} 时同死于此），
     * 即便绕过校验，JVM 真执行也会抛 {@code IncompatibleClassChangeError}。
     */
    public void emitInstanceCallInsn(MethodVisitor visitor) {
        if (!ownerIsInterface) {
            visitor.visitMethodInsn(Opcodes.INVOKESPECIAL, owner, name, descriptor, false);
            return;
        }
        boolean privateMethod = (access & Opcodes.ACC_PRIVATE) != 0;
        visitor.visitMethodInsn(privateMethod ? Opcodes.INVOKESPECIAL : Opcodes.INVOKEINTERFACE,
                owner, name, descriptor, true);
    }

    /** 调用这个处理器要不要先在栈上放一个 {@code this}。 */
    public boolean needsReceiver() {
        return !isStatic();
    }

    private static String packageOf(String className) {
        String normalized = className.replace('.', '/');
        int slash = normalized.lastIndexOf('/');
        return slash < 0 ? "" : normalized.substring(0, slash);
    }
}
