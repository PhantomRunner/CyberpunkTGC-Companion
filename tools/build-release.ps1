# Builds locally only. Never uploads an APK, a catalog, or a signing key.
[CmdletBinding()]
param(
    [string] $Catalog = 'local-assets/private',
    [switch] $InitializeKey,
    [switch] $Candidate
)
$ErrorActionPreference = 'Stop'
if (-not $IsWindows -and $PSVersionTable.PSVersion.Major -ge 6) {
    throw 'On Linux or macOS use the environment-based Gradle build described in README.'
}
$root = Split-Path -Parent $PSScriptRoot
$signing = Join-Path $root 'local-assets/signing'
$key = Join-Path $signing 'companion.p12'
$secretFile = Join-Path $signing 'password.dpapi'
$tool = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/keytool.exe' } else { 'keytool.exe' }
$oldPassword = $env:TCG_STORE_PASSWORD
$oldStore = $env:TCG_KEYSTORE
Push-Location -LiteralPath $root
try {
    if ($InitializeKey) {
        if ((Test-Path -LiteralPath $key) -or (Test-Path -LiteralPath $secretFile) -or $oldStore) {
            throw 'Signing material already exists. Refusing to replace it.'
        }
        [void][IO.Directory]::CreateDirectory($signing)
        $random = [byte[]]::new(36)
        $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
        try { $rng.GetBytes($random) } finally { $rng.Dispose() }
        $env:TCG_STORE_PASSWORD = [Convert]::ToBase64String($random)
        $secure = ConvertTo-SecureString -String $env:TCG_STORE_PASSWORD -AsPlainText -Force
        ConvertFrom-SecureString -SecureString $secure | Set-Content -LiteralPath $secretFile -Encoding ascii
        & $tool -genkeypair -keystore $key -storetype PKCS12 -alias companion -keyalg RSA -keysize 4096 -validity 12000 -dname 'CN=TCG Companion' -storepass:env TCG_STORE_PASSWORD -keypass:env TCG_STORE_PASSWORD
        if ($LASTEXITCODE) { throw 'Signing key generation failed.' }
    }
    if (-not $oldStore) {
        $encrypted = Get-Content -LiteralPath $secretFile -Raw
        $secure = ConvertTo-SecureString -String $encrypted.Trim()
        $env:TCG_STORE_PASSWORD = [Net.NetworkCredential]::new('', $secure).Password
        $env:TCG_KEYSTORE = $key
    }
    $arguments = @('--console=plain', '--max-workers=3', 'assembleRelease', "-PcatalogAssetsDir=$Catalog")
    if ($Candidate) { $arguments += '-PreleaseCandidate=true' }
    & .\gradlew.bat @arguments
    if ($LASTEXITCODE) { throw 'Gradle release build failed.' }
    $file = Join-Path $root 'app/build/outputs/apk/release/app-release.apk'
    $hash = (Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash.ToLowerInvariant()
    # Set-Content would end the line with CRLF. Then sha256sum on Linux cannot find the file.
    [IO.File]::WriteAllText("$file.sha256", "$hash  app-release.apk`n")
    Write-Output "SHA-256 $hash"
} finally {
    $env:TCG_STORE_PASSWORD = $oldPassword
    $env:TCG_KEYSTORE = $oldStore
    Pop-Location
}
