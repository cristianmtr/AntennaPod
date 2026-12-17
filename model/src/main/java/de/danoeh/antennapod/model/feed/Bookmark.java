package de.danoeh.antennapod.model.feed;

import androidx.annotation.Nullable;

public class Bookmark {
    private long id;
    private long feedItemId;
    private String feedTitle;
    private String episodeTitle;
    private long position;
    private String note;
    private long creationDate;
    private long clipStart;
    private long clipEnd;
    @Nullable
    private String clipFile;

    public Bookmark(long id, long feedItemId, String feedTitle, String episodeTitle, long position, String note,
                    long creationDate, long clipStart, long clipEnd, @Nullable String clipFile) {
        this.id = id;
        this.feedItemId = feedItemId;
        this.feedTitle = feedTitle;
        this.episodeTitle = episodeTitle;
        this.position = position;
        this.note = note;
        this.creationDate = creationDate;
        this.clipStart = clipStart;
        this.clipEnd = clipEnd;
        this.clipFile = clipFile;
    }

    public static Bookmark atPosition(long feedItemId, String feedTitle, String episodeTitle,
                                      long position, long duration, int secondsBefore, int secondsAfter,
                                      String note, long creationDate) {
        long clipStart = Math.max(0, position - secondsBefore * 1000L);
        long clipEnd = position + secondsAfter * 1000L;
        if (duration > 0) {
            clipEnd = Math.min(clipEnd, duration);
        }
        return new Bookmark(0, feedItemId, feedTitle, episodeTitle, position, note,
                creationDate, clipStart, clipEnd, null);
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public long getFeedItemId() {
        return feedItemId;
    }

    public String getFeedTitle() {
        return feedTitle;
    }

    public String getEpisodeTitle() {
        return episodeTitle;
    }

    public long getPosition() {
        return position;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public long getCreationDate() {
        return creationDate;
    }

    public long getClipStart() {
        return clipStart;
    }

    public long getClipEnd() {
        return clipEnd;
    }

    @Nullable
    public String getClipFile() {
        return clipFile;
    }

    public void setClipFile(@Nullable String clipFile) {
        this.clipFile = clipFile;
    }

    public boolean hasClip() {
        return clipFile != null;
    }
}
