package app.psi.reader;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Minimal pure-Android-SDK ContentProvider (no AndroidX dependency) that exposes
 * only the downloaded OTA update APK inside files/updates/ to the package installer.
 */
public final class UpdateFileProvider extends ContentProvider {
    public static final String AUTHORITY = "app.psi.reader.updates";
    public static final String UPDATE_FILE_NAME = "Phi-update.apk";

    @Override
    public boolean onCreate() {
        return true;
    }

    private File resolveUpdateFile(Uri uri) throws FileNotFoundException {
        if (getContext() == null || uri == null) {
            throw new FileNotFoundException("Provider context unavailable");
        }
        String name = uri.getLastPathSegment();
        if (!UPDATE_FILE_NAME.equals(name)) {
            throw new FileNotFoundException("Unsupported update file");
        }
        File dir = new File(getContext().getFilesDir(), "updates");
        File file = new File(dir, UPDATE_FILE_NAME);
        if (!file.isFile()) {
            throw new FileNotFoundException("Update APK not found");
        }
        return file;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode != null && (mode.contains("w") || mode.contains("a") || mode.contains("t"))) {
            throw new SecurityException("Read-only provider");
        }
        File file = resolveUpdateFile(uri);
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        try {
            File file = resolveUpdateFile(uri);
            String[] cols = projection != null ? projection : new String[]{ OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE };
            MatrixCursor cursor = new MatrixCursor(cols, 1);
            MatrixCursor.RowBuilder rb = cursor.newRow();
            for (String col : cols) {
                if (OpenableColumns.DISPLAY_NAME.equals(col)) rb.add(UPDATE_FILE_NAME);
                else if (OpenableColumns.SIZE.equals(col)) rb.add(file.length());
                else rb.add(null);
            }
            return cursor;
        } catch (FileNotFoundException e) {
            return null;
        }
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Read-only provider");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only provider");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only provider");
    }
}
