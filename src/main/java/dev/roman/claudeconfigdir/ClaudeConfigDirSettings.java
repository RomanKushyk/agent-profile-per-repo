package dev.roman.claudeconfigdir;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.util.xmlb.annotations.XCollection;

import java.util.ArrayList;
import java.util.List;

/** IDE-wide mapping rows: accounts belong to the user, not to a project. */
@Service(Service.Level.APP)
@State(name = "ClaudeConfigDirSettings", storages = @Storage("claudeConfigDir.xml"))
public final class ClaudeConfigDirSettings implements PersistentStateComponent<ClaudeConfigDirSettings.State> {
    public static final class State {
        @XCollection(style = XCollection.Style.v2)
        public List<Mapping> mappings = new ArrayList<>();
        /** Used when no row matches; blank leaves the variable unset. */
        public String defaultDir = "";
    }

    private State state = new State();

    public static ClaudeConfigDirSettings getInstance() {
        return ApplicationManager.getApplication().getService(ClaudeConfigDirSettings.class);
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
