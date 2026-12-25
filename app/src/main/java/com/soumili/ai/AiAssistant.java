package com.soumili.ai;

import android.content.Context;

/**
 * Soumili's local-only language model facade.
 * No Gemini, OpenAI, API key, or remote inference endpoint is used.
 */
public final class AiAssistant {
    private final Context context;

    public AiAssistant(Context context) {
        this.context = context.getApplicationContext();
        clearLegacyCloudKeys(this.context);
    }

    private void clearLegacyCloudKeys(Context context) {
        // Remove credentials left by older Gemini/OpenAI builds from this device.
        context.getSharedPreferences("soumi_secure_keys", Context.MODE_PRIVATE)
            .edit().clear().apply();
        try {
            java.security.KeyStore store = java.security.KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            if (store.containsAlias("SoumiliApiKeyEncryptionKey")) {
                store.deleteEntry("SoumiliApiKeyEncryptionKey");
            }
        } catch (Exception ignored) { }
    }

    public String ask(String question) throws Exception {
        if (question == null || question.trim().isEmpty()) {
            throw new IllegalArgumentException("প্রশ্ন লিখুন বা বলুন।");
        }
        return LocalLlm.askBlocking(context, question.trim());
    }
}
