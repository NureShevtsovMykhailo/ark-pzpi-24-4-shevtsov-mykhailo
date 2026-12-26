#include "api.h"

#include <HTTPClient.h>

// Value of a string field in a flat JSON response.
static String jsonString(const String& json, const char* field) {
    String key = String("\"") + field + "\":\"";
    int from = json.indexOf(key);
    if (from < 0) return "";
    from += key.length();
    int to = json.indexOf('"', from);
    return to < 0 ? "" : json.substring(from, to);
}

static String escape(String v) {
    v.replace("\\", "\\\\");
    v.replace("\"", "\\\"");
    return v;
}

int Api::post(const String& path, const uint8_t* body, size_t len, String* response) {
    HTTPClient http;
    if (!http.begin(cfg.url + path)) return -1;
    http.setTimeout(10000);
    http.addHeader("Content-Type", "application/json");
    if (token.length()) http.addHeader("Authorization", "Bearer " + token);
    int code = http.POST(const_cast<uint8_t*>(body), len);
    if (code > 0 && response) *response = http.getString();
    http.end();
    return code;
}

int Api::login() {
    token = "";
    String body = "{\"email\":\"" + escape(cfg.email) + "\",\"password\":\"" + escape(cfg.password) + "\"}";
    String response;
    int code = post("/api/auth/login", (const uint8_t*)body.c_str(), body.length(), &response);
    if (code == 200) token = jsonString(response, "token");
    Serial.printf("[api] login -> %d\r\n", code);
    return code;
}

// Signs in when needed and once more if the token has expired.
int Api::authorized(const String& path, const uint8_t* body, size_t len, String* response) {
    if (!token.length()) {
        int code = login();
        if (code != 200) return code;
    }
    int code = post(path, body, len, response);
    if (code == 401) {
        int again = login();
        if (again != 200) return again;
        code = post(path, body, len, response);
    }
    return code;
}

int Api::startSession(String& sessionId) {
    String body = "{\"deviceName\":\"" + escape(cfg.device) + "\"}";
    String response;
    int code = authorized("/api/sessions", (const uint8_t*)body.c_str(), body.length(), &response);
    if (code == 201) sessionId = jsonString(response, "id");
    return code;
}

int Api::sendPacket(const String& sessionId, const mood::Packet& p) {
    std::string body = mood::toJson(p);
    return authorized("/api/sessions/" + sessionId + "/packets",
                      (const uint8_t*)body.data(), body.size(), nullptr);
}

int Api::stopSession(const String& sessionId) {
    return authorized("/api/sessions/" + sessionId + "/stop", (const uint8_t*)"", 0, nullptr);
}
