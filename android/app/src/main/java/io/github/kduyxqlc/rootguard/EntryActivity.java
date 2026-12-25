package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/**
 * Lối vào từ ngoài. Biểu tượng app: về màn hình đang dùng dở. Chia sẻ / Mở bằng / lệnh fm: sang trang Tệp của ToolsActivity.
 * Bản đang chạy được đưa lên trước (REORDER_TO_FRONT) thay vì tạo bản mới. App khác gọi được activity này, nên chỉ chuyển tiếp đúng những gì cần.
 */
public class EntryActivity extends Activity {
    static final String FM = "io.github.kduyxqlc.rootguard.FILES", FM_PATH = "rg_fm_path";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent it = forTools(this, getIntent());
        if (it == null) it = new Intent(this, App.last != null ? App.last : MainActivity.class);
        try { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)); } catch (Exception ignored) { }
        finish();
    }

    /** ý định sạch cho trang Tệp (đường dẫn của lệnh fm, hoặc MỘT content:// kèm quyền đọc tạm), null = không phải việc của trang Tệp */
    static Intent forTools(Activity a, Intent in) {
        String act = in == null ? null : in.getAction();
        Intent out = new Intent(a, ToolsActivity.class);
        if (FM.equals(act)) return out.setAction(FM).putExtra(FM_PATH, in.getStringExtra(FM_PATH));
        Uri u = null;
        try {
            if (Intent.ACTION_SEND.equals(act)) u = in.getParcelableExtra(Intent.EXTRA_STREAM);
            else if (Intent.ACTION_VIEW.equals(act)) u = in.getData();
        } catch (Exception ignored) { }   // dữ liệu lạ trong gói gửi tới
        if (u == null) return null;
        out.setAction(Intent.ACTION_VIEW).setData(u);
        out.setClipData(ClipData.newRawUri("", u));
        return out.addFlags(in.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }
}
