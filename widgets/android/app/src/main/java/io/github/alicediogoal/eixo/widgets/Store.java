package io.github.alicediogoal.eixo.widgets;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

/** Guarda o acesso (cifrado com chave do Android Keystore) e a última cópia dos dados. */
final class Store {
    interface Box { byte[] seal(byte[] plain) throws Exception; byte[] open(byte[] sealed) throws Exception; }
    static Box box = new KeystoreBox();

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("eixo", Context.MODE_PRIVATE); }
    private static File file(Context c) { return new File(c.getFilesDir(), "dados.json"); }

    static synchronized JSONObject auth(Context c) {
        String s = prefs(c).getString("auth", null);
        if (s == null) return null;
        try { return new JSONObject(new String(box.open(Base64.decode(s, Base64.NO_WRAP)), StandardCharsets.UTF_8)); }
        catch (Exception e) { return null; }
    }
    static synchronized void saveAuth(Context c, JSONObject a) throws Exception {
        String s = Base64.encodeToString(box.seal(a.toString().getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
        prefs(c).edit().putString("auth", s).commit();
    }
    static synchronized void clear(Context c) {
        prefs(c).edit().clear().commit();
        file(c).delete();
    }
    static synchronized JSONObject data(Context c) {
        try { return new JSONObject(new String(Files.readAllBytes(file(c).toPath()), StandardCharsets.UTF_8)); }
        catch (Exception e) { return null; }
    }
    static synchronized void saveData(Context c, JSONObject d) throws Exception {
        File tmp = new File(c.getFilesDir(), "dados.tmp");
        Files.write(tmp.toPath(), d.toString().getBytes(StandardCharsets.UTF_8));
        Files.move(tmp.toPath(), file(c).toPath(), StandardCopyOption.REPLACE_EXISTING);
        prefs(c).edit().putLong("sync", System.currentTimeMillis()).apply();
    }
    static long lastSync(Context c) { return prefs(c).getLong("sync", 0); }

    private static final class KeystoreBox implements Box {
        private static final String ALIAS = "eixo_auth";
        private static SecretKey key() throws Exception {
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            if (ks.getKey(ALIAS, null) instanceof SecretKey) return (SecretKey) ks.getKey(ALIAS, null);
            KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            return g.generateKey();
        }
        @Override public byte[] seal(byte[] plain) throws Exception {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = c.getIV(), body = c.doFinal(plain), out = new byte[iv.length + body.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(body, 0, out, iv.length, body.length);
            return out;
        }
        @Override public byte[] open(byte[] s) throws Exception {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, s, 0, 12));
            return c.doFinal(s, 12, s.length - 12);
        }
    }
}
