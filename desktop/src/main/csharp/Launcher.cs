using System;
using System.Diagnostics;
using System.IO;
using System.Threading;
using System.Windows.Forms;

namespace BosSingKaraokePC
{
    static class Program
    {
        private static string appDir = AppDomain.CurrentDomain.BaseDirectory;
        private static string localAppData = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
        private static string logDir = Path.Combine(localAppData, "BosSingKaraokePC");
        private static string logFile = Path.Combine(logDir, "launch_error.log");

        private static void LogError(string message, Exception ex)
        {
            try
            {
                if (!Directory.Exists(logDir))
                {
                    Directory.CreateDirectory(logDir);
                }

                string timestamp = DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss");
                string exePath = "BosSingKaraokePC.exe";
                try
                {
                    Process curProc = Process.GetCurrentProcess();
                    if (curProc != null && curProc.MainModule != null)
                    {
                        exePath = curProc.MainModule.FileName;
                    }
                }
                catch { }

                string entry = string.Format("[{0}] ERROR\nAppDir: {1}\nExePath: {2}\nMessage: {3}\n{4}\n----------------------------------------\n",
                    timestamp,
                    appDir,
                    exePath,
                    message,
                    ex != null ? ex.ToString() : "");

                File.AppendAllText(logFile, entry);
            }
            catch { }
        }

        [STAThread]
        static void Main(string[] args)
        {
            // 0. Generate unique per-launch GUID identifier and filenames
            string launchGuid = Guid.NewGuid().ToString("N");
            string readyFile = Path.Combine(logDir, "startup_" + launchGuid + ".ready");
            string tmpFile = Path.Combine(logDir, "startup_" + launchGuid + ".tmp");

            try
            {
                // Ensure launch directory exists
                if (!Directory.Exists(logDir))
                {
                    Directory.CreateDirectory(logDir);
                }

                try { if (File.Exists(readyFile)) File.Delete(readyFile); } catch { }
                try { if (File.Exists(tmpFile)) File.Delete(tmpFile); } catch { }

                // 1. Validate application directory
                if (!Directory.Exists(appDir))
                {
                    string err = "Application directory does not exist: " + appDir;
                    LogError(err, null);
                    MessageBox.Show(err + "\n\nLog: " + logFile, "BosSingKaraokePC Startup Error", MessageBoxButtons.OK, MessageBoxIcon.Error);
                    return;
                }

                // 2. Resolve Java runtime executable
                string runtimeJavaw = Path.Combine(appDir, "runtime", "bin", "javaw.exe");
                string runtimeJava = Path.Combine(appDir, "runtime", "bin", "java.exe");
                string javaExe = null;

                if (File.Exists(runtimeJavaw))
                {
                    javaExe = runtimeJavaw;
                }
                else if (File.Exists(runtimeJava))
                {
                    javaExe = runtimeJava;
                }
                else if (File.Exists(@"C:\Windows\System32\javaw.exe"))
                {
                    javaExe = @"C:\Windows\System32\javaw.exe";
                }
                else
                {
                    javaExe = "javaw.exe"; // Fallback to PATH
                }

                // 3. Resolve classpath & library directory
                string libDir = Path.Combine(appDir, "lib");
                if (!Directory.Exists(libDir))
                {
                    libDir = Path.Combine(appDir, "..", "lib");
                }

                if (!Directory.Exists(libDir) || Directory.GetFiles(libDir, "*.jar").Length == 0)
                {
                    string err = "Application library directory or JAR files missing: " + libDir;
                    LogError(err, null);
                    MessageBox.Show(err + "\n\nLog: " + logFile, "BosSingKaraokePC Startup Error", MessageBoxButtons.OK, MessageBoxIcon.Error);
                    return;
                }

                string classpath = Path.Combine(libDir, "*");
                string cleanAppDir = appDir.TrimEnd('\\', '/');

                // 4. Configure ProcessStartInfo with unique launch GUID and explicit appDir system property
                ProcessStartInfo psi = new ProcessStartInfo();
                psi.FileName = javaExe;
                psi.Arguments = string.Format("-Xms128m -Xmx1024m -Dsun.java2d.d3d=false -Dsun.java2d.noddraw=true -Dbossing.app.dir=\"{0}\" -Dbossing.launch.guid={1} -cp \"{2}\" com.example.midikaraokeplayer.desktop.MainKt", cleanAppDir, launchGuid, classpath);
                psi.WorkingDirectory = appDir;
                psi.UseShellExecute = false;
                psi.CreateNoWindow = true;

                Process process = Process.Start(psi);
                if (process == null)
                {
                    string err = "Failed to launch Java process: " + javaExe;
                    LogError(err, null);
                    MessageBox.Show(err + "\n\nLog: " + logFile, "BosSingKaraokePC Startup Error", MessageBoxButtons.OK, MessageBoxIcon.Error);
                    return;
                }

                // 5. Monitor startup handshake using GUID-specific readiness file (15 second timeout)
                int timeoutMs = 15000;
                int pollIntervalMs = 200;
                int elapsedMs = 0;
                bool isReady = false;

                while (elapsedMs < timeoutMs)
                {
                    if (File.Exists(readyFile))
                    {
                        try
                        {
                            string content = File.ReadAllText(readyFile);
                            if (content != null && content.Contains("READY") && content.Contains(launchGuid))
                            {
                                isReady = true;
                                try { File.Delete(readyFile); } catch { }
                                try { if (File.Exists(tmpFile)) File.Delete(tmpFile); } catch { }
                                break;
                            }
                        }
                        catch { }
                    }

                    if (process.HasExited)
                    {
                        int exitCode = process.ExitCode;
                        if (exitCode != 0)
                        {
                            string err = string.Format("Java process terminated prematurely with Exit Code {0}.", exitCode);
                            LogError(err, null);
                            MessageBox.Show(err + "\n\nLog: " + logFile, "BosSingKaraokePC Startup Error", MessageBoxButtons.OK, MessageBoxIcon.Error);
                            try { if (File.Exists(readyFile)) File.Delete(readyFile); } catch { }
                            try { if (File.Exists(tmpFile)) File.Delete(tmpFile); } catch { }
                            return;
                        }
                        break;
                    }

                    Thread.Sleep(pollIntervalMs);
                    elapsedMs += pollIntervalMs;
                }

                if (!isReady && !process.HasExited)
                {
                    // Handshake timed out, but JVM is still running
                    LogError("Startup handshake warning: MainKt initialization exceeded 15s timeout for launch GUID: " + launchGuid, null);
                    try { if (File.Exists(readyFile)) File.Delete(readyFile); } catch { }
                    try { if (File.Exists(tmpFile)) File.Delete(tmpFile); } catch { }
                }
            }
            catch (Exception ex)
            {
                LogError("Unhandled launcher exception: " + ex.Message, ex);
                MessageBox.Show("Error launching BosSingKaraokePC:\n" + ex.Message + "\n\nLog: " + logFile,
                    "BosSingKaraokePC Startup Error", MessageBoxButtons.OK, MessageBoxIcon.Error);
                try { if (File.Exists(readyFile)) File.Delete(readyFile); } catch { }
                try { if (File.Exists(tmpFile)) File.Delete(tmpFile); } catch { }
            }
        }
    }
}
