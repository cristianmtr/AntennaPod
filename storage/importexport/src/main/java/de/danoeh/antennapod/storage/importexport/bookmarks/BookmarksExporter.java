package de.danoeh.antennapod.storage.importexport.bookmarks;

import androidx.annotation.Nullable;
import de.danoeh.antennapod.model.feed.Bookmark;
import org.apache.commons.io.FilenameUtils;
import org.apache.commons.io.IOUtils;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class BookmarksExporter {
    static final String CSV_NAME = "bookmarks.csv";
    static final String CLIP_FOLDER = "clips/";
    private static final int MAX_TITLE_LENGTH = 60;

    private BookmarksExporter() {
    }

    public static void writeZip(List<Bookmark> bookmarks, OutputStream outputStream) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(outputStream);
        zip.putNextEntry(new ZipEntry(CSV_NAME));
        Writer writer = new OutputStreamWriter(zip, StandardCharsets.UTF_8);
        writeCsv(bookmarks, writer);
        writer.flush();
        zip.closeEntry();

        for (int i = 0; i < bookmarks.size(); i++) {
            String clipPath = getClipPath(bookmarks.get(i), i);
            if (clipPath == null) {
                continue;
            }
            zip.putNextEntry(new ZipEntry(clipPath));
            try (InputStream in = new FileInputStream(bookmarks.get(i).getClipFile())) {
                IOUtils.copy(in, zip);
            }
            zip.closeEntry();
        }
        zip.finish();
    }

    static void writeCsv(List<Bookmark> bookmarks, Writer writer) throws IOException {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        writer.write("created,podcast,episode,position,note,transcript,clip\r\n");
        for (int i = 0; i < bookmarks.size(); i++) {
            Bookmark bookmark = bookmarks.get(i);
            String clipPath = getClipPath(bookmark, i);
            writer.write(escapeCsv(dateFormat.format(new Date(bookmark.getCreationDate()))) + ","
                    + escapeCsv(bookmark.getFeedTitle()) + ","
                    + escapeCsv(bookmark.getEpisodeTitle()) + ","
                    + escapeCsv(formatPosition(bookmark.getPosition())) + ","
                    + escapeCsv(bookmark.getNote()) + ","
                    + escapeCsv(bookmark.getTranscript()) + ","
                    + escapeCsv(clipPath) + "\r\n");
        }
    }

    @Nullable
    static String getClipPath(Bookmark bookmark, int index) {
        if (bookmark.getClipFile() == null || !new File(bookmark.getClipFile()).exists()) {
            return null;
        }
        String title = bookmark.getEpisodeTitle() == null ? "" : bookmark.getEpisodeTitle();
        title = title.replaceAll("[^\\p{L}\\p{N} ._-]", "").trim();
        if (title.length() > MAX_TITLE_LENGTH) {
            title = title.substring(0, MAX_TITLE_LENGTH).trim();
        }
        String position = formatPosition(bookmark.getPosition()).replace(':', '-');
        String extension = FilenameUtils.getExtension(bookmark.getClipFile());
        return String.format(Locale.US, "%s%03d %s %s.%s", CLIP_FOLDER, index + 1, title, position, extension);
    }

    static String formatPosition(long positionMs) {
        long seconds = positionMs / 1000;
        return String.format(Locale.US, "%d:%02d:%02d", seconds / 3600, (seconds / 60) % 60, seconds % 60);
    }

    static String escapeCsv(@Nullable String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
