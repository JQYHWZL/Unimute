package dev.unimute.failure;

import java.util.List;
import java.util.Map;

/**
 * 归因证据。每一种证据形态唯一对应一个 {@link FailureKind}，这是三分法可判定的前提：
 * 定责不是“看症状猜”，而是“看手上有没有某种形态的证明”。
 *
 * <pre>
 *   LoaderInternal        -> LOADER_DEFECT   不变量在无任何模组参与时也可被破坏
 *   SingleModArtifact     -> MOD_DEFECT      缺陷位于单个模组制品内部，违反平台规范
 *   ConflictWitness       -> MOD_CONFLICT    最小冲突集：每个单元素子集单独通过，全集失败
 *   IdentityContradiction -> MOD_DEFECT      制品声明与我们自己的身份表<b>直接矛盾</b>（事实矛盾，不是判断）
 * </pre>
 *
 * <h2>{@link IdentityContradiction} 为什么是独立形态</h2>
 *
 * <p>它是 2026-12-20 主导者裁定的**第二类证据**：{@code MOD_DEFECT} 通常要指向上游同一失败，
 * 但「它声明 {@code minecraft="[1.21,)"} 而我们答 1.20.1」不需要上游——那是两句话摆在一起就有结论的矛盾。
 * 它与上游对照**分开成一种形态**（而不是在理由里加个标记），因为报表要分开计数：
 * 「上游也跑不通」与「它要的版本我们根本不是」是两种不同的模组缺陷，合成一个数就没人能据此做决定。
 *
 * <p>边界写死在这里：这一档只适用于<b>声明直接矛盾</b>，不能扩大到「我们觉得它不合理」。
 */
public sealed interface Attribution {

    /** 唯一对应的归因标签。 */
    FailureKind kind();

    /**
     * 加载器不变量被破坏：与任何具体模组的语义无关，同一个不变量对任意输入都可复现失败。
     *
     * @param loaderComponent 加载器组件，例如 "mixin-preflight"、"fabric-converter"
     * @param invariant       被破坏的不变量，必须是可复述的命题
     * @param reproducibleWithoutAnyMod 是否能在不涉及任何模组语义的情况下复现
     */
    record LoaderInternal(String loaderComponent, String invariant, boolean reproducibleWithoutAnyMod)
            implements Attribution {
        @Override
        public FailureKind kind() {
            return FailureKind.LOADER_DEFECT;
        }
    }

    /**
     * 环境不满足：制品<b>合法</b>声明了必需依赖，而这次装载集合里没有任何制品提供它。
     *
     * <p>与 {@link SingleModArtifact} 的分界只有一条：那里的缺陷在制品内部（声明的字节写坏了），
     * 这里的声明按平台格式完全成立——缺的是「这次装了哪些件」。
     *
     * @param modId        声明方模组标识
     * @param missingModId 它要求而这次集合里没有的那一件的标识
     * @param installSide  安装侧的具体事实（哪一条依赖声明、要什么范围、这一批语料里有没有同名件）
     */
    record EnvironmentFact(String modId, String missingModId, String installSide) implements Attribution {
        public EnvironmentFact {
            if (modId == null || modId.isBlank()
                    || missingModId == null || missingModId.isBlank()
                    || installSide == null || installSide.isBlank()) {
                throw new IllegalArgumentException(
                        "环境缺件的归因必须写清「谁要什么、为什么算安装侧」：缺一项就变成一句猜测");
            }
        }

        @Override
        public FailureKind kind() {
            return FailureKind.ENVIRONMENT;
        }
    }

    /**
     * 单个模组制品违反平台规范，且缺陷位置能定位到该制品内部。
     *
     * @param modId                 该模组的标识（元数据缺失时用制品标识）
     * @param platformSpec          被违反的平台规范标识（例如 fabric.mod.json schema）
     * @param locationsInModArtifact 制品内部定位，例如 "fabric.mod.json#/version"
     */
    record SingleModArtifact(String modId, String platformSpec, List<String> locationsInModArtifact)
            implements Attribution {
        @Override
        public FailureKind kind() {
            return FailureKind.MOD_DEFECT;
        }
    }

    /**
     * 模组间冲突的最小见证：冲突集至少两个模组，且其中每个模组单独存在时判定为通过。
     *
     * @param minimalConflictSet 最小冲突集（元素唯一、长度 ≥ 2）
     * @param singletonVerdicts  单元素子集的独立判定结果，必须全为 true 才成立
     */
    /**
     * 制品声明与我们自己的身份表直接矛盾：两句话摆在一起即可判定，不需要上游对照。
     *
     * @param modId      声明方模组标识（取不到时用制品文件名——那也是一个明确的身份）
     * @param declared   制品声明原文（例如 {@code minecraft="[1.21,)"}，或它要求而身份表里没有的加载器版本）
     * @param ourIdentity 我们答的身份那一行（{@code minecraft=1.20.1 …}），由身份表生成，不许手写
     */
    record IdentityContradiction(String modId, String declared, String ourIdentity) implements Attribution {
        @Override
        public FailureKind kind() {
            return FailureKind.MOD_DEFECT;
        }
    }

    record ConflictWitness(List<String> minimalConflictSet, Map<String, Boolean> singletonVerdicts)
            implements Attribution {
        @Override
        public FailureKind kind() {
            return FailureKind.MOD_CONFLICT;
        }
    }
}
