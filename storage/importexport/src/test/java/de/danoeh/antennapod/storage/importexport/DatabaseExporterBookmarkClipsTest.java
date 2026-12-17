package de.danoeh.antennapod.storage.importexport;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.apache.commons.io.FileUtils;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class DatabaseExporterBookmarkClipsTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void testZipRoundTrip() throws Exception {
        File database = writeFile(folder.newFile("Antennapod.db"), "database");
        File clipFolder = folder.newFolder("clips");
        writeFile(new File(clipFolder, "bookmark_1.mp3"), "clip one");
        writeFile(new File(clipFolder, "bookmark_2.m4a"), "clip two");

        File zip = folder.newFile("backup.zip");
        try (FileOutputStream out = new FileOutputStream(zip)) {
            DatabaseExporter.writeBackupZip(database, clipFolder, out);
        }
        assertTrue(DatabaseExporter.isZip(zip));

        File restoredDatabase = new File(folder.getRoot(), "restored.db");
        File restoredClips = folder.newFolder("restored");
        DatabaseExporter.extractBackupZip(zip, restoredDatabase, restoredClips);

        assertEquals("database", FileUtils.readFileToString(restoredDatabase, StandardCharsets.UTF_8));
        assertEquals("clip one", FileUtils.readFileToString(
                new File(restoredClips, "bookmark_1.mp3"), StandardCharsets.UTF_8));
        assertEquals("clip two", FileUtils.readFileToString(
                new File(restoredClips, "bookmark_2.m4a"), StandardCharsets.UTF_8));
    }

    @Test
    public void testPlainDatabaseIsNotZip() throws Exception {
        assertFalse(DatabaseExporter.isZip(writeFile(folder.newFile("plain.db"), "SQLite format 3")));
    }

    @Test(expected = IOException.class)
    public void testZipWithoutDatabase() throws Exception {
        File zip = folder.newFile("empty.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("bookmarks/bookmark_1.mp3"));
            out.closeEntry();
        }
        DatabaseExporter.extractBackupZip(zip, new File(folder.getRoot(), "out.db"), folder.newFolder("clips"));
    }

    @Test
    public void testClipEntryCannotLeaveClipFolder() throws Exception {
        File zip = folder.newFile("evil.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("Antennapod.db"));
            out.write(new byte[] {1});
            out.closeEntry();
            out.putNextEntry(new ZipEntry("bookmarks/../../evil.mp3"));
            out.write(new byte[] {2});
            out.closeEntry();
        }
        File clipFolder = folder.newFolder("a", "clips");
        DatabaseExporter.extractBackupZip(zip, new File(folder.getRoot(), "out.db"), clipFolder);
        assertTrue(new File(clipFolder, "evil.mp3").exists());
        assertFalse(new File(folder.getRoot(), "evil.mp3").exists());
    }

    @Test
    public void testRelinkBookmarkClips() throws Exception {
        File clipFolder = folder.newFolder("clips");
        File existingClip = writeFile(new File(clipFolder, "bookmark_1.mp3"), "clip");
        SQLiteDatabase db = SQLiteDatabase.create(null);
        db.execSQL("CREATE TABLE Bookmarks (id INTEGER PRIMARY KEY, clip_file TEXT)");
        db.execSQL("INSERT INTO Bookmarks VALUES (1, '/old/phone/bookmarks/bookmark_1.mp3')");
        db.execSQL("INSERT INTO Bookmarks VALUES (2, '/old/phone/bookmarks/bookmark_2.mp3')");
        db.execSQL("INSERT INTO Bookmarks VALUES (3, NULL)");

        DatabaseExporter.relinkBookmarkClips(db, clipFolder);

        try (Cursor cursor = db.rawQuery("SELECT clip_file FROM Bookmarks ORDER BY id", null)) {
            String[] clips = new String[3];
            for (int i = 0; cursor.moveToNext(); i++) {
                clips[i] = cursor.isNull(0) ? null : cursor.getString(0);
            }
            assertArrayEquals(new String[] {existingClip.getAbsolutePath(), null, null}, clips);
        }
        db.close();
    }

    @Test
    public void testRelinkWithoutBookmarksTable() {
        SQLiteDatabase db = SQLiteDatabase.create(null);
        DatabaseExporter.relinkBookmarkClips(db, folder.getRoot());
        try (Cursor cursor = db.rawQuery("SELECT name FROM sqlite_master WHERE name='Bookmarks'", null)) {
            assertNull(cursor.moveToNext() ? cursor.getString(0) : null);
        }
        db.close();
    }

    private static File writeFile(File file, String content) throws IOException {
        FileUtils.writeStringToFile(file, content, StandardCharsets.UTF_8);
        return file;
    }
}
