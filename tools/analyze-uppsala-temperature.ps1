$ErrorActionPreference='Stop'
$data=Get-Content (Join-Path $PSScriptRoot '../docs/research/uppsala-hourly-smhi.json') -Raw | ConvertFrom-Json
$zone=[TimeZoneInfo]::FindSystemTimeZoneById('W. Europe Standard Time')
$rows=foreach($v in $data.value) { if($v.quality -ne 'G') { continue }; $utc=[DateTimeOffset]::FromUnixTimeMilliseconds($v.date); $local=[TimeZoneInfo]::ConvertTime($utc,$zone); [PSCustomObject]@{Day=$local.ToString('yyyy-MM-dd');Hour=$local.Hour;Temp=[double]::Parse($v.value,[Globalization.CultureInfo]::InvariantCulture)} }
$days=@{}
foreach($g in ($rows | Group-Object Day)) {
 $d=[DateTime]::ParseExact($g.Name,'yyyy-MM-dd',$null)
 $samples=@($g.Group); $daytime=@($samples | Where-Object {$_.Hour -ge 8 -and $_.Hour -le 16})
 if($samples.Count -eq 24 -and $daytime.Count -eq 9) {
  # Trapezoidal mean over 08:00–16:00 (half weight at each endpoint).
  $sum=($daytime | Measure-Object Temp -Sum).Sum
  $edge=($daytime | Where-Object {$_.Hour -eq 8 -or $_.Hour -eq 16} | Measure-Object Temp -Sum).Sum
  $days[$g.Name]=@{Mean24=($samples | Measure-Object Temp -Average).Average;MeanDay=($sum-$edge/2)/8;Date=$d}
 }
}
$pairs=@(foreach($key in ($days.Keys | Sort-Object)) { $today=$days[$key]; $previousKey=$today.Date.AddDays(-1).ToString('yyyy-MM-dd'); if($days.ContainsKey($previousKey)) { $previous=$days[$previousKey]; [PSCustomObject]@{Date=$key;Delta24=$today.Mean24-$previous.Mean24;DeltaDay=$today.MeanDay-$previous.MeanDay} } })
function Median($a) { if ($a.Count % 2 -eq 1) { return $a[[int][Math]::Floor($a.Count/2)] }; return ($a[$a.Count/2-1]+$a[$a.Count/2])/2 }
function Stats($pairs) {
 $a=@($pairs | ForEach-Object {[Math]::Abs($_.Delta24)} | Sort-Object); $b=@($pairs | ForEach-Object {[Math]::Abs($_.DeltaDay)} | Sort-Object)
 [PSCustomObject]@{Pairs=$pairs.Count;MedianAbs24=(Median $a);MedianAbs08to16=(Median $b);DifferenceAtLeast1=@($pairs | Where-Object {[Math]::Abs($_.DeltaDay-$_.Delta24) -ge 1}).Count;DayAtLeast2But24Below1=@($pairs | Where-Object {[Math]::Abs($_.DeltaDay) -ge 2 -and [Math]::Abs($_.Delta24) -lt 1}).Count}
}
Stats $pairs
Stats @($pairs | Where-Object {$_.Date -ge '2026-09-01'})
$pairs | Sort-Object {[Math]::Abs($_.DeltaDay-$_.Delta24)} -Descending | Select-Object -First 6 | Format-Table
"Observation span: $($rows[0].Day) to $($rows[-1].Day)"
$pairs | ConvertTo-Json | Set-Content (Join-Path $PSScriptRoot '../docs/research/uppsala-temperature-comparison-results.json')

