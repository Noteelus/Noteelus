; The Windows installer of Noteelus, made by NSIS from the app folder that
; tools/installer/build-windows.sh puts together on the Mac.
;
;   makensis /DAPPDIR=<folder holding Noteelus.exe> /DVERSION=1.0.0 /DOUTFILE=<installer.exe> noteelus.nsi
;
; It asks nothing: it installs for the current user (no administrator password), adds the start
; menu and desktop shortcuts, and starts the app. The notes are in %APPDATA%\Noteelus and are never
; touched by an update. The uninstaller asks whether to keep them, and keeps them unless told not to.

Unicode true
!include "MUI2.nsh"
!include "FileFunc.nsh"
!insertmacro GetParameters
!insertmacro GetOptions

!define APP "Noteelus"
!define UNINSTALL_KEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\${APP}"
!define PROGID "Noteelus.Document"
!ifndef VERSION
  !define VERSION "1.0.0"
!endif
!ifndef OUTFILE
  !define OUTFILE "Noteelus-${VERSION}-windows.exe"
!endif
!ifndef APPDIR
  !error "Give the app folder: /DAPPDIR=<folder holding Noteelus.exe>"
!endif

Name "${APP}"
BrandingText "${APP} ${VERSION}"
OutFile "${OUTFILE}"
InstallDir "$LOCALAPPDATA\Programs\${APP}"
InstallDirRegKey HKCU "Software\${APP}" "InstallDir"
RequestExecutionLevel user
SetCompressor /SOLID lzma
AutoCloseWindow true
ShowInstDetails nevershow
ShowUninstDetails nevershow

; The script also compiles on the Mac (LC_ALL=en_US.UTF-8 makensis ...), where paths take a /
!ifdef NSIS_WIN32_MAKENSIS
  !define SEP "\"
!else
  !define SEP "/"
!endif
; makensis works from the folder of this script
!define ICON "..${SEP}..${SEP}composeApp${SEP}icons${SEP}noteelus.ico"

!define MUI_ICON "${ICON}"
!define MUI_UNICON "${ICON}"
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "English"
!insertmacro MUI_LANGUAGE "French"

LangString CloseApp ${LANG_ENGLISH} "Noteelus is open. Close it to go on with the installation."
; The box is Windows's own, and its retry button is not named the same on every Windows
; (« Réessayer », « Recommencer »): the text names no button
LangString CloseApp ${LANG_FRENCH} "Noteelus est ouvert. Fermez-le pour continuer l'installation."
LangString KeepData ${LANG_ENGLISH} "Keep your notes and settings on this computer?$\n$\nYes: they stay, and a later install finds them again.$\nNo: they are deleted."
LangString KeepData ${LANG_FRENCH} "Garder vos notes et vos réglages sur cet ordinateur ?$\n$\nOui : ils restent, et une prochaine installation les retrouvera.$\nNon : ils sont supprimés."
LangString ConfirmDelete ${LANG_ENGLISH} "Your notes will be deleted for good and cannot be recovered. Delete them?"
LangString ConfirmDelete ${LANG_FRENCH} "Vos notes seront supprimées définitivement et ne pourront pas être récupérées. Les supprimer ?"

; Windows keeps the program file of a running app locked: opening it for writing fails while
; Noteelus runs. Wait briefly on startup (for in-app updates that exit right after launching),
; then prompt if Noteelus is still open (or wait up to 30s when running silently).
!macro WaitUntilClosed
  !define ID ${__LINE__}
  StrCpy $1 0
  StrCpy $2 10
  IfSilent 0 wait_loop_${ID}
  StrCpy $2 60
  wait_loop_${ID}:
    IfFileExists "$INSTDIR\${APP}.exe" 0 free_${ID}
    ClearErrors
    FileOpen $0 "$INSTDIR\${APP}.exe" a
    IfErrors 0 closed_${ID}
    IntOp $1 $1 + 1
    IntCmp $1 $2 0 wait_sleep_${ID} retry_${ID}
  wait_sleep_${ID}:
    Sleep 500
    Goto wait_loop_${ID}
  retry_${ID}:
    IfFileExists "$INSTDIR\${APP}.exe" 0 free_${ID}
    ClearErrors
    FileOpen $0 "$INSTDIR\${APP}.exe" a
    IfErrors 0 closed_${ID}
    IfSilent stop_${ID}
    MessageBox MB_RETRYCANCEL|MB_ICONEXCLAMATION "$(CloseApp)" IDRETRY retry_${ID}
  stop_${ID}:
    SetErrorLevel 2
    Abort
  closed_${ID}:
    FileClose $0
  free_${ID}:
  !undef ID
!macroend

!macro RegisterOpenWithExt ext
  WriteRegStr HKCU "Software\Classes\Applications\${APP}.exe\SupportedTypes" "${ext}" ""
  WriteRegStr HKCU "Software\Classes\${ext}\OpenWithProgids" "${PROGID}" ""
  WriteRegStr HKCU "Software\${APP}\Capabilities\FileAssociations" "${ext}" "${PROGID}"
!macroend

!macro UnregisterOpenWithExt ext
  DeleteRegValue HKCU "Software\Classes\${ext}\OpenWithProgids" "${PROGID}"
!macroend

Section "Install"
  !insertmacro WaitUntilClosed

  ; An update leaves no file of the older version behind
  RMDir /r "$INSTDIR\app"
  RMDir /r "$INSTDIR\runtime"

  SetOutPath "$INSTDIR"
  File /r "${APPDIR}${SEP}*.*"
  WriteUninstaller "$INSTDIR\Uninstall.exe"

  CreateShortcut "$SMPROGRAMS\${APP}.lnk" "$INSTDIR\${APP}.exe"
  CreateShortcut "$DESKTOP\${APP}.lnk" "$INSTDIR\${APP}.exe"

  WriteRegStr HKCU "Software\${APP}" "InstallDir" "$INSTDIR"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "DisplayName" "${APP}"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "DisplayVersion" "${VERSION}"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "Publisher" "Melanoxy"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "DisplayIcon" "$INSTDIR\${APP}.exe"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${UNINSTALL_KEY}" "UninstallString" '"$INSTDIR\Uninstall.exe"'
  WriteRegStr HKCU "${UNINSTALL_KEY}" "QuietUninstallString" '"$INSTDIR\Uninstall.exe" /S'
  WriteRegDWORD HKCU "${UNINSTALL_KEY}" "NoModify" 1
  WriteRegDWORD HKCU "${UNINSTALL_KEY}" "NoRepair" 1

  ; Non-intrusive "Open with" registration under HKCU (never overrides user's default apps)
  WriteRegStr HKCU "Software\Classes\Applications\${APP}.exe" "FriendlyAppName" "${APP}"
  WriteRegStr HKCU "Software\Classes\Applications\${APP}.exe\DefaultIcon" "" "$INSTDIR\${APP}.exe,0"
  WriteRegStr HKCU "Software\Classes\Applications\${APP}.exe\shell\open\command" "" '"$INSTDIR\${APP}.exe" "%1"'
  WriteRegStr HKCU "Software\Classes\${PROGID}" "" "${APP} Document"
  WriteRegStr HKCU "Software\Classes\${PROGID}\DefaultIcon" "" "$INSTDIR\${APP}.exe,0"
  WriteRegStr HKCU "Software\Classes\${PROGID}\shell\open\command" "" '"$INSTDIR\${APP}.exe" "%1"'
  WriteRegStr HKCU "Software\${APP}\Capabilities" "ApplicationName" "${APP}"
  WriteRegStr HKCU "Software\${APP}\Capabilities" "ApplicationDescription" "Markdown notes and document importer"
  WriteRegStr HKCU "Software\RegisteredApplications" "${APP}" "Software\${APP}\Capabilities"

  !insertmacro RegisterOpenWithExt ".md"
  !insertmacro RegisterOpenWithExt ".markdown"
  !insertmacro RegisterOpenWithExt ".txt"
  !insertmacro RegisterOpenWithExt ".json"
  !insertmacro RegisterOpenWithExt ".docx"
  !insertmacro RegisterOpenWithExt ".odt"
  !insertmacro RegisterOpenWithExt ".rtf"
  !insertmacro RegisterOpenWithExt ".html"
  !insertmacro RegisterOpenWithExt ".htm"
  !insertmacro RegisterOpenWithExt ".pdf"
  !insertmacro RegisterOpenWithExt ".cbz"
  !insertmacro RegisterOpenWithExt ".cbr"
  !insertmacro RegisterOpenWithExt ".cb7"
  !insertmacro RegisterOpenWithExt ".cbt"

  System::Call 'shell32.dll::SHChangeNotify(i 0x08000000, i 0, i 0, i 0)'
SectionEnd

; The app starts by itself after the install, except when the installer was run silently (/S) without /RELAUNCH
Function .onInstSuccess
  IfSilent 0 launch_app
  ${GetParameters} $R0
  ClearErrors
  ${GetOptions} "$R0" "/RELAUNCH" $R1
  IfErrors done_relaunch launch_app
  launch_app:
    Exec '"$INSTDIR\${APP}.exe"'
  done_relaunch:
FunctionEnd

Section "Uninstall"
  !insertmacro WaitUntilClosed

  ; Of the program, only what the installer wrote is removed, by name: never the whole folder blindly
  RMDir /r "$INSTDIR\app"
  RMDir /r "$INSTDIR\runtime"
  Delete "$INSTDIR\${APP}.exe"
  Delete "$INSTDIR\${APP}.ico"
  Delete "$INSTDIR\Uninstall.exe"
  RMDir "$INSTDIR"

  Delete "$SMPROGRAMS\${APP}.lnk"
  Delete "$DESKTOP\${APP}.lnk"
  DeleteRegKey HKCU "${UNINSTALL_KEY}"
  DeleteRegKey HKCU "Software\${APP}"
  DeleteRegKey HKCU "Software\Classes\Applications\${APP}.exe"
  DeleteRegKey HKCU "Software\Classes\${PROGID}"
  DeleteRegValue HKCU "Software\RegisteredApplications" "${APP}"

  !insertmacro UnregisterOpenWithExt ".md"
  !insertmacro UnregisterOpenWithExt ".markdown"
  !insertmacro UnregisterOpenWithExt ".txt"
  !insertmacro UnregisterOpenWithExt ".json"
  !insertmacro UnregisterOpenWithExt ".docx"
  !insertmacro UnregisterOpenWithExt ".odt"
  !insertmacro UnregisterOpenWithExt ".rtf"
  !insertmacro UnregisterOpenWithExt ".html"
  !insertmacro UnregisterOpenWithExt ".htm"
  !insertmacro UnregisterOpenWithExt ".pdf"
  !insertmacro UnregisterOpenWithExt ".cbz"
  !insertmacro UnregisterOpenWithExt ".cbr"
  !insertmacro UnregisterOpenWithExt ".cb7"
  !insertmacro UnregisterOpenWithExt ".cbt"

  System::Call 'shell32.dll::SHChangeNotify(i 0x08000000, i 0, i 0, i 0)'

  ; The notes: kept unless the person answers No, then Yes to a second question. Enter keeps them
  ; both times, and a silent uninstall (/S) never deletes them
  IfSilent keep_data
  MessageBox MB_YESNO|MB_ICONQUESTION "$(KeepData)" IDYES keep_data
  MessageBox MB_YESNO|MB_ICONEXCLAMATION|MB_DEFBUTTON2 "$(ConfirmDelete)" IDNO keep_data
  RMDir /r "$APPDATA\${APP}"
  keep_data:
SectionEnd
