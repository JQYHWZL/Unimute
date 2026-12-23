package cpw.mods.modlauncher;

/**
 * 上游 {@code cpw.mods:modlauncher:10.0.9}（sha256=a9b3dcde1434d02702a251ef1d0671dbc90250b349778e1c27151d86c2a4aa81）里的包内可见类。
 *
 * <p>upstream: cpw.mods.modlauncher.ClassTransformer（modlauncher 10.0.9）——上游<b>没有公开成员</b>
 * （两个包内构造器、包内 {@code transform(byte[], String, String)}、私有投票与写盘方法），因此缺口表里
 * 没有它的成员行；但 {@code TransformerClassWriter.createClassWriter} 的签名带着它，类型必须存在，否则整包编不过。
 *
 * <p>本类<b>手写</b>，只声明类型本身（上游公开面为空）。
 *
 * <p>已实现：无（上游公开面为空，没有可实现的公开成员；我们自己的注入管线不走这套 modlauncher 类，
 * 它只是给模组字节码解析签名用的）。
 * 未实现：上游的两个包内构造器与包内 {@code transform} —— 未声明，因为声明了就要有真语义，
 * 而真语义（投票、审计、类落盘）属于我们自己的 {@code dev.unimute.inject} 管线，不该在这里出现第二份。
 */
public class ClassTransformer {
}
