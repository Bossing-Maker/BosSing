using System;
using System.Drawing;
using System.IO;
using System.Windows.Forms;
using System.Diagnostics;

namespace BosSingKaraokeInstaller
{
    public class InstallerForm : Form
    {
        private Label lblTitle;
        private Label lblDescription;
        private Label lblDest;
        private TextBox txtDest;
        private Button btnBrowse;
        private CheckBox chkDesktopShortcut;
        private CheckBox chkLaunchNow;
        private ProgressBar progressBar;
        private Button btnInstall;
        private Button btnCancel;

        public InstallerForm()
        {
            this.Text = "BosSingKaraokePC Setup";
            this.Size = new Size(540, 380);
            this.StartPosition = FormStartPosition.CenterScreen;
            this.FormBorderStyle = FormBorderStyle.FixedDialog;
            this.MaximizeBox = false;
            this.BackColor = Color.FromArgb(8, 11, 18);
            this.ForeColor = Color.FromArgb(232, 237, 245);
            this.Font = new Font("Segoe UI", 9.5f, FontStyle.Regular);

            InitComponents();
        }

        private void InitComponents()
        {
            lblTitle = new Label();
            lblTitle.Text = "🎤 BosSingKaraokePC — Setup Wizard";
            lblTitle.Font = new Font("Segoe UI", 13f, FontStyle.Bold);
            lblTitle.ForeColor = Color.FromArgb(0, 191, 255);
            lblTitle.Location = new Point(20, 20);
            lblTitle.Size = new Size(480, 30);
            this.Controls.Add(lblTitle);

            lblDescription = new Label();
            lblDescription.Text = "This wizard will install BosSingKaraokePC onto your PC/laptop.\nGuests will be able to connect and reserve songs via smartphone Web Remote!";
            lblDescription.ForeColor = Color.FromArgb(143, 156, 174);
            lblDescription.Location = new Point(20, 55);
            lblDescription.Size = new Size(480, 40);
            this.Controls.Add(lblDescription);

            lblDest = new Label();
            lblDest.Text = "Destination Folder:";
            lblDest.ForeColor = Color.FromArgb(0, 245, 160);
            lblDest.Location = new Point(20, 110);
            lblDest.Size = new Size(480, 20);
            this.Controls.Add(lblDest);

            string defaultPath = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Programs", "BosSingKaraokePC");
            txtDest = new TextBox();
            txtDest.Text = defaultPath;
            txtDest.Location = new Point(20, 135);
            txtDest.Size = new Size(390, 26);
            txtDest.BackColor = Color.FromArgb(14, 19, 32);
            txtDest.ForeColor = Color.White;
            this.Controls.Add(txtDest);

            btnBrowse = new Button();
            btnBrowse.Text = "Browse...";
            btnBrowse.Location = new Point(415, 133);
            btnBrowse.Size = new Size(85, 28);
            btnBrowse.BackColor = Color.FromArgb(22, 29, 46);
            btnBrowse.ForeColor = Color.White;
            btnBrowse.FlatStyle = FlatStyle.Flat;
            btnBrowse.Click += (s, e) => {
                using (FolderBrowserDialog fbd = new FolderBrowserDialog())
                {
                    fbd.SelectedPath = txtDest.Text;
                    if (fbd.ShowDialog() == DialogResult.OK)
                    {
                        txtDest.Text = Path.Combine(fbd.SelectedPath, "BosSingKaraokePC");
                    }
                }
            };
            this.Controls.Add(btnBrowse);

            chkDesktopShortcut = new CheckBox();
            chkDesktopShortcut.Text = "Create a Desktop shortcut icon";
            chkDesktopShortcut.Checked = true;
            chkDesktopShortcut.ForeColor = Color.FromArgb(232, 237, 245);
            chkDesktopShortcut.Location = new Point(20, 175);
            chkDesktopShortcut.Size = new Size(480, 25);
            this.Controls.Add(chkDesktopShortcut);

            chkLaunchNow = new CheckBox();
            chkLaunchNow.Text = "Launch BosSing Karaoke Player after installation";
            chkLaunchNow.Checked = true;
            chkLaunchNow.ForeColor = Color.FromArgb(232, 237, 245);
            chkLaunchNow.Location = new Point(20, 205);
            chkLaunchNow.Size = new Size(480, 25);
            this.Controls.Add(chkLaunchNow);

            progressBar = new ProgressBar();
            progressBar.Location = new Point(20, 245);
            progressBar.Size = new Size(480, 20);
            progressBar.Visible = false;
            this.Controls.Add(progressBar);

            btnCancel = new Button();
            btnCancel.Text = "Cancel";
            btnCancel.Location = new Point(400, 285);
            btnCancel.Size = new Size(100, 34);
            btnCancel.BackColor = Color.FromArgb(22, 29, 46);
            btnCancel.ForeColor = Color.White;
            btnCancel.FlatStyle = FlatStyle.Flat;
            btnCancel.Click += (s, e) => { this.Close(); };
            this.Controls.Add(btnCancel);

            btnInstall = new Button();
            btnInstall.Text = "Install Now 🚀";
            btnInstall.Location = new Point(285, 285);
            btnInstall.Size = new Size(105, 34);
            btnInstall.BackColor = Color.FromArgb(0, 191, 255);
            btnInstall.ForeColor = Color.FromArgb(8, 11, 18);
            btnInstall.Font = new Font("Segoe UI", 9.5f, FontStyle.Bold);
            btnInstall.FlatStyle = FlatStyle.Flat;
            btnInstall.Click += BtnInstall_Click;
            this.Controls.Add(btnInstall);
        }

        private void BtnInstall_Click(object sender, EventArgs e)
        {
            string destDir = txtDest.Text.Trim();
            if (string.IsNullOrEmpty(destDir))
            {
                MessageBox.Show("Please choose an installation folder.", "Installation Error", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                return;
            }

            btnInstall.Enabled = false;
            btnBrowse.Enabled = false;
            progressBar.Visible = true;
            progressBar.Value = 20;

            try
            {
                if (!Directory.Exists(destDir))
                {
                    Directory.CreateDirectory(destDir);
                }

                // Copy application files from installer directory or source payload
                string sourceDir = AppDomain.CurrentDomain.BaseDirectory;
                CopyDirectory(sourceDir, destDir);
                progressBar.Value = 70;

                string exePath = Path.Combine(destDir, "BosSingKaraokePC.exe");
                if (!File.Exists(exePath))
                {
                    exePath = Path.Combine(destDir, "BosSingKaraoke.exe");
                }

                // Create Desktop Shortcuts
                if (chkDesktopShortcut.Checked)
                {
                    string desktopDir = Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory);
                    CreateShortcut(Path.Combine(desktopDir, "BosSingKaraokePC.lnk"), exePath, destDir);
                    CreateShortcut(Path.Combine(desktopDir, "BosSing Karaoke Player.lnk"), exePath, destDir);
                }

                // Create Start Menu Shortcut
                string startMenuDir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.StartMenu), "Programs", "BosSingKaraokePC");
                if (!Directory.Exists(startMenuDir)) Directory.CreateDirectory(startMenuDir);
                CreateShortcut(Path.Combine(startMenuDir, "BosSingKaraokePC.lnk"), exePath, destDir);

                // Best-effort Windows Firewall inbound rule for Web Remote (TCP 8080)
                ConfigureWebRemoteFirewallRule();

                progressBar.Value = 100;
                MessageBox.Show("✅ BosSingKaraokePC installed successfully!", "Installation Complete", MessageBoxButtons.OK, MessageBoxIcon.Information);

                if (chkLaunchNow.Checked && File.Exists(exePath))
                {
                    Process.Start(new ProcessStartInfo(exePath) { WorkingDirectory = destDir });
                }

                this.Close();
            }
            catch (Exception ex)
            {
                MessageBox.Show("Installation failed:\n" + ex.Message, "Error", MessageBoxButtons.OK, MessageBoxIcon.Error);
                btnInstall.Enabled = true;
                btnBrowse.Enabled = true;
            }
        }

        private void CopyDirectory(string source, string dest)
        {
            foreach (string file in Directory.GetFiles(source))
            {
                string fileName = Path.GetFileName(file);
                // Don't copy the setup installer into the target directory
                if (fileName.IndexOf("Setup", StringComparison.OrdinalIgnoreCase) >= 0 || fileName.IndexOf("Installer", StringComparison.OrdinalIgnoreCase) >= 0)
                    continue;

                File.Copy(file, Path.Combine(dest, fileName), true);
            }

            foreach (string dir in Directory.GetDirectories(source))
            {
                string dirName = Path.GetFileName(dir);
                if (string.Equals(dirName, "preview_unpacked", StringComparison.OrdinalIgnoreCase))
                    continue;

                string targetSubDir = Path.Combine(dest, dirName);
                if (!Directory.Exists(targetSubDir)) Directory.CreateDirectory(targetSubDir);
                CopyDirectory(dir, targetSubDir);
            }
        }

        private void CreateShortcut(string shortcutPath, string targetPath, string workingDir)
        {
            try
            {
                Type shellType = Type.GetTypeFromProgID("WScript.Shell");
                if (shellType != null)
                {
                    dynamic shell = Activator.CreateInstance(shellType);
                    dynamic shortcut = shell.CreateShortcut(shortcutPath);
                    shortcut.TargetPath = targetPath;
                    shortcut.WorkingDirectory = workingDir;
                    shortcut.Description = "BosSing Karaoke Player PC Host Edition";
                    shortcut.Save();
                }
            }
            catch { }
        }

        private void ConfigureWebRemoteFirewallRule()
        {
            try
            {
                string ruleName = "BosSingKaraokePC Web Remote (TCP 8080)";
                ProcessStartInfo delInfo = new ProcessStartInfo("netsh", "advfirewall firewall delete rule name=\"" + ruleName + "\"")
                {
                    CreateNoWindow = true,
                    UseShellExecute = false
                };
                using (Process delProc = Process.Start(delInfo))
                {
                    if (delProc != null) delProc.WaitForExit(3000);
                }

                ProcessStartInfo addInfo = new ProcessStartInfo("netsh", "advfirewall firewall add rule name=\"" + ruleName + "\" dir=in action=allow protocol=TCP localport=8080 profile=any")
                {
                    CreateNoWindow = true,
                    UseShellExecute = false
                };
                using (Process addProc = Process.Start(addInfo))
                {
                    if (addProc != null) addProc.WaitForExit(3000);
                }
            }
            catch { }
        }

        [STAThread]
        static void Main()
        {
            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);
            Application.Run(new InstallerForm());
        }
    }
}
