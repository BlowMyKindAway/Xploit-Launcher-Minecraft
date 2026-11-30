; Single-file installer for the prebuilt XploitLauncher distribution.
; Packed content = dist/XploitLauncher (exe + launcher jars/libraries + bundled JRE).
; Compile: ISCC.exe /DSourceDir=<dist\XploitLauncher> /DOutDir=<dist> xploit-dist.iss

#ifndef SourceDir
  #define SourceDir "..\..\dist\XploitLauncher"
#endif
#ifndef OutDir
  #define OutDir "..\..\dist"
#endif
; Version comes from launcher/gradle.properties via build_setup.ps1 (/DAppVer=...)
#ifndef AppVer
  #error AppVer is not defined - pass /DAppVer=<version> (use build_setup.ps1)
#endif

#define AppName "XploitLauncher"
#define AppExe "XploitLauncher.exe"
#define AppPublisher "XploitLauncher"

[Setup]
AppId={{7C4E1A52-3F9B-4D2E-9A18-5B6D0C3E7A41}
AppName={#AppName}
AppVersion={#AppVer}
VersionInfoVersion={#AppVer}
AppPublisher={#AppPublisher}
DefaultDirName={localappdata}\{#AppName}
DisableDirPage=auto
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir={#OutDir}
OutputBaseFilename={#AppName}-setup
SetupIconFile=resources\icons\icon.ico
UninstallDisplayIcon={app}\{#AppExe}
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern
ExtraDiskSpaceRequired=157286400

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"

[Files]
Source: "{#SourceDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{userprograms}\{#AppName}"; Filename: "{app}\{#AppExe}"
Name: "{autodesktop}\{#AppName}"; Filename: "{app}\{#AppExe}"; Tasks: desktopicon

[Run]
Filename: "{app}\{#AppExe}"; Description: "{cm:LaunchProgram,{#StringChange(AppName, '&', '&&')}}"; Flags: nowait postinstall skipifsilent
