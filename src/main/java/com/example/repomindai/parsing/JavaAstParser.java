package com.example.repomindai.parsing;

import com.sun.source.tree.*;
import com.sun.source.util.JavacTask;
import com.sun.source.util.SourcePositions;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;

import javax.tools.*;
import java.io.Writer;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Parses Java with the JDK's own compiler front end. Only the parse step runs:
 * no annotation processing, no class generation, and repository code is never executed.
 * Requires a JDK (not a JRE) at runtime.
 */
public final class JavaAstParser {

    public record Unit(CompilationUnitTree tree, SourcePositions positions) {
        public int startLine(Tree t) {
            long p = positions.getStartPosition(tree, t);
            return p < 0 ? 1 : (int) tree.getLineMap().getLineNumber(p);
        }
        public int endLine(Tree t) {
            long p = positions.getEndPosition(tree, t);
            return p < 0 ? startLine(t) : (int) tree.getLineMap().getLineNumber(Math.max(0, p - 1));
        }
    }

    private JavaAstParser() {}

    /** Empty when the source has syntax errors or no compiler is available. */
    public static Optional<Unit> parseUnit(String source) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) return Optional.empty();
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        JavaFileObject file = new SimpleJavaFileObject(URI.create("string:///Source.java"), JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                return source;
            }
        };
        try (StandardJavaFileManager fm = compiler.getStandardFileManager(diagnostics, null, null)) {
            JavacTask task = (JavacTask) compiler.getTask(Writer.nullWriter(), fm, diagnostics,
                    List.of("-proc:none"), null, List.of(file));
            Iterable<? extends CompilationUnitTree> units = task.parse();
            if (diagnostics.getDiagnostics().stream().anyMatch(d -> d.getKind() == Diagnostic.Kind.ERROR)) {
                return Optional.empty();
            }
            var it = units.iterator();
            return it.hasNext() ? Optional.of(new Unit(it.next(), Trees.instance(task).getSourcePositions()))
                    : Optional.empty();
        } catch (Exception | StackOverflowError e) {
            return Optional.empty();
        }
    }

    public static Optional<ParsedFile> parse(String source) {
        return parseUnit(source).map(unit -> {
            CompilationUnitTree cu = unit.tree();
            String pkg = cu.getPackageName() == null ? "" : cu.getPackageName().toString();
            List<String> imports = cu.getImports().stream().map(i -> i.getQualifiedIdentifier().toString()).toList();
            List<Symbol> symbols = new ArrayList<>();
            Consumer<Symbol> add = symbols::add;
            new TreeScanner<Void, String>() {
                @Override
                public Void visitClass(ClassTree node, String owner) {
                    String name = node.getSimpleName().toString();
                    if (name.isEmpty()) return null;
                    String qualified = owner == null ? name : owner + "." + name;
                    add.accept(new Symbol(node.getKind().name(), qualified, unit.startLine(node), unit.endLine(node)));
                    for (Tree member : node.getMembers()) {
                        if (member instanceof VariableTree v) {
                            add.accept(new Symbol("FIELD", qualified + "." + v.getName(),
                                    unit.startLine(v), unit.endLine(v)));
                        } else {
                            scan(member, qualified);
                        }
                    }
                    return null;
                }

                @Override
                public Void visitMethod(MethodTree node, String owner) {
                    String name = node.getName().contentEquals("<init>") ? "constructor" : node.getName().toString();
                    add.accept(new Symbol("METHOD", owner + "." + name, unit.startLine(node), unit.endLine(node)));
                    return null;
                }
            }.scan(cu, null);
            return new ParsedFile(pkg, imports, symbols);
        });
    }
}
