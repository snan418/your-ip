using System;
using System.Diagnostics;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Runtime.InteropServices;
using System.Threading;
using System.Threading.Tasks;
using System.Windows.Forms;

namespace YourIpWindows
{
    internal sealed class MainForm : Form
    {
        private static readonly Color Page = Color.FromArgb(242, 245, 252);
        private static readonly Color Ink = Color.FromArgb(21, 33, 58);
        private static readonly Color Muted = Color.FromArgb(80, 95, 122);
        private static readonly Color Blue = Color.FromArgb(33, 76, 201);
        private static readonly Color Navy = Color.FromArgb(16, 30, 60);
        private static readonly Color Frost = Color.FromArgb(197, 214, 255);
        private static readonly Color Line = Color.FromArgb(221, 229, 245);
        private static readonly Color Mint = Color.FromArgb(166, 245, 220);

        private static readonly Font Regular = new Font("Microsoft YaHei UI", 10F);
        private static readonly Font Caption = new Font("Microsoft YaHei UI", 9F);
        private static readonly Font Section = new Font("Microsoft YaHei UI", 12F, FontStyle.Bold);
        private static readonly Font Place = new Font("Microsoft YaHei UI", 21F, FontStyle.Bold);
        private static readonly Font Detail = new Font("Microsoft YaHei UI", 11F, FontStyle.Bold);
        private static readonly Font Brand = new Font("Segoe UI", 20F, FontStyle.Bold);
        private static readonly Font AddressFont = new Font("Consolas", 22F, FontStyle.Bold);
        private static readonly Font LongAddressFont = new Font("Consolas", 17F, FontStyle.Bold);
        private static readonly Font AddressStateFont = new Font("Microsoft YaHei UI", 17F, FontStyle.Bold);

        private readonly Func<CancellationToken, Task<IpResult>> lookup;
        private readonly Label countryValue;
        private readonly Label regionValue;
        private readonly Label cityValue;
        private readonly Label networkValue;
        private readonly Label addressValue;
        private readonly Label statusValue;
        private readonly ActionButton refreshButton;
        private readonly ActionButton copyButton;
        private CancellationTokenSource activeLookup;
        private IpResult current;

        internal MainForm(Func<CancellationToken, Task<IpResult>> lookup)
        {
            if (lookup == null) throw new ArgumentNullException("lookup");
            this.lookup = lookup;

            Text = "Your ip";
            Font = Regular;
            BackColor = Page;
            StartPosition = FormStartPosition.CenterScreen;
            AutoScaleDimensions = new SizeF(96F, 96F);
            AutoScaleMode = AutoScaleMode.Dpi;
            MinimumSize = new Size(450, 380);
            ClientSize = new Size(566, 544);
            Icon = System.Drawing.Icon.ExtractAssociatedIcon(typeof(MainForm).Assembly.Location);

            countryValue = MakeLabel("CountryValue", "待查询", Place, Blue);
            regionValue = MakeLabel("RegionValue", "待查询", Place, Ink);
            cityValue = MakeLabel("CityValue", "—", Detail, Ink);
            networkValue = MakeLabel("NetworkValue", "—", Detail, Ink);
            addressValue = MakeLabel("AddressValue", "待查询", AddressStateFont, Color.White);
            statusValue = MakeLabel("StatusValue", "", Caption, Muted);
            statusValue.AccessibleName = "查询状态";

            refreshButton = new ActionButton("RefreshButton", "刷新", Blue, Color.White);
            refreshButton.AccessibleName = "刷新公网 IP 和归属地";
            refreshButton.Click += async delegate { await RefreshAsync(); };
            copyButton = new ActionButton("CopyButton", "复制 IP", Color.FromArgb(48, 74, 120), Color.White);
            copyButton.AccessibleName = "复制公网 IP";
            copyButton.Enabled = false;
            copyButton.Click += delegate { CopyAddress(); };

            BuildScreen();
        }

        protected override async void OnShown(EventArgs e)
        {
            base.OnShown(e);
            await RefreshAsync();
        }

        protected override void OnFormClosing(FormClosingEventArgs e)
        {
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
            var viewport = new Panel { Dock = DockStyle.Fill, AutoScroll = true, BackColor = Page };
            var stack = MakeGrid();
            stack.Dock = DockStyle.Top;
            stack.AutoSize = true;
            stack.AutoSizeMode = AutoSizeMode.GrowAndShrink;
            stack.Padding = new Padding(24, 18, 24, 18);
            stack.ColumnCount = 1;
            stack.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100F));

            AddRow(stack, CreateHeader(), 56, 0);
            AddRow(stack, CreateLocationCard(), 212, 12);
            AddRow(stack, CreateAddressCard(), 135, 12);
            AddRow(stack, statusValue, 24, 8);
            var note = MakeLabel("LocationNote",
                "归属地按公网 IP 推算，可能显示运营商网关或 VPN 出口的位置。", Caption, Muted);
            note.TextAlign = ContentAlignment.TopLeft;
            AddRow(stack, note, 31, 0);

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
            header.ColumnStyles.Add(new ColumnStyle(SizeType.Absolute, 92));
            var mark = new BrandMark { Dock = DockStyle.Fill, Margin = new Padding(0, 5, 0, 5) };
            header.Controls.Add(mark, 0, 0);
            header.Controls.Add(MakeLabel("BrandName", "Your ip", Brand, Ink), 2, 0);
            refreshButton.Margin = new Padding(0, 7, 0, 7);
            header.Controls.Add(refreshButton, 3, 0);
            return header;
        }

        private Control CreateLocationCard()
        {
            var card = new Card(false) { Padding = new Padding(19, 13, 19, 13) };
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

            var title = MakeLabel("LocationHeading", "IP 归属地", Section, Ink);
            fields.Controls.Add(title, 0, 0);
            fields.SetColumnSpan(title, 3);

            AddField(fields, 0, 1, "国家或地区", countryValue);
            AddField(fields, 2, 1, "地区（省／州）", regionValue);
            var divider = new Panel { Dock = DockStyle.Fill, Margin = Padding.Empty, BackColor = Line };
            fields.Controls.Add(divider, 0, 3);
            fields.SetColumnSpan(divider, 3);
            AddField(fields, 0, 5, "城市", cityValue);
            AddField(fields, 2, 5, "网络运营商", networkValue);
            card.Controls.Add(fields);
            return card;
        }

        private Control CreateAddressCard()
        {
            var card = new Card(true) { Padding = new Padding(19, 13, 19, 13) };
            var layout = MakeGrid();
            layout.Dock = DockStyle.Fill;
            layout.ColumnCount = 2;
            layout.RowCount = 2;
            layout.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100F));
            layout.ColumnStyles.Add(new ColumnStyle(SizeType.Absolute, 90));
            layout.RowStyles.Add(new RowStyle(SizeType.Absolute, 39));
            layout.RowStyles.Add(new RowStyle(SizeType.Percent, 100F));
            var title = MakeLabel("AddressHeading", "公网 IP", Section, Frost);
            layout.Controls.Add(title, 0, 0);
            copyButton.Margin = new Padding(0, 0, 0, 3);
            layout.Controls.Add(copyButton, 1, 0);
            addressValue.AccessibleName = "公网 IP";
            layout.Controls.Add(addressValue, 0, 1);
            layout.SetColumnSpan(addressValue, 2);
            card.Controls.Add(layout);
            return card;
        }

        private static void AddField(TableLayoutPanel grid, int column, int row, string title, Label value)
        {
            grid.Controls.Add(MakeLabel(value.Name + "Heading", title, Caption, Muted), column, row);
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
                refreshButton.Text = "刷新中";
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
                refreshButton.Text = "刷新";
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
            private readonly bool dark;

            internal Card(bool dark)
            {
                this.dark = dark;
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
                    if (!dark)
                    {
                        using (var border = new Pen(Line))
                        {
                            e.Graphics.FillPath(Brushes.White, path);
                            e.Graphics.DrawPath(border, path);
                        }
                        return;
                    }

                    using (var fill = new LinearGradientBrush(bounds, Navy, Color.FromArgb(29, 52, 103), 0F))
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
            private readonly Color color;

            internal ActionButton(string name, string title, Color color, Color textColor)
            {
                this.color = color;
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
                Color fill = Enabled ? (hover ? ControlPaint.Light(color, 0.12F) : color) : Color.FromArgb(91, 109, 149);
                var bounds = new Rectangle(1, 1, Width - 2, Height - 2);
                e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
                using (var path = RoundRect(bounds, Math.Max(8, DeviceDpi / 10)))
                using (var brush = new SolidBrush(fill))
                {
                    e.Graphics.FillPath(brush, path);
                }
                TextRenderer.DrawText(e.Graphics, Text, Font, bounds, ForeColor,
                    TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.NoPrefix);
                if (Focused && ShowFocusCues)
                {
                    bounds.Inflate(-4, -4);
                    ControlPaint.DrawFocusRectangle(e.Graphics, bounds, Color.White, fill);
                }
            }
        }

        private sealed class BrandMark : Control
        {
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
                using (var tile = new SolidBrush(Blue))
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
