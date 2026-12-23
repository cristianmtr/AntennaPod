package de.danoeh.antennapod.ui.screen.preferences;

import android.content.SharedPreferences;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import de.danoeh.antennapod.R;

public final class TextInputPreference {
    private TextInputPreference() {
    }

    public static void setup(PreferenceFragmentCompat fragment, String key, boolean isSecret, @Nullable String hint) {
        Preference pref = fragment.findPreference(key);
        SharedPreferences prefs = fragment.getPreferenceManager().getSharedPreferences();
        updateSummary(pref, prefs.getString(key, ""), isSecret);
        pref.setOnPreferenceClickListener(preference -> {
            View content = LayoutInflater.from(fragment.requireContext())
                    .inflate(R.layout.preference_text_input_dialog, null);
            TextInputLayout inputLayout = content.findViewById(R.id.textInputLayout);
            EditText input = content.findViewById(R.id.textInput);
            inputLayout.setHint(hint);
            if (isSecret) {
                input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                inputLayout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
            } else {
                input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
            }
            input.setText(prefs.getString(key, ""));
            new MaterialAlertDialogBuilder(fragment.requireContext())
                    .setTitle(pref.getTitle())
                    .setView(content)
                    .setPositiveButton(R.string.confirm_label, (dialog, which) -> {
                        String value = input.getText().toString().trim();
                        prefs.edit().putString(key, value).apply();
                        updateSummary(pref, value, isSecret);
                    })
                    .setNegativeButton(R.string.cancel_label, null)
                    .show();
            return true;
        });
    }

    private static void updateSummary(Preference pref, String value, boolean isSecret) {
        if (value.isEmpty()) {
            pref.setSummary(R.string.pref_value_not_set);
        } else if (isSecret) {
            pref.setSummary(R.string.pref_value_set);
        } else {
            pref.setSummary(value);
        }
    }
}
