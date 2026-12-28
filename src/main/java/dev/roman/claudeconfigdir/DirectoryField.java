package dev.roman.claudeconfigdir;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.fileChooser.FileChooser;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.ui.popup.JBPopupFactory;
import com.intellij.openapi.ui.popup.ListSeparator;
import com.intellij.openapi.ui.popup.PopupStep;
import com.intellij.openapi.ui.popup.util.BaseListPopupStep;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.components.TextComponentEmptyText;
import com.intellij.ui.components.fields.ExtendableTextField;

import javax.swing.AbstractAction;
import javax.swing.KeyStroke;
import java.awt.event.ActionEvent;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * A config directory: typed, or picked from the known ones. Typing stays possible because Claude
 * Code creates a missing directory, which is how a new account starts.
 */
final class DirectoryField extends ExtendableTextField {
    private static final String BROWSE = "Choose Folder\u2026";

    private final Supplier<List<String>> choices;
    private final String unsetLabel;
    private final Consumer<String> onPicked;

    /** {@code unsetLabel} names the choice that empties the field, or is null when it needs a value. */
    DirectoryField(Supplier<List<String>> choices, String unsetLabel, Consumer<String> onPicked) {
        this.choices = choices;
        this.unsetLabel = unsetLabel;
        this.onPicked = onPicked;
        if (unsetLabel != null) {
            getEmptyText().setText(unsetLabel);
            // Also while focused, or picking it would look like nothing happened.
            TextComponentEmptyText.setupPlaceholderVisibility(this);
        }
        addExtension(Extension.create(AllIcons.General.ArrowDown, "Show Directories", this::showChoices));
        getInputMap().put(KeyStroke.getKeyStroke("DOWN"), "showChoices");
        getActionMap().put("showChoices", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                showChoices();
            }
        });
    }

    void showChoices() {
        List<String> items = new ArrayList<>();
        if (unsetLabel != null) items.add(unsetLabel);
        items.addAll(choices.get());
        items.add(BROWSE);
        BaseListPopupStep<String> step = new BaseListPopupStep<>(null, items) {
            @Override
            public String getTextFor(String item) {
                boolean isNew = ConfigDirs.isNew(item, System.getProperty("user.home"));
                return isNew ? item + " (new folder)" : item;
            }

            @Override
            public ListSeparator getSeparatorAbove(String item) {
                return item.equals(BROWSE) ? new ListSeparator() : null;
            }

            @Override
            public PopupStep<?> onChosen(String item, boolean finalChoice) {
                return doFinalStep(() -> pick(item));
            }
        };
        step.setDefaultOptionIndex(Math.max(0, items.indexOf(getText().trim())));
        JBPopupFactory.getInstance().createListPopup(step).showUnderneathOf(this);
    }

    private void pick(String item) {
        String dir = item;
        if (item.equals(unsetLabel)) {
            dir = "";
        } else if (item.equals(BROWSE)) {
            Path home = Path.of(System.getProperty("user.home"));
            VirtualFile folder = FileChooser.chooseFile(
                    FileChooserDescriptorFactory.singleDir().withShowHiddenFiles(true), this, null,
                    LocalFileSystem.getInstance().refreshAndFindFileByNioFile(home));
            if (folder == null) return;
            dir = ConfigDirs.shorten(Path.of(folder.getPath()), home);
        }
        setText(dir);
        onPicked.accept(dir);
    }
}
