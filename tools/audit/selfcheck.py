#!/usr/bin/env python3
"""反证脚本：在临时目录造已知答案的样本，两个方向都验。

正方向：造出已知的「隐藏错误」，扫描器必须命中，且命中行必须与标注行一致。
反方向：造出「写法怪异但正确」的代码，扫描器必须不报。

样本用 `// EXPECT:` 标注期望（`category/severity` 或 `none`），断言按文件+行精确比对，
所以「指错位置」也会让脚本失败。临时目录每次新建，跑完删掉，不往仓库里落任何东西。

用法：python tools/audit/selfcheck.py
退出码：0 全部通过；1 有断言失败。
"""

from __future__ import annotations

import os
import shutil
import sys
import tempfile

sys.dont_write_bytecode = True  # 不在仓库里留 __pycache__
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import hidden_audit as ha  # noqa: E402

FIXTURES = {
    # ================= 形态 8：输入形态对不上就静默跳过 =================
    # 正面样本照抄 IrSpecDocTest 的形状：正则只认「必填|可选」，文档里写的「选填」永远匹配不上，
    # 而匹配不上的行直接 continue —— 两边永远相等，因为对不上的那部分从没参与比较。
    # 字段上的正则 + 没有 else 的 if：IrSpecDocTest 的真身（没有 continue，只是把命中的行放进 map）。
    "src/test/java/fx8/FieldPatternDoc.java": """package fx8;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class FieldPatternDoc {

    private static final Pattern ROW = Pattern.compile("^\|\s*(必填|可选)\s*\|$");

    static Map<String, String> read(Path doc) throws Exception {
        Map<String, String> rows = new LinkedHashMap<>();
        for (String line : Files.readAllLines(doc)) {
            Matcher matcher = ROW.matcher(line);
            if (matcher.matches()) { // EXPECT: silent-skip/MED
                rows.put(matcher.group(1), matcher.group(1));
            }
        }
        return rows;
    }
}
""",
    "src/test/java/fx8/NarrowDocTable.java": """package fx8;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class NotesBeforeSkip {

    private static final Pattern ROW = Pattern.compile("^(必填|可选)$");

    /** 反方向：跳过前留了一行**带码**的 notes（会由调用方打进启动行），不是静默跳过。 */
    static int countOrStop(Path doc, java.util.List<String> notes) throws Exception {
        int seen = 0;
        for (String line : Files.readAllLines(doc)) {
            Matcher matcher = ROW.matcher(line);
            if (!matcher.matches()) {
                notes.add("code=ROW_SHAPE_UNKNOWN line=" + line);
                return -1; // EXPECT: none
            }
            seen++;
        }
        return seen;
    }
}

final class NarrowDocTable {

    private static final Pattern ROW = Pattern.compile("^(必填|可选)$");

    static int countRecognised(Path doc) throws Exception {
        int seen = 0;
        for (String line : Files.readAllLines(doc)) {
            Matcher matcher = ROW.matcher(line);
            if (!matcher.matches()) {
                continue; // EXPECT: silent-skip/MED
            }
            seen++;
        }
        return seen;
    }

    /** 反证：认不出的行必须报错，不许跳过。 */
    static int countStrict(Path doc) throws Exception {
        int seen = 0;
        for (String line : Files.readAllLines(doc)) {
            if (!line.isBlank()) {
                seen++;
            }
        }
        return seen; // EXPECT: none
    }
}
""",

    # ================= 形态 1：非直接调用的消费形态（方法引用 / 字符串名） =================
    # 真事：`WatchdogHooks.java:82` 用 `HealthMonitor::isBlocked` 把读口交给看门狗，
    # 全仓没有一处 `isBlocked(`。分词器把 `::` 拆成两个 ':' 时，这条消费从来不算数，
    # 于是「已接线」被判成「零消费」——假缺口比真缺口更贵。
    "src/main/java/fx9/MethodRefHost.java": '''package fx9;

/** 反向样本：唯一的消费点是 `Type::name` 方法引用。 */
public final class MethodRefHost {

    /** 只由 WatchdogLike 里的 `MethodRefHost::isBlocked` 引用。 */
    public static boolean isBlocked() { // EXPECT: none
        return System.nanoTime() == 0L;
    }

    /** 真零消费：方法引用也没有。 */
    public static String nobodyReads() { // EXPECT: unconsumed/MED
        return String.valueOf(1);
    }
}
''',

    "src/main/java/fx9/WatchdogLike.java": '''package fx9;

import java.util.function.BooleanSupplier;

/** 抄 WatchdogHooks:82 的形状：方法引用作为函数式接口实参交给别的组件。 */
final class WatchdogLike {

    static BooleanSupplier attach() {
        return MethodRefHost::isBlocked; // EXPECT: none
    }
}
''',

    # 字符串形式的名字（反射按名取成员）：类名与成员名同时以字符串出现，才算「按名装载」的证据。
    "src/main/java/fx9/ReflectiveHost.java": '''package fx9;

public final class ReflectiveHost {

    /** 只被 ReflectiveLoader 用 `getMethod("isReflectivelyRead")` 取到。 */
    public static boolean isReflectivelyRead() { // EXPECT: string-consumed/LOW
        return System.nanoTime() == 0L;
    }

    /** 真零消费：没有调用、没有方法引用、也没有字符串名。 */
    public static String alsoNobodyReads() { // EXPECT: unconsumed/MED
        return String.valueOf(2);
    }
}
''',

    "src/main/java/fx9/ReflectiveLoader.java": '''package fx9;

final class ReflectiveLoader {

    static Object load() throws Exception {
        Class<?> type = Class.forName("fx9.ReflectiveHost");
        return type.getMethod("isReflectivelyRead");
    }
}
''',

    # ================= 形态 1：已定义但无人消费 =================
    # ---- 正方向 ----
    "src/main/java/fx/Positives.java": '''package fx;

/** 反证样本：这里每一条都是已知的「承载了但没人消费」。 */
public final class Positives {

    public final String carrier;

    /** 只被赋值、从不被读取的字段。 */
    public String neverRead; // EXPECT: write-only-field/HIGH

    public Positives(String carrier) {
        this.carrier = carrier;
        this.neverRead = carrier;
    }

    /** 旗舰形态：判断写好了，没有任何调用方按它拒绝。 */
    public boolean hasUnrecognized() { // EXPECT: unconsumed/HIGH
        return false;
    }

    /** 普通公开方法，全仓 0 引用。 */
    public String describeCarrier() { // EXPECT: unconsumed/MED
        return carrier;
    }

    /** 只有 src/test 调用的产品方法。 */
    public static String onlyTestsCallThis() { // EXPECT: test-only/HIGH
        return "x";
    }
}
''',
    "src/main/java/fx/Code.java": '''package fx;

/** 枚举常量里有一个从来没人用。 */
public enum Code {
    USED,
    NEVER_USED // EXPECT: unconsumed/HIGH
}
''',
    # ============ 形态 1：registered-only 的三种形态必须分清（2026-11-30 主导者定） ============
    # ① 注释里提到 ② 码表文件内部的自注册列表 —— 都不是产出；③ 码表文件之外的调用/抛出点 —— 才算。
    # 少了这条反证，`notes.add(CODE.code() + " …")` 这种最典型的产出点会被算成「登记」，
    # 于是真有产出点的码被报成 HIGH（假缺口）；而纯注释提过的码又可能被当成有人用过（假通过）。
    "src/main/java/fx/gap/GapCode.java": '''package fx.gap;

/** 码表：登记与产出分处两地。 */
public enum GapCode {
    PRODUCED_OUTSIDE("A"), // EXPECT: none
    COMMENTED_ONLY("B"), // EXPECT: registered-only/HIGH
    TABLE_ONLY("C"),     // EXPECT: registered-only/HIGH

    private final String text;

    GapCode(String text) {
        this.text = text;
    }

    public String code() {
        return text;
    }

    /** 本文件内的自注册列表：只登记，不算产出。 */
    public static java.util.List<String> registered() {
        return java.util.List.of(PRODUCED_OUTSIDE.code(), COMMENTED_ONLY.code(), TABLE_ONLY.code());
    }
}
''',
    "src/main/java/fx/gap/Producer.java": '''package fx.gap;

import java.util.ArrayList;
import java.util.List;

/** 产出点在码表文件之外。注释里提到的 {@code GapCode.COMMENTED_ONLY} 不算产出。 */
final class Producer {

    List<String> notes() {
        List<String> notes = new ArrayList<>();
        notes.add(GapCode.PRODUCED_OUTSIDE.code() + " 一个内嵌库被跳过");
        return notes;
    }
}
''',
    "src/main/java/fx/Shape.java": '''package fx;

public interface Shape {
    int value();

    int doubled();
}
''',
    # ---- 反方向 ----
    "src/main/java/fx/Negatives.java": '''package fx;

/** 反证样本：这些形态看起来像未消费，其实都被消费了。 */
public final class Negatives implements Shape {

    /** 本文件里以裸名使用（不是外部引用），不许报 unconsumed。 */
    public static final int EXIT_CHILD_FAILED = 3; // EXPECT: internal-only/MED

    @Override
    public int value() { // EXPECT: none
        return 1;
    }

    /** 没有 @Override，但由接口派发调用（Caller 里 shape.doubled()）。 */
    public int doubled() { // EXPECT: none
        return value() * 2;
    }

    /** 只通过方法引用被消费。 */
    public void run() { // EXPECT: none
    }

    private int exitCode() {
        return EXIT_CHILD_FAILED;
    }
}
''',
    "src/main/java/fx/Caller.java": '''package fx;

public final class Caller {

    public int use(Shape shape) {
        Runnable job = new Negatives()::run;
        job.run();
        return shape.doubled() + shape.value() + new Observable().size;
    }
}
''',
    "src/main/java/fx/Unused.java": '''package fx;

/** 真的引用了 Code.USED，所以 USED 不该被报（对照项：有消费者就不许命中）。 */
public final class Unused {

    public Code defaultCode() {
        return Code.USED;
    }
}
''',
    "src/main/java/fx/Observable.java": '''package fx;

/** 公开字段在别的文件里以 `obj.size` 被读取，所以不许报未消费。 */
public final class Observable {

    public int size = 0; // EXPECT: none
}
''',
    "src/test/java/fx/PositiveTest.java": '''package fx;

public final class PositiveTest {

    public String call() {
        return Positives.onlyTestsCallThis();
    }
}
''',
    # ============ 形态 1：消费方式「看不见」的三种形态（2026-12-20 加） ============
    # 这三个判据都是被真实命中逼出来的（整合树 e39b6aa1a 上 24 条新增 HIGH 里的一半），
    # 两个方向都要有：按名消费的不许报「无人消费」，**同类里没被按名提到的那条仍然要报**。
    "src/main/java/fx9/EnumByName.java": '''package fx9;

/** 常量由 valueOf 按名解析：源码里永远不会出现常量名本身。 */
public enum EnumByName {
    RUNS,
    FAILS, // EXPECT: enum-by-name/LOW
    IRRELEVANT
}
''',
    "src/main/java/fx9/EnumReader.java": '''package fx9;

/** 按名解析的消费点：`UpstreamLedger` 读 json 的 outcome 再 valueOf 就是这个形态。 */
final class EnumReader {

    EnumByName parse(String text) {
        return EnumByName.valueOf(text);
    }
}
''',
    "src/main/java/fx9/NeverByName.java": '''package fx9;

/** 反方向：没有任何 valueOf/values 用它，常量照旧算无人消费。 */
public enum NeverByName {
    LONELY // EXPECT: unconsumed/HIGH
}
''',
    # 按名装载：类名与成员名都是字符串（反射 / 生成字节码的 INVOKESTATIC）
    "src/main/java/fx9/ByNameLoaded.java": '''package fx9;

/** 由 ByNameTable 按名字装载：构造器与 attach 都真的有人用，neverMentioned 没人用。 */
public final class ByNameLoaded {

    public ByNameLoaded() { // EXPECT: string-consumed/LOW
    }

    public int attach(String input) { // EXPECT: string-consumed/LOW
        return input.length();
    }

    public int neverMentioned(String input) { // EXPECT: unconsumed/MED
        return input.length();
    }
}
''',
    "src/main/java/fx9/ByNameTable.java": '''package fx9;

/** 按名装载表：类名与成员名都以字符串给出。 */
final class ByNameTable {

    static final String CLASS = "fx9.ByNameLoaded";
    static final String ATTACH = "attach";

    private ByNameTable() {
    }
}
''',
    # 测试里只有裸名（同名局部变量）：不许算「测试在用」，降 weak-ref-only/LOW
    "src/main/java/fx9/Budgeted.java": '''package fx9;

/** 反方向：测试里只有一个同名局部变量，成员本身没人调。 */
public final class Budgeted {

    private int base;

    public int computeFrameBudget() { // EXPECT: weak-ref-only/LOW
        return base + 16;
    }
}
''',
    "src/test/java/fx9/BudgetTest.java": '''package fx9;

final class BudgetTest {

    int shadow() {
        int computeFrameBudget = 16;
        return computeFrameBudget;
    }
}
''',
    # ================= 形态 2：桩与占位 =================
    # ---- 正方向 ----
    "src/main/java/fx2/Stubs.java": '''package fx2;

import java.util.Map;

/** 反证样本：形态 2 的已知桩。 */
public final class Stubs {

    /** 承载字段初始化成空集合：上报出来恒为 0 条。 */
    public Map<String, Integer> tally = Map.of(); // EXPECT: empty-collection-field/MED

    /** 谓词只有一条 return false。 */
    public boolean cancellable() { // EXPECT: stub-return/HIGH
        return false;
    }

    /** 方法名承诺回答「角色是什么」，方法体只有一条 null。 */
    public String describeRole() { // EXPECT: stub-return/HIGH
        return null;
    }

    /** 方法体只有一条空集合返回。 */
    public Map<String, String> declarations() { // EXPECT: stub-empty-collection/HIGH
        return Map.of();
    }

    /** 前面的分支没覆盖到的情形被兜底默认值顶替。 */
    public int countHandlers(String name) { // EXPECT: stub-return/MED
        if (name.isEmpty()) {
            return 0;
        }
        return 0;
    }

    /** 产品路径里可到达的「不支持」。 */
    public void resize(int size) {
        throw new UnsupportedOperationException("不支持调整大小"); // EXPECT: unsupported-throw/MED
    }

    /** 占位异常，消息就是一句 TODO。 */
    public void install() {
        throw new AssertionError("TODO 实现"); // EXPECT: placeholder-throw/HIGH
    }
}
''',
    # ---- 反方向 ----
    "src/main/java/fx2/Honest.java": '''package fx2;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 反证样本：写法怪异但正确，形态 2 一条都不许报。 */
public final class Honest {

    /** 名字说了本意就是空。 */
    public static final Map<String, String> EMPTY = Map.of(); // EXPECT: none

    /** Optional.empty() 是「确实没有」的正确写法。 */
    public Optional<String> find(String id) {
        return Optional.empty(); // EXPECT: none
    }

    /** 循环里逐个筛选，末尾空集合是「没找到」。 */
    public List<String> pick(List<String> input) {
        for (String item : input) {
            if (item.startsWith("x")) {
                return List.of(item);
            }
        }
        return List.of(); // EXPECT: none
    }

    /** 拒绝句里的「占位」不是 TODO。 */
    public Object guard() {
        throw new IllegalStateException("禁止用占位对象顶替实参"); // EXPECT: none
    }

    /** @Override 由父约定决定返回值，返回 null 是合法的。 */
    static final class Visitor {
        @Override
        public String toString() {
            return null; // EXPECT: none
        }
    }
}
''',
    "src/main/java/fx2/Caller2.java": '''package fx2;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 让 fx2 的公开成员有消费者，避免它们同时触发形态 1 的命中。 */
final class Caller2 {

    private Caller2() {
    }

    static Map<String, String> empty() {
        return Honest.EMPTY;
    }

    static Optional<String> find(String id) {
        return new Honest().find(id);
    }

    static List<String> pick(List<String> input) {
        return new Honest().pick(input);
    }
}
''',
    "src/main/java/net/fabricmc/api/FakeEntrypoint.java": '''package net.fabricmc.api;

/** 反证：垫片里没实现的成员按 AGENTS.md 允许抛 UnsupportedOperationException。 */
public final class FakeEntrypoint {

    public void onInitialize() {
        throw new UnsupportedOperationException("上游 ModInitializer 没有这个能力"); // EXPECT: shim-api/LOW
    }
}
''',
    # ================= 形态 2 新增：注解元素常量 / 模板默认值 / 垫片 =================
    "src/main/java/fx2/AnnotationElements.java": '''package fx2;

import java.util.Optional;

record AnnotationElements() {

    Optional<Boolean> flag(String name) {
        return Optional.empty();
    }
}
''',
    "src/main/java/fx2/AnnotationReaders.java": '''package fx2;

/** 反证样本：注解元素容器被收下，读不读是两回事。 */
public final class AnnotationReaders {

    /** 收了却从不读，直接给常量。 */
    public boolean cancellable(AnnotationElements annotation) {
        return false; // EXPECT: annotation-constant/HIGH
    }

    /** 真读了注解元素，常量只是缺省值。 */
    public boolean readsFlag(AnnotationElements annotation) {
        return annotation.flag("cancellable").orElse(false); // EXPECT: none
    }
}
''',
    "src/main/java/fx2/TemplateBase.java": '''package fx2;

/** 反证样本：模板默认值不是桩——子类会覆写它。 */
abstract class TemplateBase {

    boolean cancellable(AnnotationElements annotation) {
        return false; // EXPECT: template-default/LOW
    }
}
''',
    "src/main/java/fx2/TemplateChild.java": '''package fx2;

/** 真读注解元素的覆写，不是桩。 */
final class TemplateChild extends TemplateBase {

    @Override
    boolean cancellable(AnnotationElements annotation) {
        return annotation.flag("cancellable").orElse(false); // EXPECT: none
    }
}
''',
    "src/main/java/net/neoforged/bus/api/NeoEvent.java": '''package net.neoforged.bus.api;

/** 反证：NeoForge 把 bus 搬到 net.neoforged，前缀表漏了它这 9 条就会被算成回归。 */
public final class NeoEvent {

    public boolean isCancelable() { // EXPECT: shim-api/LOW
        return false;
    }
}
''',
    "src/main/java/net/fabricmc/api/FakeSupport.java": '''package net.fabricmc.api;

/** 反证：垫片的公开成员由模组字节码调用，我们自己不调用属正常，单列不剔除。 */
public final class FakeSupport {

    public static boolean isDevelopmentEnvironment() { // EXPECT: shim-api/LOW
        return false;
    }
}
''',
    # ================= 形态 4：测试假绿 =================
    "src/test/java/fx4/FakeGreenTest.java": '''package fx4;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class FakeGreenTest {

    @Disabled("先关掉")
    @Test
    void disabledCase() { // EXPECT: disabled-test/MED
        assertEquals(1, 1);
    }

    @Test
    void noAssertion() { // EXPECT: no-assertion/HIGH
        "x".length();
    }

    /** 断言在辅助方法里：`requireValid(...)` 自己抛，判据就在那一行（不许报 no-assertion）。 */
    @Test
    void assertsThroughHelper() { // EXPECT: none
        requireValid(true);
    }

    /** 反方向：`check*` 只是算一个布尔值，不算断言——放宽到它会把真空用例洗成绿。 */
    @Test
    void checkPrefixIsNotAnAssertion() { // EXPECT: no-assertion/HIGH
        checkSomething(true);
    }

    private static void requireValid(boolean ok) {
        if (!ok) {
            throw new AssertionError("无效");
        }
    }

    private static boolean checkSomething(boolean ok) {
        return ok;
    }

    @Test
    void literalTrue() { // EXPECT: assert-true-literal/HIGH
        assertTrue(true);
    }

    @Test
    void onlyNotNull() { // EXPECT: null-only-assert/MED
        assertNotNull("x");
    }

    @Test
    void skipsWithoutReason() { // EXPECT: assume-skip/MED
        assumeTrue(false);
        assertEquals(1, 1);
    }

    @Test
    void skipsWithReason() { // EXPECT: assume-skip/LOW
        assumeTrue(false, "环境不在本机");
        assertEquals(1, 1);
    }

    @ParameterizedTest
    @ValueSource(strings = {})
    void emptySource(String value) { // EXPECT: empty-parameter-source/HIGH
        assertEquals("x", value);
    }

    @Test
    void honestCase() { // EXPECT: none
        assertEquals(2, 1 + 1);
    }

    @Test(expected = IllegalArgumentException.class)
    void junit4Style() { // EXPECT: none
        throw new IllegalArgumentException("x");
    }
}
''',
    # ============ 形态 1 新增：注册表不算消费 / 整类未被调用 ============
    "src/main/java/fx5/Code.java": '''package fx5;

import java.util.List;

/** 反证样本：码只登记进表，没有任何 throw / switch 用到它。 */
public enum Code {
    NEVER_THROWN, // EXPECT: registered-only/HIGH
    THROWN_BY_STRING, // EXPECT: registered-only/MED
    COMPARED,     // EXPECT: none
    IN_SWITCH,    // EXPECT: none
    THROWN,       // EXPECT: none
    SAME_FILE_SWITCH; // EXPECT: internal-only/MED

    static final List<Code> REGISTERED = List.of(
            NEVER_THROWN,
            THROWN_BY_STRING,
            COMPARED,
            IN_SWITCH,
            THROWN,
            SAME_FILE_SWITCH);

    static boolean isFatal(Code code) {
        switch (code) {
            case SAME_FILE_SWITCH:
                return true;
            default:
                return false;
        }
    }
}
''',
    "src/main/java/fx5/StringProducer.java": '''package fx5;

/** 这个码以字符串形式产出，枚举常量本身没人用。 */
public final class StringProducer {

    static final String CODE = "THROWN_BY_STRING";
}
''',
    # 反方向：真被产品路径消费的码，一条都不许报 registered-only。
    # 三种消费形态各一条：同文件内比较、switch case 分支、别的文件里抛出。
    "src/main/java/fx5/CodeConsumer.java": '''package fx5;

/** 正例：这三个码在产品路径里真被比较 / 分支 / 抛出，consumer 判据必须认出它们。 */
public final class CodeConsumer {

    static void reject(Code code) {
        if (code == Code.COMPARED) {
            throw new IllegalStateException("compared");
        }
        switch (code) {
            case IN_SWITCH:
                throw new IllegalStateException("switched");
            default:
                break;
        }
    }

    static void fail() {
        throw new IllegalStateException(Code.THROWN.name());
    }
}
''',
    # 反方向二：外层类型不对外可见时，「可见性过宽 / 外部接线缺失」这句话不成立，
    # 常量只在本文件里被 switch 到也不许报（private 嵌套枚举 / 包私有枚举各一条）。
    "src/main/java/fx5/HiddenScopes.java": '''package fx5;

/** 这两个枚举都不对外可见：里面的常量即便只在本文件出现，也没有「可见性过宽」可言。 */
public final class HiddenScopes {

    private enum Placement {
        BEFORE,
        LOCAL; // EXPECT: none
    }

    static String describe(Placement placement) {
        switch (placement) {
            case LOCAL:
                return "local";
            default:
                return "before";
        }
    }
}
''',
    "src/main/java/fx5/PkgScopes.java": '''package fx5;

import java.util.List;

/** 包私有枚举：常量只登记进表，没有任何 throw / switch 用到它。
 *  不对外可见不是免责理由——registered-only 讲的是「码登记了却没人产出」，与可见性无关。 */
enum PkgCode {
    NEVER_THROWN_PKG, // EXPECT: registered-only/HIGH
    REGISTERED_PKG;   // EXPECT: registered-only/HIGH

    static final List<PkgCode> REGISTERED = List.of(
            NEVER_THROWN_PKG,
            REGISTERED_PKG);
}
''',
    "src/main/java/fx5/Orphan.java": '''package fx5;

/** 反证样本：整个类都没人用。 */
public final class Orphan { // EXPECT: class-unused/HIGH

    public int value() {
        return 1;
    }
}
''',
    "src/main/java/fx5/TestOnlyHelper.java": '''package fx5;

/** 反证样本：只在测试里出现的类，产品链路没接。 */
public final class TestOnlyHelper { // EXPECT: class-test-only/HIGH

    public int value() {
        return 2;
    }
}
''',
    "src/test/java/fx5/HelperTest.java": '''package fx5;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HelperTest {

    @Test
    void usesHelper() {
        assertEquals(2, new TestOnlyHelper().value());
    }
}
''',
    # ============ 形态 5：拒绝码台账 / 弃权密度 ============
    "src/main/java/fx6/ExplicitAbstain.java": '''package fx6;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.SOURCE)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface ExplicitAbstain {
    String clause();

    String reason();
}
''',
    "src/main/java/fx6/Refuse.java": '''package fx6;

/** 反证样本：产品会抛一个码，但码表里没有它。 */
public final class Refuse {

    static void refuseModDefect(String code, String why) {
    }

    public void check(String name) {
        if (name.isEmpty()) {
            refuseModDefect("FX_UNREGISTERED_CODE", "名字为空"); // EXPECT: unregistered-code/MED
        }
    }
}
''',
    "src/main/java/fx6/OptionalReason.java": '''package fx6;

/** 反证样本：被 `Optional.of(...)` 装进返回值的枚举常量是**在用**，不是「只登记」。 */
public enum OptionalReason {
    USED_IN_OPTIONAL, // EXPECT: none
}
''',
    "src/main/java/fx6/OptionalSite.java": '''package fx6;

import java.util.Optional;

public final class OptionalSite {

    public Optional<OptionalReason> pick(boolean flag) {
        if (flag) {
            return Optional.of(OptionalReason.USED_IN_OPTIONAL);
        }
        return Optional.empty();
    }
}
''',
    "src/main/java/fx6/DraftSite.java": '''package fx6;

import java.util.List;

/** 反证样本：码是构造器的第一个实参，调用名里没有拒绝语义（`new Draft(\"CODE\", …)`）。 */
public final class DraftSite {

    record Draft(String code, String subject, String clause, String detail) {
    }

    record Issue(String code, String detail, List<String> locations) {
    }

    public void check(String name) {
        new Draft("FX_DRAFT_SITE_CODE", name, "CLS-006", "两条转换路径都会把对方的声明当成不存在"); // EXPECT: unregistered-code/MED
        new Issue("FX_ISSUE_SITE_CODE", "描述符不可解析", List.of()); // EXPECT: unregistered-code/MED
        List.of("FX_OPCODE_A", "FX_OPCODE_B"); // EXPECT: none
    }
}
''',
    "src/main/java/fx6/Abstained.java": '''package fx6;

/** 反证样本：一处弃权没写理由。 */
public final class Abstained {

    @ExplicitAbstain(clause = "CLS-003", reason = "") // EXPECT: abstain-without-reason/HIGH
    private String missingReason() {
        return "";
    }

    @ExplicitAbstain(clause = "CLS-003", reason = "ASM 回调约定：返回 null 表示调用方不需要回调")
    private String hasReason() {
        return null;
    }
}
''',
    "src/main/java/fx6/Dense.java": '''package fx6;

/** 反证样本：同一个文件里弃权过多，闸门对它是信任而不是检查。 */
public final class Dense {

    @ExplicitAbstain(clause = "CLS-005", reason = "ClassLoader 的 parent 为 null 是 bootstrap 的合法表示") // EXPECT: abstain-density/MED
    private String first() {
        return null;
    }

    @ExplicitAbstain(clause = "CLS-005", reason = "上游 visitFrame 的 entries 约定")
    private String second() {
        return null;
    }

    @ExplicitAbstain(clause = "CLS-003", reason = "ASM visitField 返回 null 表示调用方不需要回调")
    private String third() {
        return null;
    }
}
''',

}


def write_fixtures(root: str) -> None:
    for rel, body in FIXTURES.items():
        path = os.path.join(root, rel.replace("/", os.sep))
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8", newline="\n") as fh:
            fh.write(body)


def scan(root: str):
    units, skipped_files = ha.collect_units(root)
    indexes = {u.rel: ha.classify_refs(u) for u in units}
    ha.annotate_types(units)
    by_simple, by_fqn = ha.build_hierarchy(units)
    children = ha.build_children(by_fqn, by_simple)
    findings, skipped = [], {}
    f1, s1, _ = ha.shape1(units, indexes)
    f2, s2, _ = ha.shape2(units, children, by_fqn)
    f4, s4, _stats = ha.shape4(units)
    f5, s5, _stats5 = ha.shape5(units, indexes, ha.string_literal_index(units))
    f8, s8 = ha.shape8(units)
    findings += f1 + f2 + f4 + f5 + f8
    skipped.update(s1)
    skipped.update(s2)
    skipped.update(s4)
    skipped.update(s5)
    skipped.update(s8)
    return units, findings, skipped, skipped_files


def collect_expectations(units):
    expects = []
    for u in units:
        for no, raw in enumerate(u.lines, start=1):
            idx = raw.find("// EXPECT:")
            if idx < 0:
                continue
            want = raw[idx + len("// EXPECT:"):].strip()
            expects.append((u.rel, no, want))
    return expects


def gate_selfproof(root: str) -> int:
    """基线闸门自证：0 回归要认，新增 HIGH 要报回归，消失的 HIGH 要报修复。"""
    _u, f0, _s, _sf = scan(root)
    baseline = ha.build_baseline(f0, {"sha": "selfproof", "branch": "selfproof",
                                      "scanned_at": "selfproof", "shapes": [1, 2, 4, 5]})
    diff_same = ha.compare_baseline(f0, baseline)

    extra = os.path.join(root, "src", "main", "java", "fx3")
    os.makedirs(extra, exist_ok=True)
    fresh = os.path.join(extra, "Fresh.java")
    with open(fresh, "w", encoding="utf-8") as fh:
        fh.write("package fx3;\n\npublic final class Fresh {\n"
                 "    public boolean hasSecret() {\n"
                 "        return false;\n"
                 "    }\n}\n")
    _u2, f1, _s2, _sf2 = scan(root)
    diff_new = ha.compare_baseline(f1, baseline)

    # 整条方法消失才是「修复」；只换写法（同一成员还在、类别变了）是「改判」，由下一条自证钉住。
    victim = os.path.join(root, "src", "main", "java", "fx2", "Stubs.java")
    with open(victim, encoding="utf-8") as fh:
        body = fh.read()
    with open(victim, "w", encoding="utf-8") as fh:
        placeholder = "".join([
            "    /** 占位异常，消息就是一句 TODO。 */\n",
            "    public void install() {\n",
            '        throw new AssertionError("TODO 实现"); // EXPECT: placeholder-throw/HIGH\n',
            "    }\n",
        ])
        fh.write(body.replace(placeholder, ""))
    _u3, f2, _s3, _sf3 = scan(root)
    diff_fixed = ha.compare_baseline(f2, baseline)

    reclassified = reclassification_selfproof()
    checks = [
        ("同一成员换了类别/严重度：认成改判，不许读成修复", reclassified, "reclassified == 1"),
        ("基线与自己的扫描比：0 回归 0 修复",
         len(diff_same["regressions"]) == 0 and len(diff_same["fixed"]) == 0,
         f"regressions={len(diff_same['regressions'])} fixed={len(diff_same['fixed'])}"),
        ("新增一个 0 引用的守卫谓词：认成回归（形态 1 + 形态 2 各报一次，都对）",
         len(diff_new["regressions"]) >= 1
         and all(x["file"].endswith("Fresh.java") for x in diff_new["regressions"]),
         f"regressions={len(diff_new['regressions'])}"),
        ("去掉一处占位异常：认成修复",
         len(diff_fixed["fixed"]) == 1,
         f"fixed={len(diff_fixed['fixed'])}"),
    ]
    failures = 0
    print("\n基线闸门自证：")
    for name, ok, detail in checks:
        failures += 0 if ok else 1
        print(f"  [{'PASS' if ok else 'FAIL'}] {name}（{detail}）")
    return failures


def reclassification_selfproof() -> bool:
    """同一 (文件, 成员) 上的 HIGH 换了类别或降到 LOW = 改判，不是修复。

    这是「数字下来了、性质没变好」那一类误读的防呆：没有这条，「把 HIGH 降成 LOW」会在基线差里
    显示成「已修复」，而它恰恰是最容易被当成功劳的一种变化。
    """
    def finding(hid, category, severity):
        return ha.Finding(hid=hid, shape=1, category=category, severity=severity,
                          confidence="HIGH", file="src/main/java/x/A.java", line=10,
                          member="A#f", kind="method")

    high = finding("HE1-0001", "test-only", "HIGH")
    baseline = {"meta": {"shapes": [1, 2, 4, 5, 8]},
                "entries": [{"key": ha.finding_key(high), "shape": 1, "category": "test-only",
                             "file": "src/main/java/x/A.java", "member": "A#f", "line": 10}]}
    downgraded = ha.compare_baseline([finding("HE1-0002", "enum-by-name", "LOW")], baseline)
    gone = ha.compare_baseline([], baseline)
    return (len(downgraded["reclassified"]) == 1 and len(downgraded["fixed"]) == 0
            and len(gone["fixed"]) == 1 and len(gone["reclassified"]) == 0)


def main() -> int:
    root = tempfile.mkdtemp(prefix="hidden-audit-selfcheck-")
    try:
        write_fixtures(root)
        units, findings, _skipped, skipped_files = scan(root)
        if skipped_files:
            print(f"FAIL: 反证样本有文件没能解析: {skipped_files}")
            return 1

        by_loc = {}
        for f in findings:
            by_loc.setdefault((f.file, f.line), []).append(f)

        rows, failures = [], 0
        for rel, line, want in collect_expectations(units):
            hits = by_loc.get((rel, line), [])
            src = next(u for u in units if u.rel == rel).lines[line - 1].strip()
            if want == "none":
                ok = not hits
                got = "无命中" if ok else ", ".join(f"{h.category}/{h.severity}" for h in hits)
            else:
                cat, sev = want.split("/")
                hit = next((h for h in hits if h.category == cat and h.severity == sev), None)
                ok = hit is not None
                got = (f"{hit.category}/{hit.severity}" if hit
                       else (", ".join(f"{h.category}/{h.severity}" for h in hits) or "无命中"))
            failures += 0 if ok else 1
            rows.append((("PASS" if ok else "FAIL"), f"{rel}:{line}", want, got, src[:52]))

        width = max(len(r[1]) for r in rows)
        print(f"反证样本：{sum(1 for r in FIXTURES if '/main/' in r)} 个 main 文件、"
              f"{sum(1 for r in FIXTURES if '/test/' in r)} 个 test 文件")
        print(f"扫描器共报 {len(findings)} 条；断言 {len(rows)} 条\n")
        for status, loc, want, got, src in rows:
            print(f"  [{status}] {loc:<{width}}  期望 {want:<26} 实得 {got:<26} | {src}")
        print()
        if failures:
            print(f"FAIL: {failures} 条断言不成立")
            return 1
        print(f"PASS: {len(rows)} 条断言全部成立（正方向必须命中、反方向必须不报）")
        gate_failures = gate_selfproof(root)
        if gate_failures:
            print(f"FAIL: 基线闸门自证 {gate_failures} 条不成立")
            return 1
        return 0
    finally:
        shutil.rmtree(root, ignore_errors=True)


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    sys.exit(main())
