"""Isolated, loopback-only Vivo demonstration. Never load production vaults or passwords."""
import os
import queue
import re
import secrets
import subprocess
import sys
import tempfile
import threading
import time
import tkinter as tk
from pathlib import Path

from api.secure import create
from api.zalo_probe import call, probe
from research.android_full import ROOT, main as check_full


def demo_passwords(*, competition=False):
    pin = os.environ.pop("UTH_USB_DEMO_PIN", "")
    if competition:
        # Public demo code, never a production credential. See temporary vault in main().
        return dict.fromkeys(("owner", "judge"), b"12345")
    if not re.fullmatch("[0-9]{5}", pin):
        raise ValueError("Missing local demo PIN")
    judge = pin
    while judge == pin:
        judge = str(10000 + secrets.randbelow(90000))
    return {"owner": pin.encode(), "judge": judge.encode()}


def pairing_sender(event, code, started):
    msg = event.get("message")
    if not isinstance(msg, dict) or msg.get("text") != code or not code:
        return None
    sender, chat, date = msg.get("from"), msg.get("chat"), msg.get("date")
    if not isinstance(chat, dict) or chat.get("chat_type") != "PRIVATE":
        return None
    if not isinstance(sender, dict) or sender.get("is_bot") is not False:
        return None
    identity = sender.get("id")
    if not isinstance(identity, str) or not re.fullmatch("[a-zA-Z0-9_-]{1,128}", identity):
        return None
    if type(date) is int and started <= date <= started + 180000:
        return identity
    return None


def pair_bot(server, token, code, updates):
    """Explicit desktop action only. Pair a dedicated test bot without exposing IDs."""
    server.zalo_state = "checking"
    try:
        if not call(token, "getMe").get("id"):
            raise ValueError()
        if call(token, "getWebhookInfo").get("url") != "":
            updates.put("Bot đã có webhook hoặc chưa rõ trạng thái. Không thay đổi webhook.")
            return
        started = int(time.time() * 1000)
        updates.put("Trong 3 phút, gửi riêng cho bot mã: " + code)
        end = time.monotonic() + 180
        while time.monotonic() < end:
            event = call(token, "getUpdates")
            if event.get("event_name") != "message.text.received":
                time.sleep(0.5)
                continue
            sender = pairing_sender(event, code, started)
            if not sender or time.monotonic() > end:
                continue
            os.environ["ZALO_BOT_TOKEN"] = token
            os.environ["ZALO_COMPETITION_IDS"] = sender

            def ready():
                server.zalo_state = "polling"
                updates.put("Đã kết nối. Chỉ trả lời tài khoản vừa ghép. Đóng cửa sổ để dừng.")

            # No message history or Zalo events in the PIN-protected demo vault.
            probe(True, ready)
            updates.put("Đã dừng nhận tin. Kiểm tra kết nối rồi ghép lại.")
            return
        updates.put("Đã hết thời gian ghép. Hãy thử lại.")
    except Exception:
        updates.put("Không thể ghép bot. Kiểm tra mã bí mật và mạng trên máy tính.")
    finally:
        os.environ.pop("ZALO_BOT_TOKEN", None)
        os.environ.pop("ZALO_COMPETITION_IDS", None)
        server.zalo_state = "off"
        updates.put(None)


def connect_usb(port):
    def adb(*args):
        return subprocess.run([ROOT / "tools/android-sdk/platform-tools/adb.exe", "-d", *args],
                              capture_output=True, timeout=8, creationflags=subprocess.CREATE_NO_WINDOW)
    try:
        if adb("shell", "getprop", "ro.product.model").stdout.strip() != b"V2116":
            return "Chưa thấy Vivo V2116. Mở khóa rồi nhấn Kết nối lại."
        if adb("reverse", "tcp:8091", f"tcp:{port}").returncode == 0:
            return "Đã nối USB đến Vivo. Chọn Quản trị hoặc Giám khảo trong app."
    except (OSError, subprocess.SubprocessError):
        pass
    return "Không nối được USB. Kiểm tra cáp và quyền gỡ lỗi."


def show_panel(server):
    window = tk.Tk()
    window.title("AntiScam UTH · Vivo UX6 · Thử nghiệm riêng")
    window.configure(padx=22, pady=18)
    tk.Label(window, text="Tài khoản phantom · Phiên thử 60 phút", font=("Segoe UI", 14, "bold")).pack()
    shared = server.passwords["owner"] == server.passwords["judge"]
    tk.Label(window, text=("Bản thi cách ly · Mã chung có thể đăng nhập cả hai vai trò. Chỉ dùng dữ liệu thử."
        if shared else "Quản trị dùng mã đã đặt trên máy này. Giám khảo có mã riêng."), wraplength=420).pack()
    value = tk.Label(window, text="•••••", font=("Consolas", 21))
    value.pack()

    def reveal():
        value.configure(text=server.passwords["judge"].decode())
        window.after(30000, lambda: value.configure(text="•••••"))

    tk.Button(window, text="Hiện mã bản thi" if shared else "Hiện mã Giám khảo", command=reveal).pack()
    usb = tk.StringVar()
    tk.Label(window, textvariable=usb, wraplength=440).pack(pady=(8, 2))

    def reconnect():
        usb.set(connect_usb(server.server_port))

    tk.Button(window, text="Kết nối lại Vivo", command=reconnect).pack()
    tk.Label(window, text="ZaloBot · Không cần bật để lọc thông báo Zalo", font=("Segoe UI", 11, "bold")).pack(pady=(14, 4))
    tk.Label(window, wraplength=440, justify="left", text=(
        "Chỉ dùng bot thử riêng, không có webhook. Nhập token bot trên máy tính. "
        "Khi ghép, bot sẽ đọc cập nhật đang chờ và chỉ tự trả lời tin mới từ tài khoản ghép.")).pack()
    field = tk.Entry(window, show="•", width=46)
    field.pack(pady=6)
    status = tk.StringVar(value="Chưa ghép bot. Không gửi token qua chat.")
    updates = queue.Queue()

    def start():
        token = field.get().strip()
        field.delete(0, "end")
        if not re.fullmatch(r"[A-Za-z0-9_.:-]{12,512}", token):
            status.set("Nhập đúng token bot được cấp.")
            return
        button.configure(state="disabled")
        status.set("Đang kiểm tra bot…")
        code = "UTH-" + secrets.token_hex(5)
        threading.Thread(target=pair_bot, args=(server, token, code, updates), daemon=True).start()

    button = tk.Button(window, text="Ghép bot và bật trả lời riêng", command=start)
    button.pack()
    tk.Label(window, textvariable=status, wraplength=440, fg="#105c53").pack(pady=8)

    def refresh():
        while not updates.empty():
            message = updates.get_nowait()
            if message is None:
                button.configure(state="normal")
            else:
                status.set(message)
        window.after(400, refresh)

    refresh()
    window.after(50, reconnect)
    window.after(3600000, window.destroy)
    window.mainloop()


def main():
    passwords = demo_passwords(competition=sys.argv[1:] == ["--competition-local"])
    for key in ("ZALO_BOT_TOKEN", "ZALO_COMPETITION_IDS", "UTH_OWNER_PASSWORD", "UTH_JUDGE_PASSWORD",
                "UTH_GEMINI_FREE_KEY", "UTH_GEMINI_FREE_CONFIRMED"):
        os.environ.pop(key, None)
    sys.argv = ["android_full", "--check"]
    check_full()
    with tempfile.TemporaryDirectory(dir=ROOT / "research/audio-cache") as tmp, create(
            Path(tmp) / "vault.sqlite", secrets.token_bytes(32), secrets.token_hex(32),
            judge=secrets.token_hex(32), port=0) as server:
        server.passwords = passwords
        threading.Thread(target=server.serve_forever, daemon=True).start()
        try:
            show_panel(server)
        finally:
            server.shutdown()


if __name__ == "__main__":
    main()
