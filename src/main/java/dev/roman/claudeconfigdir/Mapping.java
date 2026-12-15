package dev.roman.claudeconfigdir;

import java.util.Objects;

/** One settings row: an origin URL that {@link #pattern} matches, by {@link #kind}, gets {@link #configDir}. */
public final class Mapping {
    /**
     * How {@link #pattern} is compared with the origin URL. The settings file stores the constant's
     * name (XmlSerializer writes {@code toString()}), so the label is kept out of {@code toString()}.
     */
    public enum Kind {
        URL_CONTAINS("URL contains"),
        REPO_NAME("Repo name is");

        final String label;

        Kind(String label) {
            this.label = label;
        }
    }

    /** Rows saved before the kind existed load with this default. */
    public Kind kind = Kind.URL_CONTAINS;
    public String pattern = "";
    public String configDir = "";

    public Mapping() {}

    public Mapping(String pattern, String configDir) {
        this(Kind.URL_CONTAINS, pattern, configDir);
    }

    public Mapping(Kind kind, String pattern, String configDir) {
        this.kind = kind;
        this.pattern = pattern;
        this.configDir = configDir;
    }

    Mapping copy() {
        return new Mapping(kind, pattern, configDir);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Mapping other
                && kind == other.kind
                && Objects.equals(pattern, other.pattern)
                && Objects.equals(configDir, other.configDir);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, pattern, configDir);
    }
}
