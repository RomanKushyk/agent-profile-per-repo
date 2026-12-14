package dev.roman.claudeconfigdir;

import java.util.Objects;

/** One settings row: an origin URL containing {@link #pattern} gets {@link #configDir}. */
public final class Mapping {
    public String pattern = "";
    public String configDir = "";

    public Mapping() {}

    public Mapping(String pattern, String configDir) {
        this.pattern = pattern;
        this.configDir = configDir;
    }

    Mapping copy() {
        return new Mapping(pattern, configDir);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Mapping other
                && Objects.equals(pattern, other.pattern)
                && Objects.equals(configDir, other.configDir);
    }

    @Override
    public int hashCode() {
        return Objects.hash(pattern, configDir);
    }
}
