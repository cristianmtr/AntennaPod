package de.danoeh.antennapod.storage.importexport;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.text.format.Formatter;
import android.util.Log;
import de.danoeh.antennapod.storage.database.PodDBAdapter;
import de.danoeh.antennapod.storage.importexport.bookmarks.BookmarkClipCreator;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.io.input.CloseShieldInputStream;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class DatabaseExporter {
    private static final String TAG = "DatabaseExporter";
    private static final String TEMP_DB_NAME = PodDBAdapter.DATABASE_NAME + "_tmp";
    private static final String TEMP_ZIP_NAME = PodDBAdapter.DATABASE_NAME + "_zip_tmp";
    static final String ZIP_CLIP_FOLDER = "bookmarks/";

    public static void exportToDocument(Uri uri, Context context) throws IOException {
        ParcelFileDescriptor pfd = context.getContentResolver().openFileDescriptor(uri, "wt");
        int bytesCopied = -1;
        int resultingFileSize = 0;
        try (FileOutputStream fileOutputStream = new FileOutputStream(pfd.getFileDescriptor())) {
            bytesCopied = exportToStream(fileOutputStream, context);
        } catch (IOException e) {
            Log.e(TAG, Log.getStackTraceString(e));
            throw e;
        } finally {
            resultingFileSize = (int) pfd.getStatSize();
            IOUtils.closeQuietly(pfd);
        }
        if (resultingFileSize != bytesCopied) {
            throw new IOException(String.format(
                    "Unable to write entire database. Expected to write %s, but wrote %s.",
                    Formatter.formatShortFileSize(context, bytesCopied),
                    Formatter.formatShortFileSize(context, resultingFileSize)));
        }
    }

    public static void exportWithBookmarkClipsToDocument(Uri uri, Context context) throws IOException {
        File tempExport = context.getDatabasePath(TEMP_ZIP_NAME);
        try {
            try (FileOutputStream out = new FileOutputStream(tempExport)) {
                exportToStream(out, context);
            }
            try (OutputStream out = context.getContentResolver().openOutputStream(uri, "wt")) {
                writeBackupZip(tempExport, UserPreferences.getDataFolder(BookmarkClipCreator.CLIP_FOLDER), out);
            }
        } finally {
            boolean deleted = tempExport.delete();
            Log.d(TAG, "Deleted temp export file: " + deleted);
        }
    }

    static void writeBackupZip(File database, File clipFolder, OutputStream outputStream) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(outputStream);
        addToZip(zip, PodDBAdapter.DATABASE_NAME, database);
        File[] clips = clipFolder != null ? clipFolder.listFiles() : null;
        if (clips != null) {
            for (File clip : clips) {
                if (clip.isFile()) {
                    addToZip(zip, ZIP_CLIP_FOLDER + clip.getName(), clip);
                }
            }
        }
        zip.finish();
    }

    private static void addToZip(ZipOutputStream zip, String name, File file) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        try (InputStream in = new FileInputStream(file)) {
            IOUtils.copy(in, zip);
        }
        zip.closeEntry();
    }

    static boolean isZip(File file) throws IOException {
        byte[] header = new byte[4];
        try (InputStream in = new FileInputStream(file)) {
            return in.read(header) == 4 && header[0] == 'P' && header[1] == 'K' && header[2] == 3 && header[3] == 4;
        }
    }

    static void extractBackupZip(File zipFile, File databaseOut, File clipFolder) throws IOException {
        boolean hasDatabase = false;
        try (ZipInputStream zip = new ZipInputStream(new FileInputStream(zipFile))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                if (PodDBAdapter.DATABASE_NAME.equals(entry.getName())) {
                    FileUtils.copyInputStreamToFile(new CloseShieldInputStream(zip), databaseOut);
                    hasDatabase = true;
                } else if (entry.getName().startsWith(ZIP_CLIP_FOLDER) && clipFolder != null) {
                    String name = new File(entry.getName()).getName();
                    if (!name.isEmpty()) {
                        FileUtils.copyInputStreamToFile(new CloseShieldInputStream(zip), new File(clipFolder, name));
                    }
                }
            }
        }
        if (!hasDatabase) {
            throw new IOException("The backup file does not contain " + PodDBAdapter.DATABASE_NAME);
        }
    }

    static void relinkBookmarkClips(SQLiteDatabase db, File clipFolder) {
        try (Cursor table = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?",
                new String[] {PodDBAdapter.TABLE_NAME_BOOKMARKS})) {
            if (table.getCount() == 0) {
                return;
            }
        }
        try (Cursor cursor = db.query(PodDBAdapter.TABLE_NAME_BOOKMARKS,
                new String[] {PodDBAdapter.KEY_ID, PodDBAdapter.KEY_CLIP_FILE},
                PodDBAdapter.KEY_CLIP_FILE + " IS NOT NULL", null, null, null, null)) {
            while (cursor.moveToNext()) {
                File clip = clipFolder != null ? new File(clipFolder, new File(cursor.getString(1)).getName()) : null;
                ContentValues values = new ContentValues();
                if (clip != null && clip.exists()) {
                    values.put(PodDBAdapter.KEY_CLIP_FILE, clip.getAbsolutePath());
                } else {
                    values.putNull(PodDBAdapter.KEY_CLIP_FILE);
                }
                db.update(PodDBAdapter.TABLE_NAME_BOOKMARKS, values, PodDBAdapter.KEY_ID + "=?",
                        new String[] {String.valueOf(cursor.getLong(0))});
            }
        }
    }

    public static int exportToStream(FileOutputStream outFileStream, Context context) throws IOException {
        File currentDB = context.getDatabasePath(PodDBAdapter.DATABASE_NAME);
        if (!currentDB.exists()) {
            throw new IOException("Cannot access current database");
        }
        File tempDB = context.getDatabasePath(TEMP_DB_NAME);
        try {
            PodDBAdapter adapter = PodDBAdapter.getInstance();
            adapter.open();
            adapter.walCheckpoint();
            adapter.close();
            FileUtils.copyFile(currentDB, tempDB);
            try (SQLiteDatabase tempDbHandle = SQLiteDatabase.openDatabase(
                    tempDB.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY)) {
                if (tempDbHandle.getVersion() != PodDBAdapter.VERSION) {
                    throw new IOException("Database version mismatch. Expected: " + PodDBAdapter.VERSION
                            + ", found: " + tempDbHandle.getVersion());
                }
            }
            try (InputStream src = new FileInputStream(tempDB)) {
                return IOUtils.copy(src, outFileStream);
            }
        } catch (IOException | SQLiteException e) {
            Log.e(TAG, Log.getStackTraceString(e));
            throw e;
        } finally {
            boolean deleted = tempDB.delete();
            Log.d(TAG, "Deleted temp database file: " + deleted);
        }
    }

    public static void importBackup(Uri inputUri, Context context) throws IOException {
        InputStream inputStream = null;
        try {
            File tempDB = context.getDatabasePath(TEMP_DB_NAME);
            inputStream = context.getContentResolver().openInputStream(inputUri);
            FileUtils.copyInputStreamToFile(inputStream, tempDB);
            File clipFolder = UserPreferences.getDataFolder(BookmarkClipCreator.CLIP_FOLDER);
            if (isZip(tempDB)) {
                File tempZip = context.getDatabasePath(TEMP_ZIP_NAME);
                FileUtils.deleteQuietly(tempZip);
                FileUtils.moveFile(tempDB, tempZip);
                try {
                    extractBackupZip(tempZip, tempDB, clipFolder);
                } finally {
                    FileUtils.deleteQuietly(tempZip);
                }
            }

            SQLiteDatabase db = SQLiteDatabase.openDatabase(tempDB.getAbsolutePath(),
                    null, SQLiteDatabase.OPEN_READWRITE);
            if (db.getVersion() > PodDBAdapter.VERSION) {
                db.close();
                throw new IOException(context.getString(R.string.import_no_downgrade));
            }
            relinkBookmarkClips(db, clipFolder);
            db.close();

            File currentDB = context.getDatabasePath(PodDBAdapter.DATABASE_NAME);
            if (!currentDB.delete()) {
                throw new IOException("Unable to delete old database");
            }
            for (String suffix : new String[]{"-wal", "-shm", "-journal"}) {
                File sidecarFile = new File(currentDB.getAbsolutePath() + suffix);
                boolean success = sidecarFile.delete();
                Log.d(TAG, "Deleting sidecar file: " + sidecarFile.getAbsolutePath() + ", success: " + success);
            }
            FileUtils.moveFile(tempDB, currentDB);
        } catch (IOException | SQLiteException e) {
            Log.e(TAG, Log.getStackTraceString(e));
            throw e;
        } finally {
            IOUtils.closeQuietly(inputStream);
        }
    }
}
