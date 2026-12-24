using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Runtime.InteropServices;
using System.Threading;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Win32;

namespace YourIpWindows
{
    internal sealed class MainForm : Form
    {
        private static readonly Color Frost = Color.FromArgb(197, 214, 255);
        private static readonly Color Mint = Color.FromArgb(166, 245, 220);

        private enum ThemeMode { System, Light, Dark }

        private static readonly ThemeMode[] ThemeModes =
            { ThemeMode.System, ThemeMode.Light, ThemeMode.Dark };
        private static readonly string[] ThemeNames = { "跟随系统", "浅色", "深色" };

        // Palette resolved from the current theme mode in ApplyPalette().
        private ThemeMode themeMode;
        private bool dark;
        private Color page;
        private Color ink;
        private Color muted;
        private Color blue;
        private Color countryColor;
        private Color surface;
        private Color line;
        private Color dividerColor;
        private Color segmentBackground;
        private Color addressStart;
        private Color addressEnd;
        private Color copyColor;
        private Color disabledColor;

        private static readonly Font Regular = new Font("Microsoft YaHei UI", 10F);
        private static readonly Font Caption = new Font("Microsoft YaHei UI", 9F);
        private static readonly Font Section = new Font("Microsoft YaHei UI", 12F, FontStyle.Bold);
        private static readonly Font Place = new Font("Microsoft YaHei UI", 21F, FontStyle.Bold);
        private static readonly Font Detail = new Font("Microsoft YaHei UI", 11F, FontStyle.Bold);
        private static readonly Font Brand = new Font("Segoe UI", 20F, FontStyle.Bold);
        private static readonly Font AddressFont = new Font("Consolas", 22F, FontStyle.Bold);
        private static readonly Font LongAddressFont = new Font("Consolas", 17F, FontStyle.Bold);
        private static readonly Font AddressStateFont = new Font("Microsoft YaHei UI", 17F, FontStyle.Bold);
        private static readonly Font ThemeFont = new Font("Microsoft YaHei UI", 10F);
        private static readonly Font ThemeFontBold = new Font("Microsoft YaHei UI", 10F, FontStyle.Bold);

        private readonly Func<CancellationToken, Task<IpResult>> lookup;
        private readonly Label countryValue;
        private readonly Label regionValue;
        private readonly Label cityValue;
        private readonly Label networkValue;
        private readonly Label addressValue;
        private readonly Label statusValue;
        private readonly ActionButton refreshButton;
        private readonly ActionButton copyButton;
        private readonly List<Label> fieldHeadings = new List<Label>();
        private Panel viewport;
        private BrandMark brandMark;
        private Label brandName;
        private Label locationTitle;
        private Label addressTitle;
        private Label signature;
        private ActionButton settingsButton;
        private Panel settingsPanel;
        private TableLayoutPanel stack;
        private bool settingsOpen;
        private Card locationCard;
        private Card addressCard;
        private Panel divider;
        private SegmentPanel segmentPanel;
        private ActionButton[] themeButtons;
        private CancellationTokenSource activeLookup;
        private IpResult current;

        internal MainForm(Func<CancellationToken, Task<IpResult>> lookup)
        {
            if (lookup == null) throw new ArgumentNullException("lookup");
            this.lookup = lookup;
            themeMode = LoadThemeMode();
            ApplyPalette();

            Text = "Your ip";
            Font = Regular;
            BackColor = page;
            StartPosition = FormStartPosition.CenterScreen;
            AutoScaleDimensions = new SizeF(96F, 96F);
            AutoScaleMode = AutoScaleMode.Dpi;
            MinimumSize = new Size(450, 432);
            ClientSize = new Size(566, 596);
            Icon = System.Drawing.Icon.ExtractAssociatedIcon(typeof(MainForm).Assembly.Location);

            countryValue = MakeLabel("CountryValue", "待查询", Place, countryColor);
            regionValue = MakeLabel("RegionValue", "待查询", Place, ink);
            cityValue = MakeLabel("CityValue", "—", Detail, ink);
            networkValue = MakeLabel("NetworkValue", "—", Detail, ink);
            addressValue = MakeLabel("AddressValue", "待查询", AddressStateFont, Color.White);
            statusValue = MakeLabel("StatusValue", "", Caption, muted);
            statusValue.AccessibleName = "查询状态";

            refreshButton = new ActionButton("RefreshButton", "⟳", Color.Transparent, ink);
            refreshButton.Font = new Font("Segoe UI Symbol", 15F);
            refreshButton.Ghost = true;
            refreshButton.AccessibleName = "刷新公网 IP 和归属地";
            refreshButton.Click += async delegate { await RefreshAsync(); };
            copyButton = new ActionButton("CopyButton", "复制 IP", copyColor, Color.White);
            copyButton.AccessibleName = "复制公网 IP";
            copyButton.Enabled = false;
            copyButton.Click += delegate { CopyAddress(); };

            BuildScreen();
            ApplyTheme();
            SystemEvents.UserPreferenceChanged += OnUserPreferenceChanged;
        }

        private static ThemeMode LoadThemeMode()
        {
            try
            {
                using (RegistryKey key = Registry.CurrentUser.OpenSubKey(@"Software\Your ip"))
                {
                    string value = key == null ? null : key.GetValue("ThemeMode") as string;
                    ThemeMode mode;
                    if (value != null && Enum.TryParse(value, out mode)) return mode;
                }
            }
            catch (Exception error)
            {
                Debug.WriteLine("Theme load: " + error.GetType().Name);
            }
            return ThemeMode.System;
        }

        private void SaveThemeMode()
        {
            try
            {
                using (RegistryKey key = Registry.CurrentUser.CreateSubKey(@"Software\Your ip"))
                {
                    if (key != null) key.SetValue("ThemeMode", themeMode.ToString());
                }
            }
            catch (Exception error)
            {
                Debug.WriteLine("Theme save: " + error.GetType().Name);
            }
        }

        private static bool IsSystemDark()
        {
            try
            {
                object value = Registry.GetValue(
                    @"HKEY_CURRENT_USER\Software\Microsoft\Windows\CurrentVersion\Themes\Personalize",
                    "AppsUseLightTheme", 1);
                return value != null && Convert.ToInt32(value) == 0;
            }
            catch (Exception)
            {
                return false;
            }
        }

        private void ApplyPalette()
        {
            dark = themeMode == ThemeMode.Dark
                || (themeMode == ThemeMode.System && IsSystemDark());
            if (dark)
            {
                page = Color.FromArgb(11, 18, 32);
                ink = Color.FromArgb(234, 240, 255);
                muted = Color.FromArgb(169, 184, 214);
                blue = Color.FromArgb(53, 99, 230);
                countryColor = Color.FromArgb(143, 176, 255);
                surface = Color.FromArgb(22, 33, 58);
                line = Color.FromArgb(42, 59, 99);
                dividerColor = Color.FromArgb(38, 54, 92);
                segmentBackground = Color.FromArgb(20, 31, 56);
                addressStart = Color.FromArgb(19, 41, 79);
                addressEnd = Color.FromArgb(33, 64, 122);
                copyColor = Color.FromArgb(42, 74, 134);
                disabledColor = Color.FromArgb(70, 86, 120);
            }
            else
            {
                page = Color.FromArgb(242, 245, 252);
                ink = Color.FromArgb(21, 33, 58);
                muted = Color.FromArgb(80, 95, 122);
                blue = Color.FromArgb(33, 76, 201);
                countryColor = blue;
                surface = Color.White;
                line = Color.FromArgb(221, 229, 245);
                dividerColor = Color.FromArgb(233, 238, 247);
                segmentBackground = Color.FromArgb(230, 236, 249);
                addressStart = Color.FromArgb(16, 30, 60);
                addressEnd = Color.FromArgb(29, 52, 103);
                copyColor = Color.FromArgb(48, 74, 120);
                disabledColor = Color.FromArgb(91, 109, 149);
            }
        }

        private void SetThemeMode(ThemeMode mode)
        {
            if (mode == themeMode) return;
            themeMode = mode;
            SaveThemeMode();
            ApplyTheme();
        }

        private void ApplyTheme()
        {
            ApplyPalette();
            BackColor = page;
            if (viewport != null) viewport.BackColor = page;
            if (brandMark != null) brandMark.TileColor = blue;
            if (brandName != null) brandName.ForeColor = ink;
            if (locationTitle != null) locationTitle.ForeColor = ink;
            if (addressTitle != null) addressTitle.ForeColor = Frost;
            if (signature != null) signature.ForeColor = muted;
            if (settingsButton != null) settingsButton.ForeColor = ink;
            countryValue.ForeColor = countryColor;
            regionValue.ForeColor = ink;
            cityValue.ForeColor = ink;
            networkValue.ForeColor = ink;
            statusValue.ForeColor = muted;
            foreach (Label heading in fieldHeadings) heading.ForeColor = muted;
            if (divider != null) divider.BackColor = dividerColor;
            if (locationCard != null)
            {
                locationCard.Surface = surface;
                locationCard.Border = line;
            }
            if (addressCard != null)
            {
                addressCard.GradientStart = addressStart;
                addressCard.GradientEnd = addressEnd;
            }
            refreshButton.ForeColor = ink;
            refreshButton.DisabledColor = Color.Transparent;
            copyButton.FillColor = copyColor;
            copyButton.DisabledColor = disabledColor;
            if (segmentPanel != null)
            {
                segmentPanel.BackColor = page;
                segmentPanel.FillColor = segmentBackground;
                segmentPanel.BorderColor = dark ? line : Color.Transparent;
            }
            if (themeButtons != null)
            {
                for (int i = 0; i < themeButtons.Length; i++)
                {
                    bool selected = ThemeModes[i] == themeMode;
                    themeButtons[i].FillColor = selected ? blue : segmentBackground;
                    themeButtons[i].DisabledColor = disabledColor;
                    themeButtons[i].ForeColor = selected ? Color.White : muted;
                    themeButtons[i].Font = selected ? ThemeFontBold : ThemeFont;
                    themeButtons[i].AccessibleName =
                        "外观：" + ThemeNames[i] + (selected ? "，已选中" : "");
                }
            }
            ApplyTitleBar();
            Invalidate(true);
        }

        [DllImport("dwmapi.dll")]
        private static extern int DwmSetWindowAttribute(
            IntPtr hwnd, int attribute, ref int value, int size);

        private void ApplyTitleBar()
        {
            if (!IsHandleCreated) return;
            try
            {
                int useDark = dark ? 1 : 0;
                // 20 = DWMWA_USE_IMMERSIVE_DARK_MODE (19 on older Windows 10).
                if (DwmSetWindowAttribute(Handle, 20, ref useDark, 4) != 0)
                    DwmSetWindowAttribute(Handle, 19, ref useDark, 4);
                int caption = ColorTranslator.ToWin32(page);
                DwmSetWindowAttribute(Handle, 35, ref caption, 4);
                int captionText = ColorTranslator.ToWin32(ink);
                DwmSetWindowAttribute(Handle, 36, ref captionText, 4);
            }
            catch (DllNotFoundException) { }
            catch (EntryPointNotFoundException) { }
        }

        protected override void OnHandleCreated(EventArgs e)
        {
            base.OnHandleCreated(e);
            ApplyTitleBar();
        }

        private void OnUserPreferenceChanged(object sender, UserPreferenceChangedEventArgs e)
        {
            if (themeMode != ThemeMode.System) return;
            if (e.Category != UserPreferenceCategory.General
                && e.Category != UserPreferenceCategory.Color) return;
            RefreshThemeFromSystem();
        }

        protected override void WndProc(ref Message message)
        {
            base.WndProc(ref message);
            // WM_SETTINGCHANGE: Windows broadcasts this when the app theme flips.
            if (message.Msg == 0x001A && themeMode == ThemeMode.System)
                RefreshThemeFromSystem();
        }

        private void RefreshThemeFromSystem()
        {
            if (IsDisposed || Disposing) return;
            if (InvokeRequired)
            {
                try { BeginInvoke(new Action(RefreshThemeFromSystem)); }
                catch (InvalidOperationException) { }
                return;
            }
            bool wasDark = dark;
            ApplyPalette();
            if (dark != wasDark) ApplyTheme();
        }

        protected override async void OnShown(EventArgs e)
        {
            base.OnShown(e);
            await RefreshAsync();
        }

        protected override void OnFormClosing(FormClosingEventArgs e)
        {
            SystemEvents.UserPreferenceChanged -= OnUserPreferenceChanged;
            base.OnFormClosing(e);
            if (!e.Cancel && activeLookup != null) activeLookup.Cancel();
        }

        protected override bool ProcessCmdKey(ref Message message, Keys keyData)
        {
            if (keyData == Keys.F5)
            {
                refreshButton.PerformClick();
                return true;
            }
            return base.ProcessCmdKey(ref message, keyData);
        }

        private void BuildScreen()
        {
            viewport = new Panel { Dock = DockStyle.Fill, AutoScroll = true, BackColor = page };
            stack = MakeGrid();
            stack.Dock = DockStyle.Top;
            stack.AutoSize = true;
            stack.AutoSizeMode = AutoSizeMode.GrowAndShrink;
            stack.Padding = new Padding(24, 18, 24, 18);
            stack.ColumnCount = 1;
            stack.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100F));

            AddRow(stack, CreateHeader(), 56, 0);
            settingsPanel = new Panel { Dock = DockStyle.Fill, Visible = false };
            var settingsLayout = MakeGrid();
            settingsLayout.Dock = DockStyle.Fill;
            settingsLayout.ColumnCount = 1;
            settingsLayout.RowStyles.Add(new RowStyle(SizeType.Absolute, 44));
            settingsLayout.RowStyles.Add(new RowStyle(SizeType.Absolute, 26));
            settingsLayout.RowCount = 2;
            var themeSwitch = CreateThemeSwitch();
            themeSwitch.Dock = DockStyle.Fill;
            settingsLayout.Controls.Add(themeSwitch, 0, 0);
            signature = MakeLabel("Signature",
                "版本 1.2.0\nDesigned by 楠木 and 木木", Caption, muted);
            signature.TextAlign = ContentAlignment.MiddleCenter;
            settingsLayout.Controls.Add(signature, 0, 1);
            settingsPanel.Controls.Add(settingsLayout);
            AddRow(stack, settingsPanel, 0, 0);
            AddRow(stack, CreateLocationCard(), 212, 12);
            AddRow(stack, CreateAddressCard(), 135, 12);
            AddRow(stack, statusValue, 24, 8);

            viewport.Controls.Add(stack);
            Controls.Add(viewport);
        }

        private Control CreateHeader()
        {
            var header = MakeGrid();
            header.RowCount = 1;
            header.ColumnCount = 4;
            header.ColumnStyles.Add(new ColumnStyle(SizeType.Absolute, 46));
            header.ColumnStyles.Add(new ColumnStyle(SizeType.Absolute, 12));
            header.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100F));
            header.ColumnStyles.Add(new ColumnStyle(SizeType.Absolute, 48));
            brandMark = new BrandMark { Dock = DockStyle.Fill, Margin = new Padding(0, 5, 0, 5), TileColor = blue };
            header.Controls.Add(brandMark, 0, 0);
            brandName = MakeLabel("BrandName", "Your ip", Brand, ink);
            header.Controls.Add(brandName, 2, 0);
            settingsButton = new ActionButton("SettingsButton", "⚙", Color.Transparent, ink);
            settingsButton.Font = new Font("Segoe UI Symbol", 15F);
            settingsButton.Ghost = true;
            settingsButton.AccessibleName = "设置";
            settingsButton.Margin = new Padding(0, 4, 0, 4);
            settingsButton.Click += delegate { ToggleSettings(); };
            header.Controls.Add(settingsButton, 3, 0);
            return header;
        }

        private void ToggleSettings()
        {
            settingsOpen = !settingsOpen;
            settingsPanel.Visible = settingsOpen;
            stack.RowStyles[1].Height = settingsOpen ? 78 : 0;
        }

        private Control CreateThemeSwitch()
        {
            segmentPanel = new SegmentPanel
            {
                Padding = new Padding(4),
                BackColor = page,
                FillColor = segmentBackground,
                AccessibleName = "外观"
            };
            var layout = MakeGrid();
            layout.Dock = DockStyle.Fill;
            layout.ColumnCount = 3;
            layout.RowCount = 1;
            for (int i = 0; i < 3; i++)
                layout.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100F / 3F));
            themeButtons = new ActionButton[3];
            for (int i = 0; i < 3; i++)
            {
                ThemeMode mode = ThemeModes[i];
                var button = new ActionButton(
                    "Theme" + mode, ThemeNames[i], segmentBackground, muted);
                button.Font = ThemeFont;
                button.Margin = new Padding(i == 0 ? 0 : 4, 0, 0, 0);
                button.Click += delegate { SetThemeMode(mode); };
                themeButtons[i] = button;
                layout.Controls.Add(button, i, 0);
            }
            segmentPanel.Controls.Add(layout);
            return segmentPanel;
        }

        private Control CreateLocationCard()
        {
            locationCard = new Card(false) { Padding = new Padding(19, 13, 19, 13), Surface = surface, Border = line };
            var fields = MakeGrid();
            fields.Dock = DockStyle.Fill;
            fields.ColumnCount = 3;
            fields.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 50F));
            fields.ColumnStyles.Add(new ColumnStyle(SizeType.Absolute, 17));
            fields.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 50F));
            foreach (int height in new[] { 28, 24, 62, 1, 8, 18, 0 })
            {
                fields.RowStyles.Add(height == 0
                    ? new RowStyle(SizeType.Percent, 100F)
                    : new RowStyle(SizeType.Absolute, height));
            }
            fields.RowCount = fields.RowStyles.Count;

            locationTitle = MakeLabel("LocationHeading", "IP 归属地", Section, ink);
            fields.Controls.Add(locationTitle, 0, 0);
            fields.SetColumnSpan(locationTitle, 2);
            refreshButton.Margin = new Padding(0, 0, 0, 0);
            fields.Controls.Add(refreshButton, 2, 0);

            AddField(fields, 0, 1, "国家或地区", countryValue);
            AddField(fields, 2, 1, "地区（省／州）", regionValue);
            divider = new Panel { Dock = DockStyle.Fill, Margin = Padding.Empty, BackColor = dividerColor };
            fields.Controls.Add(divider, 0, 3);
            fields.SetColumnSpan(divider, 3);
            AddField(fields, 0, 5, "城市", cityValue);
            AddField(fields, 2, 5, "网络运营商", networkValue);
            locationCard.Controls.Add(fields);
            return locationCard;
        }

        private Control CreateAddressCard()
        {
            addressCard = new Card(true) { Padding = new Padding(19, 13, 19, 13), GradientStart = addressStart, GradientEnd = addressEnd };
            var layout = MakeGrid();
            layout.Dock = DockStyle.Fill;
            layout.ColumnCount = 2;
            layout.RowCount = 2;
            layout.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100F));
            layout.ColumnStyles.Add(new ColumnStyle(SizeType.Absolute, 90));
            layout.RowStyles.Add(new RowStyle(SizeType.Absolute, 39));
            layout.RowStyles.Add(new RowStyle(SizeType.Percent, 100F));
            addressTitle = MakeLabel("AddressHeading", "公网 IP", Section, Frost);
            layout.Controls.Add(addressTitle, 0, 0);
            copyButton.Margin = new Padding(0, 0, 0, 3);
            layout.Controls.Add(copyButton, 1, 0);
            addressValue.AccessibleName = "公网 IP";
            layout.Controls.Add(addressValue, 0, 1);
            layout.SetColumnSpan(addressValue, 2);
            addressCard.Controls.Add(layout);
            return addressCard;
        }

        private void AddField(TableLayoutPanel grid, int column, int row, string title, Label value)
        {
            Label heading = MakeLabel(value.Name + "Heading", title, Caption, muted);
            fieldHeadings.Add(heading);
            grid.Controls.Add(heading, column, row);
            value.AccessibleName = title;
            value.TextAlign = ContentAlignment.TopLeft;
            grid.Controls.Add(value, column, row + 1);
        }

        private static TableLayoutPanel MakeGrid()
        {
            return new TableLayoutPanel { BackColor = Color.Transparent, Margin = Padding.Empty };
        }

        private static Label MakeLabel(string name, string text, Font font, Color color)
        {
            return new Label
            {
                Name = name, Text = text, Font = font, ForeColor = color,
                Dock = DockStyle.Fill, Margin = Padding.Empty, BackColor = Color.Transparent,
                TextAlign = ContentAlignment.MiddleLeft, UseMnemonic = false
            };
        }

        private static void AddRow(TableLayoutPanel grid, Control item, int height, int gap)
        {
            int row = grid.RowCount++;
            grid.RowStyles.Add(new RowStyle(SizeType.Absolute, height + gap));
            item.Margin = new Padding(0, gap, 0, 0);
            item.Dock = DockStyle.Fill;
            grid.Controls.Add(item, 0, row);
        }

        private async Task RefreshAsync()
        {
            if (activeLookup != null) return;

            using (var request = new CancellationTokenSource())
            {
                activeLookup = request;
                current = null;
                refreshButton.Enabled = false;
                copyButton.Enabled = false;
                ShowPlaces(null, "查询中");
                addressValue.Font = AddressStateFont;
                addressValue.Text = "正在查询…";
                statusValue.Text = "";

                IpResult result = null;
                try
                {
                    result = await lookup(request.Token);
                }
                catch (Exception error)
                {
                    Debug.WriteLine("IP lookup: " + error.GetType().Name);
                }
                finally
                {
                    activeLookup = null;
                }

                if (request.IsCancellationRequested || IsDisposed || Disposing) return;
                refreshButton.Enabled = true;
                ShowResult(result);
            }
        }

        private void ShowResult(IpResult result)
        {
            current = result;
            ShowPlaces(result, "暂未查到");
            if (result == null)
            {
                addressValue.Font = AddressStateFont;
                addressValue.Text = "查询失败";
                statusValue.Text = "未能连接查询服务，请检查网络后重试。";
                return;
            }

            addressValue.Font = result.Ip.Length > 23 ? LongAddressFont : AddressFont;
            addressValue.Text = result.Ip;
            copyButton.Enabled = true;
            statusValue.Text = string.IsNullOrWhiteSpace(result.Country)
                && string.IsNullOrWhiteSpace(result.Region) && string.IsNullOrWhiteSpace(result.City)
                ? "已获取公网 IP，暂未查到归属地。"
                : string.Format("更新于 {0:HH:mm:ss}  ·  {1}", DateTime.Now, result.Provider);
        }

        private void ShowPlaces(IpResult result, string placeholder)
        {
            countryValue.Text = DisplayValue(result == null ? null : result.Country, placeholder);
            regionValue.Text = DisplayValue(result == null ? null : result.Region, placeholder);
            cityValue.Text = DisplayValue(result == null ? null : result.City, "—");
            networkValue.Text = DisplayValue(result == null ? null : result.Network, "—");
        }

        private static string DisplayValue(string value, string placeholder)
        {
            return string.IsNullOrWhiteSpace(value) ? placeholder : value;
        }

        private void CopyAddress()
        {
            if (current == null) return;
            try
            {
                Clipboard.SetDataObject(current.Ip, true, 3, 40);
                statusValue.Text = "已复制公网 IP";
            }
            catch (ExternalException)
            {
                statusValue.Text = "剪贴板正忙，请再试一次。";
            }
        }

        private static GraphicsPath RoundRect(Rectangle bounds, int radius)
        {
            int diameter = Math.Min(radius * 2, Math.Min(bounds.Width, bounds.Height));
            var path = new GraphicsPath();
            path.AddArc(bounds.Left, bounds.Top, diameter, diameter, 180, 90);
            path.AddArc(bounds.Right - diameter, bounds.Top, diameter, diameter, 270, 90);
            path.AddArc(bounds.Right - diameter, bounds.Bottom - diameter, diameter, diameter, 0, 90);
            path.AddArc(bounds.Left, bounds.Bottom - diameter, diameter, diameter, 90, 90);
            path.CloseFigure();
            return path;
        }

        private sealed class Card : Panel
        {
            private readonly bool address;
            internal Color Surface = Color.White;
            internal Color Border = Color.FromArgb(221, 229, 245);
            internal Color GradientStart = Color.FromArgb(16, 30, 60);
            internal Color GradientEnd = Color.FromArgb(29, 52, 103);

            internal Card(bool address)
            {
                this.address = address;
                SetStyle(ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
            }

            protected override void OnPaintBackground(PaintEventArgs e)
            {
                base.OnPaintBackground(e);
                if (Width < 4 || Height < 4) return;
                var bounds = new Rectangle(0, 0, Width - 1, Height - 1);
                e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
                using (var path = RoundRect(bounds, Math.Max(12, DeviceDpi / 6)))
                {
                    if (!address)
                    {
                        using (var border = new Pen(Border))
                        using (var fill = new SolidBrush(Surface))
                        {
                            e.Graphics.FillPath(fill, path);
                            e.Graphics.DrawPath(border, path);
                        }
                        return;
                    }

                    using (var fill = new LinearGradientBrush(bounds, GradientStart, GradientEnd, 0F))
                    using (var ring = new Pen(Color.FromArgb(44, 114, 160, 247)))
                    {
                        e.Graphics.FillPath(fill, path);
                        var state = e.Graphics.Save();
                        e.Graphics.SetClip(path, CombineMode.Intersect);
                        var size = (float)DeviceDpi / 96F;
                        var x = Width - 32F * size;
                        var y = 13F * size;
                        foreach (int radius in new[] { 38, 61, 84 })
                        {
                            float r = radius * size;
                            e.Graphics.DrawEllipse(ring, x - r, y - r, r * 2, r * 2);
                        }
                        e.Graphics.Restore(state);
                    }
                }
            }
        }

        private sealed class ActionButton : Button
        {
            internal bool Ghost;
            private Color fillColor;
            internal Color DisabledColor = Color.FromArgb(91, 109, 149);

            internal Color FillColor
            {
                get { return fillColor; }
                set { fillColor = value; Invalidate(); }
            }

            internal ActionButton(string name, string title, Color color, Color textColor)
            {
                fillColor = color;
                Name = name;
                Text = title;
                Font = Regular;
                ForeColor = textColor;
                Dock = DockStyle.Fill;
                FlatStyle = FlatStyle.Flat;
                FlatAppearance.BorderSize = 0;
                Cursor = Cursors.Hand;
                UseMnemonic = false;
                SetStyle(ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
            }

            protected override void OnPaint(PaintEventArgs e)
            {
                if (Width < 4 || Height < 4) return;
                bool hover = Enabled && ClientRectangle.Contains(PointToClient(Cursor.Position));
                Color fill = Ghost
                    ? (hover ? Color.FromArgb(18, ForeColor) : Color.Transparent)
                    : Enabled ? (hover ? ControlPaint.Light(fillColor, 0.12F) : fillColor) : DisabledColor;
                var bounds = new Rectangle(1, 1, Width - 2, Height - 2);
                e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
                if (fill != Color.Transparent)
                {
                    using (var path = RoundRect(bounds, Math.Max(8, DeviceDpi / 10)))
                    using (var brush = new SolidBrush(fill))
                    {
                        e.Graphics.FillPath(brush, path);
                    }
                }
                TextRenderer.DrawText(e.Graphics, Text, Font, bounds, ForeColor,
                    TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
                if (Focused && ShowFocusCues)
                {
                    bounds.Inflate(-4, -4);
                    ControlPaint.DrawFocusRectangle(e.Graphics, bounds, ForeColor, fill);
                }
            }
        }

        private sealed class SegmentPanel : Panel
        {
            internal Color FillColor = Color.FromArgb(230, 236, 249);
            internal Color BorderColor = Color.Transparent;

            internal SegmentPanel()
            {
                SetStyle(ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
            }

            protected override void OnPaintBackground(PaintEventArgs e)
            {
                base.OnPaintBackground(e);
                if (Width < 4 || Height < 4) return;
                var bounds = new Rectangle(0, 0, Width - 1, Height - 1);
                e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
                using (var path = RoundRect(bounds, Math.Max(10, DeviceDpi / 7)))
                using (var fill = new SolidBrush(FillColor))
                {
                    e.Graphics.FillPath(fill, path);
                    if (BorderColor != Color.Transparent)
                    {
                        using (var border = new Pen(BorderColor))
                            e.Graphics.DrawPath(border, path);
                    }
                }
            }
        }

        private sealed class BrandMark : Control
        {
            internal Color TileColor = Color.FromArgb(33, 76, 201);

            internal BrandMark()
            {
                SetStyle(ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
                TabStop = false;
            }

            protected override void OnPaint(PaintEventArgs e)
            {
                int side = Math.Min(Width, Height);
                if (side < 4) return;
                e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
                e.Graphics.TranslateTransform((Width - side) / 2F, (Height - side) / 2F);
                float scale = side / 46F;
                e.Graphics.ScaleTransform(scale, scale);
                using (var outline = RoundRect(new Rectangle(0, 0, 45, 45), 12))
                using (var tile = new SolidBrush(TileColor))
                using (var signal = new SolidBrush(Mint))
                using (var pen = new Pen(Color.White, 1.65F))
                {
                    e.Graphics.FillPath(tile, outline);
                    e.Graphics.DrawEllipse(pen, 11, 11, 24, 24);
                    e.Graphics.DrawEllipse(pen, 17, 11, 12, 24);
                    e.Graphics.DrawLine(pen, 11, 23, 35, 23);
                    e.Graphics.FillEllipse(signal, 31, 8, 8, 8);
                }
            }
        }
    }
}
