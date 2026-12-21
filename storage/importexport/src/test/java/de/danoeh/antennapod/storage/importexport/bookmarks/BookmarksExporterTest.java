package de.danoeh.antennapod.storage.importexport.bookmarks;

import de.danoeh.antennapod.model.feed.Bookmark;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class BookmarksExporterTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void testFormatPosition() {
        assertEquals("0:00:05", BookmarksExporter.formatPosition(5_999));
        assertEquals("1:02:03", BookmarksExporter.formatPosition(3_723_000));
    }

    @Test
    public void testEscapeCsv() {
        assertEquals("", BookmarksExporter.escapeCsv(null));
        assertEquals("plain", BookmarksExporter.escapeCsv("plain"));
        assertEquals("\"a, b\"", BookmarksExporter.escapeCsv("a, b"));
        assertEquals("\"say \"\"hi\"\"\"", BookmarksExporter.escapeCsv("say \"hi\""));
        assertEquals("\"two\nlines\"", BookmarksExporter.escapeCsv("two\nlines"));
    }

    @Test
    public void testClipPath() throws Exception {
        File clip = folder.newFile("bookmark_3.m4a");
        Bookmark bookmark = Bookmark.atPosition(1, "Podcast", "Ep. 41: Who? What/Why!", 754_000, 0, 30, 30, "", 1);
        bookmark.setClipFile(clip.getAbsolutePath());
        assertEquals("clips/002 Ep. 41 Who WhatWhy 0-12-34.m4a", BookmarksExporter.getClipPath(bookmark, 1));
    }

    @Test
    public void testClipPathWithoutClipFile() {
        Bookmark bookmark = Bookmark.atPosition(1, "Podcast", "Episode", 1_000, 0, 30, 30, "", 1);
        assertNull(BookmarksExporter.getClipPath(bookmark, 0));
        bookmark.setClipFile("/does/not/exist.mp3");
        assertNull(BookmarksExporter.getClipPath(bookmark, 0));
    }

    @Test
    public void testWriteCsv() throws Exception {
        Bookmark bookmark = Bookmark.atPosition(1, "Podcast, the", "Episode", 61_000, 0, 30, 30, "good part", 0);
        StringWriter writer = new StringWriter();
        BookmarksExporter.writeCsv(Collections.singletonList(bookmark), writer);
        String[] lines = writer.toString().split("\r\n");
        assertEquals("created,podcast,episode,position,note,transcript,clip", lines[0]);
        assertTrue(lines[1].endsWith(",\"Podcast, the\",Episode,0:01:01,good part,,"));
    }

    @Test
    public void testWriteZip() throws Exception {
        File clip = folder.newFile("bookmark_1.mp3");
        try (FileOutputStream out = new FileOutputStream(clip)) {
            out.write(new byte[] {1, 2, 3});
        }
        Bookmark withClip = Bookmark.atPosition(1, "Podcast", "Episode", 1_000, 0, 30, 30, "a", 2);
        withClip.setClipFile(clip.getAbsolutePath());
        Bookmark withoutClip = Bookmark.atPosition(2, "Podcast", "Other", 1_000, 0, 30, 30, "b", 1);

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        BookmarksExporter.writeZip(Arrays.asList(withClip, withoutClip), output);

        List<String> names = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(output.toByteArray()))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                names.add(entry.getName());
            }
        }
        assertEquals(Arrays.asList("bookmarks.csv", "clips/001 Episode 0-00-01.mp3"), names);
    }

    @Test
    public void testClipExtensions() {
        assertEquals("mp3", AudioClipExtractor.getExtension("audio/mpeg"));
        assertEquals("m4a", AudioClipExtractor.getExtension("audio/mp4a-latm"));
        assertEquals("webm", AudioClipExtractor.getExtension("audio/opus"));
        assertEquals("webm", AudioClipExtractor.getExtension("audio/vorbis"));
        assertNull(AudioClipExtractor.getExtension("audio/flac"));
        assertNull(AudioClipExtractor.getExtension(null));
    }
}
