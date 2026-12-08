package com.itamio.aitask.command;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Sandboxed file access for the AI. Paths are relative to a root directory
 * (the world's aitask_files folder); absolute paths, ".." traversal and
 * symlink escapes are rejected.
 */
public final class FileStorage
{
    private static final int MAX_FILE_BYTES = 1024 * 1024;
    private static final int MAX_CONTENT_CHARS = 200000;

    private final File root;

    public FileStorage(File root)
    {
        this.root = root;
        if (!root.exists())
        {
            root.mkdirs();
        }
    }

    private Path resolve(String requested) throws IOException
    {
        if (requested == null || requested.trim().isEmpty())
        {
            throw new IOException("missing path");
        }
        String clean = requested.trim().replace('\\', '/');
        if (clean.startsWith("/") || clean.matches("^[a-zA-Z]:.*"))
        {
            throw new IOException("absolute paths are not allowed");
        }
        for (String part : clean.split("/"))
        {
            if ("..".equals(part))
            {
                throw new IOException("'..' is not allowed");
            }
        }
        Path rootPath = this.root.getCanonicalFile().toPath();
        Path target = rootPath.resolve(clean).normalize();
        Path parent = target.getParent();
        if (parent != null && !parent.toFile().exists())
        {
            parent.toFile().mkdirs();
        }
        Path canonical = target.toFile().getCanonicalFile().toPath();
        if (!canonical.startsWith(rootPath))
        {
            throw new IOException("path escapes the sandbox");
        }
        return canonical;
    }

    public String list() throws IOException
    {
        List<String> names = new ArrayList<String>();
        collect(this.root, "", names);
        Collections.sort(names);
        return names.isEmpty() ? "(empty)" : String.join("\n", names);
    }

    private static void collect(File dir, String prefix, List<String> names)
    {
        File[] files = dir.listFiles();
        if (files == null)
        {
            return;
        }
        for (File file : files)
        {
            String name = prefix + file.getName();
            if (file.isDirectory())
            {
                collect(file, name + "/", names);
            }
            else
            {
                names.add(name + " (" + file.length() + " bytes)");
            }
        }
    }

    public String read(String requested) throws IOException
    {
        Path path = this.resolve(requested);
        File file = path.toFile();
        if (!file.exists() || file.isDirectory())
        {
            return "error: no such file";
        }
        if (file.length() > MAX_FILE_BYTES)
        {
            return "error: file too large";
        }
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    public String write(String requested, String content, boolean append) throws IOException
    {
        if (content == null)
        {
            content = "";
        }
        if (content.length() > MAX_CONTENT_CHARS)
        {
            return "error: content too large";
        }
        Path path = this.resolve(requested);
        if (append && Files.exists(path))
        {
            if (Files.size(path) + content.getBytes(StandardCharsets.UTF_8).length > MAX_FILE_BYTES)
            {
                return "error: file too large";
            }
            Files.write(path, content.getBytes(StandardCharsets.UTF_8), java.nio.file.StandardOpenOption.APPEND);
        }
        else
        {
            Path temp = path.resolveSibling(path.getFileName().toString() + ".tmp");
            Files.write(temp, content.getBytes(StandardCharsets.UTF_8));
            try
            {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            }
            catch (IOException e)
            {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        return "ok (" + Files.size(path) + " bytes)";
    }

    public String delete(String requested) throws IOException
    {
        Path path = this.resolve(requested);
        File file = path.toFile();
        if (!file.exists())
        {
            return "error: no such file";
        }
        if (file.isDirectory())
        {
            return "error: is a directory";
        }
        return Files.deleteIfExists(path) ? "deleted" : "error: delete failed";
    }

    public static String normalizeOp(String op)
    {
        return op == null ? "" : op.toLowerCase(Locale.ROOT);
    }
}
