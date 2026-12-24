package com.soumili.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Encrypts per-device API keys with an Android Keystore AES-GCM key. */
public final class ApiKeyStore {
    private static final String PREFS = "soumi_secure_keys";
    private static final String ALIAS = "SoumiliApiKeyEncryptionKey";
    private static final String ACTIVE = "active_provider";
    private final SharedPreferences prefs;

    public ApiKeyStore(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public synchronized void saveKey(String provider, String value) throws Exception {
        if (!"gemini".equals(provider) && !"openai".equals(provider)) throw new Exception("অজানা AI সেবা।");
        String key = value == null ? "" : value.trim();
        if (key.isEmpty()) throw new Exception("API Key লিখুন।");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getSecretKey());
        byte[] encrypted = cipher.doFinal(key.getBytes(StandardCharsets.UTF_8));
        byte[] iv = cipher.getIV();
        byte[] packed = new byte[iv.length + encrypted.length];
        System.arraycopy(iv, 0, packed, 0, iv.length);
        System.arraycopy(encrypted, 0, packed, iv.length, encrypted.length);
        if (!prefs.edit().putString(provider, Base64.encodeToString(packed, Base64.NO_WRAP)).commit()) {
            throw new Exception("Key সংরক্ষণ করা যায়নি।");
        }
    }

    public synchronized String getKey(String provider) throws Exception {
        String packedText = prefs.getString(provider, null);
        if (packedText == null || packedText.isEmpty()) return "";
        byte[] packed = Base64.decode(packedText, Base64.NO_WRAP);
        if (packed.length <= 12) throw new Exception("সংরক্ষিত Key পড়া যাচ্ছে না। আবার Key দিন।");
        byte[] iv = new byte[12];
        byte[] encrypted = new byte[packed.length - 12];
        System.arraycopy(packed, 0, iv, 0, 12);
        System.arraycopy(packed, 12, encrypted, 0, encrypted.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    }

    public synchronized void deleteKey(String provider) {
        prefs.edit().remove(provider).apply();
        if (provider.equals(getActiveProvider())) prefs.edit().putString(ACTIVE, "gemini").apply();
    }

    public String getActiveProvider() {
        return prefs.getString(ACTIVE, "gemini");
    }

    public void setActiveProvider(String provider) {
        if ("gemini".equals(provider) || "openai".equals(provider)) {
            prefs.edit().putString(ACTIVE, provider).apply();
        }
    }

    public boolean hasKey(String provider) {
        return prefs.contains(provider);
    }

    private SecretKey getSecretKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        java.security.Key existing = keyStore.getKey(ALIAS, null);
        if (existing instanceof SecretKey) return (SecretKey) existing;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build());
        return generator.generateKey();
    }
}