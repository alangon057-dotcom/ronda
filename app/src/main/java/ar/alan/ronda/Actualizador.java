package ar.alan.ronda;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Locale;

/**
 * Buscar, bajar y verificar una actualización.
 *
 * Antes de ofrecer instalar nada se comprueba, en este orden:
 * 1. que el SHA-256 del archivo coincida con el que dice el version.txt publicado;
 * 2. que el paquete del APK sea ar.alan.ronda;
 * 3. que su versionCode sea mayor que el instalado;
 * 4. que su firma sea idéntica, byte a byte, a la de la app instalada;
 * y aparte, la firma instalada se compara con el SHA-256 esperado del certificado.
 */
public class Actualizador {

    private static final String[] HOSTS_PERMITIDOS = {
            "github.com",
            "release-assets.githubusercontent.com",
            "objects.githubusercontent.com"};

    private static final int MAX_SALTOS = 5;
    private static final int MAX_VERSION_TXT = 4096;

    /** Lo que dice el version.txt publicado. */
    public static class Info {
        public int codigo;
        public String nombre = "";
        public String url = "";
        public String hash = "";
        public String novedades = "";
    }

    public static int versionInstalada(Context contexto) {
        try {
            PackageInfo p = contexto.getPackageManager().getPackageInfo(contexto.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= 28) {
                return (int) p.getLongVersionCode();
            }
            return p.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    /** Compara la firma de la app instalada con la esperada. */
    public static boolean firmaEsperada(Context contexto) {
        byte[] firma = firmaInstalada(contexto);
        return firma != null && sha256(firma).equalsIgnoreCase(Config.FIRMA_ESPERADA);
    }

    // ---------- consultar ----------

    public static Info consultar() throws Api.Error {
        // Un reintento automático: el primer pedido a GitHub puede tardar más de la cuenta.
        try {
            return consultarUnaVez();
        } catch (Api.Error e) {
            if (e.codigo != null && e.codigo.equals("version.txt 404")) {
                throw e;
            }
            try {
                Thread.sleep(400);
            } catch (Exception ignorada) {
            }
            return consultarUnaVez();
        }
    }

    private static Info consultarUnaVez() throws Api.Error {
        HttpURLConnection conexion = null;
        try {
            // El parámetro t evita que quede cacheada una respuesta vieja del version.txt.
            String url = Config.URL_VERSION + "?t=" + System.currentTimeMillis();
            conexion = abrir(url, 20000, 30000);
            int codigo = conexion.getResponseCode();
            if (codigo == 404) {
                throw new Api.Error("version.txt 404", "Todavía no hay actualizaciones publicadas.");
            }
            if (codigo != 200) {
                throw new Api.Error("version.txt " + codigo, "No pude consultar si hay actualizaciones.");
            }
            String cuerpo = leerTexto(conexion.getInputStream(), MAX_VERSION_TXT);
            return interpretar(cuerpo);
        } catch (Api.Error e) {
            throw e;
        } catch (Exception e) {
            throw new Api.Error("consultar: " + e.getMessage(),
                    "No pude consultar si hay actualizaciones.");
        } finally {
            if (conexion != null) {
                try {
                    conexion.disconnect();
                } catch (Exception ignorada) {
                }
            }
        }
    }

    /** version.txt: 1) versionCode, 2) dirección del APK, 3) versionName, 4) SHA-256, 5) novedades. */
    static Info interpretar(String cuerpo) throws Api.Error {
        Info info = new Info();
        if (cuerpo == null) {
            throw new Api.Error("version.txt vacío", "La actualización publicada está mal armada.");
        }
        String[] lineas = cuerpo.split("\r?\n");
        if (lineas.length < 1 || lineas[0].trim().length() == 0) {
            throw new Api.Error("version.txt sin número", "La actualización publicada está mal armada.");
        }
        try {
            info.codigo = Integer.parseInt(lineas[0].trim());
        } catch (Exception e) {
            throw new Api.Error("version.txt con número inválido", "La actualización publicada está mal armada.");
        }
        if (lineas.length > 1) {
            info.url = lineas[1].trim();
        }
        if (lineas.length > 2) {
            info.nombre = lineas[2].trim();
        }
        if (lineas.length > 3) {
            info.hash = lineas[3].trim();
        }
        if (lineas.length > 4) {
            info.novedades = lineas[4].trim();
        }
        if (info.url.length() == 0) {
            info.url = Config.URL_APK;
        }
        if (!urlPermitida(info.url)) {
            throw new Api.Error("url no permitida: " + info.url,
                    "La actualización publicada apunta a otro lado. No la bajo.");
        }
        return info;
    }

    // ---------- bajar y verificar ----------

    public static File descargar(Context contexto, Info info) throws Api.Error {
        File destino = new File(contexto.getCacheDir(), Config.NOMBRE_APK);
        HttpURLConnection conexion = null;
        InputStream entrada = null;
        FileOutputStream salida = null;
        try {
            conexion = abrir(info.url, 20000, 45000);
            int codigo = conexion.getResponseCode();
            if (codigo != 200) {
                throw new Api.Error("apk " + codigo, "No pude bajar la actualización.");
            }
            long declarado = conexion.getContentLength();
            if (declarado > Config.MAX_APK) {
                throw new Api.Error("apk demasiado grande", "La actualización publicada es demasiado grande.");
            }
            if (destino.exists()) {
                destino.delete();
            }
            entrada = conexion.getInputStream();
            salida = new FileOutputStream(destino);
            byte[] buffer = new byte[8192];
            int leidos;
            long total = 0;
            while ((leidos = entrada.read(buffer)) != -1) {
                total += leidos;
                if (total > Config.MAX_APK) {
                    throw new Api.Error("apk demasiado grande", "La actualización publicada es demasiado grande.");
                }
                salida.write(buffer, 0, leidos);
            }
            salida.flush();
            salida.close();
            salida = null;
        } catch (Api.Error e) {
            borrar(destino);
            throw e;
        } catch (Exception e) {
            borrar(destino);
            throw new Api.Error("descargar: " + e.getMessage(), "No pude bajar la actualización.");
        } finally {
            try {
                if (entrada != null) {
                    entrada.close();
                }
            } catch (Exception ignorada) {
            }
            try {
                if (salida != null) {
                    salida.close();
                }
            } catch (Exception ignorada) {
            }
            if (conexion != null) {
                try {
                    conexion.disconnect();
                } catch (Exception ignorada) {
                }
            }
        }

        if (info.hash != null && info.hash.length() == 64) {
            String calculado = sha256(destino);
            if (!calculado.equalsIgnoreCase(info.hash)) {
                borrar(destino);
                throw new Api.Error("hash distinto: " + calculado,
                        "La actualización que bajé no coincide con la publicada. La borré.");
            }
        }
        String problema = verificarArchivo(contexto, destino);
        if (problema != null) {
            borrar(destino);
            throw new Api.Error("apk rechazado", problema);
        }
        return destino;
    }

    /** Devuelve null si el archivo es de esta app, más nuevo y con la misma firma. */
    private static String verificarArchivo(Context contexto, File apk) {
        try {
            PackageManager pm = contexto.getPackageManager();
            PackageInfo archivo;
            if (Build.VERSION.SDK_INT >= 28) {
                archivo = pm.getPackageArchiveInfo(apk.getAbsolutePath(),
                        PackageManager.GET_SIGNING_CERTIFICATES);
            } else {
                archivo = pm.getPackageArchiveInfo(apk.getAbsolutePath(),
                        PackageManager.GET_SIGNATURES);
            }
            if (archivo == null || archivo.packageName == null) {
                return "La actualización que bajé está rota. La borré.";
            }
            if (!archivo.packageName.equals(contexto.getPackageName())) {
                return "La actualización que bajé no es de esta app. La borré.";
            }
            long codigoArchivo = (Build.VERSION.SDK_INT >= 28)
                    ? archivo.getLongVersionCode() : archivo.versionCode;
            if (codigoArchivo <= versionInstalada(contexto)) {
                return "La actualización publicada no es más nueva que la que tenés.";
            }
            byte[] instalada = firmaInstalada(contexto);
            byte[] delArchivo = firmaDeArchivo(contexto, apk);
            if (instalada == null || delArchivo == null || !Arrays.equals(instalada, delArchivo)) {
                return "La actualización que bajé no está firmada con la misma clave. La borré.";
            }
            return null;
        } catch (Exception e) {
            return "La actualización que bajé está rota. La borré.";
        }
    }

    private static byte[] firmaInstalada(Context contexto) {
        try {
            PackageManager pm = contexto.getPackageManager();
            if (Build.VERSION.SDK_INT >= 28) {
                PackageInfo info = pm.getPackageInfo(contexto.getPackageName(),
                        PackageManager.GET_SIGNING_CERTIFICATES);
                if (info != null && info.signingInfo != null) {
                    Signature[] firmas = info.signingInfo.getApkContentsSigners();
                    if (firmas != null && firmas.length > 0) {
                        return firmas[0].toByteArray();
                    }
                }
            } else {
                PackageInfo info = pm.getPackageInfo(contexto.getPackageName(),
                        PackageManager.GET_SIGNATURES);
                if (info != null && info.signatures != null && info.signatures.length > 0) {
                    return info.signatures[0].toByteArray();
                }
            }
        } catch (Exception ignorada) {
        }
        return null;
    }

    private static byte[] firmaDeArchivo(Context contexto, File apk) {
        try {
            PackageManager pm = contexto.getPackageManager();
            if (Build.VERSION.SDK_INT >= 28) {
                PackageInfo info = pm.getPackageArchiveInfo(apk.getAbsolutePath(),
                        PackageManager.GET_SIGNING_CERTIFICATES);
                if (info != null && info.signingInfo != null) {
                    Signature[] firmas = info.signingInfo.getApkContentsSigners();
                    if (firmas != null && firmas.length > 0) {
                        return firmas[0].toByteArray();
                    }
                }
            } else {
                PackageInfo info = pm.getPackageArchiveInfo(apk.getAbsolutePath(),
                        PackageManager.GET_SIGNATURES);
                if (info != null && info.signatures != null && info.signatures.length > 0) {
                    return info.signatures[0].toByteArray();
                }
            }
        } catch (Exception ignorada) {
        }
        return null;
    }

    // ---------- instalar ----------

    public static void instalar(Context contexto, File apk) {
        Uri uri = Uri.parse("content://" + ApkProvider.AUTORIDAD + "/" + apk.getName());
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        contexto.startActivity(i);
    }

    /** Android 8 en adelante: sin este permiso, el instalador no abre. */
    public static boolean puedeInstalar(Context contexto) {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                return contexto.getPackageManager().canRequestPackageInstalls();
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ---------- red ----------

    private static boolean hostPermitido(String host) {
        if (host == null) {
            return false;
        }
        String h = host.toLowerCase(Locale.US);
        for (int i = 0; i < HOSTS_PERMITIDOS.length; i++) {
            if (h.equals(HOSTS_PERMITIDOS[i])) {
                return true;
            }
        }
        return false;
    }

    public static boolean urlPermitida(String url) {
        try {
            URL u = new URL(url);
            return "https".equalsIgnoreCase(u.getProtocol()) && hostPermitido(u.getHost());
        } catch (Exception e) {
            return false;
        }
    }

    /** Abre la conexión siguiendo las redirecciones a mano, validando cada salto. */
    private static HttpURLConnection abrir(String url, int conectarMs, int leerMs) throws Exception {
        String actual = url;
        for (int salto = 0; salto <= MAX_SALTOS; salto++) {
            URL u = new URL(actual);
            if (!"https".equalsIgnoreCase(u.getProtocol())) {
                throw new Exception("la url no es https");
            }
            if (!hostPermitido(u.getHost())) {
                throw new Exception("dominio no permitido: " + u.getHost());
            }
            HttpURLConnection conexion = (HttpURLConnection) u.openConnection();
            conexion.setConnectTimeout(conectarMs);
            conexion.setReadTimeout(leerMs);
            conexion.setInstanceFollowRedirects(false);
            conexion.setRequestProperty("User-Agent", "Ronda");
            int codigo = conexion.getResponseCode();
            boolean redireccion = codigo == 301 || codigo == 302 || codigo == 303
                    || codigo == 307 || codigo == 308;
            if (!redireccion) {
                return conexion;
            }
            String destino = conexion.getHeaderField("Location");
            conexion.disconnect();
            if (destino == null || destino.length() == 0) {
                throw new Exception("redireccion sin destino");
            }
            actual = new URL(u, destino).toString();
        }
        throw new Exception("demasiadas redirecciones");
    }

    private static String leerTexto(InputStream entrada, int maximo) throws Exception {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int leidos;
        int total = 0;
        try {
            while ((leidos = entrada.read(buffer)) != -1) {
                total += leidos;
                if (total > maximo) {
                    throw new Exception("respuesta demasiado grande");
                }
                salida.write(buffer, 0, leidos);
            }
        } finally {
            try {
                entrada.close();
            } catch (Exception ignorada) {
            }
        }
        return new String(salida.toByteArray(), "UTF-8");
    }

    // ---------- utilidades ----------

    public static String sha256(File archivo) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            java.io.FileInputStream entrada = new java.io.FileInputStream(archivo);
            byte[] buffer = new byte[8192];
            int leidos;
            while ((leidos = entrada.read(buffer)) != -1) {
                md.update(buffer, 0, leidos);
            }
            entrada.close();
            return hex(md.digest());
        } catch (Exception e) {
            return "";
        }
    }

    public static String sha256(byte[] datos) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return hex(md.digest(datos));
        } catch (Exception e) {
            return "";
        }
    }

    private static String hex(byte[] resumen) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < resumen.length; i++) {
            String h = Integer.toHexString(0xff & resumen[i]);
            if (h.length() == 1) {
                sb.append('0');
            }
            sb.append(h);
        }
        return sb.toString();
    }

    public static void borrar(File f) {
        try {
            if (f != null && f.exists()) {
                f.delete();
            }
        } catch (Exception ignorada) {
        }
    }
}
