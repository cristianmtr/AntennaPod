package de.danoeh.antennapod.model.feed;

import androidx.annotation.Nullable;

import java.util.UUID;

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
    @Nullable
    private String transcript;
    @Nullable
    private String karakeepId;
    @Nullable
    private String uid;

    public Bookmark(long id, long feedItemId, String feedTitle, String episodeTitle, long position, String note,
                    long creationDate, long clipStart, long clipEnd, @Nullable String clipFile,
                    @Nullable String transcript, @Nullable String karakeepId) {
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
        this.transcript = transcript;
        this.karakeepId = karakeepId;
    }

    public static Bookmark atPosition(long feedItemId, String feedTitle, String episodeTitle,
                                      long position, long duration, int secondsBefore, int secondsAfter,
                                      String note, long creationDate) {
        long clipStart = Math.max(0, position - secondsBefore * 1000L);
        long clipEnd = position + secondsAfter * 1000L;
        if (duration > 0) {
            clipEnd = Math.min(clipEnd, duration);
        }
        Bookmark bookmark = new Bookmark(0, feedItemId, feedTitle, episodeTitle, position, note,
                creationDate, clipStart, clipEnd, null, null, null);
        bookmark.setUid(UUID.randomUUID().toString());
        return bookmark;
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

    @Nullable
    public String getTranscript() {
        return transcript;
    }

    public void setTranscript(@Nullable String transcript) {
        this.transcript = transcript;
    }

    @Nullable
    public String getKarakeepId() {
        return karakeepId;
    }

    public void setKarakeepId(@Nullable String karakeepId) {
        this.karakeepId = karakeepId;
    }

    @Nullable
    public String getUid() {
        return uid;
    }

    public void setUid(@Nullable String uid) {
        this.uid = uid;
    }
}
