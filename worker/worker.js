// Saklaz Hatırlatıcı – senkron sunucusu (Cloudflare Worker + KV)
// Gerekenler: KV bağlantısı adı NOTES, gizli değişken (secret) SYNC_KEY.
//
// POST /sync   { notes: [Note...] }  -> { notes: [tüm notlar], serverTime }
// GET  /sync                        -> { notes: [tüm notlar], serverTime }
// PUT  /files/<dosyaId>/<parça>     dosyanın bir parçasını (en çok 8 MB) yükler
// GET  /files/<dosyaId>/<parça>     parçayı indirir
// Not: { id, text, trigger, dueAt, firedAt, done, deleted, createdAt, updatedAt,
//        files: [{ id, name, size, mime, chunks }] }
// Çakışmada updatedAt değeri büyük olan kazanır.

const KEY = "notes";
const TOMBSTONE_DAYS = 60;
const MAX_CHUNK = 8 * 1024 * 1024;
const MAX_CHUNKS = 64; // dosya başına en çok 512 MB
const ID_RE = /^[A-Za-z0-9-]{8,64}$/;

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
    files: (Array.isArray(n.files) ? n.files : []).slice(0, 50).map((f) => ({
      id: String(f?.id ?? ""),
      name: String(f?.name ?? "dosya").slice(0, 200),
      size: num(f?.size) ?? 0,
      mime: String(f?.mime ?? "application/octet-stream").slice(0, 100),
      chunks: Math.min(Math.max(num(f?.chunks) ?? 1, 1), MAX_CHUNKS),
    })).filter((f) => ID_RE.test(f.id)),
  };
}

async function deleteFiles(env, note) {
  for (const f of note.files || []) {
    for (let i = 0; i < (f.chunks || 1); i++) await env.NOTES.delete(`f:${f.id}:${i}`);
  }
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === "/") return new Response("Saklaz Hatırlatıcı sunucusu çalışıyor.");
    const auth = request.headers.get("authorization") || "";
    if (!env.SYNC_KEY || auth !== "Bearer " + env.SYNC_KEY) return json({ error: "anahtar yanlış" }, 401);

    const fm = url.pathname.match(/^\/files\/([A-Za-z0-9-]{8,64})\/(\d{1,3})$/);
    if (fm) {
      const index = Number(fm[2]);
      if (index >= MAX_CHUNKS) return json({ error: "parça sınırı" }, 400);
      const key = `f:${fm[1]}:${index}`;
      if (request.method === "PUT") {
        const buf = await request.arrayBuffer();
        if (buf.byteLength > MAX_CHUNK) return json({ error: "parça çok büyük" }, 413);
        await env.NOTES.put(key, buf);
        return json({ ok: true });
      }
      if (request.method === "GET") {
        const buf = await env.NOTES.get(key, "arrayBuffer");
        if (!buf) return json({ error: "yok" }, 404);
        return new Response(buf, { headers: { "content-type": "application/octet-stream" } });
      }
      return json({ error: "desteklenmiyor" }, 405);
    }
    if (url.pathname !== "/sync") return json({ error: "bulunamadı" }, 404);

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
        if (!cur || n.updatedAt > cur.updatedAt) {
          if (cur) {
            // Silinen not ya da nottan çıkarılan dosyaların parçalarını temizle
            const keep = new Set(n.deleted ? [] : n.files.map((f) => f.id));
            await deleteFiles(env, { files: (cur.files || []).filter((f) => !keep.has(f.id)) });
          }
          stored[n.id] = n;
          changed = true;
        }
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
