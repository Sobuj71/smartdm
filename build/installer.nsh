; SmartDM: আনইনস্টলের সময় অটোস্টার্ট এন্ট্রি মুছে ফেলা
!macro customUnInstall
  DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "SmartDM"
!macroend

; আপডেটে exe-র পথ একই থাকে, তাই Windows আইকন ক্যাশ থেকে পুরনো লোগোই দেখাতে থাকে।
; শর্টকাটকে আলাদা নামের আইকন ফাইল দেখালে Windows নতুনটা পড়ে। লোগো আবার বদলালে ফাইলের নামও বদলাতে হবে।
!macro customInstall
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
