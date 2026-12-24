# Saves only the rate limit numbers from the Claude Code status line input, then runs the original command.
# Usage: statusline_bridge.ps1 <target file> [original command...]
# ASCII only: Windows PowerShell 5.1 reads scripts without a BOM in the ANSI code page.
$target = $args[0]
$buffer = New-Object IO.MemoryStream
[Console]::OpenStandardInput().CopyTo($buffer)
$bytes = $buffer.ToArray()

try {
    $limits = ([Text.Encoding]::UTF8.GetString($bytes) | ConvertFrom-Json).rate_limits
    $saved = [ordered]@{ at = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds() }
    foreach ($name in 'five_hour', 'seven_day') {
        $limit = $limits.$name
        if ($null -ne $limit.used_percentage -and $null -ne $limit.resets_at) {
            $saved[$name] = [ordered]@{ used_percentage = $limit.used_percentage; resets_at = $limit.resets_at }
        }
    }
    if ($saved.Count -gt 1) {
        $temp = "$target.$PID"
        [IO.File]::WriteAllText($temp, ($saved | ConvertTo-Json -Compress))
        Move-Item -LiteralPath $temp -Destination $target -Force -ErrorAction Stop
    }
} catch {
    if ($temp) { Remove-Item -LiteralPath $temp -Force -ErrorAction SilentlyContinue }
}

if ($args.Count -lt 2) { exit 0 }
$start = New-Object Diagnostics.ProcessStartInfo $args[1]
$start.UseShellExecute = $false
$start.RedirectStandardInput = $true
$start.Arguments = ($args | Select-Object -Skip 2 | ForEach-Object {
    '"' + ($_ -replace '(\\*)"', '$1$1\"' -replace '(\\+)$', '$1$1') + '"'
}) -join ' '
# .NET Framework writes the BOM of the console encoding into the new process before any input.
if ([Console]::InputEncoding.GetPreamble().Length) {
    try { [Console]::InputEncoding = New-Object Text.UTF8Encoding $false } catch [IO.IOException] { }
}
$process = [Diagnostics.Process]::Start($start)
try {
    $process.StandardInput.BaseStream.Write($bytes, 0, $bytes.Length)
    $process.StandardInput.Close()
} catch [IO.IOException] {
}
$process.WaitForExit()
exit $process.ExitCode
