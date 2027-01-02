; SmartDM: আনইনস্টলের সময় অটোস্টার্ট এন্ট্রি মুছে ফেলা
!macro customUnInstall
  DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "SmartDM"
  ${ifNot} ${isUpdated}
    nsExec::Exec '"$SYSDIR\netsh.exe" advfirewall firewall delete rule name="SmartDM Phone Link"'
    Pop $0
  ${endIf}
!macroend

; আপডেটে exe-র পথ একই থাকে, তাই Windows আইকন ক্যাশ থেকে পুরনো লোগোই দেখাতে থাকে।
; শর্টকাটকে আলাদা নামের আইকন ফাইল দেখালে Windows নতুনটা পড়ে। লোগো আবার বদলালে ফাইলের নামও বদলাতে হবে।
!macro customInstall
  ; "ফোন থেকে লিংক": Windows-এর প্রশ্নে Cancel চাপলে বা Wi-Fi "Public" ধরা থাকলে ফোন পিসি পায় না।
  ; আগের আটকানোর নিয়ম থাকলে সেটাই জেতে, তাই SmartDM.exe-র পুরনো নিয়ম মুছে একটা অনুমতি:
  ; শুধু পোর্ট 6801, শুধু একই নেটওয়ার্ক থেকে। কোড ছাড়া সার্ভার কিছু নেয় না।
  nsExec::Exec '"$SYSDIR\netsh.exe" advfirewall firewall delete rule name=all dir=in program="$appExe"'
  Pop $0
  nsExec::Exec '"$SYSDIR\netsh.exe" advfirewall firewall add rule name="SmartDM Phone Link" dir=in action=allow program="$appExe" protocol=TCP localport=6801 remoteip=localsubnet profile=any enable=yes'
  Pop $0
  ; কাছের যন্ত্র যেন এই পিসিকে খুঁজে পায়
  nsExec::Exec '"$SYSDIR\netsh.exe" advfirewall firewall add rule name="SmartDM Phone Link" dir=in action=allow program="$appExe" protocol=UDP localport=6803 remoteip=localsubnet profile=any enable=yes'
  Pop $0
  ; "ডিভাইস অ্যাক্সেস": ব্যবহারকারী চালু করলে তবেই অ্যাপ এই পোর্টে শোনে
  nsExec::Exec '"$SYSDIR\netsh.exe" advfirewall firewall add rule name="SmartDM Phone Link" dir=in action=allow program="$appExe" protocol=TCP localport=6804 remoteip=localsubnet profile=any enable=yes'
  Pop $0
  nsExec::Exec '"$SYSDIR\netsh.exe" advfirewall firewall add rule name="SmartDM Phone Link" dir=in action=allow program="$appExe" protocol=UDP localport=6805 remoteip=localsubnet profile=any enable=yes'
  Pop $0
  ${if} ${FileExists} "$newDesktopLink"
    CreateShortCut "$newDesktopLink" "$appExe" "" "$INSTDIR\resources\smartdm-bolt.ico" 0 "" "" "${APP_DESCRIPTION}"
    WinShell::SetLnkAUMI "$newDesktopLink" "${APP_ID}"
  ${endIf}
  ${if} ${FileExists} "$newStartMenuLink"
    CreateShortCut "$newStartMenuLink" "$appExe" "" "$INSTDIR\resources\smartdm-bolt.ico" 0 "" "" "${APP_DESCRIPTION}"
    WinShell::SetLnkAUMI "$newStartMenuLink" "${APP_ID}"
  ${endIf}
  ClearErrors
  System::Call 'shell32::SHChangeNotify(i, i, i, i) v (0x08000000, 0, 0, 0)'
  nsExec::Exec '"$SYSDIR\ie4uinit.exe" -show'
  Pop $0
!macroend
