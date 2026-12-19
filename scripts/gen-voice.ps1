# 文件位置：scripts/gen-voice.ps1
# 作用：用 Windows 自带的语音（OneCore 声音，例如中文 Huihui / Yaoyao / Kangkang，英文 Zira / Aria / David）
#      把录音清单 app/src/main/assets/voice/lines.tsv 里的每一句录成音频，
#      存到 app/src/main/assets/voice/zh/<编号>.m4a 和 voice/en/<编号>.m4a，然后重新打包应用即可。
#      已经录好的会跳过；改了讲解文字后先运行 python scripts/extract_voice_lines.py 再运行本脚本。
# 用法（在仓库根目录，Windows PowerShell 5.1）：
#   powershell -ExecutionPolicy Bypass -File scripts\gen-voice.ps1            # 中英文都录
#   powershell -ExecutionPolicy Bypass -File scripts\gen-voice.ps1 -Lang en   # 只录英文
#   可选：-ZhVoice "Huihui" -EnVoice "Zira" 指定声音（名字里包含这个词即可）；-Wav 不压缩，直接存 .wav
# 中文声音要先装：Windows 设置 → 时间和语言 → 语言和区域 → 中文（简体）→ 语言选项 → 语音 → 下载。

param(
  [string]$Lang = "all",
  [string]$ZhVoice = "",
  [string]$EnVoice = "",
  [switch]$Wav,
  [switch]$List
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$tsv = Join-Path $root "app\src\main\assets\voice\lines.tsv"
$outRoot = Join-Path $root "app\src\main\assets\voice"
$tmpDir = Join-Path $env:TEMP "qlr-voice"
New-Item -ItemType Directory -Force -Path $tmpDir | Out-Null

Add-Type -AssemblyName System.Runtime.WindowsRuntime
[Windows.Media.SpeechSynthesis.SpeechSynthesizer, Windows.Media.SpeechSynthesis, ContentType = WindowsRuntime] | Out-Null
[Windows.Storage.StorageFile, Windows.Storage, ContentType = WindowsRuntime] | Out-Null
[Windows.Media.Transcoding.MediaTranscoder, Windows.Media.Transcoding, ContentType = WindowsRuntime] | Out-Null
[Windows.Media.MediaProperties.MediaEncodingProfile, Windows.Media.MediaProperties, ContentType = WindowsRuntime] | Out-Null

# ---- 等待 WinRT 异步操作（PowerShell 5.1 没有 await）
$asTaskOp = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
$asTaskAction = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncAction' })[0]
$asTaskActionProgress = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncActionWithProgress`1' })[0]

function Await($op, [Type]$resultType) {
  $t = $asTaskOp.MakeGenericMethod($resultType).Invoke($null, @($op))
  $t.Wait(-1) | Out-Null
  return $t.Result
}
function AwaitActionProgress($op, [Type]$progressType) {
  $t = $asTaskActionProgress.MakeGenericMethod($progressType).Invoke($null, @($op))
  $t.Wait(-1) | Out-Null
}

$all = [Windows.Media.SpeechSynthesis.SpeechSynthesizer]::AllVoices
if ($List) {
  $all | ForEach-Object { "{0} | {1} | {2}" -f $_.DisplayName, $_.Language, $_.Gender }
  exit 0
}

function Pick-Voice([string]$langPrefix, [string]$want) {
  $cands = @($all | Where-Object { $_.Language -like "$langPrefix*" })
  if ($want) { $hit = $cands | Where-Object { $_.DisplayName -like "*$want*" } | Select-Object -First 1; if ($hit) { return $hit } }
  # 优先女声（给孩子听更柔和）
  $f = $cands | Where-Object { $_.Gender -eq 'Female' } | Select-Object -First 1
  if ($f) { return $f }
  return $cands | Select-Object -First 1
}

$voices = @{}
if ($Lang -eq "all" -or $Lang -eq "zh") {
  $v = Pick-Voice "zh-CN" $ZhVoice
  if ($v) { $voices["zh"] = $v } else { Write-Warning "没有找到中文（zh-CN）声音：请先在 Windows 设置里下载中文语音，中文这次跳过。" }
}
if ($Lang -eq "all" -or $Lang -eq "en") {
  $v = Pick-Voice "en-US" $EnVoice
  if ($v) { $voices["en"] = $v } else { Write-Warning "没有找到英文（en-US）声音，英文这次跳过。" }
}
if ($voices.Count -eq 0) { exit 1 }
foreach ($k in $voices.Keys) { Write-Host ("{0}: {1}" -f $k, $voices[$k].DisplayName) }

$encProfile = [Windows.Media.MediaProperties.MediaEncodingProfile]::CreateM4a([Windows.Media.MediaProperties.AudioEncodingQuality]::Medium)
$transcoder = New-Object Windows.Media.Transcoding.MediaTranscoder

$lines = Get-Content -LiteralPath $tsv -Encoding UTF8
$done = 0; $skipped = 0; $failed = 0
foreach ($line in $lines) {
  $parts = $line -split "`t", 3
  if ($parts.Count -lt 3) { continue }
  $lg = $parts[0]; $key = $parts[1]; $text = $parts[2]
  if (-not $voices.ContainsKey($lg)) { continue }
  $dir = Join-Path $outRoot $lg
  New-Item -ItemType Directory -Force -Path $dir | Out-Null
  $m4a = Join-Path $dir "$key.m4a"
  $wavOut = Join-Path $dir "$key.wav"
  if ((Test-Path $m4a) -or (Test-Path $wavOut)) { $skipped++; continue }
  try {
    $synth = New-Object Windows.Media.SpeechSynthesis.SpeechSynthesizer
    $synth.Voice = $voices[$lg]
    # 给孩子听：稍慢一点
    try { $synth.Options.SpeakingRate = 0.9 } catch {}
    $stream = Await ($synth.SynthesizeTextToStreamAsync($text)) ([Windows.Media.SpeechSynthesis.SpeechSynthesisStream])
    $tmpWav = Join-Path $tmpDir "$lg-$key.wav"
    $fs = [System.IO.File]::Create($tmpWav)
    $src = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($stream)
    $src.CopyTo($fs)
    $fs.Close(); $src.Close(); $stream.Dispose(); $synth.Dispose()
    $ok = $false
    if (-not $Wav) {
      try {
        $inFile = Await ([Windows.Storage.StorageFile]::GetFileFromPathAsync($tmpWav)) ([Windows.Storage.StorageFile])
        $folder = Await ([Windows.Storage.StorageFolder]::GetFolderFromPathAsync($dir)) ([Windows.Storage.StorageFolder])
        $outFile = Await ($folder.CreateFileAsync("$key.m4a", [Windows.Storage.CreationCollisionOption]::ReplaceExisting)) ([Windows.Storage.StorageFile])
        $prep = Await ($transcoder.PrepareFileTranscodeAsync($inFile, $outFile, $encProfile)) ([Windows.Media.Transcoding.PrepareTranscodeResult])
        if ($prep.CanTranscode) {
          AwaitActionProgress ($prep.TranscodeAsync()) ([double])
          $ok = $true
        } else {
          Remove-Item -LiteralPath $m4a -ErrorAction SilentlyContinue
          Write-Warning "无法压缩 $key（$($prep.FailureReason)），改存 wav"
        }
      } catch {
        Remove-Item -LiteralPath $m4a -ErrorAction SilentlyContinue
        Write-Warning "压缩失败 $key：$($_.Exception.Message)，改存 wav"
      }
    }
    if (-not $ok) { Copy-Item -LiteralPath $tmpWav -Destination $wavOut -Force }
    Remove-Item -LiteralPath $tmpWav -ErrorAction SilentlyContinue
    $done++
    if ($done % 20 -eq 0) { Write-Host "已录 $done 句..." }
  } catch {
    $failed++
    Write-Warning "录音失败 [$lg] $text ：$($_.Exception.Message)"
  }
}
Write-Host "完成：新录 $done 句，跳过已有 $skipped 句，失败 $failed 句。"
