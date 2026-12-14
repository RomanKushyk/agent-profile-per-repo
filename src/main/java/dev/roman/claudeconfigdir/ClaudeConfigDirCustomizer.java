package dev.roman.claudeconfigdir;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.Project;
import com.intellij.platform.eel.provider.EelNioBridgeServiceKt;
import com.intellij.platform.eel.provider.LocalEelDescriptor;
import org.jetbrains.plugins.terminal.startup.MutableShellExecOptions;
import org.jetbrains.plugins.terminal.startup.ShellExecOptionsCustomizer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Claude Code takes its account from CLAUDE_CONFIG_DIR, which has to exist in the
 * environment before the binary starts. Launchers that run the CLI directly never load
 * a shell profile, so they cannot pick one. Every local terminal session passes through
 * here (Air agent sessions included), so this is where the repository's own origin
 * remote decides the account, through the mappings in {@link ClaudeConfigDirSettings}.
 */
public final class ClaudeConfigDirCustomizer implements ShellExecOptionsCustomizer {
    private static final String ENV_NAME = "CLAUDE_CONFIG_DIR";
    private static final Logger LOG = Logger.getInstance(ClaudeConfigDirCustomizer.class);

    @Override
    public void customizeExecOptions(Project project, MutableShellExecOptions options) {
        try {
            // The configured paths are this machine's; a WSL or remote session has its own home.
            if (options.getEnvs().containsKey(ENV_NAME)
                    || !(options.getEelDescriptor() instanceof LocalEelDescriptor)) {
                return;
            }
            ClaudeConfigDirSettings.State settings = ClaudeConfigDirSettings.getInstance().getState();
            Path configDir = ConfigDirResolver.resolve(
                    originUrl(EelNioBridgeServiceKt.asNioPath(options.getWorkingDirectory())),
                    settings.mappings, settings.defaultDir, System.getProperty("user.home"));
            if (configDir != null) {
                options.setEnvironmentVariableToPath(ENV_NAME, configDir);
            }
        } catch (RuntimeException | LinkageError e) {
            // LinkageError: the terminal API is experimental and may change under a newer IDE.
            LOG.warn("Cannot resolve " + ENV_NAME + ", leaving it unset", e);
        }
    }

    /** Reads origin out of .git/config rather than spawning git on every terminal. */
    private static String originUrl(Path startDirectory) {
        Path config = gitConfig(startDirectory);
        if (config == null) return null;
        try {
            boolean inOrigin = false;
            for (String raw : Files.readAllLines(config, StandardCharsets.UTF_8)) {
                String line = raw.trim();
                if (line.startsWith("[")) {
                    inOrigin = line.startsWith("[remote \"origin\"]");
                } else if (inOrigin && line.startsWith("url")) {
                    int eq = line.indexOf('=');
                    if (eq > 0) return line.substring(eq + 1).trim();
                }
            }
        } catch (IOException e) {
            LOG.debug("Cannot read " + config, e);
        }
        return null;
    }

    private static Path gitConfig(Path startDirectory) {
        for (Path dir = startDirectory.toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path config = dir.resolve(".git").resolve("config");
            if (Files.isRegularFile(config)) return config;
        }
        return null;
    }
}
