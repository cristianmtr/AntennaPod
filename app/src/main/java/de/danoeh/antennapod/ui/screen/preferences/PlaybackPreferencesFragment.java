package de.danoeh.antennapod.ui.screen.preferences;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import androidx.annotation.NonNull;
import androidx.collection.ArrayMap;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.ui.preferences.screen.AnimatedPreferenceFragment;
import de.danoeh.antennapod.ui.screen.feed.preferences.SkipPreferenceDialog;
import de.danoeh.antennapod.ui.screen.playback.VariableSpeedDialog;

import java.util.Map;

public class PlaybackPreferencesFragment extends AnimatedPreferenceFragment {
    private static final String PREF_PLAYBACK_SPEED_LAUNCHER = "prefPlaybackSpeedLauncher";
    private static final String PREF_PLAYBACK_REWIND_DELTA_LAUNCHER = "prefPlaybackRewindDeltaLauncher";
    private static final String PREF_PLAYBACK_FAST_FORWARD_DELTA_LAUNCHER = "prefPlaybackFastForwardDeltaLauncher";

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        addPreferencesFromResource(R.xml.preferences_playback);

        setupPlaybackScreen();
        buildSmartMarkAsPlayedPreference();
        buildBookmarkClipPreference(UserPreferences.PREF_BOOKMARK_CLIP_BEFORE_SECS);
        buildBookmarkClipPreference(UserPreferences.PREF_BOOKMARK_CLIP_AFTER_SECS);
        buildTextPreference(UserPreferences.PREF_OPENAI_API_KEY, true, null);
        buildTextPreference(UserPreferences.PREF_KARAKEEP_URL, false, getString(R.string.pref_karakeep_url_hint));
        buildTextPreference(UserPreferences.PREF_KARAKEEP_API_KEY, true, null);
    }

    private void buildTextPreference(String key, boolean isSecret, String hint) {
        Preference pref = findPreference(key);
        SharedPreferences prefs = getPreferenceManager().getSharedPreferences();
        updateTextPreferenceSummary(pref, prefs.getString(key, ""), isSecret);
        pref.setOnPreferenceClickListener(preference -> {
            View content = LayoutInflater.from(requireContext()).inflate(R.layout.preference_text_input_dialog, null);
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
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(pref.getTitle())
                    .setView(content)
                    .setPositiveButton(R.string.confirm_label, (dialog, which) -> {
                        String value = input.getText().toString().trim();
                        prefs.edit().putString(key, value).apply();
                        updateTextPreferenceSummary(pref, value, isSecret);
                    })
                    .setNegativeButton(R.string.cancel_label, null)
                    .show();
            return true;
        });
    }

    private void updateTextPreferenceSummary(Preference pref, String value, boolean isSecret) {
        if (value.isEmpty()) {
            pref.setSummary(R.string.pref_value_not_set);
        } else if (isSecret) {
            pref.setSummary(R.string.pref_value_set);
        } else {
            pref.setSummary(value);
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        ((PreferenceActivity) getActivity()).getSupportActionBar().setTitle(R.string.playback_pref);
    }

    private void setupPlaybackScreen() {
        final Activity activity = getActivity();

        findPreference(PREF_PLAYBACK_SPEED_LAUNCHER).setOnPreferenceClickListener(preference -> {
            new VariableSpeedDialog().show(getChildFragmentManager(), null);
            return true;
        });
        findPreference(PREF_PLAYBACK_REWIND_DELTA_LAUNCHER).setOnPreferenceClickListener(preference -> {
            SkipPreferenceDialog.showSkipPreference(activity, SkipPreferenceDialog.SkipDirection.SKIP_REWIND, null);
            return true;
        });
        findPreference(PREF_PLAYBACK_FAST_FORWARD_DELTA_LAUNCHER).setOnPreferenceClickListener(preference -> {
            SkipPreferenceDialog.showSkipPreference(activity, SkipPreferenceDialog.SkipDirection.SKIP_FORWARD, null);
            return true;
        });
        if (Build.VERSION.SDK_INT >= 31) {
            findPreference(UserPreferences.PREF_UNPAUSE_ON_HEADSET_RECONNECT).setVisible(false);
            findPreference(UserPreferences.PREF_UNPAUSE_ON_BLUETOOTH_RECONNECT).setVisible(false);
        }

        buildEnqueueLocationPreference();
    }

    private void buildEnqueueLocationPreference() {
        final Resources res = requireActivity().getResources();
        final Map<String, String> options = new ArrayMap<>();
        {
            String[] keys = res.getStringArray(R.array.enqueue_location_values);
            String[] values = res.getStringArray(R.array.enqueue_location_options);
            for (int i = 0; i < keys.length; i++) {
                options.put(keys[i], values[i]);
            }
        }

        ListPreference pref = requirePreference(UserPreferences.PREF_ENQUEUE_LOCATION);
        pref.setSummary(res.getString(R.string.pref_enqueue_location_sum, options.get(pref.getValue())));

        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            if (!(newValue instanceof String)) {
                return false;
            }
            String newValStr = (String) newValue;
            pref.setSummary(res.getString(R.string.pref_enqueue_location_sum, options.get(newValStr)));
            return true;
        });
    }

    @NonNull
    private <T extends Preference> T requirePreference(@NonNull CharSequence key) {
        // Possibly put it to a common method in abstract base class
        T result = findPreference(key);
        if (result == null) {
            throw new IllegalArgumentException("Preference with key '" + key + "' is not found");

        }
        return result;
    }

    private void buildBookmarkClipPreference(String key) {
        final Resources res = getActivity().getResources();
        ListPreference pref = findPreference(key);
        String[] values = res.getStringArray(R.array.bookmark_clip_secs_values);
        String[] entries = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            int seconds = Integer.parseInt(values[i]);
            entries[i] = res.getQuantityString(R.plurals.time_seconds_quantified, seconds, seconds);
        }
        pref.setEntries(entries);
    }

    private void buildSmartMarkAsPlayedPreference() {
        final Resources res = getActivity().getResources();

        ListPreference pref = findPreference(UserPreferences.PREF_SMART_MARK_AS_PLAYED_SECS);
        String[] values = res.getStringArray(R.array.smart_mark_as_played_values);
        String[] entries = new String[values.length];
        for (int x = 0; x < values.length; x++) {
            if (x == 0) {
                entries[x] = res.getString(R.string.pref_smart_mark_as_played_disabled);
            } else {
                int v = Integer.parseInt(values[x]);
                if (v < 60) {
                    entries[x] = res.getQuantityString(R.plurals.time_seconds_quantified, v, v);
                } else {
                    v /= 60;
                    entries[x] = res.getQuantityString(R.plurals.time_minutes_quantified, v, v);
                }
            }
        }
        pref.setEntries(entries);
    }
}
