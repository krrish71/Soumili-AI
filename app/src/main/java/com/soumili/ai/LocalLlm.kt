package com.soumili.ai

import android.content.Context
import com.arm.aichat.AiChat
import com.arm.aichat.InferenceEngine
import com.arm.aichat.isModelLoaded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runBlocking

/** Runs Qwen3 locally through the official llama.cpp Android binding. */
object LocalLlm {
    private val lock = Any()
    private var engine: InferenceEngine? = null

    @JvmStatic
    fun askBlocking(context: Context, question: String): String = synchronized(lock) {
        runBlocking(Dispatchers.IO) {
            val model = ModelManager.getModelFile(context.applicationContext)
            if (!model.isFile || model.length() < 100_000_000L) {
                throw IllegalStateException("অফলাইন AI মডেল নেই। AI মডেল বোতাম থেকে আগে প্রায় ১.২ GB মডেল ডাউনলোড করুন।")
            }

            val active = engine ?: AiChat.getInferenceEngine(context.applicationContext).also { engine = it }
            if (!active.state.value.isModelLoaded) {
                active.loadModel(model.absolutePath)
            }
            active.setSystemPrompt(
                "তুমি সৌমিলি, একজন বুদ্ধিমান ও বন্ধুসুলভ বাংলা ব্যক্তিগত সহকারী। " +
                "প্রশ্ন বুঝে সংক্ষিপ্ত, নির্ভুল ও স্বাভাবিক বাংলায় উত্তর দাও; ইংরেজি প্রশ্ন হলে ইংরেজিতে উত্তর দাও। " +
                "অপ্রয়োজনীয় ভূমিকা বা পুনরাবৃত্তি করবে না। তথ্য নিশ্চিত না হলে তা স্পষ্ট করবে, বানিয়ে বলবে না। " +
                "ভয়েস উত্তরে ১-৩টি ছোট বাক্য ব্যবহার করবে। আর্থিক অ্যাপ, লেনদেন, OTP, PIN বা পাসওয়ার্ডে কাজ করবে না. /no_think"
            )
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
