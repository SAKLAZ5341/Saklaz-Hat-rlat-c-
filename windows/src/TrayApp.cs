namespace SaklazHatirlatici;

/// <summary>Görev çubuğunun sağındaki simge; arka planda çalışan ana döngü.</summary>
public class TrayApp : ApplicationContext
{
    private readonly NotifyIcon _tray;
    private readonly System.Windows.Forms.Timer _tick = new() { Interval = 30_000 };
    private readonly System.Windows.Forms.Timer _syncTimer = new() { Interval = 120_000 };
    private readonly Control _ui = new();
    private readonly EventWaitHandle _showEvent;
    private MainForm? _main;
    private ReminderPopup? _popup;

    public TrayApp(bool startedAtLogin)
    {
        _ui.CreateControl();
        _ = _ui.Handle;

        var menu = new ContextMenuStrip();
        menu.Items.Add("Notları aç", null, (_, _) => ShowMain());
        menu.Items.Add("Yeni not", null, (_, _) => { ShowMain(); _main?.AddNote(); });
        menu.Items.Add("Şimdi eşitle", null, async (_, _) => await SyncClient.RunAsync());
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add("Çıkış", null, (_, _) => Exit());

        _tray = new NotifyIcon
        {
            Icon = Ui.AppIcon,
            Text = "Saklaz Hatırlatıcı",
            Visible = true,
            ContextMenuStrip = menu,
        };
        _tray.MouseClick += (_, e) => { if (e.Button == MouseButtons.Left) ShowMain(); };
        _tray.BalloonTipClicked += (_, _) => ShowMain();

        Engine.Remind += (notes, title) => _ui.BeginInvoke(new Action(() => ShowReminder(notes, title)));

        // İkinci kez açılınca pencereyi göster
        _showEvent = new EventWaitHandle(false, EventResetMode.AutoReset, Program.ShowEventName);
        new Thread(() =>
        {
            while (true)
            {
                _showEvent.WaitOne();
                _ui.BeginInvoke(new Action(ShowMain));
            }
        }) { IsBackground = true }.Start();

        // İlk kurulumda Windows açılışına ekle
        try
        {
            var marker = Path.Combine(Store.Dir, "autostart.set");
            if (!File.Exists(marker))
            {
                Autostart.Set(true);
                File.WriteAllText(marker, "1");
            }
        }
        catch { }

        _tick.Tick += (_, _) => Engine.Tick();
        _syncTimer.Tick += async (_, _) => await SyncClient.RunAsync();
        _tick.Start();
        _syncTimer.Start();

        _ = StartupAsync(startedAtLogin);
    }

    private async Task StartupAsync(bool startedAtLogin)
    {
        // Önce telefondan gelen notları al, sonra "bilgisayarı açınca" notlarını göster.
        if (startedAtLogin) await Task.Delay(15_000);
        await SyncClient.RunAsync();
        Engine.OnPcStart();
        Engine.Tick();
        await SyncClient.RunAsync();
        if (!startedAtLogin) ShowMain();
    }

    private void ShowReminder(List<Note> notes, string title)
    {
        try { _popup?.Close(); } catch { }
        _popup = new ReminderPopup(title, notes, ShowMain);
        _popup.FormClosed += (_, _) => _popup = null;
        _popup.Show();
        _tray.ShowBalloonTip(8000, "Saklaz Hatırlatıcı", notes.Count == 1 ? notes[0].Text : $"{notes.Count} not seni bekliyor", ToolTipIcon.Info);
        _ = SyncClient.RunAsync();
    }

    private void ShowMain()
    {
        if (_main == null || _main.IsDisposed)
        {
            _main = new MainForm();
            _main.FormClosed += (_, _) => _main = null;
            _main.Show();
        }
        else
        {
            if (_main.WindowState == FormWindowState.Minimized) _main.WindowState = FormWindowState.Normal;
            _main.Show();
        }
        _main.Activate();
        _main.BringToFront();
    }

    private void Exit()
    {
        _tray.Visible = false;
        _tray.Dispose();
        Application.Exit();
    }
}
