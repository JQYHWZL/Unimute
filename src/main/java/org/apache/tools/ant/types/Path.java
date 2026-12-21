package org.apache.tools.ant.types;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.apache.tools.ant.BuildException;
import org.apache.tools.ant.Project;

/**
 * 上游 {@code ant} 1.10.15 的 {@code org.apache.tools.ant.types.Path}：一串路径分量。
 *
 * <h2>语料证据（这一类是被真引用的那个）</h2>
 *
 * <pre>
 * iris-1.7.6+mc1.20.1.jar!/META-INF/jars/jcpp-1.4.14.jar!/org/anarres/cpp/CppTask
 *   Methodref org/apache/tools/ant/types/Path."&lt;init&gt;"(Lorg/apache/tools/ant/Project;)V
 *   Methodref org/apache/tools/ant/types/Path.add(Lorg/apache/tools/ant/types/Path;)V
 *   Methodref org/apache/tools/ant/types/Path.list()[Ljava/lang/String;
 * </pre>
 *
 * <p>同一处 {@code oculus-mc1.20.1-1.8.0.jar} 也带这份 {@code jcpp}。三个成员都必须存在，
 * 少一个就是 {@code NoSuchMethodError}（不是「功能少一点」）。
 *
 * <h2>对齐情况（{@code javap -p} 原文，ant 1.10.15，我们声明的那一段）</h2>
 *
 * <pre>
 * public class org.apache.tools.ant.types.Path extends org.apache.tools.ant.types.DataType
 *     implements java.lang.Cloneable, org.apache.tools.ant.types.ResourceCollection {
 *   public org.apache.tools.ant.types.Path(org.apache.tools.ant.Project, java.lang.String);
 *   public org.apache.tools.ant.types.Path(org.apache.tools.ant.Project);
 *   public void setLocation(java.io.File) throws org.apache.tools.ant.BuildException;
 *   public void setPath(java.lang.String) throws org.apache.tools.ant.BuildException;
 *   public void add(org.apache.tools.ant.types.Path) throws org.apache.tools.ant.BuildException;
 *   public void append(org.apache.tools.ant.types.Path);
 *   public java.lang.String[] list();
 *   public synchronized int size();
 *   public java.lang.String toString();
 *   public java.lang.Object clone();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表全部成员，语义按上游：
 * <ul>
 *   <li>分量表是真表：{@link #add(Path)} 把对方的分量并进来，{@link #list()} 读得回来；</li>
 *   <li>相对路径按 {@code Project#getBaseDir()} 解析成绝对路径（上游 {@code resolveFile} 的行为）；
 *       项目没有 baseDir 时保留原文——上游这时也解析不了，但它会静默留下原文，我们同样保留，
 *       不编一个假的绝对路径；</li>
 *   <li>字符串分量的分隔符按上游 {@code translatePath} 的规则：**{@code ';'} 与 {@code ':'} 都算分隔符**，
 *       与平台无关（这是 ant 的老约定，Windows 上写成冒号也能拆开）；</li>
 *   <li>{@link #setPath(String)} 是「替换」，{@link #append(Path)} 是「并到尾部且不判重」，
 *       两者的差别按上游分别实现。</li>
 * </ul>
 *
 * <p><b>没实现</b>：
 * <ul>
 *   <li>接口 {@code ResourceCollection} 与 {@code iterator()}、{@code isFilesystemOnly()}：
 *       要 {@code types.Resource} 一族与 {@code FileSet}/{@code FileList}/{@code DirSet}；</li>
 *   <li>{@code createPathElement()}（要 {@code Path$PathElement}）、{@code addFileset}/{@code addFilelist}/
 *       {@code addDirset}、{@code add(ResourceCollection)}：同上，全在资源集合那一族；</li>
 *   <li>{@code systemClasspath}/{@code systemBootClasspath} 两个静态字段与
 *       {@code concatSystemClasspath(...)}/{@code addJavaRuntime()}/{@code addExtdirs(...)}：
 *       它们读的是 ant 自己的 classpath 约定，不是「路径表」这一层的事；</li>
 *   <li>{@code translatePath}/{@code translateFile} 两个静态工具与 {@code dieOnCircularReference}：
 *       前者按平台分隔与当前工作目录做规范化，后者是 ant 的引用图防环（见 {@link DataType}）。</li>
 * </ul>
 *
 * <p>一句话：**表结构与三个被引用的成员按上游实现；资源集合那一族整体缺席。**
 */
public class Path extends DataType implements Cloneable {

    private final Project project;

    private final List<String> elements = new ArrayList<>();

    private boolean cache;

    private String[] cached;

    public Path(Project project) {
        this.project = project;
    }

    public Path(Project project, String path) {
        this.project = project;
        replaceWith(path);
    }

    /**
     * 上游语义（{@code javap -c} 原文）：{@code createPathElement().setLocation(file)} —— 也就是
     * **往分量表里追加这一条绝对路径**。我们没有 {@code Path$PathElement}（见类注释「没实现」），
     * 所以这里直接追加 {@code file.getAbsolutePath()}，对 {@link #list()} 的观察结果与上游一致。
     * {@code file} 为 {@code null} 时不追加任何分量：上游那条路会先造出一个空元素、再在 {@code list()}
     * 里炸开，这里提前把这条空路径挡在外面（只挡 null，不替调用方编造路径）。
     */
    public void setLocation(File file) throws BuildException {
        checkAttributesAllowed();
        elements.add(requireFile(file).getAbsolutePath());
        cached = null;
    }

    /** 上游语义：用给定字符串**替换**整个分量表。 */
    public void setPath(String path) throws BuildException {
        checkAttributesAllowed();
        replaceWith(path);
    }

    private void replaceWith(String path) {
        elements.clear();
        cached = null;
        String text = path == null ? "" : path;
        for (String element : split(text)) {
            if (!element.isEmpty()) {
                elements.add(element);
            }
        }
    }

    /** 上游语义：把另一条 Path 的分量并到尾部。 */
    public void add(Path other) throws BuildException {
        checkChildrenAllowed();
        elements.addAll(requirePath(other).elements);
        cached = null;
    }

    /** 上游语义：与 {@link #add(Path)} 相同的并入，但不做「引用 id」检查。 */
    public void append(Path other) {
        elements.addAll(requirePath(other).elements);
        cached = null;
    }

    /** 上游语义：解析后的绝对路径数组（相对分量按 {@code Project#getBaseDir()} 解析）。 */
    public String[] list() {
        if (isReference()) {
            throw noChildrenAllowed();
        }
        if (cache && cached != null) {
            return cached.clone();
        }
        String[] listed = new String[elements.size()];
        for (int index = 0; index < elements.size(); index++) {
            listed[index] = resolve(elements.get(index));
        }
        if (cache) {
            cached = listed.clone();
        }
        return listed;
    }

    public synchronized int size() {
        return elements.size();
    }

    /**
     * 上游的 {@code toString()}（{@code javap -c} 原文）：引用形态走
     * {@code isReference() ? getRef().toString() : (union == null ? "" : union.toString())}；
     * 普通形态下就是 {@code list()} 用平台分隔符拼回去。
     *
     * <p><b>为什么这里不转调 {@link #list()}</b>：{@code list()} 在引用形态上抛
     * {@code noChildrenAllowed()}（"You must not specify nested elements when using refid"），
     * 而 {@code toString()} 是<b>隐式调用面</b>——日志里打一行 Path 就把整场加载炸掉，
     * 代价与收益完全不成比例。上游也不会走到那个异常：它在 {@code isReference()} 时就分出去了。
     *
     * <p>引用形态下上游把 {@code toString()} 委托给被引用的 Path（{@code getRef()}）。本宿主没有 ant 的对象
     * 引用表（{@code Project#getReference} 未实现，见 {@link Reference} 的类注释），委托不到；那就打印引用 id，
     * <b>不编造一条路径</b>——读日志的人看到的是「这里是一条引用、id 是什么」，而不是一条看起来真的路径。
     */
    @Override
    public String toString() {
        if (isReference()) {
            Reference reference = getRefid();
            return "refid=" + (reference == null || reference.getRefId() == null ? "?" : reference.getRefId());
        }
        String[] listed = list();
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < listed.length; index++) {
            if (index > 0) {
                text.append(File.pathSeparator);
            }
            text.append(listed[index]);
        }
        return text.toString();
    }

    /** 上游语义：{@code list()} 结果是否缓存；任何改动分量表的操作都会让缓存失效。 */
    public void setCache(boolean cache) {
        this.cache = cache;
    }

    @Override
    public Object clone() {
        try {
            Path copy = (Path) super.clone();
            return copy;
        } catch (CloneNotSupportedException impossible) {
            throw new IllegalStateException("Path is Cloneable; clone() must not fail", impossible);
        }
    }

    /** 上游对「没有路径」的答复是 {@code BuildException("No path specified")}；{@code null} 走同一条路。 */
    private static Path requirePath(Path other) {
        if (other == null) {
            throw new BuildException("No path specified");
        }
        return other;
    }

    /** 上游 {@code Path$PathElement#setLocation(null)} 会留下一条空分量，到 {@code list()} 才炸；这里提前拒。 */
    private static File requireFile(File file) {
        if (file == null) {
            throw new BuildException("No file specified");
        }
        return file;
    }

    private String resolve(String element) {
        File file = new File(element);
        if (file.isAbsolute()) {
            return file.getPath();
        }
        File baseDir = project == null ? null : project.getBaseDir();
        if (baseDir == null) {
            return file.getPath();
        }
        return new File(baseDir, element).getPath();
    }

    private static List<String> split(String path) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        for (int index = 0; index < path.length(); index++) {
            char character = path.charAt(index);
            if (character == ';' || character == ':') {
                parts.add(path.substring(start, index));
                start = index + 1;
            }
        }
        parts.add(path.substring(start));
        return parts;
    }
}
