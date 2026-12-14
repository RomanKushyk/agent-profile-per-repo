package dev.roman.claudeconfigdir;

import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.ui.ToolbarDecorator;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBTextField;
import com.intellij.ui.table.TableView;
import com.intellij.util.ui.ColumnInfo;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.ListTableModel;
import com.intellij.util.ui.UIUtil;

import javax.swing.JComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Settings | Tools | Agent Profile per Repo. */
public final class ClaudeConfigDirConfigurable implements Configurable {
    private ListTableModel<Mapping> model;
    private JBTextField defaultDirField;

    @Override
    public String getDisplayName() {
        return "Agent Profile per Repo";
    }

    @Override
    public JComponent createComponent() {
        model = new ListTableModel<>(
                column("Remote URL contains", m -> m.pattern, (m, v) -> m.pattern = v),
                column("Config directory", m -> m.configDir, (m, v) -> m.configDir = v));
        TableView<Mapping> table = new TableView<>(model);
        table.getEmptyText().setText("No mappings");
        JComponent tablePanel = ToolbarDecorator.createDecorator(table)
                .setAddAction(button -> {
                    table.stopEditing();
                    model.addRow(new Mapping());
                    int row = model.getRowCount() - 1;
                    table.getSelectionModel().setSelectionInterval(row, row);
                    table.editCellAt(row, 0);
                })
                .createPanel();
        defaultDirField = new JBTextField();
        defaultDirField.getEmptyText().setText("Leave CLAUDE_CONFIG_DIR unset");
        // Two short lines: a single long line widens the page past the Settings dialog.
        JBLabel hint = new JBLabel("<html>Sets CLAUDE_CONFIG_DIR on local terminals from the repository's origin URL.<br>"
                + "The first row whose text occurs in the URL wins, e.g. git@github-work → ~/.claude-work.</html>");
        hint.setComponentStyle(UIUtil.ComponentStyle.SMALL);
        hint.setFontColor(UIUtil.FontColor.BRIGHTER);
        return FormBuilder.createFormBuilder()
                .addComponent(hint)
                .addComponentFillVertically(tablePanel, 0)
                .addLabeledComponent("Default directory (no row matches):", defaultDirField)
                .getPanel();
    }

    @Override
    public boolean isModified() {
        ClaudeConfigDirSettings.State state = ClaudeConfigDirSettings.getInstance().getState();
        return !model.getItems().equals(state.mappings)
                || !defaultDirField.getText().trim().equals(state.defaultDir);
    }

    @Override
    public void apply() throws ConfigurationException {
        String home = System.getProperty("user.home");
        for (Mapping mapping : model.getItems()) {
            if (mapping.pattern.isBlank()) {
                throw new ConfigurationException("Every row needs text to look for in the remote URL.");
            }
            if (ConfigDirResolver.expand(mapping.configDir, home) == null) {
                throw new ConfigurationException("\"" + mapping.pattern
                        + "\" needs an absolute config directory (or one starting with ~).");
            }
        }
        String defaultDir = defaultDirField.getText().trim();
        if (!defaultDir.isEmpty() && ConfigDirResolver.expand(defaultDir, home) == null) {
            throw new ConfigurationException("The default directory must be absolute (or start with ~).");
        }
        ClaudeConfigDirSettings.State state = ClaudeConfigDirSettings.getInstance().getState();
        state.mappings = copy(model.getItems());
        state.defaultDir = defaultDir;
    }

    @Override
    public void reset() {
        ClaudeConfigDirSettings.State state = ClaudeConfigDirSettings.getInstance().getState();
        model.setItems(copy(state.mappings));
        defaultDirField.setText(state.defaultDir);
    }

    @Override
    public void disposeUIResources() {
        model = null;
        defaultDirField = null;
    }

    private static List<Mapping> copy(List<Mapping> mappings) {
        List<Mapping> result = new ArrayList<>();
        for (Mapping mapping : mappings) result.add(mapping.copy());
        return result;
    }

    private static ColumnInfo<Mapping, String> column(String name, Function<Mapping, String> getter,
                                                      BiConsumer<Mapping, String> setter) {
        return new ColumnInfo<>(name) {
            @Override
            public String valueOf(Mapping mapping) {
                return getter.apply(mapping);
            }

            @Override
            public boolean isCellEditable(Mapping mapping) {
                return true;
            }

            @Override
            public void setValue(Mapping mapping, String value) {
                setter.accept(mapping, value == null ? "" : value.trim());
            }
        };
    }
}
