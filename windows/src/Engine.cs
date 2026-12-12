namespace SaklazHatirlatici;

/// <summary>Hangi notun ne zaman ekrana geleceğine karar verir.</summary>
public static class Engine
{
    public static event Action<List<Note>, string>? Remind;

    private static void Show(List<Note> notes, string title)
    {
        if (notes.Count > 0) Remind?.Invoke(notes, title);
    }

    /// <summary>Bilgisayar açılınca: "Bilgisayarı açınca" notlarını getirir.</summary>
    public static void OnPcStart()
    {
        var now = Clock.Now;
        Store.Update(n => n.Trigger == Triggers.Pc && n.FiredAt == null && !n.Done && !n.Deleted
            ? Fire(n, now) : null);
        var list = Store.All().Where(n => !n.Done && !n.Deleted && (n.Trigger == Triggers.Pc || n.IsActive)).ToList();
        Show(list, "Bilgisayar açıldı, unutma:");
        // Aynı notlar birkaç saniye sonra sabah/akşam hatırlatmasıyla ikinci kez gelmesin.
        var s = Store.Settings;
        var local = DateTime.Now;
        int minutes = local.Hour * 60 + local.Minute;
        var today = local.ToString("yyyy-MM-dd");
        if (minutes >= s.MorningMinutes) s.LastMorning = today;
        if (minutes >= s.EveningMinutes) s.LastEvening = today;
        Store.SaveSettings();
    }

    private static Note Fire(Note n, long now)
    {
        n.FiredAt = now;
        n.UpdatedAt = now;
        return n;
    }

    /// <summary>30 saniyede bir çağrılır: saati gelen notlar ve sabah/akşam hatırlatması.</summary>
    public static bool Tick()
    {
        var now = Clock.Now;
        var due = Store.Update(n => n.Trigger == Triggers.Time && n.FiredAt == null && !n.Done && !n.Deleted
            && n.DueAt != null && n.DueAt <= now ? Fire(n, now) : null);
        if (due.Count > 0) Show(due, "Saati geldi:");

        var s = Store.Settings;
        var local = DateTime.Now;
        var today = local.ToString("yyyy-MM-dd");
        int minutes = local.Hour * 60 + local.Minute;
        bool nag = false;
        if (minutes >= s.MorningMinutes && minutes < s.EveningMinutes && s.LastMorning != today)
        {
            s.LastMorning = today;
            nag = true;
        }
        if (minutes >= s.EveningMinutes && s.LastEvening != today)
        {
            s.LastEvening = today;
            s.LastMorning = today;
            nag = true;
        }
        if (nag)
        {
            Store.SaveSettings();
            var active = Store.All().Where(n => n.IsActive).ToList();
            Show(active, local.Hour < 15 ? "Günaydın, bitmemiş notların:" : "Akşam hatırlatması, bitmemiş notların:");
        }
        return due.Count > 0;
    }

    public static void MarkDone(string id, bool done = true)
    {
        var now = Clock.Now;
        Store.Update(n => n.Id == id && n.Done != done ? Set(n, x => { x.Done = done; x.UpdatedAt = now; }) : null);
    }

    public static void Delete(string id)
    {
        var now = Clock.Now;
        Store.Update(n => n.Id == id ? Set(n, x => { x.Deleted = true; x.UpdatedAt = now; }) : null);
    }

    public static void Save(Note note)
    {
        var now = Clock.Now;
        if (note.Trigger == Triggers.None) note.FiredAt ??= now;
        else if (note.Trigger == Triggers.Time && (note.DueAt ?? 0) > now) note.FiredAt = null;
        note.UpdatedAt = now;
        Store.Put(note);
    }

    private static Note Set(Note n, Action<Note> a)
    {
        a(n);
        return n;
    }
}
