using System.Text.Json;
using System.Text.Json.Serialization;

namespace SaklazHatirlatici;

public static class Triggers
{
    public const string None = "none", Time = "time", Home = "home", Work = "work", Pc = "pc";

    public static readonly (string Code, string Label)[] All =
    {
        (Pc, "Bilgisayarı açınca"),
        (Time, "Belirli bir saatte"),
        (None, "Hemen (sabah-akşam hatırlat)"),
        (Home, "Eve varınca (telefonda)"),
        (Work, "İşe girince (telefonda)"),
    };

    public static string Label(string code) => All.FirstOrDefault(t => t.Code == code).Label ?? "Hemen";

    public static string Reason(string code) => code switch
    {
        Home => "Eve varınca",
        Work => "İşe girince",
        Time => "Saati geldi",
        Pc => "Bilgisayar açıldı",
        _ => "Unutma",
    };
}

public class Note
{
    public string Id { get; set; } = Guid.NewGuid().ToString();
    public string Text { get; set; } = "";
    public string Trigger { get; set; } = Triggers.Pc;
    public long? DueAt { get; set; }
    public long? FiredAt { get; set; }
    public bool Done { get; set; }
    public bool Deleted { get; set; }
    public long CreatedAt { get; set; } = Clock.Now;
    public long UpdatedAt { get; set; } = Clock.Now;
    public List<FileRef> Files { get; set; } = new();

    [JsonIgnore] public bool IsActive => FiredAt != null && !Done && !Deleted;
    [JsonIgnore] public bool IsWaiting => FiredAt == null && !Done && !Deleted;

    public Note Copy()
    {
        var c = (Note)MemberwiseClone();
        c.Files = new List<FileRef>(Files ?? new());
        return c;
    }

    public string Describe()
    {
        var files = Files is { Count: > 0 } ? $" · {Files.Count} dosya" : "";
        return DescribeTrigger() + files;
    }

    private string DescribeTrigger()
    {
        if (Done) return "Tamamlandı";
        var what = Trigger == Triggers.Time && DueAt != null
            ? "Saat: " + Clock.ToLocal(DueAt.Value).ToString("d MMMM ddd HH:mm", Clock.Tr)
            : Triggers.Label(Trigger);
        if (IsActive && Trigger != Triggers.None) return what + " · hatırlatılıyor";
        if (IsWaiting) return what + " · bekliyor";
        return what;
    }
}

/// <summary>Nota eklenmiş dosya. İçeriği sunucuda 8 MB'lık parçalar halinde durur.</summary>
public class FileRef
{
    public const int Chunk = 8 * 1024 * 1024;
    public string Id { get; set; } = "file-" + Guid.NewGuid();
    public string Name { get; set; } = "dosya";
    public long Size { get; set; }
    public string Mime { get; set; } = "application/octet-stream";
    public int Chunks { get; set; } = 1;

    public static int ChunksFor(long size) => (int)Math.Max(1, (size + Chunk - 1) / Chunk);

    public string SizeText => Size >= 1024 * 1024 ? $"{Size / 1048576.0:0.0} MB" : Size >= 1024 ? $"{Size / 1024} KB" : $"{Size} B";
}

public class AppSettings
{
    public string SyncUrl { get; set; } = "";
    public string SyncKey { get; set; } = "";
    public int MorningMinutes { get; set; } = 9 * 60;
    public int EveningMinutes { get; set; } = 20 * 60;
    public string LastMorning { get; set; } = "";
    public string LastEvening { get; set; } = "";
    public long LastSync { get; set; }
    public string LastSyncError { get; set; } = "";
}

public static class Clock
{
    public static readonly System.Globalization.CultureInfo Tr = new("tr-TR");
    public static long Now => DateTimeOffset.UtcNow.ToUnixTimeMilliseconds();
    public static DateTime ToLocal(long ms) => DateTimeOffset.FromUnixTimeMilliseconds(ms).LocalDateTime;
    public static long FromLocal(DateTime local) => new DateTimeOffset(local).ToUnixTimeMilliseconds();
    public static string Hm(int minutes) => $"{minutes / 60:00}:{minutes % 60:00}";
}

public static class Json
{
    public static readonly JsonSerializerOptions Options = new()
    {
        PropertyNamingPolicy = JsonNamingPolicy.CamelCase,
        WriteIndented = true,
    };
}
