package dev.unimute.coexist;

import dev.unimute.failure.LoadRefusal;
import dev.unimute.merge.MergeFinding;
import java.util.Objects;

/**
 * 一次「立刻停止」：冲突的最小见证、归因后的拒绝记录，以及可机检的成行文本。
 *
 * <p>归因只走 {@link MergeFinding#toRefusal()}（内部交 {@code FailureClassifier}），
 * 本类不另写一份「算不算冲突」的判据。
 */
public record CoexistStop(MergeFinding finding, LoadRefusal refusal, String line) {

    public CoexistStop {
        Objects.requireNonNull(finding, "finding");
        Objects.requireNonNull(refusal, "refusal");
        line = CoexistKeys.requireText(line, "stop.line");
    }

    public static CoexistStop of(MergeFinding finding) {
        LoadRefusal refusal = finding.toRefusal();
        return new CoexistStop(finding, refusal, CoexistErrorLine.render(finding, refusal));
    }

    /** 见证是否成形（两侧以上、互不相同、各自单独存在时都放行）。 */
    public boolean witnessed() {
        return finding.witnessed();
    }
}
