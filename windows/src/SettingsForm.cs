namespace SaklazHatirlatici;

public class SettingsForm : Form
{
    private readonly TextBox _url = new() { Width = 360, Font = Ui.Base };
    private readonly TextBox _key = new() { Width = 360, Font = Ui.Base };
    private readonly DateTimePicker _morning = new() { Format = DateTimePickerFormat.Custom, CustomFormat = "HH:mm", ShowUpDown = true, Width = 90, Font = Ui.Base };
    private readonly DateTimePicker _evening = new() { Format = DateTimePickerFormat.Custom, CustomFormat = "HH:mm", ShowUpDown = true, Width = 90, Font = Ui.Base };
    private readonly CheckBox _auto = new() { Text = "Windows açılınca kendiliğinden başlasın", AutoSize = true, Font = Ui.Base };
    private readonly Label _status = new() { AutoSize = true, MaximumSize = new Size(380, 0), ForeColor = Color.DimGray };

    public SettingsForm()
    {
        Text = "Ayarlar";
        Icon = Ui.AppIcon;
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = MinimizeBox = false;
        StartPosition = FormStartPosition.CenterParent;
        AutoSize = true;
        AutoSizeMode = AutoSizeMode.GrowAndShrink;
        Font = Ui.Base;

        var s = Store.Settings;
        _url.Text = s.SyncUrl;
        _key.Text = s.SyncKey;
        _morning.Value = DateTime.Today.AddMinutes(s.MorningMinutes);
        _evening.Value = DateTime.Today.AddMinutes(s.EveningMinutes);
        _auto.Checked = Autostart.IsOn();
        _status.Text = s.LastSyncError.Length > 0 ? "Son durum: " + s.LastSyncError
            : s.LastSync > 0 ? "Son eşitleme: " + Clock.ToLocal(s.LastSync).ToString("d MMMM HH:mm", Clock.Tr) : "";

        var p = new FlowLayoutPanel { FlowDirection = FlowDirection.TopDown, AutoSize = true, Padding = new Padding(16), WrapContents = false };
        Label H(string t) => new() { Text = t, Font = Ui.Bold, AutoSize = true, Margin = new Padding(0, 10, 0, 2) };
        Label Small(string t) => new() { Text = t, AutoSize = true, MaximumSize = new Size(380, 0), ForeColor = Color.DimGray };

        p.Controls.Add(H("Telefonla senkron"));
        p.Controls.Add(Small("Telefondaki uygulamada da aynı adres ve anahtar yazılı olmalı."));
        p.Controls.Add(new Label { Text = "Sunucu adresi", AutoSize = true });
        p.Controls.Add(_url);
        p.Controls.Add(new Label { Text = "Anahtar", AutoSize = true });
        p.Controls.Add(_key);

        p.Controls.Add(H("Sabah ve akşam hatırlatması"));
        p.Controls.Add(Small("Bitmemiş notlar bu saatlerde yeniden ekrana gelir."));
        var times = new FlowLayoutPanel { AutoSize = true };
        times.Controls.Add(new Label { Text = "Sabah", AutoSize = true, Margin = new Padding(0, 6, 4, 0) });
        times.Controls.Add(_morning);
        times.Controls.Add(new Label { Text = "Akşam", AutoSize = true, Margin = new Padding(16, 6, 4, 0) });
        times.Controls.Add(_evening);
        p.Controls.Add(times);

        p.Controls.Add(H("Başlangıç"));
        p.Controls.Add(_auto);
        p.Controls.Add(_status);

        var buttons = new FlowLayoutPanel { AutoSize = true, FlowDirection = FlowDirection.RightToLeft, Width = 380, Margin = new Padding(0, 14, 0, 0) };
        var save = Ui.MakeButton("Kaydet ve eşitle", true);
        var cancel = Ui.MakeButton("Kapat");
        save.Click += async (_, _) => await SaveAsync();
        cancel.Click += (_, _) => Close();
        buttons.Controls.Add(save);
        buttons.Controls.Add(cancel);
        p.Controls.Add(buttons);
        Controls.Add(p);
    }

    private async Task SaveAsync()
    {
        var s = Store.Settings;
        var url = _url.Text.Trim();
        if (url.Length > 0 && !url.StartsWith("http", StringComparison.OrdinalIgnoreCase)) url = "https://" + url;
        s.SyncUrl = url.TrimEnd('/');
        s.SyncKey = _key.Text.Trim();
        s.MorningMinutes = _morning.Value.Hour * 60 + _morning.Value.Minute;
        s.EveningMinutes = _evening.Value.Hour * 60 + _evening.Value.Minute;
        Store.SaveSettings();
        try { Autostart.Set(_auto.Checked); } catch { }
        _status.Text = "Eşitleniyor...";
        var err = await SyncClient.RunAsync();
        _status.Text = err ?? "Kaydedildi, telefonla bağlantı tamam.";
    }
}
