package dev.roman.claudeconfigdir;

import com.intellij.util.xmlb.XmlSerializer;
import org.jdom.Element;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClaudeConfigDirSettingsTest {
    /** Links forgotten over a restart could never be removed again. */
    @Test
    void theAirAccountAndItsLinksSurviveTheSettingsFile() {
        ClaudeConfigDirSettings.State state = new ClaudeConfigDirSettings.State();
        state.airAccountDir = "~/.claude-work";
        state.airLinks.add(new AirHistoryLinks.Link(Path.of("a"), Path.of("b")));

        Element saved = XmlSerializer.serialize(state);
        ClaudeConfigDirSettings.State loaded = XmlSerializer.deserialize(saved, ClaudeConfigDirSettings.State.class);

        assertEquals("~/.claude-work", loaded.airAccountDir);
        assertEquals(List.of(new AirHistoryLinks.Link(Path.of("a"), Path.of("b"))), loaded.airLinks);
    }

    @Test
    void settingsSavedBeforeTheAirAccountLoadAsOff() {
        ClaudeConfigDirSettings.State loaded =
                XmlSerializer.deserialize(new Element("component"), ClaudeConfigDirSettings.State.class);
        assertEquals("", loaded.airAccountDir);
        assertEquals(List.of(), loaded.airLinks);
    }
}
