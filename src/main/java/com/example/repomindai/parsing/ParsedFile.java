package com.example.repomindai.parsing;

import java.util.List;

public record ParsedFile(String packageName, List<String> imports, List<Symbol> symbols) {}
