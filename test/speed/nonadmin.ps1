# অ্যাডমিন নয় এমন ব্যবহারকারীও কি sparse চিহ্ন বসাতে পারে (অ্যাপ সাধারণ অধিকারে চলে)
$pw = 'Sdm!' + [guid]::NewGuid().ToString('N').Substring(0, 10)
$sec = ConvertTo-SecureString $pw -AsPlainText -Force
New-LocalUser -Name sdmtest -Password $sec | Out-Null
Add-LocalGroupMember -Group Users -Member sdmtest
New-Item -ItemType Directory -Force C:\sdmtest | Out-Null
icacls C:\sdmtest /grant 'sdmtest:(OI)(CI)F' | Out-Null
$cred = New-Object System.Management.Automation.PSCredential('sdmtest', $sec)
$cmd = '/c (whoami /groups | findstr /c:"S-1-5-32-544" || echo not-admin) > out.txt & type nul > f.bin & fsutil sparse setflag f.bin >> out.txt 2>&1 & fsutil sparse queryflag f.bin >> out.txt 2>&1'
Start-Process cmd.exe -ArgumentList $cmd -Credential $cred -WorkingDirectory C:\sdmtest -Wait
Get-Content C:\sdmtest\out.txt | ForEach-Object { "RESULT non-admin: $_" }
