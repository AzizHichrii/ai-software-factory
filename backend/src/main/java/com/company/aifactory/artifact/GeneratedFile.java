package com.company.aifactory.artifact;

/** A file produced in memory by a generator, before it is written and registered. */
public record GeneratedFile(String path, String content, Artifact.Type type, String producer) {}
