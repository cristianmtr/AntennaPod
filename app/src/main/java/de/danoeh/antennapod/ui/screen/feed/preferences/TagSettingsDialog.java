package de.danoeh.antennapod.ui.screen.feed.preferences;

import android.app.Dialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ArrayAdapter;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.recyclerview.widget.GridLayoutManager;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.databinding.EditTagsDialogBinding;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedCounter;
import de.danoeh.antennapod.model.feed.FeedOrder;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.net.discovery.PodcastIndexCategoryLoader;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.database.NavDrawerData;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.ui.SimpleChipAdapter;
import de.danoeh.antennapod.ui.common.Keyboard;
import de.danoeh.antennapod.ui.common.ItemOffsetDecoration;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Observable;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class TagSettingsDialog extends DialogFragment {
    public static final String TAG = "TagSettingsDialog";
    private static final String ARG_FEED_PREFERENCES = "feed_preferences";
    private static final String ARG_SUGGESTED_TAGS = "suggested_tags";
    private List<String> displayedTags;
    private Disposable suggestionsDisposable;
    private EditTagsDialogBinding viewBinding;
    private SimpleChipAdapter adapter;

    public static TagSettingsDialog newInstance(List<FeedPreferences> preferencesList) {
        TagSettingsDialog fragment = new TagSettingsDialog();
        Bundle args = new Bundle();
        args.putSerializable(ARG_FEED_PREFERENCES, new ArrayList<>(preferencesList));
        fragment.setArguments(args);
        return fragment;
    }

    public static TagSettingsDialog newInstance(FeedPreferences preferences, ArrayList<String> suggestedTags) {
        TagSettingsDialog fragment = newInstance(Collections.singletonList(preferences));
        fragment.requireArguments().putStringArrayList(ARG_SUGGESTED_TAGS, suggestedTags);
        return fragment;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        ArrayList<FeedPreferences> feedPreferencesList =
                (ArrayList<FeedPreferences>) getArguments().getSerializable(ARG_FEED_PREFERENCES);
        Set<String> commonTags = new HashSet<>(feedPreferencesList.get(0).getTags());

        for (FeedPreferences preference : feedPreferencesList) {
            commonTags.retainAll(preference.getTags());
        }
        displayedTags = new ArrayList<>(commonTags);
        displayedTags.remove(FeedPreferences.TAG_ROOT);

        viewBinding = EditTagsDialogBinding.inflate(getLayoutInflater());
        viewBinding.tagsRecycler.setLayoutManager(new GridLayoutManager(getContext(), 2));
        viewBinding.tagsRecycler.addItemDecoration(new ItemOffsetDecoration(getContext(), 4));
        adapter = new SimpleChipAdapter(getContext()) {
            @Override
            protected List<String> getChips() {
                return displayedTags;
            }

            @Override
            protected void onRemoveClicked(int position) {
                displayedTags.remove(position);
                notifyDataSetChanged();
            }
        };
        viewBinding.tagsRecycler.setAdapter(adapter);
        viewBinding.rootFolderCheckbox.setChecked(commonTags.contains(FeedPreferences.TAG_ROOT));
        viewBinding.rootFolderCheckbox.setVisibility(UserPreferences.isBottomNavigationEnabled()
                ? View.GONE : View.VISIBLE);

        viewBinding.newTagTextInput.setEndIconOnClickListener(v ->
                addTag(viewBinding.newTagEditText.getText().toString().trim()));

        loadTags();
        viewBinding.newTagEditText.setThreshold(1);
        viewBinding.newTagEditText.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                viewBinding.newTagEditText.showDropDown();
                viewBinding.newTagEditText.requestFocus();
                return false;
            }
        });

        if (feedPreferencesList.size() > 1) {
            viewBinding.commonTagsInfo.setVisibility(View.VISIBLE);
        } else {
            loadSuggestedTags(feedPreferencesList.get(0).getFeedID());
        }

        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(getContext());
        dialog.setView(viewBinding.getRoot());
        dialog.setTitle(R.string.feed_tags_label);
        dialog.setPositiveButton(android.R.string.ok, (d, input) -> {
            addTag(viewBinding.newTagEditText.getText().toString().trim());
            updatePreferencesTags(feedPreferencesList, commonTags);
        });
        dialog.setNegativeButton(R.string.cancel_label, null);
        return dialog.create();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (suggestionsDisposable != null) {
            suggestionsDisposable.dispose();
        }
    }

    private void loadSuggestedTags(long feedId) {
        ArrayList<String> suggested = getArguments().getStringArrayList(ARG_SUGGESTED_TAGS);
        if (suggested != null) {
            showSuggestedTags(suggested);
            return;
        }
        suggestionsDisposable = Single.fromCallable(() -> {
            Feed feed = DBReader.getFeed(feedId, false, 0, 0);
            if (feed == null || feed.isLocalFeed()) {
                return new ArrayList<String>();
            }
            return PodcastIndexCategoryLoader.loadCategories(feed.getDownloadUrl());
        })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(this::showSuggestedTags, error -> Log.e(TAG, Log.getStackTraceString(error)));
    }

    private void showSuggestedTags(List<String> categories) {
        if (viewBinding == null) {
            return;
        }
        viewBinding.suggestedTagsGroup.removeAllViews();
        for (String category : categories) {
            if (displayedTags.contains(category)) {
                continue;
            }
            Chip chip = new Chip(getContext());
            chip.setText(category);
            chip.setChipIconResource(R.drawable.ic_add);
            chip.setOnClickListener(v -> {
                addTag(category);
                viewBinding.suggestedTagsGroup.removeView(chip);
                updateSuggestedTagsVisibility();
            });
            viewBinding.suggestedTagsGroup.addView(chip);
        }
        updateSuggestedTagsVisibility();
    }

    private void updateSuggestedTagsVisibility() {
        int visibility = viewBinding.suggestedTagsGroup.getChildCount() > 0 ? View.VISIBLE : View.GONE;
        viewBinding.suggestedTagsLabel.setVisibility(visibility);
        viewBinding.suggestedTagsGroup.setVisibility(visibility);
    }

    private void loadTags() {
        Observable.fromCallable(
                () -> {
                    NavDrawerData data = DBReader.getNavDrawerData(null, FeedOrder.ALPHABETICAL, FeedCounter.SHOW_NONE,
                            Feed.STATE_SUBSCRIBED);
                    List<String> folders = new ArrayList<>();
                    for (NavDrawerData.TagItem item : data.tags) {
                        if (!FeedPreferences.TAG_ROOT.equals(item.getTitle())
                                && !FeedPreferences.TAG_UNTAGGED.equals(item.getTitle())) {
                            folders.add(item.getTitle());
                        }
                    }
                    return folders;
                })
                .subscribeOn(Schedulers.computation())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        result -> {
                            ArrayAdapter<String> acAdapter = new ArrayAdapter<String>(getContext(),
                                    R.layout.single_tag_text_view, result);
                            viewBinding.newTagEditText.setAdapter(acAdapter);
                        }, error -> {
                            Log.e(TAG, Log.getStackTraceString(error));
                        });
    }

    private void addTag(String name) {
        if (TextUtils.isEmpty(name) || displayedTags.contains(name) || FeedPreferences.TAG_UNTAGGED.equals(name)) {
            viewBinding.newTagEditText.requestFocus();
            Keyboard.show(getContext(), viewBinding.newTagEditText);
            return;
        }
        displayedTags.add(name);
        viewBinding.newTagEditText.setText("");
        adapter.notifyDataSetChanged();
    }

    private void updatePreferencesTags(List<FeedPreferences> feedPreferencesList, Set<String> commonTags) {
        if (viewBinding.rootFolderCheckbox.isChecked()) {
            displayedTags.add(FeedPreferences.TAG_ROOT);
        }
        for (FeedPreferences preferences : feedPreferencesList) {
            preferences.getTags().removeAll(commonTags);
            preferences.getTags().addAll(displayedTags);
            DBWriter.setFeedPreferences(preferences);
        }
    }
}
