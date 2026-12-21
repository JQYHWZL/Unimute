package dev.unimute.inject.arg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.extras.ExtrasKind;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * {@code @ModifyArgs} <b>不归实参族管</b>：整组实参的改写由 {@code inject/extras} 承接。
 *
 * <p>本条用例钉的是「不再有第二个认领者」：实参族读到 {@code @ModifyArgs} 时既不产出计划、也不产出拒绝，
 * 一句话都不说。它不再是「静默少做」，因为这条声明有明确的主人（{@link ExtrasKind#MODIFY_ARGS} 在注册表里，
 * 改写由 {@code ExtrasTransform#modifyArgs} 完成，台账上由 extars 那一行交代）。
 *
 * <p>此前这两条用例钉的是实参族把 {@code @ModifyArgs} 解析成计划、再在改写期以「本变换只承载改单个实参」
 * 拒绝；那条拒绝与 extras 的 APPLIED 同时出现在一份台账里，其中一条是假的。改写后的判据方向相反：
 * <b>实参族必须认不出来</b>。处理器形状必须被拒这一条，改在 extras 侧钉（
 * {@code ExtrasModifyArgsHandlerShapeTest}）。
 */
class ModifyArgsTest {

    private static final String HOST = "com.example.host.RenderBridge";
    private static final String SINK = "com/example/host/Sink";

    private static byte[] mixin(String handlerDescriptor) {
        return ArgFixture.mixin("com.example.mixin.RenderMixin")
                .targets(HOST)
                .handler("onArgs", handlerDescriptor, ArgFixture.MODIFY_ARGS, elements -> elements
                        .selectors("call()V")
                        .at("INVOKE", "Lcom/example/host/Sink;mix(II)V", 0))
                .build();
    }

    @Test
    void theArgFamilyNoLongerClaimsModifyArgsBecauseAnotherChannelOwnsIt() {
        ArgParseResult parsed = new ArgInjectionParser().parse(mixin("(" + ArgFixture.ARGS + ")V"));

        ArgParseResult.Accepted accepted = assertInstanceOf(ArgParseResult.Accepted.class, parsed);
        assertTrue(accepted.plans().isEmpty(),
                "实参族不该再为 @ModifyArgs 产出计划：" + accepted.plans());
        assertTrue(accepted.gaps().isEmpty(),
                "也不该记缺口——它的主人是 extras 通道：" + accepted.gaps());
        assertTrue(parsed instanceof ArgParseResult.Accepted,
                "更不该落成 Rejected：实参族对这条声明一句话都不说");
        assertTrue(ExtrasKind.byDescriptor(ArgFixture.MODIFY_ARGS).isPresent(),
                "「有主人」必须是真的：这个描述符要在 ExtrasKind 注册表里，否则就是谁都不管");
    }

    @Test
    void anInvalidModifyArgsHandlerIsNoLongerJudgedByTheArgFamily() {
        // 形状判据搬到 extras 侧（ExtrasModifyArgsHandlerShapeTest）。这里只钉「实参族不再插手」：
        // 两族都判一次时，同一条声明会在台账上出现两条互相矛盾的结局。
        ArgParseResult parsed = new ArgInjectionParser().parse(mixin("([Ljava/lang/Object;)V"));

        List<String> codes = parsed instanceof ArgParseResult.Rejected rejected
                ? rejected.refusals().stream().map(refusal -> refusal.code().name()).toList()
                : List.of();
        assertTrue(codes.isEmpty(),
                "实参族不许再对 @ModifyArgs 的处理器形状下判断：" + codes);
    }
}
