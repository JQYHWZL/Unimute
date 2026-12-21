package dev.unimute.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * 玩家读得到的文案只许用第三方口吻：主语只能是「加载器」「模组」「游戏」。
 *
 * <h2>为什么要有这道闸门</h2>
 *
 * <p>面向玩家的字符串里出现「我们 / 我方 / 咱们 / 本宿主」，读的人会把它当成一个说话的人在解释自己，
 * 而不是一个产品在陈述事实；归因也会跟着滑向「我们没做到」这类自我指涉，最后与「这是模组的问题」
 * 混成一句没有主语的话。2026-12-06 用户定下口吻规则，这条用例就是它的执行器：<b>命中即失败，并点名</b>
 * （哪个文件、哪一行、哪个词、原文是什么），不给「看起来还行」留解释空间。
 *
 * <p>内部 javadoc 与注释不受限——它们是写给开发者的，闸门在取字面量之前就把注释剥掉了。
 * 英文同样是玩家文案（早期屏幕只有 ASCII 表），所以 {@code we / our / us / ours} 一并算第一人称。
 *
 * <h2>扫哪些字面量</h2>
 *
 * <p>{@link #SURFACE_FILES} 是玩家可见面的<b>完整清单</b>：启动摘要（{@code LoaderMain} 的四个产出方法，
 * 按方法体取）、Mods 屏、失败/崩溃页、缺口提示那一行。新增一个上屏类却没加进清单，
 * 这条闸门管不到——所以清单本身就是这份文件的一半内容。
 *
 * <h2>三层判据（2026-12-19 用户把口径推到「开发者看到的文字也算」）</h2>
 *
 * <ol>
 *   <li>{@link #playerFacingSurfacesSpeakInThirdPerson()}：<b>清单</b>里的玩家门面——屏幕上印的字、
 *       启动摘要的四个产出方法、Mods 屏、崩溃页、四张码表与拒绝行模板。这一层点名最具体；</li>
 *   <li>{@link #everyProductLiteralSpeaksInThirdPerson()}：<b>全仓网</b>。上一轮的口径是
 *       「{@code host/**} 里那批证据文本不改」；用户 2026-12-19 把这口径推翻——证据要能被当成
 *       <b>系统诊断</b>读，而不是某个人的自述，所以 {@code src/main/java/dev/unimute} 下一条都不留；</li>
 *   <li>{@link #theCommittedCodeTableSpeaksInThirdPerson()}：<b>产物</b>。
 *       {@code docs/refusal-codes.json} 是 IDE 侧与启动器真正读的那一份，也是最容易被手改的那一份。</li>
 * </ol>
 *
 * <p>三层各配一条反例：只做正例的闸门，绿的原因通常不是「没有第一人称」，而是「根本没扫到」。
 * 唯一被放过的是<b>标识符形态</b>的字面量（{@code ours}、{@code member-lost-by-us}）：它们是归因种类名，
 * 改了会动数据契约，而且本来就不是给人读的一句话。
 */
class PlayerFacingCopyVoiceTest {

    /** 中文第一人称：用户点名的四个词，一个都不许出现在玩家文案里。 */
    private static final List<String> BANNED_CHINESE = List.of("我们", "我方", "咱们", "本宿主");

    /** 英文第一人称：早期屏幕只有英文表，所以这一半同样要扫。 */
    private static final Pattern BANNED_ENGLISH =
            Pattern.compile("\\b(we|our|us|ours)\\b", Pattern.CASE_INSENSITIVE);

    /** 玩家可见面的整份类：这些文件里的字符串字面量全部上屏或直接进玩家那一页。 */
    private static final List<String> SURFACE_FILES = List.of(
            // 四张码表 + 拒绝行模板 + 崩溃页模板：玩家的屏幕、启动摘要、unimute-report.json 都从这里取字。
            "src/main/java/dev/unimute/failure/CodeLabels.java",
            "src/main/java/dev/unimute/failure/HostCodes.java",
            "src/main/java/dev/unimute/failure/CapabilityGapCodes.java",
            "src/main/java/dev/unimute/failure/LedgerCodes.java",
            "src/main/java/dev/unimute/failure/Refusals.java",
            "src/main/java/dev/unimute/failure/RefusalLine.java",
            "src/main/java/dev/unimute/failure/CrashDiagnostic.java",
            "src/main/java/dev/unimute/boot/BootCode.java",
            "src/main/java/dev/unimute/install/InstallCodes.java",
            "src/main/java/dev/unimute/host/report/RefusalViews.java",
            "src/main/java/dev/unimute/host/builtin/LoadOutcomeModel.java",
            "src/main/java/dev/unimute/host/builtin/ModsScreen.java",
            "src/main/java/dev/unimute/host/builtin/ModsButton.java",
            "src/main/java/dev/unimute/host/builtin/SplashStatus.java",
            "src/main/java/dev/unimute/report/GapNotice.java",
            "src/main/java/dev/unimute/report/Buckets.java",
            "src/main/java/dev/unimute/report/CrashPage.java",
            "src/main/java/dev/unimute/report/ModListPage.java",
            "src/main/java/dev/unimute/report/DependencyHints.java",
            "src/main/java/dev/unimute/report/ResourceOverlay.java",
            "src/main/java/dev/unimute/boot/ui/SplashText.java",
            "src/main/java/dev/unimute/boot/ui/SplashMods.java",
            "src/main/java/dev/unimute/boot/ui/SplashTerminal.java",
            "src/main/java/dev/unimute/boot/ui/BootFailure.java",
            "src/main/java/dev/unimute/boot/ui/BootFailureWindow.java");

    /**
     * 启动摘要的三个产出方法：{@code LoaderMain} 整个类里有大量开发者日志（那些不受口吻规则约束），
     * 所以这一半按方法体取字面量，而不是按文件。
     */
    private static final List<String> SUMMARY_METHODS = List.of(
            "private static void printGaveUp(",
            "private static boolean printPlanned(",
            "private static Integer arbitrate(",
            "static void requireSelfConsistentTrace(");

    @Test
    void playerFacingSurfacesSpeakInThirdPerson() throws IOException {
        List<String> offenders = new ArrayList<>();
        int literals = 0;
        int files = 0;
        for (String relative : SURFACE_FILES) {
            String source = Files.readString(repoRoot().resolve(relative), StandardCharsets.UTF_8);
            files++;
            List<String> scanned = literals(source);
            literals += scanned.size();
            for (String violation : scan(source)) {
                offenders.add(relative + ":" + violation);
            }
        }
        String loaderMain = Files.readString(
                sourceRoot().resolve("dev/unimute/host/LoaderMain.java"), StandardCharsets.UTF_8);
        for (String method : SUMMARY_METHODS) {
            String body = methodBody(loaderMain, method);
            files++;
            List<String> scanned = literals(body);
            literals += scanned.size();
            assertFalse(scanned.isEmpty(),
                    "启动摘要的方法体没取到字面量（" + method + "）：闸门扫了 0 条等于没验，取方法体的判据要修");
            for (String violation : scan(body)) {
                offenders.add("src/main/java/dev/unimute/host/LoaderMain.java " + method + " → " + violation);
            }
        }
        assertTrue(files >= SURFACE_FILES.size() + SUMMARY_METHODS.size(),
                "扫过的面少于清单：闸门少扫了文件就等于少了一层保护");
        assertTrue(literals >= 100, "扫到的字面量只有 " + literals + " 条，判据大概取错了位置");
        assertTrue(offenders.isEmpty(), "玩家文案里出现了第一人称（主语只能是加载器/模组/游戏）：\n  "
                + String.join("\n  ", offenders));
    }

    /**
     * 反例：判据在两种语言上都必须真的能命中——只有正例的闸门通常是从没触发过的那个方向。
     *
     * <p>反例同时钉住三件事：中文命中、英文命中、<b>注释不算文案</b>（否则开发者写一句「我们自己」
     * 就会被闸门误伤，最后大家会去改闸门而不是改文案）。
     */
    @Test
    void theCheckerCatchesFirstPersonInBothLanguages() {
        assertTrue(scan("String line = \"我们自己没接上\";").stream().anyMatch(hit -> hit.contains("我们")),
                "中文第一人称必须被点名");
        assertTrue(scan("String line = \"we could not wire this up\";").stream()
                        .anyMatch(hit -> hit.contains("we")),
                "英文第一人称同样要命中（早期屏幕只有英文表）");
        assertTrue(scan("String line = \"our panel stays on top\";").stream().anyMatch(hit -> hit.contains("our")),
                "英文物主代词也必须命中");
        assertTrue(scan("// 我们自己没接上\nString line = \"loader does not support this yet\";").isEmpty(),
                "注释不是玩家文案：闸门必须在取字面量之前剥掉注释，不能靠「开发者不许写我们」来变绿");
        assertTrue(scan("String line = \"加载器还不支持这个注解\";").isEmpty(),
                "第三方口吻的文案不许被误伤");
    }

    /** 正例对照：同一句坏文案放在方法体里也要被点名，放在方法外不进扫描范围。 */
    @Test
    void theMethodSliceOnlyCoversTheSummaryMethods() {
        String source = "class T {\n"
                + "  private static void printGaveUp() {\n    out.println(\"本次加载我们放弃了什么\");\n  }\n"
                + "  private static void developerLog() {\n    out.println(\"我们自己看一下\");\n  }\n"
                + "}\n";
        String body = methodBody(source, "private static void printGaveUp(");
        assertTrue(scan(body).stream().anyMatch(hit -> hit.contains("我们")),
                "摘要方法体里的第一人称必须命中");
        assertFalse(methodBody(source, "private static void developerLog(").contains("printGaveUp"),
                "取方法体必须停在方法结束处，不能把相邻方法一起吞进来");
    }

    /**
     * 全仓网：{@code src/main/java/dev/unimute} 下每一条字符串字面量都不许用第一人称。
     *
     * <p>为什么在清单之外再加这一层：清单是「已被认定为玩家门面」的那一份，它挡不住<b>新长出来的</b>文案——
     * 2026-12-19 用户点名清扫时，四张码表、拒绝行、崩溃页、安装码、缺口明细里散着 352 条第一人称，
     * 一条都不在当时的清单里。清单能把已命名的面钉死，钉不住「下次又在一句新日志里写回来」。
     *
     * <p>边界仍是「谁会读它」：注释与 javadoc 在取字面量之前就被剥掉了；{@code ours} /
     * {@code member-lost-by-us} 这类<b>标识符形态</b>的字面量（全 ASCII、无空白）是种类与键，不是句子，
     * 由 {@link #scanCopy(String)} 放过——改了它们会动数据契约，而它们本来也不是给人读的一句话。
     *
     * <p>上一轮的口径是「{@code host/**} 里的证据文本不改」。2026-12-19 用户把这口径推到「开发者看到的
     * 文字也不许第一人称」——证据要能被当成系统诊断读，而不是某个人的自述。所以这一条扫全仓，
     * 而不是继续留一块豁免区。
     */
    @Test
    void everyProductLiteralSpeaksInThirdPerson() throws IOException {
        List<String> offenders = new ArrayList<>();
        int literals = 0;
        int files = 0;
        try (java.util.stream.Stream<Path> tree = Files.walk(sourceRoot().resolve("dev/unimute"))) {
            List<Path> sources = tree.filter(path -> path.toString().endsWith(".java")).toList();
            for (Path path : sources) {
                files++;
                String source = Files.readString(path, StandardCharsets.UTF_8);
                literals += literals(source).size();
                for (String violation : scanCopy(source)) {
                    offenders.add(repoRoot().relativize(path) + ":" + violation);
                }
            }
        }
        assertTrue(files >= 300, "扫过的产品文件只有 " + files + " 个，判据大概取错了根目录");
        assertTrue(literals >= 3000, "扫到的字面量只有 " + literals + " 条，判据大概取错了位置");
        assertTrue(offenders.isEmpty(), "产品文案里出现了第一人称（主语只能是加载器/模组/游戏）：\n  "
                + String.join("\n  ", offenders));
    }

    /**
     * 落盘的码表也是文案：{@code docs/refusal-codes.json} 的每个字段值都要过同一道闸门。
     *
     * <p>它与上面那条不重复：那边扫的是<b>源</b>（{@code CodeLabels} / {@code HostCodes} / {@code LedgerCodes}），
     * 这边扫的是<b>产物</b>。产物是 IDE 侧与启动器真正读的那一份，也是被手改得动的那一份——
     * 只扫源，等于假设「产物一定与源同源」，而这份假设正是上一轮那些「我们…」留在产物里的原因。
     */
    @Test
    void theCommittedCodeTableSpeaksInThirdPerson() throws IOException {
        Path table = repoRoot().resolve("docs/refusal-codes.json");
        assertTrue(Files.isRegularFile(table), "缺少 docs/refusal-codes.json：玩家与启动器读的就是它");
        String json = Files.readString(table, StandardCharsets.UTF_8);
        int values = jsonStrings(json).size();
        assertTrue(values >= 400, "码表里只取到 " + values + " 个字符串值，判据大概取错了位置");
        List<String> offenders = scanJsonStrings(json);
        assertTrue(offenders.isEmpty(), "码表产物里出现了第一人称（改源，别手改产物）：\n  "
                + String.join("\n  ", offenders));
    }

    /**
     * 反例：码表那条判据必须真的能命中，否则它绿着只是因为「什么也没扫」。
     *
     * <p>同时钉住一个界线：{@code kind} / {@code category} / {@code clause} 这些是标识符，
     * 里面本来就没有句子；把整份 JSON 当纯文本扫，命中会永远来自键名而不是文案。
     */
    @Test
    void theCodeTableGateCatchesFirstPerson() {
        String dirty = "{\"entries\": [{\"code\": \"X\", \"zh_hint\": \"我们解析不到目标\"}]}";
        assertTrue(scanJsonStrings(dirty).stream().anyMatch(hit -> hit.contains("我们")),
                "码表里的中文第一人称必须被点名");
        String dirtyEnglish = "{\"detail\": \"we could not wire this up\"}";
        assertTrue(scanJsonStrings(dirtyEnglish).stream().anyMatch(hit -> hit.contains("we")),
                "码表里的英文第一人称同样要命中");
        String clean = "{\"kind\": \"gap\", \"zh_hint\": \"加载器解析不到目标，游戏可以继续\"}";
        assertTrue(scanJsonStrings(clean).isEmpty(), "第三方口吻被误伤：" + scanJsonStrings(clean));
    }

    /**
     * 反例：全仓网必须能命中，且必须放过标识符形态的字面量。
     *
     * <p>「放过」那一条同样重要：{@code ours} 是归因表的种类名，把它算成文案会逼人改数据契约，
     * 那是用一次误伤换一次误伤。
     */
    @Test
    void theRepoWideGateCatchesCopyButNotIdentifiers() {
        assertTrue(scanCopy("String s = \"我们自己没接上\";").stream().anyMatch(hit -> hit.contains("我们")),
                "全仓网必须能命中中文第一人称");
        assertTrue(scanCopy("String s = \"we cannot bridge the two\";").stream()
                        .anyMatch(hit -> hit.contains("we")),
                "全仓网必须能命中英文第一人称");
        assertTrue(scanCopy("String s = \"ours\";").isEmpty(), "标识符形态不是文案，不许误伤");
        assertTrue(scanCopy("String s = \"member-lost-by-us\";").isEmpty(), "标识符形态不是文案，不许误伤");
        assertTrue(scanCopy("// 我们自己没接上\nString s = \"loader cannot bridge the two\";").isEmpty(),
                "注释不是文案");
    }

    /** 标识符形态：全 ASCII、无空白。这类字面量是种类名/键名/码，不是句子。 */
    private static final Pattern IDENTIFIER_SHAPED = Pattern.compile("[A-Za-z0-9_.:/<>\\-]+");

    /** 扫第一人称，但放过标识符形态的字面量（全仓网用的就是这一条）。 */
    static List<String> scanCopy(String source) {
        return collect(source, true);
    }

    /** 取一份 JSON 里的全部字符串值（键名也取，但键名是标识符，命中不了这里的中文词；英文词会命中）。 */
    static List<String> jsonStrings(String json) {
        List<String> values = new ArrayList<>();
        Matcher literal = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json);
        while (literal.find()) {
            values.add(literal.group(1));
        }
        return values;
    }

    /** 码表闸门本体：扫 JSON 的字符串值，不看键名的位置，只问「这句话里有没有第一人称」。 */
    static List<String> scanJsonStrings(String json) {
        List<String> hits = new ArrayList<>();
        for (String value : jsonStrings(json)) {
            if (IDENTIFIER_SHAPED.matcher(value).matches()) {
                continue;
            }
            for (String banned : BANNED_CHINESE) {
                if (value.contains(banned)) {
                    hits.add(banned + ": " + value);
                }
            }
            Matcher english = BANNED_ENGLISH.matcher(value);
            while (english.find()) {
                hits.add(english.group(1) + ": " + value);
            }
        }
        return hits;
    }

    /**
     * 取一段 Java 源码里的字符串字面量（注释里的一个字都不算）。
     *
     * @return 每条 {@code 行号: 命中词: 原文}
     */
    static List<String> scan(String source) {
        return collect(source, false);
    }

    /** 字面量条数：扫了 0 条的地方不许算通过。 */
    static List<String> literals(String source) {
        List<String> all = new ArrayList<>();
        for (Literal literal : literalsWithOffsets(source)) {
            all.add(literal.value());
        }
        return all;
    }

    /** 扫描本体：{@code skipIdentifiers} 时放过标识符形态的字面量（全仓网用这一档）。 */
    private static List<String> collect(String source, boolean skipIdentifiers) {
        List<String> hits = new ArrayList<>();
        for (Literal literal : literalsWithOffsets(source)) {
            String value = literal.value();
            if (skipIdentifiers && IDENTIFIER_SHAPED.matcher(value).matches()) {
                continue;
            }
            for (String banned : BANNED_CHINESE) {
                if (value.contains(banned)) {
                    hits.add(lineOf(source, literal.offset()) + ": " + banned + ": " + value);
                }
            }
            Matcher english = BANNED_ENGLISH.matcher(value);
            while (english.find()) {
                hits.add(lineOf(source, literal.offset()) + ": " + english.group(1) + ": " + value);
            }
        }
        return hits;
    }

    /** 一条字面量：在<b>原文</b>里的偏移（行号由它算，才与文件对得上）与内容（不含引号）。 */
    private record Literal(int offset, String value) {}

    /**
     * 取字面量：一个状态机同时认注释、字符串与字符字面量，认出注释就整段跳过。
     *
     * <p>为什么不是「先剥注释、再用正则配引号」：那个做法在这里吃过一次亏。行注释剥掉时若不补回换行，
     * 后续每一行都错位；注释里出现一个引号时，正则会从代码里的引号配对到注释之后另一个引号，
     * 把一大段源码当成「一句话」——命中报告里的行号与原文于是都对不上，看的人只会去改闸门。
     * 状态机算的是<b>原文</b>偏移，行号与文件逐行对得上。
     */
    static List<Literal> literalsWithOffsets(String source) {
        List<Literal> out = new ArrayList<>();
        int index = 0;
        int length = source.length();
        while (index < length) {
            char current = source.charAt(index);
            if (current == '/' && index + 1 < length && source.charAt(index + 1) == '/') {
                int end = source.indexOf('\n', index);
                index = end < 0 ? length : end;
                continue;
            }
            if (current == '/' && index + 1 < length && source.charAt(index + 1) == '*') {
                int end = source.indexOf("*/", index + 2);
                index = end < 0 ? length : end + 2;
                continue;
            }
            if (source.startsWith("\"\"\"", index)) {
                int end = source.indexOf("\"\"\"", index + 3);
                int stop = end < 0 ? length : end + 3;
                out.add(new Literal(index, source.substring(index + 3, Math.max(index + 3, stop - 3))));
                index = stop;
                continue;
            }
            if (current == '"') {
                int end = index + 1;
                while (end < length) {
                    char inside = source.charAt(end);
                    if (inside == '\\') {
                        end += 2;
                        continue;
                    }
                    if (inside == '\n') {
                        break;
                    }
                    if (inside == '"') {
                        end++;
                        break;
                    }
                    end++;
                }
                int closing = end <= length && end > index + 1 && source.charAt(end - 1) == '"' ? end - 1 : end;
                out.add(new Literal(index, source.substring(index + 1, Math.min(closing, length))));
                index = Math.max(end, index + 1);
                continue;
            }
            if (current == '\'') {
                int end = index + 1;
                while (end < length) {
                    char inside = source.charAt(end);
                    if (inside == '\\') {
                        end += 2;
                        continue;
                    }
                    if (inside == '\n') {
                        break;
                    }
                    if (inside == '\'') {
                        end++;
                        break;
                    }
                    end++;
                }
                index = Math.max(end, index + 1);
                continue;
            }
            index++;
        }
        return out;
    }

    /** 行号：从开头数换行，给人看的定位用（1 起）。 */
    private static int lineOf(String text, int offset) {
        int line = 1;
        for (int index = 0; index < offset && index < text.length(); index++) {
            if (text.charAt(index) == '\n') {
                line++;
            }
        }
        return line;
    }

    /** 取一个方法的方法体（含签名行），按花括号配平收尾。找不到就抛：静默返回空串等于闸门空转。 */
    static String methodBody(String source, String signature) {
        int start = source.indexOf(signature);
        if (start < 0) {
            throw new IllegalStateException("找不到方法签名（" + signature + "）：闸门的取法要跟着代码结构改，"
                    + "不许把「找不到」当成「没有问题」");
        }
        int open = source.indexOf('{', start);
        if (open < 0) {
            throw new IllegalStateException("方法签名后面没有方法体（" + signature + "）");
        }
        int depth = 0;
        for (int index = open; index < source.length(); index++) {
            char current = source.charAt(index);
            if (current == '{') {
                depth++;
            } else if (current == '}') {
                depth--;
                if (depth == 0) {
                    return source.substring(start, index + 1);
                }
            }
        }
        throw new IllegalStateException("方法体没有闭合（" + signature + "）");
    }

    /** {@code src/main/java}：从工作目录往上找，找不到就明确失败，不许把「扫不到」当成通过。 */
    private static Path sourceRoot() {
        return repoRoot().resolve("src").resolve("main").resolve("java");
    }

    /** 仓库根：清单里的是仓库相对路径，找根与找 {@code src/main/java} 是同一件事。 */
    private static Path repoRoot() {
        for (Path candidate = Path.of("").toAbsolutePath(); candidate != null; candidate = candidate.getParent()) {
            if (Files.isDirectory(candidate.resolve("src").resolve("main").resolve("java"))) {
                return candidate;
            }
        }
        throw new IllegalStateException("找不到 src/main/java（工作目录 " + Path.of("").toAbsolutePath() + "）");
    }
}
