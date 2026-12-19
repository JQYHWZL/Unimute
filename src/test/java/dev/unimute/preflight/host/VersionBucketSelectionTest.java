package dev.unimute.preflight.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.versions.BucketSelection;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 选桶唯一判断的四条规则：按声明键精确取、默认桶只在「它就是目标版本」时兜底、缺桶点名现有桶、
 * **文件里的顺序不影响答案**。
 */
class VersionBucketSelectionTest {

    private static final Map<String, String> DEFAULT = Map.of("minecraft", "1.20.1", "forge", "47.4.28");

    /** 桶名 -> 该桶声明的身份。按名字绑，不按放入位置绑：顺序一换答案就跟着变，那不是被测的行为。 */
    private static Map<String, Map<String, String>> buckets(String first, String second) {
        Map<String, Map<String, String>> declared = new LinkedHashMap<>();
        declared.put(first, identitiesOf(first));
        declared.put(second, identitiesOf(second));
        return declared;
    }

    private static Map<String, String> identitiesOf(String bucket) {
        return switch (bucket) {
            case "1.20.1" -> Map.of("minecraft", "1.20.1", "forge", "47.4.28");
            case "1.21.1" -> Map.of("minecraft", "1.21.1", "forge", "52.1.20");
            default -> throw new IllegalArgumentException("夹具没有这个桶的身份: " + bucket);
        };
    }

    @Test
    void anExactBucketIsUsedAndItsIdentitiesAreTheOnesAnswered() {
        BucketSelection.Answer answer = BucketSelection.select("1.21.1", DEFAULT, buckets("1.20.1", "1.21.1"));

        BucketSelection.Answer.Selected selected = assertInstanceOf(BucketSelection.Answer.Selected.class, answer);
        assertEquals("1.21.1", selected.bucket());
        assertEquals("1.21.1", selected.identities().get("minecraft"), "答的身份必须来自被选中的那个桶");
        assertEquals("52.1.20", selected.identities().get("forge"));
    }

    @Test
    void theDefaultBucketIsUsedOnlyWhenItIsTheRequestedVersion() {
        BucketSelection.Answer.Selected selected = assertInstanceOf(
                BucketSelection.Answer.Selected.class,
                BucketSelection.select("1.20.1", DEFAULT, buckets("1.20.1", "1.21.1")));
        assertEquals("1.20.1", selected.bucket(), "1.20.1 命中自己的桶：行为与加桶之前逐字相同");

        BucketSelection.Answer.Selected fallback = assertInstanceOf(
                BucketSelection.Answer.Selected.class,
                BucketSelection.select("1.20.1", DEFAULT, Map.of()));
        assertEquals(BucketSelection.DEFAULT_BUCKET, fallback.bucket(), "没有桶时靠顶层 identities 兜底");
    }

    @Test
    void aMissingBucketNamesTheExistingOnes() {
        BucketSelection.Answer.Missing missing = assertInstanceOf(
                BucketSelection.Answer.Missing.class,
                BucketSelection.select("1.19.2", DEFAULT, buckets("1.21.1", "1.20.1")));

        assertEquals(java.util.List.of("1.20.1", "1.21.1"), missing.existing(), "现有桶要排序后交出去");
        assertTrue(
                BucketSelection.refusalMessage(missing).contains("现有桶=[1.20.1, 1.21.1]"),
                "用户可见消息必须点名现有桶：" + BucketSelection.refusalMessage(missing));
    }

    @Test
    void theAnswerDoesNotDependOnDeclarationOrder() {
        BucketSelection.Answer first = BucketSelection.select("1.21.1", DEFAULT, buckets("1.20.1", "1.21.1"));
        BucketSelection.Answer second = BucketSelection.select("1.21.1", DEFAULT, buckets("1.21.1", "1.20.1"));

        assertEquals(
                first,
                second,
                "两个桶在文件里的顺序对调后答案必须相同——选桶按声明键精确取值，不取第一个命中");
    }
}
