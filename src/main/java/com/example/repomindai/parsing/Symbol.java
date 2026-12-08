package com.example.repomindai.parsing;

/** A named region of a source file. Lines are 1-based and inclusive. */
public record Symbol(String kind, String name, int startLine, int endLine) {}
