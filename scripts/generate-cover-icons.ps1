# Requires Windows PowerShell or pwsh on Windows with WPF available.
# Rebuild only Cover Mode launcher and splash bitmap resources from original PNGs.
param([string]$ProjectRoot = (Split-Path -Parent $PSScriptRoot))
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName PresentationCore
Add-Type -TypeDefinition @"
using System;
public static class CoverIconRaster {
    const int S = 432, W = 512;
    static double Clamp(double x, double lo, double hi) { return Math.Max(lo, Math.Min(hi,x)); }
    static double Smooth(double a, double b, double x) { double t=Clamp((x-a)/(b-a),0,1); return t*t*(3-2*t); }
    static byte Byte(double x) { return (byte)Math.Round(Clamp(x,0,255)); }
    static double Sample(byte[] d, int n, double x, double y, int c) {
        x=Clamp(x,0,n-1); y=Clamp(y,0,n-1);
        int x0=(int)x,y0=(int)y,x1=Math.Min(x0+1,n-1),y1=Math.Min(y0+1,n-1);
        double tx=x-x0,ty=y-y0;
        return (d[(y0*n+x0)*4+c]*(1-tx)+d[(y0*n+x1)*4+c]*tx)*(1-ty)
            +(d[(y1*n+x0)*4+c]*(1-tx)+d[(y1*n+x1)*4+c]*tx)*ty;
    }
    // Normalize source coordinates around the visible panel, not the transparent canvas.
    // Extend solid source pixels across the entire adaptive background. No rounded mask,
    // baked external shadow, transparent edge, or hard-coded white wrapper is carried over.
    public static byte[][] Adaptive(byte[] source, double cx, double cy, double scale, int top, int bottom) {
        var lo=new int[W];var hi=new int[W];
        for(int y=0;y<W;y++){
            lo[y]=W;hi[y]=-1;
            for(int x=0;x<W;x++) if(source[(y*W+x)*4+3]>=250) {
                if(x<lo[y])lo[y]=x;hi[y]=x;
            }
        }
        var bg=new byte[S*S*4];var fg=new byte[S*S*4];var art=new byte[S*S*4];
        for(int y=0;y<S;y++){
            double sy=Clamp(cy+(y-(S-1)/2.0)/scale,top,bottom);
            int iy=(int)Math.Round(sy);
            // Stay inside the actual opaque panel even at its old rounded corners.
            double left=lo[iy]+12,right=hi[iy]-12;
            if(right<=left)throw new Exception("Invalid opaque panel row "+iy);
            for(int x=0;x<S;x++){
                double sx=cx+(x-(S-1)/2.0)/scale;
                double clipped=Clamp(sx,left,right);
                double t=Clamp((sx-left)/(right-left),0,1);
                int p=(y*S+x)*4;
                // The center contains the unchanged source artwork. Outer margin allows
                // the OS mask and effects; fade the detail layer into the continued panel.
                double edge=Math.Max(Math.Abs(x-(S-1)/2.0),Math.Abs(y-(S-1)/2.0));
                double a=1-Smooth(144,192,edge);
                for(int c=0;c<3;c++){
                    double l=Sample(source,W,left,sy,c),r=Sample(source,W,right,sy,c);
                    double baseColor=l*(1-t)+r*t;
                    double detail=Sample(source,W,clipped,sy,c);
                    bg[p+c]=Byte(baseColor);fg[p+c]=Byte(detail);
                    art[p+c]=Byte(baseColor*(1-a)+detail*a); 
                }
                bg[p+3]=255;fg[p+3]=Byte(a*255);art[p+3]=255;
            }
        }
        return new byte[][]{bg,fg,art};
    }
    public static byte[] Resize(byte[] src,int n) {
        var result=new byte[n*n*4];
        for(int y=0;y<n;y++)for(int x=0;x<n;x++){
            double sx=(x+.5)*S/n-.5, sy=(y+.5)*S/n-.5;
            for(int c=0;c<4;c++)result[(y*n+x)*4+c]=Byte(Sample(src,S,sx,sy,c));
        }
        return result;
    }
    // Legacy files are the only launcher resources with a baked shape.
    // Splash artwork reuses the already normalized non-round icon.
    public static byte[] Masked(byte[] merged,int n,int mode,double occupancy) {
        var result=new byte[n*n*4];
        double diameter=n*occupancy;
        for(int y=0;y<n;y++)for(int x=0;x<n;x++){
            double dx=(x+.5-n/2.0)/(diameter/2.0),dy=(y+.5-n/2.0)/(diameter/2.0);
            double distance=mode==1?Math.Sqrt(dx*dx+dy*dy):Math.Pow(Math.Pow(Math.Abs(dx),4)+Math.Pow(Math.Abs(dy),4),.25);
            double a=Clamp((1-distance)*diameter/2.0+.5,0,1);
            if(a<=0)continue;
            double sx=(S-1)/2.0+dx*143.5,sy=(S-1)/2.0+dy*143.5;
            int p=(y*n+x)*4;
            for(int c=0;c<3;c++)result[p+c]=Byte(Sample(merged,S,sx,sy,c));
            result[p+3]=Byte(a*255);
        }
        return result;
    }
}
"@
function Save-Png([string]$Path,[byte[]]$Data,[int]$Size) {
    $dir=Split-Path -Parent $Path
    if(-not (Test-Path -LiteralPath $dir)){New-Item -ItemType Directory -Path $dir -Force|Out-Null}
    $bmp=[System.Windows.Media.Imaging.BitmapSource]::Create($Size,$Size,96,96,[System.Windows.Media.PixelFormats]::Bgra32,$null,$Data,$Size*4)
    $encoder=[System.Windows.Media.Imaging.PngBitmapEncoder]::new()
    $encoder.Frames.Add([System.Windows.Media.Imaging.BitmapFrame]::Create($bmp))
    $stream=[IO.File]::Create($Path)
    try{$encoder.Save($stream)}finally{$stream.Dispose()}
}
$source=Join-Path $ProjectRoot 'docs\covermode\icons\source'
$res=Join-Path $ProjectRoot 'app\src\main\res'
# Center, artwork scale, and opaque vertical range measured from the restored originals.
$styles=@(
    @{Name='calculator'; X=273.5; Y=273.5; Scale=.64; Top=72; Bottom=472},
    @{Name='notes'; X=254; Y=274; Scale=.64; Top=65; Bottom=478},
    @{Name='calendar'; X=272.5; Y=264.5; Scale=.64; Top=62; Bottom=465},
    @{Name='gallery'; X=254; Y=264.5; Scale=.67; Top=55; Bottom=473}
)
$densities=@(
    @{Name='mdpi';Factor=1.0},@{Name='hdpi';Factor=1.5},
    @{Name='xhdpi';Factor=2.0},@{Name='xxhdpi';Factor=3.0},@{Name='xxxhdpi';Factor=4.0}
)
foreach($style in $styles){
    $name=$style.Name
    $path=Join-Path $source "$name.png"
    $bitmap=[System.Windows.Media.Imaging.BitmapDecoder]::Create([uri]$path,[System.Windows.Media.Imaging.BitmapCreateOptions]::PreservePixelFormat,[System.Windows.Media.Imaging.BitmapCacheOption]::OnLoad).Frames[0]
    if($bitmap.PixelWidth -ne 512 -or $bitmap.PixelHeight -ne 512){throw "Unexpected original size: $path"}
    $bitmap=[System.Windows.Media.Imaging.FormatConvertedBitmap]::new($bitmap,[System.Windows.Media.PixelFormats]::Bgra32,$null,0)
    $pixels=New-Object byte[] (512*512*4)
    $bitmap.CopyPixels($pixels,2048,0)
    $layers=[CoverIconRaster]::Adaptive($pixels,$style.X,$style.Y,$style.Scale,$style.Top,$style.Bottom)
    foreach($density in $densities){
        $d=$density.Name;$layerSize=[int](108*$density.Factor);$legacySize=[int](48*$density.Factor)
        $mip=Join-Path $res "mipmap-$d"
        $prefix=Join-Path $mip "ic_launcher_$name"
        Save-Png "$($prefix)_background.png" ([CoverIconRaster]::Resize($layers[0],$layerSize)) $layerSize
        Save-Png "$($prefix)_foreground.png" ([CoverIconRaster]::Resize($layers[1],$layerSize)) $layerSize
        Save-Png "$prefix.png" ([CoverIconRaster]::Masked($layers[2],$legacySize,0,.92)) $legacySize
        Save-Png "$($prefix)_round.png" ([CoverIconRaster]::Masked($layers[2],$legacySize,1,.92)) $legacySize
    }
    $splashDir=Join-Path $res 'drawable-nodpi'
    if(-not (Test-Path -LiteralPath $splashDir)){ New-Item -ItemType Directory -Path $splashDir -Force | Out-Null }
    Copy-Item -LiteralPath (Join-Path $res "mipmap-xxxhdpi\ic_launcher_$name.png") -Destination (Join-Path $splashDir "launch_logo_$name.png") -Force
    Write-Output "Generated cover resources: $name"
}
# The default startup bitmap is the unchanged Play Store artwork, not an adaptive icon.
Copy-Item -LiteralPath (Join-Path $ProjectRoot 'app\src\main\ic_launcher-playstore.png') -Destination (Join-Path $res 'drawable-nodpi\launch_logo_default.png') -Force
