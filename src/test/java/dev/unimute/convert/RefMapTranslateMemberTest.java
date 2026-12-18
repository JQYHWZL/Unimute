package dev.unimute.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.ir.UmIr;
import dev.unimute.preflight.host.MappingProfile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * {@code @Accessor}/{@code @Invoker} 的目标与 {@code @At(target = …)} 的落点：同一个入口
 * {@link RefMap#translateMember} 的三态结局。
 *
 * <p>这两类名字都写在源码命名空间里，且要访问的成员常声明在父类上——只换名字、不换 owner，
 * 我们就会在错误的类上找成员，然后把「我们找错了地方」报成 {@code ACCESSOR_FIELD_ABSENT}。
 * 所以 {@code Translated} 必须把映射表声明的真实声明类一起带出来。
 */
class RefMapTranslateMemberTest {

    private static final String MIXIN = "net/example/mixin/SlotAccessor";

    private static RefMap refMap(String json) throws Exception {
        return RefMap.parse(
                json.getBytes(StandardCharsets.UTF_8), SrgMapping.shared(), MappingProfile.minecraft1201());
    }

    @Test
    void translatedEntryCarriesItsDeclaredOwner() throws Exception {
        RefMap map = refMap("""
                {
                  "mappings": {
                    "%s": {
                      "canUseAsFuelRedirect": "Lnet/minecraft/class_2609;createFuelTimeMap()Ljava/util/Map;"
                    }
                  }
                }
                """.formatted(MIXIN));

        RefMap.MemberTranslation state = map.translateMember(MIXIN, "net/minecraft/class_1234", "canUseAsFuelRedirect");

        RefMap.MemberTranslation.Translated translated =
                assertInstanceOf(RefMap.MemberTranslation.Translated.class, state);
        assertEquals(
                "net/minecraft/class_2609",
                translated.ownerInternal(),
                "owner 必须取映射表值里声明的那个类，不是 @Mixin 写的目标类");
        assertEquals("createFuelTimeMap()Ljava/util/Map;", translated.member());
    }

    @Test
    void fieldEntryWithoutOwnerFallsBackToTheRequestedOwner() throws Exception {
        RefMap map = refMap("""
                {
                  "mappings": {
                    "%s": {
                      "biomeContainer": "field_34556:Lnet/minecraft/class_7522;"
                    }
                  }
                }
                """.formatted(MIXIN));

        RefMap.MemberTranslation.Translated translated = assertInstanceOf(
                RefMap.MemberTranslation.Translated.class,
                map.translateMember(MIXIN, "net/minecraft/class_1234", "biomeContainer"));

        assertEquals(
                "net/minecraft/class_1234",
                translated.ownerInternal(),
                "字段条目的值里没写声明类：owner 回落调用方给的那个，不编一个出来");
        assertEquals("field_34556:Lnet/minecraft/class_7522;", translated.member());
    }

    @Test
    void nameMissingFromAPresentTableIsReportedAsOurGap() throws Exception {
        RefMap map = refMap("""
                {
                  "mappings": {
                    "%s": {
                      "biomeContainer": "field_34556:Lnet/minecraft/class_7522;"
                    }
                  }
                }
                """.formatted(MIXIN));

        RefMap.MemberTranslation.NotInRefmap missing = assertInstanceOf(
                RefMap.MemberTranslation.NotInRefmap.class,
                map.translateMember(MIXIN, "net/minecraft/class_1234", "someOtherField"));

        assertTrue(missing.tablePresent(), "表读到了、里面没有这个名字——与「表都没拿到」要分开");
    }

    @Test
    void absentTableIsReportedAsUnavailableNotAsAbsentMember() throws Exception {
        RefMap map = refMap("""
                { "mappings": { "net/example/mixin/Other": { "x": "f_1_:I" } } }
                """);

        RefMap.MemberTranslation.NotInRefmap missing = assertInstanceOf(
                RefMap.MemberTranslation.NotInRefmap.class,
                map.translateMember(MIXIN, "net/minecraft/class_1234", "biomeContainer"));

        assertFalse(missing.tablePresent(), "混合类没有表时必须带 tablePresent=false，否则「没取到」会写成「查到了没有」");
    }

    @Test
    void twoSameNameCandidatesWithoutDescriptorAreNotGuessed() throws Exception {
        RefMap map = refMap("""
                {
                  "mappings": {
                    "%s": {
                      "fuelTime:()I": "Lnet/minecraft/class_2609;method_1()I",
                      "fuelTime:(I)I": "Lnet/minecraft/class_2609;method_2(I)I"
                    }
                  }
                }
                """.formatted(MIXIN));

        RefMap.MemberTranslation.Ambiguous ambiguous = assertInstanceOf(
                RefMap.MemberTranslation.Ambiguous.class,
                map.translateMember(MIXIN, "net/minecraft/class_1234", "fuelTime"));

        assertEquals(2, ambiguous.candidates().size(), "同名多条要逐条点名，方便台账里看清是哪几格");
    }

    @Test
    void dottedMixinKeyIsTriedAsWell() throws Exception {
        RefMap map = refMap("""
                {
                  "mappings": {
                    "net.example.mixin.SlotAccessor": {
                      "biomeContainer": "field_34556:Lnet/minecraft/class_7522;"
                    }
                  }
                }
                """);

        assertInstanceOf(
                RefMap.MemberTranslation.Translated.class,
                map.translateMember(MIXIN, "net/minecraft/class_1234", "biomeContainer"),
                "refmap 的 JSON 键没有统一形态：点分与内部名两种写法都要试");
    }

    @Test
    void intermediarySelectorsAreLeftAlone() throws Exception {
        RefMap map = RefMap.empty();

        MixinMemberTranslation.Outcome outcome = MixinMemberTranslation.translate(
                map, MIXIN, "net/minecraft/class_1234", "method_9876(I)V");

        assertEquals("method_9876(I)V", outcome.member(), "制品已经写对了形态，再翻一次会把它挪走");
        assertTrue(outcome.gap().isEmpty(), "已经是运行期命名空间的名字不记债");
    }

    @Test
    void sliceEndpointIsTranslatedThroughTheSameEntry() throws Exception {
        RefMap map = refMap("""
                {
                  "mappings": {
                    "%s": {
                      "reload()V": "Lnet/minecraft/class_761;method_3279()V"
                    }
                  }
                }
                """.formatted(MIXIN));
        UmIr.Slice before = new UmIr.Slice(
                new UmIr.SliceAt(
                        UmIr.SliceAtKind.INVOKE, "Lnet/minecraft/client/render/WorldRenderer;reload()V", -1),
                null);
        List<String> gaps = new ArrayList<>();

        UmIr.Slice after = MixinMemberTranslation.translateSlice(
                map, MIXIN, "net/minecraft/class_1234", before, gaps);

        assertEquals(
                "Lnet/minecraft/class_761;method_3279()V",
                after.from().target(),
                "at.target 的落点与 @Accessor 的目标走同一个方法，并带上映射表声明的 owner");
        assertTrue(gaps.isEmpty());
    }

    @Test
    void nonMemberSliceTargetsAreNotTouched() throws Exception {
        RefMap map = refMap("""
                { "mappings": { "%s": { "RETURN": "Lnet/minecraft/class_761;method_1()V" } } }
                """.formatted(MIXIN));
        UmIr.Slice before = new UmIr.Slice(null, new UmIr.SliceAt(UmIr.SliceAtKind.JUMP, "RETURN", -1));
        List<String> gaps = new ArrayList<>();

        UmIr.Slice after = MixinMemberTranslation.translateSlice(
                map, MIXIN, "net/minecraft/class_1234", before, gaps);

        assertEquals("RETURN", after.to().target(), "JUMP 的 target 是枚举名，不是成员名——按成员翻会把它改成别的字");
        assertTrue(gaps.isEmpty(), "不是成员名的端点不许记债：那不是我们翻不出来");
    }
}
