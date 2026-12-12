using Microsoft.Win32;

namespace SaklazHatirlatici;

/// <summary>Windows açılınca uygulamanın kendiliğinden başlaması.</summary>
public static class Autostart
{
    private const string RunKey = @"Software\Microsoft\Windows\CurrentVersion\Run";
    private const string Name = "SaklazHatirlatici";

    public static bool IsOn()
    {
        using var k = Registry.CurrentUser.OpenSubKey(RunKey);
        return k?.GetValue(Name) is string;
    }

    public static void Set(bool on)
    {
        using var k = Registry.CurrentUser.CreateSubKey(RunKey);
        if (on) k.SetValue(Name, $"\"{Environment.ProcessPath}\" --baslangic");
        else k.DeleteValue(Name, false);
    }
}
