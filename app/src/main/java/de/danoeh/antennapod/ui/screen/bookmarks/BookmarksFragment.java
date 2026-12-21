package de.danoeh.antennapod.ui.screen.bookmarks;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.activity.MainActivity;
import de.danoeh.antennapod.event.BookmarksChangedEvent;
import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.model.feed.Bookmark;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.playback.service.PlaybackController;
import de.danoeh.antennapod.playback.service.PlaybackServiceStarter;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.importexport.bookmarks.BookmarkClipCreator;
import de.danoeh.antennapod.storage.importexport.bookmarks.BookmarkTranscriber;
import de.danoeh.antennapod.storage.importexport.bookmarks.BookmarksExporter;
import de.danoeh.antennapod.ui.common.EmptyViewHandler;
import de.danoeh.antennapod.ui.common.LiftOnScrollListener;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;
import org.apache.commons.io.FilenameUtils;
import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.io.File;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class BookmarksFragment extends Fragment implements MaterialToolbar.OnMenuItemClickListener {
    public static final String TAG = "BookmarksFragment";
    private static final String KEY_UP_ARROW = "up_arrow";

    private BookmarksAdapter adapter;
    private ProgressBar progressBar;
    private Disposable disposable;
    private Disposable transcriptionDisposable;
    private List<Bookmark> bookmarks = new ArrayList<>();
    private boolean displayUpArrow;

    private final ActivityResultLauncher<String> exportLauncher = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/zip"), this::exportTo);

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.bookmarks_fragment, container, false);
        MaterialToolbar toolbar = root.findViewById(R.id.toolbar);
        toolbar.setTitle(R.string.bookmarks_label);
        toolbar.inflateMenu(R.menu.bookmarks);
        toolbar.setOnMenuItemClickListener(this);
        displayUpArrow = getParentFragmentManager().getBackStackEntryCount() != 0;
        if (savedInstanceState != null) {
            displayUpArrow = savedInstanceState.getBoolean(KEY_UP_ARROW);
        }
        ((MainActivity) getActivity()).setupToolbarToggle(toolbar, displayUpArrow);

        RecyclerView recyclerView = root.findViewById(R.id.recyclerView);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new BookmarksAdapter(this::showActions);
        recyclerView.setAdapter(adapter);
        recyclerView.addOnScrollListener(new LiftOnScrollListener(root.findViewById(R.id.appbar)));

        EmptyViewHandler emptyView = new EmptyViewHandler(getContext());
        emptyView.setIcon(R.drawable.ic_bookmark);
        emptyView.setTitle(R.string.bookmarks_empty_title);
        emptyView.setMessage(R.string.bookmarks_empty_message);
        emptyView.attachToRecyclerView(recyclerView);

        progressBar = root.findViewById(R.id.progLoading);
        progressBar.setVisibility(View.VISIBLE);
        EventBus.getDefault().register(this);
        return root;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putBoolean(KEY_UP_ARROW, displayUpArrow);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onDestroyView() {
        EventBus.getDefault().unregister(this);
        super.onDestroyView();
    }

    @Override
    public void onStart() {
        super.onStart();
        loadItems();
        transcriptionDisposable = Completable.fromAction(BookmarkTranscriber::processAllQuietly)
                .subscribeOn(Schedulers.io())
                .subscribe(() -> { }, error -> Log.e(TAG, Log.getStackTraceString(error)));
    }

    @Override
    public void onStop() {
        super.onStop();
        if (disposable != null) {
            disposable.dispose();
        }
        if (transcriptionDisposable != null) {
            transcriptionDisposable.dispose();
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onBookmarksChanged(BookmarksChangedEvent event) {
        loadItems();
    }

    private void loadItems() {
        if (disposable != null) {
            disposable.dispose();
        }
        disposable = Single.fromCallable(() -> {
            BookmarkClipCreator.createAllMissingClips();
            return DBReader.getBookmarks();
        })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(result -> {
                    progressBar.setVisibility(View.GONE);
                    bookmarks = result;
                    adapter.updateItems(result);
                }, error -> Log.e(TAG, Log.getStackTraceString(error)));
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {
        if (item.getItemId() == R.id.export_bookmarks_item) {
            if (bookmarks.isEmpty()) {
                EventBus.getDefault().post(new MessageEvent(getString(R.string.bookmarks_export_empty)));
            } else {
                String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                exportLauncher.launch("antennapod-bookmarks-" + date + ".zip");
            }
            return true;
        }
        return false;
    }

    private void showActions(Bookmark bookmark) {
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (bookmark.hasClip()) {
            labels.add(getString(R.string.bookmark_play_clip));
            actions.add(() -> playClip(bookmark));
        }
        labels.add(getString(R.string.bookmark_play_from_here));
        actions.add(() -> playFromBookmark(bookmark));
        labels.add(getString(R.string.bookmark_edit_note));
        actions.add(() -> BookmarkNoteDialog.show(requireContext(), getString(R.string.bookmark_edit_note),
                bookmark.getNote(), note -> {
                    bookmark.setNote(note);
                    DBWriter.setBookmark(bookmark);
                }));
        labels.add(getString(R.string.delete_label));
        actions.add(() -> new MaterialAlertDialogBuilder(requireContext())
                .setMessage(R.string.bookmark_delete_confirm)
                .setPositiveButton(R.string.delete_label, (dialog, which) -> DBWriter.deleteBookmark(bookmark))
                .setNegativeButton(R.string.cancel_label, null)
                .show());

        String title = bookmark.getNote() == null || bookmark.getNote().isEmpty()
                ? bookmark.getEpisodeTitle() : bookmark.getNote();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setItems(labels.toArray(new String[0]), (dialog, which) -> actions.get(which).run())
                .show();
    }

    private void playClip(Bookmark bookmark) {
        File clip = new File(bookmark.getClipFile());
        Uri uri = FileProvider.getUriForFile(requireContext(), getString(R.string.provider_authority), clip);
        String extension = FilenameUtils.getExtension(clip.getName());
        String mimeType = "mp3".equals(extension) ? "audio/mpeg"
                : ("m4a".equals(extension) ? "audio/mp4" : "audio/webm");
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mimeType)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            EventBus.getDefault().post(new MessageEvent(getString(R.string.bookmark_no_player)));
        }
    }

    private void playFromBookmark(Bookmark bookmark) {
        Context context = requireContext().getApplicationContext();
        Maybe.fromCallable(() -> {
            FeedItem item = DBReader.getFeedItem(bookmark.getFeedItemId());
            if (item == null || item.getMedia() == null) {
                return null;
            }
            FeedMedia media = item.getMedia();
            media.setPosition((int) bookmark.getPosition());
            DBWriter.setFeedMediaPlaybackInformation(media).get();
            return media;
        })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(media -> PlaybackController.bindToMedia3Service(context, controller -> {
                    if (controller.getCurrentMediaItem() != null
                            && ("" + media.getId()).equals(controller.getCurrentMediaItem().mediaId)) {
                        controller.seekTo(bookmark.getPosition());
                        controller.play();
                    } else {
                        new PlaybackServiceStarter(context, media).start();
                    }
                }), error -> Log.e(TAG, Log.getStackTraceString(error)),
                        () -> EventBus.getDefault().post(
                                new MessageEvent(context.getString(R.string.bookmark_episode_unavailable))));
    }

    private void exportTo(@Nullable Uri uri) {
        if (uri == null) {
            return;
        }
        progressBar.setVisibility(View.VISIBLE);
        Context context = requireContext().getApplicationContext();
        Completable.fromAction(() -> {
            BookmarkClipCreator.createAllMissingClips();
            try (OutputStream outputStream = context.getContentResolver().openOutputStream(uri, "wt")) {
                BookmarksExporter.writeZip(DBReader.getBookmarks(), outputStream);
            }
        })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    progressBar.setVisibility(View.GONE);
                    EventBus.getDefault().post(new MessageEvent(context.getString(R.string.export_success_title)));
                }, error -> {
                    progressBar.setVisibility(View.GONE);
                    Log.e(TAG, Log.getStackTraceString(error));
                    EventBus.getDefault().post(new MessageEvent(context.getString(R.string.export_error_label)
                            + ": " + error.getMessage()));
                });
    }
}
