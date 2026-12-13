package ar.alan.ronda;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.security.Key;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Claves de cifrado, guardadas en el Android Keystore. No se pueden exportar:
 * la app cifra y descifra, pero nunca ve la clave.
 *
 * Formato de lo que devuelve cifrar(): un byte de versión, el IV de 12 bytes
 * y el contenido cifrado.
 */
public class Llave {

    /** Clave de la copia local de mensajes. */
    public static final String MENSAJES = "ronda_mensajes";
    /** Clave de la sesión (token y usuario). */
    public static final String SESION = "ronda_sesion";

    private static final String ALMACEN = "AndroidKeyStore";
    private static final String TRANSFORMACION = "AES/GCM/NoPadding";
    private static final byte VERSION = 1;
    private static final int LARGO_IV = 12;
    private static final int LARGO_ETIQUETA = 16;

    private static SecretKey clave(String alias) throws Exception {
        KeyStore ks = KeyStore.getInstance(ALMACEN);
        ks.load(null);
        if (ks.containsAlias(alias)) {
            Key k = ks.getKey(alias, null);
            if (k instanceof SecretKey) {
                return (SecretKey) k;
            }
        }
        KeyGenerator generador = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ALMACEN);
        generador.init(new KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(false)
                .build());
        return generador.generateKey();
    }

    public static byte[] cifrar(String alias, byte[] plano) throws Exception {
        Cipher cifrador = Cipher.getInstance(TRANSFORMACION);
        cifrador.init(Cipher.ENCRYPT_MODE, clave(alias));
        byte[] iv = cifrador.getIV();
        byte[] cifrado = cifrador.doFinal(plano);
        byte[] salida = new byte[1 + iv.length + cifrado.length];
        salida[0] = VERSION;
        System.arraycopy(iv, 0, salida, 1, iv.length);
        System.arraycopy(cifrado, 0, salida, 1 + iv.length, cifrado.length);
        return salida;
    }

    public static String descifrar(String alias, byte[] datos) throws Exception {
        if (datos == null || datos.length < 1 + LARGO_IV + LARGO_ETIQUETA) {
            throw new Exception("archivo demasiado corto");
        }
        if (datos[0] != VERSION) {
            throw new Exception("versión desconocida");
        }
        byte[] iv = new byte[LARGO_IV];
        System.arraycopy(datos, 1, iv, 0, LARGO_IV);
        Cipher cifrador = Cipher.getInstance(TRANSFORMACION);
        cifrador.init(Cipher.DECRYPT_MODE, clave(alias), new GCMParameterSpec(128, iv));
        byte[] plano = cifrador.doFinal(datos, 1 + LARGO_IV, datos.length - 1 - LARGO_IV);
        return new String(plano, "UTF-8");
    }
}
