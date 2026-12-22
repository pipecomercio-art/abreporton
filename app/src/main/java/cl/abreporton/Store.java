package cl.abreporton;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Guarda la configuración por widget. El secreto va cifrado con una llave del Android Keystore. */
final class Store {
    private static final String ALIAS = "gate";
    private Store() {}

    private static SharedPreferences prefs(Context c, int id) {
        return c.getSharedPreferences("gate_" + id, Context.MODE_PRIVATE);
    }

    static void save(Context c, int id, GateConfig g) throws GeneralSecurityException, java.io.IOException {
        prefs(c, id).edit().putString("type", g.type.name()).putString("name", g.name)
                .putString("address", g.address).putString("device", g.deviceId).putString("user", g.user)
                .putString("secret", g.secret.isEmpty() ? "" : encrypt(g.secret)).apply();
    }

    /** null si el widget no está configurado o si la llave ya no puede descifrar el secreto. */
    static GateConfig load(Context c, int id) {
        SharedPreferences p = prefs(c, id);
        String type = p.getString("type", null);
        if (type == null) return null;
        try {
            String s = p.getString("secret", "");
            return new GateConfig(GateConfig.Type.valueOf(type), p.getString("name", ""), p.getString("address", ""),
                    p.getString("device", ""), p.getString("user", ""), s.isEmpty() ? "" : decrypt(s));
        } catch (GeneralSecurityException | java.io.IOException | IllegalArgumentException e) {
            return null;
        }
    }

    static void delete(Context c, int id) { c.deleteSharedPreferences("gate_" + id); }

    private static SecretKey key() throws GeneralSecurityException, java.io.IOException {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        SecretKey k = (SecretKey) ks.getKey(ALIAS, null);
        if (k != null) return k;
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }

    private static String encrypt(String s) throws GeneralSecurityException, java.io.IOException {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key());
        byte[] iv = c.getIV(), ct = c.doFinal(s.getBytes(StandardCharsets.UTF_8));
        byte[] all = Arrays.copyOf(iv, iv.length + ct.length);
        System.arraycopy(ct, 0, all, iv.length, ct.length);
        return Base64.encodeToString(all, Base64.NO_WRAP);
    }

    private static String decrypt(String s) throws GeneralSecurityException, java.io.IOException {
        byte[] all = Base64.decode(s, Base64.NO_WRAP);
        if (all.length < 28) throw new GeneralSecurityException("dato corrupto");
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, all, 0, 12));
        return new String(c.doFinal(all, 12, all.length - 12), StandardCharsets.UTF_8);
    }
}
