package dev.roman.claudeconfigdir;

import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.ComboBoxTableRenderer;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.ui.CollectionComboBoxModel;
import com.intellij.ui.PopupMenuListenerAdapter;
import com.intellij.ui.ToolbarDecorator;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBTextField;
import com.intellij.ui.table.TableView;
import com.intellij.util.ui.ColumnInfo;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.JBUI;
import com.intellij.util.ui.ListTableModel;
import com.intellij.util.ui.UIUtil;

import javax.swing.JComponent;
import javax.swing.JTable;
import javax.swing.event.PopupMenuEvent;
import javax.swing.table.TableCellEditor;
import javax.swing.table.TableCellRenderer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Settings | Tools | Agent Profile per Repo. */
public final class ClaudeConfigDirConfigurable implements Configurable {
    private static final String AIR_OFF = "Off";

    private ListTableModel<Mapping> model;
    private JBTextField defaultDirField;
    private ComboBox<String> airAccountBox;

    @Override
    public String getDisplayName() {
        return "Agent Profile per Repo";
    }

    @Override
    public JComponent createComponent() {
        model = new ListTableModel<>(
                kindColumn(),
                column("Pattern", m -> m.pattern, (m, v) -> m.pattern = v),
                column("Config directory", m -> m.configDir, (m, v) -> m.configDir = v));
        TableView<Mapping> table = new TableView<>(model);
        table.getEmptyText().setText("No mappings");
        JComponent tablePanel = ToolbarDecorator.createDecorator(table)
                .setAddAction(button -> {
                    table.stopEditing();
                    model.addRow(new Mapping());
                    int row = model.getRowCount() - 1;
                    table.getSelectionModel().setSelectionInterval(row, row);
                    table.editCellAt(row, 1);
                })
                .createPanel();
        defaultDirField = new JBTextField();
        defaultDirField.getEmptyText().setText("Leave CLAUDE_CONFIG_DIR unset");
        airAccountBox = new ComboBox<>();
        airAccountBox.setEnabled(SystemInfo.isWindows);
        // The choices are the directories entered above, which may have changed since the last look.
        airAccountBox.addPopupMenuListener(new PopupMenuListenerAdapter() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                fillAirAccounts(airAccount());
            }
        });
        // Two short lines: a single long line widens the page past the Settings dialog.
        JBLabel hint = new JBLabel("<html>Sets CLAUDE_CONFIG_DIR on local terminals from the repository's origin URL.<br>"
                + "The first matching row wins: URL contains git@github-work, or Repo name is acme/billing-api.</html>");
        hint.setComponentStyle(UIUtil.ComponentStyle.SMALL);
        hint.setFontColor(UIUtil.FontColor.BRIGHTER);
        return FormBuilder.createFormBuilder()
                .addComponent(hint)
                .addComponentFillVertically(tablePanel, 0)
                .addLabeledComponent("Default directory (no row matches):", defaultDirField)
                .addLabeledComponent("Show this account's sessions in Air:", airAccountBox)
                .addTooltip(SystemInfo.isWindows
                        ? "Links this account's history into ~/.claude, where Air looks for it. One account only."
                        : "Available on Windows only.")
                .getPanel();
    }

    @Override
    public boolean isModified() {
        ClaudeConfigDirSettings.State state = ClaudeConfigDirSettings.getInstance().getState();
        return !model.getItems().equals(state.mappings)
                || !defaultDirField.getText().trim().equals(state.defaultDir)
                || !airAccount().equals(state.airAccountDir);
    }

    private String airAccount() {
        String item = airAccountBox.getItem();
        return item == null || item.equals(AIR_OFF) ? "" : item;
    }

    /** Off, every directory in use, and {@code selected} even if no row uses it any more. */
    private void fillAirAccounts(String selected) {
        Set<String> dirs = new LinkedHashSet<>();
        for (Mapping mapping : model.getItems()) dirs.add(mapping.configDir);
        dirs.add(defaultDirField.getText().trim());
        dirs.add(selected);
        dirs.remove("");
        List<String> items = new ArrayList<>(dirs);
        items.add(0, AIR_OFF);
        airAccountBox.setModel(new CollectionComboBoxModel<>(items, selected.isEmpty() ? AIR_OFF : selected));
    }

    @Override
    public void apply() throws ConfigurationException {
        String home = System.getProperty("user.home");
        for (Mapping mapping : model.getItems()) {
            if (mapping.pattern.isBlank()) {
                throw new ConfigurationException("Every row needs a pattern to match.");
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
        String airProblem = AirHistoryLinks.accountProblem(airAccount(), model.getItems(), defaultDir, home);
        if (airProblem != null) throw new ConfigurationException(airProblem);
        ClaudeConfigDirSettings settings = ClaudeConfigDirSettings.getInstance();
        ClaudeConfigDirSettings.State state = settings.getState();
        state.mappings = copy(model.getItems());
        state.defaultDir = defaultDir;
        settings.setAirAccountDir(airAccount());
    }

    @Override
    public void reset() {
        ClaudeConfigDirSettings.State state = ClaudeConfigDirSettings.getInstance().getState();
        model.setItems(copy(state.mappings));
        defaultDirField.setText(state.defaultDir);
        fillAirAccounts(state.airAccountDir);
    }

    @Override
    public void disposeUIResources() {
        model = null;
        defaultDirField = null;
        airAccountBox = null;
    }

    private static List<Mapping> copy(List<Mapping> mappings) {
        List<Mapping> result = new ArrayList<>();
        for (Mapping mapping : mappings) result.add(mapping.copy());
        return result;
    }

    private static ColumnInfo<Mapping, Mapping.Kind> kindColumn() {
        return new ColumnInfo<>("Match") {
            private final TableCellRenderer renderer = kindCombo();

            @Override
            public Mapping.Kind valueOf(Mapping mapping) {
                return mapping.kind;
            }

            @Override
            public boolean isCellEditable(Mapping mapping) {
                return true;
            }

            @Override
            public void setValue(Mapping mapping, Mapping.Kind value) {
                if (value != null) mapping.kind = value;
            }

            @Override
            public TableCellRenderer getRenderer(Mapping mapping) {
                return renderer;
            }

            @Override
            public TableCellEditor getEditor(Mapping mapping) {
                return kindCombo().withClickCount(1);
            }

            @Override
            public int getWidth(JTable table) {
                // Fixed to the longest label plus the dropdown arrow, so the text columns keep the room.
                return table.getFontMetrics(table.getFont()).stringWidth(Mapping.Kind.REPO_NAME.label)
                        + JBUI.scale(40);
            }
        };
    }

    private static ComboBoxTableRenderer<Mapping.Kind> kindCombo() {
        return new ComboBoxTableRenderer<>(Mapping.Kind.values()) {
            @Override
            protected String getTextFor(Mapping.Kind value) {
                return value.label;
            }
        };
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
