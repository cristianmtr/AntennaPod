package de.danoeh.antennapod.ui.discovery;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.GridView;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.google.android.material.appbar.MaterialToolbar;
import de.danoeh.antennapod.net.discovery.ListenNotesSimilarPodcasts;
import de.danoeh.antennapod.net.discovery.PodcastSearchResult;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.ui.appstartintent.OnlineFeedviewActivityStarter;
import io.reactivex.rxjava3.disposables.Disposable;

import java.util.ArrayList;
import java.util.List;

public class SimilarPodcastsFragment extends Fragment {
    private static final String TAG = "SimilarPodcastsFragment";
    private static final String ARG_FEED_URL = "feed_url";
    private static final String ARG_TITLE = "title";
    private static final String ARG_AUTHOR = "author";

    private OnlineSearchAdapter adapter;
    private GridView gridView;
    private ProgressBar progressBar;
    private TextView txtvError;
    private Button butRetry;
    private TextView txtvEmpty;
    private List<PodcastSearchResult> results = new ArrayList<>();
    private Disposable disposable;

    public static SimilarPodcastsFragment newInstance(String feedUrl, String title, @Nullable String author) {
        Bundle arguments = new Bundle();
        arguments.putString(ARG_FEED_URL, feedUrl);
        arguments.putString(ARG_TITLE, title);
        arguments.putString(ARG_AUTHOR, author);
        SimilarPodcastsFragment fragment = new SimilarPodcastsFragment();
        fragment.setArguments(arguments);
        return fragment;
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_online_search, container, false);
        gridView = root.findViewById(R.id.gridView);
        adapter = new OnlineSearchAdapter(getActivity(), new ArrayList<>());
        gridView.setAdapter(adapter);
        gridView.setOnItemClickListener((parent, view, position, id) -> startActivity(
                new OnlineFeedviewActivityStarter(getContext(), results.get(position).feedUrl).getIntent()));
        progressBar = root.findViewById(R.id.progressBar);
        txtvError = root.findViewById(R.id.txtvError);
        butRetry = root.findViewById(R.id.butRetry);
        txtvEmpty = root.findViewById(android.R.id.empty);
        TextView txtvPoweredBy = root.findViewById(R.id.search_powered_by);
        txtvPoweredBy.setText(getString(R.string.search_powered_by, ListenNotesSimilarPodcasts.PROVIDER_NAME));

        MaterialToolbar toolbar = root.findViewById(R.id.toolbar);
        toolbar.setTitle(getString(R.string.similar_podcasts_title, requireArguments().getString(ARG_TITLE)));
        toolbar.setNavigationOnClickListener(v -> getParentFragmentManager().popBackStack());
        butRetry.setOnClickListener(v -> load());
        load();
        return root;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (disposable != null) {
            disposable.dispose();
        }
    }

    private void load() {
        if (disposable != null) {
            disposable.dispose();
        }
        String apiKey = UserPreferences.getListenNotesApiKey();
        if (apiKey.isEmpty()) {
            showError(getString(R.string.similar_podcasts_no_key), false);
            return;
        }
        gridView.setVisibility(View.GONE);
        txtvError.setVisibility(View.GONE);
        butRetry.setVisibility(View.GONE);
        txtvEmpty.setVisibility(View.GONE);
        progressBar.setVisibility(View.VISIBLE);
        Bundle args = requireArguments();
        disposable = ListenNotesSimilarPodcasts.load(apiKey, args.getString(ARG_FEED_URL),
                args.getString(ARG_TITLE), args.getString(ARG_AUTHOR))
                .subscribe(result -> {
                    results = result;
                    progressBar.setVisibility(View.GONE);
                    adapter.clear();
                    adapter.addAll(result);
                    adapter.notifyDataSetInvalidated();
                    gridView.setVisibility(result.isEmpty() ? View.GONE : View.VISIBLE);
                    txtvEmpty.setVisibility(result.isEmpty() ? View.VISIBLE : View.GONE);
                    txtvEmpty.setText(R.string.similar_podcasts_empty);
                }, error -> {
                    Log.e(TAG, Log.getStackTraceString(error));
                    showError(getErrorMessage(error), true);
                });
    }

    private String getErrorMessage(Throwable error) {
        if (error instanceof ListenNotesSimilarPodcasts.PodcastNotFoundException) {
            return getString(R.string.similar_podcasts_not_found);
        } else if (error instanceof ListenNotesSimilarPodcasts.ListenNotesException) {
            int code = ((ListenNotesSimilarPodcasts.ListenNotesException) error).httpCode;
            if (code == 401) {
                return getString(R.string.similar_podcasts_invalid_key);
            } else if (code == 429) {
                return getString(R.string.similar_podcasts_quota);
            }
        }
        return error.getMessage() != null ? error.getMessage() : error.toString();
    }

    private void showError(String message, boolean canRetry) {
        progressBar.setVisibility(View.GONE);
        gridView.setVisibility(View.GONE);
        txtvEmpty.setVisibility(View.GONE);
        txtvError.setText(message);
        txtvError.setVisibility(View.VISIBLE);
        butRetry.setVisibility(canRetry ? View.VISIBLE : View.GONE);
    }
}
