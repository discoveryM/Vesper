/**
 * Vesper AI Gateway — Cloudflare Worker
 *
 * Required Worker settings:
 *   Secrets: GEMINI_API_KEY, GROQ_API_KEY, OPENROUTER_API_KEY
 *   Variable: FIREBASE_PROJECT_ID (Firebase project ID, not display name)
 *
 * POST /v1/chat
 * Authorization: Bearer <Firebase ID token>
 * JSON: { provider: "gemini" | "groq" | "openrouter",
 *         model: string, systemPrompt?: string, prompt: string }
 *
 * This gateway authenticates Firebase users before using server-side provider keys.
 * It deliberately does not trust client-supplied API keys or user IDs.
 */

const FIREBASE_JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

let jwksCache = null;
let jwksFetchedAt = 0;
const JWKS_CACHE_MS = 60 * 60 * 1000;

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "access-control-allow-origin": "*",
      "access-control-allow-methods": "POST, OPTIONS",
      "access-control-allow-headers": "authorization, content-type",
    },
  });
}

function base64UrlToBytes(value) {
  const normalized = value.replace(/-/g, "+").replace(/_/g, "/");
  const padded = normalized + "=".repeat((4 - (normalized.length % 4)) % 4);
  const binary = atob(padded);
  return Uint8Array.from(binary, (c) => c.charCodeAt(0));
}

function decodeJwtPart(value) {
  return JSON.parse(new TextDecoder().decode(base64UrlToBytes(value)));
}

async function getJwks() {
  if (jwksCache && Date.now() - jwksFetchedAt < JWKS_CACHE_MS) {
    return jwksCache;
  }
  const response = await fetch(FIREBASE_JWKS_URL, {
    headers: { accept: "application/json" },
  });
  if (!response.ok) throw new Error("Unable to load Firebase signing keys");
  jwksCache = await response.json();
  jwksFetchedAt = Date.now();
  return jwksCache;
}

async function verifyFirebaseIdToken(token, projectId) {
  const parts = token.split(".");
  if (parts.length !== 3) throw new Error("Invalid bearer token");

  const header = decodeJwtPart(parts[0]);
  const claims = decodeJwtPart(parts[1]);

  if (header.alg !== "RS256" || !header.kid) {
    throw new Error("Unsupported token signature");
  }

  const now = Math.floor(Date.now() / 1000);
  if (
    claims.iss !== `https://securetoken.google.com/${projectId}` ||
    claims.aud !== projectId ||
    typeof claims.sub !== "string" ||
    claims.sub.length === 0 ||
    claims.sub.length > 128 ||
    !Number.isFinite(claims.exp) ||
    claims.exp <= now ||
    !Number.isFinite(claims.iat) ||
    claims.iat > now + 60
  ) {
    throw new Error("Invalid or expired Firebase token");
  }

  const jwks = await getJwks();
  const jwk = jwks.keys?.find((key) => key.kid === header.kid);
  if (!jwk) {
    jwksCache = null;
    const refreshed = await getJwks();
    const retryKey = refreshed.keys?.find((key) => key.kid === header.kid);
    if (!retryKey) throw new Error("Unknown Firebase signing key");
    return verifySignature(parts, retryKey, claims);
  }

  await verifySignature(parts, jwk, claims);
  return { uid: claims.sub, claims };
}

async function verifySignature(parts, jwk, claims) {
  const publicKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"],
  );
  const signed = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
  const signature = base64UrlToBytes(parts[2]);
  const valid = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    publicKey,
    signature,
    signed,
  );
  if (!valid) throw new Error("Invalid Firebase token signature");
}

async function readJson(request) {
  const length = Number(request.headers.get("content-length") || "0");
  if (length > 64 * 1024) throw new Error("Request body too large");
  const body = await request.json();
  if (!body || typeof body !== "object" || Array.isArray(body)) {
    throw new Error("Invalid JSON body");
  }
  return body;
}

function extractOpenAiText(data) {
  return data?.choices?.[0]?.message?.content ?? "";
}

function extractGeminiText(data) {
  return (data?.candidates?.[0]?.content?.parts ?? [])
    .map((part) => part.text ?? "")
    .join("");
}

async function callGemini(env, model, systemPrompt, prompt) {
  if (!env.GEMINI_API_KEY) throw new Error("Gemini provider is not configured");
  const modelId = model || "gemini-3.5-flash-lite";
  const url =
    `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(modelId)}:generateContent`;
  const response = await fetch(url, {
    method: "POST",
    headers: {
      "content-type": "application/json",
      "x-goog-api-key": env.GEMINI_API_KEY,
    },
    body: JSON.stringify({
      systemInstruction: systemPrompt
        ? { parts: [{ text: systemPrompt }] }
        : undefined,
      contents: [{ role: "user", parts: [{ text: prompt }] }],
      generationConfig: { temperature: 0.7 },
    }),
  });
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    return { ok: false, status: response.status, message: "Gemini request failed" };
  }
  return { ok: true, text: extractGeminiText(data), model: modelId };
}

async function callOpenAiCompatible(env, provider, model, systemPrompt, prompt) {
  const isGroq = provider === "groq";
  const apiKey = isGroq ? env.GROQ_API_KEY : env.OPENROUTER_API_KEY;
  if (!apiKey) throw new Error(`${provider} provider is not configured`);

  const endpoint = isGroq
    ? "https://api.groq.com/openai/v1/chat/completions"
    : "https://openrouter.ai/api/v1/chat/completions";
  const modelId = model || (isGroq ? "llama-3.3-70b-versatile" : "openai/gpt-4o-mini");
  const messages = [];
  if (systemPrompt) messages.push({ role: "system", content: systemPrompt });
  messages.push({ role: "user", content: prompt });

  const response = await fetch(endpoint, {
    method: "POST",
    headers: {
      authorization: `Bearer ${apiKey}`,
      "content-type": "application/json",
      ...(isGroq ? {} : { "http-referer": "https://vesper.app", "x-title": "Vesper" }),
    },
    body: JSON.stringify({ model: modelId, messages, temperature: 0.7 }),
  });
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    return { ok: false, status: response.status, message: `${provider} request failed` };
  }
  return { ok: true, text: extractOpenAiText(data), model: modelId };
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return json({ ok: true });
    const url = new URL(request.url);

    if (request.method === "GET" && url.pathname === "/health") {
      return json({ ok: true, service: "vesper-ai-gateway" });
    }
    if (request.method !== "POST" || url.pathname !== "/v1/chat") {
      return json({ error: "Not found" }, 404);
    }

    if (!env.FIREBASE_PROJECT_ID) {
      return json({ error: "Backend is not configured: FIREBASE_PROJECT_ID is missing" }, 503);
    }

    const authorization = request.headers.get("authorization") || "";
    const match = authorization.match(/^Bearer\s+(.+)$/i);
    if (!match) return json({ error: "Sign-in required" }, 401);

    let user;
    try {
      user = await verifyFirebaseIdToken(match[1], env.FIREBASE_PROJECT_ID);
    } catch {
      return json({ error: "Invalid or expired sign-in. Please sign in again." }, 401);
    }

    let body;
    try {
      body = await readJson(request);
    } catch (error) {
      return json({ error: error.message || "Invalid request" }, 400);
    }

    const provider = String(body.provider || "").toLowerCase();
    const model = typeof body.model === "string" ? body.model.slice(0, 120) : "";
    const systemPrompt =
      typeof body.systemPrompt === "string" ? body.systemPrompt.slice(0, 12000) : "";
    const prompt = typeof body.prompt === "string" ? body.prompt.trim() : "";

    if (!["gemini", "groq", "openrouter"].includes(provider)) {
      return json({ error: "Unsupported provider" }, 400);
    }
    if (!prompt || prompt.length > 24000) {
      return json({ error: "Prompt must contain 1–24000 characters" }, 400);
    }

    try {
      const result = provider === "gemini"
        ? await callGemini(env, model, systemPrompt, prompt)
        : await callOpenAiCompatible(env, provider, model, systemPrompt, prompt);

      if (!result.ok) {
        return json({ error: result.message, provider, upstreamStatus: result.status }, 502);
      }
      return json({
        ok: true,
        provider,
        model: result.model,
        text: result.text,
        userId: user.uid,
      });
    } catch {
      return json({ error: "AI provider is temporarily unavailable" }, 502);
    }
  },
};
