"""Anonymous work allocation and independent rating import. No dialogue content."""
import argparse
import hashlib
import json
from pathlib import Path
import re

from openpyxl import Workbook, load_workbook
from openpyxl.styles import Alignment, Font, PatternFill, Protection
from openpyxl.worksheet.datavalidation import DataValidation
from openpyxl.utils import get_column_letter

from research.blind_v3 import evaluate, agreement

TEAM = ("Hưng","Tân","Hào","Kim")
FILES = ("Hung","Tan","Hao","Kim")
N = 200


def assignments():
    for index in range(N):
        owner = index % 4
        yield (f"C{index+1:03}", TEAM[owner], TEAM[(owner+1)%4], TEAM[(owner+2)%4], TEAM[(owner+3)%4])


def build(path, title, headers, rows, instructions, editable, choices):
    book = Workbook()
    sheet = book.active
    sheet.title = "Phân công"
    end = len(rows)+4
    width = len(headers)
    for number, text in enumerate((title, instructions),1):
        sheet.merge_cells(start_row=number,start_column=1,end_row=number,end_column=width)
        cell = sheet.cell(number,1,text)
        cell.fill = PatternFill("solid",fgColor="123747" if number==1 else "E3F4F1")
        cell.font = Font(name="Calibri",size=15 if number==1 else 11,bold=number==1,
                         color="FFFFFF" if number==1 else "143A45")
        cell.alignment = Alignment(vertical="center",wrap_text=True,indent=1)
        sheet.row_dimensions[number].height = 34 if number==1 else 72
    sheet["A3"] = "Đã nhập"
    last = get_column_letter(editable[-1])
    sheet["B3"] = f'=COUNTIF({last}5:{last}{end},0)+COUNTIF({last}5:{last}{end},1)'
    sheet["C3"] = f"/ {len(rows)}"
    sheet.append(headers)
    for row in rows:
        sheet.append(row)
    for cells in sheet.iter_rows(min_row=4,max_row=end,max_col=width):
        for cell in cells:
            free = cell.column in editable and cell.row>4
            cell.protection = Protection(locked=not free)
            cell.alignment = Alignment(horizontal="center",vertical="center",wrap_text=True)
            cell.font = Font(name="Calibri",bold=cell.row==4,color="FFFFFF" if cell.row==4 else
                             "1256A1" if free else "123747")
            color = "08695D" if cell.row==4 else "EFF6FA" if free else "F4FAF8" if cell.row%2 else "FFFFFF"
            cell.fill = PatternFill("solid",fgColor=color)
    sheet.row_dimensions[4].height=34
    for col in range(1,width+1):
        sheet.column_dimensions[get_column_letter(col)].width = 26 if width==3 else 17
    for col,options in choices.items():
        validation = DataValidation(type="list",formula1='"'+options+'"',allow_blank=True,
                                    showErrorMessage=True,error="Chọn trong danh sách.")
        sheet.add_data_validation(validation)
        key = get_column_letter(col)
        validation.add(f"{key}5:{key}{end}")
    sheet.freeze_panes="B5"
    sheet.auto_filter.ref=f"A4:{get_column_letter(width)}{end}"
    sheet.protection.sheet=True
    sheet.protection.autoFilter=False
    sheet.sheet_view.showGridLines=False
    with path.open("xb") as dest:
        book.save(dest)


def create(folder):
    folder.mkdir(parents=True,exist_ok=False)
    rows = list(assignments())
    build(folder/"Dieu-phoi.xlsx","AntiScam UTH    /    200 hội thoại    •    Bản riêng của điều phối viên",
          ["Mã ca","Thu thập","Chấm A","Chấm B","Phân xử","Mã vụ","Đồng thuận","Đã ẩn danh","Phân xử 0/1","Dự đoán 0/1"],
          rows, "Mỗi thành viên thu 50 ca thật. Không ghi nội dung hoặc thông tin cá nhân. Dùng chung G001…G999 nếu cùng vụ. "
          "Khóa dự đoán trước khi giao chấm. Chỉ nhập kết luận phân xử khi hai nhãn khác nhau. Bộ đếm tính dự đoán.",
          [6,7,8,9,10],{7:"Có,Không",8:"Có,Không",9:"0,1",10:"0,1"})
    for person,name in zip(TEAM,FILES):
        build(folder/(name+".xlsx"),"Đánh giá độc lập    /    "+person,["Mã ca","Vai trò","Nhãn 0/1"],
              [(row[0],"A" if row[2]==person else "B") for row in rows if person in row[2:4]],
              "Chỉ xem ca đã ẩn danh qua kênh được phép. 1 = có dấu hiệu lừa đảo; 0 = không. Spam không tự động là lừa đảo. "
              "Không trao đổi nhãn. Nếu thiếu dữ kiện, để trống và báo điều phối viên.",[3],{3:"0,1"})


def read(path):
    book = load_workbook(path,read_only=True)
    try:
        sheet = book.active
        if len(book.sheetnames)!=1 or sheet.max_row>204 or sheet.max_column>10:
            raise ValueError("Unexpected workbook dimensions")
        return [tuple("" if x is None else str(x) for x in r) for r in sheet.iter_rows(min_row=5,values_only=True)]
    finally:
        book.close()


def arbitration(master,ratings,cohort,marker,freeze):
    """Expose only conflicting case IDs to the designated third reader."""
    conflicts={}
    independent=[]
    for case,_,a,b,referee,_,_,_,decision,_ in master:
        first,second=ratings[case,"A"],ratings[case,"B"]
        if first not in ("0","1") or second not in ("0","1") or referee in (a,b):
            raise ValueError("Incomplete or invalid independent ratings")
        if freeze and decision:
            raise ValueError("Freeze both ratings before adjudication")
        independent.append((case,first,second))
        if first!=second:
            conflicts.setdefault(referee,[]).append(case)
    digest=hashlib.sha256(json.dumps([cohort,independent]).encode()).hexdigest()
    if freeze:
        with marker.open("x",encoding="ascii") as out:
            out.write(digest)
    elif marker.read_text(encoding="ascii").strip()!=digest:
        raise ValueError("Independent ratings changed after lock")
    return conflicts


def run(folder, lock, exclude, *, conflicts=False):
    if lock and conflicts:
        raise ValueError("Freeze predictions before rating")
    master = read(folder/"Dieu-phoi.xlsx")
    if any(len(r)!=10 for r in master) or [r[:5] for r in master]!=list(assignments()):
        raise ValueError("Assignment mismatch")
    excluded = set(exclude.read_text(encoding="utf-8-sig").splitlines())
    if not excluded or not all(re.fullmatch("G[0-9]{3}",g) for g in excluded):
        raise ValueError("Expected train/dev incident IDs")
    for row in master:
        if (not re.fullmatch("G[0-9]{3}",row[5]) or row[5] in excluded or
                row[6:8]!=("Có","Có") or row[9] not in ("0","1")):
            raise ValueError("Missing consent, de-identification, partition or prediction: "+row[0])
    digest = hashlib.sha256(json.dumps([sorted(excluded),[r[:8]+r[9:] for r in master]]).encode()).hexdigest()
    marker = folder/"predictions.sha256"
    if not lock and digest!=marker.read_text():
        raise ValueError("Predictions or cohort changed")
    ratings = {}
    for person,name in zip(TEAM,FILES):
        rows=read(folder/(name+".xlsx"))
        expected={(r[0],"A" if r[2]==person else "B") for r in master if person in r[2:4]}
        if len(rows)!=100 or any(len(r)!=3 for r in rows) or {r[:2] for r in rows}!=expected:
            raise ValueError("Rater assignment mismatch")
        for case,role,label in rows:
            ratings[case,role]=label
    if lock:
        if any(r[8] for r in master) or any(ratings.values()):
            raise ValueError("Lock before rating")
        with marker.open("x") as f:
            f.write(digest)
        return digest
    ratings_marker=folder/"ratings.sha256"
    if conflicts:
        return arbitration(master,ratings,digest,ratings_marker,True)
    # Older cohorts may have completed arbitration before this feature existed.
    frozen=ratings_marker.exists()
    if frozen:
        arbitration(master,ratings,digest,ratings_marker,False)
    report=evaluate([(r[0],r[5],ratings[r[0],"A"],ratings[r[0],"B"],r[8],r[9]) for r in master],excluded)
    report["ratings_locked"]=frozen
    # A/B rotate across four fixed pairs. Pooled role agreement is not the
    # Cohen kappa of any specific pair. Keep those estimates separate.
    pairs={}
    for case,_,a,b,_,group,*_ in master:
        pairs.setdefault(a+" / "+b,[]).append((ratings[case,"A"],ratings[case,"B"],group))
    report["rater_pairs"]={pair:agreement(rows) for pair,rows in pairs.items()}
    return report


if __name__=="__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("mode",choices=["create","lock","conflicts","evaluate"])
    parser.add_argument("folder",type=Path)
    parser.add_argument("--exclude",type=Path)
    args=parser.parse_args()
    if args.mode=="create":
        create(args.folder)
    elif args.exclude:
        print(json.dumps(run(args.folder,args.mode=="lock",args.exclude,conflicts=args.mode=="conflicts")))
    else:
        parser.error("Provide --exclude train-dev-groups.txt")
