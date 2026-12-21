package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Thanh dưới của app, dựng lại trong trình duyệt (tiến trình :web) để chuyển qua lại như một tab. */
final class AppNav {
    private AppNav() { }

    static final String EXTRA_PAGE = "rg_page";

    /** mở trang idx của app chính (đưa bản đang chạy lên trước, trình duyệt nằm dưới vẫn sống) */
    static void openPage(Activity a, int idx) {
        Intent it = new Intent(a, MainActivity.class).putExtra(EXTRA_PAGE, idx)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        a.startActivity(it);
        a.overridePendingTransition(0, 0);
    }

    static LinearLayout bar(Activity a) {
        LinearLayout nav = new LinearLayout(a);
        nav.setBackgroundColor(Ui.CARD);
        nav.setPadding(Ui.px(a, 4), Ui.px(a, 2), Ui.px(a, 4), Ui.px(a, 2));
        int[] pages = {0, 1, 2, MainActivity.PAGE_FILES, MainActivity.NAV_WEB, MainActivity.PAGE_SETTINGS};
        int[] names = {R.string.nav_home, R.string.nav_term, R.string.nav_module, R.string.nav_files, R.string.nav_web, R.string.set_title};
        int[] icons = {R.drawable.ic_nav_home, R.drawable.ic_nav_term, R.drawable.ic_nav_scan, R.drawable.ic_nav_files, R.drawable.ic_nav_web, R.drawable.ic_settings};
        for (int i = 0; i < pages.length; i++) {
            final int idx = pages[i];
            boolean on = idx == MainActivity.NAV_WEB;
            LinearLayout it = Ui.col(a);
            it.setGravity(Gravity.CENTER);
            it.setPadding(0, Ui.px(a, 8), 0, Ui.px(a, 8));
            ImageView ic = new ImageView(a);
            ic.setImageResource(icons[i]);
            int ip = Ui.px(a, 4);
            ic.setPadding(Ui.px(a, 16), ip, Ui.px(a, 16), ip);
            ic.setImageTintList(ColorStateList.valueOf(on ? Ui.RED : Ui.DIM));
            ic.setBackground(on ? Ui.round(a, Ui.alpha(Ui.RED, 0x2E), 15) : null);
            it.addView(ic, new LinearLayout.LayoutParams(Ui.px(a, 56), Ui.px(a, 30)));
            TextView t = Ui.text(a, 12, on ? Ui.TEXT : Ui.DIM);
            t.setTypeface(Ui.MEDIUM);
            t.setPadding(0, Ui.px(a, 2), 0, 0);
            t.setText(a.getString(names[i]));
            t.setGravity(Gravity.CENTER);
            it.addView(t);
            if (!on) it.setOnClickListener(v -> openPage(a, idx));
            nav.addView(it, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        return nav;
    }
}
