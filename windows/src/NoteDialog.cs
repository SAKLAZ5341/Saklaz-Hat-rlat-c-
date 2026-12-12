namespace SaklazHatirlatici;

/// <summary>Not ekleme / düzenleme penceresi.</summary>
public class NoteDialog : Form
{
    private readonly TextBox _text = new() { Multiline = true, Height = 80, Dock = DockStyle.Top, Font = Ui.Base, ScrollBars = ScrollBars.Vertical };
    private readonly ComboBox _trigger = new() { DropDownStyle = ComboBoxStyle.DropDownList, Dock = DockStyle.Top, Font = Ui.Base };
    private readonly DateTimePicker _due = new() { Format = DateTimePickerFormat.Custom, CustomFormat = "dd.MM.yyyy  HH:mm", Dock = DockStyle.Top, Font = Ui.Base };
    private readonly Label _hint = new() { Dock = DockStyle.Top, AutoSize = false, Height = 44, ForeColor = Color.DimGray, Font = new Font("Segoe UI", 9f) };
    private readonly ListBox _files = new() { Dock = DockStyle.Top, Height = 86, Font = Ui.Base, IntegralHeight = false };
    public Note Result { get; private set; }
    private readonly Note? _existing;

    public NoteDialog(Note? existing, IEnumerable<string>? dropped = null)
    {
        _existing = existing;
        Result = existing?.Copy() ?? new Note();
        Text = existing == null ? "Yeni not" : "Notu düzenle";
        Icon = Ui.AppIcon;
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = MinimizeBox = false;
        StartPosition = FormStartPosition.CenterParent;
        ClientSize = new Size(460, 480);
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

        var fileButtons = new FlowLayoutPanel { Dock = DockStyle.Top, Height = 40, FlowDirection = FlowDirection.LeftToRight };
        var addFile = Ui.MakeButton("Dosya ekle");
        var openFile = Ui.MakeButton("Aç");
        var removeFile = Ui.MakeButton("Kaldır");
        addFile.Click += (_, _) => PickFiles();
        openFile.Click += (_, _) => OpenSelected();
        removeFile.Click += (_, _) =>
        {
            if (_files.SelectedIndex < 0) return;
            Result.Files.RemoveAt(_files.SelectedIndex);
            RenderFiles();
        };
        _files.DoubleClick += (_, _) => OpenSelected();
        fileButtons.Controls.Add(addFile);
        fileButtons.Controls.Add(openFile);
        fileButtons.Controls.Add(removeFile);

        AllowDrop = true;
        DragEnter += (_, e) => { if (e.Data?.GetDataPresent(DataFormats.FileDrop) == true) e.Effect = DragDropEffects.Copy; };
        DragDrop += (_, e) => { if (e.Data?.GetData(DataFormats.FileDrop) is string[] paths) AddFiles(paths); };
        _files.AllowDrop = true;
        _files.DragEnter += (_, e) => { if (e.Data?.GetDataPresent(DataFormats.FileDrop) == true) e.Effect = DragDropEffects.Copy; };
        _files.DragDrop += (_, e) => { if (e.Data?.GetData(DataFormats.FileDrop) is string[] paths) AddFiles(paths); };

        // Dock=Top olanlarda en son eklenen en üstte durur.
        Controls.Add(new Label { Text = "Eklediğin dosyalar telefona da geçer. Dosyaları buraya sürükleyip bırakabilirsin.", Dock = DockStyle.Top, Height = 40, ForeColor = Color.DimGray, Font = new Font("Segoe UI", 9f) });
        Controls.Add(fileButtons);
        Controls.Add(_files);
        Controls.Add(new Label { Text = "Dosyalar (resim, video, PDF)", Dock = DockStyle.Top, Height = 30, Font = Ui.Bold, TextAlign = ContentAlignment.BottomLeft });
        Controls.Add(_hint);
        Controls.Add(_due);
        Controls.Add(_trigger);
        Controls.Add(new Label { Text = "Ne zaman hatırlatayım?", Dock = DockStyle.Top, Height = 34, Font = Ui.Bold, TextAlign = ContentAlignment.BottomLeft });
        Controls.Add(_text);
        Controls.Add(new Label { Text = "Not", Dock = DockStyle.Top, Height = 24, Font = Ui.Bold });
        Controls.Add(buttons);
        _trigger.SelectedIndexChanged += (_, _) => UpdateUi();
        UpdateUi();
        RenderFiles();
        if (dropped != null) AddFiles(dropped);
    }

    private void RenderFiles()
    {
        _files.Items.Clear();
        foreach (var f in Result.Files)
            _files.Items.Add($"{f.Name}  ({f.SizeText}){(Attachments.LocalPath(f) == null ? "  · henüz inmedi" : "")}");
    }

    private void PickFiles()
    {
        using var d = new OpenFileDialog
        {
            Multiselect = true,
            Title = "Nota dosya ekle",
            Filter = "Tüm dosyalar|*.*|Resimler|*.jpg;*.jpeg;*.png;*.gif;*.webp;*.heic|Videolar|*.mp4;*.mov;*.mkv;*.webm;*.3gp|PDF|*.pdf",
        };
        if (d.ShowDialog(this) == DialogResult.OK) AddFiles(d.FileNames);
    }

    private void AddFiles(IEnumerable<string> paths)
    {
        var failed = new List<string>();
        UseWaitCursor = true;
        foreach (var p in paths)
        {
            if (Directory.Exists(p)) { failed.Add(Path.GetFileName(p) + " (klasör)"); continue; }
            try
            {
                if (Attachments.Import(p) is FileRef f) Result.Files.Add(f);
                else failed.Add(Path.GetFileName(p) + " (500 MB'tan büyük)");
            }
            catch (Exception e) { failed.Add(Path.GetFileName(p) + " (" + e.Message + ")"); }
        }
        UseWaitCursor = false;
        RenderFiles();
        if (failed.Count > 0) MessageBox.Show(this, "Eklenemedi:\n" + string.Join("\n", failed), "Saklaz Hatırlatıcı");
    }

    private void OpenSelected()
    {
        if (_files.SelectedIndex < 0 || _files.SelectedIndex >= Result.Files.Count) return;
        var f = Result.Files[_files.SelectedIndex];
        if (Attachments.LocalPath(f) is string path) Attachments.Open(path);
        else MessageBox.Show(this, "Bu dosya henüz bilgisayara inmedi. Biraz sonra ya da \"Eşitle\"ye bastıktan sonra tekrar dene.", "Saklaz Hatırlatıcı");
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
        if (text.Length == 0 && Result.Files.Count > 0) text = string.Join(", ", Result.Files.Select(f => f.Name));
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
