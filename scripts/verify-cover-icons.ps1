param([string]$ProjectRoot = (Split-Path -Parent $PSScriptRoot))
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName PresentationCore
$res=Join-Path $ProjectRoot 'app\src\main\res'
$android='http://schemas.android.com/apk/res/android'
function Assert([bool]$Condition,[string]$Message) { if(-not $Condition){throw $Message} }
function Read-Png([string]$Path,[int]$Size) {
    Assert (Test-Path -LiteralPath $Path) "Missing $Path"
    $bitmap=[System.Windows.Media.Imaging.BitmapDecoder]::Create([uri]$Path,[System.Windows.Media.Imaging.BitmapCreateOptions]::PreservePixelFormat,[System.Windows.Media.Imaging.BitmapCacheOption]::OnLoad).Frames[0]
    Assert ($bitmap.PixelWidth -eq $Size -and $bitmap.PixelHeight -eq $Size) "Wrong dimensions: $Path (expected ${Size}x$Size)"
    return [System.Windows.Media.Imaging.FormatConvertedBitmap]::new($bitmap,[System.Windows.Media.PixelFormats]::Bgra32,$null,0)
}
function Alpha-At($Bitmap,[int]$X,[int]$Y) {
    $data=New-Object byte[] 4
    $Bitmap.CopyPixels([System.Windows.Int32Rect]::new($X,$Y,1,1),$data,4,0)
    return $data[3]
}
[xml]$manifest=Get-Content -Raw -LiteralPath (Join-Path $ProjectRoot 'app\src\main\AndroidManifest.xml')
[xml]$themes=Get-Content -Raw -LiteralPath (Join-Path $res 'values\themes.xml')
[xml]$themes31=Get-Content -Raw -LiteralPath (Join-Path $res 'values-v31\themes.xml')
[xml]$themes27=Get-Content -Raw -LiteralPath (Join-Path $res 'values-v27\themes.xml')
$lightNavBase=@($themes.resources.style.item|Where-Object {$_.name -eq "android:windowLightNavigationBar"})
Assert ($lightNavBase.Count -eq 0) "API 26 must not reference windowLightNavigationBar"
$launch27=@($themes27.resources.style|Where-Object {$_.name -eq "Theme.BluetoothDisable.LaunchWindow"})
Assert ($launch27.Count -eq 1) "Missing Android 8.1+ starting-window theme"
$lightNav27=@($launch27[0].item|Where-Object {$_.name -eq "android:windowLightNavigationBar"})
Assert ($lightNav27.Count -eq 1 -and $lightNav27[0].'#text' -eq "@bool/launch_splash_light_bars") "Light navigation bars must be API 27+"
$startup=@($themes31.resources.style|Where-Object {$_.name -eq "Theme.BluetoothDisable.Startup"})
Assert ($startup.Count -eq 1) "Missing Android 12+ startup theme"
$placeholder=@($startup[0].item | Where-Object {$_.name -eq 'android:windowSplashScreenAnimatedIcon'})
Assert ($placeholder.Count -eq 1 -and $placeholder[0].'#text' -eq "@drawable/launch_splash_placeholder") "System splash must not show a masked logo"
$defaultLogo=Join-Path $res 'drawable-nodpi\launch_logo_default.png'
$null=Read-Png $defaultLogo 512
Assert ((Get-FileHash -LiteralPath $defaultLogo).Hash -eq (Get-FileHash -LiteralPath (Join-Path $ProjectRoot 'app\src\main\ic_launcher-playstore.png')).Hash) "Default splash differs from source artwork"
$densities=@{mdpi=1.0;hdpi=1.5;xhdpi=2.0;xxhdpi=3.0;xxxhdpi=4.0}
foreach($style in 'calculator','notes','calendar','gallery'){
    $title=$style.Substring(0,1).ToUpperInvariant()+$style.Substring(1)
    $prefix="ic_launcher_$style"
    $alias=@($manifest.manifest.application.'activity-alias' | Where-Object {$_.GetAttribute('name',$android) -like "*.LauncherAlias$title"})
    Assert ($alias.Count -eq 1) "Missing or duplicate alias: $style"
    Assert ($alias[0].GetAttribute('icon',$android) -eq "@mipmap/$prefix") "Wrong alias icon: $style"
    Assert ($alias[0].GetAttribute('roundIcon',$android) -eq "@mipmap/${prefix}_round") "Wrong round alias icon: $style"
    $theme=@($themes.resources.style|Where-Object {$_.name -eq "Theme.BluetoothDisable.Cover.$title"})
    Assert ($theme.Count -eq 1) "Missing splash theme: $style"
    Assert ($theme[0].parent -eq "Theme.BluetoothDisable.Startup") "Cover must inherit the unmasked startup theme: $style"
    $splashPath=Join-Path $res "drawable-nodpi\launch_logo_$style.png"
    $null=Read-Png $splashPath 192
    Assert ((Get-FileHash -LiteralPath $splashPath).Hash -eq (Get-FileHash -LiteralPath (Join-Path $res "mipmap-xxxhdpi\$prefix.png")).Hash) "Wrong full splash logo: $style"
    foreach($suffix in '', '_round'){
        [xml]$adaptive=Get-Content -Raw -LiteralPath (Join-Path $res "mipmap-anydpi-v26\$prefix$suffix.xml")
        Assert ($adaptive.'adaptive-icon'.background.GetAttribute('drawable',$android) -eq "@mipmap/${prefix}_background") "Wrong background: $style"
        Assert ($adaptive.'adaptive-icon'.foreground.GetAttribute('drawable',$android) -eq "@mipmap/${prefix}_foreground") "Wrong foreground: $style"
        Assert ($adaptive.'adaptive-icon'.monochrome.GetAttribute('drawable',$android) -eq "@drawable/cover_${style}_monochrome") "Wrong monochrome: $style"
    }
    [xml]$mono=Get-Content -Raw -LiteralPath (Join-Path $res "drawable\cover_${style}_monochrome.xml")
    Assert ($mono.vector.GetAttribute('viewportWidth',$android) -eq '108' -and $mono.vector.GetAttribute('viewportHeight',$android) -eq '108') "Invalid monochrome viewport: $style"
    foreach($d in $densities.Keys){
        $n=[int](108*$densities[$d]);$legacy=[int](48*$densities[$d])
        $folder=Join-Path $res "mipmap-$d"
        $bg=Read-Png (Join-Path $folder "${prefix}_background.png") $n
        $fg=Read-Png (Join-Path $folder "${prefix}_foreground.png") $n
        $data=New-Object byte[] ($n*$n*4);$bg.CopyPixels($data,$n*4,0)
        for($i=3;$i -lt $data.Length;$i+=4){Assert ($data[$i] -eq 255) "Non-opaque background: $style $d"}
        Assert ((Alpha-At $fg 0 0) -eq 0) "Foreground corner not transparent: $style $d"
        Assert ((Alpha-At $fg ([int]($n/2)) ([int]($n/2))) -eq 255) "Foreground center not opaque: $style $d"
        foreach($suffix in '', '_round'){$bmp=Read-Png (Join-Path $folder "$prefix$suffix.png") $legacy;Assert ((Alpha-At $bmp 0 0) -eq 0) "Legacy corner not transparent: $style $d"}
    }
    Write-Output "PASS $style – adaptive references, alias, splash and all five densities"
}
