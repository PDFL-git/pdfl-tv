; Installateur Windows de PDFL (Inno Setup) : installation sans droits administrateur,
; PDFL s'ouvre tout seul à la fin (aussi après une mise à jour depuis l'appli).
; Fabriqué par .github/workflows/pc.yml : iscc /DVersion=0.N /DSource=<dossier de l'appli> installateur.iss
#ifndef Version
  #define Version "0.0"
#endif
#ifndef JVersion
  #define JVersion "1.0.0"
#endif
; lancement par javaw.exe (signé) au lieu de PDFL.exe (non signé, bloqué par le Contrôle intelligent des applications)
#define Lanceur "{app}\runtime\bin\javaw.exe"
#define Options '-Djpackage.app-version=' + JVersion + ' -Dcompose.application.resources.dir=""{app}\app\resources"" -Dcompose.application.configure.swing.globals=true -Djna.encoding=UTF-8 -Dfile.encoding=UTF-8 -Dskiko.library.path=""{app}\app"" -cp ""{app}\app\*"" fr.pdfl.bureau.MainKt'
#ifndef Source
  #define Source "build\compose\binaries\main\app\PDFL"
#endif

[Setup]
AppId={{7C1F2D0E-5A4B-4E8C-9D3A-2B6F0C8E1A55}
AppName=PDFL TV
AppVersion={#Version}
AppVerName=PDFL TV {#Version}
AppPublisher=PDFL
DefaultDirName={localappdata}\Programs\PDFL
DisableDirPage=yes
DisableProgramGroupPage=yes
DisableReadyPage=yes
DisableFinishedPage=yes
PrivilegesRequired=lowest
OutputDir=sortie
OutputBaseFilename=pdfl-tv-pc-setup
SetupIconFile=icone.ico
UninstallDisplayIcon={app}\PDFL.ico
UninstallDisplayName=PDFL TV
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
; anciens raccourcis « PDFL » (l'appli s'appelle maintenant PDFL TV)
Type: files; Name: "{userprograms}\PDFL.lnk"
Type: files; Name: "{userdesktop}\PDFL.lnk"

[Files]
Source: "icone.ico"; DestDir: "{app}"; DestName: "PDFL.ico"; Flags: ignoreversion
Source: "{#Source}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[INI]
; numéro de version gardé à côté de l'appli : un raccourci épinglé à la barre des tâches garde, lui, l'ancien numéro
; dans sa ligne de commande (avant : « nouvelle version » proposée à chaque lancement par ce raccourci)
Filename: "{app}\version.ini"; Section: "PDFL"; Key: "version"; String: "{#JVersion}"

[Icons]
Name: "{userprograms}\PDFL TV"; Filename: "{#Lanceur}"; Parameters: "{#Options}"; WorkingDir: "{app}"; IconFilename: "{app}\PDFL.ico"
Name: "{userdesktop}\PDFL TV"; Filename: "{#Lanceur}"; Parameters: "{#Options}"; WorkingDir: "{app}"; IconFilename: "{app}\PDFL.ico"

[Run]
; PDFL s'ouvre à la fin de l'installation (fenêtre normale ou installation silencieuse de la mise à jour)
Filename: "{#Lanceur}"; Parameters: "{#Options}"; WorkingDir: "{app}"; Flags: nowait
