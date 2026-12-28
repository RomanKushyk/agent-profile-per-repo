package dev.roman.claudeconfigdir;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.platform.eel.provider.EelNioBridgeServiceKt;
import com.intellij.platform.eel.provider.LocalEelDescriptor;
import org.jetbrains.plugins.terminal.startup.MutableShellExecOptions;
import org.jetbrains.plugins.terminal.startup.ShellExecOptionsCustomizer;

import java.io.IOException;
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
            Path workingDirectory = EelNioBridgeServiceKt.asNioPath(options.getWorkingDirectory());
            Path configDir = ConfigDirResolver.resolve(
                    originUrl(workingDirectory),
                    settings.mappings, settings.defaultDir, System.getProperty("user.home"));
            if (configDir != null) {
                options.setEnvironmentVariableToPath(ENV_NAME, configDir);
                linkForAir(configDir, workingDirectory);
            }
        } catch (RuntimeException | LinkageError e) {
            // LinkageError: the terminal API is experimental and may change under a newer IDE.
            LOG.warn("Cannot resolve " + ENV_NAME + ", leaving it unset", e);
        }
    }

    private static void linkForAir(Path configDir, Path workingDirectory) {
        if (!SystemInfo.isWindows) return;
        try {
            ClaudeConfigDirSettings.getInstance().linkForAir(configDir, workingDirectory.toString());
        } catch (IOException | RuntimeException e) {
            LOG.warn("Cannot link " + configDir + " into ~/.claude for Air", e);
        }
    }

    private static String originUrl(Path startDirectory) {
        try {
            return GitOrigin.originUrl(startDirectory);
        } catch (IOException e) {
            LOG.debug("Cannot read the git config for " + startDirectory, e);
            return null;
        }
    }
}
