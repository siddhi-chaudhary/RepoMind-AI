package com.example.repomindai.core;

import com.example.repomindai.chunking.Chunk;
import com.example.repomindai.chunking.CodeChunker;
import com.example.repomindai.parsing.*;
import com.example.repomindai.utility.FileFilter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ParsingAndChunkingTest {
    private static final String JAVA = """
            package demo;
            import java.util.List;
            public class UserService {
                private int count;
                public void register(String name) {
                    count++;
                }
                interface Hook {}
            }
            """;

    @Test
    void extractsJavaStructureFromTheSyntaxTree() {
        ParsedFile parsed = SourceParser.parse(Language.JAVA, JAVA);
        assertEquals("demo", parsed.packageName());
        assertTrue(parsed.imports().contains("java.util.List"));
        assertTrue(parsed.symbols().contains(new Symbol("METHOD", "UserService.register", 5, 7)));
        assertTrue(parsed.symbols().stream().anyMatch(s -> s.kind().equals("FIELD") && s.name().equals("UserService.count")));
        assertTrue(parsed.symbols().stream().anyMatch(s -> s.kind().equals("INTERFACE")));
    }

    @Test
    void invalidJavaDoesNotFail() {
        assertTrue(SourceParser.parse(Language.JAVA, "class {{{").symbols().isEmpty());
    }

    @Test
    void findsPythonDefinitionsAndImports() {
        ParsedFile parsed = SourceParser.parse(Language.PYTHON, "import os\n\ndef a():\n    pass\n\nclass B:\n    pass\n");
        assertEquals(2, parsed.symbols().size());
        assertEquals("os", parsed.imports().get(0));
    }

    @Test
    void chunksCoverEveryNonBlankLineWithoutOverlap() {
        String source = "def a():\n" + "    x = 1\n".repeat(200) + "def b():\n    return 2";
        var chunks = CodeChunker.chunk(source, SourceParser.parse(Language.PYTHON, source));
        int expected = 1;
        for (Chunk c : chunks) {
            assertEquals(expected, c.startLine());
            assertTrue(c.endLine() - c.startLine() < CodeChunker.MAX_LINES);
            expected = c.endLine() + 1;
        }
        assertEquals(source.split("\n").length + 1, expected);
    }

    @Test
    void skipsDependenciesBinariesTraversalAndLargeFiles() {
        assertTrue(FileFilter.accept("src/Main.java", 10, 100));
        assertFalse(FileFilter.accept("node_modules/x/index.js", 10, 100));
        assertFalse(FileFilter.accept("logo.png", 10, 100));
        assertFalse(FileFilter.accept("../etc/a.java", 10, 100));
        assertFalse(FileFilter.accept("Big.java", 101, 100));
        assertTrue(FileFilter.looksBinary("a\0b"));
    }


    @Test
    void keepsShortJavaMethodsInSeparateChunks() {
        String source = """
                package demo;
                public class UserService {
                    public void create() {
                        save();
                    }
                    public void update() {
                        modify();
                    }
                }
                """;

        ParsedFile parsed = SourceParser.parse(Language.JAVA, source);
        var chunks = CodeChunker.chunk(source, parsed);

        assertTrue(
                chunks.stream().anyMatch(c -> c.symbol().equals("UserService.create")),
                "Missing create method. Actual chunks: " + chunks
        );

        assertTrue(
                chunks.stream().anyMatch(c -> c.symbol().equals("UserService.update")),
                "Missing update method. Actual chunks: " + chunks
        );
    }

    @Test
    void preservesMethodNamesWhenLongMethodsAreSplit() {
        StringBuilder source = new StringBuilder("""
            package demo;
            public class UserService {
                public void process() {
            """);

        for (int i = 0; i < 100; i++) {
            source.append("        int value").append(i)
                    .append(" = ").append(i).append(";\n");
        }

        source.append("""
                }
            }
            """);

        String javaSource = source.toString();
        ParsedFile parsed = SourceParser.parse(Language.JAVA, javaSource);
        var chunks = CodeChunker.chunk(javaSource, parsed);

        var methodChunks = chunks.stream()
                .filter(c -> c.symbol().equals("UserService.process"))
                .toList();

        assertTrue(methodChunks.size() >= 2);
    }

}
