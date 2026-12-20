package org.apache.tools.ant.types;

import org.apache.tools.ant.BuildException;
import org.apache.tools.ant.Project;

/**
 * 上游 {@code ant} 1.10.15 的 {@code org.apache.tools.ant.types.Reference}：「按 id 引用另一个
 * 已定义对象」的载体，{@code DataType#setRefid} 的参数类型。
 *
 * <h2>对齐情况（{@code javap -p} 原文，ant 1.10.15）</h2>
 *
 * <pre>
 * public class org.apache.tools.ant.types.Reference {
 *   public org.apache.tools.ant.types.Reference();
 *   public org.apache.tools.ant.types.Reference(java.lang.String);
 *   public org.apache.tools.ant.types.Reference(org.apache.tools.ant.Project, java.lang.String);
 *   public void setRefId(java.lang.String);
 *   public java.lang.String getRefId();
 *   public void setProject(org.apache.tools.ant.Project);
 *   public org.apache.tools.ant.Project getProject();
 *   public &lt;T&gt; T getReferencedObject(org.apache.tools.ant.Project) throws org.apache.tools.ant.BuildException;
 *   public &lt;T&gt; T getReferencedObject() throws org.apache.tools.ant.BuildException;
 * }
 * </pre>
 *
 * <p><b>实现了</b>：两个构造器、{@link #setRefId}、{@link #getRefId}、{@link #setProject}、
 * {@link #getProject} —— 都是纯数据，按上游语义（id 可以为 {@code null}，上游不校验）。
 *
 * <p><b>没实现</b>：两个 {@code getReferencedObject(...)}。上游的语义是
 * 「拿 {@code project.getReference(refid)} 把对象取回来」，而本宿主的 {@code Project} 没有引用表
 * （见 {@code org.apache.tools.ant.Project} 的「没实现」清单）。这里**抛
 * {@link UnsupportedOperationException} 并说明原因**，不返回 {@code null}：
 * 一个 {@code null} 会被调用方当成「引用没配」，而真实原因是「我们根本没有引用表」，
 * 两种状态在调用方那里会走不同的分支。
 */
public class Reference {

    private String refid;

    private Project project;

    public Reference() {
    }

    public Reference(String refid) {
        this.refid = refid;
    }

    public Reference(Project project, String refid) {
        this.project = project;
        this.refid = refid;
    }

    public void setRefId(String refid) {
        this.refid = refid;
    }

    public String getRefId() {
        return refid;
    }

    public void setProject(Project project) {
        this.project = project;
    }

    public Project getProject() {
        return project;
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本宿主没有 ant 的对象引用表（见类注释）
     */
    public <T> T getReferencedObject(Project fallback) throws BuildException {
        throw unsupported();
    }

    /**
     * @throws UnsupportedOperationException 恒抛：本宿主没有 ant 的对象引用表（见类注释）
     */
    public <T> T getReferencedObject() throws BuildException {
        throw unsupported();
    }

    private UnsupportedOperationException unsupported() {
        return new UnsupportedOperationException(
                "org.apache.tools.ant.types.Reference: 本宿主没有 ant 的对象引用表（Project#getReference 未实现），"
                        + "refid=" + refid + " 无法解析");
    }
}
