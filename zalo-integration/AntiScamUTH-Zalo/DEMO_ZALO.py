"""Chạy dashboard và chọn một bot Zalo để kiểm tra tin đáng ngờ."""
import json
import os
from pathlib import Path
import sqlite3
import subprocess
import sys
import web_ui

ROOT = Path(__file__).resolve().parent

def main():
    os.chdir(ROOT)
    if sys.argv[1:] == ['--stop']:
        return web_ui.stop()
    example = {'text':'Gửi tôi mã OTP để nhận quà.'}
    proc = subprocess.run([sys.executable, str(ROOT/'antiscam/check.py')],
                          input=json.dumps(example).encode(), stdout=subprocess.PIPE)
    if proc.returncode or 'CẢNH BÁO' not in proc.stdout.decode('utf8'):
        print('Kiểm tra mô hình thất bại. Cài torch và numpy cho đúng Python rồi chạy lại.')
        return 1
    print('Mô hình AntiScam đã chạy được trên máy.')
    if sys.argv[1:] == ['--test']:
        print(json.loads(proc.stdout)['reply'])
        return 0
    os.environ['ANTISCAM_PYTHON'] = sys.executable
    if web_ui.start():
        return 1
    print('Dashboard: http://127.0.0.1:'+str(web_ui._port()))
    print('Trong dashboard, tạo hoặc chọn bot Zalo. Chưa cần bật bot ở bước này.')
    db = ROOT/'data/control_plane.db'
    while True:
        input('Sau khi đã lưu bot, nhấn Enter ở đây để hiện danh sách: ')
        if not db.is_file():
            print('Chưa tìm thấy data/control_plane.db. Với DATABASE_URL tùy chỉnh, xem DEMO_ZALO.md.')
            continue
        with sqlite3.connect(db.as_uri()+'?mode=ro',uri=True) as conn:
            bots=conn.execute("SELECT id,name FROM bots WHERE platform='zalo' ORDER BY name,id").fetchall()
        if not bots:
            print('Chưa có bot Zalo đã lưu.')
            continue
        for i,(bot_id,name) in enumerate(bots,1):
            print(f'{i}. {name} ({bot_id})')
        choice=input('Nhập số thứ tự bot AntiScam: ').strip()
        if choice.isdecimal() and 1<=int(choice)<=len(bots):
            break
    tmp=ROOT/'antiscam/local-bot.tmp'
    tmp.write_text(bots[int(choice)-1][0],encoding='utf8')
    tmp.replace(ROOT/'antiscam/local-bot.txt')
    print('Đã chọn bot. Để đăng nhập bằng điện thoại, chọn Mã QR (Zalo cá nhân), rồi bấm Lưu & bật bot.')
    print('Nếu dùng token của nền tảng Zalo Bot API, chọn HTTPS token. Kiểm tra bot đã kết nối trước khi bật trả lời tự động.')
    print('Gửi tin văn bản vào chat riêng với bot. Dừng bằng: python DEMO_ZALO.py --stop')
    return 0

if __name__=='__main__':
    raise SystemExit(main())
