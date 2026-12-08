package com.example.repomindai.chunking;

public record Chunk(String content, int startLine, int endLine, String symbol) {}
