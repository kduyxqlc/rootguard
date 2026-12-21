package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Lối vào từ ngoài (biểu tượng, Chia sẻ / Mở bằng, lệnh fm): chuyển tiếp tới MainActivity trong thẻ của app,
 * đưa bản đang chạy lên trước (REORDER_TO_FRONT) thay vì tạo bản mới hay đóng trình duyệt nằm dưới.
 */
public class EntryActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent in = getIntent();
        Intent it = in != null ? new Intent(in) : new Intent();
        it.setClass(this, MainActivity.class);
        it.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                | (in != null ? in.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION : 0));
        try { startActivity(it); } catch (Exception ignored) { }
        finish();
    }
}
