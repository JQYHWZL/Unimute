package dev.unimute.host;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * 落 {@code <gameDir>/unimute-arbitration.txt}：**写不出去有自己的码与出口**。
 *
 * <p>为什么这个写方必须单独有一个类：两条装配入口（{@link HostLauncher} 与 {@link LoaderMain}）都要写这份文件，
 * 而「写不出来」这一档此前直接以 {@link IOException} 冒到入口——{@code UnimuteEntry} 的
 * {@code catch (IOException)} 把它折成 {@code LIBRARY_JAR_UNUSABLE}（{@code subject=library-jar}），
 * 于是「游戏目录只读」在玩家眼里成了「某个库 jar 坏了」。两件事的排查路径毫无交集。
 *
 * <p>口径与既有的两个写方一致（{@code LoadReportWriter#write} 的 {@code REPORT_WRITE_FAILED}、
 * {@code UnimuteEntry.installBrandPack} 的 {@code UI_BRAND_PACK_UNWRITABLE}）：**不掐死启动**——
 * 裁决摘要只是界面「本次启动说明」那一格的辅助产物，拿一次成功启动换一份文本是拿大换小。但绝不静默：
 * 码、目标路径、原因一起进放弃清单（{@link HostBridge#recordGap}）与一行台账，日志上能看出「这次没有那份摘要」。
 *
 * <p>写成功时把路径交回调用方，由它打自己那行（两条入口的计数行原文不同，不在这里编一份）。
 */
final class ArbitrationFile {

    private ArbitrationFile() {}

    /**
     * 写裁决摘要。
     *
     * @param file  目标文件（{@code <gameDir>/unimute-arbitration.txt}）
     * @param body  全文
     * @param out   台账出口（两条入口各用各的）
     * @return 真写下去了就是该路径；写不出来为空（此时码与原因已经在 {@code out} 与放弃清单里）
     */
    static Optional<Path> write(Path file, String body, Consumer<String> out) {
        try {
            Files.writeString(file, body);
        } catch (IOException unwritable) {
            HostBridge.recordGap(
                    HostFailure.ARBITRATION_SUMMARY_UNWRITABLE,
                    "arbitration-summary",
                    "裁决摘要没写进 " + file.toAbsolutePath() + "：" + unwritable
                            + "（界面「本次启动说明」那一格这次读不到内容；装载本身的判决不受影响）",
                    HostBridge.ATTRIBUTION_UNATTRIBUTED);
            out.accept("arbitration file=UNWRITTEN code=" + HostFailure.ARBITRATION_SUMMARY_UNWRITABLE
                    + " path=" + file.toAbsolutePath()
                    + " reason=" + unwritable);
            return Optional.empty();
        }
        return Optional.of(file);
    }
}
