using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;

namespace SaklazHatirlatici;

public static class SyncClient
{
    private static readonly HttpClient Http = new() { Timeout = TimeSpan.FromSeconds(20) };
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
}
