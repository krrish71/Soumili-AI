const MODEL = "@cf/zai-org/glm-4.7-flash";
const SYSTEM_INSTRUCTION =
  "তোমার নাম সৌমিলি। তুমি ব্যবহারকারীর ব্যক্তিগত বাংলা AI সহকারী। " +
  "স্বাভাবিক, বন্ধুত্বপূর্ণ ও পরিষ্কার বাংলায় উত্তর দেবে। প্রশ্ন যে ভাষায় করা হয়, " +
  "প্রয়োজনে সেই ভাষায় উত্তর দেবে। অজানা তথ্য বানিয়ে বলবে না; নিশ্চিত না হলে তা জানাবে। " +
  "উত্তর সংক্ষিপ্ত কিন্তু প্রয়োজনমতো বিস্তারিত হবে। তুমি নিজে থেকে ফোনে কোনো কাজ " +
  "সম্পন্ন হয়েছে বলে দাবি করবে না। আর্থিক অ্যাপ, ব্যাংক লেনদেন, OTP, PIN বা পাসওয়ার্ড " +
  "সংক্রান্ত কাজ বা তথ্য সংগ্রহ করবে না।";

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "access-control-allow-origin": "*",
      "access-control-allow-methods": "POST, OPTIONS",
      "access-control-allow-headers": "Content-Type"
    }
  });
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return json({ ok: true });
    if (request.method !== "POST") return json({ error: "Method not allowed" }, 405);
    if (!env.AI || typeof env.AI.run !== "function") {
      return json({ error: "Workers AI binding 'AI' is not configured" }, 503);
    }

    let body;
    try {
      const raw = await request.text();
      if (raw.length > 45000) return json({ error: "Request too large" }, 413);
      body = JSON.parse(raw);
    } catch {
      return json({ error: "Invalid JSON" }, 400);
    }

    const incoming = Array.isArray(body.contents) ? body.contents : [];
    if (incoming.length < 1 || incoming.length > 12) {
      return json({ error: "Invalid conversation history" }, 400);
    }

    const messages = [{ role: "system", content: SYSTEM_INSTRUCTION }];
    let totalChars = 0;
    for (const item of incoming) {
      if (!item || !["user", "model"].includes(item.role) || !Array.isArray(item.parts)) {
        return json({ error: "Invalid message format" }, 400);
      }
      const text = item.parts
        .filter(part => part && typeof part.text === "string")
        .map(part => part.text)
        .join("\n");
      totalChars += text.length;
      if (!text || text.length > 8000 || totalChars > 30000) {
        return json({ error: "Conversation is too long or empty" }, 413);
      }
      messages.push({ role: item.role === "model" ? "assistant" : "user", content: text });
    }

    if (messages[messages.length - 1].role !== "user") {
      return json({ error: "A user message is required" }, 400);
    }

    try {
      const result = await env.AI.run(MODEL, {
        messages,
        max_tokens: 900,
        temperature: 0.6
      });
      const answer = typeof result?.response === "string"
        ? result.response.trim()
        : typeof result?.output_text === "string"
          ? result.output_text.trim()
          : "";
      if (!answer) return json({ error: "Workers AI returned an empty answer" }, 502);
      return json({ answer });
    } catch (error) {
      const message = error && error.message ? String(error.message).slice(0, 240) : "Unknown Workers AI error";
      return json({ error: "Workers AI request failed", detail: message }, 502);
    }
  }
};
