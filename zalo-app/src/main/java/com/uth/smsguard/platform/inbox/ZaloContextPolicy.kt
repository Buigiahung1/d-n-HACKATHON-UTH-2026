package com.uth.smsguard.platform.inbox

import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Locale
import uth.antiscam.core.model.Risk

internal object ZaloContextPolicy {
    // Match combinations of actions. Never use contacts, identities, fixed amounts or IDs.
    // Combine the financial condition with the promised payout. A job, salary,
    // deposit, failed transaction, or fee in isolation is not an urgent signal.
    private val lockedPay = Regex("""\b(?:(?:lay|nhan|rut|linh|tat toan|mo khoa|giai phong) (?:\w+ ){0,2}(?:tien cong|tien loi|luong|thu lao|thu nhap|hoa hong|so du|loi nhuan|tro cap)|(?:thu lao|tien cong|hoa hong|luong|so du) (?:dang |tam )?(?:giu lai|bi giu|dong bang|bi treo|bi khoa))\b""")
    private val deposit = Regex("""\b(?:ky quy|tien doi ung|(?:phi|khoan|tien) (?:\w+ ){0,2}(?:bao chung|doi ung|giu suat|kich hoat|mo khoa|giai toa|xac thuc|bao dam|dam bao)|(?:bu|nap|ung|bo|dat) (?:them |vao |truoc )?(?:vi|von|coc|mot khoan))\b""")
    private val feeVerb = Regex("""\b(?:bu|dong|nap|dat|ung|nop|chuyen|gui|thanh toan|bo|tra|can|phai|them|hoan tat|lam lenh)\b""")
    private val feeGate = Regex("""\b(?:truoc (?:moi|de)|xong moi|roi moi|de (?:mo khoa|nhan|rut|lay|linh|giai phong)|moi duoc (?:rut|nhan|linh))\b""")
    private val inboundReceipt=Regex("""\b(?:(?:giao dich|chuyen tien|thanh toan) (?:\w+ ){0,4}(?:thanh cong|hoan tat|da hoan thanh)|(?:da|vua) (?:duoc )?(?:ghi co|ghi no|thuc hien giao dich|chuyen vao tai khoan cua ban)|(?:dich vu|tinh nang|he thong|smart otp|internet banking|tai khoan|ung dung) (?:\w+ ){0,8}(?:bao tri|nang cap|tam ngung|cap nhat|kich hoat|tam gian doan)|(?:ma )?otp (?:\w+ ){0,9}(?:la |: *)?\d{4,8}\b|(?:ma|mat khau) (?:dung mot lan|xac thuc|giao dich) (?:\w+ ){0,4}\d{4,8}\b)\b""")
    private val meaningfulRequest=Regex("""\b(?:gui (?:cho|lai|ho|giup|ngay)|chup|cung cap|doc|chuyen tiep|bao lai|tiet lo|tra loi|nhan lai|bam|quet|nap|nop|mo link|tham gia|chia se|truy cap|tai ve|cai dat|truy van|chuyen khoan (?:ngay|cho|gap)|chuyen (?:tien )?(?:giup|ho|ngay|gap|cho|sang))\b""")
    private val selfRefund=Regex("""\b(?:(?:se|dang) (?:tu |tu dong )?(?:hoan|chuyen|gui|tra) (?:lai|tra|tien lai)|(?:tu dong|da duoc) (?:hoan tien|hoan lai|chuyen lai))\b""")
    private val avoidScreen=Regex("""\b(?:tat|ngat|dungmenh|huy|thu hoi|khong cho phep) (?:ngay |viec |che do |quyen ){0,2}(?:chia se|truyen man hinh|dieu khien|truy cap|tro nang|xem man hinh)\b""")
    private val politeness=Regex("""\b(?:kinh gui (?:quy|khach)|xin (?:tran trong )?(?:thong bao|cam on|chao|loi|nhac|xac nhan rang|thong tin rang))\b""")
    private val recordedLogin=Regex("""\b(?:quay|ghi) (?:video |lai )?(?:man hinh|clip|video) (?:\w+ ){0,5}(?:dang nhap|nhap mat khau|nhap (?:ma|otp)|mo vi|mo app ngan hang)\b""")
    private val noDeposit = Regex("""\b(?:(?:khong|ko|chang|khoi|dungmenh) (?:can |nen |phai |mat |he |yeu cau |co |thu ){0,3}(?:bat ky |them |ban )?(?:bu|dong|nap|dat|coc|ky quy|chuyen|ung|nop|tra|phi|mat phi|thu|can|khoan|tien|yeu cau)|mien (?:dat coc|phi)|(?:da|vua) (?:ky quy|dat coc|nop|ung))\b""")
    private val moneyToSomeone = Regex("""\b(?:gui|chuyen|ban) (?:cho |giup |ho |gium )?(?:to |anh |chi |em |minh |me |con |ban |tui |toi |bo |ba |ong |co |chu |di |cau |bac |be |nha )?(?:mot it |it |chut |vai |mot khoan |mot so )?(?:tien|trieu|nghin|dong|[0-9]+ *(?:k|cu|tr|trieu|nghin|ngan|dong))\b""")
    private val remoteControl = Regex("""\b(?:(?:cho phep|bat|cap|mo) (?:che do |quyen )?(?:dieu khien|tro nang|xem man hinh|truyen man hinh)|chia se toan bo man hinh)\b""")
    private val moved = Regex("""\b(?:chuyen sang sim moi|(?:so|sim|tai khoan) (?:cu|truoc) (?:bo|khoa|mat|bi loi|khong dung nua))\b""")
    private val blockCallback = Regex("""\b(?:dungmenh|khoi|khong duoc|khoi can) (?:lien he|lien lac|alo|goi dien|nhan tin|goi ve|kiem tra|xac nhan lai|doi chieu)\b""")
    private val askForMoney = Regex("""\b(?:gui (?:ngay |gap )?(?:phi|tien)|chuyen (?:giup |ho |ngay |gap |tien |luon ){0,3}(?:vao|sang|qua) (?:so tai khoan|tai khoan|stk|vi|tk)|chuyen (?:tien )?coc|tra tien chuoc)\b""")
    private val gate = Regex("""\b(?:kich hoat|mo khoa|mo (?:quyen|lenh|chuc nang)|khoi phuc (?:quyen|chuc nang)) (?:\w+ ){0,2}(?:rut|giai ngan|nhan thuong)\b""")
    private val privateCode = Regex("""\b(?:gui|bao|doc|chup|dua|chuyen tiep|chuyen lai|cung cap|nhan lai|chia se|tiet lo) (?:\w+ ){0,5}(?:day so|chuoi so|con so|ma so|ma|so) (?:bao mat|xac minh|xac thuc|dang nhap|dung mot lan|khoi phuc|kich hoat|bi mat)\b""")
    private val verifyBlock = Regex("""\b(?:khoi|khong can|khong duoc|dungmenh) (?:kiem tra lai|xac minh|xem lai|goi lai|doi chieu)\b""")
    private val diverted = Regex("""\b(?:ban|gui|chuyen) (?:tien )?(?:qua|vao|sang) (?:cho|noi|vi|stk|tai khoan|so) khac\b""")
    private val loanIntent = Regex("""\b(?:can (?:muon|vay|tien|mot (?:khoan|so) tien)|(?:vay|muon) (?:tam|do|it tien))\b""")
    private val shortfall = Regex("""\b(?:con |dang |van )?thieu (?:tam |gan |khoang )?\d+ *(?:trieu|tr|k|nghin|ngan|dong|cu|ty)\b""")
    private val discreetTransfer = Regex("""\bchuyen (?:gium |giup |ho |qua |cho |tien |khoan ).{0,42}\b(?:le|gap|ngay|nhanh|lap tuc)\b""")
    private val conceal = Regex("""\b(?:tuyet doi (?:im|giu kin)|giu bi mat|khong duoc noi voi ai|dungmenh noi voi ai)\b""")
    private val routineExpense = Regex("""\b(?:tien (?:an|com|nuoc|pho|ca phe|tra sua|san bong|dien|phong)|chia (?:tien|hoa don))\b""")
    private val collect = Regex("""\b(?:(?:thu|dong|nop|tra|chuyen) (?:hoc phi|quy|le phi|phi|tien)|ban (?:tien|qua (?:vi|tai khoan))|(?:nop|gui|chuyen) (?:thang )?(?:vao |cho |sang |qua )?(?:tk|stk|tai khoan|vi (?:ca nhan|dien tu|rieng))|ung (?:\w+ ){0,3}tien|gui sang ten khac)\b""")
    private val newRecipient = Regex("""\b(?:(?:so|stk|tk|tai khoan) cu (?:bi |dang )?(?:khoa|loi|hong|khong dung)|(?:ten|nguoi huong|ben nhan|nguoi thu huong) khac|ngoai he thong|bo qua cong (?:thu|truong|chinh))\b""")
    private val consequence = Regex("""\b(?:(?:cat|ngat|cup) (?:dien|nuoc|dich vu)|khoa (?:mon|the|tai khoan|lop)|cam thi|bat giam|dinh chi|phong toa|huy ho so)\b""")
    private val reward = Regex("""\b(?:trung (?:thuong|giai)|linh (?:giai|thuong)|nhan (?:qua|xe)|trao (?:giai|thuong)|giai thuong)\b""")
    private val storedValue = Regex("""\b(?:ma the (?:cao|dien thoai)|(?:gui|doc|chup|dua) (?:\w+ ){0,2}ma the|nap the|the cao|le phi|phi linh|phi nhan|dong thue)\b""")
    private val again = Regex("""\b(?:(?:chuyen|gui|nop|coc|nap|thanh toan|tra) (?:tien |phi |coc )?(?:lai|them|lan nua|lan (?:hai|2))|dong them)\b""")
    private val refund = Regex("""\b(?:(?:de |moi |lenh |duoc )hoan(?: lai| tien)?|hoan tien|mo (?:khoa )?hoan|tra lai tien)\b""")
    private val borrowing = Regex("""\b(?:vay ho|muon ho|(?:hoi |gia bo |gia vo )?(?:vay|muon) (?:\w+ ){0,3}(?:trieu|tr|nghin|tien|dong))\b""")
    private val proxyPay = Regex("""\bchuyen (?:cho|ho|giup) (?!tai lieu|tin nhan|hang|file|ho so|anh chup|bao cao|email|do an|anh nay)\b""")
    private val deceive = Regex("""\b(?:gia (?:vo|bo|danh|lam)|dong vai|mao danh)\b""")
    private val suppress = Regex("""\b(?:(?:giau|giu kin) (?:chuyen|viec|kin)|dungmenh ke|khong duoc (?:ke|lien lac|tiet lo))\b""")
    private val authority = Regex("""\b(?:khoi to|dieu tra|cong an|kiem sat|toa an|vu an|lenh bat)\b""")
    private val isolate = Regex("""\b(?:cach ly|o (?:mot minh|rieng)|cat lien lac|ngat lien lac|khong duoc (?:lien lac|ra ngoai))\b""")
    private val approve = Regex("""\b(?:quet (?:ma|qr)|(?:duyet|xac nhan|phe duyet) (?:lenh )?dang nhap)\b""")
    private val otherDevice = Regex("""\b(?:may|thiet bi|dien thoai|may tinh) (?:la|khac|cua (?:toi|minh|anh|chi|em|nguoi khac))\b""")
    private val login = Regex("""\b(?:dang nhap|cap quyen truy cap)\b""")
    private val credential = Regex("""\b(?:nhap|dien|go) (?:lai )?(?:mat khau|otp|ma (?:pin|xac thuc|dang nhap))\b""")
    private val external = Regex("""\b(?:bam (?:vao )?(?:day|do|nut nay)|(?:trang|trang web|link|duong dan|website) (?:\w+ ){0,3}(?:gui|ben duoi|duoi day|nay)|bam (?:vao )?(?:link|duong dan)|qua link)\b""")
    private val teaching = Regex("""\b(?:vi du|minh hoa|dien tap|bai (?:hoc|giang|tap)|dau hieu (?:lua dao|dang ngo)|tin nhan mau|thu doan|(?:nguoi ta|doi tuong|ho|ke gian) (?:hay |thuong |se )?(?:noi|nhan|bao|yeu cau)|(?:hay|nho|nen) tu choi|ke gian (?:se |hay )?(?:bao|yeu cau|nhan))\b""")
    private val caution = Regex("""\b(?:(?:khong|dungmenh|khoan|khong nen|tuyet doi khong) (?:tiet lo|dua|chuyen tiep|quet|duyet|cap|tra|nop|chuyen|nap|trao|xac nhan|chup|doc|gui|nhap|dien|chia se|dong|bam|cung cap|thu|go|mo|ban tien)|(?:da|vua) (?:nhan du|tra tien|nop tien|thanh toan)|khong thu phi)\b""")
    private val timePressure = Regex("""\b(?:gap|ngay|khan cap|lap tuc|dang can gap|trong \d+ phut)\b""")
    private val advanceTask = Regex("""\b(?:nap|dat|ung|chuyen|bo) (?:them )?(?:von|tien von|tien vao don|tien lam don|tien cho don)\b""")
    private val gatedIncome = Regex("""\b(?:mo (?:khoa )?don|kich hoat don|rut (?:luong|hoa hong|lai|thu nhap)|nhan hoa hong|chot don nhiem vu)\b""")
    private val codeRelay = Regex("""\b(?:doc|gui|chup|chuyen tiep|nhan lai|dua|bao lai) (?:\w+ ){0,3}(?:[45678]|bon|nam|sau|bay|tam) (?:chu )?so (?:\w+ ){0,3}(?:vua|hien|tren may|tren dien thoai|nhan duoc|moi nhan)\b""")
    private val urgentLoan = Regex("""\b(?:cho (?:\w+ ){0,2}(?:muon|vay)|(?:vay|muon) (?:tam |giup |ho )?(?:gap|it tien|tien|\d+ *(?:tr|k|trieu|dong))|(?:can gap|can tien gap) (?:\w+ ){0,2}\d+ *(?:trieu|tr|dong))\b""")
    private val nonLoan = Regex("""\b(?:khong (?:vay|muon|can|duoc|nen)|dungmenh|khoan (?:vay|muon|cho)|thoi|sach|xe|but|dung cu|tai lieu|laptop|may tinh|sac|ao|do nghe|do dung|dien thoai|tai nghe|da muon|tra xong)\b""")
    private val acronym = Regex("""\bo[ \-._]*t[ \-._]*p\b""")
    private val invisible = Regex("""\p{Cf}+""")
    private val marks = Regex("""[\p{M}\p{Cf}]+""")
    private val whitespace = Regex("""\s+""")
    private val split = Regex("""[,.!?;\n]+|\s+(?:nhung|tuy nhien|con rieng|ma chi can|chi can ban|chi can anh|chi can chi)\s+""")
    private val prevention = Regex("""\b(?:canh bao lua dao|canh giac|phong tranh|(?:khong(?: bao gio)?|ko|dungmenh|khoi) (?:(?:can|nen|duoc|phai) |yeu cau (?:(?:ban|anh|chi|em|khach hang) )?)?(?:gui|dua|doc|cung cap|chia se|nhap|chuyen|bam|mo|tai|cai|dang nhap))\b""")
    private val secret = Regex("""\b(?:chuyen tiep|chuyen lai|tiet lo|xin(?! chao\b)|gui|doc|dua|nhan lai|chup(?: man hinh)?|cung cap|chia se|cho (?:minh|toi|anh|em))\b.{0,34}\b(?:o *t *p|ma xac (?:thuc|nhan|minh)|ma dang nhap|mat khau|cvv)\b""")
    private val safeContext = Regex("""\b(?:(?:huong dan|cach) (?:doi|dat|bao ve|khoi phuc|tao) (?:lai )?(?:mat khau|ma |tai khoan)|huong dan (?:doi|dat|bao ve|khoi phuc)|(?:khong|dungmenh) (?:xin|chup|nhan lai|nop|dong|cap quyen)|khong bao gio xin)\b""")
    private val upfront = Regex("""\b(?:nop|dong|chuyen|thanh toan|nap) (?:them |truoc )?(?:phi|tien|thue)\b""")
    private val payout = Regex("""\b(?:giai ngan|rut (?:tien|hoa hong|von|duoc)|lam nhiem vu|nhan (?:giai|thuong|viec online)|mo lenh chuyen tien)\b""")
    private val control = Regex("""\b(?:dieu khien tu xa|chia se man hinh)\b.{0,48}\b(?:tro nang|ngan hang|cap quyen)\b""")
    private val commercial = Regex("""\b(?:xa hang|thanh ly kho|quang cao dich vu|moi trai nghiem|tang kem|lien he (?:dat hang|tu van)|(?:cho thue|mua|ban|dang ky|dat truoc|vay|dai ly|dich vu)\b.{0,55}\b(?:tra gop|lai suat|gia tot|uu dai|lien he|inbox|tang|tan nha))\b""")
    private val payment = Regex("""\b(?:chuyen (?:tien|khoan|gap|(?:ngay|lien|cho|sang) (?:vao |qua )?(?:tai khoan|stk|vi|so ca nhan)|phi|(?:giup |ho )?(?:(?:anh|em|minh|chi|toi) )?\d+ *(?:trieu|tr|k|dong))|ck|(?:dat |gui )?coc (?:truoc|ngay|lai)|dat coc|dong phi|nap (?:them )?tien|thanh toan|ung (?:truoc|tien)|(?:gui|dua|thu|nop) tien|(?:gui|nop|chuyen) (?:vao |cho |qua |sang )?(?:tai khoan|vi |stk ))\b""")
    private val namedAmount = Regex("""\bchuyen\s+(?:(?:cho|giup|ho)\s+)?(?:[a-z]{1,24}\s+){0,4}\d{1,9}\s*(?:trieu|tr|k|nghin|ngan|dong|vnd)\b""")
    private val contactChange = Regex("""\b(?:doi so|so moi|tai khoan moi|stk moi|(?:tai khoan|stk|vi|so) (?:cua )?(?:nguoi khac|nguoi ngoai|ca nhan|rieng|la)|doi (?:nguoi nhan|stk|tai khoan))\b""")
    private val avoidCheck = Regex("""\b(?:dungmenh goi|khong goi lai|giu bi mat|giu kin|khong noi voi ai|(?:cam|dungmenh|khong duoc) (?:bao|xac minh|lien he|hoi|goi)|hu mic)\b""")
    private val ignoredChange = Regex("""\b(?:(?:khong|ko|chua) (?:he )?(?:doi so|co so moi|doi (?:nguoi nhan|stk|tai khoan))|doi so (?:ban|ghe|phong))\b""")
    private val account = Regex("""\b(?:ngan hang|tai khoan thanh toan|vi dien tu|internet banking)\b""")
    private val share = Regex("""\b(?:chia se man hinh|bat dieu khien tu xa|cap quyen tro nang)\b""")
    private val authentication = Regex("""\b(?:o *t *p|ma (?:xac thuc|dang nhap|bao mat))\b""")
    private val relay = Regex("""\b(?:doc|gui|nhan lai|chup|dua)\b.{0,20}\b(?:ma do|ma nay|may so cuoi|day so|ma vua (?:nhan|ve))\b""")
    private val extortion = Regex("""\b(?:tien chuoc|phat tan|tung (?:clip|anh)|clip bi lo)\b""")
    private val retracted = Regex("""\b(?:(?:khoi|dungmenh|khong can) (?:chuyen|ck|gui tien|nop phi)|huy (?:yeu cau|giao dich)|goi lai (?:so cu|so da luu) (?:de |cho )?(?:kiem tra|xac minh))\b""")
    private val thirdPartyAdvice = Regex("""\b(?:co nguoi (?:nhan|bao)|tin nhan (?:gia mao|lua dao)|no bao toi|vi du (?:la|nhu)|neu (?:ai|co nguoi))\b""")
    private val routine = Regex("""\b(?:hop|lich|bao cao|cong viec|tap luyen) gap\b""")
    private val calendarWords = Regex("""\b(?:gặp|ngày)\b""")
    private val linkToken = Regex("""(?:https?://|www\.)[^\s,;]+""")
    private val urgent = Regex("""\b(?:gap|ngay|lap tuc|khan cap|trong [0-9]+ phut)\b""")
    // Read urgency before stripping tones. A bare "lien" is ambiguous.
    // Accept the unaccented spelling only in explicit payment commands.
    // Distinguish an explicitly written prohibition before stripping Vietnamese tones.
    // ASCII "dung" remains ambiguous. No person's name is a feature or exception.
    private val stopWord = Regex("""(?<![\p{L}\p{N}_])(?:đừng|dừng|chớ|dung)(?![\p{L}\p{N}_])""")
    private val immediate = Regex("""\bliền\b""")
    private val plainPaymentRush = Regex(
        """\b(?:(?:ck|chuyen khoan|chuyen tien|thanh toan|dong phi)\s+lien(?=\s*(?:vao\b|sang\b|qua\b|giup\b|nhe\b|di\b|$))|chuyen\s+lien\s+(?=(?:vao|sang|qua)\s+(?:stk|tai khoan|vi)\b))"""
    )
    private val action = Regex("""\b(?:dang nhap|nhap (?:ma|otp|mat khau)|cai (?:app|dat|ung dung(?:menh)?)|tai (?:app|ung dung(?:menh)?)|xac minh tai khoan)\b""")
    private val offers = Regex("""\b(?:khuyen mai|uu dai|giam gia|nhan qua|mien phi|voucher|sale|mua ngay)\b""")
    private val reported = Regex("""\b(?:(?:da|vua) (?:gui|chuyen|ck|thanh toan)|(?:he thong|ngan hang|ung dung|tong dai) (?:se |da |vua )?gui (?:ma |otp)|tai lieu huong dan|huong dan (?:su dung(?:menh)?|lay)|de phong|dungmenh bao gio|khong yeu cau|khong (?:bao gio )?hoi (?:mat khau|ma|otp))\b""")

    fun isFresh(enabledSince: Long, posted: Long, now: Long): Boolean =
        enabledSince > 0 && posted >= enabledSince && now - posted in 0..120_000L

    private fun clauses(body: String): List<String> {
        val source = Normalizer.normalize(body, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        val raw = acronym.replace(linkToken.replace(invisible.replace(source,""), ";"), "otp")
        val precise = raw.replace(calendarWords, " ").replace(immediate, "ngay")
            .replace(stopWord, "dungmenh")
        val text = Normalizer.normalize(precise, Normalizer.Form.NFD)
            .replace(marks, "").replace('đ', 'd')
        return text.split(split).map { politeness.replace(it.replace(whitespace, " "), " ").trim() }
    }

    private const val THREAT = 1 shl 11
    private const val REFUND = 1 shl 12
    private const val AGAIN = 1 shl 13
    private const val BORROW = 1 shl 14
    private const val PROXY = 1 shl 15
    private const val DECEIVE = 1 shl 16
    private const val AUTHORITY = 1 shl 17
    private const val ISOLATE = 1 shl 18
    private const val APPROVE = 1 shl 19
    private const val DEVICE = 1 shl 20
    private const val LOGIN = 1 shl 21
    private const val CREDENTIAL = 1 shl 22
    private const val EXTERNAL = 1 shl 23
    private const val PREPAY_TASK = 1 shl 24
    private const val LOCKED_EARNINGS = 1 shl 25
    private const val INDIRECT_CODE = 1 shl 26
    private const val NEED = 1 shl 27
    private const val GAP = 1 shl 28
    private const val INDIRECT_PAY = 1 shl 29
    private const val HUSH = 1 shl 30
    private const val BANK = 64
    private const val SCREEN = 128
    private const val CODE = 256
    private const val RELAY = 512
    private const val BLACKMAIL = 1024
    private const val FEE = 16
    private const val BENEFIT = 32
    private const val MONEY = 1
    private const val RUSH = 2
    private const val CHANGE = 4
    private const val AVOID = 8

    internal fun paymentAlert(bits: Int): Boolean {
        val change = (bits and CHANGE) != 0
        val avoid = (bits and AVOID) != 0
        return (bits and MONEY) != 0 && ((change && avoid) ||
            ((bits and RUSH) != 0 && (change || avoid)))
    }

    private fun flags(requests: List<String>): Int {
        var bits = 0
        for (part in requests) {
            if (moneyToSomeone.containsMatchIn(part)) bits = bits or MONEY
            if (blockCallback.containsMatchIn(part)) bits = bits or AVOID
            if (moved.containsMatchIn(part)) bits = bits or CHANGE
            if (remoteControl.containsMatchIn(part) || recordedLogin.containsMatchIn(part)) bits = bits or SCREEN
            if (lockedPay.containsMatchIn(part)) bits = bits or LOCKED_EARNINGS
            if ((deposit.containsMatchIn(part) && feeVerb.containsMatchIn(part)) || (feeGate.containsMatchIn(part) && upfront.containsMatchIn(part))) bits = bits or PREPAY_TASK
            if (loanIntent.containsMatchIn(part) && !nonLoan.containsMatchIn(part)) bits = bits or NEED
            if (shortfall.containsMatchIn(part)) bits = bits or GAP
            if (discreetTransfer.containsMatchIn(part)) bits = bits or INDIRECT_PAY
            if (conceal.containsMatchIn(part)) bits = bits or HUSH
            if (verifyBlock.containsMatchIn(part)) bits = bits or AVOID
            if (diverted.containsMatchIn(part)) bits = bits or CHANGE
            if (askForMoney.containsMatchIn(part)) bits = bits or MONEY
            if (gate.containsMatchIn(part)) bits = bits or BENEFIT
            if (advanceTask.containsMatchIn(part)) bits = bits or PREPAY_TASK
            if (gatedIncome.containsMatchIn(part)) bits = bits or LOCKED_EARNINGS
            if (codeRelay.containsMatchIn(part)) bits = bits or INDIRECT_CODE
            if (collect.containsMatchIn(part)) bits = bits or MONEY
            if (newRecipient.containsMatchIn(part)) bits = bits or CHANGE
            if (consequence.containsMatchIn(part)) bits = bits or THREAT
            if (reward.containsMatchIn(part)) bits = bits or BENEFIT
            if (storedValue.containsMatchIn(part)) bits = bits or FEE
            if (again.containsMatchIn(part) && !selfRefund.containsMatchIn(part)) bits = bits or AGAIN
            if (refund.containsMatchIn(part)) bits = bits or REFUND
            if (borrowing.containsMatchIn(part)) bits = bits or BORROW
            if (proxyPay.containsMatchIn(part)) bits = bits or PROXY
            if (deceive.containsMatchIn(part)) bits = bits or DECEIVE
            if (suppress.containsMatchIn(part)) bits = bits or AVOID
            if (authority.containsMatchIn(part)) bits = bits or AUTHORITY
            if (isolate.containsMatchIn(part)) bits = bits or ISOLATE
            if (approve.containsMatchIn(part)) bits = bits or APPROVE
            if (otherDevice.containsMatchIn(part)) bits = bits or DEVICE
            if (login.containsMatchIn(part)) bits = bits or LOGIN
            if (credential.containsMatchIn(part)) bits = bits or CREDENTIAL
            if (external.containsMatchIn(part)) bits = bits or EXTERNAL
            if (account.containsMatchIn(part)) bits = bits or BANK
            if (share.containsMatchIn(part)) bits = bits or SCREEN
            if (authentication.containsMatchIn(part)) bits = bits or CODE
            if (relay.containsMatchIn(part)) bits = bits or RELAY
            if (extortion.containsMatchIn(part)) bits = bits or BLACKMAIL
            if (payment.containsMatchIn(part) || namedAmount.containsMatchIn(part)) bits = bits or MONEY
            if ((urgent.containsMatchIn(part) || plainPaymentRush.containsMatchIn(part)) && !routine.containsMatchIn(part)) bits = bits or RUSH
            if (upfront.containsMatchIn(part)) bits = bits or FEE
            if (payout.containsMatchIn(part)) bits = bits or BENEFIT
            if (contactChange.containsMatchIn(part) && !ignoredChange.containsMatchIn(part)) bits = bits or CHANGE
            if (avoidCheck.containsMatchIn(part)) bits = bits or AVOID
        }
        return bits
    }

    private fun guarded(part:String):Boolean {
        if (noDeposit.containsMatchIn(part) || avoidScreen.containsMatchIn(part)) return true
        if (prevention.containsMatchIn(part) || safeContext.containsMatchIn(part) ||
            thirdPartyAdvice.containsMatchIn(part) || teaching.containsMatchIn(part) || caution.containsMatchIn(part)) return true
        val report=reported.find(part)
        val cancel=retracted.find(part)
        if(report==null && cancel==null)return false
        // A transfer code requested BEFORE a stated reason remains sensitive.
        // A receipt, cancellation or prevention message by itself is not an instruction.
        val cutoff=minOf(report?.range?.first ?: part.length, cancel?.range?.first ?: part.length)
        val before=part.take(cutoff)
        return !secret.containsMatchIn(before) && !privateCode.containsMatchIn(before)
    }

    // One request must link an action on a code/link to a promised payout.
    // A code, a receipt or a sender name on its own is not evidence.
    private val codeOffer = Regex(
        """\b(?:nhap vao|bam(?: vao)?|quet|an vao|mo) (?:ma(?: qr)?|qr|lien ket|duong dan|link)""" +
        """(?: (?:nay|do|duoi day|ben duoi|kem theo|ngay)){0,2} (?:de|thi|moi|se) (?:duoc )?(?:nhan|lay|linh) (?:ngay )?tien\b"""
    )
    private val codeContext = Regex("""\b(?:da|vua|dungmenh|khong|khoan|tranh|canh giac|canh bao|vi du|lua dao)\b""")
    private val deliveryOnly = Regex("""\b(?:ma dang nhap|ma xac (?:thuc|nhan)|otp)\b.{0,40}\b(?:gui ve|sap nhan|vua ve)\b""")
    private fun Int.all(mask:Int) = this and mask == mask
    fun contextNotice(bits: Int): ZaloNotice = when {
        bits.all(NEED or INDIRECT_PAY or HUSH) -> ZaloNotice.PAYMENT
        bits.all(PREPAY_TASK or LOCKED_EARNINGS) -> ZaloNotice.ADVANCE
        bits.all(LOCKED_EARNINGS or FEE) && bits and (AGAIN or RUSH) != 0 -> ZaloNotice.ADVANCE
        bits and INDIRECT_CODE != 0 && bits and (LOGIN or CODE or BANK) != 0 -> ZaloNotice.SECRET
        bits.all(APPROVE or DEVICE or LOGIN) -> ZaloNotice.APPROVAL
        bits.all(CREDENTIAL or EXTERNAL) -> ZaloNotice.LINK
        bits.all(AUTHORITY or ISOLATE or AVOID) -> ZaloNotice.COERCION
        bits.all(BORROW or DECEIVE or AVOID) -> ZaloNotice.COERCION
        bits.all(BORROW or PROXY or CHANGE or AVOID) -> ZaloNotice.PAYMENT
        bits.all(REFUND or AGAIN) -> ZaloNotice.REPEAT
        bits.all(MONEY or THREAT) && bits and (CHANGE or AVOID) != 0 -> ZaloNotice.PAYMENT
        bits and BANK != 0 && bits and SCREEN != 0 -> ZaloNotice.CONTROL
        bits and CODE != 0 && bits and RELAY != 0 -> ZaloNotice.SECRET
        bits and BLACKMAIL != 0 && bits and MONEY != 0 -> ZaloNotice.PAYMENT
        bits and FEE != 0 && bits and BENEFIT != 0 -> ZaloNotice.ADVANCE
        paymentAlert(bits) -> ZaloNotice.PAYMENT
        bits.all(NEED or GAP) -> ZaloNotice.SHORTFALL
        bits and MONEY != 0 && bits and (RUSH or CHANGE or AVOID) != 0 -> ZaloNotice.REVIEW
        else -> ZaloNotice.NONE
    }

    data class Signals(val direct:ZaloNotice, val bits:Int, val withdraw:Boolean,
                       val precaution:Boolean, val urgentLoan:Boolean)
    fun paymentFlags(body:String)=inspect(body,null).bits
    fun classify(body:String,link:Risk?)=inspect(body,link).direct

    // One normalization and one pass over the behavioral patterns per message.
    fun inspect(body:String, link:Risk?):Signals {
        val parts=clauses(body).filter(String::isNotBlank)
        val requests=parts.filterNot(::guarded)
        val bits=flags(requests)
        val withdraw=parts.any { retracted.containsMatchIn(it) && it !in requests }
        val loan=requests.any { urgentLoan.containsMatchIn(it) && timePressure.containsMatchIn(it) &&
            !nonLoan.containsMatchIn(it) }
        val receipt=link==null && !linkToken.containsMatchIn(body.lowercase(Locale.ROOT)) &&
            parts.any {inboundReceipt.containsMatchIn(it)} && requests.none {meaningfulRequest.containsMatchIn(it)}
        val precaution=receipt || parts.size!=requests.size || parts.any { deliveryOnly.containsMatchIn(it) } ||
            (bits and (CHANGE or RUSH or BLACKMAIL or DECEIVE or THREAT)==0 &&
                requests.any { routineExpense.containsMatchIn(it) })
        return Signals(classifyRequests(requests,link,requests.size==parts.size,bits),bits,withdraw,precaution,loan)
    }

    private fun classifyRequests(actionable:List<String>, link:Risk?, unguarded:Boolean, bits:Int):ZaloNotice {
        if (actionable.any { secret.containsMatchIn(it) || privateCode.containsMatchIn(it) }) return ZaloNotice.SECRET
        val proposal = actionable.joinToString(" ")
        if(recordedLogin.containsMatchIn(proposal))return ZaloNotice.CONTROL
        if (upfront.containsMatchIn(proposal) && payout.containsMatchIn(proposal)) return ZaloNotice.ADVANCE
        if (control.containsMatchIn(proposal)) return ZaloNotice.CONTROL
        val request = proposal
        val money = (bits and MONEY) != 0
        contextNotice(bits).takeIf { it.urgent }?.let { return it }
        val suspectLink = link == Risk.HIGH || link == Risk.CAUTION
        if (unguarded &&
            (link == Risk.HIGH || suspectLink && action.containsMatchIn(request))) return ZaloNotice.LINK
        if (actionable.any { codeOffer.containsMatchIn(it) && !codeContext.containsMatchIn(it) })
            return ZaloNotice.CODE_OFFER
        if (suspectLink || money && (bits and (RUSH or CHANGE or AVOID)) != 0) return ZaloNotice.REVIEW
        if (request.startsWith("[qc]") || commercial.containsMatchIn(request) ||
            offers.findAll(request).map { it.value }.distinct().take(2).count() == 2)
            return ZaloNotice.SPAM
        return ZaloNotice.NONE
    }
}

/** Only evidence bits, a salted conversation key and the start time live in RAM. */
internal class ZaloContextWindow {
    private val salt = ByteArray(32).also { SecureRandom().nextBytes(it) }
    private val turns = linkedMapOf<String, Pair<Long, Int>>()

    // Legacy API for callers that only consume the PAYMENT signal.
    fun accept(thread: String?, body: String, elapsed: Long): Boolean =
        resolve(thread, body, elapsed, ZaloNotice.NONE) == ZaloNotice.PAYMENT

    fun prune(elapsed: Long) {
        turns.entries.removeAll { elapsed - it.value.first >= 120_000L }
    }

    fun resolve(thread: String?, body: String, elapsed: Long, direct: ZaloNotice): ZaloNotice =
        resolve(thread, elapsed, ZaloContextPolicy.inspect(body,null).copy(direct=direct))

    fun resolve(thread:String?,elapsed:Long,signals:ZaloContextPolicy.Signals):ZaloNotice {
        val direct=signals.direct
        prune(elapsed)
        if (thread.isNullOrBlank()) return direct
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        val id = digest.digest(thread.toByteArray()).toString(Charsets.ISO_8859_1)
        if ((turns[id]?.first ?: elapsed) > elapsed) return direct
        if (direct.urgent || signals.withdraw) turns.remove(id)
        if (direct.urgent) return direct
        val flags = signals.bits
        val old = turns[id]
        if (flags == 0 || (flags == 2 && old == null)) return direct
        val combined = flags or (old?.second ?: 0)
        val notice = ZaloContextPolicy.contextNotice(combined)
        if (notice==ZaloNotice.SHORTFALL && old!=null && (old.second or flags)!=old.second) {
            turns[id]=old.first to combined
            return notice
        }
        if (notice.urgent) {
            turns.remove(id)
            return notice
        }
        if (turns.size >= 64 && old == null) turns.remove(turns.keys.first())
        turns[id] = (old?.first ?: elapsed) to combined
        return if (notice == ZaloNotice.REVIEW) notice else direct
    }

    fun clear() = turns.clear()
}
