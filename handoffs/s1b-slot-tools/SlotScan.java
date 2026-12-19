import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/**
 * Slot-level evidence for the S1b residual claim.
 *
 *   methods <jar> <classListFile> <out.tsv>
 *       One row per method of every class named in classListFile:
 *       class, method, desc, access, max_locals, params, lvt, reads, writes
 *
 *   ann <corpusDir> <out.tsv>
 *       One row per injection annotation that carries a ModifyVariable family
 *       attribute set: artifact, container, mixin_class, mixin_method, annotation,
 *       target(method selector), at_value, at_target, at_ordinal, index, ordinal
 */
public final class SlotScan {

    public static void main(String[] args) throws Exception {
        switch (args[0]) {
            case "methods" -> methods(Paths.get(args[1]), Paths.get(args[2]), Paths.get(args[3]));
            case "ann" -> ann(Paths.get(args[1]), Paths.get(args[2]));
            default -> { System.err.println("unknown mode " + args[0]); System.exit(2); }
        }
    }

    // ------------------------------------------------------------- methods

    private static void methods(Path jar, Path classList, Path out) throws IOException {
        Set<String> wanted = new HashSet<>(Files.readAllLines(classList, StandardCharsets.UTF_8));
        wanted.removeIf(String::isBlank);
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out, StandardCharsets.UTF_8));
             ZipFile zf = new ZipFile(jar.toFile())) {
            w.println("class\tmethod\tdesc\taccess\tmax_locals\tparams\tlvt\treads\twrites");
            for (String cn : wanted) {
                ZipEntry e = zf.getEntry(cn + ".class");
                if (e == null) continue;
                byte[] b;
                try (InputStream in = zf.getInputStream(e)) { b = in.readAllBytes(); }
                ClassNode node = new ClassNode();
                try { new ClassReader(b).accept(node, 0); } catch (RuntimeException ex) { continue; }
                for (MethodNode mn : node.methods) {
                    String params = paramSlots(mn.access, mn.desc);
                    String lvt = lvtSlots(mn);
                    StringBuilder reads = new StringBuilder(), writes = new StringBuilder();
                    slotAccess(mn, reads, writes);
                    w.println(node.name + "\t" + mn.name + "\t" + mn.desc + "\t" + mn.access + "\t"
                            + mn.maxLocals + "\t" + params + "\t" + lvt + "\t" + reads + "\t" + writes);
                }
            }
        }
    }

    private static String paramSlots(int access, String desc) {
        StringBuilder sb = new StringBuilder();
        int slot = (access & Opcodes.ACC_STATIC) != 0 ? 0 : 1;
        if (slot == 1) sb.append("0:").append("this");
        Type[] ts = Type.getArgumentTypes(desc);
        for (Type t : ts) {
            if (sb.length() > 0) sb.append(',');
            sb.append(slot).append(':').append(t.getDescriptor());
            slot += t.getSize();
        }
        return sb.toString();
    }

    private static String lvtSlots(MethodNode mn) {
        if (mn.localVariables == null) return "";
        List<LocalVariableNode> lv = new ArrayList<>(mn.localVariables);
        lv.sort(Comparator.comparingInt((LocalVariableNode x) -> x.index).thenComparing(x -> x.name));
        StringBuilder sb = new StringBuilder();
        for (LocalVariableNode x : lv) {
            if (sb.length() > 0) sb.append(',');
            sb.append(x.index).append(':').append(x.desc).append(':').append(x.start.getLabel());
        }
        return sb.toString();
    }

    /** Index + frame type of every xLOAD / xSTORE, so a slot that only exists as a temp still shows up. */
    private static void slotAccess(MethodNode mn, StringBuilder reads, StringBuilder writes) {
        if (mn.instructions == null || mn.instructions.size() == 0) return;
        Analyzer<BasicValue> an = new Analyzer<>(new BasicInterpreter());
        Frame<BasicValue>[] frames;
        try { frames = an.analyze(mn.name, mn); } catch (AnalyzerException ex) { return; }
        int i = 0;
        for (AbstractInsnNode insn = mn.instructions.getFirst(); insn != null; insn = insn.getNext(), i++) {
            if (!(insn instanceof VarInsnNode v)) continue;
            int op = v.getOpcode();
            boolean store = op >= Opcodes.ISTORE && op <= Opcodes.ASTORE;
            boolean load = op >= Opcodes.ILOAD && op <= Opcodes.ALOAD;
            if (!store && !load) continue;
            String type = "-";
            Frame<BasicValue> f = frames == null ? null : frames[i];
            if (f != null) {
                BasicValue bv = store ? f.getStack(f.getStackSize() - 1) : f.getLocal(v.var);
                if (bv != null && bv.getType() != null) type = bv.getType().getDescriptor();
            }
            StringBuilder sb = store ? writes : reads;
            if (sb.length() > 0) sb.append(',');
            sb.append(v.var).append(':').append(type);
        }
    }

    // ----------------------------------------------------------------- ann

    private static void ann(Path corpus, Path out) throws IOException {
        try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out, StandardCharsets.UTF_8))) {
            w.println("artifact\tcontainer\tmixin_class\tmixin_method\tmixin_desc\tannotation\tselector\tat_value\tat_target\tat_ordinal\tindex\tordinal");
            List<Path> jars = new ArrayList<>();
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(corpus, "*.jar")) {
                for (Path p : ds) jars.add(p);
            }
            jars.sort(Comparator.comparing(p -> p.getFileName().toString()));
            for (Path jar : jars) scanJar(jar, jar.getFileName().toString(), "top", w, 0);
        }
    }

    private static void scanJar(Path jar, String artifact, String container, PrintWriter w, int depth) {
        if (depth > 3) return;
        try (ZipFile zf = new ZipFile(jar.toFile())) {
            List<ZipEntry> entries = new ArrayList<>();
            for (Enumeration<? extends ZipEntry> en = zf.entries(); en.hasMoreElements(); ) {
                entries.add(en.nextElement());
            }
            entries.sort(Comparator.comparing(ZipEntry::getName));
            for (ZipEntry e : entries) {
                String n = e.getName();
                if (!n.endsWith(".class")) continue;
                byte[] b;
                try (InputStream in = zf.getInputStream(e)) { b = in.readAllBytes(); }
                ClassNode node = new ClassNode();
                try { new ClassReader(b).accept(node, 0); } catch (RuntimeException ex) { continue; }
                emit(node, artifact, container, w);
            }
            for (ZipEntry e : entries) {
                String n = e.getName();
                if (!n.endsWith(".jar") || !n.startsWith("META-INF/jars/")) continue;
                byte[] b;
                try (InputStream in = zf.getInputStream(e)) { b = in.readAllBytes(); }
                Path tmp = Files.createTempFile("nested", ".jar");
                Files.write(tmp, b);
                try { scanJar(tmp, artifact, n, w, depth + 1); } finally { Files.deleteIfExists(tmp); }
            }
        } catch (IOException ex) {
            // unreadable container: the row is simply absent, the driver records "not obtained"
        }
    }

    private static void emit(ClassNode node, String artifact, String container, PrintWriter w) {
        for (MethodNode mn : node.methods) {
            if (mn.visibleAnnotations == null) continue;
            for (AnnotationNode a : mn.visibleAnnotations) {
                if (!a.desc.contains("ModifyVariable")) continue;
                String selector = "-", atValue = "-", atTarget = "-", atOrd = "";
                Object index = null, ordinal = null;
                if (a.values != null) {
                    for (int i = 0; i + 1 < a.values.size(); i += 2) {
                        String k = String.valueOf(a.values.get(i));
                        Object v = a.values.get(i + 1);
                        if ("method".equals(k)) selector = join(v);
                        if ("index".equals(k)) index = v;
                        if ("ordinal".equals(k)) ordinal = v;
                        if ("at".equals(k)) {
                            StringBuilder vs = new StringBuilder(), ts = new StringBuilder(), os = new StringBuilder();
                            for (AnnotationNode at : ats(v)) {
                                Object av = annValue(at, "value"), tv = annValue(at, "target"), ov = annValue(at, "ordinal");
                                if (av != null) { if (vs.length() > 0) vs.append('/'); vs.append(av); }
                                if (tv != null) { if (ts.length() > 0) ts.append('/'); ts.append(tv); }
                                if (ov != null) { if (os.length() > 0) os.append('/'); os.append(ov); }
                            }
                            atValue = vs.length() == 0 ? "-" : vs.toString();
                            atTarget = ts.length() == 0 ? "-" : ts.toString();
                            atOrd = os.toString();
                        }
                    }
                }
                w.println(artifact + "\t" + container + "\t" + node.name + "\t" + mn.name + "\t" + mn.desc + "\t" + a.desc
                        + "\t" + selector + "\t" + atValue + "\t" + atTarget + "\t" + atOrd
                        + "\t" + (index == null ? "" : index) + "\t" + (ordinal == null ? "" : ordinal));
            }
        }
    }

    private static String join(Object v) {
        if (v instanceof List<?> l) {
            StringBuilder sb = new StringBuilder();
            for (Object o : l) { if (sb.length() > 0) sb.append(','); sb.append(o); }
            return sb.toString();
        }
        return String.valueOf(v);
    }

    private static List<AnnotationNode> ats(Object v) {
        List<AnnotationNode> out = new ArrayList<>();
        if (v instanceof AnnotationNode an) out.add(an);
        else if (v instanceof List<?> l) for (Object o : l) if (o instanceof AnnotationNode an) out.add(an);
        return out;
    }

    private static Object annValue(AnnotationNode a, String key) {
        if (a.values == null) return null;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (key.equals(String.valueOf(a.values.get(i)))) return a.values.get(i + 1);
        }
        return null;
    }
}
