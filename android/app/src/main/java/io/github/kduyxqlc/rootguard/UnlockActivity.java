package io.github.kduyxqlc.rootguard;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;

/** Root Guard Tools nhờ mở (hoặc gia hạn) cổng: hiện màn nhập PIN của Root Guard rồi quay về. App khác chữ ký gọi thì bỏ qua. */
public class UnlockActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String p = getCallingPackage();   // chỉ có khi gọi bằng startActivityForResult, do hệ thống điền
        if (p != null && getPackageManager().checkSignatures(p, getPackageName()) == PackageManager.SIGNATURE_MATCH) {
            MainActivity.askedUnlock = true;
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
        }
        finish();
    }
}
