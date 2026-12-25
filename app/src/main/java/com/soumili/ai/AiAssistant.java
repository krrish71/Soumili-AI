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
    }

    public String ask(String question) throws Exception {
        if (question == null || question.trim().isEmpty()) {
            throw new IllegalArgumentException("প্রশ্ন লিখুন বা বলুন।");
        }
        return LocalLlm.askBlocking(context, question.trim());
    }
}
