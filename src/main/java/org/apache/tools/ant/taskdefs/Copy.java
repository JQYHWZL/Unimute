package org.apache.tools.ant.taskdefs;

import java.io.File;
import java.util.Locale;
import org.apache.tools.ant.BuildException;
import org.apache.tools.ant.Task;

/**
 * 上游 {@code ant} 1.10.15 的 {@code org.apache.tools.ant.taskdefs.Copy}：ant 的 {@code <copy>} 任务。
 *
 * <h2>语料证据（这是本批最硬的一条）</h2>
 *
 * <pre>
 * iris-1.7.6+mc1.20.1.jar!/META-INF/jars/jcpp-1.4.14.jar!/org/anarres/cpp/CppTask
 *   本类声明：  extends org/apache/tools/ant/taskdefs/Copy
 *   常量池：    Class #88 = org/apache/tools/ant/taskdefs/Copy
 *               Methodref  Copy."&lt;init&gt;"()V
 * </pre>
 *
 * <p>{@code oculus-mc1.20.1-1.8.0.jar} 带同一份 {@code jcpp}。也就是说：**{@code CppTask} 的父类就是本类**，
 * 少一个构造器，整个 {@code CppTask} 加载失败（{@code NoClassDefFoundError}，错在模组那一侧显示）。
 *
 * <h2>对齐情况（{@code javap -p} 原文，ant 1.10.15）</h2>
 *
 * <pre>
 * public class org.apache.tools.ant.taskdefs.Copy extends org.apache.tools.ant.Task {
 *   public org.apache.tools.ant.taskdefs.Copy();
 *   public void setFile(java.io.File);
 *   public void setTofile(java.io.File);
 *   public void setTodir(java.io.File);
 *   public void setPreserveLastModified(java.lang.String);
 *   public void setPreserveLastModified(boolean);
 *   public boolean getPreserveLastModified();
 *   public void setFiltering(boolean);
 *   public void setOverwrite(boolean);
 *   public void setForce(boolean);
 *   public boolean getForce();
 *   public void setFlatten(boolean);
 *   public void setVerbose(boolean);
 *   public void setIncludeEmptyDirs(boolean);
 *   public void setQuiet(boolean);
 *   public void setEnableMultipleMappings(boolean);
 *   public boolean isEnableMultipleMapping();
 *   public void setFailOnError(boolean);
 *   public void setEncoding(java.lang.String);
 *   public java.lang.String getEncoding();
 *   public void setOutputEncoding(java.lang.String);
 *   public java.lang.String getOutputEncoding();
 *   public void setGranularity(long);
 *   public void execute() throws org.apache.tools.ant.BuildException;
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表全部成员。属性类成员按上游存进字段并做同样的入参检查
 * （{@code setFile(null)} → {@code BuildException("No file specified")}、
 * {@code setTofile(null)} / {@code setTodir(null)} 各有自己的那句原文、
 * {@code setPreserveLastModified(String)} 只接受 {@code true/yes/on/false/no/off}，其它字符串按上游抛
 * {@code BuildException("Invalid value for attribute preserveLastModified")}）。
 *
 * <p><b>没实现</b>：{@link #execute()} —— 它要真的搬文件，而本宿主没有 ant 的
 * {@code ResourceCollection} / {@code FileUtils} / {@code Mapper} 体系（见「没实现」清单）。
 * 这里**抛 {@link UnsupportedOperationException} 而不是静默返回**：一次「复制了 0 个文件却报告成功」
 * 会让调用方按错误状态继续往下走，那比抛异常难查得多。异常文本直接说明「本宿主不执行 ant 任务」。
 *
 * <p>同样**不声明**的成员（上游有、这里没有，理由是不想用一个空体假装能干活）：
 * {@code createFilterChain()}、{@code createFilterSet()}、{@code addFileset(FileSet)}、
 * {@code add(ResourceCollection)}、{@code createMapper()}、{@code add(FileNameMapper)} ——
 * 它们的参数类型都属于资源集合/过滤器那一族，本批没有实现也不在本批的引用面里。
 */
public class Copy extends Task {

    protected File file;

    protected File destFile;

    protected File destDir;

    protected boolean filtering;

    protected boolean preserveLastModified;

    protected boolean forceOverwrite;

    protected boolean flatten;

    protected boolean includeEmpty;

    protected boolean failonerror = true;

    protected int verbosity;

    private boolean enableMultipleMappings;

    private String encoding;

    private String outputEncoding;

    public Copy() {
    }

    public void setFile(File file) {
        if (file == null) {
            throw new BuildException("No file specified");
        }
        this.file = file;
    }

    public void setTofile(File destFile) {
        if (destFile == null) {
            throw new BuildException("No file specified for tofile");
        }
        this.destFile = destFile;
    }

    public void setTodir(File destDir) {
        if (destDir == null) {
            throw new BuildException("No directory specified for todir");
        }
        this.destDir = destDir;
    }

    public void setPreserveLastModified(String value) {
        this.preserveLastModified = toBoolean(value);
    }

    public void setPreserveLastModified(boolean value) {
        this.preserveLastModified = value;
    }

    public boolean getPreserveLastModified() {
        return preserveLastModified;
    }

    public void setFiltering(boolean filtering) {
        this.filtering = filtering;
    }

    public void setOverwrite(boolean overwrite) {
        this.forceOverwrite = overwrite;
    }

    public void setForce(boolean force) {
        this.forceOverwrite = force;
    }

    public boolean getForce() {
        return forceOverwrite;
    }

    public void setFlatten(boolean flatten) {
        this.flatten = flatten;
    }

    public void setVerbose(boolean verbose) {
        this.verbosity = verbose ? 2 : 0;
    }

    public void setIncludeEmptyDirs(boolean includeEmpty) {
        this.includeEmpty = includeEmpty;
    }

    public void setQuiet(boolean quiet) {
        this.verbosity = quiet ? 0 : 2;
    }

    public void setEnableMultipleMappings(boolean enable) {
        this.enableMultipleMappings = enable;
    }

    public boolean isEnableMultipleMapping() {
        return enableMultipleMappings;
    }

    public void setFailOnError(boolean failonerror) {
        this.failonerror = failonerror;
    }

    public void setEncoding(String encoding) {
        this.encoding = encoding;
    }

    public String getEncoding() {
        return encoding;
    }

    public void setOutputEncoding(String outputEncoding) {
        this.outputEncoding = outputEncoding;
    }

    public String getOutputEncoding() {
        return outputEncoding;
    }

    public void setGranularity(long granularity) {
        if (granularity < 0) {
            throw new BuildException("granularity must not be negative");
        }
    }

    @Override
    public void execute() throws BuildException {
        throw new UnsupportedOperationException(
                "org.apache.tools.ant.taskdefs.Copy: 本宿主不执行 ant 任务（没有 ResourceCollection/FileUtils 体系），"
                        + "execute() 不可用；属性已记录，但没有复制任何文件");
    }

    /** 上游 {@code Project#toBoolean} 的同义实现：只认 true/yes/on 与 false/no/off，其余按上游抛。 */
    private static boolean toBoolean(String value) {
        String text = value.toLowerCase(Locale.ROOT);
        if (text.equals("true") || text.equals("yes") || text.equals("on")) {
            return true;
        }
        if (text.equals("false") || text.equals("no") || text.equals("off")) {
            return false;
        }
        throw new BuildException("Invalid value for attribute preserveLastModified");
    }
}
