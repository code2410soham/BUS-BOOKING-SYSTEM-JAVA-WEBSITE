# ==============================================================================
# WhatsApp Desktop Automation Script for Windows
# Mirrors the exact Win32 EnumWindows + keybd_event flow from main.cpp
# ==============================================================================

Add-Type -TypeDefinition @"
using System;
using System.Runtime.InteropServices;
using System.Text;

public class Win32WhatsApp {
    [DllImport("user32.dll")]
    public static extern bool EnumWindows(EnumWindowsProc lpEnumFunc, IntPtr lParam);
    public delegate bool EnumWindowsProc(IntPtr hWnd, IntPtr lParam);

    [DllImport("user32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    public static extern int GetWindowTextW(IntPtr hWnd, StringBuilder lpString, int nMaxCount);

    [DllImport("user32.dll")]
    public static extern bool ShowWindow(IntPtr hWnd, int nCmdShow);

    [DllImport("user32.dll")]
    public static extern bool SetForegroundWindow(IntPtr hWnd);

    [DllImport("user32.dll")]
    public static extern void keybd_event(byte bVk, byte bScan, uint dwFlags, UIntPtr dwExtraInfo);

    public const int SW_RESTORE = 9;
    public const byte VK_RETURN = 0x0D;
    public const byte VK_CONTROL = 0x11;
    public const uint KEYEVENTF_KEYUP = 0x0002;

    public static IntPtr FoundHwnd = IntPtr.Zero;

    public static bool Callback(IntPtr hWnd, IntPtr lParam) {
        StringBuilder sb = new StringBuilder(256);
        if (GetWindowTextW(hWnd, sb, 256) > 0) {
            string title = sb.ToString();
            if (title.IndexOf("WhatsApp", StringComparison.OrdinalIgnoreCase) >= 0) {
                FoundHwnd = hWnd;
                return false; // Stop enumeration
            }
        }
        return true;
    }

    public static IntPtr FindWhatsAppWindow() {
        FoundHwnd = IntPtr.Zero;
        EnumWindows(Callback, IntPtr.Zero);
        return FoundHwnd;
    }

    public static void SimulateKeyPress(byte vk) {
        keybd_event(vk, 0, 0, UIntPtr.Zero);
        System.Threading.Thread.Sleep(50);
        keybd_event(vk, 0, KEYEVENTF_KEYUP, UIntPtr.Zero);
    }

    public static void SimulateCtrlEnter() {
        keybd_event(VK_CONTROL, 0, 0, UIntPtr.Zero);
        System.Threading.Thread.Sleep(50);
        keybd_event(VK_RETURN, 0, 0, UIntPtr.Zero);
        System.Threading.Thread.Sleep(50);
        keybd_event(VK_RETURN, 0, KEYEVENTF_KEYUP, UIntPtr.Zero);
        keybd_event(VK_CONTROL, 0, KEYEVENTF_KEYUP, UIntPtr.Zero);
    }
}
"@ -ErrorAction SilentlyContinue

# Wait up to 10 seconds for WhatsApp window to appear (40 polls x 250ms)
$targetHwnd = [IntPtr]::Zero
for ($i = 0; $i -lt 40; $i++) {
    $targetHwnd = [Win32WhatsApp]::FindWhatsAppWindow()
    if ($targetHwnd -ne [IntPtr]::Zero) {
        break
    }
    # Secondary check via Process MainWindowHandle
    $proc = Get-Process -Name "*whatsapp*" -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowHandle -ne 0 } | Select-Object -First 1
    if ($proc) {
        $targetHwnd = $proc.MainWindowHandle
        break
    }
    Start-Sleep -Milliseconds 250
}

if ($targetHwnd -eq [IntPtr]::Zero) {
    # If Win32 handle not found, try WScript.Shell AppActivate as fallback
    $ws = New-Object -ComObject WScript.Shell
    if ($ws.AppActivate('WhatsApp')) {
        Start-Sleep -Milliseconds 1500
        for ($attempt = 0; $attempt -lt 4; $attempt++) {
            $ws.AppActivate('WhatsApp')
            Start-Sleep -Milliseconds 200
            $ws.SendKeys('~') # Enter
            Start-Sleep -Milliseconds 200
            $ws.SendKeys('^{ENTER}') # Ctrl+Enter
            Start-Sleep -Milliseconds 1200
        }
        exit 0
    }
    exit 1
}

# Wait 1.5s for WhatsApp window to paint the message input (matching C++ line 158)
Start-Sleep -Milliseconds 1500

# Attempt transmission — 4 sweeps with tighter inter-attempt gap (matching C++ lines 160-176)
for ($attempt = 0; $attempt -lt 4; $attempt++) {
    [Win32WhatsApp]::ShowWindow($targetHwnd, [Win32WhatsApp]::SW_RESTORE)
    [Win32WhatsApp]::SetForegroundWindow($targetHwnd)
    Start-Sleep -Milliseconds 200

    # 1. Try standard Enter
    [Win32WhatsApp]::SimulateKeyPress([Win32WhatsApp]::VK_RETURN)
    Start-Sleep -Milliseconds 200

    # 2. Try Ctrl+Enter (standard UWP keyboard send shortcut)
    [Win32WhatsApp]::SimulateCtrlEnter()

    Start-Sleep -Milliseconds 1200
}

exit 0
