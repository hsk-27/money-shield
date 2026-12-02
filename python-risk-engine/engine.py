# ============================================================================
# MONERO-SHEILD PYTHON RISK ENGINE - MICROSERVICE SERVER
# Standard library HTTP microservice on port 5050 (Zero external pip packages)
# ============================================================================

import json
import sys
from http.server import HTTPServer, BaseHTTPRequestHandler
from anomaly_detector import AnomalyDetector

detector = AnomalyDetector()
PORT = 5050

class RiskRequestHandler(BaseHTTPRequestHandler):
    def _set_headers(self, status=200):
        self.send_response(status)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Access-Control-Allow-Origin', '*')
        self.send_header('Access-Control-Allow-Methods', 'GET, POST, OPTIONS')
        self.send_header('Access-Control-Allow-Headers', 'Content-Type')
        self.end_headers()

    def do_OPTIONS(self):
        self._set_headers(204)

    def do_GET(self):
        if self.path == '/health' or self.path == '/':
            self._set_headers(200)
            response = {
                "status": "HEALTHY",
                "service": "Monero-Sheild Python Risk & Anomaly Engine",
                "version": "1.2.0",
                "port": PORT
            }
            self.wfile.write(json.dumps(response).encode('utf-8'))
        else:
            self._set_headers(404)
            self.wfile.write(json.dumps({"error": "Endpoint not found"}).encode('utf-8'))

    def do_POST(self):
        if self.path == '/api/score':
            content_length = int(self.headers.get('Content-Length', 0))
            post_data = self.rfile.read(content_length)

            try:
                payload = json.loads(post_data.decode('utf-8'))
                result = detector.evaluate(payload)
                self._set_headers(200)
                self.wfile.write(json.dumps(result).encode('utf-8'))
            except Exception as e:
                self._set_headers(400)
                self.wfile.write(json.dumps({"error": str(e)}).encode('utf-8'))
        else:
            self._set_headers(404)
            self.wfile.write(json.dumps({"error": "Endpoint not found"}).encode('utf-8'))

    def log_message(self, format, *args):
        # Quiet logger for high-speed terminal cleanliness
        sys.stderr.write(f"[Python-Risk-Engine] {args[0]} {args[1]} -> {args[2]}\n")

def run(server_class=HTTPServer, handler_class=RiskRequestHandler):
    server_address = ('', PORT)
    httpd = server_class(server_address, handler_class)
    print(f"=========================================================")
    print(f"  Monero-Sheild Python AI Risk Engine running on http://localhost:{PORT}")
    print(f"  Health: http://localhost:{PORT}/health")
    print(f"=========================================================")
    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        print("\nStopping Python Risk Engine...")
        httpd.server_close()

if __name__ == '__main__':
    run()
