
import argparse
import csv
import re
import sys
from collections import Counter
from pathlib import Path

import cv2
import numpy as np

IMAGE_SUFFIXES = {'.png', '.jpg', '.jpeg', '.bmp', '.webp'}
WEB = re.compile(r'^(https?://|www\.|(?:[a-z0-9-]+\.)+[a-z]{2,63}(?:[/:?#]|$))', re.I)


def decode(path, detector):
    data = np.fromfile(str(path), dtype=np.uint8)  # đọc được cả đường dẫn có dấu tiếng Việt
    img = cv2.imdecode(data, cv2.IMREAD_COLOR)
    if img is None:
        return None
    attempts = [img]
    gray = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)
    attempts.append(gray)
    attempts.append(cv2.resize(gray, None, fx=2, fy=2, interpolation=cv2.INTER_CUBIC))
    _, otsu = cv2.threshold(gray, 0, 255, cv2.THRESH_BINARY + cv2.THRESH_OTSU)
    attempts.append(otsu)
    attempts.append(cv2.copyMakeBorder(otsu, 40, 40, 40, 40, cv2.BORDER_CONSTANT, value=255))
    for candidate in attempts:
        text, _, _ = detector.detectAndDecode(candidate)
        if text:
            return text
    return None


def kind_of(text):
    if WEB.match(text):
        return 'link'
    if text.startswith('000201'):
        return 'payment'
    return 'other'


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--root', required=True, type=Path)
    ap.add_argument('--out', required=True, type=Path)
    ap.add_argument('--benign-dirs', default='benign,legitimate,original,authentic,genuine')
    ap.add_argument('--phish-dirs', default='malicious,phishing,fake,fraudulent,tampered')
    ap.add_argument('--max-per-class', type=int, default=0, help='0 = không giới hạn')
    args = ap.parse_args()

    benign = {x.strip().lower() for x in args.benign_dirs.split(',')}
    phish = {x.strip().lower() for x in args.phish_dirs.split(',')}
    detector = cv2.QRCodeDetector()
    stats, rows = Counter(), []
    per_class = Counter()
    for folder in sorted(p for p in args.root.rglob('*') if p.is_dir()):
        name = folder.name.lower()
        label = 'benign' if name in benign else 'phishing' if name in phish else None
        if label is None:
            continue
        for path in sorted(folder.iterdir()):
            if path.suffix.lower() not in IMAGE_SUFFIXES:
                continue
            if args.max_per_class and per_class[label] >= args.max_per_class:
                break
            per_class[label] += 1
            text = decode(path, detector)
            stats[(label, 'tong')] += 1
            if text is None:
                stats[(label, 'khong_doc_duoc')] += 1
                continue
            kind = kind_of(text)
            stats[(label, kind)] += 1
            if kind == 'link':
                rows.append((text, label, args.root.name))
    args.out.parent.mkdir(parents=True, exist_ok=True)
    with args.out.open('w', encoding='utf8', newline='') as f:
        writer = csv.writer(f)
        writer.writerow(['url', 'label', 'source'])
        writer.writerows(rows)
    for label in ('benign', 'phishing'):
        total = stats[(label, 'tong')]
        if total:
            print(f'{label}: {total} ảnh | liên kết {stats[(label, "link")]} | thanh toán {stats[(label, "payment")]} '
                  f'| khác {stats[(label, "other")]} | không đọc được {stats[(label, "khong_doc_duoc")]} '
                  f'({stats[(label, "khong_doc_duoc")] / total:.1%})')
    print(f'Đã ghi {len(rows)} URL vào {args.out}')


if __name__ == '__main__':
    sys.exit(main())