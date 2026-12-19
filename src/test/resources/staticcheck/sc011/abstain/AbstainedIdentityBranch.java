package fixtures;

/**
 * SC011 的反例：同一个方法上有 @ExplicitAbstain，身份字面量照旧命中。
 *
 * <p>弃权注解对这条规则无效——「身份分支要么有证据、要么没有」，标注本身不是证据。
 * 这是「不许开第二条豁免通道」的可执行证据。
 */
final class AbstainedIdentityBranch {

    private AbstainedIdentityBranch() {}

    @dev.unimute.check.ExplicitAbstain(clause = "CLS-014", reason = "这个弃权标注不许让 SC011 沉默")
    static boolean equalsHaystack(String modId) {
        return modId.equals("rubidium"); // expect: SC011
    }
}
