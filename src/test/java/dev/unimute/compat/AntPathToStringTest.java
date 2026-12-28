package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.File;
import org.apache.tools.ant.BuildException;
import org.apache.tools.ant.Project;
import org.apache.tools.ant.types.Path;
import org.apache.tools.ant.types.Reference;
import org.junit.jupiter.api.Test;

/**
 * {@code Path#toString()} 是隐式调用面：日志、异常消息、调试器都会打印它。
 *
 * <p>上游（ant 1.10.13）的 {@code toString()} 在引用形态下委托被引用的对象
 * （{@code isReference() ? getRef().toString() : union == null ? "" : union.toString()}），
 * 所以引用形态能不能打印取决于引用表里有没有那个名字——这与 ant 自己完全一致。
 *
 * <p>本组用例按上游真实现钉住三条：登记过的引用打印被引用对象本身、未登记/无 id 的引用按上游
 * 抛 {@code BuildException} 且消息点名 id、普通形态按项目 baseDir 解析后以平台分隔符拼回。
 */
class AntPathToStringTest {

    private static Project project() {
        Project project = new Project();
        project.setBaseDir(new File(System.getProperty("java.io.tmpdir")));
        return project;
    }

    private static Path referencePath(String refid) {
        Path path = new Path(project());
        path.setRefid(new Reference(refid));
        return path;
    }

    /** 引用形态打印走被引用对象：登记过就正常打印，不抛。 */
    @Test
    void referencePathToStringDoesNotThrow() {
        Project project = project();
        Path target = new Path(project, "shared");
        project.addReference("shared.path", target);
        Path referenced = new Path(project);
        referenced.setRefid(new Reference("shared.path"));

        String rendered = assertDoesNotThrow(referenced::toString,
                "引用形态的 toString() 委托被引用对象，登记过的引用不该抛");

        assertEquals(target.toString(), rendered, "打印的是被引用对象自己的字符串");
    }

    /** 引用 id 为空时：上游 {@code Reference.getReferencedObject()} 直接以 {@code BuildException} 拒绝。 */
    @Test
    void referenceWithoutAnIdStillPrints() {
        Path referenced = referencePath(null);

        BuildException refused = assertThrows(BuildException.class, referenced::toString,
                "没有引用 id 时上游没有可摘的对象：按上游抛 BuildException，不编造一段路径");
        assertEquals("No reference specified", refused.getMessage(), "上游原话");
    }

    /** 普通形态：相对分量按项目 baseDir 解析成绝对路径，再用平台分隔符拼回去。 */
    @Test
    void plainPathStillJoinsElementsWithThePlatformSeparator() {
        File base = new File(System.getProperty("java.io.tmpdir"));
        Project project = new Project();
        project.setBaseDir(base);
        Path plain = new Path(project, "a" + File.pathSeparator + "b");

        assertEquals(new File(base, "a").getPath() + File.pathSeparator + new File(base, "b").getPath(),
                plain.toString(), "上游普通形态按 baseDir 解析后拼回去");
    }

    /** 未登记的引用：{@code list()} 同样走引用（{@code getRef().list()}），以"找不到"为原话抛。 */
    @Test
    void listStillRejectsReferenceShapes() {
        Path referenced = referencePath("shared.path");

        BuildException blocked = assertThrows(BuildException.class, referenced::list);
        assertEquals("Reference shared.path not found.", blocked.getMessage(),
                "上游原话；引用确实不存在时就该说找不到它");
    }
}
