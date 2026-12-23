package cpw.mods.modlauncher.api;

/**
 * 上游 {@code cpw.mods:modlauncher:10.0.9}（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）的公开接口。
 *
 * <p>upstream: cpw.mods.modlauncher.api.ITransformerActivity（modlauncher 10.0.9）——本文件声明上游的全部公开面。
 *
 * <p>本类<b>能机器生成</b>（纯声明面）；只有嵌套枚举 {@link Type} 是手写的，因为上游枚举常量的标签值
 * （{@code "pl"} / {@code "xf"} / {@code "re"}）在字节里是构造实参，生成器不还原构造实参。
 *
 * <p>已实现：两个常量（取值与上游 {@code ldc} 常量一致）与嵌套枚举 {@link Type}（常量顺序、标签、{@code getLabel()} 全部按上游）。
 * 未实现：无。本接口只有抽象方法，方法体由模组的实现类提供，我们不需要也不应该提供实现。
 */
public interface ITransformerActivity {
    static final java.lang.String CLASSLOADING_REASON = "classloading";
    static final java.lang.String COMPUTING_FRAMES_REASON = "computing_frames";

    java.lang.String getActivityString();

    java.lang.String[] getContext();

    ITransformerActivity.Type getType();

    /**
     * 上游 {@code ITransformerActivity$Type}：标签值取自上游 {@code <clinit>} 的构造实参。
     *
     * <p>已实现：三个常量与 {@link #getLabel()}。
     */
    enum Type {
        PLUGIN("pl"),
        TRANSFORMER("xf"),
        REASON("re");

        private final String label;

        Type(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }
}
