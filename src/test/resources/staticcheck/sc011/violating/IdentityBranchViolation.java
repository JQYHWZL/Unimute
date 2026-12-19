package fixtures;

import java.util.Set;

/**
 * SC011 的正例：产品匹配路径里的模组 id 字面量。三处匹配位置各命中一次；
 * 说明文案里出现模组名不算缺陷（整句不是身份字面量）。
 */
final class IdentityBranchViolation {

    /** 一份身份名单：Set 形态。 */
    private static final Set<String> REPLACING = Set.of(
            "sodium", // expect: SC011
            "iris"); // expect: SC011

    private IdentityBranchViolation() {}

    static boolean equalsHaystack(String modId) {
        return modId.equals("embeddium"); // expect: SC011
    }

    static boolean switchHaystack(String modId) {
        return switch (modId) {
            case "create" -> true; // expect: SC011
            default -> false;
        };
    }

    /** 说明文案：这里是给玩家读的一句话，不是身份判定——不许被误报。 */
    static String describeForPlayer() {
        return "sodium 这类替换渲染管线的模组会被单独编组";
    }
}
