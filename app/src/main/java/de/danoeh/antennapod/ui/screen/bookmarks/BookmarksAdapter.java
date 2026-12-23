package de.danoeh.antennapod.ui.screen.bookmarks;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.model.feed.Bookmark;
import de.danoeh.antennapod.storage.importexport.bookmarks.BookmarkTranscriber;
import de.danoeh.antennapod.ui.common.Converter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class BookmarksAdapter extends RecyclerView.Adapter<BookmarksAdapter.ViewHolder> {
    public interface Listener {
        void onBookmarkClicked(Bookmark bookmark);

        void onSelectionChanged(int selectedCount);

        void onLongClicked(Bookmark bookmark);
    }

    private final Listener listener;
    private final Set<Long> selectedIds = new HashSet<>();
    private List<Bookmark> bookmarks = new ArrayList<>();
    private boolean selectMode = false;

    public BookmarksAdapter(Listener listener) {
        this.listener = listener;
    }

    public void updateItems(List<Bookmark> bookmarks) {
        this.bookmarks = bookmarks;
        Set<Long> existingIds = new HashSet<>();
        for (Bookmark bookmark : bookmarks) {
            existingIds.add(bookmark.getId());
        }
        selectedIds.retainAll(existingIds);
        notifyDataSetChanged();
        if (selectMode) {
            listener.onSelectionChanged(selectedIds.size());
        }
    }

    public boolean isSelectMode() {
        return selectMode;
    }

    public void setSelectMode(boolean selectMode) {
        this.selectMode = selectMode;
        selectedIds.clear();
        notifyDataSetChanged();
    }

    public void toggleSelected(Bookmark bookmark) {
        if (!selectedIds.remove(bookmark.getId())) {
            selectedIds.add(bookmark.getId());
        }
        notifyDataSetChanged();
        listener.onSelectionChanged(selectedIds.size());
    }

    public void setAllSelected(boolean selected) {
        selectedIds.clear();
        if (selected) {
            for (Bookmark bookmark : bookmarks) {
                selectedIds.add(bookmark.getId());
            }
        }
        notifyDataSetChanged();
        listener.onSelectionChanged(selectedIds.size());
    }

    public List<Bookmark> getSelectedBookmarks() {
        List<Bookmark> selected = new ArrayList<>();
        for (Bookmark bookmark : bookmarks) {
            if (selectedIds.contains(bookmark.getId())) {
                selected.add(bookmark);
            }
        }
        return selected;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.bookmark_item, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Bookmark bookmark = bookmarks.get(position);
        holder.podcast.setText(bookmark.getFeedTitle());
        holder.episode.setText(bookmark.getEpisodeTitle());
        holder.note.setText(bookmark.getNote());
        holder.note.setVisibility(TextUtils.isEmpty(bookmark.getNote()) ? View.GONE : View.VISIBLE);
        holder.transcript.setText(bookmark.getTranscript());
        holder.transcript.setVisibility(TextUtils.isEmpty(bookmark.getTranscript()) ? View.GONE : View.VISIBLE);
        Context context = holder.itemView.getContext();
        String details = Converter.getDurationStringLong((int) bookmark.getPosition()) + " · "
                + context.getString(bookmark.hasClip() ? R.string.bookmark_clip_ready : R.string.bookmark_clip_waiting);
        boolean pending = BookmarkTranscriber.isPending(bookmark);
        if (bookmark.getKarakeepId() != null) {
            details += " · " + context.getString(R.string.bookmark_in_karakeep);
        } else if (pending && bookmark.hasClip()) {
            details += " · " + context.getString(R.string.bookmark_not_sent);
        }
        holder.details.setText(details);
        holder.pending.setVisibility(pending && bookmark.hasClip() ? View.VISIBLE : View.GONE);
        holder.checkBox.setVisibility(selectMode ? View.VISIBLE : View.GONE);
        holder.checkBox.setChecked(selectedIds.contains(bookmark.getId()));
        holder.itemView.setOnClickListener(v -> {
            if (selectMode) {
                toggleSelected(bookmark);
            } else {
                listener.onBookmarkClicked(bookmark);
            }
        });
        holder.itemView.setOnLongClickListener(v -> {
            listener.onLongClicked(bookmark);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return bookmarks.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView podcast;
        final TextView episode;
        final TextView note;
        final TextView transcript;
        final TextView details;
        final ImageView pending;
        final CheckBox checkBox;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            podcast = itemView.findViewById(R.id.txtvPodcast);
            episode = itemView.findViewById(R.id.txtvEpisode);
            note = itemView.findViewById(R.id.txtvNote);
            transcript = itemView.findViewById(R.id.txtvTranscript);
            details = itemView.findViewById(R.id.txtvDetails);
            pending = itemView.findViewById(R.id.imgPending);
            checkBox = itemView.findViewById(R.id.selectCheckBox);
        }
    }
}
