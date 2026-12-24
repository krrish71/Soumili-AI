const MODEL = "gemini-3.5-flash-lite";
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
    if (!env.GEMINI_API_KEY) return json({ error: "Server AI key is not configured" }, 503);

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

    const contents = [];
    let totalChars = 0;
    for (const item of incoming) {
      if (!item || !["user", "model"].includes(item.role) || !Array.isArray(item.parts)) {
        return json({ error: "Invalid message format" }, 400);
      }
      const parts = [];
      for (const part of item.parts) {
        if (!part || typeof part.text !== "string") continue;
        totalChars += part.text.length;
        if (part.text.length > 8000 || totalChars > 30000) {
          return json({ error: "Conversation is too long" }, 413);
        }
        parts.push({ text: part.text });
      }
      if (parts.length) contents.push({ role: item.role, parts });
    }

    if (!contents.length || contents[contents.length - 1].role !== "user") {
      return json({ error: "A user message is required" }, 400);
    }

    try {
      const upstream = await fetch(
        `https://generativelanguage.googleapis.com/v1beta/models/${MODEL}:generateContent`,
        {
          method: "POST",
          headers: {
            "content-type": "application/json",
            "x-goog-api-key": env.GEMINI_API_KEY
          },
          body: JSON.stringify({
            systemInstruction: { parts: [{ text: SYSTEM_INSTRUCTION }] },
            contents,
            generationConfig: {
              thinkingConfig: { thinkingLevel: "MINIMAL" },
              maxOutputTokens: 900
            }
          })
        }
      );

      const data = await upstream.json().catch(() => ({}));
      if (!upstream.ok) {
        const status = upstream.status === 429 ? 429 : 502;
        return json({
          error: upstream.status === 429
            ? "Gemini quota or rate limit reached"
            : "Gemini service error",
          upstreamStatus: upstream.status
        }, status);
      }

      const answer = (data.candidates?.[0]?.content?.parts || [])
        .map(part => typeof part.text === "string" ? part.text : "")
        .filter(Boolean)
        .join("\n")
        .trim();

      if (!answer) return json({ error: "Gemini returned an empty answer" }, 502);
      return json({ answer });
    } catch {
      return json({ error: "Could not reach Gemini service" }, 502);
    }
  }
};
