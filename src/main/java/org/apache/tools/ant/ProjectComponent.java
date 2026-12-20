package org.apache.tools.ant;

/**
 * 上游 {@code ant} 1.10.15 的 {@code org.apache.tools.ant.ProjectComponent}：带「所属项目 + 位置 +
 * 描述」的抽象基类，{@code Task} 与 {@code types.DataType} 都从它派生。
 *
 * <h2>为什么这一层必须存在</h2>
 *
 * <p>{@code CppTask}（{@code jcpp-1.4.14.jar}，见 {@link BuildException} 的语料证据）在字节码里
 * {@code extends org/apache/tools/ant/taskdefs/Copy}，而上游的 {@code Copy → Task → ProjectComponent}。
 * 继承链上少一环，{@code CppTask} 自身就加载不起来——它调用的 {@code getProject()} 是这一层的方法。
 *
 * <h2>对齐情况（{@code javap -p} 原文，ant 1.10.15）</h2>
 *
 * <pre>
 * public abstract class org.apache.tools.ant.ProjectComponent implements java.lang.Cloneable {
 *   protected org.apache.tools.ant.Project project;
 *   protected org.apache.tools.ant.Location location;
 *   protected java.lang.String description;
 *   public void setProject(org.apache.tools.ant.Project);
 *   public org.apache.tools.ant.Project getProject();
 *   public org.apache.tools.ant.Location getLocation();
 *   public void setLocation(org.apache.tools.ant.Location);
 *   public void setDescription(java.lang.String);
 *   public java.lang.String getDescription();
 *   public void log(java.lang.String);
 *   public void log(java.lang.String, int);
 *   public java.lang.Object clone() throws java.lang.CloneNotSupportedException;
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表全部成员。<b>没实现</b>：无（本类不含宿主能力）。
 *
 * <p>一处与上游的**有意偏离**，写在明处：上游 {@link #log(String)} 在 {@code project == null} 时
 * 抛 {@code NullPointerException}（直接调 {@code project.log(...)}）。我们改成抛
 * {@link IllegalStateException} 并带上「哪个组件没有项目」——同样是失败，但读日志的人不用再猜
 * NPE 是谁的。这里不允许「项目为空就静默丢日志」：那会让 ant 任务的告警无声消失。
 */
public abstract class ProjectComponent implements Cloneable {

    protected Project project;

    protected Location location;

    protected String description;

    public void setProject(Project project) {
        this.project = project;
    }

    public Project getProject() {
        return project;
    }

    public Location getLocation() {
        return location;
    }

    public void setLocation(Location location) {
        this.location = location;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    public void log(String message) {
        log(message, Project.MSG_INFO);
    }

    public void log(String message, int level) {
        if (project == null) {
            throw new IllegalStateException(
                    getClass().getName() + " has no project: setProject(Project) must be called before log(...)");
        }
        project.log(message, level);
    }

    @Override
    public Object clone() throws CloneNotSupportedException {
        return super.clone();
    }
}
