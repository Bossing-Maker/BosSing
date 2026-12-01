Place the Windows 64-bit (x64) Un4seen BASS and BASSMIDI DLLs in this folder:
  - bass.dll      (from https://www.un4seen.com/bass.html — Win64 x64)
  - bassmidi.dll  (from https://www.un4seen.com/bass.html#addons — Win64 x64)

Gradle (`installDist` / `packageExe`) will automatically bundle them alongside `rust_core.dll`.
At runtime, if both DLLs are present, toggling "Synthesizer Engine" to BASSMIDI HD in
Settings -> Audio & Vocals switches playback to native Win64 BASSMIDI synthesis.
If the DLLs are absent, BosSingKaraokePC safely falls back to RustySynth + WASAPI.
