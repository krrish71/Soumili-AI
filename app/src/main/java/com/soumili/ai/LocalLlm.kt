package com.soumili.ai

import android.content.Context
import com.arm.aichat.AiChat
import com.arm.aichat.InferenceEngine
import com.arm.aichat.isModelLoaded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** Runs Qwen3 locally through the official llama.cpp Android binding. */
object LocalLlm {
    private val lock = Any()
    private var engine: InferenceEngine? = null

    @JvmStatic
    fun askBlocking(context: Context, question: String): String = synchronized(lock) {
        runBlocking(Dispatchers.IO) {
            val model = ModelManager.getModelFile(context.applicationContext)
            if (!model.isFile || model.length() < 100_000_000L || !model.canRead()) {
                throw IllegalStateException(
                    "ফোনে আগে ডাউনলোড করা Qwen3 মডেলটি পাওয়া যাচ্ছে না বা পড়া যাচ্ছে না। আবার ডাউনলোড কোরো না; ফাইলের অবস্থান পরীক্ষা করতে হবে।"
                )
            }

            val active = engine ?: AiChat.getInferenceEngine(context.applicationContext).also { engine = it }

            // AiChat initializes its native library asynchronously. Never call loadModel
            // while the engine is still Uninitialized/Initializing.
            var readyState = withTimeoutOrNull(60_000L) {
                active.state.first {
                    it is InferenceEngine.State.Initialized ||
                        it is InferenceEngine.State.ModelReady ||
                        it is InferenceEngine.State.Error
                }
            }
            if (readyState == null) {
                throw IllegalStateException(
                    "লোকাল AI ইঞ্জিন ৬০ সেকেন্ডেও চালু হয়নি। মডেলটি আবার ডাউনলোড করার প্রয়োজন নেই।"
                )
            }

            // A previous failed load/generation leaves the engine in Error.
            // Reset that state before retrying; this does not touch the downloaded GGUF file.
            if (readyState is InferenceEngine.State.Error) {
                active.cleanUp()
                readyState = withTimeoutOrNull(10_000L) {
                    active.state.first {
                        it is InferenceEngine.State.Initialized ||
                            it is InferenceEngine.State.Error
                    }
                }
                if (readyState !is InferenceEngine.State.Initialized) {
                    val detail = (readyState as? InferenceEngine.State.Error)?.exception?.message
                    throw IllegalStateException(
                        "লোকাল AI ইঞ্জিন পুনরায় প্রস্তুত হয়নি" +
                            (if (!detail.isNullOrBlank()) ": $detail" else "।")
                    )
                }
            }

            if (!active.state.value.isModelLoaded) {
                active.loadModel(model.absolutePath)
                // The engine accepts the system prompt only once, immediately after loading.
                active.setSystemPrompt(
                    "তুমি সৌমিলি, একজন বুদ্ধিমান ও বন্ধুসুলভ বাংলা ব্যক্তিগত সহকারী। " +
                        "প্রশ্ন বুঝে সংক্ষিপ্ত, নির্ভুল ও স্বাভাবিক বাংলায় উত্তর দাও; ইংরেজি প্রশ্ন হলে ইংরেজিতে উত্তর দাও। " +
                        "অপ্রয়োজনীয় ভূমিকা বা পুনরাবৃত্তি করবে না। তথ্য নিশ্চিত না হলে তা স্পষ্ট করবে, বানিয়ে বলবে না। " +
                        "ভয়েস উত্তরে ১-৩টি ছোট বাক্য ব্যবহার করবে। আর্থিক অ্যাপ, লেনদেন, OTP, PIN বা পাসওয়ার্ডে কাজ করবে না. /no_think"
                )
            }
            val answer = StringBuilder()
            active.sendUserPrompt(question.trim() + " /no_think", 384).collect { token ->
                answer.append(token)
            }
            val result = answer.toString().replace("</think>", "").trim()
            if (result.isEmpty()) throw IllegalStateException("লোকাল LLM কোনো উত্তর তৈরি করেনি। আবার চেষ্টা করুন।")
            result
        }
    }
}
