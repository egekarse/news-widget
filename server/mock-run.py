import http.server, json, sys
class H(http.server.BaseHTTPRequestHandler):
    def go(self):
        n=int(self.headers.get('content-length') or 0); b=self.rfile.read(n)
        sys.stderr.write(f"### {self.command} {self.path} {n} {self.headers.get('content-type')}\n")
        if b[:1]==b'{': sys.stderr.write(json.dumps(json.loads(b),indent=1)+"\n")
        c=200; r={}
        if 'sourceUploads' in self.path or 'upload' in self.path.lower(): r={"cloudStorageSource":{"bucket":"b","object":"o","generation":"1"}}
        elif self.command=='GET' and '/services/' in self.path: c=404; r={"error":{"code":404,"message":"nf","status":"NOT_FOUND"}}
        elif self.command=='POST': r=json.loads(b) if b[:1]==b'{' else {}
        d=json.dumps(r).encode(); self.send_response(c); self.send_header('content-type','application/json'); self.send_header('content-length',str(len(d))); self.end_headers(); self.wfile.write(d)
    do_GET=do_POST=do_PUT=do_PATCH=go
    def log_message(self,*a): pass
http.server.ThreadingHTTPServer(('127.0.0.1',8099),H).serve_forever()
