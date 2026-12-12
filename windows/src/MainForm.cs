namespace SaklazHatirlatici;

/// <summary>Notların listesi.</summary>
public class MainForm : Form
{
    private readonly ListView _list = new()
    {
        Dock = DockStyle.Fill,
        View = View.Details,
        CheckBoxes = true,
        FullRowSelect = true,
        HeaderStyle = ColumnHeaderStyle.Nonclickable,
        Font = Ui.Base,
        BorderStyle = BorderStyle.None,
    };
    private readonly Label _status = new() { Dock = DockStyle.Bottom, Height = 26, ForeColor = Color.DimGray, Padding = new Padding(10, 4, 0, 0) };
    private bool _filling;

    public MainForm()
    {
        Text = "Saklaz Hatırlatıcı";
        Icon = Ui.AppIcon;
        Size = new Size(760, 520);
        MinimumSize = new Size(560, 360);
        StartPosition = FormStartPosition.CenterScreen;
        Font = Ui.Base;
        BackColor = Color.White;

        var top = new Panel { Dock = DockStyle.Top, Height = 62, BackColor = Ui.Brand, Padding = new Padding(12, 10, 12, 10) };
        var title = new Label { Text = "Saklaz Hatırlatıcı", ForeColor = Color.White, Font = Ui.Title, AutoSize = true, Location = new Point(14, 18) };
        var buttons = new FlowLayoutPanel { Dock = DockStyle.Right, FlowDirection = FlowDirection.RightToLeft, AutoSize = true, BackColor = Ui.Brand };
        var add = Ui.MakeButton("+ Not ekle");
        add.BackColor = Ui.Accent;
        add.ForeColor = Ui.BrandDark;
        add.FlatAppearance.BorderColor = Ui.Accent;
        var settings = Ui.MakeButton("Ayarlar");
        var sync = Ui.MakeButton("Eşitle");
        var folder = Ui.MakeButton("Dosyalar");
        folder.Click += (_, _) => Attachments.OpenFolder();
        add.Click += (_, _) => AddNote();
        settings.Click += (_, _) => { using var f = new SettingsForm(); f.ShowDialog(this); RefreshList(); };
        sync.Click += async (_, _) => { var e = await SyncClient.RunAsync(); RefreshList(); if (e != null) MessageBox.Show(this, e, "Saklaz Hatırlatıcı"); };
        buttons.Controls.Add(add);
        buttons.Controls.Add(settings);
        buttons.Controls.Add(sync);
        buttons.Controls.Add(folder);
        top.Controls.Add(buttons);
        top.Controls.Add(title);

        _list.Columns.Add("Not", 400);
        _list.Columns.Add("Ne zaman", 300);
        _list.ItemChecked += (_, e) =>
        {
            if (_filling || e.Item.Tag is not string id) return;
            Engine.MarkDone(id, e.Item.Checked);
            _ = SyncClient.RunAsync();
        };
        _list.DoubleClick += (_, _) => EditSelected();
        _list.KeyDown += (_, e) => { if (e.KeyCode == Keys.Delete) DeleteSelected(); };
        _list.Resize += (_, _) => { if (_list.Columns.Count == 2) _list.Columns[0].Width = Math.Max(200, _list.ClientSize.Width - _list.Columns[1].Width - 4); };

        var menu = new ContextMenuStrip();
        menu.Items.Add("Düzenle", null, (_, _) => EditSelected());
        menu.Items.Add("Sil", null, (_, _) => DeleteSelected());
        menu.Items.Add("Dosya klasörünü aç", null, (_, _) => Attachments.OpenFolder());

        // Dosyaları listeye sürükleyip bırakınca yeni not açılır.
        _list.AllowDrop = true;
        _list.DragEnter += (_, e) => { if (e.Data?.GetDataPresent(DataFormats.FileDrop) == true) e.Effect = DragDropEffects.Copy; };
        _list.DragDrop += (_, e) => { if (e.Data?.GetData(DataFormats.FileDrop) is string[] paths) AddNote(paths); };
        _list.ContextMenuStrip = menu;

        Controls.Add(_list);
        Controls.Add(_status);
        Controls.Add(top);

        Store.Changed += OnStoreChanged;
        RefreshList();
    }

    private void OnStoreChanged()
    {
        if (IsDisposed) return;
        if (InvokeRequired) BeginInvoke(new Action(RefreshList));
        else RefreshList();
    }

    protected override void OnFormClosed(FormClosedEventArgs e)
    {
        Store.Changed -= OnStoreChanged;
        base.OnFormClosed(e);
    }

    public void RefreshList()
    {
        _filling = true;
        _list.BeginUpdate();
        _list.Items.Clear();
        var notes = Store.Visible()
            .OrderBy(n => n.Done ? 2 : n.IsActive ? 0 : 1)
            .ThenByDescending(n => n.UpdatedAt);
        foreach (var n in notes)
        {
            var item = new ListViewItem(n.Text.Replace("\r", " ").Replace("\n", " ")) { Tag = n.Id, Checked = n.Done };
            item.SubItems.Add(n.Describe());
            if (n.Done) item.ForeColor = Color.Gray;
            else if (n.IsActive) item.ForeColor = Color.FromArgb(180, 95, 0);
            _list.Items.Add(item);
        }
        _list.EndUpdate();
        _filling = false;

        var s = Store.Settings;
        _status.Text = string.IsNullOrWhiteSpace(s.SyncUrl) ? "Telefonla senkron henüz ayarlanmadı (Ayarlar)."
            : s.LastSyncError.Length > 0 ? "Senkron sorunu: " + s.LastSyncError
            : s.LastSync > 0 ? "Son eşitleme: " + Clock.ToLocal(s.LastSync).ToString("d MMMM HH:mm", Clock.Tr)
            : "Henüz eşitlenmedi.";
        if (_list.Items.Count == 0) _status.Text = "Henüz not yok. \"+ Not ekle\" ile başla.  " + _status.Text;
    }

    public void AddNote() => AddNote(null);

    public void AddNote(IEnumerable<string>? files)
    {
        using var d = new NoteDialog(null, files);
        if (d.ShowDialog(this) != DialogResult.OK) return;
        Engine.Save(d.Result);
        _ = SyncClient.RunAsync();
    }

    private string? SelectedId => _list.SelectedItems.Count > 0 ? _list.SelectedItems[0].Tag as string : null;

    private void EditSelected()
    {
        if (SelectedId is not string id || Store.Get(id) is not Note n) return;
        using var d = new NoteDialog(n);
        if (d.ShowDialog(this) != DialogResult.OK) return;
        Engine.Save(d.Result);
        _ = SyncClient.RunAsync();
    }

    private void DeleteSelected()
    {
        if (SelectedId is not string id || Store.Get(id) is not Note n) return;
        if (MessageBox.Show(this, "Bu not silinsin mi?\n\n" + n.Text, "Saklaz Hatırlatıcı", MessageBoxButtons.YesNo) != DialogResult.Yes) return;
        Engine.Delete(id);
        _ = SyncClient.RunAsync();
    }
}
