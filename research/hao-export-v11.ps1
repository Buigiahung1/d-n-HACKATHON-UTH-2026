$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.Drawing
$dest=Join-Path $PSScriptRoot ('audio-cache/print-'+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $dest | Out-Null
$ink='#08363e';$light='#effbf7';$mint='#b5f6dc';$green='#00695e'
function New-PageCanvas($width,$height,$color){
    $script:bitmap=[Drawing.Bitmap]::new($width,$height)
    $script:canvas=[Drawing.Graphics]::FromImage($bitmap)
    $canvas.Clear([Drawing.ColorTranslator]::FromHtml($color))
    $canvas.TextRenderingHint=[Drawing.Text.TextRenderingHint]::AntiAliasGridFit
    $canvas.InterpolationMode=[Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
}
function Write-PageText($text,$x,$y,$w,$size,$color,$bold=0){
    $t=[Net.WebUtility]::HtmlDecode(($text -replace '<br>',' ' -replace '<[^>]+>','')).Trim()
    $font=[Drawing.Font]::new('Segoe UI',[single]$size,[Drawing.FontStyle]$bold,[Drawing.GraphicsUnit]::Pixel)
    $brush=[Drawing.SolidBrush]::new([Drawing.ColorTranslator]::FromHtml($color))
    $height=[Math]::Ceiling($canvas.MeasureString($t,$font,[int]$w).Height)+8
    if($height+$y -gt $bitmap.Height){throw "Overflow $size $y"}
    $canvas.DrawString($t,$font,$brush,[Drawing.RectangleF]::new($x,$y,$w,$height))
    $font.Dispose();$brush.Dispose()
    return $height+$y
}
function Save-PageCanvas($id){
    $bitmap.Save("$dest/$id.jpg",[Drawing.Imaging.ImageFormat]::Jpeg)
    $bitmap.GetThumbnailImage(360,[int](360*$bitmap.Height/$bitmap.Width),$null,[IntPtr]::Zero).Save("$dest/$id.png",[Drawing.Imaging.ImageFormat]::Png)
    $canvas.Dispose();$bitmap.Dispose()
}
$html=Get-Content "$PSScriptRoot/slides-uth-v11.html" -Encoding UTF8 -Raw
$n=0
foreach($s in [regex]::Matches($html,'(?s)<section>(.*?)</section>')){
    $n++;New-PageCanvas 2400 1350 $ink
    $null=Write-PageText "ANTISCAM UTH    /    V11                                      $n    /    12" 135 76 2100 38 $mint 1
    $y=287
    if($s.Value.Contains('<img')){
        $image=[Drawing.Image]::FromFile("$PSScriptRoot/domain-evidence-v7.png")
        $scale=[Math]::Min(2200/$image.Width,1150/$image.Height)
        $w=[int]($image.Width*$scale)
        $canvas.DrawImage($image,[int]((2400-$w)/2),155,$w,[int]($image.Height*$scale))
        $image.Dispose()
    }
    foreach($p in [regex]::Matches($s.Value,'(?s)<(h1|h2|p|small)>(.*?)</\1>')){
        $kind=$p.Groups[1].Value;$v=$p.Groups[2].Value
        if($kind -like 'h*'){$y=(Write-PageText $v 130 $y 2130 108 $mint 1)+60}
        elseif($kind -eq 'small'){$y=Write-PageText $v 135 $y 2100 37 $mint}
        else{$y=(Write-PageText $v 135 $y 2100 60 $light)+30}
    }
    Save-PageCanvas $n
}
if($n -ne 12){throw 'Slide count'}
$html=Get-Content "$PSScriptRoot/poster-uth-v11.html" -Encoding UTF8 -Raw
New-PageCanvas 2970 4200 $light
$canvas.FillRectangle([Drawing.Brushes]::DarkSlateGray,0,0,2970,1100)
$null=Write-PageText 'ANTISCAM UTH   /   V11                          IT GOT TALENT   /   A01' 155 120 2700 55 $mint 1
$null=Write-PageText ([regex]::Match($html,'<h1>(.*?)</h1>').Groups[1].Value) 148 295 2640 180 $light 1
$null=Write-PageText ([regex]::Match($html,'<p>(.*?)</p>').Groups[1].Value) 155 825 2610 65 $light
$null=Write-PageText ([regex]::Match($html,'<aside>(.*?)</aside>').Groups[1].Value) 155 1210 2650 60 $green 1
$n=0
foreach($s in [regex]::Matches($html,'(?s)<section><h2>(.*?)</h2>(.*?)</section>')){
    $x=155+($n%2)*1380;$y=1510+1180*[Math]::Floor($n/2)
    $base=$y;$y=(Write-PageText $s.Groups[1].Value $x $y 1260 66 $green 1)+40
    if($n -eq 1){
        foreach($bar in [regex]::Matches($s.Value,'<label>(.*?)<meter .*?value="(.*?)"')){
            $y=Write-PageText $bar.Groups[1].Value $x $y 1260 50 $ink 1
            $canvas.FillRectangle([Drawing.Brushes]::LightGray,$x,$y,1180,60)
            $canvas.FillRectangle([Drawing.Brushes]::Teal,$x,$y,[int](1180*[double]$bar.Groups[2].Value),60)
            $y+=100
        }
        $y=Write-PageText ([regex]::Match($s.Value,'<small>(.*?)</small>').Groups[1].Value) $x $y 1260 49 $ink
    }else{$y=Write-PageText ($s.Groups[2].Value -replace '<p>',"`n`n") $x $y 1260 54 $ink}
    if($y -gt $base+1150){throw "Column $n overflow: $y"}
    $n++
}
if($n -ne 4){throw 'Missing section'}
$null=Write-PageText 'Hưng    /    Tân    /    Hào    /    Kim' 155 3900 2600 57 $green 1
$null=Write-PageText 'AntiScam UTH    ·    paired-policy-v11.json    ·    HUNG-V11.md    ·    17/12/2026' 155 4010 2600 44 $ink
Save-PageCanvas 0
node "$PSScriptRoot/hao-pdf-v11.cjs" $dest v11
if($LASTEXITCODE){throw 'PDF assembly failed'}
Write-Output $dest
