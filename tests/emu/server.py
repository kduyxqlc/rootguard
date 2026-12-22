#!/usr/bin/env python3
"""Trang web thử cho máy ảo: https nội bộ, ghi mọi yêu cầu (máy chủ + đường dẫn) ra tệp log.
Dùng: server.py <cổng> <cert.pem> <key.pem> <log>"""
import http.server, io, ssl, sys, zipfile

PAGE = """<!DOCTYPE html><html lang=vi><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1">
<title>RG trang thu</title><body style="font:18px sans-serif">
<h1>RG TRANG THU</h1><p id=js>chua chay</p><noscript><p>JS DANG TAT</p><img src="/bao/js-tat" alt=""></noscript><p id=ck></p>
<p><a href="/mod.zip">TAI MODULE THU</a></p>
<p><a href="https://githud.com/bay">LIEN KET GIA</a></p>
<img src="/anh.png" alt="">
<script>
document.getElementById('js').textContent='JS DANG CHAY';
var m=/visit=(\\d+)/.exec(document.cookie),n=m?+m[1]+1:1;
document.cookie='visit='+n+';max-age=86400;path=/;secure';
document.getElementById('ck').textContent='LAN VAO '+n+'.';
new Image().src='/bao/js-chay';new Image().src='/bao/lan-'+n;
</script>
<script src="https://static.hotjar.com/theo-doi.js"></script>
<img src="https://cdn.taboola.com/quang-cao.png" alt="">
</body></html>"""

z = io.BytesIO()
with zipfile.ZipFile(z, "w") as f:
    f.writestr("module.prop", "id=thu\nname=Thu\nversion=v1\nversionCode=1\nauthor=thu\ndescription=thu\n")
ZIP = z.getvalue()


class H(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def do_GET(self):
        host = (self.headers.get("Host") or "").split(":")[0]
        with open(sys.argv[4], "a") as f:
            f.write(f"{host} {self.path}\n")
        extra = {}
        if self.path == "/mod.zip":
            body, ct = ZIP, "application/zip"
            extra["Content-Disposition"] = 'attachment; filename="mod-thu.zip"'
        elif self.path.endswith(".js"):
            body, ct = b"/* */", "text/javascript"
        elif self.path.endswith((".png", ".ico")) or self.path.startswith("/bao/"):
            body, ct = b"", "image/png"
        else:
            body, ct = PAGE.encode(), "text/html; charset=utf-8"
        self.send_response(200)
        self.send_header("Content-Type", ct)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        for k, v in extra.items():
            self.send_header(k, v)
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *a):
        pass


s = http.server.ThreadingHTTPServer(("0.0.0.0", int(sys.argv[1])), H)
c = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
c.minimum_version = ssl.TLSVersion.TLSv1_2
c.load_cert_chain(sys.argv[2], sys.argv[3])
s.socket = c.wrap_socket(s.socket, server_side=True)
s.serve_forever()
