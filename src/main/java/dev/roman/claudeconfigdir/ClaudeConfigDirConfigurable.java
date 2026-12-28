package dev.roman.claudeconfigdir;

import com.intellij.icons.AllIcons;
import com.intellij.ide.DataManager;
import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.options.ConfigurationException;
import com.intellij.openapi.options.ex.Settings;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.ComboBoxTableRenderer;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.openapi.wm.IdeFocusManager;
import com.intellij.ui.CollectionComboBoxModel;
import com.intellij.ui.ColoredTableCellRenderer;
import com.intellij.ui.DocumentAdapter;
import com.intellij.ui.PopupMenuListenerAdapter;
import com.intellij.ui.SimpleTextAttributes;
import com.intellij.ui.ToolbarDecorator;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.table.TableView;
import com.intellij.util.ui.AbstractTableCellEditor;
import com.intellij.util.ui.ColumnInfo;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.JBUI;
import com.intellij.util.ui.ListTableModel;
import com.intellij.util.ui.UIUtil;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.PopupMenuEvent;
import javax.swing.table.TableCellEditor;
import javax.swing.table.TableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EventObject;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Settings | Tools | Agent Profile per Repo. */
public final class ClaudeConfigDirConfigurable implements Configurable {
    private static final String AIR_OFF = "Off";

    private ListTableModel<Mapping> model;
    private TableView<Mapping> table;
    private DirectoryField defaultDirField;
    private JBLabel defaultDirNote;
    private ComboBox<String> airAccountBox;
    /** Looked up once per visit: the table asks on every repaint. */
    private List<String> foundDirs = List.of();
    private final Map<String, Boolean> newDirs = new HashMap<>();

    @Override
    public String getDisplayName() {
        return "Agent Profile per Repo";
    }

    @Override
    public JComponent createComponent() {
        model = new ListTableModel<>(
                kindColumn(),
                column("Pattern", m -> m.pattern, (m, v) -> m.pattern = v),
                directoryColumn());
        table = new TableView<>(model);
        table.getEmptyText().setText("No exceptions: every repository uses the default directory");
        JComponent tablePanel = ToolbarDecorator.createDecorator(table)
                .setAddAction(button -> {
                    table.stopEditing();
                    model.addRow(new Mapping());
                    int row = model.getRowCount() - 1;
                    table.getSelectionModel().setSelectionInterval(row, row);
                    table.editCellAt(row, 1);
                })
                .createPanel();
        defaultDirField = new DirectoryField(this::choices, "Not set (uses ~/.claude)",
                dir -> updateApplyButton(defaultDirField));
        defaultDirNote = note("");
        defaultDirField.getDocument().addDocumentListener(new DocumentAdapter() {
            @Override
            protected void textChanged(DocumentEvent e) {
                updateDefaultDirNote();
            }
        });
        airAccountBox = new ComboBox<>();
        airAccountBox.setEnabled(SystemInfo.isWindows);
        // The choices are the directories entered above, which may have changed since the last look.
        airAccountBox.addPopupMenuListener(new PopupMenuListenerAdapter() {
            @Override
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) {
                fillAirAccounts(airAccount());
            }
        });
        return FormBuilder.createFormBuilder()
                .addComponent(note("Sets CLAUDE_CONFIG_DIR on local terminals from the repository's origin URL."))
                .addLabeledComponent("Default directory:", defaultDirField)
                .addComponentToRightColumn(defaultDirNote)
                .addComponent(new JBLabel("Exceptions:"))
                // Two short lines: a single long line widens the page past the Settings dialog.
                .addComponent(note("<html>The first matching row wins.<br>"
                        + "For example, URL contains git@github-work, or Repo name is acme/billing-api.</html>"))
                .addComponentFillVertically(tablePanel, 0)
                .addLabeledComponent("Show this account's sessions in Air:", airAccountBox)
                .addComponentToRightColumn(note(SystemInfo.isWindows
                        ? "<html>Links this account's history into ~/.claude,<br>where Air looks for it. One account only.</html>"
                        : "Available on Windows only."))
                .getPanel();
    }

    private static JBLabel note(String text) {
        JBLabel label = new JBLabel(text);
        label.setComponentStyle(UIUtil.ComponentStyle.SMALL);
        label.setFontColor(UIUtil.FontColor.BRIGHTER);
        return label;
    }

    private void updateDefaultDirNote() {
        defaultDirNote.setText(isNew(defaultDirField.getText().trim())
                ? "New folder: Claude Code creates it on first launch."
                : "Used when no exception matches.");
    }

    /** Settings looks for changes after key presses on the page, but one in a popup is not on the page. */
    private static void updateApplyButton(JComponent component) {
        Settings settings = Settings.KEY.getData(DataManager.getInstance().getDataContext(component));
        if (settings != null) settings.revalidate();
    }

    private List<String> choices() {
        return ConfigDirs.choices(foundDirs, model.getItems(), defaultDirField.getText().trim(),
                System.getProperty("user.home"));
    }

    private boolean isNew(String dir) {
        return newDirs.computeIfAbsent(dir, d -> ConfigDirs.isNew(d, System.getProperty("user.home")));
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
        foundDirs = ConfigDirs.find(Path.of(System.getProperty("user.home")));
        newDirs.clear();
        ClaudeConfigDirSettings.State state = ClaudeConfigDirSettings.getInstance().getState();
        model.setItems(copy(state.mappings));
        defaultDirField.setText(state.defaultDir);
        updateDefaultDirNote();
        fillAirAccounts(state.airAccountDir);
    }

    @Override
    public void disposeUIResources() {
        model = null;
        table = null;
        defaultDirField = null;
        defaultDirNote = null;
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

    private ColumnInfo<Mapping, String> directoryColumn() {
        return new ColumnInfo<>("Config directory") {
            @Override
            public String valueOf(Mapping mapping) {
                return mapping.configDir;
            }

            @Override
            public boolean isCellEditable(Mapping mapping) {
                return true;
            }

            @Override
            public void setValue(Mapping mapping, String value) {
                mapping.configDir = value == null ? "" : value.trim();
            }

            @Override
            public TableCellRenderer getRenderer(Mapping mapping) {
                return new DirectoryCellRenderer();
            }

            @Override
            public TableCellEditor getEditor(Mapping mapping) {
                return new DirectoryCellEditor(mapping);
            }
        };
    }

    /** The path, a note when it is new, and the drop-down arrow at the cell's right edge. */
    private final class DirectoryCellRenderer implements TableCellRenderer {
        private final ColoredTableCellRenderer text = new ColoredTableCellRenderer() {
            @Override
            protected void customizeCellRenderer(JTable table, Object value, boolean selected,
                                                 boolean hasFocus, int row, int column) {
                setPaintFocusBorder(false);
                String dir = value == null ? "" : value.toString();
                append(dir);
                if (isNew(dir)) append("  new folder", SimpleTextAttributes.GRAYED_ATTRIBUTES);
            }
        };
        private final JPanel panel = new JPanel(new BorderLayout());

        DirectoryCellRenderer() {
            JBLabel arrow = new JBLabel(AllIcons.General.ArrowDown);
            arrow.setBorder(JBUI.Borders.emptyRight(6));
            panel.add(text, BorderLayout.CENTER);
            panel.add(arrow, BorderLayout.EAST);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean hasFocus, int row, int column) {
            text.getTableCellRendererComponent(table, value, selected, hasFocus, row, column);
            panel.setBackground(UIUtil.getTableBackground(selected, table.hasFocus()));
            return panel;
        }
    }

    private final class DirectoryCellEditor extends AbstractTableCellEditor {
        private final DirectoryField field;
        private boolean arrowClicked;

        DirectoryCellEditor(Mapping mapping) {
            field = new DirectoryField(ClaudeConfigDirConfigurable.this::choices, null, dir -> {
                // The popup or folder dialog may have taken the focus, and with it ended the editing.
                table.stopEditing();
                mapping.configDir = dir;
                table.repaint();
                // The editor that had the focus is gone; without this it lands in the Settings search field.
                IdeFocusManager.getGlobalInstance().requestFocus(table, true);
                updateApplyButton(table);
            });
            field.addActionListener(e -> stopCellEditing());
        }

        @Override
        public boolean isCellEditable(EventObject event) {
            if (event instanceof MouseEvent click && click.getSource() instanceof JTable source) {
                Rectangle cell = source.getCellRect(source.rowAtPoint(click.getPoint()),
                        source.columnAtPoint(click.getPoint()), false);
                arrowClicked = click.getX() > cell.x + cell.width - JBUI.scale(26);
            }
            return super.isCellEditable(event);
        }

        @Override
        public Component getTableCellEditorComponent(JTable table, Object value, boolean selected, int row, int column) {
            field.setText(value == null ? "" : value.toString());
            // Later: the popup needs the field to be on screen.
            if (arrowClicked) SwingUtilities.invokeLater(field::showChoices);
            return field;
        }

        @Override
        public Object getCellEditorValue() {
            return field.getText();
        }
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
