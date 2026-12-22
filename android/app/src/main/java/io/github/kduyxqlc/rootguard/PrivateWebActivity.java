package io.github.kduyxqlc.rootguard;

/** Trình duyệt ở chế độ riêng tư: tiến trình ":webp", thư mục dữ liệu WebView riêng. Đóng là xoá sạch (xem WebActivity.onDestroy). */
public class PrivateWebActivity extends WebActivity {
    @Override boolean isPrivate() { return true; }
}
