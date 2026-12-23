package salntlaurent.fuckeditor.schematic;

import salntlaurent.fuckeditor.clipboard.Clipboard;
import salntlaurent.fuckeditor.config.Settings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

final class SchematicStore {
    private static final Pattern NAME = Pattern.compile("[a-zA-Zа-яА-ЯёЁ0-9_-]{1,48}");
    private static final Pattern RESERVED = Pattern.compile("(?i)con|prn|aux|nul|com[0-9]|lpt[0-9]");
    private final Path directory;
    private final SchematicCodec codec;
    private final int limit;
    private final long maxBytes;

    SchematicStore(Path directory, Settings settings, Map<Integer, Integer> states) {
        this.directory = directory;
        codec = new SchematicCodec(states, Math.min(settings.maxVolume(), 16_777_216));
        limit = settings.schematicLimit();
        maxBytes = settings.schematicFileMb() * 1024L * 1024;
    }

    static boolean valid(String name) {
        return NAME.matcher(name).matches() && !RESERVED.matcher(name).matches();
    }

    private Map<String, Path> scan() throws IOException {
        Files.createDirectories(directory);
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) throw new IOException();
        var files = new TreeMap<String, Path>(String.CASE_INSENSITIVE_ORDER);
        try (var entries = Files.newDirectoryStream(directory, "*.fes")) {
            for (Path file : entries) {
                String filename = file.getFileName().toString();
                String name = filename.substring(0, filename.length() - 4);
                if (valid(name) && Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) files.put(name, file);
            }
        }
        return files;
    }

    List<String> names() throws IOException {
        return List.copyOf(scan().keySet());
    }

    record Result(String message, SchematicCodec.Data data) {
        Result(String key) {
            this(key, null);
        }
    }

    Result execute(String action, String name, String target, Clipboard copy, String author) throws IOException {
        if (!valid(name) || action.equals("rename") && !valid(target)) return new Result("schem-bad-name");
        var files = scan();
        Path source = files.get(name);
        if (action.equals("save")) {
            if (source != null) return new Result("schem-exists");
            if (files.size() >= limit) return new Result("schem-limit");
            Path temp = Files.createTempFile(directory, ".save-", ".tmp");
            try {
                try {
                    codec.write(temp, copy, author);
                } catch (SchematicCodec.UnsupportedState error) {
                    return new Result("schem-unsupported");
                }
                if (Files.size(temp) > maxBytes) return new Result("schem-size");
                Files.move(temp, directory.resolve(name + ".fes"));
                return new Result("schem-saved");
            } finally {
                Files.deleteIfExists(temp);
            }
        }
        if (source == null) return new Result("schem-missing");
        return switch (action) {
            case "delete" -> {
                Files.delete(source);
                yield new Result("schem-deleted");
            }
            case "rename" -> {
                if (files.containsKey(target)) yield new Result("schem-exists");
                Files.move(source, directory.resolve(target + ".fes"));
                yield new Result("schem-renamed");
            }
            case "load", "info" -> {
                if (Files.size(source) > maxBytes) yield new Result("schem-size");
                try {
                    yield new Result(action.equals("info") ? "schem-info" : "schem-loaded", codec.read(source));
                } catch (IOException error) {
                    yield new Result("schem-invalid");
                }
            }
            default -> throw new IllegalArgumentException();
        };
    }
}
