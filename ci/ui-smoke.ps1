# For a CI runner: start the tray, unlock it, run gitgate's verbs and gh through it, and sign with its key
# through the approval window. Run against the JVM under the tracing agent, then against the native library.
param([Parameter(Mandatory)][ValidateSet('jvm','native')][string]$Name, [string]$Pass = 'trialpassphrase')
$ErrorActionPreference = 'Stop'
$root = (Get-Location).Path
$out = (New-Item -ItemType Directory -Force "build\smoke\$Name").FullName
$repo = "$root\build\trialrepo"
$homeDir = "$env:USERPROFILE\leasegate\gitgate"
Add-Type -AssemblyName System.Windows.Forms, System.Drawing
$shell = New-Object -ComObject WScript.Shell
if ($Name -eq 'jvm') {
    $env:JAVA_TOOL_OPTIONS = "-agentlib:native-image-agent=config-output-dir=$($root -replace '\\','/')/build/agent/{pid},config-write-period-secs=5 --enable-native-access=ALL-UNNAMED"
    $java = (Get-Command java).Source
    $gate = @{ Exe = $java; Pre = @('-jar', "$root\app\target\gitgate.jar") }
    $gh = @{ Exe = $java; Pre = @('-jar', "$root\cli\target\gitgate-cli.jar", 'gh') }
} else {
    $dll = "-Xjr:native.path=$root\build\native\gitgate.dll"
    $gate = @{ Exe = "$root\app\target\jr\release\gitgate.exe"; Pre = @($dll) }
    $gh = @{ Exe = "$root\cli\target\jr\release\gh.exe"; Pre = @($dll) }
}
function Shot($label) {
    $b = [System.Windows.Forms.SystemInformation]::VirtualScreen
    $bmp = New-Object System.Drawing.Bitmap $b.Width, $b.Height
    [System.Drawing.Graphics]::FromImage($bmp).CopyFromScreen($b.Location, [System.Drawing.Point]::Empty, $b.Size)
    $bmp.Save("$out\$label.png")
}
function Type-In($keys) { $null = $shell.AppActivate($app.Id); Start-Sleep -Milliseconds 700; [System.Windows.Forms.SendKeys]::SendWait($keys) }
function Launch($label, $exe, $argv, $dir = $root) {
    $s = @{ FilePath = $exe; ArgumentList = ($argv | ForEach-Object { if ($_ -match "\s") { "`"$_`"" } else { $_ } }); PassThru = $true; WorkingDirectory = $dir
            RedirectStandardOutput = "$out\$label.out.txt"; RedirectStandardError = "$out\$label.err.txt" }
    $p = Start-Process @s
    $null = $p.Handle   # without it ExitCode is lost
    $p
}
# Waits for a process, answering any approval window it raises.
function Finish($label, $p) {
    if (-not $p.WaitForExit(8000)) {
        Shot "$label-approval"; Type-In '{F2}'
        if (-not $p.WaitForExit(4000)) { Shot "$label-after-f2"; Type-In "$Pass{ENTER}" }
        if (-not $p.WaitForExit(30000)) { Shot "$label-stuck"; $p.Kill(); throw "$label did not finish" }
    }
    $text = "$(Get-Content "$out\$label.out.txt" -Raw)$(Get-Content "$out\$label.err.txt" -Raw)"
    "--- $label (exit $($p.ExitCode))"; $text
}
function Verb($label, [string[]]$argv, $expect, $tool = $gate, $code = 0, $dir = $root) {
    $p = Launch $label $tool.Exe ($tool.Pre + $argv) $dir
    $r = Finish $label $p
    $r | Write-Host
    if ($null -ne $code -and $p.ExitCode -ne $code) { throw "$label exited $($p.ExitCode), not $code" }
    if (($r -join "`n") -notmatch $expect) { throw "$label did not say: $expect" }
}

$s = @{ FilePath = $gate.Exe; ArgumentList = ($gate.Pre | ForEach-Object { "`"$_`"" }); PassThru = $true; RedirectStandardOutput = "$out\tray.out.txt"; RedirectStandardError = "$out\tray.err.txt" }
$app = Start-Process @s
try {
    Start-Sleep 12; Shot '1-unlock'
    Type-In "$Pass{ENTER}"
    Start-Sleep 10; Shot '2-unlocked'
    Verb 'status' @('status') 'trial\s+Trial\s+ssh: gate\s+key: SHA256:\S+\s+token: yes'
    Verb 'pubkey' @('pubkey', 'trial') 'ssh-ed25519'
    Verb 'which' @('which', $repo) 'answer\s+: trial'
    Verb 'assign' @('assign', 'trial', $repo) 'is trial'
    Verb 'audit' @('audit', $repo) 'repositories carry'
    Verb 'hook' @('hook', 'pre-commit') '.*' -dir $repo
    Verb 'setup' @('setup') 'set'
    Verb 'setup-undo' @('setup', '--undo') 'undone'
    Verb 'gh-version' @('--version') 'gh version' -tool $gh -dir $repo
    # a token that is no token: GitHub's 401 shows the whole path through the gate to the real gh ran
    Verb 'gh-api' @('api', 'user') '401|Bad credentials' -tool $gh -code $null -dir $repo
    # a field makes it a write, which the approval window must pass
    Verb 'gh-write' @('api', 'user', '-f', 'bio=x') '401|Bad credentials' -tool $gh -code $null -dir $repo
    Verb 'usage' @('usage', '--refresh') '.*'
    Verb 'usage-central' @('usage', '--central') 'Maven Central'
    Verb 'usage-json' @('usage', '--json') '"central"\s*:'

    $env:SSH_AUTH_SOCK = '//./pipe/leasegate-gitgate-agent'
    $listed = "$(& "$env:SystemRoot\System32\OpenSSH\ssh-add.exe" -L)"
    "ssh-add -L (names no GitHub host, so gets no key): $listed"
    if ($listed -match 'ssh-ed25519') { throw 'a key was offered to a program that names no GitHub host' }
    # gitgate offers a key only to a command line that names git@github.com: sign a file of that name
    Set-Content "$out\git@github.com" 'trial'
    $p = Launch 'sign' "$env:SystemRoot\System32\OpenSSH\ssh-keygen.exe" @('-Y', 'sign', '-n', 'trial', '-f', "$homeDir\keys\trial.pub", 'git@github.com') $out
    Finish 'sign' $p | Write-Host
    if (-not (Test-Path "$out\git@github.com.sig")) { throw 'no signature' }
    'signed through the approval window'
    # last: the usage window takes the focus that the approval windows above are answered through
    Verb 'usage-show' @('usage', '--show', '--central') '.*'
    Start-Sleep 5; Shot '8-usage-window'
} finally {
    Shot '9-end'
    if (-not $app.HasExited) { Stop-Process -Id $app.Id -Force }
    '--- tray'; Get-Content "$out\tray.out.txt", "$out\tray.err.txt" -ErrorAction SilentlyContinue | Select-Object -First 60
}
$bad = Select-String -Path "$out\*.err.txt" -Pattern 'Unsupported\w*Error|Exception in thread|Missing\w*RegistrationError|NoSuchMethodError|ClassNotFoundException|UnsatisfiedLinkError|NoClassDefFoundError|^\s+at \S+\(.*\)'
if ($bad) { $bad | Select-Object -First 20; throw 'errors on stderr' }
exit 0   # ssh-add leaves 1 behind when it lists nothing, which is what is wanted
