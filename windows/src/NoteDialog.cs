namespace SaklazHatirlatici;

/// <summary>Not ekleme / düzenleme penceresi.</summary>
public class NoteDialog : Form
{
    private readonly TextBox _text = new() { Multiline = true, Height = 80, Dock = DockStyle.Top, Font = Ui.Base, ScrollBars = ScrollBars.Vertical };
    private readonly ComboBox _trigger = new() { DropDownStyle = ComboBoxStyle.DropDownList, Dock = DockStyle.Top, Font = Ui.Base };
    private readonly DateTimePicker _due = new() { Format = DateTimePickerFormat.Custom, CustomFormat = "dd.MM.yyyy  HH:mm", Dock = DockStyle.Top, Font = Ui.Base };
    private readonly Label _hint = new() { Dock = DockStyle.Top, AutoSize = false, Height = 44, ForeColor = Color.DimGray, Font = new Font("Segoe UI", 9f) };
    public Note Result { get; private set; }
    private readonly Note? _existing;

    public NoteDialog(Note? existing)
    {
        _existing = existing;
        Result = existing?.Copy() ?? new Note();
        Text = existing == null ? "Yeni not" : "Notu düzenle";
        Icon = Ui.AppIcon;
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = MinimizeBox = false;
        StartPosition = FormStartPosition.CenterParent;
        ClientSize = new Size(440, 330);
        Font = Ui.Base;
        Padding = new Padding(16);

        foreach (var t in Triggers.All) _trigger.Items.Add(t.Label);
        var idx = Array.FindIndex(Triggers.All, t => t.Code == (existing?.Trigger ?? Triggers.Pc));
        _trigger.SelectedIndex = Math.Max(0, idx);
        _due.Value = existing?.DueAt != null ? Clock.ToLocal(existing.DueAt.Value) : DateTime.Now.AddHours(1);
        _text.Text = existing?.Text ?? "";

        var buttons = new FlowLayoutPanel { Dock = DockStyle.Bottom, FlowDirection = FlowDirection.RightToLeft, Height = 44 };
        var ok = Ui.MakeButton("Kaydet", true);
        var cancel = Ui.MakeButton("Vazgeç");
        ok.Click += (_, _) => Accept();
        cancel.Click += (_, _) => DialogResult = DialogResult.Cancel;
        buttons.Controls.Add(ok);
        buttons.Controls.Add(cancel);
        AcceptButton = null;
        CancelButton = cancel;

        // Dock=Top olanlarda en son eklenen en üstte durur.
        Controls.Add(_hint);
        Controls.Add(_due);
        Controls.Add(_trigger);
        Controls.Add(new Label { Text = "Ne zaman hatırlatayım?", Dock = DockStyle.Top, Height = 34, Font = Ui.Bold, TextAlign = ContentAlignment.BottomLeft });
        Controls.Add(_text);
        Controls.Add(new Label { Text = "Not", Dock = DockStyle.Top, Height = 24, Font = Ui.Bold });
        Controls.Add(buttons);
        _trigger.SelectedIndexChanged += (_, _) => UpdateUi();
        UpdateUi();
    }

    private string SelectedCode => Triggers.All[Math.Max(0, _trigger.SelectedIndex)].Code;

    private void UpdateUi()
    {
        var code = SelectedCode;
        _due.Visible = code == Triggers.Time;
        _hint.Text = code switch
        {
            Triggers.Pc => "Bilgisayarı açtığında ekrana gelir.",
            Triggers.Time => "O saatte bilgisayarda bildirim çıkar, telefon da titrer.",
            Triggers.Home => "Eve vardığında telefonun titrer.",
            Triggers.Work => "İşe girdiğinde telefonun titrer.",
            _ => "Hemen etkin olur.",
        } + " Tamamlandı demezsen sabah ve akşam yeniden gelir.";
    }

    private void Accept()
    {
        var text = _text.Text.Trim();
        if (text.Length == 0)
        {
            MessageBox.Show(this, "Not boş olamaz.", "Saklaz Hatırlatıcı");
            return;
        }
        var code = SelectedCode;
        long? due = code == Triggers.Time ? Clock.FromLocal(_due.Value) : null;
        bool triggerChanged = _existing != null && (_existing.Trigger != code || _existing.DueAt != due);
        Result.Text = text;
        Result.Trigger = code;
        Result.DueAt = due;
        if (_existing == null || triggerChanged)
        {
            Result.FiredAt = null;
            Result.Done = false;
        }
        DialogResult = DialogResult.OK;
    }
}
