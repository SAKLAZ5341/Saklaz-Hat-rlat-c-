using System.Media;
using System.Runtime.InteropServices;

namespace SaklazHatirlatici;

/// <summary>Sağ alt köşede beliren, notu tamamlayana kadar duran hatırlatma kutusu.</summary>
public class ReminderPopup : Form
{
    private readonly FlowLayoutPanel _rows;
    private readonly Action _openMain;

    protected override bool ShowWithoutActivation => false;

    protected override CreateParams CreateParams
    {
        get
        {
            var cp = base.CreateParams;
            cp.ExStyle |= 0x00000008; // WS_EX_TOPMOST
            return cp;
        }
    }

    public ReminderPopup(string title, List<Note> notes, Action openMain)
    {
        _openMain = openMain;
        Text = "Saklaz Hatırlatıcı";
        Icon = Ui.AppIcon;
        FormBorderStyle = FormBorderStyle.FixedToolWindow;
        StartPosition = FormStartPosition.Manual;
        TopMost = true;
        ShowInTaskbar = true;
        BackColor = Color.White;
        Font = Ui.Base;
        Width = 420;

        var header = new Panel { Dock = DockStyle.Top, Height = 56, BackColor = Ui.Brand };
        var pic = new PictureBox { Image = new Icon(Ui.AppIcon, 40, 40).ToBitmap(), SizeMode = PictureBoxSizeMode.CenterImage, Width = 52, Dock = DockStyle.Left };
        var lbl = new Label { Text = title, ForeColor = Color.White, Font = Ui.Title, Dock = DockStyle.Fill, TextAlign = ContentAlignment.MiddleLeft };
        header.Controls.Add(lbl);
        header.Controls.Add(pic);

        _rows = new FlowLayoutPanel
        {
            Dock = DockStyle.Fill,
            FlowDirection = FlowDirection.TopDown,
            WrapContents = false,
            AutoScroll = true,
            Padding = new Padding(10, 8, 10, 8),
        };
        foreach (var n in notes) _rows.Controls.Add(MakeRow(n));

        var footer = new FlowLayoutPanel { Dock = DockStyle.Bottom, Height = 46, FlowDirection = FlowDirection.RightToLeft, Padding = new Padding(8, 6, 8, 6) };
        var close = Ui.MakeButton("Sonra hatırlat");
        close.Click += (_, _) => Close();
        var open = Ui.MakeButton("Notları aç");
        open.Click += (_, _) => { _openMain(); Close(); };
        footer.Controls.Add(close);
        footer.Controls.Add(open);

        Controls.Add(_rows);
        Controls.Add(footer);
        Controls.Add(header);

        int rowsHeight = Math.Min(notes.Count, 5) * 78 + 20;
        Height = 56 + 46 + rowsHeight + (Height - ClientSize.Height);
        var wa = Screen.PrimaryScreen?.WorkingArea ?? new Rectangle(0, 0, 1280, 720);
        Location = new Point(wa.Right - Width - 12, wa.Bottom - Height - 12);
    }

    private Control MakeRow(Note n)
    {
        var row = new Panel { Width = 380, Height = 70, Margin = new Padding(0, 0, 0, 8), BackColor = Color.FromArgb(240, 248, 247) };
        var text = new Label
        {
            Text = n.Text,
            Font = Ui.Bold,
            ForeColor = Ui.BrandDark,
            Location = new Point(10, 6),
            Size = new Size(250, 40),
            AutoEllipsis = true,
        };
        var meta = new Label
        {
            Text = Triggers.Reason(n.Trigger),
            ForeColor = Color.DimGray,
            Font = new Font("Segoe UI", 8.5f),
            Location = new Point(10, 46),
            AutoSize = true,
        };
        var done = Ui.MakeButton("Tamamlandı", true);
        done.Location = new Point(270, 18);
        done.Click += (_, _) =>
        {
            Engine.MarkDone(n.Id);
            _ = SyncClient.RunAsync();
            _rows.Controls.Remove(row);
            if (_rows.Controls.Count == 0) Close();
        };
        row.Controls.Add(text);
        row.Controls.Add(meta);
        row.Controls.Add(done);
        return row;
    }

    protected override void OnShown(EventArgs e)
    {
        base.OnShown(e);
        try { SystemSounds.Exclamation.Play(); } catch { }
        Flash();
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct FLASHWINFO { public uint cbSize; public IntPtr hwnd; public uint dwFlags; public uint uCount; public uint dwTimeout; }

    [DllImport("user32.dll")]
    private static extern bool FlashWindowEx(ref FLASHWINFO pwfi);

    private void Flash()
    {
        var fi = new FLASHWINFO { cbSize = (uint)Marshal.SizeOf<FLASHWINFO>(), hwnd = Handle, dwFlags = 3 | 12, uCount = 5, dwTimeout = 0 };
        FlashWindowEx(ref fi);
    }
}
