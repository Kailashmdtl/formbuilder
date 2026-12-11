package com.formbuilder.service.generator;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Zips a generated project, leaving out build output and installed dependencies. */
public final class ZipPackager {

    private ZipPackager() {}

    static final Set<String> EXCLUDED_DIRS = Set.of("node_modules", "target", ".angular", "dist", ".git", ".mvn-cache", "h2db");

    public static long zip(Path projectDir, Path zipFile) throws IOException {
        Path root = projectDir.getParent();
        try (OutputStream out = Files.newOutputStream(zipFile); ZipOutputStream zos = new ZipOutputStream(out)) {
            Files.walkFileTree(
                projectDir,
                new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                        return !dir.equals(projectDir) && EXCLUDED_DIRS.contains(dir.getFileName().toString())
                            ? FileVisitResult.SKIP_SUBTREE
                            : FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                        if (attrs.isSymbolicLink()) return FileVisitResult.CONTINUE;
                        String name = root.relativize(file).toString().replace('\\', '/');
                        ZipEntry entry = new ZipEntry(name);
                        entry.setTime(attrs.lastModifiedTime().toMillis());
                        zos.putNextEntry(entry);
                        Files.copy(file, zos);
                        zos.closeEntry();
                        return FileVisitResult.CONTINUE;
                    }
                }
            );
        }
        return Files.size(zipFile);
    }
}
