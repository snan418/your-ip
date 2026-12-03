using System;
using System.Windows.Forms;

namespace YourIpWindows
{
    internal static class Program
    {
        [STAThread]
        private static void Main()
        {
            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);
            Application.Run(new MainForm(IpLookup.FetchAsync));
        }
    }
}
