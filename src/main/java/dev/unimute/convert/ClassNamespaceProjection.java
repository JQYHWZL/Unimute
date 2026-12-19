package dev.unimute.convert;

import dev.unimute.preflight.host.MappingLibrary;
import dev.unimute.preflight.host.MappingTables;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;

/**
 * 官方名（mojmap）→ 运行期名（intermediary）的类级投影：<b>只消费</b>索引侧那一份实现。
 *
 * <h2>为什么在转换层需要它</h2>
 *
 * <p>Forge / NeoForge 制品的 {@code @Mixin(targets=…)} 写的是官方名，宿主索引是 intermediary。
 * 之前这条投影只由装配层递进来的 {@code TargetProjection} 提供，而它在没有 {@code --mojmap} 时恒空——
 * 45 件语料里有 1634 条拒绝的原文就是「没有 mojmap↔intermediary 投影可查」。
 *
 * <h2>投影逻辑与选表都不在这里</h2>
 *
 * <p>{@link HostNameMappings.NamespaceViews} 是「按源命名空间查询」的唯一实现，{@link MappingLibrary}
 * 是「哪张表、字节对不对」的唯一入口：列数不写死、查不到返回空、命名空间不在表头时带码拒绝。
 * 本类只做两件事——向库要一张 {@code mojmap→intermediary} 的表，然后问它一个类名。
 * 这里<b>没有</b> tiny 解析、没有名字对照、也没有「从哪找表」（按文件名前缀、从 CWD 往上找，两条都删掉了）。
 */
final class ClassNamespaceProjection {

    /** 制品写的命名空间；1.20.1 的 Forge / NeoForge 目标类名都是它。 */
    private static final String SOURCE_NAMESPACE = "mojmap";

    /** 索引的命名空间。 */
    private static final String TARGET_NAMESPACE = "intermediary";

    private ClassNamespaceProjection() {}

    /**
     * 进程内共享的一份：映射表是只读常量数据，内容随文件而不随制品变化。
     *
     * <p>与 {@link SrgMapping#shared()} 同一个理由——每个制品重读一次 7 MB 的表会在 45 件语料上放大成分钟级开销。
     */
    private static final class Holder {
        private static final Optional<MappingLibrary> LIBRARY = open();
    }

    /**
     * 一个类名的运行期形态；表里没有就是空。
     *
     * <p>点分与斜杠都收（调用方给的是注解原文，`$` 内嵌类照旧）；返回的是点分形态，与 IR 的
     * {@link dev.unimute.ir.UmIr.InjectionTarget#targetClass()} 同一个约定。查不到返回空而**不是**原名：
     * 「我们查不到」与「它就叫这个名字」是两件事，退原名会让下游把缺口读成事实。
     */
    static Optional<String> projectClass(String dottedOrInternal) {
        String internal = dottedOrInternal.replace('.', '/');
        return Holder.LIBRARY
                .flatMap(library -> library.project(SOURCE_NAMESPACE, TARGET_NAMESPACE, internal))
                .map(projected -> projected.replace('/', '.'));
    }

    /**
     * 表从哪儿来：只经 {@link MappingLibrary}——清单选表（命名空间集合 + 版本唯一）、字节 sha256 核对、
     * 表头命名空间核对，三件事都在库里。
     *
     * <p>表不在时留一行带码的痕迹再给空：下游会把空记成「本次没有 mojmap↔intermediary 投影」，
     * 而那句话要能追到源头才叫证据。表**在但对不上**（清单与字节不符）不在这里接——那是加载器缺陷，
     * 抛出去让它在制品判定之外炸响，而不是降级成「没有表」让全部官方名目标背假缺口。
     */
    private static Optional<MappingLibrary> open() {
        try {
            return switch (MappingLibrary.findDeclared(SOURCE_NAMESPACE, TARGET_NAMESPACE)) {
                case MappingLibrary.Resolution.Hit hit -> Optional.of(hit.library());
                case MappingLibrary.Resolution.Absent absent -> {
                    System.out.println("namespace-projection table=absent code=" + absent.code()
                            + " detail=" + absent.detail());
                    yield Optional.empty();
                }
            };
        } catch (IOException unreadable) {
            throw new UncheckedIOException(new IOException("命名空间投影表读不出来（"
                    + unreadable.getMessage() + "）：表在但解析失败是加载器的数据问题，归加载器缺陷；"
                    + "把它当成「没有表」会让全部官方名目标背假缺口", unreadable));
        }
    }
}
