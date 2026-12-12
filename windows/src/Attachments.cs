using System.Diagnostics;
using System.Text.Json;

namespace SaklazHatirlatici;

/// <summary>
/// Notlara eklenen dosyalar. Bilgisayardaki kopyalar Belgeler\Saklaz Hatırlatıcı klasöründe durur.
/// Hangi dosyanın nerede olduğu ve hangilerinin henüz yüklenmediği %APPDATA% içinde tutulur.
/// </summary>
public static class Attachments
{
    public const long MaxSize = 500L * 1024 * 1024;
    public static readonly string Folder = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments), "Saklaz Hatırlatıcı");
    private static string IndexFile => Path.Combine(Store.Dir, "files.json");
    private static readonly object Lock = new();

    private class Index
    {
        public Dictionary<string, string> Paths { get; set; } = new();
        public HashSet<string> Pending { get; set; } = new();
    }

    private static Index? _index;

    private static Index Load()
    {
        if (_index != null) return _index;
        try { _index = File.Exists(IndexFile) ? JsonSerializer.Deserialize<Index>(File.ReadAllText(IndexFile), Json.Options) : null; }
        catch { _index = null; }
        return _index ??= new Index();
    }

    private static void Save()
    {
        Directory.CreateDirectory(Store.Dir);
        File.WriteAllText(IndexFile, JsonSerializer.Serialize(Load(), Json.Options));
    }

    public static List<string> Pending() { lock (Lock) return Load().Pending.ToList(); }

    public static void SetPending(string id, bool pending)
    {
        lock (Lock)
        {
            if (pending) Load().Pending.Add(id); else Load().Pending.Remove(id);
            Save();
        }
    }

    /// <summary>Dosya bilgisayarda varsa yolunu, yoksa null döner.</summary>
    public static string? LocalPath(FileRef f)
    {
        lock (Lock)
        {
            if (!Load().Paths.TryGetValue(f.Id, out var p)) return null;
            try { return File.Exists(p) && new FileInfo(p).Length == f.Size ? p : null; }
            catch { return null; }
        }
    }

    public static void SetPath(string id, string path)
    {
        lock (Lock) { Load().Paths[id] = path; Save(); }
    }

    /// <summary>Klasörde aynı adda dosya varsa "ad (2).uzantı" gibi boş bir ad bulur.</summary>
    public static string FreePath(string name)
    {
        Directory.CreateDirectory(Folder);
        foreach (var c in Path.GetInvalidFileNameChars()) name = name.Replace(c, '_');
        if (string.IsNullOrWhiteSpace(name)) name = "dosya";
        var path = Path.Combine(Folder, name);
        var stem = Path.GetFileNameWithoutExtension(name);
        var ext = Path.GetExtension(name);
        for (int i = 2; File.Exists(path); i++) path = Path.Combine(Folder, $"{stem} ({i}){ext}");
        return path;
    }

    /// <summary>Seçilen dosyayı klasöre kopyalar ve yüklenmek üzere sıraya koyar.</summary>
    public static FileRef? Import(string source)
    {
        var info = new FileInfo(source);
        if (!info.Exists || info.Length > MaxSize) return null;
        var full = Path.GetFullPath(source);
        var target = full.StartsWith(Path.GetFullPath(Folder) + Path.DirectorySeparatorChar, StringComparison.OrdinalIgnoreCase)
            ? full
            : FreePath(info.Name);
        if (target != full) File.Copy(full, target);
        var f = new FileRef
        {
            Name = info.Name,
            Size = info.Length,
            Mime = MimeOf(info.Extension),
            Chunks = FileRef.ChunksFor(info.Length),
        };
        SetPath(f.Id, target);
        SetPending(f.Id, true);
        return f;
    }

    public static void Open(string path)
    {
        try { Process.Start(new ProcessStartInfo(path) { UseShellExecute = true }); }
        catch (Exception e) { MessageBox.Show("Dosya açılamadı: " + e.Message, "Saklaz Hatırlatıcı"); }
    }

    public static void OpenFolder()
    {
        Directory.CreateDirectory(Folder);
        Open(Folder);
    }

    public static string MimeOf(string ext) => ext.ToLowerInvariant() switch
    {
        ".jpg" or ".jpeg" => "image/jpeg",
        ".png" => "image/png",
        ".gif" => "image/gif",
        ".webp" => "image/webp",
        ".heic" => "image/heic",
        ".mp4" => "video/mp4",
        ".mov" => "video/quicktime",
        ".3gp" => "video/3gpp",
        ".mkv" => "video/x-matroska",
        ".webm" => "video/webm",
        ".pdf" => "application/pdf",
        ".txt" => "text/plain",
        ".doc" => "application/msword",
        ".docx" => "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        ".xls" => "application/vnd.ms-excel",
        ".xlsx" => "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        ".mp3" => "audio/mpeg",
        ".m4a" => "audio/mp4",
        ".zip" => "application/zip",
        _ => "application/octet-stream",
    };
}
