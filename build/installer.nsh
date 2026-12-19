; SmartDM: আনইনস্টলের সময় অটোস্টার্ট এন্ট্রি মুছে ফেলা
!macro customUnInstall
  DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "SmartDM"
!macroend
