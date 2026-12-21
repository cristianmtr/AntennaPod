package de.danoeh.antennapod.ui.screen.bookmarks;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.util.Consumer;
import androidx.recyclerview.widget.RecyclerView;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.model.feed.Bookmark;
import de.danoeh.antennapod.ui.common.Converter;

import java.util.ArrayList;
import java.util.List;

public class BookmarksAdapter extends RecyclerView.Adapter<BookmarksAdapter.ViewHolder> {
    private final Consumer<Bookmark> onClick;
    private List<Bookmark> bookmarks = new ArrayList<>();

    public BookmarksAdapter(Consumer<Bookmark> onClick) {
        this.onClick = onClick;
    }

    public void updateItems(List<Bookmark> bookmarks) {
        this.bookmarks = bookmarks;
        notifyDataSetChanged();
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
        String details = Converter.getDurationStringLong((int) bookmark.getPosition()) + " · "
                + holder.itemView.getContext().getString(bookmark.hasClip()
                        ? R.string.bookmark_clip_ready : R.string.bookmark_clip_waiting);
        if (bookmark.getKarakeepId() != null) {
            details += " · " + holder.itemView.getContext().getString(R.string.bookmark_in_karakeep);
        }
        holder.details.setText(details);
        holder.itemView.setOnClickListener(v -> onClick.accept(bookmark));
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

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            podcast = itemView.findViewById(R.id.txtvPodcast);
            episode = itemView.findViewById(R.id.txtvEpisode);
            note = itemView.findViewById(R.id.txtvNote);
            transcript = itemView.findViewById(R.id.txtvTranscript);
            details = itemView.findViewById(R.id.txtvDetails);
        }
    }
}
