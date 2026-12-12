namespace SaklazHatirlatici;

internal static class Program
{
    public const string ShowEventName = "SaklazHatirlatici_Goster";

    [STAThread]
    private static void Main(string[] args)
    {
        using var mutex = new Mutex(true, "SaklazHatirlatici_Tek", out bool first);
        if (!first)
        {
            // Zaten çalışıyor: açık olan pencereyi öne getir.
            try { EventWaitHandle.OpenExisting(ShowEventName).Set(); } catch { }
            return;
        }
        ApplicationConfiguration.Initialize();
        Store.Load();
        bool startedAtLogin = args.Contains("--baslangic");
        Application.Run(new TrayApp(startedAtLogin));
    }
}
