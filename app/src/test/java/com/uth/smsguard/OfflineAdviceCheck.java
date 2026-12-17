package com.uth.smsguard;

public final class OfflineAdviceCheck {
    public static void main(String[] args) {
        check(OfflineAdvice.review("Anh đổi số, em chuyển tiền ngay").contains("gọi"));
        check(OfflineAdvice.review("https://bank.example@other.example").contains("@"));
        check(OfflineAdvice.review("Xem https://xn--abc.example").contains("Punycode"));
        check(OfflineAdvice.review("http://192.0.2.1/").contains("IP"));
        check(OfflineAdvice.review("Chào buổi sáng").isEmpty());
        check(!OfflineAdvice.review("Em chuyển tiền vào tài khoản mới 123456").contains("123456"));
        System.out.println("6 offline checks passed");
    }
    private static void check(boolean valid) {
        if (!valid) throw new AssertionError();
    }
}
