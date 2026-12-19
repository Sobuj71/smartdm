<# : SmartDM Android signing key setup (double-click this file)
@echo off
title SmartDM signing key
set "PSModulePath="
powershell -NoProfile -ExecutionPolicy Bypass -Command "$f='%~f0'; iex ([IO.File]::ReadAllText($f))"
echo.
pause
goto :EOF
#>

# ---------------------------------------------------------------
# Makes one permanent signing key for the SmartDM Android app and
# helps you put it in GitHub as two secrets. Nothing is sent
# anywhere by this script; you paste the values into GitHub yourself.
# ---------------------------------------------------------------
$ErrorActionPreference = 'Stop'
$test = $env:SMARTDM_KEY_TEST -eq '1'
$secretsPage = 'https://github.com/Sobuj71/smartdm/settings/secrets/actions/new'
if ($test) { $dir = Join-Path $env:RUNNER_TEMP 'SmartDM-signing-key' }
else { $dir = Join-Path ([Environment]::GetFolderPath('MyDocuments')) 'SmartDM-signing-key' }
$pfx = Join-Path $dir 'smartdm-signing.pfx'
$pwFile = Join-Path $dir 'password.txt'
New-Item -ItemType Directory -Force -Path $dir | Out-Null

Write-Host ''
Write-Host '==============================================' -ForegroundColor Cyan
Write-Host '   SmartDM Android - permanent signing key' -ForegroundColor Cyan
Write-Host '==============================================' -ForegroundColor Cyan
Write-Host ''

if ((Test-Path $pfx) -and (Test-Path $pwFile)) {
    Write-Host 'A key already exists in:' -ForegroundColor Yellow
    Write-Host "   $dir" -ForegroundColor Yellow
    Write-Host 'Using that same key (no new key is made).' -ForegroundColor Yellow
    $pw = (Get-Content $pwFile -Raw).Trim()
} else {
    $chars = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'.ToCharArray()
    $bytes = New-Object byte[] 28
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $pw = -join ($bytes | ForEach-Object { $chars[$_ % $chars.Length] })

    Write-Host 'Making the key...'
    $cert = New-SelfSignedCertificate -Subject 'CN=SmartDM, O=Mohammadia Digital, L=Satkhira, C=BD' `
        -Type CodeSigningCert -KeyAlgorithm RSA -KeyLength 3072 -HashAlgorithm SHA256 `
        -KeyExportPolicy Exportable -NotAfter (Get-Date).AddYears(50) `
        -CertStoreLocation 'Cert:\CurrentUser\My' -FriendlyName 'smartdm'
    $sec = ConvertTo-SecureString $pw -AsPlainText -Force
    Export-PfxCertificate -Cert $cert -FilePath $pfx -Password $sec | Out-Null
    try { Remove-Item ('Cert:\CurrentUser\My\' + $cert.Thumbprint) -DeleteKey } catch { }
    Set-Content -Path $pwFile -Value $pw -Encoding ASCII
    $readme = @(
        'SmartDM Android signing key',
        '',
        'smartdm-signing.pfx  = the key',
        'password.txt         = its password',
        '',
        'Keep a copy of this whole folder somewhere safe (Google Drive, USB stick).',
        'If it is lost, phones cannot update SmartDM; everyone must uninstall and install again.',
        'Never send these files or the password to anyone, and never paste them into a chat.',
        '',
        'GitHub secrets that use it (repository Settings > Secrets and variables > Actions):',
        '  SMARTDM_KEYSTORE_B64       = the key as text (the setup file copies it for you)',
        '  SMARTDM_KEYSTORE_PASSWORD  = the password in password.txt'
    )
    Set-Content -Path (Join-Path $dir 'README.txt') -Value $readme -Encoding ASCII
    Write-Host 'Key made and saved in:' -ForegroundColor Green
    Write-Host "   $dir" -ForegroundColor Green
}

$b64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes($pfx))
if ($test) {
    Write-Host ("TEST MODE: key ready, text length " + $b64.Length)
    return
}

Write-Host ''
Write-Host 'STEP 1 of 2' -ForegroundColor Cyan
Write-Host 'GitHub opens in your browser at "New repository secret".'
Write-Host '  Name:   SMARTDM_KEYSTORE_B64'
Write-Host '  Secret: press Ctrl+V (the key is already copied)'
Write-Host '  Then press "Add secret".'
Set-Clipboard -Value $b64
Start-Process $secretsPage
Read-Host 'When you have pressed "Add secret", press Enter here'

Write-Host ''
Write-Host 'STEP 2 of 2' -ForegroundColor Cyan
Write-Host 'GitHub opens "New repository secret" again.'
Write-Host '  Name:   SMARTDM_KEYSTORE_PASSWORD'
Write-Host '  Secret: press Ctrl+V (the password is already copied)'
Write-Host '  Then press "Add secret".'
Set-Clipboard -Value $pw
Start-Process $secretsPage
Read-Host 'When you have pressed "Add secret", press Enter here'

Set-Clipboard -Value ' '
Write-Host ''
Write-Host 'Done. The folder with the key opens now.' -ForegroundColor Green
Write-Host 'Copy that whole folder to Google Drive or a USB stick and keep it safe.' -ForegroundColor Yellow
Write-Host 'Do not send it, or the password, to anyone.' -ForegroundColor Yellow
Start-Process explorer.exe $dir
