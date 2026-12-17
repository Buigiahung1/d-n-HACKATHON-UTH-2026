package com.uth.smsguard;

/** UI guard only; the backend authorizes every action independently. */
final class MobilePolicy {
    static boolean validAlias(String alias) {
        return alias.matches("[a-z0-9_-]{3,40}") && !alias.matches("owner|judge|admin|viewer");
    }
    static String caseRoute(String role, String action) {
        if (!action.matches("resolve|history")) throw new IllegalArgumentException();
        if ("judge".equals(role)) return "demo/" + action;
        if ("owner".equals(role)) return action;
        throw new IllegalArgumentException();
    }
    static boolean validRoute(String route) {
        return route.matches("[a-z]+|accounts/(create|status)|demo/(history|resolve)");
    }
}
