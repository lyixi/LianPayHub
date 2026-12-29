package com.lianpayhub.config;

/** Only these HTML routes may serve the website admin shell without a token. */
public final class AdminPageRoutes {
    private AdminPageRoutes() {}

    public static final String TAB =
            "/admin/{tab:dashboard|content|products|posts|pages|media|leads|redirects|automation|settings}";
}
