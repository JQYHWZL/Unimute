package dev.unimute.inject.extras;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * MixinExtras 注入器的种类：七个注解，按语料出现频次从高到低排列。
 *
 * <p>取值与上游一一对应（{@code com.llamalad7.mixinextras.injector} 下的注解类，v1 {@code WrapWithCondition}
 * 与 {@code v2.WrapWithCondition} 分开算两族，因为上游把它们的应用阶段写的不同）：
 *
 * <table border="1">
 *   <caption>七族与实现状态</caption>
 *   <tr><th>注解</th><th>上游描述符</th><th>加载器能否改写字节码</th></tr>
 *   <tr><td>{@code @WrapOperation}</td><td>{@code injector/wrapoperation/WrapOperation}</td><td>能</td></tr>
 *   <tr><td>{@code @ModifyExpressionValue}</td><td>{@code injector/ModifyExpressionValue}</td><td>能</td></tr>
 *   <tr><td>{@code @WrapWithCondition}</td><td>{@code injector/WrapWithCondition}</td><td>能</td></tr>
 *   <tr><td>{@code @WrapWithCondition}（v2）</td><td>{@code injector/v2/WrapWithCondition}</td><td>能</td></tr>
 *   <tr><td>{@code @ModifyReturnValue}</td><td>{@code injector/ModifyReturnValue}</td><td>未到</td></tr>
 *   <tr><td>{@code @WrapMethod}</td><td>{@code injector/wrapmethod/WrapMethod}</td><td>能</td></tr>
 *   <tr><td>{@code @ModifyReceiver}</td><td>{@code injector/ModifyReceiver}</td><td>能</td></tr>
 * </table>
 *
 * <p>「未到」不是「不支持」：解析、落点定位、计数判决、带码拒绝这一整条链对七族都已就位，
 * 缺的只有最后写字节那一步。记录表把它们记成 {@code KIND_UNSUPPORTED}（我们的债），
 * 而不是静默跳过——这是加载器对「不许静默少做」的落点。
 */
public enum ExtrasKind {

    /** 上游 {@code @WrapOperation}：把一次调用/字段访问包成 {@code Operation}，由处理器决定调不调、调几次。 */
    WRAP_OPERATION("wrapoperation/WrapOperation", "WrapOperation", true),

    /** 上游 {@code @ModifyExpressionValue}：把表达式的值过一遍处理器。 */
    MODIFY_EXPRESSION_VALUE("ModifyExpressionValue", "ModifyExpressionValue", true),

    /** 上游 v1 {@code @WrapWithCondition}：处理器返回 {@code false} 时跳过那条指令。 */
    WRAP_WITH_CONDITION("WrapWithCondition", "WrapWithCondition", true),

    /** 上游 v2 {@code @WrapWithCondition}：语义与 v1 相同，应用阶段更晚（上游 {@code LateInjectionApplicatorExtension}）。 */
    WRAP_WITH_CONDITION_V2("v2/WrapWithCondition", "WrapWithCondition(v2)", true),

    /** 上游 {@code @ModifyReturnValue}：方法返回前把返回值过一遍处理器。 */
    MODIFY_RETURN_VALUE("ModifyReturnValue", "ModifyReturnValue", false),

    /** 上游 {@code @WrapMethod}：整个方法体被包成 {@code Operation}。 */
    WRAP_METHOD("wrapmethod/WrapMethod", "WrapMethod", true),

    /** 上游 {@code @ModifyReceiver}：改一次调用的接收者。 */
    MODIFY_RECEIVER("ModifyReceiver", "ModifyReceiver", true),

    /**
     * 上游（Mixin 本家）{@code @ModifyArgs}：把一次调用的<b>整组</b>实参交给处理器改。
     *
     * <p>它不在 MixinExtras 的包里（{@code org/spongepowered/...}），但上游的实现与其他七族同属一个轮次：
     * 读注解 → 定位到调用 → 写字节 → 记录。所以它在本表里占一格，而不是去和
     * 实参族那条线抢同一件事（那条线的 {@code ArgTransform} 对这一族是带码拒绝）。
     */
    MODIFY_ARGS("Lorg/spongepowered/asm/mixin/injection/ModifyArgs;", "ModifyArgs", true);

    /** MixinExtras 注入器注解的包前缀（{@code L} 开头、{@code ;} 结尾的描述符形态）。 */
    public static final String NAMESPACE = "Lcom/llamalad7/mixinextras/injector/";

    /** {@code Operation} 运行期类型的内部名：{@code @WrapOperation} 生成的调用点必须能解析它。 */
    public static final String OPERATION_INTERNAL = "com/llamalad7/mixinextras/injector/wrapoperation/Operation";

    /** {@code @WrapOperation} 的参数个数核对助手（上游 {@code WrapOperationRuntime.checkArgumentCount}）。 */
    public static final String OPERATION_RUNTIME_INTERNAL =
            "com/llamalad7/mixinextras/injector/wrapoperation/WrapOperationRuntime";

    private static final Map<String, ExtrasKind> BY_DESCRIPTOR = index();

    private static Map<String, ExtrasKind> index() {
        Map<String, ExtrasKind> byDescriptor = new TreeMap<>();
        for (ExtrasKind kind : values()) {
            byDescriptor.put(kind.descriptor(), kind);
        }
        return Collections.unmodifiableMap(byDescriptor);
    }

    private final String descriptor;
    private final String annotationName;
    private final boolean rewriteImplemented;

    ExtrasKind(String path, String annotationName, boolean rewriteImplemented) {
        this.descriptor = path.startsWith("L") ? path : NAMESPACE + path + ";";
        this.annotationName = annotationName;
        this.rewriteImplemented = rewriteImplemented;
    }

    /** 注解描述符，形如 {@code Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;}。 */
    public String descriptor() {
        return descriptor;
    }

    /** 记录表里写的注解名；v1/v2 两种 {@code WrapWithCondition} 必须能分开数。 */
    public String annotationName() {
        return annotationName;
    }

    /** 这一族现在能不能真的改写字节码；不能时记录表记 {@code KIND_UNSUPPORTED}。 */
    public boolean rewriteImplemented() {
        return rewriteImplemented;
    }

    /** 按注解描述符查种类；空表示不是 MixinExtras 注入器（{@code @Local} 一类 sugar 不在本表）。 */
    public static Optional<ExtrasKind> byDescriptor(String descriptor) {
        return Optional.ofNullable(descriptor).flatMap(name -> Optional.ofNullable(BY_DESCRIPTOR.get(name)));
    }
}
