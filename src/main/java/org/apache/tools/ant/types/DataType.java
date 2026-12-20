package org.apache.tools.ant.types;

import org.apache.tools.ant.BuildException;
import org.apache.tools.ant.Location;
import org.apache.tools.ant.ProjectComponent;

/**
 * 上游 {@code ant} 1.10.15 的 {@code org.apache.tools.ant.types.DataType}：{@code Path} 的抽象基类。
 *
 * <h2>为什么必须存在</h2>
 *
 * <p>上游 {@code Path extends DataType}（字节码实况）。{@code CppTask} 里
 * {@code new Path(getProject())} 之后调 {@code add(Path)} / {@code list()}，这两个方法在 {@code Path} 上，
 * 但 {@code DataType} 那一层持有「按引用 id 取对象」的状态与 {@code setRefid} 判据——少这一层，
 * {@code Path} 的继承关系就与上游不一致，模组按上游写的 {@code setRefid} 调用会落空。
 *
 * <h2>对齐情况（{@code javap -p} 原文，ant 1.10.15，我们声明的那一段）</h2>
 *
 * <pre>
 * public abstract class org.apache.tools.ant.types.DataType extends org.apache.tools.ant.ProjectComponent
 *     implements java.lang.Cloneable {
 *   protected org.apache.tools.ant.types.Reference ref;
 *   protected boolean checked;
 *   public boolean isReference();
 *   public void setRefid(org.apache.tools.ant.types.Reference);
 *   protected java.lang.String getDataTypeName();
 *   public org.apache.tools.ant.types.Reference getRefid();
 *   protected void checkAttributesAllowed();
 *   protected void checkChildrenAllowed();
 *   protected org.apache.tools.ant.BuildException tooManyAttributes();
 *   protected org.apache.tools.ant.BuildException noChildrenAllowed();
 *   protected boolean isChecked();
 *   protected void setChecked(boolean);
 *   public java.lang.String toString();
 *   public java.lang.Object clone() throws java.lang.CloneNotSupportedException;
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表全部成员，语义按上游：设了引用 id 之后 {@link #checkAttributesAllowed()} 抛
 * {@code "You must not specify more than one attribute when using refid"}、
 * {@link #checkChildrenAllowed()} 抛 {@code "You must not specify nested elements when using refid"}；
 * {@link #setRefid} 在 {@code refid == null} 时抛 {@code "You must specify a refid"}。
 *
 * <p><b>没实现</b>：{@code dieOnCircularReference(...)} 一族与
 * {@code getCheckedRef(...)} 一族 —— 它们要 ant 的「对象引用图防环」机制（{@code Stack<Object>} 遍历 +
 * 项目级引用表）。那套机制只有 ant 引擎在 {@code build.xml} 求值时用；本宿主不解析 {@code build.xml}，
 * 声明它们只会把 {@code Project#getReference} 一起拖进来，最终落地成一串空实现。
 */
public abstract class DataType extends ProjectComponent implements Cloneable {

    protected Reference ref;

    protected boolean checked;

    public boolean isReference() {
        return ref != null;
    }

    public void setRefid(Reference reference) throws BuildException {
        if (reference == null) {
            throw new BuildException("You must specify a refid");
        }
        this.ref = reference;
    }

    public Reference getRefid() {
        return ref;
    }

    protected String getDataTypeName() {
        return "DataType";
    }

    protected void checkAttributesAllowed() {
        if (isReference()) {
            throw tooManyAttributes();
        }
    }

    protected void checkChildrenAllowed() {
        if (isReference()) {
            throw noChildrenAllowed();
        }
    }

    protected BuildException tooManyAttributes() {
        return new BuildException("You must not specify more than one attribute when using refid");
    }

    protected BuildException noChildrenAllowed() {
        return new BuildException("You must not specify nested elements when using refid");
    }

    protected boolean isChecked() {
        return checked;
    }

    protected void setChecked(boolean checked) {
        this.checked = checked;
    }

    @Override
    public String toString() {
        return getDataTypeName() + " at " + (location == null ? Location.UNKNOWN_LOCATION : location);
    }

    @Override
    public Object clone() throws CloneNotSupportedException {
        return super.clone();
    }
}
