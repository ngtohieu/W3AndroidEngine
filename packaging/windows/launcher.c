// Warsmash.exe: starts the engine from the portable folder it lies in.
// The engine reads warsmash.ini and its data relative to the working directory (core\assets, as desktop:runGame
// does), so the launcher changes into it and runs the bundled Java runtime with the jars in lib\.
#define WIN32_LEAN_AND_MEAN
#define UNICODE
#define _UNICODE
#include <windows.h>
#include <shellapi.h>
#include <stdio.h>
#include <wchar.h>

#define MAIN_CLASS L"com.etheller.warsmash.desktop.DesktopLauncher"

static void fail(const wchar_t *message) {
	MessageBoxW(NULL, message, L"Warsmash", MB_OK | MB_ICONERROR);
}

// Appends one argument to the command line with the quoting CommandLineToArgvW expects.
static void appendArg(wchar_t *out, size_t size, const wchar_t *arg) {
	size_t len = wcslen(out);
	if (len + 3 >= size) return;
	out[len++] = L' ';
	out[len++] = L'"';
	size_t backslashes = 0;
	for (const wchar_t *p = arg; *p && len + 4 < size; p++) {
		if (*p == L'\\') {
			backslashes++;
		} else {
			if (*p == L'"') {
				for (size_t i = 0; i < backslashes + 1 && len + 4 < size; i++) out[len++] = L'\\';
			}
			backslashes = 0;
		}
		out[len++] = *p;
	}
	for (size_t i = 0; i < backslashes && len + 3 < size; i++) out[len++] = L'\\';
	out[len++] = L'"';
	out[len] = 0;
}

int WINAPI wWinMain(HINSTANCE instance, HINSTANCE previous, PWSTR commandLine, int show) {
	(void) instance; (void) previous; (void) commandLine; (void) show;

	wchar_t root[MAX_PATH];
	DWORD length = GetModuleFileNameW(NULL, root, MAX_PATH);
	if (length == 0 || length >= MAX_PATH) {
		fail(L"Cannot find the folder of Warsmash.exe.");
		return 1;
	}
	wchar_t *slash = wcsrchr(root, L'\\');
	if (slash) *slash = 0;

	wchar_t workDir[MAX_PATH], java[MAX_PATH], classPath[MAX_PATH];
	swprintf(workDir, MAX_PATH, L"%ls\\core\\assets", root);
	swprintf(java, MAX_PATH, L"%ls\\runtime\\bin\\javaw.exe", root);
	swprintf(classPath, MAX_PATH, L"%ls\\lib\\*", root);

	if (GetFileAttributesW(java) == INVALID_FILE_ATTRIBUTES) {
		fail(L"runtime\\bin\\javaw.exe is missing. Extract the whole zip and start Warsmash.exe from that folder.");
		return 1;
	}
	if (!SetCurrentDirectoryW(workDir)) {
		fail(L"core\\assets is missing. Extract the whole zip and start Warsmash.exe from that folder.");
		return 1;
	}

	static wchar_t command[32768];
	command[0] = 0;
	swprintf(command, 32768, L"\"%ls\"", java);
	appendArg(command, 32768, L"-cp");
	appendArg(command, 32768, classPath);
	appendArg(command, 32768, MAIN_CLASS);
	// Arguments given to Warsmash.exe go on to the engine (for example -window -ini warsmash.local.ini).
	int argc = 0;
	wchar_t **argv = CommandLineToArgvW(GetCommandLineW(), &argc);
	for (int i = 1; argv && i < argc; i++) appendArg(command, 32768, argv[i]);
	if (argv) LocalFree(argv);

	STARTUPINFOW startup = { sizeof(startup) };
	PROCESS_INFORMATION process;
	if (!CreateProcessW(java, command, NULL, NULL, FALSE, 0, NULL, workDir, &startup, &process)) {
		fail(L"Cannot start the bundled Java runtime.");
		return 1;
	}
	WaitForSingleObject(process.hProcess, INFINITE);
	DWORD exitCode = 0;
	GetExitCodeProcess(process.hProcess, &exitCode);
	CloseHandle(process.hThread);
	CloseHandle(process.hProcess);
	return (int) exitCode;
}
