// Saklaz Hatırlatıcı – senkron sunucusu (Cloudflare Worker + KV)
// Gerekenler: KV bağlantısı adı NOTES, gizli değişken (secret) SYNC_KEY.
//
// POST /sync   { notes: [Note...] }  -> { notes: [tüm notlar], serverTime }
// GET  /sync                        -> { notes: [tüm notlar], serverTime }
// Not: { id, text, trigger, dueAt, firedAt, done, deleted, createdAt, updatedAt }
// Çakışmada updatedAt değeri büyük olan kazanır.

const KEY = "notes";
const TOMBSTONE_DAYS = 60;

function json(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8" },
  });
}

function clean(n) {
  if (!n || typeof n.id !== "string" || n.id.length === 0 || n.id.length > 64) return null;
  const num = (v) => (typeof v === "number" && isFinite(v) ? Math.floor(v) : null);
  const triggers = ["none", "time", "home", "work", "pc"];
  return {
    id: n.id,
    text: String(n.text ?? "").slice(0, 4000),
    trigger: triggers.includes(n.trigger) ? n.trigger : "none",
    dueAt: num(n.dueAt),
    firedAt: num(n.firedAt),
    done: !!n.done,
    deleted: !!n.deleted,
    createdAt: num(n.createdAt) ?? Date.now(),
    updatedAt: num(n.updatedAt) ?? 0,
  };
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === "/") return new Response("Saklaz Hatırlatıcı sunucusu çalışıyor.");
    if (url.pathname !== "/sync") return json({ error: "bulunamadı" }, 404);

    const auth = request.headers.get("authorization") || "";
    if (!env.SYNC_KEY || auth !== "Bearer " + env.SYNC_KEY) return json({ error: "anahtar yanlış" }, 401);

    const stored = (await env.NOTES.get(KEY, "json")) || {};
    let changed = false;

    if (request.method === "POST") {
      let body;
      try { body = await request.json(); } catch { return json({ error: "geçersiz istek" }, 400); }
      const incoming = Array.isArray(body?.notes) ? body.notes.slice(0, 2000) : [];
      for (const raw of incoming) {
        const n = clean(raw);
        if (!n) continue;
        const cur = stored[n.id];
        if (!cur || n.updatedAt > cur.updatedAt) { stored[n.id] = n; changed = true; }
      }
    } else if (request.method !== "GET") {
      return json({ error: "desteklenmiyor" }, 405);
    }

    // Uzun zaman önce silinenleri temizle
    const limit = Date.now() - TOMBSTONE_DAYS * 86400000;
    for (const [id, n] of Object.entries(stored)) {
      if (n.deleted && n.updatedAt < limit) { delete stored[id]; changed = true; }
    }
    if (changed) await env.NOTES.put(KEY, JSON.stringify(stored));
    return json({ notes: Object.values(stored), serverTime: Date.now() });
  },
};
