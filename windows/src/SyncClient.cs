using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;

namespace SaklazHatirlatici;

public static class SyncClient
{
    private static readonly HttpClient Http = new() { Timeout = TimeSpan.FromSeconds(20) };
    private static readonly HttpClient FileHttp = new() { Timeout = TimeSpan.FromMinutes(10) };
    private static readonly SemaphoreSlim Gate = new(1, 1);

    private class Payload { public List<Note> Notes { get; set; } = new(); }

    /// <summary>Hata yoksa null döner.</summary>
    public static async Task<string?> RunAsync()
    {
        var s = Store.Settings;
        if (string.IsNullOrWhiteSpace(s.SyncUrl) || string.IsNullOrWhiteSpace(s.SyncKey)) return "Senkron ayarı yapılmadı";
        if (!await Gate.WaitAsync(0)) return null;
        try
        {
            var upErr = await UploadPendingAsync(s);
            if (upErr != null)
            {
                s.LastSyncError = upErr;
                Store.SaveSettings();
                return upErr;
            }
            var body = JsonSerializer.Serialize(new Payload { Notes = Store.All() }, Json.Options);
            using var req = new HttpRequestMessage(HttpMethod.Post, s.SyncUrl.TrimEnd('/') + "/sync")
            {
                Content = new StringContent(body, Encoding.UTF8, "application/json"),
            };
            req.Headers.Authorization = new AuthenticationHeaderValue("Bearer", s.SyncKey);
            using var res = await Http.SendAsync(req);
            string? err = null;
            if ((int)res.StatusCode == 401) err = "Senkron anahtarı yanlış";
            else if (!res.IsSuccessStatusCode) err = $"Sunucu hatası ({(int)res.StatusCode})";
            else
            {
                var text = await res.Content.ReadAsStringAsync();
                var p = JsonSerializer.Deserialize<Payload>(text, Json.Options);
                if (p != null) Store.Merge(p.Notes);
                s.LastSync = Clock.Now;
                err = await DownloadMissingAsync(s);
            }
            s.LastSyncError = err ?? "";
            Store.SaveSettings();
            return err;
        }
        catch (Exception e)
        {
            s.LastSyncError = "Bağlantı kurulamadı: " + e.Message;
            Store.SaveSettings();
            return s.LastSyncError;
        }
        finally
        {
            Gate.Release();
        }
    }

    private static HttpRequestMessage Request(AppSettings s, HttpMethod m, string path)
    {
        var req = new HttpRequestMessage(m, s.SyncUrl.TrimEnd('/') + path);
        req.Headers.Authorization = new AuthenticationHeaderValue("Bearer", s.SyncKey);
        return req;
    }

    /// <summary>Bu bilgisayarda eklenip henüz gönderilmemiş dosyaları parça parça yükler.</summary>
    private static async Task<string?> UploadPendingAsync(AppSettings s)
    {
        var pending = Attachments.Pending();
        if (pending.Count == 0) return null;
        var refs = Store.All().Where(n => !n.Deleted).SelectMany(n => n.Files ?? new()).GroupBy(f => f.Id).ToDictionary(g => g.Key, g => g.First());
        foreach (var id in pending)
        {
            if (!refs.TryGetValue(id, out var f) || Attachments.LocalPath(f) is not string path)
            {
                Attachments.SetPending(id, false);
                continue;
            }
            await using var fs = File.OpenRead(path);
            var buf = new byte[FileRef.Chunk];
            for (int i = 0; i < f.Chunks; i++)
            {
                int len = 0, r;
                while (len < buf.Length && (r = await fs.ReadAsync(buf.AsMemory(len, buf.Length - len))) > 0) len += r;
                using var req = Request(s, HttpMethod.Put, $"/files/{f.Id}/{i}");
                req.Content = new ByteArrayContent(buf, 0, len);
                req.Content.Headers.ContentType = new MediaTypeHeaderValue("application/octet-stream");
                using var res = await FileHttp.SendAsync(req);
                if ((int)res.StatusCode == 401) return "Senkron anahtarı yanlış";
                if (!res.IsSuccessStatusCode) return $"Dosya yüklenemedi: {f.Name} ({(int)res.StatusCode})";
            }
            Attachments.SetPending(id, false);
        }
        return null;
    }

    /// <summary>Telefondan gelen ve bu bilgisayarda olmayan dosyaları Belgeler\Saklaz Hatırlatıcı klasörüne indirir.</summary>
    private static async Task<string?> DownloadMissingAsync(AppSettings s)
    {
        var missing = Store.All().Where(n => !n.Deleted).SelectMany(n => n.Files ?? new())
            .Where(f => Attachments.LocalPath(f) == null).GroupBy(f => f.Id).Select(g => g.First()).ToList();
        foreach (var f in missing)
        {
            var target = Attachments.FreePath(f.Name);
            var tmp = target + ".indiriliyor";
            try
            {
                bool notYet = false;
                await using (var outFs = File.Create(tmp))
                {
                    for (int i = 0; i < f.Chunks; i++)
                    {
                        using var req = Request(s, HttpMethod.Get, $"/files/{f.Id}/{i}");
                        using var res = await FileHttp.SendAsync(req, HttpCompletionOption.ResponseHeadersRead);
                        if ((int)res.StatusCode == 404) { notYet = true; break; }
                        if (!res.IsSuccessStatusCode) throw new Exception($"sunucu hatası ({(int)res.StatusCode})");
                        await using var inS = await res.Content.ReadAsStreamAsync();
                        await inS.CopyToAsync(outFs);
                    }
                }
                if (notYet) { File.Delete(tmp); continue; } // telefon henüz yüklemedi, sonra tekrar denenir
                File.Move(tmp, target);
                Attachments.SetPath(f.Id, target);
            }
            catch (Exception e)
            {
                try { File.Delete(tmp); } catch { }
                return $"Dosya indirilemedi: {f.Name} ({e.Message})";
            }
        }
        return null;
    }
}
