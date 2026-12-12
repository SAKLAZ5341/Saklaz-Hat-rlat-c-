; Saklaz Hatırlatıcı – Windows kurulum dosyası (Inno Setup 6)
#define AppVersion GetEnv("APP_VERSION")
#if AppVersion == ""
  #define AppVersion "1.0.0"
#endif

[Setup]
AppId={{6B0F3C1E-5A2D-4C8B-9E31-5A7B2C9D4E10}
AppName=Saklaz Hatırlatıcı
AppVersion={#AppVersion}
AppPublisher=Saklaz
DefaultDirName={localappdata}\Programs\SaklazHatirlatici
DefaultGroupName=Saklaz Hatırlatıcı
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
OutputDir=out
OutputBaseFilename=SaklazHatirlatici-Kurulum
SetupIconFile=src\logo.ico
UninstallDisplayIcon={app}\SaklazHatirlatici.exe
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
CloseApplications=force

[Languages]
Name: "turkish"; MessagesFile: "compiler:Languages\Turkish.isl"

[Tasks]
Name: "desktopicon"; Description: "Masaüstüne kısayol koy"; GroupDescription: "Kısayollar:"

[Files]
Source: "publish\SaklazHatirlatici.exe"; DestDir: "{app}"; Flags: ignoreversion

[Icons]
Name: "{group}\Saklaz Hatırlatıcı"; Filename: "{app}\SaklazHatirlatici.exe"
Name: "{userdesktop}\Saklaz Hatırlatıcı"; Filename: "{app}\SaklazHatirlatici.exe"; Tasks: desktopicon

[Registry]
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: string; ValueName: "SaklazHatirlatici"; ValueData: """{app}\SaklazHatirlatici.exe"" --baslangic"; Flags: uninsdeletevalue

[Run]
Filename: "{app}\SaklazHatirlatici.exe"; Description: "Saklaz Hatırlatıcı'yı şimdi aç"; Flags: nowait postinstall skipifsilent

[UninstallRun]
Filename: "taskkill"; Parameters: "/im SaklazHatirlatici.exe /f"; Flags: runhidden; RunOnceId: "KapatUygulama"
