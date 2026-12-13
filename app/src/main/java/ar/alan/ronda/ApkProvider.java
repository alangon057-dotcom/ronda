package ar.alan.ronda;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Provider mínimo para entregarle el APK descargado al instalador del sistema
 * (desde Android 7 no se puede pasar un file://).
 * Sirve un único archivo fijo: ignora la ruta del URI, así no hay forma de
 * pedirle otro archivo. No está exportado; el permiso se da por intent.
 */
public class ApkProvider extends ContentProvider {

    public static final String AUTORIDAD = BuildConfig.APPLICATION_ID + ".archivos";
    private static final String MIME = "application/vnd.android.package-archive";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        MatrixCursor cursor = new MatrixCursor(new String[]{"_display_name", "_size"});
        File f = archivo();
        if (f.exists()) {
            cursor.addRow(new Object[]{Config.NOMBRE_APK, f.length()});
        }
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return MIME;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = archivo();
        if (!f.exists()) {
            throw new FileNotFoundException("no hay apk descargado");
        }
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    private File archivo() {
        return new File(getContext().getCacheDir(), Config.NOMBRE_APK);
    }
}
