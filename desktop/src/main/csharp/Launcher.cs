using System;
using System.Diagnostics;
using System.IO;
using System.Windows.Forms;

namespace BosSingKaraokePC
{
    static class Program
    {
        [STAThread]
        static void Main(string[] args)
        {
            try
            {
                string appDir = AppDomain.CurrentDomain.BaseDirectory;
                string runtimeJavaw = Path.Combine(appDir, "runtime", "bin", "javaw.exe");
                string javaExe = File.Exists(runtimeJavaw) ? runtimeJavaw : "javaw.exe";

                string libDir = Path.Combine(appDir, "lib");
                if (!Directory.Exists(libDir))
                {
                    libDir = Path.Combine(appDir, "..", "lib");
                }

                string classpath = Path.Combine(libDir, "*");

                ProcessStartInfo psi = new ProcessStartInfo();
                psi.FileName = javaExe;
                psi.Arguments = string.Format("-Xms128m -Xmx1024m -cp \"{0}\" com.example.midikaraokeplayer.desktop.MainKt", classpath);
                psi.WorkingDirectory = appDir;
                psi.UseShellExecute = false;
                psi.CreateNoWindow = true;

                Process.Start(psi);
            }
            catch (Exception ex)
            {
                MessageBox.Show("Error launching BosSingKaraokePC:\n" + ex.Message,
                    "BosSingKaraokePC", MessageBoxButtons.OK, MessageBoxIcon.Error);
            }
        }
    }
}
