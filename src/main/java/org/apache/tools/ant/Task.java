package org.apache.tools.ant;

import java.io.IOException;

/**
 * 上游 {@code ant} 1.10.15 的 {@code org.apache.tools.ant.Task}：ant 任务的抽象基类。
 *
 * <h2>谁在链上</h2>
 *
 * <p>{@code CppTask extends org.apache.tools.ant.taskdefs.Copy}（语料 {@code jcpp-1.4.14.jar}，
 * 见 {@link BuildException}），上游的链是 {@code Copy → Task → ProjectComponent}。少了这一环，
 * {@code CppTask} 自己加载不了。
 *
 * <h2>对齐情况（{@code javap -p} 原文，ant 1.10.15，我们声明的那一段）</h2>
 *
 * <pre>
 * public abstract class org.apache.tools.ant.Task extends org.apache.tools.ant.ProjectComponent {
 *   public org.apache.tools.ant.Task();
 *   public void setTaskName(java.lang.String);
 *   public java.lang.String getTaskName();
 *   public void setTaskType(java.lang.String);
 *   public java.lang.String getTaskType();
 *   public void init() throws org.apache.tools.ant.BuildException;
 *   public void execute() throws org.apache.tools.ant.BuildException;
 *   protected void handleOutput(java.lang.String);
 *   protected void handleFlush(java.lang.String);
 *   protected int handleInput(byte[], int, int) throws java.io.IOException;
 *   protected void handleErrorOutput(java.lang.String);
 *   protected void handleErrorFlush(java.lang.String);
 *   public void log(java.lang.String);
 *   public void log(java.lang.String, int);
 *   public void log(java.lang.Throwable, int);
 *   public void log(java.lang.String, java.lang.Throwable, int);
 *   public final void perform();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表全部成员。默认体照抄上游：{@code init()} 与 {@code execute()} 是空方法
 * （上游就是空方法体，子类覆盖它做事）；{@code handleOutput} 打到 {@code System.out}、
 * {@code handleErrorOutput} 打到 {@code System.err}（上游经 {@code Project} 的日志分发，最终落点相同）；
 * {@code handleInput} 从 {@code System.in} 读（上游同样读默认输入流）。
 *
 * <p><b>没实现</b>：
 * <ul>
 *   <li>{@code setOwningTarget(Target)} / {@code getOwningTarget()} / {@code bindToOwner(Task)}：
 *       要 {@code org.apache.tools.ant.Target}，语料里没有引用；</li>
 *   <li>{@code getRuntimeConfigurableWrapper()} / {@code setRuntimeConfigurableWrapper(...)} /
 *       {@code maybeConfigure()} / {@code reconfigure()} / {@code getWrapper()}：要
 *       {@code org.apache.tools.ant.RuntimeConfigurable}，那是 ant 自己的 XML 配置绑定；
 *       本宿主不解析 {@code build.xml}，声明它们等于假装能配置；</li>
 *   <li>{@link #perform()} **不调用** {@code maybeConfigure()}（见上），只调 {@link #execute()}。
 *       上游的 {@code perform()} 会先绑定属性再执行，我们少了绑定这一步，所以凡是靠 {@code build.xml}
 *       设参数的调用都会失败在执行阶段而不是配置阶段——这是有意选的方向：**能执行的一定执行，
 *       不能配置的绝不假装配置成功。**</li>
 * </ul>
 */
public abstract class Task extends ProjectComponent {

    private String taskName;

    private String taskType;

    public void setTaskName(String taskName) {
        this.taskName = taskName;
    }

    public String getTaskName() {
        return taskName;
    }

    public void setTaskType(String taskType) {
        this.taskType = taskType;
    }

    public String getTaskType() {
        return taskType;
    }

    public void init() throws BuildException {
    }

    public void execute() throws BuildException {
    }

    protected void handleOutput(String output) {
        System.out.print(output);
    }

    protected void handleFlush(String output) {
        handleOutput(output);
    }

    protected int handleInput(byte[] buffer, int offset, int length) throws IOException {
        return System.in.read(buffer, offset, length);
    }

    protected void handleErrorOutput(String output) {
        System.err.print(output);
    }

    protected void handleErrorFlush(String output) {
        handleErrorOutput(output);
    }

    @Override
    public void log(String message) {
        log(message, Project.MSG_INFO);
    }

    @Override
    public void log(String message, int level) {
        super.log(message, level);
    }

    /** 上游字节码原文：{@code t != null} 时转给 {@code log(t.getMessage(), t, level)}，否则什么都不做。 */
    public void log(Throwable throwable, int level) {
        if (throwable != null) {
            log(throwable.getMessage(), throwable, level);
        }
    }

    public void log(String message, Throwable throwable, int level) {
        if (project == null) {
            throw new IllegalStateException(
                    getClass().getName() + " has no project: setProject(Project) must be called before log(...)");
        }
        project.log(this, message, throwable, level);
    }

    /** 上游声明为 {@code final}：调用方拿到的是「执行这一件事」的唯一入口。 */
    public final void perform() {
        try {
            execute();
        } catch (BuildException failure) {
            log(failure, Project.MSG_ERR);
            throw failure;
        }
    }
}
