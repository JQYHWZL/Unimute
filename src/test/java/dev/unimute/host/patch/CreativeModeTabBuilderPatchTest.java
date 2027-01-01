package dev.unimute.host.patch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.inject.patch.ClassPatchAppender;
import dev.unimute.inject.patch.ForgeVanillaPatchTable;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * {@code CreativeModeTab.builder()}（无参）：Forge 47.4.28 补在原版 {@code class_1761} 上的静态工厂。
 *
 * <p>真机实据（r45o）：六件制品同一个 {@code NoSuchMethodError: net.minecraft.class_1761$class_7913
 * net.minecraft.class_1761.builder()}（create、Steam_Rails 同包的 create、touhoulittlemaid、
 * true_power_of_maid、solmaid、waystones 的 balm）。上游补丁把
 * {@code public static CreativeModeTab.Builder builder()} 加在类上，体为 {@code new Builder(Row.TOP, 0)}；
 * 原版 1.20.1 只有两参的 {@code method_47307(Row, int)}。
 *
 * <p>这里钉四件事，全部对着 {@code libs/minecraft-1.20.1-intermediary.jar} 的真字节：
 * <ol>
 *   <li>表里那一行点名了程序化 donor 与 {@code builder}；</li>
 *   <li>标签走真实解析路径（{@link ForgePatchMembers#lookupFrom}）拿得到字节，且 donor 与表一一对应；</li>
 *   <li>补到真 {@code class_1761} 上的方法体与上游语义等价：{@code Row.TOP → 0 → method_47307 → return}，
 *       而原版 {@code method_47307} 的字节体就是 {@code new Builder(row, pos)}；</li>
 *   <li>{@code field_41049} 确实是枚举 {@code Row} 的 {@code TOP} 常量（枚举 {@code <clinit>} 里
 *       {@code ldc "TOP"} 后 {@code putstatic} 的那个字段）——写错槽位会把 {@code Row.BOTTOM} 当成上排。</li>
 * </ol>
 */
class CreativeModeTabBuilderPatchTest {

    private static final String VANILLA_JAR = "libs/minecraft-1.20.1-intermediary.jar";
    private static final String TARGET = "net/minecraft/class_1761";
    private static final String ROW = "net/minecraft/class_1761$class_7915";
    private static final String BUILDER = "net/minecraft/class_1761$class_7913";
    private static final String MEMBER = "builder";
    private static final String MEMBER_DESCRIPTOR = "()L" + BUILDER + ";";

    @Test
    void theTableRowNamesTheProgrammaticDonorAndTheUpstreamMember() {
        List<ForgeVanillaPatchTable.Entry> rows = ForgeVanillaPatchTable.entries().stream()
                .filter(entry -> entry.targetClass().equals(TARGET))
                .toList();
        assertEquals(1, rows.size(), "class_1761 只能有一行：两行追加同一个 builder 就是 ClassFormatError");

        ForgeVanillaPatchTable.Entry row = rows.get(0);
        assertEquals("net.minecraft.world.item.CreativeModeTab", row.officialName());
        assertEquals(ForgeVanillaPatchTable.Kind.PATCHED_MEMBER, row.kind(),
                "上游补丁把 builder() 直接加在 CreativeModeTab 类上（不是接口 default）");
        assertEquals(TARGET, row.declaredBy(),
                "declaredBy 必须是目标类本身：模组字节的 owner 是 class_1761，需求判据按它匹配");
        assertEquals(ProgrammaticDonors.CREATIVE_MODE_TAB_BUILDER, row.donorClass(),
                "表里那一行的 donorClass 必须是程序化标签本身");
        assertTrue(row.members().stream().anyMatch(member -> member.name().equals(MEMBER)
                        && member.descriptor().equals(MEMBER_DESCRIPTOR)),
                "真机 NoSuchMethodError 点名的就是 builder" + MEMBER_DESCRIPTOR + "，表里缺这一行就没人补它");
    }

    @Test
    void theLabelResolvesWithoutThePublishedNameTableAndTheDonorMatchesTheRow() throws IOException {
        assertTrue(ProgrammaticDonors.labels().contains(ProgrammaticDonors.CREATIVE_MODE_TAB_BUILDER),
                "标签必须登记在 ProgrammaticDonors.labels() 里，否则覆盖检查会把它当成分发漏条目");

        byte[] donor = ForgePatchMembers.lookupFrom(Map.of(), entry -> {
            throw new AssertionError("程序化标签不该去名表/资源里取条目，实际去取了 " + entry);
        }).apply(ProgrammaticDonors.CREATIVE_MODE_TAB_BUILDER);

        ClassNode node = read(donor);
        assertEquals(ProgrammaticDonors.CREATIVE_MODE_TAB_BUILDER, node.name,
                "解析出来的必须是这份 donor 自己的字节（按标签查得到，而不是碰巧有字节）");

        ForgeVanillaPatchTable.Entry row = ForgeVanillaPatchTable.entries().stream()
                .filter(entry -> entry.targetClass().equals(TARGET))
                .findFirst()
                .orElseThrow(() -> new AssertionError("表里没有 " + TARGET + " 这一行"));
        Set<String> declared = new HashSet<>();
        node.methods.forEach(method -> declared.add(method.name + method.desc));
        node.fields.forEach(field -> declared.add(field.name + field.desc));
        Set<String> wanted = new HashSet<>();
        row.members().forEach(member -> wanted.add(member.name() + member.descriptor()));
        assertEquals(wanted, declared,
                "donor 与表必须一一对应：多了会被原样搬进原版类，少了追加器会在定义期拒绝整份字节。实际 donor="
                        + declared + " 表=" + wanted);
    }

    @Test
    void patchingTheRealVanillaClassGrowsAStaticBuilderThatDelegatesToTheVanillaTwoArgFactory()
            throws IOException {
        byte[] vanilla = vanillaBytes(TARGET);
        ClassNode before = read(vanilla);
        assertFalse(before.methods.stream().anyMatch(method -> method.name.equals(MEMBER)),
                "前置：原版 class_1761 里本来就没有 builder（有的话再补就是重复成员）");

        byte[] donor = ProgrammaticDonors.bytes(ProgrammaticDonors.CREATIVE_MODE_TAB_BUILDER)
                .orElseThrow(() -> new AssertionError("程序化 donor 取不到"));
        ClassPatchAppender.Result result = ClassPatchAppender.apply(vanilla, donor,
                ForgeVanillaPatchTable.membersOf(TARGET));
        assertTrue(result.applied(), "补丁没落上: " + result.code() + " " + result.detail());

        ClassNode patched = read(result.bytes());
        MethodNode builder = patched.methods.stream()
                .filter(method -> method.name.equals(MEMBER) && method.desc.equals(MEMBER_DESCRIPTOR))
                .findFirst()
                .orElseThrow(() -> new AssertionError("补完的 class_1761 上找不到 builder" + MEMBER_DESCRIPTOR));
        assertTrue((builder.access & Opcodes.ACC_STATIC) != 0,
                "模组那侧是 invokestatic class_1761.builder()，补成实例方法照样 NoSuchMethodError");
        assertTrue((builder.access & Opcodes.ACC_PUBLIC) != 0, "上游声明是 public static");

        assertEquals(List.of(
                        "GETSTATIC " + ROW + ".field_41049 L" + ROW + ";",
                        "ICONST_0",
                        "INVOKESTATIC " + TARGET + ".method_47307 (L" + ROW + ";I)L" + BUILDER + ";",
                        "ARETURN"),
                instructions(builder),
                "builder() 的体必须是 Row.TOP → 0 → 原版两参工厂 method_47307 → return"
                        + "（上游那一句是 new CreativeModeTab.Builder(Row.TOP, 0)）");

        // 上游那句 new Builder(Row.TOP, 0) 与委托 method_47307 等价：原版两参工厂的字节体就是 new Builder(row, pos)。
        MethodNode twoArg = before.methods.stream()
                .filter(method -> method.name.equals("method_47307")
                        && method.desc.equals("(L" + ROW + ";I)L" + BUILDER + ";"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("原版 class_1761 里没有两参工厂 method_47307(Row,int)Builder"));
        assertEquals(List.of(
                        "NEW " + BUILDER,
                        "DUP",
                        "ALOAD 0",
                        "ILOAD 1",
                        "INVOKESPECIAL " + BUILDER + ".<init> (L" + ROW + ";I)V",
                        "ARETURN"),
                instructions(twoArg),
                "method_47307 的实读体应当是 new Builder(row, pos)：builder() 委托它才与上游 new Builder(Row.TOP,0) 等价");
    }

    @Test
    void theRowTopConstantIsTheFieldTheRowEnumAssignsToTop() throws IOException {
        ClassNode rowEnum = read(vanillaBytes(ROW));
        FieldNode field = rowEnum.fields.stream()
                .filter(candidate -> candidate.name.equals("field_41049"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Row 枚举里没有 field_41049：Row.TOP 槽位的锚点写错了"));
        assertEquals("L" + ROW + ";", field.desc, "Row.TOP 的字段类型必须是 Row 自己");

        MethodNode clinit = rowEnum.methods.stream()
                .filter(method -> method.name.equals("<clinit>"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Row 枚举没有 <clinit>"));
        String lastString = null;
        List<String> named = new ArrayList<>();
        for (AbstractInsnNode insn : clinit.instructions.toArray()) {
            if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof String text) {
                lastString = text;
            } else if (insn instanceof FieldInsnNode fieldInsn && fieldInsn.getOpcode() == Opcodes.PUTSTATIC
                    && fieldInsn.name.equals("field_41049")) {
                named.add(lastString);
            }
        }
        assertEquals(List.of("TOP"), named,
                "field_41049 必须是 Row 枚举里紧跟 ldc \"TOP\" 之后 putstatic 的那个字段——"
                        + "写成 BOTTOM（field_41050）会让 builder() 造出下排的 Builder");
    }

    // ---------------------------------------------------------------- 夹具

    private static byte[] vanillaBytes(String internalName) throws IOException {
        try (ZipFile jar = new ZipFile(VANILLA_JAR)) {
            ZipEntry entry = jar.getEntry(internalName + ".class");
            assertTrue(entry != null, VANILLA_JAR + " 里必须有 " + internalName);
            try (InputStream stream = jar.getInputStream(entry)) {
                return stream.readAllBytes();
            }
        }
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    /** 方法体的指令序列文本：只取真指令（跳过标签/行号/帧），足以钉住抄错任何一条。 */
    private static List<String> instructions(MethodNode method) {
        List<String> lines = new ArrayList<>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            int opcode = insn.getOpcode();
            if (opcode < 0) {
                continue;
            }
            // `_N` 形式的操作码（aload_0/iload_1）与 aload 0 / iload 1 是同一条指令的两种编码：
            // 先统一成「基操作码 + 槽号」，否则 donor（visitVarInsn）与真字节（ClassReader）会对不上。
            String text = switch (insn) {
                case FieldInsnNode field -> opcode + " " + field.owner + "." + field.name + " " + field.desc;
                case MethodInsnNode call -> opcode + " " + call.owner + "." + call.name + " " + call.desc;
                case org.objectweb.asm.tree.TypeInsnNode type -> opcode + " " + type.desc;
                case org.objectweb.asm.tree.VarInsnNode local -> baseOpcode(opcode) + " " + local.var;
                default -> String.valueOf(opcode);
            };
            lines.add(mnemonics(text));
        }
        return lines;
    }

    /** {@code _N} 形态归一成基操作码（aload_0..3=42..45、iload_0..3=26..29、istore_0..3=59..62、astore_0..3=75..78）。 */
    private static int baseOpcode(int opcode) {
        if (opcode >= 42 && opcode <= 45) {
            return Opcodes.ALOAD;
        }
        if (opcode >= 26 && opcode <= 29) {
            return Opcodes.ILOAD;
        }
        if (opcode >= 59 && opcode <= 62) {
            return Opcodes.ISTORE;
        }
        if (opcode >= 75 && opcode <= 78) {
            return Opcodes.ASTORE;
        }
        return opcode;
    }

    /** 把操作码数字换成人读的助记符（只覆盖本用例会出现的那几条），便于断言失败时一眼看出差在哪。 */
    private static String mnemonics(String numeric) {
        String[] parts = numeric.split(" ", 2);
        int opcode = Integer.parseInt(parts[0]);
        String name = switch (opcode) {
            case Opcodes.GETSTATIC -> "GETSTATIC";
            case Opcodes.PUTSTATIC -> "PUTSTATIC";
            case Opcodes.ICONST_0 -> "ICONST_0";
            case Opcodes.INVOKESTATIC -> "INVOKESTATIC";
            case Opcodes.INVOKESPECIAL -> "INVOKESPECIAL";
            case Opcodes.ARETURN -> "ARETURN";
            case Opcodes.NEW -> "NEW";
            case Opcodes.DUP -> "DUP";
            case Opcodes.ALOAD -> "ALOAD";
            case Opcodes.ILOAD -> "ILOAD";
            default -> "OP" + opcode;
        };
        return parts.length == 1 ? name : name + " " + parts[1];
    }
}
