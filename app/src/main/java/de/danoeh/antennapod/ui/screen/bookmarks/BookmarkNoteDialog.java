package de.danoeh.antennapod.ui.screen.bookmarks;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import androidx.core.util.Consumer;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import de.danoeh.antennapod.R;

public final class BookmarkNoteDialog {
    private BookmarkNoteDialog() {
    }

    public static void show(Context context, String title, String initialNote, Consumer<String> onSave) {
        View content = LayoutInflater.from(context).inflate(R.layout.bookmark_note_dialog, null);
        EditText noteInput = content.findViewById(R.id.noteInput);
        noteInput.setText(initialNote);
        noteInput.setSelection(noteInput.getText().length());
        new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setView(content)
                .setPositiveButton(R.string.bookmark_save_label,
                        (dialog, which) -> onSave.accept(noteInput.getText().toString().trim()))
                .setNegativeButton(R.string.cancel_label, null)
                .show();
        noteInput.requestFocus();
    }
}
