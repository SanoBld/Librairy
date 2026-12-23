; Windows installer (Inno Setup) of every app of the suite.
; Compiled by .github/workflows/build-desktop.yml, once per app, after ./gradlew :apps:<id>:desktop:createDistributable
;
; Environment: APP_ID (clock), APP_NAME (Horloge), APP_UUID (windowsUuid of app.properties),
;              APP_VERSION (1.2.0-beta), APP_VERSION_NUM (1.2.0), APP_ARCH (x64 or arm64)
;
; Installed for the current user (no admin prompt), so a silent update never stops on a UAC window.

#define MyAppId GetEnv("APP_ID")
#define MyAppName GetEnv("APP_NAME")
#if MyAppId == "" || MyAppName == ""
  #error APP_ID and APP_NAME are needed
#endif
#define MyAppFolder "..\apps\" + MyAppId + "\desktop"
#define MyAppExeName MyAppName + ".exe"
#define MyAppVersion GetEnv("APP_VERSION")
#define MyAppArch GetEnv("APP_ARCH")
#if MyAppArch == ""
  #define MyAppArch "x64"
#endif
#if MyAppVersion == ""
  #define MyAppVersion "0.0.0-dev"
#endif
; Numbers only (5.1.0 for 5.1.0-beta): Windows needs it for the "File version" of the installer
#define MyAppVersionNum GetEnv("APP_VERSION_NUM")
#if MyAppVersionNum == ""
  #define MyAppVersionNum "0.0.0"
#endif
#define MyAppUrl "https://github.com/SanoBld/Librairy"
#define MyAppYear GetDateTimeString('yyyy', '', '')

[Setup]
; Never changes for an app, so a new version updates the old one in place
AppId={{{#GetEnv("APP_UUID")}}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppVerName={#MyAppName} {#MyAppVersion}
AppPublisher=SanoBld
AppPublisherURL={#MyAppUrl}
AppSupportURL={#MyAppUrl}/issues
AppUpdatesURL={#MyAppUrl}/releases
AppCopyright=Copyright (C) {#MyAppYear} SanoBld. Free software under the GNU GPL v3.
AppContact={#MyAppUrl}/issues
UninstallDisplayName={#MyAppName}
DefaultDirName={autopf}\Librairy\{#MyAppName}
DefaultGroupName=Librairy
UninstallDisplayIcon={app}\{#MyAppExeName}
#if MyAppArch == "arm64"
OutputBaseFilename={#MyAppName}-Setup-arm64
#else
OutputBaseFilename={#MyAppName}-Setup
#endif
OutputDir=installer_output
Compression=lzma
SolidCompression=yes
SetupIconFile={#MyAppFolder}\icons\icon.ico
WizardStyle=modern
DisableProgramGroupPage=yes
; Per-user install by default (no admin rights); the person can still pick "all users" in the dialog
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog
CloseApplications=yes
RestartApplications=yes
; Details tab of the installer's properties
VersionInfoDescription={#MyAppName} installer
VersionInfoCompany=SanoBld
VersionInfoCopyright=Copyright (C) {#MyAppYear} SanoBld
VersionInfoProductName={#MyAppName}
VersionInfoVersion={#MyAppVersionNum}
VersionInfoTextVersion={#MyAppVersion}
VersionInfoProductVersion={#MyAppVersionNum}
VersionInfoProductTextVersion={#MyAppVersion}
#if MyAppArch == "arm64"
ArchitecturesInstallIn64BitMode=arm64
ArchitecturesAllowed=arm64
#else
ArchitecturesInstallIn64BitMode=x64compatible
ArchitecturesAllowed=x64compatible
#endif

[Languages]
Name: "english";           MessagesFile: "compiler:Default.isl"
Name: "french";            MessagesFile: "compiler:Languages\French.isl"
Name: "spanish";           MessagesFile: "compiler:Languages\Spanish.isl"
Name: "german";            MessagesFile: "compiler:Languages\German.isl"
Name: "italian";           MessagesFile: "compiler:Languages\Italian.isl"
Name: "portuguese";        MessagesFile: "compiler:Languages\Portuguese.isl"
Name: "japanese";          MessagesFile: "compiler:Languages\Japanese.isl"
Name: "russian";           MessagesFile: "compiler:Languages\Russian.isl"
Name: "arabic";            MessagesFile: "compiler:Languages\Arabic.isl"
; Chinese (Simplified) is not bundled with Inno Setup: left out.

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"

[Files]
Source: "{#MyAppFolder}\build\compose\binaries\main\app\{#MyAppName}\*"; DestDir: "{app}"; Flags: recursesubdirs createallsubdirs ignoreversion

[Icons]
Name: "{group}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; AppUserModelID: "SanoBld.Librairy.{#MyAppId}"
Name: "{group}\{cm:UninstallProgram,{#MyAppName}}"; Filename: "{uninstallexe}"
Name: "{autodesktop}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; Tasks: desktopicon

[Run]
; Normal install: "Launch" tick box on the last page
Filename: "{app}\{#MyAppExeName}"; Description: "{cm:LaunchProgram,{#MyAppName}}"; Flags: nowait postinstall skipifsilent
; Silent update started by the app: the app closed itself first, so open it again when done
Filename: "{app}\{#MyAppExeName}"; Flags: nowait; Check: WizardSilent
