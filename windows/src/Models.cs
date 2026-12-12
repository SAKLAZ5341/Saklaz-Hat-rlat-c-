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

    [JsonIgnore] public bool IsActive => FiredAt != null && !Done && !Deleted;
    [JsonIgnore] public bool IsWaiting => FiredAt == null && !Done && !Deleted;

    public Note Copy() => (Note)MemberwiseClone();

    public string Describe()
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
