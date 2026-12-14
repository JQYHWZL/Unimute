package dev.unimute.convert.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * {@code elements} 最小正确集：每个字段一条用例，畸形一条拒绝一条。
 *
 * <p>每个用例只钉一个字段（{@code from}/{@code to}、{@code faces}、{@code uv}、面旋转、元素旋转含
 * 22.5° 步进与 {@code rescale}、{@code shade}、{@code cullface}、{@code tintindex} 留痕），
 * 畸形那几条各自对一枚码——这样某一条判据退化成常量时，只有它自己会红。
 */
class ModelGeometryReaderTest {

    private static final String CUBE = """
            {
              "parent": "block/block",
              "textures": {"all": "example:block/ruby", "#particle": "#all"},
              "elements": [
                {
                  "from": [0, 0, 0],
                  "to": [16, 16, 16],
                  "faces": {
                    "up":    {"texture": "#all", "uv": [0, 0, 16, 16], "cullface": "up"},
                    "down":  {"texture": "#all", "rotation": 90},
                    "north": {"texture": "example:block/ruby"}
                  }
                }
              ]
            }
            """;

    @Test
    void boundsAndFacesAreTranslated() {
        ModelGeometryReader.Result result = ModelGeometryReader.read("example:block/ruby", CUBE);

        assertTrue(result.refusals().isEmpty(), () -> "合法模型不许有拒绝: " + result.refusals());
        UnbakedModel model = result.model();
        assertEquals(Optional.of("block/block"), model.parent());
        assertEquals("example:block/ruby", model.textures().get("all"));
        UnbakedModel.Element element = model.elements().get(0);
        assertEquals(0.0, element.from()[0]);
        assertEquals(16.0, element.to()[1]);
        assertTrue(element.shade(), "缺省 shade 是 true");
        UnbakedModel.Face up = element.faces().get("up");
        assertEquals("#all", up.texture());
        assertTrue(up.uv().isPresent(), "uv 写了就必须落下来");
        assertEquals(16.0, up.uv().orElseThrow()[2]);
        assertEquals(Optional.of("up"), up.cullface());
        assertEquals(90, element.faces().get("down").rotation(), "面自身的 rotation 只允许 0/90/180/270");
    }

    @Test
    void elementRotationAcceptsTwentyTwoPointFiveStepsAndRescale() {
        ModelGeometryReader.Result result = ModelGeometryReader.read("example:block/ruby", """
                {"elements": [{
                  "from": [0, 0, 0], "to": [16, 16, 16],
                  "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 22.5, "rescale": true},
                  "faces": {"up": {"texture": "#all"}}
                }]}
                """);

        assertTrue(result.refusals().isEmpty(), () -> "22.5° 是合法步进: " + result.refusals());
        UnbakedModel.Rotation rotation = result.model().elements().get(0).rotation().orElseThrow();
        assertEquals(22.5, rotation.angle());
        assertTrue(rotation.rescale(), "rescale 是这份描述的一部分，不许被吞掉");
        assertEquals("y", rotation.axis());
    }

    @Test
    void shadeFalseIsHonoured() {
        ModelGeometryReader.Result result = ModelGeometryReader.read("example:block/ruby", """
                {"elements": [{"from": [0,0,0], "to": [1,1,1], "shade": false,
                  "faces": {"up": {"texture": "#all"}}}]}
                """);

        assertFalse(result.model().elements().get(0).shade(), "shade=false 必须落下来（光照差异可见）");
    }

    @Test
    void tintIndexIsRecordedAsUnsupportedInsteadOfSilentlyDropped() {
        ModelGeometryReader.Result result = ModelGeometryReader.read("example:block/ruby", """
                {"elements": [{"from": [0,0,0], "to": [1,1,1],
                  "faces": {"up": {"texture": "#all", "tintindex": 0}}}]}
                """);

        assertTrue(result.refusals().isEmpty(), "tintindex 不是缺陷，是我们没解释");
        assertTrue(result.model().unsupported().stream().anyMatch(line -> line.contains("tintindex")),
                () -> "没解释的字段必须留一行: " + result.model().unsupported());
    }

    @Test
    void aDegenerateElementIsRefusedButTheOthersSurvive() {
        ModelGeometryReader.Result result = ModelGeometryReader.read("example:block/ruby", """
                {"elements": [
                  {"from": [4,4,4], "to": [4,8,8], "faces": {"up": {"texture": "#all"}}},
                  {"from": [0,0,0], "to": [8,8,8], "faces": {"up": {"texture": "#all"}}}
                ]}
                """);

        assertEquals(1, result.refusals().size(), () -> "只拒坏的那一条: " + result.refusals());
        assertEquals(ModelRefusalCode.MODEL_ELEMENT_DEGENERATE, result.refusals().get(0).code());
        assertTrue(result.refusals().get(0).subject().startsWith("elements[0]"),
                () -> "拒的是第 0 条: " + result.refusals().get(0).subject());
        assertEquals(1, result.model().elements().size(), "好的那一条照常产出");
    }

    @Test
    void fromGreaterThanToIsAlsoDegenerate() {
        ModelGeometryReader.Result result = ModelGeometryReader.read("example:block/ruby", """
                {"elements": [{"from": [8,0,0], "to": [4,16,16], "faces": {"up": {"texture": "#all"}}}]}
                """);

        assertEquals(ModelRefusalCode.MODEL_ELEMENT_DEGENERATE, result.refusals().get(0).code());
        assertTrue(result.noElementSurvived(), "唯一一条被拒时 elements 为空——调用方据此判几何不可用");
    }

    @Test
    void anUnknownFaceKeyIsRefused() {
        ModelGeometryReader.Result result = ModelGeometryReader.read("example:block/ruby", """
                {"elements": [{"from": [0,0,0], "to": [1,1,1],
                  "faces": {"middle": {"texture": "#all"}}}]}
                """);

        assertEquals(ModelRefusalCode.MODEL_FACE_KEY_UNKNOWN, result.refusals().get(0).code());
    }

    @Test
    void rotationAngleThatIsNotAMultipleOfTwentyTwoPointFiveIsRefused() {
        ModelGeometryReader.Result result = ModelGeometryReader.read("example:block/ruby", """
                {"elements": [{"from": [0,0,0], "to": [1,1,1],
                  "rotation": {"angle": 20, "axis": "y", "origin": [8,8,8]},
                  "faces": {"up": {"texture": "#all"}}}]}
                """);

        assertEquals(ModelRefusalCode.MODEL_ELEMENT_ROTATION_INVALID, result.refusals().get(0).code());
    }

    @Test
    void rescaleWithoutRotationIsRefused() {
        ModelGeometryReader.Result result = ModelGeometryReader.read("example:block/ruby", """
                {"elements": [{"from": [0,0,0], "to": [1,1,1],
                  "rotation": {"angle": 0, "axis": "y", "rescale": true, "origin": [8,8,8]},
                  "faces": {"up": {"texture": "#all"}}}]}
                """);

        assertEquals(ModelRefusalCode.MODEL_RESCALE_WITHOUT_ROTATION, result.refusals().get(0).code());
    }

    @Test
    void uvOutsideZeroToSixteenIsRefused() {
        ModelGeometryReader.Result result = ModelGeometryReader.read("example:block/ruby", """
                {"elements": [{"from": [0,0,0], "to": [1,1,1],
                  "faces": {"up": {"texture": "#all", "uv": [0, 0, 32, 16]}}}]}
                """);

        assertEquals(ModelRefusalCode.MODEL_UV_INVALID, result.refusals().get(0).code());
    }

    @Test
    void aBrokenJsonIsOneCodedRefusalNotACrash() {
        ModelGeometryReader.Result result = ModelGeometryReader.read("example:block/ruby", "{not json");

        List<ModelGeometryReader.Refusal> refusals = result.refusals();
        assertEquals(1, refusals.size());
        assertEquals(ModelRefusalCode.MODEL_ELEMENTS_MALFORMED, refusals.get(0).code());
        assertTrue(result.noElementSurvived());
    }
}
