package dev.unimute.failure;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 注入记录表码：**第三族**——既不进通过率分母，也不进 {@link RefusalTally}。
 *
 * <p>为什么必须是第三族，而不是塞进前两族里近的那个：
 *
 * <ul>
 *   <li>{@link Refusals} 管的是<b>制品级拒绝</b>：一条下来整件制品不加载，它进 tally 的桶，而通过率的
 *       分母就是那些桶。记录码恰恰相反——一件制品可以同时有很多条，制品照常加载。</li>
 *   <li>{@link EventCodes} 管的是<b>记录事件</b>：我们看见了、做了判断，但不是失败（比如忽略一个加载器桩）。
 *       记录码多数是失败：某条注入点没落地、某个处理器找不到。把它记成事件，启动摘要里那句
 *       「我们放弃了什么」就会少掉真正的放弃。</li>
 * </ul>
 *
 * <p>所以第三族的定义是：<b>一条注入计划没按原样执行的原因</b>。它逐条出现在注入记录表里，
 * 汇进启动摘要的「本次加载我们放弃了什么」，<b>不参与判决</b>。
 *
 * <p>三条硬规矩，写给下一个新增记录码的人：
 *
 * <ol>
 *   <li>产出侧引用这里的常量，<b>不许写裸字符串</b>：裸串在报表聚合里会被算成「未登记码」，
 *       一条真实的放弃就这么消失在「其它」里；</li>
 *   <li>登记一个码就要有一个产出点，新增产出点就要登记——只有一边的码不是契约，是注释；</li>
 *   <li>比对侧（台账汇总、启动摘要）也只认这里的集合，别在别处再抄一份名单。</li>
 * </ol>
 */
public final class LedgerCodes {

    /** 目标成员解析不出唯一落点（名字+描述符命中多条），这条计划不执行。 */
    public static final String TARGET_MEMBER_AMBIGUOUS = "TARGET_MEMBER_AMBIGUOUS";

    /** 目标成员在宿主里找不到（名字+描述符都不命中），这条计划不执行。 */
    public static final String TARGET_MEMBER_UNRESOLVED = "TARGET_MEMBER_UNRESOLVED";

    /**
     * 成员级「我们没看清」：本次输入里根本没有目标类的字节，判不了这个成员到底在不在。
     *
     * <p>与 {@link #TARGET_MEMBER_UNRESOLVED} 的分界是<b>证据方向</b>，不是措辞：那一条说的是
     * 「输入在手、里面确实没有这个成员」，这一条说的是「输入里压根没有这个类，所以没有资格下结论」。
     * 两者混成一个码时，装载面那一批「没看全」会被写成「模组缺东西」——玩家会去找作者，而作者是对的。
     * 语义与 {@link #TARGET_CLASS_NOT_INDEXED} 对齐：记我们没看清，不记到模组头上。
     */
    public static final String TARGET_MEMBER_NOT_INDEXED = "TARGET_MEMBER_NOT_INDEXED";

    /** 覆写归位时命中多条可覆盖的父实现，无法判断打哪一条。 */
    public static final String TARGET_OVERRIDE_AMBIGUOUS = "TARGET_OVERRIDE_AMBIGUOUS";


    /** 目标类本身不在宿主里，这条计划不执行。 */
    public static final String TARGET_CLASS_ABSENT = "TARGET_CLASS_ABSENT";

    /** 目标由平台（JDK / 运行时）提供，我们不注入它——记一条，免得看起来像漏做。 */
    public static final String TARGET_PROVIDED_BY_PLATFORM = "TARGET_PROVIDED_BY_PLATFORM";

    /** 可选目标缺席（{@code required=false}）：按上游语义继续，留一条痕供玩家知情。 */
    public static final String SKIPPED_OPTIONAL_TARGET = "SKIPPED_OPTIONAL_TARGET";

    /** 处理器方法在混入类里不存在，注入无从落地。 */
    public static final String HANDLER_ABSENT = "HANDLER_ABSENT";

    /** 处理器的 owner 类拿不到（未加载或不在制品里）。 */
    public static final String HANDLER_OWNER_UNAVAILABLE = "HANDLER_OWNER_UNAVAILABLE";

    /** 同一条落点被两条计划写到：后到的这条不覆盖前一条，记一条。 */
    public static final String OVERWRITE_TARGET_ALREADY_REPLACED = "OVERWRITE_TARGET_ALREADY_REPLACED";

    /** 声明的匹配数要求（{@code require}）没达到：实际命中数少于要求。 */
    public static final String INJECTION_REQUIRE_COUNT_UNMET = "INJECTION_REQUIRE_COUNT_UNMET";

    /**
     * {@code @ModifyArg} 一类参数变换在 v1 没实现：落点找到了，改写没有。
     *
     * <p>值从 {@link CapabilityGapCodes} 取，不在这里再写一份字面量：同一个码既要按台账打印、
     * 又要按缺口统计，两处各持一份字符串迟早分成两个值，那时报表会把它算成「未登记码」。
     */
    public static final String ARG_TRANSFORM_UNIMPLEMENTED =
            CapabilityGapCodes.Code.ARG_TRANSFORM_UNIMPLEMENTED.code();

    /** {@code @Shadow} 声明的成员在宿主里不存在。 */
    public static final String SHADOW_MEMBER_ABSENT = "SHADOW_MEMBER_ABSENT";

    public static final String INJECT_LANDING_CONFLICT = "INJECT_LANDING_CONFLICT";

    /**
     * 同一落点上两条代码不同的注入，玩家已经选过其中一条：这一条不写字节。
     *
     * <p>它是**结局**码，不是失败：选择已经落盘，下次启动不再问同一个问题。与
     * {@link #INJECT_LANDING_CONFLICT} 分开——那个只表示「真冲突且玩家还没选」（发现期产出），
     * 玩家选完就必须消失，不许两套并存继续产出。
     */
    public static final String INJECT_LANDING_PLAYER_CHOSEN = "INJECT_LANDING_PLAYER_CHOSEN";
    public static final String MEMBER_PROJECTION_UNAVAILABLE = "MEMBER_PROJECTION_UNAVAILABLE";
    public static final String HOST_BYTES_INDEX_SKELETON = "HOST_BYTES_INDEX_SKELETON";
    public static final String INJECT_PLAN_UNRESOLVED_AT_ARBITRATION = "INJECT_PLAN_UNRESOLVED_AT_ARBITRATION";
    public static final String INJECTION_CLASS_ROLLED_BACK = "INJECTION_CLASS_ROLLED_BACK";
    public static final String INJECTION_ALLOW_COUNT_EXCEEDED = "INJECTION_ALLOW_COUNT_EXCEEDED";
    public static final String INJECTION_EXPECT_COUNT_MISMATCH = "INJECTION_EXPECT_COUNT_MISMATCH";
    public static final String CLIENT_RENDER_TYPE_PATCH_ABSENT = "CLIENT_RENDER_TYPE_PATCH_ABSENT";

    /**
     * 补丁成员在 donor 里**同名但描述符不一致**（命名空间没投影）。
     *
     * <p>与「donor 里没有这个成员」必须分开：后者是「按名字+描述符确实找不到」（生产端的数据缺失），
     * 前者是「名字在、描述符还是 mojmap 写法」——我们自己没有把描述符投影到 intermediary。
     * 合成一个码的后果是归因永远指向数据缺失，而我们照着「补数据」修也修不好。
     */
    public static final String DONOR_MEMBER_SHAPE_MISMATCH = "DONOR_MEMBER_SHAPE_MISMATCH";

    /**
     * 垫片的 {@code IModInfo} 面上还有成员没实现（{@code getConfig}、{@code getUpdateJSONURL}、
     * {@code getOrdering} 这类我们还没读的项）。
     *
     * <p>它说的是**我们没读**，不是「模组没写」——所以一个个成员逐条抛并带码，而不是回落到
     * {@code Optional.empty()} / 空 {@code Map}：那几个在 {@code mods.toml} 里都是作者写下的真值，
     * 拿它们冒充「作者没写」会让模组按错的分支走，症状落在作者头上。
     */
    public static final String MODINFO_UNIMPLEMENTED = "MODINFO_UNIMPLEMENTED";

    /** 依赖声明的版本范围串读不懂：它指向转换产物里那条范围，不是「没有限制」。 */
    public static final String MODINFO_DEPENDENCY_RANGE_UNREADABLE = "MODINFO_DEPENDENCY_RANGE_UNREADABLE";

    /**
     * 中间表示的 {@code umirVersion} 不在已知集合里（现在认识 1.0.0 与 2.0.0）。
     *
     * <p>它是**能力边界**，不是「文档坏了」：坏文档在取版本那一步就抛（字段缺失/不是字符串），
     * 到这一步说明版本读得出来、只是我们不认。两者若共用一个结局，报表里就分不清「我们没实现那一版」
     * 与「调用方给了坏输入」——前者是债，后者是 bug。
     */
    public static final String UMIR_VERSION_UNSUPPORTED = "UMIR_VERSION_UNSUPPORTED";
    public static final String ARG_SELECTOR_SHAPE_UNIMPLEMENTED = "ARG_SELECTOR_SHAPE_UNIMPLEMENTED";
    public static final String ARG_SELECTOR_WITHOUT_DESCRIPTOR = "ARG_SELECTOR_WITHOUT_DESCRIPTOR";
    public static final String ARG_AT_TARGET_SHAPE_UNIMPLEMENTED = "ARG_AT_TARGET_SHAPE_UNIMPLEMENTED";
    public static final String ARG_AT_TARGET_WITHOUT_DESCRIPTOR = "ARG_AT_TARGET_WITHOUT_DESCRIPTOR";
    public static final String SELECTOR_SHAPE_UNIMPLEMENTED = "SELECTOR_SHAPE_UNIMPLEMENTED";
    public static final String ACCESSOR_FIELD_ABSENT = "ACCESSOR_FIELD_ABSENT";
    public static final String ACCESSOR_FIELD_DESCRIPTOR_MISMATCH = "ACCESSOR_FIELD_DESCRIPTOR_MISMATCH";
    public static final String ACCESSOR_STATIC_MISMATCH = "ACCESSOR_STATIC_MISMATCH";
    public static final String GENERATED_MEMBER_SKIPPED = "GENERATED_MEMBER_SKIPPED";
    public static final String INVOKER_METHOD_ABSENT = "INVOKER_METHOD_ABSENT";
    public static final String INVOKER_METHOD_DESCRIPTOR_MISMATCH = "INVOKER_METHOD_DESCRIPTOR_MISMATCH";
    public static final String INVOKER_STATIC_MISMATCH = "INVOKER_STATIC_MISMATCH";
    public static final String INVOKER_TARGET_ABSTRACT = "INVOKER_TARGET_ABSTRACT";
    public static final String INVOKER_FACTORY_SHAPE_UNSUPPORTED = "INVOKER_FACTORY_SHAPE_UNSUPPORTED";
    public static final String GENERATED_MEMBER_EXISTS = "GENERATED_MEMBER_EXISTS";
    public static final String GROUP_MIN_UNMET = "GROUP_MIN_UNMET";
    public static final String GROUP_MAX_EXCEEDED = "GROUP_MAX_EXCEEDED";

    // ---- 注解读不成计划：inject/InjectionRejectionCode 的全集 ----
    // 说明只写在 descriptions() 里一处：常量与标签各持一份，改名一次就会静默分叉。
    public static final String UNREADABLE_CLASS = "UNREADABLE_CLASS";
    public static final String MIXIN_ANNOTATION_MISSING = "MIXIN_ANNOTATION_MISSING";
    public static final String MIXIN_TARGETS_MISSING = "MIXIN_TARGETS_MISSING";
    public static final String UNMAPPED_ANNOTATION = "UNMAPPED_ANNOTATION";
    public static final String SELECTOR_MISSING = "SELECTOR_MISSING";
    public static final String SELECTOR_WITHOUT_DESCRIPTOR = "SELECTOR_WITHOUT_DESCRIPTOR";
    public static final String SELECTOR_MALFORMED = "SELECTOR_MALFORMED";
    public static final String AT_MISSING = "AT_MISSING";
    public static final String AT_KIND_UNKNOWN = "AT_KIND_UNKNOWN";
    public static final String AT_CUSTOM_INJECTION_POINT_UNSUPPORTED = "AT_CUSTOM_INJECTION_POINT_UNSUPPORTED";
    public static final String AT_SLICE_SELECTION_UNSUPPORTED = "AT_SLICE_SELECTION_UNSUPPORTED";
    public static final String SLICE_ARRAY_UNSUPPORTED = "SLICE_ARRAY_UNSUPPORTED";
    public static final String AT_KIND_UNSUPPORTED = "AT_KIND_UNSUPPORTED";
    public static final String AT_TARGET_MISSING = "AT_TARGET_MISSING";
    public static final String AT_TARGET_MALFORMED = "AT_TARGET_MALFORMED";
    public static final String AT_TARGET_UNEXPECTED = "AT_TARGET_UNEXPECTED";
    public static final String AT_ELEMENT_UNSUPPORTED = "AT_ELEMENT_UNSUPPORTED";
    public static final String ELEMENT_UNSUPPORTED = "ELEMENT_UNSUPPORTED";
    public static final String ACCESSOR_FIELD_MISSING = "ACCESSOR_FIELD_MISSING";
    public static final String ACCESSOR_SHAPE_UNSUPPORTED = "ACCESSOR_SHAPE_UNSUPPORTED";
    public static final String AT_CONSTANT_DISCRIMINATOR_MISSING = "AT_CONSTANT_DISCRIMINATOR_MISSING";
    public static final String CONSTANT_DISCRIMINATOR_CONFLICT = "CONSTANT_DISCRIMINATOR_CONFLICT";
    public static final String CONSTANT_ZERO_CONDITION_UNSUPPORTED = "CONSTANT_ZERO_CONDITION_UNSUPPORTED";
    public static final String INVOKER_TARGET_NAME_MISSING = "INVOKER_TARGET_NAME_MISSING";
    public static final String GROUP_CONSTRAINT_INVALID = "GROUP_CONSTRAINT_INVALID";
    public static final String SLICE_ELEMENT_UNSUPPORTED = "SLICE_ELEMENT_UNSUPPORTED";
    public static final String TARGET_CLASS_NOT_IN_VERSION = "TARGET_CLASS_NOT_IN_VERSION";
    public static final String TARGET_CLASS_NOT_INDEXED = "TARGET_CLASS_NOT_INDEXED";
    public static final String TARGET_METHOD_ABSENT = "TARGET_METHOD_ABSENT";
    /** 宿主成员存在但没有方法体（abstract/native：没有 Code 属性），没有可注入的指令。 */
    public static final String TARGET_METHOD_WITHOUT_BODY = "TARGET_METHOD_WITHOUT_BODY";

    // ---- 实参族：inject/arg/ArgRefusalCode 原先只在枚举里、台账里没有一条 ----
    // 这些码的产出点在 ArgInjectionParser / ArgPointResolver（每条都抛一处），但产出的是 code.name() 这个
    // 裸字符串：报表按码聚合时它们全是「未登记码」。它们是**单条注入计划没被翻成 ArgPlan** 的原因，制品照常
    // 加载，所以落台账族而不是制品级拒绝表。常量名与枚举值逐字同名，产出点由 InjectionEngine#ledgerCodeOf 引用。
    public static final String ARG_INDEX_NEGATIVE = "ARG_INDEX_NEGATIVE";
    public static final String ARG_INDEX_OUT_OF_RANGE = "ARG_INDEX_OUT_OF_RANGE";
    public static final String ARG_INDEX_TYPE_MISMATCH = "ARG_INDEX_TYPE_MISMATCH";
    public static final String ARG_INDEX_NOT_FOUND = "ARG_INDEX_NOT_FOUND";
    public static final String ARG_INDEX_AMBIGUOUS = "ARG_INDEX_AMBIGUOUS";
    public static final String INVOCATION_HAS_NO_ARGUMENTS = "INVOCATION_HAS_NO_ARGUMENTS";
    public static final String HANDLER_SHAPE_UNSUPPORTED = "HANDLER_SHAPE_UNSUPPORTED";
    public static final String VARIABLE_PRINT_UNSUPPORTED = "VARIABLE_PRINT_UNSUPPORTED";
    public static final String VARIABLE_ORDINAL_NEGATIVE = "VARIABLE_ORDINAL_NEGATIVE";
    public static final String VARIABLE_INDEX_NEGATIVE = "VARIABLE_INDEX_NEGATIVE";
    public static final String VARIABLE_ORDINAL_WITHOUT_LVT = "VARIABLE_ORDINAL_WITHOUT_LVT";
    public static final String VARIABLE_ORDINAL_NOT_FOUND = "VARIABLE_ORDINAL_NOT_FOUND";
    public static final String VARIABLE_INDEX_WITHOUT_LVT = "VARIABLE_INDEX_WITHOUT_LVT";
    public static final String VARIABLE_INDEX_NOT_FOUND = "VARIABLE_INDEX_NOT_FOUND";
    public static final String VARIABLE_INDEX_TYPE_MISMATCH = "VARIABLE_INDEX_TYPE_MISMATCH";
    /** {@code @ModifyVariable.index} 指到方法槽空间之外：这个槽号在那个方法里根本不存在。 */
    public static final String VARIABLE_INDEX_OUT_OF_RANGE = "VARIABLE_INDEX_OUT_OF_RANGE";
    /** 注入点处栈帧与局部变量表都有确定答案却不同：加载器内部两套校验结论不一致。 */
    public static final String VARIABLE_FRAME_CONFLICTS_WITH_LVT = "VARIABLE_FRAME_CONFLICTS_WITH_LVT";
    /** 分析器在目标方法或该指令上取不到帧：交叉校验做不了，不按局部变量表单边继续。 */
    public static final String VARIABLE_FRAME_UNVERIFIABLE = "VARIABLE_FRAME_UNVERIFIABLE";
    public static final String VARIABLE_INDEX_THIS = "VARIABLE_INDEX_THIS";
    public static final String VARIABLE_NAME_WITHOUT_LVT = "VARIABLE_NAME_WITHOUT_LVT";
    public static final String VARIABLE_NAME_NOT_FOUND = "VARIABLE_NAME_NOT_FOUND";
    public static final String VARIABLE_NAME_AMBIGUOUS = "VARIABLE_NAME_AMBIGUOUS";
    public static final String VARIABLE_IMPLICIT_AMBIGUOUS = "VARIABLE_IMPLICIT_AMBIGUOUS";
    public static final String VARIABLE_IMPLICIT_WITHOUT_LVT = "VARIABLE_IMPLICIT_WITHOUT_LVT";
    public static final String VARIABLE_IMPLICIT_NOT_FOUND = "VARIABLE_IMPLICIT_NOT_FOUND";
    public static final String VARIABLE_OUT_OF_SCOPE = "VARIABLE_OUT_OF_SCOPE";
    public static final String AT_CONSTANT_DISCRIMINATOR_CONFLICT = "AT_CONSTANT_DISCRIMINATOR_CONFLICT";
    public static final String AT_CONSTANT_ZERO_CONDITION_UNSUPPORTED = "AT_CONSTANT_ZERO_CONDITION_UNSUPPORTED";
    public static final String POINT_REQUIRE_UNMET = "POINT_REQUIRE_UNMET";
    public static final String POINT_EXPECT_MISMATCH = "POINT_EXPECT_MISMATCH";
    public static final String POINT_UNMATCHED = "POINT_UNMATCHED";
    public static final String POINT_ORDINAL_OUT_OF_RANGE = "POINT_ORDINAL_OUT_OF_RANGE";
    public static final String POINT_NOT_UNIQUE = "POINT_NOT_UNIQUE";
    public static final String POINT_SHIFT_OUT_OF_RANGE = "POINT_SHIFT_OUT_OF_RANGE";

    // ---- 计划没落进字节码：inject/injectAt/TransformRejectionCode 的全集（与上一族同名的码不重复声明）----
    public static final String HOST_UNREADABLE = "HOST_UNREADABLE";
    public static final String TARGET_CLASS_MISMATCH = "TARGET_CLASS_MISMATCH";
    public static final String TARGET_METHOD_ABSENT_IN_CLASS = "TARGET_METHOD_ABSENT_IN_CLASS";
    public static final String KIND_UNSUPPORTED = "KIND_UNSUPPORTED";
    public static final String AT_TARGET_ABSENT_IN_METHOD = "AT_TARGET_ABSENT_IN_METHOD";
    public static final String SLICE_ENDPOINT_UNMATCHED = "SLICE_ENDPOINT_UNMATCHED";
    public static final String INJECT_HEAD_IN_CONSTRUCTOR_UNSUPPORTED = "INJECT_HEAD_IN_CONSTRUCTOR_UNSUPPORTED";
    public static final String SLICE_ENDPOINT_NOT_UNIQUE = "SLICE_ENDPOINT_NOT_UNIQUE";
    public static final String SLICE_REVERSED = "SLICE_REVERSED";
    public static final String INJECT_OUTPUT_BYTECODE_INVALID = "INJECT_OUTPUT_BYTECODE_INVALID";

    /**
     * 目标类的<b>原始字节</b>本身就通不过校验器：栈不平衡、执行会落到方法尾外——改之前就是坏的。
     *
     * <p>与 {@link #INJECT_OUTPUT_BYTECODE_INVALID} <b>并列且语义相反</b>，两者不许合成一句：
     * 那一条说「我们的改写把字节写坏了」，责任在我们；这一条说「我们拿到它的时候它已经坏了」，
     * 要改的是制品自己的字节。合成一句的后果是同一句「我们把它改坏了」被用在一个相反的事实上——
     * 玩家会以为是加载器坏了，而实际是制品的问题，且最该修的人（模组作者）永远看不到这条。
     *
     * <p>归因 {@code MOD_DEFECT}。判它是哪一档的正面证据是「改写前对输入做过一次校验、那一次就没过」，
     * 不是「输出校验失败」——后者分不出是谁写坏的。
     */
    public static final String INJECT_INPUT_BYTECODE_INVALID = "INJECT_INPUT_BYTECODE_INVALID";
    public static final String INJECT_HANDLER_PARAMETERS_MISMATCH = "INJECT_HANDLER_PARAMETERS_MISMATCH";
    public static final String INJECT_CAPTURE_SLOT_REWRITTEN = "INJECT_CAPTURE_SLOT_REWRITTEN";
    public static final String INJECT_LOCALS_WITHOUT_LVT = "INJECT_LOCALS_WITHOUT_LVT";
    public static final String INJECT_LOCALS_SIGNATURE_UNMATCHED = "INJECT_LOCALS_SIGNATURE_UNMATCHED";
    public static final String INJECT_LOCALS_EMPTY_FRAME = "INJECT_LOCALS_EMPTY_FRAME";
    public static final String INJECT_LOCALS_PRINT_ONLY = "INJECT_LOCALS_PRINT_ONLY";
    /** 上游 {@code CAPTURE_FAILEXCEPTION} 的结局：本地捕获失败时上游会生成「一调就抛」的桩，
     *  我们把失败留在变换期（注入不落地，而不是让玩家长到运行期才撞 InjectionError）。 */
    public static final String INJECT_LOCALS_FAIL_EXCEPTION = "INJECT_LOCALS_FAIL_EXCEPTION";
    /** 上游 {@code @ModifyValue} 这一类改写我们还没实现：这条注入不落地，但类与其余注入照常。 */
    public static final String MODIFY_VALUE_UNIMPLEMENTED = "MODIFY_VALUE_UNIMPLEMENTED";
    public static final String HANDLER_NOT_STATIC = "HANDLER_NOT_STATIC";
    public static final String HANDLER_NOT_ACCESSIBLE = "HANDLER_NOT_ACCESSIBLE";
    public static final String INJECT_HANDLER_SHAPE_UNSUPPORTED = "INJECT_HANDLER_SHAPE_UNSUPPORTED";
    public static final String FRAME_HIERARCHY_UNRESOLVED = "FRAME_HIERARCHY_UNRESOLVED";
    public static final String CANCELLABLE_RETURN_VALUE_UNSUPPORTED = "CANCELLABLE_RETURN_VALUE_UNSUPPORTED";
    public static final String REDIRECT_AT_KIND_UNSUPPORTED = "REDIRECT_AT_KIND_UNSUPPORTED";
    public static final String INSTANCE_HANDLER_IN_STATIC_TARGET = "INSTANCE_HANDLER_IN_STATIC_TARGET";
    public static final String CONSTANT_HANDLER_SHAPE_UNSUPPORTED = "CONSTANT_HANDLER_SHAPE_UNSUPPORTED";
    public static final String CONSTANT_HANDLER_CAPTURE_MISMATCH = "CONSTANT_HANDLER_CAPTURE_MISMATCH";
    public static final String CONSTANT_INSTANCEOF_HANDLER_UNSUPPORTED = "CONSTANT_INSTANCEOF_HANDLER_UNSUPPORTED";
    public static final String CONSTANT_POINT_UNSUPPORTED = "CONSTANT_POINT_UNSUPPORTED";
    public static final String REDIRECT_INIT_UNSUPPORTED = "REDIRECT_INIT_UNSUPPORTED";
    public static final String REDIRECT_HANDLER_DESCRIPTOR_MISMATCH = "REDIRECT_HANDLER_DESCRIPTOR_MISMATCH";
    public static final String HANDLER_COERCION_UNSUPPORTED = "HANDLER_COERCION_UNSUPPORTED";
    public static final String REDIRECT_REQUIRE_UNMET = "REDIRECT_REQUIRE_UNMET";
    public static final String REDIRECT_EXPECT_MISMATCH = "REDIRECT_EXPECT_MISMATCH";
    public static final String REDIRECT_HANDLER_CAPTURE_MISMATCH = "REDIRECT_HANDLER_CAPTURE_MISMATCH";
    public static final String ARG_POINT_UNMATCHED = "ARG_POINT_UNMATCHED";
    public static final String ARG_HANDLER_NOT_STATIC = "ARG_HANDLER_NOT_STATIC";
    public static final String ARG_INSTANCE_HANDLER_UNIMPLEMENTED = "ARG_INSTANCE_HANDLER_UNIMPLEMENTED";
    public static final String ARG_HANDLER_DESCRIPTOR_MISMATCH = "ARG_HANDLER_DESCRIPTOR_MISMATCH";
    public static final String MERGE_CLASS_TABLE_UNREADABLE = "MERGE_CLASS_TABLE_UNREADABLE";
    public static final String OVERWRITE_HANDLER_SIGNATURE_MISMATCH = "OVERWRITE_HANDLER_SIGNATURE_MISMATCH";
    public static final String OVERWRITE_SHADOW_MEMBER_ABSENT = "OVERWRITE_SHADOW_MEMBER_ABSENT";
    public static final String OVERWRITE_SUPER_CALL_UNSUPPORTED = "OVERWRITE_SUPER_CALL_UNSUPPORTED";
    public static final String MERGE_MIXIN_UNREADABLE = "MERGE_MIXIN_UNREADABLE";
    public static final String MERGE_SHADOW_MEMBER_ABSENT = "MERGE_SHADOW_MEMBER_ABSENT";
    public static final String MERGE_MEMBER_ABSENT = "MERGE_MEMBER_ABSENT";
    public static final String OUTPUT_MEMBER_NAME_ILLEGAL = "OUTPUT_MEMBER_NAME_ILLEGAL";
    public static final String MERGE_SELF_TYPE_REFERENCE = "MERGE_SELF_TYPE_REFERENCE";
    public static final String MERGE_STATIC_INIT_UNIMPLEMENTED = "MERGE_STATIC_INIT_UNIMPLEMENTED";
    public static final String MERGE_FINAL_FIELD_WRITE = "MERGE_FINAL_FIELD_WRITE";
    public static final String HOST_FIELD_FINAL_DROPPED = "HOST_FIELD_FINAL_DROPPED";

    /**
     * 我们把一个<b>字段</b>装配到了原版类上（Forge 补丁形态的字段：上游在原版类上补了这个槽）。
     *
     * <p>这是「我们做的一件事」，不是拒绝——所以进记录码这一族，不进拒绝码族。记录的用途只有一个：
     * 字段与方法不一样，方法落地之后模组那次调用能解析；字段落地之后「模组能读到它」与「它一直是默认值」
     * 在日志里长得一样，没有这一行就说不清补了哪个槽、它从表里哪一行来。
     *
     * <p>detail 必须点名 {@code 类#字段(描述符)} 与来源行（目标类 + donor 标签），
     * 否则读日志的人只看到「某个类被补过」，与「什么都没记」等价。
     */
    public static final String PATCHED_FIELD_APPLIED = "PATCHED_FIELD_APPLIED";

    /**
     * 配对注入的**写侧**落不上，改为在上游原位置补写了那个字段。
     *
     * <p>这是**我们做的一件事**，不是一次放弃——与 {@link #HOST_FIELD_FINAL_DROPPED} 同族：
     * 写侧注入点没匹配上（模组给的那张形状与我们看到的对不上），我们没有整条放弃，而是在上游原本的
     * 写位置补了同一条赋值。落进台账是为了「玩家看到的那次写入到底是谁写的」可查，
     * 而不是进拒绝桶——制品照常加载。
     *
     * <p>detail 必须点名三样：{@code mixin#字段}、触发回退时我们自己产出的拒码、以及补写的落点，
     * 少一样就分不清「我们补上了」和「我们悄悄跳过了」。
     */
    public static final String PAIRED_WRITE_FALLBACK_APPLIED = "PAIRED_WRITE_FALLBACK_APPLIED";
    public static final String MERGE_INSTANCE_HANDLER_IN_STATIC_METHOD = "MERGE_INSTANCE_HANDLER_IN_STATIC_METHOD";

    /**
     * 合入宿主方法体的字节**引用了模组侧宿主访问不到的类型**。
     *
     * <p>五档「搬不了」的共同结局：静态状态、接口与注解、实例外泄、跨类私有成员、命名空间未对齐——
     * 那五档里任何一档成立，合入后的字节都会指向一个宿主看不见的类型，defineClass 之后第一次用到就
     * {@code NoClassDefFoundError} / {@code IllegalAccessError}，而报错指向那行字节、不指向这一格。
     *
     * <p><b>为什么不复用 {@link #MERGE_SELF_TYPE_REFERENCE}</b>：那个码讲「自引用」——引用的是混入类自己；
     * 这个讲「引用的是别人的类型、而我们访问不到」。合成一个码，报表按码聚合时两件事会混成一桶，
     * 一条具体失败一个具体码。
     */
    public static final String MERGE_FOREIGN_TYPE_INACCESSIBLE = "MERGE_FOREIGN_TYPE_INACCESSIBLE";

    /**
     * 校验器判不了这份改写：它拿到的类表里没有这条方法引用到的类型。
     *
     * <p>与 {@code INJECT_OUTPUT_BYTECODE_INVALID} 分开放：那个码说「我们的改写把字节写坏了」，
     * 这条说「我们没把类型交给校验器」。修复动作不同（改变换 vs 补类表），读的人也不同。
     */
    public static final String INJECTION_OUTPUT_UNVERIFIABLE_TYPE_ABSENT = "INJECTION_OUTPUT_UNVERIFIABLE_TYPE_ABSENT";

    /**
     * 带 plugin 的 mixin 配置：应不应用由插件在运行期决定，静态判不了。
     *
     * <p>记「我们没看清」，不记成做了、也不记成没做。
     */
    public static final String MIXIN_PLUGIN_GATED_UNKNOWN = "MIXIN_PLUGIN_GATED_UNKNOWN";

    /**
     * 目标类是<b>参评集制品自己的类</b>，而这次装配没有它的装载口：改写的字节没有任何加载器会拿去定义。
     *
     * <p>为什么必须单独一枚码：这种条目的改写是真的算出来了，从前也记 {@code APPLIED}——可模组自己的类走
     * 的是 child-first 路径，直接读 jar 原字节，于是「台账说已落地、运行期用的是原字节」。症状出现在模组的
     * 渲染线程里（{@code NullPointerException} / {@code AbstractMethodError}，栈顶全在模组自己的包下），
     * 看起来像模组坏了，实际是我们在交付缝上把字节丢了。
     *
     * <p>口径：<b>要么真装进去、要么带码拒绝</b>。装配层接上装载口（{@code Targets#modClassSink}）时正常落地；
     * 没接上就一条一行记这里，绝不再写 {@code APPLIED}。
     */
    public static final String MIXIN_TARGET_MOD_CLASS_UNSINKED = "MIXIN_TARGET_MOD_CLASS_UNSINKED";

    /**
     * 别名条目（「一份代码两个名字」）的主副本自己没落地：别名不许记 {@code APPLIED}。
     *
     * <p>别名分支的语义是「这段代码已经由主副本写进宿主了，本条只映射一个 API 名」。主副本没落地时
     * 那句话就是假的：宿主里既没有主副本也没有本条，而台账写着两条都生效。玩家少的功能与「已生效」的
     * 记录正好相反，事后没有任何一处能查出来。
     */
    public static final String INJECT_ALIAS_PRIMARY_NOT_APPLIED = "INJECT_ALIAS_PRIMARY_NOT_APPLIED";

    /**
     * 同一落点上有多条来自<b>不同</b> mixin 的注入，而上游全序键算不出来（类级/配置级 priority 与登记序缺失）。
     *
     * <p>上游 0.8.5 按 {@code @Mixin} 优先级应用，priority 相同再按配置登记序；两者都拿不到时先后就没有定义。
     * 这时按处理器名字母序落地是「碰运气」——{@code @Inject} 是谁先取消谁、{@code @Redirect} 是谁包着谁，
     * 顺序错了不报错、只在第一帧之后错位。所以这里带码拒绝并出一条见证，不许静默取一个顺序。
     */
    public static final String MIXIN_ORDER_KEY_UNRESOLVED = "MIXIN_ORDER_KEY_UNRESOLVED";

    /**
     * MixinExtras 的某一族要把落点包成 {@code Operation}，而运行期类型
     * {@code com/llamalad7/mixinextras/injector/wrapoperation/Operation} 不在这次注入的类表里。
     *
     * <p>为什么单独一枚码：写出去就是「引用了一个不存在的类」的字节，症状会在运行期长成模组崩溃。
     * 与 {@code KIND_UNSUPPORTED} 分开，是因为修复动作完全不同——那一枚是「我们没写这段变换」，
     * 这一枚是「变换写好了，但这次没看到那个类型」，要查的是类集合有没有把制品嵌套 jar 收进来。
     */
    public static final String MIXIN_EXTRAS_RUNTIME_TYPE_ABSENT = "MIXIN_EXTRAS_RUNTIME_TYPE_ABSENT";

    /**
     * MixinExtras {@code @ModifyArgs} 要交给处理器一个 {@code Args} 载体，而这个类型不在类表里，
     * 载体子类因此造不出来。
     *
     * <p>与 {@link #MIXIN_EXTRAS_RUNTIME_TYPE_ABSENT} 同族（都是「依赖的运行期类型这次没看到」），
     * 但修复动作是另一处：上游 {@code Args} 的构造器是 {@code protected}，我们靠生成子类交付，
     * 缺了垫片就没有可继承的父类。
     */
    public static final String MIXIN_EXTRAS_CARRIER_UNCONSTRUCTIBLE = "MIXIN_EXTRAS_CARRIER_UNCONSTRUCTIBLE";

    /** 全部记录码，顺序固定；{@link #all()}、{@link #describe(String)} 与 {@link #isLedgerCode(String)} 都读这一份。 */
    private static final Map<String, String> DESCRIPTIONS = descriptions();

    private LedgerCodes() {}

    private static Map<String, String> descriptions() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put(TARGET_MEMBER_AMBIGUOUS, "目标成员命中多条，无法判定落点");
        map.put(TARGET_MEMBER_UNRESOLVED, "目标成员在宿主里找不到");
        map.put(TARGET_MEMBER_NOT_INDEXED,
                "本次输入里没有目标类的字节，判不了这个成员在不在：记加载器没看清，不记到模组头上");
        map.put(TARGET_OVERRIDE_AMBIGUOUS, "覆写归位命中多条父实现");
        map.put(TARGET_CLASS_ABSENT, "目标类不在宿主里");
        map.put(TARGET_PROVIDED_BY_PLATFORM, "目标由平台提供，加载器不注入");
        map.put(SKIPPED_OPTIONAL_TARGET, "可选目标缺席，按上游语义跳过");
        map.put(MIXIN_PLUGIN_GATED_UNKNOWN,
                "该 mixin 的应用由配置 plugin 在运行期决定，静态判不了：记加载器没看清，不记成做了、也不记成没做");
        map.put(MIXIN_TARGET_MOD_CLASS_UNSINKED,
                "目标类是参评集制品自己的类，而本次装配没有它的装载口：改写算出来了，但没有任何加载器会拿这份字节去定义它");
        map.put(INJECT_ALIAS_PRIMARY_NOT_APPLIED,
                "别名条目的主副本自己没落地：本条不写字节，也就不许记 APPLIED（一份代码两个名字要求那份代码真的在宿主里）");
        map.put(MIXIN_EXTRAS_RUNTIME_TYPE_ABSENT,
                "这一族注入要把落点包成一个运行时对象，而加载器这次没看到那个类型：注入没有写，功能缺席");
        map.put(MIXIN_EXTRAS_CARRIER_UNCONSTRUCTIBLE,
                "这一族注入要把整组实参交给处理器，而承载实参的那个类型加载器这次没看到：注入没有写，功能缺席");
        map.put(MIXIN_ORDER_KEY_UNRESOLVED,
                "同一落点多条不同 mixin 的注入，上游全序键（priority、配置登记序）算不出来：不按处理器顺序碰运气，这条不落地");
        map.put(HANDLER_ABSENT, "处理器方法不存在");
        map.put(HANDLER_OWNER_UNAVAILABLE, "处理器 owner 类拿不到");
        map.put(OVERWRITE_TARGET_ALREADY_REPLACED, "同一落点已被另一条计划写过");
        map.put(INJECTION_REQUIRE_COUNT_UNMET, "匹配数没达到 require");
        map.put(ARG_TRANSFORM_UNIMPLEMENTED, "参数变换在 v1 未实现");
        map.put(SHADOW_MEMBER_ABSENT, "@Shadow 声明的成员不存在");
        map.put(INJECT_LANDING_CONFLICT, "两条 {@code @Redirect} 落在**同一个落点**上（身份键全同）");
        map.put(INJECT_LANDING_PLAYER_CHOSEN, "同一落点两条代码不同的注入，玩家已选另一条：这一条不写字节（选择已落盘）");
        map.put(MEMBER_PROJECTION_UNAVAILABLE, "成员选择器是 SRG 名，而成员级投影没给出宿主命名空间里的对照");
        map.put(HOST_BYTES_INDEX_SKELETON, "目标类的字节是「索引骨架」：只保签名与成员表，方法没有 Code 属性");
        map.put(INJECT_PLAN_UNRESOLVED_AT_ARBITRATION, "走到落点仲裁时，这条计划还没有目标描述符");
        map.put(INJECTION_CLASS_ROLLED_BACK, "这一条本来已经写出字节，但同一个类里另一条注入的要求没满足，整类回退，字节被丢弃");
        map.put(INJECTION_ALLOW_COUNT_EXCEEDED, "注解用 {@code allow} 允许的匹配处数被超过（上游 javadoc：「至多这么多处注入点」）");
        map.put(INJECTION_EXPECT_COUNT_MISMATCH, "注解用 {@code expect} 断言的匹配处数对不上（上游 javadoc：「断言此处应当有几次匹配」）");
        map.put(CLIENT_RENDER_TYPE_PATCH_ABSENT, "Forge 补丁形态的静态成员没能追加到原版类上");
        map.put(DONOR_MEMBER_SHAPE_MISMATCH, "补丁成员在 donor 里同名但描述符不一致（命名空间未投影）");
        map.put(MODINFO_UNIMPLEMENTED, "垫片的 IModInfo 面还有成员未实现：这是加载器没读那一项，不是模组没写");
        map.put(MODINFO_DEPENDENCY_RANGE_UNREADABLE, "依赖的版本范围串读不懂（指向转换产物里那条范围，不是「没有限制」）");
        map.put(UMIR_VERSION_UNSUPPORTED, "这份中间表示的版本加载器不认识：不猜它属于哪一版，也不降级到最像的那份 schema");
        map.put(ARG_SELECTOR_SHAPE_UNIMPLEMENTED, "实参族注解的选择器是合法形态（带量词或正则，{@code name*}、{@code /pattern/}），");
        map.put(ARG_SELECTOR_WITHOUT_DESCRIPTOR, "实参族注解的选择器是合法的不带描述符形态（{@code tick}、{@code <init>}、{@code Owne");
        map.put(ARG_AT_TARGET_SHAPE_UNIMPLEMENTED, "实参族注解的 {@code @At(target=…)} 是合法形态（带量词或正则，{@code name*}、{@co");
        map.put(ARG_AT_TARGET_WITHOUT_DESCRIPTOR, "实参族注解的 {@code @At(target=…)} 是合法的不带描述符形态（{@code mix}、{@code ");
        map.put(SELECTOR_SHAPE_UNIMPLEMENTED, "选择器是合法的量词/正则形态（{@code name*}、{@code name+}、{@code *}、{@code ");
        map.put(ACCESSOR_FIELD_ABSENT, "{@code @Accessor} 的目标类自己没有声明这个字段（上游只在目标类自身的成员表里找）");
        map.put(ACCESSOR_FIELD_DESCRIPTOR_MISMATCH, "{@code @Accessor} 的目标字段名字在、描述符不同；定位口径是名字 + 描述符，不按名字单独匹配");
        map.put(ACCESSOR_STATIC_MISMATCH, "{@code @Accessor} 的处理器是 static，而目标字段是实例字段（上游 {@code checkMod");
        map.put(GENERATED_MEMBER_SKIPPED, "生成式成员的桥方法没有写入：目标类已经声明了同名同描述符的方法，接口已被既有成员满足");
        map.put(INVOKER_METHOD_ABSENT, "{@code @Invoker} 的目标类自己没有声明这个目标方法");
        map.put(INVOKER_METHOD_DESCRIPTOR_MISMATCH, "{@code @Invoker} 的目标方法名字在、描述符不同；转发要求描述符逐字一致");
        map.put(INVOKER_STATIC_MISMATCH, "{@code @Invoker} 的处理器是 static，而目标方法是实例方法（上游 {@code checkModi");
        map.put(INVOKER_TARGET_ABSTRACT, "{@code @Invoker} 的目标方法是 abstract：目标类自己不提供可调用的落点");
        map.put(INVOKER_FACTORY_SHAPE_UNSUPPORTED, "{@code @Invoker} 指向构造器，但处理器不是 static，或返回值不是目标类类型");
        map.put(GENERATED_MEMBER_EXISTS, "要生成的桥方法与目标类既有成员同名同描述符：不覆盖既有成员");
        map.put(GROUP_MIN_UNMET, "{@code @Group} 要求组内至少落成 N 处，实际不足（上游 {@code InjectorGroupInfo");
        map.put(GROUP_MAX_EXCEEDED, "{@code @Group} 允许组内至多落成 N 处，实际超出（上游同方法的 {@code total > max} ");

    // 记录码全表：上面两族逐条登记在这里，报表按码聚合时只认这一份。
        map.put(UNREADABLE_CLASS, "混入类的字节加载器读不动（ASM 解析失败），这个类里声明的注入一条都没被看见");
        map.put(MIXIN_ANNOTATION_MISSING, "类上没有 @Mixin，注入目标类无从确定，这个类里的声明全部放弃");
        map.put(MIXIN_TARGETS_MISSING, "@Mixin 既没写 value 也没写 targets，不知道要改哪个类");
        map.put(UNMAPPED_ANNOTATION, "出现加载器没有解析器的注入注解（类级/字段级/方法级），这条声明不生效");
        map.put(SELECTOR_MISSING, "注入注解没写 method，不知道该注入哪个方法；不推断默认值");
        map.put(SELECTOR_WITHOUT_DESCRIPTOR, "方法选择器只给了名字没给描述符（如 tick）：上游按名字匹配全部重载，加载器的落点只有一维，这条不注入");
        map.put(SELECTOR_MALFORMED, "方法选择器的括号写法不合法（如 tick( 或 tick()），读不成名字加描述符");
        map.put(AT_MISSING, "注入注解没写 @At，变换层同样不替它猜 HEAD");
        map.put(AT_KIND_UNKNOWN, "@At 的值既不在注入点词表里也不像类名：多半是模组在自己的 Mixin 插件里注册的注入点，加载器不执行模组插件，拿不到它的语义");
        map.put(AT_CUSTOM_INJECTION_POINT_UNSUPPORTED, "@At 直接写了自定义注入点的全限定类名：加载器不实例化模组的注入点实现，这条不注入");
        map.put(AT_SLICE_SELECTION_UNSUPPORTED, "@At(slice=名字) 要在多条 @Slice 里按 id 挑一条，加载器只承载单条，挑不中就不注入");
        map.put(SLICE_ARRAY_UNSUPPORTED, "注解上的 slice 写成了数组，加载器只承载一条，分不清该按哪一段范围搜索");
        map.put(AT_KIND_UNSUPPORTED, "@At 的种类是已知的，但这条注解不接受它：拒绝，而不是挪到另一个注入点乱改");
        map.put(AT_TARGET_MISSING, "@At 的种类需要 target（要匹配的调用或字段），但没给");
        map.put(AT_TARGET_MALFORMED, "@At 的 target 不是 L<owner>;<name><descriptor> 形态，读不出要匹配哪条指令");
        map.put(AT_TARGET_UNEXPECTED, "@At 的种类不需要 target，却给了：两条来源互相矛盾，拒绝而不是替模组挑一条");
        map.put(AT_ELEMENT_UNSUPPORTED, "@At 上出现加载器没解释的元素（shift / by / args / slice），这个注入点不按原样执行");
        map.put(ELEMENT_UNSUPPORTED, "注解上出现加载器没解释的元素（例如 require 之外的某个写法、ModifyVariable 的 index），这条声明放弃");
        map.put(ACCESSOR_FIELD_MISSING, "@Accessor 既没写字段名，方法名也推不出目标字段");
        map.put(ACCESSOR_SHAPE_UNSUPPORTED, "@Accessor 的方法形状既不是 getter 也不是 setter");
        map.put(AT_CONSTANT_DISCRIMINATOR_MISSING, "@At(“CONSTANT”) 的 args 里一个常量判别式都没写，不知道要匹配哪个常量（上游此处硬失败）");
        map.put(CONSTANT_DISCRIMINATOR_CONFLICT, "@Constant 同时写了多个判别式，上游对此是硬失败，加载器也拒绝");
        map.put(CONSTANT_ZERO_CONDITION_UNSUPPORTED, "@Constant(expandZeroConditions) 要求把隐式零比较当常量改写，这一版没实现");
        map.put(INVOKER_TARGET_NAME_MISSING, "@Invoker 既没写目标名，方法名也推不出目标名");
        map.put(GROUP_CONSTRAINT_INVALID, "@Group 的 min/max 写了 0 或其它负值：上游只把 -1 当没声明、其余直接抛，加载器在解析期就拒绝");
        map.put(SLICE_ELEMENT_UNSUPPORTED, "@Slice 上出现加载器没解释的元素，这段范围按原样给不出来");
        map.put(TARGET_CLASS_NOT_IN_VERSION, "类名翻译之后确认：索引完整，而这个类在 1.20.1 里确实不存在——归模组写错，不是加载器没看见");
        map.put(TARGET_CLASS_NOT_INDEXED, "目标类的命名空间加载器侧索引没覆盖，判不了它到底存不存在：记加载器没看清，不记到模组头上");
        map.put(TARGET_METHOD_ABSENT, "宿主类存在，但没有这个成员：名字与描述符逐字段核对都不命中");
        // 实参族：一张注解为什么没有被翻成一条可执行的 ArgPlan（单条计划不落地，制品照常加载）。
        map.put(ARG_INDEX_NEGATIVE, "@ModifyArg.index 小于 -1：上游没有这个语义，注解原值就是证据");
        map.put(ARG_INDEX_OUT_OF_RANGE, "显式 index 超出被调用方法接收的实参个数");
        map.put(ARG_INDEX_TYPE_MISMATCH, "显式 index 指向的形参类型与处理器返回类型不一致");
        map.put(ARG_INDEX_NOT_FOUND, "index=-1 的自动模式找不到与处理器返回类型相同的形参");
        map.put(ARG_INDEX_AMBIGUOUS, "index=-1 的自动模式有多个同类型形参，无法替模组挑一个（须显式给 index）");
        map.put(INVOCATION_HAS_NO_ARGUMENTS, "被注入的调用没有实参，@ModifyArg 无实参可改");
        map.put(HANDLER_SHAPE_UNSUPPORTED, "处理器方法的参数表或返回类型与注解语义不符");
        map.put(VARIABLE_PRINT_UNSUPPORTED, "@ModifyVariable.print=true 是只打印局部变量表的调试模式，这一版不产生注入");
        map.put(VARIABLE_ORDINAL_NEGATIVE, "@ModifyVariable.ordinal 小于 -1：上游没有这个语义");
        map.put(VARIABLE_INDEX_NEGATIVE, "@ModifyVariable.index 小于 -1：上游没有这个语义");
        map.put(VARIABLE_ORDINAL_WITHOUT_LVT, "目标方法没有局部变量表，按序号捕获局部变量这一版判不了（加载器侧缺口）");
        map.put(VARIABLE_ORDINAL_NOT_FOUND, "目标方法的局部变量表里没有第 ordinal 个同类型变量");
        map.put(VARIABLE_INDEX_WITHOUT_LVT, "目标方法没有局部变量表，非形参槽位的 index 无法核对类型（加载器侧缺口）");
        map.put(VARIABLE_INDEX_NOT_FOUND, "目标方法的局部变量表在给定槽位没有条目");
        map.put(VARIABLE_INDEX_TYPE_MISMATCH, "给定槽位的变量类型与处理器捕获类型不一致");
        map.put(VARIABLE_INDEX_THIS, "非静态方法上的 index=0 是 this，不是可捕获的局部变量");
        map.put(VARIABLE_NAME_WITHOUT_LVT, "目标方法没有局部变量表，按名字捕获这一版判不了（加载器侧缺口）");
        map.put(VARIABLE_NAME_NOT_FOUND, "局部变量表里没有名字命中且类型一致的变量");
        map.put(VARIABLE_NAME_AMBIGUOUS, "名字命中多个同类型变量，无法替模组挑一个");
        map.put(VARIABLE_IMPLICIT_AMBIGUOUS, "没有判别器时同类型局部变量不唯一，无法替模组挑一个");
        map.put(VARIABLE_IMPLICIT_WITHOUT_LVT, "没有判别器且目标方法没有局部变量表，无法证明捕获哪个变量（加载器侧缺口）");
        map.put(VARIABLE_IMPLICIT_NOT_FOUND, "没有判别器且目标方法里没有同类型变量");
        map.put(VARIABLE_OUT_OF_SCOPE, "选中的局部变量在某个注入点已经离开作用域");
        map.put(VARIABLE_INDEX_OUT_OF_RANGE, "注解要的局部变量槽号超出方法声明的槽空间：槽号按 this 占一槽、long/double 占两槽算");
        map.put(VARIABLE_FRAME_CONFLICTS_WITH_LVT, "加载器内部两套校验（局部变量表与栈帧）对同一槽位此刻的类型结论不一致，不按其中一边照做");
        map.put(VARIABLE_FRAME_UNVERIFIABLE, "分析器在目标方法或该指令上取不到栈帧，槽位类型无法交叉校验（加载器侧缺口）");
        map.put(TARGET_METHOD_WITHOUT_BODY, "宿主成员存在但没有方法体（abstract/native），没有可注入的指令");
        map.put(AT_CONSTANT_DISCRIMINATOR_CONFLICT, "@At(\"CONSTANT\") 的 args 同时写了多个判别式，上游 validateDiscriminator 是硬失败");
        map.put(AT_CONSTANT_ZERO_CONDITION_UNSUPPORTED, "args 里的 expandZeroConditions 要求把隐式零比较当常量，本层只认显式常量指令（加载器侧缺口）");
        map.put(POINT_REQUIRE_UNMET, "注入点匹配数不足注解要求的 require");
        map.put(POINT_EXPECT_MISMATCH, "注入点匹配数与注解断言的 expect 不符");
        map.put(POINT_UNMATCHED, "注入点查询在方法里一条指令都没匹配到");
        map.put(POINT_ORDINAL_OUT_OF_RANGE, "查询的 ordinal 超出实际匹配条数");
        map.put(POINT_NOT_UNIQUE, "查询的 :ONE 说明符要求恰好一条匹配，实际不是一条");
        map.put(POINT_SHIFT_OUT_OF_RANGE, "shift=BEFORE/AFTER 后越过了方法指令边界");
        map.put(HOST_UNREADABLE, "要改的宿主类字节读不动（ASM 解析失败），这条计划没有落地");
        map.put(TARGET_CLASS_MISMATCH, "计划的目标类与正在变换的类不是同一个，计划没有交给这个变换器执行");
        map.put(TARGET_METHOD_ABSENT_IN_CLASS, "宿主类里没有这个名字加描述符的方法，计划没有落点");
        map.put(KIND_UNSUPPORTED, "计划种类不归这个变换器管（例如把 @Redirect 的计划交给 @Inject 变换器）");
        map.put(AT_TARGET_ABSENT_IN_METHOD, "目标方法里没有匹配的指令（没有这个调用、没有 return，或方法体是空的）");
        map.put(SLICE_ENDPOINT_UNMATCHED, "@Slice 的某个端点在目标方法里一处都没匹配上，这段范围给不出来");
        map.put(INJECT_HEAD_IN_CONSTRUCTOR_UNSUPPORTED, "@Inject(HEAD) 打在构造器上：上游要额外处理 super 调用之前那一小段窗口，加载器没实现");
        map.put(SLICE_ENDPOINT_NOT_UNIQUE, "同一个 @Slice 端点在方法里匹配到多处候选，上游取第一条，加载器不猜：选哪一条没有依据就拒绝");
        map.put(SLICE_REVERSED, "@Slice 的 from 落在 to 之后，这段范围在方法里不成立");
        map.put(INJECT_OUTPUT_BYTECODE_INVALID, "加载器的改写让字节通不过校验器（栈不平衡、执行会落到方法尾外），这条注入被丢弃，类保持原样");
        map.put(INJECT_INPUT_BYTECODE_INVALID, "目标类的原始字节本身就通不过校验器：这条注入不做，类保持原样——"
                + "要改的是制品自己的字节，不是加载器的改写");
        map.put(INJECT_HANDLER_PARAMETERS_MISMATCH, "@Inject 处理器的形参与注解声明的形状对不上（cancellable、locals、capture 三个维度）");
        map.put(INJECT_CAPTURE_SLOT_REWRITTEN, "capture 声明要抓的局部变量槽在改写过程中被重写了，抓到的不是原作者要的那个值");
        map.put(INJECT_LOCALS_WITHOUT_LVT, "注解要按名字抓局部变量，而目标类没有 LocalVariableTable：名字与槽位对不上");
        map.put(INJECT_LOCALS_SIGNATURE_UNMATCHED, "按名字找到的局部变量在那一处活跃区间里的类型，与注解声明的不一致");
        map.put(INJECT_LOCALS_EMPTY_FRAME, "注入点的栈映射帧里没有可用的局部变量表，locals 的槽位索引无从解析");
        map.put(MODIFY_VALUE_UNIMPLEMENTED, "@ModifyValue 这一族改写还没实现：这条注入不落地，类与同一类的其余注入照常");
        map.put(INJECT_LOCALS_FAIL_EXCEPTION, "locals 捕获失败且注解声明的是 CAPTURE_FAILEXCEPTION：上游会生成一调用就抛的桩，加载器在变换期就停这一条注入（类本身保持原样，其余注入照常落地）");
        map.put(INJECT_LOCALS_PRINT_ONLY, "注解要求按 locals 抓变量，而这一版只把读到的结果打印出来、没有真的按它改写字节");
        map.put(HANDLER_NOT_STATIC, "处理器方法必须是 static，而它不是：调用点生成出来会缺少接收者");
        map.put(HANDLER_NOT_ACCESSIBLE, "处理器方法不可从落点访问（private 且不在同一个混入类里，或所在类不公开）");
        map.put(INJECT_HANDLER_SHAPE_UNSUPPORTED, "处理器方法的返回值或参数形状不是这条注解接受的那一种");
        map.put(FRAME_HIERARCHY_UNRESOLVED, "栈映射帧里的类型层级解析不了（类表缺这个类型的父链），判不了两帧是否兼容");
        map.put(CANCELLABLE_RETURN_VALUE_UNSUPPORTED, "cancellable 注入要给 CallbackInfoReturnable 设返回值，而目标方法的返回类型加载器这一版装不下");
        map.put(REDIRECT_AT_KIND_UNSUPPORTED, "@Redirect 的注入点种类不在它接受的范围内（只接受调用与字段访问这几类）");
        map.put(INSTANCE_HANDLER_IN_STATIC_TARGET, "目标方法是 static 而处理器是实例方法（或反过来），调用点生成不出来");
        map.put(CONSTANT_HANDLER_SHAPE_UNSUPPORTED, "@ModifyConstant 处理器的参数形状与目标常量的类型不符");
        map.put(CONSTANT_HANDLER_CAPTURE_MISMATCH, "@ModifyConstant 的 capture 声明与实际捕获到的局部变量对不上");
        map.put(CONSTANT_INSTANCEOF_HANDLER_UNSUPPORTED, "expandZeroConditions 下把 INSTANCEOF 当零比较改写的形态加载器没实现");
        map.put(CONSTANT_POINT_UNSUPPORTED, "@ModifyConstant 的注入点种类与判别式组合加载器没实现，这条常量改写没做");
        map.put(REDIRECT_INIT_UNSUPPORTED, "@Redirect 指向构造器调用：重定向要处理尚未初始化的对象，加载器没实现");
        map.put(REDIRECT_HANDLER_DESCRIPTOR_MISMATCH, "@Redirect 处理器的描述符与被重定向的调用或字段访问不符");
        map.put(HANDLER_COERCION_UNSUPPORTED, "处理器返回类型与落点类型之间需要一次装箱或拓宽，这次转换加载器没实现");
        map.put(REDIRECT_REQUIRE_UNMET, "@Redirect 声明 require=N，实际落到的处数不足 N");
        map.put(REDIRECT_EXPECT_MISMATCH, "@Redirect 声明 expect=N，实际处数对不上：作者写注解时看到的世界与加载器看到的不一样");
        map.put(REDIRECT_HANDLER_CAPTURE_MISMATCH, "@Redirect 的 capture 声明与实际捕获到的局部变量对不上");
        map.put(ARG_POINT_UNMATCHED, "@ModifyArg 一族的 @At 在目标方法里一处都没匹配上，这个参数没有被改写");
        map.put(ARG_HANDLER_NOT_STATIC, "@ModifyArg 一族的处理器必须是 static，而它不是");
        map.put(ARG_INSTANCE_HANDLER_UNIMPLEMENTED, "@ModifyArg 一族的实例处理器（要带 this 的写法）加载器没实现");
        map.put(ARG_HANDLER_DESCRIPTOR_MISMATCH, "@ModifyArg 处理器的描述符与目标参数的类型不符");
        map.put(MERGE_CLASS_TABLE_UNREADABLE, "合入 @Shadow 时要查的类表读不动，判不了成员在不在");
        map.put(OVERWRITE_HANDLER_SIGNATURE_MISMATCH, "@Overwrite 处理器的签名与被覆盖的方法不一致（上游要求逐字一致）");
        map.put(OVERWRITE_SHADOW_MEMBER_ABSENT, "@Overwrite 的方法体里引用的 @Shadow 成员在目标类里不存在");
        map.put(OVERWRITE_SUPER_CALL_UNSUPPORTED, "@Overwrite 的方法体里调了父类的同名方法（super.xxx），那种调用加载器还原不出来");
        map.put(MERGE_MIXIN_UNREADABLE, "混入类字节读不动，@Shadow 成员一条都合不进去");
        map.put(MERGE_SHADOW_MEMBER_ABSENT, "混入类声明的 @Shadow 成员在目标类与它的父类型里都不存在");
        map.put(MERGE_MEMBER_ABSENT, "混入类自己的方法或字段要合进目标类时找不到落点");
        map.put(OUTPUT_MEMBER_NAME_ILLEGAL, "改写后写进宿主的成员名不是合法 JVM 名（含 ( ) ; [ / . < > 或空白），一进 defineClass 就是 ClassFormatError：是加载器拼错了名字");
        map.put(MERGE_SELF_TYPE_REFERENCE, "混入成员里出现了指向混入类自身类型的引用，合入之后那个类型在运行期不存在");
        map.put(MERGE_STATIC_INIT_UNIMPLEMENTED, "混入类的静态初始化体用了局部变量槽，接进宿主 <clinit> 会与宿主那一段互相踩槽：这一档加载器没实现");
        map.put(MERGE_FINAL_FIELD_WRITE, "处理器要写宿主的 static final 字段，而 JVMS 只允许在该字段声明类自己的 <clinit> 里写：是加载器把这条写搬到了普通方法里");
        map.put(HOST_FIELD_FINAL_DROPPED, "按上游语义认下了模组的 @Shadow @Mutable：摎掉了宿主那条原版字段的 final（只动访问标志，不动字段值与方法体）");
        map.put(PATCHED_FIELD_APPLIED, "把一个字段装配到原版类上（Forge 补丁形态）：detail 点名 类#字段(描述符) 与来源行，说明这个槽是谁、从哪一行来的");
        map.put(PAIRED_WRITE_FALLBACK_APPLIED, "配对注入的写侧没落上，改在上游原位置补写了那个字段：写入照旧发生，但补的这一处要按台账里的 mixin#字段 与落点复核");
        map.put(MERGE_INSTANCE_HANDLER_IN_STATIC_METHOD, "要合入的实例成员落在 static 方法或字段的位置上，形状对不上");
        map.put(MERGE_FOREIGN_TYPE_INACCESSIBLE, "被合入宿主方法体的字节引用了模组侧宿主访问不到的类型（静态状态 / 接口与注解 / 实例外泄 / 跨类私有成员 / 命名空间未对齐五档之一），合入后第一次用到就会失败");

        map.put(INJECTION_OUTPUT_UNVERIFIABLE_TYPE_ABSENT, "校验器拿到的类表里没有这条引用指向的类型：加载器没把类型交进去，不是字节被写坏了");
        return Map.copyOf(map);
    }

    /**
     * 这个码是不是**记录码**（既不是制品级拒绝码，也不是记录事件码）。
     *
     * <p>统计与摘要都该问它：记录码出现在 {@link RefusalTally} 的桶里就是记录错了——
     * 一件制品不会因为一条注入点没落地就整件被拒。
     */
    public static boolean isLedgerCode(String code) {
        return code != null && DESCRIPTIONS.containsKey(code);
    }

    /**
     * 全部记录码，按名字升序。
     *
     * <p>顺序固定是为了让导出物（{@code docs/refusal-codes.json}）与统计逐字节可比：
     * 同一份登记两次导出必须相同，否则「产物与生成结果逐字节相等」那条判据每天都会误报。
     */
    public static java.util.List<String> all() {
        return java.util.List.copyOf(new java.util.TreeSet<>(DESCRIPTIONS.keySet()));
    }

    /** 该码的一句人话说明；未知码返回空（不猜）。 */
    public static Optional<String> describe(String code) {
        return Optional.ofNullable(code).map(DESCRIPTIONS::get);
    }
}
