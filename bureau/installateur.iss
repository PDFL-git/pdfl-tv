; Installateur Windows de PDFL (Inno Setup) : installation sans droits administrateur,
; PDFL s'ouvre tout seul à la fin (aussi après une mise à jour depuis l'appli).
; Fabriqué par .github/workflows/pc.yml : iscc /DVersion=0.N /DSource=<dossier de l'appli> installateur.iss
#ifndef Version
  #define Version "0.0"
#endif
#ifndef Source
  #define Source "build\compose\binaries\main\app\PDFL"
#endif

[Setup]
AppId={{7C1F2D0E-5A4B-4E8C-9D3A-2B6F0C8E1A55}
AppName=PDFL
AppVersion={#Version}
AppVerName=PDFL {#Version}
AppPublisher=PDFL
DefaultDirName={localappdata}\Programs\PDFL
DisableDirPage=yes
DisableProgramGroupPage=yes
DisableReadyPage=yes
DisableFinishedPage=yes
PrivilegesRequired=lowest
OutputDir=sortie
OutputBaseFilename=pdfl-pc-setup
SetupIconFile=icone.ico
UninstallDisplayIcon={app}\PDFL.exe
UninstallDisplayName=PDFL
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
CloseApplications=force
RestartApplications=no

[Languages]
Name: "fr"; MessagesFile: "compiler:Languages\French.isl"

[InstallDelete]
; anciens fichiers de l'appli (une mise à jour repart d'un dossier propre)
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"

[Files]
Source: "{#Source}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{userprograms}\PDFL"; Filename: "{app}\PDFL.exe"
Name: "{userdesktop}\PDFL"; Filename: "{app}\PDFL.exe"

[Run]
; PDFL s'ouvre à la fin de l'installation (fenêtre normale ou installation silencieuse de la mise à jour)
Filename: "{app}\PDFL.exe"; Flags: nowait
