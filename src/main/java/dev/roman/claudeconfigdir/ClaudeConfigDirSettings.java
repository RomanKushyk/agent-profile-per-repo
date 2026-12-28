package dev.roman.claudeconfigdir;

import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.util.xmlb.annotations.XCollection;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** IDE-wide mapping rows: accounts belong to the user, not to a project. */
@Service(Service.Level.APP)
@State(name = "ClaudeConfigDirSettings", storages = @Storage("claudeConfigDir.xml"))
public final class ClaudeConfigDirSettings implements PersistentStateComponent<ClaudeConfigDirSettings.State> {
    public static final class State {
        @XCollection(style = XCollection.Style.v2)
        public List<Mapping> mappings = new ArrayList<>();
        /** Used when no row matches; blank leaves the variable unset. */
        public String defaultDir = "";
        /** The account whose sessions are linked into ~/.claude for Air; blank is off. */
        public String airAccountDir = "";
        /** The links made for it, so that only those are removed. */
        @XCollection(style = XCollection.Style.v2)
        public List<AirHistoryLinks.Link> airLinks = new ArrayList<>();
    }

    private static final Logger LOG = Logger.getInstance(ClaudeConfigDirSettings.class);

    private State state = new State();

    public static ClaudeConfigDirSettings getInstance() {
        return ApplicationManager.getApplication().getService(ClaudeConfigDirSettings.class);
    }

    /** Links the session starting in {@code workingDirectory} into ~/.claude when it runs on the chosen account. */
    synchronized void linkForAir(Path configDir, String workingDirectory) throws IOException {
        String home = System.getProperty("user.home");
        if (!configDir.equals(ConfigDirResolver.expand(state.airAccountDir, home))) return;
        List<AirHistoryLinks.Link> links = new ArrayList<>(state.airLinks);
        try {
            AirHistoryLinks.link(Path.of(home, ".claude"), configDir, workingDirectory, link -> {
                links.remove(link);
                links.add(link);
            });
        } finally {
            if (!links.equals(state.airLinks)) {
                state.airLinks = links;
                // The IDE may not save for a long while, and a crash before that would forget the links.
                Application application = ApplicationManager.getApplication();
                application.executeOnPooledThread(application::saveSettings);
            }
        }
    }

    /** Changes the account shown in Air, removing the previous one's links. Blank turns it off. */
    synchronized void setAirAccountDir(String airAccountDir) {
        String home = System.getProperty("user.home");
        if (!Objects.equals(ConfigDirResolver.expand(airAccountDir, home),
                ConfigDirResolver.expand(state.airAccountDir, home))) {
            state.airLinks = AirHistoryLinks.unlink(state.airLinks);
            if (!state.airLinks.isEmpty()) {
                LOG.warn("Could not remove " + state.airLinks.size() + " link(s) from ~/.claude");
            }
        }
        state.airAccountDir = airAccountDir;
    }

    @Override
    public State getState() {
        return state;
    }

    @Override
    public void loadState(State state) {
        this.state = state;
    }
}
