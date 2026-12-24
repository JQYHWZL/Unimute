package net.minecraftforge.fml;

/**
 * 上游 net.minecraftforge:fmlcore:1.20.1-47.4.28（sha256=2c947ee5f7a9263acf0080a940d1f333f16b0ad2f8a8f63bc1ac0fc123a9836e）里的类型，按上游字节生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public class VersionChecker {
    public VersionChecker() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.VersionChecker#<init>()V");
    }

    /**
     * 上游 {@code VersionChecker.Status}（枚举）：版本检查的结果状态，七个常量顺序照 {@code $VALUES}。
     * 三个字段：{@code sheetOffset}/{@code draw}/{@code animated}；{@code isOutdated} 为
     * {@code OUTDATED || BETA_OUTDATED}，{@code shouldDraw}/{@code isAnimated} 直接读字段。
     */
    public enum Status {
        PENDING,
        FAILED,
        UP_TO_DATE,
        OUTDATED(3, true),
        AHEAD,
        BETA,
        BETA_OUTDATED(6, true);

        private final int sheetOffset;
        private final boolean draw;
        private final boolean animated;

        Status() {
            this(0, false, false);
        }

        Status(int sheetOffset, boolean animated) {
            this(sheetOffset, true, animated);
        }

        Status(int sheetOffset, boolean draw, boolean animated) {
            this.sheetOffset = sheetOffset;
            this.draw = draw;
            this.animated = animated;
        }

        public int getSheetOffset() {
            return sheetOffset;
        }

        public boolean shouldDraw() {
            return draw;
        }

        public boolean isAnimated() {
            return animated;
        }

        public boolean isOutdated() {
            return this == OUTDATED || this == BETA_OUTDATED;
        }
    }

    /** 上游 {@code VersionChecker.CheckResult}（record）：一次版本检查的结果（状态、目标版本、变更表、URL）。纯数据。 */
    public record CheckResult(Status status,
            org.apache.maven.artifact.versioning.ComparableVersion target,
            java.util.Map<org.apache.maven.artifact.versioning.ComparableVersion, String> changes,
            String url) {
    }
}
