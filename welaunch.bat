chdir /d %~dp0
rem The quotes of a path would end those around all the arguments; a path with blanks does without them.
set "ARGS=%*"
if defined ARGS set "ARGS=%ARGS:"=%"
.\gradlew.bat desktop:runGame -Pargs="%ARGS%"