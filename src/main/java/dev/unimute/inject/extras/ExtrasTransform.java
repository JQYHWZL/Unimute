package dev.unimute.inject.extras;

import dev.unimute.inject.LedgerCodes;
import dev.unimute.inject.injectAt.HandlerMethod;
import java.util.List;
import java.util.Map;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * 把一条 MixinExtras 注入真的写进字节码。
 *
 * <p>语义按上游源码与 wiki 逐条对齐（依据抄在手边的原文，不凭记忆）：两族共用同一段「栈顶那个值过一遍
 * 处理器」的指令序列，区别只在落点——
 *
 * <ul>
 *   <li>{@code @ModifyExpressionValue}：落点指令<b>之后</b>，栈顶是它产出的值
 *       （上游 {@code ModifyExpressionValueInjector#injectValueModifier}）。</li>
 *   <li>{@code @ModifyReturnValue}：{@code *RETURN} <b>之前</b>，栈顶是返回值
 *       （上游 {@code ModifyReturnValueInjector#injectReturnValueModifier}）。</li>
 *   <li>{@code @WrapOperation}：落点指令被<b>替换</b>成「建 {@code Operation} → 调处理器」
 *       （上游 {@code WrapOperationInjector#wrapOperation} + {@code OperationUtils#makeOperation}）。</li>
 * </ul>
 *
 * <p>栈形状照抄上游：实例处理器先压 {@code ALOAD 0}，再把值换到它后面（宽值 {@code DUP_X2}+{@code POP}、
 * 窄值 {@code SWAP}），处理器多写的形参按从左到右的顺序吃掉目标方法的形参。
 *
 * <p>本类不判断计数要求、不写记录表——那是 {@link ExtrasStage} 的事；这里只回答「这段字节写成了没有」。
 */
final class ExtrasTransform {

    /** 一次改写的结果：要么落了 N 处，要么带码拒绝。 */
    sealed interface Outcome permits Applied, Refused {

        default boolean applied() {
            return this instanceof Applied;
        }
    }

    /** 落成的处数（逐条指令，不是逐条声明）。 */
    record Applied(int sites, String siteText) implements Outcome {

        public Applied {
            if (sites <= 0) {
                throw new IllegalArgumentException("applied.sites 必须是正的：没有落点就不算落地");
            }
        }
    }

    /** 写不成的原因。 */
    record Refused(String code, String reason) implements Outcome {

        public Refused {
            if (code == null || code.isBlank()) {
                throw new IllegalArgumentException("extras.refused.code 不得为空");
            }
        }
    }

    private ExtrasTransform() {
    }

    /**
     * 对一条计划命中的指令逐个改写。
     *
     * @param classNode    目标类（就地改写；调用方负责写回）
     * @param method       目标方法
     * @param landings     落点指令序号，升序；本方法按<b>倒序</b>写，前一条的插入不会挪动后一条的序号
     * @param plan         计划
     * @param handler      处理器在 Mixin 类里的事实（成员、静态性、可见性）
     * @param hostInternal 目标类内部名
     * @param classTable   类表：判 {@code Operation} 与参数个数核对助手在不在
     */
    static Outcome apply(ClassNode classNode, MethodNode method, List<Integer> landings, ExtrasPlan plan,
            HandlerMethod handler, String hostInternal, Map<String, byte[]> classTable,
            java.util.function.Consumer<byte[]> carrier) {
        Refused usable = usableHandler(plan, handler, method, hostInternal);
        if (usable != null) {
            return usable;
        }
        return switch (plan.kind()) {
            case MODIFY_EXPRESSION_VALUE -> modifyExpressionValue(method, landings, plan, handler);
            case MODIFY_RETURN_VALUE -> modifyReturnValue(method, landings, plan, handler);
            case WRAP_OPERATION -> wrapOperation(classNode, method, landings, plan, handler, classTable);
            case WRAP_WITH_CONDITION, WRAP_WITH_CONDITION_V2 ->
                    wrapWithCondition(method, landings, plan, handler);
            case MODIFY_RECEIVER -> modifyReceiver(method, landings, plan, handler);
            case MODIFY_ARGS -> modifyArgs(method, landings, plan, handler, classNode, classTable, carrier);
            case WRAP_METHOD -> wrapMethod(classNode, method, plan, handler, classTable);
            default -> new Refused(LedgerCodes.KIND_UNSUPPORTED,
                    plan.kind().annotationName() + " 的字节码改写加载器还没实现（解析、定位、计数已就位）："
                            + "这是加载器没做到，不是模组写错了");
        };
    }

    /**
     * 处理器能不能被这次改写直接用：成员在不在、静态性对不对、对宿主可不可见。
     *
     * <p>不核对就写调用的代价是运行期 {@code NoSuchMethodError} / {@code IllegalAccessError}，
     * 而栈顶看起来像模组写错了。
     */
    private static Refused usableHandler(ExtrasPlan plan, HandlerMethod handler, MethodNode method,
            String hostInternal) {
        String name = plan.kind().annotationName() + " 的处理器 " + handler.owner() + "#" + handler.name()
                + handler.descriptor();
        if (!handler.isStatic()) {
            if (!handler.owner().equals(hostInternal)) {
                return new Refused(LedgerCodes.HANDLER_NOT_STATIC, name + " 是实例方法，而它还没有被合入目标类 "
                        + hostInternal.replace('/', '.') + "：加载器不给未合入的实例处理器凭空的接收者");
            }
            if ((method.access & Opcodes.ACC_STATIC) != 0) {
                return new Refused(LedgerCodes.INSTANCE_HANDLER_IN_STATIC_TARGET,
                        name + " 是实例方法，而目标方法 " + method.name + method.desc + " 是静态的：没有 this 可传");
            }
            return null;
        }
        if (!handler.owner().equals(hostInternal) && !handler.isAccessibleFrom(hostInternal.replace('/', '.'))) {
            return new Refused(LedgerCodes.HANDLER_NOT_ACCESSIBLE,
                    name + " 对目标类 " + hostInternal.replace('/', '.') + " 不可见（private，或包可见且不同包）");
        }
        return null;
    }

    private static Outcome modifyExpressionValue(MethodNode method, List<Integer> landings, ExtrasPlan plan,
            HandlerMethod handler) {
        for (int position = landings.size() - 1; position >= 0; position--) {
            AbstractInsnNode landing = method.instructions.get(landings.get(position));
            Type valueType = valueTypeOf(landing);
            if (valueType == null) {
                return unsupportedLanding(plan, landing);
            }
            if (valueType == Type.VOID_TYPE) {
                return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                        "@ModifyExpressionValue 的落点指令 " + describe(landing) + " 不产出值，没有可改的表达式值");
            }
            Refused shape = checkValueShape(plan, handler, valueType, method);
            if (shape != null) {
                return shape;
            }
            int captured = handler.argumentTypes().length - 1;
            method.instructions.insert(landing, valueModifier(valueType, handler, method, captured));
        }
        return new Applied(landings.size(), sites(landings));
    }

    private static Outcome modifyReturnValue(MethodNode method, List<Integer> landings, ExtrasPlan plan,
            HandlerMethod handler) {
        Type valueType = Type.getReturnType(method.desc);
        if (valueType == Type.VOID_TYPE) {
            return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                    "@ModifyReturnValue 的目标方法 " + method.name + method.desc + " 返回 void：没有可改的返回值"
                            + "（上游对这一档直接判无效注入点）");
        }
        Refused shape = checkValueShape(plan, handler, valueType, method);
        if (shape != null) {
            return shape;
        }
        int captured = handler.argumentTypes().length - 1;
        for (int position = landings.size() - 1; position >= 0; position--) {
            method.instructions.insertBefore(method.instructions.get(landings.get(position)),
                    valueModifier(valueType, handler, method, captured));
        }
        return new Applied(landings.size(), sites(landings));
    }

    /**
     * 「栈顶的值过一遍处理器」那段指令。
     *
     * <p>顺序与上游逐条一致：实例处理器 → 先 {@code ALOAD 0}，再把值换到 {@code this} 之后；
     * 再按处理器多写的形参个数把目标方法的形参依次压上；最后发调用。
     */
    private static InsnList valueModifier(Type valueType, HandlerMethod handler, MethodNode method, int captured) {
        InsnList insns = new InsnList();
        if (!handler.isStatic()) {
            insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
            if (valueType.getSize() == 2) {
                insns.add(new InsnNode(Opcodes.DUP_X2));
                insns.add(new InsnNode(Opcodes.POP));
            } else {
                insns.add(new InsnNode(Opcodes.SWAP));
            }
        }
        pushCapturedTargetArgs(insns, method, captured);
        emitHandlerCall(insns, handler);
        return insns;
    }

    /**
     * 落点形态我们还没承载：这是<b>加载器</b>的缺口，不是模组写错。
     *
     * <p>为什么单独一个出口：{@code @At("NEW")}（语料 8 条）与 {@code invokedynamic} 的落点都是合法声明，
     * 而「有效实参 + 产出值」这个模型还没覆盖它们。以前这一档落
     * {@code HANDLER_SHAPE_UNSUPPORTED}（「处理器形状不对」）——那是把我们的缺口写成作者写错了，
     * 玩家会去找模组作者，而作者手里的声明是对的。
     */
    private static Refused unsupportedLanding(ExtrasPlan plan, AbstractInsnNode landing) {
        return new Refused(LedgerCodes.KIND_UNSUPPORTED,
                plan.kind().annotationName() + " 的落点 " + describe(landing)
                        + " 加载器还没承载这一形态（加载器的缺口，声明本身合法）："
                        + "同一方法里其余注入照常落地，这一条不写字节");
    }

    /**
     * {@code @WrapMethod}：整个方法体被包成 {@code Operation}。
     *
     * <p>依据上游 {@code WrapMethodInjector#checkSignature}：处理器形参 = <b>目标方法的形参 + {@code Operation}</b>
     * （末尾可选 sugar，加载器未承载），返回类型与目标方法相同；目标不能是构造器。
     *
     * <p>做法：原方法体改名为 {@code mixinextras$wrapped$<名>}（保留体与调用指令），
     * 原名位置生成一个新方法：建 {@code Operation}（隐式绑定接收者）→ 压形参 → 调处理器 → 返回它的值。
     * 处理器里 {@code original.call(...)} 就是调那个改名后的原方法。
     */
    private static Outcome wrapMethod(ClassNode classNode, MethodNode method, ExtrasPlan plan,
            HandlerMethod handler, Map<String, byte[]> classTable) {
        String name = method.name;
        if (name.startsWith("<")) {
            return new Refused(LedgerCodes.KIND_UNSUPPORTED,
                    "@WrapMethod 不接受构造器 / 静态初始化器 " + name
                            + "：上游对这一档是硬失败（它们没有可被包的返回值）");
        }
        if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) {
            return new Refused(LedgerCodes.KIND_UNSUPPORTED,
                    "@WrapMethod 的目标方法 " + plan.targetSelector() + " 没有方法体（abstract/native），没什么可包");
        }
        if (!classTable.containsKey(ExtrasKind.OPERATION_INTERNAL)) {
            return new Refused(LedgerCodes.MIXIN_EXTRAS_RUNTIME_TYPE_ABSENT,
                    "@WrapMethod 要把方法体包成 Operation，而运行期类型 " + ExtrasKind.OPERATION_INTERNAL
                            + " 还不在类表里（垫片缺席）：它必须由兼容垫片提供，"
                            + "否则写出去的字节会引用一个不存在的类");
        }
        Type[] targetArgs = Type.getArgumentTypes(method.desc);
        Type returnType = Type.getReturnType(method.desc);
        Refused shape = checkWrapMethodShape(plan, handler, targetArgs, returnType);
        if (shape != null) {
            return shape;
        }
        boolean instance = (method.access & Opcodes.ACC_STATIC) == 0;
        String bridgeName = uniqueBridgeName(classNode, handler.name());
        String wrappedName = "mixinextras$wrapped$" + name;
        classNode.methods.add(wrapMethodBridge(classNode, bridgeName, method, wrappedName, targetArgs, returnType,
                instance, classTable));

        int originalAccess = method.access;
        method.name = wrappedName;
        method.access = (originalAccess & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED | Opcodes.ACC_FINAL))
                | Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC;

        MethodNode wrapper = new MethodNode(Opcodes.ASM9, originalAccess, name, method.desc, method.signature,
                method.exceptions == null ? null : method.exceptions.toArray(new String[0]));
        InsnList body = wrapper.instructions;
        Type operationType = Type.getObjectType(ExtrasKind.OPERATION_INTERNAL);
        if (instance) {
            // 实例方法的 Operation 把接收者绑在自己身上（上游同一形态），所以先压 this。
            body.add(new VarInsnNode(Opcodes.ALOAD, 0));
        }
        body.add(new InvokeDynamicInsnNode("call",
                instance ? Type.getMethodDescriptor(operationType, Type.getObjectType(classNode.name))
                        : Type.getMethodDescriptor(operationType),
                LAMBDA_METAFACTORY,
                Type.getMethodType(Type.getType(Object.class), Type.getType(Object[].class)),
                new Handle(Opcodes.H_INVOKESTATIC, classNode.name, bridgeName,
                        Type.getMethodDescriptor(boxed(returnType), bridgeParamsOf(classNode, instance)), false),
                Type.getMethodType(boxed(returnType), Type.getType(Object[].class))));
        // Operation 先落槽，这样它不会夹在形参与处理器调用之间。
        int operationSlot = method.maxLocals;
        body.add(new VarInsnNode(Opcodes.ASTORE, operationSlot));
        if (!handler.isStatic()) {
            body.add(new VarInsnNode(Opcodes.ALOAD, 0));
        }
        int slot = instance ? 1 : 0;
        for (Type argument : targetArgs) {
            body.add(new VarInsnNode(argument.getOpcode(Opcodes.ILOAD), slot));
            slot += argument.getSize();
        }
        body.add(new VarInsnNode(Opcodes.ALOAD, operationSlot));
        emitHandlerCall(body, handler);
        body.add(returnType == Type.VOID_TYPE
                ? new InsnNode(Opcodes.RETURN)
                : new InsnNode(returnType.getOpcode(Opcodes.IRETURN)));
        classNode.methods.add(wrapper);
        return new Applied(1, "1 处：原方法体改名为 " + wrappedName + "，由处理器接管");
    }

    private static Refused checkWrapMethodShape(ExtrasPlan plan, HandlerMethod handler, Type[] targetArgs,
            Type returnType) {
        if (!handler.returnType().equals(returnType)) {
            return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                    "@WrapMethod 的处理器 " + handler.name() + handler.descriptor() + " 返回 "
                            + handler.returnType().getClassName() + "，而目标方法返回 "
                            + returnType.getClassName());
        }
        Type[] parameters = handler.argumentTypes();
        int needed = targetArgs.length + 1;
        if (parameters.length != needed) {
            return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                    "@WrapMethod 的处理器 " + handler.name() + handler.descriptor() + " 形参个数应该是 "
                            + needed + "（目标方法的 " + targetArgs.length
                            + " 个形参 + 一个 Operation），实际 " + parameters.length
                            + "；每一个多出来的形参在上游都是 sugar，加载器未承载");
        }
        for (int index = 0; index < targetArgs.length; index++) {
            if (!parameters[index].equals(targetArgs[index])) {
                return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                        "@WrapMethod 的处理器第 " + (index + 1) + " 个形参是 "
                                + parameters[index].getClassName() + "，而目标方法同位置是 "
                                + targetArgs[index].getClassName());
            }
        }
        if (!parameters[targetArgs.length].equals(Type.getObjectType(ExtrasKind.OPERATION_INTERNAL))) {
            return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                    "@WrapMethod 的处理器最后一个形参必须是 " + ExtrasKind.OPERATION_INTERNAL
                            + "，实际是 " + parameters[targetArgs.length].getClassName());
        }
        return null;
    }

    /** 桥方法：把 {@code Object[]} 拆成原方法的形参，调改名后的原方法。 */
    private static MethodNode wrapMethodBridge(ClassNode classNode, String bridgeName, MethodNode original,
            String wrappedName, Type[] targetArgs, Type returnType, boolean instance,
            Map<String, byte[]> classTable) {
        Type[] bridgeParams = bridgeParamsOf(classNode, instance);
        MethodNode bridge = new MethodNode(Opcodes.ASM9,
                Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, bridgeName,
                Type.getMethodDescriptor(boxed(returnType), bridgeParams), null, null);
        InsnList body = bridge.instructions;
        int arraySlot = instance ? 1 : 0;
        if (classTable.containsKey(ExtrasKind.OPERATION_RUNTIME_INTERNAL)) {
            body.add(new VarInsnNode(Opcodes.ALOAD, arraySlot));
            body.add(new IntInsnNode(Opcodes.BIPUSH, targetArgs.length));
            body.add(new LdcInsnNode(describeTypes(targetArgs)));
            body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ExtrasKind.OPERATION_RUNTIME_INTERNAL,
                    "checkArgumentCount", "([Ljava/lang/Object;ILjava/lang/String;)V", false));
        }
        if (instance) {
            body.add(new VarInsnNode(Opcodes.ALOAD, 0));
        }
        for (int index = 0; index < targetArgs.length; index++) {
            Type argType = targetArgs[index];
            body.add(new VarInsnNode(Opcodes.ALOAD, arraySlot));
            body.add(new InsnNode(Opcodes.DUP));
            body.add(new IntInsnNode(Opcodes.BIPUSH, index));
            body.add(new InsnNode(Opcodes.AALOAD));
            if (isPrimitive(argType)) {
                body.add(new TypeInsnNode(Opcodes.CHECKCAST, boxInternal(argType)));
                body.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, boxInternal(argType), unboxName(argType),
                        Type.getMethodDescriptor(argType), false));
            } else {
                body.add(new TypeInsnNode(Opcodes.CHECKCAST, argType.getInternalName()));
            }
            if (argType.getSize() == 2) {
                body.add(new InsnNode(Opcodes.DUP2_X1));
                body.add(new InsnNode(Opcodes.POP2));
            } else {
                body.add(new InsnNode(Opcodes.SWAP));
            }
        }
        popTrailingArray(body, targetArgs.length);
        body.add(new MethodInsnNode(instance ? Opcodes.INVOKESPECIAL : Opcodes.INVOKESTATIC, classNode.name,
                wrappedName, original.desc, false));
        if (returnType == Type.VOID_TYPE) {
            body.add(new InsnNode(Opcodes.ACONST_NULL));
            body.add(new TypeInsnNode(Opcodes.CHECKCAST, "java/lang/Void"));
        } else if (isPrimitive(returnType)) {
            body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, boxInternal(returnType), "valueOf",
                    Type.getMethodDescriptor(boxed(returnType), returnType), false));
        }
        body.add(new InsnNode(Opcodes.ARETURN));
        return bridge;
    }

    /** 整方法包装的桥形参：实例方法把接收者绑在第一位（上游的 bound param 同一形态）。 */
    private static Type[] bridgeParamsOf(ClassNode classNode, boolean instance) {
        if (!instance) {
            return new Type[] {Type.getType(Object[].class)};
        }
        return new Type[] {Type.getObjectType(classNode.name), Type.getType(Object[].class)};
    }

    private static String uniqueBridgeName(ClassNode classNode, String handlerName) {
        String base = "mixinextras$bridge$" + handlerName;
        String name = base;
        int suffix = 0;
        while (hasMethod(classNode, name)) {
            suffix++;
            name = base + "$" + suffix;
        }
        return name;
    }

    /** 上游 {@code @ModifyArgs} 处理器收的载体（本仓垫片，与上游同名同描述符）。 */
    private static final String ARGS_CARRIER = "org/spongepowered/asm/mixin/injection/invoke/arg/Args";

    /**
     * {@code @ModifyArgs}：把一次调用的整组实参交给处理器改，改完按原顺序压回去。
     *
     * <p>上游载体 {@code Args} 的构造器是 {@code protected}（子类可调），上游靠
     * {@code ArgsClassGenerator} 生成子类。加载器做同一件事：在目标类的包里生成一个
     * {@code <目标类>$MixinextrasArgs extends Args}，把实参数组交给它，处理器改完再逐格读回。
     *
     * <p>不改垫片本身：添一个公开工厂会拔高垫片面，而子类是纯字节，
     * 不依赖任何上游 API 的猜测。
     */
    private static Outcome modifyArgs(MethodNode method, List<Integer> landings, ExtrasPlan plan,
            HandlerMethod handler, ClassNode classNode, Map<String, byte[]> classTable,
            java.util.function.Consumer<byte[]> carrier) {
        Type[] parameters = handler.argumentTypes();
        if (!handler.returnType().equals(Type.VOID_TYPE) || parameters.length != 1
                || !parameters[0].equals(Type.getObjectType(ARGS_CARRIER))) {
            return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                    "@ModifyArgs 的处理器 " + handler.name() + handler.descriptor()
                            + " 不是上游要求的 void(" + ARGS_CARRIER + ")：上游只把整组实参交给"
                            + "这一种形状，别的形状不猜");
        }
        if (!classTable.containsKey(ARGS_CARRIER)) {
            return new Refused(LedgerCodes.MIXIN_EXTRAS_CARRIER_UNCONSTRUCTIBLE,
                    "@ModifyArgs 要交给处理器一个 " + ARGS_CARRIER
                            + "，而这个类不在类表里：它必须由垫片提供（加载器的债）");
        }
        String carrierInternal = classNode.name + "$MixinextrasArgs";
        for (int position = landings.size() - 1; position >= 0; position--) {
            AbstractInsnNode landing = method.instructions.get(landings.get(position));
            Type[] effectiveArgs = effectiveArgs(landing);
            if (effectiveArgs == null || !landingType(landing)) {
                return new Refused(LedgerCodes.AT_KIND_UNSUPPORTED,
                        "@ModifyArgs 的落点指令 " + describe(landing) + " 不是方法调用：没有整组实参可改");
            }
            InsnList insns = new InsnList();
            int[] slots = new int[effectiveArgs.length];
            int nextSlot = method.maxLocals;
            for (int index = 0; index < effectiveArgs.length; index++) {
                slots[index] = nextSlot;
                nextSlot += effectiveArgs[index].getSize();
            }
            int carrierSlot = nextSlot;
            method.maxLocals = nextSlot + 1;
            for (int index = effectiveArgs.length - 1; index >= 0; index--) {
                insns.add(new VarInsnNode(effectiveArgs[index].getOpcode(Opcodes.ISTORE), slots[index]));
            }
            insns.add(new TypeInsnNode(Opcodes.NEW, carrierInternal));
            insns.add(new InsnNode(Opcodes.DUP));
            pushObjectArray(insns, effectiveArgs, slots);
            insns.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, carrierInternal, "<init>",
                    "([Ljava/lang/Object;)V", false));
            insns.add(new VarInsnNode(Opcodes.ASTORE, carrierSlot));
            if (!handler.isStatic()) {
                insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
            }
            insns.add(new VarInsnNode(Opcodes.ALOAD, carrierSlot));
            emitHandlerCall(insns, handler);
            for (int index = 0; index < effectiveArgs.length; index++) {
                insns.add(new VarInsnNode(Opcodes.ALOAD, carrierSlot));
                insns.add(new IntInsnNode(Opcodes.BIPUSH, index));
                insns.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, ARGS_CARRIER, "get",
                        "(I)Ljava/lang/Object;", false));
                insns.add(unboxOrCast(effectiveArgs[index]));
            }
            method.instructions.insertBefore(landing, insns);
        }
        carrier.accept(carrierBytes(carrierInternal));
        return new Applied(landings.size(), sites(landings));
    }

    private static boolean landingType(AbstractInsnNode landing) {
        return landing instanceof MethodInsnNode;
    }

    /** 把存在局部槽里的实参装进一个 {@code Object[]}。 */
    private static void pushObjectArray(InsnList insns, Type[] types, int[] slots) {
        insns.add(new IntInsnNode(Opcodes.BIPUSH, types.length));
        insns.add(new TypeInsnNode(Opcodes.ANEWARRAY, "java/lang/Object"));
        for (int index = 0; index < types.length; index++) {
            insns.add(new InsnNode(Opcodes.DUP));
            insns.add(new IntInsnNode(Opcodes.BIPUSH, index));
            insns.add(new VarInsnNode(types[index].getOpcode(Opcodes.ILOAD), slots[index]));
            if (isPrimitive(types[index])) {
                insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, boxInternal(types[index]), "valueOf",
                        Type.getMethodDescriptor(boxed(types[index]), types[index]), false));
            }
            insns.add(new InsnNode(Opcodes.AASTORE));
        }
    }

    /**
     * {@code Args.get(int)} 读回来的是 {@code Object}：强转到原实参类型（基本类型先强转到包装类
     * 再拆箱）。少一步 {@code CHECKCAST} 会写出「在 {@code Object} 上调 {@code Integer.intValue}」的字节，
     * 校验器当场拒掉——宁可在写字节期发现。
     */
    private static InsnList unboxOrCast(Type type) {
        InsnList insns = new InsnList();
        if (!isPrimitive(type)) {
            insns.add(new TypeInsnNode(Opcodes.CHECKCAST, type.getInternalName()));
            return insns;
        }
        insns.add(new TypeInsnNode(Opcodes.CHECKCAST, boxInternal(type)));
        insns.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, boxInternal(type), unboxName(type),
                Type.getMethodDescriptor(type), false));
        return insns;
    }

    /** 生成 {@code <目标类>$MixinextrasArgs extends Args}：只有一个转发到 {@code protected} 构造器的构造器。 */
    private static byte[] carrierBytes(String internalName) {
        org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(
                org.objectweb.asm.ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SYNTHETIC,
                internalName, null, ARGS_CARRIER, null);
        org.objectweb.asm.MethodVisitor body = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>",
                "([Ljava/lang/Object;)V", null, null);
        body.visitCode();
        body.visitVarInsn(Opcodes.ALOAD, 0);
        body.visitVarInsn(Opcodes.ALOAD, 1);
        body.visitMethodInsn(Opcodes.INVOKESPECIAL, ARGS_CARRIER, "<init>", "([Ljava/lang/Object;)V", false);
        body.visitInsn(Opcodes.RETURN);
        body.visitMaxs(0, 0);
        body.visitEnd();
        // 上游 Args 是抽象类：set(int,Object) 与 setAll(Object...) 必须由子类实现，否则 AbstractMethodError。
        org.objectweb.asm.MethodVisitor set = writer.visitMethod(Opcodes.ACC_PUBLIC, "set",
                "(ILjava/lang/Object;)V", null, null);
        set.visitCode();
        set.visitVarInsn(Opcodes.ALOAD, 0);
        set.visitFieldInsn(Opcodes.GETFIELD, ARGS_CARRIER, "values", "[Ljava/lang/Object;");
        set.visitVarInsn(Opcodes.ILOAD, 1);
        set.visitVarInsn(Opcodes.ALOAD, 2);
        set.visitInsn(Opcodes.AASTORE);
        set.visitInsn(Opcodes.RETURN);
        set.visitMaxs(0, 0);
        set.visitEnd();
        org.objectweb.asm.MethodVisitor setAll = writer.visitMethod(Opcodes.ACC_PUBLIC, "setAll",
                "([Ljava/lang/Object;)V", null, null);
        setAll.visitCode();
        setAll.visitVarInsn(Opcodes.ALOAD, 1);
        setAll.visitInsn(Opcodes.ICONST_0);
        setAll.visitVarInsn(Opcodes.ALOAD, 0);
        setAll.visitFieldInsn(Opcodes.GETFIELD, ARGS_CARRIER, "values", "[Ljava/lang/Object;");
        setAll.visitInsn(Opcodes.ICONST_0);
        setAll.visitVarInsn(Opcodes.ALOAD, 0);
        setAll.visitFieldInsn(Opcodes.GETFIELD, ARGS_CARRIER, "values", "[Ljava/lang/Object;");
        setAll.visitInsn(Opcodes.ARRAYLENGTH);
        setAll.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/System", "arraycopy",
                "(Ljava/lang/Object;ILjava/lang/Object;II)V", false);
        setAll.visitInsn(Opcodes.RETURN);
        setAll.visitMaxs(0, 0);
        setAll.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * {@code @ModifyReceiver}：把一次调用的接收者换成处理器的返回值。
     *
     * <p>依据上游 {@code ModifyReceiverInjector#injectReceiverModifier}：只接受
     * {@code INVOKEVIRTUAL/INVOKESPECIAL/INVOKEINTERFACE/GETFIELD/PUTFIELD}（统统都带接收者）；
     * 处理器形参是被包指令的全部有效实参（接收者在最前），返回类型就是接收者类型。
     * 改完接收者之后，剩下的实参照原样压回去，原指令照常执行。
     */
    private static Outcome modifyReceiver(MethodNode method, List<Integer> landings, ExtrasPlan plan,
            HandlerMethod handler) {
        for (int position = landings.size() - 1; position >= 0; position--) {
            AbstractInsnNode landing = method.instructions.get(landings.get(position));
            int opcode = landing.getOpcode();
            boolean receiverBearing = opcode == Opcodes.INVOKEVIRTUAL || opcode == Opcodes.INVOKESPECIAL
                    || opcode == Opcodes.INVOKEINTERFACE || opcode == Opcodes.GETFIELD
                    || opcode == Opcodes.PUTFIELD;
            if (!receiverBearing) {
                return new Refused(LedgerCodes.AT_KIND_UNSUPPORTED,
                        "@ModifyReceiver 的落点指令 " + describe(landing) + " 没有接收者：上游只接受"
                                + " INVOKEVIRTUAL / INVOKESPECIAL / INVOKEINTERFACE / GETFIELD / PUTFIELD");
            }
            Type[] effectiveArgs = effectiveArgs(landing);
            if (effectiveArgs == null || effectiveArgs.length == 0) {
                return new Refused(LedgerCodes.KIND_UNSUPPORTED,
                        "@ModifyReceiver 的落点指令 " + describe(landing) + " 加载器还没承载（加载器的缺口）");
            }
            Refused shape = checkReceiverShape(plan, handler, effectiveArgs, method);
            if (shape != null) {
                return shape;
            }
            InsnList insns = new InsnList();
            int[] slots = new int[effectiveArgs.length];
            int nextSlot = method.maxLocals;
            for (int index = 0; index < effectiveArgs.length; index++) {
                slots[index] = nextSlot;
                nextSlot += effectiveArgs[index].getSize();
            }
            method.maxLocals = nextSlot;
            for (int index = effectiveArgs.length - 1; index >= 0; index--) {
                insns.add(new VarInsnNode(effectiveArgs[index].getOpcode(Opcodes.ISTORE), slots[index]));
            }
            if (!handler.isStatic()) {
                insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
            }
            for (int index = 0; index < effectiveArgs.length; index++) {
                insns.add(new VarInsnNode(effectiveArgs[index].getOpcode(Opcodes.ILOAD), slots[index]));
            }
            int captured = handler.argumentTypes().length - effectiveArgs.length;
            pushCapturedTargetArgs(insns, method, captured);
            emitHandlerCall(insns, handler);
            for (int index = 1; index < effectiveArgs.length; index++) {
                insns.add(new VarInsnNode(effectiveArgs[index].getOpcode(Opcodes.ILOAD), slots[index]));
            }
            method.instructions.insertBefore(landing, insns);
        }
        return new Applied(landings.size(), sites(landings));
    }

    /** {@code @ModifyReceiver} 的处理器：返回接收者类型，形参是全部有效实参（含接收者）。 */
    private static Refused checkReceiverShape(ExtrasPlan plan, HandlerMethod handler, Type[] effectiveArgs,
            MethodNode method) {
        if (!handler.returnType().equals(effectiveArgs[0])) {
            return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                    plan.kind().annotationName() + " 的处理器 " + handler.name() + handler.descriptor()
                            + " 返回 " + handler.returnType().getClassName() + "，而接收者是 "
                            + effectiveArgs[0].getClassName());
        }
        Type[] parameters = handler.argumentTypes();
        if (parameters.length < effectiveArgs.length) {
            return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                    plan.kind().annotationName() + " 的处理器 " + handler.name() + handler.descriptor() + " 只有 "
                            + parameters.length + " 个形参，而被包指令有 " + effectiveArgs.length + " 个有效实参");
        }
        for (int index = 0; index < effectiveArgs.length; index++) {
            if (!parameters[index].equals(effectiveArgs[index])) {
                return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                        plan.kind().annotationName() + " 的处理器第 " + (index + 1) + " 个形参是 "
                                + parameters[index].getClassName() + "，而被包指令这一格是 "
                                + effectiveArgs[index].getClassName());
            }
        }
        return captureProblem(plan, handler, parameters.length - effectiveArgs.length, method);
    }

    /**
     * {@code @WrapWithCondition} v1/v2：处理器返回 {@code false} 时<b>那条指令整条跳过</b>。
     *
     * <p>依据上游 {@code WrapWithConditionInjector#invokeHandler}：先把被包指令的有效实参存进局部槽，
     * 调处理器拿 {@code boolean}，{@code IFEQ} 跳到「跳过」分支；不跳过时把实参原样压回去再执行原指令。
     * 非 void 结果且被跳过时压一个默认值（上游 v1 允许这种形态，v2 只接受 void —— 两种在加载器都承载）。
     */
    private static Outcome wrapWithCondition(MethodNode method, List<Integer> landings, ExtrasPlan plan,
            HandlerMethod handler) {
        for (int position = landings.size() - 1; position >= 0; position--) {
            AbstractInsnNode landing = method.instructions.get(landings.get(position));
            Type[] effectiveArgs = effectiveArgs(landing);
            Type returnType = valueTypeOf(landing);
            if (effectiveArgs == null || returnType == null) {
                return new Refused(LedgerCodes.KIND_UNSUPPORTED,
                        plan.kind().annotationName() + " 的落点指令 " + describe(landing)
                                + " 加载器还没承载（加载器的缺口，同一方法里其余注入照常落地）");
            }
            Refused shape = checkConditionShape(plan, handler, effectiveArgs, method);
            if (shape != null) {
                return shape;
            }
            InsnList before = new InsnList();
            InsnList after = new InsnList();
            int[] slots = new int[effectiveArgs.length];
            int nextSlot = method.maxLocals;
            for (int index = 0; index < effectiveArgs.length; index++) {
                slots[index] = nextSlot;
                nextSlot += effectiveArgs[index].getSize();
            }
            method.maxLocals = nextSlot;
            for (int index = effectiveArgs.length - 1; index >= 0; index--) {
                before.add(new VarInsnNode(effectiveArgs[index].getOpcode(Opcodes.ISTORE), slots[index]));
            }
            if (!handler.isStatic()) {
                before.add(new VarInsnNode(Opcodes.ALOAD, 0));
            }
            for (int index = 0; index < effectiveArgs.length; index++) {
                before.add(new VarInsnNode(effectiveArgs[index].getOpcode(Opcodes.ILOAD), slots[index]));
            }
            int captured = handler.argumentTypes().length - effectiveArgs.length;
            pushCapturedTargetArgs(before, method, captured);
            emitHandlerCall(before, handler);
            LabelNode skipped = new LabelNode();
            LabelNode resumed = new LabelNode();
            before.add(new JumpInsnNode(Opcodes.IFEQ, skipped));
            for (int index = 0; index < effectiveArgs.length; index++) {
                before.add(new VarInsnNode(effectiveArgs[index].getOpcode(Opcodes.ILOAD), slots[index]));
            }
            after.add(new JumpInsnNode(Opcodes.GOTO, resumed));
            after.add(skipped);
            if (returnType != Type.VOID_TYPE) {
                after.add(defaultValue(returnType));
            }
            after.add(resumed);
            method.instructions.insert(landing, after);
            method.instructions.insertBefore(landing, before);
        }
        return new Applied(landings.size(), sites(landings));
    }

    /** 被跳过时要留在栈上的默认值（上游 {@code ASMUtils#getDummyOpcodeForType} 同一套：0 / null）。 */
    private static AbstractInsnNode defaultValue(Type type) {
        return switch (type.getSort()) {
            case Type.BOOLEAN, Type.BYTE, Type.CHAR, Type.SHORT, Type.INT -> new InsnNode(Opcodes.ICONST_0);
            case Type.LONG -> new InsnNode(Opcodes.LCONST_0);
            case Type.FLOAT -> new InsnNode(Opcodes.FCONST_0);
            case Type.DOUBLE -> new InsnNode(Opcodes.DCONST_0);
            default -> new InsnNode(Opcodes.ACONST_NULL);
        };
    }

    /**
     * {@code @WrapOperation}：把落点指令换成「建 {@code Operation} → 调处理器」。
     *
     * <p>依据（上游 {@code WrapOperationInjector#invokeHandler} 与 wiki 的处理器签名表）：处理器收到
     * <b>被包指令的全部有效实参</b>（非静态调用含接收者、写字段含新值）+ {@code Operation}，
     * 末尾可选目标方法形参；{@code Operation.call(...)} 收到的正是处理器里 {@code Operation} 之前的那几个值。
     */
    private static Outcome wrapOperation(ClassNode classNode, MethodNode method, List<Integer> landings,
            ExtrasPlan plan, HandlerMethod handler, Map<String, byte[]> classTable) {
        if (!classTable.containsKey(ExtrasKind.OPERATION_INTERNAL)) {
            return new Refused(LedgerCodes.MIXIN_EXTRAS_RUNTIME_TYPE_ABSENT,
                    "@WrapOperation 要把调用点包成 Operation，而运行期类型 " + ExtrasKind.OPERATION_INTERNAL
                            + " 还不在类表里：上游 0.3.22 起它是 @FunctionalInterface R call(Object...)，"
                            + "必须由兼容垫片提供。缺它时写出去的字节会引用一个不存在的类，所以这一档先不写字节；"
                            + "垫片一落地，这条变换即生效（这是加载器的债，不是模组写错了）");
        }
        Type operationType = Type.getObjectType(ExtrasKind.OPERATION_INTERNAL);
        // 先全量预检再写：原代码边循环边写，若后一处落点 shape 不合法提前 return Refused，
        // 前面已经替换掉的落点会留在 method.instructions 里；一旦本类还有别的 APPLIED 计划触发写回，
        // 就会出现「台账写 REFUSED（玩家以为没注入），字节里却已经改了两处」的自相矛盾。
        for (int index = 0; index < landings.size(); index++) {
            AbstractInsnNode landing = method.instructions.get(landings.get(index));
            Type[] effectiveArgs = effectiveArgs(landing);
            Type returnType = valueTypeOf(landing);
            if (effectiveArgs == null || returnType == null) {
                return unsupportedLanding(plan, landing);
            }
            Refused shape = checkOperationShape(plan, handler, effectiveArgs, returnType, method);
            if (shape != null) {
                return shape;
            }
        }
        for (int position = landings.size() - 1; position >= 0; position--) {
            AbstractInsnNode landing = method.instructions.get(landings.get(position));
            Type[] effectiveArgs = effectiveArgs(landing);
            Type returnType = valueTypeOf(landing);
            int captured = handler.argumentTypes().length - effectiveArgs.length - 1;
            String bridgeName = bridgeFor(classNode, landing, effectiveArgs, returnType, handler, classTable);
            InsnList replacement = operationCallSite(classNode.name, method, effectiveArgs, returnType, handler,
                    operationType, bridgeName, captured);
            method.instructions.insertBefore(landing, replacement);
            method.instructions.remove(landing);
        }
        return new Applied(landings.size(), sites(landings));
    }

    private static InsnList operationCallSite(String bridgeOwner, MethodNode method, Type[] effectiveArgs,
            Type returnType, HandlerMethod handler, Type operationType, String bridgeName, int captured) {
        InsnList insns = new InsnList();
        int[] slots = new int[effectiveArgs.length];
        int nextSlot = method.maxLocals;
        for (int index = 0; index < effectiveArgs.length; index++) {
            slots[index] = nextSlot;
            nextSlot += effectiveArgs[index].getSize();
        }
        method.maxLocals = nextSlot;
        for (int index = effectiveArgs.length - 1; index >= 0; index--) {
            insns.add(new VarInsnNode(effectiveArgs[index].getOpcode(Opcodes.ISTORE), slots[index]));
        }
        if (!handler.isStatic()) {
            insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
        }
        for (int index = 0; index < effectiveArgs.length; index++) {
            insns.add(new VarInsnNode(effectiveArgs[index].getOpcode(Opcodes.ILOAD), slots[index]));
        }
        insns.add(new InvokeDynamicInsnNode("call", Type.getMethodDescriptor(operationType), LAMBDA_METAFACTORY,
                Type.getMethodType(Type.getType(Object.class), Type.getType(Object[].class)),
                new Handle(Opcodes.H_INVOKESTATIC, bridgeOwner, bridgeName,
                        Type.getMethodDescriptor(boxed(returnType), Type.getType(Object[].class)), false),
                Type.getMethodType(boxed(returnType), Type.getType(Object[].class))));
        pushCapturedTargetArgs(insns, method, captured);
        emitHandlerCall(insns, handler);
        return insns;
    }

    private static final Handle LAMBDA_METAFACTORY = new Handle(Opcodes.H_INVOKESTATIC,
            "java/lang/invoke/LambdaMetafactory", "metafactory",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;"
                    + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;"
                    + "Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);

    /** 链式 {@code @WrapOperation} 的一层：计划与它的处理器。 */
    record ChainLayer(ExtrasPlan plan, HandlerMethod handler) {
    }

    /** 一次链式生成中不变的宿主上下文（纯值对象，无静态可变状态）。 */
    private record ChainContext(String ownerInternal, String targetDesc, boolean targetIsStatic,
            boolean needThisCapture, Type[] targetArgs, int capCount, Type[] captureTypes,
            String origBridgeName) {

        int targetParamSlot(int index) {
            int slot = targetIsStatic ? 0 : 1;
            for (int i = 0; i < index; i++) {
                slot += targetArgs[i].getSize();
            }
            return slot;
        }
    }

    /**
     * 同一落点上的多个 {@code @WrapOperation} 组成链式包装，而不是后一个因原指令已被搬走而 SKIPPED。
     *
     * <p>链式顺序（自研计划顺序即织入顺序，与上游 priority 数值小先织入、后织入包在外层一致）：
     * {@code layers.get(0)} 最贴近原始指令（内层），{@code layers.get(K-1)} 包在最外面（外层）。
     * 外层处理器的 {@code Operation.call(...)} 调进下一层内层处理器，直到最内层调进执行裸原指令的桥。
     *
     * <p>为什么用 {@code LambdaMetafactory} 显式捕获参数：
     * 中间层桥 {@code B_j} 统一签名 {@code (captureTypes..., Object[]) -> boxed(returnType)}，其中末尾的
     * {@code Object[]} 是 {@code Operation.call(Object...)} 运行时传进来的实参包（与上游 SAM 签名一致），
     * 前面的 {@code captureTypes} 是编译期捕获值（需要时的目标方法 {@code this} + 链中各层 handler 用到的
     * 前 {@code maxCaptured} 个目标方法形参）。LambdaMetafactory 按规范把捕获参数绑定到实现方法前段参数、
     * 把 {@code call(Object...)} 的数组参数绑定到最后一个 {@code Object[]} 参数——参数个数与类型严格满足
     * {@code implParams.length == captureTypes.length + samParams.length}。最内层裸原指令桥沿用现有
     * {@code bridgeFor} 生成的 {@code (Object[]) -> boxed(returnType)}（零捕获）。
     *
     * <p>原子性：先对全部 K 层做完 {@code usableHandler} 与 {@code checkOperationShape} 预检，
     * 任何一层不合法都直接返回 {@code Refused}，此时类与方法字节码一个字都没动。
     */
    static Outcome wrapOperationChain(ClassNode classNode, MethodNode method, AbstractInsnNode landing,
            List<ChainLayer> layers, String hostInternal, Map<String, byte[]> classTable) {
        ExtrasPlan first = layers.get(0).plan();
        if (!classTable.containsKey(ExtrasKind.OPERATION_INTERNAL)) {
            return new Refused(LedgerCodes.MIXIN_EXTRAS_RUNTIME_TYPE_ABSENT,
                    "@WrapOperation 要把调用点包成 Operation，而运行期类型 " + ExtrasKind.OPERATION_INTERNAL
                            + " 还不在类表里：链式包装同样依赖该接口垫片，不静默只留一家");
        }
        Type[] effectiveArgs = effectiveArgs(landing);
        Type returnType = valueTypeOf(landing);
        if (effectiveArgs == null || returnType == null) {
            return unsupportedLanding(first, landing);
        }
        // 1) 全量预检（不写半个字节）
        int maxCaptured = 0;
        boolean needThisCapture = false;
        for (ChainLayer layer : layers) {
            Refused usable = usableHandler(layer.plan(), layer.handler(), method, hostInternal);
            if (usable != null) {
                return usable;
            }
            Refused shape = checkOperationShape(layer.plan(), layer.handler(), effectiveArgs, returnType, method);
            if (shape != null) {
                return shape;
            }
            int captured = layer.handler().argumentTypes().length - effectiveArgs.length - 1;
            maxCaptured = Math.max(maxCaptured, captured);
            needThisCapture = needThisCapture || !layer.handler().isStatic();
        }
        Type[] targetArgs = Type.getArgumentTypes(method.desc);
        int capCount = (needThisCapture ? 1 : 0) + maxCaptured;
        Type[] captureTypes = new Type[capCount];
        int cursor = 0;
        if (needThisCapture) {
            captureTypes[cursor++] = Type.getObjectType(classNode.name);
        }
        for (int i = 0; i < maxCaptured; i++) {
            captureTypes[cursor++] = targetArgs[i];
        }

        // 2) 最内层裸原指令桥（现有 bridgeFor，已修好拆参数组栈问题，签名 (Object[]) -> boxedRet）
        String origBridgeName = bridgeFor(classNode, landing, effectiveArgs, returnType,
                layers.get(0).handler(), classTable);

        ChainContext ctx = new ChainContext(classNode.name, method.desc,
                (method.access & Opcodes.ACC_STATIC) != 0, needThisCapture, targetArgs, capCount, captureTypes,
                origBridgeName);

        // 3) 从内向外生成层桥：B_0 对应 layers[0]（最内层 handler），…，B_{K-2} 对应 layers[K-2]；
        //    最外层 handler layers[K-1] 直接在原落点处调用，其 nextOp 指向 B_{K-2}。
        int innerBridgeCount = layers.size() - 1;
        String[] layerBridgeNames = new String[innerBridgeCount];
        Type[] bridgeParams = new Type[capCount + 1];
        System.arraycopy(captureTypes, 0, bridgeParams, 0, capCount);
        bridgeParams[capCount] = Type.getType(Object[].class);
        String bridgeDesc = Type.getMethodDescriptor(boxed(returnType), bridgeParams);
        for (int j = 0; j < innerBridgeCount; j++) {
            String bridgeName = uniqueBridgeName(classNode, "wrapChain$" + j + "$"
                    + layers.get(j).handler().name());
            layerBridgeNames[j] = bridgeName;
            MethodNode bridge = new MethodNode(Opcodes.ASM9,
                    Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, bridgeName, bridgeDesc,
                    null, null);
            buildLayerBridgeBody(bridge, effectiveArgs, returnType, layers.get(j).handler(),
                    j == 0 ? null : layerBridgeNames[j - 1], ctx, capSlots(captureTypes), classTable);
            classNode.methods.add(bridge);
        }

        // 4) 原落点替换为调用最外层 handler：原栈上的 effectiveArgs 先存临时局部槽位，再发完整调用序列
        ChainLayer outer = layers.get(layers.size() - 1);
        String topNextBridge = innerBridgeCount > 0 ? layerBridgeNames[innerBridgeCount - 1] : null;
        InsnList replacement = new InsnList();
        int[] argSlots = new int[effectiveArgs.length];
        int slotCursor = method.maxLocals;
        for (int i = 0; i < effectiveArgs.length; i++) {
            argSlots[i] = slotCursor;
            slotCursor += effectiveArgs[i].getSize();
        }
        method.maxLocals = Math.max(method.maxLocals, slotCursor);
        for (int i = effectiveArgs.length - 1; i >= 0; i--) {
            replacement.add(new VarInsnNode(effectiveArgs[i].getOpcode(Opcodes.ISTORE), argSlots[i]));
        }
        emitLayerCallSequence(replacement, outer.handler(), effectiveArgs, returnType, topNextBridge, ctx,
                null, argSlots, true);
        org.objectweb.asm.tree.AbstractInsnNode anchor = replacement.getFirst();
        method.instructions.insertBefore(landing, replacement);
        method.instructions.remove(landing);
        int firstIndex = anchor == null ? 0 : method.instructions.indexOf(anchor);
        return new Applied(1, "chain@" + Math.max(0, firstIndex) + "(" + layers.size() + "层)");
    }

    private static int[] capSlots(Type[] captureTypes) {
        int[] slots = new int[captureTypes.length];
        int slot = 0;
        for (int i = 0; i < captureTypes.length; i++) {
            slots[i] = slot;
            slot += captureTypes[i].getSize();
        }
        return slots;
    }

    /** 生成层桥方法体：拆 {@code Object[]} 进局部槽位 → 调本层 handler → 装箱返回。 */
    private static void buildLayerBridgeBody(MethodNode bridge, Type[] effectiveArgs, Type returnType,
            HandlerMethod handler, String nextLayerBridge, ChainContext ctx, int[] capSlots,
            Map<String, byte[]> classTable) {
        InsnList body = bridge.instructions;
        int lastCapEnd = capSlots.length == 0 ? 0
                : capSlots[capSlots.length - 1] + ctx.captureTypes[ctx.captureTypes.length - 1].getSize();
        int arraySlot = lastCapEnd;
        int slotCursor = arraySlot + 1;
        int[] argSlots = new int[effectiveArgs.length];
        for (int i = 0; i < effectiveArgs.length; i++) {
            argSlots[i] = slotCursor;
            slotCursor += effectiveArgs[i].getSize();
        }
        bridge.maxLocals = Math.max(bridge.maxLocals, slotCursor);

        if (classTable.containsKey(ExtrasKind.OPERATION_RUNTIME_INTERNAL)) {
            body.add(new VarInsnNode(Opcodes.ALOAD, arraySlot));
            body.add(new LdcInsnNode(effectiveArgs.length));
            body.add(new LdcInsnNode(describeTypes(effectiveArgs)));
            body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ExtrasKind.OPERATION_RUNTIME_INTERNAL,
                    "checkArgumentCount", "([Ljava/lang/Object;ILjava/lang/String;)V", false));
        }
        // 拆 Object[] 到固定局部变量槽位：不依赖栈上 SWAP/DUP2_X1 杂技，任意参数个数与 long/double 宽度都稳
        for (int i = 0; i < effectiveArgs.length; i++) {
            Type argType = effectiveArgs[i];
            body.add(new VarInsnNode(Opcodes.ALOAD, arraySlot));
            body.add(new LdcInsnNode(i));
            body.add(new InsnNode(Opcodes.AALOAD));
            if (isPrimitive(argType)) {
                body.add(new TypeInsnNode(Opcodes.CHECKCAST, boxInternal(argType)));
                body.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, boxInternal(argType), unboxName(argType),
                        Type.getMethodDescriptor(argType), false));
            } else {
                body.add(new TypeInsnNode(Opcodes.CHECKCAST, argType.getInternalName()));
            }
            body.add(new VarInsnNode(argType.getOpcode(Opcodes.ISTORE), argSlots[i]));
        }
        emitLayerCallSequence(body, handler, effectiveArgs, returnType, nextLayerBridge, ctx,
                capSlots, argSlots, false);
        emitBoxedReturn(body, returnType);
    }

    /**
     * 统一的「调某一层 wrapper handler」指令序列：参数槽位已备好，执行完栈顶恰好只剩 handler 返回值。
     * 同时服务于目标方法落点（fromTargetMethod=true，捕获值取自目标方法槽位）与层桥内部
     * （fromTargetMethod=false，捕获值取自桥的 capSlots）。
     */
    private static void emitLayerCallSequence(InsnList insns, HandlerMethod handler, Type[] effectiveArgs,
            Type returnType, String nextLayerBridge, ChainContext ctx, int[] capSlots, int[] argSlots,
            boolean fromTargetMethod) {
        // 1) 实例 handler 的接收者：指向目标类 this
        if (!handler.isStatic()) {
            if (fromTargetMethod) {
                insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
            } else {
                // needThisCapture 在链中存在非静态 handler 时必为 true，this 位于捕获下标 0
                insns.add(new VarInsnNode(Opcodes.ALOAD, capSlots[0]));
            }
        }
        // 2) handler 的前 n 个形参（被包指令有效实参）
        for (int i = 0; i < effectiveArgs.length; i++) {
            insns.add(new VarInsnNode(effectiveArgs[i].getOpcode(Opcodes.ILOAD), argSlots[i]));
        }
        // 3) nextOp：先压 invokedynamic 捕获参数，再发 invokedynamic 生成 Operation
        Type operationType = Type.getObjectType(ExtrasKind.OPERATION_INTERNAL);
        if (nextLayerBridge != null) {
            for (int c = 0; c < ctx.capCount; c++) {
                pushCaptureValue(insns, ctx.captureTypes[c], c, ctx, capSlots, fromTargetMethod);
            }
            Type[] implParams = new Type[ctx.capCount + 1];
            System.arraycopy(ctx.captureTypes, 0, implParams, 0, ctx.capCount);
            implParams[ctx.capCount] = Type.getType(Object[].class);
            insns.add(new InvokeDynamicInsnNode("call", Type.getMethodDescriptor(operationType, ctx.captureTypes),
                    LAMBDA_METAFACTORY,
                    Type.getMethodType(Type.getType(Object.class), Type.getType(Object[].class)),
                    new Handle(Opcodes.H_INVOKESTATIC, ctx.ownerInternal, nextLayerBridge,
                            Type.getMethodDescriptor(boxed(returnType), implParams), false),
                    Type.getMethodType(boxed(returnType), Type.getType(Object[].class))));
        } else {
            insns.add(new InvokeDynamicInsnNode("call", Type.getMethodDescriptor(operationType), LAMBDA_METAFACTORY,
                    Type.getMethodType(Type.getType(Object.class), Type.getType(Object[].class)),
                    new Handle(Opcodes.H_INVOKESTATIC, ctx.ownerInternal, ctx.origBridgeName,
                            Type.getMethodDescriptor(boxed(returnType), Type.getType(Object[].class)), false),
                    Type.getMethodType(boxed(returnType), Type.getType(Object[].class))));
        }
        // 4) handler 尾部额外捕获的目标方法形参
        int captured = handler.argumentTypes().length - effectiveArgs.length - 1;
        if (fromTargetMethod) {
            for (int t = 0; t < captured; t++) {
                insns.add(new VarInsnNode(ctx.targetArgs[t].getOpcode(Opcodes.ILOAD), ctx.targetParamSlot(t)));
            }
        } else {
            int targetCaptureStart = ctx.needThisCapture ? 1 : 0;
            for (int t = 0; t < captured; t++) {
                insns.add(new VarInsnNode(ctx.targetArgs[t].getOpcode(Opcodes.ILOAD),
                        capSlots[targetCaptureStart + t]));
            }
        }
        // 5) 调 handler（handler 返回值留在栈顶）
        emitHandlerCall(insns, handler);
    }

    private static void pushCaptureValue(InsnList insns, Type type, int captureIndex, ChainContext ctx,
            int[] capSlots, boolean fromTargetMethod) {
        if (!fromTargetMethod) {
            insns.add(new VarInsnNode(type.getOpcode(Opcodes.ILOAD), capSlots[captureIndex]));
            return;
        }
        if (captureIndex == 0 && ctx.needThisCapture) {
            insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
            return;
        }
        int targetArgIndex = captureIndex - (ctx.needThisCapture ? 1 : 0);
        insns.add(new VarInsnNode(type.getOpcode(Opcodes.ILOAD), ctx.targetParamSlot(targetArgIndex)));
    }

    private static void emitBoxedReturn(InsnList body, Type returnType) {
        if (returnType == Type.VOID_TYPE) {
            body.add(new InsnNode(Opcodes.ACONST_NULL));
            body.add(new TypeInsnNode(Opcodes.CHECKCAST, "java/lang/Void"));
        } else if (isPrimitive(returnType)) {
            body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, boxInternal(returnType), "valueOf",
                    Type.getMethodDescriptor(boxed(returnType), returnType), false));
        }
        body.add(new InsnNode(Opcodes.ARETURN));
    }

    /**
     * 合成 {@code Operation} 的实现方法：把 {@code Object[]} 里的实参拆出来、按原指令执行，再把结果装箱返回
     * （void 返回 {@code null}，与上游 {@code Operation<Void>} 的表现一致）。形状照抄上游
     * {@code OperationUtils#generateSyntheticBridge}，只是这里没有「上一轮改写留下的绑定实参」那一维。
     */
    private static String bridgeFor(ClassNode classNode, AbstractInsnNode landing, Type[] effectiveArgs,
            Type returnType, HandlerMethod handler, Map<String, byte[]> classTable) {
        String base = "mixinextras$bridge$" + handler.name();
        String name = base;
        int suffix = 0;
        while (hasMethod(classNode, name)) {
            suffix++;
            name = base + "$" + suffix;
        }
        MethodNode bridge = new MethodNode(Opcodes.ASM9,
                Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, name,
                Type.getMethodDescriptor(boxed(returnType), Type.getType(Object[].class)), null, null);
        InsnList body = bridge.instructions;
        if (classTable.containsKey(ExtrasKind.OPERATION_RUNTIME_INTERNAL)) {
            body.add(new VarInsnNode(Opcodes.ALOAD, 0));
            body.add(new IntInsnNode(Opcodes.BIPUSH, effectiveArgs.length));
            body.add(new LdcInsnNode(describeTypes(effectiveArgs)));
            body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ExtrasKind.OPERATION_RUNTIME_INTERNAL,
                    "checkArgumentCount", "([Ljava/lang/Object;ILjava/lang/String;)V", false));
        }
        if (effectiveArgs.length > 0) {
            // 实参数组引用只在循环外压一次。每轮 DUP 出一份供 AALOAD 取值，结尾用 SWAP/DUP2_X1 把
            // 拆好的实参换到数组引用下面，使每轮开始时栈顶恰好仍是那一份数组引用（归纳不变量：
            // 第 i 轮开始前栈为 [v0..v(i-1), arr]），循环结束后栈上只剩 [v0..v(n-1), arr]，
            // 由 popTrailingArray 弹掉唯一的 arr。原先每轮再 ALOAD 0 一次，会让 n>=2 时栈里多积
            // n-1 个数组引用并把实参顺序顶乱（OutputBytecodeVerifier 撤回成 INJECT_OUTPUT_BYTECODE_INVALID）。
            body.add(new VarInsnNode(Opcodes.ALOAD, 0));
        }
        for (int index = 0; index < effectiveArgs.length; index++) {
            Type argType = effectiveArgs[index];
            body.add(new InsnNode(Opcodes.DUP));
            body.add(new IntInsnNode(Opcodes.BIPUSH, index));
            body.add(new InsnNode(Opcodes.AALOAD));
            if (isPrimitive(argType)) {
                body.add(new TypeInsnNode(Opcodes.CHECKCAST, boxInternal(argType)));
                body.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, boxInternal(argType), unboxName(argType),
                        Type.getMethodDescriptor(argType), false));
            } else {
                body.add(new TypeInsnNode(Opcodes.CHECKCAST, argType.getInternalName()));
            }
            if (argType.getSize() == 2) {
                body.add(new InsnNode(Opcodes.DUP2_X1));
                body.add(new InsnNode(Opcodes.POP2));
            } else {
                body.add(new InsnNode(Opcodes.SWAP));
            }
        }
        popTrailingArray(body, effectiveArgs.length);
        body.add(landing.clone(Map.of()));
        if (returnType == Type.VOID_TYPE) {
            body.add(new InsnNode(Opcodes.ACONST_NULL));
            body.add(new TypeInsnNode(Opcodes.CHECKCAST, "java/lang/Void"));
        } else if (isPrimitive(returnType)) {
            body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, boxInternal(returnType), "valueOf",
                    Type.getMethodDescriptor(boxed(returnType), returnType), false));
        }
        body.add(new InsnNode(Opcodes.ARETURN));
        classNode.methods.add(bridge);
        return name;
    }

    /**
     * 桥方法末尾那个「删掉残留实参数组引用」的 {@code POP}，只在真的有实参时才有东西可删。
     *
     * <p>循环每拆一格实参都会在栈顶留下一个 {@code Object[]} 引用（供下一格 {@code AALOAD} 用），
     * 末尾靠这一条 {@code POP} 收尾。<b>零实参时栈上没有那个引用</b>——常量落点
     * （{@code @WrapOperation(constant = @Constant(…))}）与无参静态方法都会走到这里，
     * 以前无条件 {@code POP} 会在第一条指令就把栈弹空：校验器报
     * 「Cannot pop operand off an empty stack at instruction 4」，整个类被撤回成
     * {@code INJECT_OUTPUT_BYTECODE_INVALID}——看起来像我们把字节改坏了，其实是桥少了这一格判断。
     */
    private static void popTrailingArray(InsnList body, int argumentCount) {
        if (argumentCount > 0) {
            body.add(new InsnNode(Opcodes.POP));
        }
    }

    private static boolean hasMethod(ClassNode classNode, String name) {
        return classNode.methods.stream().anyMatch(method -> method.name.equals(name));
    }

    private static Refused checkValueShape(ExtrasPlan plan, HandlerMethod handler, Type valueType,
            MethodNode method) {
        Type[] parameters = handler.argumentTypes();
        if (parameters.length < 1 || !parameters[0].equals(valueType)) {
            return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                    plan.kind().annotationName() + " 的处理器 " + handler.name() + handler.descriptor()
                            + " 第一个形参不是被改的值类型 " + valueType.getClassName()
                            + "（上游把落点的表达式类型当第一个形参）");
        }
        if (!handler.returnType().equals(valueType)) {
            return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                    plan.kind().annotationName() + " 的处理器 " + handler.name() + handler.descriptor()
                            + " 返回 " + handler.returnType().getClassName() + "，而被改的值是 "
                            + valueType.getClassName() + "：加载器还没有宽度/引用转换，按「不确定就不写」拒绝");
        }
        return captureProblem(plan, handler, parameters.length - 1, method);
    }

    /** {@code @WrapWithCondition} 的处理器：返回 {@code boolean}，形参是被包指令的有效实参（+ 可选捕获）。 */
    private static Refused checkConditionShape(ExtrasPlan plan, HandlerMethod handler, Type[] effectiveArgs,
            MethodNode method) {
        if (!handler.returnType().equals(Type.BOOLEAN_TYPE)) {
            return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                    plan.kind().annotationName() + " 的处理器 " + handler.name() + handler.descriptor()
                            + " 返回 " + handler.returnType().getClassName() + "，而上游要求 boolean");
        }
        Type[] parameters = handler.argumentTypes();
        if (parameters.length < effectiveArgs.length) {
            return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                    plan.kind().annotationName() + " 的处理器 " + handler.name() + handler.descriptor() + " 只有 "
                            + parameters.length + " 个形参，而被包指令有 " + effectiveArgs.length + " 个有效实参");
        }
        for (int index = 0; index < effectiveArgs.length; index++) {
            if (!parameters[index].equals(effectiveArgs[index])) {
                return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                        plan.kind().annotationName() + " 的处理器第 " + (index + 1) + " 个形参是 "
                                + parameters[index].getClassName() + "，而被包指令这一格是 "
                                + effectiveArgs[index].getClassName());
            }
        }
        return captureProblem(plan, handler, parameters.length - effectiveArgs.length, method);
    }

    private static Refused checkOperationShape(ExtrasPlan plan, HandlerMethod handler, Type[] effectiveArgs,
            Type returnType, MethodNode method) {
        Type[] parameters = handler.argumentTypes();
        int needed = effectiveArgs.length + 1;
        if (parameters.length < needed) {
            return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                    "@WrapOperation 的处理器 " + handler.name() + handler.descriptor() + " 至少要有 " + needed
                            + " 个形参（被包指令的 " + effectiveArgs.length + " 个有效实参 + 一个 Operation），"
                            + "实际只有 " + parameters.length + " 个");
        }
        for (int index = 0; index < effectiveArgs.length; index++) {
            if (!parameters[index].equals(effectiveArgs[index])) {
                return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                        "@WrapOperation 的处理器第 " + (index + 1) + " 个形参是 "
                                + parameters[index].getClassName() + "，而被包指令这一格是 "
                                + effectiveArgs[index].getClassName());
            }
        }
        Type operationParam = parameters[effectiveArgs.length];
        if (!operationParam.equals(Type.getObjectType(ExtrasKind.OPERATION_INTERNAL))) {
            return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                    "@WrapOperation 的处理器第 " + (effectiveArgs.length + 1) + " 个形参必须是 "
                            + ExtrasKind.OPERATION_INTERNAL + "，实际是 " + operationParam.getClassName());
        }
        if (!handler.returnType().equals(returnType)) {
            return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                    "@WrapOperation 的处理器返回 " + handler.returnType().getClassName() + "，而被包指令产出 "
                            + returnType.getClassName());
        }
        return captureProblem(plan, handler, parameters.length - needed, method);
    }

    /** 处理器多写的形参按顺序吃掉目标方法的形参（上游 {@code captureTargetArgs}）。 */
    private static Refused captureProblem(ExtrasPlan plan, HandlerMethod handler, int captured, MethodNode method) {
        Type[] targetArgs = Type.getArgumentTypes(method.desc);
        if (captured == 0) {
            return null;
        }
        if (captured > targetArgs.length) {
            return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                    plan.kind().annotationName() + " 的处理器 " + handler.name() + handler.descriptor()
                            + " 要求额外捕获 " + captured + " 个目标形参，而目标方法只声明了 " + targetArgs.length
                            + " 个");
        }
        Type[] parameters = handler.argumentTypes();
        int base = parameters.length - captured;
        for (int index = 0; index < captured; index++) {
            if (!parameters[base + index].equals(targetArgs[index])) {
                return new Refused(LedgerCodes.HANDLER_SHAPE_UNSUPPORTED,
                        plan.kind().annotationName() + " 的处理器额外形参第 " + (index + 1) + " 个是 "
                                + parameters[base + index].getClassName() + "，而目标方法同位置是 "
                                + targetArgs[index].getClassName() + "（上游按顺序从左到右捕获）");
            }
        }
        return null;
    }

    private static void pushCapturedTargetArgs(InsnList insns, MethodNode method, int captured) {
        if (captured <= 0) {
            return;
        }
        Type[] targetArgs = Type.getArgumentTypes(method.desc);
        int slot = (method.access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
        for (int index = 0; index < captured; index++) {
            insns.add(new VarInsnNode(targetArgs[index].getOpcode(Opcodes.ILOAD), slot));
            slot += targetArgs[index].getSize();
        }
    }

    /** 只压调用、不压接收者：实例处理器的 {@code this} 由各调用点按栈序先压好。 */
    private static void emitHandlerCall(InsnList insns, HandlerMethod handler) {
        if (handler.isStatic()) {
            insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, handler.owner(), handler.name(),
                    handler.descriptor(), handler.ownerIsInterface()));
            return;
        }
        insns.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, handler.owner(), handler.name(),
                handler.descriptor(), false));
    }

    /**
     * 落点指令在栈顶产出的值类型；不产出值时为 {@code VOID_TYPE}，判不出时为 {@code null}。
     *
     * <p>常量指令也要回答类型：{@code @ModifyExpressionValue(at = @At("CONSTANT", args = …))} 改的是
     * 「压上来那个常量」，它的类型由常量本身的种类决定（{@code ICONST_5} 是 int、{@code LDC "x"} 是 String）。
     * 以前这里只认调用与字段，常量落点会掉进「不产出值」的拒绝里——那是把我们的缺口写成模组写错了。
     */
    private static Type valueTypeOf(AbstractInsnNode instruction) {
        if (instruction instanceof MethodInsnNode call) {
            return Type.getReturnType(call.desc);
        }
        if (instruction instanceof FieldInsnNode field) {
            return switch (field.getOpcode()) {
                case Opcodes.GETFIELD, Opcodes.GETSTATIC -> Type.getType(field.desc);
                default -> Type.VOID_TYPE;
            };
        }
        return ExtrasConstantPoint.constantOf(instruction).map(ExtrasConstantPoint::typeOf).orElse(null);
    }

    private static Type[] effectiveArgs(AbstractInsnNode instruction) {
        if (instruction instanceof MethodInsnNode call) {
            Type[] args = Type.getArgumentTypes(call.desc);
            if (call.getOpcode() == Opcodes.INVOKESTATIC) {
                return args;
            }
            Type[] withReceiver = new Type[args.length + 1];
            withReceiver[0] = Type.getObjectType(call.owner);
            System.arraycopy(args, 0, withReceiver, 1, args.length);
            return withReceiver;
        }
        if (instruction instanceof FieldInsnNode field) {
            Type owner = Type.getObjectType(field.owner);
            Type value = Type.getType(field.desc);
            return switch (field.getOpcode()) {
                case Opcodes.GETFIELD -> new Type[] {owner};
                case Opcodes.GETSTATIC -> new Type[0];
                case Opcodes.PUTFIELD -> new Type[] {owner, value};
                case Opcodes.PUTSTATIC -> new Type[] {value};
                default -> null;
            };
        }
        if (ExtrasConstantPoint.constantOf(instruction).isPresent()) {
            // 常量指令没有实参：被包的是「压这个值」本身，Operation.call() 不带参数。
            return new Type[0];
        }
        return null;
    }

    /**
     * 落点指令在人话里的样子：拒绝理由里必须能看出「是哪一条指令」，否则玩家与作者都无从判断
     * 这是模组写错了还是我们没做到。
     */
    private static String describe(AbstractInsnNode instruction) {
        if (instruction instanceof MethodInsnNode call) {
            return call.owner + "." + call.name + call.desc;
        }
        if (instruction instanceof FieldInsnNode field) {
            return field.owner + "." + field.name + ":" + field.desc;
        }
        if (instruction instanceof TypeInsnNode type && type.getOpcode() == Opcodes.NEW) {
            return "NEW " + type.desc;
        }
        if (instruction instanceof InvokeDynamicInsnNode dynamic) {
            return "invokedynamic " + dynamic.name + dynamic.desc;
        }
        return ExtrasConstantPoint.constantOf(instruction)
                .map(ExtrasConstantPoint::describe)
                .orElse("opcode " + instruction.getOpcode());
    }

    private static String describeTypes(Type[] types) {
        StringBuilder text = new StringBuilder("[");
        for (int index = 0; index < types.length; index++) {
            if (index > 0) {
                text.append(", ");
            }
            text.append(types[index].getClassName());
        }
        return text.append(']').toString();
    }

    private static boolean isPrimitive(Type type) {
        return type.getSort() >= Type.BOOLEAN && type.getSort() <= Type.DOUBLE;
    }

    /**
     * {@code Operation} 的桥方法返回 {@code Object}：void 目标返回 {@code Void}（{@code null}），不是 {@code V}。
     *
     * <p>这一档以前写成 {@code V}：{@code @WrapOperation} 包一个 void 调用（{@code PUTFIELD}、
     * {@code setBlockState} 这类）时，桥方法的描述符是 {@code (Object[])V}，方法体最后一条却是
     * {@code ARETURN}——校验器当场拒掉，记录表被撤成「我们把字节改坏了」。上游 {@code Operation<Void>}
     * 的表现是「调完返回 null」，所以这里返回 {@code java/lang/Void}。
     */
    private static Type boxed(Type type) {
        if (type == Type.VOID_TYPE) {
            return Type.getObjectType("java/lang/Void");
        }
        return isPrimitive(type) ? Type.getObjectType(boxInternal(type)) : type;
    }

    private static String boxInternal(Type type) {
        return switch (type.getSort()) {
            case Type.BOOLEAN -> "java/lang/Boolean";
            case Type.BYTE -> "java/lang/Byte";
            case Type.CHAR -> "java/lang/Character";
            case Type.SHORT -> "java/lang/Short";
            case Type.INT -> "java/lang/Integer";
            case Type.LONG -> "java/lang/Long";
            case Type.FLOAT -> "java/lang/Float";
            case Type.DOUBLE -> "java/lang/Double";
            default -> "java/lang/Object";
        };
    }

    private static String unboxName(Type type) {
        return switch (type.getSort()) {
            case Type.BOOLEAN -> "booleanValue";
            case Type.BYTE -> "byteValue";
            case Type.CHAR -> "charValue";
            case Type.SHORT -> "shortValue";
            case Type.INT -> "intValue";
            case Type.LONG -> "longValue";
            case Type.FLOAT -> "floatValue";
            case Type.DOUBLE -> "doubleValue";
            default -> "toString";
        };
    }

    private static String sites(List<Integer> landings) {
        StringBuilder text = new StringBuilder(landings.size() + " 处：");
        for (int index = 0; index < landings.size(); index++) {
            if (index > 0) {
                text.append(", ");
            }
            text.append('@').append(landings.get(index));
        }
        return text.toString();
    }
}
