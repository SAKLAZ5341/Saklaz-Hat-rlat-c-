using System.Text.Json;

namespace SaklazHatirlatici;

/// <summary>Notları ve ayarları %APPDATA%\SaklazHatirlatici altında saklar.</summary>
public static class Store
{
    private static readonly object Lock = new();
    public static readonly string Dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "SaklazHatirlatici");
    private static string NotesFile => Path.Combine(Dir, "notes.json");
    private static string SettingsFile => Path.Combine(Dir, "settings.json");

    private static Dictionary<string, Note>? _notes;
    public static AppSettings Settings { get; private set; } = new();

    public static event Action? Changed;

    public static void Load()
    {
        Directory.CreateDirectory(Dir);
        lock (Lock)
        {
            _notes = new();
            try
            {
                if (File.Exists(NotesFile))
                    foreach (var n in JsonSerializer.Deserialize<List<Note>>(File.ReadAllText(NotesFile), Json.Options) ?? new())
                        _notes[n.Id] = n;
            }
            catch { }
            try
            {
                if (File.Exists(SettingsFile))
                    Settings = JsonSerializer.Deserialize<AppSettings>(File.ReadAllText(SettingsFile), Json.Options) ?? new();
            }
            catch { Settings = new(); }
        }
    }

    private static void SaveNotesLocked()
    {
        var tmp = NotesFile + ".tmp";
        File.WriteAllText(tmp, JsonSerializer.Serialize(_notes!.Values.ToList(), Json.Options));
        File.Move(tmp, NotesFile, true);
    }

    public static void SaveSettings()
    {
        lock (Lock) File.WriteAllText(SettingsFile, JsonSerializer.Serialize(Settings, Json.Options));
    }

    public static List<Note> All()
    {
        lock (Lock) return _notes!.Values.Select(n => n.Copy()).ToList();
    }

    public static List<Note> Visible() => All().Where(n => !n.Deleted).ToList();

    public static Note? Get(string id)
    {
        lock (Lock) return _notes!.TryGetValue(id, out var n) ? n.Copy() : null;
    }

    public static void Put(Note note)
    {
        lock (Lock)
        {
            _notes![note.Id] = note.Copy();
            SaveNotesLocked();
        }
        Changed?.Invoke();
    }

    /// <summary>Notları değiştirir; change null dönerse not aynı kalır.</summary>
    public static List<Note> Update(Func<Note, Note?> change)
    {
        var changed = new List<Note>();
        lock (Lock)
        {
            foreach (var n in _notes!.Values.ToList())
            {
                var c = change(n.Copy());
                if (c == null) continue;
                _notes[c.Id] = c;
                changed.Add(c.Copy());
            }
            if (changed.Count > 0) SaveNotesLocked();
        }
        if (changed.Count > 0) Changed?.Invoke();
        return changed;
    }

    public static int Merge(IEnumerable<Note> remote)
    {
        int count = 0;
        lock (Lock)
        {
            foreach (var r in remote)
            {
                if (!_notes!.TryGetValue(r.Id, out var cur) || r.UpdatedAt > cur.UpdatedAt)
                {
                    _notes[r.Id] = r;
                    count++;
                }
            }
            if (count > 0) SaveNotesLocked();
        }
        if (count > 0) Changed?.Invoke();
        return count;
    }
}
