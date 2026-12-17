package net.minecraftforge.network;

import java.util.function.Function;

/**
 * 对端是「装了 Forge 的客户端」还是「原版客户端」
 * （对标 Forge 1.20.1 / 47.4.x 的 {@code net.minecraftforge.network.ConnectionType}）。
 *
 * <p>upstream: {@code forge-1.20.1-47.4.28-universal.jar}，
 * {@code javap -p -c '…ConnectionType'} 逐条对照。
 *
 * <p><b>上游语义与实现范围</b>：<b>全部实现</b>，没有抛异常的成员。
 * <ul>
 *   <li>枚举常量顺序照上游：{@code MODDED}、{@code VANILLA}（{@code $VALUES} 的顺序是字节码里的实数）。</li>
 *   <li>{@link #forVersionFlag} 照字节码：{@code flag.startsWith("FML") ? MODDED : VANILLA}。</li>
 *   <li>{@link #getFMLVersionNumber} 委托给构造器注入的 {@code Function<String,Integer>}：
 *       {@code MODDED} 的提取器是 {@code flag.substring("FML".length())} 再转整数，
 *       {@code VANILLA} 的提取器恒返回 {@code 0}（字节码里是 {@code iconst_0}）。</li>
 *   <li><b>一处形式不同、语义相同</b>：上游 {@code MODDED} 的提取器用 {@code Integer.valueOf} 并在
 *       {@code NumberFormatException} 时返回 0（字节码里有 try/catch 与两条 {@code iconst_0/iconst_1}）。
 *       这里改成「先判全是数字再解析」，非法输入同样得 0，但不写一个「catch 里返回默认值」的兜底——
 *       那是仓库 SC002 明令禁止的形态，而这里完全可以用判据消除它。</li>
 * </ul>
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
public enum ConnectionType {

    MODDED(flag -> {
        String digits = flag.substring("FML".length());
        boolean numeric = !digits.isEmpty() && digits.chars().allMatch(Character::isDigit);
        return numeric ? Integer.parseInt(digits) : 0;
    }),

    VANILLA(flag -> 0);

    private final Function<String, Integer> versionExtractor;

    ConnectionType(Function<String, Integer> versionExtractor) {
        this.versionExtractor = versionExtractor;
    }

    public static ConnectionType forVersionFlag(String flag) {
        return flag.startsWith("FML") ? MODDED : VANILLA;
    }

    public int getFMLVersionNumber(String flag) {
        return versionExtractor.apply(flag).intValue();
    }

    public boolean isVanilla() {
        return this == VANILLA;
    }
}
