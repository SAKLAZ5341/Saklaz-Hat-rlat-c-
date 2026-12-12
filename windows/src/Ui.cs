using System.Drawing;

namespace SaklazHatirlatici;

public static class Ui
{
    public static readonly Color Brand = Color.FromArgb(14, 124, 123);
    public static readonly Color BrandDark = Color.FromArgb(20, 33, 61);
    public static readonly Color Accent = Color.FromArgb(255, 176, 32);
    public static readonly Font Base = new("Segoe UI", 10f);
    public static readonly Font Bold = new("Segoe UI Semibold", 10.5f);
    public static readonly Font Title = new("Segoe UI Semibold", 13f);

    private static Icon? _icon;
    public static Icon AppIcon
    {
        get
        {
            if (_icon != null) return _icon;
            using var s = typeof(Ui).Assembly.GetManifestResourceStream("logo.ico");
            _icon = s != null ? new Icon(s) : SystemIcons.Application;
            return _icon;
        }
    }

    public static Button MakeButton(string text, bool primary = false)
    {
        var b = new Button
        {
            Text = text,
            AutoSize = true,
            Padding = new Padding(10, 4, 10, 4),
            FlatStyle = FlatStyle.Flat,
            Font = Base,
            Cursor = Cursors.Hand,
            BackColor = primary ? Brand : Color.White,
            ForeColor = primary ? Color.White : BrandDark,
        };
        b.FlatAppearance.BorderColor = primary ? Brand : Color.FromArgb(200, 210, 215);
        return b;
    }
}
